package dev.fgf.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import dev.fgf.render.Project;
import dev.fgf.render.Skies;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Clouds would cut through the custom sky. The matrices are kept for labels on world positions. */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
	@Inject(method = "addCloudsPass", at = @At("HEAD"), cancellable = true)
	private void fgf$clouds(CallbackInfo ci) {
		if (Skies.hidesClouds()) ci.cancel();
	}

	@Inject(method = "renderLevel", at = @At("HEAD"))
	private void fgf$matrices(GraphicsResourceAllocator pool, DeltaTracker delta, boolean outline, Camera camera, Matrix4f view, Matrix4f projection, Matrix4f cull,
			GpuBufferSlice fog, Vector4f fogColor, boolean sky, CallbackInfo ci) {
		Project.set(camera, view, projection);
	}

	@Inject(method = "method_62214", at = @At(value = "INVOKE_STRING", target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V", args = "ldc=renderFeatures"))
	private void fgf$cosmetics(CallbackInfo ci) {
		dev.fgf.render.Instances.solids();
	}

	/** Own colour and width of the block frame, not in high contrast mode. */
	@ModifyArgs(method = "renderBlockOutline", at = @At(value = "INVOKE", ordinal = 1, target = "Lnet/minecraft/client/renderer/LevelRenderer;renderHitOutline(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;DDDLnet/minecraft/client/renderer/state/BlockOutlineRenderState;IF)V"))
	private void fgf$outline(Args args) {
		var m = dev.fgf.view.Extras.outline;
		if (!m.on()) return;
		args.set(6, m.color.v);
		args.set(7, m.width.f() * (m.beat.v ? 1 + dev.fgf.audio.Beat.beat : 1));
	}
}
