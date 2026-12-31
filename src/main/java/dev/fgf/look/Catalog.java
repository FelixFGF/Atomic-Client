package dev.fgf.look;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import dev.fgf.FgfClient;
import dev.fgf.core.Permission;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Things that are added without a new version of the client: the relay site publishes a list (catalog.json) and the pictures.
 * Today it holds capes. The list and the pictures are kept on disk, so they are there offline too. Only a plain picture of the
 * right size is accepted, nothing from the list is ever run.
 */
public final class Catalog {
	private static final String BASE = "https://atomic-relay.felixfgf-live.workers.dev/";
	private static final Pattern ID = Pattern.compile("[a-z0-9_-]{1,32}"), NAME = Pattern.compile("[A-Za-z0-9 ._'-]{1,24}"), PLAYER = Pattern.compile("\\w{2,16}");

	public record Cape(String id, String name, String by, String only, int rank, int version) {
		/** Capes of one person are only for that person, capes of a rank only for that rank and above. */
		public boolean allowed() {
			var user = Minecraft.getInstance().getUser();
			return (only == null || only.equalsIgnoreCase(user.getName())) && (rank <= 0 || dev.fgf.social.Badge.rank(user.getProfileId()) >= rank);
		}
	}

	private static final Map<String, Cape> BY_NAME = new ConcurrentHashMap<>();
	private static final Map<String, Identifier> TEXTURES = new ConcurrentHashMap<>();
	private static volatile long checked;
	private static volatile boolean loading;

	private Catalog() {
	}

	/** Called every tick. Starts a refresh now and then, at most every 15 minutes. */
	public static void tick() {
		long now = System.currentTimeMillis();
		if (loading || now - checked < 900_000) return;
		loading = true;
		checked = now;
		Thread t = new Thread(() -> {
			try {
				load(Permission.RELAY.granted());
			} catch (Exception e) {
				FgfClient.LOG.debug("Catalog not loaded: {}", e.toString());
			} finally {
				loading = false;
			}
		}, "atomic-catalog");
		t.setDaemon(true);
		t.start();
	}

	/** The rewards of the Atomic Journey: {"journey":{"rewards":[{"tier":5,"track":"free","type":"cape","name":"Nebula"}]}}. "pass" is the shorter list for clients up to 0.2.0. */
	static List<dev.fgf.social.Progress.Reward> rewards(JsonObject root, String key) {
		var out = new ArrayList<dev.fgf.social.Progress.Reward>();
		if (root != null && root.get(key) instanceof JsonObject pass && pass.get("rewards") instanceof JsonArray list) for (var e : list) {
			if (out.size() >= 500 || !(e instanceof JsonObject o)) continue;
			try {
				String type = o.get("type").getAsString(), name = o.get("name").getAsString();
				if (NAME.matcher(name).matches() && type.matches("[a-z]{3,10}")) out.add(new dev.fgf.social.Progress.Reward(Math.clamp(o.get("tier").getAsInt(), 1, dev.fgf.social.Progress.TIERS), o.has("track") && o.get("track").getAsString().equals("premium"), type, name));
			} catch (RuntimeException bad) {
				// skipped
			}
		}
		return out;
	}

