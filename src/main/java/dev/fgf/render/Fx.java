package dev.fgf.render;

import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Modules;
import dev.fgf.core.Setting;
import dev.fgf.ui.Season;
import dev.fgf.ui.Theme;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Light around your own player: trail, aura, jump rings, hit sparks, floating dust. Nothing here reads or shows what others cannot see. */
public final class Fx {
	private static final int MAX = 700;
	/** Shared pool: x y z, speed, age, life, size, gravity. */
	private static final float[][] P = new float[MAX][11];
	private static final int[] COLOR = new int[MAX];
	private static int next;
	private static float lastTime;
	private static double ox, oy, oz; // origin of the pool, keeps floats exact far away from spawn

	private Fx() {
	}

	public static void register() {
		Modules.add(new Trail());
		Modules.add(new Lines());
		Modules.add(new Path());
		Modules.add(new Aura());
		Modules.add(new Jumps());
		Modules.add(new Hits());
		Modules.add(new Dust());
		Modules.add(new Crystals());
		Modules.add(new Feet());
		Modules.add(new Steps());
		Modules.add(new Petals());
		Modules.add(new Finds());
		Air.add((n, g, partial) -> particles(g));
	}

	private abstract static class Effect extends Module implements Air.Effect {
		/** Belongs to the own body: hidden while the player sits in a car. */
		private static final java.util.Set<String> BODY = java.util.Set.of("trail", "aura", "jump_rings", "footprints", "path_trace");

		Effect(String id, String name, Cost cost, boolean on, String desc) {
			super(id, name, Category.COSMETICS, cost, Risk.SAFE, on, desc);
			group("Effects");
			Air.add(this);
		}

		@Override
		public final void draw(Air normal, Air glow, float partial) {
			var mc = Minecraft.getInstance();
			if (!on() || mc.player == null || mc.player.isSpectator() || BODY.contains(id) && dev.fgf.cars.Cars.active()) return;
			Vec3 cam = mc.gameRenderer.getMainCamera().position();
			paint(mc, normal, glow, partial, cam);
		}

		abstract void paint(Minecraft mc, Air normal, Air glow, float partial, Vec3 cam);
	}

	/** Colour i of n for a palette. */
	private static int palette(int kind, float t, int own) {
		return switch (kind) {
			case 0 -> own | 0xFF000000;
			case 1 -> t < 0.34f ? 0xFFE84A4A : t < 0.67f ? 0xFFFFE9C0 : 0xFF45C46C; // christmas
			case 2 -> Theme.mix(0xFF7FD8FF, 0xFFFFFFFF, t);
			case 3 -> Theme.mix(0xFFFF5A2A, 0xFFFFD25A, t);
			default -> 0xFF000000 | Mth.hsvToRgb((t + Scene.time() * 0.08f) % 1, 0.65f, 1);
		};
	}

	private static final String[] PALETTES = {"Own colour", "Christmas", "Ice", "Fire", "Rainbow"};

	private static int season() {
		return Season.date() ? 1 : 0;
	}

	// ---- particles ----

	static void spawn(double x, double y, double z, float vx, float vy, float vz, float life, float size, float gravity, int color) {
		if (Math.abs(x - ox) > 500 || Math.abs(z - oz) > 500 || Math.abs(y - oy) > 500) {
			ox = x;
			oy = y;
			oz = z;
			for (float[] p : P) p[7] = 0;
		}
		float[] p = P[next];
		COLOR[next] = color;
		next = (next + 1) % MAX;
		p[0] = (float) (x - ox);
		p[1] = (float) (y - oy);
		p[2] = (float) (z - oz);
		p[3] = vx;
		p[4] = vy;
		p[5] = vz;
		p[6] = 0;
		p[7] = life;
		p[8] = size;
		p[9] = gravity;
	}

	private static void particles(Air glow) {
		float t = Scene.time(), dt = Mth.clamp(t - lastTime, 0, 0.05f);
		lastTime = t;
		Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().position();
		float cx = (float) (ox - cam.x), cy = (float) (oy - cam.y), cz = (float) (oz - cam.z);
		for (int i = 0; i < MAX; i++) {
			float[] p = P[i];
			if (p[6] >= p[7]) continue;
			p[6] += dt;
			p[4] -= p[9] * dt;
			float drag = 1 - 1.4f * dt;
			p[3] *= drag;
			p[5] *= drag;
			p[0] += p[3] * dt;
			p[1] += p[4] * dt;
			p[2] += p[5] * dt;
			float k = 1 - p[6] / p[7];
			if (k > 0) glow.billboard(cx + p[0], cy + p[1], cz + p[2], p[8] * (0.4f + 0.6f * k), 0, Theme.alpha(COLOR[i], Math.min(1, k * 1.8f)), Air.DOT + 0.9f);
		}
	}

	private static float rnd() {
		return (float) Math.random() * 2 - 1;
	}

	static void burst(Vec3 at, int n, float speed, int palette, int own) {
		for (int i = 0; i < n; i++) spawn(at.x, at.y, at.z, rnd() * speed, (0.3f + (float) Math.random()) * speed, rnd() * speed, 0.45f + 0.5f * (float) Math.random(), 0.05f + 0.05f * (float) Math.random(), 7, palette(palette, i / (float) n, own));
	}

	// ---- trail ----

	private static final class Trail extends Effect {
		private final Setting.Choice look = choice("palette", "Colours", season(), PALETTES);
		private final Setting.Color own = color("color", "Own colour", 0xFF00C8FF);
		private final Setting.Num bands = num("bands", "Ribbons", 3, 1, 5, 1, ""), length = num("length", "Length", 24, 6, 60, 2, " steps"), width = num("width", "Width", 0.10, 0.03, 0.4, 0.01, "");
		private final Setting.Choice shape = choice("shape", "Shape", 0, "Ribbons", "Veil of light");
		private final Setting.Num tall = num("tall", "Height of the veil", 1.2, 0.3, 2.5, 0.1, " blocks");
		private final Setting.Bool first = bool("first", "Also in first person", false);
		private final double[][] at = new double[64][3];
		private int head;

		Trail() {
			super("trail", "Trail", Cost.LOW, false, "Glowing ribbons that follow you while you move.");
		}

		@Override
		public void tick() {
			var p = Minecraft.getInstance().player;
			if (p == null) return;
			head = (head + 1) % at.length;
			at[head][0] = p.getX();
			at[head][1] = p.getY();
			at[head][2] = p.getZ();
		}

