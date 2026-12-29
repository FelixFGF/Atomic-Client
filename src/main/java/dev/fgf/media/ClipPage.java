package dev.fgf.media;

import dev.fgf.core.T;
import dev.fgf.menu.Pictures;
import dev.fgf.ui.OverlayScreen;
import dev.fgf.ui.Page;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Toasts;
import dev.fgf.ui.Ui;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/** Saved clips: a small picture of each, a player, rename, delete, search and sort. */
public final class ClipPage implements Page {
	private static final String[] SORTS = {"Newest first", "Oldest first", "By name", "Largest first"};
	/** Seconds and width / height per file, filled together with the small picture. */
	private static final Map<String, double[]> INFO = new ConcurrentHashMap<>();
	/** What the list shows of one file, read once in refresh() and not while drawing. */
	private record Clip(Path file, long changed, long size) {
	}

	private List<Clip> files = List.of();
	private long free;
	private boolean ffmpeg;
	private Path ask, renaming;
	private Player player;
	/** Clips marked to be joined, in the order of the clicks. */
	private final java.util.List<Path> marked = new java.util.ArrayList<>();
	/** The cut being made of the clip that plays: its ends in seconds and the text box. */
	private double from, to;
	private final StringBuilder caption = new StringBuilder();
	private float textX = 0.5f, textY = 0.85f, textSize = 0.08f;
	private volatile boolean cutting, sharing;
	/** A second click before a video leaves this PC. */
	private Path shareAsk;
	private static final long SHARE_LIMIT = 20 << 20, SHARE_SECONDS = 120;
	private final StringBuilder search = new StringBuilder(), name = new StringBuilder();
	private int sort;
	private volatile float age = 9;
	private float drawn;

	@Override
	public String title() {
		return "Clips";
	}

	@Override
	public String words() {
		return "replay video aufnahme record";
	}

	private void refresh() {
		age = 0;
		ffmpeg = Clips.ffmpeg() != null;
		free = Clips.folder().getParent().toFile().getUsableSpace();
		files = List.of();
		if (!Files.isDirectory(Clips.folder())) return;
		Comparator<Clip> time = Comparator.comparingLong(Clip::changed);
		Comparator<Clip> by = switch (sort) {
			case 1 -> time;
			case 2 -> Comparator.comparing(c -> c.file().getFileName().toString().toLowerCase(Locale.ROOT));
			case 3 -> Comparator.comparingLong(Clip::size).reversed();
			default -> time.reversed();
		};
		String q = search.toString().toLowerCase(Locale.ROOT).strip();
		try (var s = Files.list(Clips.folder())) {
			files = s.filter(p -> p.toString().endsWith(".mp4") && p.getFileName().toString().toLowerCase(Locale.ROOT).contains(q))
					.map(p -> new Clip(p, p.toFile().lastModified(), p.toFile().length())).sorted(by).limit(300).toList();
		} catch (IOException e) {
			files = List.of();
		}
	}

	private static String key(Clip c) {
		return "clip:" + c.file().getFileName() + ":" + c.changed();
	}

