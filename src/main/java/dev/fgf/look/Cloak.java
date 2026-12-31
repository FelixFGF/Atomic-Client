package dev.fgf.look;

import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Cloth of a cape: a net of points with weight, pinned at the shoulders. It is simulated in the world at a fixed rate, the body is moved
 * along inside these steps. So it behaves the same at 30 and at 1000 FPS. Air pushes only against the face of the cloth, which makes it
 * fill like a sail, slide sideways and flutter. It is a little wider than the shoulders, that gives real folds.
 * Lengths in blocks, x sideways, y up, z away from the back.
 */
public final class Cloak {
	public static final int ROWS = 14, COLS = 9;
	private static final int N = ROWS * COLS;
	private static final float STEP = 1 / 120f, LONG = 1.02f, DOWN = LONG / (ROWS - 1), TOP = 0.285f, LOW = 0.35f, BACK = 0.158f, HIP = -0.70f;
	private static final float GRAVITY = 12, AIR = 0.42f, AIR2 = 0.24f, SLIP = 0.14f, KEEP = 0.9965f;
	// p, q = place now and one step ago, seen from the body's place in the direction of the world. a, b = the last two steps in the frame of the body, for drawing
	private final float[] p = new float[N * 3], q = new float[N * 3], a = new float[N * 3], b = new float[N * 3];
	private final Quaternionf from = new Quaternionf(), to = new Quaternionf(), turn = new Quaternionf();
	private final Vector3f v = new Vector3f(), w = new Vector3f();
	private double fx, fy, fz, px, py, pz;
	private long at;
	private float rest, time, part;
	private boolean placed;

	/** Distance to the neighbour beside and to the one across, for every row. */
	private static final float[] SIDE = new float[ROWS], ACROSS = new float[ROWS];

	static {
		for (int r = 0; r < ROWS; r++) {
			SIDE[r] = wide(r);
			ACROSS[r] = Mth.sqrt(DOWN * DOWN + SIDE[r] * SIDE[r]) * 1.02f;
		}
	}

	/** How often a step brings the points to their distances. Half of it is enough for a cape far away. */
	public int rounds = 8;

	private static float wide(int row) {
		return 2 * Mth.lerp((float) row / (ROWS - 1), TOP, LOW) / (COLS - 1);
	}

	/** Pinned in light pleats. */
	private static float pin(int c, int k) {
		return k == 0 ? (c - (COLS - 1) / 2f) * wide(0) * 0.94f : k == 1 ? -0.01f : BACK + (c % 2 == 0 ? 0.012f : 0);
	}

	private void place() {
		for (int r = 0; r < ROWS; r++) for (int c = 0; c < COLS; c++) {
			int i = (r * COLS + c) * 3;
			v.set(r == 0 ? pin(c, 0) : (c - (COLS - 1) / 2f) * wide(r), -0.01f - r * DOWN, BACK + (c % 2 == 0 ? 0.012f : 0) + 0.08f * r / ROWS);
			a[i] = b[i] = v.x;
			a[i + 1] = b[i + 1] = v.y;
			a[i + 2] = b[i + 2] = v.z;
			v.rotate(to);
			p[i] = q[i] = v.x;
			p[i + 1] = q[i + 1] = v.y;
			p[i + 2] = q[i + 2] = v.z;
		}
		placed = true;
	}

