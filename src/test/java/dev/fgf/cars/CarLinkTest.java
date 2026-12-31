package dev.fgf.cars;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The car of another player: news 10 times a second, the game draws 20 ticks a second and still has to look smooth. */
class CarLinkTest {
	private static final Car.Ground FLAT = new Car.Ground() {
		public double top(double x, double y, double z, double up) {
			return 0;
		}

		public boolean wall(double x, double y, double z) {
			return false;
		}

		public float grip(double x, double y, double z) {
			return 1;
		}
	};

	private static CarState news(double x, double vx) {
		return CarState.read(String.format(Locale.ROOT, "c2;1;gt3;%.2f;0.00;0.00;90.0;0.0;0.0;%.2f;0.00;0.00;0.00;0.00;3000;3;1.00;0.00;0;0;Alex;Alex;overworld", x, vx));
	}

	/** Drives at 25 blocks a second, sends news every second tick, the news in the ticks from..to (exclusive) get lost. Returns {biggest step, biggest lag, last lag}. */
	private static double[] run(int lostFrom, int lostTo) {
		var seen = new Parked(new Car(Spec.GT3, 0, 0, 0, 90));
		double x = 0, v = 25, step = 0, lag = 0, last = 0;
		for (int t = 0; t < 200; t++) {
			x += v / 20;
			if (t % 2 == 0 && (t < lostFrom || t >= lostTo)) {
				var s = news(x, v);
				assertNotNull(s, "the text of the state is read");
				seen.hear(s);
			}
			if (seen.told == null) continue;
			double before = seen.car.x;
			seen.follow(FLAT);
			if (t > 10) {
				step = Math.max(step, Math.abs(seen.car.x - before));
				lag = Math.max(lag, Math.abs(x - seen.car.x));
			}
			last = x - seen.car.x;
		}
		return new double[]{step, lag, last};
	}

	@Test
	void anotherCarMovesSmoothlyAndKeepsUp() {
		double[] r = run(1000, 1000);
		assertTrue(r[0] < 2.2 && r[0] > 0.5, "a step of at most 1.25 blocks plus a little, but moving: " + r[0]);
		assertTrue(r[1] < 2.0, "never more than two blocks behind: " + r[1]);
	}

	@Test
	void aGapInTheNewsRollsOnAndComesBackWithoutAJump() {
		double[] r = run(100, 106); // three lost messages, 0.3 s
		assertTrue(r[0] < 2.2, "no jump when the news come back: " + r[0]);
		assertTrue(Math.abs(r[2]) < 1.5, "caught up again: " + r[2]);
	}
}
