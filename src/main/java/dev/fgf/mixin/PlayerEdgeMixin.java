package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Somebody who sneaks on the roof of a car stops at its edge, not everywhere. */
@Mixin(Player.class)
public abstract class PlayerEdgeMixin {
	@ModifyReturnValue(method = "canFallAtLeast", at = @At("RETURN"))
	private boolean fgf$cars(boolean falls, double dx, double dz, double down) {
		return falls && !dev.fgf.cars.Solid.holds((Player) (Object) this, dx, dz, down);
	}
}
