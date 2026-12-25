package dev.fgf.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.fgf.view.Extras;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Flames start lower on the screen. */
@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenEffectRendererMixin {
	@ModifyConstant(method = "renderFire", constant = @Constant(floatValue = -0.3f))
	private static float fgf$fire(float y, PoseStack pose, MultiBufferSource out, TextureAtlasSprite sprite) {
		return Extras.less.on() ? y - 0.55f * (1 - Extras.less.fire.f() / 100) : y;
	}

	@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "renderItemActivationAnimation", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;scale(FFF)V"))
	private void fgf$totem(com.mojang.blaze3d.vertex.PoseStack pose, float x, float y, float z, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
		var t = dev.fgf.view.Extras.totem;
		float k = t.on() ? t.size.f() / 100 : 1;
		if (t.on()) pose.translate(t.x.f() / 100, -t.y.f() / 100 * 0.6f, 0);
		original.call(pose, x * k, y * k, z * k);
	}
}
