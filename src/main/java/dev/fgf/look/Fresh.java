package dev.fgf.look;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

import static dev.fgf.look.Steps.HOME;

/** The emotes of {@link Moves} in the game: puts what {@link Rig} works out onto the player model, and things into the hands. */
final class Fresh {
	/** How long an emote that was stopped blends back to the normal pose. */
	static final float OUT = 0.25f;
	/** One pixel of the player model in blocks. */
	private static final float PX = 0.9375f / 16;
	private static final Map<String, Prop> PROPS = new HashMap<>();
	private static final Rig RIG = new Rig(), OTHER = new Rig();
	private static final Quaternionf A = new Quaternionf(), B = new Quaternionf();
	private static final Vector3f U = new Vector3f(), V = new Vector3f(), W = new Vector3f();

	/** Draws what the hands hold. x is the time in the unit of the emote, inside its loop. The stack stands on the ground. */
	interface Prop {
		void draw(PoseStack p, SubmitNodeCollector out, int light, Keyed e, float x, Emotes.Move v);
	}

	private Fresh() {
	}

	static void add() {
		props();
		for (Moves.Spec s : Moves.ALL) Emotes.ALL.add(new Keyed(s));
	}

	static final class Keyed extends Emotes.Emote {
		final Keys keys;
		private final Prop prop;

		Keyed(Moves.Spec s) {
			super(s.id(), s.name(), s.group().equals("Dance") ? "Dances" : s.group()); // one heading for old and new dances
			keys = s.keys();
			prop = PROPS.get(s.id());
			rarity = s.rarity();
			free = s.free();
		}

		private double time(Emotes.Move v) {
			return keys.beats ? v.pos : v.t;
		}

		/** Blends from the pose the game gave the model, so starting and stopping never jump. */
		@Override
		void pose(PlayerModel m, Emotes.Move v) {
			Rig r = RIG.pose(keys, time(v));
			float w = v.in(OUT) * v.out;
			for (int i = 0; i < 6; i++) {
				ModelPart p = PlayerLook.LIMBS[i];
				var home = p.getInitialPose();
				A.set(-r.rot[i].x, -r.rot[i].y, r.rot[i].z, r.rot[i].w);
				float sx = PlayerLook.SAVED[i * 3], sy = PlayerLook.SAVED[i * 3 + 1], sz = PlayerLook.SAVED[i * 3 + 2];
				if (i == Rig.HEAD) {
					// the head still follows the mouse a little, unless a hand is at the face
					r.rot[i].transform(U.set(0, 4, 0)).add(r.pos[i]);
					float near = Math.min(U.distance(r.hand[0]), U.distance(r.hand[1])), look = 0.5f * Mth.clamp((near - 8) / 3, 0, 1) * (1 - r.c[Keys.FLOOR]);
					A.mul(B.rotationZYX(0, sy * look, sx * look));
				}
				if (w < 1) A.set(B.rotationZYX(sz, sy, sx).slerp(A, w));
				A.getEulerAnglesZYX(U);
				p.setRotation(U.x, U.y, U.z);
				p.x = Mth.lerp(w, p.x, home.x() - r.pos[i].x + HOME[i][0]);
				p.y = Mth.lerp(w, p.y, home.y() - r.pos[i].y + HOME[i][1]);
				p.z = Mth.lerp(w, p.z, home.z() + r.pos[i].z - HOME[i][2]);
				p.yScale = Mth.lerp(w, p.yScale, r.tall[i]);
			}
		}

		@Override
		void root(PoseStack p, Emotes.Move v, Outfit o) {
			Rig r = RIG.pose(keys, time(v));
			float w = v.in(OUT) * v.out;
			p.translate(r.hips.x * PX * w, Mth.lerp(w, 12, r.hips.y) * PX, r.hips.z * PX * w);
			p.mulPose(A.identity().slerp(r.turn, w));
			p.translate(0, -12 * PX, 0);
		}

