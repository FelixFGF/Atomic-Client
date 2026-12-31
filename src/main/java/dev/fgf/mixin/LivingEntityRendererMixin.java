package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.fgf.cars.Rough;
import dev.fgf.social.Badge;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The own name above the head in third person, and mobs that a car has hit. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
	@ModifyReturnValue(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z", at = @At("RETURN"))
	private boolean fgf$own(boolean shown, LivingEntity e, double distance) {
		return shown || Badge.showOwn(e);
	}

	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
	private void fgf$hit(LivingEntity e, LivingEntityRenderState s, float partial, CallbackInfo ci) {
		Rough.look(e, s, partial);
	}

	@Inject(method = "setupRotations", at = @At("TAIL"))
	private void fgf$turn(LivingEntityRenderState s, PoseStack pose, float yaw, float scale, CallbackInfo ci) {
		Rough.turn(s, pose);
	}
}
