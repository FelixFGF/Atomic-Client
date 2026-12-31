package dev.fgf.look;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.fgf.audio.Beat;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;

import static dev.fgf.look.Emotes.arm;
import static dev.fgf.look.Emotes.at;
import static dev.fgf.look.Emotes.make;
import static dev.fgf.look.Emotes.sit;

/** Second collection of emotes. Same rules as the first: only the picture of the player changes. */
final class More {
	private More() {
	}

	private static float soft(float x) {
		x = Mth.clamp(x, 0, 1);
		return x * x * (3 - 2 * x);
	}

	/** 0..count-1, changes with every beat. */
	private static int step(Emotes.Move v, int count) {
		return (int) Math.floorMod((long) Math.floor(v.pos), (long) count);
	}

	/** Position inside a figure of several beats, 0..1. */
	private static float bar(Emotes.Move v, int beats) {
		return (float) (v.pos / beats - Math.floor(v.pos / beats));
	}

	private static void knees(PlayerModel m, float right, float left) {
		m.rightLeg.xRot = right;
		m.leftLeg.xRot = left;
	}

	/** Lies on the back, k = 0 standing. */
	private static void lie(PoseStack p, float k) {
		p.translate(0, 0.14f * k, -0.9f * k);
		p.mulPose(Axis.XP.rotationDegrees(90 * k));
	}

	static void add() {
		dances();
		stage();
		outside();
		moods();
	}

	private static void dances() {
		String g = "Dances";
		make("arm_wave", "Arm wave", g, 0, (m, v) -> {
			float a = bar(v, 4) * Mth.TWO_PI; // runs from one hand through the shoulders into the other
			arm(m.rightArm, 0.18f * Mth.cos(a), 0, 1.45f + 0.50f * Mth.sin(a));
			arm(m.leftArm, 0.18f * Mth.cos(a + 2.4f), 0, -1.45f - 0.50f * Mth.sin(a + 2.4f));
			m.body.zRot = 0.10f * Mth.sin(a + 1.2f);
			m.head.zRot = 0.20f * Mth.sin(a + 1.2f);
		}, (p, v) -> p.translate(0.06f * v.sway, 0.03f * v.hop, 0), null);
		make("glide", "Glide", g, 0, (m, v) -> {
			boolean right = step(v, 2) == 0; // one foot stands on its toes, the other slides back
			float k = soft(v.frac);
			knees(m, right ? 0.55f * k : -0.38f * (1 - k), right ? -0.38f * (1 - k) : 0.55f * k);
			arm(m.rightArm, 0.45f * v.sway, 0, 0.12f);
			arm(m.leftArm, -0.45f * v.sway, 0, -0.12f);
			m.head.xRot = 0.12f + 0.14f * v.hit;
		}, (p, v) -> p.translate(0, 0, 0.55f * Mth.sin((float) (v.pos * Math.PI / 8))), null);
		make("heel_toe", "Heel and toe", g, 0, (m, v) -> {
			int s = step(v, 4);
			float k = Mth.sin(v.frac * Mth.PI);
			knees(m, s == 0 ? -0.85f * k : s == 1 ? 0.75f * k : 0, s == 2 ? -0.85f * k : s == 3 ? 0.75f * k : 0);
			arm(m.rightArm, 0.25f, 0.55f, 0.85f);
			arm(m.leftArm, 0.25f, -0.55f, -0.85f);
			m.head.zRot = 0.10f * v.sway;
		}, (p, v) -> p.translate(0, 0.10f * v.hop, 0), null);
		make("fist_pump", "Fist pump", g, 0, (m, v) -> {
			arm(m.rightArm, -2.75f + 0.75f * (1 - v.hit), 0, 0.22f);
			arm(m.leftArm, -0.5f, 0.35f, -0.10f);
			m.head.xRot = 0.40f * v.hit - 0.12f;
			knees(m, -0.18f * v.hop, 0.10f * v.hop);
		}, (p, v) -> {
			p.translate(0, 0.16f * v.hop, 0);
			p.mulPose(Axis.YP.rotationDegrees(10 * v.sway));
		}, null);
		make("backspin", "Backspin", g, 0, (m, v) -> {
			float tuck = 0.5f + 0.5f * Mth.sin((float) (v.pos * Math.PI / 2));
			m.rightLeg.setRotation(-1.2f - 0.7f * tuck, 0.35f * (1 - tuck), 0);
			m.leftLeg.setRotation(-1.2f - 0.7f * tuck, -0.35f * (1 - tuck), 0);
			arm(m.rightArm, -0.5f, 0, 0.35f + 0.8f * (1 - tuck));
			arm(m.leftArm, -0.5f, 0, -0.35f - 0.8f * (1 - tuck));
			m.head.xRot = 0.5f;
		}, (p, v) -> {
			float k = v.in(0.6f);
			p.mulPose(Axis.YP.rotationDegrees((float) (v.pos * 180 % 360) * k));
			p.translate(0, 0.14f * k, -1.2f * k);
			p.mulPose(Axis.XP.rotationDegrees(90 * k));
		}, null);
		make("mixer", "Stir it", g, 0, (m, v) -> {
			float a = (float) (v.pos * Math.PI);
			arm(m.rightArm, -1.15f + 0.22f * Mth.sin(a), -0.45f + 0.25f * Mth.cos(a), 0);
			arm(m.leftArm, -1.15f + 0.22f * Mth.sin(a), 0.45f + 0.25f * Mth.cos(a), 0);
			m.body.yRot = 0.16f * Mth.cos(a);
			m.head.yRot = 0.25f * Mth.cos(a);
			knees(m, -0.15f, 0.12f);
		}, (p, v) -> {
			float a = (float) (v.pos * Math.PI);
			p.translate(0.10f * Mth.cos(a), -0.02f + 0.04f * v.hop, 0.08f * Mth.sin(a));
		}, null);
		make("star_jump", "Star jump", g, 0, (m, v) -> {
			float k = step(v, 2) == 0 ? v.hop : 0;
			arm(m.rightArm, 0, 0, 0.15f + 2.2f * k);
			arm(m.leftArm, 0, 0, -0.15f - 2.2f * k);
			m.rightLeg.zRot = 0.75f * k;
			m.leftLeg.zRot = -0.75f * k;
			knees(m, step(v, 2) == 0 ? 0 : -0.25f * v.hop, 0);
		}, (p, v) -> p.translate(0, (step(v, 2) == 0 ? 0.75f : 0.05f) * v.hop, 0), null);
		twerk(g);
	}

