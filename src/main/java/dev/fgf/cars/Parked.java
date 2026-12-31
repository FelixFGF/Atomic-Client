package dev.fgf.cars;

import org.joml.Matrix4f;

/** A car that stands in the world: its motion plus everything you can switch on it. */
public final class Parked {
	private static final float GAS = 0.30f, BRAKE = 0.28f; // how far the pedals turn
	static final int LEFT = 0, RIGHT = 1, HOOD = 2, BACK = 3; // in the van the sliding door and the two rear doors
	final Car car;
	final float[] open = new float[4], oOpen = new float[4], window = new float[2], oWindow = new float[2];
	final boolean[] wide = new boolean[4], down = new boolean[2];
	boolean lamps, wipers, hazard, horn, own; // own = lights chosen by hand
	boolean radio;
	float pending; // damage from outside that the next tick takes
	int hurt; // ticks the health bar still shows after damage
	float back, oBack; // 0 to 1: turned round to look out of the rear window
	int mending, calm; // ticks: after a repair no damage from the own hand; since the last damage
	int since; // the tick at which the radio was switched on, counted round in the length of the song
	int blink; // -1 left, 1 right
	float wiper, oWiper, foot, oFoot; // foot: 0 over the gas, 1 over the brake
	/** The two front seats: somebody sits there, for how many ticks, and ticks that a hand still needs at the radio. */
	final boolean[] taken = new boolean[2];
	final int[] sat = new int[2], knob = new int[2];
	static final int LOOSE = 8;
	int press, loosen, loosening, knock; // hand at the starter, belt that opens and on which side, passenger door that shuts again by itself
	float lever, oLever; // the hand on the gear lever
	private int shift;
	/** One arm that rests upright and wipes to both sides, and where the wipers are in their way now. */
	boolean both;
	float phase;
	/** Names on the plate and behind the wheel. A car of somebody else follows the last state heard of it. */
	String owner = "", driver = "";
	CarState told;
	Pit pit; // what goes on with it now: it comes, goes or is repaired
	int number; // tells the cars of one owner apart
	private int silent;
	/** Of this frame: whole car and each part, camera relative. */
	final Matrix4f root = new Matrix4f();
	Matrix4f[] at = new Matrix4f[0];

	Parked(Car car) {
		this.car = car;
	}

	public Car body() {
		return car;
	}

	public void lights(boolean on) {
		lamps = on;
	}

	/** The radio starts its song from the beginning. */
	void radio(boolean on, long tick) {
		radio = on;
		if (on) since = (int) (tick % CarSound.SONG);
	}

	/** 0 = everything shut, 1 = as good as in the open. Lids of the other cars lead to no cabin. */
	float airy() {
		float a = 0.30f * (window[0] + window[1]) + 0.50f * (open[LEFT] + open[RIGHT]);
		if (car.spec.van()) a += 0.65f * open[HOOD] + 0.75f * open[BACK];
		return Math.min(1, a);
	}

	/** Doors and lids. */
	public void openAll(boolean yes) {
		java.util.Arrays.fill(wide, yes);
	}

	/** News of a car that another player moves. */
	void hear(CarState s) {
		boolean first = told == null;
		told = s;
		silent = 0;
		number = s.number();
		owner = s.owner();
		driver = s.driver();
		for (int i = 0; i < 4; i++) wide[i] = s.has(CarState.DOOR << i);
		for (int i = 0; i < 2; i++) down[i] = s.has(CarState.WINDOW << i);
		lamps = s.has(CarState.LAMPS);
		wipers = s.has(CarState.WIPERS);
		hazard = s.has(CarState.HAZARD);
		horn = s.has(CarState.HORN);
		radio = s.has(CarState.RADIO);
		since = s.flags() >> CarState.SINCE;
		blink = s.has(CarState.LEFT) ? -1 : s.has(CarState.RIGHT) ? 1 : 0;
		if (!first && car.running != s.has(CarState.RUNNING)) press = Cabin.PRESS;
		car.hp = s.health();
		car.running = s.has(CarState.RUNNING);
		car.handbrake = s.has(CarState.HANDBRAKE);
		car.gear = s.gear();
		float[] had = car.dents.clone();
		car.dented(s.dents());
		if (!first) for (int i = 0; i < 4; i++) if (car.dents[i] < had[i]) Pit.hit(this, i); // the owner repairs it
		if (!first && car.damage == 0 && java.util.stream.IntStream.range(0, 4).anyMatch(i -> had[i] > 0)) pit = new Pit(Pit.Job.SHINE, this);
		if (first) car.put(s.x(), s.y(), s.z(), s.yaw());
	}

