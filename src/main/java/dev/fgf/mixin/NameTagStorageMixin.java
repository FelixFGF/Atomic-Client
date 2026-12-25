package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.fgf.view.Names;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Size of the names above heads. */
@Mixin(targets = "net.minecraft.client.renderer.feature.NameTagFeatureRenderer$Storage")
public abstract class NameTagStorageMixin {
	@WrapOperation(method = "add", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;scale(FFF)V"))
	private void fgf$size(PoseStack pose, float x, float y, float z, Operation<Void> original) {
		float k = Names.scale(), up = Names.raise();
		if (up != 0) pose.translate(0, up, 0);
		original.call(pose, x * k, y * k, z * k);
	}
}
