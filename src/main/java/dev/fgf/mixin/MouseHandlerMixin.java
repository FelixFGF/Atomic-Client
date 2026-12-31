package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.fgf.hud.Clicks;
import dev.fgf.view.View;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts real clicks and lets zoom and freelook use the mouse. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	@Inject(method = "onButton", at = @At("HEAD"))
	private void fgf$count(long window, MouseButtonInfo button, int action, CallbackInfo ci) {
		if (action == 1 && Minecraft.getInstance().screen == null) Clicks.press(button.button());
		dev.fgf.audio.KeySounds.button(button.button(), action);
	}

	@Inject(method = "onScroll", at = @At("HEAD"), require = 1)
	private void fgf$tick(long window, double dx, double dy, CallbackInfo ci) {
		if (dy != 0) dev.fgf.audio.KeySounds.scroll();
	}

	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void fgf$zoom(long window, double dx, double dy, CallbackInfo ci) {
		if (Minecraft.getInstance().screen == null && View.zoom.scroll(dy)) ci.cancel();
	}

	@WrapOperation(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
	private void fgf$turn(LocalPlayer player, double dx, double dy, Operation<Void> original) {
		if (!View.freelook.turn(dx, dy)) original.call(player, View.zoom.mouse(dx), View.zoom.mouse(dy));
	}
}
