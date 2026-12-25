package dev.fgf.mixin;

import dev.fgf.view.Builder;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** "Builder flight": the player passes through blocks like a spectator, on both sides of the own world. */
@Mixin(Player.class)
public abstract class NoclipMixin {
	@Inject(method = "tick", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Player;noPhysics:Z", shift = At.Shift.AFTER), require = 1)
	private void atomic$through(CallbackInfo ci) {
		Player self = (Player) (Object) this;
		if (Builder.through(self)) {
			self.noPhysics = true;
			self.setOnGround(false);
		}
	}

	@Inject(method = "updatePlayerPose", at = @At("HEAD"), cancellable = true, require = 1)
	private void atomic$stand(CallbackInfo ci) {
		Player self = (Player) (Object) this;
		if (!Builder.through(self)) return;
		self.setPose(Pose.STANDING); // inside blocks the game would make the player crawl
		ci.cancel();
	}
}
