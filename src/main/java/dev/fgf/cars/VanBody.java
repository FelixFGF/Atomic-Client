package dev.fgf.cars;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The van for who walks on it or in it: floor, walls, boxes over the wheels, roof with its rack, and the doors where they are at the moment.
 * Metres as in tools/cars/van.py. Cut into slices along the car, because every box lies as high as the car is at its middle.
 */
final class VanBody {
	static final double FLOOR = 0.412, FRONT = 0.62, BACK = -2.34, WALL = 0.895, SIDE = 0.975, ROOF = 2.08;
	private static final double SLICE = 0.25, HEAD = 0.13;
	private static final double[][] NOSE = {{1.500, ROOF}, {1.668, 2.020}, {1.712, 1.970}, {2.235, 1.380}, {2.302, 1.240}, {2.345, 0.900}, {2.350, 0.530}, {2.440, 0.530}};
	private static final double[][] FIXED = fixed();

	private VanBody() {
	}

	static double[][] boxes(Parked p) {
		List<double[]> out = new ArrayList<>(Arrays.asList(FIXED));
		double t = p.open[Parked.HOOD], aside = 0.085 * smooth(t / 0.22), back = 1.190 * smooth((t - 0.10) / 0.90);
		run(out, WALL + aside, SIDE + aside, 0.345, 1.975, -0.500 - back, 0.722 - back);
		for (int s = -1; s <= 1; s += 2) {
			double turn = 1.92 * p.open[Parked.BACK], front = 1.15 * p.open[s < 0 ? Parked.LEFT : Parked.RIGHT];
			leaf(out, s * 0.800, -2.372, -s * Math.cos(turn), -Math.sin(turn), 0.795, 0.420);
			if (front > 0.05) leaf(out, s * 0.930, 1.848, s * Math.sin(front), -Math.cos(front), 1.130, 0.620);
		}
		return out.toArray(new double[0][]);
	}

	static double smooth(double t) {
		t = Math.clamp(t, 0, 1);
		return t * t * (3 - 2 * t);
	}

	private static double[][] fixed() {
		List<double[]> out = new ArrayList<>();
		run(out, -SIDE, SIDE, 0, FLOOR, -2.485, FRONT);
		run(out, -SIDE, -WALL, 0, 2.05, -2.405, FRONT);
		run(out, WALL, SIDE, 0, 2.05, -2.405, -0.500);
		for (int s = -1; s <= 1; s += 2) {
			run(out, s < 0 ? -0.935 : 0.520, s < 0 ? -0.520 : 0.935, 0, 0.800, -1.730, -0.850);
			run(out, s < 0 ? -WALL : 0.800, s < 0 ? -0.800 : WALL, 0, 1.900, -2.405, -2.330);
			run(out, s < 0 ? -0.785 : 0.755, s < 0 ? -0.755 : 0.785, ROOF, 2.389, -2.125, 0.975);
		}
		run(out, -SIDE, SIDE, 0, ROOF, FRONT, 1.500); // seats, dashboard, front doors: nobody walks there
		for (double a = 1.500; a < 2.440 - 1e-6; a += SLICE / 2) add(out, -SIDE, SIDE, 0, high(a + SLICE / 4), a, Math.min(2.440, a + SLICE / 2));
		// the roof over the cargo room is a sheet: it carries from above, and from below only the head stops at it, a little higher, so that slopes do not pin anybody down
		run(out, -0.900, 0.900, ROOF + HEAD, ROOF, BACK, FRONT);
		run(out, -0.770, 0.770, ROOF + HEAD, 2.262, -2.110, 0.960);
		run(out, -0.620, -0.375, ROOF + HEAD, 2.375, -2.330, 1.120);
		run(out, -0.375, -0.255, ROOF + HEAD, 2.300, -2.330, 1.120);
		run(out, 0.205, 0.615, ROOF + HEAD, 2.330, -2.210, 1.090);
		return out.toArray(new double[0][]);
	}

	private static double high(double a) {
		for (int i = 1; i < NOSE.length; i++) if (a <= NOSE[i][0]) return NOSE[i - 1][1] + (NOSE[i][1] - NOSE[i - 1][1]) * (a - NOSE[i - 1][0]) / (NOSE[i][0] - NOSE[i - 1][0]);
		return 0.530;
	}

	private static void add(List<double[]> out, double r0, double r1, double y0, double y1, double a0, double a1) {
		out.add(new double[]{r0 * Spec.BIG, r1 * Spec.BIG, y0 * Spec.BIG, y1 * Spec.BIG, a0 * Spec.BIG, a1 * Spec.BIG});
	}

	private static void run(List<double[]> out, double r0, double r1, double y0, double y1, double a0, double a1) {
		int n = Math.max(1, (int) Math.round((a1 - a0) / SLICE));
		for (int i = 0; i < n; i++) add(out, r0, r1, y0, y1, a0 + (a1 - a0) * i / n, a0 + (a1 - a0) * (i + 1) / n);
	}

	/** A door that hangs at a hinge and points this way. */
	private static void leaf(List<double[]> out, double r, double a, double wr, double wa, double length, double y0) {
		for (int i = 0; i < 4; i++) {
			double at = (i + 0.5) * length / 4, hr = Math.abs(wr) * length / 8 + 0.03, ha = Math.abs(wa) * length / 8 + 0.03;
			add(out, r + wr * at - hr, r + wr * at + hr, y0, 1.975, a + wa * at - ha, a + wa * at + ha);
		}
	}
}
