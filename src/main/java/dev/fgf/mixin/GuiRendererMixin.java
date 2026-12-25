package dev.fgf.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import dev.fgf.menu.Scenes;
import dev.fgf.ui.Draw;
import dev.fgf.ui.Glass;
import net.minecraft.client.gui.render.GuiRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The glass needs the finished world image, and pooled vertices may only be reused after the interface was drawn. */
@Mixin(GuiRenderer.class)
public abstract class GuiRendererMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void fgf$backdrop(GpuBufferSlice fog, CallbackInfo ci) {
		dev.fgf.render.Lens.ripples.draw();
		dev.fgf.render.Grade.draw();
		dev.fgf.render.FinalePass.lens();
		Scenes.draw();
		Glass.capture();
	}

	@Inject(method = "render", at = @At("TAIL"))
	private void fgf$release(GpuBufferSlice fog, CallbackInfo ci) {
		Draw.endFrame();
		dev.fgf.menu.Change.draw();
		Scenes.grab();
		dev.fgf.media.Clips.frame();
	}
}
