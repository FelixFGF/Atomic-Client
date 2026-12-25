package dev.fgf.media;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.textures.GpuTextureView;
import dev.fgf.FgfClient;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.lwjgl.system.MemoryUtil;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/** Plays one video inside the game: ffmpeg decodes, the pictures go into a texture, the sound to the speakers. */
final class Player {
	final Path file;
	final double length;
	final int w = 640, h;
	private final DynamicTexture texture;
	private final AtomicReference<byte[]> newest = new AtomicReference<>();
	private volatile boolean dead, paused;
	private volatile double position;
	private Process video, sound;
	private SourceDataLine line;
	/** Last time the picture was shown. A player nobody looks at (menu closed) falls silent and ends. */
	private volatile long seen = System.nanoTime();

	private boolean wanted() {
		return !dead && System.nanoTime() - seen < 800_000_000L;
	}

	Player(Path file, double length, double aspect, double from) {
		this.file = file;
		this.length = length;
		h = (int) Math.round(w / aspect) & ~1;
		texture = new DynamicTexture(() -> FgfClient.ID + " player", new NativeImage(NativeImage.Format.RGBA, w, h, true));
		position = from;
		try {
			video = start(from, List.of("-an", "-vf", "scale=" + w + ":" + h + ",fps=30", "-f", "rawvideo", "-pix_fmt", "rgba"));
			sound = start(from, List.of("-vn", "-f", "s16le", "-ac", "2", "-ar", "44100"));
		} catch (IOException e) {
			FgfClient.LOG.warn("Player", e);
		}
		thread("Atomic player picture", this::pictures);
		thread("Atomic player sound", this::sounds);
	}

	private Process start(double from, List<String> out) throws IOException {
		var c = new java.util.ArrayList<>(List.of(Clips.ffmpeg().toString(), "-hide_banner", "-loglevel", "quiet", "-ss", Double.toString(from), "-i", file.toString()));
		c.addAll(out);
		c.add("pipe:1");
		return new ProcessBuilder(c).redirectError(ProcessBuilder.Redirect.DISCARD).start();
	}

	private static void thread(String name, Runnable r) {
		Thread t = new Thread(r, name);
		t.setDaemon(true);
		t.start();
	}

	private void pictures() {
		if (video == null) return;
		double from = position;
		long start = System.nanoTime();
		try (InputStream in = video.getInputStream()) {
			for (int n = 0; wanted(); n++) {
				byte[] frame = in.readNBytes(w * h * 4);
				if (frame.length < w * h * 4) return;
				if (n == 0) newest.set(frame); // the editor opens paused and still shows the picture
				while (wanted() && (paused || System.nanoTime() - start < n * 1_000_000_000L / 30)) {
					long before = System.nanoTime();
					Thread.sleep(5);
					if (paused) start += System.nanoTime() - before;
				}
				position = from + n / 30.0;
				newest.set(frame);
			}
		} catch (IOException | InterruptedException e) {
			// closed
		} finally {
			video.destroyForcibly();
		}
	}

	private void sounds() {
		if (sound == null) return;
		var format = new AudioFormat(44100, 16, 2, true, false);
		try (InputStream in = sound.getInputStream(); SourceDataLine out = AudioSystem.getSourceDataLine(format)) {
			out.open(format, 44100 / 10 * 4);
			out.start();
			line = out;
			byte[] b = new byte[4096];
			for (int n; wanted() && (n = in.readNBytes(b, 0, b.length)) > 3; ) {
				while (paused && wanted()) Thread.sleep(10);
				out.write(b, 0, n & ~3);
			}
			if (wanted()) out.drain();
		} catch (Exception e) {
			FgfClient.LOG.debug("Player sound", e); // a clip without sound just stays quiet
		} finally {
			line = null;
			sound.destroyForcibly();
		}
	}

	/** The picture of this moment, call from the render thread. */
	GpuTextureView view() {
		seen = System.nanoTime();
		byte[] f = newest.getAndSet(null);
		NativeImage img = texture.getPixels();
		if (f != null && img != null) {
			MemoryUtil.memByteBuffer(img.getPointer(), f.length).put(f);
			texture.upload();
		}
		return texture.getTextureView();
	}

	double position() {
		return position;
	}

	boolean paused() {
		return paused;
	}

	void pause() {
		paused = !paused;
		SourceDataLine l = line;
		if (l != null) {
			if (paused) l.stop();
			else l.start();
		}
	}

	void close() {
		dead = true;
		if (video != null) video.destroyForcibly();
		if (sound != null) sound.destroyForcibly();
		texture.close();
	}
}