		/** Two sheets of light from the ground up, bright below and gone at the top. */
		private void veil(Air g, net.minecraft.world.entity.player.Player p, float partial, Vec3 cam, int n) {
			for (int side = -1; side <= 1; side += 2) {
				double lx = Mth.lerp(partial, p.xo, p.getX()), ly = Mth.lerp(partial, p.yo, p.getY()), lz = Mth.lerp(partial, p.zo, p.getZ());
				float ox = 0, oz = 0;
				for (int i = 1; i < n; i++) {
					double[] q = at[Math.floorMod(head - i, at.length)];
					double dx = q[0] - lx, dy = q[1] - ly, dz = q[2] - lz, len = Math.sqrt(dx * dx + dz * dz);
					if (dx * dx + dy * dy + dz * dz > 36 || q[0] == 0 && q[2] == 0) break;
					float nx = len < 1e-3 ? ox : (float) (-dz / len) * 0.28f * side, nz = len < 1e-3 ? oz : (float) (dx / len) * 0.28f * side;
					if (i == 1) {
						ox = nx;
						oz = nz;
					}
					float a0 = 1 - (i - 1f) / n, a1 = 1 - (float) i / n, h0 = tall.f() * (0.35f + 0.65f * a0) * (0.85f + 0.15f * Mth.sin(i * 1.3f)), h1 = tall.f() * (0.35f + 0.65f * a1) * (0.85f + 0.15f * Mth.sin(i * 1.3f + 1.3f));
					int c = palette(look.v, (float) i / n, own.v), low0 = Theme.alpha(c, a0 * 0.5f), low1 = Theme.alpha(c, a1 * 0.5f), top = Theme.alpha(c, 0);
					float x0 = (float) (lx - cam.x) + ox, y0 = (float) (ly - cam.y) + 0.03f, z0 = (float) (lz - cam.z) + oz, x1 = (float) (q[0] - cam.x) + nx, y1 = (float) (q[1] - cam.y) + 0.03f, z1 = (float) (q[2] - cam.z) + nz;
					g.vertex(x0, y0, z0, 0, 0, low0, Air.SOLID);
					g.vertex(x0, y0 + h0, z0, 0, 0, top, Air.SOLID);
					g.vertex(x1, y1 + h1, z1, 0, 0, top, Air.SOLID);
					g.vertex(x1, y1, z1, 0, 0, low1, Air.SOLID);
					lx = q[0];
					ly = q[1];
					lz = q[2];
					ox = nx;
					oz = nz;
				}
			}
		}

		@Override
		void paint(Minecraft mc, Air normal, Air glow, float partial, Vec3 cam) {
			if (!first.v && mc.options.getCameraType().isFirstPerson()) return;
			var p = mc.player;
			int n = length.i(), count = bands.i();
			if (shape.v == 1) {
				veil(glow, p, partial, cam, n);
				return;
			}
			for (int b = 0; b < count; b++) {
				float h = 0.25f + 1.25f * (count == 1 ? 0.5f : b / (count - 1f)), w = width.f();
				int c = palette(look.v, count == 1 ? 0 : b / (float) count, own.v);
				double lx = Mth.lerp(partial, p.xo, p.getX()), ly = Mth.lerp(partial, p.yo, p.getY()), lz = Mth.lerp(partial, p.zo, p.getZ());
				for (int i = 1; i < n; i++) {
					double[] q = at[Math.floorMod(head - i, at.length)];
					double dx = q[0] - lx, dy = q[1] - ly, dz = q[2] - lz;
					if (dx * dx + dy * dy + dz * dz > 36 || q[0] == 0 && q[2] == 0) break;
					float a0 = 1 - (i - 1f) / n, a1 = 1 - (float) i / n;
					band(glow, (float) (lx - cam.x), (float) (ly - cam.y) + h, (float) (lz - cam.z), (float) (q[0] - cam.x), (float) (q[1] - cam.y) + h, (float) (q[2] - cam.z), w * a0, w * a1, Theme.alpha(c, a0 * a0 * 0.8f), Theme.alpha(c, a1 * a1 * 0.8f));
					lx = q[0];
					ly = q[1];
					lz = q[2];
				}
			}
		}
	}

	/** Lights that run along the edges of the blocks: some blocks straight, a corner, some blocks straight, with a fading tail. */
	private static final class Lines extends Effect {
		private static final int CORNERS = 7;
		private final Setting.Num amount = num("amount", "Amount", 120, 4, 240, 4, ""), reach = num("reach", "Distance", 44, 24, 120, 4, " blocks"), speed = num("speed", "Speed", 1, 0, 4, 0.1, "x"), size = num("size", "Size", 100, 30, 300, 10, "%");
		private final Setting.Num tail = num("tail", "Length of the tail", 9, 2, 24, 1, " blocks");
		private final Setting.Choice look = choice("palette", "Colours", 0, PALETTES);
		private final Setting.Color own = color("color", "Own colour", 0xFF7FDCFF);
		private final Setting.Bool cubes = bool("cubes", "Glowing cubes", true);
		private final Run[] runs = new Run[240];
		private final java.util.Random random = new java.util.Random();
		private final net.minecraft.core.BlockPos.MutableBlockPos at = new net.minecraft.core.BlockPos.MutableBlockPos();
		private Object level;

		/** One light. The corners it came through, newest first, all on corners of blocks. */
		private static final class Run {
			final double[] x = new double[CORNERS], y = new double[CORNERS], z = new double[CORNERS];
			int known, dx, dy, dz, left; // direction and blocks until the next corner
			float gone, was, pace, shown, before; // way since the last corner now and one tick ago, blocks per tick, fade
			boolean ends, low;
		}

		Lines() {
			super("flying_lines", "Flying lines", Cost.LOW, false, "Lights that run along the edges of the blocks around you, straight on and round corners, with glowing nodes and a fading tail.");
			for (int i = 0; i < runs.length; i++) runs[i] = new Run();
		}

		private boolean free(double x, double y, double z) {
			return !Minecraft.getInstance().level.getBlockState(at.set(Mth.floor(x), Mth.floor(y), Mth.floor(z))).canOcclude();
		}

		private static double ground(double x, double z) {
			return Minecraft.getInstance().level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
		}

		private void start(Run r, Vec3 me, int i) {
			double a = random.nextDouble() * Math.PI * 2, far = 4 + (reach.v - 4) * Math.sqrt(random.nextDouble());
			double x = Math.floor(me.x + Math.cos(a) * far), z = Math.floor(me.z + Math.sin(a) * far), low = ground(x, z);
			if (low > me.y + 12) low = Math.floor(me.y); // under a roof or in a cave
			r.low = i % 3 == 0; // every third one stays on the ground
			r.known = 1;
			r.x[0] = x;
			r.y[0] = low + (r.low ? 0 : 1 + random.nextInt(4) * random.nextInt(5));
			r.z[0] = z;
			r.pace = 0.10f + 0.22f * random.nextFloat();
			r.shown = r.before = r.gone = r.was = 0;
			r.dx = r.dy = r.dz = 0;
			r.ends = false;
			turn(r);
		}

		/** Next stretch: across the last one, never back, and only where there is air. */
		private void turn(Run r) {
			for (int k = 0; k < 6; k++) {
				int axis = random.nextInt(r.low ? 2 : 3), sign = random.nextBoolean() ? 1 : -1;
				int dx = axis == 0 ? sign : 0, dz = axis == 1 ? sign : 0, dy = axis == 2 ? sign : 0;
				if (r.dx * dx + r.dy * dy + r.dz * dz != 0) continue;
				int len = dy != 0 ? 1 + random.nextInt(4) : 2 + random.nextInt(6);
				double x = r.x[0], y = r.y[0], z = r.z[0];
				int ok = 0;
				while (ok < len && free(x + dx * (ok + 1), y + dy * (ok + 1) + 0.1, z + dz * (ok + 1))) {
					if (r.low && ok > 0 && free(x + dx * (ok + 1), y - 0.5, z + dz * (ok + 1))) break; // the edge of a step
					ok++;
				}
				if (ok == 0 || dy > 0 && y + ok > ground(x, z) + 14) continue;
				r.dx = dx;
				r.dy = dy;
				r.dz = dz;
				r.left = ok;
				return;
			}
			r.ends = true;
			r.left = 1;
		}

