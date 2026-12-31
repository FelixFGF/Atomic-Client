package dev.fgf.menu;

import dev.fgf.look.Outfit;
import dev.fgf.look.Wear;
import dev.fgf.render.Scene;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.PlayerSkin;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.function.Supplier;

/** The own player with the real skin and outfit, also without a world. */
public final class Figure {
	private static Supplier<PlayerSkin> skin;
	private static final Supplier<net.minecraft.world.item.ItemStack> SWORD = com.google.common.base.Suppliers.memoize(() -> new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
	public float turn, drag;
	/** Lean in radians and floating, 0 = stands. For the flight between two menu pages. */
	public float lean, fly;
	/** 1 = floats without weight, the pose is in PlayerLook. */
	public float hover;
	private float headYaw, headPitch, bodyYaw;
	/** Other outfit than the own one, for trying on. */
	public Outfit wear;
	/** Other skin than the own one. */
	public PlayerSkin look;
	/** For previews of motions: speed on the ground and place in a hit, 0..1. */
	public float walk, hit;
	/** For the same previews: in the air, just hit, long away. */
	public boolean motions, air, hurt, away, sneak, swim, glide, climb;
	/** A sword in the hand, for the preview of hits. */
	public boolean sword;
	/** The steps of this picture alone. still = the pose it has now stays, for tests. */
	public final dev.fgf.look.Body body = new dev.fgf.look.Body();
	public boolean still;
	/** Diamond armor on, for the preview of "Hide armor". */
	public boolean armor, crouch;

	/** x, y, w, h in screen units, k = screen units to GUI units. */
	public void draw(GuiGraphics g, float x, float y, float w, float h, float k, float mx, float my, float dt) {
		var mc = Minecraft.getInstance();
		if (skin == null) skin = mc.getSkinManager().createLookup(mc.getGameProfile(), false);
		turn += drag * dt;
		drag *= Math.max(0, 1 - 4 * dt);
		// degrees from the eyes to the mouse, the figure stands about as far behind the glass as it is tall
		float wantYaw = (float) Math.toDegrees(Math.atan2(x + w / 2 - mx, h * 0.55f)), wantPitch = (float) Math.toDegrees(Math.atan2(my - y - h * 0.24f, h * 0.75f)), t = Scene.time();
		headYaw += (wantYaw - headYaw) * (1 - (float) Math.exp(-11 * dt));
		headPitch += (wantPitch - headPitch) * (1 - (float) Math.exp(-11 * dt));
		bodyYaw += (wantYaw * 0.38f - bodyYaw) * (1 - (float) Math.exp(-5 * dt));
		AvatarRenderState s = new AvatarRenderState();
		s.entityType = EntityType.PLAYER;
		s.skin = look != null ? look : dev.fgf.look.Skins.over(mc.getUser().getProfileId(), skin.get());
		s.ageInTicks = t * 20;
		s.boundingBoxWidth = 0.6f;
		s.boundingBoxHeight = 1.8f;
		s.bodyRot = 180 + turn + bodyYaw;
		// turned away from the viewer the head looks ahead: following the mouse from behind twisted the neck
		s.yRot = Mth.clamp(Mth.wrapDegrees(headYaw - bodyYaw - turn), -50, 50) * Mth.clamp(1 - (Math.abs(Mth.wrapDegrees(turn)) - 60) / 60f, 0, 1);
		s.xRot = Mth.clamp(headPitch, -28, 28);
		if (armor) {
			s.headEquipment = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_HELMET);
			s.chestEquipment = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_CHESTPLATE);
			s.legsEquipment = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_LEGGINGS);
			s.feetEquipment = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_BOOTS);
		}
		s.capeLean = 4 + 3 * Mth.sin(t * 1.3f) + 40 * fly;
		s.walkAnimationPos = t * (walk > 0 ? 8 + 8 * walk : 2.2f);
		s.walkAnimationSpeed = walk > 0 ? Math.min(1, walk + 0.2f) : 0.35f * fly;
		s.attackTime = hit;
		if (sword) {
			s.rightHandItemStack = SWORD.get();
			s.rightArmPose = net.minecraft.client.model.HumanoidModel.ArmPose.ITEM;
			mc.getItemModelResolver().updateForTopItem(s.rightHandItemState, s.rightHandItemStack, net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, null, null, 0);
		}
		s.isCrouching = sneak;
		if (swim) {
			s.isVisuallySwimming = s.isInWater = true;
			s.swimAmount = 1;
		}
		if (glide) {
			s.isFallFlying = true;
			s.fallFlyingTimeInTicks = 20;
			s.xRot = 8;
		}
		if (climb) s.y = t * 1.5;
		s.hasRedOverlay = hurt;
		s.isCrouching = crouch;
		if (away) s.yRot = s.xRot = 0;
		Outfit o = wear != null ? wear : Wear.own;
		if (o != null) {
			Outfit.Worn worn = new Outfit.Worn(o);
			worn.ground = fly < 0.05f && !air;
			worn.preview = motions;
			worn.menu = true;
			worn.away = away;
			worn.hover = hover;
			worn.speed = walk;
			worn.sprint = walk > 0.6f;
			worn.flying = glide;
			worn.climb = climb;
			if (glide || climb) worn.ground = false;
			worn.body = body;
			worn.stepped = still;
			if (o.cape > 0) s.showCape = false;
			s.setData(Outfit.KEY, worn);
		}
		// mods that hide the loading screen (RRLS) show the menu while the renderers are still being built: nothing to draw with yet
		if (mc.getEntityRenderDispatcher().getRenderer(s) == null) return;
		float roll = hover * (0.075f * Mth.sin(t * 0.43f) + 0.03f * Mth.sin(t * 0.97f)), tilt = hover * (0.10f + 0.06f * Mth.sin(t * 0.61f)), rise = hover * (0.045f * Mth.sin(t * 0.9f) + 0.02f * Mth.sin(t * 1.7f));
		// a gliding player lies in front of the feet: back to the middle
		float size = h * k / 2.75f, side = Math.max(0, h * 1.5f - w) / 2, up = h * 0.25f; // room for wings that reach over the area
		int x0 = Math.round((x - side) * k), y0 = Math.round((y - up) * k), x1 = Math.round((x + w + side) * k), y1 = Math.round((y + h + up) * k);
		g.submitEntityRenderState(s, size, new Vector3f(glide ? 0.85f * Mth.sin(turn * Mth.DEG_TO_RAD) : 0, 1.05f + rise - (glide ? 0.6f : swim ? 0.35f : 0), 0), new Quaternionf().rotateZ(Mth.PI + lean + roll).rotateX(-0.06f + 0.35f * fly + tilt), null, x0, y0, x1, y1);
	}
}
