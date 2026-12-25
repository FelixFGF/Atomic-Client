package dev.fgf.mixin;

import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Read access to what the waiting screens know. */
public final class LoadingInfo {
	private LoadingInfo() {
	}

	@Mixin(ConnectScreen.class)
	public interface Connect {
		@Accessor("status")
		Component fgf$status();
	}

	@Mixin(LevelLoadingScreen.class)
	public interface Level {
		@Accessor("loadTracker")
		LevelLoadTracker fgf$tracker();

		@Accessor("smoothedProgress")
		float fgf$progress();
	}

	@Mixin(ProgressScreen.class)
	public interface Progress {
		@Accessor("header")
		Component fgf$header();

		@Accessor("stage")
		Component fgf$stage();

		@Accessor("progress")
		int fgf$percent();

		@Accessor("stop")
		boolean fgf$stopped();
	}
}
