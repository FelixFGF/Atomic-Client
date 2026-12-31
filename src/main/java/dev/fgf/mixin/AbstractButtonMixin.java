package dev.fgf.mixin;

import dev.fgf.view.Extras;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Supplier;

/** Own look for vanilla buttons, only the background picture is replaced. */
@Mixin(AbstractButton.class)
public abstract class AbstractButtonMixin extends AbstractWidget {
	@Shadow
	private Supplier<Boolean> overrideRenderHighlightedSprite;

	@Unique
	private float fgf$near;

	private AbstractButtonMixin(int x, int y, int w, int h, Component c) {
		super(x, y, w, h, c);
	}

	@Inject(method = "renderDefaultSprite", at = @At("HEAD"), cancellable = true)
	private void fgf$flat(GuiGraphics g, CallbackInfo ci) {
		if (!Extras.buttons.on()) return;
		fgf$near = Extras.Buttons.ease(fgf$near, overrideRenderHighlightedSprite != null ? overrideRenderHighlightedSprite.get() : isHoveredOrFocused());
		Extras.buttons.button(g, getX(), getY(), getWidth(), getHeight(), active, fgf$near, alpha);
		ci.cancel();
	}
}
