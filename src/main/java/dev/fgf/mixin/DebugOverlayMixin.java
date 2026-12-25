package dev.fgf.mixin;

import dev.fgf.view.CleanF3;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** "Clean F3 screen" draws in place of the game's text. */
@Mixin(DebugScreenOverlay.class)
public class DebugOverlayMixin {
	@Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 1)
	private void atomic$clean(GuiGraphics g, CallbackInfo ci) {
		if (CleanF3.draw(g)) ci.cancel();
	}
}
