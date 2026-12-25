package dev.fgf.perf;

import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;

/** Lowers the amount of own effects while the frame time is above the limit and raises it again when there is room. */
public final class Adaptive extends Module {
	private static Adaptive self;
	private static int percent = 100;
	private final Setting.Num limit = num("fps", "Keep at least", 120, 30, 500, 10, " FPS");
	private final Setting.Num floor = num("min", "Lowest effect amount", 20, 0, 100, 10, "%");

	public Adaptive() {
		super("adaptive", "Auto quality", Category.PERFORMANCE, Cost.NONE, Risk.SAFE, true, "Reduces particles, weather and lyrics effects by itself while the frame rate is below your limit.");
		self = this;
	}

	/** Share of own effects to draw, 0..100. */
	public static int percent() {
		return self != null && self.on() ? percent : 100;
	}

	@Override
	public void tick() {
		double fps = FrameStats.recentFps();
		if (fps <= 0) return;
		if (fps < limit.v * 0.97) percent = Math.max(floor.i(), percent - 4);
		else if (fps > limit.v * 1.12) percent = Math.min(100, percent + 1);
	}
}
