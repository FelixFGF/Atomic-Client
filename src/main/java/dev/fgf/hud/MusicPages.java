package dev.fgf.hud;

import com.google.gson.JsonArray;
import dev.fgf.audio.Beat;
import dev.fgf.audio.History;
import dev.fgf.audio.Lyrics;
import dev.fgf.audio.Music;
import dev.fgf.core.Permission;
import dev.fgf.core.T;
import dev.fgf.ui.Anim;
import dev.fgf.ui.Icons;
import dev.fgf.ui.Page;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;

/** Player and lyrics inside the settings window. */
public final class MusicPages {
	private MusicPages() {
	}

	/** Asks right where the feature is, in plain words. Returns the height, 0 if already allowed. */
	public static float ask(Ui u, Permission p, float x, float y, float w) {
		if (p.granted()) return 0;
		float h = 30 + 24 * (float) Math.ceil(u.width(SdfFont.TEXT, T.t(p.what) + " " + T.t(p.where), 8.6f) / (w - 130) / 2);
		u.rect(x, y, w, h, Theme.R, Theme.wash(0x18));
		u.text(SdfFont.BOLD, T.t(p.title), x + 12, y + 8, 10, Theme.TEXT);
		u.wrap(SdfFont.TEXT, T.t(p.what) + " " + T.t(p.where), x + 12, y + 22, 8.6f, w - 124, 11.5f, Theme.MUTED);
		if (u.button("allow" + p, T.t("Allow"), x + w - 98, y + h / 2 - 11, 86, 22, true)) {
			p.set(true);
			if (p == Permission.LYRICS) Music.reload();
		}
		return h + 8;
	}

	/** Big player: turning record, cover, buttons, spectrum. */
	public static final class Player implements Page {
		private float spin;
		private final dev.fgf.core.Setting.Num seek = new dev.fgf.core.Setting.Num("s", "s", 0, 0, 1, 0.001, ""), vol = new dev.fgf.core.Setting.Num("v", "v", 1, 0, 1, 0.01, "");
		private boolean dragging;

		@Override
		public String title() {
			return "Player";
		}

