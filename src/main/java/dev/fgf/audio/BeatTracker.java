package dev.fgf.audio;

/**
 * Finds the beat in live sound. Works in three steps: how much new energy starts every 10 ms (spectral flux),
 * which pulse spacing explains the last seconds best, and where that pulse sits right now. The result is a clock
 * that knows the next beat before it sounds, so animations land on it instead of behind it.
 * Pure calculation without Windows or Minecraft, single writer thread.
 */
public final class BeatTracker {
	public static final int RATE = 44100, HOP = 441, BANDS = 48;
	private static final int N = 2048, KEEP = 1024; // frames of 10 ms kept, about 10 s
	private static final double FPS = (double) RATE / HOP;
	private final float[] ring = new float[N], window = new float[N], re = new float[N], im = new float[N];
	private final float[] last = new float[N / 2], flux = new float[KEEP], work = new float[KEEP];
	private final int[] bandFrom = new int[BANDS + 1];
	public final float[] bands = new float[BANDS];
	private int write, sinceHop;
	private long frames; // hops done
	private float mean, peak = 0.0004f, lowMean;
	private double period, beatAt; // in hops; beatAt = position of some recent beat
	private double candidate;
	private int agree;
	/** Older sound belongs to another song or place. */
	private long since;
	/** Spacing before the pause, 0 = none. */
	private double guess;
	/** 0 = no steady beat found. */
	public float confidence;
	public float loud, bass, treble;
	/** Somebody sings: a held tone between 300 and 3000 Hz. Short drum hits do not count. */
	public boolean voice = true;
	private final float[] mids = new float[15], sorted = new float[15];
	private float midPeak;
	private int silent;
	/** 1 while hits really land on the beat, 0 in a break without drums. The clock keeps running meanwhile. */
	public float punch;
	private final float[] hits = new float[KEEP], raw = new float[N / 2];
	private float hitPeak;
	/** Peak below about 400 Hz per step and how much it rises, in real strength and without the delay of the spectrum. Tells the kick from a bass between the beats. */
	private final float[] level = new float[KEEP], rise = new float[KEEP];
	/** New energy between 1 and 4.5 kHz: the click of a kick and the body of a snare, hardly any hats. */
	private final float[] snap = new float[KEEP];
	private float low1, low2, lowTop, lowBefore, lowBefore2;
	private long checked;

