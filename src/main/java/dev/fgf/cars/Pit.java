package dev.fgf.cars;

import dev.fgf.render.Air;
import net.minecraft.client.Minecraft;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayDeque;

/** What one sees and hears when a car comes into the world, is put away or is repaired. */
final class Pit {
	enum Job {COME, AWAY, REPAIR, SHINE}

	/** Ticks: up on the light, one dented side, down again, the light that runs over the paint, the rest of its sparkle. */
	private static final int RAISE = 16, SIDE = 22, SINK = 12, SWEEP = 22, REST = 14;
	/** When the edge of light reaches the ground or the roof, as in the sounds. */
	private static final int GONE = 29, THERE = 19;
	private static final float LIFT = 0.36f;
	private static final int BLUE = 0x00C8FF, PALE = 0xBFF2FF;
	private static final int[] HOT = {0xFFF3D0, 0xFFC46A, 0xFF9A3C, 0xFF7A22};
	private static final RandomSource RANDOM = RandomSource.create();
	private static final ArrayDeque<Bit> BITS = new ArrayDeque<>();

	private enum Look {SPARK, DOT, STAR, SMOKE}

	/** Something small that flies. */
	private record Bit(Look look, double x, double y, double z, float vx, float vy, float vz, float fall, float size, float life, double floor, int color, long born) {
	}

	private final Job job;
	private final float[] had;
	private final int[] sides;
	private int age;
	private float kick, oKick;

	Pit(Job job, Parked p) {
		this.job = job;
		had = p.car.dents.clone();
		sides = job == Job.REPAIR ? java.util.stream.IntStream.of(0, 2, 1, 3).filter(k -> had[k] > 0).toArray() : new int[0];
	}

	private int sink() {
		return RAISE + sides.length * SIDE;
	}

	private int sweep() {
		return job == Job.SHINE ? 0 : sink() + SINK - 2;
	}

	private int end() {
		return switch (job) {
			case COME -> THERE + 9;
			case AWAY -> GONE + 11;
			default -> sweep() + SWEEP + REST;
		};
	}

	boolean over() {
		return age > end();
	}

	/** Nobody gets in or drives while this goes on. */
	boolean busy() {
		return job != Job.SHINE;
	}

	boolean mends() {
		return job == Job.REPAIR;
	}

	/** How far the work is, 0 to 1. */
	float part(float partial) {
		return Math.clamp((age + partial) / end(), 0, 1);
	}

	private static float smooth(float k) {
		k = Math.clamp(k, 0, 1);
		return k * k * (3 - 2 * k);
	}

	/** How much of the car is there, 0 to 1. */
	float there(float partial) {
		float t = age - 1 + partial;
		return job == Job.COME ? smooth((t - 1) / (THERE - 1)) : job == Job.AWAY ? 1 - smooth((t - 5) / (GONE - 5)) : 1;
	}

	private static float roof(Car c) {
		return c.spec.height() / Spec.BIG + (c.spec.van() ? 0.42f : 0.06f);
	}

	/** Height in the car above which nothing is. */
	private float edge(Car c, float partial) {
		return -0.12f + (roof(c) + 0.12f) * there(partial);
	}

	/** For the shader: 1 = nothing above this height, 2 = light across the car at this depth, then its strength. */
	Vector4f work(Car c, float partial) {
		if (job == Job.COME || job == Job.AWAY) return there(partial) >= 1 ? new Vector4f() : new Vector4f(1, edge(c, partial), 1, age + partial);
		float k = (age - 1 + partial - sweep()) / SWEEP;
		return k <= 0 || k >= 1 ? new Vector4f() : new Vector4f(2, depth(c, k), Math.min(1, 6 * k * (1 - k) + 0.3f), age + partial);
	}

	private static float depth(Car c, float k) {
		return -(c.spec.nose() / Spec.BIG + 0.5f) + ((c.spec.nose() + c.spec.tail()) / Spec.BIG + 1) * k;
	}

	/** How high it is lifted now, in blocks. */
	float lift(float partial) {
		if (job != Job.REPAIR) return 0;
		float t = age - 1 + partial, k = (t - sink()) / (SINK - 4f);
		return LIFT * smooth((t - 2) / (RAISE - 4)) * (1 - Math.clamp(k * k * Math.signum(k), 0, 1)) - 0.02f * mix(oKick, kick, partial);
	}

	float shake(float partial) {
		return 0.011f * mix(oKick, kick, partial) * ((age & 1) == 0 ? 1 : -1);
	}

	private static float mix(float a, float b, float k) {
		return a + (b - a) * k;
	}

