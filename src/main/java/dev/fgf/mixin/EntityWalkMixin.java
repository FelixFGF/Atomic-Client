package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Players and mobs walk against cars and stand on them. */
@Mixin(Entity.class)
public abstract class EntityWalkMixin {
	@ModifyReturnValue(method = "collide", at = @At("RETURN"))
	private Vec3 fgf$cars(Vec3 got, Vec3 want) {
		return dev.fgf.cars.Solid.limit((Entity) (Object) this, want, got);
	}
}
