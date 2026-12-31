package dev.fgf.cars;

/** One car and how it moves: tyres that slip, gears, springs, walls. Knows nothing of the game, so it can be tested alone. Yaw as in the game: 0 looks to +z, grows clockwise. */
public final class Car {
	/** The world as the tyres feel it. */
	public interface Ground {
		/** Height of the highest top not above y + up, or y - 4 when there is nothing. */
		double top(double x, double y, double z, double up);

		/** Something solid higher than a wheel can climb. */
		boolean wall(double x, double y, double z);

		/** True: what stood here was too weak for this speed and is gone now. */
		default boolean smash(double x, double y, double z, float speed) {
			return false;
		}

		/** 1 = dry asphalt. */
		float grip(double x, double y, double z);
	}

	private static final int STEPS = 5;
	private static final float DT = 0.05f / STEPS, G = 9.81f;
	public final Spec spec;
	public double x, y, z, ox, oy, oz;
	public float yaw, pitch, roll, oYaw, oPitch, oRoll; // degrees
	public float vx, vy, vz, turn; // turn in rad/s
	public float steer, oSteer, rpm, spin, oSpin, spinFront, oSpinFront, throttle, brake, slide, wheelspin, damage, crash;
	public float hp = 100;
	float crashDone; // what the running crash has cost so far
	int crashAge = 99;
	public int gear = 1;
	public boolean automatic = true, running, grounded = true;
	public float climb = 1.05f;
	private float shift, vPitch, vRoll, accel, side, held;
	public float donut; // 1 = turns on the spot round its front axle with spinning rear wheels
	public final float[] dents = new float[4]; // how deep the body is pushed in: front, rear, left, right
	public final float[] drop = new float[4], oDrop = new float[4]; // how far each wheel hangs below its rest place: fl fr rl rr

	// what the driver does
	public float gas, stop, wheel;
	public boolean handbrake;
	public float help = 0.6f; // drift help, 0 to 1
	boolean drifting; // the second state: only on purpose, see states()
	private float way = 1, idle, swing, swung, flick;
	private float soft, bend, tilt; // smooth wheel, how fast the way bends, how fast the angle changes (rad/s)
	private float flickSide;
	private boolean catching; // out of the drift: the way bends to where the nose points
	private boolean ahead; // after a J-turn the brake pedal counts as the throttle until it is let go

	public Car(Spec spec, double x, double y, double z, float yaw) {
		this.spec = spec;
		this.x = ox = x;
		this.y = oy = y;
		this.z = oz = z;
		this.yaw = oYaw = yaw;
	}

	public float forward() {
		double r = Math.toRadians(yaw);
		return (float) (-Math.sin(r) * vx + Math.cos(r) * vz);
	}

	public float sideways() {
		double r = Math.toRadians(yaw);
		return (float) (-Math.cos(r) * vx - Math.sin(r) * vz);
	}

	public float speed() {
		return (float) Math.sqrt(vx * vx + vz * vz);
	}

	/** Angle between where the car points and where it goes, degrees. */
	public float drift() {
		return speed() < 3 ? 0 : (float) Math.toDegrees(Math.atan2(sideways(), Math.abs(forward())));
	}

	public void shift(int by) {
		int to = Math.clamp(gear + by, -1, spec.gears().length);
		if (to != gear && shift <= 0) {
			gear = to;
			shift = 0.12f;
		}
	}

	public boolean shifting() {
		return shift > 0;
	}

	/** Stands here from now on, without a way in between. */
	public void put(double x, double y, double z, float yaw) {
		this.x = ox = x;
		this.y = oy = y;
		this.z = oz = z;
		this.yaw = oYaw = yaw;
		turn = 0;
	}

