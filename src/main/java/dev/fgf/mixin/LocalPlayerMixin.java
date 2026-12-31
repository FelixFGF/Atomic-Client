package dev.fgf.mixin;

import dev.fgf.hud.ItemLock;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Item lock: the drop key while walking around. */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
	@Inject(method = "drop", at = @At("HEAD"), cancellable = true, require = 1)
	private void fgf$lock(boolean all, CallbackInfoReturnable<Boolean> ci) {
		if (ItemLock.stop(((LocalPlayer) (Object) this).getInventory().getSelectedItem())) ci.setReturnValue(false);
	}
}
