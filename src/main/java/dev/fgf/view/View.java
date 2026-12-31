package dev.fgf.view;

import dev.fgf.FgfClient;
import dev.fgf.core.Config;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Modules;
import dev.fgf.core.Setting;
import dev.fgf.ui.Spring;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/** Camera, hand and comfort modules. All of them only change what you see or how a key behaves. */
public final class View {
	public static Zoom zoom;
	public static Freelook freelook;
	public static Fullbright fullbright;
	public static Hands hands;
	public static Scales scales;

	private View() {
	}

	public static void register() {
		zoom = Modules.add(new Zoom());
		freelook = Modules.add(new Freelook());
		fullbright = Modules.add(new Fullbright());
		hands = Modules.add(new Hands());
		scales = Modules.add(new Scales());
		Modules.add(new Sprint());
	}

	public static final class Zoom extends Module {
		private final KeyMapping key = FgfClient.key("zoom", GLFW.GLFW_KEY_C);
		private static final String[] WAYS = {"Cut", "Even", "Soft end", "Soft start and end", "Swing"};
		private final Setting.Num factor = num("factor", "Zoom", 4, 1.5, 20, 0.5, "x");
		private final Setting.Choice press = choice("press", "Key", 0, "Hold", "Press on and off");
		private final Setting.Choice in = choice("in", "Zoom in", 2, WAYS);
		private final Setting.Num inTime = num("in_time", "Time to zoom in", 0.25, 0.05, 2, 0.05, " s");
		private final Setting.Choice out = choice("out", "Zoom out", 2, WAYS);
		private final Setting.Num outTime = num("out_time", "Time to zoom out", 0.2, 0.05, 2, 0.05, " s");
		private final Setting.Bool wheel = bool("wheel", "Wheel changes the zoom", true);
		private final Setting.Num step = num("step", "Zoom per wheel step", 18, 5, 60, 1, "%"), soft = num("soft", "Soft wheel", 60, 0, 95, 5, "%");
		private final Setting.Bool keep = bool("keep", "Remember the wheel", false);
		private final Setting.Num mouse = num("mouse", "Slower mouse while zooming", 100, 0, 100, 5, "%");
		private final Setting.Bool film = bool("film", "Gliding camera while zooming", false);
		private double extra = 1, shown = 1; // wheel: wanted and visible
		private float from, at, t = 1; // how far zoomed in: 0 not at all, 1 completely
		private boolean was, toggled, down, filmed;
		private long last;

		Zoom() {
			super("zoom", "Zoom", Category.GENERAL, Cost.NONE, Risk.CAMERA, true, "Hold C to zoom in, the wheel changes how far. In and out each have their own motion and time.");
		}

		private boolean held() {
			boolean now = on() && key.isDown() && Minecraft.getInstance().screen == null;
			if (now && !down) toggled = !toggled;
			down = now;
			if (!on()) toggled = false;
			return press.v == 0 ? now : toggled;
		}

		/** Course of the motion, from 0 at 0 to 1 at 1. */
		public static float ease(int way, float t) {
			return switch (way) {
				case 0 -> 1;
				case 1 -> t;
				case 2 -> 1 - (float) Math.pow(1 - t, 3);
				case 3 -> t * t * t * (t * (t * 6 - 15) + 10);
				default -> 1 + 2.2f * (float) Math.pow(t - 1, 3) + 1.2f * (t - 1) * (t - 1);
			};
		}

		/** Divides the field of view. Called once per frame. */
		public float apply(float fov) {
			long now = System.nanoTime();
			float dt = Math.min(0.1f, (now - last) / 1e9f);
			last = now;
			boolean want = held();
			var options = Minecraft.getInstance().options;
			if (want != was) {
				was = want;
				from = at;
				t = 0;
				if (want && !keep.v) extra = shown = 1;
				if (want && film.v && !options.smoothCamera) options.smoothCamera = filmed = true;
				else if (!want && filmed) options.smoothCamera = filmed = false;
			}
			t = Math.min(1, t + dt / (want ? inTime : outTime).f());
			at = from + ((want ? 1 : 0) - from) * ease((want ? in : out).v, t);
			shown += (extra - shown) * (soft.v == 0 ? 1 : 1 - Math.exp(-dt * 60 * (1 - soft.v / 100)));
			return Math.abs(at) < 0.0005f ? fov : fov / zoom();
		}