	/** The car of another player: comes close to the place it is told, the rest is only for the eyes. */
	void follow(double tx, double ty, double tz, float tYaw, float tPitch, float tRoll, float tSteer, float spinning, float tRpm, float tGas, float tBrake, Ground g) {
		remember();
		double dx = tx - x, dy = ty - y, dz = tz - z;
		if (dx * dx + dy * dy + dz * dz > 100) put(tx, ty, tz, tYaw);
		else {
			x += dx * 0.4;
			y += dy * 0.4;
			z += dz * 0.4;
		}
		float by = (float) Math.IEEEremainder(tYaw - yaw, 360);
		yaw += by * 0.4f;
		turn = by * 0.4f * 20 * (float) Math.PI / 180;
		pitch += (tPitch - pitch) * 0.4f;
		roll += (tRoll - roll) * 0.4f;
		steer += (tSteer - steer) * 0.4f;
		rpm += (tRpm - rpm) * 0.4f;
		wheelspin = spinning;
		throttle = tGas;
		brake = tBrake;
		float vf = forward();
		spinFront += vf / spec.wheel() * 0.05f;
		if (!handbrake) spin += vf / spec.wheel() * (1 + wheelspin * 1.5f) * 0.05f;
		slide = Math.clamp((Math.abs(drift()) - 8) / 20, 0, 1);
		crash = 0;
		float hw = spec.halfWidth() * 0.84f;
		for (int i = 0; i < 4; i++) {
			double right = i % 2 == 0 ? -hw : hw, ahead = i < 2 ? spec.front() : -spec.rear();
			hang(i, right, ahead, g.top(px(right, ahead), y, pz(right, ahead), climb));
		}
	}

	private void hang(int i, double right, double ahead, double ground) {
		double corner = y + Math.sin(Math.toRadians(pitch)) * ahead - Math.sin(Math.toRadians(roll)) * right;
		drop[i] += (Math.clamp((float) (corner - ground), -0.09f, 0.13f) - drop[i]) * 0.6f;
	}

	private void remember() {
		ox = x;
		oy = y;
		oz = z;
		oYaw = yaw;
		oPitch = pitch;
		oRoll = roll;
		oSteer = steer;
		oSpin = spin;
		oSpinFront = spinFront;
		System.arraycopy(drop, 0, oDrop, 0, 4);
	}

	public void tick(Ground g) {
		remember();
		crash = 0;
		float grip = g.grip(x, y, z);
		for (int i = 0; i < STEPS; i++) {
			drive(grip);
			walls(g); // every substep, so that no block is skipped at top speed
		}
		stand(g);
		if (speed() < 0.05f && gas == 0) vx = vz = turn = 0;
	}