	/**
	 * Hands on the knees, bent forward, the rear shakes twice a beat (hips from side to side, a little bounce) and every
	 * second bar the head looks back over the shoulder with a grin. All curves are smooth sines of the beat, so it loops.
	 */
	private static void twerk(String g) {
		final float bend = 0.95f; // the whole figure leans forward over the hips, so legs and arms are turned back against it
		make("twerk", "Twerk", g, 0, (m, v) -> {
			float in = v.in(0.5f), a = (float) (v.pos * Mth.TWO_PI), shake = Mth.sin(a * 2), look = 0.5f - 0.5f * Mth.cos((float) (v.pos / 8 * Mth.TWO_PI)); // a look every 8 beats
			float t = bend * in;
			m.rightLeg.setRotation(t + 0.10f * in + 0.10f * shake, 0, 0.32f * in);
			m.leftLeg.setRotation(t + 0.10f * in - 0.10f * shake, 0, -0.32f * in);
			m.body.yRot = -0.22f * shake * in;
			float knee = 0.10f * Mth.sin(a * 2 + 0.6f);
			arm(m.rightArm, t + 0.25f * in + knee, 0, 0.16f * in);
			arm(m.leftArm, t + 0.25f * in + knee, 0, -0.16f * in);
			m.head.xRot = (t * 0.85f - 0.10f * v.hit) * in;
			m.head.yRot = (0.10f * shake + 0.75f * look) * in;
			m.head.zRot = 0.14f * look * in * Mth.sin(a);
		}, (p, v) -> {
			float in = v.in(0.5f), a = (float) (v.pos * Mth.TWO_PI);
			p.translate(0, -0.14f * in + 0.022f * Mth.sin(a * 4) * in, 0);
			p.translate(0, 0.75f, 0);
			p.mulPose(Axis.YP.rotationDegrees(7 * Mth.sin(a * 2) * in));
			p.mulPose(Axis.XP.rotation(bend * in));
			p.translate(0, -0.75f, 0);
		}, null);
	}

