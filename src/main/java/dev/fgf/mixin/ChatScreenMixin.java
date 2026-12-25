package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.fgf.hud.Chat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The field for writing slides up and has the look of the client. */
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V"))
	private void fgf$bar(GuiGraphics g, int x0, int y0, int x1, int y1, int color, Operation<Void> original) {
		g.pose().pushMatrix();
		g.pose().translate(0, 18 * Chat.opening());
		if (Chat.self != null && Chat.self.on() && Chat.self.style.v == 1) Chat.field(g, x0, y0, x1, y1);
		else original.call(g, x0, y0, x1, y1, color);
		g.pose().popMatrix();
	}

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V"))
	private void fgf$text(ChatScreen self, GuiGraphics g, int mx, int my, float delta, Operation<Void> original) {
		g.pose().pushMatrix();
		g.pose().translate(0, 18 * Chat.opening());
		original.call(self, g, mx, my, delta);
		g.pose().popMatrix();
	}
}
