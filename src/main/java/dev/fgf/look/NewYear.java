package dev.fgf.look;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.fgf.render.Air;
import dev.fgf.render.Fireworks;
import dev.fgf.ui.Theme;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** Three emotes for New Year. Everybody with the client sees them. The poses are formulas of time, so all copies move alike. */
public final class NewYear {
	/** Places where light flies off in this frame: x, y, z relative to the camera, kind, seed. Written while players are drawn. */
	private static final float[] SPARKS = new float[64 * 5];
	private static int sparks;
	private static final Vector3f P = new Vector3f(), Q = new Vector3f();
	private static final int SPARKLER = 0, JET = 1, FOAM = 2, CONFETTI = 3;

	private NewYear() {
	}

	/** The three emotes of the scene; the game adds them at start, a test adds them by hand. */
	public static void emotes() {
		if (Emotes.get("sparklers") != null) return;
		Emotes.ALL.add(new Sparklers());
		Emotes.ALL.add(new Bottle());
		Emotes.ALL.add(new Rocket());
	}

	public static void register() {
		emotes();
		WorldRenderEvents.START_MAIN.register(ctx -> sparks = 0);
		Air.add((normal, glow, partial) -> {
			for (int i = 0; i < sparks; i++) spray(normal, glow, i * 5);
			sparks = 0;
		});
	}

	private static float rnd(int i, int k) {
		float f = Mth.sin(i * 12.9898f + k * 78.233f) * 43758.547f;
		return f - Mth.floor(f);
	}

	private static void emit(PoseStack p, float x, float y, float z, int kind, float seed) {
		if (sparks >= 64) return;
		p.last().pose().transformPosition(x, y, z, P);
		int o = sparks++ * 5;
		SPARKS[o] = P.x;
		SPARKS[o + 1] = P.y;
		SPARKS[o + 2] = P.z;
		SPARKS[o + 3] = kind;
		SPARKS[o + 4] = seed;
	}

	private static void spray(Air normal, Air glow, int o) {
		float x = SPARKS[o], y = SPARKS[o + 1], z = SPARKS[o + 2], seed = SPARKS[o + 4], now = System.nanoTime() / 1_000_000 % 1_000_000 / 1000f;
		int kind = (int) SPARKS[o + 3], n = kind == SPARKLER ? 46 : kind == JET ? 60 : 70;
		if (kind == SPARKLER) {
			glow.billboard(x, y, z, 0.42f, 0, Theme.alpha(0xFFFFC98A, 0.35f), Air.DOT);
			glow.billboard(x, y, z, 0.11f + 0.03f * Mth.sin(now * 61), 0, 0xFFFFF3DC, Air.DOT + 0.95f);
		}
		for (int i = 0; i < n; i++) {
			float rate = kind == SPARKLER ? 2.6f + rnd(i, 1) * 2 : kind == JET ? 1.7f : 0.8f + rnd(i, 1) * 0.5f, a = now * rate + rnd(i, 2), turn = Mth.floor(a), f = a - turn;
			int k = i + (int) turn % 97 * 131 + (int) (seed * 17);
			float az = rnd(k, 3) * Mth.TWO_PI, h = rnd(k, 4) * 2 - 1, r = Mth.sqrt(1 - h * h), dx = Mth.cos(az) * r, dy = h, dz = Mth.sin(az) * r;
			if (kind == SPARKLER) {
				float go = (0.25f + 0.55f * rnd(k, 5)) * (1 - (1 - f) * (1 - f)), tail = go * 0.62f, fall = 0.18f * f * f;
				Fireworks.streak(glow, x + dx * go, y + dy * go - fall, z + dz * go, x + dx * tail, y + dy * tail - fall * 0.6f, z + dz * tail, 0.009f, 0.002f, Theme.alpha(0xFFFFE8B8, 1 - f), Theme.alpha(0xFFFF9440, 0));
				if (i % 4 == 0 && f > 0.6f) glow.billboard(x + dx * go, y + dy * go - fall, z + dz * go, 0.03f, 0, Theme.alpha(0xFFFFFFFF, (1 - f) * 2), Air.DOT + 0.9f);
			} else if (kind == JET) { // falls behind the rocket
				float go = f * 1.5f, wide = 0.05f + f * 0.42f, sx = x + dx * wide, sy = y + dy * wide - go * go * 0.35f - f * 0.25f, sz = z + dz * wide;
				glow.billboard(sx, sy, sz, 0.05f * (1 - f) + 0.012f, 0, Theme.alpha(Theme.mix(0xFFFFF0C8, 0xFFFF5A2A, f), 1 - f), Air.DOT + 0.7f);
			} else if (kind == FOAM) {
				float up = f * 3.4f - f * f * 4.2f, wide = (0.12f + 0.75f * rnd(k, 5)) * f;
				normal.billboard(x + dx * wide, y + up, z + dz * wide, 0.035f + 0.05f * f, 0, Theme.alpha(0xFFFFF6E2, 0.85f * (1 - f * f)), Air.DOT + 0.9f);
			} else { // paper pieces that flutter down
				float up = 2.2f * (1 - (float) Math.exp(-3 * f)) - 3.1f * f * f, wide = (0.4f + 1.4f * rnd(k, 5)) * (1 - (float) Math.exp(-2.5 * f)), spin = f * (9 + 8 * rnd(k, 6));
				int c = switch (k % 5) {
					case 0 -> 0xFFFFC65C;
					case 1 -> 0xFFFF6B5E;
					case 2 -> 0xFF6EE7FF;
					case 3 -> 0xFF9B8CFF;
					default -> 0xFFF6F2E8;
				};
				float s = 0.04f, cx = Mth.cos(spin) * s, sy = Mth.sin(spin) * s;
				normal.sprite(x + dx * wide, y + up, z + dz * wide, cx, sy, 0.3f * s, -sy * 0.3f, cx * 0.4f, s, Theme.alpha(c, Math.min(1, (1 - f) * 4)), Air.SOLID);
			}
		}
	}

