package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.fgf.view.Calm;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Field of view stays the same while running, drawing a bow or under effects. The spyglass keeps working. */
@Mixin(AbstractClientPlayer.class)
public abstract class FovModifierMixin {
	@ModifyReturnValue(method = "getFieldOfViewModifier", at = @At("RETURN"))
	private float fgf$calm(float fov) {
		return Calm.fov() && !((AbstractClientPlayer) (Object) this).isScoping() ? 1 : fov;
	}
}