	private static float any(float from, float to) {
		return from + (to - from) * RANDOM.nextFloat();
	}

	void tick(Parked p) {
		Car c = p.car;
		int t = age++;
		oKick = kick;
		kick *= 0.5f;
		if (job == Job.COME) come(p, t);
		else if (job == Job.AWAY) away(p, t);
		else {
			if (job == Job.REPAIR) repair(p, t);
			int s = t - sweep();
			if (s == 0) CarSound.play(p, "pit_shine", 0.9f, 1);
			if (s >= 0 && s <= SWEEP) for (int i = 0; i < 3; i++) star(p, depth(c, (float) s / SWEEP));
			if (s == SWEEP) for (int i = 0; i < 12; i++) star(p, any(-c.spec.nose(), c.spec.tail()) / Spec.BIG);
		}
	}

	private void come(Parked p, int t) {
		Car c = p.car;
		if (t == 0) CarSound.play(p, "come", 0.9f, 1);
		if (t < THERE) for (int i = 0; i < 16; i++) { // light that gathers from around
			float[] o = outline(c, RANDOM.nextFloat());
			float h = Math.max(0.05f, edge(c, 0) * Spec.BIG + any(-0.1f, 0.25f)), far = any(0.5f, 1.3f), life = any(0.25f, 0.5f);
			double x = c.px(o[0], o[1]), z = c.pz(o[0], o[1]), dx = (x - c.x) * far * 0.6, dz = (z - c.z) * far * 0.6;
			add(Look.DOT, x + dx, c.y + h + far * 0.5, z + dz, (float) -dx / life, -far * 0.5f / life, (float) -dz / life, 0, any(0.02f, 0.05f), life, c.y, RANDOM.nextInt(3) == 0 ? PALE : BLUE);
		}
		if (t == THERE) {
			dust(c, 3);
			for (int i = 0; i < 10; i++) star(p, any(-c.spec.nose(), c.spec.tail()) / Spec.BIG);
		}
	}

	private void away(Parked p, int t) {
		Car c = p.car;
		if (t == 0) CarSound.play(p, "away", 0.9f, 1);
		p.lamps = t < 8 && t % 4 < 2; // flashes twice like a car that is locked
		if (t >= 5 && t < GONE) for (int i = 0; i < 20; i++) {
			float[] o = outline(c, RANDOM.nextFloat());
			float in = any(0.35f, 1), h = Math.max(0.05f, edge(c, 0) * Spec.BIG);
			double x = c.px(o[0] * in, o[1] * in), z = c.pz(o[0] * in, o[1] * in);
			float turn = any(0.2f, 0.6f);
			add(Look.DOT, x, c.y + h, z, (float) -(z - c.z) * turn, any(0.9f, 2.6f), (float) (x - c.x) * turn, -0.8f, any(0.018f, 0.05f), any(0.5f, 1.1f), c.y, RANDOM.nextInt(3) == 0 ? PALE : BLUE);
		}
		if (t == GONE) for (int i = 0; i < 40; i++) { // the last light bursts along the ground
			double a = RANDOM.nextFloat() * Math.PI * 2;
			float v = any(2, 6);
			add(Look.SPARK, c.x, c.y + 0.12, c.z, (float) Math.cos(a) * v, any(0.2f, 1.6f), (float) Math.sin(a) * v, 3, 0.016f, any(0.3f, 0.6f), c.y, i % 3 == 0 ? PALE : BLUE);
		}
	}

	private void repair(Parked p, int t) {
		Car c = p.car;
		if (t == 0) CarSound.play(p, "pit_lift", 0.8f, 1);
		if (t == sink()) {
			CarSound.play(p, "pit_drop", 0.8f, 1);
			Cars.module.save();
		}
		if (t == sink() + SINK - 4) {
			kick = 1.4f;
			dust(c, 4);
		}
		if (t < RAISE || t >= sink()) return;
		int k = sides[(t - RAISE) / SIDE], s = (t - RAISE) % SIDE;
		if (s == 0) CarSound.play(p, "pit_wrench", 0.55f, any(0.94f, 1.08f));
		if (s == 4 || s == 8 || s == 12) {
			c.dents[k] = had[k] * (1 - s / 12f);
			c.damage = c.worst();
			kick = 1;
			hit(p, k);
			var me = Minecraft.getInstance().player;
			if (me != null && p.told == null && me.distanceToSqr(c.x, c.y, c.z) < 64) me.swing(InteractionHand.MAIN_HAND);
		}
		if (s == 14) CarSound.play(p, "pit_weld", 0.6f, any(0.95f, 1.06f));
		if (s >= 14 && s < SIDE - 1) {
			double[] at = side(p, k, 0.12f);
			add(Look.DOT, at[0], at[1], at[2], 0, 0, 0, 0, any(0.35f, 0.75f), 0.09f, c.y, 0x9FD8FF);
			add(Look.STAR, at[0], at[1], at[2], 0, 0, 0, 0, any(0.35f, 0.6f), 0.10f, c.y, 0xEAF7FF);
			for (int i = 0; i < 6; i++) spark(c, k, at, 0.6f);
			if (s % 2 == 0) add(Look.SMOKE, at[0], at[1], at[2], any(-0.2f, 0.2f), 0.6f, any(-0.2f, 0.2f), 0, 0.14f, 1.2f, c.y, 0xB8C2CC);
		}
	}

