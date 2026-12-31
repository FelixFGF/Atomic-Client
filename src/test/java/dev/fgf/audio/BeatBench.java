package dev.fgf.audio;

import java.util.Locale;

/** Measures tempo and position of the beat tracker with songs whose beats are known. By hand: prints a table. */
final class BeatBench {
	/** found = seconds until the beat is right and stays right, worst and mean in ms after 8 s, jumps = sudden moves of the clock after the first lock. */
	record Result(double found, double worst, double mean, double wrong, int jumps, double ratio) {
	}

	static Result run(boolean slow, BeatTracker t, float[] pcm, Songs.Grid grid, double from, double settle) {
		return run(slow, t, pcm, grid, from, settle, -1);
	}

	/** told = moment the player says that the place in the song changed, -1 = never. */
	static Result run(boolean slow, BeatTracker t, float[] pcm, Songs.Grid grid, double from, double settle, double told) {
		double lastBad = from, worst = 0, sum = 0, wrong = 0, ratio = 0, before = Double.NaN, beforeAt = 0;
		int n = 0, jumps = 0;
		for (int i = 0; i < pcm.length; i++) {
			if (told > 0 && i == (int) (told * Songs.RATE)) t.reset();
			if (!t.add(pcm[i])) continue;
			double now = (double) i / Songs.RATE;
			if (now < from) continue;
			double per = 0.02 / (grid.beat(now + 0.01) - grid.beat(now - 0.01));
			boolean known = t.bpm() > 0;
			double off = Double.NaN, bad = 1;
			if (known) {
				double at = grid.beat(now + t.lastBeat()), r = t.bpm() * per / 60;
				off = (at - Math.rint(at)) * per;
				boolean tempo = Math.abs(r - 1) < 0.015 || Math.abs(r - 0.5) < 0.008 && 60 / per > 135 || slow && Math.abs(r - 2) < 0.03; // very fast songs may be felt at half speed, half time drums at double
				bad = tempo ? Math.abs(off) : 1;
				if (now > from + settle) ratio = r;
				if (!Double.isNaN(before)) {
					double move = (now + t.lastBeat() - before) / t.periodSeconds();
					if (Math.abs(move - Math.rint(move)) * t.periodSeconds() > 0.03) jumps++;
				}
				before = now + t.lastBeat();
			} else before = Double.NaN;
			if (bad > 0.03) lastBad = now;
			if (now > from + settle) {
				n++;
				if (bad > 0.03) wrong++;
				if (bad < 1) {
					worst = Math.max(worst, bad);
					sum += bad;
				}
			}
		}
		return new Result(lastBad - from, worst * 1000, sum / n * 1000, 100 * wrong / n, jumps, ratio);
	}

	static int bad, all;

	static void row(String name, Result r) {
		all++;
		boolean ok = r.wrong == 0 && r.found <= 8;
		if (!ok) bad++;
		if (!ok || !Boolean.getBoolean("short")) System.out.printf(Locale.ROOT, "%-34s right after %5.1f s  worst %4.0f ms  mean %4.1f ms  wrong %5.1f %%  jumps %2d  tempo x%.2f %s%n", name, r.found, r.worst, r.mean, r.wrong, r.jumps, r.ratio, ok ? "" : "<<<");
	}

	static float[] join(float[]... parts) {
		int n = 0;
		for (float[] p : parts) n += p.length;
		float[] out = new float[n];
		n = 0;
		for (float[] p : parts) {
			System.arraycopy(p, 0, out, n, p.length);
			n += p.length;
		}
		return out;
	}

	private record Job(String name, java.util.function.Supplier<Result> run) {
	}

	private static final java.util.List<Job> JOBS = new java.util.ArrayList<>();

	private static void row(String name, java.util.function.Supplier<Result> r) {
		JOBS.add(new Job(name, r));
	}

