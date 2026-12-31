package dev.fgf.hud;

import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Modules;
import dev.fgf.core.Setting;
import dev.fgf.ui.Draw;
import dev.fgf.ui.Theme;
import net.minecraft.util.Mth;

/**
 * The effects of the glass hand for the panels of the screen: hotbar, player list, scoreboard, bars and every HUD part.
 * One place for all of them, so they match.
 */
public final class Fx extends Module {
	public enum On {HUD, HOTBAR, BOARD, LIST, BARS}

	private static Fx module;
	private final Setting.Bool hud = bool("on_hud", "On HUD parts", true), hotbar = bool("on_hotbar", "On the hotbar", true), board = bool("on_board", "On the scoreboard", true),
			list = bool("on_list", "On the player list", true), bars = bool("on_bars", "On the bars", false);
	/** Colours for the materials of the glass hands. {first, second, rainbow %, scan lines %} */
	private static final int[][] LOOKS = {{0xFFDDEEFF, 0xFFAAD4FF, 0, 0}, {0xFFB8C4D8, 0xFF8090A8, 0, 0}, {0xFF0E4A66, 0xFF9BE8FF, 0, 0}, {0xFFFFD84A, 0xFFFF6A2E, 0, 0},
			{0xFFE8F0F8, 0xFFC4D2E4, 0, 0}, {0xFF0A5E86, 0xFFFF5FB8, 0, 0}, {0xFFE8E8EE, 0xFF7C7C8C, 0, 0}, {0xFF0B4F8F, 0xFF3FD0E8, 0, 0},
			{0xFFB8F0FF, 0xFFE6B8FF, 25, 0}, {0xFF9CC8FF, 0xFFFFFFFF, 0, 0}, {0xFF39E0C8, 0xFF3A8CFF, 0, 40}, {0xFF2CFF9A, 0xFF00C8FF, 20, 0},
			{0xFF1F6BFF, 0xFF62E0FF, 0, 0}, {0xFFFF5A14, 0xFFFFC04A, 0, 0}, {0xFF00C8FF, 0xFF5CFFC4, 0, 0}, {0xFFFFA24A, 0xFFFFE6C8, 0, 0}};
	private final Setting.Choice material = choice("material", "Material", 0, "Own colours", "Clear glass", "Fog", "Star cloud", "Energy", "Frosted glass", "Galaxy", "Liquid chrome", "Deep water", "Cut crystal",
			"Lightning", "Hologram", "Aurora", "Plasma crystal", "Lava", "Circuit", "Black hole");
	private final Setting.Color a = color("a", "First colour", 0xFF1F6BFF), b = color("b", "Second colour", 0xFF62E0FF), outline = color("outline", "Outline colour", 0xFFFFFFFF);
	private final Setting.Bool ownOutline = bool("own_outline", "Own outline colour", false);
	private final Setting.Num fill = num("fill", "How strong the material is", 65, 0, 100, 5, "%"), tint = num("tint", "Colour in the glass", 25, 0, 100, 5, "%"), glow = num("glow", "Glow around it", 45, 0, 100, 5, "%"),
			edge = num("edge", "Outline", 60, 0, 100, 5, "%"), thick = num("thick", "Outline width", 1, 0.5, 3, 0.1, "x"), runner = num("runner", "Running light", 70, 0, 100, 5, "%"),
			sweep = num("sweep", "Light sweep", 40, 0, 100, 5, "%"), sparks = num("sparks", "Sparks", 25, 0, 100, 5, "%"), shine = num("shine", "Shine on top", 40, 0, 100, 5, "%"),
			flames = num("flames", "Flames", 0, 0, 100, 5, "%"), scan = num("scan", "Scan lines", 0, 0, 100, 5, "%"), rainbow = num("rainbow", "Rainbow colours", 0, 0, 100, 5, "%"), speed = num("speed", "Speed", 1, 0, 4, 0.1, "x");

	Fx() {
		super("glass_fx", "Glass effects on the HUD", Category.HUD, Cost.LOW, Risk.SAFE, false,
				"Glow, outline, a running light, sparks and colours for the panels of the hotbar, scoreboard, player list, bars and HUD parts. Hotbar, scoreboard and player list need their own module switched on.");
		module = this;
	}

	static void register() {
		Modules.add(new Fx());
	}

	private boolean wants(On on) {
		return switch (on) {
			case HUD -> hud.v;
			case HOTBAR -> hotbar.v;
			case BOARD -> board.v;
			case LIST -> list.v;
			case BARS -> bars.v;
		};
	}

	/** The colour at this place along the panel, 0..1. */
	private int at(float share, float time) {
		int[] l = material.v > 0 ? LOOKS[material.v - 1] : null;
		int c = Theme.mix(l == null ? a.v : l[0], l == null ? b.v : l[1], 0.5f + 0.5f * Mth.sin(share * Mth.TWO_PI + time));
		float mix = Math.max(rainbow.f(), l == null ? 0 : l[2]) / 100;
		if (mix <= 0) return c;
		int r = Mth.hsvToRgb(Mth.frac(share - time * 0.08f), 0.55f, 1f) | 0xFF000000;
		return Theme.mix(c, r, mix);
	}

