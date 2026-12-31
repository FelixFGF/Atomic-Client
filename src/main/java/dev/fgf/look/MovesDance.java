package dev.fgf.look;

import static dev.fgf.look.Keys.*;
import static dev.fgf.look.Moves.add;
import static dev.fgf.look.Moves.cos;
import static dev.fgf.look.Moves.path;
import static dev.fgf.look.Moves.sin;

/** Dances, counted in beats. Whole numbers are the beats: weight lands and arms arrive there. */
final class MovesDance {
	private static final String G = "Dance";

	private MovesDance() {
	}

	static void all() {
		scuba();
		backslide();
		hipSwish();
		popLock();
		spinStrike();
		floorFreeze();
		discoFinger();
		chaCha();
		jive();
		sprinkler();
		pogo();
		wiggle();
		shoulderRoll();
		crabStep();
		handJive();
		rave();
		elbowTuck();
		catwalk();
	}

	/**
	 * After two clips of the same trend. Measured there: the paddling hand goes out and back in 0.28 s, two times a beat,
	 * and so do the shoulders in the lean; the hips take their time, one side after the other.
	 */
	private static void scuba() {
		Keys k = Keys.beats(16).weight(0.75f, 0.15f).lag(0, 0.06f);
		k.stand(2.4f, 0, 2.4f, 0);
		// lean and six small steps back
		for (int i = 0; i < 3; i++) {
			k.r(2 * i + 0.1f, 2 * i + 0.65f, 2.4f, -2.9f * (i + 0.5f) - 0.6f, 1.1f);
			k.l(2 * i + 1.1f, 2 * i + 1.65f, 2.4f, -2.9f * (i + 1), 1.1f);
		}
		// half sideways into a wide stand
		k.r(6.1f, 6.6f, 4.6f, -10.4f, 1.6f).l(6.55f, 7.05f, 4.4f, -6.6f, 1.6f);
		// and with two quick steps back to the front
		k.r(14.9f, 15.4f, 2.4f, 0, 2).l(15.35f, 15.95f, 2.4f, 0, 2);
		k.hips(0, 0, -1.4f, -2.2f, 5.9f, 0, -1.4f, -2.2f, 7, 0, -1.3f, 0, 14.8f, 0, -1.3f, 0, 15.5f, 0, -2.2f, 0);
		k.hipRot(0, 10, 0, 0, 5.9f, 10, 0, 0, 7, -2, 20, 0, 14.7f, -2, 20, 0, 15.6f, 10, 0, 0);
		k.chest(0, 20, 0, 0, 5.8f, 20, 0, 0, 6.9f, 3, 9, 0, 14.7f, 3, 9, 0, 15.6f, 23, 0, 0);
		k.head(0, -14, 0, 0, 5.8f, -14, 0, 0, 7, 5, -21, 5, 14.7f, 5, -21, 5, 15.6f, -16, 0, 0);
		k.rh(0, 9.5f, 14.5f, -4.5f, 5.8f, 9.5f, 14.5f, -4.5f, 6.4f, 8, 18, 5, 7, 0.2f, 26.8f, 6, 14.7f, 0.2f, 26.8f, 6, 15.2f, 8, 19, 5, 15.8f, 9.5f, 14.5f, -4.5f);
		k.lh(0, 9.5f, 14.5f, -4.5f, 5.8f, 9.5f, 14.5f, -4.5f, 6.8f, 3.5f, 15.6f, 6.6f, 14.8f, 3.5f, 15.6f, 6.6f, 15.8f, 9.5f, 14.5f, -4.5f);
		// shoulders from side to side, hands shaking behind
		for (float[] w : new float[][]{{0, 6}, {15.5f, 16.4f}}) k.wave(CR, 7, 0.5f, 0, w[0] - 0.4f, w[1]).wave(CYAW, 9, 0.5f, 0.12f, w[0] - 0.4f, w[1]).wave(SX, -0.6f, 0.5f, 0, w[0] - 0.4f, w[1]);
		k.wave(TILT, -4, 0.5f, 0.05f, 0, 6);
		// the paddle: a flat figure of eight in front of the hip
		k.wave(LH, 5.6f, 0.5f, 0, 6.8f, 14.9f).wave(LH + 1, -0.9f, 0.5f, 0.05f, 6.8f, 14.9f).wave(LH + 2, 1.3f, 0.5f, 0.14f, 6.8f, 14.9f);
		k.wave(LSHRUG, 0.5f, 0.5f, 0.1f, 6.8f, 14.9f).wave(CYAW, 3, 0.5f, 0.05f, 6.8f, 14.9f);
		// hips swing under a quiet chest
		k.wave(SX, 2.5f, 2, 0, 6.8f, 14.9f).wave(HR, -8, 2, 0.05f, 6.8f, 14.9f).wave(CR, 9, 2, 0.12f, 6.8f, 14.9f).wave(HYAW, 5, 2, 0.5f, 6.8f, 14.9f);
		k.wave(BEND, -0.45f, 1, 0).wave(TILT, 4, 2, 0.3f, 6.8f, 14.9f);
		add("scuba", "Scuba", G, "Legendary", k);
	}