		@Override
		public void draw(Ui u, float x, float y, float w, float h) {
			y += ask(u, Permission.MEDIA, x, y, w);
			y += ask(u, Permission.AUDIO, x, y, w);
			if (!Permission.MEDIA.granted()) return;
			if (!Music.active()) {
				u.text(SdfFont.BOLD, T.t("Nothing is playing"), x, y + 6, 13, Theme.TEXT);
				u.wrap(SdfFont.TEXT, T.t(Music.problem().isEmpty() ? "Start a song in the Spotify app. It shows up here by itself." : "Windows did not answer. The client tries again every few seconds."), x, y + 26, 9.5f, w, 13, Theme.MUTED);
				return;
			}
			float size = Math.min(190, w * 0.32f);
			if (Music.playing()) spin += u.dt * 1.1f;
			record(u, x + size * 1.02f, y + size / 2, size * 0.47f, spin);
			float pop = 4 * Beat.beat;
			MusicParts.cover(u, x - pop / 2, y - pop / 2, size + pop, 7);
			float tx = x + size * 1.62f, tw = x + w - tx;
			u.text(SdfFont.WIDE, u.fit(SdfFont.WIDE, Music.title(), 19, tw), tx, y + 6, 19, Theme.TEXT);
			u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, Music.artist(), 11, tw), tx, y + 32, 11, Theme.MUTED);
			String bpm = !Permission.AUDIO.granted() ? "" : Beat.steady() ? T.t("Measured beat") + ": " + Math.round(Beat.bpm()) + " BPM" : T.t("No steady beat right now");
			u.text(SdfFont.TEXT, bpm, tx, y + 49, 9, Beat.steady() ? Theme.mix(Theme.MUTED, Theme.accent, Beat.beat) : Theme.FAINT);
			float by = y + size - 62;
			if (!dragging) seek.v = Music.length() > 0 ? Music.position() / Music.length() : 0;
			if (u.slider(Ui.id("seek", 0), seek, tx, by, tw)) dragging = true;
			if (dragging && !u.down) {
				dragging = false;
				Music.seek(seek.v * Music.length());
			}
			u.text(SdfFont.TEXT, MusicParts.clock(seek.v * Music.length()), tx, by + 9, 8, Theme.MUTED);
			u.right(SdfFont.TEXT, MusicParts.clock(Music.length()), tx + tw, by + 9, 8, Theme.MUTED);
			if (u.iconButton("prev", "prev", tx, by + 26, 26, T.t("Previous song"), false)) Music.previous();
			if (u.iconButton("play", Music.playing() ? "pause" : "play", tx + 32, by + 26, 26, T.t(Music.playing() ? "Pause" : "Play"), true)) Music.playPause();
			if (u.iconButton("skip", "skip", tx + 64, by + 26, 26, T.t("Next song"), false)) Music.next();
			if (Music.volume() >= 0) {
				vol.v = Music.volume();
				Icons.draw(u, "volume", tx + tw - 112, by + 33, 12, Theme.MUTED);
				if (u.slider(Ui.id("vol", 0), vol, tx + tw - 92, by + 37, 92)) Music.volume(vol.f());
			}
			float sy = y + size + 18, sh = Math.max(30, Math.min(100, h - size - 70));
			MusicParts.spectrum(u, x, sy, w, sh, 48, 0, Music.coverColor());
			Lyrics l = Music.lyrics();
			int i = l.at(Music.lyricTime());
			if (i >= 0) MusicParts.line(u, l.lines().get(i), Music.lyricTime(), x, sy + sh + 12, w, 14, Theme.TEXT, Theme.FAINT);
		}

		private static void record(Ui u, float cx, float cy, float r, float turn) {
			u.circle(cx, cy, r, 0xFF0D0D11);
			for (int i = 1; i < 7; i++) u.ring(cx - r * (1 - i * 0.09f), cy - r * (1 - i * 0.09f), 2 * r * (1 - i * 0.09f), 2 * r * (1 - i * 0.09f), r, 0.5f, 0x26FFFFFF);
			for (int k = 0; k < 2; k++) { // light on the grooves turns with the record
				double a = turn + k * Math.PI;
				for (int j = -2; j <= 2; j++) u.line(cx + (float) Math.cos(a + j * 0.09) * r * 0.42f, cy + (float) Math.sin(a + j * 0.09) * r * 0.42f,
						cx + (float) Math.cos(a + j * 0.09) * r * 0.95f, cy + (float) Math.sin(a + j * 0.09) * r * 0.95f, r * 0.05f, 0x12FFFFFF);
			}
			u.circle(cx, cy, r * 0.34f, Music.coverColor());
			u.circle(cx + (float) Math.cos(turn) * r * 0.2f, cy + (float) Math.sin(turn) * r * 0.2f, r * 0.035f, 0x90000000);
			u.circle(cx, cy, r * 0.045f, 0xFF0D0D11);
		}
	}

	/** The whole text, scrolling with the song. A click on a line jumps there, the heart saves it. */
	public static final class Text implements Page {
		@Override
		public String title() {
			return "Now";
		}

		@Override
		public void draw(Ui u, float x, float y, float w, float h) {
			float used = ask(u, Permission.MEDIA, x, y, w);
			used += ask(u, Permission.LYRICS, x, y + used, w);
			y += used;
			h -= used;
			Lyrics l = Music.lyrics();
			if (l.lines().isEmpty()) {
				u.text(SdfFont.TEXT, T.t(!Music.active() ? "Start a song in the Spotify app to see its lyrics." : Music.lyricsState()), x, y + 6, 10, Theme.MUTED);
				return;
			}
			u.text(SdfFont.TEXT, T.t(l.exactWords() ? "Word times come from the lyrics file." : "Line times are exact, word times are estimated from the line."), x, y + h - 10, 8, Theme.FAINT);
			h -= 18;
			double t = Music.lyricTime();
			int now = l.at(t);
			float rowH = 30, at = u.follow(Ui.id("lyricscroll", dev.fgf.audio.Beat.song), Math.max(0, now) * rowH, false);
			u.scissor(x, y, w, h);
			for (int i = 0; i < l.lines().size(); i++) {
				float ry = y + h * 0.36f + i * rowH - at;
				if (ry < y - rowH || ry > y + h) continue;
				Lyrics.Line line = l.lines().get(i);
				float near = Anim.clamp01(u.follow(Ui.id("lyric", i), i == now ? 1 : 0, false)), size = 14 + 5 * near;
				boolean over = u.over(x, ry, w, rowH), saved = History.saved(line.text());
				if ((over || saved) && u.iconButton("heart" + i, "heart", x + w - 26, ry + 3, 20, T.t(saved ? "Remove from saved lines" : "Save this line"), saved)) History.toggle(line.text());
				else if (u.hot(Ui.id("line", i), x, ry, w - 30, rowH)) Music.seek(line.start());
				if (i != now) u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, line.text(), size, w - 34), x, ry + 6, size, over ? Theme.TEXT : i < now ? Theme.FAINT : Theme.MUTED);
				else {
					float tw = Math.min(w - 34, u.width(SdfFont.BOLD, line.text(), size));
					MusicParts.line(u, line, t, x, ry + 4, tw, size, Theme.TEXT, Theme.FAINT);
				}
			}
			u.endScissor();
		}
	}

	public static final class Saved implements Page {
		@Override
		public String title() {
			return "Saved";
		}

		@Override
		public void draw(Ui u, float x, float y, float w, float h) {
			float half = (w - 24) / 2;
			list(u, "Saved lines", "Click the heart next to a line while a song plays.", History.lines(), x, y, half, h, true);
			list(u, "Played last", "Songs show up here while Spotify plays.", History.songs(), x + half + 24, y, half, h, false);
		}

		private static void list(Ui u, String title, String empty, JsonArray a, float x, float y, float w, float h, boolean remove) {
			u.text(SdfFont.BOLD, T.t(title), x, y, 11, Theme.TEXT);
			if (a.isEmpty()) {
				u.wrap(SdfFont.TEXT, T.t(empty), x, y + 20, 9, w, 12.5f, Theme.MUTED);
				return;
			}
			float off = u.scroll(Ui.id(title, 0), x, y + 20, w + 6, h - 20, a.size() * 32);
			u.scissor(x, y + 20, w, h - 20);
			for (int i = 0; i < a.size(); i++) {
				String[] s = a.get(i).getAsString().split("\n", 2);
				float ry = y + 20 + i * 32 - off;
				u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, s[0], 10, w - 34), x, ry + 3, 10, Theme.TEXT);
				u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, s.length > 1 ? s[1] : "", 8, w - 34), x, ry + 16, 8, Theme.FAINT);
				if (remove && u.iconButton("rm" + i, "trash", x + w - 24, ry + 4, 18, T.t("Remove"), false)) {
					a.remove(i);
					break;
				}
			}
			u.endScissor();
		}
	}
}
