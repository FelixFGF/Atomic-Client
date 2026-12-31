package dev.fgf.look;

import static dev.fgf.look.Keys.*;

/**
 * The second set of movement animations as clips for {@link Rig}: walks and runs over one cycle of two steps, everything
 * else in seconds. {@link Body} mixes them. No Minecraft classes here, a test runs everything.
 */
public final class Gaits {
	private Gaits() {
	}

	/** end = the landing of a jump. time = how long a hit or a landing lasts until the normal motion is back. steps = cycles for one of the game. */
	public record Clip(String name, Keys keys, Keys end, float time, int steps) {
		Clip(String name, Keys keys) {
			this(name, keys.done(), null, 0, 1);
		}
	}

	/** Way of one cycle in pixels: the game moves its walk position by 4 per block, sprinting it cannot keep up. */
	static final float WALK = 40.2f, RUN = 45;

	/**
	 * Two steps. The right foot is on the ground around 0.75, the left around 0.25, like the legs of the game. On the ground
	 * a foot goes back exactly as fast as the world goes by, so it stays on its block.
	 */
	private static Keys gait(float way, float duty, float out, float kick, float knee) {
		Keys k = Keys.secs(1).breath(0).lag(0.03f, 0.05f).slides();
		float reach = way * duty / 2;
		for (int s = 0; s < 2; s++) foot(k, RF + 3 * s, s == 0 ? 0.75f : 0.25f, duty, reach, out, kick, knee);
		return k;
	}

	private static void foot(Keys k, int c, float mid, float duty, float reach, float out, float kick, float knee) {
		float a = mid - duty / 2, b = mid + duty / 2, air = 1 - duty;
		// a little before and after it is on the ground the foot is already as fast as the world
		for (int i = -1; i <= 9; i++) k.tri(c, a + duty * i / 8, out, i < 0 || i > 8 ? 0.35f : 0, reach * (1 - i / 4f));
		k.tri(c, b + 0.32f * air, out, kick, -reach * 1.25f - 0.8f, b + 0.6f * air, out, knee, 0.25f * reach);
	}

	/** Hips and shoulders turn against each other, the weight goes over the foot that stands. */
	private static Keys sway(Keys k, float hip, float chest, float roll, float side) {
		return k.wave(HYAW, hip, 1, 0).wave(CYAW, -hip - chest, 1, 0.03f).wave(LOOK, 0.6f * hip, 1, 0.05f)
				.wave(HR, -roll, 1, 0.75f).wave(CR, 1.6f * roll, 1, 0.78f).wave(SX, side, 1, 0.75f);
	}

	/** Hands: out, up, forward at rest, then how far they swing and how much they rise in front. */
	private static Keys arms(Keys k, float out, float up, float fwd, float swing, float rise) {
		k.hands(0, out, up, fwd);
		for (int s = 0; s < 2; s++) {
			int c = RH + 3 * s;
			float front = s == 0 ? 0 : 0.5f;
			k.wave(c + 2, swing, 1, front).wave(c + 1, rise, 1, front).wave(c + 1, 0.12f * swing, 0.5f, front).wave(c, -0.14f * swing, 1, front);
		}
		return k;
	}

	/** Both feet leave the ground between two steps. */
	private static Keys fly(Keys k, float duty, float high) {
		float a = 0.25f + duty / 2, b = 0.75f - duty / 2;
		return k.one(AIR, a, 0, 0.5f, high, b, 0, a + 0.5f, 0, 0, high, b - 0.5f, 0);
	}

	/** At walking speed the game covers more than two blocks in two steps, so there is a little spring in them. */
	private static Keys step(float duty, float out, float kick, float knee) {
		return fly(gait(WALK, duty, out, kick, knee), duty, 1.3f);
	}

	private static Clip clip(String name, Keys k) {
		return new Clip(name, k);
	}

	static final Clip[] WALKS = {
			clip("Easy stroll", arms(sway(step(0.34f, 2.1f, 2.6f, 2.0f), 7, 6, 2.5f, 0.9f), 7.2f, 13.6f, 0.4f, 4.2f, 0.9f)
					.one(CP, 0, 2).one(BEND, 0, -0.3f).wave(NOD, 1.6f, 0.5f, 0.3f)),
			clip("Heavy boots", arms(sway(step(0.36f, 3.5f, 3.2f, 4.6f), 9, 9, 5, 2.2f), 9.4f, 14.4f, 0.6f, 3.2f, 0.5f)
					.one(CP, 0, 9).one(BEND, 0, -0.9f).wave(BEND, -0.8f, 0.5f, 0.12f).wave(NOD, 4, 0.5f, 0.16f).one(RSHRUG, 0, 0.5f).one(LSHRUG, 0, 0.5f)),
			clip("Tightrope", step(0.34f, 0.35f, 2.2f, 3.0f)
					.hands(0, 14, 21, 0.6f).wave(RH + 1, 2.6f, 1, 0.70f).wave(LH + 1, 2.6f, 1, 0.20f).wave(RH + 1, 0.5f, 0.5f, 0.1f).wave(LH + 1, 0.5f, 0.5f, 0.2f)
					.wave(HR, -4, 1, 0.75f).wave(CR, 9, 1, 0.80f).wave(HYAW, 4, 1, 0).wave(CYAW, -7, 1, 0.03f).wave(TILT, -5, 1, 0.80f).one(NOD, 0, 6)),
			clip("On the prowl", arms(sway(step(0.35f, 3.0f, 2.0f, 2.8f), 10, 5, 2, 1.1f), 7.2f, 12.5f, 5.0f, 2.2f, 0.7f)
					.one(CP, 0, 25).one(HP, 0, 5).one(BEND, 0, -1.9f).one(SZ, 0, -1.6f).one(NOD, 0, -8).wave(BEND, -0.25f, 0.5f, 0.1f)),
			clip("Show walk", sway(step(0.34f, 0.9f, 2.4f, 2.6f), 13, 3, 7, 1.9f)
					.rh(0, 6.7f, 12.3f, 0.8f).wave(RH + 2, 1.0f, 1, 0).lh(0, 8.6f, 14.0f, 0.2f).wave(LH + 2, 4.6f, 1, 0.5f).wave(LH + 1, 1.3f, 1, 0.5f)
					.one(CP, 0, -5).one(NOD, 0, -4).wave(TILT, 5, 1, 0.8f).one(LSHRUG, 0, 0.3f)),
	};

