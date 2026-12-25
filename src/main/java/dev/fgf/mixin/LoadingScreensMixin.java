package dev.fgf.mixin;

import dev.fgf.menu.Loading;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.GenericWaitingScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every waiting screen of the game shows the same Atomic picture. Its buttons, for example Cancel, stay. */
@Mixin(Screen.class)
public abstract class LoadingScreensMixin {
	@Inject(method = "renderWithTooltipAndSubtitles", at = @At("HEAD"), cancellable = true)
	private void fgf$loading(GuiGraphics g, int mx, int my, float partial, CallbackInfo ci) {
		Screen self = (Screen) (Object) this;
		if (!Loading.active()) return;
		Component what;
		float progress = -1;
		switch (self) {
			case ConnectScreen c -> what = ((LoadingInfo.Connect) c).fgf$status();
			case LevelLoadingScreen l -> {
				what = Component.translatable("multiplayer.downloadingTerrain");
				var info = (LoadingInfo.Level) l;
				if (info.fgf$tracker().hasProgress()) progress = info.fgf$progress();
			}
			case ProgressScreen p -> {
				var info = (LoadingInfo.Progress) p;
				if (info.fgf$stopped()) return; // the original closes itself while drawing
				what = info.fgf$stage() != null ? info.fgf$stage() : info.fgf$header();
				if (info.fgf$percent() > 0) progress = info.fgf$percent() / 100f;
			}
			case GenericMessageScreen m -> what = m.getTitle();
			case GenericWaitingScreen m -> {
				return; // asks the player something
			}
			default -> {
				return;
			}
		}
		Loading.draw(g, what, progress);
		for (var c : self.children()) if (c instanceof AbstractButton b) {
			b.setY((int) (g.guiHeight() * 0.79f));
			b.render(g, mx, my, partial);
		}
		ci.cancel();
	}
}