	private void drive(float surface) {
		double r = Math.toRadians(yaw);
		float s = (float) Math.sin(r), c = (float) Math.cos(r);
		float vf = -s * vx + c * vz, vr = -c * vx - s * vz, fast = Math.abs(vf);
		// steering: less lock at speed, and the wheels follow the slide a little as a driver would do it
		float lock = (float) Math.toRadians(spec.steer()) / (1 + fast * 0.055f);
		float follow = fast > 4 && vf > 0 ? Math.clamp((float) Math.atan2(vr, vf) * 0.72f, -0.6f, 0.6f) : 0;
		float want = Math.clamp(wheel * lock + follow, -0.62f, 0.62f);
		steer += Math.clamp(want - steer, -(Math.abs(want) < Math.abs(steer) ? 12 : 8) * DT, (Math.abs(want) < Math.abs(steer) ? 12 : 8) * DT);

		// full lock and full gas at walking pace for a moment, or at once out of a slide: the car goes round in a circle until the driver lets go
		float pace = 2.5f + 0.9f * spec.grip() * G * (0.54f + 0.46f * spec.allWheel()); // what this car reaches in that moment from walking pace
		boolean asks = running && grounded && gas > 0.7f && stop < 0.1f && Math.abs(wheel) > 0.8f && gear >= 0 && speed() < (donut > 0 ? Math.max(12, pace + 1) : pace) && surface > 0.1f;
		held = asks ? held + DT * (handbrake || Math.abs(drift()) > 25 ? 4 : 1) : 0;
		donut += Math.clamp((held > 0.9f ? 1 : 0) - donut, -4 * DT, 2.5f * DT);

		// pedals and gears
		if (ahead && stop <= 0) ahead = false;
		float go = running ? ahead ? Math.max(gas, stop) : gas : 0, halt = ahead ? 0 : stop;
		if (automatic && running) {
			if (gear >= 0 && stop > 0 && vf < 0.6f) gear = -1;
			else if (gear < 0 && gas > 0 && vf > -0.6f) gear = 1;
			if (gear < 0) {
				go = stop;
				halt = gas;
			} else if (gear == 0) gear = 1;
			else if (shift <= 0) {
				float up = spec.redline() * (0.42f + 0.52f * gas), down = spec.redline() * (0.22f + 0.24f * gas);
				if (donut > 0) shift(gear > 1 ? -1 : 0);
				else if (rpm > up && gear < spec.gears().length && (wheelspin < 0.6f || rpm > spec.redline() * 0.95f)) shift(1);
				else if (gear > 1 && fast / spec.wheel() * spec.ratio(gear) * 9.55f < down && fast / spec.wheel() * spec.ratio(gear - 1) * 9.55f < spec.redline() * 0.9f) shift(-1);
			}
		}
		throttle += (go - throttle) * 0.25f;
		brake = halt;
		if (shift > 0) shift -= DT;
		float ratio = spec.ratio(gear), wheelRpm = Math.abs(vf) / spec.wheel() * Math.abs(ratio) * 9.55f;
		float load = spec.mass() * G, down = 1 + fast * fast * 0.00012f; // wings press the car down
		float grip = spec.grip() * surface * (grounded ? 1 : 0) * down;
		float rearLoad = load * (0.54f + Math.clamp(accel * 0.012f, -0.15f, 0.15f)), frontLoad = load - rearLoad;

		// Space held with the gas at a standstill: the rear wheels spin on the spot (burnout); letting go is the launch
		boolean burn = handbrake && running && grounded && gas > 0.6f && gear > 0 && fast < 2.5f && surface > 0.1f;
		float push = 0;
		if (running && shift <= 0 && gear != 0 && rpm < spec.redline() * 0.995f) push = spec.torque(Math.max(rpm, spec.idle() * 2)) * throttle * ratio * 0.9f / spec.wheel();
		if (running && throttle < 0.05f && gear != 0) push -= Math.signum(vf) * Math.min(fast, 1) * 0.12f * spec.torque() * Math.abs(ratio) / spec.wheel() * rpm / spec.redline();
		float most = grip * (rearLoad + frontLoad * spec.allWheel() * (1 - donut)); // round in circles only the rear wheels drive
		float over = most < 1 ? 1 : Math.max(0, Math.abs(push) / most - 1);
		wheelspin += (Math.clamp(over, 0, 1) - wheelspin) * 0.15f;
		if (!handbrake && Math.abs(steer) < 0.25f && donut == 0) wheelspin = Math.min(wheelspin, 0.32f);
		wheelspin += (0.9f - wheelspin) * donut * 0.10f;
		if (burn) wheelspin += (1 - wheelspin) * 0.2f;
		push = Math.clamp(push, -most, most);

		float stopping = halt * grip * load * 0.98f + (handbrake ? grip * rearLoad * 0.55f : 0) + 180 + (running ? 0 : 900) + (gas == 0 && fast < 6 ? 1300 : 0);
		stopping = Math.min(stopping, fast * spec.mass() / DT); // brakes hold, they never push back
		float fx = push - Math.signum(vf) * stopping - spec.drag() * vf * fast;
		if (burn) fx = -vf * spec.mass() * 0.5f / DT; // held on the brake while the tyres howl

		// tyres: side force rises with the slip angle, then falls off
		float base = Math.max(fast, 1.6f), a = spec.front(), b = spec.rear();
		float front = (float) Math.atan2(vr + a * turn, base) - steer * Math.signum(vf == 0 ? 1 : vf), back = (float) Math.atan2(vr - b * turn, base);
		float left = most < 1 ? 0 : (1 - 0.5f * donut) * (float) Math.sqrt(Math.max(0.12f, 1 - Math.min(1, push * push / (most * most)) * 0.75f)) * (1 - 0.45f * wheelspin);
		float ff = -tyre(front) * grip * frontLoad * (1 - 0.35f * halt), fr = -tyre(back) * grip * rearLoad * (1.35f - 0.29f * donut) * (handbrake ? (burn ? left : 0.3f) : left);
		float ax = fx / spec.mass() - ff * (float) Math.sin(steer) / spec.mass(), ay = (ff * (float) Math.cos(steer) + fr) / spec.mass();
		float inertia = spec.mass() * 1.35f;
		float w = turn + (a * ff * (float) Math.cos(steer) - b * fr) / inertia * DT;
		w *= 1 - 0.6f * DT;
		w += (Math.signum(wheel) * 2.75f * Math.min(1, 0.55f + surface * 0.45f) - w) * donut * 0.10f;
		vf += ax * DT;
		vr += ay * DT;
		// walking pace: the car rolls where the wheels point
		float slow = grounded ? Math.clamp(1 - speed() / 5, 0, 1) * (1 - donut) * Math.min(1, surface * 1.6f) : 0;
		w += (vf * (float) Math.tan(steer) / (a + b) - w) * slow * 0.35f;
		vr += (b * w - vr) * slow * 0.35f;
		turn = Math.clamp(w, -3.4f, 3.4f);
		accel += (ax - accel) * 0.12f;
		side += (ay - side) * 0.12f;
		slide = grounded && speed() > 2.5f ? Math.clamp((Math.abs(back) - 0.13f) * 4, 0, 1) : 0;
		if (handbrake && fast > 3 && grounded) slide = Math.max(slide, 0.5f);

		float wantRpm = !running ? 0 : gear == 0 || shift > 0 ? spec.idle() + throttle * spec.redline() * 0.85f : Math.max(spec.idle() + throttle * 1800 * Math.max(0, 1 - wheelRpm / 3000), wheelRpm * (1 + wheelspin * 0.7f));
		wantRpm += (spec.redline() * 0.74f - wantRpm) * donut;
		if (burn) wantRpm = spec.redline() * 0.82f;
		rpm += (Math.min(wantRpm, spec.redline()) - rpm) * (running ? 0.28f : 0.06f);
		spinFront += vf / spec.wheel() * DT;
		spin += burn ? 30 * DT : handbrake && fast > 1 ? 0 : (vf / spec.wheel() * (1 + wheelspin * 1.5f) + donut * 26) * DT;

		if (states(vf, vr, throttle, halt, surface)) return;
		// grip: the car goes where the wheels point, never more than 6 degrees beside it on dry ground
		if (!handbrake && donut == 0 && grounded && surface > 0.8f && Math.abs(vf) > 6 && Math.abs(vr) < Math.abs(vf) * 0.6f) {
			float most6 = Math.abs(vf) * 0.105f;
			if (Math.abs(vr) > most6) {
				float all = (float) Math.hypot(vf, vr);
				vr = Math.clamp(vr, -most6, most6);
				vf = Math.copySign((float) Math.sqrt(all * all - vr * vr), vf);
			}
		}
		vx = -s * vf - c * vr;
		vz = c * vf - s * vr;
		yaw += (float) Math.toDegrees(turn * DT); // after the speed: only the tyres turn it
		x += vx * DT;
		z += vz * DT;
	}

