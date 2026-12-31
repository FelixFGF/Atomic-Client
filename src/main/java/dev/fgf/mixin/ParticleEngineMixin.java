package dev.fgf.mixin;

import dev.fgf.view.Extras;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Leaves out kinds of particles the player switched off. */
@Mixin(ParticleEngine.class)
public abstract class ParticleEngineMixin {
	@Inject(method = "createTrackingEmitter(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/particles/ParticleOptions;I)V", at = @At("HEAD"))
	private void fgf$totem(net.minecraft.world.entity.Entity entity, ParticleOptions kind, int life, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		if (kind.getType() == net.minecraft.core.particles.ParticleTypes.TOTEM_OF_UNDYING && entity == net.minecraft.client.Minecraft.getInstance().player) dev.fgf.media.ClipEvents.totem();
		if (kind.getType() == net.minecraft.core.particles.ParticleTypes.TOTEM_OF_UNDYING) dev.fgf.render.Lens.ripples.totem(entity == net.minecraft.client.Minecraft.getInstance().player ? null : entity.getBoundingBox().getCenter());
	}

	@Inject(method = "createParticle", at = @At("HEAD"), cancellable = true)
	private void fgf$skip(ParticleOptions kind, double x, double y, double z, double vx, double vy, double vz, CallbackInfoReturnable<Particle> cir) {
		if (Extras.particles.hides(kind.getType()) || dev.fgf.view.EffectParticles.module.hides(kind.getType(), x, y, z)) cir.setReturnValue(null);
	}

	@Inject(method = "createParticle", at = @At("RETURN"))
	private void fgf$style(ParticleOptions kind, double x, double y, double z, double vx, double vy, double vz, CallbackInfoReturnable<Particle> cir) {
		dev.fgf.view.EffectParticles.module.style(kind.getType(), cir.getReturnValue());
	}
}
