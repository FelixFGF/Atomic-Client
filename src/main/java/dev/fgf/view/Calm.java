package dev.fgf.view;

import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;

/** Quiet camera for fights. The options of the game itself stay as they are, so switching this off brings everything back. */
public final class Calm extends Module {
	private static Calm self;
	private final Setting.Bool tilt = bool("tilt", "No tilt when you take damage", true), fov = bool("fov", "No zoom from speed, bow and potions", true), bob = bool("bob", "No bobbing while walking", true);

	public Calm() {
		super("calm_camera", "No camera shake", Category.GENERAL, Cost.NONE, Risk.SAFE, true, "Made for PvP: no damage tilt, no changing field of view, no bobbing. The options of the game are not changed.");
		self = this;
		group("Camera");
	}

	public static boolean tilt() {
		return self != null && self.on() && self.tilt.v;
	}

	public static boolean fov() {
		return self != null && self.on() && self.fov.v;
	}

	public static boolean bob() {
		return self != null && self.on() && self.bob.v;
	}
}
