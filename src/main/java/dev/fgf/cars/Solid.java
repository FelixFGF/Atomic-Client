package dev.fgf.cars;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The body of a car for players and mobs: boxes with exact lengths, turned with the car, so that nobody walks on steps of whole blocks.
 * Cars against blocks and against each other have nothing to do with it. One object is one car at one moment and never changes,
 * the server thread reads the same ones for the mobs.
 */
public final class Solid {
	/** right from, right to, up from, up to, ahead from, ahead to: in blocks, seen from the middle of the car on the ground. */
	static final int R0 = 0, R1 = 1, Y0 = 2, Y1 = 3, A0 = 4, A1 = 5;
	private static final double TINY = 1e-7, CELL = 0.125;
	static volatile Solid[] now = {};
	private static final Map<Object, Solid> LAST = new HashMap<>(); // only the server thread: where it saw the cars before
	/** The car the own player stands on or in. It stays that car in a jump. */
	static Object ride;
	private static int lost;
	private static Map<java.util.UUID, double[]> inside = new HashMap<>(); // mobs in a shut cargo room: where in the van they stood last tick

	final Object car;
	final ResourceKey<Level> where;
	final double[][] boxes;
	final double x, y, z, reach, high, vx, vz;
	final float yaw;
	private final double sin, cos, climb, lean;

	Solid(Object car, ResourceKey<Level> where, double[][] boxes, double x, double y, double z, float yaw, float pitch, float roll, double vx, double vz) {
		this.car = car;
		this.where = where;
		this.boxes = boxes;
		this.x = x;
		this.y = y;
		this.z = z;
		this.yaw = yaw;
		this.vx = vx;
		this.vz = vz;
		sin = Math.sin(Math.toRadians(yaw));
		cos = Math.cos(Math.toRadians(yaw));
		climb = Math.tan(Math.toRadians(Math.clamp(pitch, -50, 50)));
		lean = -Math.tan(Math.toRadians(Math.clamp(roll, -50, 50)));
		double far = 0, up = 0;
		for (double[] b : boxes) {
			far = Math.max(far, Math.hypot(Math.max(-b[R0], b[R1]), Math.max(-b[A0], b[A1])));
			up = Math.max(up, b[Y1]);
		}
		reach = far;
		high = up + far;
	}

	static Solid of(Parked p, ResourceKey<Level> where) {
		CarModel m = CarModel.get(p.car.spec.id());
		Car c = p.car;
		return m == null ? null : new Solid(p, where, c.spec.van() ? VanBody.boxes(p) : m.solid, c.x, c.y, c.z, c.yaw, c.pitch, c.roll, c.vx, c.vz);
	}

	double right(double wx, double wz) {
		return -cos * (wx - x) - sin * (wz - z);
	}

	double ahead(double wx, double wz) {
		return -sin * (wx - x) + cos * (wz - z);
	}

	double wx(double r, double a) {
		return x - cos * r - sin * a;
	}

	double wz(double r, double a) {
		return z - sin * r + cos * a;
	}

	/** Height of the ground plane of the car there: it leans on slopes, but up stays up for who stands on it. */
	double plane(double r, double a) {
		return y + climb * a + lean * r;
	}

	private boolean near(double ex, double ey, double ez, double more) {
		double dx = ex - x, dz = ez - z, far = reach + more;
		return dx * dx + dz * dz < far * far && ey < y + high + more && ey > y - reach - more - 2;
	}

	/** Boxes that a body of this size can touch on this way, with their real heights. */
	private List<double[]> touched(double r, double ey, double a, double half, double tall, double mr, double my, double ma, double step) {
		List<double[]> out = new ArrayList<>();
		double r0 = r - half + Math.min(mr, 0), r1 = r + half + Math.max(mr, 0), a0 = a - half + Math.min(ma, 0), a1 = a + half + Math.max(ma, 0), y0 = ey + Math.min(my, 0), y1 = ey + tall + Math.max(my, step);
		for (double[] b : boxes) {
			if (b[R0] >= r1 || b[R1] <= r0 || b[A0] >= a1 || b[A1] <= a0) continue;
			double base = plane((b[R0] + b[R1]) / 2, (b[A0] + b[A1]) / 2);
			if (base + b[Y0] >= y1 || base + b[Y1] < y0 - TINY) continue;
			out.add(new double[]{b[R0], b[R1], base + b[Y0], base + b[Y1], b[A0], b[A1]});
		}
		return out;
	}

