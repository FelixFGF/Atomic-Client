package dev.fgf.mixin;

import dev.fgf.view.Extras;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the hit sound about arrows that hit: the client does not see that itself. */
@Mixin(ClientPacketListener.class)
public class DamageEventMixin {
	@Inject(method = "handleDamageEvent", at = @At("TAIL"), require = 1)
	private void atomic$arrowHit(ClientboundDamageEventPacket packet, CallbackInfo ci) {
		var mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || packet.sourceCauseId() != mc.player.getId() || packet.entityId() == mc.player.getId()) return;
		if (mc.level.getEntity(packet.sourceDirectId()) instanceof AbstractArrow) {
			Extras.HitSound.arrow();
			dev.fgf.hud.Vanilla.crosshair.struck();
		}
	}
}
