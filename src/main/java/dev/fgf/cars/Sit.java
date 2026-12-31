package dev.fgf.cars;

import org.joml.Vector3f;

/**
 * How somebody sits in a car, worked out from the seat of its model: the hips on the cushion, the back along the backrest, the eyes where the camera is.
 * In pixels of the player model (y down, z to its back), from the feet of an upright player at the place of the eyes.
 * neckY, neckZ: top of the body. lean: how far it leans back. length: neck to hips. scale: pixels in one block.
 */
record Sit(float neckY, float neckZ, float lean, float length, float scale) {
	/** The head is smaller than on a standing player and a little ahead of the neck, else it would be in the headrest. The body is narrower than the sides of the seat. */
	static final float HEAD = 0.86f, AHEAD = 0.9f, WIDE = 0.84f, THIN = 0.6f;
	/** Pixels from the hips up to the middle of the legs. */
	static final float HIP = 3;

	static Sit in(Car c) {
		var m = CarModel.get(c.spec.id());
		var at = m == null ? null : m.part("seat");
		Vector3f eye = Cars.eye(c, -1), seat = at == null ? new Vector3f(eye).div(Spec.BIG).add(0, -0.70f, -0.19f) : at.pivot;
		float k = 16 / (Cars.size(c) * 0.9375f), foot = 1.501f * 16 + (0.02f + Cars.lift(c)) * k, lean = c.spec.van() ? 0.215f : c.spec.id().equals("agera") ? 0.42f : 0.37f;
		float hipY = foot - (seat.y + 0.062f) * Spec.BIG * k, hipZ = ((seat.z - 0.05f) * Spec.BIG - eye.z) * k, neck = foot - eye.y * k + 4.9f * HEAD, length = (hipY - neck) / (float) Math.cos(lean);
		return new Sit(neck, hipZ + length * (float) Math.sin(lean), lean, length, k);
	}

	/** Where the middle of the body is, this many pixels below the neck. */
	float y(float down) {
		return neckY + down * (float) Math.cos(lean);
	}

	float z(float down) {
		return neckZ - down * (float) Math.sin(lean);
	}

	/** A place at the body in metres of the car: x pixels to its left, down from the neck, back from its middle. */
	Vector3f place(Car c, int side, float x, float down, float back) {
		Vector3f v = new Vector3f(x, down, back).rotateX(-lean).add(0, neckY, neckZ), eye = Cars.eye(c, side);
		return new Vector3f(eye.x - v.x / scale, (1.501f * 16 - v.y) / scale + 0.02f + Cars.lift(c), eye.z + v.z / scale).div(Spec.BIG);
	}
}
