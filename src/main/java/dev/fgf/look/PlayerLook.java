package dev.fgf.look;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.fgf.FgfClient;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.item.ItemStack;

/** Draws outfit and emotes on player models. Called from two small mixins and as a normal render layer. */
public final class PlayerLook extends RenderLayer<AvatarRenderState, PlayerModel> {
	static final ModelPart[] LIMBS = new ModelPart[6];
	/** What the game had set before an emote. */
	static final float[] SAVED = new float[18];

	private PlayerLook(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
		super(parent);
	}

	@SuppressWarnings("unchecked")
	public static void register() {
		LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> a) helper.register(new PlayerLook((RenderLayerParent<AvatarRenderState, PlayerModel>) (Object) a));
		});
	}

	// ---- hooks ----

	/** Takes off the pieces chosen in "Hide armor", only for the picture. */
	private static void bare(AvatarRenderState s) {
		if (Wear.armor.head.v) {
			s.headEquipment = ItemStack.EMPTY;
			s.headItem.clear();
		}
		if (Wear.armor.chest.v) s.chestEquipment = ItemStack.EMPTY;
		if (Wear.armor.legs.v) s.legsEquipment = ItemStack.EMPTY;
		if (Wear.armor.feet.v) s.feetEquipment = ItemStack.EMPTY;
	}

	/**
	 * Atomic Link: somebody with Atomic who stands beside a player in an emote, or two of them in emotes, look the same way
	 * and hold hands. Only from what every game sees (emote and place), so all of them see the same picture.
	 */
	private static void link(Avatar e, AvatarRenderState s, Outfit.Worn w) {
		var mc = net.minecraft.client.Minecraft.getInstance();
		if (mc.level == null) return;
		boolean me = !w.o.emote.isEmpty();
		if (me && (!Emotes.links(w.o.emote) || Circle.in(e.getUUID(), w.o))) return;
		if (!me && !stands(e)) return;
		for (var p : mc.level.players()) {
			if (p == e || p.distanceToSqr(e) > 2.2 * 2.2 || Math.abs(p.getY() - e.getY()) > 0.4 || p.isInvisible()) continue;
			Outfit o = Wear.of(p);
			if (o == null) continue;
			boolean other = !o.emote.isEmpty();
			if (other && (!Emotes.links(o.emote) || charging(o) || Circle.in(p.getUUID(), o))) continue;
			if (!me && !other || !other && !stands(p)) continue;
			// both take the facing of the same one of the two, or the hands would miss each other
			boolean mine = me && (!other || e.getUUID().compareTo(p.getUUID()) < 0);
			Outfit lo = mine ? w.o : o;
			float yaw = Float.isNaN(lo.yaw) ? (mine ? e : p).getYRot() : lo.yaw, a = yaw * Mth.DEG_TO_RAD;
			double side = (p.getX() - e.getX()) * -Mth.cos(a) + (p.getZ() - e.getZ()) * -Mth.sin(a), ahead = (p.getX() - e.getX()) * -Mth.sin(a) + (p.getZ() - e.getZ()) * Mth.cos(a);
			if (Math.abs(side) < 0.4 || Math.abs(ahead) > 0.9) continue; // beside each other, not behind
			s.bodyRot = yaw;
			s.yRot = 0;
			w.hold = side > 0 ? 1 : -1;
			return;
		}
	}

	/** By the places of the last two ticks: the movement of other players is not sent. */
	private static boolean stands(net.minecraft.world.entity.Entity e) {
		double dx = e.getX() - e.xo, dz = e.getZ() - e.zo;
		return e.onGround() && !e.isCrouching() && !e.isPassenger() && dx * dx + dz * dz < 0.002;
	}

	/** The part of "I am Atomic" that needs both arms. */
	private static boolean charging(Outfit o) {
		if (!o.emote.equals(Finale.ID)) return false;
		float t = o == Wear.own && Finale.active() ? Finale.t : (System.nanoTime() - o.since) / 1e9f;
		return t >= 20 && t < 30;
	}

	public static void extract(Avatar e, AvatarRenderState s, float partial) {
		if (Wear.armor.on() && Wear.armor.others.v && e != net.minecraft.client.Minecraft.getInstance().player) bare(s);
		if (Wear.cape.hideMojang.v) s.showCape = false;
		Outfit o = Wear.of(e);
		if (o == null) {
			s.setData(Outfit.KEY, null);
			return;
		}
		if (o.outfit > 0 && Wear.outfit.hideArmor.v) {
			if (!s.chestEquipment.is(net.minecraft.world.item.Items.ELYTRA)) s.chestEquipment = ItemStack.EMPTY;
			s.legsEquipment = s.feetEquipment = ItemStack.EMPTY;
		}
		Outfit.Worn w = new Outfit.Worn(o);
		w.ground = e.onGround();
		w.o.motion.jump(w.ground, e.getY());
		if (w.move != null) {
			w.move.flip = w.o.motion.flip;
			w.move.trick = w.o.motion.trick;
		}
		w.flying = s.isFallFlying;
		w.sprint = e.isSprinting();
		w.climb = e.onClimbable() && !w.ground;
		float facing = s.bodyRot * Mth.DEG_TO_RAD;
		w.back = (e.getX() - e.xo) * -Mth.sin(facing) + (e.getZ() - e.zo) * Mth.cos(facing) < -0.02;
		w.speed = Math.min(1, s.walkAnimationSpeed);
		w.up = (float) e.getDeltaMovement().y;
		w.armored = !s.chestEquipment.isEmpty();
		w.armorOver = w.armored || !s.legsEquipment.isEmpty() || !s.feetEquipment.isEmpty();
		if (o != Wear.own) w.pixel = Emotes.pixel(o.pixel);
		w.noCape = o != Wear.own && Wear.cape.hideOthers.v;
		if (o == Wear.own && Wear.armor.on()) bare(s);
		if (o.cape > 0 && !w.noCape) s.showCape = false;
		// the elytra texture goes away, the wings are what you fly with
		if (o.wings > 0 && Wear.wings.elytra.v && s.chestEquipment.is(net.minecraft.world.item.Items.ELYTRA)) s.chestEquipment = ItemStack.EMPTY;
		if (w.emote instanceof Finale.Act) {
			s.showCape = false;
			s.headEquipment = s.chestEquipment = s.legsEquipment = s.feetEquipment = ItemStack.EMPTY;
			s.headItem.clear();
			s.rightHandItemState.clear();
			s.leftHandItemState.clear();
			s.nameTag = null;
			// the effects are the light source, also at night
			int l = s.lightCoords;
			s.lightCoords = net.minecraft.client.renderer.LightTexture.pack(Math.max(net.minecraft.client.renderer.LightTexture.block(l), Math.round(14 * Finale.dark())), net.minecraft.client.renderer.LightTexture.sky(l));
		}
		if (w.emote != null && !w.emote.mobile && !w.fading) {
			if (Float.isNaN(o.yaw)) o.yaw = s.bodyRot;
			float head = s.bodyRot + s.yRot;
			// looking round further than 50 degrees takes the body along, smoothly; the props and models follow the body
			long now = System.nanoTime();
			float dt = Math.min(0.1f, (now - o.yawAt) / 1e9f);
			o.yawAt = now;
			float off = Mth.wrapDegrees(head - o.yaw);
			if (Math.abs(off) > 50 && !Circle.in(e.getUUID(), o)) o.yaw += (off - Math.signum(off) * 50) * (1 - (float) Math.exp(-5 * dt));
			s.bodyRot = o.yaw;
			s.yRot = Mth.clamp(Mth.wrapDegrees(head - o.yaw), -70, 70);
		}
		boolean seated = Circle.place(e, s, w);
		// hands only where the emote leaves the arms free: in "I am Atomic" before the charge and after the blast
		if (!seated && !(w.emote instanceof Finale.Act && w.move.t >= 20 && w.move.t < 30)) link(e, s, w);
		s.setData(Outfit.KEY, w);
	}

	/** After vanilla turned the body, before the model is flipped. */
	public static void root(AvatarRenderState s, PoseStack pose) {
		Outfit.Worn w = s.getData(Outfit.KEY);
		if (w == null) return;
		w.base.last().set(pose.last());
		w.based = true;
		if (w.emote != null) w.emote.root(pose, w.move, w.o);
	}

	public static void pose(PlayerModel m, AvatarRenderState s) {
		Outfit.Worn w = s.getData(Outfit.KEY);
		if (w != null && w.o != null && w.o.outfit == Wear.OUTFITS.length - 1) m.head.visible = false; // "Headless": the head is not drawn, others see it by the outfit
		if (w != null && w.emote == null && w.hover > 0) hover(m, s.ageInTicks / 20, w.hover);
		else if (w != null && w.emote == null) Stance.module.pose(m, s, w);
		if (w == null) return;
		// an own dance blends from and to the way this player stands and walks
		if (w.emote instanceof Fresh.Keyed && w.move.in(Fresh.OUT) * w.move.out < 1) Stance.module.pose(m, s, w);
		if (w.emote == null) {
			hands(m, w);
			return;
		}
		LIMBS[0] = m.head;
		LIMBS[1] = m.body;
		LIMBS[2] = m.rightArm;
		LIMBS[3] = m.leftArm;
		LIMBS[4] = m.rightLeg;
		LIMBS[5] = m.leftLeg;
		for (int i = 0; i < 6; i++) {
			ModelPart p = LIMBS[i];
			SAVED[i * 3] = p.xRot;
			SAVED[i * 3 + 1] = p.yRot;
			SAVED[i * 3 + 2] = p.zRot;
			if (i > 0) p.setRotation(0, 0, 0);
		}
		w.move.walkPos = s.walkAnimationPos;
		w.move.walkSpeed = Math.min(1, s.walkAnimationSpeed);
		w.emote.pose(m, w.move);
		float in = w.move.in(0.25f) * w.move.out;
		if (in < 1 && !(w.emote instanceof Fresh.Keyed)) for (int i = 0; i < 6; i++) { // those blend by themselves
			ModelPart p = LIMBS[i];
			p.setRotation(Mth.lerp(in, SAVED[i * 3], p.xRot), Mth.lerp(in, SAVED[i * 3 + 1], p.yRot), Mth.lerp(in, SAVED[i * 3 + 2], p.zRot));
		}
		hands(m, w);
	}

	private static void hands(PlayerModel m, Outfit.Worn w) {
		if (w.hold == 0) return;
		var arm = w.hold > 0 ? m.rightArm : m.leftArm;
		arm.xRot = arm.yRot = 0;
		arm.zRot = w.hold * 1.2f;
	}

	// ---- layer ----

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState s, float yaw, float pitch) {
		Outfit.Worn w = s.getData(Outfit.KEY);
		if (w == null || s.isInvisible) return;
		Model3d.style = w.pixel;
		try {
			draw(pose, out, light, s, w);
		} finally {
			Model3d.style = null;
		}
	}

	private void draw(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState s, Outfit.Worn w) {
		Outfit o = w.o;
		float age = s.ageInTicks / 20;
		PlayerModel m = getParentModel();
		if (w.emote instanceof Finale.Act) {
			Finale.wear(m, pose, out, light, w);
			if (w.based) w.emote.props(w.base, out, light, w.move, o);
			return;
		}
		if (w.emote == null && w.based && o.motion.chair > 0) chair(w.base, out, light, o.motion.chair);
		if (Stance.module.blinks()) {
			pose.pushPose();
			m.root().translateAndRotate(pose);
			m.head.translateAndRotate(pose);
			Lids.draw(pose, out, light, s, w.emote == null && o.motion.chair > 0 ? o.motion.doze : s.pose == net.minecraft.world.entity.Pose.SLEEPING ? 1 : 0);
			pose.popPose();
		}
		if (w.emote == null && w.based && w.stepped) Swings.trail(w.base, out, w.body, s);
		if (o.hat > 0 && s.headItem.isEmpty()) {
			pose.pushPose();
			m.root().translateAndRotate(pose);
			m.head.translateAndRotate(pose);
			pose.scale(-1, -1, 1);
			float k = o.hatSize * (s.headEquipment.isEmpty() ? 1 : 1.12f);
			pose.translate(0, 0.45f * (1 - k), 0);
			pose.scale(k, k, k);
			Model3d.get(Wear.HAT_FILES[o.hat]).submit(pose, out, light, 0, (part, p) -> {
				Idle.apply(part, p, age);
				if (part.equals("float")) p.translate(0, 0.035f * Mth.sin(age * 2.2f), 0);
				else if (part.startsWith("flame")) {
					float f = 1 + 0.18f * Mth.sin(age * 17 + part.charAt(5) * 1.9f);
					p.mulPose(Axis.ZP.rotationDegrees(7 * Mth.sin(age * 9 + part.charAt(5))));
					p.scale(1, f, 1);
				}
			});
			pose.popPose();
		}
		if (o.outfit > 0) outfit(pose, out, light, m, w, age);
		int own = o == Wear.own ? OwnModel.module.place() : -1;
		if (own == 0) {
			pose.pushPose();
			m.root().translateAndRotate(pose);
			m.head.translateAndRotate(pose);
			pose.scale(-1, -1, 1);
			pose.translate(0, 0.5f, 0);
			OwnModel.module.submit(pose, out, light);
			pose.popPose();
		} else if (own == 1) {
			pose.pushPose();
			m.root().translateAndRotate(pose);
			m.body.translateAndRotate(pose);
			pose.scale(-1, -1, 1);
			pose.translate(0, -0.7f, 0.2f);
			OwnModel.module.submit(pose, out, light);
			pose.popPose();
		}
		if (o.wings + o.back + o.cape > 0) {
			pose.pushPose();
			m.root().translateAndRotate(pose);
			m.body.translateAndRotate(pose);
			pose.scale(-1, -1, 1);
			if (!s.chestEquipment.isEmpty()) pose.translate(0, 0, 0.06f);
			boolean bulky = o.back >= Wear.BULKY;
			if (o.wings > 0 && !bulky) wings(pose, out, light, w);
			if (o.back > 0) back(pose, out, light, o, age, w.flying);
			if (o.cape > 0 && !w.noCape && !bulky) cape(pose, out, light, s, w, age);
			pose.popPose();
		}
		if (!w.based) return;
		if (w.emote != null && !w.fading && !(w.guest && w.emote.id.equals("campfire"))) w.emote.props(w.base, out, light, w.move, o);
		if (own == 2) {
			PoseStack side = new PoseStack();
			side.last().set(w.base.last());
			side.translate(-1.1f, 0, 0);
			OwnModel.module.submit(side, out, light);
		}
		if (o.pet > 0) pet(w.base, out, light, w, age);
	}

	/** Drifting without weight: open arms, one knee drawn up, every limb in its own slow rhythm. The head keeps following the mouse. */
	private static void hover(PlayerModel m, float t, float k) {
		m.body.xRot += k * 0.05f * Mth.sin(t * 0.7f);
		m.rightArm.xRot = Mth.lerp(k, m.rightArm.xRot, 0.16f + 0.13f * Mth.sin(t * 0.83f));
		m.leftArm.xRot = Mth.lerp(k, m.leftArm.xRot, -0.22f + 0.13f * Mth.sin(t * 0.71f + 1.9f));
		m.rightArm.zRot = Mth.lerp(k, m.rightArm.zRot, 0.62f + 0.12f * Mth.sin(t * 0.91f + 0.6f));
		m.leftArm.zRot = Mth.lerp(k, m.leftArm.zRot, -0.78f - 0.12f * Mth.sin(t * 0.79f + 2.4f));
		m.rightLeg.xRot = Mth.lerp(k, m.rightLeg.xRot, -0.55f + 0.10f * Mth.sin(t * 0.67f));
		m.leftLeg.xRot = Mth.lerp(k, m.leftLeg.xRot, 0.24f + 0.10f * Mth.sin(t * 0.67f + 1.3f));
		m.rightLeg.zRot = Mth.lerp(k, m.rightLeg.zRot, 0.06f);
		m.leftLeg.zRot = Mth.lerp(k, m.leftLeg.zRot, -0.10f - 0.03f * Mth.sin(t * 0.9f));
	}

	/** The chair of somebody who is away: a stair of the game, pulled out with a little pop. The player looks to -Z, the back stands behind. */
	private static void chair(PoseStack p, SubmitNodeCollector out, int light, float t) {
		float k = dev.fgf.ui.Anim.outBack(t) * 0.86f;
		if (k <= 0.01f) return;
		p.pushPose();
		p.translate(0, 0, 0.10f);
		p.scale(k, k, k);
		p.translate(-0.5f, 0, -0.5f);
		out.submitBlock(p, net.minecraft.world.level.block.Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, net.minecraft.core.Direction.SOUTH), light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, 0);
		p.popPose();
	}

	/** Wrist of the wing models relative to the shoulder, see HINGE in tools/models/wear.py. */
	private static final float[] HINGE = {0.44f, 0.14f, 0.13f};
	/** How far behind the shoulder joint the skin and feathers lie. */
	private static final float CLOTH = 0.15f;

	private static void wings(PoseStack p, SubmitNodeCollector out, int light, Outfit.Worn w) {
		boolean air = !w.ground;
		Outfit o = w.o;
		Motion a = o.motion;
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - a.wingAt) / 1e9f), ease = 1 - (float) Math.exp(-7 * dt);
		a.wingAt = now;
		// the beat of the wings is added up. Time multiplied by a changing speed would jump with every step you take.
		a.wingSpeed += ((w.flying ? 2.5f : air ? 9 : 2 + 3 * w.speed) - a.wingSpeed) * ease;
		a.wingWide += ((w.flying ? 6 : air ? 22 : 7 + 5 * w.speed) - a.wingWide) * ease;
		a.wingOpen += ((w.flying ? 8 : air ? 14 : 34 - 8 * w.speed) - a.wingOpen) * ease;
		a.wingPhase = (a.wingPhase + a.wingSpeed * dt) % Mth.TWO_PI;
		float open = a.wingOpen + a.wingWide * Mth.sin(a.wingPhase), tip = 4 + 0.22f * a.wingWide * Mth.sin(a.wingPhase - 0.8f), fold = w.flying ? 4 : 0.55f * a.wingOpen + 0.9f * a.wingWide * Mth.sin(a.wingPhase - 1.1f);
		// past this the two wings would cut through each other behind the back
		open = Mth.clamp(open, -12, 30);
		fold = Mth.clamp(fold, -14, 24);
		float apart = 0.05f * Mth.sin(Math.max(0, open) * Mth.DEG_TO_RAD), swing = -open, bend = -fold;
		float k = o.wingSize;
		p.pushPose();
		p.translate(0, 0.14f * (k - 1), 0);
		p.scale(k, k, k);
		Model3d.get(Wear.WING_FILES[w.o.wings]).submit(p, out, light, 0, (part, q) -> {
			int side = part.endsWith("_r") ? 1 : -1;
			boolean outer = part.startsWith("outer");
			q.translate(side * apart, 0, 0);
			if (outer) q.translate(-HINGE[0] * side, -HINGE[1], -HINGE[2]); // the outer half hangs on the inner one
			q.translate(0, 0, CLOTH); // turned about the plane of the cloth: about the joint in front of it, the two wings ran into each other
			q.mulPose(Axis.YP.rotationDegrees(side * swing));
			q.mulPose(Axis.ZP.rotationDegrees(side * tip));
			q.translate(0, 0, -CLOTH);
			if (outer) {
				q.translate(HINGE[0] * side, HINGE[1], HINGE[2]);
				q.mulPose(Axis.YP.rotationDegrees(side * bend));
			}
		});
		p.popPose();
	}

	private static final String[] LIMBS_OUT = {"body", "arm_r", "arm_l", "leg_r", "leg_l"};

	/** Every limb of the outfit hangs on the limb of the player, so it walks, swings and sneaks with it. Over armor it is a little wider. */
	private static void outfit(PoseStack pose, SubmitNodeCollector out, int light, PlayerModel m, Outfit.Worn w, float age) {
		if (Wear.OUTFIT_FILES[w.o.outfit].isEmpty()) return; // Headless has no model
		Model3d model = Model3d.get(Wear.OUTFIT_FILES[w.o.outfit]);
		ModelPart[] limb = {m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg};
		float wide = w.armorOver && !Wear.outfit.hideArmor.v ? 1.16f : 1;
		for (int i = 0; i < 5; i++) {
			pose.pushPose();
			m.root().translateAndRotate(pose);
			limb[i].translateAndRotate(pose);
			pose.scale(-wide, -1, wide);
			model.submit(pose, out, light, 0, (part, q) -> Idle.apply(part, q, age), LIMBS_OUT[i]);
			pose.popPose();
		}
	}

	private static void back(PoseStack p, SubmitNodeCollector out, int light, Outfit o, float age, boolean flying) {
		p.pushPose();
		if (o.back == 2) { // guitar
			p.translate(0.12f, -0.48f, 0.20f);
			p.mulPose(Axis.ZP.rotationDegrees(28));
			p.scale(0.85f, 0.85f, 0.85f);
		} else if (o.back == 3) { // board, wheels outside
			p.translate(0, -0.38f, 0.14f);
			p.mulPose(Axis.ZP.rotationDegrees(35));
			p.mulPose(Axis.XP.rotationDegrees(90));
			p.scale(0.75f, -0.75f, 0.75f);
			p.translate(0, -0.24f, 0);
		}
		Model3d.get(Wear.BACK_FILES[o.back]).submit(p, out, light, 0, (part, q) -> {
			// in flight the folding wings of the back spread out to the sides
			if (flying && part.endsWith("_flap")) q.mulPose(Axis.ZP.rotationDegrees(part.contains("_l") ? -55 : 55));
			Idle.apply(part, q, age);
		});
		p.popPose();
	}

	/** The cape hangs as simulated cloth, see {@link Cloak}. */
	private static void cape(PoseStack p, SubmitNodeCollector out, int light, AvatarRenderState s, Outfit.Worn w, float age) {
		Outfit o = w.o;
		var full = p.last().pose();
		float size = org.joml.Vector3f.length(full.m00(), full.m01(), full.m02());
		boolean menu = size > 2; // there the picture is mirrored and has no place in the world
		org.joml.Matrix3f body = new org.joml.Matrix3f();
		if (!menu) full.get3x3(body).scale(1 / size);
		float swing = menu ? 0 : Mth.cos(s.walkAnimationPos * 0.6662f) * 1.4f * s.walkAnimationSpeed;
		Cloak c = menu ? o.motion.menuCloak : o.motion.cloak;
		c.rounds = menu || s.distanceToCameraSq < 64 ? 8 : 4;
		c.move(body, menu ? 0 : s.x, menu ? 0 : s.y, menu ? 0 : s.z, System.nanoTime(), (menu ? w.hover > 0 ? 3.2f : 0.8f : 1) * (o == Wear.own ? Wear.cape.wind.f() : 1), swing, -swing);
		String glow = Wear.glow(o.cape);
		boolean mine = o == Wear.own; // the settings change only the own cape
		float wide = mine ? Wear.cape.width.f() : 1, tall = mine ? Wear.cape.length.f() : 1;
		int tint = mine ? Wear.cape.tint.v : -1, shine = mine && Wear.cape.glow.v ? net.minecraft.client.renderer.LightTexture.FULL_BRIGHT : light;
		out.submitCustomGeometry(p, RenderTypes.entityCutoutNoCull(Wear.capeTexture(o.cape)), (m, v) -> cloth(m, v, shine, c, 0, tint, 0, wide, tall));
		if (glow == null) return;
		// 24 pictures of the light on the cloth, two are blended so it flows at every frame rate
		float at = age * 12 % 24;
		int now = (int) at, a = Math.round(255 * (at - now));
		out.order(1).submitCustomGeometry(p, RenderTypes.entityTranslucentEmissive(FgfClient.id("textures/cape/" + glow + "_glow.png")), (m, v) -> {
			cloth(m, v, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, c, 0.004f, 255 - a << 24 | 0xFFFFFF, now + 1, wide, tall);
			cloth(m, v, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, c, 0.006f, a << 24 | 0xFFFFFF, (now + 1) % 24 + 1, wide, tall);
		});
	}

	/** frame 0 = whole picture, otherwise one of 24 on a sheet of 6 x 4. */
	private static void cloth(PoseStack.Pose m, com.mojang.blaze3d.vertex.VertexConsumer v, int light, Cloak k, float off, int color, int frame, float wide, float tall) {
		int rows = Cloak.ROWS - 1, cols = Cloak.COLS - 1, fx = frame == 0 ? 0 : (frame - 1) % 6, fy = frame == 0 ? 0 : (frame - 1) / 6;
		float us = frame == 0 ? 1 : 1 / 6f, vs = frame == 0 ? 1 : 0.25f;
		for (int r = 0; r < rows; r++) for (int c = 0; c < cols; c++) for (int q = 0; q < 4; q++) {
			int y = q == 1 || q == 2 ? r + 1 : r, x = q < 2 ? c : c + 1;
			// direction of the cloth at this point, shared by its neighbours, so folds are shaded softly
			int up = Math.max(0, y - 1), down = Math.min(rows, y + 1), le = Math.max(0, x - 1), ri = Math.min(cols, x + 1);
			float ax = k.x(y, ri) - k.x(y, le), ay = k.y(y, ri) - k.y(y, le), az = k.z(y, ri) - k.z(y, le), bx = k.x(up, x) - k.x(down, x), by = k.y(up, x) - k.y(down, x), bz = k.z(up, x) - k.z(down, x);
			float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, n = Math.max(1e-6f, Mth.sqrt(nx * nx + ny * ny + nz * nz));
			nx /= n;
			ny /= n;
			nz /= n;
			v.addVertex(m, (k.x(y, x) + nx * off) * wide, (k.y(y, x) + ny * off) * tall, k.z(y, x) + nz * off).setColor(color).setUv((fx + (float) x / cols) * us, (fy + (float) y / rows) * vs).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(m, nx, ny, nz);
		}
	}

	/** Only in menus, where the player is drawn much larger: there the pet stands beside. In the world {@link Pets} draws it. */
	private static void pet(PoseStack base, SubmitNodeCollector out, int light, Outfit.Worn w, float age) {
		var b = base.last().pose();
		if (b.m00() * b.m00() + b.m01() * b.m01() + b.m02() * b.m02() < 2) return;
		PoseStack p = new PoseStack();
		p.last().set(base.last());
		p.translate(0.85f, Pet.body(w.o.pet) == Pet.Body.HOVER || Pet.body(w.o.pet) == Pet.Body.BIRD ? 1.3f : 0, 0.1f);
		Pets.figure(p, out, light, w.o.pet, w.o == Wear.own ? Wear.pet.scale() : 1, null, 0, age);
	}

	/** Soft round shadow for things that hover. */
	static void shadow(PoseStack p, SubmitNodeCollector out, float r, float strength) {
		int in = (int) (strength * 255) << 24;
		out.submitCustomGeometry(p, RenderTypes.entityTranslucent(Model3d.WHITE), (m, v) -> {
			int n = 24;
			for (int i = 0; i < n; i++) {
				float a = Mth.TWO_PI * i / n, b = Mth.TWO_PI * (i + 1) / n;
				float[][] q = {{0, 0}, {Mth.cos(a), Mth.sin(a)}, {Mth.cos(b), Mth.sin(b)}, {0, 0}};
				for (int k = 0; k < 4; k++)
					v.addVertex(m, q[k][0] * r * 0.62f, 0.03f, q[k][1] * r * 1.15f).setColor(k == 0 || k == 3 ? in : 0).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0).setNormal(m, 0, 1, 0);
			}
		});
	}

}