	/** Slides back with one foot flat and the other on its toes, tips a hat that is not there, spins home. */
	private static void backslide() {
		Keys k = Keys.beats(16).slides().lag(0.1f, 0.12f);
		for (int f = 0; f < 2; f++) {
			int c = f == 0 ? RF : LF;
			float o = f;
			k.one(c, 0, 1.9f);
			path(k, c + 2, 0, 11.75f, 0.25f, t -> {
				float p = (t + o) % 2;
				float local = p < 1 ? 4 - 8 * p : -4 + 8 * (0.5f - 0.5f * cos((p - 1) / 2));
				return local - 0.75f * t;
			});
			for (int i = 0; i < 6; i++) k.one(c + 1, 2 * i + 1 - o + (o > 0 ? 0 : 0), 0, 2 * i + 1.35f - o, 2.1f, 2 * i + 1.85f - o, 0);
			k.one(c + 1, 12, 0, 12.4f, f == 0 ? 0.6f : 0, 12.8f, 0, 13.9f, 0);
			k.one(c + 2, 12.7f, f == 0 ? -7 : -8, 14, f == 0 ? -1 : -3, 15.2f, f == 0 ? 3 : 0);
		}
		k.one(RF, 12.7f, 1.6f, 14, 1.6f).one(LF, 12.7f, 1.6f, 14, 1.6f);
		path(k, SZ, 0, 11.5f, 0.5f, t -> -0.75f * t + 0.8f);
		k.one(SZ, 12.7f, -7.5f, 14, -2, 15.2f, 0.8f);
		k.wave(SX, 0.9f, 2, 0.5f, 0, 12).wave(BEND, -0.5f, 1, 0, 0, 12);
		k.one(BEND, 0, -0.8f, 11.8f, -0.8f, 12.4f, -2, 13, 0.3f, 14, 0.2f, 14.6f, -1.8f, 15.4f, -0.8f);
		k.one(TURN, 0, 0, 12, 0, 12.5f, -16, 14.2f, 366, 14.7f, 360);
		k.hipRot(0, 6, 0, 0, 12, 6, 0, 0, 13, 0, 0, 0, 14.2f, 0, 0, 0, 14.8f, 4, -12, 4, 15.6f, 6, 0, 0);
		k.chest(0, 7, 0, 0, 4, 7, 0, 0, 5, 12, 10, 4, 7, 12, 10, 4, 8, 7, 0, 0, 12, 7, 0, 0, 12.4f, 8, -26, 0, 13.2f, 0, 8, 0, 14.3f, 0, 0, 0, 14.8f, -2, -10, 6, 15.7f, 7, 0, 0);
		k.wave(CYAW, 9, 2, 1, 0, 12);
		k.head(0, 2, 0, 0, 4, 2, 0, 0, 5, 20, 8, 6, 7, 20, 8, 6, 8, 0, -6, -4, 12, 4, 0, 0, 13.4f, -2, 0, 0, 14.8f, 6, 18, -6, 15.6f, 4, 6, 0);
		// arms swing against the legs; the right hand goes to the brim for beats 5 to 7
		k.rh(0, 8, 13.6f, 1, 4, 8, 13.6f, 1, 5, 3.2f, 30, 4.8f, 7, 3.2f, 30, 4.8f, 8, 9, 15, 3, 11.9f, 8, 13.6f, 1, 12.4f, 13, 18, 1, 13, 2, 19, 6, 14, 2, 19, 6, 14.7f, 14.5f, 24, 2, 15.3f, 14, 23, 2);
		k.lh(0, 8, 13.6f, 1, 4, 8, 13.6f, 1, 5, 9, 14, -2, 7, 9, 14, -2, 8, 8, 13.6f, 1, 11.9f, 8, 13.6f, 1, 12.4f, -2, 17, 7, 13, 1, 17, 6, 14, 1, 17, 6, 14.7f, 10, 13.5f, -3, 15.3f, 10, 13.5f, -3);
		k.wave(RH + 2, -4, 2, 0, 0, 4.4f).wave(RH + 2, -4, 2, 0, 7.6f, 12).wave(LH + 2, 4, 2, 0, 0, 12);
		add("backslide", "Backslide", G, "Epic", k);
	}

	/** Straight arms and hips always on opposite sides, then a reach over the head that changes the direction. */
	private static void hipSwish() {
		Keys k = Keys.beats(8).lag(0.04f, 0.14f);
		k.stand(3.2f, 0, 3.2f, 0);
		k.rh(0, 12.5f, 16.5f, 0, 0.5f, 5, 13, 6, 1, -4.5f, 15.5f, 6, 1.5f, 5, 13, 6, 2, 12.5f, 16.5f, 0, 2.5f, 11, 25, 3, 3, 5, 31.5f, 3, 3.5f, 1, 23, 9);
		k.lh(0, -4.5f, 15.5f, 6, 0.5f, 6.5f, 12.6f, 3.5f, 1, 12.5f, 16.5f, 0, 1.5f, 6.5f, 12.6f, 3.5f, 2, -4.5f, 15.5f, 6, 2.5f, 1, 23, 9, 3, 5, 31.5f, 3, 3.5f, 11, 25, 3);
		k.hips(0, -2.9f, -1.6f, 0, 0.5f, 0, -0.5f, 0, 1, 2.9f, -1.6f, 0, 1.5f, 0, -0.5f, 0, 2, -2.9f, -1.6f, 0, 2.5f, -1.5f, -0.6f, 1.2f, 3, 1, -0.1f, 1.8f, 3.5f, 2.6f, -0.9f, 0.6f);
		k.hipRot(0, 0, -10, 9, 1, 0, 10, -9, 2, 0, -10, 9, 3, -6, 0, 0);
		k.chest(0, 4, 14, -5, 1, 4, -14, 5, 2, 4, 14, -5, 3, -3, 0, 0);
		k.head(0, 2, 0, -5, 1, 2, 0, 5, 2, 2, 0, -5, 3, -14, 0, 0);
		k.mirror();
		add("hip_swish", "Hip swish", G, "Epic", k);
	}

	/** Right angles, sharp arrivals with a small recoil, still in between. */
	private static void popLock() {
		Keys k = Keys.beats(8).lag(0, 0.03f).breath(0.3f);
		k.stand(2.8f, 0, 2.8f, 0);
		float[][] rh = {{6, 22, 9}, {15, 22, 0.5f}, {13, 28, 1}, {6, 22, 9}}, lh = {{7, 13, 0}, {7, 13, 2}, {13, 16, 1}, {1.5f, 19, 7.5f}};
		float[][] ch = {{0, 14, 0}, {0, -12, 6}, {0, 0, -9}, {6, 16, 0}}, hd = {{0, 24, 0}, {0, 30, 0}, {0, -28, -10}, {8, 0, 0}};
		float[] sx = {1, -1.6f, 1.8f, 0}, bend = {-0.4f, -1.6f, -0.6f, -2.2f};
		for (int i = 0; i < 4; i++) {
			pop(k, RH, i, rh[i], rh[(i + 3) % 4]);
			pop(k, LH, i, lh[i], lh[(i + 3) % 4]);
			pop(k, CP, i, ch[i], ch[(i + 3) % 4]);
			// the head answers half a beat later
			k.tri(NOD, i + 0.12f, hd[(i + 3) % 4][0], hd[(i + 3) % 4][1], hd[(i + 3) % 4][2], i + 0.42f, hd[i][0], hd[i][1] * 1.12f, hd[i][2], i + 0.6f, hd[i][0], hd[i][1], hd[i][2]);
			k.hips(i - 0.24f, sx[(i + 3) % 4], bend[(i + 3) % 4], 0, i + 0.06f, sx[i] * 1.2f, bend[i] - 0.5f, 0, i + 0.26f, sx[i], bend[i], 0);
		}
		k.r(1.5f, 1.8f, 2.8f, 2.2f, 1.2f).r(3.3f, 3.7f, 2.8f, 0, 1.2f);
		k.mirror();
		// the way out of one half and into the other starts at the pose that is really there
		float[] a = {1.5f, 19, 7.5f}, b = {6, 22, 9};
		k.tri(RH, 3.76f, b[0], b[1], b[2], 7.76f, a[0], a[1], a[2]).tri(LH, 3.76f, a[0], a[1], a[2], 7.76f, b[0], b[1], b[2]);
		k.tri(CP, 3.76f, 6, 16, 0, 7.76f, 6, -16, 0).tri(NOD, 0.12f, 8, 0, 0, 4.12f, 8, 0, 0);
		add("pop_lock", "Pop and lock", G, "Rare", k);
	}

