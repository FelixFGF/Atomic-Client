package dev.fgf.look;

import java.util.Arrays;

/**
 * A choreography: a loop of keys per channel plus soft waves on top. The curve through the keys carries its speed over
 * from key to key, never overshoots, and two equal keys in a row hold still. Time counts beats for dances and seconds for
 * the rest. {@link Rig} turns the channels into a body.
 * <p>
 * Lengths are pixels of the player model (hips 12, shoulders 22, chin 24, top of the head 32), angles are degrees.
 * Pitch + leans forward, yaw + turns to the right of the dancer, roll + leans to the right. Hands and feet are points:
 * out (away from the middle, on their own side), up from the ground, forward. So both sides are written the same way.
 * No Minecraft classes here, a test runs everything. Nothing allocates after {@link #done()}.
 */
public final class Keys {
	/** Hips: aside, lower or higher than the legs want, forward. Then how they turn, the chest on top of them, and the head. */
	public static final int SX = 0, BEND = 1, SZ = 2, HP = 3, HYAW = 4, HR = 5, CP = 6, CYAW = 7, CR = 8, NOD = 9, LOOK = 10, TILT = 11,
			RH = 12, LH = 15, RF = 18, LF = 21,
			/** Everything turns, everything is lifted off the ground. */
			TURN = 24, AIR = 25,
			/** FLOOR 1 = the hips are HIPS high whatever the legs say, for sitting and lying. */
			FLOOR = 26, HIPS = 27,
			/** 1 = the hand stays at a place on the stage instead of moving with the chest. */
			RSTAGE = 28, LSTAGE = 29,
			/** Toes turned out, shoulders pulled up. */
			RTOE = 30, LTOE = 31, RSHRUG = 32, LSHRUG = 33, N = 34;
	private static final float[] REST = new float[N];

	static {
		System.arraycopy(new float[]{7, 13, 1, 7, 13, 1, 2.2f, 0, 0, 2.2f, 0, 0}, 0, REST, RH, 12);
	}

	public final float len;
	/** True: time counts beats of the music, false: seconds. */
	public final boolean beats;
	private final float[][] t = new float[N][8], v = new float[N][8], m = new float[N][];
	private final int[] n = new int[N];
	private float[] waves = new float[0];
	private float lagArms, lagHead, weight, lead, breath;
	private final float[] foot = {2.2f, 0, 2.2f, 0};
	private boolean ready;
	/** Feet that are meant to glide, the test leaves them alone. */
	public boolean slides;

	private Keys(float len, boolean beats) {
		this.len = len;
		this.beats = beats;
		lagArms = beats ? 0.06f : 0.04f;
		lagHead = beats ? 0.1f : 0.06f;
		breath = 1;
	}

	public static Keys beats(float len) {
		return new Keys(len, true);
	}

	public static Keys secs(float len) {
		return new Keys(len, false);
	}

	// ---- writing ----

	/** The hands follow the body a little later, the head last. */
	public Keys lag(float arms, float head) {
		lagArms = arms;
		lagHead = head;
		return this;
	}

	/** The hips go over the foot that stays on the ground, share 0..1, and they go there "lead" before the other one lifts. */
	public Keys weight(float share, float lead) {
		weight = share;
		this.lead = lead;
		return this;
	}

	/** Strength of the breathing that keeps a held pose alive, 1 = normal. */
	public Keys breath(float b) {
		breath = b;
		return this;
	}

	public Keys slides() {
		slides = true;
		return this;
	}

	private void put(int c, float time, float value) {
		time = (float) (time - Math.floor(time / len + 1e-5) * len);
		if (time < 1e-3f) time = 0;
		for (int i = 0; i < n[c]; i++) if (Math.abs(t[c][i] - time) < 1e-3f) {
			v[c][i] = value; // written again: the later one counts
			return;
		}
		if (n[c] == t[c].length) {
			t[c] = Arrays.copyOf(t[c], n[c] * 2);
			v[c] = Arrays.copyOf(v[c], n[c] * 2);
		}
		t[c][n[c]] = time;
		v[c][n[c]++] = value;
		ready = false;
	}

	/** One channel as time, value pairs. */
	public Keys one(int c, float... k) {
		for (int i = 0; i < k.length; i += 2) put(c, k[i], k[i + 1]);
		return this;
	}

	/** Three channels from c on as time and three values. */
	public Keys tri(int c, float... k) {
		if (k.length % 4 != 0) throw new IllegalArgumentException("time and three values each");
		for (int i = 0; i < k.length; i += 4) for (int j = 0; j < 3; j++) put(c + j, k[i], k[i + 1 + j]);
		return this;
	}

