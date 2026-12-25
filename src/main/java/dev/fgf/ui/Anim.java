package dev.fgf.ui;

public final class Anim {
	/** Off = every spring jumps to its target and screens open without transition. */
	public static boolean enabled = true;

	private Anim() {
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