	/** One tick towards where the other player's car is by now. */
	void follow(Car.Ground g) {
		float late = Math.min(++silent, 10) * 0.05f; // without news it rolls on for half a second
		CarState s = told;
		boolean moves = silent <= 10;
		car.vx = moves ? s.vx() : 0;
		car.vy = moves ? s.vy() : 0;
		car.vz = moves ? s.vz() : 0;
		car.follow(s.x() + s.vx() * late, s.y() + s.vy() * late, s.z() + s.vz() * late, s.yaw(), s.pitch(), s.roll(), s.steer(), s.wheels(), s.rpm(), s.gas(), s.brake(), g);
	}

	void tick() {
		if (pit != null) {
			pit.tick(this);
			if (pit.over()) pit = null;
		}
		for (int i = 0; i < 4; i++) {
			oOpen[i] = open[i];
			open[i] += ((wide[i] ? 1 : 0) - open[i]) * 0.22f;
		}
		for (int i = 0; i < 2; i++) {
			oWindow[i] = window[i];
			window[i] = Math.clamp(window[i] + (down[i] ? 0.035f : -0.035f), 0, 1);
		}
		oWiper = wiper;
		if (wipers || wiper % 1 > 0.04f) wiper += both ? 0.036f : 0.055f;
		if (!wipers && wiper % 1 < 0.06f) oWiper = wiper = 0;
		for (int i = 0; i < 2; i++) {
			sat[i] = taken[i] ? sat[i] + 1 : 0;
			knob[i] = Math.max(0, knob[i] - 1);
		}
		press = Math.max(0, press - 1);
		loosen = Math.max(0, loosen - 1);
		if (knock > 0 && --knock == 0) wide[RIGHT] = false;
		shift = car.shifting() ? 7 : Math.max(0, shift - 1);
		oLever = lever;
		lever += ((shift > 0 ? 1 : 0) - lever) * 0.5f;
		oFoot = foot;
		foot += ((car.brake > 0.05f ? 1 : 0) - foot) * 0.45f;
	}

	/** 0 at rest, 1 at the far end, -1 at the far end of the other side. */
	private float wipe() {
		return both ? (float) Math.sin(phase * Math.PI * 2) : 0.5f - 0.5f * (float) Math.cos(phase * Math.PI * 2);
	}

	/** Where a foot of the driver is now, in the car: the right one on the gas or the brake, the left one on its rest. */
	org.joml.Vector3f sole(boolean right, float partial) {
		CarModel m = CarModel.get(car.spec.id());
		var gas = m == null ? null : m.part("pedal_gas");
		var brake = m == null ? null : m.part("pedal_brake");
		if (gas == null || brake == null) return null;
		if (!right) return new org.joml.Vector3f(brake.pivot).add(-0.24f, -0.15f, 0.06f);
		var a = new org.joml.Vector3f(0, -0.17f, 0.062f).rotateX(GAS * car.throttle).add(gas.pivot);
		var b = new org.joml.Vector3f(0, -0.15f, 0.062f).rotateX(BRAKE * car.brake).add(brake.pivot);
		float t = mix(oFoot, foot, partial);
		return a.lerp(b, t).add(0, 0, 0.16f * t * (1 - t)); // the foot comes off one pedal before it is over the other
	}

	/** Where the feet rest in front of the other seat. */
	org.joml.Vector3f rest(boolean right) {
		CarModel m = CarModel.get(car.spec.id());
		var brake = m == null ? null : m.part("pedal_brake");
		return brake == null ? null : new org.joml.Vector3f(-brake.pivot.x + (right ? 0.10f : -0.12f), brake.pivot.y - 0.16f, brake.pivot.z + 0.12f);
	}

	/** Where a hand holds the wheel now, in the car. Past a sixth of a turn the rim slides through the hand. */
	org.joml.Vector3f grip(String hand, float partial) {
		CarModel m = CarModel.get(car.spec.id());
		var wheel = m == null ? null : m.part("steer");
		var at = m == null ? null : m.part(hand);
		if (wheel == null || at == null) return null;
		return new org.joml.Vector3f(at.pivot).sub(wheel.pivot).rotateAxis((float) Math.tanh(-mix(car.oSteer, car.steer, partial) * wheel.far) * 1.05f, wheel.axis.x, wheel.axis.y, wheel.axis.z).add(wheel.pivot);
	}

	private static float mix(float a, float b, float t) {
		return a + (b - a) * t;
	}