	/** Forgets the keys of three channels between two times, to write that part anew after {@link #mirror()}. */
	public Keys clear(int c, float from, float to) {
		for (int j = c; j < c + 3; j++) {
			int k = 0;
			for (int i = 0; i < n[j]; i++) if (t[j][i] < from || t[j][i] > to) {
				t[j][k] = t[j][i];
				v[j][k++] = v[j][i];
			}
			n[j] = k;
		}
		return this;
	}

	/** Time, aside, bend, forward. */
	public Keys hips(float... k) {
		return tri(SX, k);
	}

	/** Time, pitch, yaw, roll. */
	public Keys hipRot(float... k) {
		return tri(HP, k);
	}

	public Keys chest(float... k) {
		return tri(CP, k);
	}

	public Keys head(float... k) {
		return tri(NOD, k);
	}

	/** Time, out, up, forward. */
	public Keys rh(float... k) {
		return tri(RH, k);
	}

	public Keys lh(float... k) {
		return tri(LH, k);
	}

	public Keys hands(float... k) {
		return tri(RH, k).tri(LH, k);
	}

	/** Where the feet stand at the start: out and forward. */
	public Keys stand(float ro, float rf, float lo, float lf) {
		tri(RF, 0, ro, 0, rf).tri(LF, 0, lo, 0, lf);
		foot[0] = ro;
		foot[1] = rf;
		foot[2] = lo;
		foot[3] = lf;
		return this;
	}

	/** The right foot leaves the ground at a, passes "lift" high, and stands at the new place from b on. */
	public Keys r(float a, float b, float out, float fwd, float lift) {
		return step(RF, 0, a, b, out, fwd, lift);
	}

	public Keys l(float a, float b, float out, float fwd, float lift) {
		return step(LF, 2, a, b, out, fwd, lift);
	}

	private Keys step(int c, int f, float a, float b, float out, float fwd, float lift) {
		float mid = a + (b - a) * 0.5f;
		put(c, a, foot[f]);
		put(c, b, out);
		put(c + 2, a, foot[f + 1]);
		put(c + 2, b, fwd);
		put(c + 1, a, 0);
		put(c + 1, mid, lift);
		put(c + 1, b, 0);
		foot[f] = out;
		foot[f + 1] = fwd;
		return this;
	}

	/** The foot goes out to a point, is there at mid, and comes back to where it stood. */
	public Keys kick(int foot, float a, float mid, float b, float out, float up, float fwd) {
		int f = foot == RF ? 0 : 2;
		return tri(foot, a, this.foot[f], 0, this.foot[f + 1], mid, out, up, fwd, b, this.foot[f], 0, this.foot[f + 1]);
	}

	/** A wave on top of the keys: strongest in the positive direction at "peak", then every "period". */
	public Keys wave(int c, float amp, float period, float peak) {
		return wave(c, amp, period, peak, 0, 0);
	}

	/** The same between two times only, fading in and out over a third of a unit. */
	public Keys wave(int c, float amp, float period, float peak, float from, float to) {
		int i = waves.length;
		waves = Arrays.copyOf(waves, i + 6);
		waves[i] = c;
		waves[i + 1] = amp;
		waves[i + 2] = period;
		waves[i + 3] = peak;
		waves[i + 4] = from;
		waves[i + 5] = to;
		if (to <= from && Math.abs(len / period - Math.rint(len / period)) > 1e-3) throw new IllegalArgumentException("a wave of " + period + " does not close in " + len);
		return this;
	}

	/** Knees give way on every beat. */
	public Keys bounce(float depth, float period) {
		one0(BEND, -depth / 2);
		return wave(BEND, -depth / 2, period, 0);
	}

	private void one0(int c, float value) {
		if (n[c] == 0) put(c, 0, value);
		else for (int i = 0; i < n[c]; i++) v[c][i] += value;
	}

	/** The second half of the loop is the first half in the mirror. Write the first half, call this, then change what should differ. */
	public Keys mirror() {
		float h = len / 2;
		int[] was = n.clone();
		float[][] tt = new float[N][], vv = new float[N][];
		for (int c = 0; c < N; c++) {
			tt[c] = Arrays.copyOf(t[c], was[c]);
			vv[c] = Arrays.copyOf(v[c], was[c]);
		}
		for (int c = 0; c < N; c++) {
			int to = c >= RH && c < LH || c >= RF && c < LF ? c + 3 : c >= LH && c < RF || c >= LF && c < TURN ? c - 3
					: c >= RSTAGE ? RSTAGE + (c - RSTAGE ^ 1) : c;
			float sign = c == SX || c == HYAW || c == HR || c == CYAW || c == CR || c == LOOK || c == TILT || c == TURN ? -1 : 1;
			for (int i = 0; i < was[c]; i++) if (tt[c][i] < h - 1e-3f) put(to, tt[c][i] + h, vv[c][i] * sign);
		}
		return this;
	}