		@Override
		public void tick() {
			var mc = Minecraft.getInstance();
			if (!on() || mc.level == null || mc.player == null) return;
			Vec3 me = mc.player.position();
			boolean fresh = level != mc.level;
			level = mc.level;
			int n = amount.i() * dev.fgf.perf.Adaptive.percent() / 100;
			for (int i = 0; i < n; i++) {
				Run r = runs[i];
				double ax = r.x[0] - me.x, az = r.z[0] - me.z, away = Math.max(Math.abs(ax), Math.abs(az));
				if (fresh || r.known == 0 || away > reach.v * 1.6 || r.ends && r.shown <= 0) {
					start(r, me, i);
					continue;
				}
				r.before = r.shown;
				r.shown = Mth.clamp(r.shown + (r.ends || away > reach.v ? -0.05f : 0.05f), 0, 1);
				r.was = r.gone;
				if (r.ends) continue;
				r.gone += r.pace * speed.f();
				if (r.gone < r.left) continue;
				for (int k = CORNERS - 1; k > 0; k--) {
					r.x[k] = r.x[k - 1];
					r.y[k] = r.y[k - 1];
					r.z[k] = r.z[k - 1];
				}
				r.x[0] += r.dx * r.left;
				r.y[0] += r.dy * r.left;
				r.z[0] += r.dz * r.left;
				r.known = Math.min(CORNERS, r.known + 1);
				r.gone = r.was = 0;
				turn(r);
			}
		}

		@Override
		void paint(Minecraft mc, Air normal, Air glow, float partial, Vec3 cam) {
			float s = size.f() / 100, t = Scene.time(), whole = tail.f();
			int n = Math.max(1, amount.i() * dev.fgf.perf.Adaptive.percent() / 100);
			for (int i = 0; i < n; i++) {
				Run r = runs[i];
				float show = Mth.lerp(partial, r.before, r.shown), go = Mth.lerp(partial, r.was, r.gone);
				if (r.known == 0 || show <= 0.01f) continue;
				float x = (float) (r.x[0] - cam.x) + r.dx * go, y = (float) (r.y[0] - cam.y) + r.dy * go + 0.04f, z = (float) (r.z[0] - cam.z) + r.dz * go, far = Mth.sqrt(x * x + y * y + z * z);
				show *= Mth.clamp((far - 1.2f) / 2.5f, 0, 1); // not in the face
				int color = palette(look.v, i * 0.7548777f % 1, own.v), white = Theme.mix(color, 0xFFFFFFFF, 0.55f);
				float thick = (i % 7 == 0 ? 0.055f : 0.022f) * s, way = 0;
				if (cubes.v && i % 4 == 3) cube(glow, x, y, z, 0.13f * s, t * 0.6f + i, Theme.alpha(color, show * 0.8f));
				else glow.billboard(x, y, z, (0.16f + far * 0.006f) * s, 0, Theme.alpha(white, show), Air.DOT + 0.9f);
				for (int k = 0; k < r.known && way < whole; k++) {
					float qx = (float) (r.x[k] - cam.x), qy = (float) (r.y[k] - cam.y) + 0.04f, qz = (float) (r.z[k] - cam.z), len = Math.abs(qx - x) + Math.abs(qy - y) + Math.abs(qz - z);
					if (len < 1e-3f) continue;
					float part = Math.min(1, (whole - way) / len), a0 = 1 - way / whole, a1 = Math.max(0, 1 - (way + len) / whole);
					qx = x + (qx - x) * part;
					qy = y + (qy - y) * part;
					qz = z + (qz - z) * part;
					float w0 = Math.max(thick, Mth.sqrt(x * x + y * y + z * z) * 0.0011f), w1 = Math.max(thick, Mth.sqrt(qx * qx + qy * qy + qz * qz) * 0.0011f); // never thinner than about a pixel
					line(glow, x, y, z, qx, qy, qz, w0, w1, Theme.alpha(white, a0 * show), Theme.alpha(color, a1 * show));
					if (part == 1) glow.billboard(qx, qy, qz, (0.07f + far * 0.0028f) * s, 0, Theme.alpha(white, a1 * show), Air.DOT + 0.9f);
					way += len;
					x = qx;
					y = qy;
					z = qz;
				}
			}
		}

		/** A thin strip that turns its flat side to the eye. The eye is at 0, 0, 0. */
		private static void line(Air g, float x0, float y0, float z0, float x1, float y1, float z1, float w0, float w1, int c0, int c1) {
			float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0, sx = dy * z0 - dz * y0, sy = dz * x0 - dx * z0, sz = dx * y0 - dy * x0, l = Mth.sqrt(sx * sx + sy * sy + sz * sz);
			if (l < 1e-4f) return;
			sx /= l;
			sy /= l;
			sz /= l;
			g.vertex(x0 + sx * w0, y0 + sy * w0, z0 + sz * w0, 0, 1, c0, Air.RIBBON);
			g.vertex(x0 - sx * w0, y0 - sy * w0, z0 - sz * w0, 0, -1, c0, Air.RIBBON);
			g.vertex(x1 - sx * w1, y1 - sy * w1, z1 - sz * w1, 0, -1, c1, Air.RIBBON);
			g.vertex(x1 + sx * w1, y1 + sy * w1, z1 + sz * w1, 0, 1, c1, Air.RIBBON);
		}

		private static final org.joml.Matrix4f M = new org.joml.Matrix4f();
		private static final org.joml.Vector3f V = new org.joml.Vector3f();

		private static void cube(Air g, float x, float y, float z, float r, float turn, int color) {
			M.translation(x, y, z).rotateY(turn).rotateX(turn * 0.7f).scale(r);
			for (int f = 0; f < 6; f++) for (int k = 0; k < 4; k++) {
				float u = k == 0 || k == 3 ? -1 : 1, w = k < 2 ? -1 : 1, o = f % 2 == 0 ? 1 : -1;
				M.transformPosition(f < 2 ? o : u, f < 2 ? u : f < 4 ? o : w, f < 4 ? w : o, V);
				g.vertex(V.x, V.y, V.z, 0, 0, color, Air.SOLID);
			}
		}
	}

	private static void band(Air g, float x0, float y0, float z0, float x1, float y1, float z1, float w0, float w1, int c0, int c1) {
		g.vertex(x0, y0 + w0, z0, 0, 1, c0, Air.RIBBON);
		g.vertex(x0, y0 - w0, z0, 0, -1, c0, Air.RIBBON);
		g.vertex(x1, y1 - w1, z1, 0, -1, c1, Air.RIBBON);
		g.vertex(x1, y1 + w1, z1, 0, 1, c1, Air.RIBBON);
	}

	/** The way you walked, on the ground. */
	private static final class Path extends Effect {
		private final Setting.Num seconds = num("seconds", "Keep for", 30, 5, 120, 5, "s"), width = num("width", "Width", 0.12, 0.04, 0.5, 0.02, "");
		private final Setting.Color color = color("color", "Colour", 0xFF7FD8FF);
		private final double[][] at = new double[1200][4];
		private int head, count;
		private Object level;

		Path() {
			super("path_trace", "Path trace", Cost.LOW, false, "Draws the way you walked on the ground. Only your own way.");
		}

		@Override
		public void tick() {
			var mc = Minecraft.getInstance();
			if (mc.player == null) return;
			if (level != mc.level) count = 0;
			level = mc.level;
			double[] l = at[head];
			var p = mc.player;
			if (count > 0 && p.distanceToSqr(l[0], l[1], l[2]) < 0.06) return;
			head = (head + 1) % at.length;
			at[head][0] = p.getX();
			at[head][1] = p.getY();
			at[head][2] = p.getZ();
			at[head][3] = Scene.time();
			count = Math.min(count + 1, at.length);
		}

