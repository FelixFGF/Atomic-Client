package dev.fgf.hud;

/** Plain arithmetic of the HUD editor: where a part stands, and where a dragged part clicks into place. */
final class Snap {
	/** A position after snapping. line: where to draw the guide, NaN = nothing was hit. */
	record Hit(float pos, float line) {
	}

	private Snap() {
	}

	/**
	 * Where a part of this size starts. The share is the place on the screen of the point that stays put: in the left third the left
	 * edge, in the right third the right edge, between them the middle. So a part does not wander when its text gets longer or
	 * shorter. A fraction of 0..1 names that point instead (the anchor chosen by the player).
	 */
	static float place(double share, float screen, float size, float fraction) {
		float f = fraction < 0 ? share < 0.34 ? 0 : share > 0.66 ? 1 : 0.5f : fraction;
		float at = (float) share * screen - f * size;
		return Math.clamp(at, Math.min(0, screen - size), Math.max(0, screen - size));
	}

	/** The share that puts the part at this place. The reverse of place(). */
	static double share(float at, float screen, float size, float fraction) {
		float middle = (at + size / 2) / Math.max(1, screen);
		float f = fraction < 0 ? middle < 0.34f ? 0 : middle > 0.66f ? 1 : 0.5f : fraction;
		return Math.clamp((at + f * size) / (double) Math.max(1, screen), 0, 1);
	}

	/**
	 * One axis. Screen edges (with a margin of 4) and the middle, then the edges and middles of the other parts, and a gap of 3 next to them.
	 * others: start and size of each other part. The nearest line wins; without one the grid applies (grid 0 = none).
	 */
	static Hit snap(float pos, float size, float screen, float[][] others, float grid, float reach) {
		float[] best = {reach, pos, Float.NaN};
		near(best, pos, 4, 4);
		near(best, pos, screen - size - 4, screen - 4);
		near(best, pos, (screen - size) / 2, screen / 2);
		for (float[] o : others) {
			float a = o[0], b = o[0] + o[1], m = o[0] + o[1] / 2;
			near(best, pos, a, a);
			near(best, pos, b - size, b);
			near(best, pos, m - size / 2, m);
			near(best, pos, b + 3, b);
			near(best, pos, a - size - 3, a);
		}
		if (Float.isNaN(best[2]) && grid > 0) return new Hit(Math.round(pos / grid) * grid, Float.NaN);
		return new Hit(best[1], best[2]);
	}

	private static void near(float[] best, float pos, float to, float line) {
		float d = Math.abs(pos - to);
		if (d < best[0]) {
			best[0] = d;
			best[1] = to;
			best[2] = line;
		}
	}

	/** How far a selection may move so that its outer box stays on the screen. */
	static float clamp(float delta, float low, float high, float screen) {
		return Math.clamp(delta, Math.min(0, -low), Math.max(0, screen - high));
	}
}