	/** How far a body gets along one direction (0 right, 2 up, 4 ahead). Boxes it already sticks in do not hold it. */
	private static double slide(List<double[]> boxes, double[] at, int dir, double way) {
		if (Math.abs(way) < TINY) return 0;
		for (double[] b : boxes) {
			if (dir != 2 && sheet(b)) continue;
			boolean beside = false;
			for (int d = 0; d < 6 && !beside; d += 2) beside = d != dir && (b[d] >= at[d + 1] - TINY || b[d + 1] <= at[d] + TINY);
			if (beside) continue;
			if (way > 0 && b[dir] >= at[dir + 1] - TINY) way = Math.min(way, Math.max(0, b[dir] - at[dir + 1]));
			else if (way < 0 && b[dir + 1] <= at[dir] + TINY) way = Math.max(way, Math.min(0, b[dir + 1] - at[dir]));
		}
		return way;
	}

	/** A roof with a room below it: it only holds up and down. Its underside is written down higher than its top. */
	private static boolean sheet(double[] b) {
		return b[Y0] > b[Y1];
	}

	/** Whether a roof is over somebody who stands there. */
	boolean roofed(double r, double a, double ey) {
		for (double[] b : boxes) if (sheet(b) && r > b[R0] && r < b[R1] && a > b[A0] && a < b[A1] && plane(r, a) + b[Y1] > ey + 1) return true;
		return false;
	}

	/** Whether somebody can simply step in there: nothing between knee and head. */
	boolean gap(double r, double a, double half, double ey) {
		for (double[] b : touched(r, ey + 0.62, a, half, 1.05, 0, 0, 0, 0)) if (!sheet(b)) return false;
		return true;
	}

	private static void shift(double[] at, int dir, double way) {
		at[dir] += way;
		at[dir + 1] += way;
	}

	/** The way right, up and ahead that is left of the wanted one, in the directions of the car. */
	double[] walk(double r, double ey, double a, double half, double tall, double mr, double my, double ma, double step, boolean ground) {
		List<double[]> near = touched(r, ey, a, half, tall, mr, my, ma, step);
		double[] way = {mr, my, ma};
		if (near.isEmpty()) return way;
		double[] at = {r - half, r + half, ey, ey + tall, a - half, a + half}, start = at.clone();
		way[1] = slide(near, at, 2, my);
		shift(at, 2, way[1]);
		flat(near, at, way);
		if (step <= 0 || way[0] == mr && way[2] == ma || !ground && !(my < 0 && way[1] != my)) return way;
		double[] tops = near.stream().mapToDouble(b -> b[Y1] - ey).filter(h -> h > TINY && h <= step + TINY).sorted().distinct().toArray();
		double best = way[0] * way[0] + way[2] * way[2];
		for (double up : tops) {
			double[] b = start.clone(), w = {mr, up, ma};
			if (slide(near, b, 2, up) < up - TINY) break; // something above the head
			shift(b, 2, up);
			flat(near, b, w);
			double far = w[0] * w[0] + w[2] * w[2];
			if (far <= best + 1e-9) continue;
			best = far;
			w[1] = up + slide(near, b, 2, -up);
			way = w;
		}
		return way;
	}

	private static void flat(List<double[]> near, double[] at, double[] way) {
		for (int k = 0, dir = Math.abs(way[0]) > Math.abs(way[2]) ? 0 : 4; k < 2; k++, dir = 4 - dir) {
			double w = slide(near, at, dir, way[dir / 2]);
			shift(at, dir, w);
			way[dir / 2] = w;
		}
	}

	private static boolean counts(Entity e) {
		if (!(e instanceof LivingEntity) || e.noPhysics) return false;
		// the server believes the player of this PC and the guests, their own game does this for them
		return e.level().isClientSide() ? e == Minecraft.getInstance().player && !Cars.busy() : !(e instanceof Player);
	}