		@Override
		void paint(Minecraft mc, Air normal, Air glow, float partial, Vec3 cam) {
			float now = Scene.time();
			for (int i = 0; i < count - 1; i++) {
				double[] a = at[Math.floorMod(head - i, at.length)], b = at[Math.floorMod(head - i - 1, at.length)];
				float old = Math.abs(now - (float) a[3]) / seconds.f();
				if (old > 1) break;
				float dx = (float) (b[0] - a[0]), dz = (float) (b[2] - a[2]), l = Mth.sqrt(dx * dx + dz * dz);
				if (l < 0.01f || l > 4) continue;
				float nx = -dz / l * width.f(), nz = dx / l * width.f(), x0 = (float) (a[0] - cam.x), y0 = (float) (a[1] - cam.y) + 0.03f, z0 = (float) (a[2] - cam.z), x1 = (float) (b[0] - cam.x),
						y1 = (float) (b[1] - cam.y) + 0.03f, z1 = (float) (b[2] - cam.z);
				int c = Theme.alpha(color.v, 0.8f * (1 - old));
				glow.vertex(x0 + nx, y0, z0 + nz, 0, 1, c, Air.RIBBON);
				glow.vertex(x0 - nx, y0, z0 - nz, 0, -1, c, Air.RIBBON);
				glow.vertex(x1 - nx, y1, z1 - nz, 0, -1, c, Air.RIBBON);
				glow.vertex(x1 + nx, y1, z1 + nz, 0, 1, c, Air.RIBBON);
			}
		}
	}

	private static final class Aura extends Effect {
		private final Setting.Choice kind = choice("kind", "Style", 0, "Orbit", "Flames", "Snow globe", "Rings");
		private final Setting.Choice look = choice("palette", "Colours", 2, PALETTES);
		private final Setting.Color own = color("color", "Own colour", 0xFF00C8FF);
		private final Setting.Num size = num("size", "Size", 1, 0.5, 2, 0.1, "x");
		private final Setting.Bool first = bool("first", "Also in first person", false);

		Aura() {
			super("aura", "Aura", Cost.LOW, false, "Light that circles around you.");
		}

		@Override
		void paint(Minecraft mc, Air normal, Air glow, float partial, Vec3 cam) {
			if (!first.v && mc.options.getCameraType().isFirstPerson()) return;
			var p = mc.player;
			float x = (float) (Mth.lerp(partial, p.xo, p.getX()) - cam.x), y = (float) (Mth.lerp(partial, p.yo, p.getY()) - cam.y), z = (float) (Mth.lerp(partial, p.zo, p.getZ()) - cam.z), t = Scene.time(),
					s = size.f();
			if (kind.v == 0) for (int i = 0; i < 48; i++) {
				int arm = i % 3;
				float k = i / 48f, a = arm * Mth.TWO_PI / 3 + t * 1.7f - k * 2.6f, r = 0.75f * s;
				glow.billboard(x + Mth.cos(a) * r, y + 1 + 0.75f * Mth.sin(t * 1.1f + arm * 2.1f - k * 1.6f), z + Mth.sin(a) * r, 0.10f - 0.08f * k, 0, Theme.alpha(palette(look.v, arm / 3f, own.v), 1 - k), Air.DOT + 0.9f);
			}
			else if (kind.v < 3) for (int i = 0; i < 60; i++) {
				float h = i * 0.618034f % 1, life = (t * (kind.v == 1 ? 0.9f : 0.22f) + h * 7) % 1, a = i * 2.39996f + (kind.v == 1 ? 0 : t * 0.4f), r = s * (kind.v == 1 ? 0.42f * (1 - 0.5f * life) : 1.1f * Mth.sqrt(h) + 0.1f);
				float up = kind.v == 1 ? 2.1f * life : 2.4f * (1 - life);
				glow.billboard(x + Mth.cos(a) * r, y + up * s, z + Mth.sin(a) * r, kind.v == 1 ? 0.13f * (1 - life) : 0.035f, 0,
						Theme.alpha(kind.v == 1 ? palette(look.v, life, own.v) : 0xFFEAF6FF, kind.v == 1 ? 0.7f * (1 - life) : Math.min(1, 4 * Math.min(life, 1 - life))), Air.DOT + 0.9f);
			}
			else for (int i = 0; i < 4; i++) {
				float k = (t * 0.4f + i / 4f) % 1;
				glow.ground(x, y + 0.05f + 2 * k * s, z, 0.85f * s * (1 - 0.35f * k), Theme.alpha(palette(look.v, i / 4f, own.v), 0.9f * Mth.sin(k * Mth.PI)), Air.RING + 0.10f);
			}
		}
	}

	private static final class Jumps extends Effect implements dev.fgf.ui.OverlayScreen.Custom {
		private final Setting.Choice look = choice("palette", "Colours", season(), PALETTES);
		private final Setting.Color own = color("color", "Own colour", 0xFF00C8FF);
		private final Setting.Num size = num("size", "Size", 1.6, 0.5, 5, 0.1, " blocks");
		private final Setting.Choice shape = choice("shape", "Style", 0, "Ring", "Atom", "Waves", "Star", "Snowflake", "Light column");
		private final Setting.Num time = num("time", "Length", 0.8, 0.3, 2.5, 0.1, " s"), light = num("light", "Brightness", 90, 10, 100, 5, "%");
		private final Setting.Bool jump = bool("jump", "On jumping", true), land = bool("land", "On landing", true), dust = bool("dust", "Sparks", true);
		private final double[][] rings = new double[12][4];
		private int head;
		private boolean ground = true;

		Jumps() {
			super("jump_rings", "Jump rings", Cost.LOW, true, "A ring of light where you jump and land.");
			for (double[] r : rings) r[3] = -100;
		}

		@Override
		public void tick() {
			var p = Minecraft.getInstance().player;
			if (p == null) return;
			boolean g = p.onGround();
			if (g != ground && !p.getAbilities().flying && (g ? land.v : jump.v && p.getDeltaMovement().y > 0.2)) {
				double[] r = rings[head = (head + 1) % rings.length];
				r[0] = p.getX();
				r[1] = p.getY() + 0.05;
				r[2] = p.getZ();
				r[3] = Scene.time();
				if (dust.v) for (int i = 0; i < 14; i++) {
					float a = i * Mth.TWO_PI / 14;
					spawn(r[0], r[1], r[2], Mth.cos(a) * 2.6f, 0.9f, Mth.sin(a) * 2.6f, 0.5f, 0.05f, 4, palette(look.v, i / 14f, own.v));
				}
			}
			ground = g;
		}

