package dev.fgf.audio;

/**
 * What the music does right now. Everything comes from measured sound. Without permission, without music or without
 * a steady beat all values are zero and {@link #steady()} is false: nothing here ever invents a beat.
 */
public final class Beat {
	/** beat: 1 on the beat, then falling. The others follow volume, bass and treble. All 0..1. */
	public static volatile float beat, loud, bass, treble;
	/** 0 in a break without drums, else 1. */
	public static volatile float punch;
	/** False only while the sound clearly has nobody singing. True when nothing is heard, so words are never held without a reason. */
	public static volatile boolean voice = true;
	/** Changes with every new song. */
	public static volatile int song;
	/** Shifts all reactions, for headphones with delay. Seconds. */
	public static volatile double delay;
	public static final float[] BANDS = new float[BeatTracker.BANDS];

	private static volatile Clock clock;
	/** 0 without music, 1 with a steady beat, changes softly. */
	public static float with;
	/** Volume without jumps. */
	public static float energy;
	private static final Runner RUN = new Runner();
	/** Bodies move on: 0 every beat, every second one only in fast songs; 1 every beat; 2 every second beat. */
	public static volatile int tempo;

	/**
	 * Counts beats without ever jumping. The measured clock is corrected all the time and sometimes gets lost for a moment, a dance must
	 * not notice: this one only runs a little faster or slower until its whole numbers are on the measured beats again.
	 */
	static final class Runner {
		private static final double OWN = 0.75;
		double beats, dance;
		private double rate = 1 / OWN;
		private boolean half;

		/** phase = 0..1 since the last measured beat, period in seconds, 0 = nothing measured. */
		void run(double dt, double phase, double period) {
			dt = Math.min(dt, 0.25);
			boolean known = period > 0;
			rate += ((known ? 1 / period : 1 / OWN) - rate) * (1 - Math.exp(-6 * dt));
			if (known) half = tempo != 0 ? tempo == 2 : half ? 60 / period > 128 : 60 / period > 138; // every second beat in fast songs, a body cannot move faster
			beats += dt * rate + (known ? pull(phase - (beats + dt * rate), 1, dt, rate) : 0);
			double step = half && known ? 0.5 : 1;
			dance += dt * rate * step + (known ? pull(phase * step - (dance + dt * rate * step), step, dt, rate * step) : 0);
		}

		/** The way to the nearest place that fits, at most 40 % of the normal speed, so it never stands still or runs back. */
		private static double pull(double off, double grid, double dt, double rate) {
			off -= Math.rint(off / grid) * grid;
			double most = 0.4 * rate * dt;
			return Math.clamp(off * (1 - Math.exp(-5 * dt)), -most, most);
		}
	}

	private static long framed;

	/** last = nanoTime of a beat, period in ns. */
	private record Clock(long last, double period, float sure, double bpm) {
	}

	/** Set when the player was paused, moved to another place or plays another song. The listener then starts to count anew. */
	static volatile boolean anew;

	private Beat() {
	}

	/** Called by the listener thread about every 10 ms. */
	static void publish(BeatTracker t, long newestSampleNanos) {
		loud = t.loud;
		bass = t.bass;
		treble = t.treble;
		punch = t.punch;
		voice = t.voice;
		System.arraycopy(t.bands, 0, BANDS, 0, BANDS.length);
		clock = t.bpm() > 0 ? new Clock(newestSampleNanos + (long) (t.lastBeat() * 1e9), t.periodSeconds() * 1e9, t.confidence, t.bpm()) : null;
	}

	static void silence() {
		clock = null;
		beat = loud = bass = treble = punch = 0;
		voice = true;
		java.util.Arrays.fill(BANDS, 0);
	}

	/** Once per frame on the render thread. */
	public static void frame() {
		long now = System.nanoTime();
		double dt = framed == 0 ? 0 : (now - framed) / 1e9;
		framed = now;
		boolean on = steady();
		RUN.run(dt, on ? measured() : 0, on ? period() : 0);
		float k = 1 - (float) Math.exp(-3 * Math.min(dt, 0.25));
		with += ((on ? punch : 0) - with) * k;
		energy += (loud - energy) * k;
		beat = steady() ? (float) Math.exp(-5.5 * phase()) * Math.min(1, clockSure() * 2) * punch : 0;
	}

	private static float clockSure() {
		Clock c = clock;
		return c == null ? 0 : c.sure;
	}

	public static boolean steady() {
		Clock c = clock;
		return c != null && c.sure > 0.12f && loud > 0.01f;
	}

	/** Beats since the start, grows by 1 per beat, whole numbers are the beats. Never jumps, without music it runs at an own calm pace. */
	public static double position() {
		return RUN.beats;
	}

	/** The same for bodies: every second beat in fast songs. */
	public static double dance() {
		return RUN.dance;
	}

	/** 0 on the beat, rising to 1 right before the next one. Follows the measured beat without jumps. */
	public static double phase() {
		return RUN.beats - Math.floor(RUN.beats);
	}

	private static double measured() {
		Clock c = clock;
		if (c == null) return 0;
		double p = (System.nanoTime() - delay * 1e9 - c.last) / c.period;
		return p - Math.floor(p);
	}

	public static double bpm() {
		Clock c = clock;
		return c == null ? 0 : c.bpm;
	}

	/** Seconds per beat, 0 if unknown. */
	public static double period() {
		Clock c = clock;
		return c == null ? 0 : c.period / 1e9;
	}
}
