package dev.fgf.mixin;

import dev.fgf.cars.Cars;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The driver sits behind the camera, but the hands on the wheel are in front of it. */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityCullMixin {
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true, require = 1)
	private void atomic$driver(Entity e, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
		if (Cars.active() && e instanceof net.minecraft.world.entity.player.Player) cir.setReturnValue(true);
	}
}
