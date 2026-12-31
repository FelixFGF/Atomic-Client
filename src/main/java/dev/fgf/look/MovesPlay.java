package dev.fgf.look;

import static dev.fgf.look.Keys.*;
import static dev.fgf.look.Moves.add;
import static dev.fgf.look.Moves.cos;
import static dev.fgf.look.Moves.path;
import static dev.fgf.look.Moves.sin;

/** Everything that is not a dance. Mostly seconds, the ones that go with music count beats. */
final class MovesPlay {
	private MovesPlay() {
	}

	static void all() {
		hello();
		overThere();
		slowClap();
		thumbsUp();
		shrug();
		ponder();
		ohNo();
		salute();
		bow();
		seat();
		floorLaugh();
		airGuitar();
		juggle();
		pushUps();
		shamble();
		shadowBox();
		glassWall();
		victoryJump();
		micDrop();
		lotus();
		doze();
		tea();
		umbrella();
		leanBack();
		blade();
		conductor();
		electron();
	}

	// ---- gestures, free for everybody ----

	/** A big wave, a small lean towards the other one, and a second, shorter wave. */
	private static void hello() {
		Keys k = Keys.secs(4).lag(0.05f, 0.08f);
		k.stand(2.4f, 0, 2.4f, 0);
		k.rh(0, 12, 29.5f, 2, 1.9f, 12, 29.5f, 2, 2.3f, 10.5f, 24, 5, 2.7f, 11.5f, 28.5f, 3.5f, 3.5f, 11.5f, 28.5f, 3.5f);
		k.wave(RH, 2.6f, 0.5f, 0.25f, 0, 2.1f).wave(RH + 1, -0.9f, 0.25f, 0.125f, 0, 2.1f).wave(RH, 2.2f, 0.4f, 0.1f, 2.6f, 3.9f);
		k.lh(0, 7.4f, 13, 0.6f, 2, 7.4f, 13, 0.6f, 2.8f, 8, 13.2f, -1, 3.5f, 8, 13.2f, -1);
		k.hips(0, 1.2f, -0.2f, 0, 1.8f, 1, -0.2f, 0, 2.3f, -0.4f, -1.1f, 0, 2.9f, -1.2f, -0.4f, 0.6f, 3.5f, -1.1f, -0.4f, 0.6f);
		k.hipRot(0, 0, 0, -3, 1.8f, 0, 0, -3, 2.9f, 3, 6, 3, 3.5f, 3, 6, 3);
		k.chest(0, -2, 6, 6, 1.8f, -2, 6, 6, 2.3f, 7, 0, 0, 2.9f, 6, -8, -7, 3.5f, 6, -8, -7);
		k.head(0, -3, -4, 9, 1.8f, -3, -4, 9, 2.3f, 9, 0, 0, 2.9f, -4, 3, -9, 3.5f, -4, 3, -9);
		add("hello", "Hello there", "Gestures", "Common", k);
	}

	/** Spots something, points, looks back whether you follow, and points again with more weight. */
	private static void overThere() {
		Keys k = Keys.secs(5).weight(0.6f, 0.1f).lag(0.02f, 0);
		k.stand(2.4f, 0, 2.4f, 0);
		k.r(0.35f, 0.75f, 4.4f, 3.4f, 1.4f).r(3.9f, 4.4f, 2.4f, 0, 1.2f);
		k.rh(0, 7.2f, 13, 1, 0.3f, 7, 16, -1, 0.42f, 8, 18, 3, 0.75f, 9.4f, 24, 8.6f, 0.95f, 9.2f, 23.5f, 8.4f, 1.6f, 9.2f, 23.5f, 8.4f, 2.05f, 7.5f, 21, 6.4f, 2.4f, 9.4f, 24.2f, 8.8f, 2.65f, 8.4f, 22.6f, 7.4f, 2.95f, 9.4f, 24.2f, 8.8f, 3.6f, 9.2f, 23.5f, 8.4f, 4.4f, 7.4f, 13.4f, 1.6f);
		k.lh(0, 7.2f, 13, 1, 0.75f, 8.4f, 13.4f, -2.4f, 1.6f, 8.2f, 13.4f, -2, 2.2f, 6.8f, 15, 3.4f, 3.6f, 6.8f, 15, 3.4f, 4.4f, 7.2f, 13, 1);
		k.chest(0, 2, 0, 0, 0.3f, 3, 14, 0, 0.75f, 7, -8, 5, 1.6f, 6, -6, 4, 2.05f, 1, 2, 0, 2.4f, 8, -9, 5, 2.65f, 5, -5, 3, 2.95f, 8, -9, 5, 3.6f, 6, -6, 4, 4.4f, 1, 0, 0);
		k.head(0, 0, 0, 0, 0.25f, -2, 24, 0, 1.2f, -2, 24, 2, 1.65f, 2, -26, -4, 2.2f, 2, -26, -4, 2.45f, 9, -24, -4, 2.7f, 0, -10, 0, 3, -2, 24, 3, 3.6f, -2, 24, 3, 4.4f, 0, 0, 0);
		k.one(HYAW, 0, 0, 0.75f, 9, 3.6f, 9, 4.4f, 0).one(BEND, 0, -0.2f, 0.35f, -1, 0.8f, -0.8f, 3.6f, -0.6f, 4.1f, -0.9f, 4.6f, -0.2f);
		add("over_there", "Over there", "Gestures", "Common", k);
	}

	/** One clap every second or so, with a long look in between. The last one comes with a shake of the head. */
	private static void slowClap() {
		Keys k = Keys.secs(4.8f).lag(0, 0.06f);
		k.stand(2.6f, 0, 2.6f, 0.6f);
		for (int i = 0; i < 4; i++) {
			float t = 1.2f * i + 0.6f;
			// open slowly, close fast, stick for a moment
			k.rh(t, 1.6f, 20, 7.4f, t + 0.16f, 1.9f, 19.8f, 7.4f, t + 0.7f, 6.2f, 21, 7.4f, t + 0.88f, 6.4f, 21.2f, 7.4f);
			k.lh(t, 2, 19.2f, 7.4f, t + 0.16f, 2.2f, 19, 7.4f, t + 0.7f, 5, 17.4f, 7.2f, t + 0.88f, 5, 17.3f, 7.2f);
			k.one(BEND, t - 0.15f, -0.1f, t + 0.06f, -0.9f, t + 0.6f, -0.2f).one(CP, t - 0.2f, -2, t + 0.06f, 4, t + 0.6f, 0).one(NOD, t - 0.2f, -4, t + 0.1f, 7, t + 0.6f, 0);
		}
		k.one(SX, 0, 1.1f, 2, 1.1f, 2.8f, -1.1f, 4.2f, -1.1f).one(HR, 0, -4, 2, -4, 2.8f, 4, 4.2f, 4).one(CR, 0, 4, 2, 4, 2.8f, -4, 4.2f, -4);
		k.one(LOOK, 0, 0, 2.5f, 0, 3.05f, 15, 3.4f, -13, 3.75f, 11, 4.1f, 0).one(TILT, 0, 6, 2, 6, 2.9f, -5, 4.2f, -5);
		k.one(CYAW, 0, 5, 2, 5, 2.8f, -6, 4.2f, -6);
		add("slow_clap", "Slow clap", "Gestures", "Common", k);
	}

	/** Swings the fist up from the hip, gives it a push and a nod. */
	private static void thumbsUp() {
		Keys k = Keys.secs(3.6f).lag(0.02f, 0.08f);
		k.stand(2.4f, 0, 3, 0);
		k.rh(0, 7.6f, 13.4f, -1.5f, 0.22f, 8.2f, 14, -4, 0.45f, 8, 16, 4.5f, 0.72f, 5.6f, 24.6f, 8.4f, 0.95f, 5.8f, 23.4f, 8.2f, 1.45f, 5.8f, 23.4f, 8.2f, 1.7f, 6, 21.8f, 7.6f, 1.95f, 5.6f, 25.2f, 9, 2.2f, 5.8f, 24, 8.6f, 2.85f, 5.8f, 24, 8.6f, 3.25f, 7.6f, 15, 3);
		k.lh(0, 7, 14.6f, 2.6f, 0.7f, 6.6f, 15, 3.4f, 2.9f, 6.6f, 15, 3.4f);
		k.hips(0, 0, -0.2f, 0, 0.25f, -0.7f, -1.2f, 0, 0.7f, 1.2f, 0, 0.6f, 1.45f, 1.2f, -0.3f, 0.6f, 1.7f, 1, -1, 0.4f, 1.95f, 1.5f, 0, 0.9f, 2.85f, 1.4f, -0.2f, 0.9f, 3.3f, 0.2f, -0.6f, 0);
		k.chest(0, 0, 2, 0, 0.25f, 5, 16, 0, 0.72f, -4, -12, 4, 1.45f, -3, -10, 3, 1.7f, 2, -4, 0, 1.95f, -5, -13, 5, 2.85f, -4, -12, 4, 3.3f, 3, 0, 0);
		k.head(0, 0, 0, 0, 0.25f, 5, -4, 0, 0.72f, -5, 8, 7, 1.45f, -5, 8, 7, 1.7f, 9, 8, 7, 1.95f, -6, 8, 10, 2.85f, -5, 8, 9, 3.3f, 2, 0, 0);
		k.one(HR, 0, 0, 0.8f, -5, 2.85f, -5, 3.3f, 0);
		add("thumbs_up", "Thumbs up", "Gestures", "Common", k);
	}

