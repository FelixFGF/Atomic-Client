package dev.fgf.mixin;

import dev.fgf.look.PlayerLook;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Emote poses, also for armor because it uses the same model class. */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
	private void fgf$pose(AvatarRenderState state, CallbackInfo ci) {
		var worn = state.getData(dev.fgf.look.Outfit.KEY);
		if (worn != null && worn.menu) ((PlayerModel) (Object) this).head.visible = true;
		if (!dev.fgf.cars.Cars.pose((PlayerModel) (Object) this, state)) PlayerLook.pose((PlayerModel) (Object) this, state);
	}
}
