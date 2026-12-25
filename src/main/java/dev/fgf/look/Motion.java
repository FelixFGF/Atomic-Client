package dev.fgf.look;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** What keeps moving between two frames for one player: the beat of the wings and the way of the pet. */
public final class Motion {
	// the walk and hit animations of this player
	float air, land, still;
	/** Away from the keyboard: since when, where the eyes were, how far the chair and the sleep have come. */
	long awaySince;
	float look, tilt, chair, doze, hurt;
	boolean wasRed;
	boolean was = true, left, hitting;
	long posed;

	float wingPhase, wingSpeed = 2, wingWide = 7, wingOpen = 34;
	long wingAt;
	/** Cloth in the world and in menus, where the same player is drawn turned and larger. */
	final Cloak cloak = new Cloak(), menuCloak = new Cloak();

	/** Pet in the world, old and new position of the current tick. */
	public double x, y, z;
	double xo, yo, zo;
	float yaw, yawo, stride, strideo, pace, paceo;
	boolean placed;

	private double jumpFrom;
	private long jumpAt;
	private boolean flown;
	float flip;
	int trick = -1;

	/** Once per frame: every real jump starts the next trick, stepping down a block does not. */
	void jump(boolean ground, double py) {
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - jumpAt) / 1e9f);
		jumpAt = now;
		if (ground) {
			jumpFrom = py;
			flown = false;
		} else if (!flown && py - jumpFrom > 0.12) {
			flown = true;
			trick = (trick + 1) % 4;
			flip = 0.001f;
		}
		if (flip > 0) flip += dt / (ground ? 0.2f : 0.46f); // a short jump ends it faster, it never stops halfway
		if (flip >= 1) flip = 0;
	}

	/** One tick: the pet walks to its place beside the player. Flying pets hover at shoulder height. */
	void follow(Entity p, float bodyYaw, boolean flies) {
		xo = x;
		yo = y;
		zo = z;
		yawo = yaw;
		strideo = stride;
		paceo = pace;
		float a = bodyYaw * Mth.DEG_TO_RAD, right = flies ? 0.8f : 1.0f, behind = flies ? 0.25f : 0.35f;
		double tx = p.getX() - Mth.cos(a) * right + Mth.sin(a) * behind, tz = p.getZ() - Mth.sin(a) * right - Mth.cos(a) * behind, dx = tx - x, dz = tz - z, d = Math.sqrt(dx * dx + dz * dz);
		if (!placed || d > 10 || Math.abs(p.getY() - y) > 8) { // first time, teleport, other world
			placed = true;
			x = xo = tx;
			z = zo = tz;
			y = yo = flies ? p.getY() + 1.3 : ground(p, tx, tz, p.getY());
			yaw = yawo = bodyYaw;
			pace = paceo = 0;
			return;
		}
		double step = d < 0.12 ? 0 : Math.min(d, 0.03 + d * 0.24);
		if (step > 0) {
			x += dx / d * step;
			z += dz / d * step;
		}
		pace += ((float) Math.min(1, step / 0.2) - pace) * 0.4f;
		stride += (float) step * 7;
		float want = step > 0.04 ? (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90 : bodyYaw;
		yaw += Mth.wrapDegrees(want - yaw) * 0.25f;
		double ty = flies ? p.getY() + 1.3 : ground(p, x, z, y);
		y += (ty - y) * (flies ? 0.25 : 0.55);
	}

	private static double ground(Entity p, double x, double z, double old) {
		Vec3 from = new Vec3(x, p.getY() + 1.4, z);
		var hit = p.level().clip(new ClipContext(from, from.add(0, -7, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
		return hit.getType() == HitResult.Type.MISS || hit.isInside() ? old : hit.getLocation().y;
	}
}