	/** Shoulders to the ears, palms out, a look to each side, and everything drops. */
	private static void shrug() {
		Keys k = Keys.secs(3.4f).lag(0.05f, 0.03f);
		k.stand(2.6f, 0, 2.6f, 0);
		k.one(RSHRUG, 0, 0, 0.12f, -0.3f, 0.45f, 2.3f, 0.6f, 2, 1.7f, 2, 2.1f, -0.5f, 2.5f, 0).one(LSHRUG, 0, 0, 0.14f, -0.3f, 0.5f, 2.3f, 0.66f, 2, 1.7f, 2, 2.1f, -0.5f, 2.5f, 0);
		k.hands(0, 7, 13, 1.4f, 0.14f, 6.4f, 13.4f, 2.4f, 0.5f, 12.6f, 19.4f, 4.6f, 0.7f, 12.2f, 18.8f, 4.8f, 1.7f, 12.2f, 18.8f, 4.8f, 2.15f, 8, 13.2f, 0.4f, 2.45f, 7, 13, 1.4f);
		k.hips(0, 0, -0.2f, 0, 0.15f, 0, -1, 0, 0.5f, 0.8f, 0, -0.4f, 1.1f, -0.8f, 0, -0.4f, 1.7f, -0.6f, 0, -0.4f, 2.15f, 0, -1.4f, 0, 2.6f, 0, -0.2f, 0);
		k.chest(0, 1, 0, 0, 0.15f, 5, 0, 0, 0.5f, -5, 5, 4, 1.1f, -4, -5, -4, 1.7f, -4, -3, -3, 2.15f, 8, 0, 0, 2.7f, 1, 0, 0);
		k.head(0, 0, 0, 0, 0.5f, 5, 15, 13, 0.75f, 4, 14, 12, 1.15f, 4, -14, -12, 1.7f, 4, -13, -12, 2.15f, 12, 0, 0, 2.6f, 3, 6, 0, 2.85f, 3, -6, 0, 3.15f, 0, 0, 0);
		add("big_shrug", "Shrug it off", "Gestures", "Common", k);
	}

	/** Hand at the chin, elbow in the other hand. Looks up, doubts, taps the foot, and has it. */
	private static void ponder() {
		Keys k = Keys.secs(7).lag(0, 0);
		k.stand(2.4f, 0, 3, 0.8f);
		k.rh(0, 1.6f, 24.4f, 6, 4.9f, 1.6f, 24.4f, 6, 5.15f, 3.4f, 24, 7.6f, 5.4f, 6.4f, 29.4f, 5.6f, 5.6f, 6.6f, 28.6f, 6, 6.1f, 6.6f, 28.6f, 6, 6.6f, 3.2f, 24.4f, 7);
		k.wave(RH + 2, 0.7f, 0.5f, 0, 0.9f, 2.4f);
		k.lh(0, -0.6f, 18.6f, 6.4f, 4.9f, -0.6f, 18.6f, 6.4f, 5.4f, 5, 17, 6, 6.1f, 5, 17, 6, 6.6f, 0.4f, 18.4f, 6.8f);
		k.hips(0, -1.3f, -0.3f, 0, 2.3f, -1.3f, -0.3f, 0, 3, 1.2f, -0.4f, 0, 4.8f, 1.2f, -0.4f, 0, 5.15f, 0.4f, -1.3f, 0, 5.4f, 0, 0.1f, 0.4f, 6.1f, 0, 0, 0.4f, 6.6f, -1, -0.6f, 0);
		k.hipRot(0, 0, -4, 4, 2.3f, 0, -4, 4, 3, 0, 5, -4, 4.8f, 0, 5, -4, 5.4f, 0, 0, 0, 6.1f, 0, 0, 0);
		k.chest(0, 3, 6, -5, 2.3f, 3, 6, -5, 3, 5, -7, 4, 4.8f, 6, -7, 4, 5.15f, 9, 0, 0, 5.4f, -4, 0, 0, 6.1f, -3, 0, 0);
		k.head(0, 7, 4, -4, 0.7f, -13, 18, -7, 2.2f, -13, 18, -7, 3, 9, -14, 8, 4.6f, 10, -10, 9, 5.15f, 12, 0, 0, 5.4f, -9, 0, 0, 6.1f, -7, 0, 0, 6.6f, 6, 2, 0);
		k.one(LTOE, 0, 14, 7, 14);
		// the foot taps while the weight is on the other side
		k.one(LF + 1, 3.2f, 0, 3.35f, 0.9f, 3.5f, 0, 3.65f, 0.9f, 3.8f, 0, 3.95f, 0.9f, 4.1f, 0);
		add("ponder", "Ponder", "Gestures", "Common", k);
	}

	/** Sees it, the hand comes up, the head falls into it and shakes, and the arm drops with a sigh. */
	private static void ohNo() {
		Keys k = Keys.secs(5).lag(0, 0);
		k.stand(2.4f, 0, 2.6f, 0.6f);
		k.rh(0, 7.2f, 13, 0.8f, 0.3f, 8.5f, 16, 4, 0.55f, 5.4f, 24, 8.4f, 0.8f, 0.8f, 27.6f, 5.6f, 3, 0.8f, 26.8f, 5.6f, 3.35f, 3.6f, 22, 8, 3.75f, 7.4f, 13, 2.6f, 4, 7.2f, 13, -1, 4.3f, 7.2f, 13, 0.8f);
		k.lh(0, 7.2f, 13, 0.8f, 0.9f, 6.8f, 13, 1.4f, 3, 6.8f, 13, 1.6f, 3.8f, 7.6f, 13.2f, -1, 4.3f, 7.2f, 13, 0.8f);
		k.chest(0, 0, 0, 0, 0.35f, -4, 3, 0, 0.85f, 14, -9, 3, 1.1f, 12, -8, 3, 3, 15, -8, 3, 3.5f, 2, 0, 0, 3.95f, 13, 0, 0, 4.5f, 2, 0, 0);
		k.head(0, 0, 0, 0, 0.35f, -7, 0, 0, 0.85f, 23, 0, 0, 1.2f, 19, 0, 3, 3, 22, 0, 3, 3.5f, -9, 0, 0, 3.95f, 16, 0, 0, 4.5f, 0, 0, 0);
		k.wave(LOOK, 9, 0.7f, 1.55f, 1.2f, 3.05f).wave(CYAW, 3, 0.7f, 1.6f, 1.2f, 3.05f);
		k.one(RSHRUG, 0, 0, 3.2f, 0, 3.5f, 1.4f, 3.95f, -0.6f, 4.4f, 0).one(LSHRUG, 0, 0, 3.2f, 0, 3.5f, 1.4f, 3.95f, -0.6f, 4.4f, 0);
		k.hips(0, 0, -0.1f, 0, 0.4f, 0, 0, -0.6f, 0.9f, 1, -1.3f, -0.8f, 3, 1.1f, -1.1f, -0.8f, 3.5f, 0, 0, 0, 3.95f, 0, -1.4f, -0.6f, 4.5f, 0, -0.2f, 0);
		add("oh_no", "Oh no", "Gestures", "Common", k);
	}

	/** Heels together, hand up in one go, held without a tremble, and down again. */
	private static void salute() {
		Keys k = Keys.secs(4.6f).lag(0, 0.02f).breath(0.5f);
		k.stand(3, 0, 2.1f, 0);
		k.r(0.35f, 0.62f, 2.1f, 0, 1.3f).r(3.9f, 4.3f, 3, 0, 1);
		k.rh(0, 7.2f, 13, 0.8f, 0.6f, 6.6f, 12.8f, 0.4f, 0.78f, 10.8f, 19, 5.6f, 0.98f, 5, 30, 4.4f, 1.12f, 5, 29.5f, 4.2f, 2.9f, 5, 29.5f, 4.2f, 3.06f, 7.4f, 27, 8, 3.3f, 8.4f, 17, 5.2f, 3.55f, 6.6f, 12.8f, 0.4f, 3.9f, 6.6f, 12.8f, 0.4f);
		k.lh(0, 7.2f, 13, 0.8f, 0.62f, 6.4f, 12.8f, 0, 3.8f, 6.4f, 12.8f, 0);
		k.hips(0, 0.4f, -0.3f, 0, 0.4f, -1, -0.7f, 0, 0.66f, 0, 0.2f, 0.3f, 3.8f, 0, 0.2f, 0.3f, 4.2f, 0, -0.6f, 0);
		k.chest(0, 2, 0, 0, 0.4f, 4, 0, 0, 0.7f, -5, 0, 0, 0.98f, -6, -3, 0, 2.9f, -5, -2, 0, 3.8f, -5, 0, 0, 4.2f, 3, 0, 0);
		k.head(0, 0, 0, 0, 0.4f, 4, 0, 0, 0.7f, -4, 0, 0, 3.8f, -4, 0, 0, 4.2f, 3, 0, 0);
		add("honour_salute", "Honour salute", "Gestures", "Common", k);
	}

