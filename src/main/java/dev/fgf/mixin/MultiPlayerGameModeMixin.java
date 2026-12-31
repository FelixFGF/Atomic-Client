package dev.fgf.mixin;

import dev.fgf.hud.ItemLock;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Item lock: a locked item on the mouse is not thrown by clicking beside the window. */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
	@Inject(method = "handleInventoryMouseClick", at = @At("HEAD"), cancellable = true, require = 1)
	private void fgf$lock(int container, int slot, int button, ClickType type, Player player, CallbackInfo ci) {
		if (slot == -999 && type == ClickType.PICKUP && ItemLock.stop(player.containerMenu.getCarried())) ci.cancel();
	}
}
