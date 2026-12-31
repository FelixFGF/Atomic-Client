package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.fgf.view.View;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1.8 style hand. Drawing only, attack timing is untouched. */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
	@Unique
	private float fgf$swing;

	@Shadow
	protected abstract void applyItemArmAttackTransform(PoseStack pose, HumanoidArm arm, float swing);

	@ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getItemSwapScale(F)F"))
	private float fgf$cooldown(float vanilla) {
		return View.hands.on() && View.hands.cooldown.v ? 1 : vanilla;
	}

	@Inject(method = "renderArmWithItem", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER))
	private void fgf$place(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand, float swing, ItemStack stack, float equip, PoseStack pose, SubmitNodeCollector out, int light, CallbackInfo ci) {
		fgf$swing = swing;
		if (!View.hands.on()) return;
		int side = (hand == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.RIGHT) ? 1 : -1;
		pose.translate(side * View.hands.x.f(), View.hands.y.f(), View.hands.z.f());
	}

	/** The empty hand has its own swing in the game, it takes the same way as an item. */
	@WrapOperation(method = "renderArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderPlayerArm(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IFFLnet/minecraft/world/entity/HumanoidArm;)V"))
	private void fgf$fist(ItemInHandRenderer self, PoseStack pose, SubmitNodeCollector out, int light, float equip, float swing, HumanoidArm arm, Operation<Void> original) {
		boolean own = View.hands.on() && View.hands.fresh() > 0;
		if (own) dev.fgf.look.Swings.first(pose, arm == HumanoidArm.RIGHT ? 1 : -1, View.hands.fresh(), swing, true);
		original.call(self, pose, out, light, equip, own ? 0f : swing, arm);
	}

	@Inject(method = "swingArm", at = @At("HEAD"), cancellable = true)
	private void fgf$style(float f, PoseStack pose, int side, HumanoidArm arm, CallbackInfo ci) {
		if (!View.hands.on() || View.hands.style.v == 0) return;
		if (View.hands.fresh() > 0) {
			dev.fgf.look.Swings.first(pose, side, View.hands.fresh(), f, false);
			ci.cancel();
			return;
		}
		float up = (float) Math.sin(f * Math.PI), soft = up * up * (3 - 2 * up);
		switch (View.hands.style.v) {
			case 1 -> {
				pose.translate(side * -0.22f * soft, 0.06f * soft, -0.12f * soft);
				pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-48 * soft));
				pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(side * 14 * soft));
			}
			case 2 -> {
				pose.translate(0, 0.10f * up, -0.05f * up);
				pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-360 * f * f * (3 - 2 * f)));
			}
			case 3 -> {
				pose.translate(side * -0.18f * soft, 0.05f * soft, -0.55f * soft);
				pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-62 * soft));
			}
			case 4 -> {
				float across = (float) Math.sin(f * Math.PI * 2) * 0.5f + soft;
				pose.translate(side * -0.55f * across, 0.08f * soft, -0.18f * soft);
				pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(side * 78 * soft));
				pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-30 * soft));
			}
			case 6 -> { // lifted high, then down with a thud
				float lift = (float) Math.sin(Math.min(1, f * 2.5f) * Math.PI), hit = (float) Math.sin(Math.max(0, f - 0.3f) / 0.7f * Math.PI);
				pose.translate(side * -0.20f * hit, 0.30f * lift - 0.22f * hit, -0.20f * hit);
				pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(45 * lift - 95 * hit));
			}
			case 7 -> { // from the inside out
				pose.translate(side * (-0.45f * (1 - f) + 0.25f * f) * soft, 0.05f * soft, -0.20f * soft);
				pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(side * -70 * soft));
				pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(side * (40 - 90 * f) * soft));
			}
			case 8 -> { // tossed up, one turn, caught
				pose.translate(0, 0.45f * up, -0.10f * up);
				pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(side * 360 * f * f * (3 - 2 * f)));
			}
			case 9 -> {
				pose.translate(side * -0.14f * soft, 0, -0.40f * soft);
				pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(side * -110 * soft));
			}
			default -> pose.translate(side * -0.08f * soft, 0.03f * soft, -0.34f * soft);
		}
		ci.cancel();
	}

	@Inject(method = "renderItem", at = @At("HEAD"), cancellable = true)
	private void fgf$useSwing(net.minecraft.world.entity.LivingEntity entity, ItemStack stack, net.minecraft.world.item.ItemDisplayContext context, PoseStack pose, SubmitNodeCollector out, int light, CallbackInfo ci) {
		if (context.firstPerson()) {
			pose.pushPose(); // undone in fgf$done
			fgf$first(entity, pose, context);
			if (View.hands.on() && View.hands.trail.v && !entity.isUsingItem()) dev.fgf.look.Swings.trail(pose, out, context.leftHand() ? -1 : 1, View.hands.fresh(), stack);
			if (stack.is(net.minecraft.world.item.Items.SHIELD) && dev.fgf.view.Extras.less.on()) pose.translate(0, -0.006f * dev.fgf.view.Extras.less.shield.f(), 0);
			dev.fgf.view.Items.hand(pose, stack, context.leftHand());
			if (dev.fgf.view.Items.blade(pose, out, stack, context, light)) {
				pose.popPose();
				ci.cancel();
			}
		}
	}

	@Inject(method = "renderItem", at = @At("TAIL"))
	private void fgf$done(net.minecraft.world.entity.LivingEntity entity, ItemStack stack, net.minecraft.world.item.ItemDisplayContext context, PoseStack pose, SubmitNodeCollector out, int light, CallbackInfo ci) {
		if (context.firstPerson()) pose.popPose();
	}

	@Unique
	private void fgf$first(net.minecraft.world.entity.LivingEntity entity, PoseStack pose, net.minecraft.world.item.ItemDisplayContext context) {
		if (!View.hands.on()) return;
		if (View.hands.swing.v && entity.isUsingItem() && fgf$swing > 0) applyItemArmAttackTransform(pose, context.leftHand() ? HumanoidArm.LEFT : HumanoidArm.RIGHT, fgf$swing);
		float s = View.hands.size.f();
		pose.scale(s, s, s);
	}
}