	static final Clip[] RUNS = {
			clip("Full sprint", fly(arms(sway(gait(RUN, 0.30f, 1.8f, 6.0f, 4.6f), 11, 12, 2, 0.5f), 5.9f, 16.0f, 1.0f, 6.0f, 2.8f), 0.30f, 1.8f)
					.one(CP, 0, 18).one(HP, 0, 4).one(NOD, 0, -3).wave(NOD, 1.5f, 0.5f, 0.3f)),
			clip("Light jog", fly(arms(sway(gait(RUN, 0.31f, 2.0f, 4.6f, 3.0f), 7, 9, 2.5f, 0.7f), 5.4f, 17.2f, 4.0f, 2.4f, 1.0f), 0.31f, 1.4f)
					.one(CP, 0, 5).wave(NOD, 2.5f, 0.5f, 0.3f).wave(RSHRUG, 0.4f, 0.5f, 0.02f).wave(LSHRUG, 0.4f, 0.5f, 0.02f)),
			clip("Low charge", fly(arms(sway(gait(RUN, 0.33f, 2.6f, 5.0f, 3.6f), 12, 8, 3, 1.0f), 7.6f, 14.0f, -0.4f, 5.2f, 1.6f), 0.33f, 0.8f)
					.one(CP, 0, 36).one(HP, 0, 7).one(BEND, 0, -1.4f).one(SZ, 0, -1.8f).one(NOD, 0, -9)),
			clip("Long bounds", fly(arms(sway(gait(RUN, 0.26f, 2.2f, 5.4f, 5.6f), 12, 16, 3, 0.8f), 9.6f, 16.6f, 0.4f, 6.4f, 3.0f), 0.26f, 4.4f)
					.one(CP, 0, 8).wave(CP, 3, 0.5f, 0.25f).wave(NOD, -3, 0.5f, 0.02f)),
			clip("Hobby horse", horse()),
	};

	/** Gallop: left foot, right foot close behind it, then a long flight. The hands hold reins. */
	private static Keys horse() {
		Keys k = Keys.secs(1).breath(0).lag(0.05f, 0.07f).slides();
		foot(k, RF, 0.80f, 0.30f, RUN * 0.15f, 2.0f, 4.0f, 4.4f);
		foot(k, LF, 0.55f, 0.30f, RUN * 0.15f, 2.0f, 4.0f, 4.4f);
		return k.one(AIR, 0.95f, 0, 0.17f, 3.4f, 0.40f, 0)
				.one(HYAW, 0, -16).one(CYAW, 0, 12).one(CP, 0, 8).wave(CP, 6, 1, 0.62f).wave(NOD, -6, 1, 0.66f).wave(HP, 3, 1, 0.7f)
				.rh(0, 3.6f, 17.6f, 7.4f).lh(0, 2.6f, 16.6f, 7.8f).wave(RH + 1, 1.5f, 1, 0.12f).wave(LH + 1, 1.5f, 1, 0.12f).wave(RH + 2, 0.8f, 1, 0.5f).wave(LH + 2, 0.8f, 1, 0.5f);
	}

