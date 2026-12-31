package dev.fgf.hud;

import dev.fgf.core.T;
import dev.fgf.ui.Anim;
import dev.fgf.ui.Draw;
import dev.fgf.ui.Icons;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Spring;
import dev.fgf.ui.Theme;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Button at the bottom right of the chat. It opens the players of the server, a click opens the card of a player. */
final class ChatPlayers {
	private static final int W = 150, ROW = 14, MAX = 11;
	private static final Draw DRAW = new Draw();
	private static boolean wanted;
	private final ChatScreen screen;
	private final int width, height;
	private final Spring open = Spring.smooth(0);
	private final EditBox search;
	private List<PlayerInfo> shown = List.of();
	private int first;
	private PlayerInfo card;
	private boolean tip; // the mouse is over the beta pill
	private static final String[] ACTIONS = {"NameMC", "Message", "Copy ID"};
	private long last = System.nanoTime();

	private ChatPlayers(ChatScreen s, int w, int h) {
		screen = s;
		width = w;
		height = h;
		search = new EditBox(Minecraft.getInstance().font, w - W + 14, h - 31, W - 24, 10, Component.literal(T.t("Search a player")));
		search.setBordered(false);
		search.setHint(Component.literal(T.t("Search a player")));
		search.setMaxLength(24);
		search.visible = false;
	}

	static void attach(ChatScreen s, int w, int h) {
		var p = new ChatPlayers(s, w, h);
		Screens.getButtons(s).add(p.search);
		ScreenEvents.afterRender(s).register((x, g, mx, my, dt) -> p.draw(g, mx, my));
		ScreenMouseEvents.allowMouseClick(s).register((x, e) -> p.click(e.x(), e.y(), e.button()));
		ScreenMouseEvents.allowMouseScroll(s).register((x, mx, my, sx, sy) -> {
			if (!p.inside(mx, my)) return true;
			p.first -= (int) Math.signum(sy);
			return false;
		});
	}

	private int rows() {
		return Math.max(1, Math.min(shown.size(), Math.min(MAX, (height - 90) / ROW)));
	}

	private float top() {
		return height - 38 - rows() * ROW - 18;
	}

	private boolean inside(double mx, double my) {
		return wanted && mx >= width - W - 2 && mx < width - 2 && my >= top() && my < height - 17;
	}

	private boolean onButton(double mx, double my) {
		return !wanted && mx >= width - 46 && mx < width - 2 && my >= height - 32 && my < height - 17;
	}

	private void refresh() {
		var c = Minecraft.getInstance().getConnection();
		String q = search.getValue().strip().toLowerCase(Locale.ROOT);
		var out = new ArrayList<PlayerInfo>();
		if (c != null) for (var i : c.getListedOnlinePlayers()) if (i.getProfile().name().toLowerCase(Locale.ROOT).contains(q)) out.add(i);
		out.sort(Comparator.comparing(i -> i.getProfile().name(), String.CASE_INSENSITIVE_ORDER));
		shown = out;
		first = Math.clamp(first, 0, Math.max(0, shown.size() - rows()));
	}

