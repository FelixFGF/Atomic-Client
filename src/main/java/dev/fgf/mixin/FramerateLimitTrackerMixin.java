package dev.fgf.mixin;

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import dev.fgf.menu.Scenes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Own frame limit for the main menu, vanilla has a fixed 60. */
@Mixin(FramerateLimitTracker.class)
public abstract class FramerateLimitTrackerMixin {
	@ModifyConstant(method = "getFramerateLimit", constant = @Constant(intValue = 60))
	private int fgf$menu(int vanilla) {
		return Scenes.module != null && Scenes.module.on() ? Scenes.module.fps.i() : vanilla;
	}
}