	/** One arm sweeps out and across the belly, the other goes behind the back, one foot slides behind. */
	private static void bow() {
		Keys k = Keys.secs(5).weight(0.5f, 0.1f).lag(0.02f, 0.1f);
		k.stand(2.2f, 0, 2.2f, 0);
		k.l(0.4f, 0.95f, 2.8f, -4, 0.7f).l(3.3f, 3.9f, 2.2f, 0, 0.7f);
		k.rh(0, 7.2f, 13, 0.8f, 0.5f, 13, 21.5f, 3, 0.8f, 13, 22, 4, 1.35f, 1, 16.6f, 6.4f, 2.6f, 0.6f, 16.4f, 6.2f, 3.2f, 6, 18, 7.4f, 3.7f, 12, 18, 3.4f, 4.4f, 7.2f, 13, 0.8f);
		k.lh(0, 7.2f, 13, 0.8f, 0.8f, 9, 14, -3, 1.35f, 4.4f, 15, -5.4f, 2.7f, 4.4f, 15, -5.4f, 3.5f, 9, 14, -3, 4.3f, 7.2f, 13, 0.8f);
		k.hipRot(0, 0, 0, 0, 0.6f, -3, 0, 0, 1.5f, 28, 0, 0, 2.5f, 28, 0, 0, 3.5f, 0, 0, 0);
		k.chest(0, 0, 0, 0, 0.6f, -7, 10, 0, 1.5f, 34, -4, 0, 1.75f, 31, -4, 0, 2.5f, 32, -4, 0, 3.5f, -4, 0, 0, 4.2f, 0, 0, 0);
		k.head(0, 0, 0, 0, 0.6f, -7, 0, 0, 1.55f, 20, 0, 0, 2.5f, 18, 0, 0, 3.3f, -9, 0, 0, 4.2f, 0, 0, 0);
		k.hips(0, 0, -0.1f, 0, 0.6f, 0, 0, 0.5f, 1.5f, 0, -1.2f, -2.4f, 2.5f, 0, -1.1f, -2.4f, 3.5f, 0, 0, 0.3f, 4.2f, 0, -0.2f, 0);
		add("deep_bow", "Deep bow", "Gestures", "Common", k);
	}

	/** On the ground, leaning back on both hands, legs swinging in turn, looking at the clouds. */
	private static void seat() {
		Keys k = Keys.secs(8).lag(0, 0.1f);
		k.one(FLOOR, 0, 1).one(HIPS, 0, 2.2f).one(RSTAGE, 0, 1).one(LSTAGE, 0, 1);
		k.hipRot(0, -14, 0, 0).one(SZ, 0, -3);
		k.chest(0, -9, 4, 2, 2, -8, 4, 2, 4, -11, -4, -2, 6, -10, -4, -2);
		k.rh(0, 9, 1.4f, -9.4f).lh(0, 9, 1.4f, -9.4f);
		k.tri(RF, 0, 2.6f, 3.4f, 8.6f).tri(LF, 0, 2.6f, 3.4f, 8.6f);
		k.wave(RF + 1, 2.1f, 1.6f, 0).wave(LF + 1, 2.1f, 1.6f, 0.8f).wave(RF, 0.7f, 1.6f, 0.4f).wave(LF, 0.7f, 1.6f, 1.2f);
		k.head(0, 10, 0, 6, 1.8f, 9, 0, 7, 2.6f, -14, 22, 6, 4, -16, 22, 6, 5, -14, -20, -7, 6.4f, -13, -20, -7, 7.4f, 10, 0, 4);
		k.wave(HYAW, 3, 1.6f, 0.05f).wave(CYAW, -4, 1.6f, 0.1f).wave(HR, 1.6f, 1.6f, 0.1f);
		k.wave(TILT, 2.5f, 1.6f, 0.2f);
		add("take_seat", "Take a seat", "Gestures", "Common", k);
	}

	// ---- funny and troll ----

	/** On the back, holding the belly, rolling from side to side, one leg after the other in the air. */
	private static void floorLaugh() {
		Keys k = Keys.secs(4.8f).lag(0.03f, 0.05f).breath(0);
		k.one(FLOOR, 0, 1).one(HIPS, 0, 3).wave(HIPS, 0.75f, 1.2f, 0).one(SZ, 0, 4);
		k.hipRot(0, -88, 0, 0).wave(HYAW, 30, 2.4f, 0).wave(HR, 5, 2.4f, 0.3f).wave(SX, 2, 2.4f, 0.1f);
		k.chest(0, 12, 0, 0).wave(CP, 7, 0.3f, 0).wave(CP, 6, 1.2f, 0.3f).wave(CYAW, 9, 2.4f, 0.25f);
		k.head(0, 10, 0, 0).wave(NOD, 9, 0.3f, 0.06f).wave(NOD, 12, 1.2f, 0.6f).wave(LOOK, 16, 2.4f, 0.4f).wave(TILT, 8, 2.4f, 0.1f);
		k.wave(RSHRUG, 0.7f, 0.3f, 0).wave(LSHRUG, 0.7f, 0.3f, 0);
		// belly; every second time one hand beats the ground
		k.rh(0, 2.4f, 15.4f, 4.6f, 2.5f, 2.4f, 15.4f, 4.6f, 2.8f, 9, 19, 6.6f, 3.05f, 13.4f, 17.6f, 0, 3.3f, 11.4f, 19, 6, 3.55f, 13.4f, 17.6f, 0, 3.8f, 11.4f, 19, 6, 4.05f, 13.4f, 17.6f, 0, 4.4f, 6, 17, 7);
		k.lh(0, 2.4f, 16.6f, 4.8f).wave(LH + 1, 0.5f, 0.3f, 0.1f);
		k.tri(RF, 0, 3, 9, 13, 0.6f, 3.4f, 13, 11, 1.2f, 3, 6, 14.4f, 1.8f, 3.2f, 3.4f, 15, 2.4f, 3, 9, 13, 3, 3.4f, 13, 11, 3.6f, 3, 6, 14.4f, 4.2f, 3.2f, 3.4f, 15);
		k.tri(LF, 0, 3, 6, 14.4f, 0.6f, 3.2f, 3.4f, 15, 1.2f, 3, 9, 13, 1.8f, 3.4f, 13, 11, 2.4f, 3, 6, 14.4f, 3, 3.2f, 3.4f, 15, 3.6f, 3, 9, 13, 4.2f, 3.4f, 13, 11);
		add("floor_laugh", "Rolling laugh", "Funny", "Rare", k);
	}

	/** Strumming with a nodding head, a windmill of the arm, and a kneel into the long note. */
	private static void airGuitar() {
		Keys k = Keys.beats(16).weight(0.5f, 0.15f).lag(0, 0.08f);
		k.stand(4.4f, 0, 4.4f, 1.5f);
		k.lh(0, 10.6f, 21, 6.4f, 1.8f, 10.6f, 21, 6.4f, 2, 8.6f, 19.6f, 6.8f, 3.8f, 8.6f, 19.6f, 6.8f, 4, 10.6f, 21, 6.4f, 5.8f, 10.6f, 21, 6.4f, 6, 7.4f, 18.8f, 6.8f, 7.5f, 7.4f, 18.8f, 6.8f, 8, 10.6f, 22, 6, 11.6f, 10.6f, 22, 6, 12, 8, 21.6f, 7.4f, 13, 6.4f, 20.4f, 7.6f, 14, 8, 21.6f, 7.4f, 15, 9.4f, 21.4f, 7);
		// strum on the half beats
		k.rh(0, 3, 15.4f, 5.6f, 7.4f, 3, 15.4f, 5.6f);
		k.wave(RH + 1, -1.9f, 0.5f, 0, 0.1f, 7.6f).wave(RH, 0.8f, 0.5f, 0.1f, 0.1f, 7.6f);
		// windmill, two times round
		path(k, RH + 1, 8, 11.75f, 0.25f, t -> 21.6f - 8.6f * cos((t - 8) / 2));
		path(k, RH, 8, 11.75f, 0.25f, t -> 7.5f + 3.2f * sin((t - 8) / 2) * sin((t - 8) / 2));
		path(k, RH + 2, 8, 11.75f, 0.25f, t -> 1.6f - 7.4f * sin((t - 8) / 2));
		// the long note, shaking
		k.rh(12.1f, 3, 15, 5.6f, 15, 3, 15.4f, 5.6f).wave(RH + 1, -1.1f, 0.25f, 0, 12.4f, 15.2f).wave(LH, 0.5f, 0.25f, 0, 12.4f, 15);
		k.r(7.3f, 7.8f, 5, 0, 1.8f).l(11.5f, 12, 3.4f, 5, 2.4f).l(15.2f, 15.7f, 4.4f, 1.5f, 1.8f).r(14.9f, 15.3f, 4.4f, 0, 1.6f);
		k.wave(BEND, -0.7f, 1, 0, 0, 11.6f).one(BEND, 0, -1.6f, 7.4f, -1.6f, 11.5f, -1.2f, 12.1f, -4, 14.6f, -3.8f, 15.2f, -1.6f);
		k.chest(0, 8, 10, 0, 7.4f, 8, 10, 0, 8, 0, 8, 4, 11.5f, 0, 8, 4, 12.1f, -16, 4, 6, 14.6f, -20, 4, 8, 15.4f, 6, 8, 0);
		k.hipRot(0, 0, -8, 0, 7.4f, 0, -8, 0, 12, -8, -6, 0, 14.6f, -10, -6, 0, 15.4f, 0, -8, 0);
		k.wave(CR, 4, 2, 0, 0, 7.6f).wave(CP, 5, 1, 0.05f, 0, 11.7f);
		k.head(0, 6, -4, 0, 7.4f, 6, -4, 0, 8, 0, 8, 0, 11.5f, 0, 8, 0, 12.1f, -16, 0, 8, 14.6f, -20, 0, -8, 15.4f, 4, 0, 0).wave(NOD, 15, 1, 0.05f, 0, 11.7f);
		add("air_guitar", "Air guitar", "Funny", "Rare", k);
	}