	/** body = turn from the cape to the world without size, x y z = place of the player in the world, leftLeg and rightLeg = how far they swing back in radians. */
	public void move(Matrix3f body, double x, double y, double z, long nanos, float gust, float rightLeg, float leftLeg) {
		float dt = (nanos - at) / 1e9f;
		if (placed && dt < 0.0002f) return; // drawn a second time in the same frame
		at = nanos;
		from.set(to);
		to.setFromNormalized(body);
		fx = px;
		fy = py;
		fz = pz;
		px = x;
		py = y;
		pz = z;
		double dx = px - fx, dy = py - fy, dz = pz - fz;
		if (!placed || dt > 0.5f || dx * dx + dy * dy + dz * dz > 9) {
			place();
			rest = part = 0;
			return;
		}
		float before = rest; // time that had passed since the last step when this frame began
		rest += dt;
		int n = (int) (rest / STEP);
		double last = -before / dt; // when the last step was, as a part of this frame. Below 0 = in the frame before
		for (int i = 1; i <= n; i++) {
			double now = (i * STEP - before) / dt, d = now - Math.max(0, last); // the way before this frame was already made
			turn.set(from).slerp(to, Mth.clamp((float) now, 0, 1));
			step((float) (dx * d), (float) (dy * d), (float) (dz * d), gust, rightLeg, leftLeg);
			last = now;
		}
		rest -= n * STEP;
		part = rest / STEP;
		// what is left of the way of this frame belongs to the next step
		double left = 1 - Math.max(0, last);
		if (left > 0) shift((float) (dx * left), 0.35f * (float) (dy * left), (float) (dz * left));
	}

	/** The body moved on, the points stay where they are in the world. */
	private void shift(float x, float y, float z) {
		for (int i = 0; i < N * 3; i += 3) {
			p[i] -= x;
			p[i + 1] -= y;
			p[i + 2] -= z;
			q[i] -= x;
			q[i + 1] -= y;
			q[i + 2] -= z;
		}
	}

	private void step(float x, float y, float z, float gust, float rightLeg, float leftLeg) {
		shift(x, 0.35f * y, z); // players fall almost three times as fast as real things, cloth would fly over the head
		time += STEP;
		System.arraycopy(b, 0, a, 0, a.length);
		v.set(0, 0, 1).rotate(turn); // a light wind that always comes a little from behind the shoulders keeps idle cloth alive
		float wx = v.z * 0.35f * gust, wz = -v.x * 0.35f * gust;
		for (int r = 1; r < ROWS; r++) for (int c = 0; c < COLS; c++) {
			int i = (r * COLS + c) * 3, u = i - COLS * 3, d = r < ROWS - 1 ? i + COLS * 3 : i, l = c > 0 ? i - 3 : i, h = c < COLS - 1 ? i + 3 : i;
			float ax = p[h] - p[l], ay = p[h + 1] - p[l + 1], az = p[h + 2] - p[l + 2], bx = p[u] - p[d], by = p[u + 1] - p[d + 1], bz = p[u + 2] - p[d + 2];
			float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, len = Mth.sqrt(nx * nx + ny * ny + nz * nz);
			if (len > 1e-7f) {
				nx /= len;
				ny /= len;
				nz /= len;
			}
			float vx = (p[i] - q[i]) * KEEP, vy = (p[i + 1] - q[i + 1]) * KEEP, vz = (p[i + 2] - q[i + 2]) * KEEP;
			float ux = wx - vx / STEP, uy = -vy / STEP, uz = wz - vz / STEP, speed = Mth.sqrt(ux * ux + uy * uy + uz * uz), t = (float) r / ROWS;
			// eddies run down the cloth, faster and stronger the more air passes
			float eddy = t * (0.10f * gust + 0.17f * Math.min(speed, 9)) * (Mth.sin(time * (5 + speed) - r * 0.75f + c * 0.22f) + 0.6f * Mth.sin(time * (8.3f + 1.4f * speed) - r * 1.1f - c * 0.35f));
			float face = ux * nx + uy * ny + uz * nz + eddy, push = Mth.clamp(face * (AIR + AIR2 * Math.abs(face)), -45, 45);
			float g = STEP * STEP;
			q[i] = p[i];
			q[i + 1] = p[i + 1];
			q[i + 2] = p[i + 2];
			p[i] += Mth.clamp(vx, -0.15f, 0.15f) + g * (nx * push + SLIP * ux);
			p[i + 1] += Mth.clamp(vy, -0.15f, 0.15f) + g * (ny * push + SLIP * uy - GRAVITY);
			p[i + 2] += Mth.clamp(vz, -0.15f, 0.15f) + g * (nz * push + SLIP * uz);
		}
		for (int c = 0; c < COLS; c++) {
			v.set(pin(c, 0), pin(c, 1), pin(c, 2)).rotate(turn);
			int i = c * 3;
			p[i] = q[i] = v.x;
			p[i + 1] = q[i + 1] = v.y;
			p[i + 2] = q[i + 2] = v.z;
		}
		for (int n = 0; n < rounds; n++) {
			for (int r = 1; r < ROWS; r++) for (int c = 0; c < COLS; c++) {
				pull(r, c, r - 1, c, DOWN, 1, 0.8f);
				if (c > 0) pull(r, c, r, c - 1, SIDE[r] * 1.05f, 0.9f, 0.05f); // gives way sideways, so it folds instead of standing like a board
				if (c > 0) pull(r, c, r - 1, c - 1, ACROSS[r], 0.5f, 0.02f);
				if (c < COLS - 1) pull(r, c, r - 1, c + 1, ACROSS[r], 0.5f, 0.02f);
				if (r > 1) pull(r, c, r - 2, c, 2 * DOWN, 0, 0.30f); // does not fold sharply
				if (r > 3) pull(r, c, r - 4, c, 4 * DOWN, 0, 0.22f); // and does not roll up
				if (c > 1) pull(r, c, r, c - 2, 2 * SIDE[r], 0, 0.03f);
			}
			if (n % 2 == 1) for (int i = COLS * 3; i < N * 3; i += 3) body(i, rightLeg, leftLeg);
		}
		turn.conjugate(to2);
		for (int i = 0; i < N * 3; i += 3) {
			v.set(p[i], p[i + 1], p[i + 2]).rotate(to2);
			b[i] = v.x;
			b[i + 1] = v.y;
			b[i + 2] = v.z;
		}
	}

