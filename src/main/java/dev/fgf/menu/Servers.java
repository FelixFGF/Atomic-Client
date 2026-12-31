package dev.fgf.menu;

import dev.fgf.core.T;
import dev.fgf.ui.Anim;
import dev.fgf.ui.Icons;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.network.EventLoopGroupHolder;

import java.net.UnknownHostException;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Server cards with icon, message, players and ping. */
public final class Servers {
	private static final ExecutorService POOL = Executors.newFixedThreadPool(5, r -> {
		Thread t = new Thread(r, "Atomic server ping");
		t.setDaemon(true);
		return t;
	});
	private final net.minecraft.client.gui.screens.Screen menu;
	private final ServerStatusPinger pinger = new ServerStatusPinger();
	private final StringBuilder name = new StringBuilder(), address = new StringBuilder(), direct = new StringBuilder();
	private final Map<ServerData, Integer> asked = new IdentityHashMap<>();
	private ServerList list;
	private ServerData editing;
	private int ask = -1;
	private boolean form, friendsTab;
	private float age;
	/** Card under the held mouse button. It becomes a drag after a few units of way. */
	private ServerData held;
	private float grabY, heldY;
	private boolean dragging;
	private ServerData lastClick;
	private float clickAge = 9;

	Servers(net.minecraft.client.gui.screens.Screen menu) {
		this.menu = menu;
	}

	void load() {
		list = new ServerList(Minecraft.getInstance());
		list.load();
		age = 0;
		form = false;
		ask = -1;
		asked.clear();
		pinger.removeAll();
		for (int i = 0; i < list.size(); i++) ping(list.get(i));
	}

	/** 0 waiting, 1 answered, 2 failed. */
	private void ping(ServerData s) {
		asked.put(s, 0);
		s.ping = -1;
		s.motd = Component.empty();
		s.status = Component.empty();
		s.players = null;
		var mc = Minecraft.getInstance();
		POOL.execute(() -> {
			try {
				pinger.pingServer(s, () -> mc.execute(list::save), () -> mc.execute(() -> asked.put(s, 1)), EventLoopGroupHolder.remote(mc.options.useNativeTransport()));
			} catch (UnknownHostException e) {
				mc.execute(() -> asked.put(s, 2));
			} catch (Exception e) {
				mc.execute(() -> asked.put(s, 2));
			}
		});
	}

	void tick() {
		if (list != null) pinger.tick();
	}

	void stop() {
		pinger.removeAll();
	}

	public static void join(net.minecraft.client.gui.screens.Screen parent, ServerData s) {
		MenuScreen.returnTo(MenuScreen.View.SERVERS);
		var mc = Minecraft.getInstance();
		Loading.to(s.name);
		if (mc.level != null) { // a normal goodbye and a normal join, only the picture stays the same
			mc.disconnectFromWorld(net.minecraft.client.multiplayer.ClientLevel.DEFAULT_QUIT_MESSAGE);
			parent = new net.minecraft.client.gui.screens.TitleScreen();
		}
		ConnectScreen.startConnecting(parent, mc, ServerAddress.parseString(s.ip), s, false, null);
	}

