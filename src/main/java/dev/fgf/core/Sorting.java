package dev.fgf.core;

import java.util.ArrayList;
import java.util.List;

/** The one place that decides where a module stands in the settings: category, heading, modules in their order. */
public final class Sorting {
	private record Block(Category category, String heading, String... ids) {
	}

	private static final Block[] ORDER = {
			new Block(Category.HUD, "Life and hotbar", "bar_life", "bar_food", "bar_armor", "bar_level", "bar_air", "hud_totem", "hotbar", "crosshair", "hud_health", "hud_saturation", "hud_effects", "warnings", "hud_xp"),
			new Block(Category.HUD, "Chat and lists", "chat", "player_list", "scoreboard", "advancements"),
			new Block(Category.HUD, "Fight", "hud_keys", "hud_cps", "hud_combo", "hud_reach", "hud_arrows", "hud_armor", "hud_helmet", "hud_chestplate", "hud_leggings", "hud_boots", "hud_mainhand", "hud_offhand", "armor_alarm", "hud_held", "hud_inventory", "hud_pickups"),
			new Block(Category.HUD, "World", "hud_info", "hud_compass", "hud_minimap", "waypoints", "hud_day", "hud_block", "redstone", "hud_speed", "hud_death", "hud_light", "hud_weather", "hud_trip"),
			new Block(Category.HUD, "Game and PC", "watermark", "hud_fps", "hud_graph", "hud_ping", "hud_players", "hud_server", "hud_clock", "hud_session", "hud_stopwatch", "hud_memory", "hud_pack"),
			new Block(Category.MODULES, "Items", "item_lock", "items", "item_glow", "glass_hand", "hands", "shulker_view"),
			new Block(Category.MODULES, "Hits", "hit_fx", "ripples", "hit_sound", "crystals", "bow_charge", "bow_path"),
			new Block(Category.MODULES, "Sound", "key_sounds"),
			new Block(Category.MODULES, "Clear view", "less", "totem_pop", "particles", "outline"),
			new Block(Category.MODULES, "Outfit", "wings", "hat", "cape", "back", "pet", "own_model", "arrow_models", "hit_range", "fake_fps", "shield_state", "glass_fx", "hide_armor", "stance"),
			new Block(Category.MODULES, "Around me", "feet", "beat_fx", "aura", "trail", "path_trace", "jump_rings", "footprints", "petals", "ambient", "flying_lines"),
			new Block(Category.MODULES, "Name", "name_tags", "badge", "tiers"),
			new Block(Category.MODULES, "Emotes", "emotes", "critical_mass", "midnight_crown", "puppet"),
			new Block(Category.MODULES, "Sky", "sky", "volume_clouds", "time_changer", "midnight"),
			new Block(Category.MODULES, "Weather and fog", "no_fog", "fog", "mist", "weather", "snow_cover", "clear_water"),
			new Block(Category.MODULES, "Light and picture", "reflections", "block_edges", "world_look", "motion_blur", "fullbright"),
			new Block(Category.MODULES, "Music", "music", "now_playing", "visualizer"),
			new Block(Category.MODULES, "Lyrics", "sky_lyrics"),
			new Block(Category.MODULES, "Friends", "relay", "world_host", "discord", "voice"),
			new Block(Category.MODULES, "Atomic AI", "hey_atomic"),
			new Block(Category.MODULES, "Camera", "zoom", "freelook", "arrival", "calm_camera"),
			new Block(Category.MODULES, "Controls", "sprint", "sneak"),
			new Block(Category.MODULES, "Menus", "interface", "menu", "pause_menu", "gui_scale", "flat_buttons"),
			new Block(Category.MODULES, "Window", "borderless"),
			new Block(Category.MODULES, "Pictures and clips", "clips", "picture_upload"),
			new Block(Category.MODULES, "Performance", "adaptive"),
	};

	private Sorting() {
	}

	/** Returns the modules nobody sorted, they keep the place they were made with. */
	public static List<String> apply() {
		int n = 0;
		List<String> rest = new ArrayList<>();
		for (Block b : ORDER) for (String id : b.ids) {
			Module m = Modules.get(id);
			if (m == null) continue;
			m.category = b.category;
			m.group = b.heading;
			m.order = ++n;
		}
		for (Module m : Modules.all()) if (m.order == 0) {
			m.order = 1000;
			if (m.category != Category.HUD) m.category = Category.MODULES;
			rest.add(m.id);
		}
		return rest;
	}
}
