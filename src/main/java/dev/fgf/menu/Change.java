package dev.fgf.menu;

import dev.fgf.ui.Anim;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** The way from one menu picture to the next: the old one moves on and fades while the new one is already there. */
public final class Change {
	private static final float LENGTH = 0.42f;
	/** Set by the back button and Escape, the picture then moves the other way. */
	public static boolean back;
	private static long start;
	private static float way;

	private Change() {
	}

	/** Called for every screen change. */
	public static void screen(Screen old, Screen next) {
		if (old == null || next == null || old == next || Minecraft.getInstance().level != null) return;
		if (next instanceof MenuScreen) back = true;
		begin();
	}

	static void begin() {
		if (!Anim.enabled || Scenes.module == null || !Scenes.module.change.v || Scenes.closing() || !Scenes.keep()) return;
		way = back ? -1 : 1;
		back = false;
		start = System.nanoTime();
	}

	/** After the interface was drawn. */
	public static void draw() {
		float t = start == 0 ? 1 : (System.nanoTime() - start) / 1e9f / LENGTH;
		if (t < 1) Scenes.fade(Anim.outCubic(t), way);
		else start = 0;
	}
}
