package dev.fgf.mixin;

import dev.fgf.menu.Scenes;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vanilla screens outside a world get the chosen menu scene instead of the panorama. */
@Mixin(Screen.class)
public abstract class ScreenMixin {
	@Inject(method = "renderPanorama", at = @At("HEAD"), cancellable = true)
	private void fgf$scene(GuiGraphics g, float partial, CallbackInfo ci) {
		if (!Scenes.module.on()) return;
		Scenes.show(1.25f);
		ci.cancel();
	}

	/** The buttons in the line of a new screenshot. */
	@org.spongepowered.asm.mixin.injection.Inject(method = "defaultHandleGameClickEvent", at = @org.spongepowered.asm.mixin.injection.At("HEAD"), cancellable = true)
	private static void fgf$shot(net.minecraft.network.chat.ClickEvent e, net.minecraft.client.Minecraft mc, net.minecraft.client.gui.screens.Screen screen,
			org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		if (dev.fgf.media.Gallery.shotClick(e) || dev.fgf.hud.Chat.goClick(e)) ci.cancel();
	}
}
