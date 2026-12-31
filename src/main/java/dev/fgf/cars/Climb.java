package dev.fgf.cars;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Getting up on a car: hands on the edge, pull up, a knee over it, stand. Jump in front of a car starts it. */
final class Climb {
	static Climb now;
	private static boolean held;
	private final Object car;
	private final double r, a, base, toR, toA, rise;
	private final int all;
	private int t;

	private Climb(Solid s, LocalPlayer me, double toR, double toA, double top) {
		car = s.car;
		r = s.right(me.getX(), me.getZ());
		a = s.ahead(me.getX(), me.getZ());
		base = me.getY() - s.plane(r, a);
		this.toR = toR;
		this.toA = toA;
		rise = top - s.plane(toR, toA) - base;
		all = 7 + (int) (rise * 5);
	}

	/** Once a tick, before the cars are handed on. */
	static void tick(Minecraft mc, Solid[] cars) {
		var me = mc.player;
		boolean jump = mc.screen == null && mc.options.keyJump.isDown(), first = jump && !held;
		held = jump;
		if (now != null) {
			for (Solid s : cars) if (s.car == now.car) {
				now.go(me, s);
				return;
			}
			now = null; // the car is gone
			return;
		}
		if (!first || Cars.active() || me.getAbilities().flying || me.isSpectator() || me.isPassenger() || me.isInWater() || me.isFallFlying()) return;
		double yaw = Math.toRadians(me.getYRot()), half = me.getBbWidth() / 2;
		for (Solid s : cars) {
			if (me.position().distanceToSqr(s.x, s.y, s.z) > (s.reach + 1) * (s.reach + 1)) continue;
			for (double d = half; d < half + 0.55; d += 0.08) {
				double x = me.getX() - Math.sin(yaw) * d, z = me.getZ() + Math.cos(yaw) * d, edge = s.top(s.right(x, z), s.ahead(x, z), 0.04, me.getY() + 2.4);
				if (!(edge - me.getY() > 0.62)) continue;
				if (s.roofed(s.right(me.getX(), me.getZ()), s.ahead(me.getX(), me.getZ()), me.getY()) || s.gap(s.right(x, z), s.ahead(x, z), 0.04, me.getY())) return; // inside a van, or in front of its open door
				double tx = x - Math.sin(yaw) * 0.38, tz = z + Math.cos(yaw) * 0.38, tr = s.right(tx, tz), ta = s.ahead(tx, tz), top = s.top(tr, ta, half - 0.02, me.getY() + 2.6);
				if (!(top - me.getY() > 0.62) || !me.level().noCollision(me, me.getBoundingBox().move(tx - me.getX(), top + 0.01 - me.getY(), tz - me.getZ()))) return;
				now = new Climb(s, me, tr, ta, top);
				return;
			}
		}
	}

	private void go(LocalPlayer me, Solid s) {
		t++;
		double k = (double) t / all, up = smooth((k - 0.14) / 0.62) * (rise + 0.03) - 0.03 * smooth((k - 0.8) / 0.2), on = 0.12 * smooth(k / 0.3) + 0.88 * smooth((k - 0.52) / 0.44);
		double pr = r + (toR - r) * on, pa = a + (toA - a) * on;
		me.setPos(s.wx(pr, pa), s.plane(pr, pa) + base + up, s.wz(pr, pa));
		me.setDeltaMovement(Vec3.ZERO);
		me.resetFallDistance();
		me.yBodyRot = me.yBodyRotO = me.getYRot();
		if (t < all) return;
		now = null;
		Solid.ride = car;
	}

	private static double smooth(double k) {
		k = Math.clamp(k, 0, 1);
		return k * k * (3 - 2 * k);
	}

	/** The arms reach for the edge and stay on it while the body goes up past them. */
	void pose(PlayerModel m, float partial) {
		float k = Math.min(1, (t + partial) / all), up = (float) (smooth((k - 0.14) / 0.62) * rise);
		float to = (float) Math.clamp((rise - up - 1.25) / 0.62, -1, 1), grip = (float) (smooth(k / 0.12) * (1 - smooth((k - 0.80) / 0.2)));
		float arm = -Mth.HALF_PI - (float) Math.asin(to) * 0.95f;
		m.rightArm.setRotation(Mth.lerp(grip, m.rightArm.xRot, arm), 0, Mth.lerp(grip, m.rightArm.zRot, 0.06f));
		m.leftArm.setRotation(Mth.lerp(grip, m.leftArm.xRot, arm), 0, Mth.lerp(grip, m.leftArm.zRot, -0.06f));
		float knee = (float) (smooth((k - 0.34) / 0.26) * (1 - smooth((k - 0.76) / 0.24))), hang = (float) (smooth(k / 0.2) * (1 - smooth((k - 0.7) / 0.3)));
		m.rightLeg.setRotation(-1.55f * knee + 0.10f * hang, 0, 0.05f);
		m.rightLeg.z -= 3 * knee;
		m.rightLeg.y -= 3 * knee;
		m.leftLeg.setRotation(0.38f * hang, 0, -0.04f);
		m.body.xRot = 0.26f * hang;
		m.rightLeg.z += 2.6f * hang;
		m.leftLeg.z += 2.6f * hang;
	}
}
