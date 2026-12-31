package dev.fgf.audio;

import dev.fgf.FgfClient;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;

import java.util.concurrent.ThreadLocalRandom;

/** Clicky sounds for keys and mouse buttons. Local only. The files come from tools/key_sounds.py. */
public final class KeySounds extends Module {
	private static final String[] KEYS = {"blue", "brown", "red", "creamy", "typewriter", "bubble", "sticky", "soft", "glass", "wood"};
	private static final String[] MOUSE = {"light", "deep", "snap", "pop", "sticky", "soft"};
	private static final int DOWN = 4, UP = 2, WHEEL = 3;
	/** [set][variation], made once: nothing is looked up while a key is pressed. */
	private static final SoundEvent[][] KEY_DOWN = events("keys", KEYS, "down", DOWN), KEY_UP = events("keys", KEYS, "up", UP),
			MOUSE_DOWN = events("mouse", MOUSE, "down", DOWN), MOUSE_UP = events("mouse", MOUSE, "up", UP), MOUSE_WHEEL = events("mouse", MOUSE, "wheel", WHEEL);
	private static final float[] SPREAD = {0, 0.04f, 0.12f};
	public static KeySounds self;
	/** How many sounds were started and which: read by the game test. */
	public static int played;
	public static String lastEvent = "";

	private final Setting.Bool keyboard = bool("keyboard", "Keyboard", true), left = bool("left", "Left mouse button", true), right = bool("right", "Right mouse button", true),
			middle = bool("middle", "Middle mouse button", true), wheel = bool("wheel", "Mouse wheel", false);
	private final Setting.Choice keySet = choice("keyboard_set", "Keyboard sound", 1, "Blue switch", "Brown switch", "Red switch", "Creamy", "Typewriter", "Bubble", "Sticky", "Soft tap", "Glass", "Wood"),
			leftSet = mouseSet("left_set", "Left click sound", 0), rightSet = mouseSet("right_set", "Right click sound", 1), middleSet = mouseSet("middle_set", "Middle click sound", 3),
			wheelSet = mouseSet("wheel_set", "Wheel sound", 5);
	private final Setting.Num keyVolume = num("keyboard_volume", "Keyboard volume", 45, 5, 100, 5, "%"), leftVolume = num("left_volume", "Left click volume", 45, 5, 100, 5, "%"),
			rightVolume = num("right_volume", "Right click volume", 45, 5, 100, 5, "%"), middleVolume = num("middle_volume", "Middle click volume", 45, 5, 100, 5, "%"),
			wheelVolume = num("wheel_volume", "Wheel volume", 30, 5, 100, 5, "%");
	private final Setting.Bool release = bool("release", "Sound when a key or button comes up", true), repeat = bool("repeat", "Repeat while a key is held", false);
	private final Setting.Choice pitch = choice("pitch", "Pitch variation", 1, "None", "Light", "Strong"), group = choice("group", "Keys", 0, "All keys", "Movement keys", "Number keys of the hotbar");
	private final Setting.Bool world = bool("world", "In the world", true), menus = bool("menus", "In menus", true), chat = bool("chat", "While typing in chat", true);
	private final int[] last = new int[16];
	private final int[] heard = new int[5];
	private boolean primed;

	public KeySounds() {
		super("key_sounds", "Key sounds", Category.MODULES, Cost.NONE, Risk.SAFE, false, "A clean click for every key and mouse button, like a mechanical keyboard. Only you hear it.");
		self = this;
		for (Setting s : new Setting[]{keySet, keyVolume, group, repeat}) s.shown = () -> keyboard.v;
		leftSet.shown = leftVolume.shown = () -> left.v;
		rightSet.shown = rightVolume.shown = () -> right.v;
		middleSet.shown = middleVolume.shown = () -> middle.v;
		wheelSet.shown = wheelVolume.shown = () -> wheel.v;
	}

	private Setting.Choice mouseSet(String id, String name, int def) {
		return choice(id, name, def, "Light click", "Deep click", "Snap", "Pop", "Sticky", "Soft");
	}

	private static SoundEvent[][] events(String kind, String[] sets, String phase, int count) {
		SoundEvent[][] out = new SoundEvent[sets.length][count];
		for (int s = 0; s < sets.length; s++) for (int i = 0; i < count; i++) out[s][i] = SoundEvent.createVariableRangeEvent(FgfClient.id(kind + "." + sets[s] + "_" + phase + (i + 1)));
		return out;
	}