	static final Clip[] IDLES = {
			// weight on one leg, a slow change to the other, small looks
			clip("At ease", Keys.secs(12).breath(1.2f).stand(2.6f, 0.2f, 3.0f, 1.0f)
					.hips(0, 1.3f, -0.2f, 0, 4.6f, 1.3f, -0.2f, 0, 5.8f, -1.2f, -0.2f, 0.2f, 10.8f, -1.2f, -0.2f, 0.2f)
					.hipRot(0, 0, 4, -3.5f, 4.6f, 0, 4, -3.5f, 5.8f, 0, -4, 3.5f, 10.8f, 0, -4, 3.5f)
					.chest(0, 1, -3, 4, 4.6f, 1, -3, 4, 5.9f, 1, 3, -4, 10.8f, 1, 3, -4)
					.head(0, 1, 0, -2, 2.0f, 0, 9, -1, 3.4f, 0, 9, -1, 4.4f, 2, 0, -2, 6.4f, 1, 0, 2, 7.6f, -1, -11, 2, 9.2f, -1, -11, 2, 10.4f, 1, 0, 2)
					.hands(0, 7.3f, 13.2f, 0.9f).wave(RH + 2, 0.4f, 4, 1).wave(LH + 2, 0.4f, 4, 2)),
			clip("On guard", Keys.secs(3.2f).stand(3.4f, -2.4f, 3.0f, 2.8f).breath(0.7f)
					.one(BEND, 0, -1.2f).wave(BEND, -0.45f, 0.8f, 0).one(HYAW, 0, 16).one(CYAW, 0, 6).one(CP, 0, 10).one(NOD, 0, 0).one(LOOK, 0, 0)
					.rh(0, 6.2f, 16.0f, 5.6f).lh(0, 4.4f, 18.4f, 7.4f).wave(RH + 1, 0.5f, 0.8f, 0.1f).wave(LH + 1, 0.5f, 0.8f, 0.14f).wave(SX, 0.6f, 1.6f, 0.4f).wave(CYAW, 2.5f, 1.6f, 0.5f)),
			// one hand at the chin, the other under the elbow, the foot taps once in a while
			clip("Deep in thought", Keys.secs(9).stand(2.4f, 0, 2.8f, 0.8f).one(SX, 0, 0.9f).one(HR, 0, -3).one(CR, 0, 3)
					.rh(0, 1.4f, 22.2f, 6.6f).lh(0, -2.0f, 16.0f, 6.0f).wave(RH + 1, 0.35f, 1.5f, 0.3f, 1.2f, 3.6f)
					.head(0, 7, 4, 5, 3.2f, 7, 4, 5, 4.2f, -9, -12, -3, 6.4f, -9, -12, -3, 7.6f, 7, 4, 5).chest(0, 3, 0, 3)
					.one(LF + 1, 4.6f, 0, 4.8f, 0.9f, 5.0f, 0, 5.2f, 0.9f, 5.4f, 0, 5.6f, 0.9f, 5.8f, 0)),
			// hugs itself, rubs the arms, stamps
			clip("Cold feet", Keys.secs(6).stand(1.9f, 0, 1.9f, 0).breath(1.5f).one(BEND, 0, -0.6f).one(CP, 0, 9).one(NOD, 0, 4).one(RSHRUG, 0, 0.9f).one(LSHRUG, 0, 0.9f)
					.rh(0, -1.6f, 17.6f, 5.6f).lh(0, -1.6f, 15.6f, 6.6f).wave(RH + 1, 0.9f, 0.5f, 0, 0.3f, 3.2f).wave(LH + 1, 0.9f, 0.5f, 0.25f, 0.3f, 3.2f)
					.wave(CR, 0.7f, 0.25f, 0).wave(TILT, 0.8f, 0.25f, 0.06f)
					.one(RF + 1, 3.4f, 0, 3.65f, 2.2f, 3.9f, 0, 4.4f, 0, 4.65f, 2.2f, 4.9f, 0).one(LF + 1, 3.9f, 0, 4.15f, 2.2f, 4.4f, 0, 4.9f, 0, 5.15f, 2.2f, 5.4f, 0)
					.one(SX, 0, 0, 3.3f, 0, 3.65f, -1.1f, 4.15f, 1.1f, 4.65f, -1.1f, 5.15f, 1.1f, 5.6f, 0)),
			// rolls the shoulders, the neck, shakes the hands out
			clip("Loosening up", Keys.secs(10).stand(2.8f, 0, 2.8f, 0)
					.hands(0, 7.4f, 13.2f, 0.8f).one(RSHRUG, 0, 0, 0.5f, 1.5f, 1.0f, 0.2f, 1.4f, 1.5f, 1.9f, 0).one(LSHRUG, 0.2f, 0, 0.7f, 1.5f, 1.2f, 0.2f, 1.6f, 1.5f, 2.1f, 0)
					.head(0, 0, 0, 0, 2.4f, 0, 0, 0, 3.1f, 6, 0, 18, 3.8f, 16, 0, 0, 4.5f, 6, 0, -18, 5.3f, -4, 0, 0, 6, 0, 0, 0)
					.wave(RH + 2, 1.1f, 0.25f, 0, 6.2f, 7.8f).wave(LH + 2, 1.1f, 0.25f, 0.12f, 6.2f, 7.8f).wave(RH, 0.7f, 0.25f, 0.06f, 6.2f, 7.8f).wave(LH, 0.7f, 0.25f, 0.18f, 6.2f, 7.8f)
					.one(CYAW, 0, 0, 7.9f, 0, 8.5f, 20, 9.2f, -20, 9.8f, 0).one(HYAW, 7.9f, 0, 8.5f, 5, 9.2f, -5, 9.8f, 0).one(BEND, 0, -0.2f).wave(BEND, -0.25f, 2.5f, 1)),
			// hands behind the back, rocks from the heels to the toes
			clip("Hands behind the back", Keys.secs(8).stand(2.2f, 0, 2.2f, 0).one(CP, 0, -4).one(NOD, 0, -2)
					.hands(0, 2.6f, 13.0f, -4.6f).wave(SZ, 0.8f, 4, 1).wave(HP, 2.4f, 4, 1).wave(CP, -1.6f, 4, 1.2f)
					.one(LOOK, 0, 0, 1.4f, 0, 2.2f, 24, 3.6f, 24, 4.8f, -20, 6.4f, -20, 7.4f, 0)),
	};

	/** In the air: seconds since the jump. A pose that is reached is held, long falls keep moving a little. */
	private static Keys air() {
		return Keys.secs(60).breath(0).lag(0.02f, 0.04f).slides();
	}

	/** Its place in the list, counted from 1. */
	static final int SOMERSAULT = 5;

