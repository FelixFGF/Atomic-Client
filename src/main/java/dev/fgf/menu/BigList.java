package dev.fgf.menu;

import dev.fgf.core.T;
import dev.fgf.ui.Anim;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Spring;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;

/** Menu made of words only. The first entries are large. One bar moves to the word you point at, the others step back. */
final class BigList {
	private static final float BIG = 41, SMALL = 25;
	private final Spring[] rows;
	private final Spring bar = new Spring(0, 420, 32), tall = new Spring(20, 420, 32);
	private float shown, hitAge;
	/** The entry that was pressed: it keeps the light, the others give way. */
	int hit = -1;
	private final String key;

	BigList(String key, int n) {
		this.key = key;
		rows = new Spring[n];
		for (int i = 0; i < n; i++) rows[i] = new Spring(0, 380, 26);
	}

	static float height(int n, int big) {
		return big * BIG + 10 + (n - big) * SMALL + 10;
	}

	/** How far the words come in from the left. */
	float fly = 24;

	/** The last entry leaves and stands a little apart. Returns the pressed entry or -1. */
	int draw(Ui u, String[] names, int big, float x, float y, float age, boolean live) {
		int pressed = -1, at = -1;
		hitAge = hit < 0 ? 0 : hitAge + u.dt;
		float give = Anim.show() ? Anim.outCubic(hitAge / 0.25f) : hit >= 0 ? 1 : 0;
		float all = u.alpha, ry = y;
		float[] tops = new float[names.length];
		for (int i = 0; i < names.length; i++) {
			if (i == big) ry += 10;
			if (i == names.length - 1) ry += 10;
			tops[i] = ry;
			float h = i < big ? BIG : SMALL;
			if (live && (u.over(x - 16, ry, 300, h) || u.focused(Ui.id(key, i)))) at = i;
			ry += h;
		}
		shown += ((at >= 0 ? 1 : 0) - shown) * (Anim.enabled ? Math.min(1, u.dt * 14) : 1);
		if (at >= 0) {
			float h = at < big ? BIG : SMALL, len = at < big ? 24 : 14;
			if (shown < 0.1f || !Anim.enabled) {
				bar.snap(tops[at] + (h - len) / 2);
				tall.snap(len);
			}
			bar.to(tops[at] + (h - len) / 2, u.dt);
			tall.to(len, u.dt);
		}
		int mark = at == names.length - 1 ? Theme.BAD : Theme.accent;
		u.rect(x - 14, bar.to(at < 0 ? tops[0] : tops[at] + ((at < big ? BIG : SMALL) - (at < big ? 24 : 14)) / 2, 0), 3, tall.to(20, 0), 1.5f, Theme.alpha(mark, shown));
		for (int i = 0; i < names.length; i++) {
			boolean large = i < big, over = i == at && hit < 0;
			float h = large ? BIG : SMALL, size = large ? 25 : 13.5f; float hov = Anim.enabled ? rows[i].to(over ? 1 : 0, u.dt) : over ? 1 : 0, in = Anim.enabled ? Anim.outCubic(Anim.stagger(age, i, 0.035f, 0.38f)) : 1, way = Anim.enabled && fly > 24 ? Anim.outBack(Anim.stagger(age, i, 0.028f, 0.5f)) : in;
			boolean took = i == hit, gone = hit >= 0 && !took;
			if (took) hov = Math.max(hov, give);
			u.alpha = all * in * (1 - 0.42f * shown * (1 - Anim.clamp01(hov))) * (1 - 0.55f * give * (gone ? 1 : 0));
			u.text(large ? SdfFont.WIDE : SdfFont.BOLD, T.t(names[i]), x + 9 * hov - fly * (1 - way) - (gone ? 26 * give : 0) + (took ? 6 * give : 0), tops[i] + (h - size) / 2 - 1, size, i == names.length - 1 && over ? Theme.BAD : 0xFFFFFFFF);
			if (live && u.hot(Ui.id(key, i), x - 16, tops[i], 300, h)) {
				u.click();
				pressed = i;
			}
		}
		u.alpha = all;
		return pressed;
	}
}