	void draw(Ui u, float x, float y, float w, float h) {
		age += u.dt;
		u.text(SdfFont.WIDE, T.t("Multiplayer"), x, y, 18, Theme.TEXT);
		int open = dev.fgf.social.Chats.invitations().size();
		if (u.button("server-tab-0", T.t("Servers"), x, y + 30, 80, 20, !friendsTab)) friendsTab = false;
		if (u.button("server-tab-1", T.t("Friends") + (open > 0 ? "  " + open : ""), x + 84, y + 30, 90, 20, friendsTab)) friendsTab = true;
		if (friendsTab) {
			friends(u, x, y + 58, w, h - 58);
			return;
		}
		if (u.iconButton("server-refresh", "refresh", x + w - 22, y, 22, T.t("Refresh"), false)) load();
		if (u.button("server-add", T.t("Add server"), x + w - 122, y, 92, 22, false)) {
			form = !form;
			editing = null;
			name.setLength(0);
			address.setLength(0);
		}
		boolean enter = u.line(Ui.id("server-direct", 0), direct, T.t("Join an address directly"), x + w - 390, y, 180, 22);
		if ((u.button("server-direct-join", T.t("Join"), x + w - 204, y, 74, 22, true) || enter) && !direct.toString().isBlank() && ServerAddress.isValidAddress(direct.toString().strip()))
			join(menu, new ServerData(direct.toString().strip(), direct.toString().strip(), ServerData.Type.OTHER));
		float top = y + 58;
		if (form) {
			u.rect(x, top, w, 36, Theme.R, Theme.wash(0x18));
			u.field(Ui.id("server-name", 0), name, T.t("Name"), x + 8, top + 7, 190, 22, false);
			u.field(Ui.id("server-ip", 0), address, T.t("Address"), x + 206, top + 7, w - 206 - 168, 22, false);
			boolean ok = !address.toString().isBlank() && ServerAddress.isValidAddress(address.toString().strip());
			if (u.button("server-save", T.t("Save"), x + w - 158, top + 7, 72, 22, ok) && ok) {
				String n = name.toString().isBlank() ? address.toString().strip() : name.toString().strip();
				ServerData s = editing;
				if (s == null) list.add(s = new ServerData(n, address.toString().strip(), ServerData.Type.OTHER), false);
				s.name = n;
				s.ip = address.toString().strip();
				list.save();
				ping(s);
				form = false;
			}
			if (u.button("server-cancel", T.t("Cancel"), x + w - 80, top + 7, 72, 22, false)) form = false;
			top += 44;
		}
		float area = y + h - top;
		if (list.size() == 0) {
			u.text(SdfFont.TEXT, T.t("No server saved. Add one or type an address."), x, top + 8, 10, Theme.MUTED);
			return;
		}
		if (dragging) { // the list moves along when you hold a card at its edge
			if (u.my < top + 24) u.scroll += u.dt * 7;
			else if (u.my > top + area - 24) u.scroll -= u.dt * 7;
		}
		float off = u.scroll(Ui.id("servers", 0), x, top, w, area, list.size() * 62), all = u.alpha;
		clickAge += u.dt;
		if (held != null && !u.down) {
			if (dragging) list.save();
			held = null;
			dragging = false;
		}
		if (held != null) {
			heldY = u.my - grabY;
			if (Math.abs(heldY - (top + index(held) * 62 - off)) > 5) dragging = true;
			if (dragging) {
				int from = index(held), to = Math.clamp(Math.round((heldY - top + off) / 62), 0, list.size() - 1);
				for (; from < to; from++) list.swap(from, from + 1);
				for (; from > to; from--) list.swap(from, from - 1);
			}
		}
		u.scissor(x, top, w, area);
		for (int pass = 0; pass < 2; pass++) for (int i = 0; i < list.size(); i++) {
			ServerData s = list.get(i);
			boolean lifted = dragging && s == held;
			if (lifted != (pass == 1)) continue; // the lifted card lies on top
			float slot = u.follow(Ui.id("server-slot", System.identityHashCode(s)), i * 62, false), ry = lifted ? heldY : top + slot - off;
			if (ry < top - 62 || ry > top + area) continue;
			float in = Anim.enabled ? Anim.outCubic(Anim.stagger(age, Math.min(i, 9), 0.06f, 0.4f)) : 1;
			u.alpha = all * in;
			if (lifted) u.glow(x, ry + 3, w - 6, 57, Theme.R, 14, 0x90000000);
			if (card(u, s, i, x, ry + (1 - in) * 22, w - 6)) break;
			float rx = x + w - 18;
			boolean buttons = u.mx > rx - 150 && u.my > ry + 28;
			if (u.clicked && held == null && !buttons && ask < 0 && u.over(x, ry, w - 6, 57)) {
				if (lastClick == s && clickAge < 0.35f) join(menu, s);
				lastClick = s;
				clickAge = 0;
				held = s;
				grabY = u.my - ry;
			}
		}
		u.alpha = all;
		u.endScissor();
	}