	/** Over a panel that has just been drawn, before what stands on it. */
	static void draw(Draw d, On on, float x, float y, float w, float h, float r) {
		Fx f = module;
		if (f == null || !f.on() || !f.wants(on) || w < 4 || h < 4) return;
		float time = (System.currentTimeMillis() % 3_600_000L) / 1000f * f.speed.f();
		int left = f.at(0, time), right = f.at(0.5f, time);
		if (f.glow.v > 0) d.glow(x, y, w, h, r, 9, Theme.alpha(f.at(0.25f, time), 0.55f * f.glow.f() / 100));
		if (f.material.v > 0 && f.fill.v > 0) { // the same shader as on the hand
			int[] l = LOOKS[f.material.v - 1];
			float u = Math.min(1, w / 220), v = Math.min(1, h / 55);
			d.imagePart(dev.fgf.render.Lens.stuff(f.material.v - 1, l[0], l[1], Math.max(f.rainbow.f(), l[2]) / 100, f.speed.f(), 1), x, y, w, h, r, Theme.alpha(0xFFFFFFFF, f.fill.f() / 100 * (on == On.HOTBAR ? 1 : 0.4f)), 0, 0, u, v); // text stands on the other panels
		}
		if (f.tint.v > 0) d.gradH(x, y, w, h, r, Theme.alpha(left, 0.5f * f.tint.f() / 100), Theme.alpha(right, 0.5f * f.tint.f() / 100));
		if (f.shine.v > 0) d.rect(x + 1, y + 1, w - 2, h * 0.42f, Math.max(0, r - 1), Theme.alpha(0xFFFFFFFF, 0.14f * f.shine.f() / 100));
		if (f.sweep.v > 0) {
			float band = Math.min(w / 3, 24), pos = Mth.frac(time * 0.22f) * (w * 1.8f) - w * 0.4f;
			float from = Math.max(0, pos), to = Math.min(w, pos + band);
			if (to - from > 1) d.rect(x + from, y + 1, to - from, h - 2, Math.min(r, 3), Theme.alpha(0xFFFFFFFF, 0.22f * f.sweep.f() / 100 * (to - from) / band));
		}
		float scan = Math.max(f.scan.f(), f.material.v > 0 ? LOOKS[f.material.v - 1][3] : 0);
		if (scan > 0) for (float yy = y + 1; yy < y + h - 1; yy += 2) d.rect(x + 1, yy, w - 2, 0.6f, 0, Theme.alpha(0xFF000000, 0.2f * scan / 100));
		if (f.edge.v > 0) d.ring(x, y, w, h, r, 0.8f * f.thick.f(), Theme.alpha(f.ownOutline.v ? f.outline.v : f.at(0.75f, time), f.edge.f() / 100));
		if (f.flames.v > 0) for (float fx = x + 2; fx < x + w - 2; fx += 4) { // little tongues along the top edge
			float tall = f.flames.f() / 100 * (0.5f + 0.5f * Mth.sin(time * 6 + fx * 1.7f)) * Math.min(7, h * 0.4f);
			d.rect(fx, y - tall, 2.5f, tall + 1, 1, Theme.alpha(f.at((fx - x) / w, time), 0.7f));
		}
		if (f.runner.v > 0) {
			float len = 2 * (w + h), head = Mth.frac(time * 0.25f) * len;
			for (int lap = 0; lap < 2; lap++) for (int i = 0; i < 14; i++) {
				float s = (head + lap * len / 2 - i * 3f + len * 2) % len, px, py;
				if (s < w) {
					px = x + s;
					py = y;
				} else if (s < w + h) {
					px = x + w;
					py = y + s - w;
				} else if (s < 2 * w + h) {
					px = x + w - (s - w - h);
					py = y + h;
				} else {
					px = x;
					py = y + h - (s - 2 * w - h);
				}
				float fade = 1 - i / 14f;
				d.circle(px, py, (0.5f + 0.7f * fade) * f.thick.f(), Theme.alpha(i == 0 ? 0xFFFFFFFF : f.at(s / len, time), fade * f.runner.f() / 100));
			}
		}
		if (f.sparks.v > 0) {
			int n = Math.round(f.sparks.f() / 100 * Math.min(18, w / 7));
			for (int i = 0; i < n; i++) {
				float life = time * 0.5f + i * 0.618f, turn = (float) Math.floor(life), k = life - turn;
				float sx = Mth.frac(Mth.sin((turn + i) * 12.9898f) * 43758.547f), sy = Mth.frac(Mth.sin((turn + i) * 78.233f) * 24634.634f);
				d.circle(x + 2 + sx * (w - 4), y + 1 + sy * (h - 2) - k * 3, 0.9f * Mth.sin(k * Mth.PI), Theme.alpha(Theme.mix(f.at(sx, time), 0xFFFFFFFF, 0.6f), 0.9f));
			}
		}
	}
}
