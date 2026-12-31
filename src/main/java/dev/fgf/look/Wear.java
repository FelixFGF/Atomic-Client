package dev.fgf.look;

import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Modules;
import dev.fgf.core.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import java.util.List;
import dev.fgf.FgfClient;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Your outfit. Others see it only through the relay, and only with their own Atomic Client. */
public final class Wear {
	public static final String[] HATS = {"None", "Santa hat", "Elf hat", "Antlers", "Candle wreath", "Crown", "Top hat", "Straw hat", "Halo", "Horns", "Headphones", "Supporter spark", "VIP crown", "Nucleus orbit", "Idea bulb", "Beanie", "Atomic cap", "Star hat", "Flower wreath", "Space helmet", "Cat ears", "Cook hat", "Quantum Helmet", "Plasma Visor", "Cyber Mask", "Holographic Crown", "Void Halo", "Energy Horns"};
	public static final String[] HAT_FILES = {"", "hat_santa", "hat_elf", "hat_antlers", "hat_candles", "hat_crown", "hat_top", "hat_straw", "hat_halo", "hat_horns", "hat_phones", "hat_spark", "hat_vip", "hat_orbit", "hat_idea", "hat_beanie", "hat_cap", "hat_wizard", "hat_flowers", "hat_helmet", "hat_catears", "hat_chef", "hat_quantum", "hat_plasma", "hat_cyber", "hat_holo", "hat_voidhalo", "hat_energyhorns"};
	/** No longer offered. The models are still there, who wears one wears nothing. */
	public static final java.util.Set<String> GONE = java.util.Set.of("Party Hat 2027", "Sparkler Tiara", "Glasses 2027", "Top Hat Midnight", "Champagne Barrel");
	public static final String[] WINGS = {"None", "Feather wings", "Dragon wings", "Ice wings", "Butterfly wings", "Blade wings"};
	static final String[] WING_FILES = {"", "wings_angel", "wings_dragon", "wings_ice", "wings_butterfly", "wings_mech"};
	public static final String[] BACKS = {"None", "Present", "Guitar", "Skateboard", "Jetpack", "Backpack", "Mechanical Wings", "Energy Backpack", "Reactor Backpack", "Firework Backpack", "Portal Ring", "Shoulder Reactor", "Mini Satellite", "Crystal Shards", "Jet Pack"};
	public static final String[] BACK_FILES = {"", "back_gift", "guitar", "skateboard", "back_jetpack", "back_pack", "back_wings_mech", "back_energy", "back_reactor", "back_firework", "back_portal", "back_shoulder", "back_satellite", "back_shards", "back_jetpack2"};
	/** From this index on, backs are big: they replace wings and cape instead of sharing the place. */
	static final int BULKY = 6;
	public static final String[] PETS = {"None", "Snowman", "Penguin", "Robot", "Fox", "Turtle", "Scout drone", "Mini Drone", "Orbiting Energy Cores", "Quantum Ring", "Floating Eye Robot", "Tiny Dragon", "Paper Lantern", "Ghost", "Baby Slime", "Clockwork Owl", "Snow Fox"};
	public static final String[] PET_FILES = {"", "pet_snowman", "pet_penguin", "pet_robot", "pet_fox", "pet_turtle", "pet_drone", "pet_minidrone", "pet_cores", "pet_qring", "pet_eyebot", "pet_dragon", "pet_lantern", "pet_ghost", "pet_slime", "pet_owl", "pet_snowfox"};
	/** Full outfits: body, arms and legs follow the limbs of the player. */
	public static final String[] OUTFITS = {"None", "Atomic Core", "Plasma", "Quantum", "Dark Matter", "Cybernetic", "Void Walker", "Reactor", "Celestial", "Singularity", "Neon Overdrive", "Frozen Reactor", "Infernal", "Chrono", "Crystal Overlord", "Shadow Protocol", "Headless"};
	public static final String[] OUTFIT_FILES = {"", "outfit_atomic", "outfit_plasma", "outfit_quantum", "outfit_darkmatter", "outfit_cyber", "outfit_voidwalker", "outfit_reactor", "outfit_celestial", "outfit_singularity", "outfit_neon", "outfit_frozen", "outfit_infernal", "outfit_chrono", "outfit_crystal", "outfit_shadow", ""};
	public static volatile String[] CAPES = {"None", "Atomic", "Santa", "Snowfall", "Night sky", "Developer", "Supporter", "VIP", "Nucleus", "Co-Creator", "Media", "Closed Beta", "Owner", "Public Beta"};
	/** The animated one. */
	public static final int DEV_CAPE = 5;
	static final String[] CAPE_FILES = {"", "atomic", "santa", "snowfall", "night", "developer", "supporter", "vip", "nucleus", "cocreator", "media", "beta", "owner", "public"};
	/** The sheet of light that moves over a cape, null = a still one. */
	static String glow(int cape) {
		return cape == DEV_CAPE ? "developer" : cape >= 10 && cape < CAPE_FILES.length ? CAPE_FILES[cape] : null;
	}
	/** The cape of the beta testers: only for them, never by rank, level or the Journey. The relay checks it as well. */
	public static final String BETA = "Closed Beta", PUBLIC_BETA = "Public Beta";

