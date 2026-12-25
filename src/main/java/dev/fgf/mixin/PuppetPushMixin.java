package dev.fgf.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The test puppet is not on the server. If it pushed the player, the server would see a movement it cannot explain, and an anti-cheat
 * pulls the player back.
 */
@Mixin(LivingEntity.class)
public abstract class PuppetPushMixin {
	@Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true, require = 1)
	private void atomic$noPush(CallbackInfo info) {
		if (((LivingEntity) (Object) this).getId() == dev.fgf.view.Puppet.ID) info.cancel();
	}
}