	/** Invitations of friends: they stay here, so that a world or server can be joined again. */
	private void friends(Ui u, float x, float y, float w, float h) {
		var all = dev.fgf.social.Chats.invitations();
		if (all.isEmpty()) {
			u.wrap(SdfFont.TEXT, T.t("No invitation yet. When a friend invites you to a world or a server, it stays here and you can join again."), x, y + 8, 10, w - 20, 15, Theme.MUTED);
			return;
		}
		float off = u.scroll(Ui.id("server-friends", 0), x, y, w, h, all.size() * 52);
		u.scissor(x, y, w, h);
		for (int i = 0; i < all.size(); i++) {
			var v = all.get(i);
			float ry = y + i * 52 - off;
			if (ry < y - 52 || ry > y + h) continue;
			boolean world = v.kind().equals("world");
			u.rect(x, ry, w - 6, 48, Theme.R, Theme.wash(u.over(x, ry, w - 6, 48) ? 0x22 : 0x12));
			dev.fgf.ui.Faces.draw(u, v.id(), x + 8, ry + 8, 32);
			u.text(SdfFont.BOLD, v.name(), x + 52, ry + 9, 11.5f, Theme.TEXT);
			u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, world ? T.t("Own world") : v.server(), 9, w - 190), x + 52, ry + 26, 9, Theme.MUTED);
			if (world && !v.online()) u.right(SdfFont.TEXT, T.t("Offline"), x + w - 18, ry + 18, 9.5f, Theme.FAINT);
			else if (u.button("server-friend-join" + i, T.t("Join"), x + w - 90, ry + 13, 76, 22, true)) dev.fgf.social.Chats.join(v.id(), v.kind(), v.server());
		}
		u.endScissor();
	}

	private int index(ServerData s) {
		for (int i = 0; i < list.size(); i++) if (list.get(i) == s) return i;
		return 0;
	}

	/** Returns true if the list changed. */
	private boolean card(Ui u, ServerData s, int i, float x, float y, float w) {
		boolean over = u.over(x, y, w, 57) && (!dragging || s == held);
		int state = asked.getOrDefault(s, 0);
		if (dragging && s == held) u.rect(x, y, w, 57, Theme.R, Theme.mix(Theme.WINDOW, Theme.TINT, 0.2f));
		else u.rect(x, y, w, 57, Theme.R, Theme.wash(over ? 0x28 : 0x12));
		byte[] bytes = s.getIconBytes();
		var icon = bytes == null ? null : Pictures.get("server/" + s.ip + java.util.Arrays.hashCode(bytes), () -> bytes);
		if (icon != null) u.image(icon, x + 7, y + 7, 43, 43, 3, 0xFFFFFFFF);
		else {
			u.rect(x + 7, y + 7, 43, 43, 3, Theme.wash(0x20));
			Icons.draw(u, "globe", x + 19, y + 19, 19, Theme.FAINT);
		}
		float tx = x + 61, tw = w - 61 - 190;
		u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, s.name, 11.5f, tw), tx, y + 7, 11.5f, Theme.TEXT);
		if (state == 1) motd(u, s.motd, tx, y + 24, tw);
		else u.text(SdfFont.TEXT, T.t(state == 0 ? "Asking the server" : "No answer"), tx, y + 24, 8.6f, state == 2 ? Theme.BAD : Theme.FAINT);
		float rx = x + w - 12;
		if (state == 1 && s.ping >= 0) {
			boolean old = s.protocol != SharedConstants.getCurrentVersion().protocolVersion();
			int bars = s.ping < 60 ? 5 : s.ping < 120 ? 4 : s.ping < 200 ? 3 : s.ping < 350 ? 2 : 1, c = bars > 3 ? Theme.GOOD : bars > 1 ? Theme.WARN : Theme.BAD;
			for (int b = 0; b < 5; b++) u.rect(rx - 24 + b * 5, y + 18 - b * 2.2f, 3.4f, 4 + b * 2.2f, 1, b < bars ? c : Theme.wash(0x30));
			u.right(SdfFont.TEXT, s.ping + " ms", rx - 30, y + 11, 8.5f, Theme.MUTED);
			if (s.players != null) u.right(SdfFont.BOLD, s.players.online() + " / " + s.players.max(), rx - 74, y + 10, 9.5f, Theme.TEXT);
			if (old) u.right(SdfFont.TEXT, u.fit(SdfFont.TEXT, s.version.getString(), 8, 110), rx, y + 25, 8, Theme.WARN);
		}
		boolean last = ask == i;
		if (last) {
			if (u.button("server-delete-yes" + i, T.t("Delete"), rx - 70, y + 30, 70, 21, true)) {
				list.remove(s);
				list.save();
				ask = -1;
				return true;
			}
			if (u.button("server-delete-no" + i, T.t("Keep"), rx - 146, y + 30, 70, 21, false)) ask = -1;
			return false;
		}
		if (u.button("server-join" + i, T.t("Join"), rx - 70, y + 30, 70, 21, over)) join(menu, s);
		if (!over) return false;
		if (u.iconButton("server-del" + i, "trash", rx - 96, y + 31, 19, T.t("Delete"), false)) ask = i;
		if (u.iconButton("server-edit" + i, "edit", rx - 119, y + 31, 19, T.t("Edit"), false)) {
			form = true;
			editing = s;
			name.setLength(0);
			name.append(s.name);
			address.setLength(0);
			address.append(s.ip);
		}
		return false;
	}

	/** Two coloured lines, the server decides the colours. */
	private static void motd(Ui u, Component motd, float x, float y, float w) {
		float[] at = {x, y};
		motd.visit((Style style, String text) -> {
			int c = style.getColor() == null ? Theme.MUTED : 0xFF000000 | style.getColor().getValue();
			if ((c >> 16 & 255) + (c >> 8 & 255) + (c & 255) < 190) c = Theme.mix(c, 0xFFFFFFFF, 0.4f);
			String[] parts = text.replaceAll("§.", "").split("\n", -1);
			for (int i = 0; i < parts.length; i++) {
				if (i > 0) {
					at[0] = x;
					at[1] += 13;
				}
				String part = parts[i];
				if (at[0] == x) part = part.stripLeading();
				if (at[1] > y + 14 || part.isEmpty()) continue;
				String fit = u.fit(SdfFont.TEXT, part, 8.8f, x + w - at[0]);
				if (fit.isEmpty()) continue;
				u.text(SdfFont.TEXT, fit, at[0], at[1], 8.8f, c);
				at[0] += u.width(SdfFont.TEXT, part, 8.8f);
			}
			return Optional.empty();
		}, Style.EMPTY);
	}
}
