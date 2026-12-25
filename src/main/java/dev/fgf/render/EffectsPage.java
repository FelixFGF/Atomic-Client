package dev.fgf.render;

import com.google.gson.JsonArray;
import dev.fgf.core.Config;
import dev.fgf.core.Module;
import dev.fgf.core.Modules;
import dev.fgf.core.T;
import dev.fgf.ui.Page;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.SwitchPage;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;

import java.util.ArrayList;
import java.util.List;

/** Everything that changes the picture of the world on one page, with one switch for all. */
public final class EffectsPage implements Page {
	private static final String[][] LIST = {
			{"sky", "Own sky", "Stars, lights and colours instead of the normal sky"},
			{"reflections", "Shiny ground and reflections", "Wet looking ground that mirrors the world"},
			{"volume_clouds", "3D clouds", "Clouds with depth to fly through"},
			{"block_edges", "Block edges", "Light shine where blocks meet"},
			{"weather", "Own rain and snow", "Drops, splashes and flakes with wind"},
			{"snow_cover", "Snow on the ground", "Drawn layer of snow"},
			{"mist", "Color haze", "Dense mist in your colours with glowing dust"},
			{"no_fog", "No fog", "Clear view in air, water and lava"},
			{"fog", "Fog distance", "Clear view, haze or thick fog"},
			{"world_look", "Colours of the picture", "Colour strength, contrast and dark edges"},
			{"motion_blur", "Motion blur", "Mixes the last pictures"},
			{"sky_lyrics", "Lyrics in the world", "Words of the song as 3D letters"},
			{"beat_fx", "Beat rings", "Circles and sparks around you on the beat"},
			{"feet", "Foot particles", "Small lights around the feet"},
			{"trail", "Trail", "Traces behind you"}, {"aura", "Aura", "Particles around you"},
			{"hit_fx", "Hit effects", "Particles when you hit something"},
			{"crystals", "End crystals", "Own look of end crystals"}};

	@Override
	public String title() {
		return "Effects";
	}

	private static List<Module> all() {
		var out = new ArrayList<Module>();
		for (String[] l : LIST) if (Modules.get(l[0]) != null) out.add(Modules.get(l[0]));
		return out;
	}

	public static boolean any() {
		return all().stream().anyMatch(Module::enabled);
	}

	/** Off remembers what was on, on brings exactly that back. */
	public static void all(boolean on) {
		if (on) {
			for (var e : Config.list("effects_before")) {
				Module m = Modules.get(e.getAsString());
				if (m != null) m.setEnabled(true);
			}
			return;
		}
		JsonArray before = Config.list("effects_before");
		while (!before.isEmpty()) before.remove(0);
		for (Module m : all()) if (m.enabled()) {
			before.add(m.id);
			m.setEnabled(false);
		}
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		boolean any = any();
		u.text(SdfFont.BOLD, T.t("All effects"), x, y + 3, 12.5f, Theme.TEXT);
		u.text(SdfFont.TEXT, T.t(any ? "One switch turns the picture back to plain Minecraft." : "Everything is off. Switch on to get your effects back."), x, y + 20, 8.8f, Theme.MUTED);
		if (u.toggle(Ui.id("effects-all", 0), any, x + w - 40, y + 8)) all(!any);
		y += 44;
		h -= 44;
		SwitchPage.rows(u, LIST, x, y, w, h);
	}
}