		@Override
		void props(PoseStack p, SubmitNodeCollector out, int light, Emotes.Move v, Outfit o) {
			if (prop == null) return;
			double t = time(v);
			RIG.pose(keys, t);
			prop.draw(p, out, light, this, (float) (t - Math.floor(t / keys.len) * keys.len), v);
		}
	}

	// ---- things in the hands ----

	/** A hand on the stage, in blocks: x right, y up, -z forward. */
	private static Vector3f hand(Rig r, int side, Vector3f to) {
		return r.turn.transform(to.set(r.hand[side]).sub(0, 12, 0)).add(r.hips).mul(PX);
	}

	/** Turns the stack so that +y of a model points along the arm, tilted up from it by some degrees. */
	private static void along(PoseStack p, Rig r, int side, float tilt) {
		p.mulPose(A.set(r.turn).mul(r.rot[Rig.RARM + side]).rotateX(Mth.PI + tilt * Mth.DEG_TO_RAD));
	}

	private static void model(PoseStack p, SubmitNodeCollector out, int light, String file, float size) {
		if (size <= 0.01f) return;
		p.scale(size, size, size);
		Model3d.get(file).submit(p, out, light, 0, null);
	}

	private static float soft(float x) {
		x = Mth.clamp(x, 0, 1);
		return x * x * (3 - 2 * x);
	}

	private static void held(PoseStack p, SubmitNodeCollector out, int light, String file, float tilt, float size) {
		hand(RIG, 0, U);
		p.pushPose();
		p.translate(U.x, U.y, U.z);
		along(p, RIG, 0, tilt);
		model(p, out, light, file, size);
		p.popPose();
	}

	private static void props() {
		PROPS.put("blade_flourish", (p, out, light, e, x, v) -> held(p, out, light, "blade_frost", 38, 0.9f * v.in(0.4f)));
		PROPS.put("conductor", (p, out, light, e, x, v) -> held(p, out, light, "baton", 24, 1.15f * v.in(0.4f)));
		PROPS.put("mic_drop", Fresh::mic);
		PROPS.put("juggle_balls", Fresh::balls);
		PROPS.put("tea_break", Fresh::tea);
		PROPS.put("umbrella_walk", Fresh::umbrella);
		PROPS.put("electron_orbit", Fresh::atoms);
	}

	private static void mic(PoseStack p, SubmitNodeCollector out, int light, Keyed e, float x, Emotes.Move v) {
		float drop = 2.6f;
		if (x < drop || x > 5.0f) { // a new one comes from behind the back
			held(p, out, light, "hand_mic", 62, 0.95f * v.in(0.3f) * (x > drop ? soft((x - 5) / 0.12f) : 1));
			return;
		}
		// falls, bounces twice, rolls a little and lies there
		hand(OTHER.pose(e.keys, drop), 0, U);
		float f = x - drop, floor = 0.06f, down = Mth.sqrt(2 * (U.y - floor) / 14), y, roll;
		if (f < down) y = U.y - 7 * f * f;
		else {
			float g = f - down, one = 0.34f, two = 0.18f;
			y = floor + (g < one ? 0.9f * g * (one - g) / one * 1.6f : g < one + two ? 0.5f * (g - one) * (one + two - g) / two : 0);
		}
		roll = Math.min(1, f / (down + 0.34f));
		p.pushPose();
		p.translate(U.x + 0.16f * soft(f / 1.4f), y, U.z - 0.10f * soft(f / 1.2f));
		p.mulPose(Axis.YP.rotationDegrees(-50 - 60 * soft(f / 1.4f)));
		p.mulPose(Axis.XP.rotationDegrees(-90 * roll));
		model(p, out, light, "hand_mic", 0.95f * (1 - soft((x - 4.5f) / 0.4f)));
		p.popPose();
	}

