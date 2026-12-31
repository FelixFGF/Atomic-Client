package dev.fgf.look;

import dev.fgf.core.T;
import dev.fgf.ui.Page;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;
import net.minecraft.client.Minecraft;

/** All emotes as a list, for those who do not want the wheel. */
public final class EmotePage implements Page {
	private final StringBuilder find = new StringBuilder();
	private final EmotePreview preview = new EmotePreview();
	private Emotes.Emote shown;

	@Override
	public String title() {
		return "Emotes";
	}

	@Override
	public String words() {
		return "dance tanz emote scuba tauchen dive";
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		u.line(Ui.id("emote-find", 0), find, T.t("Search emotes"), x, y - 1, w - 110, 21);
		if (u.button("emote-wheel", T.t("Edit wheel"), x + w - 104, y - 1, 98, 21, false)) {
			var mc = Minecraft.getInstance();
			mc.setScreen(EmoteWheel.edit(mc.screen));
		}
		y += 28;
		h -= 28;
		// the emote under the mouse, on the own skin
		if (shown == null) shown = Emotes.choice().getFirst();
		if (w > 360) {
			w -= 126;
			u.rect(x + w + 4, y, 120, Math.min(h, 180), Theme.R, Theme.wash(0x14));
			preview.draw(u, shown, x + w + 4, y + 6, 120, Math.min(h, 180) - 26);
			u.center(SdfFont.BOLD, u.fit(SdfFont.BOLD, T.t(shown.name), 9, 112), x + w + 64, y + Math.min(h, 180) - 15, 9, Theme.TEXT);
		}
		boolean own = Emotes.sorted();
		int cols = Math.max(2, (int) (w / 104)), col = 0;
		float cw = (w - (cols - 1) * 8 - 6) / cols, off = u.scroll(Ui.id("emote-list", 0), x, y, w, h, u.spring(Ui.id("emote-high", 0), h, false).target), cy = y - off;
		String group = "";
		u.scissor(x - 2, y - 2, w + 2, h + 2);
		for (int i = 0; i < Emotes.choice().size(); i++) {
			var e = Emotes.choice().get(i);
			if (!dev.fgf.core.Find.has(e.name + " " + T.t(e.name) + " " + e.group + " " + T.t(e.group) + " " + Emotes.words(e), find)) continue;
			if (own) group = "-"; // the own order runs straight through, without headings
			else if (!e.group.equals(group)) {
				if (col > 0) cy += 78;
				if (!group.isEmpty()) cy += 8;
				col = 0;
				group = e.group;
				u.text(SdfFont.BOLD, T.t(group), x, cy + 3, 9.5f, Theme.MUTED);
				cy += 20;
			}
			float bx = x + col * (cw + 8);
			boolean over = u.mx >= bx && u.mx < bx + cw && u.my >= Math.max(cy, y) && u.my < Math.min(cy + 70, y + h);
			if (over) shown = e;
			var reward = dev.fgf.social.Progress.emoteFor(e.name);
			boolean locked = Emotes.locked(e);
			// a card with the picture of the dance, the name below; the star in its corner puts it on the wheel
			boolean corner = u.over(bx + cw - 21, cy + 2, 19, 19);
			if (u.button("emote-" + e.id, "", bx, cy, cw, 70, e.id.equals(Wear.own.emote)) && !corner) {
				if (!locked) Minecraft.getInstance().setScreen(null);
				Emotes.play(e.id);
			}
			if (!dev.fgf.ui.Art.draw(u, "emote/" + e.id, bx + (cw - 48) / 2, cy + 4, 48, locked ? 0x66FFFFFF : 0xFFFFFFFF)) dev.fgf.ui.Icons.draw(u, "play", bx + cw / 2 - 10, cy + 18, 20, Theme.MUTED);
			if (locked) {
				dev.fgf.ui.Icons.draw(u, "lock", bx + 5, cy + 5, 10, Theme.MUTED);
				u.text(SdfFont.TEXT, T.t("Tier") + " " + reward.tier(), bx + 18, cy + 6, 8, Theme.MUTED);
			}
			boolean star = Emotes.starred(e);
			if (!e.group.equals("Ultimate") && (over || star) && u.iconButton("emote-star-" + e.id, star ? "star_on" : "star", bx + cw - 21, cy + 2, 19, T.t(star ? "Take off the wheel" : "Put on the wheel"), false)) Emotes.star(e);
			u.center(SdfFont.BOLD, u.fit(SdfFont.BOLD, T.t(e.name), 9, cw - 8), bx + cw / 2, cy + 56, 9, locked ? Theme.MUTED : Theme.TEXT);
			if (++col == cols) {
				col = 0;
				cy += 78;
			}
		}
		u.endScissor();
		if (group.isEmpty()) u.text(SdfFont.TEXT, T.t("Nothing found"), x, y + 6, 10, Theme.MUTED);
		u.spring(Ui.id("emote-high", 0), h, false).target = cy + off - y + 40;
	}
}
