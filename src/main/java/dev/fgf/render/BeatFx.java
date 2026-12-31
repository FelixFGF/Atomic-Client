package dev.fgf.render;

import dev.fgf.audio.Beat;
import dev.fgf.audio.Music;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.ui.Draw;
import dev.fgf.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

/** Things around the player that move exactly with the measured beat. */
public final class BeatFx extends Module implements Air.Effect {
	public static BeatFx module;
	private final Setting.Bool rings = bool("rings", "Circles on the ground", true);
	private final Setting.Bool sparks = bool("sparks", "Sparks jump up", true);
	private final Setting.Bool equalizer = bool("equalizer", "Spectrum circle around you", false);
	private final Setting.Bool edge = bool("edge", "Glow at the screen edge", false);
	private final Setting.Num zoom = num("zoom", "Camera pulse", 0, 0, 1, 0.1, "");
	private final Setting.Num size = num("size", "Size", 4, 1.5, 12, 0.5, " blocks");
	private final Setting.Num life = num("life", "How long a circle lives", 1, 0.5, 4, 0.1, " s"), bright = num("bright", "Brightness", 100, 10, 100, 5, " %"), line = num("line", "Line width", 1, 0.3, 3, 0.1, "x");
	/** Beats that are still visible: start in seconds, strength, number. */
	private final float[][] waves = new float[12][3];
	private int next;
	private long lastBeat;
	private float circle, before;
	private final Setting.Choice every = choice("every", "React to", 0, "Every beat", "Every 2nd beat", "Every 4th beat");
	private final Setting.Bool cover = bool("cover", "Use the cover colour", true);
	private final Setting.Color own = color("color", "Own colour", 0xFF00C8FF);

	public BeatFx() {
		super("beat_fx", "Beat rings", Category.MUSIC, Cost.LOW, Risk.SAFE, false, "Circles, sparks and light around you on the measured beat of Spotify. When the beat stops, the last ones run out softly.");
		group("In the world");
		module = this;
		Air.add(this);
	}

	private int color() {
		return cover.v ? Music.coverColor() : own.v | 0xFF000000;
	}

	/** Shift of the field of view factor. */
	public static float fov() {
		return module != null && module.on() && module.zoom.v > 0 ? 1 - 0.035f * module.zoom.f() * Beat.beat : 1;
	}

	public static void edge(Draw d, float w, float h) {
		if (module == null || !module.on() || !module.edge.v || !Beat.steady()) return;
		int c = Theme.alpha(module.color(), 0.30f * Beat.beat);
		float t = h * 0.10f;
		d.gradV(0, 0, w, t, 0, c, c & 0xFFFFFF);
		d.gradV(0, h - t, w, t, 0, c & 0xFFFFFF, c);
		d.gradH(0, 0, t, h, 0, c, c & 0xFFFFFF);
		d.gradH(w - t, 0, t, h, 0, c & 0xFFFFFF, c);
	}

	@Override
	public void draw(Air normal, Air glow, float partial) {
		var mc = Minecraft.getInstance();
		if (!on() || mc.player == null) return;
		var cam = mc.gameRenderer.getMainCamera().position();
		float x = (float) (Mth.lerp(partial, mc.player.xo, mc.player.getX()) - cam.x), y = (float) (Mth.lerp(partial, mc.player.yo, mc.player.getY()) - cam.y) + 0.04f,
				z = (float) (Mth.lerp(partial, mc.player.zo, mc.player.getZ()) - cam.z), now = Scene.time(), light = bright.f() / 100;
		int c = color();
		boolean live = Beat.steady() && Beat.punch > 0;
		if (live) {
			long beat = (long) Math.floor(Beat.position() / (1 << every.v));
			if (beat != lastBeat) {
				lastBeat = beat;
				float[] w = waves[next];
				next = (next + 1) % waves.length;
				w[0] = now;
				w[1] = 0.45f + 0.55f * Beat.loud;
				w[2] = beat & 1023;
			}
		}
		for (float[] w : waves) {
			float age = now - w[0], t = age / life.f();
			if (w[1] == 0 || age < 0 || t >= 1 && age >= 0.62f) continue;
			if (rings.v && t < 1) {
				float ease = 1 - (1 - t) * (1 - t);
				glow.ground(x, y, z, 0.4f + size.f() * ease, Theme.alpha(c, 0.85f * light * w[1] * (1 - t) * (1 - t)), Air.RING + Math.min(0.9f, 0.16f * line.f() * (1 - 0.6f * t)));
			}
			float s = age / 0.62f;
			if (sparks.v && s < 1) for (int i = 0; i < 18; i++) {
				double a = i * 2.39996 + w[2] * 1.7;
				float r = 0.9f + 0.5f * size.f() * ((i * 7 % 18) / 18f), up = 1.5f * (0.4f + (i * 5 % 11) / 11f) * w[1];
				glow.billboard(x + (float) Math.cos(a) * r, y + 4 * up * s * (1 - s), z + (float) Math.sin(a) * r, 0.07f * (1 - 0.6f * s), 0, Theme.alpha(c, light * (1 - s)), Air.DOT + 0.9f);
			}
		}
		circle += ((live ? 1 : 0) - circle) * (1 - (float) Math.exp(-3 * Mth.clamp(now - before, 0, 0.1f)));
		before = now;
		if (equalizer.v && circle > 0.01f) {
			int n = 48;
			float r = size.f() * 0.55f, wide = (float) Math.PI * r / n * 0.7f;
			for (int i = 0; i < n; i++) {
				float v = Beat.BANDS[i < n / 2 ? i * 2 : (n - 1 - i) * 2], hh = 0.03f + 0.75f * v * v * circle;
				double a = 2 * Math.PI * i / n;
				float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
				glow.sprite(x + ca * r, y + hh, z + sa * r, -sa * wide, 0, ca * wide, 0, hh, 0, Theme.alpha(c, 0.75f * light * circle), Air.SOLID);
			}
		}
	}
}
