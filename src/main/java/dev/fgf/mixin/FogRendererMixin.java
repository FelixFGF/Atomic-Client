package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.fgf.render.Skies;
import dev.fgf.render.Weather;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import net.minecraft.client.renderer.fog.environment.FogEnvironment;
import net.minecraft.world.level.material.FogType;
import org.joml.Vector4f;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Fog in air follows the custom sky and the fog presets. "No fog" clears air, water and lava. Blindness and darkness stay untouched. */
@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
	@Inject(method = "computeFogColor", at = @At("RETURN"))
	private void fgf$tint(Camera camera, float partial, ClientLevel level, int distance, float darken, CallbackInfoReturnable<Vector4f> cir) {
		if (camera.getFluidInCamera() == FogType.NONE) Skies.tintFog(cir.getReturnValue());
		dev.fgf.render.Wet.fog(cir.getReturnValue());
		dev.fgf.view.ClearWater.color(camera, cir.getReturnValue());
	}

	@WrapOperation(method = "setupFog", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/fog/environment/FogEnvironment;setupFog(Lnet/minecraft/client/renderer/fog/FogData;Lnet/minecraft/client/Camera;Lnet/minecraft/client/multiplayer/ClientLevel;FLnet/minecraft/client/DeltaTracker;)V"))
	private void fgf$preset(FogEnvironment env, FogData data, Camera camera, ClientLevel level, float distance, DeltaTracker delta, Operation<Void> original) {
		original.call(env, data, camera, level, distance, delta);
		if (env instanceof AtmosphericFogEnvironment) Weather.fog(data, distance);
	}

	/** skyEnd stays: it is what blends the sky into the horizon. */
	@Inject(method = "setupFog", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/fog/FogData;renderDistanceEnd:F", opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
	private void fgf$clear(Camera camera, int chunks, DeltaTracker delta, float darken, ClientLevel level, CallbackInfoReturnable<Vector4f> cir, @Local FogData data) {
		dev.fgf.view.ClearWater.sight(camera, data);
		if (!Weather.clear(camera)) return;
		data.environmentalStart = data.renderDistanceStart = 1e6f;
		data.environmentalEnd = data.renderDistanceEnd = 2e6f;
	}
}