	/** The list that came with this version. It counts until the relay site has one of its own, so nothing is open just because the relay did not answer. */
	static JsonObject bundled() throws IOException {
		try (var in = Catalog.class.getResourceAsStream("/assets/atomic-client/catalog.json")) {
			return in == null ? new JsonObject() : JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	public static Cape cape(String name) {
		return BY_NAME.get(name);
	}

	public static Identifier texture(String name) {
		return TEXTURES.get(name);
	}

	public static Path dir() {
		return FabricLoader.getInstance().getConfigDir().resolve("atomic-client").resolve("catalog");
	}

	/** Reads the cached list, then (with the relay allowed) the fresh one, and gets the pictures. Also used by the tests with network false. */
	public static void load(boolean network) throws IOException, InterruptedException {
		Path file = dir().resolve("catalog.json");
		Files.createDirectories(dir().resolve("capes"));
		var http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(8)).build();
		boolean here = Files.isRegularFile(file);
		String text = here ? Files.readString(file) : null;
		if (network) {
			var r = http.send(HttpRequest.newBuilder(URI.create(BASE + "catalog.json")).timeout(Duration.ofSeconds(10)).build(), HttpResponse.BodyHandlers.ofString());
			if (r.statusCode() == 200 && r.body().length() < 200_000) {
				JsonParser.parseString(r.body()).getAsJsonObject(); // only a readable list may replace the stored one
				text = r.body();
				Files.writeString(file, text);
			}
		}
		JsonObject root = text == null ? null : JsonParser.parseString(text).getAsJsonObject();
		var journey = rewards(root, "journey");
		var rewards = journey.isEmpty() ? rewards(bundled(), "journey") : journey;
		var before = here ? rewards(root, "pass") : rewards; // what was locked until now; on a new install nothing was open
		Minecraft.getInstance().execute(() -> dev.fgf.social.Progress.start(rewards, before));
		if (root == null) return;
		JsonArray list = root.has("capes") ? root.getAsJsonArray("capes") : new JsonArray();
		List<Cape> capes = new ArrayList<>();
		for (var e : list) {
			if (capes.size() >= 200 || !(e instanceof JsonObject o)) continue;
			try {
				String id = o.get("id").getAsString(), name = o.get("name").getAsString();
				String by = o.has("by") ? o.get("by").getAsString() : null, only = o.has("only") ? o.get("only").getAsString() : null;
				if (!ID.matcher(id).matches() || !NAME.matcher(name).matches() || by != null && !PLAYER.matcher(by).matches() || only != null && !PLAYER.matcher(only).matches()) continue;
				if (java.util.Arrays.asList(Wear.CAPES).contains(name) && !BY_NAME.containsKey(name)) continue; // never take the name of a cape of the client
				capes.add(new Cape(id, name, by, only, o.has("rank") ? Math.clamp(o.get("rank").getAsInt(), 0, 9) : 0, o.has("v") ? o.get("v").getAsInt() : 1));
			} catch (RuntimeException bad) {
				// one broken entry does not stop the others
			}
		}
		for (Cape c : capes) {
			Path png = dir().resolve("capes").resolve(c.id() + "-" + c.version() + ".png");
			if (!Files.isRegularFile(png) && network) {
				var r = http.send(HttpRequest.newBuilder(URI.create(BASE + "catalog/capes/" + c.id() + ".png")).timeout(Duration.ofSeconds(15)).build(), HttpResponse.BodyHandlers.ofByteArray());
				if (r.statusCode() != 200 || r.body().length > 300_000) continue;
				Files.write(png, r.body());
			}
			if (!Files.isRegularFile(png)) continue;
			NativeImage img;
			try {
				img = NativeImage.read(new ByteArrayInputStream(Files.readAllBytes(png)));
			} catch (IOException | RuntimeException broken) {
				Files.deleteIfExists(png);
				continue;
			}
			if (img.getWidth() != 160 || img.getHeight() != 256) { // the size every cape has
				img.close();
				Files.deleteIfExists(png);
				continue;
			}
			NativeImage ready = img;
			Minecraft.getInstance().execute(() -> {
				Identifier id = FgfClient.id("catalog/cape_" + c.id() + "_" + c.version());
				if (id.equals(TEXTURES.get(c.name()))) { // the same picture is there already, the list is read again every few minutes
					ready.close();
					BY_NAME.put(c.name(), c);
					return;
				}
				Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> FgfClient.ID + " cape " + c.id(), ready));
				TEXTURES.put(c.name(), id);
				BY_NAME.put(c.name(), c);
				Wear.addCapes(List.of(c.name()));
			});
		}
	}
}
