package dev.fgf.ui;

import dev.fgf.core.Module;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.Map;

/** The game item that stands for a module in the grid. Resource packs change these pictures like everywhere else. */
final class Tokens {
	private static final Map<String, Item> ITEMS = new HashMap<>();
	private static final Map<String, ItemStack> STACKS = new HashMap<>();

	private Tokens() {
	}

	static ItemStack of(Module m) {
		return STACKS.computeIfAbsent(m.id, k -> new ItemStack(ITEMS.getOrDefault(k, switch (m.category) {
			case HUD -> Items.ITEM_FRAME;
			case COSMETICS -> Items.ARMOR_STAND;
			case SKY -> Items.ENDER_EYE;
			case MUSIC -> Items.JUKEBOX;
			case PERFORMANCE -> Items.REDSTONE;
			case SOCIAL -> Items.NAME_TAG;
			default -> Items.COMPARATOR;
		})));
	}

	private static void put(String id, Item item) {
		ITEMS.put(id, item);
	}

	static {
		put("bar_air", Items.TURTLE_HELMET);
		put("bar_armor", Items.IRON_CHESTPLATE);
		put("bar_food", Items.COOKED_BEEF);
		put("bar_level", Items.EXPERIENCE_BOTTLE);
		put("bar_life", Items.GOLDEN_APPLE);
		put("hud_arrows", Items.ARROW);
		put("hud_chunks", Items.GRASS_BLOCK);
		put("hud_combo", Items.BLAZE_ROD);
		put("hud_cooldown", Items.IRON_AXE);
		put("hud_count", Items.BUNDLE);
		put("hud_cpu", Items.COMPARATOR);
		put("hud_dimension", Items.NETHERRACK);
		put("hud_entities", Items.EGG);
		put("hud_light", Items.TORCH);
		put("hud_memory", Items.BOOKSHELF);
		put("hud_pack", Items.PAINTING);
		put("hud_reach", Items.TRIDENT);
		put("hud_saturation", Items.GOLDEN_CARROT);
		put("hud_session", Items.BLUE_BED);
		put("hud_speed", Items.SUGAR);
		put("hud_state", Items.LEATHER_BOOTS);
		put("hud_stopwatch", Items.CLOCK);
		put("hud_totem", Items.TOTEM_OF_UNDYING);
		put("hud_vertical", Items.LADDER);
		put("hud_weather", Items.WATER_BUCKET);
		put("hud_xp", Items.LAPIS_LAZULI);
		put("advancements", Items.KNOWLEDGE_BOOK);
		put("chat", Items.WRITABLE_BOOK);
		put("glass_fx", Items.TINTED_GLASS);
		put("hud_style", Items.PAINTING);
		put("armor_alarm", Items.BELL);
		put("shulker_view", Items.SHULKER_BOX);
		put("item_lock", Items.TRIPWIRE_HOOK);
		put("hotbar", Items.BUNDLE);
		put("crosshair", Items.TARGET);
		put("waypoints", Items.LODESTONE);
		put("redstone", Items.REDSTONE);
		put("bow_charge", Items.BOW);
		put("bow_path", Items.SPECTRAL_ARROW);
		put("clean_f3", Items.COMMAND_BLOCK);
		put("effect_particles", Items.DRAGON_BREATH);
		put("less", Items.FEATHER);
		put("particles", Items.BLAZE_POWDER);
		put("outline", Items.GLASS);
		put("hit_range", Items.DIAMOND_SWORD);
		put("shield_state", Items.SHIELD);
		put("hud_inventory", Items.CHEST);
		put("hud_pickups", Items.HOPPER);
		put("hud_graph", Items.DAYLIGHT_DETECTOR);
		put("hud_death", Items.SKELETON_SKULL);
		put("hud_trip", Items.MINECART);
		put("hud_minimap", Items.FILLED_MAP);
		put("hud_ping_graph", Items.REPEATER);
		put("hud_fps", Items.REDSTONE_TORCH);
		put("hud_info", Items.MAP);
		put("hud_armor", Items.IRON_CHESTPLATE);
		put("hud_held", Items.IRON_PICKAXE);
		put("hud_effects", Items.BREWING_STAND);
		put("hud_keys", Items.OAK_BUTTON);
		put("hud_compass", Items.COMPASS);
		put("hud_health", Items.GOLDEN_APPLE);
		put("hud_ping", Items.ENDER_PEARL);
		put("hud_players", Items.PLAYER_HEAD);
		put("hud_server", Items.BEACON);
		put("hud_clock", Items.CLOCK);
		put("hud_day", Items.SUNFLOWER);
		put("hud_cps", Items.LEVER);
		put("hud_helmet", Items.DIAMOND_HELMET);
		put("hud_chestplate", Items.DIAMOND_CHESTPLATE);
		put("hud_leggings", Items.DIAMOND_LEGGINGS);
		put("hud_boots", Items.DIAMOND_BOOTS);
		put("hud_block", Items.GRASS_BLOCK);
		put("warnings", Items.TNT);
		put("scoreboard", Items.OAK_SIGN);
		put("player_list", Items.BOOK);
		put("watermark", Items.NETHER_STAR);
		put("hat", Items.TURTLE_HELMET);
		put("wings", Items.ELYTRA);
		put("cape", Items.BLUE_BANNER);
		put("back", Items.BUNDLE);
		put("pet", Items.BONE);
		put("trail", Items.FIREWORK_ROCKET);
		put("path_trace", Items.STRING);
		put("aura", Items.END_CRYSTAL);
		put("jump_rings", Items.SLIME_BALL);
		put("feet", Items.SOUL_LANTERN);
		put("footprints", Items.LEATHER_BOOTS);
		put("petals", Items.CHERRY_LEAVES);
		put("item_glow", Items.GLOWSTONE_DUST);
		put("ambient", Items.GLOW_LICHEN);
		put("flying_lines", Items.END_ROD);
		put("voice", Items.GOAT_HORN);
		put("discord", Items.PAPER);
		put("world_host", Items.END_PORTAL_FRAME);
		put("relay", Items.CONDUIT);
		put("tiers", Items.IRON_SWORD);
		put("arrow_models", Items.TIPPED_ARROW);
		put("critical_mass", Items.NETHER_STAR);
		put("own_model", Items.CREEPER_HEAD);
		put("stance", Items.LEATHER_CHESTPLATE);
		put("hide_armor", Items.GOLDEN_CHESTPLATE);
		put("hit_fx", Items.FIRE_CHARGE);
		put("crystals", Items.END_CRYSTAL);
		put("glass_hand", Items.LIGHT_BLUE_STAINED_GLASS);
		put("ripples", Items.HEART_OF_THE_SEA);
		put("hit_sound", Items.NOTE_BLOCK);
		put("puppet", Items.FISHING_ROD);
		put("adaptive", Items.REDSTONE_TORCH);
		put("volume_clouds", Items.WHITE_WOOL);
		put("block_edges", Items.SEA_LANTERN);
		put("world_look", Items.SPYGLASS);
		put("motion_blur", Items.SUGAR);
		put("mist", Items.COBWEB);
		put("shader_look", Items.PRISMARINE_CRYSTALS);
		put("weather", Items.WATER_BUCKET);
		put("snow_cover", Items.SNOW_BLOCK);
		put("fog", Items.GRAY_STAINED_GLASS);
		put("no_fog", Items.GLASS_BOTTLE);
		put("reflections", Items.ICE);
		put("clear_water", Items.PRISMARINE_SHARD);
		put("time_changer", Items.CLOCK);
		put("midnight", Items.FIREWORK_ROCKET);
		put("totem_pop", Items.TOTEM_OF_UNDYING);
		put("interface", Items.PAINTING);
		put("sneak", Items.LEATHER_BOOTS);
		put("clips", Items.ITEM_FRAME);
		put("picture_upload", Items.MAP);
		put("pause_menu", Items.IRON_DOOR);
		put("menu", Items.OAK_DOOR);
		put("arrival", Items.ELYTRA);
		put("borderless", Items.GLASS_PANE);
		put("builder", Items.BRUSH);
		put("calm_camera", Items.HONEY_BOTTLE);
		put("flat_buttons", Items.STONE_BUTTON);
		put("zoom", Items.SPYGLASS);
		put("fullbright", Items.TORCH);
		put("hands", Items.SHEARS);
		put("sprint", Items.RABBIT_FOOT);
		put("gui_scale", Items.SCAFFOLDING);
		put("music", Items.MUSIC_DISC_CAT);
		put("visualizer", Items.NOTE_BLOCK);
		put("beat_fx", Items.FIREWORK_STAR);
		put("sky_lyrics", Items.WRITTEN_BOOK);
		put("hey_atomic", Items.SCULK_SENSOR);
		put("key_sounds", Items.OAK_BUTTON);
	}
}
