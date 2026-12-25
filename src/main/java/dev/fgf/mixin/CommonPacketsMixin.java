package dev.fgf.mixin;

import dev.fgf.social.Host;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.network.protocol.common.ClientboundTransferPacket;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * In the world of a friend the game must not call any other address: a changed host could otherwise send a guest to an own server
 * or let the game load a pack from there and read the internet address of the guest.
 */
@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class CommonPacketsMixin {
	@Shadow
	@Final
	protected Connection connection;
	@Shadow
	@Final
	protected ServerData serverData;

	@Inject(method = "handleTransfer", at = @At("HEAD"), cancellable = true)
	private void fgf$noTransfer(ClientboundTransferPacket packet, CallbackInfo info) {
		if (!Host.visiting(serverData)) return;
		connection.disconnect(Component.literal(dev.fgf.core.T.t("The world wanted to send you to another server. Atomic Client stopped that to protect your address.")));
		info.cancel();
	}

	@Inject(method = "handleResourcePackPush", at = @At("HEAD"), cancellable = true)
	private void fgf$noPackLink(ClientboundResourcePackPushPacket packet, CallbackInfo info) {
		if (!Host.visiting(serverData)) return;
		connection.send(new ServerboundResourcePackPacket(packet.id(), ServerboundResourcePackPacket.Action.DECLINED));
		info.cancel();
	}
}
