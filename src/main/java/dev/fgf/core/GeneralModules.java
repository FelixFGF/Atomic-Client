package dev.fgf.core;

import dev.fgf.ui.Anim;
import dev.fgf.ui.FgfScreen;
import dev.fgf.ui.Season;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;

import java.util.Arrays;

/** Settings that are not tied to one feature. */
public final class GeneralModules {
	private GeneralModules() {
	}

	/** Look of all own screens. */
	public static final class Interface extends Module {
		private final Setting.Choice look = choice("look", "Colours", 0, Arrays.stream(Theme.LOOKS).map(Theme.Look::name).toArray(String[]::new));
		private final Setting.Choice corners = choice("corners", "Corners", 0, "Square cut", "Round");
		private final Setting.Bool own = bool("own_accent", "Use my own accent colour", false);
		private final Setting.Color accent = color("accent", "My accent colour", 0xFF00C8FF);
		private final Setting.Num scale = num("scale", "Window size", 1, 0.7, 1.4, 0.05, "x");
		private final Setting.Num solid = num("solid", "Window opacity", 92, 40, 100, 2, "%");
		private final Setting.Bool glass = bool("glass", "Blur the world behind windows", true);
		private final Setting.Choice season = choice("season", "Decoration", 0, "By date", "Christmas", "None", "New Year", "Thanksgiving", "Summer");
		private final Setting.Bool sounds = bool("sounds", "Click sounds", true);
		private final Setting.Choice clickTone = choice("click_sound", "Sound of a click", 0, "Game", "Tick", "Soft", "Glass", "Wood"),
				hoverTone = choice("hover_sound", "Sound when pointing at a button", 1, "Off", "Tick", "Soft", "Glass", "Wood");
		private final Setting.Num soundVolume = num("sound_volume", "Volume of the menu sounds", 60, 10, 100, 5, "%");

		private final Setting.Bool contrast = bool("contrast", "Stronger contrast", false);

		public Interface() {
			super("interface", "Animations", Category.GENERAL, Cost.LOW, Risk.SAFE, true, "Moves windows, switches and pages with springs. Turn it off for an instant interface. Colours and sizes work either way.");
			group("Interface");
		}

		/** Applied every tick whether on or off. */
		public void push() {
			Anim.enabled = on();
			Theme.use(Theme.LOOKS[look.v], own.v ? accent.v | 0xFF000000 : 0);
			Theme.solid = solid.f() / 100;
			Theme.stepped = corners.v == 0;
			if (contrast.v) { // grey text moves towards the main text colour
				Theme.MUTED = Theme.mix(Theme.MUTED, Theme.TEXT, 0.65f);
				Theme.FAINT = Theme.mix(Theme.FAINT, Theme.TEXT, 0.5f);
				Theme.solid = Math.max(Theme.solid, 0.97f);
			}
			FgfScreen.scaleFactor = scale.f();
			Ui.glassEnabled = glass.v;
			Ui.sounds = sounds.v;
			Ui.tones(clickTone.v, hoverTone.v, soundVolume.f() / 100);
			Season.mode = season.v;
		}
	}
}