	/** Drift and J-turn: here the car is steered by rule, not by its tyres. True when this substep is done. */
	private boolean states(float vf, float vr, float throttle, float halt, float surface) {
		float speed = (float) Math.hypot(vx, vz), body = (float) Math.toRadians(yaw);
		float course = speed > 0.1f ? (float) Math.atan2(-vx, vz) : body, beta = (float) Math.IEEEremainder(course - body, Math.PI * 2);
		// J-turn: backwards fast, Space and the wheel
		if (swing <= 0 && handbrake && grounded && running && Math.abs(wheel) > 0.3f && Math.abs(beta) > 2.4f && speed > 4.2f) {
			swing = 0.9f;
			swung = beta;
			way = Math.signum(wheel);
			drifting = catching = false;
		}
		if (swing > 0) {
			swing -= DT;
			float k = Math.clamp(swing / 0.9f, 0, 1);
			float now = (swung < 0 ? -1 : 1) * Math.abs(swung) * k * k * (3 - 2 * k);
			if (swing <= 0) {
				now = 0;
				gear = 1;
				ahead = true;
			}
			return move(course, now, speed);
		}
		flick -= DT;
		if (Math.abs(wheel) > 0.7f) {
			boolean kick = flick > 0 && Math.signum(wheel) != flickSide && throttle > 0.9f && speed > 14;
			flickSide = Math.signum(wheel);
			flick = 0.3f;
			if (kick && !drifting && grounded && Math.abs(beta) < 0.5f) {
				begin(flickSide);
			}
		}
		if (!drifting && handbrake && grounded && running && donut == 0 && Math.abs(wheel) > 0.3f && speed > 5 && vf > 0 && surface > 0.1f) {
			begin(Math.signum(wheel));
		}
		if (drifting) {
			idle = Math.abs(wheel) < 0.1f && !handbrake ? idle + DT : 0;
			if (!handbrake && (throttle < 0.12f || halt > 0.2f || idle >= 0.25f) || speed < 5 || !grounded || donut > 0 || help <= 0) {
				drifting = false;
				catching = grounded && donut == 0 && speed > 2;
			}
		}
		if (!drifting && !catching) return false;
		float hold = spec.grip() * surface * G / Math.max(speed, 4); // how fast the way can bend with normal grip
		soft += (wheel - soft) * DT / 0.10f;
		if (drifting) {
			if (soft * way < -0.3f) way = -way; // over to the other side in one swing
			float into = Math.clamp(soft * way, 0, 1);
			float angle = (0.34f + 0.40f * into + (handbrake ? 0.08f : 0)) * (0.7f + 0.5f * help);
			tilt += ((-way * angle - beta) * 40 - tilt * 12.6f) * DT; // a damped spring: no jump at the start, none over the middle
			float rate = Math.min(1.9f, hold * (handbrake ? 1.45f : 1.2f)) * (0.35f + 0.65f * into); // tighter than with grip: made for narrow bends
			bend += (way * rate - bend) * DT / 0.16f;
			beta += tilt * DT;
			slide = Math.clamp(Math.abs(beta) * 3, 0, 1);
			return move(course + bend * DT, beta, speed * (1 - (handbrake ? 0.10f : throttle > 0.5f ? 0.02f : 0.09f) * DT));
		}
		tilt += (-beta * 100 - tilt * 20) * DT;
		bend += (wheel * hold * 0.6f - bend) * DT / 0.16f;
		beta += tilt * DT;
		if (Math.abs(beta) < 0.03f && Math.abs(tilt) < 0.4f) catching = false;
		slide = Math.clamp(Math.abs(beta) * 2, 0, 1);
		return move(course + (bend + tilt * 0.8f) * DT, beta, speed * (1 - 0.1f * DT)); // the car leaves where the nose points, it does not turn back
	}

