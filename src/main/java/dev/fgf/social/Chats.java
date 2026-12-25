package dev.fgf.social;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.fgf.core.Config;
import dev.fgf.core.T;
import dev.fgf.menu.Pictures;
import dev.fgf.ui.Faces;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Toasts;
import dev.fgf.ui.Ui;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Messages between friends. They are sealed by {@link Box}, pass the service of the client and are kept only on the two computers. */
public final class Chats {
	/** Sealed and in Base64 a message of this many bytes still fits into one note of the service. */
	private static final int KEPT = 200, LONGEST = 500, BYTES = 560, PART = 160;
	private static JsonObject all;
	private static final StringBuilder line = new StringBuilder();
	/** Friend whose chat is open on the friends page, null = the lists. */
	static UUID open;
	private static boolean pictures;
	private static long shown;
	private static Box box;

	private static Box box() {
		if (box == null) box = new Box(net.minecraft.client.Minecraft.getInstance().getUser().getProfileId(), Identity.own());
		return box;
	}

	/** Our line to the relay is new: friends dropped our old key meanwhile, so theirs are asked for again. */
	static void reconnected() {
		if (box != null) box.forgetAll();
	}

	/** A friend went offline. */
	static void left(UUID id) {
		if (box != null) box.forget(id);
	}

	private Chats() {
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("atomic-client").resolve("messages.json");
	}

	private static JsonArray with(UUID friend) {
		if (all == null) all = Config.read(file());
		if (!all.has(friend.toString())) all.add(friend.toString(), new JsonArray());
		return all.getAsJsonArray(friend.toString());
	}

	private static void add(UUID friend, String text, boolean mine) {
		add(friend, text, mine, null, "");
	}

	/** An invitation, kept in the chat: "world" = own world of the one who invites, "server" = an address. */
	public static void invited(UUID friend, boolean mine, String kind, String server) {
		String s = server.replaceAll(kind.equals("world") ? "[\\p{Cntrl}§]" : "[\\p{Cntrl}§\\s]", "");
		if (s.length() > 100 || kind.equals("server") && s.isEmpty()) return;
		JsonArray list = with(friend);
		if (!list.isEmpty()) { // the same invitation again within a minute is the same one
			var last = list.get(list.size() - 1).getAsJsonObject();
			if (last.has("k") && last.get("k").getAsString().equals(kind) && Config.string(last, "s", "").equals(s) && last.get("m").getAsBoolean() == mine
					&& System.currentTimeMillis() - last.get("w").getAsLong() < 60_000) return;
		}
		add(friend, kind.equals("world") ? "Invitation to an own world" : "Invitation to " + s, mine, kind, s);
	}

	/** Open invitations of friends, newest first, each place once. */
	public record Inv(UUID id, String name, String kind, String server, boolean online, long when) {
	}

	public static List<Inv> invitations() {
		var out = new ArrayList<Inv>();
		for (var f : Relay.FRIENDS.values()) {
			var seen = new java.util.HashSet<String>();
			var list = with(f.id());
			for (int i = list.size() - 1; i >= 0; i--) {
				var m = list.get(i).getAsJsonObject();
				if (!m.has("k") || m.get("m").getAsBoolean()) continue;
				String kind = m.get("k").getAsString(), s = Config.string(m, "s", "");
				if (seen.add(kind.equals("world") ? kind : kind + s)) out.add(new Inv(f.id(), f.name(), kind, s, f.online(), m.has("w") ? m.get("w").getAsLong() : 0));
			}
		}
		out.sort(java.util.Comparator.comparingLong(Inv::when).reversed());
		return out.size() > 30 ? out.subList(0, 30) : out;
	}

	/** Joins what an invitation points to. */
	public static void join(UUID from, String kind, String server) {
		if (kind.equals("world")) {
			Host.knock(from);
			return;
		}
		if (!net.minecraft.client.multiplayer.resolver.ServerAddress.isValidAddress(server)) {
			Toasts.bad(T.t("This did not work"));
			return;
		}
		Relay.came(from, "join");
		dev.fgf.menu.Servers.join(new dev.fgf.menu.MenuScreen(), new net.minecraft.client.multiplayer.ServerData(server, server, net.minecraft.client.multiplayer.ServerData.Type.OTHER));
	}

