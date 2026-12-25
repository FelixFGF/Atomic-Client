package dev.fgf.hud;

/** Plain arithmetic of the HUD editor: where a part stands, and where a dragged part clicks into place. */
final class Snap {
	/** A position after snapping. line: where to draw the guide, NaN = nothing was hit. */
	record Hit(float pos, float line) {
	}

	private Snap() {
	}

	/**
	 * Left or top edge on the screen. anchor 0 = automatic: the share applies to the free space, so parts at an edge stay there.
	 * Otherwise the share names the screen point that the start, middle or end of the part (fraction 0, 0.5, 1) stays on.
	 */
	static float place(double share, float screen, float size, float fraction) {
		float at = fraction < 0 ? (float) share * (screen - size) : (float) share * screen - fraction * size;
		return Math.clamp(at, Math.min(0, screen - size), Math.max(0, screen - size));
	}

	/** The share that puts the part at this place. The reverse of place(). */
	static double share(float at, float screen, float size, float fraction) {
		double v = fraction < 0 ? at / Math.max(1, screen - size) : (at + fraction * size) / Math.max(1, screen);
		return Math.clamp(v, 0, 1);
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