	private void begin(float side) {
		if (!catching) {
			tilt = 0;
			bend = turn;
		}
		drifting = true;
		catching = false;
		way = side;
		soft = wheel;
		idle = 0;
	}

	private boolean move(float course, float beta, float speed) {
		float body = (float) Math.toRadians(yaw), to = course - beta, by = (float) Math.IEEEremainder(to - body, Math.PI * 2);
		turn = Math.clamp(by / DT, -3.4f, 3.4f);
		yaw += (float) Math.toDegrees(by);
		vx = (float) -Math.sin(course) * speed;
		vz = (float) Math.cos(course) * speed;
		x += vx * DT;
		z += vz * DT;
		return true;
	}

	private static float tyre(float slip) {
		return (float) Math.sin(1.55f * Math.atan(9.5f * slip)); // falls off a little less past the peak: a slide holds better
	}

	float worst() {
		return Math.max(Math.max(dents[0], dents[1]), Math.max(dents[2], dents[3]));
	}

	/** The dents as four digits, for other players and the file. */
	int dented() {
		int n = 0;
		for (float d : dents) n = n * 10 + Math.round(d * 9);
		return n;
	}

	void dented(int digits) {
		for (int i = 3; i >= 0; i--, digits /= 10) dents[i] = digits % 10 / 9f;
		damage = worst();
	}

	/** Point of the car in the world, right and ahead from its middle. */
	public double px(double right, double ahead) {
		double r = Math.toRadians(yaw);
		return x - Math.cos(r) * right - Math.sin(r) * ahead;
	}

	public double pz(double right, double ahead) {
		double r = Math.toRadians(yaw);
		return z - Math.sin(r) * right + Math.cos(r) * ahead;
	}