	/** Three balls in the air. The hands scoop, throw inside and catch outside; {@link Fresh} lets the balls fly to match. */
	private static void juggle() {
		Keys k = Keys.secs(4.8f).lag(0, 0.02f);
		k.stand(2.8f, 0, 2.8f, 0);
		// throw at the inside of the circle, right at 0, left half a turn later
		for (int s = 0; s < 2; s++) {
			float o = 0.4f * s;
			int c = s == 0 ? RH : LH;
			path(k, c, 0, 4.75f, 0.1f, t -> 5.4f - 1.9f * cos((t - o) / 0.8f));
			path(k, c + 1, 0, 4.75f, 0.1f, t -> 17.4f + 1.6f * sin((t - o) / 0.8f + 0.16f));
			k.one(c + 2, 0, 7.2f);
		}
		k.wave(BEND, -0.45f, 0.4f, 0.3f).one(BEND, 0, -0.7f);
		k.wave(CR, 2.5f, 0.8f, 0).wave(CYAW, -3, 0.8f, 0.05f).wave(SX, 0.8f, 2.4f, 0);
		k.head(0, -13, 0, 0).wave(LOOK, 5, 0.8f, 0.2f).wave(NOD, -3, 0.4f, 0.2f).wave(TILT, 4, 2.4f, 0.3f);
		k.one(CP, 0, 2, 2.6f, -4, 4, 2);
		add("juggle_balls", "Three balls", "Funny", "Epic", k);
	}

	/** Two clean ones, one that takes all there is, with shaking arms. */
	private static void pushUps() {
		Keys k = Keys.secs(5.6f).lag(0, 0.05f).breath(0);
		k.one(FLOOR, 0, 1).one(RSTAGE, 0, 1).one(LSTAGE, 0, 1);
		k.hands(0, 10.2f, 1.6f, 9.6f);
		k.tri(RF, 0, 2.4f, 0.8f, -11).tri(LF, 0, 2.4f, 0.8f, -11);
		float[] down = {0.5f, 1.7f, 3.1f}, up = {1.05f, 2.3f, 4.9f};
		for (int i = 0; i < 3; i++) {
			float d = down[i], u = up[i];
			k.one(HP, d, 80, d + 0.1f, 80, u, 67, u + 0.15f, 67).one(HIPS, d, 3.6f, d + 0.1f, 3.6f, u, 5.9f, u + 0.15f, 5.9f);
			k.one(CP, d, 1, u, 0).one(NOD, d, -20, u, -32);
		}
		// the last one stops half way
		k.one(HP, 3.8f, 75.5f, 4.2f, 75).one(HIPS, 3.8f, 4.5f, 4.2f, 4.6f).one(CP, 3.8f, -6, 4.2f, -8).one(NOD, 3.3f, -20, 3.9f, -4, 4.3f, -38);
		k.wave(CR, 2, 0.13f, 0, 3.3f, 4.7f).wave(HIPS, 0.12f, 0.1f, 0, 3.3f, 4.7f).wave(HYAW, 4, 0.9f, 0, 3.3f, 4.8f);
		add("pump_it", "Pump it", "Funny", "Rare", k);
	}

	/** Arms out, one leg that does not want to, a head that hangs over. */
	private static void shamble() {
		Keys k = Keys.secs(6).slides().lag(0.12f, 0.18f);
		for (int i = 0; i < 3; i++) {
			float b = 2 * i;
			// right foot steps, left foot is dragged after it
			k.tri(RF, b, 2.8f, 0, 4.6f, b + 1.3f, 2.8f, 0, -3, b + 1.65f, 3.4f, 2.2f, 1.6f);
			k.tri(LF, b + 0.15f, 2.6f, 0, -5.4f, b + 0.45f, 2.8f, 0.3f, -5.6f, b + 1.05f, 3, 0.5f, 1.4f, b + 1.3f, 2.8f, 0, 1.4f);
			k.hips(b, 1.6f, -1.6f, 0.4f, b + 0.5f, 2, -0.5f, 0.6f, b + 1.1f, -0.6f, -1.4f, 0, b + 1.65f, -1.8f, -0.6f, -0.6f);
			k.hipRot(b, 4, -9, -5, b + 1.1f, 4, 8, 4, b + 1.65f, 0, 9, 7);
			k.chest(b, 17, 9, 11, b + 0.6f, 9, 5, 7, b + 1.15f, 15, -8, -5, b + 1.65f, 7, -8, -9);
			k.head(b, 14, -6, 20, b + 0.6f, 4, -8, 23, b + 1.15f, 12, 4, 10, b + 1.65f, 0, 6, 6);
			k.rh(b, 6, 19.6f, 8.6f, b + 0.6f, 5.4f, 23, 9, b + 1.2f, 6.4f, 21.4f, 8.8f, b + 1.65f, 6, 23.4f, 8.8f);
			k.lh(b, 5, 17.4f, 8, b + 0.6f, 5.4f, 19.4f, 8.6f, b + 1.2f, 5, 17, 7.8f, b + 1.65f, 5.6f, 19.8f, 8.6f);
		}
		// once in a while it grabs for somebody
		k.rh(3.7f, 7, 25, 8.4f, 3.95f, 3, 22, 9.6f).head(3.65f, -12, 16, 14, 4.05f, -4, 10, 18);
		add("shamble", "Shamble", "Troll", "Rare", k);
	}

	/** Bounces behind the guard: jab, jab, cross, ducks under one, answers with an uppercut. */
	private static void shadowBox() {
		Keys k = Keys.secs(4.8f).weight(0.4f, 0.1f).lag(0, 0.04f).breath(0.5f);
		k.stand(3, -3, 2.8f, 3);
		float[] g = {4.4f, 23.8f, 6.4f}; // guard
		k.rh(0, g[0], g[1], g[2], 1.12f, g[0], g[1], g[2], 1.24f, 5.2f, 23, 5, 1.4f, -0.6f, 25, 9.8f, 1.48f, -0.6f, 25, 9.8f, 1.75f, g[0], g[1], g[2], 2.9f, 4, 23, 6.4f, 3.12f, 6.6f, 14.4f, 3, 3.3f, 4, 19, 8.6f, 3.42f, 1.6f, 28.6f, 8.4f, 3.55f, 1.6f, 28.4f, 8.2f, 3.9f, g[0], g[1], g[2]);
		k.lh(0, g[0], g[1], g[2], 0.3f, 4.8f, 23.4f, 5.6f, 0.42f, 2.2f, 25, 10, 0.48f, 2.2f, 25, 10, 0.66f, g[0], g[1], g[2], 0.72f, 4.8f, 23.4f, 5.6f, 0.86f, 2, 25.6f, 10.2f, 0.92f, 2, 25.6f, 10.2f, 1.15f, g[0], g[1], g[2], 2.2f, 3.4f, 24.6f, 6.4f, 2.7f, 3.4f, 24.6f, 6.4f, 3.4f, 4.2f, 22.4f, 5.6f, 3.9f, g[0], g[1], g[2]);
		k.one(CYAW, 0, 16, 0.3f, 13, 0.44f, 28, 0.66f, 17, 0.72f, 15, 0.88f, 31, 1.2f, 20, 1.42f, -24, 1.75f, 10, 3.12f, 24, 3.42f, -20, 3.9f, 16);
		k.one(HYAW, 0, 10, 0.44f, 14, 1.2f, 14, 1.44f, -12, 1.8f, 8, 3.12f, 14, 3.44f, -12, 3.95f, 10);
		k.one(CP, 0, 8, 0.44f, 11, 1.42f, 14, 1.8f, 8, 2.35f, 25, 2.75f, 19, 3.12f, 17, 3.42f, -5, 3.9f, 8).one(CR, 0, 0, 1.9f, 0, 2.2f, 17, 2.5f, 0, 2.8f, -14, 3.2f, 5, 3.5f, -3, 3.9f, 0);
		k.one(SX, 0, 0, 1.9f, 0, 2.2f, 2.2f, 2.5f, 0, 2.8f, -2.2f, 3.3f, 0.6f, 3.9f, 0);
		k.one(BEND, 0, -1.6f, 1.95f, -1.6f, 2.2f, -2.6f, 2.5f, -5, 2.8f, -2.6f, 3.12f, -3.6f, 3.42f, -0.4f, 3.9f, -1.6f).wave(BEND, -0.6f, 0.4f, 0.05f, -0.4f, 1.9f).wave(BEND, -0.6f, 0.4f, 0.05f, 3.8f, 5.2f);
		k.one(SZ, 0, 0, 0.44f, 0.8f, 0.7f, 0.3f, 0.88f, 1, 1.42f, 2, 1.9f, 0, 3.42f, 1.2f, 4, 0);
		k.head(0, 4, -14, 0, 1.2f, 4, -18, 0, 1.42f, 2, 18, 0, 1.8f, 4, -10, 0, 2.35f, -10, -10, 0, 3.1f, -4, -16, 0, 3.42f, -6, 12, 0, 3.95f, 4, -14, 0);
		add("shadow_box", "Shadow boxing", "Troll", "Rare", k);
	}

