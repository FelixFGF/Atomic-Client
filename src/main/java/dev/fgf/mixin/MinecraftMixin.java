package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.fgf.perf.FrameStats;
import dev.fgf.view.View;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Frame clock and a GUI scale per screen. */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	@Shadow
	@Nullable
	public Screen screen;

	/** While the mirrors of a car are drawn the world goes into their picture. */
	@com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "getMainRenderTarget", at = @At("RETURN"))
	private com.mojang.blaze3d.pipeline.RenderTarget fgf$mirror(com.mojang.blaze3d.pipeline.RenderTarget main) {
		return dev.fgf.cars.Mirror.target(main);
	}

	@Inject(method = "runTick", at = @At("TAIL"))
	private void fgf$frame(boolean tick, CallbackInfo ci) {
		FrameStats.frame();
	}

	@Inject(method = "setScreen", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;screen:Lnet/minecraft/client/gui/screens/Screen;", opcode = 181, shift = At.Shift.AFTER))
	private void fgf$scale(Screen next, CallbackInfo ci) {
		View.applyScale(screen);
	}

	/** The title screen is ours, every other screen stays. */
	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
	private Screen fgf$title(Screen next) {
		next = dev.fgf.menu.MenuScreen.replace(dev.fgf.menu.BetaGate.guard(next));
		dev.fgf.menu.Change.screen(screen, next);
		return next;
	}

	/** Alt+F4 and the cross of the window play the closing effect first. A second time closes at once. */
	@ModifyExpressionValue(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;shouldClose()Z"))
	private boolean fgf$close(boolean asked) {
		if (!asked || !dev.fgf.menu.Scenes.delay()) return asked;
		org.lwjgl.glfw.GLFW.glfwSetWindowShouldClose(((Minecraft) (Object) this).getWindow().handle(), false);
		return false;
	}

	@ModifyExpressionValue(method = "resizeDisplay", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;calculateScale(IZ)I"))
	private int fgf$resize(int vanilla) {
		return View.scales == null ? vanilla : View.scales.scale(screen, vanilla);
	}
}
