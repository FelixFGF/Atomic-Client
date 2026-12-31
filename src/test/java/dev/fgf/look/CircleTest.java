package dev.fgf.look;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CircleTest {
	@Test
	void sevenGuestsAroundOneMiddleAllLookingIn() {
		double a = Math.toRadians(30), mx = 100 - Math.sin(a) * 1.22, mz = -50 + Math.cos(a) * 1.22;
		for (int i = 1; i <= 7; i++) {
			double[] s = Circle.seat(100, -50, 30, i);
			assertEquals(1.22, Math.hypot(s[0] - mx, s[1] - mz), 1e-3, "same distance, seat " + i);
			double y = Math.toRadians(s[2]);
			assertEquals(mx, s[0] - Math.sin(y) * 1.22, 1e-3, "looks into the middle, seat " + i);
			assertEquals(mz, s[1] + Math.cos(y) * 1.22, 1e-3);
			assertTrue(Math.hypot(s[0] - 100, s[1] + 50) > 0.9, "not on the leader");
			for (int k = 1; k < i; k++) assertTrue(Math.hypot(s[0] - Circle.seat(100, -50, 30, k)[0], s[1] - Circle.seat(100, -50, 30, k)[1]) > 0.9, i + " on " + k);
		}
	}

	@Test
	void radiusFollowsTheEmote() {
		assertTrue(Circle.radius("circle_warm") == Group.FIRE && Circle.radius("high_five") == Group.PAIR && Circle.radius("hug") == Group.HUG, "fire, pair, hug");
		double[] s = Circle.seat(0, 0, 0, 1, Circle.radius("high_five"));
		assertTrue(Math.abs(Math.hypot(s[0], s[1]) - 2 * Group.PAIR) < 1e-6, "a pair stands face to face, one block apart");
	}
}
