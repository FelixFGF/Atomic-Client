package dev.fgf.cars;

import dev.fgf.render.Air;
import org.joml.Vector3f;

/**
 * What the people in the two front seats do with their hands, and the belts over them. Places in metres in the car, x right, y up, z back.
 * side: -1 the driver, 1 the seat beside.
 */
final class Cabin {
	/** Ticks after sitting down: the hand reaches the belt, has it closed, is back. */
	static final float GRAB = 9;
	private static final float CLICK = 21, BACK = 27;
	static final int PRESS = 12, START = 33; // one push at a button, and when the engine is started after getting in

	private Cabin() {
	}

	private static float smooth(float t) {
		t = Math.clamp(t, 0, 1);
		return t * t * (3 - 2 * t);
	}

	private static Vector3f mark(Parked p, String name) {
		var m = CarModel.get(p.car.spec.id());
		var at = m == null ? null : m.part(name);
		return at == null ? null : new Vector3f(at.pivot);
	}

	/** Where the belt comes out of the wall, behind the outer shoulder. */
	private static Vector3f anchor(Parked p, int side) {
		Vector3f eye = mark(p, "eye"), seat = mark(p, "seat");
		return new Vector3f(side * (Math.abs(seat.x) + 0.25f), eye.y - 0.10f, eye.z + 0.20f);
	}

	private static Vector3f buckle(Parked p, int side) {
		Vector3f seat = mark(p, "seat");
		return new Vector3f(side * (Math.abs(seat.x) - 0.215f), seat.y + 0.035f, seat.z + 0.05f);
	}

	/** The button or key that starts the engine: right of the wheel, in the GT3 on its left. */
	private static Vector3f starter(Parked p) {
		return mark(p, "steer").add(left(p) ? -0.235f : 0.235f, -0.035f, -0.075f);
	}

	private static boolean left(Parked p) {
		return p.car.spec.id().equals("gt3");
	}

	/** The hand on its way from the wheel to the belt, across the body to the buckle and back. */
	private static Vector3f tongue(Parked p, int side, float t) {
		Vector3f from = anchor(p, side).add(-side * 0.02f, -0.20f, -0.22f), to = buckle(p, side).add(0, 0.05f, -0.03f);
		float k = smooth((t - GRAB) / (CLICK - GRAB));
		return from.lerp(to, k).add(0, 0, -0.16f * 4 * k * (1 - k));
	}

	/** Where a hand is now, in the car. Null: the model does not say. */
	static Vector3f hand(Parked p, int side, boolean right, float partial) {
		Vector3f seat = mark(p, "seat"), at = side < 0 ? p.grip(right ? "hand_r" : "hand_l", partial) : seat == null ? null : new Vector3f(-seat.x + (right ? 0.13f : -0.13f), seat.y + 0.13f, seat.z - 0.24f);
		if (at == null || seat == null) return at;
		float k = side < 0 && right ? smooth(p.oBack + (p.back - p.oBack) * partial) : 0; // one arm round the headrest beside
		if (k > 0) at.lerp(new Vector3f(-seat.x, mark(p, "eye").y - 0.08f, mark(p, "eye").z + 0.22f), k);
		float t = p.sat[side < 0 ? 0 : 1];
		if (t > 0) t += partial;
		if (right == side > 0 && t > 0 && t < BACK) { // the outer hand does the belt
			if (t < GRAB) at.lerp(tongue(p, side, 0), smooth((t - 2) / (GRAB - 3)));
			else if (t < CLICK) at = tongue(p, side, t);
			else at = tongue(p, side, CLICK).lerp(at, smooth((t - CLICK) / (BACK - CLICK)));
		}
		if (side < 0 && right != left(p)) at.lerp(starter(p), push(p.press, partial));
		Vector3f radio = p.knob[side < 0 ? 0 : 1] > 0 ? mark(p, "radio") : null;
		if (radio != null && right == side < 0) at.lerp(radio.add(side * 0.10f, -0.02f, 0.03f), push(p.knob[side < 0 ? 0 : 1], partial));
		if (side < 0 && right && p.car.spec.van()) at.lerp(mark(p, "shifter").add(0, 0.12f, 0.03f), smooth(p.oLever + (p.lever - p.oLever) * partial));
		return at;
	}

	/** Out and back again. left: ticks that are left of it. */
	private static float push(int left, float partial) {
		return left <= 0 ? 0 : smooth(2.6f * Math.min(left - partial, PRESS - left + partial) / PRESS);
	}

