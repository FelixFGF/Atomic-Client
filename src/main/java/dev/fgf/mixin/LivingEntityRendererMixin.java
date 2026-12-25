package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.fgf.social.Badge;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The own name above the head in third person. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
	@ModifyReturnValue(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z", at = @At("RETURN"))
	private boolean fgf$own(boolean shown, LivingEntity e, double distance) {
		return shown || Badge.showOwn(e);
	}
}
