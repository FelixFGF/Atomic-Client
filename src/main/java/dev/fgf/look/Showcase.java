package dev.fgf.look;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;

/** The big dances with things of their own. All motion is a formula of the time, so it is smooth and every copy moves alike. */
final class Showcase {
	static final String GROUP = "Featured";

	private Showcase() {
	}

	private static float ease(float x) {
		x = Mth.clamp(x, 0, 1);
		return x * x * (3 - 2 * x);
	}

	/** A round firework: things fly out from one point, sink a little and fade by getting small. age = 0..1 */
	private static void burst(PoseStack p, SubmitNodeCollector out, int light, Emotes.Move v, String model, float x, float y, float z, float age) {
		if (age <= 0 || age >= 1) return;
		float reach = 1.15f * (1 - (1 - age) * (1 - age)), size = 0.34f * (1 - age);
		for (int i = 0; i < 18; i++) {
			float up = 1 - 2 * (i + 0.5f) / 18, ring = Mth.sqrt(1 - up * up), a = i * 2.399963f;
			Emotes.at(p, out, light, v, model, x + Mth.cos(a) * ring * reach, y + up * reach - 0.5f * age * age, z + Mth.sin(a) * ring * reach, age * 260 + i * 20, size, null);
		}
	}

	static void register() {
		Emotes.make("countdown", "Midnight countdown", GROUP, 0, (m, v) -> {
			float t = v.t % 5, jump = ease((t - 3) * 4);
			float count = t < 3 ? ease((t % 1) * 5) : 0; // one finger up on every second
			Emotes.arm(m.rightArm, Mth.lerp(jump, -1.5f - 1.3f * count, -3.0f), 0, 0.15f - 0.65f * jump);
			Emotes.arm(m.leftArm, -3.0f * jump, 0, -0.1f + 0.6f * jump);
			m.head.xRot = -0.35f * jump;
		}, (p, v) -> {
			float t = v.t % 5;
			p.translate(0, t < 3 ? -0.07f * Mth.sin(Mth.PI * (t % 1)) : 0.55f * Math.max(0, Mth.sin((t - 3) * Mth.PI * 1.25f)), 0);
		}, (p, out, light, v, o) -> {
			float t = v.t % 5;
			burst(p, out, light, v, "snowflake", -1.3f, 2.9f, 0.3f, (t - 3.1f) / 1.4f);
			burst(p, out, light, v, "atom", 1.3f, 3.2f, 0.2f, (t - 3.45f) / 1.4f);
			burst(p, out, light, v, "coin", 0, 3.8f, 0.6f, (t - 3.8f) / 1.2f);
		});

		Emotes.make("snowball", "Snowball throw", GROUP, 0, (m, v) -> {
			float t = v.t % 2.6f;
			float wind = ease(t / 0.8f), fling = ease((t - 0.8f) / 0.22f), rest = ease((t - 1.6f) / 0.8f);
			float x = Mth.lerp(rest, Mth.lerp(fling, -3.4f * wind, -0.6f), 0);
			Emotes.arm(m.rightArm, x, 0, 0.15f);
			Emotes.arm(m.leftArm, Mth.lerp(rest, -1.4f * wind + 1.7f * fling, 0), 0, -0.2f);
			m.body.yRot = 0.35f * wind - 0.6f * fling + 0.25f * rest * fling;
			m.rightLeg.xRot = 0.4f * fling * (1 - rest);
			m.leftLeg.xRot = -0.4f * fling * (1 - rest);
		}, null, (p, out, light, v, o) -> {
			float t = v.t % 2.6f, fly = (t - 0.95f) / 0.7f;
			if (t < 0.95f) Emotes.at(p, out, light, v, "snowball", -0.42f, 1.0f + 1.0f * ease(t / 0.8f), 0.2f - 0.3f * ease((t - 0.8f) / 0.15f), 0, 1, null);
			else if (fly < 1) Emotes.at(p, out, light, v, "snowball", -0.35f, 1.9f + 0.8f * fly - 1.9f * fly * fly, -0.3f - 3.6f * fly, fly * 500, 1, null);
			burst(p, out, light, v, "snowflake", -0.35f, 0.8f, -3.9f, (t - 1.65f) / 0.8f);
		});

		Emotes.make("surprise", "Gift surprise", GROUP, 0, (m, v) -> {
			float t = v.t % 5, look = ease(t / 0.8f), joy = ease((t - 2) * 4) * (1 - ease((t - 4.4f) / 0.6f));
			float wave = Mth.sin(t * 11) * 0.25f * joy;
			Emotes.arm(m.rightArm, -1.1f * look * (1 - joy) - 3.0f * joy, -0.25f * (1 - joy), -0.5f * joy + wave);
			Emotes.arm(m.leftArm, -1.1f * look * (1 - joy) - 3.0f * joy, 0.25f * (1 - joy), 0.5f * joy + wave);
			m.head.xRot = 0.45f * look * (1 - joy) - 0.3f * joy;
			m.body.xRot = 0.25f * look * (1 - joy);
		}, (p, v) -> {
			float t = v.t % 5;
			if (t > 2 && t < 4.4f) p.translate(0, 0.45f * Math.abs(Mth.sin((t - 2) * 5.2f)), 0);
		}, (p, out, light, v, o) -> {
			float t = v.t % 5, open = ease((t - 1.9f) * 5) * (1 - ease((t - 4.4f) / 0.6f));
			Emotes.at(p, out, light, v, "present_red", 0, 0, -1.0f, 0, 0.9f, (part, q) -> {
				if (part.equals("lid")) {
					q.translate(0, 1.1f * open, 0.3f * open);
					q.mulPose(Axis.XP.rotationDegrees(70 * open));
				}
			});
			burst(p, out, light, v, "coin", 0, 0.9f, -1.0f, (t - 2.0f) / 1.3f);
			burst(p, out, light, v, "snowflake", 0, 1.2f, -1.0f, (t - 2.5f) / 1.4f);
		});

		Emotes.make("jingle", "Jingle dance", GROUP, 0, (m, v) -> {
			float a = v.t * 4.2f, shake = Mth.sin(v.t * 16) * 0.14f;
			Emotes.arm(m.rightArm, -1.7f - 0.9f * Math.max(0, Mth.sin(a)) + shake, -0.2f, -0.35f);
			Emotes.arm(m.leftArm, -1.7f - 0.9f * Math.max(0, -Mth.sin(a)) - shake, 0.2f, 0.35f);
			m.rightLeg.setRotation(-0.7f * Math.max(0, -Mth.sin(a)), 0, 0.08f);
			m.leftLeg.setRotation(-0.7f * Math.max(0, Mth.sin(a)), 0, -0.08f);
			m.head.zRot = 0.2f * Mth.sin(a);
		}, (p, v) -> {
			p.translate(0.14f * Mth.sin(v.t * 2.1f), 0.11f * Math.abs(Mth.sin(v.t * 4.2f)), 0);
			p.mulPose(Axis.YP.rotationDegrees(30 * Mth.sin(v.t * 1.05f)));
		}, (p, out, light, v, o) -> {
			for (int i = 0; i < 6; i++) {
				float a = v.t * 1.4f + i * Mth.TWO_PI / 6;
				Emotes.at(p, out, light, v, i % 2 == 0 ? "bell" : "snowflake", Mth.cos(a) * 1.15f, 1.15f + 0.45f * Mth.sin(v.t * 2.3f + i * 1.7f), Mth.sin(a) * 1.15f, Mth.sin(v.t * 6 + i) * 30, i % 2 == 0 ? 0.8f : 0.5f, null);
			}
		});

		Emotes.make("starfloat", "Star float", GROUP, 0, (m, v) -> {
			float up = v.in(1.2f);
			Emotes.arm(m.rightArm, -0.3f, 0, (1.25f + 0.2f * Mth.sin(v.t * 1.7f)) * up);
			Emotes.arm(m.leftArm, -0.3f, 0, -(1.25f + 0.2f * Mth.sin(v.t * 1.7f)) * up);
			m.rightLeg.xRot = 0.35f * up;
			m.leftLeg.xRot = -0.1f * up;
			m.head.xRot = -0.4f * up;
		}, (p, v) -> {
			p.translate(0, v.in(1.2f) * (0.85f + 0.14f * Mth.sin(v.t * 1.7f)), 0);
			p.mulPose(Axis.YP.rotationDegrees(v.t * 36));
		}, (p, out, light, v, o) -> {
			for (int i = 0; i < 16; i++) {
				float up = (v.t * 0.22f + i / 16f) % 1, a = i * 2.399963f + v.t * 1.1f, r = 1.25f - 0.6f * up;
				Emotes.at(p, out, light, v, i % 4 == 0 ? "atom" : "snowflake", Mth.cos(a) * r, 0.1f + 3.1f * up, Mth.sin(a) * r, v.t * 90 + i * 40, 0.5f * Mth.sin(Mth.PI * up), null);
			}
		});
	}
}