	/** The belts of everybody who sits in this car. */
	static void belts(Air air, Parked p, float partial) {
		if (mark(p, "seat") == null || p.root.m30() * p.root.m30() + p.root.m31() * p.root.m31() + p.root.m32() * p.root.m32() > 900) return;
		Car c = p.car;
		Sit sit = Sit.in(c);
		for (int side = -1; side <= 1; side += 2) {
			float t = p.sat[side < 0 ? 0 : 1];
			if (t > 0) t += partial;
			if (p.loosen > 0 && side == p.loosening) t = GRAB + (CLICK - GRAB) * Math.max(0, p.loosen - partial) / Parked.LOOSE;
			if (t < GRAB) continue;
			boolean shut = t >= CLICK;
			float q = -side; // the outer shoulder in the pixels of the model
			Vector3f hold = p.root.transformPosition(shut ? buckle(p, side) : tongue(p, side, t)), top = p.root.transformPosition(anchor(p, side)), low = p.root.transformPosition(new Vector3f(anchor(p, side)).set(side * (Math.abs(mark(p, "seat").x) + 0.225f), mark(p, "seat").y + 0.01f, mark(p, "seat").z + 0.09f));
			// past the head, over the shoulder, along the chest and across the hips, just above the legs and half a pixel off the clothes
			float lap = sit.length() - Sit.HIP - 1.9f, half = 4 * Sit.WIDE + 0.45f, front = -2.45f;
			Vector3f beside = at(p, sit, side, q * 4.3f, -0.5f, 1.4f), shoulder = at(p, sit, side, q * 3.2f, -0.02f, -0.6f), chest = at(p, sit, side, q * 2.2f, 0.7f, front), belly = at(p, sit, side, -q * (half - 0.5f), lap - 0.6f, front), in = at(p, sit, side, -q * half, lap + 0.1f, front + 0.6f), out = at(p, sit, side, q * half, lap + 0.1f, front + 0.6f), over = at(p, sit, side, q * (half - 0.7f), lap, front);
			Vector3f ahead = p.root.transformDirection(new Vector3f(0, 0.25f, -1)).normalize(), high = p.root.transformDirection(new Vector3f(0, 1, -0.35f)).normalize();
			if (shut) {
				band(air, new Vector3f[]{top, beside, shoulder, chest, belly, hold}, new Vector3f[]{high, high, high, ahead, ahead, ahead});
				band(air, new Vector3f[]{low, out, over, belly, in, hold}, new Vector3f[]{ahead, ahead, ahead, ahead, ahead, ahead});
			} else {
				band(air, new Vector3f[]{top, hold}, new Vector3f[]{high, ahead});
				band(air, new Vector3f[]{low, hold}, new Vector3f[]{ahead, ahead});
			}
			air.billboard(hold.x, hold.y, hold.z, 0.022f, 0, Cars.dim(0xFFB9BEC4), Air.SOLID);
		}
	}

	private static Vector3f at(Parked p, Sit sit, int side, float x, float down, float back) {
		return p.root.transformPosition(sit.place(p.car, side, x, down, back));
	}

	/** A strap over these points. normals: where its flat side looks. */
	private static void band(Air air, Vector3f[] at, Vector3f[] normals) {
		Vector3f[] wide = new Vector3f[at.length];
		for (int i = 0; i < at.length; i++) {
			Vector3f way = new Vector3f(at[Math.min(i + 1, at.length - 1)]).sub(at[Math.max(i - 1, 0)]);
			wide[i] = way.cross(normals[i]).normalize(0.026f);
			if (i > 0 && wide[i].dot(wide[i - 1]) < 0) wide[i].negate();
		}
		for (int i = 0; i + 1 < at.length; i++) for (int k = 0; k < 2; k++) { // twice: a lighter seam lies on each edge
			float w = k == 0 ? 1 : 0.72f, up = k * 0.0015f;
			int color = Cars.dim(k == 0 ? 0xFF34383D : 0xFF1B1E22);
			Vector3f a = new Vector3f(wide[i]).mul(w), b = new Vector3f(wide[i + 1]).mul(w), n0 = new Vector3f(normals[i]).mul(up).add(at[i]), n1 = new Vector3f(normals[i + 1]).mul(up).add(at[i + 1]);
			air.vertex(n0.x - a.x, n0.y - a.y, n0.z - a.z, 0, 0, color, Air.SOLID);
			air.vertex(n0.x + a.x, n0.y + a.y, n0.z + a.z, 0, 0, color, Air.SOLID);
			air.vertex(n1.x + b.x, n1.y + b.y, n1.z + b.z, 0, 0, color, Air.SOLID);
			air.vertex(n1.x - b.x, n1.y - b.y, n1.z - b.z, 0, 0, color, Air.SOLID);
		}
	}
}