	/** Runs off the render thread: one frame as PNG, and length and shape on the way. */
	private static byte[] thumb(Path p, String key) {
		Path out = null;
		try {
			out = Files.createTempFile("atomic-thumb", ".png");
			Process run = new ProcessBuilder(Clips.ffmpeg().toString(), "-hide_banner", "-y", "-ss", "0.5", "-i", p.toString(), "-frames:v", "1", "-vf", "scale=192:-2", out.toString()).redirectErrorStream(true).start();
			String said = new String(run.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
			run.waitFor(20, TimeUnit.SECONDS);
			var size = java.util.regex.Pattern.compile("Video:.*?, (\\d{2,5})x(\\d{2,5})").matcher(said);
			INFO.put(key, new double[]{Clips.length(p), size.find() ? Double.parseDouble(size.group(1)) / Double.parseDouble(size.group(2)) : 16 / 9.0});
			return Files.size(out) > 0 ? Files.readAllBytes(out) : null;
		} catch (IOException | InterruptedException | RuntimeException e) {
			return null;
		} finally {
			if (out != null) out.toFile().delete();
		}
	}

	private static String time(double s) {
		return String.format(Locale.ROOT, "%d:%02d", (int) s / 60, (int) s % 60);
	}

	private void stop() {
		if (player != null) player.close();
		player = null;
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		if (player != null && u.time - drawn > 0.5f) stop(); // the page was left while a clip played
		drawn = u.time;
		if (player != null) {
			play(u, x, y, w, h);
			return;
		}
		if ((age += u.dt) > 2) refresh();
		boolean on = Clips.module.on();
		if (u.toggle(Ui.id("clips-on", 0), on, x, y + 3)) Clips.module.setEnabled(!on);
		u.circle(x + 41, y + 10, 3.5f, Clips.state().equals("Recording") ? Theme.BAD : Theme.FAINT);
		u.text(SdfFont.TEXT, T.t("Replay") + ": " + T.t(Clips.state()), x + 51, y + 4.5f, 9.5f, Theme.MUTED);
		float bx = x + w - 6;
		if (u.button("clip-settings", T.t("Settings"), bx -= 76, y - 2, 76, 24, false)) OverlayScreen.show(Clips.module);
		if (u.button("clip-record", T.t(Clips.recording() ? "Stop recording" : "Start recording"), bx -= 126, y - 2, 120, 24, Clips.recording())) Clips.toggleRecording();
		if (u.button("clip-save", T.t("Save replay"), bx - 106, y - 2, 100, 24, true)) Clips.save();
		if (u.field(Ui.id("clip-search", 0), search, T.t("Search clips"), x, y + 28, 190, 21, false)) refresh();
		if (u.button("clip-sort", T.t(SORTS[sort]), x + 196, y + 28, 110, 21, false)) {
			sort = (sort + 1) % SORTS.length;
			refresh();
		}
		if (u.button("clip-folder", T.t("Folder"), x + 312, y + 28, 70, 21, false)) {
			Clips.folder().toFile().mkdirs();
			Util.getPlatform().openPath(Clips.folder());
		}
		long bytes = files.stream().mapToLong(Clip::size).sum();
		marked.removeIf(p -> !Files.exists(p));
		if (marked.size() > 1 && u.button("clip-join", cutting ? T.t("Saving...") : T.t("Join %s clips").formatted(marked.size()), x + 388, y + 28, 110, 21, true) && !cutting) join();
		u.right(SdfFont.TEXT, T.t("%s clips, %s MB, %s GB free").formatted(files.size(), bytes / 1_000_000, free / 1_000_000_000L), x + w - 6, y + 34, 8.6f, Theme.FAINT);
		float top = y + 56, area = h - 56;
		if (Clips.module.wantsMore()) {
			float used = dev.fgf.hud.MusicPages.ask(u, dev.fgf.core.Permission.CLIPS, x, top, w - 6);
			top += used;
			area -= used;
		}
		if (!ffmpeg) {
			u.wrap(SdfFont.TEXT, T.t("Clips and videos use the free program ffmpeg. One click installs it into the Atomic Client folder. It is downloaded from the public FFmpeg-Builds project on GitHub (about 170 MB) and checked against its published checksum."), x, top, 9.5f, w - 20, 14, Theme.MUTED);
			if (FfmpegInstall.supported()) {
				String label = FfmpegInstall.running ? T.t("Installing") + " " + Math.round(FfmpegInstall.progress * 100) + " %" : T.t("Install ffmpeg");
				if (u.button("ffmpeg-install", label, x, top + 46, 170, 24, !FfmpegInstall.running)) FfmpegInstall.start(this::refresh);
				if (!FfmpegInstall.error.isEmpty()) u.wrap(SdfFont.TEXT, FfmpegInstall.error, x + 180, top + 52, 9.5f, w - 200, 14, Theme.MUTED);
			}
		}
		else if (files.isEmpty()) u.wrap(SdfFont.TEXT, T.t("No clips here. Switch the replay on and press \"Save replay\", or start a recording. Videos stay on this PC unless you share one."), x, top, 9.5f, w - 20, 14, Theme.MUTED);
		if (!ffmpeg) return;
		float row = 46, off = u.scroll(Ui.id("clips", 0), x, top, w, area, files.size() * row);
		u.scissor(x, top, w, area);
		for (int i = 0; i < files.size(); i++) {
			Clip c = files.get(i);
			Path p = c.file();
			float ry = top + i * row - off;
			if (ry + row < top || ry > top + area) continue;
			String key = key(c), base = p.getFileName().toString().replaceAll("\\.mp4$", "");
			double[] info = INFO.get(key);
			u.rect(x, ry, w - 6, row - 4, Theme.R, Theme.wash(u.over(x, ry, w - 6, row - 4) ? 0x20 : 0x10));
			u.rect(x + 4, ry + 3, 64, 36, 4, 0xFF101018);
			u.image(Pictures.get(key, () -> thumb(p, key)), x + 4, ry + 3, 64, 36, 4, 0xFFFFFFFF);
			if (p.equals(renaming)) {
				u.field(Ui.id("clip-name", 0), name, T.t("Name"), x + 76, ry + 10, w - 452, 22, false);
				if (u.pressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER)) rename(p);
			} else {
				u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, base, 9.6f, w - 442), x + 76, ry + 8, 9.6f, Theme.TEXT);
				u.text(SdfFont.TEXT, (info == null ? "" : time(info[0]) + "  ·  ") + String.format(Locale.ROOT, "%.1f MB", c.size() / 1e6), x + 76, ry + 23, 8.4f, Theme.FAINT);
			}
			int place = marked.indexOf(p);
			if (u.button("clip-mark" + i, place < 0 ? T.t("Join") : "" + (place + 1), x + w - 362, ry + 11, 40, 20, place >= 0)) {
				if (place < 0) marked.add(p);
				else marked.remove(place);
			}
			boolean edit = u.button("clip-edit" + i, T.t("Edit"), x + w - 318, ry + 11, 48, 20, false);
			if (u.button("clip-play" + i, T.t("Play"), x + w - 266, ry + 11, 60, 20, false) || edit) {
				if (info == null) Toasts.info(T.t("The clip is still being read, one moment"));
				else {
					player = new Player(p, info[0], info[1], 0);
					if (edit) player.pause();
					from = 0;
					to = info[0];
					caption.setLength(0);
				}
			}
			if (u.button("clip-name" + i, T.t(p.equals(renaming) ? "Save name" : "Rename"), x + w - 200, ry + 11, 90, 20, p.equals(renaming))) {
				if (p.equals(renaming)) rename(p);
				else {
					renaming = p;
					name.setLength(0);
					name.append(base);
				}
			}
			if (u.button("clip-del" + i, T.t(p.equals(ask) ? "Really delete?" : "Delete"), x + w - 104, ry + 11, 92, 20, p.equals(ask))) {
				if (p.equals(ask)) {
					try {
						Files.deleteIfExists(p);
					} catch (IOException e) {
						Toasts.bad(T.t("The clip is in use"));
					}
					ask = null;
					refresh();
				} else ask = p;
			}
		}
		u.endScissor();
	}

	private void join() {
		cutting = true;
		var in = java.util.List.copyOf(marked);
		marked.clear();
		Path out = VideoCut.copyName(in.getFirst(), " joined"), ffmpeg = Clips.ffmpeg();
		Thread.ofPlatform().daemon().name("Atomic video join").start(() -> {
			try {
				if (VideoCut.join(ffmpeg, in, out)) Toasts.good(T.t("Clip saved") + ": " + out.getFileName());
				else Toasts.bad(T.t("The clip could not be saved"));
			} catch (IOException | InterruptedException e) {
				Toasts.bad(T.t("The clip could not be saved"));
			}
			cutting = false;
			age = 9;
		});
	}

	private void rename(Path p) {
		String to = name.toString().replaceAll("[\\\\/:*?\"<>|]", "").strip();
		renaming = null;
		if (to.isEmpty() || (to + ".mp4").equals(p.getFileName().toString())) return;
		try {
			Files.move(p, p.resolveSibling(to + ".mp4")); // never over another clip
		} catch (IOException e) {
			Toasts.bad(T.t("This name is taken or not allowed"));
		}
		refresh();
	}

	private void play(Ui u, float x, float y, float w, float h) {
		if (u.button("player-back", T.t("Back"), x, y - 2, 70, 22, false)) {
			stop();
			return;
		}
		u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, player.file.getFileName().toString().replaceAll("\\.mp4$", ""), 10, w - 300), x + 80, y + 3, 10, Theme.TEXT);
		if (u.button("player-open", T.t("Other player"), x + w - 106, y - 2, 100, 22, false)) Util.getPlatform().openPath(player.file);
		String link = Gallery.online(player.file);
		if (u.button("player-share", T.t(sharing ? "Uploading" : link != null ? "Copy link" : player.file.equals(shareAsk) ? "Really share?" : "Share"), x + w - 212, y - 2, 100, 22, player.file.equals(shareAsk)) && !sharing) {
			if (link != null) Gallery.copied(link);
			else if (player.file.equals(shareAsk)) share(player.file);
			else {
				shareAsk = player.file;
				Toasts.info(T.t("Everybody with the link can watch it for 2 days"));
			}
		}
		float ph = h - 90, pw = Math.min(w - 6, ph * player.w / player.h);
		ph = pw * player.h / player.w;
		float px = x + (w - 6 - pw) / 2;
		u.image(player.view(), px, y + 26, pw, ph, 6, 0xFFFFFFFF);
		if (u.hot(Ui.id("player-place", 0), px, y + 26, pw, ph)) { // a click or drag on the picture places the text
			textX = (u.mx - px) / pw;
			textY = (u.my - y - 26) / ph;
		}
		if (!caption.isEmpty()) {
			float size = textSize * ph, tw = u.width(SdfFont.BOLD, caption.toString(), size);
			u.scissor(px, y + 26, pw, ph);
			u.text(SdfFont.BOLD, caption.toString(), px + textX * pw - tw / 2 + 1, y + 27 + textY * ph - size / 2, size, 0xC0000000);
			u.text(SdfFont.BOLD, caption.toString(), px + textX * pw - tw / 2, y + 26 + textY * ph - size / 2, size, 0xFFFFFFFF);
			u.endScissor();
		}
		float by = y + 34 + ph;
		boolean done = player.position() >= player.length - 0.2;
		if (u.button("player-pause", T.t(done ? "Again" : player.paused() ? "Play" : "Pause"), x, by, 70, 22, false)) {
			if (done) seek(0);
			else player.pause();
		}
		float sx = x + 82, sw = w - 182;
		u.rect(sx, by + 9, sw, 4, 2, Theme.wash(0x30));
		u.rect(sx, by + 9, (float) (sw * Math.min(1, player.position() / Math.max(0.1, player.length))), 4, 2, Theme.accent);
		if (u.hot(Ui.id("player-seek", 0), sx, by, sw, 22)) seek(player.length * (u.mx - sx) / sw);
		u.right(SdfFont.TEXT, time(player.position()) + " / " + time(player.length), x + w - 6, by + 6, 9, Theme.MUTED);
		double whole = Math.max(0.1, player.length);
		u.rect(sx + (float) (sw * from / whole), by + 15, (float) (sw * Math.max(0, to - from) / whole), 2, 1, Theme.accent);
		float ey = by + 28;
		if (u.button("cut-from", T.t("Start here") + " " + time(from), x, ey, 104, 22, false)) from = Math.min(player.position(), to - 0.1);
		if (u.button("cut-to", T.t("End here") + " " + time(to), x + 108, ey, 104, 22, false)) to = Math.max(player.position(), from + 0.1);
		u.field(Ui.id("cut-text", 0), caption, T.t("Text in the video"), x + 216, ey, w - 420, 22, false);
		if (u.button("cut-smaller", "A-", x + w - 200, ey, 28, 22, false)) textSize = Math.max(0.03f, textSize - 0.015f);
		if (u.button("cut-bigger", "A+", x + w - 170, ey, 28, 22, false)) textSize = Math.min(0.25f, textSize + 0.015f);
		if (u.button("cut-save", T.t(cutting ? "Saving..." : "Save copy"), x + w - 136, ey, 130, 22, true) && !cutting) saveCut();
	}

	private void share(Path p) {
		shareAsk = null;
		double length = player.length;
		if (p.toFile().length() > SHARE_LIMIT && length > SHARE_SECONDS) {
			Toasts.bad(T.t("Videos up to two minutes can be shared, cut a shorter copy"));
			return;
		}
		sharing = true;
		Path ffmpeg = Clips.ffmpeg();
		Thread.ofPlatform().daemon().name("Atomic video share").start(() -> {
			Path dir = null, small = null;
			try {
				Path send = p;
				if (p.toFile().length() > SHARE_LIMIT) { // a smaller copy just for the upload
					dir = Files.createTempDirectory("atomic-share");
					send = small = dir.resolve("share.mp4");
					if (!VideoCut.save(ffmpeg, p, small, 0, length, null, VideoCut.shareRate(length)) || small.toFile().length() > SHARE_LIMIT) throw new IOException(T.t("The clip could not be saved"));
				}
				String link = dev.fgf.social.Relay.share(Files.readAllBytes(send), "video/mp4");
				Gallery.remember(p, link);
				Gallery.copied(link);
			} catch (IOException | RuntimeException e) {
				Toasts.bad(T.t("This did not work") + ": " + e.getMessage());
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			} finally {
				if (small != null) small.toFile().delete();
				if (dir != null) dir.toFile().delete();
				sharing = false;
			}
		});
	}

	private void saveCut() {
		cutting = true;
		Path in = player.file, out = VideoCut.copyName(in), ffmpeg = Clips.ffmpeg();
		double a = from, b = to;
		var text = caption.isEmpty() ? null : new Edit.Box(textX, textY, textSize, 0, 0xFFFFFF, caption.toString());
		Thread.ofPlatform().daemon().name("Atomic video cut").start(() -> {
			try {
				if (VideoCut.save(ffmpeg, in, out, a, b, text)) Toasts.good(T.t("Clip saved") + ": " + out.getFileName());
				else Toasts.bad(T.t("The clip could not be saved"));
			} catch (IOException | InterruptedException e) {
				Toasts.bad(T.t("The clip could not be saved"));
			}
			cutting = false;
			age = 9; // the list shows the new file
		});
	}

	private void seek(double to) {
		double aspect = (double) player.w / player.h;
		Path f = player.file;
		double length = player.length;
		player.close();
		player = new Player(f, length, aspect, Math.max(0, Math.min(to, length - 0.1)));
	}
}
