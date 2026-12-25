package dev.fgf.media;

/**
 * The last minutes of stereo sound, mixed from several sources. Every packet carries the time it was heard, so sources line up
 * with each other and with the picture; where nothing was heard stays silence.
 */
final class AudioRing {
	private final int rate;
	private final short[] ring;
	private final long zero;
	/** First frame that was never written or cleared. */
	private long end;

	AudioRing(int rate, int seconds, long zeroNanos) {
		this.rate = rate;
		ring = new short[rate * seconds * 2];
		zero = zeroNanos;
	}

	private long frame(long nanos) {
		return (long) ((nanos - zero) / 1e9 * rate);
	}

	/** Silences the slots up to this frame, so old sound does not come round again. */
	private void reach(long frame) {
		int frames = ring.length / 2;
		for (long i = Math.max(end, frame - frames); i < frame; i++) {
			int at = (int) (i % frames) * 2;
			ring[at] = ring[at + 1] = 0;
		}
		end = Math.max(end, frame);
	}

	synchronized void add(long startNanos, short[] stereo, int count) {
		long first = Math.max(0, frame(startNanos));
		reach(first + count);
		int frames = ring.length / 2;
		for (int i = 0; i < count; i++) {
			if (first + i < end - frames) continue;
			int at = (int) ((first + i) % frames) * 2;
			for (int c = 0; c < 2; c++) ring[at + c] = (short) Math.clamp(ring[at + c] + stereo[2 * i + c], Short.MIN_VALUE, Short.MAX_VALUE);
		}
	}

	/** Little-endian 16 bit stereo between the two times. What is gone or not yet heard is silence. */
	synchronized byte[] read(long fromNanos, long toNanos) {
		long from = frame(fromNanos), to = Math.max(from, frame(toNanos));
		byte[] out = new byte[(int) Math.min(Integer.MAX_VALUE - 8, (to - from) * 4)];
		int frames = ring.length / 2;
		for (long i = Math.max(from, Math.max(0, end - frames)); i < Math.min(to, end); i++) {
			int at = (int) (i % frames) * 2, o = (int) (i - from) * 4;
			for (int c = 0; c < 2; c++) {
				out[o + 2 * c] = (byte) ring[at + c];
				out[o + 2 * c + 1] = (byte) (ring[at + c] >> 8);
			}
		}
		return out;
	}
}
