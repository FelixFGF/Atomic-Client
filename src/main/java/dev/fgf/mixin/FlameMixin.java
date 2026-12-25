package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.fgf.view.Extras;
import net.minecraft.client.renderer.feature.FlameFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lower flames on burning players and mobs. They never vanish completely, so you still see who burns. */
@Mixin(FlameFeatureRenderer.class)
public abstract class FlameMixin {
	@WrapOperation(method = "renderFlame", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack$Pose;scale(FFF)V"))
	private void fgf$low(PoseStack.Pose pose, float x, float y, float z, Operation<Void> original) {
		original.call(pose, x, Extras.less.on() ? y * Extras.less.flames.f() / 100 : y, z);
	}
}
