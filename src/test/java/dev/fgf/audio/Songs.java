package dev.fgf.audio;

import java.util.Random;

/** Test songs made from numbers, so tempo and every beat are known exactly. Sounds: kick, snare, hat, clap, bass, pad and a voice. */
final class Songs {
	static final int RATE = BeatTracker.RATE;

	enum Kind {
		/** Metronome. */ CLICK,
		/** Kick on every beat, snare on 2 and 4. */ HOUSE,
		/** Kick on 1 and 3, snare on 2 and 4, bass and guitar between. */ ROCK,
		/** Boom bap: kick 1, 2+, 3+, lazy hats. */ HIPHOP,
		/** Half time: kick on 1, snare on 3, fast hats, long 808. */ TRAP,
		/** Reggaeton: kick on every beat, snares on the 3-3-2 between. */ DEMBOW,
		/** Kick 1 and 3+, snare 2 and 4. */ BREAKS,
		/** Off-beat bass louder than the kick. */ OFFBASS,
		/** Kick 1, 2+a, 4; chords push ahead of the beat. */ SYNCOPE,
		/** Shuffled eighths. */ SWING,
		/** Soft pop: quiet kick, piano on eighths, voice in front. */ POP,
		/** Snare on 2 and 4 or only on 3, everything else by chance. */ RANDOM
	}

	private Songs() {
	}

	/** What fools a beat finder: bass louder than the kick between the beats, rumble, clap and hats on every 16th. */
	static double techno(double at, double bpm, double offset, int kind, Random r) {
		double beat = (at - offset) * bpm / 60;
		if (beat < 0) return 0;
		int n = (int) beat;
		double sec = 60 / bpm, s = (beat - n) * sec, off = (beat + 0.5 - Math.floor(beat + 0.5)) * sec, six = (beat * 4 - Math.floor(beat * 4)) * sec / 4;
		double v = 0.75 * Math.exp(-s * 15) * Math.sin(2 * Math.PI * (47 * s + 6 * (1 - Math.exp(-s * 40)))) + 0.15 * Math.exp(-s * 200) * r.nextGaussian();
		v += 0.05 * Math.exp(-six * 70) * r.nextGaussian() + 0.01 * r.nextGaussian();
		if (kind == 0) v += 0.5 * Math.exp(-off * 9) * Math.signum(Math.sin(2 * Math.PI * 55 * off)) * 0.8 + 0.16 * Math.exp(-off * 25) * r.nextGaussian();
		if (kind == 1) v += 0.35 * (1 - Math.exp(-s * 25)) * Math.sin(2 * Math.PI * 43 * at) * (0.6 + 0.4 * Math.sin(2 * Math.PI * beat * 4));
		if (kind == 2) v += (n % 2 == 1 ? 0.45 : 0) * Math.exp(-s * 18) * r.nextGaussian() + 0.25 * Math.sin(2 * Math.PI * 220 * at) * (((int) (beat * 4)) % 3 == 0 ? Math.exp(-six * 12) : 0);
		return Math.tanh(2.2 * v) * 0.6; // hard techno is loud and distorted
	}

	/** Beat number at a time, tempo may change at a moment. */
	interface Grid {
		double beat(double t);
	}

	static Grid steady(double bpm, double offset) {
		return t -> (t - offset) * bpm / 60;
	}