	private static void pop(Keys k, int c, float t, float[] to, float[] from) {
		float d = 1.09f;
		k.tri(c, t - 0.24f, from[0], from[1], from[2], t + 0.05f, from[0] + (to[0] - from[0]) * d, from[1] + (to[1] - from[1]) * d, from[2] + (to[2] - from[2]) * d, t + 0.24f, to[0], to[1], to[2]);
	}

	/** Two easy steps, a wind-up, two turns on the toes and a pose that lands and is held. */
	private static void spinStrike() {
		Keys k = Keys.beats(8).weight(0.7f, 0.2f).lag(0.05f, 0.08f);
		k.stand(2.4f, 0, 2.4f, 0);
		k.r(-0.5f, 0, 5, 0, 1.3f).l(0.5f, 1, 0, 0.5f, 1).l(1.4f, 2, 4.4f, 0, 1.4f).r(2.3f, 2.8f, 1.4f, 0.8f, 1.2f).l(2.85f, 3.2f, 1.4f, -0.6f, 1);
		k.r(4.4f, 4.85f, 6, 3.5f, 2).l(4.6f, 5, 4, -3.5f, 0.8f).l(6.7f, 7.3f, 2.4f, 0, 1.2f);
		k.one(RF, 6.9f, 6).one(RF + 2, 6.9f, 3.5f);
		k.r(7.5f, 8, 5, 0, 1.3f);
		k.one(TURN, 0, 0, 2.7f, -14, 3, 0, 3.8f, 420, 4.6f, 718, 4.9f, 724, 5.3f, 720);
		k.hips(0, 0, -1, 0, 0.5f, 0, -0.2f, 0, 1, 0, -1, 0, 1.5f, 0, -0.2f, 0, 2, 0, -1, 0, 2.7f, 0, -2.8f, 0, 3.2f, 0, 0.4f, 0, 4.4f, 0, 0.4f, 0, 4.95f, 0.8f, -3.4f, 0.8f, 5.3f, 0.8f, -2.7f, 0.5f, 5.9f, 0.8f, -2.7f, 0.5f, 6.1f, 1.4f, -3.4f, 0.5f, 6.5f, 0.8f, -2.7f, 0.5f, 7.2f, 0, -0.4f, 0);
		k.chest(0, 3, 8, 5, 1, 3, 0, 3, 2, 3, -8, -5, 2.7f, 10, -34, 0, 3.2f, 0, 14, 0, 4.4f, 0, 6, 0, 4.95f, 4, -16, 12, 5.3f, -3, -12, 9, 6.5f, -3, -12, 9, 7.3f, 3, 0, 0);
		k.hipRot(0, 0, 4, -4, 1, 0, 0, 0, 2, 0, -4, 4, 2.7f, 4, -12, 0, 3.3f, 0, 0, 0, 4.5f, 0, 0, 0, 5, 0, 8, -5, 6.5f, 0, 8, -5, 7.4f, 0, 0, 0);
		k.head(0, 0, 0, 4, 1, 4, 0, 0, 2, 0, 0, -4, 2.7f, 8, 10, 0, 3.3f, 0, 20, 0, 4.4f, 0, -10, 0, 5, -12, 16, 0, 6.5f, -10, 14, 0, 7.3f, 0, 0, 0);
		k.rh(0, 10, 17, 4, 1, 7, 15, 4, 2, 4, 17, 6, 2.7f, -3, 16, 6, 3.2f, 1, 19.5f, 6.4f, 4.3f, 1, 19.5f, 6.4f, 4.95f, 11, 30.5f, 1.5f, 6.6f, 11, 30.2f, 1.5f, 7.4f, 9, 18, 4);
		k.lh(0, 4, 17, 6, 1, 7, 15, 4, 2, 10, 17, 4, 2.7f, 13, 17, -3, 3.2f, 1, 17.2f, 6.2f, 4.3f, 1, 17.2f, 6.2f, 4.95f, 12, 15.5f, -3, 6.6f, 12, 15.5f, -2.6f, 7.4f, 7, 15, 4);
		add("spin_strike", "Spin and strike", G, "Rare", k);
	}