	/** Called first thing in the game's key handler, action: 1 down, 0 up, 2 held down and repeating. */
	public static void key(net.minecraft.client.input.KeyEvent key, int action) {
		if (self != null && self.on()) self.onKey(key, action);
	}

	/** Mouse button 0 left, 1 right, 2 middle. */
	public static void button(int button, int action) {
		if (self != null && self.on()) self.onButton(button, action);
	}

	public static void scroll() {
		if (self != null && self.on() && self.wheel.v && self.where()) self.play(MOUSE_WHEEL, wheelSetOf(self), 0, self.wheelVolume.f(), 1);
	}

	private static int wheelSetOf(KeySounds k) {
		return k.wheelSet.v;
	}

	/** Is the sound wanted in what the player is looking at: the world, a menu or the chat. */
	private boolean where() {
		var screen = Minecraft.getInstance().screen;
		return screen == null ? world.v : screen instanceof ChatScreen ? chat.v : menus.v;
	}

	private void onKey(net.minecraft.client.input.KeyEvent e, int action) {
		int key = e.key();
		if (!keyboard.v || !where() || action == 2 && !repeat.v || action == 0 && !release.v) return;
		if (group.v != 0 && !inGroup(e)) return;
		// big keys sound deeper, the way a long stabilised key does
		boolean big = key == 32 || key == 257 || key == 259 || key == 340 || key == 344 || key == 258 || key == 335;
		play(action == 0 ? KEY_UP : KEY_DOWN, keySet.v, 0, keyVolume.f(), big ? 0.82f : 1);
	}

	private boolean inGroup(net.minecraft.client.input.KeyEvent key) {
		var o = Minecraft.getInstance().options;
		if (group.v == 1) return is(o.keyUp, key) || is(o.keyDown, key) || is(o.keyLeft, key) || is(o.keyRight, key) || is(o.keyJump, key) || is(o.keyShift, key) || is(o.keySprint, key);
		for (var k : o.keyHotbarSlots) if (is(k, key)) return true;
		return false;
	}

	private static boolean is(net.minecraft.client.KeyMapping k, net.minecraft.client.input.KeyEvent key) {
		return k.matches(key);
	}

	private void onButton(int button, int action) {
		if (action > 1 || action == 0 && !release.v || !where()) return;
		var on = button == 0 ? left : button == 1 ? right : button == 2 ? middle : null;
		if (on == null || !on.v) return;
		var set = button == 0 ? leftSet : button == 1 ? rightSet : middleSet;
		var volume = button == 0 ? leftVolume : button == 1 ? rightVolume : middleVolume;
		play(action == 0 ? MOUSE_UP : MOUSE_DOWN, set.v, button + 1, volume.f(), 1);
	}

	private void play(SoundEvent[][] table, int set, int slot, float volume, float tone) {
		SoundEvent[] list = table[Math.min(set, table.length - 1)];
		var rng = ThreadLocalRandom.current();
		int i = list.length == 1 ? 0 : rng.nextInt(list.length - 1);
		// never the one that played last in this slot, so it does not sound like a repeated sample
		int memory = slot * 3 + (table == KEY_UP || table == MOUSE_UP ? 1 : table == MOUSE_WHEEL ? 2 : 0);
		if (memory < last.length) {
			if (i >= last[memory]) i++;
			last[memory] = i;
		}
		float spread = SPREAD[pitch.v];
		float p = tone * (1 + (spread == 0 ? 0 : (rng.nextFloat() * 2 - 1) * spread));
		SoundEvent e = list[i];
		played++;
		lastEvent = e.location().getPath();
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, p, volume / 100));
	}

	/** A set that was just picked is heard once, while the settings are open. */
	@Override
	public void tick() {
		boolean choosing = Minecraft.getInstance().screen instanceof dev.fgf.ui.FgfScreen;
		Setting.Choice[] sets = {keySet, leftSet, rightSet, middleSet, wheelSet};
		for (int i = 0; i < sets.length; i++) {
			if (choosing && primed && sets[i].v != heard[i]) {
				var table = i == 0 ? KEY_DOWN : MOUSE_DOWN;
				float volume = new float[]{keyVolume.f(), leftVolume.f(), rightVolume.f(), middleVolume.f(), wheelVolume.f()}[i];
				play(i == 4 ? MOUSE_WHEEL : table, sets[i].v, 0, volume, 1);
			}
			heard[i] = sets[i].v;
		}
		primed = true;
	}
}