	private static void stage() {
		String g = "Show";
		var drums = make("drums", "Drum solo", g, 0, (m, v) -> {
			sit(m, 0.32f);
			float eight = (float) (v.pos * 2 - Math.floor(v.pos * 2)), up = 4 * eight * (1 - eight);
			boolean fill = step(v, 8) >= 6; // over the toms and to the cymbal
			arm(m.rightArm, -1.05f - 0.55f * up, fill ? -0.15f + 0.6f * v.frac : -0.55f, 0);
			arm(m.leftArm, -1.0f - (fill ? 0.55f * (1 - up) : 0.7f * v.hop), fill ? -0.35f : 0.35f, 0);
			m.rightLeg.xRot = -1.40f - 0.12f * v.hop;
			m.head.xRot = 0.32f * v.hit;
			m.head.zRot = 0.10f * v.sway;
		}, (p, v) -> p.translate(0, 0.545f - 0.70f, 0), (p, out, light, v, o) -> at(p, out, light, v, "drums", 0, 0, -0.62f, 0, 1, (part, q) -> {
			if (part.equals("kick")) q.scale(1 + 0.03f * v.hit, 1 + 0.03f * v.hit, 1);
			else if (part.startsWith("cymbal")) q.mulPose(Axis.ZP.rotationDegrees((step(v, 8) == 0 ? 16 : 5) * v.hit * Mth.sin(v.t * 30)));
			else if (part.equals("hat")) q.translate(0, 0.012f * v.hop, 0);
		}));
		drums.camera = 1.35f;
		var piano = make("piano", "Grand piano", g, 0, (m, v) -> {
			sit(m, 0.14f);
			float run = Mth.sin((float) (v.pos * Math.PI / 4)), a = (float) (v.pos * Mth.TWO_PI);
			arm(m.rightArm, -1.08f + 0.10f * Mth.sin(a * 2), -0.05f + 0.30f * run, 0);
			arm(m.leftArm, -1.08f + 0.10f * Mth.sin(a + 1), 0.05f + 0.22f * run, 0);
			m.head.xRot = 0.22f + 0.12f * v.hit;
			m.head.zRot = 0.09f * v.sway;
			m.body.zRot = 0.03f * v.sway;
		}, (p, v) -> p.translate(0, 0.565f - 0.70f, 0), (p, out, light, v, o) -> {
			at(p, out, light, v, "piano", 0, 0, -1.0f, 0, 1, (part, q) -> {
				if (part.equals("lid")) q.mulPose(Axis.ZP.rotationDegrees(1.2f * v.hit));
			});
			for (int i = 0; i < 5; i++) { // notes rise from the strings
				float k = (v.t * 0.28f + i * 0.2f) % 1;
				at(p, out, light, v, "note", -0.35f + 0.5f * Mth.sin(i * 2.1f + k * 3), 1.15f + 1.5f * k, -1.7f + 0.3f * Mth.cos(i * 1.7f), 40 * Mth.sin(v.t + i), 0.75f * Mth.sin(k * Mth.PI), null);
			}
		});
		piano.camera = 1.6f;
		make("sing", "Sing", g, 0, (m, v) -> {
			boolean big = step(v, 8) >= 4;
			arm(m.rightArm, -1.75f, -0.62f, 0);
			arm(m.leftArm, big ? -2.5f + 0.15f * v.hop : -0.6f, 0, big ? -0.55f + 0.2f * v.sway : -0.25f);
			m.head.xRot = big ? -0.30f : 0.10f * v.hit;
			m.head.zRot = 0.10f * v.sway;
			knees(m, -0.12f, 0.10f + 0.10f * v.hop);
		}, (p, v) -> p.mulPose(Axis.ZP.rotationDegrees(2.5f * v.sway)), (p, out, light, v, o) -> at(p, out, light, v, "mic", 0, 0, -0.62f, 0, 1.04f, null));
		var tramp = make("trampoline", "Trampoline", g, 0, (m, v) -> {
			boolean flip = step(v, 4) == 3;
			float k = flip ? Mth.sin(v.frac * Mth.PI) : 0;
			arm(m.rightArm, -2.6f * v.hop * (1 - k) - 1.0f * k, 0, 0.35f + 0.5f * v.hop);
			arm(m.leftArm, -2.6f * v.hop * (1 - k) - 1.0f * k, 0, -0.35f - 0.5f * v.hop);
			m.rightLeg.setRotation(-1.5f * k, 0, 0.25f * v.hop * (1 - k));
			m.leftLeg.setRotation(-1.5f * k, 0, -0.25f * v.hop * (1 - k));
		}, (p, v) -> {
			p.translate(0, 0.44f - 0.14f * v.hit + 1.45f * v.hop, 0);
			if (step(v, 4) != 3) return;
			p.translate(0, 0.9f, 0); // a somersault around the middle of the body
			p.mulPose(Axis.XP.rotationDegrees(360 * soft(v.frac)));
			p.translate(0, -0.9f, 0);
		}, (p, out, light, v, o) -> at(p, out, light, v, "trampoline", 0, 0, 0, 0, 1, (part, q) -> {
			if (part.equals("mat")) q.translate(0, -0.13f * v.hit, 0);
		}));
		tramp.camera = 1.6f;
		make("weights", "Weight lifting", g, 0, (m, v) -> {
			float k = lift(v);
			arm(m.rightArm, Mth.lerp(k, -1.55f, -3.05f), 0.05f, Mth.lerp(k, 0.20f, 0.32f));
			arm(m.leftArm, Mth.lerp(k, -1.55f, -3.05f), -0.05f, Mth.lerp(k, -0.20f, -0.32f));
			m.rightLeg.zRot = 0.16f;
			m.leftLeg.zRot = -0.16f;
			m.head.xRot = -0.25f * k;
		}, (p, v) -> p.translate(0.008f * Mth.sin(v.t * 40) * lift(v), 0, 0), (p, out, light, v, o) -> {
			float k = lift(v);
			at(p, out, light, v, "weights", 0.008f * Mth.sin(v.t * 40) * k, Mth.lerp(k, 1.32f, 2.02f), Mth.lerp(k, -0.60f, -0.06f), 0, 1, null);
		});
		make("juggle", "Juggle", g, 0, (m, v) -> {
			float a = (float) (v.pos * Mth.TWO_PI);
			arm(m.rightArm, -1.05f - 0.30f * Mth.sin(a), 0, 0.10f);
			arm(m.leftArm, -1.05f + 0.30f * Mth.sin(a), 0, -0.10f);
			m.head.xRot = -0.35f + 0.06f * Mth.sin(a);
		}, null, (p, out, light, v, o) -> {
			String[] files = {"coin", "atom", "note", "snowflake", "atom"};
			for (int i = 0; i < 5; i++) { // each throw takes two and a half beats and lands in the other hand
				double t = v.pos / 2.5 + i / 5.0;
				float k = (float) (t - Math.floor(t));
				int from = Math.floorMod((long) Math.floor(t), 2L) == 0 ? 1 : -1;
				at(p, out, light, v, files[i], Mth.lerp(k, 0.34f, -0.34f) * from, 1.10f + 4 * 1.05f * k * (1 - k), -0.52f, v.t * 300 + i * 72, 0.75f, null);
			}
		});
		make("handstand", "Handstand", g, 0, (m, v) -> {
			float k = v.in(0.7f), kick = 0.35f * v.sway;
			arm(m.rightArm, -3.1f * k, 0, 0.10f);
			arm(m.leftArm, -3.1f * k, 0, -0.10f);
			m.rightLeg.setRotation(0.35f * kick, 0, 0.12f + 0.25f * v.hop);
			m.leftLeg.setRotation(-0.35f * kick, 0, -0.12f - 0.25f * v.hop);
			m.head.xRot = -0.5f * k;
		}, (p, v) -> {
			float k = v.in(0.7f);
			p.translate(0, 1.98f * k, 0);
			p.mulPose(Axis.XP.rotationDegrees(180 * k + 4 * Mth.sin(v.t * 2.2f) * k));
		}, null);
	}