	/** Top rock, a drop onto one hand, legs scissoring in the air, and back up. */
	private static void floorFreeze() {
		Keys k = Keys.beats(16).weight(0.6f, 0.2f).lag(0.03f, 0.1f);
		k.stand(2.6f, 0, 2.6f, 0);
		// top rock: each foot steps across in front and comes back, arms open and close
		for (int i = 0; i < 2; i++) {
			float b = i * 4;
			k.r(b + 0.2f, b + 1, -2, 4.5f, 2).r(b + 1.2f, b + 2, 3, 0, 1.6f).l(b + 2.2f, b + 3, -2, 4.5f, 2).l(b + 3.2f, b + 4, 3, 0, 1.6f);
			k.rh(b, 11, 19, 3, b + 1, 1.5f, 20, 7.5f, b + 2, 13, 21, 0, b + 3, 1.5f, 18, 7.5f);
			k.lh(b, 11, 19, 3, b + 1, 1.5f, 18, 7.5f, b + 2, 13, 21, 0, b + 3, 1.5f, 20, 7.5f);
			k.hipRot(b, 2, 0, 0, b + 1, 2, -14, 3, b + 2, 0, 0, 0, b + 3, 2, 14, -3);
			k.chest(b, 2, 0, 0, b + 1, 10, -10, -3, b + 2, -4, 0, 0, b + 3, 10, 10, 3);
			k.hips(b, 0, -1.2f, 0, b + 0.5f, 0, -0.1f, 0, b + 1, 0, -1.2f, 0, b + 1.5f, 0, -0.1f, 0, b + 2, 0, -1.2f, 0, b + 2.5f, 0, -0.1f, 0, b + 3, 0, -1.2f, 0, b + 3.5f, 0, -0.1f, 0);
			k.head(b, 0, 0, 0, b + 1, 6, 8, 0, b + 2, -4, 0, 0, b + 3, 6, -8, 0);
		}
		// down: hand to the floor first, then the hips tip over it
		k.one(RSTAGE, 8, 0, 8.7f, 1, 13.4f, 1, 14, 0).one(FLOOR, 8.2f, 0, 9.4f, 1, 13.2f, 1, 14.2f, 0).one(HIPS, 8.2f, 11, 9, 9, 9.8f, 13, 10.5f, 12.4f, 12.6f, 12.4f, 13.4f, 9, 14.2f, 10);
		k.hips(8.2f, 0, -1.4f, 0, 9.2f, 0, 0, 0, 13.4f, 0, 0, 0, 14.4f, 0, -2, 0, 15.2f, 0, 0, 0);
		k.one(SX, 8, 0, 9, -1, 9.8f, -2.4f, 12.8f, -2.4f, 13.6f, -1, 14.4f, 0);
		k.hipRot(8, 2, 0, 0, 9, 14, 0, 38, 9.8f, 4, -10, 80, 10.4f, 4, -10, 74, 12.6f, 4, -10, 74, 13.5f, 14, 0, 36, 14.4f, 3, 0, 0, 15.2f, 2, 0, 0);
		k.chest(8, 2, 0, 0, 9, 20, 0, 12, 9.8f, 0, 0, 4, 12.7f, 0, 0, 0, 13.5f, 20, 0, 10, 14.4f, 8, 0, 0, 15.2f, 0, 0, 0);
		k.head(8, 0, 0, 0, 9, 10, 0, -14, 9.8f, -4, -10, -44, 12.7f, -4, -10, -40, 13.5f, 10, 0, -14, 14.4f, 6, 0, 0, 15.2f, -4, 0, 0);
		k.rh(8, 11, 19, 3, 8.7f, 9.5f, 1.4f, 2.5f, 13.4f, 9.5f, 1.4f, 2.5f, 14.2f, 9, 14, 5, 15, 12, 20, 2);
		k.lh(8, 11, 19, 3, 9, 13, 20, 1, 9.8f, 14, 24, 1, 12.7f, 14, 23, 2, 13.5f, 10, 16, 5, 14.2f, 9, 15, 5, 15, 12, 20, 2);
		// legs: thrown up one after the other, scissor on 11 and 12, down again
		k.tri(RF, 8.7f, 3, 0, 0, 9.3f, -7, 6, 3, 9.9f, -6.5f, 23, 2, 10.7f, -6.5f, 23, 2, 11.35f, -13.5f, 14, -3, 11.8f, -13.5f, 14, -3, 12.4f, -6.5f, 22, 2, 13, -8.5f, 9, 3, 13.7f, 2.4f, 0, 0);
		k.tri(LF, 8.9f, 3, 0, 0, 9.5f, 10, 4, -2, 10, 13.6f, 9, -3, 10.7f, 13.6f, 9, -3, 11.35f, 8, 20, 3, 11.8f, 8, 20, 3, 12.4f, 13.6f, 9, -3, 13.1f, 9, 4, -2, 13.6f, 3, 0, 0);
		k.r(14.8f, 15.3f, 2.6f, 0, 1.2f).l(15.2f, 15.7f, 2.6f, 0, 1.2f);
		k.breath(0.5f);
		add("floor_freeze", "Floor freeze", G, "Legendary", k);
	}

	/** Up to the lights and across to the hip, twice, then the hands roll and the other side takes over. */
	private static void discoFinger() {
		Keys k = Keys.beats(8).lag(0.05f, 0.12f);
		k.stand(3.6f, 0, 3.6f, 0);
		k.rh(0, 12.5f, 30, 3, 0.45f, 7, 23, 9, 1, -4.5f, 15, 5.5f, 1.45f, 7, 23, 9, 2, 12.5f, 30, 3, 2.5f, 6, 24, 8);
		path(k, RH + 1, 3, 3.5f, 0.125f, t -> 19.5f + 2.2f * sin((t - 3) / 0.5f));
		path(k, RH + 2, 3, 3.5f, 0.125f, t -> 6.6f + 1.7f * cos((t - 3) / 0.5f));
		k.one(RH, 3, 2.6f, 3.5f, 2.6f);
		k.lh(0, 6.5f, 15, 3.5f, 1, 6.5f, 15, 3.5f, 2.3f, 6.5f, 15, 3.5f);
		path(k, LH + 1, 3, 3.5f, 0.125f, t -> 19.5f - 2.2f * sin((t - 3) / 0.5f));
		path(k, LH + 2, 3, 3.5f, 0.125f, t -> 6.6f - 1.7f * cos((t - 3) / 0.5f));
		k.one(LH, 3, 2.6f, 3.5f, 2.6f);
		k.hips(0, 2.6f, -0.8f, 0, 0.5f, 0.6f, -0.2f, 0, 1, -1.8f, -1.4f, 0, 1.5f, 0.6f, -0.2f, 0, 2, 2.6f, -0.8f, 0, 2.6f, 0, -0.6f, 0, 3, 0, -2.2f, -0.6f, 3.6f, 0, -1.6f, -0.6f);
		k.hipRot(0, 0, 8, -9, 1, 0, -10, 6, 2, 0, 8, -9, 3, 3, 0, 0);
		k.chest(0, -4, 6, 3, 1, 9, -16, -3, 2, -4, 6, 3, 3, 9, 0, 0);
		k.head(0, -8, 16, 0, 1, 8, -10, 0, 2, -8, 16, 0, 3, 2, 0, 0);
		k.one(LTOE, 0, 24, 1, -6, 2, 24, 3, 4).one(RTOE, 0, 6, 3, 6);
		k.mirror();
		k.wave(TILT, 4, 1, 0.1f);
		add("disco_finger", "Disco finger", G, "Rare", k);
	}

	/** Rock step to the front, back, and three quick steps to the side. */
	private static void chaCha() {
		Keys k = Keys.beats(8).weight(0.85f, 0.12f).lag(0.07f, 0.12f);
		k.stand(5, 0, -1, 5);
		k.l(1.35f, 1.95f, 1.5f, 0, 1).r(2.08f, 2.48f, 1, 0, 0.9f).l(2.56f, 2.98f, 5, 0, 0.9f).r(3.35f, 3.97f, -1, 5, 1.2f);
		k.hipRot(0, 2, 12, 7, 1, -2, -10, -8, 2, 0, 8, 8, 2.5f, 0, -8, -8, 3, 0, 10, 8, 3.5f, 0, 2, 2);
		k.chest(0, 2, -16, -7, 1, 0, 14, 7, 2, 0, -9, -8, 2.5f, 0, 9, 8, 3, 0, -10, -8, 3.5f, 0, 0, -2);
		k.hips(0, 0, -0.9f, 0.6f, 0.5f, 0, -0.2f, 0, 1, 0, -0.9f, -0.6f, 1.5f, 0, -0.2f, 0, 2, 0, -0.8f, 0, 2.5f, 0, -0.8f, 0, 3, 0, -1, 0, 3.5f, 0, -0.2f, 0);
		k.head(0, 0, -4, 3, 1, 0, 4, -3, 2, 0, -14, 3, 3, 0, -14, 4, 3.6f, 0, -4, 0);
		k.rh(0, 6.5f, 18, 7, 1, 9, 17.5f, 2.5f, 2, 7, 18.5f, 6.5f, 2.5f, 9, 18, 3.5f, 3, 6, 18.5f, 7, 3.5f, 8, 17, 5);
		k.lh(0, 9.5f, 17.5f, 2.5f, 1, 6.5f, 18.5f, 7, 2, 11.5f, 19, 3, 2.5f, 12, 20, 4, 3, 14, 21, 2, 3.5f, 10, 18, 4);
		k.mirror();
		add("cha_cha", "Cha-cha", G, "Rare", k);
	}

