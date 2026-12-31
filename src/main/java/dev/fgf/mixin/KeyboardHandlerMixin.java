package dev.fgf.mixin;

import dev.fgf.audio.KeySounds;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Key sounds: before anything else reacts, so the click is not late. */
@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
	@Inject(method = "keyPress", at = @At("HEAD"), cancellable = true, require = 1)
	private void fgf$click(long window, int action, KeyEvent event, CallbackInfo ci) {
		KeySounds.key(event, action);
		// F3 + key is a debug shortcut of the game (F3+B, F3+G, F3+H ...): never swallowed by the car keys, or the game takes F3 alone on release
		boolean f3 = org.lwjgl.glfw.GLFW.glfwGetKey(window, org.lwjgl.glfw.GLFW.GLFW_KEY_F3) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
		if (!f3 && dev.fgf.cars.Cars.key(event.key(), action)) ci.cancel();
	}
}