	/** 16 steps of a bar, 0 = nothing. */
	private static final double[][][] BARS = {
			{{1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0}, {}, {}, {}, {}}, // click, drawn on its own
			{{1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0}, {0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 1}, {0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1}, {.6, 0, 0, .5, 0, 0, .6, 0, 0, 0, .5, 0, .6}, {.5, 0, 0, 0, 0, 0, 0, 0, .5}},
			{{1, 0, 0, 0, 0, 0, 0, 0, 1, 0, .8, 0, 0, 0, 0, 0}, {0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 1}, {.8, 0, .6, 0, .8, 0, .6, 0, .8, 0, .6, 0, .8, 0, .6}, {.7, 0, .5, 0, .6, 0, .5, 0, .7, 0, .5, 0, .6, 0, .5}, {.8, 0, 0, 0, 0, 0, .8, 0, 0, 0, .8}},
			{{1, 0, 0, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 0, 0}, {0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 1}, {.8, 0, .5, 0, .8, 0, .5, 0, .8, 0, .5, 0, .8, 0, .5, .3}, {.8, 0, 0, 0, 0, 0, .8, 0, 0, 0, .7}, {.5, 0, 0, 0, 0, 0, 0, 0, .5}},
			{{1, 0, 0, 0, 0, 0, 0, 0, 0, 0, .9, 0, 0, 0, 0, 0}, {0, 0, 0, 0, 0, 0, 0, 0, 1}, {.8, 0, .7, 0, .8, 0, .7, 0, .8, 0, .7, .6, .8, .6, .7, .6}, {1, 0, 0, 0, 0, 0, 0, 0, 0, 0, .9}, {.6}},
			{{1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0}, {0, 0, 0, .9, 0, 0, .9, 0, 0, 0, 0, .9, 0, 0, .9}, {.6, 0, .6, 0, .6, 0, .6, 0, .6, 0, .6, 0, .6, 0, .6}, {.7, 0, 0, .6, 0, 0, .6, 0, .7, 0, 0, .6, 0, 0, .6}, {.5, 0, 0, 0, 0, 0, 0, 0, .5}},
			{{1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0}, {0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 1}, {.8, 0, .7, 0, .8, 0, .7, 0, .8, 0, .7, 0, .8, 0, .7}, {.8, 0, 0, 0, 0, 0, 0, 0, 0, 0, .7}, {.4}},
			{{.8, 0, 0, 0, .8, 0, 0, 0, .8, 0, 0, 0, .8, 0, 0, 0}, {0, 0, 0, 0, .8, 0, 0, 0, 0, 0, 0, 0, .8}, {0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1}, {0, 0, 1.4, 0, 0, 0, 1.4, 0, 0, 0, 1.4, 0, 0, 0, 1.4}, {.5}},
			{{1, 0, 0, 0, 0, 0, 0, .8, 0, 0, 0, 0, 1, 0, 0, 0}, {0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 1}, {.8, 0, .6, 0, .8, 0, .6, 0, .8, 0, .6, 0, .8, 0, .6}, {.8, 0, 0, 0, 0, 0, 0, .8, 0, 0, .6, 0, .7}, {.8, 0, 0, .8, 0, 0, .8, 0, 0, 0, .8}},
			{{1, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0}, {0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 1}, {.9, 0, .7, 0, .9, 0, .7, 0, .9, 0, .7, 0, .9, 0, .7}, {.7, 0, 0, 0, .7, 0, 0, 0, .7, 0, 0, 0, .7}, {.5, 0, .5}},
			{{.6, 0, 0, 0, 0, 0, 0, 0, .6, 0, 0, 0, 0, 0, 0, 0}, {0, 0, 0, 0, .5, 0, 0, 0, 0, 0, 0, 0, .5}, {.3, 0, .3, 0, .3, 0, .3, 0, .3, 0, .3, 0, .3, 0, .3}, {.5, 0, 0, 0, 0, 0, 0, 0, .5}, {.7, 0, .7, 0, .7, 0, .7, 0, .7, 0, .7, 0, .7, 0, .7}},
	};

