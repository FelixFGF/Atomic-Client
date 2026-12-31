package dev.fgf.look;

import java.util.List;
import org.joml.Vector3f;

/** Measures what the eye would dislike: jumps, feet that slide, hands and feet that miss, hands inside the body. */
final class Check {
	/** Beats per second of a fast song; the dance clock never runs faster. Gestures run on seconds. */
	private static final double FAST = 2.3;

	record Result(double turn, double way, double slide, double under, double missed, double pulled, double inside, double close, String where) {
		boolean ok() {
			return turn < 34 && way < 3.4 && slide < 0.12 && under < 0.35 && missed < 0.9 && pulled < 9 && inside < 1.3 && close < 0.01;
		}
	}

	static Result of(Keys k) {
		double step = (k.beats ? FAST : 1) / 60, turn = 0, way = 0, slide = 0, under = 0, missed = 0, pulled = 0, inside = 0, close = 0;
		String[] at = new String[8];
		Rig a = new Rig(), b = new Rig();
		a.pose(k, 0);
		b.pose(k, k.len - 1e-5);
		close = move(a, b)[1] / 16 + move(a, b)[0] / 60;
		for (double t = 0; t < k.len; t += step) {
			a.pose(k, t);
			b.pose(k, t + step);
			double[] m = move(a, b);
			if (m[0] > turn) at[0] = String.format("%.2f", t);
			if (m[1] > way) at[1] = String.format("%.2f", t);
			turn = Math.max(turn, m[0]);
			way = Math.max(way, m[1]);
			for (int s = 0; s < 2; s++) {
				int f = Keys.RF + 3 * s;
				if (!k.slides && a.c[f + 1] < 0.02 && b.c[f + 1] < 0.02 && a.c[Keys.AIR] < 0.02 && b.c[Keys.AIR] < 0.02 && a.c[Keys.FLOOR] < 0.5) {
					double d = Math.hypot(b.c[f] - a.c[f], b.c[f + 2] - a.c[f + 2]);
					if (d > slide) at[2] = String.format("%.2f", t);
					slide = Math.max(slide, d);
				}
				under = Math.max(under, -a.c[f + 1]);
				// middle of the hand against head and chest boxes
				in(a, s, Rig.HEAD, -4, 0, -4, 4, 8, 4);
				double d = Math.max(in(a, s, Rig.HEAD, -4, 0, -4, 4, 8, 4), in(a, s, Rig.BODY, -4, -12, -2, 4, 0, 2));
				if (d > inside) at[6] = String.format("%.2f", t);
				inside = Math.max(inside, d);
			}
			if (a.missed > missed) at[4] = String.format("%.2f", t);
			if (a.pulled > pulled) at[5] = String.format("%.2f", t);
			missed = Math.max(missed, a.missed);
			pulled = Math.max(pulled, a.pulled);
		}
		return new Result(turn, way, slide, under, missed, pulled, inside, close, List.of(s(at[0]), s(at[1]), s(at[2]), s(at[4]), s(at[5]), s(at[6])).toString());
	}

	private static String s(String x) {
		return x == null ? "-" : x;
	}

	/** Largest turn in degrees and largest way in pixels of any part. */
	private static double[] move(Rig a, Rig b) {
		double turn = 0, way = 0;
		for (int p = 0; p < 6; p++) for (int e = 0; e < 2; e++) {
			Vector3f x = tip(a, p, e), y = tip(b, p, e);
			way = Math.max(way, x.distance(y));
			var q = a.turn.mul(a.rot[p], new org.joml.Quaternionf());
			var r = b.turn.mul(b.rot[p], new org.joml.Quaternionf());
			turn = Math.max(turn, Math.toDegrees(2 * Math.acos(Math.min(1, Math.abs(q.dot(r))))));
		}
		return new double[]{turn, way};
	}

	private static Vector3f tip(Rig r, int p, int e) {
		Vector3f v = new Vector3f(0, e == 0 ? 0 : p == 0 ? 8 : p < 2 || p > 3 ? -12 : -10, 0).mul(1, r.tall[p], 1);
		r.rot[p].transform(v).add(r.pos[p]).sub(0, 12, 0);
		return r.turn.transform(v).add(r.hips);
	}

	/** How deep the middle of a hand is inside a box of a part. */
	private static double in(Rig r, int hand, int part, float x0, float y0, float z0, float x1, float y1, float z1) {
		Vector3f h = new Vector3f(r.hand[hand]).sub(r.pos[part]);
		r.rot[part].conjugate(new org.joml.Quaternionf()).transform(h);
		return Math.max(0, Math.min(Math.min(Math.min(h.x - x0, x1 - h.x), Math.min(h.y - y0, y1 - h.y)), Math.min(h.z - z0, z1 - h.z)));
	}

	public static void main(String[] ids) {
		for (var s : Moves.ALL) if (ids.length == 0 || List.of(ids).contains(s.id())) {
			Result r = of(s.keys());
			System.out.printf("%-16s %s turn %.1f way %.2f slide %.2f under %.2f missed %.2f pulled %.2f inside %.2f close %.3f  %s%n", s.id(), r.ok() ? "ok " : "BAD", r.turn, r.way, r.slide, r.under, r.missed, r.pulled, r.inside, r.close, r.where);
		}
	}
}
