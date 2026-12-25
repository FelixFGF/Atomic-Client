package dev.fgf.look;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import com.mojang.authlib.minecraft.MinecraftProfileTextures;
import com.mojang.authlib.SignatureState;
import com.mojang.blaze3d.platform.NativeImage;
import dev.fgf.FgfClient;
import dev.fgf.core.Config;
import dev.fgf.core.Permission;
import dev.fgf.core.T;
import dev.fgf.menu.Figure;
import dev.fgf.mixin.SkinManagerInvoker;
import dev.fgf.ui.FgfScreen;
import dev.fgf.ui.Page;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Toasts;
import dev.fgf.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Changes the skin of the account without leaving the server. The picture goes to Mojang like on minecraft.net. Other Atomic users get
 * only its code through the relay and load it from Mojang at once, everybody else sees it after the next join.
 */
public final class Skins implements Page {
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NEVER).build();
	private static final Map<String, CompletableFuture<PlayerSkin>> LOADED = new ConcurrentHashMap<>();
	/** Code of the skin that was put on since the start, empty = the one the server knows. */
	private static volatile String mine = "";

	record Item(Path file, String name, PlayerSkin wide, PlayerSkin slim, boolean thin) {
		PlayerSkin skin(boolean narrow) {
			return narrow ? slim : wide;
		}

		String id() {
			return file.getFileName().toString();
		}
	}

	/** Pictures in the folder, read again when one of the pages opens. */
	static List<Item> items = List.of();
	private static boolean busy;
	private final Figure figure = new Figure();
	private int pick;
	private boolean slim;
	private float lastX;

	static String code() {
		return mine;
	}

	static boolean valid(String code) {
		return code.matches("[0-9a-f]{40,64}[sw]");
	}

	/** The skin of this player, newer than the one the server sent if there is one. */
	public static PlayerSkin over(UUID id, PlayerSkin old) {
		String code;
		if (id.equals(Minecraft.getInstance().getUser().getProfileId())) code = mine;
		else {
			Outfit o = Wear.OTHERS.get(id);
			code = o == null ? "" : o.skin;
		}
		if (code.isEmpty()) return old;
		if (LOADED.size() > 300) LOADED.clear();
		PlayerSkin s = LOADED.computeIfAbsent(code, c -> {
			// always this one host, a player can only choose the number of the picture
			var skin = new MinecraftProfileTexture("https://textures.minecraft.net/texture/" + c.substring(0, c.length() - 1), c.endsWith("s") ? Map.of("model", "slim") : Map.of());
			return ((SkinManagerInvoker) Minecraft.getInstance().getSkinManager()).fgf$register(id, new MinecraftProfileTextures(skin, null, null, SignatureState.SIGNED)).exceptionally(e -> null);
		}).getNow(null);
		return s == null ? old : new PlayerSkin(s.body(), old.cape(), old.elytra(), s.model(), old.secure());
	}

	private static Path folder() throws IOException {
		return Files.createDirectories(Config.dir().resolve("skins"));
	}

	/** Null if it is a skin, otherwise what is wrong. */
	static String problem(byte[] b) {
		if (b.length < 33 || b[0] != (byte) 0x89 || b[1] != 'P' || b[2] != 'N' || b[3] != 'G') return "This is not a PNG picture";
		int w = (b[16] & 255) << 24 | (b[17] & 255) << 16 | (b[18] & 255) << 8 | b[19] & 255, h = (b[20] & 255) << 24 | (b[21] & 255) << 16 | (b[22] & 255) << 8 | b[23] & 255;
		if (w != 64 || h != 64) return "A skin must be 64 x 64 pixels";
		return b.length > 60_000 ? "This file is too large for a skin" : null;
	}

	/** Files dropped into the window. True if one of them was a skin. */
	public static boolean drop(List<Path> files) {
		int n = 0;
		for (Path f : files) try {
			if (!f.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".png") || Files.size(f) > 60_000) continue;
			byte[] b = Files.readAllBytes(f);
			if (problem(b) != null) continue;
			String name = f.getFileName().toString().replaceAll("[^\\p{L}\\p{N} ._-]", "_");
			Path to = folder().resolve(name);
			if (!Files.exists(to)) Files.write(to, b);
			n++;
		} catch (IOException e) {
			FgfClient.LOG.warn("Skin not copied: {}", e.toString());
		}
		return n > 0;
	}

	@Override
	public String title() {
		return "Skins";
	}

	@Override
	public String words() {
		return "skin aussehen ändern hochladen upload slim classic figur";
	}

	@Override
	public void opened() {
		load();
		choose(Math.min(pick, Math.max(0, items.size() - 1)));
	}

	/** Files from skin sites are named with long numbers, those say nothing. */
	private static String label(String name, int number) {
		return name.matches("(?i)[0-9a-f_-]{12,}|\\d{6,}.*") ? T.t("Skin") + " " + number : name;
	}

	static void load() {
		List<Item> out = new ArrayList<>();
		try (var files = Files.newDirectoryStream(folder(), "*.png")) {
			for (Path f : files) {
				if (out.size() >= 60 || Files.size(f) > 60_000) continue;
				byte[] b = Files.readAllBytes(f);
				if (problem(b) != null) continue;
				NativeImage img = NativeImage.read(b);
				boolean thin = img.getPixel(54, 20) >>> 24 == 0; // the thin arm leaves this place empty
				Identifier id = FgfClient.id("skin/" + Integer.toHexString(java.util.Arrays.hashCode(b)));
				Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, img));
				var body = new ClientAsset.ResourceTexture(id, id);
				String n = f.getFileName().toString();
				out.add(new Item(f, label(n.substring(0, n.length() - 4), out.size() + 1), PlayerSkin.insecure(body, null, null, PlayerModelType.WIDE), PlayerSkin.insecure(body, null, null, PlayerModelType.SLIM), thin));
			}
		} catch (IOException e) {
			Toasts.bad(T.t("The skin folder cannot be read"));
		}
		out.sort(java.util.Comparator.comparing(Item::name, String.CASE_INSENSITIVE_ORDER));
		items = out;
	}

	private void choose(int i) {
		pick = i;
		if (i < items.size()) slim = items.get(i).thin;
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		float fw = Math.min(210, w * 0.36f), lw = w - fw - 14;
		if (u.button("skins-folder", T.t("Open folder"), x, y, 104, 22, false)) try {
			Util.getPlatform().openPath(folder());
		} catch (IOException e) {
			Toasts.bad(T.t("The skin folder cannot be read"));
		}
		if (u.iconButton("skins-again", "refresh", x + 110, y, 22, T.t("Read again"), false)) opened();
		u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t("Or drag a skin file (PNG, 64 x 64) into this window."), 9, lw - 144), x + 142, y + 7, 9, Theme.MUTED);
		float top = y + 32, area = h - 32;
		if (items.isEmpty()) u.wrap(SdfFont.TEXT, T.t("No skins yet. Put skin files into the folder, then choose one here."), x, top + 8, 10, lw, 14, Theme.MUTED);
		int cols = Math.max(2, (int) (lw / 92));
		float cw = (lw - 8 - (cols - 1) * 8) / cols, ch = 142, off = u.scroll(Ui.id("skins", 0), x, top, lw, area, (items.size() + cols - 1) / cols * (ch + 8));
		u.scissor(x, top, lw, area);
		for (int i = 0; i < items.size(); i++) {
			float cx = x + i % cols * (cw + 8), cy = top + i / cols * (ch + 8) - off;
			if (cy > top + area || cy + ch < top) continue;
			Item it = items.get(i);
			boolean over = u.over(cx, cy, cw, ch) && u.over(x, top, lw, area), sel = i == pick;
			u.rect(cx, cy, cw, ch, Theme.R, Theme.wash(sel ? 0x2A : over ? 0x1E : 0x10));
			u.ring(cx, cy, cw, ch, Theme.R, sel ? 1.4f : 0.7f, sel ? Theme.accent : Theme.LINE);
			front(u, it, cx + cw / 2, cy + 9 - (over ? 2 : 0), 3.4f);
			u.center(SdfFont.TEXT, u.fit(SdfFont.TEXT, it.name, 8.8f, cw - 10), cx + cw / 2, cy + ch - 18, 8.8f, sel ? Theme.TEXT : Theme.MUTED);
			if (u.hot(Ui.id("skin", i), cx, cy, cw, ch)) {
				choose(i);
				u.click();
			}
		}
		u.endScissor();
		float fx = x + w - fw;
		u.rect(fx, y, fw, h, Theme.R, Theme.wash(0x0E));
		Item it = pick < items.size() ? items.get(pick) : null;
		int arms = u.choice(Ui.id("skin-arms", 0), new String[]{"Wide arms", "Slim arms"}, slim ? 1 : 0, fx + 10, y + h - 60, fw - 20);
		if (arms >= 0) slim = arms == 1;
		boolean ready = it != null && !busy;
		if (u.button("skin-wear", T.t(busy ? "Sending" : "Wear this skin"), fx + 10, y + h - 32, fw - 20, 24, ready) && ready) wear(it, slim);
		if (u.down && u.over(fx, y, fw, h - 66)) figure.turn += (u.mx - lastX) * 0.9f;
		lastX = u.mx;
		figure.look = it == null ? null : slim ? it.slim : it.wide;
		figure.draw(u.g, fx, y + 8, fw, h - 76, FgfScreen.unit, u.mx, u.my, u.dt);
		if (it != null && !Permission.SKIN.granted()) u.center(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t("The click sends the file to Mojang."), 8, fw - 12), fx + fw / 2, y + h - 74, 8, Theme.FAINT);
	}

	/** The figure from the front, flat, 16 x 32 skin pixels. */
	static void front(Ui u, Item it, float cx, float y, float size) {
		int a = it.thin ? 3 : 4;
		int[][] parts = { // on the figure x, y, then in the file x, y, width, height. First the body, then the layer above it
				{4, 0, 8, 8, 8, 8}, {4, 8, 20, 20, 8, 12}, {4 - a, 8, 44, 20, a, 12}, {12, 8, 36, 52, a, 12}, {4, 20, 4, 20, 4, 12}, {8, 20, 20, 52, 4, 12},
				{4, 0, 40, 8, 8, 8}, {4, 8, 20, 36, 8, 12}, {4 - a, 8, 44, 36, a, 12}, {12, 8, 52, 52, a, 12}, {4, 20, 4, 36, 4, 12}, {8, 20, 4, 52, 4, 12}};
		u.flush();
		var pose = u.g.pose();
		pose.pushMatrix();
		pose.translate(cx - 8 * size, y);
		pose.scale(size);
		int c = Math.round(Math.max(0.02f, u.alpha) * 255) << 24 | 0xFFFFFF;
		for (int[] p : parts) u.g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, it.wide.body().texturePath(), p[0], p[1], p[2], p[3], p[4], p[5], 64, 64, c);
		pose.popMatrix();
	}

	static boolean busy() {
		return busy;
	}

	/** File name of the skin that was put on here last, empty if none. */
	static String worn() {
		return Config.string(Config.global, "skin_worn", "");
	}

	static void wear(Item it, boolean thin) {
		Permission.SKIN.set(true); // the button says what happens
		busy = true;
		String token = Minecraft.getInstance().getUser().getAccessToken();
		CompletableFuture.supplyAsync(() -> {
			try {
				byte[] b = Files.readAllBytes(it.file);
				String bad = problem(b);
				return bad != null ? bad : send(token, b, thin);
			} catch (IOException e) {
				return "Mojang did not answer";
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				return "Mojang did not answer";
			}
		}).thenAcceptAsync(r -> {
			busy = false;
			if (!valid(r)) {
				Toasts.bad(T.t(r));
				return;
			}
			mine = r;
			Config.global.addProperty("skin_worn", it.id());
			Config.global.addProperty("skin_slim", thin);
			Config.save();
			Toasts.good(T.t("New skin is on. Atomic users see it now, everybody else after you join the server again."));
		}, Minecraft.getInstance());
	}

	/** Returns the code of the new skin or what went wrong. The token goes only to Mojang and is never logged. */
	private static String send(String token, byte[] png, boolean thin) throws IOException, InterruptedException {
		String cut = "atomic" + UUID.randomUUID().toString().replace("-", "");
		var body = new ByteArrayOutputStream();
		body.write(("--" + cut + "\r\nContent-Disposition: form-data; name=\"variant\"\r\n\r\n" + (thin ? "slim" : "classic") + "\r\n--" + cut + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"skin.png\"\r\nContent-Type: image/png\r\n\r\n").getBytes(StandardCharsets.UTF_8));
		body.write(png);
		body.write(("\r\n--" + cut + "--\r\n").getBytes(StandardCharsets.UTF_8));
		var r = HTTP.send(HttpRequest.newBuilder(URI.create("https://api.minecraftservices.com/minecraft/profile/skins")).timeout(Duration.ofSeconds(20)).header("Authorization", "Bearer " + token)
				.header("Content-Type", "multipart/form-data; boundary=" + cut).POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build(), HttpResponse.BodyHandlers.ofString());
		if (r.statusCode() == 200) return read(r.body());
		FgfClient.LOG.info("Mojang answered {} to the new skin", r.statusCode());
		return switch (r.statusCode()) {
			case 401, 403 -> "Mojang does not accept this login. Start the game again from your launcher.";
			case 429 -> "Too many skin changes. Wait a minute.";
			case 400 -> "Mojang does not accept this picture as a skin";
			default -> "Mojang did not answer";
		};
	}

	/** Code of the active skin in the answer of Mojang. */
	static String read(String json) {
		try {
			for (JsonElement e : JsonParser.parseString(json).getAsJsonObject().getAsJsonArray("skins")) {
				var o = e.getAsJsonObject();
				if (!Config.string(o, "state", "").equals("ACTIVE")) continue;
				String url = Config.string(o, "url", ""), code = url.substring(url.lastIndexOf('/') + 1) + (Config.string(o, "variant", "").equalsIgnoreCase("SLIM") ? "s" : "w");
				if (valid(code)) return code;
			}
		} catch (RuntimeException e) {
			// not the expected answer
		}
		return "Mojang did not answer";
	}

	/** Only for tests. */
	public static void put(String code, PlayerSkin skin) {
		mine = code;
		LOADED.put(code, CompletableFuture.completedFuture(skin));
	}
}