	/** Every 0.4 s a hand throws, right and left in turn. A ball flies 0.8 s, then the other hand carries it for 0.4 s. */
	private static void balls(PoseStack p, SubmitNodeCollector out, int light, Keyed e, float x, Emotes.Move v) {
		for (int i = 0; i < 3; i++) {
			int n = Math.floorDiv((int) Math.floor(x / 0.4f) - i, 3) * 3 + i; // its last throw
			float since = x - 0.4f * n;
			int side = n & 1;
			if (since < 0.8f) {
				hand(OTHER.pose(e.keys, 0.4 * n), side, U);
				hand(OTHER.pose(e.keys, 0.4 * n + 0.8), 1 - side, V);
				float s = since / 0.8f;
				U.lerp(V, s).add(0, 3.1f * s * (1 - s), 0);
			} else hand(RIG, 1 - side, U);
			p.pushPose();
			p.translate(U.x, U.y + 0.15f, U.z);
			p.mulPose(Axis.XP.rotationDegrees(v.t * 200 + i * 90));
			model(p, out, light, i == 1 ? "snowball" : "ornament", (i == 1 ? 1.2f : 0.5f) * v.in(0.4f));
			p.popPose();
		}
	}

	private static void tea(PoseStack p, SubmitNodeCollector out, int light, Keyed e, float x, Emotes.Move v) {
		float k = 1.15f * v.in(0.4f);
		hand(RIG, 1, U);
		p.pushPose();
		p.translate(U.x, U.y + 0.14f, U.z);
		model(p, out, light, "saucer", k);
		p.popPose();
		hand(RIG, 0, U);
		p.pushPose();
		p.translate(U.x - 0.17f, U.y + 0.10f, U.z - 0.02f);
		// tips towards the mouth while drinking
		p.mulPose(Axis.XP.rotationDegrees(42 * soft((x - 2.9f) / 0.7f) * (1 - soft((x - 4.1f) / 0.5f))));
		model(p, out, light, "teacup", k);
		p.popPose();
	}

	private static void umbrella(PoseStack p, SubmitNodeCollector out, int light, Keyed e, float x, Emotes.Move v) {
		hand(RIG, 0, U);
		p.pushPose();
		p.translate(U.x, U.y, U.z);
		float hop = RIG.c[Keys.AIR] / 3.4f, look = soft((x - 2.7f) / 0.5f) * (1 - soft((x - 4.1f) / 0.6f));
		p.mulPose(Axis.XP.rotationDegrees(13 + 4 * Mth.sin(x * Mth.TWO_PI) + 9 * hop));
		p.mulPose(Axis.ZP.rotationDegrees(9 - 20 * look));
		p.mulPose(Axis.YP.rotationDegrees(x * 45 + 360 * soft((x - 6.6f) / 1.3f))); // one whole turn in the loop and one more in the hop
		model(p, out, light, "umbrella", v.in(0.4f));
		p.popPose();
	}

	/** One atom between the hands, three around the body while it floats. */
	private static void atoms(PoseStack p, SubmitNodeCollector out, int light, Keyed e, float x, Emotes.Move v) {
		float wide = soft((x - 6.9f) / 1.4f) * (1 - soft((x - 12.7f) / 1.2f)), charge = soft(x / 6.8f) * (1 - soft((x - 14) / 2));
		hand(RIG, 0, U).add(hand(RIG, 1, V)).mul(0.5f);
		for (int i = 0; i < 3; i++) {
			if (i > 0 && wide <= 0.01f) break;
			float a = Mth.TWO_PI * x / 2, tilt = (i * 120) * Mth.DEG_TO_RAD;
			W.set(Mth.cos(a), 0, Mth.sin(a)).rotateZ(1.05f).rotateY(tilt).mul(1.12f).add(0, 0.95f + RIG.c[Keys.AIR] * PX, 0);
			V.set(U).lerp(W, wide);
			p.pushPose();
			p.translate(V.x, V.y, V.z);
			p.mulPose(Axis.YP.rotationDegrees(x * 90 + i * 40));
			model(p, out, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, "atom", v.in(0.4f) * (i > 0 ? wide : 1) * Mth.lerp(wide, 0.34f + 0.26f * charge, 0.62f) * (1 + 0.14f * v.hit));
			p.popPose();
		}
	}
}
