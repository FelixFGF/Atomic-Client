package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.fgf.view.Items;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionfc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Size and movement of items on the ground. */
@Mixin(ItemEntityRenderer.class)
public abstract class ItemEntityRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;F)V", at = @At("TAIL"))
	private void fgf$stack(ItemEntity e, ItemEntityRenderState s, float partial, CallbackInfo ci) {
		s.setData(Items.STACK, e.getItem());
	}

	@WrapOperation(method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"))
	private void fgf$lift(PoseStack pose, float x, float y, float z, Operation<Void> original, @Local(argsOnly = true) ItemEntityRenderState s) {
		ItemStack stack = s.getData(Items.STACK);
		float k = Items.drop(stack);
		if (Items.module.on()) switch (Items.module.ground.v) {
			case 1 -> y = 0.03f;
			case 2 -> y = 0.25f;
			case 3 -> y = 0.15f + 0.45f * Items.bounce();
			default -> {
			}
		}
		original.call(pose, x, y * k, z);
		if (k != 1) pose.scale(k, k, k);
	}

	@WrapOperation(method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionfc;)V"))
	private void fgf$turn(PoseStack pose, Quaternionfc q, Operation<Void> original, @Local(argsOnly = true) ItemEntityRenderState s) {
		if (!Items.module.on()) {
			original.call(pose, q);
			return;
		}
		if (Items.module.ground.v == 1) {
			pose.mulPose(Axis.YP.rotation(s.bobOffset * 3));
			pose.mulPose(Axis.XP.rotationDegrees(90));
		} else pose.mulPose(Axis.YP.rotation(ItemEntity.getSpin(s.ageInTicks * Items.module.spin.f(), s.bobOffset)));
	}
}
