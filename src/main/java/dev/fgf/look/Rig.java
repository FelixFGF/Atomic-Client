package dev.fgf.look;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Turns the channels of {@link Keys} into the six parts of the player model. The model has no knees, elbows or waist, so:
 * feet stay where they are put and the legs aim at them from the hips, the hips sink as far as the legs allow, the chest
 * turns on the waist with arms and neck riding on it, and a leg or arm that has to be shorter is squeezed a little, which
 * reads as a bent joint. Space in here: x right of the dancer, y up, z back, in pixels. One instance per thread.
 */
public final class Rig {
	public static final int HEAD = 0, BODY = 1, RARM = 2, LARM = 3, RLEG = 4, LLEG = 5;
	/** From the middle of the shoulder to the middle of the hand, from the hip to the sole. */
	private static final float ARM = 9, LEG = 12;

	/** Where the hips are and how they are turned. The parts below are relative to them, as if the dancer stood upright. */
	public final Vector3f hips = new Vector3f();
	public final Quaternionf turn = new Quaternionf();
	public final Vector3f[] pos = new Vector3f[6];
	public final Quaternionf[] rot = new Quaternionf[6];
	/** Length of a part, 1 = as built. */
	public final float[] tall = {1, 1, 1, 1, 1, 1};
	/** Middle of the hands, right then left. */
	public final Vector3f[] hand = {new Vector3f(), new Vector3f()};
	/** How far a foot missed its place and a hand its point, for the test. */
	public float missed, pulled;
	public final float[] c = new float[Keys.N];

	private final Quaternionf all = new Quaternionf(), chest = new Quaternionf(), q = new Quaternionf(), back = new Quaternionf();
	private final Vector3f foot = new Vector3f(), joint = new Vector3f(), dir = new Vector3f(), goal = new Vector3f(), other = new Vector3f(), w = new Vector3f();
	private static final Vector3f DOWN = new Vector3f(0, -1, 0);
	private static final Vector3f[] REF = {new Vector3f(0.35f, 0, -1).normalize(), new Vector3f(-0.35f, 0, -1).normalize()};
	private static final Quaternionf[] TO_REF = {new Quaternionf().rotationTo(DOWN, REF[0]), new Quaternionf().rotationTo(DOWN, REF[1])};

	public Rig() {
		for (int i = 0; i < 6; i++) {
			pos[i] = new Vector3f();
			rot[i] = new Quaternionf();
		}
	}

	private static float rad(float d) {
		return d * (float) (Math.PI / 180);
	}

	/** Twists first, then leans forward, then to the side. */
	private static Quaternionf lean(Quaternionf to, float pitch, float yaw, float roll) {
		return to.rotationZ(rad(-roll)).rotateX(rad(-pitch)).rotateY(rad(-yaw));
	}

	/** The turn that brings a hanging limb to a direction, without spinning it around itself anywhere it can really go. */
	private void swing(Quaternionf to, Vector3f d, int side) {
		to.rotationTo(REF[side], d).mul(TO_REF[side]);
	}

	/** Leaves the pose in the fields and returns this. */
	public Rig pose(Keys k, double time) {
		k.sample(time, c);
		return solve();
	}

