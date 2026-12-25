package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.fgf.hud.Chat;
import net.minecraft.client.GuiMessageTag;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Background of chat lines, entrance of new ones and the marks at the edge. */
@Mixin(targets = {"net.minecraft.client.gui.components.ChatComponent$DrawingBackgroundGraphicsAccess", "net.minecraft.client.gui.components.ChatComponent$DrawingFocusedGraphicsAccess"})
public abstract class ChatLinesMixin {
	@WrapOperation(method = "fill", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V"))
	private void fgf$line(GuiGraphics g, int x0, int y0, int x1, int y1, int color, Operation<Void> original) {
		int c = Chat.line(color);
		if (c != 0) original.call(g, x0, y0, x1, y1, c);
	}

	@WrapOperation(method = "handleMessage", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/ActiveTextCollector$Parameters;withOpacity(F)Lnet/minecraft/client/gui/ActiveTextCollector$Parameters;"))
	private ActiveTextCollector.Parameters fgf$enter(ActiveTextCollector.Parameters p, float opacity, Operation<ActiveTextCollector.Parameters> original, @Local(argsOnly = true) FormattedCharSequence text) {
		float f = Chat.fresh(text);
		if (f <= 0) return original.call(p, opacity);
		return original.call(p.withPose(new Matrix3x2f(p.pose()).translate(Chat.slide(f), 0)), opacity * (1 - f));
	}

	@WrapMethod(method = "handleTag")
	private void fgf$mark(int x0, int y0, int x1, int y1, float opacity, GuiMessageTag tag, Operation<Void> original) {
		if (Chat.self == null || !Chat.self.on() || Chat.self.bars.v || Chat.marked(tag)) original.call(x0, y0, x1, y1, opacity, tag);
	}
}