		/** Even steps in the picture need even steps of the logarithm. */
		private float zoom() {
			return (float) Math.exp(Math.log(Math.max(1, factor.v * shown)) * at);
		}

		/** Returns true if the wheel was used up by the zoom. */
		public boolean scroll(double d) {
			if (!was || !wheel.v || d == 0) return false;
			double k = 1 + step.v / 100;
			extra = Math.clamp(extra * (d > 0 ? k : 1 / k), 1 / factor.v, 60 / factor.v);
			return true;
		}

		public double mouse(double d) {
			return at > 0.01f ? d * (1 + (1 / zoom() - 1) * mouse.v / 100) : d;
		}
	}

	public static final class Freelook extends Module {
		private final KeyMapping key = FgfClient.key("freelook", GLFW.GLFW_KEY_LEFT_ALT);
		private final Setting.Bool third = bool("third", "Switch to third person", true);
		private boolean active;
		private float yaw, pitch;
		private CameraType before;

		Freelook() {
			super("freelook", "Freelook", Category.GENERAL, Cost.NONE, Risk.CAMERA, false, "Hold left Alt to look around without turning your body. Some servers forbid it, then block it per server.");
		}

		/** Once per frame, before the camera is placed. */
		public void update() {
			var mc = Minecraft.getInstance();
			boolean want = on() && key.isDown() && mc.player != null && mc.screen == null;
			if (want && !active) {
				yaw = mc.player.getYRot();
				pitch = mc.player.getXRot();
				before = mc.options.getCameraType();
				if (third.v) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
			} else if (!want && active && before != null) mc.options.setCameraType(before);
			active = want;
		}

		/** Takes the mouse movement while active. */
		public boolean turn(double dx, double dy) {
			if (!active) return false;
			yaw += (float) dx * 0.15f;
			pitch = Mth.clamp(pitch + (float) dy * 0.15f, -90, 90);
			return true;
		}

		public boolean active() {
			return active;
		}

		public float yaw() {
			return yaw;
		}

		public float pitch() {
			return pitch;
		}
	}

	public static final class Fullbright extends Module {
		private final Setting.Num level = num("level", "Brightness", 100, 30, 100, 5, "%");

		Fullbright() {
			super("fullbright", "Fullbright", Category.GENERAL, Cost.NONE, Risk.INFO, false, "Lights up caves and the night as bright as the day, whatever the time and place. Looks only, no effect on mobs or spawning.");
		}

		/** 0 while off. The darkness of the warden stays: Fullbright fades out with it and back in, at the pace of the effect, so nothing flashes. */
		public static float strength() {
			var p = Minecraft.getInstance().player;
			if (fullbright == null || !fullbright.on()) return 0;
			float dark = p == null ? 0 : p.getEffectBlendFactor(net.minecraft.world.effect.MobEffects.DARKNESS, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
			return fullbright.level.f() / 100 * Math.clamp(1 - dark, 0, 1);
		}

		/**
		 * Versions up to 0.1.9 also pushed the game's brightness slider to 100 and could leave it there, so switching off changed
		 * nothing to see. Now only the light map is touched; a slider still stuck at 100 is put back once.
		 */
		@Override
		protected void onToggle(boolean on) {
			var mc = Minecraft.getInstance();
			if (on || mc.options == null || Config.global.has("gamma_freed") || mc.options.gamma().get() < 0.99) return;
			Config.global.addProperty("gamma_freed", true);
			mc.options.gamma().set(0.5);
			mc.options.save();
		}
	}