	/**
	 * Draws the song. drums(t) = 0..1 how present the drums are. human = random shift of every hit in seconds, like a real drummer.
	 */
	static float[] render(Kind kind, Grid grid, double seconds, java.util.function.DoubleUnaryOperator drums, double human, float volume, long seed) {
		int n = (int) (seconds * RATE);
		double[] out = new double[n];
		Random r = new Random(seed);
		for (int i = 0; i < n; i++) out[i] = 0.006 * r.nextGaussian();
		Random z = new Random(seed * 6700417L);
		boolean any = kind == Kind.RANDOM; // every song its own sounds
		double kd = any ? 8 + 22 * z.nextDouble() : 16, kv = any ? 0.4 + 0.6 * z.nextDouble() : 0.75, bv = any ? 0.05 + 0.5 * z.nextDouble() * z.nextDouble() : 0.28, hv = any ? 0.02 + 0.2 * z.nextDouble() : 0.12, sv = any ? 0.15 + 0.4 * z.nextDouble() : 0.4,
				pv = any ? 0.09 * z.nextDouble() : 0.03, drive = any ? 0.8 + 2.5 * z.nextDouble() * z.nextDouble() : 1.3, rumble = any && z.nextInt(4) == 0 ? 0.3 * z.nextDouble() : 0, sing = any && z.nextInt(3) == 0 ? 0.15 : kind == Kind.POP ? 0.12 : 0, bl = any ? 0.08 + 0.4 * z.nextDouble() : 0.24, pl = any ? 0.02 + 0.09 * z.nextDouble() : 0.055;
		double[][] bar = kind == Kind.RANDOM ? chance(new Random(seed * 104729L * 7907L)) : BARS[kind.ordinal()];
		double[] chord = {110, 87.3, 130.8, 98};
		// find the moment of every sixteenth by walking the grid
		double step = 0.0005;
		int six = (int) Math.ceil(grid.beat(0) * 4 - 1e-9);
		for (double t = 0; t < seconds; t += step) {
			while (grid.beat(t) * 4 >= six) {
				int s = Math.floorMod(six, 16), b = Math.floorDiv(six, 16);
				double at = t + r.nextGaussian() * human, d = drums.applyAsDouble(t);
				if (kind == Kind.SWING && s % 4 == 2) at += (grid.beat(t + 0.01) - grid.beat(t)) == 0 ? 0 : 0.01 / (grid.beat(t + 0.01) - grid.beat(t)) / 6;
				six++;
				if (kind == Kind.CLICK) {
					if (s % 4 == 0) tone(out, at, 0.03, s == 0 ? 1600 : 1000, 0.7, 120);
					continue;
				}
				if (get(bar[0], s) > 0) kick(out, at, kv * get(bar[0], s) * d, kind == Kind.TRAP ? 7 : kd);
				if (get(bar[1], s) > 0) noise(out, at, sv * get(bar[1], s) * d, 20, 0.6, r, 190);
				if (get(bar[2], s) > 0) noise(out, at, hv * get(bar[2], s) * d * (0.8 + 0.4 * r.nextDouble()), 60, 0.05, r, 0);
				if (get(bar[3], s) > 0) bass(out, at, bv * get(bar[3], s) * Math.max(0.25, d), chord[Math.floorMod(b, 4)] / 2, bl);
				if (get(bar[4], s) > 0) for (double f : new double[]{2, 2.5, 3, 4}) pluck(out, at, pl * get(bar[4], s), chord[Math.floorMod(b, 4)] * f, 0.5);
			}
		}
		if (kind != Kind.CLICK) for (int i = 0; i < n; i++) { // pad and a voice that knows nothing about the beat
			double t = (double) i / RATE, c = chord[Math.floorMod((int) Math.floor(grid.beat(t) / 4), 4)];
			out[i] += pv * (Math.sin(2 * Math.PI * c * 2 * t) + Math.sin(2 * Math.PI * c * 3 * t));
			if (rumble > 0) out[i] += rumble * (1 - Math.exp(-(grid.beat(t) - Math.floor(grid.beat(t))) * 12)) * Math.sin(2 * Math.PI * 43 * t);
			if (sing > 0) out[i] += sing * Math.max(0, Math.sin(2 * Math.PI * 1.37 * t + Math.sin(t))) * (Math.sin(2 * Math.PI * 330 * t + 4 * Math.sin(2 * Math.PI * 5.5 * t)) + 0.5 * Math.sin(2 * Math.PI * 990 * t));
		}
		float[] f = new float[n];
		for (int i = 0; i < n; i++) f[i] = (float) (Math.tanh(drive * out[i]) * volume);
		return f;
	}

