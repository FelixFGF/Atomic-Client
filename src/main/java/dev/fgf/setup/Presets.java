package dev.fgf.setup;

import dev.fgf.core.Module;
import dev.fgf.core.Modules;
import dev.fgf.core.Setting;
import dev.fgf.ui.Season;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.server.level.ParticleStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Starting points for modules and game options. */
public final class Presets {
	public record Preset(String name, String icon, String desc) {
	}

	public static final Preset[] ALL = {
			new Preset("PvP", "performance", "Clear view, keystrokes, clicks and totem count. No sky, weather or effects."),
			new Preset("Max FPS", "general", "Every effect off and the game options at their fastest values."),
			new Preset("Pretty", "sky", "Sky, snow, reflections, lyrics and effects. Costs FPS."),
			new Preset("Minimal", "eye", "Only the FPS display. No fog. Everything else stays vanilla."),
			new Preset("Own", "edit", "Keep what is set now and change it yourself."),
	};
	private static final Set<String> BASE = Set.of("interface", "flat_buttons", "menu", "adaptive", "hud_fps", "hotbar", "scoreboard", "player_list", "chat", "advancements", "items", "zoom", "pause_menu", "less", "particles", "totem_pop", "bar_life", "bar_food", "bar_armor", "bar_level", "bar_air", "hud_totem", "hud_effects", "no_fog"),
			PVP = Set.of("hud_ping", "hud_cps", "hud_keys", "hud_armor", "crosshair", "sprint", "hud_server", "warnings", "shulker_view", "redstone", "borderless", "calm_camera", "less", "particles", "crystals", "outline", "name_tags"),
			PRETTY = Set.of("hud_ping", "hud_info", "hud_compass", "hud_clock", "hud_day", "now_playing", "visualizer", "sky", "weather", "reflections", "sky_lyrics", "music", "beat_fx", "emotes", "wings", "hat", "trail", "jump_rings", "hit_fx", "ambient", "aura", "feet", "waypoints", "hud_minimap", "arrival", "borderless", "midnight", "midnight_crown", "redstone", "cape", "warnings", "shulker_view", "freelook", "calm_camera", "less", "particles", "crystals", "outline", "name_tags", "block_edges"),
			/** Not a question of look or speed. A preset must not cut the line to friends. */
			KEEP = Set.of("midnight", "midnight_crown", "relay", "world_host", "discord", "badge", "tiers", "voice", "hey_atomic", "clips", "picture_upload");
	/** How to bring back changed game options, newest last. */
	private static final List<Runnable> UNDO = new ArrayList<>();

	private Presets() {
	}

	private static boolean wants(int i, Module m) {
		return switch (i) {
			case 0 -> BASE.contains(m.id) || PVP.contains(m.id);
			case 1 -> BASE.contains(m.id);
			case 2 -> BASE.contains(m.id) || PRETTY.contains(m.id) || m.id.equals("snow_cover") && Season.date();
			default -> m.id.equals("interface") || m.id.equals("flat_buttons") || m.id.equals("menu") || m.id.equals("hud_fps") || m.id.equals("hud_effects") || m.id.equals("no_fog");
		};
	}

	/** Preset that fits exactly what is switched on now, -1 = own mix. */
	public static int current() {
		for (int i = 0; i < 4; i++) {
			int k = i;
			if (Modules.all().stream().allMatch(m -> m.fixed || KEEP.contains(m.id) || m.enabled() == wants(k, m))) return i; // fixed modules only hold settings
		}
		return -1;
	}

	public static void apply(int i) {
		if (i == 4) return;
		for (Module m : Modules.all()) {
			if (!KEEP.contains(m.id)) m.setEnabled(wants(i, m));
		}
		if (i == 1) fast();
	}

	/** Changes a game option and remembers the old value. */
	public static <T> void option(OptionInstance<T> o, T value) {
		T old = o.get();
		if (old.equals(value)) return;
		UNDO.add(() -> o.set(old));
		o.set(value);
	}

	public static void fast() {
		Options o = Minecraft.getInstance().options;
		option(o.enableVsync(), false);
		option(o.framerateLimit(), 260);
		option(o.cloudStatus(), CloudStatus.OFF);
		option(o.particles(), ParticleStatus.MINIMAL);
		option(o.entityShadows(), false);
		option(o.biomeBlendRadius(), 0);
		option(o.ambientOcclusion(), false);
		option(o.cutoutLeaves(), false);
		option(o.improvedTransparency(), false);
		option(o.weatherRadius(), 3);
		option(o.menuBackgroundBlurriness(), 0);
		option(o.entityDistanceScaling(), 0.75);
		o.save();
	}

	public static int changed() {
		return UNDO.size();
	}

	public static void undo() {
		for (int i = UNDO.size() - 1; i >= 0; i--) UNDO.get(i).run();
		UNDO.clear();
		Minecraft.getInstance().options.save();
	}

	/** Sets one value by name, used by presets, the AI helper and tests. Returns false for unknown names or values out of range. */
	public static boolean set(Setting s, String value) {
		try {
			switch (s) {
				case Setting.Bool b -> b.v = Boolean.parseBoolean(value);
				case Setting.Num n -> n.v = Math.clamp(Double.parseDouble(value), n.min, n.max);
				case Setting.Choice c -> {
					for (int i = 0; i < c.options.length; i++) if (c.options[i].equalsIgnoreCase(value)) {
						c.v = i;
						return true;
					}
					return false;
				}
				case Setting.Color c -> c.v = (int) Long.parseLong(value.replace("#", ""), 16) | (value.length() < 8 ? 0xFF000000 : 0);
				case Setting.Text t -> t.v = value;
				default -> {
					return false;
				}
			}
			return true;
		} catch (NumberFormatException e) {
			return false;
		}
	}
}
