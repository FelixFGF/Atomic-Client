package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.fgf.render.Weather;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Our drops replace the flat vanilla rain and snow sheets. Rain sounds stay, the drops bring their own splashes. */
@Mixin(WeatherEffectRenderer.class)
public abstract class WeatherEffectRendererMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void fgf$skip(CallbackInfo ci) {
		if (Weather.replacesVanilla()) ci.cancel();
	}

	@Inject(method = "tickRainParticles", at = @At("HEAD"), cancellable = true)
	private void fgf$quiet(CallbackInfo ci) {
		if (Weather.noRain()) ci.cancel();
	}

	@WrapWithCondition(method = "tickRainParticles", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
	private boolean fgf$ownSplash(ClientLevel level, ParticleOptions what, double x, double y, double z, double dx, double dy, double dz) {
		return !dev.fgf.cars.Cars.dry(x, y, z) && (what != ParticleTypes.RAIN || !Weather.replacesVanilla());
	}
}
