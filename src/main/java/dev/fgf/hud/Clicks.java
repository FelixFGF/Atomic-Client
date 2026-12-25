package dev.fgf.hud;

/** Physical mouse clicks of the last second. Read only. */
public final class Clicks {
	private static final long[][] TIMES = new long[2][64];
	private static final int[] AT = new int[2];

	private Clicks() {
	}

	/** Called by MouseHandlerMixin for every real button press. */
	public static void press(int button) {
		if (button > 1) return;
		TIMES[button][AT[button]] = System.nanoTime();
		AT[button] = AT[button] + 1 & 63;
	}

	private static int count(int b) {
		long now = System.nanoTime();
		int n = 0;
		for (long t : TIMES[b]) if (t != 0 && now - t < 1_000_000_000L) n++;
		return n;
	}

	public static int left() {
		return count(0);
	}

	public static int right() {
		return count(1);
	}
}
