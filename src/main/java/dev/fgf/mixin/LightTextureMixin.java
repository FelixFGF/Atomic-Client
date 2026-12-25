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
		return ClearWater.light(nightVision);
	}

	// Fullbright: the light map's own "light that is everywhere", all the way to white. Night vision alone leaves the night blue and dim.
	@ModifyArg(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/buffers/Std140Builder;putFloat(F)Lcom/mojang/blaze3d/buffers/Std140Builder;", ordinal = 0), require = 1)
	private float atomic$everywhere(float ambient) {
		return Math.max(ambient, dev.fgf.view.View.Fullbright.strength());
	}

	@ModifyArg(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/buffers/Std140Builder;putVec3(Lorg/joml/Vector3fc;)Lcom/mojang/blaze3d/buffers/Std140Builder;", ordinal = 1), require = 1)
	private org.joml.Vector3fc atomic$white(org.joml.Vector3fc ambient) {
		float f = dev.fgf.view.View.Fullbright.strength();
		return f <= 0 ? ambient : new org.joml.Vector3f(ambient).lerp(new org.joml.Vector3f(1, 1, 1), f);
	}
}
