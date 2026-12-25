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
	private boolean arrange;
	private Emotes.Emote held;

	@Override
	public String title() {
		return "Emotes";
	}

	@Override
	public String words() {
		return "dance tanz emote";
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		u.line(Ui.id("emote-find", 0), find, T.t("Search emotes"), x, y - 1, w - 110, 21);
		if (u.button("emote-arrange", T.t(arrange ? "Done" : "Arrange"), x + w - 104, y - 1, 98, 21, arrange)) {
			arrange = !arrange;
			held = null;
		}
		y += 28;
		h -= 28;
		if (arrange) {
			u.text(SdfFont.TEXT, T.t(held == null ? "Click an emote, then click the place it shall go." : "Now click its new place."), x, y + 3, 9, Theme.MUTED);
			if (Emotes.sorted() && u.button("emote-unsort", T.t("Usual order"), x + w - 104, y - 2, 98, 18, false)) Emotes.unsort();
			y += 20;
			h -= 20;
		}
		boolean own = Emotes.sorted();
		int cols = Math.max(2, (int) (w / 165)), col = 0;
		float cw = (w - (cols - 1) * 8 - 6) / cols, off = u.scroll(Ui.id("emote-list", 0), x, y, w, h, u.spring(Ui.id("emote-high", 0), h, false).target), cy = y - off;
		String group = "";
		u.scissor(x - 2, y - 2, w + 2, h + 2);
		for (int i = 0; i < Emotes.choice().size(); i++) {
			var e = Emotes.choice().get(i);
			if (!dev.fgf.core.Find.has(e.name + " " + T.t(e.name) + " " + e.group + " " + T.t(e.group), find)) continue;
			if (own) group = "-"; // the own order runs straight through, without headings
			else if (!e.group.equals(group)) {
				if (col > 0) cy += 36;
				if (!group.isEmpty()) cy += 8;
				col = 0;
				group = e.group;
				u.text(SdfFont.BOLD, T.t(group), x, cy + 3, 9.5f, Theme.MUTED);
				cy += 20;
			}
			if (u.button("emote-" + e.id, T.t(e.name), x + col * (cw + 8), cy, cw, 28, arrange ? e == held : e.id.equals(Wear.own.emote))) {
				if (!arrange) {
					Minecraft.getInstance().setScreen(null);
					Emotes.play(e.id);
				} else if (held == null) held = e;
				else {
					if (held != e) Emotes.move(held, e);
					held = null;
					break; // the list is new now
				}
			}
			if (++col == cols) {
				col = 0;
				cy += 36;
			}
		}
		u.endScissor();
		if (group.isEmpty()) u.text(SdfFont.TEXT, T.t("Nothing found"), x, y + 6, 10, Theme.MUTED);
		u.spring(Ui.id("emote-high", 0), h, false).target = cy + off - y + 40;
	}
}
