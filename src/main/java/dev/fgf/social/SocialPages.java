package dev.fgf.social;

import dev.fgf.core.Permission;
import dev.fgf.core.T;
import dev.fgf.look.Emotes;
import dev.fgf.look.Wear;
import dev.fgf.menu.MenuScreen;
import dev.fgf.menu.Servers;
import dev.fgf.ui.Page;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Toasts;
import dev.fgf.ui.Ui;
import net.minecraft.client.multiplayer.ServerData;

import java.util.List;

/** Search, requests in both directions, friends by status, party. */
public final class SocialPages implements Page {
	private static final int FIELD = Ui.id("friend-name", 0);
	private final StringBuilder name = new StringBuilder();
	private java.util.UUID code;

	@Override
	public String title() {
		return "Friends";
	}

	@Override
	public String words() {
		return "freunde anfragen requests add player hinzufügen";
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		u.circle(x + 4, y + 7, 3.2f, Relay.connected() ? Theme.GOOD : Theme.FAINT);
		u.text(SdfFont.TEXT, T.t(Relay.state), x + 13, y + 1.5f, 9.5f, Theme.MUTED);
		if (!Permission.RELAY.granted()) {
			float used = u.wrap(SdfFont.TEXT, T.t(Permission.RELAY.what) + " " + T.t(Permission.RELAY.where), x, y + 24, 10, w - 20, 15, Theme.MUTED);
			if (u.button("relay-allow", T.t("Allow"), x, y + 34 + used, 110, 26, true)) Permission.RELAY.set(true);
			return;
		}
		float pw = 250, fw = w - pw - 16, top = y + 24;
		var talk = Chats.open == null ? null : Relay.FRIENDS.get(Chats.open);
		if (talk != null) Chats.draw(u, talk, x, top, fw, y + h - top);
		else lists(u, x, top, fw, y + h - top);
		find(u, x + w - pw, top, pw, h - 24);
	}

