package dev.fgf.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Links to shared Atomic pictures open in the game instead of the browser. */
@Mixin(Screen.class)
public abstract class LinkClickMixin {
	@Inject(method = "clickUrlAction", at = @At("HEAD"), cancellable = true, require = 1)
	private static void atomic$picture(Minecraft mc, Screen screen, java.net.URI uri, CallbackInfoReturnable<Boolean> info) {
		if (dev.fgf.social.Shots.click(uri)) info.setReturnValue(true);
	}
}