	/** Hand in the space of the feet (right = x, front = -z) for an arm turned by xRot and then zRot. */
	private static Vector3f hand(boolean right, float x, float z, float reach) {
		float side = right ? 0.31f : -0.31f;
		return Q.set(side + Mth.sin(z) * Mth.cos(x) * reach, 1.3f - Mth.cos(z) * Mth.cos(x) * reach, Mth.sin(x) * reach);
	}

	private static void item(PoseStack p, SubmitNodeCollector out, int light, Vector3f at, float tiltX, float tiltZ, String model) {
		p.pushPose();
		p.translate(at.x, at.y, at.z);
		p.mulPose(Axis.ZP.rotation(tiltZ));
		p.mulPose(Axis.XP.rotation(tiltX));
		Model3d.get(model).submit(p, out, light, 0, null);
		p.popPose();
	}

	/** Two sparklers write loops of light into the air. */
	private static final class Sparklers extends Emotes.Emote {
		Sparklers() {
			super("sparklers", "Sparklers", "New Year");
			camera = 1.15f;
		}

		private static float x(boolean right, float t) {
			return -2.25f + 0.62f * Mth.sin(t * 5.2f + (right ? 0 : 1.6f));
		}

		private static float z(boolean right, float t) {
			float a = 0.42f + 0.62f * Mth.sin(t * 2.6f + (right ? 0 : 1.6f));
			return right ? -a : a;
		}

		private static float bob(float t) {
			return 0.05f * Math.abs(Mth.sin(t * 5.2f));
		}

		@Override
		void pose(PlayerModel m, Emotes.Move v) {
			float t = v.t;
			m.rightArm.setRotation(x(true, t), 0, z(true, t));
			m.leftArm.setRotation(x(false, t), 0, z(false, t));
			m.rightLeg.setRotation(0.32f * Mth.sin(t * 5.2f), 0, 0.08f);
			m.leftLeg.setRotation(-0.32f * Mth.sin(t * 5.2f), 0, -0.08f);
			m.head.setRotation(-0.28f + 0.08f * Mth.sin(t * 5.2f), 0.35f * Mth.sin(t * 1.3f), 0.08f * Mth.sin(t * 2.6f));
		}

