package dev.fgf.hud;

import dev.fgf.core.Module.Cost;
import dev.fgf.core.Module.Risk;
import dev.fgf.core.Setting;
import dev.fgf.ui.Draw;
import dev.fgf.ui.Icons;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;

/** The client's sign in a corner of the game, and in the Escape menu. A HUD part like every other: move, size, colour, off. */
public final class Watermark extends HudModule {
	public static Watermark module;
	private final Setting.Choice shows = choice("shows", "Shows", 0, "Logo and name", "Logo only", "Name only");

	Watermark() {
		super("watermark", "Atomic sign", Cost.NONE, Risk.SAFE, true, 1, 1, "The logo and name of Atomic Client in a corner of the screen.");
		module = this;
	}

	@Override
	protected boolean layout(Draw d, boolean demo) {
		float name = d.width(SdfFont.WIDE, "Atomic Client", 9);
		w = shows.v == 1 ? 18 : shows.v == 2 ? name + 12 : name + 28;
		h = 17;
		return true;
	}

	/** In the inventory, chests, furnaces and so on the name always stands bottom left, a little bigger. */
	static void containers() {
		var d = new Draw();
		net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
			if (!(screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)) return;
			net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterRender(screen).register((s, g, mx, my, dt) -> {
				d.begin(g);
				Icons.logo(d, 17, s.height - 22.5f, 18, Theme.logo, Theme.TEXT); // y is the top of the logo: its middle (y + 9) lines up with the middle of the text
				d.text(SdfFont.WIDE, "Atomic Client", 31, s.height - 19, 11, 0xE0FFFFFF);
				d.flush();
			});
		});
	}

	@Override
	protected void paint(Draw d, boolean demo) {
		if (shows.v != 2) Icons.logo(d, shows.v == 1 ? 9 : 11, 2.5f, 12, Theme.logo, color.v);
		if (shows.v != 1) d.text(SdfFont.WIDE, "Atomic Client", shows.v == 2 ? 6 : 21, 4, 9, color.v);
	}
}