	/** How far the somersault has come, in degrees. */
	static float flip(float t) {
		float x = Math.clamp((t - 0.08f) / 0.40f, 0, 1);
		return 360 * x * x * (3 - 2 * x);
	}

	private static Keys land() {
		return Keys.secs(3).breath(0).lag(0.03f, 0.05f).slides();
	}

	private static Clip jump(String name, Keys air, Keys land, float time) {
		return new Clip(name, air.done(), land.done(), time, 1);
	}

	/** Falls long enough: the arms row. */
	private static Keys row(Keys k, float from) {
		return k.wave(RH + 1, 1.4f, 0.6f, 0, from, 55).wave(LH + 1, 1.4f, 0.6f, 0.3f, from, 55).wave(RH + 2, 1.4f, 0.6f, 0.15f, from, 55).wave(LH + 2, 1.4f, 0.6f, 0.45f, from, 55);
	}

	static final Clip[] JUMPS = {
			jump("Long leap", row(air().tri(RF, 0, 2.2f, 0, -2, 0.18f, 2.2f, 4.5f, 6.5f, 0.5f, 2.2f, 2.5f, 6.0f, 59, 2.2f, 2.5f, 6.0f).tri(LF, 0, 2.2f, 0, 0, 0.18f, 2.2f, 3.0f, -7, 0.5f, 2.2f, 3.6f, -5.5f, 59, 2.2f, 3.6f, -5.5f)
							.rh(0, 7, 13, 0, 0.2f, 9, 18, -4.5f, 0.55f, 10, 19, -3.5f, 59, 10, 19, -3.5f).lh(0, 7, 13, 0, 0.2f, 7, 21, 7, 0.55f, 8.5f, 20, 6, 59, 8.5f, 20, 6)
							.chest(0, 0, 0, 0, 0.2f, 12, 14, 0, 0.5f, 6, 10, 0, 59, 6, 10, 0).one(HYAW, 0, 0, 0.2f, -10, 59, -10), 0.9f),
					land().tri(RF, 0, 2.4f, 0, 3.6f).tri(LF, 0, 2.4f, 0, -3).one(BEND, 0, 0, 0.10f, -2.8f, 0.34f, 0.2f, 0.45f, 0).one(CP, 0, 6, 0.12f, 20, 0.36f, 2, 0.45f, 3).one(NOD, 0, 0, 0.14f, 8, 0.4f, 0)
							.rh(0, 10, 19, -2, 0.13f, 10, 13.6f, -2.5f, 0.42f, 7, 13, 1).lh(0, 8.5f, 20, 5, 0.13f, 9, 13.6f, 3, 0.42f, 7, 13, 1), 0.45f),
			jump("Knees up", row(air().one(FLOOR, 0, 1).one(HIPS, 0, 12).tri(RF, 0, 2.2f, 0, 0, 0.2f, 2.6f, 6.0f, 4.4f, 0.5f, 2.6f, 5.0f, 4.0f, 59, 2.6f, 5.0f, 4.0f).tri(LF, 0, 2.2f, 0, 0, 0.23f, 2.6f, 5.4f, 4.4f, 0.5f, 2.6f, 4.6f, 4.0f, 59, 2.6f, 4.6f, 4.0f)
							.hands(0, 7, 13, 0, 0.2f, 5, 14, 6.4f, 0.5f, 8.5f, 17, 4, 59, 8.5f, 17, 4).one(CP, 0, 0, 0.2f, 22, 0.5f, 10, 59, 10).one(NOD, 0, 0, 0.2f, 6, 0.5f, 0, 59, 0), 0.9f),
					land().stand(2.9f, 0, 2.9f, 0).one(BEND, 0, 0, 0.11f, -3.4f, 0.32f, 0.3f, 0.42f, 0).one(CP, 0, 8, 0.12f, 24, 0.34f, -2, 0.42f, 0).one(NOD, 0, 0, 0.14f, 8, 0.4f, 0)
							.hands(0, 8.5f, 17, 4, 0.12f, 8.4f, 12.8f, 3.4f, 0.4f, 7, 13, 1), 0.42f),
			jump("Swan", air().tri(RF, 0, 2.2f, 0, 0, 0.25f, 1.6f, 1.4f, -4.5f, 0.6f, 1.6f, 1.2f, -3.6f, 59, 1.6f, 1.2f, -3.6f).tri(LF, 0, 2.2f, 0, 0, 0.28f, 1.6f, 1.8f, -5, 0.6f, 1.6f, 1.4f, -4, 59, 1.6f, 1.4f, -4)
							.hands(0, 7, 13, 1, 0.12f, 9, 16, 3, 0.32f, 14.2f, 25, -1.5f, 0.6f, 14.6f, 23.4f, -0.6f, 59, 14.6f, 23.4f, -0.6f).one(CP, 0, 4, 0.3f, -14, 0.6f, -10, 59, -10).one(NOD, 0, 0, 0.3f, -12, 0.6f, -4, 59, -4)
							.wave(RH + 1, 1.2f, 1.2f, 0, 0.8f, 55).wave(LH + 1, 1.2f, 1.2f, 0, 0.8f, 55),
					land().stand(2.2f, 1, 2.2f, -1).one(BEND, 0, 0, 0.14f, -2.0f, 0.42f, 0).one(CP, 0, -8, 0.16f, 10, 0.46f, 0).hands(0, 14.6f, 23, 0, 0.2f, 12, 17.5f, 1.5f, 0.5f, 7, 13, 1), 0.52f),
			jump("Corkscrew", row(air().one(TURN, 0, 0, 0.08f, -10, 0.48f, 360, 59, 360).tri(RF, 0, 2.2f, 0, 0, 0.16f, 1.2f, 2.4f, 0.8f, 0.5f, 2.2f, 1.4f, 0, 59, 2.2f, 1.4f, 0).tri(LF, 0, 2.2f, 0, 0, 0.16f, 1.2f, 1.2f, -0.6f, 0.5f, 2.2f, 1.0f, 0, 59, 2.2f, 1.0f, 0)
							.hands(0, 9, 16, 1, 0.16f, 1.6f, 17, 5.4f, 0.38f, 1.6f, 17, 5.4f, 0.56f, 11.4f, 18, 1, 59, 11.4f, 18, 1).one(LOOK, 0, 0, 0.1f, 22, 0.4f, 14, 0.5f, 0, 59, 0), 0.9f),
					land().stand(2.8f, 0.8f, 2.8f, -0.8f).one(BEND, 0, 0, 0.11f, -2.6f, 0.34f, 0.2f, 0.44f, 0).one(CP, 0, 0, 0.12f, 12, 0.4f, 0).one(CYAW, 0, 0, 0.12f, 14, 0.4f, 0).hands(0, 11.4f, 18, 1, 0.14f, 11.6f, 15, 1, 0.44f, 7, 13, 1), 0.46f),
			// hips over head: tucked in while it turns, open again before the ground comes
			jump("Somersault", row(air().one(FLOOR, 0, 1).one(HIPS, 0, 12)
							.tri(RF, 0, 2.2f, 0, 0, 0.2f, 2.4f, 5.4f, 4.6f, 0.38f, 2.4f, 5.2f, 4.4f, 0.54f, 2.4f, 1.2f, 0.6f, 59, 2.4f, 1.2f, 0.6f).tri(LF, 0, 2.2f, 0, 0, 0.21f, 2.4f, 5.0f, 4.6f, 0.38f, 2.4f, 4.8f, 4.4f, 0.55f, 2.4f, 1.0f, -0.4f, 59, 2.4f, 1.0f, -0.4f)
							.hands(0, 7, 13, 0, 0.05f, 8.6f, 16, 5, 0.11f, 7, 26, 6, 0.22f, 5, 14, 6.4f, 0.40f, 5, 14, 6.4f, 0.55f, 10.5f, 17, 2, 59, 10.5f, 17, 2).one(CP, 0, 0, 0.2f, 34, 0.38f, 34, 0.5f, 4, 59, 4).one(NOD, 0, 0, 0.2f, 26, 0.38f, 26, 0.5f, 0, 59, 0), 0.9f),
					land().stand(3, 0.4f, 3, -0.4f).one(BEND, 0, 0, 0.11f, -3.8f, 0.36f, 0.3f, 0.48f, 0).one(CP, 0, 6, 0.12f, 26, 0.38f, -2, 0.48f, 0).one(NOD, 0, 0, 0.14f, 6, 0.4f, 0).hands(0, 10.5f, 17, 2, 0.14f, 10.4f, 13.4f, -1, 0.46f, 7, 13, 1), 0.5f),
			jump("Hero landing", row(air().tri(RF, 0, 2.2f, 0, 0, 0.22f, 2.6f, 5, 3.4f, 0.5f, 2.6f, 4, 3.0f, 59, 2.6f, 4, 3.0f).tri(LF, 0, 2.2f, 0, 0, 0.22f, 2.4f, 1.6f, -4, 0.5f, 2.4f, 1.6f, -3.6f, 59, 2.4f, 1.6f, -3.6f)
							.rh(0, 7, 13, 0, 0.1f, 11.5f, 20, 5, 0.2f, 8.8f, 29.5f, 2, 0.5f, 9, 28.6f, 1.4f, 59, 8.8f, 28.6f, 1).lh(0, 7, 13, 0, 0.2f, 11, 17, -4, 0.5f, 11.6f, 17.6f, -3.4f, 59, 11.6f, 17.6f, -3.4f).one(CP, 0, 0, 0.2f, -6, 0.5f, 4, 59, 4), 0.9f),
					land().tri(RF, 0, 3.4f, 0, 4.4f, 0.62f, 3.4f, 0, 4.4f, 0.8f, 2.4f, 0, 0).tri(LF, 0, 3.2f, 0, -5.4f, 0.62f, 3.2f, 0, -5.4f, 0.8f, 2.4f, 0, 0)
							.one(BEND, 0, 0, 0.10f, -4.4f, 0.42f, -4.0f, 0.78f, 0).one(CP, 0, 6, 0.11f, 48, 0.42f, 44, 0.8f, 0).one(NOD, 0, 0, 0.12f, 10, 0.34f, 8, 0.52f, -14, 0.8f, 0)
							.one(RSTAGE, 0, 0, 0.10f, 1, 0.44f, 1, 0.62f, 0).rh(0, 8.8f, 27, 2, 0.05f, 11.5f, 16, 7, 0.13f, 4.6f, 1.6f, 10.5f, 0.44f, 4.6f, 1.6f, 10.5f, 0.66f, 7, 13, 3, 0.8f, 7, 13, 1)
							.lh(0, 11.6f, 17.6f, -3.4f, 0.14f, 12, 21, -5.5f, 0.42f, 12, 20, -5.2f, 0.78f, 7, 13, 1), 0.85f),
	};

