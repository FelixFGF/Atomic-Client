package dev.fgf.mixin;

import com.mojang.blaze3d.platform.ScreenManager;
import com.mojang.blaze3d.platform.Window;
import dev.fgf.view.Borderless;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fullscreen as a window without frame. The game keeps its own flag, so F11, the option and saving work as before. */
@Mixin(Window.class)
public abstract class WindowMixin {
	@Shadow
	@Final
	private long handle;
	@Shadow
	@Final
	private ScreenManager screenManager;
	@Shadow
	private boolean fullscreen;
	@Shadow
	private int x, y, width, height, windowedX, windowedY, windowedWidth, windowedHeight;
	@Unique
	private boolean fgf$bare;

	@Inject(method = "setMode", at = @At("HEAD"), cancellable = true)
	private void fgf$borderless(CallbackInfo ci) {
		boolean want = fullscreen && Borderless.active();
		var monitor = want ? screenManager.findBestMonitor((Window) (Object) this) : null;
		if (monitor == null) {
			if (fgf$bare) {
				fgf$bare = false;
				GLFW.glfwSetWindowAttrib(handle, GLFW.GLFW_DECORATED, GLFW.GLFW_TRUE);
				if (fullscreen) { // the original remembers the window size, it must not remember ours
					x = windowedX;
					y = windowedY;
					width = windowedWidth;
					height = windowedHeight;
				}
			}
			return;
		}
		boolean exclusive = GLFW.glfwGetWindowMonitor(handle) != 0L;
		if (!exclusive && !fgf$bare) {
			windowedX = x;
			windowedY = y;
			windowedWidth = width;
			windowedHeight = height;
		}
		var mode = monitor.getCurrentMode();
		x = monitor.getX();
		y = monitor.getY();
		width = mode.getWidth();
		// one row more than the screen: a window that fits exactly is taken for exclusive fullscreen by Windows, then screen
		// share (Discord) freezes on a still picture after tabbing and Alt-Tab flashes black
		height = mode.getHeight() + (net.minecraft.util.Util.getPlatform() == net.minecraft.util.Util.OS.WINDOWS ? 1 : 0);
		fgf$bare = true;
		GLFW.glfwSetWindowAttrib(handle, GLFW.GLFW_DECORATED, GLFW.GLFW_FALSE);
		GLFW.glfwSetWindowMonitor(handle, 0L, x, y, width, height, -1);
		ci.cancel();
	}
}