	/** Kick, kick, flick to the side and a twist on both feet, always a little off the ground. */
	private static void jive() {
		Keys k = Keys.beats(8).weight(0.6f, 0.15f).lag(0.05f, 0.1f);
		k.stand(2.2f, 0, 2.2f, 0);
		k.kick(RF, 0.05f, 0.5f, 0.95f, 1.6f, 6, 8.5f).kick(LF, 1.05f, 1.5f, 1.95f, 1.6f, 6, 8.5f);
		k.kick(RF, 2.05f, 2.5f, 2.9f, 8, 5, -1);
		k.one(AIR, 0, 0, 0.42f, 0.9f, 0.95f, 0, 1.42f, 0.9f, 1.95f, 0, 2.42f, 0.9f, 2.92f, 0, 3.8f, 0);
		k.hips(0, 0, -1.5f, 0, 0.45f, 0, 0, -0.8f, 1, 0, -1.5f, 0, 1.45f, 0, 0, -0.8f, 2, 0, -1.5f, 0, 2.45f, -0.6f, 0, 0, 3, 0, -2, 0, 3.5f, 0, -1.5f, 0);
		k.hipRot(0, 0, 0, 0, 0.5f, -5, -8, 0, 1, 0, 0, 0, 1.5f, -5, 8, 0, 2, 0, 0, 0, 2.5f, 0, 0, -10, 3, 0, 26, 0, 3.5f, 0, -26, 0);
		k.chest(0, 5, 0, 0, 0.5f, 6, 18, 0, 1, 5, 0, 0, 1.5f, 6, -18, 0, 2, 5, 0, 0, 2.5f, 0, 0, 12, 3, 6, -22, 0, 3.5f, 6, 22, 0);
		k.head(0, 4, 0, 0, 0.5f, -3, 0, 4, 1, 4, 0, 0, 1.5f, -3, 0, -4, 2, 4, 0, 0, 2.5f, -4, 10, 8, 3, 3, 0, 0);
		k.rh(0, 8, 16, 4, 0.5f, 9.5f, 15, -3.5f, 1, 7, 17, 5, 1.5f, 3.5f, 20, 7.5f, 2, 7, 16, 5, 2.5f, 13, 25, 2, 3, 8.5f, 19, 5, 3.5f, 6, 18, 7);
		k.lh(0, 7, 17, 5, 0.5f, 3.5f, 20, 7.5f, 1, 7, 16, 5, 1.5f, 9.5f, 15, -3.5f, 2, 7, 17, 5, 2.5f, 12, 19, 2, 3, 6, 18, 7, 3.5f, 8.5f, 19, 5);
		k.one(RTOE, 2.9f, 0, 3.05f, 22, 3.5f, -22, 3.95f, 0).one(LTOE, 2.9f, 0, 3.05f, -22, 3.5f, 22, 3.95f, 0);
		k.mirror();
		add("jive", "Jive", G, "Rare", k);
	}

	/** One arm ticks round like a garden sprinkler, the other hand sits behind the head; one long sweep back. */
	private static void sprinkler() {
		Keys k = Keys.beats(16).lag(0, 0.05f);
		k.stand(3, 0, 3, 0);
		for (int i = 0; i <= 5; i++) {
			float t = i * 0.5f + 0.5f, a = (-0.5f + 0.44f * i), b = a + 0.44f;
			arc(k, t, t + 0.28f, a, a);
			k.one(CYAW, t, -20 + 8 * i, t + 0.28f, -20 + 8 * i).one(LOOK, t, -22 + 12 * i, t + 0.28f, -22 + 12 * i);
			k.one(BEND, t + 0.05f, -1.3f, t + 0.3f, -0.6f);
		}
		for (int i = 1; i < 8; i++) arc(k, 3.3f + i * 0.45f, 3.3f + i * 0.45f, 1.7f - 2.2f * soft(i / 8f), 0);
		k.one(CYAW, 5, 0, 6.9f, -22, 7.6f, -24).one(LOOK, 5, 0, 6.9f, -14, 7.6f, -18);
		k.one(BEND, 3.6f, -0.6f, 5, -2.6f, 6.8f, -0.8f, 7.7f, -0.8f);
		k.one(CP, 0, 2, 3.5f, 2, 5, 10, 7, 2).one(CR, 0, -4, 3.3f, 5, 5, 0, 7, -4);
		k.lh(0, 4.6f, 29.5f, -3.6f, 6.9f, 4.6f, 29.5f, -3.6f);
		k.hips(0, -1, -0.8f, 0, 3.4f, 1.6f, -0.6f, 0, 5, 0, -2.6f, 0, 6.9f, -1.2f, -0.8f, 0);
		k.one(NOD, 0, 0, 5, 6, 7, 0);
		k.r(4.4f, 5, 4.4f, 0, 1.2f).l(5.4f, 6, 3, 0, 1).r(6.4f, 7, 3, 0, 1.2f);
		k.mirror();
		// hands change places over the head
		k.rh(7.5f, 9, 27, 5, 8, 4.6f, 29.5f, -3.6f, 15, 4.6f, 29.5f, -3.6f, 15.5f, 7, 27, 5, 16.4f, -0.3f, 21.5f, 7.5f);
		k.lh(7, 4.6f, 29.5f, -3.6f, 7.5f, 7, 27, 5, 8.4f, -0.3f, 21.5f, 7.5f, 15.5f, 9, 27, 5);
		k.wave(HR, 3, 1, 0.5f);
		add("sprinkler", "Sprinkler", G, "Rare", k);
	}

	private static float soft(float x) {
		return x * x * (3 - 2 * x);
	}

	/** Right hand at shoulder height, turned a (radians, 0 = ahead, + = out), held from t to u. */
	private static void arc(Keys k, float t, float u, float a, float unused) {
		float x = 6 + 9 * (float) Math.sin(a), z = 9 * (float) Math.cos(a);
		k.rh(t, x, 22, z);
		if (u > t) k.rh(u, x, 22, z);
	}

