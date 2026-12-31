package dev.fgf.cars;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CarTest {
	/** Flat ground at 0, a wall from z = 60 on, half a block higher from x = 40 on. */
	private record Flat(float grip, boolean wall) implements Car.Ground {
		public double top(double x, double y, double z, double up) {
			return x > 40 ? 0.5 : 0;
		}

		public boolean wall(double x, double y, double z) {
			return wall && z > 60;
		}

		public float grip(double x, double y, double z) {
			return grip;
		}
	}

	private static Car car(float yaw) {
		Car c = new Car(Spec.GT3, 0, 0, 0, yaw);
		c.running = true;
		return c;
	}

	private static int ticksTo100(float grip) {
		Car c = car(0);
		c.gas = 1;
		for (int t = 1; t < 2000; t++) {
			c.tick(new Flat(grip, false));
			if (c.forward() > 27.8f) return t;
		}
		return 9999;
	}

	@Test
	void accelerates() {
		int dry = ticksTo100(1);
		assertTrue(dry > 50 && dry < 100, "0-100 in " + dry / 20f + " s");
		assertTrue(ticksTo100(0.3f) > dry * 1.5, "slippery ground must be slower");
	}

	@Test
	void donutsGoOnAsLongAsTheDriverWants() {
		for (Spec s : Spec.ALL) for (int side : new int[]{-1, 1}) for (float grip : new float[]{0.66f, 1}) {
			Car c = new Car(s, 0, 0, 0, 0);
			c.running = true;
			c.gas = 1;
			c.wheel = side;
			for (int t = 0; t < 80; t++) c.tick(new Flat(grip, false));
			double x = c.x, z = c.z, far = 0;
			float from = c.yaw;
			for (int t = 0; t < 200; t++) {
				c.tick(new Flat(grip, false));
				far = Math.max(far, Math.hypot(c.x - x, c.z - z));
			}
			assertTrue((c.yaw - from) * side > 900, s.id() + " turned " + (c.yaw - from) + " in ten seconds");
			assertTrue(far < 7, s.id() + " needs " + far + " blocks");
			c.wheel = 0;
			for (int t = 0; t < 60; t++) c.tick(new Flat(grip, false));
			assertTrue(c.forward() > 8 && Math.abs(c.turn) < 0.3f, s.id() + " drives on straight: " + c.forward() + ", turns " + c.turn);
		}
	}

	@Test
	void burnoutHoldsThenLaunches() {
		Car c = new Car(Spec.ALL[0], 0, 0, 0, 0);
		c.running = true;
		c.gas = 1;
		c.handbrake = true;
		for (int t = 0; t < 40; t++) c.tick(new Flat(1, false));
		assertTrue(c.speed() < 2 && c.wheelspin > 0.7f, "burnout: " + c.speed() + " / " + c.wheelspin);
		c.handbrake = false;
		for (int t = 0; t < 40; t++) c.tick(new Flat(1, false));
		assertTrue(c.speed() > 8, "launch " + c.speed());
	}

	@Test
	void carsPushEachOther() {
		Car a = new Car(Spec.ALL[0], 0, 0, 0, 0), b = new Car(Spec.ALL[0], 0.4, 0, 9, 90);
		a.vz = 14;
		b.handbrake = true;
		for (int t = 0; t < 60; t++) {
			a.tick(new Flat(1, false));
			b.tick(new Flat(1, false));
			Car.meet(a, b, false);
		}
		assertTrue(!Car.meet(a, b, false), "they do not stand in each other");
		assertTrue(b.z > 9.5 && a.z < b.z, "the other car was pushed away: " + a.z + " " + b.z);
		assertTrue(a.dents[0] > 0 && b.damage > 0, "both are bent");
	}

	/** Two computers, each with its own car and a copy of the other one: both work out the same crash. */
	@Test
	void crashBetweenTwoPlayers() {
		Car a = new Car(Spec.ALL[0], 0, 0, 0, 0), b = new Car(Spec.ALL[1], 0.3, 0, a.spec.nose() + Spec.ALL[1].nose() + 0.1, 180);
		a.vz = 12;
		b.vz = -6;
		Car a2 = new Car(a.spec, a.x, a.y, a.z, a.yaw), b2 = new Car(b.spec, b.x, b.y, b.z, b.yaw);
		a2.vz = 12;
		b2.vz = -6;
		a.z += 0.2;
		a2.z += 0.2;
		double before = a.vz * a.spec.mass() + b.vz * b.spec.mass();
		assertTrue(Car.meet(a, b2, true) && Car.meet(b, a2, true), "both see it");
		assertTrue(a.damage > 0 && b.damage > 0, "both are bent: " + a.damage + " " + b.damage);
		assertTrue(a.vz < b.vz + 0.01, "they do not drive through each other");
		assertTrue(Math.abs(a.vz * a.spec.mass() + b.vz * b.spec.mass() - before) < Math.abs(before) * 0.02, "nothing is won or lost");
		assertTrue(b2.damage == 0 && a2.damage == 0, "copies are left to their owners");
	}

	@Test
	void topSpeedAndStop() {
		Car c = car(0);
		c.gas = 1;
		for (int t = 0; t < 1600; t++) c.tick(new Flat(1, false));
		float top = c.forward() * 3.6f;
		assertTrue(top > 270 && top < 345, "top speed " + top);
		c.gas = 0;
		c.stop = 1;
		int t = 0;
		while (c.forward() > 0.7f && t++ < 400);
		for (t = 0; t < 400 && c.forward() > 0.7f; t++) c.tick(new Flat(1, false));
		assertTrue(t < 200, "stops, took " + t);
	}

	@Test
	void turnsRightAndBack() {
		for (int way : new int[]{1, -1}) {
			Car c = car(0);
			c.gas = 0.4f;
			for (int t = 0; t < 40; t++) c.tick(new Flat(1, false));
			c.wheel = way;
			for (int t = 0; t < 30; t++) c.tick(new Flat(1, false));
			assertTrue(c.yaw * way > 10, "yaw " + c.yaw);
			assertTrue(Math.abs(c.drift()) < 14, "no slide in a normal corner: " + c.drift());
		}
	}

	@Test
	void handbrakeSlidesAndIsCaught() {
		Car c = car(0);
		c.gas = 1;
		for (int t = 0; t < 60; t++) c.tick(new Flat(1, false));
		c.wheel = 1;
		c.handbrake = true;
		float most = 0;
		for (int t = 0; t < 25; t++) {
			c.tick(new Flat(1, false));
			most = Math.max(most, Math.abs(c.drift()));
		}
		assertTrue(most > 15 && most < 100, "drift " + most);
		c.handbrake = false;
		c.wheel = 0;
		c.gas = 0.3f;
		for (int t = 0; t < 60; t++) c.tick(new Flat(1, false));
		assertTrue(Math.abs(c.drift()) < 8, "caught again: " + c.drift());
	}

	@Test
	void reverses() {
		Car c = car(0);
		c.stop = 1;
		for (int t = 0; t < 60; t++) c.tick(new Flat(1, false));
		assertEquals(-1, c.gear);
		assertTrue(c.forward() < -3, "backwards " + c.forward());
	}

	@Test
	void wallStops() {
		Car c = car(0);
		c.gas = 1;
		float hit = 0;
		for (int t = 0; t < 200; t++) {
			c.tick(new Flat(1, true));
			hit = Math.max(hit, c.crash);
			assertTrue(c.z + c.spec.nose() < 60.6, "inside the wall " + c.z);
		}
		assertTrue(hit > 10 && c.damage > 0);
	}

	@Test
	void climbsAndLeans() {
		Car c = car(-90); // towards +x
		c.gas = 0.5f;
		float most = 0;
		for (int t = 0; t < 200; t++) {
			c.tick(new Flat(1, false));
			most = Math.max(most, c.pitch);
			assertTrue(Double.isFinite(c.x + c.y + c.z + c.yaw + c.pitch + c.roll));
		}
		assertTrue(c.x > 45 && Math.abs(c.y - 0.5) < 0.02, "x " + c.x + " y " + c.y);
		assertTrue(most > 3, "nose goes up on the step: " + most);
	}

	@Test
	void stateGoesThroughText() {
		Car c = car(400);
		c.x = -1234.567;
		c.vz = 31.4f;
		c.rpm = 8123;
		c.dents[0] = 1;
		c.dents[3] = 0.4f;
		Parked p = new Parked(c);
		p.lamps = p.wide[Parked.HOOD] = true;
		p.blink = -1;
		String text = CarState.of(3, p, "Felix_1", "Felix_1", "the_nether").text();
		CarState s = CarState.read(text);
		assertTrue(text.length() < 200, text);
		assertEquals(-1234.57, s.x(), 1e-6);
		assertEquals(40, s.yaw(), 0.11);
		assertTrue(s.has(CarState.LAMPS) && s.has(CarState.DOOR << Parked.HOOD) && s.has(CarState.LEFT) && !s.has(CarState.RIGHT));
		assertEquals("Felix_1", s.driver());
		assertEquals("the_nether", s.where());
		Parked other = new Parked(new Car(Spec.GT3, 0, 0, 0, 0));
		other.hear(s);
		assertArrayEquals(new float[]{1, 0, 0, 0.4f}, other.car.dents, 0.06f);
		assertEquals(3, other.number, "riders find the car by its number");
		assertEquals(1, other.car.damage, 1e-6);
		assertEquals(9004, other.car.dented(), "the file keeps the dents");
		for (int t = 0; t < 5; t++) other.follow(new Flat(1, false));
		assertTrue(other.car.vz > 30 && other.car.z > 3, "rolls on between two news: " + other.car.z);
		for (int t = 0; t < 40; t++) other.follow(new Flat(1, false));
		assertEquals(0, other.car.vz, "stands when nothing is heard any more");
		for (String bad : new String[]{null, "", "x", text.replace("gt3", "../x"), text.replace("-1234.57", "NaN"), text + ";1", "c1" + ";".repeat(21), "c1;".repeat(200)}) org.junit.jupiter.api.Assertions.assertNull(CarState.read(bad), bad);
		assertTrue(CarState.read(text.replace("-1234.57", "9e99")).x() < 4e7);
		assertTrue(CarState.read(text.replace("Felix_1", "a/b \u00a7c")).driver().matches("\\w{0,16}"));
	}

	@Test
	void riderGoesThroughText() {
		Rider r = new Rider("Felix_1", 3, 0, -0.42, 0.47, -1.88, 270, 17, Rider.RADIO, "Guest_2");
		String text = r.text();
		assertTrue(text.matches("c2;\\d+;[a-z0-9]{1,12}(;-?\\d{1,9}(\\.\\d{1,3})?){17};\\w{0,16};\\w{1,16};\\w{0,16}"), "the relay lets only this form through: " + text);
		assertEquals(new Rider("Felix_1", 3, 0, -0.42, 0.47, -1.88, -90, 17, Rider.RADIO, "Guest_2"), Rider.read(text));
		org.junit.jupiter.api.Assertions.assertNull(CarState.read(text), "older clients leave it out");
		assertTrue(Rider.read(text.replace("-1.88", "999")).ahead() <= 4, "nobody is drawn far away from the car");
		for (String bad : new String[]{null, "", text + ";1", text.replace("rider", "gt3"), text.replace("-1.88", "NaN")}) org.junit.jupiter.api.Assertions.assertNull(Rider.read(bad), bad);
	}

	@Test
	void radioIsAtTheSamePlaceForEverybody() {
		Car c = car(0);
		Parked p = new Parked(new Car(Spec.VAN, 0, 0, 0, 0));
		p.radio(true, 5000);
		CarState s = CarState.read(CarState.of(1, p, "", "Felix_1", "").text());
		Parked other = new Parked(new Car(Spec.VAN, 0, 0, 0, 0));
		other.hear(s);
		assertTrue(other.radio);
		double length = CarSound.second(-1, 0) + 0.05;
		for (long now : new long[]{5000, 5123, 90000, 7777777}) {
			double a = CarSound.second(now, p.since), b = CarSound.second(now, other.since);
			assertTrue(a >= 0 && a <= length && Math.min(Math.abs(a - b), length - Math.abs(a - b)) < 0.06, now + ": " + a + " and " + b);
		}
	}

	/** A step of 0.42331, a table of 1.3 behind it, a roof above from 2.1 on. The car stands at 10, 5, 10 and looks east. */
	private static Solid solid() {
		return new Solid("car", null, new double[][]{{-1, 1, 0, 0.42331, 1, 2}, {-1, 1, 0, 1.3, -1, 1}, {-1, 1, 2.1, 2.2, -1, 1}}, 10, 5, 10, -90, 0, 0, 0, 0);
	}

	@Test
	void bodyOfTheCarIsExact() {
		Solid s = solid();
		assertEquals(12, s.wx(0, 2), 1e-9); // ahead is east
		assertEquals(2, s.ahead(12, 10), 1e-9);
		assertEquals(8.7, s.wz(-1.3, 0), 1e-9); // left of a car that looks east is north
		double[] fall = s.walk(0, 6, 1.5, 0.3, 1.8, 0, -2, 0, 0.6, false);
		assertEquals(5.42331 - 6, fall[1], 1e-9);
		double[] up = s.walk(0, 5, 2.4, 0.3, 1.8, 0, -0.08, -0.3, 0.6, true); // walks up the step
		assertArrayEquals(new double[]{0, 0.42331, -0.3}, up, 1e-6);
		double[] wall = s.walk(0.2, 5.42331, 1.5, 0.3, 1.8, 0.1, -0.08, -0.5, 0.6, true); // 0.87 is no step
		assertArrayEquals(new double[]{0.1, 0, -0.2}, wall, 1e-6);
		double[] past = s.walk(0, 5, 5, 0.3, 1.8, 0, -0.08, -0.3, 0.6, true);
		assertArrayEquals(new double[]{0, -0.08, -0.3}, past, 0);
		double[] head = s.walk(0, 5.42331, 1.31, 0.3, 1.8, 0, 0, -0.5, 1, true); // no room below the roof
		assertEquals(0, head[1], 1e-9);
	}

	@Test
	void fasterCarsHurtMore() {
		assertEquals(0, Rough.damage(2, false));
		assertTrue(Rough.damage(8, false) < 10 && Rough.damage(13, false) > 10); // a cow
		assertTrue(Rough.damage(6, true) > 4); // a hen
	}
}
