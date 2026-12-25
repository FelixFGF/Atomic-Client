package dev.fgf.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.fgf.look.Arrows;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.state.ArrowRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Own arrow models. */
@Mixin(ArrowRenderer.class)
public abstract class ArrowRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/projectile/arrow/AbstractArrow;Lnet/minecraft/client/renderer/entity/state/ArrowRenderState;F)V", at = @At("TAIL"), require = 1)
	private void atomic$whose(AbstractArrow arrow, ArrowRenderState state, float partial, CallbackInfo info) {
		Arrows.module.seen(state, arrow.getOwner());
	}

	@Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/ArrowRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
			at = @At("HEAD"), cancellable = true, require = 1)
	private void atomic$model(ArrowRenderState state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera, CallbackInfo info) {
		if (Arrows.module.draw(state, pose, out)) info.cancel();
	}
}