	/** Jumps on every beat, lands in the knees, and on four the legs fly apart. */
	private static void pogo() {
		Keys k = Keys.beats(8).lag(0.1f, 0.08f);
		k.stand(2, 0, 2, 0);
		float[] x = {1.8f, -1.8f, 1.8f, 0}, h = {3.6f, 3.6f, 4, 5.2f};
		for (int i = 0; i < 4; i++) {
			// feet move only while in the air
			float next = i == 3 ? -1.8f : x[i + 1], to = i == 3 ? 0 : 0;
			k.one(AIR, i, 0, i + 0.14f, 0, i + 0.52f, h[i], i + 0.9f, 0);
			k.one(RF, i, 2 + x[i], i + 0.14f, 2 + x[i], i + 0.9f, 2 + next).one(LF, i, 2 - x[i], i + 0.14f, 2 - x[i], i + 0.9f, 2 - next);
			k.hips(i, x[i], -3, 0, i + 0.17f, x[i], -0.3f, 0, i + 0.52f, (x[i] + next) / 2, -0.6f, 0, i + 0.88f, next, -0.4f, 0);
			k.one(CP, i + 0.05f, 13, i + 0.5f, i == 3 ? -9 : -2, i + 0.9f, 6).one(NOD, i + 0.05f, 9, i + 0.5f, -8, i + 0.9f, 4);
			float up = i == 3 ? 1 : 0;
			k.rh(i + 0.05f, 9.5f, 15, 3, i + 0.5f + 0.1f * up, 9 + 4 * up, 21 + 6 * up, 7 - 4 * up).lh(i + 0.05f, 9.5f, 15, 3, i + 0.5f + 0.1f * up, 9 + 4 * up, 21 + 6 * up, 7 - 4 * up);
			k.one(CR, i + 0.05f, i == 3 ? 0 : -3 * Math.signum(x[i]));
		}
		// legs drawn up behind on the way, apart on the big one
		for (int i = 0; i < 3; i++) k.one(RF + 2, i + 0.14f, 0, i + 0.5f, -3.4f, i + 0.88f, 0).one(LF + 2, i + 0.14f, 0, i + 0.5f, -3.4f, i + 0.88f, 0);
		k.one(RF, 3.52f, 7.5f).one(LF, 3.52f, 7.5f).one(RF + 1, 3.14f, 0, 3.52f, 2.4f, 3.88f, 0).one(LF + 1, 3.14f, 0, 3.52f, 2.4f, 3.88f, 0);
		k.mirror();
		add("pogo", "Pogo", G, "Common", k);
	}

	/** A wave from side to side that runs up the body, down to the knees and up again with the arms over the head. */
	private static void wiggle() {
		Keys k = Keys.beats(8).lag(0, 0);
		k.stand(3, 0, 3, 0);
		k.one(BEND, 0, -0.5f, 0.6f, -0.8f, 3.4f, -4.4f, 4, -4.6f, 4.6f, -4.2f, 7.4f, -0.6f);
		k.one(CP, 0, 0, 3.6f, 12, 4.4f, 12, 7.4f, 0).one(SZ, 0, 0, 3.7f, -1.6f, 4.3f, -1.6f, 7.5f, 0).one(NOD, 0, -4, 3.7f, -8, 7.5f, -4);
		k.wave(SX, 2.3f, 1, 0).wave(HR, -9, 1, 0.08f).wave(CR, 15, 1, 0.2f).wave(TILT, -10, 1, 0.42f).wave(CYAW, 7, 1, 0.3f);
		k.hands(0, 8.6f, 31, 1, 0.6f, 8.6f, 31, 1, 2, 13, 24, 4, 3.4f, 8.5f, 17.5f, 4.5f, 4.4f, 8.5f, 17.5f, 4.5f, 5.6f, 13, 21, 4, 7.2f, 8.6f, 31, 1);
		k.wave(RH, 1.7f, 1, 0.45f).wave(LH, -1.7f, 1, 0.45f).wave(RH + 1, 1.2f, 1, 0.7f).wave(LH + 1, -1.2f, 1, 0.7f);
		add("wiggle", "Wiggle", G, "Common", k);
	}

	/** Step, touch, and one shoulder after the other rolls back; fingers snap on the off side. */
	private static void shoulderRoll() {
		Keys k = Keys.beats(8).weight(0.9f, 0.2f).lag(0.1f, 0.2f);
		k.stand(2.2f, 0, 2.2f, 0);
		k.r(0.1f, 0.85f, 5.2f, 0, 1.1f).l(1.15f, 1.85f, -0.8f, 0.8f, 0.9f).l(2.1f, 2.85f, 2.2f, 0, 1.1f).r(3.15f, 3.85f, 2.2f, 0, 0.9f);
		path(k, RSHRUG, 0, 1.75f, 0.25f, t -> 1.1f + 1.1f * sin(t / 2 - 0.1f));
		path(k, LSHRUG, 2, 3.75f, 0.25f, t -> 1.1f + 1.1f * sin((t - 2) / 2 - 0.1f));
		k.one(RSHRUG, 2.2f, 0, 3.8f, 0).one(LSHRUG, 0, 0, 1.8f, 0);
		k.chest(0, 3, -12, 5, 0.5f, -3, -16, 1, 1, -6, 4, -6, 1.5f, 1, 14, -8, 2, 3, 12, -5, 2.5f, -3, 16, -1, 3, -6, -4, 6, 3.5f, 1, -14, 8);
		k.hipRot(0, 0, 0, -3, 1, 0, 4, 6, 2, 0, 0, 3, 3, 0, -4, -6);
		k.bounce(1.1f, 1);
		k.head(0, 3, 0, 4, 1, -3, 10, -5, 2, 3, 0, -4, 3, -3, -10, 5);
		k.rh(0, 8, 14, 1, 1, 9, 14.5f, -2, 1.6f, 8, 15, 4, 2, 8.5f, 20.5f, 7, 2.2f, 8.5f, 19.6f, 7, 3, 8, 14, 2);
		k.lh(0, 8.5f, 20.5f, 7, 0.2f, 8.5f, 19.6f, 7, 1, 8, 14, 2, 2, 8, 14, 1, 3, 9, 14.5f, -2, 3.6f, 8, 15, 4);
		k.mirror();
		add("shoulder_roll", "Shoulder roll", G, "Common", k);
	}