	/** Down for two beats, up for two. */
	private static float lift(Emotes.Move v) {
		float b = bar(v, 8);
		return b < 0.35f ? 0 : b < 0.55f ? soft((b - 0.35f) / 0.2f) : b < 0.88f ? 1 : 1 - soft((b - 0.88f) / 0.12f);
	}

	/** The camp fire with its logs, forward blocks in front (negative). */
	static void fire(PoseStack p, SubmitNodeCollector out, int light, Emotes.Move v, float forward, float turn) {
		at(p, out, light, v, "campfire", 0, 0, forward, -90 + turn, 1, (part, q) -> {
			if (!part.startsWith("flame")) return;
			int i = part.charAt(5);
			q.mulPose(Axis.YP.rotationDegrees(v.t * 60 + i * 40));
			q.mulPose(Axis.ZP.rotationDegrees(5 * Mth.sin(v.t * 7 + i * 2)));
			float f = 1 + 0.16f * Mth.sin(v.t * 13 + i * 1.7f) + 0.10f * Mth.sin(v.t * 23 + i) + 0.25f * Beat.with * v.hit;
			q.scale(1.05f - 0.10f * (f - 1), f, 1.05f - 0.10f * (f - 1));
		});
	}

	private static void outside() {
		String g = "Outside";
		var fire = make("campfire", "Campfire", g, 0, (m, v) -> {
			sit(m, 0.18f);
			float warm = 0.06f * Mth.sin(v.t * 1.3f);
			arm(m.rightArm, -1.25f + warm, -0.10f, 0.05f);
			arm(m.leftArm, -1.25f - warm, 0.10f, -0.05f);
			m.head.xRot = 0.18f + 0.04f * Mth.sin(v.t * 0.8f);
			m.head.yRot += 0.18f * Mth.sin(v.t * 0.4f);
		}, (p, v) -> p.translate(0, 0.33f - 0.70f, 0), (p, out, light, v, o) -> fire(p, out, light, v, -1.30f, 0));
		fire.camera = 1.3f;
		var tele = make("telescope", "Look at the stars", g, 0, (m, v) -> {
			boolean point = bar(v, 16) > 0.7f;
			arm(m.rightArm, -1.35f, -0.35f, 0);
			arm(m.leftArm, point ? -2.35f : 0.25f, point ? 0.2f : -0.5f, -0.15f);
			m.head.xRot = point ? -0.65f : -0.28f;
			knees(m, 0.10f, -0.12f);
		}, (p, v) -> p.mulPose(Axis.XP.rotationDegrees(-7)), (p, out, light, v, o) -> at(p, out, light, v, "telescope", 0, 0, -1.02f, 0, 1.52f, null));
		tele.camera = 1.35f;
		var balloon = make("balloon", "Hot-air balloon", g, 0, (m, v) -> {
			boolean wave = bar(v, 12) > 0.55f;
			arm(m.rightArm, wave ? -2.8f : -0.9f, 0, wave ? 0.3f + 0.4f * Mth.sin(v.t * 8) : 0.35f);
			arm(m.leftArm, -0.9f, 0, -0.35f);
			m.head.yRot += 0.4f * Mth.sin(v.t * 0.35f);
		}, (p, v) -> {
			sky(p, v);
			p.translate(0, 0.16f, 0);
		}, (p, out, light, v, o) -> {
			PlayerLook.shadow(p, out, 1.3f, 0.45f);
			p.pushPose();
			sky(p, v);
			at(p, out, light, v, "balloon", 0, 0, 0, 0, 1, (part, q) -> {
				if (part.startsWith("flame")) q.scale(1, 0.5f + 0.9f * Math.max(0, Mth.sin(v.t * 0.9f)) + 0.12f * Mth.sin(v.t * 25), 1);
			});
			p.popPose();
		});
		balloon.camera = 2.7f;
		var surf = make("surf", "Surf", g, 0, (m, v) -> {
			float a = Mth.sin(v.t * 1.1f);
			m.rightLeg.setRotation(-0.35f, 0, 0.30f);
			m.leftLeg.setRotation(-0.35f, 0, -0.30f);
			arm(m.rightArm, 0, 0, 1.25f + 0.25f * a);
			arm(m.leftArm, 0, 0, -1.25f + 0.25f * a);
			m.head.yRot += 0.9f;
		}, (p, v) -> {
			sea(p, v);
			p.translate(0, 0.10f, 0);
			p.mulPose(Axis.YP.rotationDegrees(65));
		}, (p, out, light, v, o) -> {
			at(p, out, light, v, "wave", 0, -0.02f, 0.55f, 180, 1.25f + 0.05f * Mth.sin(v.t * 1.7f), null);
			p.pushPose();
			sea(p, v);
			at(p, out, light, v, "surfboard", 0, 0, 0, 0, 1.05f, null);
			p.popPose();
		});
		surf.camera = 1.5f;
	}