	/** Things that belong to a rank. The relay takes them off everybody else, so changing this list changes only the own screen. */
	private static final Map<String, Integer> NEEDS = Map.ofEntries(Map.entry("Media", 5), Map.entry("Owner", 9), Map.entry("Developer", 9), Map.entry("Co-Creator", 4), Map.entry("Idea bulb", 4), Map.entry("Nucleus", 3), Map.entry("Nucleus orbit", 3), Map.entry("VIP", 2), Map.entry("VIP crown", 2), Map.entry("Supporter", 1), Map.entry("Supporter spark", 1));

	/** Capes from the catalog join the list, at the end. Capes never leave it, so indices stay valid. */
	static void addCapes(List<String> names) {
		var all = new java.util.ArrayList<>(java.util.Arrays.asList(CAPES));
		boolean grew = false;
		for (String n : names) if (!all.contains(n)) {
			all.add(n);
			grew = true;
		}
		if (!grew) return;
		CAPES = all.toArray(String[]::new);
		if (cape != null) cape.kind.setOptions(java.util.Arrays.copyOfRange(CAPES, 1, CAPES.length));
	}

	/** The picture of a cape: from the client, or from the catalog. */
	public static net.minecraft.resources.Identifier capeTexture(int i) {
		var remote = Catalog.texture(CAPES[Math.min(i, CAPES.length - 1)]);
		if (remote != null) return remote;
		return FgfClient.id("textures/cape/" + CAPE_FILES[i < CAPE_FILES.length ? i : 1] + ".png");
	}

	public static boolean allowed(String thing) {
		// the relay knows one beta right so far: it opens both beta capes
		if (thing.equals(BETA) || thing.equals(PUBLIC_BETA)) return dev.fgf.social.Progress.self().beta();
		if (!dev.fgf.social.Progress.unlocked(thing)) return false; // a reward of the pass whose tier is not reached
		var remote = Catalog.cape(thing);
		if (remote != null) return remote.allowed();
		int need = NEEDS.getOrDefault(thing, 0);
		return need == 0 || dev.fgf.social.Badge.rank(Minecraft.getInstance().getUser().getProfileId()) >= need;
	}

	/** Is it worn right now, or on the emote wheel? */
	public static boolean uses(String type, String name) {
		return switch (type) {
			case "hat" -> HATS[hat.worn()].equals(name);
			case "wings" -> WINGS[wings.worn()].equals(name);
			case "cape" -> CAPES[cape.worn()].equals(name);
			case "back" -> BACKS[back.worn()].equals(name);
			case "pet" -> PETS[pet.worn()].equals(name);
			case "outfit" -> OUTFITS[outfit.worn()].equals(name);
			case "emote" -> Emotes.ALL.stream().anyMatch(e -> e.name.equals(name) && Emotes.starred(e));
			default -> false;
		};
	}

	/** Outfits of other players, filled by the relay. */
	public static final Map<UUID, Outfit> OTHERS = new ConcurrentHashMap<>();
	public static final Outfit own = new Outfit();
	public static Part hat, wings, back, pet, cape, outfit;
	public static Armor armor;
	/** Entity ids of the local test puppet, it wears what you wear. */
	public static int puppet = Integer.MIN_VALUE;

	private Wear() {
	}

	/** One thing to wear. */
	public static final class Part extends Module {
		public final Setting.Choice kind;
		public final Setting.Num size;
		/** Only the cape has these. */
		public Setting.Num length, width, wind;
		public Setting.Color tint;
		public Setting.Bool glow, hideOthers, hideMojang, hideArmor;
		/** Only the wings have this one. */
		public final Setting.Bool elytra;
		/** Only the pet has this one. */
		public Setting.Bool firstPerson;