	/** Sorts the keys and works out the speed at each: none at a turning point or a hold, else what the neighbours suggest. */
	public Keys done() {
		for (int c = 0; c < N; c++) {
			int k = n[c];
			for (int i = 1; i < k; i++) for (int j = i; j > 0 && t[c][j - 1] > t[c][j]; j--) {
				float a = t[c][j], b = v[c][j];
				t[c][j] = t[c][j - 1];
				v[c][j] = v[c][j - 1];
				t[c][j - 1] = a;
				v[c][j - 1] = b;
			}
			m[c] = new float[Math.max(1, k)];
			for (int i = 0; i < k && k > 1; i++) {
				int a = (i + k - 1) % k, b = (i + 1) % k;
				float off = c == TURN ? spin() : 0;
				float d0 = t[c][i] - t[c][a] + (i == 0 ? len : 0), d1 = t[c][b] - t[c][i] + (b == 0 ? len : 0);
				float s0 = (v[c][i] - v[c][a] + (i == 0 ? off : 0)) / d0, s1 = (v[c][b] - v[c][i] + (b == 0 ? off : 0)) / d1;
				m[c][i] = s0 * s1 <= 0 ? 0 : 3 * (d0 + d1) / ((2 * d1 + d0) / s0 + (d1 + 2 * d0) / s1);
			}
		}
		ready = true;
		return this;
	}

	/** What the turn adds over one loop: a whole number of turns. */
	private float spin() {
		return n[TURN] < 2 ? 0 : 360 * (float) Math.rint((v[TURN][n[TURN] - 1] - v[TURN][0]) / 360);
	}

	// ---- reading ----

	private float value(int c, double time) {
		int k = n[c];
		double x = time - Math.floor(time / len) * len;
		float sum = 0;
		if (k == 0) sum = REST[c];
		else if (k == 1) sum = v[c][0];
		else {
			int i = k - 1;
			while (i > 0 && t[c][i] > x) i--;
			double at = x;
			if (x < t[c][i]) { // before the first key: the last stretch, over the loop point
				i = k - 1;
				at += len;
			}
			int j = (i + 1) % k;
			double t0 = t[c][i], h = t[c][j] + (j == 0 ? len : 0) - t0, s = (at - t0) / h, s2 = s * s, s3 = s2 * s;
			double v0 = v[c][i], v1 = v[c][j] + (c == TURN && j == 0 ? spin() : 0);
			if (i == k - 1 && at != x && c == TURN) { // the same turn, counted from the start of the loop
				v0 -= spin();
				v1 -= spin();
			}
			sum = (float) ((2 * s3 - 3 * s2 + 1) * v0 + (s3 - 2 * s2 + s) * h * m[c][i] + (3 * s2 - 2 * s3) * v1 + (s3 - s2) * h * m[c][j]);
		}
		for (int i = 0; i < waves.length; i += 6) if (waves[i] == c) {
			float on = 1;
			if (waves[i + 5] > waves[i + 4]) {
				float in = soft((float) (x - waves[i + 4]) * 3), out = soft((waves[i + 5] - (float) x) * 3);
				on = in * out;
				if (on == 0) continue;
			}
			sum += on * waves[i + 1] * (float) Math.cos(2 * Math.PI * (x - waves[i + 3]) / waves[i + 2]);
		}
		return sum;
	}

	private static float soft(float x) {
		x = Math.clamp(x, 0, 1);
		return x * x * (3 - 2 * x);
	}

	/** All channels at a time, written into "to". */
	public float[] sample(double time, float[] to) {
		if (!ready) done();
		for (int c = 0; c < N; c++) to[c] = value(c, c >= RH && c < RF ? time - lagArms : c >= NOD && c <= TILT ? time - lagHead : time);
		if (weight > 0 && to[FLOOR] < 1) {
			float share = weight * (1 - to[FLOOR]);
			float r = 1 / (1 + 1.2f * Math.max(0, value(RF + 1, time + lead))), l = 1 / (1 + 1.2f * Math.max(0, value(LF + 1, time + lead)));
			to[SX] += share * (to[RF] * r - to[LF] * l) / (r + l);
			to[SZ] += share * (to[RF + 2] * r + to[LF + 2] * l) / (r + l);
		}
		if (breath > 0) {
			double p = 2 * Math.PI * time / len * Math.max(1, Math.rint(len / (beats ? 4 : 3.2)));
			float s = breath * (float) Math.sin(p), s2 = breath * (float) Math.sin(p - 0.9);
			to[CP] -= 0.9f * s;
			to[NOD] += 0.7f * s2;
			to[RSHRUG] += 0.12f * s;
			to[LSHRUG] += 0.12f * s;
			to[RH] += 0.12f * s2;
			to[LH] += 0.12f * s2;
		}
		return to;
	}
}