	/** Places every part for this frame. */
	void place(CarModel m, double cx, double cy, double cz, float partial) {
		Car c = car;
		root.identity().translate((float) (c.ox + (c.x - c.ox) * partial - cx), (float) (c.oy + (c.y - c.oy) * partial - cy), (float) (c.oz + (c.z - c.oz) * partial - cz))
				.rotateY((float) Math.toRadians(180 - mix(c.oYaw, c.yaw, partial))).rotateX((float) Math.toRadians(mix(c.oPitch, c.pitch, partial))).rotateZ((float) -Math.toRadians(mix(c.oRoll, c.roll, partial))).scale(Spec.BIG);
		if (pit != null) root.translateLocal(pit.shake(partial), pit.lift(partial), pit.shake(partial));
		both = m.part("wiper_b") == null;
		phase = (oWiper + (wiper - oWiper) * partial) % 1;
		if (at.length != m.parts.length) {
			at = new Matrix4f[m.parts.length];
			for (int i = 0; i < at.length; i++) at[i] = new Matrix4f();
		}
		float steer = mix(c.oSteer, c.steer, partial);
		for (int i = 0; i < at.length; i++) {
			var p = m.parts[i];
			Matrix4f a = at[i].set(root);
			if (p.parent >= 0) {
				var up = m.parts[p.parent].pivot; // at[] starts in the pivot of its part
				a.set(at[p.parent]).translate(-up.x, -up.y, -up.z);
			}
			a.translate(p.pivot);
			switch (p.name) {
				case "lid_f" -> a.rotate(p.far * mix(oOpen[HOOD], open[HOOD], partial), p.axis);
				case "lid_r" -> a.rotate(p.far * mix(oOpen[BACK], open[BACK], partial), p.axis);
				case "door_l", "door_r", "door_rl", "door_rr" -> a.rotate(p.far * mix(oOpen[p.name.charAt(p.name.length() - 1) == 'l' ? LEFT : RIGHT], open[p.name.charAt(p.name.length() - 1) == 'l' ? LEFT : RIGHT], partial), p.axis);
				case "back_l", "back_r" -> a.rotate(p.far * mix(oOpen[BACK], open[BACK], partial), p.axis);
				case "slide" -> { // out of the wall first, then along it
					double t = mix(oOpen[HOOD], open[HOOD], partial);
					a.translate(p.axis.x * p.far * (float) VanBody.smooth(t / 0.22), 0, p.axis.z * p.far * (float) VanBody.smooth((t - 0.10) / 0.90));
				}
				case "arm_l", "arm_r" -> { // doors that move out before they turn: the first third of the way
					int k = p.name.endsWith("l") ? LEFT : RIGHT;
					float w = p.far * Math.min(1, 3 * mix(oOpen[k], open[k], partial));
					a.translate(p.axis.x * w, p.axis.y * w, p.axis.z * w);
				}
				case "window_l", "window_r", "window_rl", "window_rr" -> {
					int k = p.name.endsWith("l") ? 0 : 1;
					a.rotate(p.far * mix(oWindow[k], window[k], partial), p.axis); // a long arc into the door
				}
				case "wiper_a", "wiper_b" -> a.rotate(p.far * wipe(), p.axis);
				case "steer" -> a.rotate(-steer * p.far, p.axis);
				case "belt_l", "belt_r" -> { // around somebody the strap is drawn by the cabin
					if (sat[p.name.endsWith("l") ? 0 : 1] >= Cabin.GRAB) a.scale(0);
				}
				case "shifter" -> a.rotate((c.shifting() ? 0.22f : 0) + (c.gear < 0 ? 0.12f : 0), p.axis);
				case "pedal_gas" -> a.rotate(GAS * c.throttle, p.axis);
				case "pedal_brake" -> a.rotate(BRAKE * c.brake, p.axis);
				case "pedal_clutch" -> a.rotate(c.shifting() ? GAS : 0, p.axis);
				case "hub_fl", "hub_fr", "hub_rl", "hub_rr" -> {
					int k = (p.name.charAt(4) == 'r' ? 2 : 0) + (p.name.charAt(5) == 'r' ? 1 : 0);
					a.translate(0, -mix(c.oDrop[k], c.drop[k], partial) / Spec.BIG, 0);
					if (k < 2) a.rotateY(-steer);
				}
				case "wheel_fl", "wheel_fr" -> a.set(at[p.parent]).rotateX(-mix(c.oSpinFront, c.spinFront, partial));
				case "wheel_rl", "wheel_rr" -> a.set(at[p.parent]).rotateX(-mix(c.oSpin, c.spin, partial));
				case "strut_f_l", "strut_f_r", "strut_r_l", "strut_r_r", "rod_f_l", "rod_f_r", "rod_r_l", "rod_r_r" -> { // gas strut: barrel on the body, rod on the lid, both always in one line
					boolean rod = p.name.startsWith("rod");
					int k = p.name.charAt(rod ? 4 : 6) == 'f' ? HOOD : BACK;
					var lid = m.part(k == HOOD ? "lid_f" : "lid_r");
					var way = new org.joml.Vector3f(p.axis).mul(p.far);
					var foot = rod ? new org.joml.Vector3f(p.pivot).sub(way) : new org.joml.Vector3f(p.pivot);
					var head = new org.joml.Vector3f(foot).add(way).sub(lid.pivot).rotateAxis(lid.far * mix(oOpen[k], open[k], partial), lid.axis.x, lid.axis.y, lid.axis.z).add(lid.pivot);
					a.set(root).translate(rod ? head : foot).rotate(new org.joml.Quaternionf().rotationTo(way, new org.joml.Vector3f(head).sub(foot)));
				}
				default -> {
				}
			}
		}
	}
}