		@Override
		void root(PoseStack p, Emotes.Move v, Outfit o) {
			p.translate(0, bob(v.t), 0);
		}

		@Override
		void props(PoseStack base, SubmitNodeCollector out, int light, Emotes.Move v, Outfit o) {
			base.pushPose();
			base.translate(0, bob(v.t), 0);
			for (int i = 0; i < 2; i++) {
				boolean right = i == 0;
				float x = x(right, v.t), z = z(right, v.t);
				Vector3f h = hand(right, x, z, 0.66f);
				float hx = h.x, hy = h.y, hz = h.z;
				// the wire goes on in the direction of the arm, turned a little to the front
				item(base, out, light, h, x + Mth.PI - 0.5f, z, "sparkler");
				Vector3f d = hand(right, x - 0.5f, z, 1);
				float dx = d.x - (right ? 0.31f : -0.31f), dy = d.y - 1.3f, dz = d.z;
				emit(base, hx + dx * 0.65f, hy + dy * 0.65f, hz + dz * 0.65f, SPARKLER, i * 7 + 1);
			}
			base.popPose();
		}
	}

	/** Shakes a bottle, the cork flies, foam and paper rain. Starts again after seven seconds. */
	private static final class Bottle extends Emotes.Emote {
		private static final float LOOP = 7, POP = 2.1f;

		Bottle() {
			super("bottle", "Cork pop", "New Year");
			camera = 1.1f;
		}

		private static float x(float t) {
			if (t < POP - 0.35f) return -1.25f + 0.22f * Mth.sin(t * 34) * Math.min(1, t * 2);
			float k = Math.min(1, (t - POP + 0.35f) / 0.3f);
			return Mth.lerp(k * k * (3 - 2 * k), -1.25f, t < LOOP - 0.6f ? -2.35f - 0.10f * (float) Math.exp(-(t - POP) * 5) : -2.35f + (t - LOOP + 0.6f) / 0.6f * 1.1f);
		}

		@Override
		void pose(PlayerModel m, Emotes.Move v) {
			float t = v.t % LOOP, x = x(t);
			m.rightArm.setRotation(x, 0, -0.38f);
			boolean open = t > POP && t < LOOP - 0.6f;
			if (open) m.leftArm.setRotation(-2.7f + 0.25f * Mth.sin(t * 11), 0, -0.35f + 0.2f * Mth.sin(t * 5.5f));
			else m.leftArm.setRotation(x, 0, 0.38f);
			m.head.setRotation(open ? -0.45f : 0.18f, open ? 0.15f * Mth.sin(t * 5) : 0, 0);
			float step = open ? 0.35f * Mth.sin(t * 11) : 0;
			m.rightLeg.setRotation(step, 0, 0.07f);
			m.leftLeg.setRotation(-step, 0, -0.07f);
		}

		private static float bob(float t) {
			return t > POP && t < LOOP - 0.6f ? 0.13f * Math.abs(Mth.sin(t * 5.5f)) : 0;
		}

		@Override
		void root(PoseStack p, Emotes.Move v, Outfit o) {
			p.translate(0, bob(v.t % LOOP), 0);
		}

