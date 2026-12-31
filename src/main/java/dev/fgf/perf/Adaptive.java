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

	/** Switch it on to apply the best values for this PC now; it falls back to off by itself. */
	private final Setting.Bool best = bool("best", "Best for this PC", false);
	private static final String[] HEAVY = {"reflections", "shader_look", "glass_hand", "flying_lines", "mist"};
	private int warm;

	public Adaptive() {
		super("adaptive", "Auto quality", Category.PERFORMANCE, Cost.NONE, Risk.SAFE, true, "Reduces particles, weather and lyrics effects by itself while the frame rate is below your limit.");
		self = this;
	}

	/** Share of own effects to draw, 0..100. */
	public static int percent() {
		return self != null && self.on() ? percent : 100;
	}

	/** 0 = strong PC, 1 = middle, 2 = weak: from the measured frame rate and the graphics card. */
	private static int grade(double fps) {
		var d = com.mojang.blaze3d.systems.RenderSystem.getDevice();
		String card = (d.getRenderer() + " " + d.getVendor()).toLowerCase(java.util.Locale.ROOT);
		for (String w : new String[]{"gdi generic", "llvmpipe", "microsoft basic", "swiftshader", "software rasterizer", "d3d12 (microsoft"}) if (card.contains(w)) return 2;
		boolean integrated = card.contains("uhd") || card.contains("iris") || card.contains("intel(r) hd") || card.contains("intel hd") || card.contains("radeon(tm) graphics") || card.contains("radeon graphics") || card.contains("vega") || card.contains("adreno") || card.contains("apple m");
		if (fps > 0 && fps < 45 || integrated && fps < 90) return 2;
		return fps > 0 && fps < 90 || integrated ? 1 : 0;
	}

	/** Switches the heavy own effects off as far as this PC needs it. Returns how many were switched off. */
	private static int cheaper(int grade) {
		int n = 0;
		String[] list = grade >= 2 ? HEAVY : java.util.Arrays.copyOf(HEAVY, 3); // a middle PC keeps haze and flying lines
		if (grade > 0) for (String id : list) {
			var m = dev.fgf.core.Modules.get(id);
			if (m != null && m.enabled()) {
				m.setEnabled(false);
				n++;
			}
		}
		return n;
	}

	@Override
	public void tick() {
		var mc = net.minecraft.client.Minecraft.getInstance();
		if (best.v) { // the button: always, the player asked for it
			best.v = false;
			int n = cheaper(grade(FrameStats.recentFps()));
			dev.fgf.ui.Toasts.good(dev.fgf.core.T.t("Best for this PC") + ": " + n + " " + dev.fgf.core.T.t("effects switched off"));
			dev.fgf.core.Config.save();
		}
		// the first start: once, after the game has run for a while, and never when the player already set one of these things
		if (mc.level != null && ++warm == 900 && !dev.fgf.core.Config.global.has("perf_checked")) {
			dev.fgf.core.Config.global.addProperty("perf_checked", true);
			var changed = dev.fgf.core.Config.changes();
			boolean own = false;
			for (String id : HEAVY) own |= changed.has(id);
			if (!own && cheaper(grade(FrameStats.recentFps())) > 0) dev.fgf.ui.Toasts.info(dev.fgf.core.T.t("Switched heavy effects off for this PC. Switch them on again any time."));
			dev.fgf.core.Config.save();
		}
		double fps = FrameStats.recentFps();
		if (fps <= 0) return;
		if (fps < limit.v * 0.97) percent = Math.max(floor.i(), percent - 4);
		else if (fps > limit.v * 1.12) percent = Math.min(100, percent + 1);
	}
}
