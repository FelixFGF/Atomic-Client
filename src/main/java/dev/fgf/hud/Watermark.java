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
	public final Setting.Bool pause = bool("in_pause", "Also in the Escape menu", true);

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

	@Override
	protected void paint(Draw d, boolean demo) {
		if (shows.v != 2) Icons.logo(d, shows.v == 1 ? 9 : 11, 2.5f, 12, Theme.logo, color.v);
		if (shows.v != 1) d.text(SdfFont.WIDE, "Atomic Client", shows.v == 2 ? 6 : 21, 4, 9, color.v);
	}
}