	public static final class Hands extends Module {
		public final Setting.Choice style = choice("style", "Swing", 0, "Vanilla", "Smooth", "Spin", "Stab", "Wide slash", "Push", "Hammer", "Backhand", "Flip", "Twist",
				"Heavy cut", "Rising cut", "Wide sweep", "Backhand cut", "Lunge", "Two-handed smash", "Spinning cut", "Quick jab", "Haymaker", "Hammer throw");
		public final Setting.Bool trail = bool("trail", "Light behind the blade", true);
		public final Setting.Bool swing = bool("swing_use", "Swing while using an item", true);
		public final Setting.Bool cooldown = bool("no_cooldown", "No sinking hand on cooldown", true);
		public final Setting.Num x = num("x", "Hand sideways", 0, -0.6, 0.6, 0.02, ""), y = num("y", "Hand height", 0, -0.6, 0.6, 0.02, ""), z = num("z", "Hand depth", 0, -0.8, 0.6, 0.02, ""),
				size = num("size", "Item size", 1, 0.4, 1.6, 0.05, "x");

		Hands() {
			super("hands", "Hand animations", Category.GENERAL, Cost.NONE, Risk.SAFE, false, "Your own swing motion and place of the hand. 1.8 style: no sinking hand on cooldown and a visible swing while eating or blocking. Timing and damage stay vanilla.");
		}

		/** One of the long swings with follow-through, counted from 1. 0 = one of the simple ones. */
		public int fresh() {
			return Math.max(0, style.v - 9);
		}
	}

	private static final class Sprint extends Module {
		private boolean set;

		Sprint() {
			super("sprint", "Toggle sprint", Category.GENERAL, Cost.NONE, Risk.INPUT, false, "Holds the sprint key for you while you walk. The normal vanilla rules for sprinting stay.");
		}

		@Override
		public void tick() {
			var mc = Minecraft.getInstance();
			if (mc.player == null || mc.screen != null) return;
			mc.options.keySprint.setDown(true);
			set = true;
		}

		@Override
		protected void onToggle(boolean on) {
			if (!on && set) Minecraft.getInstance().options.keySprint.setDown(false);
			set = false;
		}
	}

	/** Own GUI scale per kind of screen. The HUD keeps its size, because it is drawn with the difference taken out. */
	public static final class Scales extends Module {
		private final Setting.Choice inventory = pick("inventory", "Inventory"), chest = pick("chest", "Chests"), crafting = pick("crafting", "Crafting"),
				other = pick("other", "Other blocks"), menus = pick("menus", "Menus"), chat = pick("chat", "Chat input"), hud = pick("hud", "HUD and hotbar");

		Scales() {
			super("gui_scale", "GUI scaler", Category.GENERAL, Cost.NONE, Risk.SAFE, true, "A separate GUI scale for every kind of screen. Changing one leaves the hotbar alone and the other way round.");
		}

		private Setting.Choice pick(String id, String name) {
			return choice(id, name, 0, "Like game", "1", "2", "3", "4", "5", "6", "7", "8");
		}

		private Setting.Choice of(Screen s) {
			if (s == null) return hud;
			if (s instanceof ChatScreen) return chat;
			if (s instanceof InventoryScreen || s instanceof CreativeModeInventoryScreen) return inventory;
			if (s instanceof ContainerScreen || s instanceof ShulkerBoxScreen) return chest;
			if (s instanceof CraftingScreen) return crafting;
			return s instanceof AbstractContainerScreen<?> ? other : menus;
		}

		/** Scale for this screen, never larger than what fits in the window. */
		public int scale(Screen s, int vanilla) {
			if (!on()) return vanilla;
			int v = of(s).v;
			var mc = Minecraft.getInstance();
			return v == 0 ? vanilla : Math.min(v, mc.getWindow().calculateScale(0, mc.isEnforceUnicode()));
		}
	}

	private static int vanillaScale() {
		var mc = Minecraft.getInstance();
		return mc.getWindow().calculateScale(mc.options.guiScale().get(), mc.isEnforceUnicode());
	}

	/** Puts the window to the scale of the current screen. Cheap when nothing changes. */
	public static boolean applyScale(Screen s) {
		if (scales == null) return false;
		var w = Minecraft.getInstance().getWindow();
		int want = scales.scale(s, vanillaScale());
		if (want == w.getGuiScale()) return false;
		w.setGuiScale(want);
		return true;
	}

	/** Size factor for the HUD while a screen with another scale is open. */
	public static float hudFactor() {
		if (scales == null || Minecraft.getInstance().screen == null || !scales.on()) return 1;
		return scales.scale(null, vanillaScale()) / (float) Minecraft.getInstance().getWindow().getGuiScale();
	}
}