	/** What cars leave of a step that the blocks allow. */
	public static Vec3 limit(Entity e, Vec3 want, Vec3 got) {
		Solid[] all = now;
		if (all.length == 0 || !counts(e)) return got;
		double half = e.getBbWidth() / 2, more = half + got.length() + 1;
		boolean mine = e.level().isClientSide(), held = false;
		for (Solid s : all) {
			if (!s.near(e.getX(), e.getY(), e.getZ(), more) || !s.where.equals(e.level().dimension())) continue;
			if (mine && s.car == ride && s.roofed(s.right(e.getX(), e.getZ()), s.ahead(e.getX(), e.getZ()), e.getY())) held = true; // still in the cargo room, also when a step of the road reaches through its floor
			double mr = -s.cos * got.x - s.sin * got.z, ma = -s.sin * got.x + s.cos * got.z;
			double[] w = s.walk(s.right(e.getX(), e.getZ()), e.getY(), s.ahead(e.getX(), e.getZ()), half, e.getBbHeight(), mr, got.y, ma, e.maxUpStep(), e.onGround());
			boolean flat = w[0] == mr && w[2] == ma;
			if (flat && w[1] == got.y) continue;
			Vec3 to = flat ? new Vec3(got.x, w[1], got.z) : new Vec3(-s.cos * w[0] - s.sin * w[2], w[1], -s.sin * w[0] + s.cos * w[2]);
			if (w[1] > Math.max(0, got.y) && !e.level().noCollision(e, e.getBoundingBox().move(to).deflate(1e-5))) to = new Vec3(0, Math.min(got.y, 0), 0); // a block above the car
			if (want.y < 0 && to.y > got.y) {
				held = true;
				if (mine) ride = s.car;
			}
			got = to;
		}
		if (mine && !held && want.y < 0 && got.y > want.y) ride = null; // on the ground again
		return got;
	}

	/** Whether a car holds somebody who stands there. For the edges a sneaking player does not walk over. */
	public static boolean holds(Entity e, double dx, double dz, double down) {
		if (now.length == 0 || !counts(e)) return false;
		double half = e.getBbWidth() / 2 - 1e-3;
		for (Solid s : now) {
			if (!s.near(e.getX(), e.getY(), e.getZ(), 2) || !s.where.equals(e.level().dimension())) continue;
			if (!s.touched(s.right(e.getX() + dx, e.getZ() + dz), e.getY() - down, s.ahead(e.getX() + dx, e.getZ() + dz), half, down, 0, 0, 0, 0).isEmpty()) return true;
		}
		return false;
	}

	/** Top of the car over this place, or NaN beside it. from: nothing above that height counts. */
	double top(double r, double a, double half, double from) {
		double best = Double.NaN;
		for (double[] b : touched(r, from - 8, a, half, 8, 0, 0, 0, 0)) if (b[Y1] <= from && !(b[Y1] < best)) best = b[Y1];
		return best;
	}

	/** Takes somebody along from where the car was to where it is. */
	private void carry(Entity e, Solid was) {
		double r = was.right(e.getX(), e.getZ()), a = was.ahead(e.getX(), e.getZ()), nx = wx(r, a), nz = wz(r, a), ny = e.getY() + plane(r, a) - was.plane(r, a);
		Vec3 way = new Vec3(nx - e.getX(), ny - e.getY(), nz - e.getZ());
		if (way.lengthSqr() > 1e-12) {
			Vec3 free = Entity.collideBoundingBox(e, way, e.getBoundingBox(), e.level(), List.of()); // a low bridge wipes the roof
			for (double up = 0.1; up < 1.35 && free.distanceToSqr(way) > 1e-4; up += 0.1) // a step of the road under the floor of the car does not
				if (e.level().noCollision(e, e.getBoundingBox().move(way.x, way.y + up, way.z))) free = way = way.add(0, up, 0);
			way = free;
			e.setPos(e.position().add(way));
		}
		float turn = Mth.wrapDegrees(yaw - was.yaw);
		e.setYRot(e.getYRot() + turn);
		if (e instanceof LivingEntity l) {
			l.yBodyRot += turn;
			l.yHeadRot += turn;
		}
	}

	private boolean over(Entity e, double more) {
		double r = right(e.getX(), e.getZ()), a = ahead(e.getX(), e.getZ());
		double r0 = 0, r1 = 0, a0 = 0, a1 = 0;
		for (double[] b : boxes) {
			r0 = Math.min(r0, b[R0]);
			r1 = Math.max(r1, b[R1]);
			a0 = Math.min(a0, b[A0]);
			a1 = Math.max(a1, b[A1]);
		}
		return r > r0 - more && r < r1 + more && a > a0 - more && a < a1 + more && e.getY() > plane(r, a) - 0.5;
	}

