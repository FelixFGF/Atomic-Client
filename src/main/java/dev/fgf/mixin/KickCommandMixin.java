package dev.fgf.mixin;

import dev.fgf.social.Host;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The host of an own world can use /kick on guests, also with commands switched off. */
@Mixin(ClientPacketListener.class)
public class KickCommandMixin {
	@Inject(method = "sendCommand", at = @At("HEAD"), cancellable = true)
	private void atomic$kick(String command, CallbackInfo ci) {
		if (Host.kickCommand(command)) ci.cancel();
	}
}