	Rig solve() {
		missed = pulled = 0;
		all.rotationY(rad(-c[Keys.TURN]));
		turn.set(all).mul(lean(q, c[Keys.HP], c[Keys.HYAW], c[Keys.HR]));
		// how high the hips can be with each foot on its place; a lifted foot has little to say
		float air = c[Keys.AIR], high = 0, low = Math.min(c[Keys.RF + 1], c[Keys.LF + 1]);
		hips.set(c[Keys.SX], 0, -c[Keys.SZ]);
		all.transform(hips);
		for (int s = 0; s < 2; s++) {
			foot(s);
			turn.transform(joint.set(s == 0 ? 2 : -2, 0, 0));
			float x = foot.x - hips.x - joint.x, z = foot.z - hips.z - joint.z, y = foot.y + (float) Math.sqrt(Math.max(16, LEG * LEG - x * x - z * z)) - joint.y + 1.5f * (foot.y - air - low);
			if (s == 0) high = y;
			else { // the lower one wins, softly
				float d = Math.max(0, 1 - Math.abs(high - y) / 1.2f);
				high = Math.min(high, y) - d * d * 0.3f;
			}
		}
		high += c[Keys.BEND];
		hips.y = high + (c[Keys.HIPS] + air - high) * c[Keys.FLOOR];
		turn.conjugate(back);
		for (int s = 0; s < 2; s++) {
			foot(s);
			int part = RLEG + s;
			local(foot, w);
			joint.set(s == 0 ? 2 : -2, 12, 0);
			w.sub(joint, dir);
			float d = Math.max(0.01f, dir.length());
			dir.div(d);
			tall[part] = Math.clamp(d / LEG, 0.62f, 1.05f);
			missed = Math.max(missed, Math.abs(d - tall[part] * LEG));
			swing(rot[part], dir, s);
			rot[part].rotateY(rad((s == 0 ? -1 : 1) * c[Keys.RTOE + s] + 0.7f * c[Keys.HYAW]));
			// a leg that is too short still ends at the foot: the hip gives a little
			pos[part].set(w).fma(-LEG * tall[part], dir).lerp(joint, d > tall[part] * LEG ? 0.7f : 0);
		}
		lean(chest, c[Keys.CP], c[Keys.CYAW], c[Keys.CR]);
		rot[BODY].set(chest);
		chest.transform(pos[BODY].set(0, 12, 0)).add(0, 12, 0);
		pos[HEAD].set(pos[BODY]);
		rot[HEAD].rotationY(rad(-c[Keys.LOOK])).rotateX(rad(-c[Keys.NOD])).rotateZ(rad(-c[Keys.TILT]));
		for (int s = 0; s < 2; s++) {
			int part = RARM + s, h = Keys.RH + 3 * s;
			float side = s == 0 ? 1 : -1, stage = c[Keys.RSTAGE + s];
			chest.transform(goal.set(side * c[h], c[h + 1] - 12, -c[h + 2])).add(0, 12, 0);
			if (stage != 0) {
				all.transform(foot.set(side * c[h], c[h + 1], -c[h + 2]));
				goal.lerp(local(foot, w), stage);
			}
			chest.transform(joint.set(side * 6, 10 + c[Keys.RSHRUG + s], 0)).add(0, 12, 0);
			goal.sub(joint, dir);
			float d = Math.max(0.01f, dir.length());
			dir.div(d);
			tall[part] = Math.clamp(d / ARM, 0.78f, 1.04f);
			// the shoulder gives a little when the hand is close or too far; a hand on its way past the shoulder swings round it
			float give = Math.clamp(d - tall[part] * ARM, -0.8f, 1.2f);
			pulled = Math.max(pulled, Math.abs(d - tall[part] * ARM - give));
			chest.conjugate(q).transform(dir, other);
			swing(rot[part], other, s);
			rot[part].premul(chest);
			joint.fma(give, dir);
			hand[s].set(joint).fma(ARM * tall[part], dir);
			// the arm hangs one pixel outside of the point it turns around
			rot[part].transform(other.set(side, 0, 0));
			pos[part].set(joint).sub(other);
		}
		return this;
	}

	private void foot(int s) {
		int f = Keys.RF + 3 * s;
		all.transform(foot.set((s == 0 ? 1 : -1) * c[f], c[f + 1], -c[f + 2]));
		foot.y += c[Keys.AIR];
	}

	/** From the stage into the space of the hips. */
	private Vector3f local(Vector3f from, Vector3f to) {
		return back.transform(from.sub(hips, to)).add(0, 12, 0);
	}

	/** Numbers of a packed pose: seven for each part, then hips and turn. */
	static final int PACK = 48;

	/**
	 * The pose as numbers that can be blended one by one. Arms and legs count from straight ahead, where they never point
	 * the other way, so a blend takes no short cut behind the back.
	 */
	void pack(float[] to) {
		for (int i = 0; i < 6; i++) {
			int o = i * 7;
			q.set(rot[i]);
			if (i == RARM || i == LARM) q.premul(rot[BODY].conjugate(back));
			if (i >= RARM) q.mul(TO_REF[i & 1].conjugate(back));
			log(q, to, o);
			to[o + 3] = pos[i].x;
			to[o + 4] = pos[i].y;
			to[o + 5] = pos[i].z;
			to[o + 6] = tall[i];
		}
		log(turn, to, 42);
		to[45] = hips.x;
		to[46] = hips.y;
		to[47] = hips.z;
	}

	void unpack(float[] from) {
		for (int i = 0; i < 6; i++) {
			int o = i * 7;
			exp(from, o, rot[i]);
			if (i >= RARM) rot[i].mul(TO_REF[i & 1]);
			if (i == RARM || i == LARM) rot[i].premul(rot[BODY]);
			pos[i].set(from[o + 3], from[o + 4], from[o + 5]);
			tall[i] = from[o + 6];
		}
		exp(from, 42, turn);
		hips.set(from[45], from[46], from[47]);
	}

	/** Axis times angle. */
	private static void log(Quaternionf q, float[] to, int o) {
		float sin = (float) Math.sqrt(q.x * q.x + q.y * q.y + q.z * q.z), sign = q.w < 0 ? -1 : 1;
		float k = sin < 1e-6f ? 2 * sign : sign * 2 * (float) Math.atan2(sin, q.w * sign) / sin;
		to[o] = q.x * k;
		to[o + 1] = q.y * k;
		to[o + 2] = q.z * k;
	}

	private static void exp(float[] from, int o, Quaternionf to) {
		float x = from[o], y = from[o + 1], z = from[o + 2], a = (float) Math.sqrt(x * x + y * y + z * z);
		float k = a < 1e-6f ? 0.5f : (float) Math.sin(a / 2) / a;
		to.set(x * k, y * k, z * k, (float) Math.cos(a / 2));
	}
}
