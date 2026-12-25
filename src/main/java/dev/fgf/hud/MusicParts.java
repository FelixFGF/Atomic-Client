package dev.fgf.hud;

import dev.fgf.audio.Beat;
import dev.fgf.audio.Lyrics;
import dev.fgf.audio.Music;
import dev.fgf.core.Category;
import dev.fgf.core.Modules;
import dev.fgf.core.Setting;
import dev.fgf.ui.Anim;
import dev.fgf.ui.Draw;
import dev.fgf.ui.Icons;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Spring;
import dev.fgf.ui.Theme;

/** HUD parts for the running song. */
public final class MusicParts {
	private MusicParts() {
	}

	public static void register() {
		Modules.add(new Card());
		Modules.add(new Bars());
	}

	public static String clock(double s) {
		int t = (int) Math.max(0, s);
		return t / 60 + ":" + (t % 60 < 10 ? "0" : "") + t % 60;
	}

	/** Cover or a plain note while there is none. */
	public static void cover(Draw d, float x, float y, float size, float r) {
		if (Music.cover() == null) {
			d.rect(x, y, size, size, r, Theme.wash(0x30));
			Icons.draw(d, "music", x + size * 0.28f, y + size * 0.28f, size * 0.44f, Theme.MUTED);
		} else d.image(Music.cover(), x, y, size, size, r, 0xFFFFFFFF);
	}

	/** The line that is sung, sung words lit one after the other. Centred in w, returns its width. */
	public static float line(Draw d, Lyrics.Line l, double t, float x, float y, float w, float size, int lit, int dark) {
		String text = l.text();
		float tw = d.width(SdfFont.BOLD, text, size), k = Math.min(1, w / tw), s = size * k, px = x + (w - tw * k) / 2, space = d.width(SdfFont.BOLD, " ", s);
		for (int i = 0; i < l.words().size(); i++) {
			Lyrics.Word word = l.words().get(i);
			float p = Anim.clamp01((float) ((t - word.start()) / Math.max(0.08, Math.min(0.35, word.end() - word.start()))));
			float hop = p > 0 && p < 1 ? (float) Math.sin(p * Math.PI) * s * 0.10f : 0;
			d.text(SdfFont.BOLD, word.text(), px, y - hop, s, Theme.mix(dark, lit, p));
			px += d.width(SdfFont.BOLD, word.text(), s) + space;
		}
		return tw * k;
	}

	private static final class Card extends HudModule {
		final Setting.Bool words = bool("lyrics", "Show the current line", true);
		final Setting.Bool always = bool("paused", "Stay visible when paused", false);
		final Setting.Bool tint = bool("tint", "Use the cover colour", true);
		final Setting.Bool bounce = bool("beat", "Cover moves on the beat", true);
		private final Spring show = Spring.smooth(0), wide = Spring.bouncy(150), tall = Spring.bouncy(34);

		Card() {
			super("now_playing", "Now playing", Category.MUSIC, Cost.LOW, Risk.SAFE, true, 0.5f, 0.075f, "Cover, title, time and the sung line at the top of the screen.");
			back.v = 2;
			group("On the screen");
		}

		private Lyrics.Line current() {
			if (!words.v) return null;
			Lyrics l = Music.lyrics();
			double t = Music.lyricTime();
			int i = l.at(t);
			return i < 0 || t > l.lines().get(i).end() + 2.5 ? null : l.lines().get(i);
		}

		@Override
		protected boolean layout(Draw d, boolean demo) {
			float dt = mc().getDeltaTracker().getRealtimeDeltaTicks() / 20f;
			float in = show.to(Music.playing() || Music.active() && always.v || demo ? 1 : 0, dt);
			if (in < 0.02f) return false;
			Lyrics.Line l = current();
			float want = Math.clamp(d.width(SdfFont.BOLD, Music.title(), 10) + 92, 190, 270);
			if (l != null) want = Math.clamp(d.width(SdfFont.BOLD, l.text(), 10) + 24, want, 360);
			w = wide.to(want, dt);
			h = tall.to(l == null ? 38 : 57, dt);
			return true;
		}