	/** Every point of the outline that is inside something solid pushes the car out and stops it there. */
	private void walls(Ground g) {
		float w = spec.halfWidth(), n = spec.nose(), t = spec.tail();
		float[][] at = {{-w * 0.8f, n}, {0, n}, {w * 0.8f, n}, {-w, n * 0.6f}, {w, n * 0.6f}, {-w, 0}, {w, 0}, {-w, -t * 0.6f}, {w, -t * 0.6f}, {-w * 0.8f, -t}, {0, -t}, {w * 0.8f, -t}};
		for (int round = 0; round < 3; round++) {
			boolean hit = false;
			for (float[] p : at) {
				double qx = px(p[0], p[1]), qz = pz(p[0], p[1]);
				if (!g.wall(qx, y, qz)) continue;
				if (g.smash(qx, y, qz, speed())) {
					crash = Math.max(crash, 3.5f);
					bump(p[0], p[1], 5);
					vx *= 0.94f;
					vz *= 0.94f;
					if (!g.wall(qx, y, qz)) continue;
				}
				hit = true;
				// the way out: the nearest side of the block that is open
				double fx = qx - Math.floor(qx), fz = qz - Math.floor(qz), best = 9;
				float nx = 0, nz = 0;
				double[][] ways = {{-1, 0, fx}, {1, 0, 1 - fx}, {0, -1, fz}, {0, 1, 1 - fz}};
				for (double[] way : ways) {
					double much = way[2] + 0.002;
					if (much < best && !g.wall(qx + way[0] * much, y, qz + way[1] * much)) {
						best = much;
						nx = (float) way[0];
						nz = (float) way[1];
					}
				}
				if (best > 1.1) { // deep inside: back towards the middle of the car
					double dx = x - qx, dz = z - qz, d = Math.max(0.01, Math.sqrt(dx * dx + dz * dz));
					nx = (float) (dx / d);
					nz = (float) (dz / d);
					best = 0.2;
				}
				x += nx * best;
				z += nz * best;
				float into = vx * nx + vz * nz;
				if (into < 0) {
					crash = Math.max(crash, -into);
					bump(p[0], p[1], -into);
					vx -= into * nx * 1.18f;
					vz -= into * nz * 1.18f;
					vx *= 0.94f;
					vz *= 0.94f;
					float rx = (float) (qx - x), rz = (float) (qz - z);
					turn = Math.clamp(turn + (rx * nz - rz * nx) * -into * 0.16f, -3, 3);
				}
			}
			if (!hit) break;
		}
	}

	/** Two cars that touch push each other apart and share their speed. follows: b belongs to another PC, which works out its half itself. */
	static boolean meet(Car a, Car b, boolean follows) {
		if (Math.abs(a.y - b.y) > 1.2) return false;
		double ra = Math.toRadians(a.yaw), rb = Math.toRadians(b.yaw);
		double[][] axes = {{-Math.sin(ra), Math.cos(ra)}, {-Math.cos(ra), -Math.sin(ra)}, {-Math.sin(rb), Math.cos(rb)}, {-Math.cos(rb), -Math.sin(rb)}};
		double la = (a.spec.nose() + a.spec.tail()) / 2, lb = (b.spec.nose() + b.spec.tail()) / 2, wa = a.spec.halfWidth(), wb = b.spec.halfWidth();
		double dx = a.px(0, a.spec.nose() - la) - b.px(0, b.spec.nose() - lb), dz = a.pz(0, a.spec.nose() - la) - b.pz(0, b.spec.nose() - lb), least = 9, nx = 0, nz = 0;
		for (double[] n : axes) {
			double far = dx * n[0] + dz * n[1];
			double deep = la * Math.abs(n[0] * axes[0][0] + n[1] * axes[0][1]) + wa * Math.abs(n[0] * axes[1][0] + n[1] * axes[1][1]) + lb * Math.abs(n[0] * axes[2][0] + n[1] * axes[2][1]) + wb * Math.abs(n[0] * axes[3][0] + n[1] * axes[3][1]) - Math.abs(far);
			if (deep <= 0) return false;
			if (deep < least) {
				least = deep;
				nx = far < 0 ? -n[0] : n[0];
				nz = far < 0 ? -n[1] : n[1];
			}
		}
		float ma = 1f / a.spec.mass(), mb = 1f / b.spec.mass(), into = (float) ((a.vx - b.vx) * nx + (a.vz - b.vz) * nz);
		a.x += nx * least * ma / (ma + mb);
		a.z += nz * least * ma / (ma + mb);
		if (!follows) {
			b.x -= nx * least * mb / (ma + mb);
			b.z -= nz * least * mb / (ma + mb);
		}
		if (into >= 0) return true;
		float push = -into * 1.15f / (ma + mb);
		a.knock(nx, nz, push * ma, -into, b);
		if (!follows) b.knock(-nx, -nz, push * mb, -into, a);
		return true;
	}