	public BeatTracker() {
		for (int i = 0; i < N; i++) window[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / N));
		for (int i = 0; i <= BANDS; i++) bandFrom[i] = Math.max(i + 1, (int) Math.round(40 * Math.pow(16000 / 40.0, (double) i / BANDS) * N / RATE));
	}

	/** Beats per minute, 0 if unknown. */
	public double bpm() {
		return period == 0 ? 0 : 60 * FPS / period;
	}

	/** Seconds between beats. */
	public double periodSeconds() {
		return period / FPS;
	}

	/** Time of the last beat relative to the newest sample, in seconds, always in (-period, 0]. */
	public double lastBeat() {
		if (period == 0) return 0;
		double ago = (frames - 1 - beatAt) % period;
		return -(ago < 0 ? ago + period : ago) / FPS - (double) sinceHop / RATE;
	}

	/** The sound begins anew after a pause, a jump or a new song: nothing heard before counts, only the tempo is remembered as a guess. */
	public void reset() {
		if (period > 0) guess = period;
		java.util.Arrays.fill(last, 0);
		since = frames;
		period = candidate = 0;
		confidence = punch = hitPeak = 0;
		agree = differs = 0;
	}

	/** One mono sample, -1..1. Returns true when a 10 ms step was finished and the public values changed. */
	public boolean add(float sample) {
		ring[write] = sample;
		low1 += (sample - low1) * 0.0555f; // two soft filters, about 400 Hz
		low2 += (low1 - low2) * 0.0555f;
		lowTop = Math.max(lowTop, Math.abs(low2));
		write = write + 1 & N - 1;
		if (++sinceHop < HOP) return false;
		sinceHop = 0;
		step();
		return true;
	}

	private void step() {
		float energy = 0;
		for (int i = 0; i < N; i++) {
			float s = ring[write + i & N - 1];
			re[i] = s * window[i];
			im[i] = 0;
			if (i >= N - HOP) energy += s * s;
		}
		energy = (float) Math.sqrt(energy / HOP);
		peak = Math.max(energy, Math.max(0.0004f, peak * 0.9985f)); // follows the volume of the player over about 5 s
		boolean quiet = energy < 0.0002f;
		silent = quiet ? silent + 1 : 0;
		if (silent == 150) reset(); // paused
		fft(re, im);
		float f = 0, lowFlux = 0, kick = 0, body = 0, gain = 1 / peak;
		int lowEnd = 150 * N / RATE;
		for (int i = 1; i < N / 2; i++) {
			float plain = (float) Math.sqrt(re[i] * re[i] + im[i] * im[i]), mag = (float) Math.log1p(4 * gain * plain / 32);
			if (i <= lowEnd) { // the real strength of a kick, not levelled: in a break the levelling would turn hats into hits
				kick += Math.max(0, plain - raw[i]);
				raw[i] = plain;
			} else if (i >= 1000 * N / RATE && i < 4500 * N / RATE) {
				body += Math.max(0, plain - raw[i]);
				raw[i] = plain;
			}
			float d = mag - last[i];
			last[i] = mag;
			if (d > 0) {
				if (i <= lowEnd) lowFlux += d;
				else if (i < 8000 * N / RATE) f += d;
			}
		}
		float v = f / (8000f * N / RATE) + 1.4f * lowFlux / lowEnd; // kick and snare count more than hats
		mean += (v - mean) * 0.02f;
		flux[(int) (frames & KEEP - 1)] = quiet ? 0 : Math.max(0, v - mean);
		hits[(int) (frames & KEEP - 1)] = quiet ? 0 : kick;
		snap[(int) (frames & KEEP - 1)] = quiet ? 0 : body;
		hitPeak = Math.max(kick, hitPeak * 0.9997f);
		level[(int) (frames & KEEP - 1)] = quiet ? 0 : lowTop;
		rise[(int) (frames & KEEP - 1)] = quiet ? 0 : Math.max(0, lowTop - Math.max(lowBefore, lowBefore2));
		lowBefore2 = lowBefore;
		lowBefore = lowTop;
		lowTop = 0;
		frames++;
		drums(kick);
		float low = 0, high = 0;
		for (int b = 0; b < BANDS; b++) {
			float m = 0;
			int to = Math.max(bandFrom[b] + 1, bandFrom[b + 1]);
			for (int i = bandFrom[b]; i < to; i++) m = Math.max(m, last[i]);
			float target = Math.min(1, m * (0.24f + 0.009f * b));
			bands[b] += (target - bands[b]) * (target > bands[b] ? 0.6f : 0.12f);
			if (b < 10) low += target / 10;
			if (b > 32) high += target / (BANDS - 33);
		}
		float mid = 0;
		for (int i = 300 * N / RATE; i < 3000 * N / RATE; i++) mid += last[i];
		mids[(int) (frames % mids.length)] = mid;
		System.arraycopy(mids, 0, sorted, 0, mids.length);
		java.util.Arrays.sort(sorted);
		float held = sorted[mids.length / 2];
		midPeak = Math.max(held, midPeak * 0.999f);
		voice = quiet || held > 0.6f * midPeak;
		loud += (Math.min(1, energy * gain) - loud) * 0.15f;
		lowMean += (low - lowMean) * 0.03f;
		bass += (Math.clamp(0.35f * low + 2.2f * (low - lowMean), 0, 1) - bass) * 0.4f;
		treble += (high - treble) * 0.3f;
		if (frames - since > (guess > 0 ? 1.8 : 3) * FPS && frames % 25 == 0 && silent < 50) track();
	}

	/** Looks at the last expected beat: was there a hit? */
	private void drums(float now) {
		if (period == 0) {
			punch = 0;
			return;
		}
		if (punch == 0 && now > 0.6f * hitPeak) punch = 1; // the drums are back
		double ago = (frames - 1 - beatAt) % period;
		if (ago < 0) ago += period;
		long beat = Math.round(frames - 1 - ago);
		if (ago < 7 || beat - checked < period / 2) return;
		checked = beat;
		float best = 0;
		for (long i = Math.max(0, beat - 7); i <= beat + 7 && i < frames; i++) best = Math.max(best, hits[(int) (i & KEEP - 1)]);
		punch = best > 0.32f * hitPeak ? 1 : 0;
	}

	private float at(double pos) {
		if (pos < frames - KEEP + 1 || pos < 0 || pos > frames - 1) return 0;
		int i = (int) Math.floor(pos);
		float t = (float) (pos - i), a = work[i & KEEP - 1], b = work[i + 1 & KEEP - 1];
		return a + (b - a) * t;
	}

	/** One idea of the beat: spacing, place of the newest beat in steps before now, how well it explains the music. */
	private record Idea(double p, double phase, double score, double contrast) {
	}

	/**
	 * What drums do in a bar of 16 steps: kick, then snare. A tempo and a place are right when the sound looks like one of these, a wrong
	 * tempo or a wrong place looks like none.
	 */
	private static final double[][] BARS = {
			bar("K...K...K...K...", "....S.......S..."), bar("K.......K.......", "....S.......S..."), bar("K.......K.k.....", "....S.......S..."),
			bar("K.....k...K.....", "....S.......S..."), bar("K.........K.....", "....S.......S..."), bar("K..k..k.K..k..k.", "....S.......S..."),
			bar("K......k....k...", "....S.......S..."), bar("K.........k.....", "........S......."), bar("K.....k.........", "........S......."),
			bar("K...K...K...K...", "...S..S....S..S."), bar("K...K...K...K...", "................"), bar("K.k.....K.k.....", "....S.......S...")};

	private static double[] bar(String kick, String snare) {
		double[] v = new double[32];
		for (int i = 0; i < 16; i++) {
			v[i] = kick.charAt(i) == 'K' ? 1 : kick.charAt(i) == 'k' ? 0.6 : 0;
			v[16 + i] = snare.charAt(i) == 'S' ? 1 : 0.25 * v[i]; // a kick clicks too
		}
		level(v, 0, 16);
		level(v, 16, 32);
		return v;
	}

	/** Mean 0, length 1: only the shape counts. */
	private static void level(double[] v, int from, int to) {
		double mean = 0, sum = 1e-12;
		for (int i = from; i < to; i++) mean += v[i] / (to - from);
		for (int i = from; i < to; i++) sum += (v[i] -= mean) * v[i];
		sum = Math.sqrt(sum);
		for (int i = from; i < to; i++) v[i] /= sum;
	}

	/** The sixteen steps of the last bars, newest count most. phase = steps from the newest beat to now. */
	private double[] steps(float[] of, double p, double phase, int len) {
		double[] v = new double[16];
		double[] w = new double[16];
		int k = 0;
		for (double pos = frames - 1 - phase + 0.75 * p; pos - 3 > frames - len; pos -= p / 4, k++) {
			if (pos > frames - 2) continue;
			double top = 0, weight = Math.pow(0.98, k / 4.0);
			for (long i = Math.round(pos) - 2; i <= Math.round(pos) + 2 && i < frames; i++) top = Math.max(top, of[(int) (i & KEEP - 1)]);
			int step = Math.floorMod(3 - k, 16);
			v[step] += weight * top;
			w[step] += weight;
		}
		for (int i = 0; i < 16; i++) if (w[i] > 0) v[i] /= w[i];
		return v;
	}

	/** What speaks for an idea, each about 0..1. Weights fitted with thousands of made songs of known tempo, see BeatBench. */
	static final double[] W = {3.4, 2.46, -3.26, 1.91, -0.0884, -1.6, -2.14, 4.74, 0.197, 2.25, 1.32, 9.27, 5.17, 1.14, 0.301, 1.28, -3.66, 23.9, 0.407, -5.04, -1.78, 2.34, 0.275, 0.0977, -2.48, 6.24, -3.78};
	private static final double STAY = 1.5;
	static java.util.function.BiConsumer<double[], double[]> spy; // the bench reads along

	private double[] features(double p, double phase, int len, double same) {
		double[] kick = steps(rise, p, phase, len), snare = steps(snap, p, phase, len), all = steps(work, p, phase, len), v = new double[32];
		double tk = top(kick), ts = top(snare);
		for (int i = 0; i < 16; i++) {
			v[i] = kick[i] / tk * (0.5 + 0.5 * Math.min(1, 2.5 * snare[i] / ts)); // a bass has no click
			v[16 + i] = snare[i] / ts;
		}
		double[] x = new double[W.length];
		share(kick, x, 0);
		share(snare, x, 3);
		share(all, x, 6);
		double[] k = kick.clone(), s = snare.clone();
		double sk = 1e-9, ss = 1e-9;
		for (int i = 0; i < 16; i += 4) {
			sk += k[i];
			ss += s[i];
		}
		x[9] = Math.abs(k[0] + k[8] - k[4] - k[12]) / sk; // kick and snare take turns
		x[10] = Math.abs(s[0] + s[8] - s[4] - s[12]) / ss;
		level(v, 0, 16);
		level(v, 16, 32);
		double best = -1;
		for (double[] bar : BARS) for (int turn = 0; turn < 16; turn += 4) {
			double a = 0;
			for (int i = 0; i < 16; i++) a += bar[i] * v[i + turn & 15] + bar[16 + i] * v[16 + (i + turn & 15)];
			best = Math.max(best, a / 2);
		}
		x[11] = best;
		x[12] = corr((int) Math.round(p), len) / same;
		x[13] = near((int) Math.round(2 * p), 1, len) / same;
		x[14] = near((int) Math.round(4 * p), 2, len) / same;
		double octaves = Math.log(60 * FPS / p / 115) / Math.log(2);
		x[15] = octaves;
		x[16] = octaves * octaves;
		double in = 0, total = 1e-9, wide = 0;
		int n = 0;
		for (long i = frames - len + 1; i < frames; i++) { // how much of all onsets falls on sixteenths
			double at = (frames - 1 - phase - i) / (p / 4), e = work[(int) (i & KEEP - 1)];
			boolean on = Math.abs(at - Math.rint(at)) * p / 4 <= 2;
			total += e;
			n++;
			if (on) {
				in += e;
				wide++;
			}
		}
		x[17] = in / total - wide / n;
		double[] loud = steps(level, p, phase, len);
		low(loud, x, 18); // the same strength on every beat, and between them: a kick there means twice the tempo
		low(kick, x, 21);
		low(snare, x, 24);
		return x;
	}

	/** The weakest of the four beats, the weakest place between two beats and the strongest there, all against the strongest of all. */
	private static void low(double[] of, double[] x, int to) {
		double t = top(of);
		x[to] = Math.min(Math.min(of[0], of[4]), Math.min(of[8], of[12])) / t;
		x[to + 1] = Math.min(Math.min(of[2], of[6]), Math.min(of[10], of[14])) / t;
		x[to + 2] = Math.max(Math.max(of[2], of[6]), Math.max(of[10], of[14])) / t;
	}

	/** Share on the beat, between two beats and on the odd sixteenths. */
	private static void share(double[] of, double[] x, int to) {
		double sum = 1e-9;
		for (int i = 0; i < 16; i++) {
			sum += of[i];
			x[to + (i % 4 == 0 ? 0 : i % 2 == 0 ? 1 : 2)] += of[i];
		}
		for (int i = 0; i < 3; i++) x[to + i] /= sum;
	}

	private double score(double p, double phase, int len, double same) {
		double[] x = features(p, phase, len, same);
		double s = 0;
		for (int i = 0; i < x.length; i++) s += W[i] * x[i];
		if (spy != null) spy.accept(new double[]{p / FPS, -phase / FPS}, x);
		if (guess > 0 && Math.abs(p - guess) < 0.02 * p) s += STAY;
		if (period > 0 && Math.abs(p - period) < 0.03 * period) {
			double away = Math.abs(phase - ((frames - 1 - beatAt) % p + p) % p);
			if (Math.min(away, p - away) < 0.12 * p) s += STAY;
		}
		return s;
	}

	/** Finest spacing and place of the pulse near a rough spacing. {spacing, place, strength, average strength} */
	private double[] fine(double rough, int len) {
		double top = -1, topP = rough, topPhase = 0, sum = 0;
		int count = 0;
		for (double p = rough * 0.985; p <= rough * 1.015; p += Math.max(0.05, 0.0014 * rough)) for (double ph = 0; ph < p; ph += 1) {
			double s = train(p, ph, len);
			sum += s;
			count++;
			if (s > top) {
				top = s;
				topP = p;
				topPhase = ph;
			}
		}
		for (double d = 0.5; d > 0.02; d /= 2) for (int k = -1; k <= 1; k++) for (int j = -1; j <= 1; j++) {
			double s = train(topP + k * d * 0.12, topPhase + j * d, len);
			if (s > top) {
				top = s;
				topP += k * d * 0.12;
				topPhase += j * d;
			}
		}
		return new double[]{topP, (topPhase % topP + topP) % topP, top, sum / count};
	}

	/** The best explanation of the last len steps. */
	private Idea think(int len) {
		int from = (int) (60 * FPS / 195), to = (int) (60 * FPS / 62);
		double[] c = new double[to + 2];
		for (int lag = from - 1; lag <= to + 1; lag++) c[lag] = corr(lag, len) + 0.5 * near(2 * lag, 1, len) + 0.5 * near(4 * lag, 2, len);
		java.util.List<Double> rough = new java.util.ArrayList<>();
		for (int n = 0; n < 5; n++) { // the strongest spacings and what they are double or half of
			int best = 0;
			for (int lag = from; lag <= to; lag++) if (c[lag] > 0 && c[lag] >= c[lag - 1] && c[lag] >= c[lag + 1] && (best == 0 || c[lag] > c[best])) {
				boolean known = false;
				for (double r : rough) known |= Math.abs(r / lag - 1) < 0.03;
				if (!known) best = lag;
			}
			if (best == 0) break;
			for (double f : new double[]{1, 0.5, 2, 0.75, 1.5, 4 / 3.0, 2 / 3.0}) {
				double lag = best * f;
				boolean known = lag < from || lag > to;
				for (double r : rough) known |= Math.abs(r / lag - 1) < 0.03;
				if (!known) rough.add(lag);
			}
		}
		Idea best = null;
		double same = Math.max(1e-9, corr(0, len));
		for (double r : rough) {
			double[] f = fine(r, len);
			for (int q = 0; q < 4; q++) {
				double at = (f[1] + q * f[0] / 4) % f[0], s = score(f[0], at, len, same);
				if (best == null || s > best.score) best = new Idea(f[0], at, s, f[2] / Math.max(1e-9, f[3]));
			}
		}
		return best;
	}

	/** True when the last seconds clearly play another beat than the clock, seen several times in a row. Then the older sound only disturbs. */
	private boolean changed(int len) {
		int near = (int) (3.6 * FPS);
		if (period == 0 || punch == 0 || len < 1.4 * near) return false;
		Idea now = think(near);
		if (now == null || now.contrast < 2.2) return false;
		double off = (frames - 1 - now.phase - beatAt) / period, same = Math.max(1e-9, corr(0, near));
		boolean other = Math.abs(now.p - period) > 0.03 * period || Math.abs(off - Math.rint(off)) > 0.12;
		double here = other ? score(period, ((frames - 1 - beatAt) % period + period) % period, near, same) - STAY : 0;
		boolean again = Math.abs(now.p - otherP) < 0.03 * now.p;
		otherP = now.p;
		differs = other && again && now.score > here + CLEAR ? differs + 1 : 0;
		if (differs < 4) return false;
		differs = 0;
		since = frames - near;
		return true;
	}

	private static final double CLEAR = 2;
	private double otherP;
	private int differs;

	private void track() {
		// slight blur, so a beat a few ms off still counts
		for (long i = Math.max(1, frames - KEEP + 1); i < frames - 1; i++) work[(int) (i & KEEP - 1)] =
				0.25f * flux[(int) (i - 1 & KEEP - 1)] + 0.5f * flux[(int) (i & KEEP - 1)] + 0.25f * flux[(int) (i + 1 & KEEP - 1)];
		work[(int) (frames - 1 & KEEP - 1)] = flux[(int) (frames - 1 & KEEP - 1)];
		int len = (int) Math.min(frames - since - 1, KEEP - 8);
		if (changed(len)) len = (int) (frames - since - 1);
		Idea now = think(len);
		if (now == null) {
			confidence *= 0.7f;
			return;
		}
		double p = now.p, phase = exact(p, now.phase, len);
		float sure = (float) Math.clamp((now.contrast - 1.8) / 1.8, 0, 1);
		confidence += (sure - confidence) * 0.35f;
		double at = frames - 1 - phase;
		if (period == 0) {
			boolean old = guess > 0 && Math.abs(p - guess) < 0.02 * p; // the song goes on
			if (!old && frames - since < 3 * FPS) return;
			if (sure > 0.2f && Math.abs(p - candidate) < 0.03 * p) agree++;
			else agree = 0;
			if (agree >= (old ? 2 : 3)) {
				period = p;
				guess = 0;
				beatAt = at;
				agree = 0;
			}
			candidate = p;
			return;
		}
		double off = (at - beatAt) / p;
		off = (off - Math.rint(off)) * p;
		if (Math.abs(p - period) < 0.03 * period && Math.abs(off) < 0.12 * period) { // same clock, correct it gently
			beatAt = at - off * 0.65;
			period += (p - period) * 0.35;
			agree = 0;
		} else if (Math.abs(p - candidate) < 0.03 * p && sure > 0.15f) {
			if (++agree >= (punch > 0 ? 3 : 14)) { // a new song or a real change, a break without drums is neither
				period = p;
				beatAt = at;
				agree = 0;
			}
		} else agree = 0;
		candidate = p;
	}

	/** Average of one beat, newest beats count most. Index = steps before the newest one. */
	private double[] fold(float[] of, double p, int len) {
		double[] out = new double[(int) Math.round(p)];
		double w = 0, weight = 1;
		for (double pos = frames - 1; pos - out.length > frames - len; pos -= p, weight *= 0.93) {
			for (int i = 0; i < out.length; i++) out[i] += weight * of[(int) (Math.round(pos - i) & KEEP - 1)];
			w += weight;
		}
		if (w > 0) for (int i = 0; i < out.length; i++) out[i] /= w;
		return out;
	}

	/** The loudest place of a folded beat, everything else is compared with it. */
	private static double top(double[] of) {
		double t = 1e-9;
		for (double v : of) t = Math.max(t, v);
		return t;
	}

	/** The exact place is where the level rises, rumble after the kick pulls the spectrum late. */
	private double exact(double p, double phase, int len) {
		double[] r = fold(rise, p, Math.min(len, (int) (6 * FPS)));
		double sum = 0, at = 0;
		int n = r.length, mid = (int) Math.round(phase), top = mid;
		for (int i = mid - 5; i <= mid + 6; i++) if (r[Math.floorMod(i, n)] > r[Math.floorMod(top, n)]) top = i;
		for (int i = top - 1; i <= top + 1; i++) {
			sum += r[Math.floorMod(i, n)];
			at += i * r[Math.floorMod(i, n)];
		}
		return sum < 1e-6 ? phase : ((at / sum) % p + p) % p;
	}

	/** The multiple of a rounded spacing can be a few steps off. */
	private double near(int lag, int by, int len) {
		double top = 0;
		for (int d = -by; d <= by; d++) top = Math.max(top, corr(lag + d, len));
		return top;
	}

	private double corr(int lag, int len) {
		if (lag >= len) return 0;
		double s = 0;
		for (long i = frames - len + lag; i < frames; i++) s += work[(int) (i & KEEP - 1)] * work[(int) (i - lag & KEEP - 1)];
		return s / (len - lag);
	}

	private double train(double p, double phase, int len) {
		double s = 0, w = 0, weight = 1;
		for (double pos = frames - 1 - phase; pos > frames - len; pos -= p) {
			s += weight * at(pos);
			w += weight;
			weight *= 0.93; // newest beats matter most
		}
		return w == 0 ? 0 : s / w;
	}

	private static void fft(float[] re, float[] im) {
		int n = re.length;
		for (int i = 1, j = 0; i < n; i++) {
			int bit = n >> 1;
			for (; (j & bit) != 0; bit >>= 1) j ^= bit;
			j ^= bit;
			if (i < j) {
				float t = re[i];
				re[i] = re[j];
				re[j] = t;
			}
		}
		for (int len = 2; len <= n; len <<= 1) {
			double a = -2 * Math.PI / len;
			float wr = (float) Math.cos(a), wi = (float) Math.sin(a);
			for (int i = 0; i < n; i += len) {
				float cr = 1, ci = 0;
				for (int k = i, h = i + len / 2; h < i + len; k++, h++) {
					float xr = re[h] * cr - im[h] * ci, xi = re[h] * ci + im[h] * cr;
					re[h] = re[k] - xr;
					im[h] = im[k] - xi;
					re[k] += xr;
					im[k] += xi;
					float t = cr * wr - ci * wi;
					ci = cr * wi + ci * wr;
					cr = t;
				}
			}
		}
	}
}