	private static Keys blow() {
		return Keys.secs(3).breath(0).lag(0, 0.02f).slides();
	}

	private static Clip hit(String name, float time, Keys k) {
		// the left foot steps into the blow and back again
		k.tri(LF, 0, 2.3f, 0, 0, 0.05f, 2.5f, 0.9f, 1.7f, 0.10f, 2.7f, 0, 3.2f, time - 0.22f, 2.7f, 0, 3.2f, time - 0.13f, 2.5f, 0.7f, 1.6f, time - 0.04f, 2.2f, 0, 0);
		return new Clip(name, k.done(), null, time, 1);
	}

	/**
	 * The game counts a hit when the button goes down, so every blow is there within a tenth of a second or so and spends the
	 * rest of its time on the way out: past the target, a touch back, home. Between the hits the weight goes with the arm.
	 */
	static final Clip[] HITS = {
			hit("Heavy cut", 0.56f, blow().rh(0, 9, 27, -2, 0.045f, 8.4f, 30, -1.5f, 0.10f, 4, 22, 9, 0.17f, -3.5f, 11.5f, 6.5f, 0.26f, -5, 10, 4, 0.36f, -3.6f, 11, 5, 0.56f, 7, 13, 1)
					.lh(0, 7, 14, 1, 0.12f, 9, 14, -3.5f, 0.28f, 9.4f, 15, -4, 0.56f, 7, 13, 1).chest(0, -6, 18, 5, 0.045f, -8, 24, 6, 0.14f, 20, -26, -6, 0.27f, 26, -34, -7, 0.38f, 22, -28, -5, 0.56f, 0, 0, 0)
					.one(HYAW, 0, 6, 0.045f, 9, 0.16f, -10, 0.3f, -12, 0.56f, 0).one(BEND, 0, 0, 0.16f, -1.7f, 0.3f, -1.4f, 0.56f, 0).one(SZ, 0, -0.5f, 0.15f, 1.7f, 0.32f, 1.3f, 0.56f, 0).one(NOD, 0, 0, 0.18f, 6, 0.56f, 0).one(LOOK, 0, 0)),
			hit("Rising cut", 0.54f, blow().rh(0, 9.4f, 11.5f, -4, 0.045f, 9.6f, 11.6f, -5, 0.10f, 6, 16, 8, 0.17f, 1.2f, 27, 8, 0.27f, 1.4f, 30, 5.4f, 0.36f, 1.6f, 29, 6, 0.54f, 7, 13, 1)
					.lh(0, 7, 14, 1, 0.14f, 9.6f, 12.6f, -3.6f, 0.54f, 7, 13, 1).chest(0, 14, 22, 6, 0.045f, 17, 26, 7, 0.15f, -6, -16, -6, 0.27f, -13, -26, -8, 0.37f, -10, -21, -6, 0.54f, 0, 0, 0)
					.one(HYAW, 0, 7, 0.045f, 9, 0.17f, -8, 0.54f, 0).one(BEND, 0, -1.8f, 0.045f, -2.2f, 0.18f, 0.3f, 0.54f, 0).one(NOD, 0, 4, 0.2f, -9, 0.54f, 0)),
			hit("Wide sweep", 0.6f, blow().rh(0, 13, 19, -4, 0.045f, 13.4f, 19.4f, -5, 0.10f, 11, 19, 8, 0.155f, 1, 18, 9.4f, 0.23f, -7.5f, 17, 5, 0.32f, -8.6f, 16.6f, 2.6f, 0.42f, -7, 16, 4, 0.60f, 7, 13, 1)
					.lh(0, 6, 15, 4, 0.14f, 10.4f, 16.6f, -4, 0.3f, 11, 17, -5, 0.6f, 7, 13, 1).chest(0, 4, 32, 0, 0.045f, 4, 38, 0, 0.15f, 9, -20, -3, 0.3f, 10, -46, -5, 0.42f, 9, -38, -4, 0.6f, 0, 0, 0)
					.one(HYAW, 0, 10, 0.045f, 13, 0.2f, -14, 0.34f, -17, 0.6f, 0).one(BEND, 0, -0.6f, 0.2f, -1.5f, 0.6f, 0).one(SX, 0, 0.8f, 0.2f, -1.2f, 0.6f, 0)),
			hit("Backhand cut", 0.56f, blow().rh(0, -6.5f, 21, 3.5f, 0.045f, -7.4f, 21.6f, 2.4f, 0.10f, 1, 20, 9.4f, 0.16f, 11, 18, 7, 0.25f, 14, 16, -2.5f, 0.35f, 13, 16, -1, 0.56f, 7, 13, 1)
					.lh(0, 7, 13, 2, 0.15f, 6, 15, 5.4f, 0.32f, 6.4f, 15, 5, 0.56f, 7, 13, 1).chest(0, 6, -28, -4, 0.045f, 7, -34, -5, 0.15f, 7, 18, 3, 0.27f, 5, 34, 6, 0.37f, 5, 28, 4, 0.56f, 0, 0, 0)
					.one(HYAW, 0, -8, 0.045f, -11, 0.18f, 9, 0.3f, 12, 0.56f, 0).one(BEND, 0, -0.8f, 0.2f, -1.2f, 0.56f, 0)),
			hit("Lunge", 0.56f, blow().rh(0, 7.4f, 17.5f, -5, 0.045f, 7.2f, 18, -6, 0.078f, 9, 14.6f, 2.5f, 0.11f, 3.6f, 21, 9.6f, 0.17f, 3.2f, 21, 10.6f, 0.25f, 3.6f, 20.6f, 9.8f, 0.56f, 7, 13, 1)
					.lh(0, 6, 19, 5, 0.12f, 10.6f, 17, -5.4f, 0.27f, 10.4f, 16, -4.6f, 0.56f, 7, 13, 1).chest(0, 4, 26, 0, 0.045f, 4, 32, 0, 0.12f, 19, -30, 0, 0.25f, 18, -28, 0, 0.56f, 0, 0, 0)
					.one(HYAW, 0, 9, 0.045f, 12, 0.13f, -13, 0.3f, -11, 0.56f, 0).one(SZ, 0, -0.9f, 0.045f, -1.3f, 0.14f, 3.6f, 0.27f, 3.2f, 0.56f, 0).one(BEND, 0, -0.5f, 0.14f, -1.6f, 0.56f, 0).one(NOD, 0, 0, 0.15f, 4, 0.56f, 0)),
			hit("Two-handed smash", 0.66f, blow().rh(0, 2.6f, 31.6f, 2.6f, 0.05f, 2.6f, 32, 1.6f, 0.12f, 1.2f, 24, 9, 0.185f, 1.2f, 12, 8.4f, 0.27f, 1.2f, 13, 8.2f, 0.36f, 1.2f, 12.2f, 8, 0.66f, 7, 13, 1)
					.lh(0, 2.6f, 30.8f, 3, 0.05f, 2.6f, 31.2f, 2, 0.12f, 1.2f, 23, 8.6f, 0.185f, 1.2f, 11.4f, 7.6f, 0.27f, 1.2f, 12.4f, 7.4f, 0.36f, 1.2f, 11.6f, 7.2f, 0.66f, 7, 13, 1)
					.chest(0, -14, 0, 0, 0.05f, -18, 0, 0, 0.18f, 36, 0, 0, 0.27f, 31, 0, 0, 0.37f, 34, 0, 0, 0.66f, 0, 0, 0).one(BEND, 0, 0.2f, 0.05f, 0.4f, 0.19f, -3.0f, 0.38f, -2.5f, 0.66f, 0).one(SZ, 0, -0.8f, 0.18f, 0.8f, 0.66f, 0).one(NOD, 0, -6, 0.2f, 8, 0.66f, 0)),
			// the whole body goes round once, the blade far out
			hit("Spinning cut", 0.62f, blow().one(TURN, 0, 14, 0.04f, 18, 0.12f, -80, 0.26f, -300, 0.38f, -366, 0.46f, -360, 2.9f, -360).rh(0, 11, 18, -3, 0.10f, 13.6f, 19, 2, 0.28f, 13.8f, 18.4f, 1, 0.42f, 6, 16, 7.6f, 0.62f, 7, 13, 1)
					.lh(0, 6, 16, 5, 0.12f, 11, 18, -3, 0.28f, 11.4f, 18, -2.6f, 0.62f, 7, 13, 1).chest(0, 3, 22, 0, 0.12f, 5, -14, 6, 0.28f, 5, -18, 7, 0.45f, 10, -14, 0, 0.62f, 0, 0, 0).one(BEND, 0, -1.2f, 0.2f, -0.9f, 0.42f, -1.5f, 0.62f, 0)
					.one(LOOK, 0, 0, 0.12f, 36, 0.22f, -34, 0.36f, 0)),
			hit("Quick jab", 0.42f, blow().rh(0, 4.6f, 19, 3, 0.03f, 4.8f, 18.6f, 2, 0.08f, 1.6f, 22, 10.4f, 0.12f, 1.4f, 22, 10.8f, 0.2f, 4, 20, 5.8f, 0.42f, 7, 13, 1)
					.lh(0, 4.4f, 19.5f, 5.6f, 0.1f, 4.6f, 20.4f, 4.6f, 0.24f, 4.6f, 19.6f, 5.4f, 0.42f, 7, 13, 1).chest(0, 6, 8, 0, 0.03f, 6, 12, 0, 0.10f, 11, -24, 0, 0.2f, 8, -10, 0, 0.42f, 0, 0, 0)
					.one(HYAW, 0, 3, 0.10f, -9, 0.42f, 0).one(BEND, 0, -0.8f, 0.1f, -1.0f, 0.42f, 0).one(SZ, 0, 0, 0.1f, 1.4f, 0.42f, 0)),
			hit("Haymaker", 0.6f, blow().rh(0, 12, 18, -5, 0.045f, 12.6f, 18.4f, -6, 0.10f, 12, 21, 5, 0.155f, 2, 22, 10, 0.24f, -6, 21, 6, 0.34f, -5, 20, 6, 0.6f, 7, 13, 1)
					.lh(0, 4.6f, 20, 5.4f, 0.14f, 7, 17, 1, 0.3f, 8.6f, 15, -3, 0.6f, 7, 13, 1).chest(0, 4, 30, 6, 0.045f, 4, 36, 8, 0.15f, 13, -24, -5, 0.27f, 16, -42, -9, 0.38f, 14, -34, -7, 0.6f, 0, 0, 0)
					.one(HYAW, 0, 9, 0.045f, 12, 0.17f, -12, 0.3f, -15, 0.6f, 0).one(BEND, 0, -1.2f, 0.17f, -1.6f, 0.6f, 0).one(SZ, 0, -0.6f, 0.17f, 1.6f, 0.6f, 0).one(SX, 0, 1, 0.17f, -1, 0.6f, 0)),
			hit("Hammer throw", 0.62f, blow().rh(0, 8.6f, 28, -4, 0.05f, 8.2f, 29, -5, 0.11f, 6, 28, 6, 0.16f, 3, 21, 10.2f, 0.25f, 0, 12.6f, 5.6f, 0.34f, -1, 11.6f, 3.6f, 0.62f, 7, 13, 1)
					.lh(0, 5, 24, 7, 0.05f, 4.6f, 24.6f, 7.4f, 0.17f, 8, 14, -2, 0.62f, 7, 13, 1).chest(0, -12, 20, 4, 0.05f, -16, 26, 5, 0.17f, 26, -16, -3, 0.3f, 32, -22, -4, 0.4f, 28, -18, -3, 0.62f, 0, 0, 0)
					.one(HYAW, 0, 7, 0.05f, 10, 0.18f, -9, 0.62f, 0).one(BEND, 0, 0, 0.19f, -2.1f, 0.36f, -1.7f, 0.62f, 0).one(SZ, 0, -1.2f, 0.18f, 2.2f, 0.62f, 0)),
	};

