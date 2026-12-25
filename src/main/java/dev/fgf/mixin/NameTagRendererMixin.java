package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.fgf.view.Names;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.feature.NameTagFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Own background behind names. Texts, order and visibility stay those of the game. */
@Mixin(NameTagFeatureRenderer.class)
public abstract class NameTagRendererMixin {
	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;drawInBatch(Lnet/minecraft/network/chat/Component;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)V"))
	private void fgf$name(Font font, Component text, float x, float y, int color, boolean shadow, Matrix4f pose, MultiBufferSource out, Font.DisplayMode mode, int back, int light, Operation<Void> original) {
		if (!Names.begin(text)) {
			original.call(font, text, x, y, color, shadow, pose, out, mode, back, light);
			return;
		}
		boolean through = mode == Font.DisplayMode.SEE_THROUGH;
		if (through || color != -1) { // the bright second pass has none in the game either
			Names.back(pose, out, through, x, y, font.width(text), light);
			// Mods that collect drawing calls sort them by kind, then the background can end up above the text. So it is drawn right now.
			if (out instanceof MultiBufferSource.BufferSource b) b.endBatch(through ? RenderTypes.textBackgroundSeeThrough() : RenderTypes.textBackground());
		}
		original.call(font, text, x, y, Names.tone(color), Names.shadowed() && !through, pose, out, mode, 0, light);
	}
}