	private static void add(UUID friend, String text, boolean mine, String kind, String server) {
		JsonArray list = with(friend);
		JsonObject m = new JsonObject();
		m.addProperty("t", text);
		m.addProperty("m", mine);
		if (kind != null) {
			m.addProperty("k", kind);
			m.addProperty("s", server);
			m.addProperty("w", System.currentTimeMillis());
		}
		list.add(m);
		while (list.size() > KEPT) list.remove(0);
		try {
			Files.createDirectories(file().getParent());
			Files.writeString(file(), all.toString(), StandardCharsets.UTF_8);
		} catch (java.io.IOException e) {
			dev.fgf.FgfClient.LOG.warn("Messages not saved: {}", e.toString());
		}
	}

	/** Called by the line to the service, only for friends. */
	static void receive(UUID from, String name, String line) {
		String known = Relay.KEYS.get(from);
		if (known == null || Relay.NEW_KEYS.containsKey(from)) return;
		Box.Got got;
		try {
			got = box().in(from, Identity.key(known), line);
		} catch (java.security.GeneralSecurityException e) {
			return;
		}
		for (String reply : got.reply()) Relay.module.send("NOTE", from, "msg", reply);
		if (got.text() == null) return;
		String t = got.text().replaceAll("[\\p{Cntrl}§]", "");
		if (t.isBlank() || t.getBytes(StandardCharsets.UTF_8).length > BYTES) return;
		add(from, t, false);
		if (!from.equals(open) || System.nanoTime() - shown > 1_000_000_000L) Toasts.show("social", name + ": " + t, Theme.accent);
	}

	private static void send(UUID to, String text) {
		String t = text.strip().replaceAll("[\\p{Cntrl}§]", "");
		if (t.isEmpty()) return;
		if (t.getBytes(StandardCharsets.UTF_8).length > BYTES) {
			Toasts.bad(T.t("This message is too long."));
			return;
		}
		if (!Relay.KEYS.containsKey(to) || Relay.NEW_KEYS.containsKey(to)) {
			Toasts.bad(T.t("Not sent: compare the security code of this friend first."));
			return;
		}
		for (String part : parts(t)) {
			Relay.module.send("NOTE", to, "msg", box().out(to, part));
			add(to, part, true);
		}
	}

	/** Clients up to 0.1.2 drop longer messages without a word, so text goes out in pieces cut at spaces. A link is never cut. */
	static List<String> parts(String text) {
		var out = new ArrayList<String>();
		var next = new StringBuilder();
		for (String word : text.split(" ")) {
			if (!next.isEmpty() && next.length() + 1 + word.length() > PART) {
				out.add(next.toString());
				next.setLength(0);
			}
			if (!next.isEmpty()) next.append(' ');
			next.append(word);
			while (next.length() > PART && !LINK.matcher(next).find()) {
				out.add(next.substring(0, PART));
				next.delete(0, PART);
			}
		}
		if (!next.isEmpty()) out.add(next.toString());
		return out;
	}

	/** A picture shared through the service. Only such links get a button, other links stay plain text. */
	static boolean picture(String text) {
		var relay = Relay.module == null ? null : Relay.module.uri();
		return relay != null && text.matches("https?://" + java.util.regex.Pattern.quote(relay.getRawAuthority()) + "/p/\\w{12}");
	}