	/** Right side: look for players with Atomic Client and ask them. Everybody who is online with it and wants to be found is listed. */
	private void find(Ui u, float px, float y, float pw, float h) {
		u.rect(px, y, pw - 4, h, Theme.R, Theme.wash(0x0E));
		u.text(SdfFont.BOLD, T.t("Find players"), px + 12, y + 10, 11, Theme.TEXT);
		float fx = px + 12, fw = pw - 28;
		boolean enter = u.line(FIELD, name, T.t("Name"), fx, y + 30, fw, 24);
		String q = name.toString().strip();
		if ((u.button("friend-add", T.t("Add friend"), fx, y + 60, fw, 22, true) || enter) && !q.isBlank()) {
			Relay.request(q);
			name.setLength(0);
			u.blur();
		}
		Relay.find(q);
		var list = q.equals(Relay.foundFor) ? Relay.found : Relay.found.stream().filter(f -> f.name().toLowerCase().startsWith(q.toLowerCase())).toList();
		float ly = y + 96, lh = y + h - ly - 6;
		u.text(SdfFont.TEXT, T.t("Online with Atomic Client"), fx, ly - 4, 8.6f, Theme.MUTED);
		ly += 14;
		lh -= 14;
		if (list.isEmpty()) {
			u.wrap(SdfFont.TEXT, T.t(!Relay.connected() ? Relay.state : q.isEmpty() ? "Nobody else is online right now." : "Nobody with this name is online. You can still send a request, it arrives as soon as you are both online."), fx, ly + 2, 9, fw, 13, Theme.MUTED);
			return;
		}
		float off = u.scroll(Ui.id("friend-found", 0), px + 6, ly, pw - 16, lh, list.size() * 38);
		u.scissor(px + 6, ly, pw - 16, lh);
		for (int i = 0; i < list.size(); i++) {
			var f = list.get(i);
			float ry = ly + i * 38 - off;
			u.rect(px + 6, ry, pw - 22, 34, Theme.R, Theme.wash(u.over(px + 6, ry, pw - 22, 34) ? 0x22 : 0x12));
			dev.fgf.ui.Faces.draw(u, f.id(), px + 12, ry + 5, 24);
			u.circle(px + 34, ry + 28, 3.2f, Theme.GOOD);
			u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, f.name(), 10, pw - 140), px + 44, ry + 11, 10, Theme.TEXT);
			if (Relay.FRIENDS.containsKey(f.id())) u.right(SdfFont.TEXT, T.t("Your friend"), px + pw - 22, ry + 12, 8.6f, Theme.MUTED);
			else if (Relay.SENT.contains(f.name().toLowerCase())) u.right(SdfFont.TEXT, T.t("Request sent"), px + pw - 22, ry + 12, 8.6f, Theme.MUTED);
			else if (u.button("friend-found-add" + f.id(), T.t("Add"), px + pw - 74, ry + 7, 52, 20, true)) Relay.request(f.name());
		}
		u.endScissor();
	}

	private static float head(Ui u, String s, int n, float x, float y) {
		u.text(SdfFont.BOLD, T.t(s) + "  " + n, x, y + 5, 9.5f, Theme.MUTED);
		return y + 22;
	}

	private void lists(Ui u, float x, float y, float w, float h) {
		var requests = List.copyOf(Relay.REQUESTS);
		var sent = List.copyOf(Relay.SENT);
		var on = Relay.FRIENDS.values().stream().filter(Relay.Friend::online).sorted((a, b) -> a.name().compareToIgnoreCase(b.name())).toList();
		var away = Relay.FRIENDS.values().stream().filter(f -> !f.online()).sorted((a, b) -> a.name().compareToIgnoreCase(b.name())).toList();
		if (requests.isEmpty() && sent.isEmpty() && on.isEmpty() && away.isEmpty()) {
			u.wrap(SdfFont.TEXT, T.t("No friends yet. Click the field above to see who plays with Atomic Client. Both of you see the status of the other only after both said yes."), x, y + 4, 10, w, 15, Theme.MUTED);
			return;
		}
		float all = 0;
		for (int n : new int[]{requests.size(), sent.size(), on.size(), away.size()}) if (n > 0) all += 26;
		all += requests.size() * 34 + sent.size() * 28 + (on.size() + away.size()) * 38 + (code == null ? 0 : 28);
		float off = u.scroll(Ui.id("friends", 0), x, y, w, h, all), ry = y - off;
		u.scissor(x, y, w, h);
		if (!requests.isEmpty()) {
			ry = head(u, "Requests for you", requests.size(), x, ry);
			for (var r : requests) {
				u.rect(x, ry, w - 6, 30, Theme.R, Theme.alpha(Theme.accent, 0.22f));
				u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, r.text(), 9.5f, w - 170), x + 11, ry + 9, 9.5f, Theme.TEXT);
				if (u.button("req-no" + r.id() + r.kind(), T.t("Decline"), x + w - 152, ry + 5, 66, 20, false)) Relay.answer(r, false);
				if (u.button("req-yes" + r.id() + r.kind(), T.t("Accept"), x + w - 80, ry + 5, 68, 20, true)) Relay.answer(r, true);
				ry += 34;
			}
			ry += 4;
		}
		if (!sent.isEmpty()) {
			ry = head(u, "Sent by you, no answer yet", sent.size(), x, ry);
			for (String s : sent) {
				u.rect(x, ry, w - 6, 24, Theme.R, Theme.wash(0x12));
				u.text(SdfFont.TEXT, s, x + 11, ry + 7, 9.5f, Theme.TEXT);
				if (u.button("sent-off" + s, T.t("Take back"), x + w - 90, ry + 3, 78, 18, false)) Relay.cancel(s);
				ry += 28;
			}
			ry += 4;
		}
		if (!on.isEmpty()) {
			ry = head(u, "Online", on.size(), x, ry);
			for (var f : on) ry = friend(u, f, x, ry, w);
			ry += 4;
		}
		if (!away.isEmpty()) {
			ry = head(u, Relay.connected() ? "Offline" : "No connection, status unknown", away.size(), x, ry);
			for (var f : away) ry = friend(u, f, x, ry, w);
		}
		u.endScissor();
	}

	/** Invites a friend to what the player is in now: the own world (opened right here, with the page of its settings) or the server. It stays in the chat. */
	static void invite(Relay.Friend f) {
		var mc = net.minecraft.client.Minecraft.getInstance();
		if (Host.possible()) {
			Host.openFor(f.id());
			// already in the menu: only the page changes, a second menu on top would have to be closed twice
			var page = dev.fgf.ui.OverlayScreen.at(mc.screen, dev.fgf.core.Category.SOCIAL, "My world");
			if (!(mc.screen instanceof dev.fgf.ui.OverlayScreen)) mc.setScreen(page);
		} else if (mc.getCurrentServer() != null && !mc.getCurrentServer().isLan() && !Host.visiting(mc.getCurrentServer())) {
			Relay.module.send("INVITE", f.id());
			Chats.invited(f.id(), true, "server", mc.getCurrentServer().ip);
			Toasts.info(T.t("Invitation sent"));
		} else Toasts.info(T.t("Open your world or join a server first."));
	}

	private float friend(Ui u, Relay.Friend f, float x, float fy, float fw) {
		float next = fy + 38;
		boolean watch = Spectate.offer(f), verify = f.online() && Relay.code(f.id()) != null, join = !f.server().isEmpty();
		// buttons sit on the right, side by side; the text on the left gets what is left
		float used = !f.online() ? 28 : 28 + (verify ? 56 : 0) + 56 * 2 + (join ? 56 : 0) + (watch ? 70 : 0);
		u.rect(x, fy, fw - 6, 34, Theme.R, Theme.wash(u.over(x, fy, fw - 6, 34) ? 0x22 : 0x12));
		dev.fgf.ui.Faces.draw(u, f.id(), x + 7, fy + 6, 22);
		u.circle(x + 28, fy + 27, 3.4f, f.online() ? Theme.GOOD : Theme.FAINT);
		u.text(SdfFont.BOLD, f.name(), x + 38, fy + 5, 10.5f, Theme.TEXT);
		u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, f.online() ? f.id().equals(code) && Relay.code(f.id()) != null ? T.t("Safety code") + "  " + Relay.code(f.id()) : Relay.NEW_KEYS.containsKey(f.id()) ? T.t("New security key, compare the code") : f.server().isEmpty() ? T.t("Online") : f.server().equals("@") ? T.t("Own world, open for friends") : f.server() : T.t(Relay.connected() ? "Offline" : "Status unknown"), 8.4f, fw - 56 - used), x + 38, fy + 20, 8.4f, Theme.MUTED);
		float bx = x + fw - 16;
		if (u.iconButton("friend-del" + f.id(), "trash", bx - 20, fy + 8, 18, T.t("Remove"), false)) Relay.remove(f.id());
		if (!f.online()) {
			return next;
		}
		bx -= 24;
		if (verify) {
			bx -= 52;
			if (u.button("friend-code" + f.id(), T.t("Verify"), bx, fy + 7, 52, 20, f.id().equals(code))) code = f.id().equals(code) ? null : f.id();
			bx -= 4;
		}
		if (f.id().equals(code)) {
			if (Relay.NEW_KEYS.containsKey(f.id()) && u.button("friend-trust" + f.id(), T.t("The code is the same"), bx - 130, fy + 7, 126, 20, true)) Relay.trust(f.id());
			u.wrap(SdfFont.TEXT, T.t("Read this code to your friend by voice or in person. If you both see the same code, nobody can read your chat. Do it once per friend.").replace("{name}", f.name()), x + 38, fy + 38, 8.6f, fw - 60, 12, Theme.MUTED);
			return next + 28;
		}
		bx -= 52;
		if (u.button("friend-inv" + f.id(), T.t("Invite"), bx, fy + 7, 52, 20, false)) invite(f);
		if (join) {
			bx -= 56;
			if (u.button("friend-join" + f.id(), T.t("Join"), bx, fy + 7, 52, 20, true)) {
				if (f.server().equals("@")) Host.knock(f.id());
				else {
					Relay.came(f.id(), "join");
					Servers.join(new MenuScreen(), new ServerData(f.server(), f.server(), ServerData.Type.OTHER));
				}
			}
		}
		if (watch) {
			bx -= 70;
			if (u.button("friend-watch" + f.id(), T.t("Spectate"), bx, fy + 7, 66, 20, false)) Spectate.start(f);
		}
		bx -= 56;
		if (u.button("friend-chat" + f.id(), T.t("Chat"), bx, fy + 7, 52, 20, false)) Chats.open = f.id();
		return next;
	}
}
