package dev.fgf.ui;

public final class Anim {
	/** Off = every spring jumps to its target and screens open without transition. */
	public static boolean enabled = true;

	/** How much the menu shows: 0 off, 1 calm (short and without particles), 2 full. */
	public static int motion = 2;
	/** Only for the tests: a time in nanoseconds that stands still, 0 = the real one. */
	public static long held;

	private Anim() {
	}

	/** The clock of everything that moves in the menu. */
	public static long now() {
		return held != 0 ? held : System.nanoTime();
	}

	/** Passages between pages. */
	public static boolean show() {
		return enabled && motion > 0;
	}

	/** Particles, magnetic pull and the wide camera flights. */
	public static boolean full() {
		return enabled && motion > 1;
	}

	public static float clamp01(float t) {
		return t < 0 ? 0 : Math.min(t, 1);
	}

	public static float outCubic(float t) {
		float u = 1 - clamp01(t);
		return 1 - u * u * u;
	}

	public static float inCubic(float t) {
		t = clamp01(t);
		return t * t * t;
	}

	public static float inOut(float t) {
		t = clamp01(t);
		return t * t * (3 - 2 * t);
	}

	public static float outBack(float t) {
		float u = clamp01(t) - 1;
		return 1 + 2.4f * u * u * u + 1.4f * u * u;
	}

	/** Start of item i in a staggered list. */
	public static float stagger(float time, int i, float gap, float length) {
		return enabled ? outCubic((time - i * gap) / length) : 1;
	}

	public static float lerp(float a, float b, float t) {
		return a + (b - a) * t;
	}
}
