package dev.fgf.mixin;

import dev.fgf.render.Weather;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Our drops replace the flat vanilla rain and snow sheets. Rain sounds and splash particles stay. */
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
}
