package dev.fgf.mixin;

import dev.fgf.view.Extras;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The own hit sound stands in for the one of the game, wherever that one comes from. */
@Mixin(SoundEngine.class)
public class SoundEngineMixin {
	@Inject(method = "play", at = @At("HEAD"), cancellable = true, require = 1)
	private void atomic$ownHit(SoundInstance s, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
		if (Extras.HitSound.replaces(s.getIdentifier(), s.getX(), s.getY(), s.getZ())) cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
	}
}