		@Override
		protected void paint(Draw d, boolean demo) {
			float before = d.alpha;
			d.alpha = before * Anim.clamp01(show.value);
			int main = tint.v ? Music.coverColor() : Theme.accent;
			float pop = bounce.v ? 1.6f * Beat.beat : 0;
			cover(d, 6 - pop / 2, 6 - pop / 2, 26 + pop, 4);
			String title = Music.active() ? Music.title() : "No song";
			float right = w - 10;
			String rest = Music.length() > 0 ? "-" + clock(Music.length() - Music.position()) : "";
			d.right(SdfFont.TEXT, rest, right, 8, 8, Theme.MUTED);
			d.text(SdfFont.BOLD, d.fit(SdfFont.BOLD, title, 10, right - 72), 39, 6, 10, Theme.TEXT);
			d.text(SdfFont.TEXT, d.fit(SdfFont.TEXT, Music.artist(), 8, right - 45), 39, 18, 8, Theme.MUTED);
			float bw = right - 39, p = Music.length() > 0 ? (float) (Music.position() / Music.length()) : 0;
			d.rect(39, 30, bw, 2.4f, 1.2f, Theme.wash(0x40));
			d.rect(39, 30, Math.max(2.4f, bw * p), 2.4f, 1.2f, main);
			Lyrics.Line l = current();
			if (l != null && h > 46) line(d, l, Music.lyricTime(), 10, 41, w - 20, 10, Theme.TEXT, Theme.alpha(Theme.TEXT, 0.42f));
			d.alpha = before;
		}
	}

	private static final class Bars extends HudModule {
		final Setting.Choice shape = choice("shape", "Shape", 0, "Bars", "Mirror", "Wave");
		final Setting.Num count = num("count", "Bars", 32, 8, 48, 4, "");
		final Setting.Num height = num("height", "Height", 34, 14, 90, 2, "");
		final Setting.Bool tint = bool("tint", "Use the cover colour", true);

		Bars() {
			super("visualizer", "Music visualizer", Category.MUSIC, Cost.LOW, Risk.SAFE, false, 0.5f, 0.86f, "Shows the measured sound of Spotify. Needs the permission to hear the beat.");
			back.v = 0;
			group("On the screen");
		}

		@Override
		protected boolean layout(Draw d, boolean demo) {
			w = count.i() * 5;
			h = height.f();
			return demo || Beat.loud > 0.01f;
		}

		@Override
		protected void paint(Draw d, boolean demo) {
			spectrum(d, 0, 0, w, h, count.i(), shape.v, tint.v ? Music.coverColor() : color.v);
		}
	}

	/** shape: 0 bars from below, 1 mirrored, 2 wave line. */
	public static void spectrum(Draw d, float x, float y, float w, float h, int n, int shape, int color) {
		float step = w / n, px = 0, py = 0;
		for (int i = 0; i < n; i++) {
			float at = (float) i / Math.max(1, n - 1) * (Beat.BANDS.length - 1);
			int b = (int) at;
			float v = b + 1 < Beat.BANDS.length ? Beat.BANDS[b] + (Beat.BANDS[b + 1] - Beat.BANDS[b]) * (at - b) : Beat.BANDS[b];
			v = v * v * (3 - 2 * v); // more contrast between quiet and loud bands
			float bh = Math.max(1.4f, v * h);
			if (shape == 0) d.rect(x + i * step + step * 0.16f, y + h - bh, step * 0.68f, bh, Math.min(1.6f, step * 0.3f), color);
			else if (shape == 1) d.rect(x + i * step + step * 0.16f, y + (h - bh) / 2, step * 0.68f, bh, Math.min(1.6f, step * 0.3f), color);
			else {
				float nx = x + (i + 0.5f) * step, ny = y + h - v * h;
				if (i > 0) d.line(px, py, nx, ny, 1.5f, color);
				px = nx;
				py = ny;
			}
		}
	}
}
