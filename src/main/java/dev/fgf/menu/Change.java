package dev.fgf.menu;

import dev.fgf.ui.Anim;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** The way from one menu picture to the next: the old one moves on and fades while the new one is already there. */
public final class Change {
	private static final float LENGTH = 0.36f;
	private static float length = LENGTH;
	/** Set by the back button and Escape, the picture then moves the other way. */
	public static boolean back;
	private static long start;
	private static float way, mouseX = 0.5f, mouseY = 0.5f;
	private static int kind, last;

	private Change() {
	}

	/** Called for every screen change. */
	public static void screen(Screen old, Screen next) {
		if (old == null || next == null || old == next || Minecraft.getInstance().level != null) return;
		if (next instanceof MenuScreen) back = true;
		begin();
	}

	/** The background changes: the new one breaks through the old one, from the mouse, in a way that fits the pair and never twice the same. */
	static void scene(int from, int to, float x, float y) {
		int pick = 1 + Math.floorMod(from * 3 + to * 5 + (int) (System.nanoTime() / 1_000_000L), 4);
		if (pick == last) pick = 1 + pick % 4;
		last = pick;
		if (begin(pick, 0.44f)) {
			mouseX = x;
			mouseY = 1 - y;
		}
	}

	static void begin() {
		begin(0, LENGTH);
	}

	private static boolean begin(int how, float seconds) {
		if (!active() || Scenes.closing() || !Scenes.keep()) return false;
		way = back ? -1 : 1;
		back = false;
		kind = how;
		length = seconds;
		mouseX = mouseY = 0.5f;
		start = Anim.now();
		return true;
	}

	/** Passages are on: the way out of a page is the passage, not a second fade. */
	public static boolean active() {
		return Anim.show() && Scenes.module != null && Scenes.module.on() && Minecraft.getInstance().level == null;
	}

	public static boolean running() {
		return start != 0 && (Anim.now() - start) / 1e9f < length;
	}

	/** After the interface was drawn. */
	public static void draw() {
		float t = start == 0 ? 1 : (Anim.now() - start) / 1e9f / length;
		if (t < 1) Scenes.fade(kind == 0 ? Anim.outCubic(t) : t, way, kind, mouseX, mouseY);
		else {
			start = 0;
			kind = 0;
		}
	}
}