	/** One stroke of the hammer at this side: 0 front, 1 rear, 2 left, 3 right. */
	static void hit(Parked p, int k) {
		Car c = p.car;
		CarSound.play(p, "pit_hit" + (1 + RANDOM.nextInt(3)), 0.85f, any(0.92f, 1.1f));
		double[] at = side(p, k, 0.35f);
		add(Look.DOT, at[0], at[1], at[2], 0, 0, 0, 0, 0.55f, 0.13f, c.y, 0xFFD9A0);
		for (int i = 0; i < 30; i++) spark(c, k, at, 1);
	}

	private static void spark(Car c, int k, double[] at, float hard) {
		double r = Math.toRadians(c.yaw);
		float right = k == 2 ? -1 : k == 3 ? 1 : 0, ahead = k == 0 ? 1 : k == 1 ? -1 : 0, out = any(0.8f, 4.5f) * hard;
		float vx = (float) (-Math.cos(r) * right - Math.sin(r) * ahead) * out + any(-2, 2) * hard, vz = (float) (-Math.sin(r) * right + Math.cos(r) * ahead) * out + any(-2, 2) * hard;
		add(Look.SPARK, at[0], at[1], at[2], vx, any(-0.5f, 4) * hard, vz, 10, any(0.008f, 0.017f), any(0.25f, 0.75f), c.y, HOT[RANDOM.nextInt(HOT.length)]);
	}

	/** A place on the dented side. */
	private static double[] side(Parked p, int k, float wide) {
		Car c = p.car;
		float w = c.spec.halfWidth(), right = k == 2 ? -w : k == 3 ? w : any(-wide, wide) * 1.4f, ahead = k == 0 ? c.spec.nose() * 0.97f : k == 1 ? -c.spec.tail() * 0.97f : any(-wide, wide) * 2;
		float up = c.spec.van() ? any(0.6f, 0.9f) : any(0.5f, 0.68f);
		return new double[]{c.px(right, ahead), c.y + up * Spec.BIG + up(p), c.pz(right, ahead)};
	}

	/** How high the light carries it now. */
	private static float up(Parked p) {
		return p.pit == null ? 0 : p.pit.lift(1);
	}

	private static void dust(Car c, int each) {
		float w = c.spec.halfWidth() * 0.84f;
		for (int i = 0; i < 4 * each; i++) {
			double right = i % 2 == 0 ? -w : w, ahead = i % 4 < 2 ? c.spec.front() : -c.spec.rear();
			add(Look.SMOKE, c.px(right, ahead), c.y + 0.06, c.pz(right, ahead), any(-1, 1), any(0.1f, 0.4f), any(-1, 1), 0, any(0.12f, 0.24f), any(0.6f, 1.1f), c.y, 0xC9CED4);
		}
	}

	/** A glint on the paint at this depth of the car. */
	private static void star(Parked p, float z) {
		Car c = p.car;
		float len = c.spec.nose() / Spec.BIG, w = c.spec.halfWidth() / Spec.BIG, a = Math.abs(z) / len, roof = roof(c) - (c.spec.van() ? 0.34f : 0.08f);
		if (a > 1.04f) return;
		boolean flank = RANDOM.nextBoolean();
		float low = c.spec.van() ? roof : a < 0.42f ? roof : 0.86f - 0.2f * (a - 0.42f);
		float x = flank ? (RANDOM.nextBoolean() ? w : -w) * 0.98f : any(-0.62f, 0.62f) * w, y = flank ? any(0.45f, c.spec.van() ? 1.6f : 0.8f) : low;
		add(Look.STAR, c.px(x * Spec.BIG, -z * Spec.BIG), c.y + y * Spec.BIG + up(p), c.pz(x * Spec.BIG, -z * Spec.BIG), 0, 0.05f, 0, 0, any(0.10f, 0.26f), any(0.3f, 0.7f), c.y, RANDOM.nextInt(3) == 0 ? 0xFFFFFF : PALE);
	}

