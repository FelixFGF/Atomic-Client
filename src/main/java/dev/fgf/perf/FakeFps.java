package dev.fgf.perf;

import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Modules;
import dev.fgf.core.Setting;

/** Only the number on the own screen: the real frame rate plus a chosen amount, moving a little so it looks alive. */
public final class FakeFps extends Module {
	private static FakeFps module;
	private final Setting.Num extra = num("extra", "Extra FPS", 300, 0, 5000, 10, " FPS"), wobble = num("wobble", "Movement", 4, 0, 15, 1, " %");
	private double shown;
	private long next;

	private FakeFps() {
		super("fake_fps", "Fake FPS", Category.HUD, Cost.NONE, Risk.SAFE, false, "Shows more FPS than you have: your real FPS plus the extra amount you choose, changing a little over time. Only the numbers on your own screen change, not the speed of the game.");
	}

	public static void register() {
		module = Modules.add(new FakeFps());
	}

	/** The number to show. Fresh values twice a second, in between it slides toward them. */
	public static int shown(int real) {
		var f = module;
		if (f == null || !f.on()) return real;
		long now = System.nanoTime();
		if (now > f.next) {
			f.next = now + 500_000_000L;
			double jitter = 1 + (Math.random() * 2 - 1) * f.wobble.f() / 100;
			f.shown = (real + f.extra.f()) * jitter;
		}
		return (int) Math.max(1, Math.round(f.shown));
	}
}
