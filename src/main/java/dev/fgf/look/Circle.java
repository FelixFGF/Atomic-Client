package dev.fgf.look;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/**
 * Several players in one emote: a circle in front of the one who invited, around the fire or around nothing. The relay gives the seats and the common start.
 * Only the picture of a player goes to the seat, nobody is moved. It works from what every game knows, so all of them draw the same circle.
 */
public final class Circle {
	/** As far as the fire burns in front of the player. */
	private static final float RADIUS = 1.22f;
	/** Seat 1 is opposite, then to the sides, then between. */
	private static final int[] SEATS = {180, 90, 270, 45, 315, 135, 225};
	private static final double REACH = 6, CALL = 16;

	private Circle() {
	}

	/** Pure: where a seat is, seen from the leader. {x, z, yaw}, everybody looks into the middle. */
	static double[] seat(double x, double z, float yaw, int seat) {
		return seat(x, z, yaw, seat, RADIUS);
	}

	/** As far from the middle as the emote wants it: a circle round its fire, a pair face to face, a hug close. */
	static double radius(String id) {
		return id.startsWith("circle_") ? Group.FIRE : id.equals("hug") ? Group.HUG : Group.pair(id) ? Group.PAIR : RADIUS;
	}

	static double[] seat(double x, double z, float yaw, int seat, double radius) {
		double a = Math.toRadians(yaw), b = a + Math.toRadians(SEATS[seat - 1]);
		return new double[]{x + radius * (-Math.sin(a) + Math.sin(b)), z + radius * (Math.cos(a) - Math.cos(b)), Mth.wrapDegrees(yaw + SEATS[seat - 1])};
	}

	/** Draws a guest in the circle at the own seat. False: this player is not a guest, or stands too far away for it. */
	static boolean place(Avatar e, AvatarRenderState s, Outfit.Worn w) {
		Outfit o = w.o;
		var level = Minecraft.getInstance().level;
		if (o.lead == null || w.emote == null || w.fading || level == null) return false;
		Player p = level.getPlayerByUUID(o.lead);
		Outfit lo = p == null ? null : Wear.of(p);
		if (lo == null || !lo.emote.equals(o.emote)) return false;
		double[] at = seat(p.getX(), p.getZ(), Float.isNaN(lo.yaw) ? p.yBodyRot : lo.yaw, o.seat, radius(o.emote));
		double dx = at[0] - e.getX(), dz = at[1] - e.getZ();
		if (dx * dx + dz * dz > REACH * REACH || Math.abs(p.getY() - e.getY()) > 1.5) return false;
		s.x = at[0];
		s.y = p.getY();
		s.z = at[1];
		s.bodyRot = (float) at[2];
		s.yRot = 0;
		w.guest = true;
		return true;
	}

	/** In a circle nobody takes the hand of a neighbour. */
	static boolean in(UUID id, Outfit o) {
		if (o.lead != null || id.equals(Wear.own.lead)) return true;
		for (Outfit other : Wear.OTHERS.values()) if (id.equals(other.lead)) return true;
		return false;
	}

	/** Is there anybody with Atomic close enough to be asked? */
	static boolean anybody() {
		for (UUID id : Wear.OTHERS.keySet()) if (near(id)) return true;
		return false;
	}

	public static boolean near(UUID id) {
		var mc = Minecraft.getInstance();
		Player p = mc.level == null || mc.player == null ? null : mc.level.getPlayerByUUID(id);
		return p != null && p != mc.player && p.distanceToSqr(mc.player) < CALL * CALL;
	}
}