	/** Low steps, the hands ready in front, the head stays level. */
	static final Clip SNEAK = new Clip("Stalker", arms(gait(WALK / 2, 0.56f, 2.8f, 1.4f, 2.4f), 6.0f, 12.4f, 5.6f, 1.6f, 0.4f)
			.one(HP, 0, 8).one(CP, 0, 27).one(BEND, 0, -1.7f).one(SZ, 0, -2.2f).wave(HYAW, 8, 1, 0).wave(CYAW, -14, 1, 0.03f).wave(SX, 0.8f, 1, 0.75f).done(), null, 0, 2);

	/** Crawl: the body lies in the water, "up" is ahead. Arms go round one after the other, the body rolls with them, the legs flutter. */
	static final Clip SWIM = clip("Front crawl", water());

	private static Keys water() {
		Keys k = Keys.secs(1).breath(0).lag(0, 0.02f).slides().one(FLOOR, 0, 1).one(HIPS, 0, 12);
		for (int s = 0; s < 2; s++) for (int i = 0; i < 12; i++) {
			float t = i / 12f, a = t + (s == 0 ? 0 : 0.5f);
			// ahead at 0, pulled down past the hip in front of the body, back over the water
			float up = 21.5f + 8.6f * Moves.cos(a), fwd = 6.4f * Moves.sin(a);
			k.tri(RH + 3 * s, t, 7.4f + 1.4f * Math.max(0, -Moves.sin(a)), up, fwd);
		}
		k.tri(RF, 0, 1.8f, 0.4f, 0).tri(LF, 0, 1.8f, 0.4f, 0);
		return k.wave(RF + 2, 3.0f, 1 / 3f, 0).wave(LF + 2, 3.0f, 1 / 3f, 1 / 6f).wave(CYAW, -17, 1, 0.02f).wave(HYAW, -7, 1, 0.08f).wave(CR, 4, 1, 0).wave(HR, -3, 1, 0.05f).wave(LOOK, 11, 1, 0.05f);
	}

