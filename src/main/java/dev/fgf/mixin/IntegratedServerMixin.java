package dev.fgf.mixin;

import dev.fgf.social.Host;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.client.server.LanServerPinger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.net.InetAddress;

/** A world opened for friends listens only on this PC and is not announced in the home network. "Open to LAN" stays vanilla. */
@Mixin(IntegratedServer.class)
public abstract class IntegratedServerMixin {
	@ModifyArg(method = "publishServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/ServerConnectionListener;startTcpServerListener(Ljava/net/InetAddress;I)V"), index = 0)
	private InetAddress fgf$thisPc(InetAddress all) {
		return Host.opening ? InetAddress.getLoopbackAddress() : all;
	}

	@Redirect(method = "publishServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/server/LanServerPinger;start()V"))
	private void fgf$quiet(LanServerPinger pinger) {
		if (!Host.opening) pinger.start();
	}
}