	private void draw(GuiGraphics g, int mx, int my) {
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - last) / 1e9f), o = Anim.enabled ? Anim.clamp01(open.to(wanted ? 1 : 0, dt)) : wanted ? 1 : 0;
		last = now;
		refresh();
		tip = false;
		search.visible = wanted && o > 0.9f;
		DRAW.begin(g);
		if (o < 1) {
			DRAW.alpha = 1 - o;
			DRAW.glass(width - 46, height - 32, 44, 15, 3, onButton(mx, my) ? Theme.alpha(Theme.accent, 0.8f) : Theme.glass(0xA0));
			Icons.draw(DRAW, "social", width - 42, height - 29, 9, 0xFFFFFFFF);
			DRAW.text(SdfFont.BOLD, Integer.toString(shown.size()), width - 28, height - 28.5f, 7.5f, 0xFFFFFFFF);
		}
		if (o > 0.01f) {
			float x = width - W - 2, y = top() + 16 * (1 - o), h = height - 17 - top();
			DRAW.alpha = o;
			DRAW.glass(x, y, W, h, 4, Theme.glass(0xD8));
			DRAW.text(SdfFont.BOLD, shown.size() + " " + T.t("players"), x + 8, y + 5.5f, 7.5f, Theme.TEXT);
			boolean x1 = mx >= x + W - 16 && my >= y && my < y + 16;
			Icons.draw(DRAW, "close", x + W - 14, y + 4, 9, x1 ? Theme.BAD : Theme.MUTED);
			DRAW.rect(x + 6, height - 35, W - 12, 15, 3, Theme.wash(0x20));
			for (int i = 0; i < rows() && first + i < shown.size(); i++) {
				var p = shown.get(first + i);
				float ry = y + 18 + i * ROW;
				if (mx >= x && mx < x + W && my >= ry && my < ry + ROW) DRAW.rect(x + 4, ry, W - 8, ROW - 1, 3, Theme.wash(0x30));
				boolean beta = dev.fgf.social.Progress.betaOf(p.getProfile().name());
				String nm = DRAW.fit(SdfFont.TEXT, p.getProfile().name(), 7.5f, beta ? 62 : 84);
				DRAW.text(SdfFont.TEXT, nm, x + 21, ry + 3, 7.5f, Theme.TEXT);
				if (beta) {
					float bx = x + 24 + DRAW.width(SdfFont.TEXT, nm, 7.5f), by = ry + 2.5f;
					dev.fgf.social.Badge.pill(DRAW, bx, by, dev.fgf.social.Badge.PILL_H);
					tip |= mx >= bx && mx < bx + dev.fgf.social.Badge.PILL_W && my >= by && my < by + dev.fgf.social.Badge.PILL_H;
				}
				int ms = p.getLatency();
				DRAW.right(SdfFont.TEXT, ms + " ms", x + W - 8, ry + 3.3f, 7, ms < 80 ? Theme.GOOD : ms < 180 ? Theme.WARN : Theme.BAD);
			}
			DRAW.flush();
			if (o > 0.9f) for (int i = 0; i < rows() && first + i < shown.size(); i++) PlayerFaceRenderer.draw(g, shown.get(first + i).getSkin(), Math.round(x) + 8, Math.round(y) + 20 + i * ROW, 9);
			if (search.visible) search.render(g, mx, my, 0);
			if (card != null && o > 0.9f) card(g, mx, my);
			if (tip && o > 0.9f) {
				String s = T.t(dev.fgf.social.Badge.BETA_TIP);
				float w = DRAW.width(SdfFont.TEXT, s, 7.5f) + 12, tx = Math.min(mx + 8, width - w - 2), ty = my - 17;
				DRAW.glass(tx, ty, w, 13, 3, Theme.glass(0xF0));
				DRAW.text(SdfFont.TEXT, s, tx + 6, ty + 3.3f, 7.5f, Theme.TEXT);
				DRAW.flush();
			}
		}
		DRAW.alpha = 1;
		DRAW.flush();
	}

	private static final int CW = 134, CH = 160;

	/** The buttons of the card; a creator of the programme gets one to the own TikTok profile. */
	private String[] actions() {
		return card != null && dev.fgf.social.Creators.handle(card.getProfile().name()) != null ? new String[]{"NameMC", "TikTok", "Message", "Copy ID"} : ACTIONS;
	}

	private float cardX() {
		return width - W - 2 - CW - 4;
	}

	private void card(GuiGraphics g, int mx, int my) {
		float x = cardX(), y = height - 17 - CH;
		var id = card.getProfile().id();
		DRAW.alpha = 1;
		DRAW.glass(x, y, CW, CH, 4, Theme.glass(0xE4));
		DRAW.text(SdfFont.BOLD, DRAW.fit(SdfFont.BOLD, card.getProfile().name(), 9, CW - 46), x + 34, y + 9, 9, Theme.TEXT);
		DRAW.text(SdfFont.TEXT, id.toString().substring(0, 18) + "...", x + 34, y + 21, 6.2f, Theme.MUTED);
		var tiers = dev.fgf.social.Tiers.all(id);
		if (tiers.isEmpty()) DRAW.text(SdfFont.TEXT, T.t(dev.fgf.core.Permission.TIERS.granted() ? "No tiers known" : "Tiers are not allowed"), x + 8, y + 38, 7, Theme.MUTED);
		boolean creator = dev.fgf.social.Creators.handle(card.getProfile().name()) != null;
		int lvl = id.equals(Minecraft.getInstance().getUser().getProfileId()) ? dev.fgf.social.Progress.self().level() : 0; // a level is only for the player it belongs to
		if (lvl > 0) DRAW.text(SdfFont.BOLD, T.t("Level") + " " + lvl, x + 34, y + 29, 7.5f, 0xFF00C8FF);
		if (creator) DRAW.text(SdfFont.BOLD, T.t("Creator"), x + CW - 8 - DRAW.width(SdfFont.BOLD, T.t("Creator"), 7), y + 22, 7, 0xFFFF9F4A);
		if (dev.fgf.social.Progress.betaOf(card.getProfile().name())) {
			float bx = x + CW - 8 - dev.fgf.social.Badge.PILL_W, by = y + (creator ? 30 : 20);
			dev.fgf.social.Badge.pill(DRAW, bx, by, dev.fgf.social.Badge.PILL_H);
			tip |= mx >= bx && mx < bx + dev.fgf.social.Badge.PILL_W && my >= by && my < by + dev.fgf.social.Badge.PILL_H;
		}
		for (int i = 0; i < Math.min(creator ? 5 : 6, tiers.size()); i++) DRAW.text(SdfFont.TEXT, tiers.get(i), x + 8, y + 38 + i * 10, 7.5f, Theme.TEXT);
		String[] list = actions();
		for (int i = 0; i < list.length; i++) {
			float by = y + CH - 4 - list.length * 17 + i * 17;
			DRAW.rect(x + 6, by, CW - 12, 15, 3, Theme.wash(mx >= x + 6 && mx < x + CW - 6 && my >= by && my < by + 15 ? 0x44 : 0x20));
			DRAW.center(SdfFont.BOLD, T.t(list[i]), x + CW / 2f, by + 4, 7.5f, Theme.TEXT);
		}
		DRAW.flush();
		PlayerFaceRenderer.draw(g, card.getSkin(), Math.round(x) + 8, Math.round(y) + 8, 20);
	}

	private void message(PlayerInfo p) {
		screen.insertText("/msg " + p.getProfile().name() + " ", true);
		for (var w : Screens.getButtons(screen)) if (w instanceof EditBox e && e != search) {
			search.setFocused(false);
			screen.setFocused(e);
			break;
		}
	}

	/** Returns false if the click was used. */
	private boolean click(double mx, double my, int button) {
		if (button != 0) return !inside(mx, my);
		if (wanted && card != null && mx >= cardX() && mx < cardX() + CW && my >= height - 17 - CH && my < height - 17) {
			String[] list = actions();
			int a = (int) Math.floor((my - (height - 17 - 4 - list.length * 17)) / 17);
			String pick = a >= 0 && a < list.length ? list[a] : "";
			var mc = Minecraft.getInstance();
			if (pick.equals("NameMC")) net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(screen, java.net.URI.create("https://namemc.com/profile/" + card.getProfile().id()));
			else if (pick.equals("TikTok")) net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(screen, dev.fgf.social.Creators.profile(dev.fgf.social.Creators.handle(card.getProfile().name()))); // the game shows the address before it opens
			else if (pick.equals("Message")) message(card);
			else if (pick.equals("Copy ID")) {
				mc.keyboardHandler.setClipboard(card.getProfile().id().toString());
				dev.fgf.ui.Toasts.info(T.t("Copied"));
			}
			return false;
		}
		if (onButton(mx, my)) {
			wanted = true;
			return false;
		}
		if (!inside(mx, my)) return true;
		if (my >= height - 36) return true; // the search field takes it
		if (my < top() + 16) {
			if (mx >= width - 18) {
				wanted = false;
				card = null;
				search.setValue("");
			}
			return false;
		}
		int i = first + (int) ((my - top() - 18) / ROW);
		if (i >= 0 && i < shown.size()) {
			card = card == shown.get(i) ? null : shown.get(i);
			if (card != null) dev.fgf.social.Progress.look(card.getProfile().name());
		}
		return false;
	}
}