	private static void sky(PoseStack p, Emotes.Move v) {
		p.translate(0.12f * Mth.sin(v.t * 0.5f), 1.7f * v.in(5) + 0.10f * Mth.sin(v.t * 0.9f), 0);
		p.mulPose(Axis.ZP.rotationDegrees(2.2f * Mth.sin(v.t * 0.7f)));
	}

	private static void sea(PoseStack p, Emotes.Move v) {
		float a = Mth.sin(v.t * 1.1f);
		p.translate(0.35f * a, 0.24f + 0.12f * Mth.sin(v.t * 1.7f), -0.05f);
		p.mulPose(Axis.YP.rotationDegrees(16 * Mth.cos(v.t * 1.1f)));
		p.mulPose(Axis.ZP.rotationDegrees(-11 * a));
		p.mulPose(Axis.XP.rotationDegrees(6 + 5 * Mth.sin(v.t * 1.7f + 1)));
	}

	private static void moods() {
		String g = "Moods";
		make("think", "Think", g, 0, (m, v) -> {
			arm(m.rightArm, -2.05f + 0.05f * Mth.sin(v.t * 5), -0.55f, 0);
			arm(m.leftArm, -0.95f, 0.85f, 0);
			m.head.xRot = 0.10f + 0.10f * Mth.sin(v.t * 0.7f);
			m.head.zRot = 0.12f;
			m.head.yRot += 0.25f * Mth.sin(v.t * 0.45f);
		}, null, null);
		make("shrug", "Shrug", g, 3, (m, v) -> {
			float k = Mth.sin(Math.min(1, v.t / 2.6f) * Mth.PI);
			arm(m.rightArm, -0.65f * k, 0.35f * k, 0.85f * k);
			arm(m.leftArm, -0.65f * k, -0.35f * k, -0.85f * k);
			m.head.zRot = 0.28f * k;
		}, null, null);
		make("facepalm", "Facepalm", g, 4, (m, v) -> {
			float k = soft(v.t * 2.2f);
			arm(m.rightArm, -2.15f * k, -0.62f * k, 0);
			m.head.xRot = 0.45f * k;
			m.head.yRot = 0.14f * Mth.sin(v.t * 5) * soft(v.t - 1);
		}, null, null);
		make("bow", "Bow", g, 3.5f, (m, v) -> {
			float k = Mth.sin(Math.min(1, v.t / 3.2f) * Mth.PI);
			m.body.xRot = 0.85f * k;
			m.head.y += 4.2f * k;
			m.head.xRot = 0.9f * k;
			m.rightArm.y += 3.2f * k;
			m.leftArm.y += 3.2f * k;
			arm(m.rightArm, -0.55f * k, -1.1f * k, 0);
			arm(m.leftArm, 0.75f * k, 0, -0.55f * k);
			m.rightLeg.z += 5.4f * k;
			m.leftLeg.z += 5.4f * k;
		}, (p, v) -> p.translate(0, 0, -0.16f * Mth.sin(Math.min(1, v.t / 3.2f) * Mth.PI)), null);
		make("laugh", "Laugh", g, 5, (m, v) -> {
			float ha = Math.abs(Mth.sin(v.t * 11));
			arm(m.rightArm, -0.75f - 0.10f * ha, -0.85f, 0);
			arm(m.leftArm, -0.75f - 0.10f * ha, 0.85f, 0);
			m.head.xRot = -0.35f + 0.16f * ha;
			m.body.xRot = -0.08f + 0.08f * ha;
		}, (p, v) -> p.translate(0, 0.03f * Math.abs(Mth.sin(v.t * 11)), 0), null);
		make("sleep", "Sleep", g, 0, (m, v) -> {
			float breath = 0.04f * Mth.sin(v.t * 1.4f);
			arm(m.rightArm, -2.75f, 0.55f, 0.15f); // one hand below the head, one on the belly
			arm(m.leftArm, -0.45f - breath, 0.75f, 0);
			knees(m, -0.10f, -0.65f);
			m.head.zRot = 0.10f;
		}, (p, v) -> lie(p, v.in(1.1f)), null);
		make("stretch", "Stretch", g, 6, (m, v) -> {
			float k = soft(v.t) * soft(6 - v.t), side = Mth.sin(v.t * 1.6f);
			arm(m.rightArm, -3.0f * k, 0, 0.16f * k);
			arm(m.leftArm, -3.0f * k, 0, -0.16f * k);
			m.head.xRot = -0.25f * k;
			m.head.zRot = 0.2f * side * k;
		}, (p, v) -> p.mulPose(Axis.ZP.rotationDegrees(9 * Mth.sin(v.t * 1.6f) * soft(v.t) * soft(6 - v.t))), null);
		make("push_ups", "Push-ups", g, 0, (m, v) -> {
			float down = v.hop;
			arm(m.rightArm, -1.42f - 0.10f * down, 0, 0.18f + 0.75f * down);
			arm(m.leftArm, -1.42f - 0.10f * down, 0, -0.18f - 0.75f * down);
			m.head.xRot = -0.75f;
		}, (p, v) -> {
			float k = v.in(0.6f);
			p.translate(0, 0.10f * k, 0.85f * k);
			p.mulPose(Axis.XP.rotationDegrees(-Mth.lerp(v.hop, 69, 83) * k));
		}, null);
		make("jumping_jacks", "Jumping jacks", g, 0, (m, v) -> {
			float k = 0.5f - 0.5f * Mth.cos((float) (v.pos * Math.PI));
			arm(m.rightArm, 0, 0, 0.15f + 2.65f * k);
			arm(m.leftArm, 0, 0, -0.15f - 2.65f * k);
			m.rightLeg.zRot = 0.42f * k;
			m.leftLeg.zRot = -0.42f * k;
		}, (p, v) -> p.translate(0, 0.16f * v.hop, 0), null);
		make("shiver", "Freeze", g, 0, (m, v) -> {
			float s = 0.05f * Mth.sin(v.t * 47);
			arm(m.rightArm, -1.05f + s, -0.85f, 0);
			arm(m.leftArm, -1.05f - s, 0.85f, 0);
			m.head.xRot = 0.25f;
			m.head.yRot = 0.05f * Mth.sin(v.t * 53);
			knees(m, 0.04f * Mth.sin(v.t * 41), 0.04f * Mth.sin(v.t * 44));
		}, (p, v) -> p.translate(0.008f * Mth.sin(v.t * 50), 0, 0), null);
		make("point", "Point", g, 4, (m, v) -> {
			arm(m.rightArm, -1.57f - 0.06f * Mth.sin(v.t * 6), 0, 0);
			arm(m.leftArm, 0.25f, 0, -0.45f);
		}, null, null);
	}
}
