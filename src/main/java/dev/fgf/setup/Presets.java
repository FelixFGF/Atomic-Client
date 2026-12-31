package dev.fgf.setup;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.fgf.core.Config;
import dev.fgf.core.Module;
import dev.fgf.core.Modules;
import dev.fgf.core.Setting;
import dev.fgf.hud.HudModule;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.server.level.ParticleStatus;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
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
			new Preset("Pretty", "sky", "The look of the client: ringed planet, wet ground, morning mist and the plasma hand. Costs FPS."),
			new Preset("Minimal", "eye", "Only the FPS display. No fog. Everything else stays vanilla."),
			new Preset("Own", "edit", "Keep what is set now and change it yourself."),
	};
	/** The one we recommend. */
	public static final int PRETTY = 2;
	private static final Set<String> BASE = Set.of("interface", "flat_buttons", "adaptive", "hud_fps", "hotbar", "scoreboard", "player_list", "chat", "advancements", "items", "zoom", "less", "particles", "totem_pop", "bar_life", "bar_food", "bar_armor", "bar_level", "bar_air", "hud_parts", "hud_totem", "hud_effects", "no_fog"),
			PVP = Set.of("hud_ping", "hud_cps", "hud_keys", "hud_armor", "crosshair", "sprint", "hud_server", "warnings", "shulker_view", "redstone", "borderless", "calm_camera", "less", "particles", "crystals", "outline", "name_tags"),
			MINIMAL = Set.of("interface", "flat_buttons", "hud_fps", "hud_effects", "hud_parts", "no_fog"),
			/** Not a question of look or speed. A preset must not cut the line to friends, and which menus you see is your own choice. */
			KEEP = Set.of("midnight", "midnight_crown", "relay", "world_host", "discord", "badge", "tiers", "voice", "hey_atomic", "clips", "picture_upload", "menu", "pause_menu", "item_lock"),
			/** Pretty is a whole look. These say nothing about it and stay as they are, a preset never switches them. */
			OWN = Set.of("borderless", "fake_fps", "bow_path", "hat", "cape"), // bow_path warns of server bans itself, hat and cape are the owner's own choice
			/** Moved or hidden parts at the hotbar would end up in the wrong place when a preset swaps the bars. */
			BARS = Set.of("bar_life", "bar_food", "bar_armor", "bar_level", "bar_air", "hud_totem", "hotbar", "hud_parts"), PLACES = Set.of("move_x", "move_y", "off_x", "off_y", "off_scale", "scale", "width", "height", "full", "x", "y", "anchor");
	private static JsonObject pretty;
	/** All modules before the first preset, and what they were right after the last one. */
	private static JsonObject before, after;
	/** How to bring back changed game options, newest last. */
	private static final List<Runnable> UNDO = new ArrayList<>();

	private Presets() {
	}

	/** Every value of the preset "Pretty" that differs from a fresh start, as a profile holds it. */
	public static JsonObject pretty() {
		if (pretty == null) try (var in = Presets.class.getResourceAsStream("/assets/atomic-client/presets/pretty.json")) {
			pretty = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		return pretty;
	}

	private static boolean wants(int i, Module m) {
		return switch (i) {
			case 0 -> BASE.contains(m.id) || PVP.contains(m.id);
			case 1 -> BASE.contains(m.id);
			case PRETTY -> pretty().get(m.id) instanceof JsonObject o && o.has("on") ? o.get("on").getAsBoolean() : m.defaultOn;
			default -> MINIMAL.contains(m.id);
		};
	}

	private static boolean leaves(int i, Module m) {
		return m.fixed || KEEP.contains(m.id) || i == PRETTY && OWN.contains(m.id); // fixed modules only hold settings
	}

	/** Preset that fits exactly what is switched on now, -1 = own mix. */
	public static int current() {
		for (int i = 0; i < 4; i++) {
			int k = i;
			if (Modules.all().stream().allMatch(m -> leaves(k, m) || m.enabled() == wants(k, m))) return i;
		}
		return -1;
	}

	public static void apply(int i) {
		if (i == 4) return;
		JsonObject now = Config.snapshot().deepCopy();
		if (before == null || !now.equals(after)) before = now; // several presets in a row are one step
		for (Module m : Modules.all()) {
			if (!leaves(i, m)) m.setEnabled(wants(i, m));
			boolean bar = BARS.contains(m.id);
			for (Setting s : m.settings) if (bar && (PLACES.contains(s.id) || s.id.matches(".*_(x|y|scale|show)")) || m instanceof HudModule && PLACES.contains(s.id)) s.reset();
		}
		if (i == 1) fast();
		if (i == PRETTY) for (Module m : Modules.all()) {
			if (!(pretty().get(m.id) instanceof JsonObject o)) continue;
			for (Setting s : m.settings) {
				if (s instanceof Setting.Key || s instanceof Setting.Text) continue;
				if (o.has(s.id)) s.load(o.get(s.id));
				else if (!KEEP.contains(m.id)) s.reset();
			}
		}
		after = Config.snapshot().deepCopy();
	}

	/** True while back() has something to bring back. */
	public static boolean canBack() {
		return before != null;
	}

	/** Every module and game option as it was before the preset. */
	public static void back() {
		if (before != null) Config.apply(before);
		before = after = null;
		undo();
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
