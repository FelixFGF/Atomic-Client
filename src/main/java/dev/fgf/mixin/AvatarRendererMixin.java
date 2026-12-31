package dev.fgf.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.fgf.look.PlayerLook;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hands the outfit to the renderer and moves the body for emotes. */
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
	private void fgf$extract(Avatar avatar, AvatarRenderState state, float partial, CallbackInfo ci) {
		PlayerLook.extract(avatar, state, partial);
		dev.fgf.cars.Cars.seat(avatar, state, partial);
		var worn = state.getData(dev.fgf.look.Outfit.KEY);
		if (worn != null && worn.o.hat > 0 && state.nameTagAttachment != null) state.nameTagAttachment = state.nameTagAttachment.add(0, 0.45 * worn.o.hatSize, 0);
		if (state.nameTag != null) state.nameTag = dev.fgf.view.Names.sign(avatar.getUUID(), dev.fgf.social.Badge.mark(avatar.getId() == dev.fgf.look.Wear.puppet ? net.minecraft.client.Minecraft.getInstance().getUser().getProfileId() : avatar.getUUID(), state.nameTag, true));
	}

	@Inject(method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V", at = @At("TAIL"))
	private void fgf$root(AvatarRenderState state, PoseStack pose, float bodyRot, float scale, CallbackInfo ci) {
		PlayerLook.root(state, pose);
		dev.fgf.cars.Cars.root(state, pose);
	}
}
