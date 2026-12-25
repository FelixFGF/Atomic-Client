package dev.fgf.ui;

/** Damped spring, integrated in fixed 4 ms steps so it behaves the same at 30 and 3000 FPS. */
public final class Spring {
	private static final float STEP = 0.004f;
	public float value, velocity, target;
	private float rest;
	public float stiffness, damping;

	public Spring(float value, float stiffness, float damping) {
		this.value = this.target = value;
		this.stiffness = stiffness;
		this.damping = damping;
	}

	/** Visible overshoot, for toggles, buttons and panels. */
	public static Spring bouncy(float value) {
		return new Spring(value, 420f, 22f);
	}

	/** No visible overshoot, for scrolling and fades. */
	public static Spring smooth(float value) {
		return new Spring(value, 260f, 32f);
	}

	public float to(float t, float dt) {
		target = t;
		if (!Anim.enabled) {
			value = t;
			velocity = 0;
			return value;
		}
		rest = Math.min(rest + dt, 0.1f); // after a long stall do not simulate seconds of motion
		while (rest >= STEP) {
			velocity += (stiffness * (target - value) - damping * velocity) * STEP;
			value += velocity * STEP;
			rest -= STEP;
		}
		if (Math.abs(target - value) < 0.0005f && Math.abs(velocity) < 0.005f) {
			value = target;
			velocity = 0;
		}
		return value;
	}

	public void snap(float v) {
		value = target = v;
		velocity = 0;
	}

	public boolean settled() {
		return value == target;
	}
}