	/** Deep in the knees, three steps to the side with snapping claws, a shimmy, and back. */
	private static void crabStep() {
		Keys k = Keys.beats(8).weight(0.9f, 0.1f).lag(0.05f, 0.1f);
		k.stand(1, 0, 9, 0);
		k.r(0.05f, 0.5f, 4, 0, 2).l(0.55f, 1, 6, 0, 1.6f).r(1.05f, 1.5f, 7, 0, 2).l(1.55f, 2, 3, 0, 1.6f).r(2.05f, 2.5f, 9, 0, 2).l(2.55f, 3, 1, 0, 1.6f);
		k.one(BEND, 0, -3.4f, 0.25f, -2.4f, 0.5f, -3.4f, 0.75f, -2.4f, 1, -3.4f, 1.25f, -2.4f, 1.5f, -3.4f, 1.75f, -2.4f, 2, -3.4f, 2.25f, -2.4f, 2.5f, -3.4f, 2.75f, -2.4f, 3, -4.6f, 3.6f, -3.8f);
		k.chest(0, 12, 0, 0, 0.5f, 12, 6, 8, 1, 12, -4, -4, 1.5f, 12, 6, 8, 2, 12, -4, -4, 2.5f, 12, 6, 8, 3, 16, 0, 0);
		k.head(0, -10, 0, 0, 0.6f, -10, 22, 4, 2.4f, -10, 22, 4, 3.1f, -12, 0, 0);
		// claws beside the head open and shut, one beat each
		for (int i = 0; i < 6; i++) k.hands(i * 0.5f, 11, 26.5f, 4.5f, i * 0.5f + 0.25f, 9.2f, 27.6f, 5.8f);
		k.hands(3, 13, 24, 4, 3.6f, 12, 25.5f, 4);
		k.wave(CYAW, 14, 0.5f, 0, 2.9f, 3.95f).wave(CYAW, -14, 0.5f, 0, 6.9f, 7.95f);
		k.mirror();
		add("crab_step", "Crab step", G, "Rare", k);
	}

	/** Knees, hands, two crossings, fists on top of each other, and a thumb over the shoulder. */
	private static void handJive() {
		Keys k = Keys.beats(8).lag(0, 0.08f);
		k.stand(3, 0, 3, 0);
		// slap the thighs twice
		k.hands(0, 4, 12.6f, 4.6f, 0.25f, 5, 16, 6.5f, 0.5f, 4, 12.6f, 4.6f, 0.8f, 5.5f, 18, 7, 1, 1.9f, 20, 8, 1.25f, 5, 20, 7.6f, 1.5f, 1.9f, 20, 8, 1.8f, 4, 19.5f, 7.6f);
		// flat hands cross, right over left, then left over right
		k.rh(2, -1.5f, 21, 7, 2.25f, 4, 20.5f, 7.6f, 2.5f, -1.5f, 21, 7, 2.8f, 3.5f, 19, 7.6f, 3, 1, 21.4f, 7.6f, 3.25f, 1, 23, 7.4f, 3.5f, 1, 21.4f, 7.6f, 3.8f, 3, 19, 7.4f);
		k.lh(2, -1.5f, 18, 7, 2.25f, 4, 18.5f, 7.6f, 2.5f, -1.5f, 18, 7, 2.8f, 3.5f, 18, 7.6f, 3, 1, 17.6f, 7.6f, 3.25f, 1, 16.6f, 7.4f, 3.5f, 1, 17.6f, 7.6f, 3.8f, 3, 16, 6.4f);
		k.one(CP, 0, 17, 0.25f, 11, 0.5f, 17, 1, 4, 3.5f, 4, 3.8f, 10).one(BEND, 0, -2.4f, 0.25f, -1.2f, 0.5f, -2.4f, 1, -0.8f, 1.5f, -0.8f, 2, -1.4f, 2.5f, -1, 3, -1.5f, 3.5f, -1, 3.75f, -0.4f);
		k.one(NOD, 0, -4, 1, 2, 2, 4, 3, 2);
		k.mirror();
		// the last two beats: thumbs over the shoulder, right and left
		k.clear(RH, 5.3f, 7.95f).clear(LH, 5.7f, 7.95f);
		k.rh(5.4f, 7, 18, 7.5f, 5.72f, 13.5f, 24, 5.5f, 6, 11.5f, 29.6f, 0, 6.25f, 12.6f, 28.4f, 2, 6.5f, 11.5f, 29.6f, 0, 6.78f, 13.5f, 24, 5, 7.05f, 5, 16, 5, 7.5f, 5, 16, 5, 7.8f, 5, 15, 6);
		k.lh(5.8f, 5, 18, 7, 6, 5, 16, 5, 6.5f, 5, 16, 5, 6.74f, 13.5f, 24, 5, 7, 11.5f, 29.6f, 0, 7.25f, 12.6f, 28.4f, 2, 7.5f, 11.5f, 29.6f, 0, 7.76f, 12, 21, 6);
		k.one(CYAW, 5.7f, 0, 6, 14, 6.5f, 14, 7, -14, 7.5f, -14, 7.9f, 0).one(LOOK, 5.7f, 0, 6, 16, 6.5f, 16, 7, -16, 7.5f, -16, 7.9f, 0);
		k.wave(SX, 1.6f, 2, 0).wave(HR, -5, 2, 0.05f).wave(CR, 5, 2, 0.15f).wave(TILT, 4, 2, 0.3f);
		add("hand_jive", "Hand jive", G, "Common", k);
	}

	/** Hands in the air: pumping steps from side to side, then a jump with the whole room. */
	private static void rave() {
		Keys k = Keys.beats(8).weight(0.8f, 0.15f).lag(0.04f, 0.1f);
		k.stand(2.4f, 0, 2.4f, 0);
		k.r(0.1f, 0.55f, 5, 0, 1.6f).l(1.1f, 1.55f, -0.4f, 0, 1.4f).l(2.1f, 2.55f, 2.4f, 0, 1.6f);
		k.one(RF, 3.12f, 5, 3.88f, 2.4f);
		for (int i = 0; i < 3; i++) {
			float s = i % 2 == 0 ? 1 : -1;
			k.rh(i, 9.5f, 25.5f, 6, i + 0.35f, 7.5f + s, 31.6f, 1.5f).lh(i, 9.5f, 25.5f, 6, i + 0.35f, 7.5f - s, 31.6f, 1.5f);
			k.hips(i, 0, -2, 0, i + 0.4f, 0, 0, 0);
			k.chest(i, 11, 8 * s, 4 * s, i + 0.4f, -4, 0, 0).one(NOD, i, 16, i + 0.4f, -10);
		}
		k.one(AIR, 3.1f, 0, 3.5f, 6, 3.9f, 0).one(RF + 1, 3.12f, 0, 3.5f, 2.5f, 3.88f, 0).one(LF + 1, 3.12f, 0, 3.5f, 1, 3.88f, 0).one(LF + 2, 3.12f, 0, 3.5f, -4, 3.88f, 0).one(RF + 2, 3.12f, 0, 3.5f, 2, 3.88f, 0);
		k.hips(3, 0, -3.6f, 0, 3.15f, 0, -0.4f, 0, 3.5f, 0, -0.6f, 0, 3.88f, 0, -0.5f, 0).chest(3, 20, 0, 0, 3.5f, -10, 0, 0).one(NOD, 3, 12, 3.5f, -14);
		k.hands(2.62f, 13.5f, 26, 4, 2.98f, 11, 18, 3, 3.3f, 14, 24, 4, 3.65f, 9.5f, 31, 1);
		k.mirror();
		k.wave(TILT, 5, 2, 0);
		add("rave_arms", "Rave pulse", G, "Epic", k);
	}