	/** Finds a wall with one hand, feels along it, pushes with all the weight, and it does not move. */
	private static void glassWall() {
		Keys k = Keys.secs(8).weight(0.6f, 0.1f).lag(0, 0.05f);
		k.stand(2.4f, 0, 2.4f, 0);
		// flat on one plane, hand over hand
		k.rh(0, 7, 22, 8.6f, 0.9f, 7, 22, 8.6f, 1.1f, 8, 23.5f, 6.4f, 1.35f, 10.4f, 25.4f, 7.8f, 2.2f, 7.4f, 25.4f, 8.4f, 2.4f, 5.4f, 25, 6.6f, 2.65f, 3, 25, 8.6f, 3.5f, 6.6f, 25, 8.6f, 3.7f, 6.4f, 22, 6.2f, 4, 5, 21, 7.4f, 6, 5, 21.4f, 6.8f, 6.4f, 6.4f, 18, 5, 7.2f, 7, 17, 4.4f, 7.7f, 7.2f, 20, 6);
		k.lh(0, 7, 17, 4.4f, 0.25f, 7, 20, 6, 0.55f, 6.6f, 23.4f, 8.6f, 1.6f, 9, 23.4f, 8, 1.8f, 7, 22, 6.2f, 2.05f, 3.6f, 20.6f, 8.6f, 2.9f, 6.6f, 20.6f, 8.6f, 3.1f, 7, 21, 6.2f, 3.35f, 9.6f, 23, 7.8f, 3.6f, 9.4f, 23, 7.8f, 4, 5, 21, 7.4f, 6, 5, 21.4f, 6.8f, 6.4f, 6.4f, 18, 5, 7.2f, 7, 17, 4.4f);
		k.r(1.0f, 1.45f, 5, 0, 1).l(1.75f, 2.15f, -0.2f, 0, 1).l(2.9f, 3.3f, 2.4f, 0, 1).r(3.35f, 3.75f, 2.4f, -6, 1.4f);
		k.r(6.2f, 6.7f, 2.4f, 0, 1.4f);
		k.hips(0, 0, -0.3f, 0, 3.4f, 0, -0.5f, 0, 4, 0, -1.6f, 1.4f, 4.6f, 0, -2.6f, 1.6f, 5.2f, 0, -1.8f, 2, 5.8f, 0, -2.8f, 1.6f, 6.4f, 0, -0.4f, 0, 7, 0, -0.2f, -0.6f);
		k.hipRot(0, 0, 0, 0, 3.4f, 0, 0, 0, 4, 16, 0, 0, 6, 18, 0, 0, 6.6f, 0, 0, 0);
		k.chest(0, 3, -4, 0, 0.6f, 4, 6, 0, 1.4f, 4, -5, 5, 2.1f, 4, 6, 4, 2.7f, 4, -5, -3, 3.4f, 4, 5, -3, 4, 13, 0, 0, 4.6f, 19, 5, 0, 5.2f, 15, -5, 0, 5.8f, 20, 3, 0, 6.5f, 0, 0, 0, 7, -5, 0, 0);
		k.head(0, 2, 8, 0, 0.6f, 0, -12, 0, 1.4f, -6, 20, 0, 2.1f, 4, -10, 0, 2.7f, -6, -14, 0, 3.4f, 0, 0, 0, 4, 10, 0, 0, 4.6f, 14, 0, 5, 5.8f, 14, 0, -5, 6.5f, -6, 0, 0, 6.9f, 0, 14, 12, 7.5f, 0, 12, 12);
		k.wave(CR, 1.4f, 0.16f, 0, 4.3f, 5.9f);
		add("glass_wall", "Glass wall", "Troll", "Rare", k);
	}

	// ---- victory ----

	/** Winds up low, jumps with the fist up and one leg drawn in, lands deep, pumps the arm twice. */
	private static void victoryJump() {
		Keys k = Keys.secs(3.6f).lag(0.02f, 0.05f);
		k.stand(2.6f, 0, 2.6f, 0);
		k.one(AIR, 0, 0, 0.55f, 0, 0.92f, 9, 1.29f, 0, 3.5f, 0);
		k.tri(RF, 0.55f, 2.6f, 0, 0, 0.92f, 3, 1, -5, 1.27f, 3.6f, 0, 0, 3.1f, 3.6f, 0, 0, 3.3f, 3, 1, 0, 3.5f, 2.6f, 0, 0).tri(LF, 0.55f, 2.6f, 0, 0, 0.92f, 2.4f, 4.6f, 4, 1.27f, 3.6f, 0, 0, 2.75f, 3.6f, 0, 0, 2.9f, 3.1f, 1, 0, 3.05f, 2.6f, 0, 0);
		k.hips(0, 0, -0.5f, 0, 0.36f, 0, -4.4f, -0.8f, 0.58f, 0, 0.2f, 0, 0.92f, 0, -0.4f, 0, 1.27f, 0, -0.6f, 0, 1.48f, 0, -4.4f, -0.5f, 1.8f, 0.4f, -1.2f, 0, 2.05f, 0.8f, -2.2f, 0, 2.3f, 0.4f, -0.8f, 0, 2.55f, 0.8f, -2.2f, 0, 2.9f, 0.6f, -0.6f, 0);
		k.chest(0, 2, 0, 0, 0.36f, 26, 12, 0, 0.62f, -2, -4, 0, 0.92f, -13, -12, -6, 1.27f, 2, -4, 0, 1.48f, 22, 0, 0, 1.8f, -2, 10, 0, 2.05f, 10, -12, 5, 2.3f, -2, 8, 0, 2.55f, 10, -12, 5, 2.9f, -2, 0, 0);
		k.head(0, 0, 0, 0, 0.36f, -4, 0, 0, 0.92f, -22, 8, 0, 1.48f, 4, 0, 0, 1.8f, -8, 0, 0, 2.05f, 9, 0, 0, 2.3f, -6, 0, 0, 2.55f, 9, 0, 0, 2.9f, -4, 0, 0);
		k.rh(0, 7.4f, 13.6f, 1.6f, 0.36f, 8.4f, 14.4f, -4.6f, 0.58f, 8.6f, 17, 5.6f, 0.78f, 8.2f, 28, 7, 0.98f, 7, 32, 1.4f, 1.25f, 7.4f, 31.4f, 2, 1.52f, 9.8f, 23, 7, 1.82f, 8.4f, 25.4f, 7.4f, 2.05f, 6.6f, 17.6f, 5.4f, 2.32f, 8.4f, 25.4f, 7.4f, 2.55f, 6.6f, 17.6f, 5.4f, 2.95f, 7.4f, 17, 5.4f);
		k.lh(0, 7.4f, 13.6f, 1.6f, 0.36f, 8.4f, 14.4f, -4.6f, 0.62f, 9.4f, 16, 3, 0.95f, 11.4f, 18, -3, 1.3f, 12.4f, 20, 1, 1.52f, 9, 14, 3, 2, 7, 15, 3.4f, 2.9f, 7, 15, 3.4f);
		add("victory_jump", "Victory jump", "Victory", "Epic", k);
	}

