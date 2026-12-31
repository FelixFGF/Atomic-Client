package dev.fgf.look;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The movement clips of {@link Gaits} in the game: tells {@link Body} what a player does and puts its pose onto the model. */
final class Steps {
	/** Where the parts hang on a standing model, in the space of the rig. */
	static final float[][] HOME = {{0, 24, 0}, {0, 24, 0}, {5, 22, 0}, {-5, 22, 0}, {2, 12, 0}, {-2, 12, 0}};
	/** The game draws a sneaking player this much lower at once. */
	private static final float DUCK = 2 / 0.9375f;
	private static final Quaternionf A = new Quaternionf(), B = new Quaternionf();
	private static final Vector3f U = new Vector3f();

	private Steps() {
	}

	private static boolean free(HumanoidModel.ArmPose p) {
		return p == HumanoidModel.ArmPose.EMPTY || p == HumanoidModel.ArmPose.ITEM;
	}

	private static void feed(Body b, AvatarRenderState s, Outfit.Worn w) {
		long now = System.nanoTime();
		b.dt = (now - b.at) / 1e9f;
		b.at = now;
		b.pos = s.walkAnimationPos;
		b.speed = w.speed;
		b.y = s.y;
		b.back = w.back;
		b.sprint = w.sprint;
		b.ground = w.ground || s.isInWater;
		b.sneak = s.isCrouching;
		b.swim = s.isVisuallySwimming;
		b.glide = w.flying;
		b.climb = w.climb;
		b.attack = s.attackTime;
		if (s.attackTime > 0 && s.attackArm != s.mainArm) b.hit = 0; // the clips strike with the main hand
		b.busy = s.isUsingItem || !free(s.rightArmPose) || !free(s.leftArmPose);
		b.off = s.isPassenger || s.isAutoSpinAttack || s.deathTime > 0 || s.pose == Pose.SLEEPING || w.o.motion.chair > 0;
	}

	/** The clips are chosen already. Armor is posed by the same call later in the frame, so the step is done only once. */
	static void pose(PlayerModel m, AvatarRenderState s, Outfit.Worn w) {
		Body b = w.body;
		if (!w.stepped) {
			w.stepped = true;
			feed(b, s, w);
			b.update();
		}
		float up = b.whole * b.shown(), down = b.legs * b.shown();
		if (up + down < 0.001f) return;
		Rig r = b.out;
		boolean left = s.mainArm == HumanoidArm.LEFT;
		for (int i = 0; i < 6; i++) {
			int part = left && i >= Rig.RARM ? i ^ 1 : i; // the clips are made for right-handers
			ModelPart p = part == 0 ? m.head : part == 1 ? m.body : part == 2 ? m.rightArm : part == 3 ? m.leftArm : part == 4 ? m.rightLeg : m.leftLeg;
			boolean arm = i == Rig.RARM || i == Rig.LARM;
			float w0 = i < Rig.RLEG ? up : down, turn = arm ? w0 * b.arms : w0;
			r.turn.mul(r.rot[i], A);
			r.turn.transform(U.set(r.pos[i]).sub(0, 12, 0)).add(r.hips);
			if (left) {
				A.set(A.x, -A.y, -A.z, A.w);
				U.x = -U.x;
			}
			if (s.isCrouching) U.y += DUCK;
			A.set(-A.x, -A.y, A.z, A.w);
			B.rotationZYX(p.zRot, p.yRot, p.xRot);
			if (i == Rig.HEAD) A.mul(B); // looks where the player looks
			if (turn < 0.999f) A.set(B.slerp(A, turn));
			var home = p.getInitialPose();
			p.x = Mth.lerp(w0, p.x, home.x() - U.x + HOME[part][0]);
			p.y = Mth.lerp(w0, p.y, home.y() - U.y + HOME[part][1]);
			p.z = Mth.lerp(w0, p.z, home.z() + U.z - HOME[part][2]);
			// a held item would be squeezed too
			boolean held = arm && !(part == Rig.RARM ? s.rightHandItemState : s.leftHandItemState).isEmpty();
			if (!held) p.yScale = Mth.lerp(turn, p.yScale, r.tall[i]);
			A.getEulerAnglesZYX(U);
			p.setRotation(U.x, U.y, U.z);
		}
	}
}