	/** Arms back like a diver, small corrections with hands and feet. */
	static final Clip GLIDE = clip("Sky diver", Keys.secs(6).breath(0.4f).slides().one(FLOOR, 0, 1).one(HIPS, 0, 12)
			.hands(0, 11.2f, 15.4f, -2.4f).wave(RH + 1, 0.8f, 3, 0).wave(LH + 1, 0.8f, 3, 1.2f).wave(RH + 2, 0.7f, 2, 0.3f).wave(LH + 2, 0.7f, 2, 1.1f)
			.tri(RF, 0, 2.5f, 0.3f, -1.0f).tri(LF, 0, 2.5f, 0.3f, -1.4f).wave(RF + 2, 0.7f, 1.5f, 0).wave(LF + 2, 0.7f, 1.5f, 0.75f)
			.one(CP, 0, -7).wave(CR, 2.5f, 6, 1).wave(HR, -2, 6, 1.4f));

	/** Hand over hand, one cycle for two rungs. */
	static final Clip CLIMB = clip("Hand over hand", ladder());

	private static Keys ladder() {
		Keys k = Keys.secs(1).breath(0).lag(0, 0.04f).slides().one(FLOOR, 0, 1).one(HIPS, 0, 12.4f);
		// the hand at the top comes down with the rung, lets go, reaches up; the foot of the other side goes with it
		k.rh(0, 4.6f, 28.4f, 5.6f, 0.55f, 4.6f, 20.4f, 6.6f, 0.76f, 5.2f, 24, 4.4f).lh(0.5f, 4.6f, 28.4f, 5.6f, 1.05f, 4.6f, 20.4f, 6.6f, 0.26f, 5.2f, 24, 4.4f);
		k.tri(LF, 0, 2.4f, 5.6f, 4.8f, 0.55f, 2.4f, 0.2f, 4.0f, 0.76f, 2.4f, 2.6f, 2.0f).tri(RF, 0.5f, 2.4f, 5.6f, 4.8f, 1.05f, 2.4f, 0.2f, 4.0f, 0.26f, 2.4f, 2.6f, 2.0f);
		return k.one(CP, 0, 6).wave(HR, 5, 1, 0.1f).wave(CR, -8, 1, 0.12f).wave(CYAW, -7, 1, 0.05f).wave(SX, 0.9f, 1, 0.3f);
	}
}
