package dev.fgf.cars;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HealthTest {
	@Test
	void damageRule() {
		assertEquals(0, Health.crash(3));
		assertTrue(Health.crash(20) > Health.crash(10));
		assertEquals(0, Health.blast(9));
		assertTrue(Health.blast(2) > Health.blast(6));
		assertEquals(0, Health.after(10, 50));
		assertEquals(100, Health.after(100, -5));
	}

	@Test
	void oneCrashNeverDestroysACar() {
		Car c = new Car(Spec.of("gt3"), 0, 0, 0, 0);
		assertEquals(15, Health.crash(50 / 3.6f), 1);
		int blasts = 0, crashes = 0;
		while (c.hp > 0) {
			crashes++;
			float before = c.hp;
			for (int t = 0; t < 10; t++) if (Health.take(c, Health.crashed(c, 90))) blasts++; // one crash over several ticks
			for (int t = 0; t < 30; t++) Health.crashed(c, 0);
			assertTrue(before - c.hp <= 60);
			if (before > 5) assertTrue(c.hp >= 5);
		}
		assertTrue(crashes >= 2);
		assertEquals(1, blasts);
	}
}