		/** The chosen style as a small moving picture. */
		@Override
		public float inspect(dev.fgf.ui.Ui u, float x, float y, float w) {
			float age = Scene.time() / time.f() % 1.35f, h = 84, cx = x + w / 2, cy = y + 4 + h * (shape.v == 5 ? 0.72f : 0.55f);
			u.rect(x, y + 4, w, h, 6, 0x50000000);
			if (age > 1) return h + 12;
			float e = 1 - (1 - age) * (1 - age) * (1 - age), r = Math.min(w * 0.42f, 26 * size.f()) * e, a = (1 - age) * light.f() / 100;
			for (int k = 0; k < 6; k++) {
				int c = Theme.alpha(palette(look.v, k / 6f, own.v), a);
				float turn = k * Mth.PI / 3 + age * 0.6f;
				switch (shape.v) {
					case 0 -> {
						if (k < 2) oval(u, cx, cy, r * (1 - 0.35f * k), 1, 0, c);
					}
					case 1 -> {
						if (k < 3) oval(u, cx, cy, r, 0.38f, k * Mth.PI / 3 + age * 1.4f, c);
					}
					case 2 -> {
						float t = age * 1.6f - k * 0.2f;
						if (k < 4 && t > 0 && t < 1) oval(u, cx, cy, Math.min(w * 0.42f, 26 * size.f()) * t, 1, 0, Theme.alpha(c, (1 - t) * light.f() / 100));
					}
					case 3 -> {
						if (k < 5) for (int side = 0; side < 2; side++) {
							float p = k * Mth.TWO_PI / 5 + age * 0.9f, q = p + (side == 0 ? 1 : -1) * Mth.PI / 5;
							u.line(cx + Mth.cos(p) * r, cy + Mth.sin(p) * r * 0.45f, cx + Mth.cos(q) * r * 0.42f, cy + Mth.sin(q) * r * 0.42f * 0.45f, 1.4f, c);
						}
					}
					case 4 -> u.line(cx, cy, cx + Mth.cos(turn) * r, cy + Mth.sin(turn) * r * 0.45f, 1.4f, c);
					default -> {
						if (k == 0) oval(u, cx, cy, r * 0.6f, 1, 0, c);
						float px = cx + Mth.cos(turn) * r * 0.6f, py = cy + Mth.sin(turn) * r * 0.27f;
						u.line(px, py, px, py - 40 * Mth.sin(age * Mth.PI), 1.2f, c);
					}
				}
			}
			return h + 12;
		}

		/** Circle on the ground seen from the side. flat = width of the orbit, turn = its direction. */
		private static void oval(dev.fgf.ui.Ui u, float cx, float cy, float r, float flat, float turn, int c) {
			float ox = 0, oy = 0;
			for (int i = 0; i <= 36; i++) {
				float a = i * Mth.TWO_PI / 36, px = Mth.cos(a) * r, pz = Mth.sin(a) * r * flat, qx = px * Mth.cos(turn) - pz * Mth.sin(turn), qy = (px * Mth.sin(turn) + pz * Mth.cos(turn)) * 0.45f;
				if (i > 0) u.line(cx + ox, cy + oy, cx + qx, cy + qy, 1.4f, c);
				ox = qx;
				oy = qy;
			}
		}

		@Override
		void paint(Minecraft mc, Air normal, Air glow, float partial, Vec3 cam) {
			for (int i = 0; i < rings.length; i++) {
				float age = (Scene.time() - (float) rings[i][3]) / time.f();
				if (age < 0 || age > 1) continue;
				float e = 1 - (1 - age) * (1 - age) * (1 - age);
				float x = (float) (rings[i][0] - cam.x), y = (float) (rings[i][1] - cam.y), z = (float) (rings[i][2] - cam.z), r = size.f() * e, a = (1 - age) * light.f() / 100, thin = 0.14f * (1 - age) + 0.02f;
				switch (shape.v) {
					case 0 -> {
						for (int k = 0; k < 2; k++) glow.ground(x, y, z, r * (1 - 0.35f * k), Theme.alpha(palette(look.v, k * 0.5f, own.v), a), Air.RING + thin);
					}
					case 1 -> {
						for (int o = 0; o < 3; o++) {
							float turn = o * Mth.PI / 3 + age * 1.4f, run = age * 7 + o * 2.1f;
							line(glow, x, y, z, r, turn, 0.38f, Theme.alpha(palette(look.v, o / 3f, own.v), a));
							float ex = Mth.cos(run) * r, ez = Mth.sin(run) * r * 0.38f;
							glow.billboard(x + ex * Mth.cos(turn) - ez * Mth.sin(turn), y + 0.03f, z + ex * Mth.sin(turn) + ez * Mth.cos(turn), 0.11f * size.f(), 0, Theme.alpha(0xFFFFFFFF, a), Air.DOT + 0.9f);
						}
						glow.ground(x, y, z, r * 0.22f, Theme.alpha(palette(look.v, 0.5f, own.v), a), Air.DOT + 0.9f);
					}
					case 2 -> {
						for (int k = 0; k < 4; k++) {
							float t = age * 1.6f - k * 0.2f;
							if (t > 0 && t < 1) glow.ground(x, y, z, size.f() * t, Theme.alpha(palette(look.v, k / 4f, own.v), (1 - t) * light.f() / 100), Air.RING + 0.05f);
						}
					}
					case 3 -> spikes(glow, x, y, z, r, 5, 0.42f, age * 0.9f, Theme.alpha(palette(look.v, age, own.v), a));
					case 4 -> {
						for (int k = 0; k < 6; k++) {
							float turn = k * Mth.PI / 3 + age * 0.5f, c = Mth.cos(turn), s = Mth.sin(turn);
							int col = Theme.alpha(palette(look.v, k / 6f, own.v), a);
							stroke(glow, x, y, z, x + c * r, z + s * r, col);
							for (int side = -1; side <= 1; side += 2) for (float at = 0.45f; at < 0.9f; at += 0.27f) {
								float ta = turn + side * 0.9f, l = r * 0.26f;
								stroke(glow, x + c * r * at, y, z + s * r * at, x + c * r * at + Mth.cos(ta) * l, z + s * r * at + Mth.sin(ta) * l, col);
							}
						}
					}
					default -> {
						int col = palette(look.v, age, own.v);
						glow.ground(x, y, z, r * 0.6f, Theme.alpha(col, a), Air.RING + thin);
						for (int k = 0; k < 10; k++) {
							float turn = k * Mth.TWO_PI / 10 + age, px = x + Mth.cos(turn) * r * 0.6f, pz = z + Mth.sin(turn) * r * 0.6f;
							band(glow, px, y, pz, px, y + size.f() * 1.3f * Mth.sin(age * Mth.PI), pz, 0.04f, 0.0f, Theme.alpha(col, a), Theme.alpha(col, 0));
						}
					}
				}
			}
		}
	}

	/** Flat stroke on the ground. */
	private static void stroke(Air g, float x0, float y, float z0, float x1, float z1, int c) {
		float dx = x1 - x0, dz = z1 - z0, l = Math.max(1e-4f, Mth.sqrt(dx * dx + dz * dz)), n = 0.028f;
		g.vertex(x0 - dz / l * n, y, z0 + dx / l * n, 0, 1, c, Air.RIBBON);
		g.vertex(x0 + dz / l * n, y, z0 - dx / l * n, 0, -1, c, Air.RIBBON);
		g.vertex(x1 + dz / l * n, y, z1 - dx / l * n, 0, -1, c, Air.RIBBON);
		g.vertex(x1 - dz / l * n, y, z1 + dx / l * n, 0, 1, c, Air.RIBBON);
	}

	private static void line(Air g, float x, float y, float z, float r, float turn, float flat, int c) {
		float c1 = Mth.cos(turn), s1 = Mth.sin(turn), px = 0, pz = 0;
		for (int i = 0; i <= 40; i++) {
			float t = i * Mth.TWO_PI / 40, ex = Mth.cos(t) * r, ez = Mth.sin(t) * r * flat, qx = x + ex * c1 - ez * s1, qz = z + ex * s1 + ez * c1;
			if (i > 0) stroke(g, px, y, pz, qx, qz, c);
			px = qx;
			pz = qz;
		}
	}

