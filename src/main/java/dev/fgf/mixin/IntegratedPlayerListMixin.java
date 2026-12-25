package dev.fgf.mixin;

import dev.fgf.social.Host;
import net.minecraft.client.server.IntegratedPlayerList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.players.NameAndId;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.net.SocketAddress;

/** Only invited accounts get into a world opened for friends. */
@Mixin(IntegratedPlayerList.class)
public abstract class IntegratedPlayerListMixin {
	@Inject(method = "canPlayerLogin", at = @At("HEAD"), cancellable = true)
	private void fgf$onlyInvited(SocketAddress from, NameAndId who, CallbackInfoReturnable<Component> info) {
		if (((IntegratedPlayerList) (Object) this).getServer().isSingleplayerOwner(who)) return;
		Component no = Host.refuse(who.id(), who.name());
		if (no != null) info.setReturnValue(no);
	}
}
