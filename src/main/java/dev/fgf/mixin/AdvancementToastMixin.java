package dev.fgf.mixin;

import dev.fgf.hud.Awards;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Own look for advancement messages. */
@Mixin(AdvancementToast.class)
public abstract class AdvancementToastMixin {
	@Shadow
	@Final
	private AdvancementHolder advancement;

	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void fgf$look(GuiGraphics g, Font font, long shown, CallbackInfo ci) {
		dev.fgf.media.ClipEvents.advancement(advancement, advancement.value().display().map(d -> d.getTitle().getString()).orElse(""));
		if (Awards.module != null && Awards.module.draw(g, advancement.value().display().orElse(null), shown)) ci.cancel();
	}
}
