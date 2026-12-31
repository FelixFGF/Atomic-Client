package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.fgf.view.Extras;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Own look for vanilla sliders. The first picture is the track, the second one the handle. */
@Mixin(AbstractSliderButton.class)
public abstract class AbstractSliderButtonMixin extends AbstractWidget {
	@Shadow
	protected double value;

	@Unique
	private float fgf$near;

	private AbstractSliderButtonMixin(int x, int y, int w, int h, Component c) {
		super(x, y, w, h, c);
	}

	@WrapOperation(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V"))
	private void fgf$flat(GuiGraphics g, RenderPipeline p, Identifier sprite, int x, int y, int w, int h, int color, Operation<Void> original) {
		if (!Extras.buttons.on()) original.call(g, p, sprite, x, y, w, h, color);
		else if (w == getWidth()) {
			fgf$near = Extras.Buttons.ease(fgf$near, isHoveredOrFocused());
			Extras.buttons.slider(g, x, y, w, h, value, active, fgf$near, alpha);
		}
	}
}
