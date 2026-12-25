package dev.fgf.mixin;

import dev.fgf.view.ClearWater;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Light under water for "Clear water" and Fullbright: the fourth value of the light map is the strength of night vision. */
@Mixin(LightTexture.class)
public abstract class LightTextureMixin {
	@ModifyArg(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/buffers/Std140Builder;putFloat(F)Lcom/mojang/blaze3d/buffers/Std140Builder;", ordinal = 3), require = 1)
	private float atomic$underWater(float nightVision) {
		return dev.fgf.view.View.Fullbright.light(ClearWater.light(nightVision));
	}
}