	/** Last word into the microphone, arm out, hand open. Looks away and leaves it lying there. */
	private static void micDrop() {
		Keys k = Keys.secs(6.4f).weight(0.7f, 0.1f).lag(0, 0.05f);
		k.stand(2.4f, 0, 3, 0.8f);
		k.rh(0, 1.8f, 24.2f, 7, 1.3f, 1.8f, 24.2f, 7, 1.75f, 8, 21.6f, 8.8f, 2.05f, 11.8f, 22.6f, 7, 2.6f, 12, 22.4f, 6.8f, 2.72f, 12, 23.4f, 6.8f, 3.4f, 12, 22.6f, 6.6f, 3.9f, 11, 16.6f, 3.4f, 4.6f, 8.6f, 14.6f, -2, 5.1f, 6, 14, -4.6f, 5.4f, 8.6f, 15.4f, 1, 5.9f, 5, 21, 7.6f);
		k.lh(0, 9.4f, 18, 5, 0.5f, 10.4f, 20, 5.6f, 1, 9, 17, 5, 1.5f, 8, 14.4f, 2, 2.05f, 7, 14.8f, 3, 3, 7, 14.8f, 3, 3.6f, 12.4f, 18, 0, 4.4f, 12, 17.6f, 0, 5.2f, 8, 14.6f, 2);
		k.hips(0, -0.6f, -0.5f, 0.3f, 0.5f, 0.4f, -0.3f, 0.6f, 1.2f, -0.6f, -0.8f, 0.4f, 1.8f, -1, -0.4f, 0, 2.6f, -1.2f, -0.3f, 0, 3.6f, 0, -0.4f, -0.4f, 4.6f, 0, -0.4f, 0, 5.4f, 0, -1, 0);
		k.chest(0, 9, 4, 0, 0.5f, 5, -6, 4, 1.2f, 13, 2, -3, 1.8f, 0, 10, -2, 2.1f, -5, 17, -4, 2.7f, -4, 16, -4, 3.6f, -9, -10, 0, 4.5f, -7, -8, 0, 5.2f, 4, 10, 0);
		k.head(0, 6, 0, 0, 0.5f, 2, 8, 6, 1.2f, 10, -4, -5, 1.8f, 0, -10, 0, 2.2f, -6, -30, -5, 3.1f, -6, -32, -5, 3.7f, -13, -12, 0, 4.5f, -10, 8, 5, 5.2f, 4, 12, 0);
		k.wave(NOD, 4, 0.4f, 0.1f, 0.1f, 1.4f);
		k.l(3.3f, 3.75f, 4.4f, -1.6f, 1.2f).r(3.75f, 4.15f, 4, 0, 1).l(5.1f, 5.55f, 3, 0.8f, 1.2f).r(5.6f, 6, 2.4f, 0, 1);
		add("mic_drop", "Mic drop", "Victory", "Epic", k);
	}

	// ---- chill ----

	/** Legs crossed, a hand's breadth or three above the ground, breathing. */
	private static void lotus() {
		Keys k = Keys.secs(12).lag(0.25f, 0.4f).breath(0.6f);
		k.one(FLOOR, 0, 1).one(HIPS, 0, 9).wave(HIPS, 1.3f, 4, 1);
		k.tri(RF, 0, -3.4f, 7.7f, 6.4f).tri(LF, 0, -2.6f, 6.6f, 4.6f);
		k.wave(RF + 1, 1.3f, 4, 1.15f).wave(LF + 1, 1.3f, 4, 1.15f);
		k.wave(TURN, 9, 12, 2).wave(HR, 3, 6, 0).wave(HP, 2, 4, 0).wave(CR, -3, 6, 0.4f).wave(CP, -3, 4, 1.6f);
		k.hands(0, 9.6f, 14.4f, 5.6f, 6.4f, 9.6f, 14.4f, 5.6f, 7.6f, 13, 23, 2, 8.5f, 8, 31.4f, 1.6f, 9.1f, 2.6f, 30.8f, 5.6f, 10, 1.9f, 21.4f, 7.6f, 10.7f, 2.1f, 20.4f, 7.4f, 11.3f, 6.6f, 17, 7.4f);
		k.wave(RH + 1, 0.4f, 4, 1.4f).wave(LH + 1, 0.4f, 4, 1.4f);
		k.head(0, 5, 0, 0, 6.4f, 5, 0, 0, 8.5f, -13, 0, 0, 10, 9, 0, 0, 10.8f, 9, 0, 0).wave(TILT, 4, 6, 1);
		add("lotus_drift", "Lotus drift", "Chill", "Epic", k);
	}

	/** Falls asleep standing, tips forward, catches itself, pretends nothing happened. */
	private static void doze() {
		Keys k = Keys.secs(8).weight(0.5f, 0.05f).lag(0.08f, 0);
		k.stand(2.4f, 0, 2.4f, 0);
		k.head(0, 6, 0, 3, 1.2f, 15, 4, 7, 1.6f, 11, 4, 7, 2.8f, 25, 6, 12, 3.1f, 22, 6, 12, 4.3f, 36, 6, 15, 4.62f, -14, 0, 0, 4.9f, -5, 0, 0, 5.3f, 0, 30, 0, 5.8f, 0, 28, 0, 6.3f, 0, -26, 0, 6.8f, 0, -24, 0, 7.4f, 0, 0, 0);
		k.chest(0, 3, 0, 0, 1.4f, 8, 0, 3, 2.8f, 14, 0, 6, 4.3f, 27, 0, 8, 4.62f, 2, -8, -4, 4.95f, -4, 0, 0, 6.8f, -2, 0, 0);
		k.hipRot(0, 0, 0, 0, 2.8f, 5, 0, -2, 4.3f, 12, 0, -3, 4.65f, -3, 0, 0, 6.8f, 0, 0, 0);
		k.hips(0, 0, -0.3f, 0, 1.4f, 0.6f, -0.8f, 0.3f, 2.8f, -0.5f, -1.4f, 0.8f, 4.3f, 0.6f, -2.2f, 2, 4.62f, 0, -2.4f, 0, 5, 0, 0, 0, 6.8f, 0, -0.1f, 0);
		k.r(4.34f, 4.6f, 3, 5, 1.6f).r(5.9f, 6.4f, 2.4f, 0, 1);
		k.hands(0, 7, 13, 1.4f, 2.8f, 6.4f, 13, 2.4f, 4.3f, 6, 13.2f, 3.4f, 4.6f, 12.6f, 19.4f, 3.4f, 4.95f, 9.4f, 15, 2, 5.4f, 7.2f, 13.2f, 0.6f);
		// smooths the hair, as if that had been the plan
		k.rh(5.9f, 7.2f, 13.2f, 0.6f, 6.25f, 9.6f, 21, 6, 6.55f, 6.8f, 30.6f, 1.4f, 6.95f, 7.6f, 28.8f, -2.4f, 7.3f, 10.8f, 21, 2, 7.7f, 7.2f, 13.6f, 1);
		add("doze", "Dozing off", "Chill", "Common", k);
	}

	/** Saucer in the left hand, cup in the right: stirs the air, sips, is content. */
	private static void tea() {
		Keys k = Keys.secs(9).lag(0, 0.1f);
		k.stand(2.4f, 0, 2.8f, 1);
		k.lh(0, 2, 18.4f, 7.4f, 2.4f, 2, 18.4f, 7.4f, 3.2f, 3, 19.6f, 7.6f, 5, 3, 19.6f, 7.6f, 6, 2, 18.4f, 7.4f);
		k.rh(0, 0.6f, 20.6f, 7.6f, 1.6f, 0.6f, 20.6f, 7.6f, 2.2f, 3, 22.4f, 8.6f, 2.8f, 3.1f, 24.6f, 8, 3.1f, 3, 25, 7.8f, 4.2f, 3, 25.6f, 7.8f, 4.7f, 3.6f, 23, 8.6f, 5.4f, 5.6f, 22, 8, 6.6f, 5.6f, 22, 8, 7.2f, 7, 24.4f, 7.8f, 7.6f, 6.4f, 23.2f, 8, 8.4f, 1.6f, 21.4f, 7.8f);
		k.one(SX, 0, -1, 2, -1, 3, 0, 5, 1, 7.8f, 1).one(HR, 0, 4, 2, 4, 5, -4, 7.8f, -4).one(BEND, 0, -0.4f, 3, -0.1f, 4.4f, 0, 5.4f, -0.8f, 7.2f, -0.2f);
		k.chest(0, 4, 5, -4, 1.8f, 4, 5, -4, 3.1f, -3, 0, 0, 4.2f, -7, 0, 0, 5.4f, 5, -5, 4, 6.6f, 3, -5, 4, 7.2f, -3, -8, 5, 8, 2, -5, 2);
		k.head(0, 14, 2, 0, 1.6f, 14, 2, 0, 2.8f, 6, 0, 0, 3.2f, -4, 0, 0, 4.2f, -13, 0, 0, 5.2f, 6, 0, 6, 5.7f, 3, 10, 9, 6.6f, 3, 10, 9, 7.2f, -8, 14, 6, 7.9f, 0, 10, 4);
		k.one(RSHRUG, 0, 0, 4.4f, 0, 4.9f, 1, 5.6f, -0.5f, 6.4f, 0).one(LSHRUG, 0, 0, 4.4f, 0, 4.9f, 1, 5.6f, -0.5f, 6.4f, 0);
		add("tea_break", "Tea break", "Chill", "Rare", k);
	}

