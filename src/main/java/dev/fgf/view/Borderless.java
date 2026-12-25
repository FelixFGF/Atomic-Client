package dev.fgf.view;

import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.mixin.WindowInvoker;
import net.minecraft.client.Minecraft;

/** F11 and the fullscreen option open a window without a frame that fills the screen. Alt and Tab then change at once, without a black screen. */
public final class Borderless extends Module {
	private static Borderless self;
	private final Setting.Bool start = bool("start", "Start the game this way", false);
	private boolean before, begun;

	public Borderless() {
		super("borderless", "Borderless fullscreen", Category.GENERAL, Cost.NONE, Risk.SAFE, true, "Fullscreen as a window: other programs and a second monitor stay usable. F11 switches it. Off uses the exclusive fullscreen of the game.");
		self = this;
		group("Window");
	}

	public static boolean active() {
		return self != null && self.enabled();
	}

	@Override
	public void tick() {
		var mc = Minecraft.getInstance();
		var w = mc.getWindow();
		if (!begun) {
			begun = true;
			before = enabled();
			if (before && start.v && !w.isFullscreen()) w.toggleFullScreen();
			else if (before && w.isFullscreen()) apply(mc);
		}
		if (before != enabled()) {
			before = enabled();
			if (w.isFullscreen()) apply(mc);
		}
	}

	private static void apply(Minecraft mc) {
		((WindowInvoker) (Object) mc.getWindow()).fgf$mode();
		mc.resizeDisplay();
	}
}
