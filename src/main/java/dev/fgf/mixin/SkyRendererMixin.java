package dev.fgf.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.fgf.render.Skies;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.SkyRenderState;
import net.minecraft.world.level.MoonPhase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fabric has no event around the vanilla sky. Marks the custom sky as due and skips the vanilla parts it covers. */
@Mixin(SkyRenderer.class)
public abstract class SkyRendererMixin {
	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void fgf$state(ClientLevel level, float partial, Camera camera, SkyRenderState state, CallbackInfo ci) {
		Skies.state = state;
	}

	@Inject(method = "renderSkyDisc", at = @At("HEAD"), cancellable = true)
	private void fgf$begin(int color, CallbackInfo ci) {
		if (Skies.begin()) ci.cancel();
	}

	@Inject(method = "renderSunriseAndSunset", at = @At("HEAD"), cancellable = true)
	private void fgf$sunrise(PoseStack pose, float angle, int color, CallbackInfo ci) {
		if (Skies.replacesBodies()) ci.cancel();
	}

	@Inject(method = "renderSunMoonAndStars", at = @At("HEAD"), cancellable = true)
	private void fgf$bodies(PoseStack pose, float sun, float moon, float star, MoonPhase phase, float rain, float brightness, CallbackInfo ci) {
		if (Skies.replacesBodies()) ci.cancel();
	}

	@Inject(method = "renderDarkDisc", at = @At("HEAD"), cancellable = true)
	private void fgf$dark(CallbackInfo ci) {
		if (Skies.replacesBodies()) ci.cancel();
	}
}
