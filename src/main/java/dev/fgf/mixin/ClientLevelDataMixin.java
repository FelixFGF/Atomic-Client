package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.fgf.view.Extras;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Other time of day in the picture. The stored time stays what the server sent. */
@Mixin(ClientLevel.ClientLevelData.class)
public abstract class ClientLevelDataMixin {
	@ModifyReturnValue(method = "getDayTime", at = @At("RETURN"))
	private long fgf$time(long world) {
		return !Extras.real && Extras.time != null && Extras.time.on() ? Extras.time.shown(world) : world;
	}
}