	private final Quaternionf to2 = new Quaternionf();

	/** Brings two points to their distance. far, near = how strictly when they are too far apart or too close. The row at the shoulders does not move. */
	private void pull(int r0, int c0, int r1, int c1, float length, float far, float near) {
		int i = (r0 * COLS + c0) * 3, j = (r1 * COLS + c1) * 3;
		float x = p[i] - p[j], y = p[i + 1] - p[j + 1], z = p[i + 2] - p[j + 2], d = Mth.sqrt(x * x + y * y + z * z);
		if (d < 1e-6f) return;
		float k = (d - length) / d * (d > length ? far : near), ka = r1 == 0 ? k : k * 0.5f, kb = r1 == 0 ? 0 : k * 0.5f;
		p[i] -= x * ka;
		p[i + 1] -= y * ka;
		p[i + 2] -= z * ka;
		p[j] += x * kb;
		p[j + 1] += y * kb;
		p[j + 2] += z * kb;
	}

	/** The cloth stays behind the back, and a leg that swings back pushes it. */
	private void body(int i, float rightLeg, float leftLeg) {
		turn.conjugate(to2);
		v.set(p[i], p[i + 1], p[i + 2]).rotate(to2);
		float least = BACK, leg = v.x < 0 ? rightLeg : leftLeg;
		if (v.y < HIP && leg > 0) least += Mth.sin(Math.min(1.2f, leg)) * (HIP - v.y);
		boolean high = v.y > 0.10f;
		if (v.z >= least && !high) return;
		if (v.z < least) v.z = least;
		if (high) v.y = 0.10f;
		w.set(v).rotate(turn);
		// rubs a little: loses part of its speed along the body
		q[i] = Mth.lerp(0.12f, q[i], p[i]) + w.x - p[i];
		q[i + 1] = Mth.lerp(0.12f, q[i + 1], p[i + 1]) + w.y - p[i + 1];
		q[i + 2] = Mth.lerp(0.12f, q[i + 2], p[i + 2]) + w.z - p[i + 2];
		p[i] = w.x;
		p[i + 1] = w.y;
		p[i + 2] = w.z;
	}

	private float get(int r, int c, int k) {
		int i = (r * COLS + c) * 3 + k;
		return Mth.lerp(part, a[i], b[i]);
	}

	public float x(int r, int c) {
		return get(r, c, 0);
	}

	public float y(int r, int c) {
		return get(r, c, 1);
	}

	public float z(int r, int c) {
		return get(r, c, 2);
	}
}
