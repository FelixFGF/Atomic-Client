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
	public static final String[] HATS = {"None", "Santa hat", "Elf hat", "Antlers", "Candle wreath", "Crown", "Top hat", "Straw hat", "Halo", "Horns", "Headphones", "Supporter spark", "VIP crown", "Nucleus orbit", "Idea bulb", "Beanie", "Atomic cap", "Star hat", "Flower wreath", "Space helmet", "Cat ears", "Cook hat"};
	static final String[] HAT_FILES = {"", "hat_santa", "hat_elf", "hat_antlers", "hat_candles", "hat_crown", "hat_top", "hat_straw", "hat_halo", "hat_horns", "hat_phones", "hat_spark", "hat_vip", "hat_orbit", "hat_idea", "hat_beanie", "hat_cap", "hat_wizard", "hat_flowers", "hat_helmet", "hat_catears", "hat_chef"};
	public static final String[] WINGS = {"None", "Feather wings", "Dragon wings", "Ice wings", "Butterfly wings", "Blade wings"};
	static final String[] WING_FILES = {"", "wings_angel", "wings_dragon", "wings_ice", "wings_butterfly", "wings_mech"};
	public static final String[] BACKS = {"None", "Present", "Guitar", "Skateboard", "Jetpack", "Backpack"};
	static final String[] BACK_FILES = {"", "back_gift", "guitar", "skateboard", "back_jetpack", "back_pack"};
	public static final String[] PETS = {"None", "Snowman", "Penguin", "Robot", "Fox", "Turtle", "Scout drone"};
	static final String[] PET_FILES = {"", "pet_snowman", "pet_penguin", "pet_robot", "pet_fox", "pet_turtle", "pet_drone"};
	public static volatile String[] CAPES = {"None", "Atomic", "Santa", "Snowfall", "Night sky", "Developer", "Supporter", "VIP", "Nucleus", "Co-Creator", "Creator"};
	/** The animated one. */
	public static final int DEV_CAPE = 5;
	static final int SNOWMAN = 1, ROBOT = 3;
	static final String[] CAPE_FILES = {"", "atomic", "santa", "snowfall", "night", "developer", "supporter", "vip", "nucleus", "cocreator", "creator"};

	/** Things that belong to a rank. The relay takes them off everybody else, so changing this list changes only the own screen. */
	private static final Map<String, Integer> NEEDS = Map.of("Creator", 5, "Developer", 9, "Co-Creator", 4, "Idea bulb", 4, "Nucleus", 3, "Nucleus orbit", 3, "VIP", 2, "VIP crown", 2, "Supporter", 1, "Supporter spark", 1);

	/** Hovers beside the player instead of walking. */
	static boolean flies(int pet) {
		return pet == ROBOT || PET_FILES[pet].equals("pet_drone");
	}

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
		if (!dev.fgf.social.Progress.unlocked(thing)) return false; // a reward of the pass whose tier is not reached
		var remote = Catalog.cape(thing);
		if (remote != null) return remote.allowed();
		int need = NEEDS.getOrDefault(thing, 0);
		return need == 0 || dev.fgf.social.Badge.rank(Minecraft.getInstance().getUser().getProfileId()) >= need;
	}

	/** Outfits of other players, filled by the relay. */
	public static final Map<UUID, Outfit> OTHERS = new ConcurrentHashMap<>();
	public static final Outfit own = new Outfit();
	public static Part hat, wings, back, pet, cape;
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
		public Setting.Bool glow, hideOthers, hideMojang;
		/** Only the wings have this one. */
		public final Setting.Bool elytra;

		Part(String id, String name, boolean on, int def, String[] options, boolean sized, String desc) {
			super(id, name, Category.COSMETICS, Cost.LOW, Risk.SAFE, on, desc);
			group("Outfit");
			kind = choice("kind", "Style", def, java.util.Arrays.copyOfRange(options, 1, options.length));
			size = sized ? num("size", "Size", 1, 0.5, 1.8, 0.05, "x") : null;
			elytra = id.equals("wings") ? bool("elytra", "Replace the elytra", true) : null;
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
		pet = Modules.add(new Part("pet", "Pet", false, 0, PETS, true, "A small friend at your side. The robot and the drone fly, the others walk."));
		armor = Modules.add(new Armor());
		Modules.add(new OwnModel());
		Modules.add(new Stance());
	}

	/** Once per tick: takes over the switches. */
	public static void tick() {
		Catalog.tick();
		own.hat = allowed(HATS[hat.worn()]) ? hat.worn() : 0;
		own.wings = allowed(WINGS[wings.worn()]) ? wings.worn() : 0;
		own.back = allowed(BACKS[back.worn()]) ? back.worn() : 0;
		own.pet = allowed(PETS[pet.worn()]) ? pet.worn() : 0;
		own.cape = allowed(CAPES[cape.worn()]) ? cape.worn() : 0;
		own.hatSize = hat.scale();
		own.wingSize = wings.scale();
		own.paint = Emotes.module.paint();
		own.orbit = Emotes.module.orbit();
		walkPets();
	}

	/** Pets walk once per tick, only near you. */
	private static void walkPets() {
		var mc = Minecraft.getInstance();
		if (mc.level == null || mc.isPaused()) return;
		for (var p : mc.level.players()) {
			Outfit o = of(p);
			if (o == null) continue;
			if (o.pet == 0 || p.distanceToSqr(mc.player) > 64 * 64) o.motion.placed = false;
			else o.motion.follow(p, p.yBodyRot, flies(o.pet));
		}
	}

	public static Outfit of(Entity e) {
		var me = Minecraft.getInstance().player;
		if (e == me || e.getId() == puppet) return own;
		return OTHERS.get(e.getUUID());
	}
}