	/** Moves somebody the car has run into out of it, the shortest way. True: it did. */
	private boolean push(Entity e) {
		boolean any = false;
		double half = e.getBbWidth() / 2;
		for (int k = 0; k < 4; k++) {
			double r = right(e.getX(), e.getZ()), a = ahead(e.getX(), e.getZ()), r0 = 99, r1 = -99, a0 = 99, a1 = -99, top = -9999;
			for (double[] b : touched(r, e.getY() + 1e-3, a, half - 1e-3, e.getBbHeight() - 2e-3, 0, 0, 0, 0)) {
				if (sheet(b)) continue;
				r0 = Math.min(r0, b[R0]);
				r1 = Math.max(r1, b[R1]);
				a0 = Math.min(a0, b[A0]);
				a1 = Math.max(a1, b[A1]);
				top = Math.max(top, b[Y1]);
			}
			if (r0 > r1) return any;
			any = true;
			double up = top - e.getY(), right = r1 - r + half, left = r + half - r0, front = a1 - a + half, back = a + half - a0, least = Math.min(Math.min(right, left), Math.min(front, back));
			Vec3 way;
			if (up < 0.35) way = new Vec3(0, up + 1e-4, 0);
			else {
				double mr = least == right ? right + 1e-3 : least == left ? -left - 1e-3 : 0, ma = mr != 0 ? 0 : least == front ? front + 1e-3 : -back - 1e-3;
				way = new Vec3(-cos * mr - sin * ma, 0, -sin * mr + cos * ma);
			}
			Vec3 free = Entity.collideBoundingBox(e, way, e.getBoundingBox(), e.level(), List.of());
			if (free.distanceToSqr(way) > 1e-4 && up > 0 && up < 3) free = Entity.collideBoundingBox(e, new Vec3(0, up + 1e-4, 0), e.getBoundingBox(), e.level(), List.of()); // a wall behind: up on the car
			e.setPos(e.position().add(free));
		}
		return any;
	}

	/** Once a tick after the cars moved, for the own player. */
	static void player(Solid[] next) {
		var me = Minecraft.getInstance().player;
		Solid[] old = now;
		now = next;
		if (me == null || Cars.busy() || me.isSpectator() || me.isPassenger()) {
			ride = null;
			return;
		}
		for (Solid s : next) {
			if (s.car == ride) {
				Solid was = null;
				for (Solid o : old) if (o.car == ride) was = o;
				if (was != null && was.over(me, 0.3)) {
					lost = 0;
					s.carry(me, was);
				} else if (was != null && ++lost < 4) s.carry(me, was); // one bad tick does not throw us out of the van
				else {
					lost = 0;
					ride = null; // left it: the way of the car stays in the legs
					if (was != null) me.setDeltaMovement(me.getDeltaMovement().add(was.vx / 20, 0, was.vz / 20));
				}
			}
			if (!s.near(me.getX(), me.getY(), me.getZ(), 1) || !s.push(me) || s.car == ride) continue;
			double fast = Math.hypot(s.vx, s.vz);
			if (fast > 3) me.setDeltaMovement(s.vx / 20 * 1.15, Math.min(0.55, 0.12 + fast * 0.015), s.vz / 20 * 1.15);
		}
	}

