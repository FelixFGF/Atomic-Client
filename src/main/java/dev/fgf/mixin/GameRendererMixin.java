package dev.fgf.mixin;

import dev.fgf.view.View;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Zoom changes the field of view of the world, not of the hand. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@org.spongepowered.asm.mixin.Shadow
	@org.spongepowered.asm.mixin.Final
	private net.minecraft.client.renderer.feature.FeatureRenderDispatcher featureRenderDispatcher;
	@org.spongepowered.asm.mixin.Shadow
	@org.spongepowered.asm.mixin.Final
	private net.minecraft.client.renderer.RenderBuffers renderBuffers;

	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void fgf$zoom(Camera camera, float partial, boolean world, CallbackInfoReturnable<Float> cir) {
		if (dev.fgf.cars.Mirror.drawing()) cir.setReturnValue(dev.fgf.cars.Mirror.FOV);
		else if (world && dev.fgf.look.Finale.filming()) cir.setReturnValue(dev.fgf.look.Finale.fov(cir.getReturnValue()));
		else if (world) cir.setReturnValue(View.zoom.apply(cir.getReturnValue()) * dev.fgf.render.BeatFx.fov());
	}

	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
	private void fgf$noHand(float partial, boolean sleeping, org.joml.Matrix4f view, CallbackInfo ci) {
		if (dev.fgf.view.Arrival.flying() || dev.fgf.look.Crown.active()) ci.cancel();
		else dev.fgf.render.Lens.hand.before();
	}

	@Inject(method = "renderItemInHand", at = @At("TAIL"))
	private void fgf$glass(float partial, boolean sleeping, org.joml.Matrix4f view, CallbackInfo ci) {
		if (!dev.fgf.render.Lens.hand.wants()) return;
		featureRenderDispatcher.renderAllFeatures(); // the hand is only collected so far, the glass needs it on the picture
		renderBuffers.bufferSource().endBatch();
		dev.fgf.render.Lens.hand.after();
	}

	@Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
	private void fgf$tilt(com.mojang.blaze3d.vertex.PoseStack pose, float partial, CallbackInfo ci) {
		if (dev.fgf.view.Calm.tilt()) ci.cancel();
	}

	@Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
	private void fgf$bob(com.mojang.blaze3d.vertex.PoseStack pose, float partial, CallbackInfo ci) {
		if (dev.fgf.view.Calm.bob()) ci.cancel();
	}

	/** The picture for the mirrors of a car, with the camera of this frame turned round. */
	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V"))
	private void fgf$mirror(DeltaTracker delta, boolean tick, CallbackInfo ci) {
		dev.fgf.core.Safe.run("mirrors", () -> dev.fgf.cars.Mirror.frame((GameRenderer) (Object) this, delta));
	}

	@Inject(method = "render", at = @At("HEAD"))
	private void fgf$freelook(DeltaTracker delta, boolean tick, CallbackInfo ci) {
		View.freelook.update();
		dev.fgf.look.Finale.frame();
		dev.fgf.audio.Beat.frame();
	}
}
