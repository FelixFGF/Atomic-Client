package dev.fgf.social;

import dev.fgf.core.T;
import dev.fgf.ui.Page;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;

import java.util.Locale;

/**
 * Gives ranks to people. Only the maker of the client gets this page, and it would be useless to anybody else:
 * the relay checks the account that Mojang signed and ignores rank messages from all others.
 */
public final class DevPage implements Page {
	private static final String[] TEXT = {"", "Own cape, spark over the head and teal name", "Everything of Supporter, plus gold cape, crown and golden name", "Everything of VIP, plus the cape of the inner circle and orbiting lights", "Has a say in what comes next: own sign, cape and idea bulb"};
	private final StringBuilder name = new StringBuilder();
	private int rank = 1;

	@Override
	public String title() {
		return "Developer";
	}

	@Override
	public String words() {
		return "rang vip supporter nucleus co-creator ideen rank";
	}

	@Override
	public void opened() {
		Relay.askRanks();
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t("Ranks change looks only, never the game. The relay accepts them from your account alone."), 9, w), x, y, 9, Theme.MUTED);
		int n = Badge.RANKS.length - 1;
		float third = (w - (n - 1) * 8) / n;
		for (int i = 1; i <= n; i++) {
			float cx = x + (i - 1) * (third + 8), cy = y + 20;
			boolean sel = rank == i;
			u.rect(cx, cy, third, 86, Theme.R, Theme.wash(sel ? 0x26 : 0x10));
			u.ring(cx, cy, third, 86, Theme.R, sel ? 1.3f : 0.7f, sel ? Badge.COLORS[i] : Theme.LINE);
			u.rect(cx + 12, cy + 13, 8, 8, 4, Badge.COLORS[i]);
			u.text(SdfFont.BOLD, Badge.RANKS[i], cx + 26, cy + 10, 11, Theme.TEXT);
			u.wrap(SdfFont.TEXT, T.t(TEXT[i]), cx + 12, cy + 30, 8.5f, third - 24, 11, Theme.MUTED);
			if (u.hot(Ui.id("rank-pick", i), cx, cy, third, 86)) {
				rank = i;
				u.click();
			}
		}
		float ly = y + 118;
		boolean enter = u.line(Ui.id("rank-name", 0), name, T.t("Name of the player"), x, ly, w - 150, 24);
		String who = name.toString().strip();
		boolean ok = who.matches("\\w{2,16}");
		if ((u.button("rank-give", T.t("Give") + " " + Badge.RANKS[rank], x + w - 142, ly, 142, 24, ok) || enter) && ok) {
			Relay.setRank(who, rank);
			name.setLength(0);
		}
		Relay.find(who);
		float sx = x, sy = ly + 30;
		for (var f : Relay.found) { // who is online right now, one click fills in the name
			if (who.equalsIgnoreCase(f.name()) || !f.name().toLowerCase(Locale.ROOT).startsWith(who.toLowerCase(Locale.ROOT))) continue;
			float bw = u.width(SdfFont.TEXT, f.name(), 9) + 20;
			if (sx + bw > x + w) break;
			if (u.button("rank-online" + f.name(), f.name(), sx, sy, bw, 19, false)) {
				name.setLength(0);
				name.append(f.name());
			}
			sx += bw + 6;
		}
		float top = sy + 32, area = y + h - top;
		u.text(SdfFont.BOLD, T.t("People with a rank") + "  " + Relay.ranked.size(), x, top - 6, 10, Theme.TEXT);
		top += 12;
		area -= 12;
		float off = u.scroll(Ui.id("ranked", 0), x, top, w, area, Relay.ranked.size() * 30);
		u.scissor(x, top, w, area);
		for (int i = 0; i < Relay.ranked.size(); i++) {
			var r = Relay.ranked.get(i);
			float ry = top + i * 30 - off;
			if (ry > top + area || ry < top - 30) continue;
			u.rect(x, ry, w - 8, 26, Theme.R, Theme.wash(0x0E));
			u.rect(x + 10, ry + 10, 6, 6, 3, r.online() ? Theme.GOOD : Theme.FAINT);
			u.text(SdfFont.BOLD, r.name(), x + 24, ry + 7, 10, Badge.COLORS[r.rank()]);
			for (int k = 1; k <= n; k++) if (u.button("ranked-" + r.name() + k, Badge.RANKS[k], x + w - 88 - (n + 1 - k) * 72, ry + 3, 68, 20, r.rank() == k) && r.rank() != k) Relay.setRank(r.name(), k);
			if (u.button("ranked-x" + r.name(), T.t("Remove"), x + w - 84, ry + 3, 70, 20, false)) Relay.setRank(r.name(), 0);
		}
		u.endScissor();
		if (Relay.ranked.isEmpty()) u.text(SdfFont.TEXT, T.t("Nobody has a rank yet. The player does not have to be online."), x, top + 6, 9, Theme.FAINT);
	}
}
