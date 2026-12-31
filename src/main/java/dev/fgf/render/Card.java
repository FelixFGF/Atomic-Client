package dev.fgf.render;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.Locale;

/** How much the graphics card can be asked for: 2 NVIDIA, 1 every other card, 0 no card, the processor paints. */
public final class Card {
	private static int level = -1;

	private Card() {
	}

	public static int level() {
		if (level < 0) {
			var d = RenderSystem.getDevice();
			level = level(d.getVendor() + " " + d.getRenderer());
		}
		return level;
	}

	/** For the tests: as if this computer had another card. */
	public static void pretend(int as) {
		level = as;
	}

	static int level(String name) {
		String s = name.toLowerCase(Locale.ROOT);
		for (String soft : new String[]{"llvmpipe", "softpipe", "swiftshader", "basic render", "gdi generic"}) if (s.contains(soft)) return 0;
		return s.contains("nvidia") ? 2 : 1;
	}
}