	private static void spikes(Air g, float x, float y, float z, float r, int n, float in, float turn, int c) {
		float px = 0, pz = 0;
		for (int i = 0; i <= n * 2; i++) {
			float a = turn + i * Mth.PI / n, l = i % 2 == 0 ? r : r * in, qx = x + Mth.cos(a) * l, qz = z + Mth.sin(a) * l;
			if (i > 0) stroke(g, px, y, pz, qx, qz, c);
			px = qx;
			pz = qz;
		}
	}

	private static final class Hits extends Module implements dev.fgf.ui.OverlayScreen.Custom {
		private final Setting.Choice shape = choice("shape", "Style", 0, "Sparks", "Atoms", "Snow", "Hearts of light", "Shards", "Spiral");
		private final Setting.Choice look = choice("palette", "Colours", season(), PALETTES);
		private final Setting.Color own = color("color", "Own colour", 0xFF00C8FF);
		private final Setting.Num amount = num("amount", "Sparks", 14, 4, 40, 2, "");
		private final Setting.Bool finish = bool("finish", "Firework when it falls", true);
		private LivingEntity target;
		private int since;

		Hits() {
			super("hit_fx", "Hit effects", Category.COSMETICS, Cost.LOW, Risk.SAFE, false, "Sparks where your own hit lands. Drawn only, damage and timing are vanilla.");
			group("Effects");
			AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
				if (on() && level.isClientSide() && player == Minecraft.getInstance().player && entity instanceof LivingEntity l) {
					strike(l.position().add(0, l.getBbHeight() * 0.6, 0), l.getBbWidth());
					target = l;
					since = 0;
				}
				return InteractionResult.PASS;
			});
		}

		/** The chosen style as a small moving picture. */
		@Override
		public float inspect(dev.fgf.ui.Ui u, float x, float y, float w) {
			float t = Scene.time() % 1.1f, h = 84, cx = x + w / 2, cy = y + 4 + h / 2;
			u.rect(x, y + 4, w, h, 6, 0x50000000);
			int n = shape.v == 0 || shape.v == 4 ? amount.i() : amount.i() * 2;
			float out = 34 * (1 - (float) Math.exp(-3 * t)), a = Math.max(0, 1 - t / 0.9f);
			for (int i = 0; i < n; i++) {
				float k = i / (float) n, turn = k * Mth.TWO_PI, r = 0.55f + 0.45f * Mth.sin(i * 12.9f), px, py;
				switch (shape.v) {
					case 1 -> {
						float o = turn * 3, tilt = i % 3 * Mth.PI / 3, ex = Mth.cos(o) * out, ey = Mth.sin(o) * out * 0.35f;
						px = ex * Mth.cos(tilt) - ey * Mth.sin(tilt);
						py = ex * Mth.sin(tilt) + ey * Mth.cos(tilt);
					}
					case 2 -> {
						px = Mth.sin(i * 7.3f) * 30;
						py = -16 * r + t * 34;
					}
					case 3 -> {
						float s = Mth.sin(turn);
						px = s * s * s * out;
						py = -(13 * Mth.cos(turn) - 5 * Mth.cos(2 * turn) - 2 * Mth.cos(3 * turn) - Mth.cos(4 * turn)) / 16 * out;
					}
					case 4 -> {
						px = Mth.cos(turn) * out * 1.3f * r;
						py = Mth.sin(turn) * out * r - 20 * t + 46 * t * t;
					}
					case 5 -> {
						float o = turn * 2.5f + t * 3;
						px = Mth.cos(o) * 24;
						py = 28 - 56 * k - t * 10;
					}
					default -> {
						px = Mth.cos(turn) * out * r;
						py = Mth.sin(turn) * out * r + 14 * t * t;
					}
				}
				u.circle(cx + px, Math.min(y + h, cy + py), shape.v == 4 ? 2.4f : 1.5f, Theme.alpha(shape.v == 2 ? 0xFFFFFFFF : palette(look.v, k, own.v), a));
			}
			return h + 12;
		}

		private void strike(Vec3 at, float wide) {
			int n = amount.i();
			switch (shape.v) {
				case 0 -> burst(at, n, 2.6f, look.v, own.v);
				case 1 -> { // three tilted orbits fly apart
					for (int i = 0; i < n * 2; i++) {
						float a = i * Mth.TWO_PI * 3 / (n * 2), tilt = (i % 3) * Mth.PI / 3, r = 2.4f;
						spawn(at.x, at.y, at.z, Mth.cos(a) * r, Mth.sin(a) * r * Mth.cos(tilt), Mth.sin(a) * r * Mth.sin(tilt), 0.5f, 0.055f, 0, palette(look.v, (i % 3) / 3f, own.v));
					}
				}
				case 2 -> {
					for (int i = 0; i < n * 2; i++) spawn(at.x + rnd() * wide, at.y + rnd() * 0.4, at.z + rnd() * wide, rnd() * 1.2f, 0.6f + rnd() * 0.5f, rnd() * 1.2f, 1.1f, 0.05f + 0.03f * rnd(), 1.4f, i % 3 == 0 ? 0xFFBFE4FF : 0xFFFFFFFF);
				}
				case 3 -> {
					var p = Minecraft.getInstance().player;
					float yaw = p == null ? 0 : p.getYRot() * Mth.DEG_TO_RAD, cx = Mth.cos(yaw), cz = Mth.sin(yaw);
					for (int i = 0; i < n * 2; i++) {
						float t = i * Mth.TWO_PI / (n * 2), s = Mth.sin(t), hx = s * s * s, hy = (13 * Mth.cos(t) - 5 * Mth.cos(2 * t) - 2 * Mth.cos(3 * t) - Mth.cos(4 * t)) / 16;
						spawn(at.x, at.y, at.z, hx * cx * 1.8f, hy * 1.8f, hx * cz * 1.8f, 0.8f, 0.06f, 0, palette(look.v, i / (n * 2f), own.v));
					}
				}
				case 4 -> {
					for (int i = 0; i < n; i++) spawn(at.x, at.y, at.z, rnd() * 5, 1.5f + rnd() * 3, rnd() * 5, 0.7f, 0.11f, 16, palette(look.v, i / (float) n, own.v));
				}
				default -> {
					for (int i = 0; i < n * 2; i++) {
						float t = i / (n * 2f), a = t * Mth.TWO_PI * 2.5f;
						spawn(at.x + Mth.cos(a) * wide * 0.7, at.y - 0.6 + t * 1.4, at.z + Mth.sin(a) * wide * 0.7, -Mth.sin(a) * 1.6f, 0.9f, Mth.cos(a) * 1.6f, 0.45f + 0.4f * t, 0.06f, 0, palette(look.v, t, own.v));
					}
				}
			}
		}

		@Override
		public void tick() {
			if (target == null) return;
			if (target.isDeadOrDying() && since < 60) {
				if (finish.v) {
					burst(target.position().add(0, target.getBbHeight() * 0.5, 0), 60, 4.5f, look.v, own.v);
					for (int i = 0; i < 24; i++) {
						float a = i * Mth.TWO_PI / 24;
						spawn(target.getX(), target.getY() + 0.1, target.getZ(), Mth.cos(a) * 4, 0.3f, Mth.sin(a) * 4, 0.7f, 0.07f, 0, palette(look.v, i / 24f, own.v));
					}
				}
				target = null;
			} else if (++since > 60) target = null;
		}
	}

	private static final class Feet extends Effect {
		private final Setting.Choice who = choice("who", "Around", 0, "FelixFGF", "Me", "All Atomic users");
		private final Setting.Choice kind = choice("kind", "Motion", 0, "Circle", "Rise", "Bounce");
		private final Setting.Num amount = num("amount", "Amount", 14, 2, 60, 1, ""), size = num("size", "Size", 1, 0.4, 3, 0.1, "x"), wide = num("wide", "Distance", 0.6, 0.3, 2, 0.05, " blocks"),
				high = num("high", "Height", 0.2, 0.05, 2, 0.05, " blocks"), speed = num("speed", "Speed", 1, 0, 4, 0.1, "x"), bright = num("bright", "Brightness", 75, 10, 100, 5, " %");
		private final Setting.Choice look = choice("palette", "Colours", 0, PALETTES);
		private final Setting.Color own = color("color", "Own colour", 0xFF8FE3FF);
		private final Setting.Bool first = bool("first", "Also in first person", false);

		Feet() {
			super("feet", "Foot particles", Cost.LOW, true, "Small lights that move around the feet. Choose around whom, how many and how they move, or switch them off.");
		}

		@Override
		void paint(Minecraft mc, Air normal, Air glow, float partial, Vec3 cam) {
			for (var p : mc.level.players()) {
				boolean me = p == mc.player;
				if (who.v == 0 && !dev.fgf.social.Badge.owner(p.getUUID()) || who.v == 1 && !me || who.v == 2 && dev.fgf.look.Wear.of(p) == null) continue;
				if (p.isInvisible() || p.isSpectator() || p.distanceToSqr(cam) > 48 * 48 || me && (dev.fgf.cars.Cars.active() || !first.v && mc.options.getCameraType().isFirstPerson())) continue;
				lights(glow, p, partial, cam);
			}
		}

		private void lights(Air glow, Entity p, float partial, Vec3 cam) {
			float x = (float) (Mth.lerp(partial, p.xo, p.getX()) - cam.x), y = (float) (Mth.lerp(partial, p.yo, p.getY()) - cam.y), z = (float) (Mth.lerp(partial, p.zo, p.getZ()) - cam.z), t = Scene.time() * speed.f();
			int n = amount.i();
			for (int i = 0; i < n; i++) {
				float a = i * Mth.TWO_PI / n + t * 0.7f, k = (t * 0.6f + i * 0.618034f) % 1, light = bright.f() / 100;
				float up = switch (kind.v) {
					case 1 -> k;
					case 2 -> 4 * k * (1 - k);
					default -> 0.5f + 0.5f * Mth.sin(t * 1.4f + i * 1.7f);
				};
				if (kind.v == 1) light *= Math.min(1, 4 * Math.min(k, 1 - k)); // comes and goes softly
				glow.billboard(x + Mth.cos(a) * wide.f(), y + 0.02f + up * high.f(), z + Mth.sin(a) * wide.f(), 0.045f * size.f(), 0, Theme.alpha(look.v == 0 && i % 2 == 1 ? 0xFFFFFFFF : palette(look.v, i / (float) n, own.v), light), Air.DOT + 0.9f);
			}
		}
	}

	/** Glowing prints behind the own feet, they fade away. */
	private static final class Steps extends Effect {
		private static final int MAX = 160;
		private final Setting.Num stay = num("stay", "Stay for", 5, 1, 20, 0.5, " s"), size = num("size", "Size", 1, 0.5, 2, 0.1, "x"), bright = num("bright", "Brightness", 70, 10, 100, 5, " %");
		private final Setting.Choice look = choice("palette", "Colours", 0, PALETTES);
		private final Setting.Color own = color("color", "Own colour", 0xFF8FE3FF);
		private final double[][] at = new double[MAX][5]; // x, y, z, direction, time
		private int next;
		private double lastX, lastZ;
		private Object world;

		Steps() {
			super("footprints", "Footprints", Cost.LOW, false, "Glowing prints where you walked. Only you see them.");
		}

		@Override
		public void tick() {
			var mc = Minecraft.getInstance();
			var p = mc.player;
			if (p == null) return;
			if (world != mc.level) {
				world = mc.level;
				for (double[] s : at) s[4] = -1000;
			}
			double dx = p.getX() - lastX, dz = p.getZ() - lastZ;
			if (!p.onGround() || p.isInWater() || dx * dx + dz * dz < 0.55 * 0.55) return;
			boolean jumped = dx * dx + dz * dz > 9;
			lastX = p.getX();
			lastZ = p.getZ();
			if (jumped) return;
			double way = Math.atan2(dz, dx), side = next % 2 == 0 ? 0.13 : -0.13;
			double[] s = at[next++ % MAX];
			s[0] = lastX - Math.sin(way) * side;
			s[1] = p.getY() + 0.015;
			s[2] = lastZ + Math.cos(way) * side;
			s[3] = way;
			s[4] = Scene.time();
		}

		@Override
		void paint(Minecraft mc, Air normal, Air glow, float partial, Vec3 cam) {
			float now = Scene.time(), k = size.f();
			for (int i = 0; i < MAX; i++) {
				double[] s = at[i];
				float left = 1 - (now - (float) s[4]) / stay.f();
				if (left <= 0 || left > 1) continue;
				float c = (float) Math.cos(s[3]), d = (float) Math.sin(s[3]), x = (float) (s[0] - cam.x), y = (float) (s[1] - cam.y), z = (float) (s[2] - cam.z);
				int col = Theme.alpha(palette(look.v, i / 12f % 1, own.v), Math.min(1, left * 2) * bright.f() / 100);
				glow.sprite(x + c * 0.05f * k, y, z + d * 0.05f * k, c * 0.13f * k, 0, d * 0.13f * k, -d * 0.075f * k, 0, c * 0.075f * k, col, Air.DOT);
				glow.sprite(x - c * 0.12f * k, y, z - d * 0.12f * k, c * 0.07f * k, 0, d * 0.07f * k, -d * 0.06f * k, 0, c * 0.06f * k, col, Air.DOT);
			}
		}
	}

	/** Leaves and petals that tumble down around the player. */
	private static final class Petals extends Effect {
		private final Setting.Choice kind = choice("kind", "Style", 0, "Cherry", "Autumn", "Green", "Paper");
		private final Setting.Num amount = num("amount", "Amount", 90, 10, 400, 10, ""), size = num("size", "Size", 1, 0.4, 3, 0.1, "x"), speed = num("speed", "Falling speed", 1, 0.2, 3, 0.1, "x"), wind = num("wind", "Wind", 0.5, 0, 3, 0.1, "");

		Petals() {
			super("petals", "Falling leaves", Cost.LOW, false, "Petals, autumn leaves or paper that tumble down around you.");
		}

		@Override
		void paint(Minecraft mc, Air normal, Air glow, float partial, Vec3 cam) {
			float t = Scene.time(), box = 20;
			int n = amount.i() * dev.fgf.perf.Adaptive.percent() / 100;
			for (int i = 0; i < n; i++) {
				float a = i * 0.7548777f % 1, b = i * 0.5698403f % 1, c = i * 0.8191725f % 1, s = 0.12f * size.f() * (0.7f + 0.6f * b);
				float x = Dust.wrap(a * box + wind.f() * t + 0.6f * Mth.sin(t * 0.9f + i) - cam.x, box), y = Dust.wrap(b * 12 - speed.f() * (0.5f + 0.4f * a) * t - cam.y, 12), z = Dust.wrap(c * box + 0.6f * Mth.cos(t * 0.8f + i * 3) - cam.z, box);
				if (mc.level.isRainingAt(net.minecraft.core.BlockPos.containing(cam.x, cam.y, cam.z))) return; // rain washes them away
				float edge = Mth.clamp(4 * (1 - Math.max(Math.abs(x), Math.abs(z)) / (box / 2)), 0, 1), r = t * (1 + a) + i, q = t * (0.8f + c) + i * 2;
				int col = switch (kind.v) {
					case 0 -> i % 3 == 0 ? 0xFFFFE3EC : 0xFFF4A9C4;
					case 1 -> i % 3 == 0 ? 0xFFE0A23A : i % 3 == 1 ? 0xFFC8562C : 0xFF8E3B24;
					case 2 -> i % 2 == 0 ? 0xFF6FA84E : 0xFF94C364;
					default -> 0xFF000000 | Mth.hsvToRgb(a, 0.55f, 1);
				};
				float ax = Mth.cos(r) * s, ay = Mth.sin(q) * s * 0.7f, az = Mth.sin(r) * s, bx = -Mth.sin(r) * s * 0.55f, by = Mth.cos(q) * s * 0.4f, bz = Mth.cos(r) * s * 0.55f;
				int c0 = Theme.alpha(col, 0.95f * edge);
				if (kind.v == 3) normal.sprite(x, y, z, ax, ay, az, bx, by, bz, c0, Air.SOLID);
				else { // pointed at both ends and folded a little along the middle
					normal.vertex(x - ax, y - ay, z - az, 0, 0, c0, Air.SOLID);
					normal.vertex(x + bx, y + by, z + bz, 0, 0, c0, Air.SOLID);
					normal.vertex(x + ax, y + ay, z + az, 0, 0, c0, Air.SOLID);
					normal.vertex(x - bx, y - by, z - bz, 0, 0, c0, Air.SOLID);
				}
			}
		}
	}

	/** A small light under items on the ground, in the colour of their rarity. Hidden behind walls like the item itself. */
	private static final class Finds extends Effect {
		private final Setting.Choice from = choice("from", "For", 0, "All items", "Uncommon and better", "Rare and better");
		private final Setting.Num high = num("high", "Height of the light", 0.8, 0, 2, 0.1, " blocks"), bright = num("bright", "Brightness", 60, 10, 100, 5, " %");

		Finds() {
			super("item_glow", "Light under items", Cost.LOW, false, "Items on the ground get a soft light in the colour of their rarity. You do not see it through walls.");
		}

		@Override
		void paint(Minecraft mc, Air normal, Air glow, float partial, Vec3 cam) {
			for (Entity e : mc.level.entitiesForRendering()) {
				if (!(e instanceof net.minecraft.world.entity.item.ItemEntity item) || e.distanceToSqr(cam) > 32 * 32) continue;
				var rarity = item.getItem().getRarity();
				if (rarity.ordinal() < from.v) continue;
				Integer c = rarity.color().getColor();
				int col = 0xFF000000 | (c == null ? 0xFFFFFF : c);
				float x = (float) (Mth.lerp(partial, e.xo, e.getX()) - cam.x), y = (float) (Mth.lerp(partial, e.yo, e.getY()) - cam.y) + 0.02f, z = (float) (Mth.lerp(partial, e.zo, e.getZ()) - cam.z), k = bright.f() / 100, h = high.f() / 2;
				glow.ground(x, y, z, 0.45f, Theme.alpha(col, 0.8f * k), Air.DOT);
				if (h <= 0) continue;
				float l = Math.max(0.01f, Mth.sqrt(x * x + z * z));
				glow.sprite(x, y + h, z, 0, h, 0, -z / l * 0.10f, 0, x / l * 0.10f, Theme.alpha(col, 0.7f * k), Air.DOT);
			}
		}
	}

	private static final class Dust extends Effect {
		private final Setting.Choice kind = choice("kind", "Style", Season.date() ? 1 : 0, "Fireflies", "Snow glitter", "Embers", "Colourful dots", "Star specks and pixels");
		private final Setting.Num amount = num("amount", "Amount", 90, 20, 400, 10, "");

		Dust() {
			super("ambient", "Floating lights", Cost.LOW, false, "Fireflies, glitter or embers in the air around you.");
		}

		@Override
		void paint(Minecraft mc, Air normal, Air glow, float partial, Vec3 cam) {
			float t = Scene.time(), box = 18;
			int n = amount.i() * dev.fgf.perf.Adaptive.percent() / 100;
			for (int i = 0; i < n; i++) {
				float a = i * 0.7548777f % 1, b = i * 0.5698403f % 1, c = i * 0.8191725f % 1, fall = kind.v == 1 ? -0.35f : kind.v == 2 ? 0.8f : 0.05f;
				float x = wrap(a * box + 0.7f * Mth.sin(t * 0.5f + i) - cam.x, box), y = wrap(b * box * 0.6f + fall * t + 0.4f * Mth.sin(t * 0.8f + i * 2) - cam.y, box * 0.6f), z = wrap(c * box + 0.7f * Mth.cos(t * 0.45f + i * 3) - cam.z, box);
				float edge = 1 - Math.max(Math.abs(x), Math.abs(z)) / (box / 2), blink = kind.v == 0 ? Math.max(0, Mth.sin(t * 1.4f + i * 1.7f)) : 0.5f + 0.5f * Mth.sin(t * 3 + i * 2.1f);
				int col = switch (kind.v) {
					case 0 -> 0xFFE8FF7A;
					case 1 -> 0xFFE6F4FF;
					case 2 -> 0xFFFF8A3A;
					case 4 -> i % 3 == 0 ? 0xFF2E7BFF : 0xFFE8F6FF;
					default -> 0xFF000000 | Mth.hsvToRgb(a, 0.6f, 1);
				};
				if (kind.v == 4 && i % 3 == 0) { // small blue pixels between the white specks
					Lines.cube(glow, x, y, z, 0.035f, t * 0.8f + i, Theme.alpha(col, Mth.clamp(edge * 3, 0, 1) * 0.8f));
					continue;
				}
				glow.billboard(x, y, z, kind.v == 1 ? 0.03f : 0.055f, 0, Theme.alpha(col, Mth.clamp(edge * 3, 0, 1) * blink), Air.DOT + 0.9f);
			}
		}

		private static float wrap(double v, float box) {
			double m = v % box;
			return (float) (m < -box / 2 ? m + box : m > box / 2 ? m - box : m);
		}
	}

	/** Other look for end crystals. Position, hitbox and explosion stay vanilla. */
	public static final class Crystals extends Module {
		public static Crystals self;
		public final Setting.Choice kind = choice("kind", "Style", 5, "Ornament", "Snowflake", "Atomic coin", "Disco ball", "Note", "Clear glass", "Light frame");
		public final Setting.Color color = color("color", "Colour of glass and frame", 0xFF8FE3FF);
		public final Setting.Num clear = num("clear", "How solid", 45, 10, 100, 5, "%");
		public final Setting.Bool base = bool("base", "Show the stone base", true);
		/** Own kinds that use the shape of the game. */
		public static final int GLASS = 5, FRAME = 6;
		public final Setting.Num size = num("size", "Size", 1.6, 0.6, 2.5, 0.1, "x"), spin = num("spin", "Turning speed", 1, 0, 4, 0.1, "x");
		public final Setting.Bool bob = bool("bob", "Floats up and down", true);
		public static final String[] FILES = {"ornament", "snowflake", "coin", "disco", "note"};

		Crystals() {
			super("crystals", "End crystal look", Category.COSMETICS, Cost.NONE, Risk.SAFE, true, "Own models instead of the vanilla crystal. The hitbox stays where it is.");
			group("Effects");
			self = this;
		}
	}
}