	static void measure() {
		bad = all = 0;
		var out = JOBS.parallelStream().map(j -> j.run.get()).toList();
		for (int i = 0; i < out.size(); i++) row(JOBS.get(i).name, out.get(i));
		double[] found = out.stream().mapToDouble(Result::found).sorted().toArray(), mean = out.stream().mapToDouble(Result::mean).sorted().toArray();
		System.out.printf(Locale.ROOT, "%d of %d not good, right after %.1f s (middle), %.1f s (95 %%), %.1f s (worst), off by %.1f ms (middle), %.1f ms (95 %%), jumps %d%n", bad, all, found[found.length / 2], found[found.length * 95 / 100], found[found.length - 1], mean[mean.length / 2], mean[mean.length * 95 / 100], out.stream().mapToInt(Result::jumps).sum());
	}

	public static void main(String[] a) {
		for (Songs.Kind k : Songs.Kind.values()) for (double bpm : new double[]{70, 84.3, 97, 110, 124, 128, 140, 152.5, 166, 174, 180}) {
			Songs.Grid g = Songs.steady(bpm, 0.137);
			row(k + " " + bpm, () -> run(k == Songs.Kind.TRAP && bpm < 86, new BeatTracker(), Songs.render(k, g, 24, t -> 1, k == Songs.Kind.CLICK ? 0 : 0.004, 0.7f, (long) (bpm * 7)), g, 0, 8));
		}
		for (Songs.Kind k : new Songs.Kind[]{Songs.Kind.HOUSE, Songs.Kind.ROCK, Songs.Kind.HIPHOP, Songs.Kind.BREAKS}) for (double bpm : new double[]{88, 126, 172}) {
			Songs.Grid g = Songs.steady(bpm, 0.21);
			row("quiet start, " + k + " " + bpm, () -> run(false, new BeatTracker(), Songs.render(k, g, 34, t -> t < 12 ? 0 : 1, 0.003, 0.5f, 3), g, 12, 8));
			// tempo changes in the middle, first a small step, then another song's tempo
			for (double to : new double[]{1.06, 0.8}) {
				double change = 14, atChange = g.beat(change);
				Songs.Grid h = t -> t < change ? g.beat(t) : atChange + (t - change) * bpm * to / 60;
				row("tempo x" + to + ", " + k + " " + bpm, () -> run(false, new BeatTracker(), Songs.render(k, h, 34, t -> 1, 0.003, 0.7f, 4), h, change, 8));
			}
			Songs.Grid drift = t -> (t - 0.2) * bpm / 60 * (1 + 0.0004 * t); // a live band gets faster
			row("drift, " + k + " " + bpm, () -> run(false, new BeatTracker(), Songs.render(k, drift, 40, t -> 1, 0.006, 0.7f, 5), drift, 0, 8));
			// pause of 3 s, then the song goes on; skip: other place of the song at once
			float[] song = Songs.render(k, g, 40, t -> 1, 0.003, 0.7f, 6);
			int cut = 15 * Songs.RATE;
			for (double hole : new double[]{3, 0.4, 0}) {
				double jump = hole == 0 ? 0.77 : 0;
				float[] pcm = join(java.util.Arrays.copyOf(song, cut), new float[(int) (hole * Songs.RATE)], java.util.Arrays.copyOfRange(song, cut + (int) (jump * Songs.RATE), song.length));
				double back = 15 + hole, shift = jump - hole;
				Songs.Grid h = t -> g.beat(t < 15 ? t : t + shift);
				row((hole == 0 ? "skip, " : "pause " + hole + " s, ") + k + " " + bpm, () -> run(false, new BeatTracker(), pcm, h, back, 8));
				row("told, " + (hole == 0 ? "skip, " : "pause " + hole + " s, ") + k + " " + bpm, () -> run(false, new BeatTracker(), pcm, h, back, 4.5, back + 0.3));
			}
		}
		// songs with drums thrown together by chance, never seen while tuning
		for (int i = 0; i < Integer.getInteger("random", 60); i++) {
			long seed = Long.getLong("seed", 1000) + i;
			double bpm = 70 + 110 * new java.util.Random(seed * 7919L * 7919L).nextDouble();
			Songs.Grid g = Songs.steady(bpm, 0.3);
			row("random " + seed + " " + Math.round(bpm * 10) / 10.0, () -> run(false, new BeatTracker(), Songs.render(Songs.Kind.RANDOM, g, 24, t -> 1, 0.005, 0.7f, seed), g, 0, 8));
		}
		measure();
	}
}