		@Override
		void props(PoseStack base, SubmitNodeCollector out, int light, Emotes.Move v, Outfit o) {
			float t = v.t % LOOP, x = x(t);
			base.pushPose();
			base.translate(0, bob(t), 0);
			Vector3f h = hand(true, x, -0.38f, 0.68f);
			float hx = h.x * 0.55f, hy = h.y + 0.05f, hz = h.z, tilt = t > POP ? -0.25f : -0.12f;
			item(base, out, light, h.set(hx, hy, hz), tilt, 0, "bottle");
			float top = hy + 0.33f * Mth.cos(tilt), front = hz + 0.33f * Mth.sin(tilt), since = t - POP;
			if (since < 0) item(base, out, light, h.set(hx, top + 0.01f, front), tilt, 0, "cork");
			else {
				if (since < 1.6f) item(base, out, light, h.set(hx, top + since * 6 - since * since * 4.4f, front - since * 1.5f), since * 16, since * 7, "cork");
				if (since < 2.6f) emit(base, hx, top, front, FOAM, 3);
				if (since < 4.2f) emit(base, hx, top + 0.4f, front, CONFETTI, 11 + (int) (v.t / LOOP));
				if (since < 0.16f && o.motion != null) once(base, hx, top, front);
			}
			base.popPose();
		}

		private static long heard;

		private static void once(PoseStack base, float x, float y, float z) {
			long now = System.nanoTime();
			if (now - heard < 1_000_000_000L) return;
			heard = now;
			var cam = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().position();
			base.last().pose().transformPosition(x, y, z, P);
			if (P.length() > 40) return;
			net.minecraft.client.Minecraft.getInstance().getSoundManager().play(new net.minecraft.client.resources.sounds.SimpleSoundInstance(net.minecraft.sounds.SoundEvents.CHICKEN_EGG, net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 0.7f,
					net.minecraft.util.RandomSource.create(), cam.x + P.x, cam.y + P.y, cam.z + P.z));
		}
	}

	/** Rides a firework rocket that hovers, bucks and rolls once in a while. */
	private static final class Rocket extends Emotes.Emote {
		Rocket() {
			super("rocket_ride", "Rocket ride", "New Year");
			camera = 1.6f;
		}

		private static void ride(PoseStack p, float t) {
			float up = Math.min(1, t / 1.4f);
			up = up * up * (3 - 2 * up);
			float loop = t % 8, roll = loop > 5 && loop < 6.2f ? (loop - 5) / 1.2f : 0;
			roll = roll * roll * (3 - 2 * roll) * Mth.TWO_PI;
			float high = 0.45f + up * (0.75f + 0.22f * Mth.sin(t * 1.9f));
			p.translate(0.25f * up * Mth.sin(t * 1.1f), high, 0);
			p.translate(0, 0.6f, 0); // rolls around the rider, not around the feet
			p.mulPose(Axis.ZP.rotation(roll + 0.16f * up * Mth.sin(t * 1.1f + 0.6f)));
			p.mulPose(Axis.XP.rotation(up * (0.16f + 0.13f * Mth.sin(t * 1.9f + 1)) + 0.012f * Mth.sin(t * 47)));
			p.translate(0, -0.6f, 0);
		}

		@Override
		void pose(PlayerModel m, Emotes.Move v) {
			float s = Mth.sin(v.t * 1.9f);
			m.rightArm.setRotation(-1.02f + 0.06f * s, -0.12f, 0);
			boolean cheer = v.t % 8 > 2.4f && v.t % 8 < 4.6f;
			if (cheer) m.leftArm.setRotation(-2.8f + 0.25f * Mth.sin(v.t * 12), 0, -0.3f);
			else m.leftArm.setRotation(-1.02f + 0.06f * s, 0.12f, 0);
			m.rightLeg.setRotation(-0.75f, 0.45f, 0.38f);
			m.leftLeg.setRotation(-0.75f, -0.45f, -0.38f);
			m.head.setRotation(-0.12f, 0.12f * Mth.sin(v.t * 1.1f), 0);
		}

		@Override
		void root(PoseStack p, Emotes.Move v, Outfit o) {
			ride(p, v.t);
			p.translate(0, -0.42f, 0); // hips on the saddle
		}

		@Override
		void props(PoseStack base, SubmitNodeCollector out, int light, Emotes.Move v, Outfit o) {
			base.pushPose();
			ride(base, v.t);
			Model3d.get("rocket").submit(base, out, light, 0, null);
			emit(base, 0, 0, 1.1f, JET, 5);
			emit(base, 0, 0, 1.2f, SPARKLER, 9);
			base.popPose();
		}
	}
}