	private static final java.util.regex.Pattern LINK = java.util.regex.Pattern.compile("https?://[^\\s\"<>]+");
	private static final java.net.http.HttpClient HTTP = java.net.http.HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(8)).build();

	/** The bytes of a picture of our own service, null if it is gone. Only those load by themselves: any other server would learn the address of this PC. */
	private static byte[] fetch(String link) {
		try {
			var r = HTTP.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(link.replace("/p/", "/i/"))).timeout(java.time.Duration.ofSeconds(20)).build(), java.net.http.HttpResponse.BodyHandlers.ofByteArray());
			return r.statusCode() == 200 && r.headers().firstValue("Content-Type").orElse("").startsWith("image/") ? r.body() : null;
		} catch (java.io.IOException | RuntimeException e) {
			return null;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return null;
		}
	}

	/** Minecraft asks before it opens a link. */
	private static void open(String link) {
		try {
			var screen = net.minecraft.client.Minecraft.getInstance().screen;
			net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(screen, java.net.URI.create(link.replaceAll("[.,;:!?)]+$", "")));
		} catch (IllegalArgumentException e) {
			Toasts.bad(T.t("This did not work"));
		}
	}

	private static List<Path> latest(String search) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("screenshots");
		try (var s = Files.list(dir)) {
			String q = search.toLowerCase(java.util.Locale.ROOT).strip();
			return s.filter(p -> p.getFileName().toString().endsWith(".png") && p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).contains(q)).sorted(java.util.Comparator.comparing((Path p) -> {
				try {
					return Files.getLastModifiedTime(p);
				} catch (java.io.IOException e) {
					return FileTime.fromMillis(0);
				}
			}).reversed()).limit(12).toList();
		} catch (java.io.IOException e) {
			return List.of();
		}
	}

	private static List<Path> choices = List.of();
	private static final StringBuilder find = new StringBuilder();
	private static String found = "";

	static void draw(Ui u, Relay.Friend f, float x, float y, float w, float h) {
		shown = System.nanoTime();
		if (u.button(Ui.id("chat-back", 0), T.t("Friends"), "back", x, y, 92, 22, true)) {
			open = null;
			pictures = false;
			return;
		}
		Faces.draw(u, f.id(), x + 102, y, 22);
		u.text(SdfFont.BOLD, f.name(), x + 132, y + 2, 11, Theme.TEXT);
		u.text(SdfFont.TEXT, T.t(f.online() ? "Online" : "Offline, messages do not arrive now"), x + 132, y + 15, 8.2f, Theme.MUTED);
		if (f.online() && Relay.connected() && u.button("chat-invite", T.t("Invite to game"), x + w - 136, y, 130, 22, false)) SocialPages.invite(f);
		y += 32;
		h -= 32;
		float input = 26, list = h - input - 6;
		JsonArray messages = with(f.id());
		// a shared picture is shown itself and takes more room than a line
		var views = new com.mojang.blaze3d.textures.GpuTextureView[messages.size()];
		var tops = new float[messages.size() + 1];
		for (int i = 0; i < messages.size(); i++) {
			String t = Config.string(messages.get(i).getAsJsonObject(), "t", "");
			if (picture(t)) views[i] = Pictures.get("chat:" + t, () -> fetch(t));
			tops[i + 1] = tops[i] + (messages.get(i).getAsJsonObject().has("k") ? 72 : views[i] == null ? 22 : 99);
		}
		float rows = tops[messages.size()];
		int id = Ui.id("chat-" + f.id(), 0);
		var spring = u.spring(Ui.id("chat-count", 0), 0, false);
		if (spring.target != rows) { // a new message or a picture that arrived scrolls to the end
			spring.target = rows;
			u.spring(id, 0, false).snap(Math.max(0, rows - list));
		}
		float off = u.scroll(id, x, y, w, list, rows);
		u.scissor(x, y, w, list);
		for (int i = 0; i < messages.size(); i++) {
			float ry = y + tops[i] - off;
			if (ry < y - (tops[i + 1] - tops[i]) || ry > y + list) continue;
			var m = messages.get(i).getAsJsonObject();
			boolean mine = m.has("m") && m.get("m").getAsBoolean();
			String t = Config.string(m, "t", "");
			if (views[i] != null) {
				float ph = 96, pw = Math.min(w - 60, ph * Pictures.aspect("chat:" + t)), px = mine ? x + w - pw - 6 : x;
				u.image(views[i], px, ry, pw, ph, 8, 0xFFFFFFFF);
				if (!pictures && u.hot(Ui.id("chat-pic" + i, 0), px, Math.max(y, ry), pw, Math.min(ph, y + list - Math.max(y, ry)))) open(t);
				continue;
			}
			if (m.has("k")) { // an invitation is a card: who, where, and one button
				String kind = m.get("k").getAsString(), where = Config.string(m, "s", "");
				boolean world = kind.equals("world"), here = !world || f.online();
				float cw = Math.min(w - 60, 240), cx = mine ? x + w - cw - 6 : x;
				u.rect(cx, ry, cw, 66, 10, mine ? Theme.alpha(Theme.accent, 0.20f) : Theme.wash(0x1C));
				u.ring(cx, ry, cw, 66, 10, 0.8f, Theme.alpha(Theme.accent, 0.55f));
				Faces.draw(u, mine ? net.minecraft.client.Minecraft.getInstance().getUser().getProfileId() : f.id(), cx + 9, ry + 8, 28);
				String title = world && where.isEmpty() ? T.t("Own world") : where;
				u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, title, 10.5f, cw - 54), cx + 45, ry + 9, 10.5f, Theme.TEXT);
				u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, mine ? T.t("You invited") + " " + f.name() : f.name() + " " + T.t(world ? "invites you to their world" : "invites you to a server"), 8.4f, cw - 54), cx + 45, ry + 24, 8.4f, Theme.MUTED);
				if (mine) u.text(SdfFont.TEXT, T.t(world ? "Own world" : "Server") + " · " + T.t("Invitation sent"), cx + 9, ry + 47, 8.4f, Theme.FAINT);
				else if (!here) u.text(SdfFont.TEXT, T.t("Offline"), cx + 9, ry + 47, 8.6f, Theme.FAINT);
				else if (!pictures && ry + 41 >= y && ry + 61 <= y + list && u.button("chat-join" + i, T.t("Join"), cx + 8, ry + 42, cw - 16, 19, true)) join(f.id(), kind, where);
				continue;
			}
			var link = LINK.matcher(t);
			String target = link.find() ? link.group() : null;
			String label = picture(t) ? T.t("Picture") + " · " + T.t("click to open") : t;
			float bw = Math.min(w - 60, u.width(SdfFont.TEXT, label, 9.5f) + 18), bx = mine ? x + w - bw - 6 : x;
			boolean over = target != null && u.over(bx, ry, bw, 19) && u.over(x, y, w, list);
			u.rect(bx, ry, bw, 19, 8, mine ? Theme.alpha(Theme.accent, over ? 0.55f : 0.35f) : Theme.wash(over ? 0x32 : 0x1E));
			String shown = u.fit(SdfFont.TEXT, label, 9.5f, bw - 16);
			u.text(SdfFont.TEXT, shown, bx + 9, ry + 4.5f, 9.5f, target != null ? Theme.accent : Theme.TEXT);
			if (target != null) {
				u.rect(bx + 9, ry + 15, u.width(SdfFont.TEXT, shown, 9.5f), 0.7f, 0, Theme.accent);
				if (!pictures && u.over(x, y, w, list) && u.hot(Ui.id("chat-link" + i, 0), bx, ry, bw, 19)) open(target);
			}
		}
		u.endScissor();
		if (messages.isEmpty()) u.text(SdfFont.TEXT, T.t("No messages yet."), x, y + 6, 9.5f, Theme.MUTED);
		float iy = y + h - input + 2;
		if (pictures) { // the latest screenshots as small pictures, one click uploads and sends
			float cw = (w - 6 - 5 * 6) / 4, ch = cw * 9 / 16, high = 33 + Math.max(1, (choices.size() + 3) / 4) * (ch + 6), top = iy - 6 - high;
			u.rect(x, top, w - 6, high, Theme.R, Theme.glass(0xF8));
			u.field(Ui.id("chat-find", 0), find, T.t("Search pictures"), x + 6, top + 6, w - 18, 20, false);
			if (!found.equals(find.toString())) choices = latest(found = find.toString());
			for (int i = 0; i < choices.size(); i++) {
				Path p = choices.get(i);
				float cx = x + 6 + i % 4 * (cw + 6), cy = top + 32 + i / 4 * (ch + 6);
				boolean over = u.over(cx, cy, cw, ch);
				u.rect(cx, cy, cw, ch, 5, Theme.wash(0x22));
				var view = Pictures.get("chat-shot:" + p.getFileName(), () -> dev.fgf.media.Gallery.small(p));
				if (view != null) u.image(view, cx, cy, cw, ch, 5, 0xFFFFFFFF);
				if (over) {
					u.ring(cx, cy, cw, ch, 5, 1.2f, Theme.accent);
					u.tip(cx, cy, cw, ch, p.getFileName().toString().replaceAll("\\.png$", ""));
				}
				if (u.hot(Ui.id("chat-shot" + i, 0), cx, cy, cw, ch)) {
					pictures = false;
					UUID to = f.id();
					Toasts.info(T.t("Uploading"));
					dev.fgf.setup.Modrinth.POOL.submit(() -> {
						try {
							String link = Relay.share(dev.fgf.media.Edit.jpeg(javax.imageio.ImageIO.read(p.toFile())));
							net.minecraft.client.Minecraft.getInstance().execute(() -> send(to, link));
						} catch (java.io.IOException | RuntimeException e) {
							Toasts.bad(T.t("This did not work") + ": " + e.getMessage());
						} catch (InterruptedException e) {
							Thread.currentThread().interrupt();
						}
					});
				}
			}
		}
		boolean online = f.online() && Relay.connected();
		boolean enter = u.line(Ui.id("chat-line", 0), line, T.t("Write a message"), x, iy, w - 148, 22);
		if (line.length() > LONGEST) line.setLength(LONGEST);
		if (u.button("chat-picture", T.t("Picture"), x + w - 142, iy, 66, 22, pictures) && online) {
			pictures = !pictures;
			find.setLength(0);
			choices = latest(found = "");
			if (choices.isEmpty()) Toasts.info(T.t("No screenshots yet. Press F2 in the game."));
		}
		if ((u.button("chat-send", T.t("Send"), x + w - 72, iy, 66, 22, true) || enter) && online && !line.isEmpty()) {
			send(f.id(), line.toString());
			line.setLength(0);
		}
	}
}
