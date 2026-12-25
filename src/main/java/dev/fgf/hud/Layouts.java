package dev.fgf.hud;

import com.google.gson.JsonObject;
import dev.fgf.core.Config;
import dev.fgf.core.Module;
import dev.fgf.core.Modules;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Ready-made HUD layouts, and the HUD part of a profile as a code. Everything outside the HUD stays as it is. */
public final class Layouts {
	public record Layout(String name, Set<String> parts) {
	}

	public static final List<Layout> ALL = List.of(
			new Layout("Essentials", Set.of("hud_fps", "hud_ping", "hud_info", "hud_compass", "hud_clock", "hud_armor", "hud_effects")),
			new Layout("PvP", Set.of("hud_fps", "hud_ping", "hud_cps", "hud_keys", "hud_armor", "hud_held", "hud_effects", "hud_health")),
			new Layout("Overview", Set.of("hud_fps", "hud_ping", "hud_players", "hud_server", "hud_info", "hud_day", "hud_trip", "hud_clock", "hud_compass", "hud_minimap", "hud_armor", "hud_effects", "hud_inventory", "hud_block")));
	/** Modules that are part of the HUD but not movable parts of their own. */
	private static final Set<String> ALSO = Set.of("hud_style", "hotbar", "scoreboard", "player_list", "bar_life", "bar_food", "bar_armor", "bar_level", "bar_air", "hud_totem");

	private Layouts() {
	}

	private static List<String> ids() {
		List<String> out = new ArrayList<>();
		for (Module m : Modules.all()) if (m instanceof HudModule || ALSO.contains(m.id)) out.add(m.id);
		return out;
	}

	/** The named parts at their own places and sizes, every other movable part off. Looks and colours stay. */
	public static void apply(Layout layout) {
		for (Module m : Modules.all()) {
			if (!(m instanceof HudModule h)) continue;
			boolean in = layout.parts().contains(m.id);
			m.setEnabled(in);
			if (in) {
				h.x.reset();
				h.y.reset();
				h.anchor.reset();
				m.setting("scale").reset();
			}
		}
	}

	/** Only the HUD: places, looks and switches, as they differ from a fresh start. */
	public static JsonObject export() {
		return keep(Config.changes(), ids());
	}

	/** Takes the HUD of a code; false if the code holds none. */
	public static boolean load(JsonObject code) {
		List<String> ids = ids();
		if (keep(code, ids).isEmpty()) return false;
		Config.apply(merge(Config.snapshot(), code, ids));
		return true;
	}

	static JsonObject keep(JsonObject from, List<String> ids) {
		JsonObject out = new JsonObject();
		for (String id : ids) if (from.has(id)) out.add(id, from.get(id));
		return out;
	}

	/** The HUD modules come from the code (missing there = as they came), all others stay. */
	static JsonObject merge(JsonObject now, JsonObject code, List<String> ids) {
		JsonObject out = now.deepCopy();
		for (String id : ids) {
			out.remove(id);
			if (code.has(id)) out.add(id, code.get(id));
		}
		return out;
	}
}
