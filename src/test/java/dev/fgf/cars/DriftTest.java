package dev.fgf.cars;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class DriftTest {
	private static final Car.Ground OPEN = new Car.Ground() {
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

	private static final String[] IDS = {"gt3", "m5", "van"};

	private static Car rolling(String id, float speed) {
		Car c = new Car(Spec.of(id), 0, 0, 0, 0);
		c.running = true;
		c.vz = speed;
		return c;
	}

	private static void run(Car c, int ticks, float wheel, float gas, boolean space) {
		for (int t = 0; t < ticks; t++) {
			c.wheel = wheel;
			c.gas = gas;
			c.handbrake = space;
			c.tick(OPEN);
		}
	}

	@Test
	void steeringAndThrottleNeverSlide() {
		for (String id : IDS) {
			Car c = rolling(id, 25);
			for (int t = 0; t < 120; t++) {
				run(c, 1, t / 20 % 2 == 0 ? 1 : -1, t % 3 == 0 ? 0 : 1, false);
				assertTrue(Math.abs(c.drift()) <= 6.1f && !c.drifting, id + " grip angle " + c.drift() + " at " + t);
			}
		}
	}

	@Test
	void driftStartsChangesSideAndEnds() {
		for (String id : IDS) {
			Car c = rolling(id, 25);
			run(c, 4, 1, 1, true);
			run(c, 20, 1, 1, false);
			float a = c.drift();
			assertTrue(c.drifting && Math.abs(a) >= 35 && Math.abs(a) <= 50, id + " angle into the bend " + a);
			float speed = c.speed();
			run(c, 20, 1, 1, false);
			assertTrue(c.speed() >= speed * 0.9f, id + " speed kept " + c.speed());
			run(c, 20, -1, 1, false);
			assertTrue(c.drifting && c.drift() * a < 0 && Math.abs(c.drift()) >= 35, id + " other side " + c.drift() + " after " + a);
			speed = c.speed();
			run(c, 12, -1, 0, false);
			assertTrue(!c.drifting && Math.abs(c.drift()) < 3, id + " lined up " + c.drift());
			assertTrue(c.speed() >= speed * 0.85f, id + " speed after " + c.speed());
		}
	}

	/** The complaint: the drift jerks, and at its end the car turns back to where it came from. */
	@Test
	void smoothAndLeavesWhereTheNosePoints() {
		for (String id : IDS) {
			Car c = rolling(id, 18);
			float before = c.drift(), step = 0, jerk = 0;
			for (int t = 0; t < 70; t++) {
				run(c, 1, t < 45 ? 1 : 0, t < 45 ? 1 : 0, t < 4);
				float now = c.drift(), by = now - before;
				jerk = Math.max(jerk, Math.abs(by - step));
				step = by;
				before = now;
				if (t == 44) {
					float nose = c.yaw;
					Car on = c;
					run(on, 14, 0, 0, false);
					float turned = on.yaw - nose;
					assertTrue(turned > -8, id + " turned back by " + turned);
					assertTrue(nose > 80, id + " came round the bend " + nose);
					break;
				}
			}
			assertTrue(jerk < 5, id + " jerk " + jerk);
		}
	}

	@Test
	void jTurnDrivesOn() {
		for (String id : IDS) {
			Car c = rolling(id, -10);
			c.gear = -1;
			for (int t = 0; t < 19; t++) {
				c.wheel = 1;
				c.stop = 1;
				c.handbrake = t < 6;
				c.tick(OPEN);
			}
			assertTrue(c.forward() > 7 && c.gear >= 1 && Math.abs(c.drift()) < 4, id + " after the turn " + c.forward() + " gear " + c.gear + " angle " + c.drift());
		}
	}
}
