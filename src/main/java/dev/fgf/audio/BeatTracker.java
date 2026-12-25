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
	/** 0 = no steady beat found. */
	public float confidence;
	public float loud, bass, treble;
	private int silent;
	/** 1 while hits really land on the beat, 0 in a break without drums. The clock keeps running meanwhile. */
	public float punch;
	private final float[] hits = new float[KEEP], raw = new float[N / 2];
	private float hitPeak;
	/** Peak below about 400 Hz per step and how much it rises, in real strength and without the delay of the spectrum. Tells the kick from a bass between the beats. */
	private final float[] level = new float[KEEP], rise = new float[KEEP];
	/** New energy between 1 and 4.5 kHz: the click of a kick and the body of a snare, hardly any hats. */
	private final float[] snap = new float[KEEP];
	/** Weights of the bar, the snap, the kick level and its attack. Found by measuring many rhythms. */
	private static final double TIE = 1.08;
	private static final double[] W = {0.28, 2, 0.87, 2, 0.83, 0, 0.06, 0.67, 1.8};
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

	public void reset() {
		java.util.Arrays.fill(flux, 0);
		java.util.Arrays.fill(last, 0);
		period = candidate = 0;
		confidence = punch = hitPeak = 0;
		agree = 0;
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
		loud += (Math.min(1, energy * gain) - loud) * 0.15f;
		lowMean += (low - lowMean) * 0.03f;
		bass += (Math.clamp(0.35f * low + 2.2f * (low - lowMean), 0, 1) - bass) * 0.4f;
		treble += (high - treble) * 0.3f;
		if (frames > 3 * FPS && frames % 25 == 0 && silent < 50) track();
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

	private void track() {
		// slight blur, so a beat a few ms off still counts
		for (long i = Math.max(1, frames - KEEP + 1); i < frames - 1; i++) work[(int) (i & KEEP - 1)] =
				0.25f * flux[(int) (i - 1 & KEEP - 1)] + 0.5f * flux[(int) (i & KEEP - 1)] + 0.25f * flux[(int) (i + 1 & KEEP - 1)];
		work[(int) (frames - 1 & KEEP - 1)] = flux[(int) (frames - 1 & KEEP - 1)];
		int len = (int) Math.min(frames - 1, KEEP - 8);
		// coarse spacing: autocorrelation with its multiples, preferring common tempos
		double best = 0, bestLag = 0;
		int from = (int) (60 * FPS / 190), to = (int) (60 * FPS / 65);
		for (int lag = from; lag <= to; lag++) {
			double octaves = Math.log(60 * FPS / lag / 122) / Math.log(2), s = corr(lag, len) + W[0] * corr(2 * lag, len) + W[1] * near(4 * lag, 1, len) + W[2] * near(8 * lag, 3, len); // music repeats after a bar, a wrong pulse does not
			s *= Math.exp(-0.5 * octaves * octaves / (W[8] * W[8]));
			if (period > 0 && Math.abs(lag - period) < 0.04 * period) s *= 1.12; // do not jump without reason
			if (s > best) {
				best = s;
				bestLag = lag;
			}
		}
		if (best <= 0) {
			confidence *= 0.7f;
			return;
		}
		// fine spacing and position together: the pulse train that collects most onsets
		double top = -1, topP = 0, topPhase = 0, sum = 0;
		int count = 0;
		for (double p = bestLag - 1.2; p <= bestLag + 1.2; p += 0.06) {
			for (double ph = 0; ph < p; ph += 0.5) {
				double s = train(p, ph, len);
				sum += s;
				count++;
				if (s > top) {
					top = s;
					topP = p;
					topPhase = ph;
				}
			}
		}
		for (double d = 0.25; d > 0.02; d /= 2) for (int k = -1; k <= 1; k++) for (int j = -1; j <= 1; j++) {
			double s = train(topP + k * d * 0.12, topPhase + j * d, len);
			if (s > top) {
				top = s;
				topP += k * d * 0.12;
				topPhase += j * d;
			}
		}
		if (60 * FPS / topP < 105 && twice(topP, topPhase, len)) topP /= 2;
		double contrast = top / Math.max(1e-9, sum / count);
		topPhase = kick(topP, topPhase % topP, len);
		float sure = (float) Math.clamp((contrast - 1.8) / 1.8, 0, 1);
		confidence += (sure - confidence) * 0.35f;
		double at = frames - 1 - topPhase;
		if (period == 0) {
			if (sure > 0.2f && Math.abs(topP - candidate) < 0.03 * topP && ++agree >= 4) {
				period = topP;
				beatAt = at;
			}
			candidate = topP;
			return;
		}
		double off = (at - beatAt) / topP;
		off = (off - Math.rint(off)) * topP;
		if (Math.abs(topP - period) < 0.03 * period && Math.abs(off) < 0.14 * period) { // same clock, correct it gently
			beatAt = at - off * 0.65;
			period += (topP - period) * 0.35;
			agree = 0;
		} else if (Math.abs(topP - candidate) < 0.03 * topP && sure > 0.15f) {
			if (++agree >= (punch > 0 ? 3 : 14)) { // a new song or a real change, a break without drums is neither
				period = topP;
				beatAt = at;
				agree = 0;
			}
		} else agree = 0;
		candidate = topP;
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

	/** The loudest moment shortly after this position. */
	private static double after(double[] level, double phase) {
		double top = 0;
		for (int i = -1; i <= 5; i++) top = Math.max(top, level[Math.floorMod((int) Math.round(phase) - i, level.length)]);
		return top;
	}

	/** How loud the lows are at this place in at least three of four beats. */
	private double always(double p, double phase, int len) {
		double[] v = new double[12];
		int n = 0;
		for (double pos = frames - 1 - phase; pos - 1 > frames - len && n < v.length; pos -= p) {
			double top = 0;
			for (long i = Math.round(pos) - 1; i <= Math.min(frames - 1, Math.round(pos) + 5); i++) top = Math.max(top, level[(int) (i & KEEP - 1)]);
			v[n++] = top;
		}
		if (n < 4) return 0;
		java.util.Arrays.sort(v, 0, n);
		return v[n / 4];
	}

	/** The loudest place of a folded beat, everything else is compared with it. */
	private static double top(double[] of) {
		double t = 1e-9;
		for (double v : of) t = Math.max(t, v);
		return t;
	}

	/**
	 * Which of the four places inside the beat is the beat? A bass or a syncopated kick can be louder there, but only the real beat has
	 * kick, click and snare together.
	 */
	private double kick(double p, double phase, int len) {
		double[] l = fold(level, p, len), r = fold(rise, p, len), c = fold(snap, p, len);
		double tl = top(l), tr = top(r), tc = top(c), best = 0, found = phase, before = period == 0 ? -1 : ((frames - 1 - beatAt) % p + p) % p;
		// a kick on every beat: then only strength counts, whatever a sharp bass does between the beats
		double strong = 0, second = 0, floor = phase;
		for (int q = 0; q < 4; q++) {
			double at = (phase + q * p / 4) % p, s = always(p, at, len);
			if (s > strong) {
				second = strong;
				strong = s;
				floor = at;
			} else second = Math.max(second, s);
		}
		boolean every = strong > 0.8 * tl && strong > TIE * second; // when it is close, click and snare decide
		for (int q = 0; q < 4 && !every; q++) {
			double at = (phase + q * p / 4) % p, s = W[3] * Math.pow(after(l, at) / tl, W[7]) + W[4] * after(c, at) / tc + W[5] * after(r, at) / tr + W[6] * train(p, at, len) / Math.max(1e-9, train(p, phase, len));
			if (before >= 0) {
				double off = Math.abs(at - before);
				if (Math.min(off, p - off) < 0.12 * p) s *= 1.08; // stay when it is a close call
			}
			if (s > best) {
				best = s;
				found = at;
			}
		}
		phase = every ? floor : found;
		// the exact place is where the level rises, rumble after the kick pulls the spectrum late
		double sum = 0, at = 0;
		int n = l.length, mid = (int) Math.round(phase), top = mid;
		for (int i = mid - 5; i <= mid + 6; i++) if (r[Math.floorMod(i, n)] > r[Math.floorMod(top, n)]) top = i;
		for (int i = top - 1; i <= top + 1; i++) {
			sum += r[Math.floorMod(i, n)];
			at += i * r[Math.floorMod(i, n)];
		}
		return sum < 1e-6 ? phase : ((at / sum) % p + p) % p;
	}

	/** Fast techno looks like half its tempo. If a kick just as strong sits in the middle, every kick is a beat. */
	private boolean twice(double p, double phase, int len) {
		double[] l = fold(level, p, len), r = fold(rise, p, len);
		double other = (phase + p / 2) % p, a = after(l, phase), b = after(l, other), c = after(r, phase), d = after(r, other);
		return Math.min(a, b) > 0.75 * Math.max(a, b) && Math.min(c, d) > 0.6 * Math.max(c, d);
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
