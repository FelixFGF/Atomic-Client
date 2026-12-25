package dev.fgf.media;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/** A shorter copy of a video, with one text box if wanted. The original stays as it is. */
final class VideoCut {
	private static final String[] ENCODERS = {"h264_nvenc", "h264_amf", "h264_qsv", "libx264"};

	private VideoCut() {
	}

	/** name.mp4 becomes "name cut.mp4", "name cut 2.mp4" and so on. */
	static Path copyName(Path in) {
		return copyName(in, " cut");
	}

	static Path copyName(Path in, String what) {
		String base = in.getFileName().toString().replaceAll("\\.mp4$", "") + what;
		Path out = in.resolveSibling(base + ".mp4");
		for (int i = 2; Files.exists(out); i++) out = in.resolveSibling(base + " " + i + ".mp4");
		return out;
	}

	/** The clips one after the other, in the size of the first one. A clip without sound stays quiet. */
	static boolean join(Path ffmpeg, List<Path> in, Path out) throws IOException, InterruptedException {
		if (in.size() < 2 || Files.exists(out)) return false;
		var inputs = new ArrayList<String>();
		var filter = new StringBuilder();
		var pairs = new StringBuilder();
		int w = 0, h = 0, extra = in.size();
		var silent = new ArrayList<String>();
		for (int i = 0; i < in.size(); i++) {
			Process p = new ProcessBuilder(ffmpeg.toString(), "-hide_banner", "-i", in.get(i).toString()).redirectErrorStream(true).start();
			String said = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
			p.waitFor(10, TimeUnit.SECONDS);
			var size = java.util.regex.Pattern.compile("Video:.*?, (\\d{2,5})x(\\d{2,5})").matcher(said);
			var length = java.util.regex.Pattern.compile("Duration: (\\d+):(\\d+):(\\d+(\\.\\d+)?)").matcher(said);
			if (!size.find() || !length.find()) return false;
			if (i == 0) {
				w = Integer.parseInt(size.group(1)) & ~1;
				h = Integer.parseInt(size.group(2)) & ~1;
			}
			inputs.addAll(List.of("-i", in.get(i).toString()));
			String sound = i + ":a:0";
			if (!said.contains("Audio:")) {
				double seconds = Integer.parseInt(length.group(1)) * 3600 + Integer.parseInt(length.group(2)) * 60 + Double.parseDouble(length.group(3));
				silent.addAll(List.of("-f", "lavfi", "-t", String.format(Locale.ROOT, "%.3f", seconds), "-i", "anullsrc=r=44100:cl=stereo"));
				sound = extra++ + ":a:0";
			}
			filter.append("[").append(i).append(":v:0]scale=").append(w).append(':').append(h).append(":force_original_aspect_ratio=decrease,pad=").append(w).append(':').append(h).append(":(ow-iw)/2:(oh-ih)/2,setsar=1,fps=60[v").append(i).append("];");
			filter.append("[").append(sound).append("]aformat=sample_rates=44100:channel_layouts=stereo[a").append(i).append("];");
			pairs.append("[v").append(i).append("][a").append(i).append("]");
		}
		filter.append(pairs).append("concat=n=").append(in.size()).append(":v=1:a=1[v][a]");
		for (String encoder : ENCODERS) {
			var c = new ArrayList<>(List.of(ffmpeg.toString(), "-hide_banner", "-loglevel", "error", "-n"));
			c.addAll(inputs);
			c.addAll(silent);
			c.addAll(List.of("-filter_complex", filter.toString(), "-map", "[v]", "-map", "[a]", "-pix_fmt", "yuv420p", "-c:v", encoder, "-b:v", "12000000", "-c:a", "aac", "-b:a", "160k", "-movflags", "+faststart", out.toString()));
			if (run(c, out)) return true;
		}
		return false;
	}

	private static boolean run(List<String> command, Path out) throws IOException, InterruptedException {
		Process p = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
		if (p.waitFor(10, TimeUnit.MINUTES) && p.exitValue() == 0 && Files.size(out) > 0) return true;
		p.destroyForcibly().waitFor(5, TimeUnit.SECONDS);
		Files.deleteIfExists(out); // only what this run has just made, it did not exist before
		return false;
	}

	/** from and to in seconds. text may be null. Takes a while, not for the render thread. */
	static boolean save(Path ffmpeg, Path in, Path out, double from, double to, Edit.Box text) throws IOException, InterruptedException {
		return save(ffmpeg, in, out, from, to, text, 12_000_000);
	}

	/** Bits a second for the picture, so that a video of this length stays under about 17 MB. */
	static long shareRate(double seconds) {
		return Math.min(8_000_000L, (long) (17_000_000 * 8 / Math.max(1, seconds)) - 160_000);
	}

	static boolean save(Path ffmpeg, Path in, Path out, double from, double to, Edit.Box text, long rate) throws IOException, InterruptedException {
		if (to - from < 0.1 || Files.exists(out)) return false;
		Path overlay = null;
		try {
			if (text != null && !text.text().isBlank()) {
				Process p = new ProcessBuilder(ffmpeg.toString(), "-hide_banner", "-i", in.toString()).redirectErrorStream(true).start();
				var size = java.util.regex.Pattern.compile("Video:.*?, (\\d{2,5})x(\\d{2,5})").matcher(new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
				p.waitFor(10, TimeUnit.SECONDS);
				if (!size.find()) return false;
				var image = new BufferedImage(Integer.parseInt(size.group(1)), Integer.parseInt(size.group(2)), BufferedImage.TYPE_INT_ARGB);
				var edit = new Edit();
				edit.boxes.add(text);
				edit.paint(image, image.getWidth(), image.getHeight(), 0, 0);
				overlay = Files.createTempFile("atomic-text", ".png");
				Files.write(overlay, Edit.png(image));
			}
			// the graphics card first, an encoder this PC lacks just fails and the next one is tried
			for (String encoder : ENCODERS) {
				var c = new ArrayList<>(List.of(ffmpeg.toString(), "-hide_banner", "-loglevel", "error", "-n", "-ss", String.format(Locale.ROOT, "%.3f", from), "-i", in.toString()));
				if (overlay != null) c.addAll(List.of("-i", overlay.toString(), "-filter_complex", "[0:v][1:v]overlay,format=yuv420p[v]", "-map", "[v]", "-map", "0:a?"));
				c.addAll(List.of("-t", String.format(Locale.ROOT, "%.3f", to - from), "-c:v", encoder, "-b:v", Long.toString(rate), "-maxrate", Long.toString(rate), "-bufsize", Long.toString(rate * 2), "-c:a", "aac", "-b:a", "160k", "-movflags", "+faststart", out.toString()));
				if (run(c, out)) return true;
			}
			return false;
		} finally {
			if (overlay != null) Files.deleteIfExists(overlay);
		}
	}
}
