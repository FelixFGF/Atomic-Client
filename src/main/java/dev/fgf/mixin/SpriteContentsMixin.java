package dev.fgf.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.platform.NativeImage;
import dev.fgf.view.ClearWater;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hands the frames of the water textures to "Clear water". */
@Mixin(SpriteContents.class)
public class SpriteContentsMixin {
	@Shadow
	NativeImage[] byMipLevel;
	@Shadow
	@Final
	Identifier name;
	@Shadow
	@Final
	int width;
	@Shadow
	@Final
	int height;

	@Inject(method = "createAnimationState", at = @At("RETURN"), require = 1)
	private void atomic$water(GpuBufferSlice slice, int size, CallbackInfoReturnable<SpriteContents.AnimationState> cir) {
		if (cir.getReturnValue() != null) ClearWater.loaded(name, byMipLevel, ((AnimationStateAccessor) cir.getReturnValue()).atomic$frames(), width, height);
	}
}
