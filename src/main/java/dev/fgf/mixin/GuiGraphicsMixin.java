package dev.fgf.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.fgf.hud.Voice;
import dev.fgf.view.HudScale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** HUD code asks for the size of the screen, which must match the scale it is drawn with. */
@Mixin(GuiGraphics.class)
public abstract class GuiGraphicsMixin {
	/** Every picture that is drawn by file name passes here. Only those of Simple Voice Chat are looked at. */
	@Inject(method = "innerBlit", at = @At("HEAD"), cancellable = true)
	private void fgf$voice(RenderPipeline p, Identifier id, int x0, int x1, int y0, int y1, float u0, float u1, float v0, float v1, int color, CallbackInfo ci) {
		if (Voice.draw((GuiGraphics) (Object) this, id, x0, y0, x1 - x0, y1 - y0)) ci.cancel();
	}

	@Inject(method = "blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V", at = @At("HEAD"), cancellable = true)
	private void fgf$voiceSprite(RenderPipeline p, Identifier id, int x, int y, int w, int h, int color, CallbackInfo ci) {
		if (Voice.sprite((GuiGraphics) (Object) this, id, x, y, w, h)) ci.cancel();
	}

	@Inject(method = "fill(Lcom/mojang/blaze3d/pipeline/RenderPipeline;IIIII)V", at = @At("HEAD"), cancellable = true)
	private void fgf$voiceRow(RenderPipeline p, int x0, int y0, int x1, int y1, int color, CallbackInfo ci) {
		if (Voice.fill((GuiGraphics) (Object) this, x0, y0, x1, y1, color)) ci.cancel();
	}

	@ModifyVariable(method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V", at = @At("HEAD"), argsOnly = true, ordinal = 2)
	private int fgf$voiceText(int color) {
		return Voice.text(color);
	}

	@Inject(method = "guiWidth", at = @At("RETURN"), cancellable = true)
	private void fgf$width(CallbackInfoReturnable<Integer> cir) {
		if (HudScale.factor != 1) cir.setReturnValue(Math.round(cir.getReturnValueI() / HudScale.factor));
	}

	@Inject(method = "guiHeight", at = @At("RETURN"), cancellable = true)
	private void fgf$height(CallbackInfoReturnable<Integer> cir) {
		if (HudScale.factor != 1) cir.setReturnValue(Math.round(cir.getReturnValueI() / HudScale.factor));
	}
}