	/** A walk on the spot under an umbrella, a look for the rain with an open hand, a little hop over a puddle. */
	private static void umbrella() {
		Keys k = Keys.secs(8).slides().lag(0.05f, 0.1f);
		for (int f = 0; f < 2; f++) for (int i = 0; i < 6; i++) {
			float t = 0.8f + 1.0f * i + 0.5f * f;
			if (t > 6.3f) break;
			k.tri(f == 0 ? RF : LF, t, 1.6f, 0, 4, t + 0.55f, 1.7f, 0, -3.8f, t + 0.78f, 2, 1.7f, 0);
		}
		// hop: both feet up and together again, then on
		k.tri(RF, 6.8f, 1.7f, 0, 1, 7, 2, 0, 1, 7.3f, 2.4f, 2.4f, 4, 7.6f, 2, 0, 3, 7.8f, 2, 0, 3.4f, 0.1f, 1.8f, 0, 1.6f, 0.45f, 1.7f, 0, -3, 0.6f, 2, 1.4f, 0);
		k.tri(LF, 6.55f, 1.8f, 1.4f, 0, 6.8f, 2, 0, 0.6f, 7, 2, 0, 0.6f, 7.3f, 2, 1, -4, 7.6f, 2, 0, -2, 0.05f, 2, 0, -2.4f, 0.35f, 2, 0.8f, -3, 0.8f, 1.7f, 1.2f, 2, 1.3f, 1.6f, 0, 4);
		k.one(AIR, 0, 0, 7, 0, 7.3f, 3.4f, 7.6f, 0);
		k.wave(SX, 0.9f, 1, 0.05f, 0.4f, 6.7f).wave(BEND, 0.4f, 0.5f, 0.28f, 0.4f, 6.7f).wave(HYAW, -8, 1, 0.8f, 0.4f, 6.7f).wave(CYAW, 12, 1, 0.8f, 0.4f, 6.7f).wave(HR, -3, 1, 0.05f, 0.4f, 6.7f);
		k.one(BEND, 0, -0.8f, 0.6f, -0.4f, 6.6f, -0.4f, 6.95f, -2.8f, 7.2f, 0, 7.6f, -0.2f, 7.78f, -2.4f);
		k.rh(0, 4.4f, 20.4f, 7.2f, 6.6f, 4.4f, 20.4f, 7.2f, 7, 4.6f, 19.6f, 7, 7.3f, 5, 22, 7.2f, 7.8f, 4.4f, 20, 7.2f).wave(RH + 1, 0.4f, 0.5f, 0.3f, 0.4f, 6.7f);
		k.lh(0, 9.6f, 15, 1, 0.6f, 7.8f, 13.4f, 0.6f, 2.4f, 7.8f, 13.4f, 0.6f, 3, 11.4f, 18.4f, 6.4f, 4.4f, 11.6f, 18.6f, 6.4f, 5, 7.8f, 13.4f, 0.6f, 6.6f, 7.8f, 13.4f, 0.6f, 7, 8.6f, 14, -2, 7.3f, 13.6f, 21, 1);
		k.wave(LH + 2, 4, 1, 0.8f, 0.4f, 2.7f).wave(LH + 2, 4, 1, 0.8f, 4.8f, 6.7f);
		k.chest(0, 5, 0, 0, 0.7f, 2, 0, 2, 2.4f, 2, 0, 2, 3, 0, 0, -6, 4.4f, 0, 0, -6, 5, 2, 0, 2, 6.6f, 3, 0, 0, 7, 14, 0, 0, 7.3f, -4, 0, 0, 7.8f, 10, 0, 0);
		k.head(0, 4, 0, 0, 0.8f, 0, 0, 4, 2.4f, 0, 0, 4, 3, -15, -26, -4, 3.8f, -14, -26, -4, 4.3f, 9, -18, 0, 5, 0, 0, 4, 6.2f, 6, 0, 0, 6.9f, 18, 0, 0, 7.4f, 2, 0, 0);
		add("umbrella_walk", "Umbrella walk", "Chill", "Epic", k);
	}

	// ---- dramatic ----

	/** Bends back under something fast, arms circling, and comes up from the hips. */
	private static void leanBack() {
		Keys k = Keys.secs(6).lag(0, 0.05f).breath(0.4f);
		k.stand(4, 1, 4, 1);
		k.hipRot(0, 0, 0, 0, 0.35f, 5, 0, 0, 1.3f, -38, 0, 0, 3.6f, -42, 0, 0, 4.4f, -12, 0, 0, 4.9f, 0, 0, 0);
		k.chest(0, 4, 8, 0, 0.35f, 9, 12, 0, 1.3f, -30, 0, 0, 2.1f, -35, 7, 4, 2.9f, -35, -7, -4, 3.6f, -33, 0, 0, 4.4f, -6, 0, 0, 4.85f, 12, 6, 0, 5.3f, 4, 8, 0);
		k.hips(0, 0, -1.2f, 0, 0.35f, 0, -1.8f, -0.8f, 1.3f, 0, -2.4f, 4.4f, 3.6f, 0, -2.8f, 4.8f, 4.4f, 0, -2, 2.6f, 4.9f, 0, -2.8f, -0.4f, 5.4f, 0, -1.2f, 0);
		k.head(0, 0, -6, 0, 0.35f, 6, -8, 0, 1.3f, 26, 0, 0, 2.1f, 24, 10, 0, 2.9f, 24, -10, 0, 3.6f, 26, 0, 0, 4.5f, 12, 0, 0, 5, 0, -8, 0);
		k.hands(0, 7.4f, 16, 4, 0.35f, 6, 18, 6.4f, 0.8f, 11, 23, 5);
		// backwards circles, one arm half a turn behind the other
		for (int s = 0; s < 2; s++) {
			float o = 0.5f * s;
			int c = s == 0 ? RH : LH;
			path(k, c, 1.3f, 3.7f, 0.2f, t -> 12.6f + 0.9f * cos((t - 1.3f) / 1.2f + o));
			path(k, c + 1, 1.3f, 3.7f, 0.2f, t -> 22.4f + 4.6f * sin((t - 1.3f) / 1.2f + 0.05f + o * 0.6f));
			path(k, c + 2, 1.3f, 3.7f, 0.2f, t -> -0.6f + 4.6f * cos((t - 1.3f) / 1.2f + 0.05f + o * 0.6f));
		}
		k.hands(4.3f, 12.6f, 21, 3, 4.75f, 8, 15, 5.4f, 5.3f, 7.4f, 16, 4);
		add("lean_back", "Lean back", "Dramatic", "Epic", k);
	}

	/** Draws the blade over the shoulder, cuts an eight, spins once, and ends with the point at you. */
	private static void blade() {
		Keys k = Keys.secs(7).weight(0.6f, 0.1f).lag(0, 0.06f);
		k.stand(3, 0, 3, 0);
		k.r(0.7f, 1.1f, 4.4f, 3.6f, 1.6f);
		k.rh(0, 7.4f, 14, 3, 0.35f, 9, 21, 5.4f, 0.7f, 9.4f, 30, 0, 0.9f, 9.2f, 30.4f, -1, 1.2f, 7.6f, 25, 8.6f, 1.45f, 0, 17, 7.2f, 1.7f, -1.6f, 20.4f, 7.2f, 1.95f, 3, 27.6f, 7.8f, 2.2f, 11, 28, 4.6f, 2.45f, 13.6f, 20, 3, 2.7f, 8, 15.4f, 6, 2.95f, 0, 19, 7.6f, 3.2f, 2.4f, 27.6f, 7.8f, 3.45f, 11, 28, 4.6f, 3.75f, 14.4f, 21, 2.4f, 4.4f, 14.2f, 20, 2.6f, 4.75f, 9, 22, 1.6f, 5, 7, 23.4f, 9.4f, 5.15f, 7, 23, 9.2f, 6, 7, 23, 9.2f, 6.5f, 9, 16, 6);
		k.lh(0, 7.2f, 13.4f, 1, 0.8f, 4, 19, 7.4f, 1.45f, 9.6f, 18, 0, 2.2f, 4, 18, 7, 2.7f, 10, 18, 0, 3.45f, 5, 18, 7, 3.9f, 11, 20, 3, 4.5f, 11, 20, 3, 5.05f, 12.8f, 22.6f, -3.6f, 6, 12.6f, 22.2f, -3.6f, 6.6f, 7.6f, 14, 0);
		k.chest(0, 2, 0, 0, 0.7f, -4, 20, -3, 1.45f, 12, -24, 0, 1.95f, 2, -6, 0, 2.45f, 4, 22, 5, 2.95f, 10, -20, 0, 3.45f, 0, 10, 0, 3.8f, 6, 20, 0, 4.5f, 2, 10, 0, 5.05f, 7, -20, 0, 6, 6, -18, 0, 6.6f, 2, 0, 0);
		k.hipRot(0, 0, 0, 0, 0.7f, 0, 8, 0, 1.45f, 4, -12, 0, 2.45f, 0, 10, 0, 2.95f, 3, -10, 0, 3.6f, 0, 0, 0, 5.05f, 4, -8, 0, 6, 4, -8, 0, 6.6f, 0, 0, 0);
		k.head(0, 2, 0, 0, 0.7f, -4, -14, 0, 1.45f, 8, 10, 0, 2.45f, 2, -8, 0, 3.4f, 0, -12, 0, 4.3f, 0, 14, 0, 5.05f, 2, 14, 4, 6, 2, 14, 4, 6.6f, 0, 0, 0);
		k.hips(0, 0, -0.6f, 0, 0.7f, 0, -0.6f, 0, 1.45f, 0, -2.2f, 0.4f, 2.1f, 0, -1, 0, 2.7f, 0, -2.2f, 0, 3.4f, 0, -1.6f, 0, 3.7f, 0, -1.8f, 0, 4.2f, 0, 0, 0, 4.65f, 0, -0.8f, 0, 5.05f, 0, -3, 0.8f, 6, 0, -2.7f, 0.8f, 6.6f, 0, -0.6f, 0);
		k.one(TURN, 0, 0, 3.55f, 0, 3.8f, 14, 4.6f, -352, 4.85f, -360);
		k.r(3.55f, 3.8f, 1.8f, 0, 0.8f).l(3.4f, 3.65f, 1.8f, 0, 0.8f).r(4.6f, 5, 4, 5, 1.6f).l(4.35f, 4.65f, 3.4f, -3, 0.8f).l(6.1f, 6.45f, 3, 0, 1).r(6.45f, 6.85f, 3, 0, 1.2f);
		add("blade_flourish", "Blade flourish", "Dramatic", "Epic", k);
	}