	/** Once a tick on the server of the host: mobs on a roof or in the cargo room ride along, slow cars push them aside. */
	static void mobs(MinecraftServer server) {
		Solid[] all = now;
		if (all.length == 0) {
			LAST.clear();
			inside = new HashMap<>();
			return;
		}
		Map<Object, Solid> seen = new HashMap<>();
		kept = new HashMap<>();
		for (Solid s : all) {
			seen.put(s.car, s);
			Solid was = LAST.get(s.car);
			var level = server.getLevel(s.where);
			if (level != null) hold(level, s);
			if (was == null || level == null || was.x == s.x && was.y == s.y && was.z == s.z && was.yaw == s.yaw) continue;
			double far = s.reach + 1;
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(s.x - far, s.y - 1, s.z - far, s.x + far, s.y + s.high + 1, s.z + far), e -> !(e instanceof Player) && !e.isPassenger())) {
				double r = was.right(e.getX(), e.getZ()), a = was.ahead(e.getX(), e.getZ()), top = was.top(r, a, e.getBbWidth() / 2, e.getY() + 0.1);
				if (top > e.getY() - 0.3 && top > was.plane(r, a) + 0.1) s.carry(e, was);
				if (Math.hypot(s.vx, s.vz) < Rough.SLOW) s.push(e);
			}
		}
		LAST.clear();
		LAST.putAll(seen);
		inside = kept;
	}

	private static Map<java.util.UUID, double[]> kept = new HashMap<>();

	/** Animals in the cargo room stay in it while the doors are shut and may leave when they are open. */
	private static void hold(net.minecraft.server.level.ServerLevel level, Solid s) {
		if (!(s.car instanceof Parked p) || !p.car.spec.van()) return;
		boolean shut = p.open[Parked.HOOD] < 0.04f && p.open[Parked.BACK] < 0.04f;
		double far = s.reach + 1;
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(s.x - far, s.y - 1, s.z - far, s.x + far, s.y + s.high + 1, s.z + far), e -> !(e instanceof Player) && !e.isPassenger())) {
			double r = s.right(e.getX(), e.getZ()), a = s.ahead(e.getX(), e.getZ());
			boolean in = s.roofed(r, a, e.getY()) && e.getY() < s.plane(r, a) + 0.6;
			double[] was = inside.get(e.getUUID());
			if (!shut) continue;
			if (in) kept.put(e.getUUID(), new double[]{r, a});
			else if (was != null) { // pushed or walked through the wall: back in
				e.setPos(s.wx(was[0], was[1]), e.getY(), s.wz(was[0], was[1]));
				e.setDeltaMovement(0, Math.min(0, e.getDeltaMovement().y), 0);
				kept.put(e.getUUID(), was);
			}
		}
	}

	/**
	 * Builds the boxes from the triangles of a model: one column for every cell of 12.5 cm, exactly as high as the car is there.
	 * Neighbours of almost the same height become one box.
	 */
	static final class Columns {
		private final int wide, deep;
		private final double half, nose;
		private final float[] top;

		Columns(Spec s) {
			half = s.halfWidth() / Spec.BIG;
			nose = s.nose() / Spec.BIG;
			wide = (int) Math.ceil(half * 2 / CELL);
			deep = (int) Math.ceil((nose + s.tail() / Spec.BIG) / CELL);
			top = new float[wide * deep];
		}

		private void put(int i, int k, float y) {
			if (i >= 0 && i < wide && k >= 0 && k < deep && y > top[k * wide + i]) top[k * wide + i] = y;
		}

		/** x right, y up, z back, in metres. */
		void add(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz) {
			double w = half * 2 / wide, d = CELL;
			put((int) Math.floor((ax + half) / w), (int) Math.floor((az + nose) / d), ay);
			put((int) Math.floor((bx + half) / w), (int) Math.floor((bz + nose) / d), by);
			put((int) Math.floor((cx + half) / w), (int) Math.floor((cz + nose) / d), cy);
			double area = (bx - ax) * (double) (cz - az) - (cx - ax) * (double) (bz - az);
			if (Math.abs(area) < 1e-9) return;
			int i1 = Math.min(wide - 1, (int) Math.floor((Math.max(ax, Math.max(bx, cx)) + half) / w)), k1 = Math.min(deep - 1, (int) Math.floor((Math.max(az, Math.max(bz, cz)) + nose) / d));
			for (int k = Math.max(0, (int) Math.floor((Math.min(az, Math.min(bz, cz)) + nose) / d)); k <= k1; k++)
				for (int i = Math.max(0, (int) Math.floor((Math.min(ax, Math.min(bx, cx)) + half) / w)); i <= i1; i++) {
					double x = (i + 0.5) * w - half, z = (k + 0.5) * d - nose;
					double u = ((x - ax) * (cz - az) - (cx - ax) * (z - az)) / area, v = ((bx - ax) * (z - az) - (x - ax) * (bz - az)) / area;
					if (u >= 0 && v >= 0 && u + v <= 1) put(i, k, (float) (ay + u * (by - ay) + v * (cy - ay)));
				}
		}

		double[][] boxes() {
			List<double[]> out = new ArrayList<>();
			double w = half * 2 / wide, b = Spec.BIG;
			for (int k = 0; k < deep; k++) {
				for (int i = 0; i < wide; ) {
					float low = top[k * wide + i], high = low;
					int from = i++;
					if (low < 0.12f) continue; // nothing there, or only a lip
					for (; i < wide && Math.max(high, top[k * wide + i]) - Math.min(low, top[k * wide + i]) < 0.02f; i++) {
						low = Math.min(low, top[k * wide + i]);
						high = Math.max(high, top[k * wide + i]);
					}
					out.add(new double[]{(from * w - half) * b, (i * w - half) * b, 0, high * b, (nose - (k + 1) * CELL) * b, (nose - k * CELL) * b});
				}
			}
			return out.toArray(new double[0][]);
		}
	}
}
