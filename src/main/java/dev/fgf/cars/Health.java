package dev.fgf.cars;

/** How much a car loses: crashes by speed, blasts by distance, hits. Health runs from 100 down to 0, where the car blows up. */
final class Health {
	static final float FULL = 100, SMOKE = 30, FIRE = 10;

	private Health() {
	}

	/** Car.crash is the speed into a wall in blocks per second; a bump below 4 does nothing. */
	static float crash(float crash) {
		return crash <= 4.6f ? 0 : Math.min(90, (crash - 4.6f) * 1.62f); // 50 km/h: 15 %, 150 km/h: 60 %
	}

	/** TNT or a creeper this many blocks away. */
	static float blast(double far) {
		return far >= 8 ? 0 : (float) Math.min(70, (8 - far) * 9);
	}

	/** Takes the damage from the car. True only for the blow that brings it to 0, so the blast goes off once. */
	static boolean take(Car c, float damage) {
		if (damage <= 0 || c.hp <= 0) return false;
		c.hp = after(c.hp, damage);
		return c.hp <= 0;
	}

	/** Once a tick. Crashes within a second are one crash, one costs 60 at most and never takes a car from above 5 to 0. */
	static float crashed(Car c, float crash) {
		c.crashAge++;
		float much = Math.min(60, crash(crash));
		if (much <= 0) return 0;
		if (c.crashAge > 20) {
			c.crashDone = 0;
			c.crashAge = 0;
		}
		float more = Math.max(0, much - c.crashDone);
		if (c.hp > 5) more = Math.min(more, c.hp - 5);
		c.crashDone = Math.max(c.crashDone, much);
		return more;
	}

	static float after(float hp, float damage) {
		return Math.clamp(hp - damage, 0, FULL);
	}
}