	/** Four beats in the air with the right, the left calls the players in, and a big last chord. */
	private static void conductor() {
		Keys k = Keys.beats(16).lag(0, 0.12f);
		k.stand(3, 0, 3, 0);
		for (int i = 0; i < 3; i++) {
			float b = 4 * i, g = i == 1 ? 0.72f : 1;
			// down, in, out, up, with a small rebound after each
			k.rh(b, 6, 18.6f, 8, b + 0.3f, 5.6f, 20.8f * g + 22 * (1 - g), 8.2f, b + 1, 1, 19.4f, 7.6f, b + 1.3f, 2.4f, 21.4f, 8.2f, b + 2, 12.6f, 20, 6, b + 2.35f, 11.4f, 22, 6.8f, b + 3, 8, 28 * g + 23 * (1 - g), 7, b + 3.4f, 7.6f, 29.4f * g + 24 * (1 - g), 6);
			k.wave(CP, 4 * g, 4, b, b, b + 4);
		}
		k.lh(0, 6, 18.6f, 8, 0.3f, 5.6f, 20.8f, 8.2f, 1, 1.4f, 18.6f, 7.4f, 2, 12.6f, 20, 6, 3, 8, 28, 7, 3.4f, 7.6f, 29.4f, 6, 4, 5, 21, 8.4f, 5.5f, 5, 19.6f, 8, 7, 5, 18.6f, 7.6f, 7.8f, 6, 18, 7, 8.6f, 9, 21, 7.4f, 10, 10.6f, 25, 6.6f, 11.4f, 9.6f, 29.4f, 4.6f);
		k.wave(LH, 0.5f, 0.25f, 0, 4.2f, 7.4f);
		// the last chord: up, wide, held, cut off with both hands
		k.hands(12, 7, 17.6f, 7.4f, 12.8f, 13.8f, 25.4f, 3.4f, 14.2f, 13.4f, 26.4f, 3, 14.6f, 9, 25, 7.4f, 14.85f, 6, 22, 8.6f, 15.05f, 4, 22.4f, 8.6f, 15.5f, 6.4f, 26, 7.4f);
		k.wave(RH + 1, 0.5f, 0.25f, 0, 12.8f, 14.4f).wave(LH + 1, 0.5f, 0.25f, 0.1f, 12.8f, 14.4f);
		k.hips(0, 0, -0.8f, 0, 1, -1, -0.3f, 0, 2, 1.2f, -0.6f, 0, 3, 0.2f, 0.2f, 0, 4, 0, -2.2f, 0.4f, 7, -1, -2.6f, 0.4f, 8, 0, -1.8f, 0, 9, -0.8f, -1, 0, 10, 1.2f, -0.6f, 0, 11.3f, 0, 0.2f, 0, 12, 0, -2.8f, 0, 12.8f, 0, 0.2f, 0.4f, 14.2f, 0, 0.1f, 0.4f, 15, 0, -2.4f, 0, 15.5f, 0, 0, 0);
		k.chest(0, 6, 0, 0, 1, 2, -9, -3, 2, 0, 10, 4, 3, -5, 0, 0, 4, 11, 6, 0, 7, 15, -6, 0, 8, 10, 0, 0, 10, 0, 9, 3, 11.3f, -7, 0, 0, 12, 14, 0, 0, 12.8f, -10, 0, 0, 14.2f, -11, 0, 0, 15, 10, 0, 0, 15.5f, -4, 0, 0);
		k.head(0, 4, 0, 0, 1, 0, -12, 0, 2, 0, 16, 0, 3, -7, 0, 0, 4, 8, -14, 4, 5.5f, 9, -14, 5, 7, 9, 14, -4, 8, 4, 0, 0, 10, -4, 16, 0, 11.3f, -10, 0, 0, 12, 10, 0, 0, 12.8f, -14, 0, 0, 14.2f, -16, 0, 0, 15.05f, 13, 0, 0, 15.5f, -4, 0, 0);
		add("conductor", "Conductor", "Dramatic", "Rare", k);
	}

	// ---- atomic ----

	/** Gathers something small between the hands, winds it up, lifts off with it, and lets it ring round the body. */
	private static void electron() {
		Keys k = Keys.beats(16).lag(0.05f, 0.15f);
		k.stand(2.4f, 0, 2.4f, 0);
		// hands circle each other around the core, faster and wider
		for (int s = 0; s < 2; s++) {
			float o = 0.5f * s, d = s == 0 ? 1 : -1;
			int c = s == 0 ? RH : LH;
			path(k, c, 0, 6.01f, 0.25f, t -> 3.4f + d * 1.2f * sin(wind(t) + o) * d);
			path(k, c + 1, 0, 6.01f, 0.25f, t -> 19.6f + 2.4f * cos(wind(t) + o));
			k.one(c + 2, 0, 7.4f, 6, 7.4f);
			k.tri(c, 7, 3, 16.6f, 7, 8, 13.4f, 25, 2.4f, 12.4f, 13.4f, 25, 2.4f, 13.4f, 11, 21, 6, 14.4f, 4, 18, 7.6f, 15.3f, 3.4f, 19, 7.4f);
		}
		k.wave(RH + 1, 1.6f, 2, 0, 8.2f, 12.6f).wave(LH + 1, -1.6f, 2, 0, 8.2f, 12.6f);
		k.one(AIR, 0, 0, 7.1f, 0, 8.4f, 7, 10.4f, 8.4f, 12.4f, 7, 13.7f, 0, 15.5f, 0);
		k.one(TURN, 0, 0, 7.6f, 0, 12.9f, 360, 13.4f, 360);
		k.tri(RF, 7.1f, 2.4f, 0, 0, 8.6f, 2, 0, -2.4f, 12.2f, 2, 0, -2.4f, 13.65f, 2.4f, 0, 0).tri(LF, 7.1f, 2.4f, 0, 0, 8.6f, 1.6f, 2.6f, 1.4f, 12.2f, 1.6f, 2.6f, 1.4f, 13.65f, 2.4f, 0, 0);
		k.hips(0, 0, -0.8f, 0, 5, 0, -1.8f, 0, 6.8f, 0, -4.2f, 0, 7.4f, 0, 0, 0, 8.6f, 0, 0, 0, 13.5f, 0, 0, 0, 14.1f, 0, -3.4f, 0, 15.2f, 0, -0.8f, 0);
		k.wave(SX, 1.2f, 2, 0, 0, 6.4f).wave(HR, -4, 2, 0.1f, 0, 6.4f).wave(CR, 5, 2, 0.2f, 0, 6.4f);
		k.chest(0, 6, 0, 0, 5, 9, 0, 0, 6.8f, 21, 0, 0, 8, -13, 0, 0, 12.4f, -10, 0, 0, 14.1f, 15, 0, 0, 15.3f, 6, 0, 0);
		k.head(0, 9, 0, 0, 5, 11, 0, 0, 6.8f, 15, 0, 0, 8, -20, 0, 0, 10, -14, 14, 0, 12.2f, -12, -8, 0, 14.1f, 14, 0, 0, 15.3f, 9, 0, 0);
		add("electron_orbit", "Electron orbit", "Atomic", "Epic", k);
	}

	/** Turns done after t beats: slow at first, 5 in 6 beats. */
	private static float wind(float t) {
		return 0.4f * t + 0.072f * t * t;
	}
}
