package dev.fgf.look;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Emotes for several players: poses, the places around a centre and a start at a common time. Who meets whom and where comes from
 * outside (the friends over the relay): it asks {@link #place} where each one stands and calls {@link #start} with the same time.
 */
public final class Group {
	/** How far a seat is from the fire, and how far each side of a pair is from the middle. */
	public static final double FIRE = 1.3, PAIR = 0.5, HUG = 0.3;

	/** Where one of them stands, relative to the centre, and where they look (Minecraft yaw). */
	public record Place(double x, double z, float yaw) {
	}

	private Group() {
	}

	public static boolean pair(String id) {
		return id.equals("high_five") || id.equals("fist_bump") || id.equals("handshake") || id.equals("high_ten") || id.equals("hug");
	}

	/** Seats evenly around the centre, everybody looks at it. A pair stands face to face. */
	public static Place place(String id, int seat, int seats) {
		float yaw = 360f * seat / Math.max(1, seats);
		double r = id.equals("hug") ? HUG : pair(id) ? PAIR : FIRE, a = Math.toRadians(yaw);
		return new Place(r * Math.sin(a), -r * Math.cos(a), yaw);
	}

	/** The seat in the world: the point to walk to, or to mark on the ground. */
	public static Vec3 spot(Vec3 centre, String id, int seat, int seats) {
		Place p = place(id, seat, seats);
		return centre.add(p.x, 0, p.z);
	}

	/** Starts the own emote of a group, facing the centre. startMillis = the common time (System.currentTimeMillis), past or soon. */
	public static void start(String id, int seat, int seats, long startMillis) {
		if (Minecraft.getInstance().player == null) return;
		Emotes.play(id);
		if (!id.equals(Wear.own.emote)) return; // locked or switched off
		float yaw = place(id, seat, seats).yaw;
		turn(Minecraft.getInstance().player, yaw);
		Wear.own.since = System.nanoTime() + (startMillis - System.currentTimeMillis()) * 1_000_000L;
	}

	/** The Minecraft yaw of somebody who looks along (dx, dz). */
	static float facing(double dx, double dz) {
		return (float) Math.toDegrees(Math.atan2(-dx, dz));
	}

	/**
	 * A group emote was just started here: join the one next to you (their clock, face them or their fire), or else turn to the
	 * player in front of you, who can then join you.
	 */
	static void meet(String id) {
		var mc = Minecraft.getInstance();
		var me = mc.player;
		boolean circle = id.startsWith("circle_");
		if (me == null || mc.level == null || !circle && !pair(id)) return;
		Vec3 to = null;
		double best = 4;
		for (var p : mc.level.players()) {
			Outfit o = p == me ? null : Wear.of(p);
			if (o == null || p.distanceTo(me) >= best || !(circle ? o.emote.startsWith("circle_") : o.emote.equals(id))) continue;
			best = p.distanceTo(me);
			float a = (Float.isNaN(o.yaw) ? p.yBodyRot : o.yaw) * Mth.DEG_TO_RAD;
			to = circle ? p.position().add(-Mth.sin(a) * FIRE, 0, Mth.cos(a) * FIRE) : p.position();
			Wear.own.since = o.since;
		}
		if (to == null && !circle) for (var p : mc.level.players()) {
			if (p == me || p.isInvisible() || p.distanceTo(me) >= Math.min(best, 3)) continue;
			Vec3 way = p.position().subtract(me.position()).multiply(1, 0, 1).normalize();
			if (way.dot(Vec3.directionFromRotation(0, me.getYRot())) < 0.5) continue;
			best = p.distanceTo(me);
			to = p.position();
		}
		if (to != null) turn(me, facing(to.x - me.getX(), to.z - me.getZ()));
	}

	/** The own player looks at the one who invited, as soon as the seat is taken. */
	static void faceLead(java.util.UUID lead) {
		var mc = Minecraft.getInstance();
		var p = mc.level == null ? null : mc.level.getPlayerByUUID(lead);
		if (p != null && mc.player != null) turn(mc.player, facing(p.getX() - mc.player.getX(), p.getZ() - mc.player.getZ()));
	}

	/** Others see the body where the player looks, so the player turns too. */
	private static void turn(net.minecraft.client.player.LocalPlayer me, float yaw) {
		Wear.own.yaw = yaw;
		me.setYRot(yaw);
		me.yBodyRot = me.yBodyRotO = yaw;
	}

	static void add() {
		circle("circle_warm", "Warm your hands", (m, v) -> {
			float warm = 0.07f * Mth.sin(v.t * 1.4f), rub = 0.06f * Mth.sin(v.t * 9) * (Mth.sin(v.t * 0.7f) > 0.4f ? 1 : 0);
			m.rightArm.setRotation(-1.25f + warm + rub, -0.18f, 0.05f);
			m.leftArm.setRotation(-1.25f - warm - rub, 0.18f, -0.05f);
			m.head.xRot = 0.2f + 0.05f * Mth.sin(v.t * 0.8f);
			m.head.yRot += 0.25f * Mth.sin(v.t * 0.35f);
		}, null);
		circle("circle_roast", "Roast at the fire", (m, v) -> {
			float eat = bite(v.t);
			m.rightArm.setRotation(Mth.lerp(eat, -1.1f + 0.05f * Mth.sin(v.t * 1.1f), -1.9f), Mth.lerp(eat, -0.05f, -0.45f), 0);
			m.leftArm.setRotation(-0.55f, 0.1f, -0.05f);
			m.head.xRot = 0.2f - 0.15f * eat + 0.12f * eat * Mth.sin(v.t * 8);
		}, "baton");
		circle("circle_talk", "Talk at the fire", (m, v) -> {
			// speaks for a while with the hand, then listens and nods
			float speaks = Mth.clamp(Mth.sin(v.t * 0.55f) * 3, 0, 1);
			m.rightArm.setRotation(Mth.lerp(speaks, -0.6f, -1.15f + 0.25f * Mth.sin(v.t * 4.2f)), Mth.lerp(speaks, -0.1f, -0.25f + 0.2f * Mth.sin(v.t * 2.3f)), 0);
			m.leftArm.setRotation(-0.6f, 0.1f, 0);
			m.head.yRot += 0.6f * Mth.sin(v.t * 0.45f) + 0.2f * Mth.sin(v.t * 1.3f);
			m.head.xRot = 0.08f + (1 - speaks) * 0.12f * Math.max(0, Mth.sin(v.t * 3.1f));
		}, null);
		// pairs: both use the right hand, turned a little inwards so the hands meet in the middle
		Emotes.make("high_five", "High five", "Together", 0, (m, v) -> {
			float t = v.t % 2.4f, up = smooth(t / 0.55f), hit = smooth((t - 0.7f) / 0.2f), down = smooth((t - 1.5f) / 0.7f);
			float x = Mth.lerp(up, 0, -3.0f);
			x = Mth.lerp(hit, x, -2.15f);
			m.rightArm.setRotation(Mth.lerp(down, x, 0), Mth.lerp(down, -0.34f * hit, 0), Mth.lerp(down, 0.15f * up, 0));
			m.head.xRot = -0.25f * up * (1 - down);
		}, (p, v) -> p.translate(0, 0.14f * Math.max(0, Mth.sin(Mth.PI * Mth.clamp((v.t % 2.4f - 0.45f) / 0.6f, 0, 1))), 0), null);
		Emotes.make("fist_bump", "Fist bump", "Together", 0, (m, v) -> {
			float t = v.t % 2.2f, back = smooth(t / 0.45f), hit = smooth((t - 0.65f) / 0.15f), down = smooth((t - 1.3f) / 0.7f);
			float x = Mth.lerp(hit, -0.6f * back, -1.5f);
			m.rightArm.setRotation(Mth.lerp(down, x, 0), -0.34f * hit * (1 - down), 0);
			m.head.xRot = 0.1f * hit * (1 - down);
		}, null, null);
		more();
	}

	private static void more() {
		Emotes.make("handshake", "Handshake", "Together", 0, (m, v) -> {
			float out = smooth(v.t / 0.4f), pump = v.t > 0.5f ? 0.16f * Mth.sin((v.t - 0.5f) * 11) * Math.max(0, Mth.sin((v.t - 0.5f) * 1.6f)) : 0;
			m.rightArm.setRotation((-0.95f + pump) * out, -0.6f * out, 0);
			m.head.xRot = 0.12f * out + 0.5f * pump;
		}, null, null);
		Emotes.make("high_ten", "High ten", "Together", 0, (m, v) -> {
			float t = v.t % 2.4f, up = smooth(t / 0.55f), hit = smooth((t - 0.7f) / 0.2f), down = smooth((t - 1.5f) / 0.7f);
			float x = Mth.lerp(down, Mth.lerp(hit, Mth.lerp(up, 0, -3.0f), -2.15f), 0);
			m.rightArm.setRotation(x, -0.3f * hit * (1 - down), 0.15f * up * (1 - down));
			m.leftArm.setRotation(x, 0.3f * hit * (1 - down), -0.15f * up * (1 - down));
			m.head.xRot = -0.25f * up * (1 - down);
		}, (p, v) -> p.translate(0, 0.14f * Math.max(0, Mth.sin(Mth.PI * Mth.clamp((v.t % 2.4f - 0.45f) / 0.6f, 0, 1))), 0), null);
		Emotes.make("hug", "Hug", "Together", 0, (m, v) -> {
			float open = smooth(v.t / 0.5f), close = smooth((v.t - 0.6f) / 0.5f), pat = v.t > 1.4f ? 0.07f * Mth.sin(v.t * 9) * (Mth.sin(v.t * 1.3f) > 0.5f ? 1 : 0) : 0;
			float spread = 0.7f * open - 0.95f * close; // wide first, then round the other one
			m.rightArm.setRotation(-1.35f * open + pat, spread, 0);
			m.leftArm.setRotation(-1.15f * open, -spread, 0);
			m.head.zRot = 0.22f * close;
			m.head.xRot = 0.1f * close;
		}, (p, v) -> p.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-5 * smooth((v.t - 0.6f) / 0.5f))), null);
	}

	/** Now and then what was roasted goes to the mouth, 0..1. */
	private static float bite(float t) {
		float at = t % 9;
		return at < 6 ? 0 : at < 6.6f ? smooth((at - 6) / 0.6f) : at < 8.2f ? 1 : 1 - smooth((at - 8.2f) / 0.8f);
	}

	private static float smooth(float x) {
		x = Mth.clamp(x, 0, 1);
		return x * x * (3 - 2 * x);
	}

	/** Sitting on the log in front of the one fire, the same place for everybody of the circle. */
	private static void circle(String id, String name, Emotes.Limbs arms, String stick) {
		var e = Emotes.make(id, name, "Together", 0, (m, v) -> {
			Emotes.sit(m, 0.18f);
			arms.set(m, v);
		}, (p, v) -> p.translate(0, 0.33f - 0.70f, 0), (p, out, light, v, o) -> {
			if (o.lead == null) More.fire(p, out, light, v, (float) -FIRE, Float.isNaN(o.yaw) ? 0 : o.yaw); // a guest sits at the fire of the one who invited
			if (stick == null || bite(v.t) > 0.3f) return;
			p.pushPose();
			p.translate(0.32f, 0.74f, -0.85f);
			p.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-78 + 3 * Mth.sin(v.t * 1.1f)));
			Model3d.get(stick).submit(p, out, light, 0, null);
			p.popPose();
		});
		e.camera = 1.3f;
	}
}
