package dev.fgf.look;

import org.joml.Matrix3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CloakTest {
	private static final int LOW = Cloak.ROWS - 1, MID = Cloak.COLS / 2;
	private long t = 1;

	private int fps = 60;

	private void run(Cloak c, Matrix3f m, double seconds, double vx, double vy, double vz, double[] p) {
		for (int i = 0; i < seconds * fps; i++) {
			t += 1_000_000_000L / fps;
			for (int k = 0; k < 3; k++) p[k] += new double[]{vx, vy, vz}[k] / fps;
			c.move(m, p[0], p[1], p[2], t, 1, 0, 0);
			for (int r = 0; r < Cloak.ROWS; r++) for (int q = 0; q < Cloak.COLS; q++) {
				assertTrue(Float.isFinite(c.x(r, q)) && Math.abs(c.x(r, q)) < 1.4 && Math.abs(c.y(r, q)) < 1.4 && c.z(r, q) > 0.12 && c.z(r, q) < 1.4, "cloth left its place at row " + r);
			}
		}
	}

	@Test
	void hangsSwingsAndComesBack() {
		Cloak c = new Cloak();
		Matrix3f m = new Matrix3f();
		double[] p = {0, 64, 0};
		run(c, m, 3, 0, 0, 0, p);
		float hang = c.z(LOW, MID);
		assertTrue(c.y(LOW, MID) < -0.9 && hang < 0.35, "hangs down, z " + hang);
		run(c, m, 1.5, 0, 0, -5.6, p); // sprint, away from the cape
		assertTrue(c.z(LOW, MID) > hang + 0.25, "flies behind the runner, z " + c.z(LOW, MID));
		run(c, m, 1, 0, -12, 0, p);
		assertTrue(c.y(LOW, MID) > -0.8, "rises while falling, y " + c.y(LOW, MID));
		run(c, m, 4, 0, 0, 0, p);
		assertEquals(hang, c.z(LOW, MID), 0.08, "comes to rest");
		run(c, new Matrix3f().rotationY(1.2f), 0.05, 0, 0, 0, p);
		assertTrue(Math.abs(c.x(LOW, MID)) > 0.05, "stays behind when turning, x " + c.x(LOW, MID));
		p[0] += 500; // teleport
		run(c, m, 0.1, 0, 0, 0, p);
		assertTrue(Math.abs(c.x(LOW, MID)) < 0.2);
	}

	/** Walking lifts it a little, running more, and the picture is the same on every PC. */
	@Test
	void sameAtEveryFrameRate() {
		float[][] all = new float[3][];
		int n = 0;
		for (int f : new int[]{30, 144, 1000}) {
			fps = f;
			Cloak c = new Cloak();
			Matrix3f m = new Matrix3f();
			double[] p = {0, 64, 0};
			run(c, m, 2, 0, 0, 0, p);
			float idle = c.z(LOW, MID);
			run(c, m, 2, 0, 0, -4.3, p);
			float walk = 0, run = 0, jerk = 0, before = c.z(LOW, MID);
			for (int i = 0; i < f; i++) {
				run(c, m, 1.0 / f, 0, 0, -4.3, p);
				walk += c.z(LOW, MID) / f;
				jerk = Math.max(jerk, Math.abs(c.z(LOW, MID) - before) * f);
				before = c.z(LOW, MID);
			}
			run(c, m, 1.5, 0, 0, -5.6, p);
			for (int i = 0; i < f; i++) {
				run(c, m, 1.0 / f, 0, 0, -5.6, p);
				run += c.z(LOW, MID) / f;
			}
			System.out.printf("cape at %d fps: idle %.2f, walk %.2f, run %.2f, fastest %.2f blocks/s%n", f, idle, walk, run, jerk);
			assertTrue(idle < 0.33 && walk > idle + 0.15 && run > walk + 0.05 && run < 1.05, "idle " + idle + " walk " + walk + " run " + run);
			assertTrue(jerk < 6, "jumps, " + jerk + " blocks per second");
			all[n++] = new float[]{idle, walk, run};
		}
		for (int k = 0; k < 3; k++) for (int i = 1; i < 3; i++) assertEquals(all[0][k], all[i][k], 0.09, "depends on the frame rate");
	}

	/** Jumping while running and stopping at once: it lifts, but neither covers the head nor rolls up. */
	@Test
	void jumpAndStop() {
		Cloak c = new Cloak();
		Matrix3f m = new Matrix3f();
		double[] p = {0, 64, 0};
		run(c, m, 2, 0, 0, -5.6, p);
		float highest = -9, shortest = 9;
		for (int jump = 0; jump < 3; jump++) {
			double vy = 8.4;
			for (int i = 0; i < 36; i++, vy -= 28.0 / 60) {
				run(c, m, 1.0 / 60, 0, vy, jump < 2 || i < 20 ? -7 : 0, p);
				highest = Math.max(highest, c.y(LOW, MID));
				shortest = Math.min(shortest, straight(c));
			}
		}
		for (int i = 0; i < 90; i++) {
			run(c, m, 1.0 / 60, 0, 0, 0, p);
			shortest = Math.min(shortest, straight(c));
		}
		System.out.printf("cape jump: highest hem %.2f, shortest %.2f%n", highest, shortest);
		assertTrue(highest < -0.25, "flies over the shoulders, " + highest);
		assertTrue(shortest > 0.65, "rolls up, " + shortest);
	}

	private static float straight(Cloak c) {
		float y = c.y(LOW, MID) - c.y(0, MID), z = c.z(LOW, MID) - c.z(0, MID);
		return (float) Math.sqrt(y * y + z * z);
	}
}