		Part(String id, String name, boolean on, int def, String[] options, boolean sized, String desc) {
			super(id, name, Category.COSMETICS, Cost.LOW, Risk.SAFE, on, desc);
			group("Outfit");
			kind = choice("kind", "Style", def, java.util.Arrays.copyOfRange(options, 1, options.length));
			size = sized ? num("size", "Size", 1, 0.5, 1.8, 0.05, "x") : null;
			elytra = id.equals("wings") ? bool("elytra", "Replace the elytra", true) : null;
			if (id.equals("pet")) firstPerson = bool("first_person", "Show in first person", true);
			if (id.equals("outfit")) hideArmor = bool("hide_armor", "Hide armor under the outfit", true);
			if (id.equals("cape")) {
				length = num("length", "Length", 1, 0.6, 1.3, 0.05, "x");
				width = num("width", "Width", 1, 0.6, 1.3, 0.05, "x");
				wind = num("wind", "Wind", 1, 0, 3, 0.25, "x");
				tint = color("tint", "Tint", 0xFFFFFFFF);
				glow = bool("glow", "Glows in the dark", false);
				hideOthers = bool("hide_others", "Hide capes of other Atomic players", false);
				hideMojang = bool("hide_mojang", "Hide Mojang capes", false);
			}
		}

		int worn() {
			return on() ? kind.v + 1 : 0;
		}

		float scale() {
			return size == null ? 1 : size.f();
		}
	}

	/** Hides your own armor on your own screen, so the outfit stays visible. */
	public static final class Armor extends Module {
		public final Setting.Bool head = bool("head", "Helmet", true), chest = bool("chest", "Chestplate", true), legs = bool("legs", "Leggings", false), feet = bool("feet", "Boots", false), others = bool("others", "Also for other players", false);

		Armor() {
			super("hide_armor", "Hide armor", Category.COSMETICS, Cost.NONE, Risk.SAFE, false, "Only on your screen: your own armor, and if you like the armor of other players. Protection and what others see stay the same.");
			group("Outfit");
		}
	}

	public static void register() {
		hat = Modules.add(new Part("hat", "Hat", true, 8, HATS, true, "Own 3D models on your head."));
		wings = Modules.add(new Part("wings", "Wings", true, 1, WINGS, true, "Wings that flap, glide while you fall and spread while you run."));
		cape = Modules.add(new Part("cape", "Cape", false, 0, CAPES, false, "Own capes with soft cloth movement. Replaces the Mojang cape on your screen."));
		back = Modules.add(new Part("back", "On the back", false, 0, BACKS, false, "Carry something on your back."));
		pet = Modules.add(new Part("pet", "Pet", false, 0, PETS, true, "A small friend that lives around you: it strolls, plays, washes itself, sleeps, swims and plays with the pets of other Atomic players. Only a picture, nothing is sent to the server."));
		outfit = Modules.add(new Part("outfit", "Outfit", false, 0, OUTFITS, false, "A full set for body, arms and legs. It moves with you and fits over or instead of armor."));
		armor = Modules.add(new Armor());
		Modules.add(new OwnModel());
		Modules.add(new Stance());
		Pets.register();
	}

	/** Once per tick: takes over the switches. */
	public static void tick() {
		Catalog.tick();
		own.hat = allowed(HATS[hat.worn()]) ? hat.worn() : 0;
		own.wings = allowed(WINGS[wings.worn()]) ? wings.worn() : 0;
		own.back = allowed(BACKS[back.worn()]) ? back.worn() : 0;
		own.pet = allowed(PETS[pet.worn()]) ? pet.worn() : 0;
		own.cape = allowed(CAPES[cape.worn()]) ? cape.worn() : 0;
		own.outfit = allowed(OUTFITS[outfit.worn()]) ? outfit.worn() : 0;
		own.hatSize = hat.scale();
		own.wingSize = wings.scale();
		own.paint = Emotes.module.paint();
		own.orbit = Emotes.module.orbit();
		Pets.tick();
	}

	public static Outfit of(Entity e) {
		var me = Minecraft.getInstance().player;
		if (e == me || e.getId() == puppet) return own;
		return OTHERS.get(e.getUUID());
	}
}