	private static double[][] chance(Random r) {
		double[][] b = new double[5][16];
		boolean half = r.nextInt(4) == 0, four = !half && r.nextInt(3) == 0;
		for (int i = 0; i < 16; i++) {
			b[0][i] = i == 0 || four && i % 4 == 0 ? 1 : !(i % 8 == 4) && r.nextDouble() < (i == 8 && !half ? 0.6 : i % 2 == 0 ? 0.25 : 0.08) ? 0.7 + 0.3 * r.nextDouble() : 0;
			b[1][i] = i == (half ? 8 : 4) || !half && i == 12 ? 0.8 + 0.3 * r.nextDouble() : i % 2 == 1 && r.nextDouble() < 0.06 ? 0.3 : 0;
			b[2][i] = i % 4 == 0 ? 0.9 : i % 2 == 0 ? 0.7 : 0;
			b[3][i] = b[0][i] > 0 || r.nextDouble() < 0.15 ? 0.5 + 0.4 * r.nextDouble() : 0;
			b[4][i] = r.nextDouble() < (i % 4 == 0 ? 0.5 : i % 2 == 0 ? 0.3 : 0.1) ? 0.7 : 0;
		}
		if (r.nextInt(5) == 0) for (int i = 0; i < 16; i++) b[3][i] = i % 4 == 2 ? 1.6 : 0; // loud bass between the beats
		if (r.nextInt(6) == 0) b[1] = new double[16]; // no snare
		if (r.nextInt(8) == 0) for (int i = 0; i < 16; i++) b[2][i] = i % 4 == 2 ? 1 : 0;
		if (r.nextInt(4) == 0) for (int i = 1; i < 16; i += 2) b[2][i] = 0.45;
		return b;
	}

	private static double get(double[] a, int i) {
		return i < a.length ? a[i] : 0;
	}

	private interface Wave {
		double at(double s);
	}

	private static void put(double[] out, double at, double len, Wave w) {
		int from = (int) Math.round(at * RATE);
		for (int i = Math.max(0, -from); i < len * RATE && from + i < out.length; i++) out[from + i] += w.at((double) i / RATE);
	}

	static void kick(double[] out, double at, double v, double decay) {
		put(out, at, 0.5, s -> v * Math.exp(-s * decay) * Math.sin(2 * Math.PI * (48 * s + 4 * (1 - Math.exp(-s * 35)))) + 0.15 * v * Math.exp(-s * 300) * Math.sin(2 * Math.PI * 2500 * s));
	}

	static void noise(double[] out, double at, double v, double decay, double dark, Random r, double body) {
		double[] low = {0};
		put(out, at, 0.3, s -> {
			double x = r.nextGaussian();
			low[0] += (x - low[0]) * 0.4;
			return v * Math.exp(-s * decay) * (dark * low[0] + (1 - dark) * (x - low[0])) + (body > 0 ? 0.5 * v * Math.exp(-s * 25) * Math.sin(2 * Math.PI * body * s) : 0);
		});
	}

	static void tone(double[] out, double at, double len, double f, double v, double decay) {
		put(out, at, len, s -> v * Math.exp(-s * decay) * Math.sin(2 * Math.PI * f * s));
	}

	static void bass(double[] out, double at, double v, double f, double len) {
		put(out, at, len, s -> v * Math.min(1, s * 200) * Math.min(1, (len - s) * 60) * (Math.sin(2 * Math.PI * f * s) + 0.4 * Math.sin(4 * Math.PI * f * s) + 0.2 * Math.sin(6 * Math.PI * f * s)));
	}

	static void pluck(double[] out, double at, double v, double f, double len) {
		put(out, at, len, s -> v * Math.min(1, s * 300) * Math.exp(-s * 5) * (Math.sin(2 * Math.PI * f * s) + 0.5 * Math.sin(4 * Math.PI * f * s)));
	}
}