	private static void add(Look look, double x, double y, double z, float vx, float vy, float vz, float fall, float size, float life, double floor, int color) {
		BITS.add(new Bit(look, x, y, z, vx, vy, vz, fall, size, life, floor, color, System.currentTimeMillis()));
		while (BITS.size() > 900) BITS.poll();
	}

	static void clear() {
		BITS.clear();
	}

	/** Edge of the car seen from above, as a rounded box a little bigger than it: right and ahead in blocks. */
	private static float[] outline(Car c, float k) {
		double a = k * Math.PI * 2, cos = Math.cos(a), sin = Math.sin(a);
		float half = (c.spec.nose() + c.spec.tail()) / 2, mid = (c.spec.nose() - c.spec.tail()) / 2;
		return new float[]{(float) (Math.signum(cos) * Math.pow(Math.abs(cos), 0.45)) * c.spec.halfWidth() * 1.04f, mid + (float) (Math.signum(sin) * Math.pow(Math.abs(sin), 0.45)) * half * 1.02f};
	}

	private static int with(float alpha, int rgb) {
		return (int) (255 * Math.clamp(alpha, 0, 1)) << 24 | rgb;
	}

	/** Light around the car while the work goes on. */
	void draw(Air glow, Parked p, float partial) {
		Car c = p.car;
		float t = age - 1 + partial, x = p.root.m30(), z = p.root.m32(), ground = p.root.m31() - lift(partial);
		if (job == Job.COME || job == Job.AWAY) {
			float k = there(partial), strong = Math.min(1, 6 * k * (1 - k) + (k > 0.02f && k < 0.98f ? 0.35f : 0));
			curtain(glow, p, edge(c, partial), 0.30f, strong, t * 0.03f);
			glow.ground(x, ground + 0.05f, z, c.spec.nose() * 1.5f, with(0.35f * strong, BLUE), Air.DOT);
			wave(glow, x, ground, z, (t - (job == Job.AWAY ? GONE : THERE)) / 9, c.spec.nose() * 1.7f);
			return;
		}
		float up = lift(partial) / LIFT, turn = t * 0.02f;
		if (up > 0.02f) {
			ring(glow, p, 0.05f - lift(partial), up, turn);
			for (int i = 0; i < 4; i++) { // four posts of light carry it
				Vector3f foot = p.root.transformPosition(new Vector3f((i % 2 == 0 ? -0.72f : 0.72f) * c.spec.halfWidth() / Spec.BIG, 0.16f, (i < 2 ? -0.62f : 0.62f) * c.spec.front() / Spec.BIG));
				post(glow, foot.x, ground + 0.02f, foot.z, foot.y - ground, 0.075f, with(0.85f * up, BLUE));
				glow.ground(foot.x, ground + 0.04f, foot.z, 0.34f, with(0.7f * up, BLUE), Air.RING + 0.3f);
				glow.ground(foot.x, ground + 0.045f, foot.z, 0.30f, with(0.5f * up, BLUE), Air.DOT);
			}
		}
		wave(glow, x, ground, z, (t - sweep() - SWEEP) / 11, c.spec.nose() * 1.5f);
	}

	private static void wave(Air glow, float x, float y, float z, float k, float far) {
		if (k <= 0 || k >= 1) return;
		float r = far * (1 - (1 - k) * (1 - k));
		glow.ground(x, y + 0.06f, z, r, with((1 - k) * 0.9f, BLUE), Air.RING + 0.16f);
		glow.ground(x, y + 0.07f, z, r * 0.78f, with((1 - k) * 0.35f, PALE), Air.RING + 0.3f);
	}

	/** Veil of light that rises from the edge between what is there and what is not. */
	private static void curtain(Air glow, Parked p, float y, float high, float strong, float turn) {
		int n = 56;
		Vector3f a = null;
		for (int i = 0; i <= n; i++) {
			float[] o = outline(p.car, (float) i / n);
			Vector3f b = p.root.transformPosition(new Vector3f(o[0] / Spec.BIG, y, -o[1] / Spec.BIG));
			if (a != null) {
				float beat = (float) (0.55 + 0.45 * Math.sin((i * 0.9f + turn * 40)));
				int low = with(strong * (0.35f + 0.45f * beat), BLUE), none = BLUE;
				glow.vertex(a.x, a.y, a.z, 0, 0, low, Air.SOLID);
				glow.vertex(a.x, a.y + high * beat, a.z, 0, 0, none, Air.SOLID);
				glow.vertex(b.x, b.y + high * beat, b.z, 0, 0, none, Air.SOLID);
				glow.vertex(b.x, b.y, b.z, 0, 0, low, Air.SOLID);
				line(glow, a, b, 0.022f, with(strong, PALE));
			}
			a = b;
		}
	}

