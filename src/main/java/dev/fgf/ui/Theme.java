package dev.fgf.ui;

/**
 * All colours and radii, ARGB. The idea: one quiet dark surface and one flat accent, no gradients.
 * The accent only marks what is switched on or selected.
 */
public final class Theme {
	/** name, window, side column, line and tint, text, muted text, faint text, accent, logo */
	public record Look(String name, int window, int side, int tint, int text, int muted, int faint, int accent, int logo) {
	}

	public static final Look[] LOOKS = {
			new Look("Violet", 0xFF1B1B27, 0xFF14141E, 0xFFCBCBE6, 0xFFF4F3FA, 0xFFB2B0C8, 0xFF7D7B95, 0xFF8876F2, 0xFF9C8CFF),
			new Look("Lantern", 0xFF15212A, 0xFF101A21, 0xFFB9D3DF, 0xFFF1F5F5, 0xFFA9BCC4, 0xFF738992, 0xFFF3B04B, 0xFF7CC4E6),
			new Look("Christmas", 0xFF16302A, 0xFF102620, 0xFFC4DDCB, 0xFFFBF6EA, 0xFFB4C9BB, 0xFF7C9688, 0xFFE8463F, 0xFFF4EBD6),
			new Look("Frost", 0xFF20323F, 0xFF192833, 0xFFD5EAF4, 0xFFF6FBFD, 0xFFB6CBD6, 0xFF7F98A5, 0xFF9BE0F2, 0xFFE4F5FB),
			new Look("Copper", 0xFF26231F, 0xFF1D1A17, 0xFFE0D3C2, 0xFFF7F1E8, 0xFFC4B7A6, 0xFF8C8072, 0xFFE07F4F, 0xFFE9A67E),
			new Look("Moss", 0xFF202821, 0xFF181F19, 0xFFCFDCC4, 0xFFF2F5EC, 0xFFB5C2AC, 0xFF7E8C76, 0xFFB9CF5A, 0xFFDCE6B0),
			new Look("Slate", 0xFF232629, 0xFF1A1C1F, 0xFFD2D7DC, 0xFFF4F5F6, 0xFFB3B9BF, 0xFF7E858C, 0xFFF4F5F6, 0xFFF4F5F6),
			new Look("Paper", 0xFFE9ECE9, 0xFFDCE1DE, 0xFF31444D, 0xFF16242B, 0xFF46585F, 0xFF75868C, 0xFFC4511F, 0xFF2D6E93),
	};

	public static int WINDOW, SIDE, TINT, TEXT, MUTED, FAINT, LINE, accent, logo;
	public static final int GOOD = 0xFF79C98B, WARN = 0xFFF0C35A, BAD = 0xFFEF6A5B;
	/** Outer windows, controls, tiny marks. */
	public static final float R_LARGE = 10, R = 5, R_SMALL = 3;
	/** 0 clear .. 1 solid, how much of the world shows through windows. */
	public static float solid = 0.92f;

	static {
		use(LOOKS[0], 0);
	}

	private Theme() {
	}

	/** own = 0 keeps the accent of the look. */
	public static void use(Look l, int own) {
		WINDOW = l.window;
		SIDE = l.side;
		TINT = l.tint;
		TEXT = l.text;
		MUTED = l.muted;
		FAINT = l.faint;
		LINE = alpha(l.tint, 0.16f);
		accent = own == 0 ? l.accent : own | 0xFF000000;
		logo = l.logo;
	}

	/** Neutral layer on top of a surface, a = 0..255. */
	public static int wash(int a) {
		return a << 24 | TINT & 0xFFFFFF;
	}

	/** Surface colour with the given cover, for glass and floating parts over the world. */
	public static int glass(int a) {
		return a << 24 | SIDE & 0xFFFFFF;
	}

	/** Readable text colour on a filled area. */
	public static int on(int fill) {
		return 0.299f * (fill >> 16 & 255) + 0.587f * (fill >> 8 & 255) + 0.114f * (fill & 255) > 150 ? 0xFF14191C : 0xFFFFFFFF;
	}

	public static int alpha(int argb, float a) {
		int base = argb >>> 24;
		return (Math.clamp(Math.round(base * a), 0, 255) << 24) | (argb & 0xFFFFFF);
	}

	public static int mix(int a, int b, float t) {
		if (t <= 0) return a;
		if (t >= 1) return b;
		int r = 0;
		for (int s = 0; s < 32; s += 8) {
			int ca = a >>> s & 255, cb = b >>> s & 255;
			r |= Math.round(ca + (cb - ca) * t) << s;
		}
		return r;
	}

	public static int hsv(float h, float s, float v) {
		return 0xFF000000 | java.awt.Color.HSBtoRGB(h, s, v);
	}
}