	/** Sinks into the crook of one arm while the other shoots up, holds, brushes the shoulder clean, changes sides. */
	private static void elbowTuck() {
		Keys k = Keys.beats(8).weight(0.6f, 0.15f).lag(0, 0.02f);
		k.stand(4, 0, 4, 0);
		k.rh(0, -3, 28.6f, 6.4f, 0.2f, -2.4f, 28, 6.4f, 1.4f, -2.4f, 28, 6.4f, 2, -4.6f, 23.6f, 4, 2.25f, -7, 21, 5, 2.55f, -4.6f, 23.6f, 4, 2.8f, -7, 21, 5, 3.35f, 5, 16, 6);
		k.lh(0, 13, 29.4f, -1, 0.2f, 12.6f, 29, -1, 1.4f, 12.6f, 29, -1, 2, 8, 14, 2, 2.8f, 8, 14, 2, 3.35f, 7, 15, 4);
		k.chest(0, 15, -26, -10, 0.2f, 13, -23, -8, 1.4f, 13, -23, -8, 2, 2, -8, 3, 2.8f, 2, -8, 3, 3.35f, 4, 0, 0);
		k.head(0, 30, -30, -10, 0.2f, 28, -30, -8, 1.4f, 28, -30, -8, 2.05f, 6, -26, -4, 2.8f, 6, -26, -4, 3.35f, 0, 0, 0);
		k.hips(0, -1.6f, -3.35f, 0, 0.2f, -1.5f, -2.8f, 0, 1.4f, -1.5f, -2.8f, 0, 2, 1.4f, -0.6f, 0, 2.8f, 1.4f, -0.6f, 0, 3.35f, 0, -1.4f, 0);
		k.hipRot(0, 4, -10, 3, 1.4f, 4, -10, 3, 2, 0, 0, -5, 2.8f, 0, 0, -5, 3.35f, 0, 0, 0);
		k.r(1.6f, 2, 3, 0, 1).l(3.2f, 3.6f, 4, 0, 0.8f).r(3.45f, 3.95f, 4, 0, 1);
		k.one(LF, 1.5f, 4);
		k.mirror();
		k.stand(4, 0, 4, 0);
		add("elbow_tuck", "Elbow tuck", G, "Epic", k);
	}

	/** A strut on the spot, one foot in front of the other, a pose with a look, a turn, and on. */
	private static void catwalk() {
		Keys k = Keys.beats(16).slides().lag(0.12f, 0.1f);
		for (int f = 0; f < 2; f++) {
			int c = f == 0 ? RF : LF;
			for (int i = 0; i < 4; i++) {
				float t = 2 * i + f;
				if (t >= 7) break;
				// lands in front on t, glides back under the body, lifts and swings through
				k.tri(c, t, 0.5f, 0, 4.5f, t + 1.05f, 0.9f, 0, -4, t + 1.5f, 2.2f, 1.9f, 0);
			}
		}
		k.tri(RF, 7.05f, 0.9f, 0, -4, 7.5f, 3.5f, 1.4f, 0, 8, 4.5f, 0, 0.5f).tri(LF, 7, 1, 0, 1, 8, 1, 0, 1);
		k.tri(RF, 10.3f, 4.5f, 0, 0.5f, 10.8f, 1, 1.3f, 2.5f, 11.2f, 0.4f, 0, 3).tri(LF, 11, 1, 0, 1, 12.6f, 1.6f, 0, -1);
		k.tri(RF, 12.6f, 1.2f, 0, 1.5f, 13.3f, 4, 0, 1.5f, 15.3f, 4, 0, 1.5f, 15.6f, 2.4f, 1.6f, 3).tri(LF, 13.4f, 2, 0, -1, 15.4f, 2, 0, -1, 15.7f, 1.6f, 0, -2);
		k.one(TURN, 0, 0, 11, 0, 11.3f, -10, 12.9f, 366, 13.3f, 360);
		k.wave(SX, 2, 2, 0, 0, 7.2f).wave(HR, -8, 2, 0.05f, 0, 7.2f).wave(CR, 7, 2, 0.15f, 0, 7.2f).wave(HYAW, -13, 2, 0, 0, 7.2f).wave(CYAW, 20, 2, 0, 0, 7.2f).wave(BEND, -0.7f, 1, 0.1f, 0, 7.2f);
		k.hips(0, 0, -0.4f, 0, 7, 0, -0.4f, 0, 8, 3, -0.8f, 0, 8.4f, 2.6f, -0.5f, 0, 10.3f, 2.6f, -0.5f, 0, 11.2f, 0, -1.8f, 0, 12, 0, 0.2f, 0, 13.2f, -1.6f, -1.2f, 0, 15.2f, -1.6f, -0.8f, 0);
		k.hipRot(0, -2, 0, 0, 7, -2, 0, 0, 8, 0, 6, -11, 10.3f, 0, 6, -10, 11.3f, 0, 0, 0, 13.2f, 0, -8, 9, 15.2f, 0, -8, 8);
		k.chest(0, -4, 0, 0, 7, -4, 0, 0, 8, -4, -6, 13, 10.3f, -4, -10, 12, 11.2f, 4, -18, 0, 12.2f, 0, 10, 0, 13.2f, -6, 10, -12, 15.2f, -5, 8, -10);
		k.head(0, -3, 0, 0, 7, -3, 0, 0, 8, -6, -18, 6, 9, -6, -18, 6, 9.6f, -4, 14, 8, 10.4f, -4, 14, 8, 11.2f, 0, -10, 0, 12.4f, 0, 24, 0, 13.3f, -8, 4, -8, 14.2f, -8, 4, -8, 14.6f, 6, 4, -8, 15, -6, 4, -6);
		k.rh(0, 8, 14, 1, 7, 8, 14, 1, 7.45f, 13, 22, 5, 8, 5, 30, -2.6f, 10.4f, 5, 30, -2.6f, 10.85f, 13, 23, 5, 11.4f, 10, 17, 4, 12, 3, 17, 6, 13.2f, 7.5f, 14.6f, 3.2f, 15.2f, 7.5f, 14.6f, 3.2f);
		k.lh(0, 8, 14, 1, 7, 8, 14, 1, 8, 7.5f, 14.6f, 3.2f, 10.4f, 7.5f, 14.6f, 3.2f, 11.2f, 10, 17, 3, 12, 3, 18.5f, 6, 13.2f, 13, 20, 1.5f, 13.6f, 12.4f, 19.6f, 2, 15.2f, 12.4f, 19.6f, 2);
		k.wave(RH + 2, -4.4f, 2, 0, 0, 7).wave(LH + 2, 4.4f, 2, 0, 0, 7).wave(RH, 1, 2, 1, 0, 7).wave(LH, 1, 2, 0, 0, 7);
		add("catwalk", "Catwalk", G, "Epic", k);
	}
}