	/** Runs round the car on the ground. */
	private static void ring(Air glow, Parked p, float y, float strong, float turn) {
		int n = 72;
		Vector3f a = null;
		for (int i = 0; i <= n; i++) {
			float k = (float) i / n, run = (k * 4 - turn * 2) % 1;
			if (run < 0) run += 1;
			float[] o = outline(p.car, k);
			Vector3f b = p.root.transformPosition(new Vector3f(o[0] * 1.28f / Spec.BIG, 0, -o[1] * 1.12f / Spec.BIG));
			b.y = p.root.m31() + y;
			if (a != null) {
				Vector3f way = new Vector3f(b).sub(a), wide = new Vector3f(way.z, 0, -way.x).normalize(0.05f), mid = new Vector3f(a).add(b).mul(0.5f);
				way.mul(0.5f);
				glow.sprite(mid.x, mid.y, mid.z, way.x, way.y, way.z, wide.x, 0, wide.z, with(strong * (0.18f + 0.82f * run * run * run), BLUE), Air.RIBBON + 0.7f);
			}
			a = b;
		}
	}

	private static void post(Air glow, float x, float y, float z, float high, float wide, int color) {
		float far = (float) Math.sqrt(x * x + z * z) + 1e-4f;
		glow.sprite(x, y + high / 2, z, 0, high / 2, 0, -z / far * wide, 0, x / far * wide, color, Air.RIBBON + 0.9f);
	}

	private static void line(Air glow, Vector3f a, Vector3f b, float wide, int color) {
		Vector3f mid = new Vector3f(a).add(b).mul(0.5f), way = new Vector3f(b).sub(a).mul(0.5f), side = new Vector3f(way).cross(mid);
		if (side.lengthSquared() < 1e-9f) return;
		side.normalize(wide);
		glow.sprite(mid.x, mid.y, mid.z, way.x, way.y, way.z, side.x, side.y, side.z, color, Air.RIBBON + 0.9f);
	}

	/** Everything that flies, of all cars. */
	static void bits(Air normal, Air glow, double cx, double cy, double cz) {
		long now = System.currentTimeMillis();
		BITS.removeIf(b -> now - b.born > b.life * 1000);
		var cam = Minecraft.getInstance().gameRenderer.getMainCamera();
		for (Bit b : BITS) {
			float s = (now - b.born) / 1000f, k = s / b.life, vy = b.vy - b.fall * s;
			float x = (float) (b.x + b.vx * s - cx), y = (float) (Math.max(b.floor + 0.02, b.y + b.vy * s - b.fall * s * s / 2) - cy), z = (float) (b.z + b.vz * s - cz);
			switch (b.look) {
				case SPARK -> {
					Vector3f to = new Vector3f(x, y, z), from = new Vector3f(b.vx, y + cy > b.floor + 0.03 ? vy : 0, b.vz).mul(-0.035f).add(to);
					line(glow, from, to, b.size, with(1.2f * (1 - k), b.color));
				}
				case DOT -> glow.billboard(x, y, z, b.size * (b.size > 0.2f ? 1 : 1.6f), 0, with(Math.min(1, s * 12) * (1 - k * k), b.color), Air.DOT + 0.8f);
				case SMOKE -> normal.billboard(x, y, z, b.size * (1 + 2.6f * k), 0, with(0.30f * (1 - k) * Math.min(1, s * 8), Cars.dim(0xFF000000 | b.color) & 0xFFFFFF), Air.DOT);
				case STAR -> {
					float r = b.size * (float) Math.sin(Math.PI * Math.min(1, k)), thin = r * 0.10f;
					int color = with(0.95f, b.color);
					var l = cam.leftVector();
					var u = cam.upVector();
					glow.sprite(x, y, z, l.x() * r, l.y() * r, l.z() * r, u.x() * thin, u.y() * thin, u.z() * thin, color, Air.DOT + 0.9f);
					glow.sprite(x, y, z, l.x() * thin, l.y() * thin, l.z() * thin, u.x() * r, u.y() * r, u.z() * r, color, Air.DOT + 0.9f);
					glow.billboard(x, y, z, r * 0.36f, 0, with(0.7f, b.color), Air.DOT + 0.9f);
				}
			}
		}
	}
}
