package dev.fgf.look;

import dev.fgf.core.T;
import dev.fgf.menu.Figure;
import dev.fgf.ui.FgfScreen;
import dev.fgf.ui.Icons;
import dev.fgf.ui.Page;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;

/** Everything to wear next to a live figure. Pointing at something tries it on, a click equips it. There is nothing to buy. */
public final class Wardrobe implements Page {
	private static final String[] TABS = {"Hats", "Wings", "Capes", "Back", "Pets", "Outfits"};
	private final Figure figure = new Figure();
	private int tab, shown = -1;

	/** Opens a tab, for the tests. */
	public void showTab(int t) {
		tab = t;
	}
	private float lastX;
	private final StringBuilder find = new StringBuilder();

	@Override
	public String title() {
		return "Wardrobe";
	}

	@Override
	public void opened() {
		dev.fgf.social.Progress.look(null);
	}

	@Override
	public String words() {
		return "wings horns cape pet hat flügel hörner umhang haustier";
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		float tw = (w - 224) / TABS.length;
		for (int i = 0; i < TABS.length; i++) if (u.button("wardrobe-tab" + i, T.t(TABS[i]), x + i * tw, y - 2, tw - 5, 22, tab == i)) tab = i;
		Wear.Part part = new Wear.Part[]{Wear.hat, Wear.wings, Wear.cape, Wear.back, Wear.pet, Wear.outfit}[tab];
		String[] all = new String[][]{Wear.HATS, Wear.WINGS, Wear.CAPES, Wear.BACKS, Wear.PETS, Wear.OUTFITS}[tab];
		int[] mine = java.util.stream.IntStream.range(0, all.length).filter(i -> (Wear.allowed(all[i]) || dev.fgf.social.Progress.rewardFor(all[i]) != null || all[i].equals(Wear.BETA) || all[i].equals(Wear.PUBLIC_BETA)) && dev.fgf.core.Find.has(all[i] + " " + T.t(all[i]), find)).toArray(); // things of a rank only for people who have it
		float fw = 210, lw = w - fw - 14, cw = (lw - 8) / 2, top = y + 56, area = h - 56;
		u.line(Ui.id("wardrobe-find", 0), find, T.t("Search") + ": " + T.t(TABS[tab]), x, y + 27, lw - 96, 21);
		if (u.button("wardrobe-look", T.t(Emotes.models().get()), x + lw - 90, y + 27, 90, 21, false)) Emotes.models().v = 1 - Emotes.models().v;
		if (mine.length == 0) u.text(SdfFont.TEXT, T.t("Nothing found"), x, top + 6, 10, Theme.MUTED);
		int now = part.worn(), show = now;
		float off = u.scroll(Ui.id("wardrobe", tab), x, top, lw, area, (mine.length + 1) / 2 * 42);
		u.scissor(x - 2, top - 2, lw + 4, area + 2);
		for (int k = 0; k < mine.length; k++) {
			int i = mine[k];
			float cx = x + k % 2 * (cw + 8), cy = top + k / 2 * 42 - off;
			if (u.over(cx, cy, cw, 36)) show = i;
			var lock = Wear.allowed(all[i]) ? null : dev.fgf.social.Progress.rewardFor(all[i]);
			boolean betaOnly = lock == null && !Wear.allowed(all[i]); // only the beta cape is shown to everybody and locked
			if (lock == null && !betaOnly) {
				if (u.button("wear-" + tab + "-" + i, T.t(all[i]), cx, cy, cw, 36, i == now)) {
					part.setEnabled(i > 0);
					if (i > 0) part.kind.v = i - 1;
				}
			} else { // locked: its own tile with the lock and what it takes, nothing is drawn over a button
				u.rect(cx, cy, cw, 36, 8, Theme.wash(0x0C));
				Icons.draw(u, "lock", cx + 10, cy + 11, 14, Theme.MUTED);
				u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, T.t(all[i]), 9.5f, cw - 100), cx + 32, cy + 7, 9.5f, Theme.MUTED);
				u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, betaOnly ? T.t("Beta testers only") : T.t("Tier") + " " + lock.tier() + (lock.premium() ? " + " + T.t("Premium") : ""), 8, cw - 40), cx + 32, cy + 21, 8, Theme.MUTED);
			}
		}
		u.endScissor();
		var credit = tab == 2 && show > 0 && show < all.length ? Catalog.cape(all[show]) : null;
		if (credit != null && credit.by() != null) u.text(SdfFont.TEXT, T.t("by") + " " + credit.by(), x + w - 210 + 12, y + h - 38, 8.5f, Theme.MUTED);
		float fx = x + w - fw;
		u.rect(fx, y, fw - 4, h, Theme.R, Theme.wash(0x0E));
		if (part.size != null && now > 0) {
			u.text(SdfFont.TEXT, T.t("Size"), fx + 12, y + h - 21, 9, Theme.MUTED);
			u.slider(Ui.id("wardrobe-size", tab), part.size, fx + 60, y + h - 17, fw - 80);
		}
		if (u.down && u.over(fx, y, fw, h - 30)) figure.turn += (u.mx - lastX) * 0.9f;
		lastX = u.mx;
		if (tab != shown) figure.turn = tab >= 1 && tab <= 3 ? 150 : 0; // show the back for things on the back
		shown = tab;
		Outfit o = figure.wear = Outfit.decode(Wear.own.encode(), figure.wear);
		switch (tab) {
			case 0 -> o.hat = show;
			case 1 -> o.wings = show;
			case 2 -> o.cape = show;
			case 3 -> o.back = show;
			case 5 -> o.outfit = show;
			default -> o.pet = show;
		}
		o.emote = "";
		figure.draw(u.g, fx, y + 10, fw - 4, h - 45, FgfScreen.unit, u.mx, u.my, u.dt);
	}
}
