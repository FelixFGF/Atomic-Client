package dev.fgf.view;

import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.ui.Anim;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The camera flies to you when you enter a world or server. Only the picture moves, and the first key, click or hit ends it. */
public final class Arrival extends Module {
	private static Arrival self;
	private final Setting.Choice style = choice("style", "Flight", 0, "Spiral from the sky", "Straight down", "Around you", "Past your shoulder");
	private final Setting.Num time = num("time", "Length", 2.6, 0.8, 6, 0.2, " s"), far = num("far", "Distance", 26, 6, 60, 2, " blocks");
	private final Setting.Bool dimensions = bool("dimensions", "Also after a portal", false), respawn = bool("respawn", "Also after respawning", false);
	private Level level;
	private Entity player;
	private long start;
	private float room, gone;

	public Arrival() {
		super("arrival", "Join animation", Category.GENERAL, Cost.NONE, Risk.CAMERA, true, "The camera flies to you when you enter a world or server. Any key, click or hit ends it at once, so it never costs you a fight.");
		self = this;
		group("Camera");
	}

	@Override
	public void tick() {
		var mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) {
			level = null;
			player = null;
			start = 0;
			return;
		}
		boolean first = player == null, portal = !first && mc.level != level, back = !first && !portal && mc.player != player;
		level = mc.level;
		player = mc.player;
		if (on() && Anim.enabled && (first || portal && dimensions.v || back && respawn.v)) {
			start = -1; // begins with the first picture without a screen
			gone = 0;
		}
	}

	/** Position beside the eyes, yaw, pitch. Null when nothing flies. */
	public static float[] view(Entity e, float partial) {
		Arrival a = self;
		var mc = Minecraft.getInstance();
		if (a == null || a.start == 0 || e != mc.player) return null;
		if (!a.on() || !mc.options.getCameraType().isFirstPerson()) {
			a.start = 0;
			return null;
		}
		long now = System.nanoTime();
		if (a.start < 0) {
			if (mc.screen != null) return a.at(e, partial, 0);
			a.start = now;
			Vec3 eye = e.getEyePosition(partial), up = eye.add(0, a.far.v, 0);
			var hit = e.level().clip(new ClipContext(eye, up, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, e));
			a.room = hit.getType() == HitResult.Type.MISS ? a.far.f() : Math.max(0, (float) (hit.getLocation().y - eye.y) - 0.6f);
		}
		var o = mc.options;
		boolean busy = o.keyUp.isDown() || o.keyDown.isDown() || o.keyLeft.isDown() || o.keyRight.isDown() || o.keyJump.isDown() || o.keyShift.isDown() || o.keyAttack.isDown() || o.keyUse.isDown() || mc.screen != null || mc.player.hurtTime > 0;
		if (busy || a.room < 3) {
			a.start = 0; // at once, no blend: the fight comes first
			return null;
		}
		float t = (now - a.start) / 1e9f / a.time.f();
		if (t >= 1) {
			a.start = 0;
			return null;
		}
		return a.at(e, partial, t);
	}

	/** Plays the flight once more. */
	public static void again() {
		if (self.player != null) self.start = -1;
	}

	public static boolean flying() {
		return self != null && self.start != 0;
	}

	private float[] at(Entity e, float partial, float t) {
		float left = 1 - t * t * t * (t * (t * 6 - 15) + 10), yaw = e.getViewYRot(partial), pitch = e.getViewXRot(partial), r = room == 0 ? far.f() : room;
		float turn, back, high;
		switch (style.v) {
			case 0 -> {
				turn = 200 * left;
				back = r * 0.55f * Mth.sin(left * Mth.HALF_PI) * (0.35f + 0.65f * left);
				high = r * left;
			}
			case 1 -> {
				turn = 25 * left;
				back = 0.02f * r * left;
				high = r * left;
			}
			case 2 -> {
				turn = 330 * left;
				back = Math.min(5, r) * Math.min(1, left * 2.2f);
				high = Math.min(1.8f, r) * Math.min(1, left * 2.2f);
			}
			default -> {
				turn = -38 * left;
				back = Math.min(9, r) * left;
				high = Math.min(3, r) * left;
			}
		}
		float a = (yaw + turn) * Mth.DEG_TO_RAD, dx = Mth.sin(a) * back, dz = -Mth.cos(a) * back;
		// look at the head, then along the view of the player
		float flat = Math.max(0.001f, back), look = (float) Math.toDegrees(Math.atan2(high, flat)), mix = Mth.clamp(left * 5, 0, 1);
		mix = mix * mix * (3 - 2 * mix);
		return new float[]{dx, high, dz, yaw + turn, Mth.lerp(mix, pitch, look), left > 0.06f ? 1 : 0};
	}
}
