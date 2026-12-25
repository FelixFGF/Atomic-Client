package dev.fgf.perf;

import java.util.Arrays;

/** Measured frame times of the last seconds. Everything that shows FPS reads these values, nothing is smoothed upwards or invented. */
public final class FrameStats {
	private static final int SIZE = 1 << 15;
	private static final long[] NANOS = new long[SIZE];
	private static final long[] SORT = new long[SIZE];
	private static int at, count;
	private static long last, second;
	private static int frames;
	public static int fps, min, max, low1;
	public static float frameMs;

	private FrameStats() {
	}

	/** Called once per rendered frame. */
	public static void frame() {
		long now = System.nanoTime();
		if (last != 0) {
			NANOS[at] = now - last;
			at = at + 1 & SIZE - 1;
			if (count < SIZE) count++;
			frames++;
		}
		last = now;
		if (second == 0) second = now;
		if (now - second >= 500_000_000L) {
			fps = (int) Math.round(frames * 1e9 / (now - second));
			frameMs = (now - second) / 1e6f / Math.max(1, frames);
			frames = 0;
			second = now;
			evaluate();
		}
	}

	/** Min, max and the average of the slowest percent over about the last 10 seconds. */
	private static void evaluate() {
		long sum = 0;
		int n = 0;
		while (n < count && sum < 10_000_000_000L) {
			SORT[n] = NANOS[at - 1 - n & SIZE - 1];
			sum += SORT[n++];
		}
		if (n < 10) return;
		Arrays.sort(SORT, 0, n);
		int worst = Math.max(1, n / 100);
		long slow = 0;
		for (int i = n - worst; i < n; i++) slow += SORT[i];
		low1 = (int) (1e9 * worst / slow);
		min = (int) (1e9 / SORT[n - 1]);
		max = (int) (1e9 / Math.max(1, SORT[0]));
	}

	public static double recentFps() {
		return fps;
	}

	/** Frame time i frames ago in ms, for the graph. */
	public static float ms(int i) {
		return i >= count ? 0 : NANOS[at - 1 - i & SIZE - 1] / 1e6f;
	}

	public static void reset() {
		count = 0;
		last = 0;
	}
}