	private void knock(double nx, double nz, float much, float hard, Car other) {
		double r = Math.toRadians(yaw), dx = other.x - x, dz = other.z - z;
		float right = Math.clamp((float) (-Math.cos(r) * dx - Math.sin(r) * dz), -spec.halfWidth(), spec.halfWidth()), ahead = Math.clamp((float) (-Math.sin(r) * dx + Math.cos(r) * dz), -spec.tail(), spec.nose());
		vx += (float) nx * much;
		vz += (float) nz * much;
		turn = Math.clamp(turn + (float) ((px(right, ahead) - x) * nz - (pz(right, ahead) - z) * nx) * much * 0.12f, -3, 3);
		crash = Math.max(crash, hard * 0.7f);
		bump(right, ahead, hard * 0.7f);
	}

	/** A knock at this place of the outline with this speed bends the nearest side in. */
	void bump(float right, float ahead, float hard) {
		if (hard < 4) return;
		int k = Math.abs(ahead) / spec.nose() > Math.abs(right) / spec.halfWidth() * 0.9f ? ahead > 0 ? 0 : 1 : right < 0 ? 2 : 3;
		dents[k] = Math.min(1, dents[k] + (hard - 4) * 0.02f);
		damage = worst();
	}

	private void stand(Ground g) {
		float hw = spec.halfWidth() * 0.84f;
		double[] h = new double[4];
		double sum = 0;
		int on = 0;
		for (int i = 0; i < 4; i++) {
			double right = i % 2 == 0 ? -hw : hw, ahead = i < 2 ? spec.front() : -spec.rear();
			// three points along the way of the wheel make a ramp out of a step
			double top = 0;
			for (int k = -1; k <= 1; k++) top += g.top(px(right, ahead + k * 0.42), y, pz(right, ahead + k * 0.42), climb);
			h[i] = top / 3;
			if (h[i] > y - 0.35) on++;
			sum += h[i];
		}
		double floor = sum / 4;
		boolean was = grounded;
		grounded = on > 0 && y - floor < 0.45;
		if (grounded && y + vy * 0.05 <= floor + 0.12) {
			if (!was && vy < -6) crash = Math.max(crash, -vy * 0.6f);
			double next = y + (floor - y) * 0.42;
			vy = Math.clamp((float) ((next - y) / 0.05), -8, 9);
			if (floor - next < 0.004 && floor - next > -0.004) {
				next = floor;
				vy = 0;
			}
			y = next;
		} else {
			vy = Math.max(-50, vy - G * 1.6f * 0.05f);
			y = Math.max(y + vy * 0.05, floor);
			grounded = y - floor < 0.05;
		}
		double base = spec.front() + spec.rear();
		float slopeP = (float) Math.toDegrees(Math.atan2((h[0] + h[1] - h[2] - h[3]) / 2, base)), slopeR = (float) Math.toDegrees(Math.atan2((h[0] + h[2] - h[1] - h[3]) / 2, hw * 2));
		boolean near = y - floor < 0.6;
		// the body leans on its springs: nose up under power, out of the corner
		float wantP = near ? Math.clamp(slopeP, -40, 40) + Math.clamp(accel * 0.16f, -2.2f, 1.8f) : pitch * 0.97f - 0.6f, wantR = near ? Math.clamp(slopeR, -35, 35) + Math.clamp(side * -0.17f, -2.6f, 2.6f) : roll * 0.98f;
		vPitch = (vPitch + (wantP - pitch) * 0.30f) * 0.55f;
		vRoll = (vRoll + (wantR - roll) * 0.30f) * 0.55f;
		pitch += vPitch;
		roll += vRoll;
		for (int i = 0; i < 4; i++) {
			double right = i % 2 == 0 ? -hw : hw, ahead = i < 2 ? spec.front() : -spec.rear();
			hang(i, right, ahead, h[i]);
		}
	}
}
