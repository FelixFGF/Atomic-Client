package dev.fgf.media;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.fgf.FgfClient;
import dev.fgf.core.Category;
import dev.fgf.core.Config;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import dev.fgf.render.Scene;
import dev.fgf.ui.Toasts;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalInt;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Keeps the last seconds as short video pieces and joins them on request. The graphics card encodes, through the ffmpeg
 * the user installed. Sound is kept in memory beside it and laid under the video when it is saved. A recording with
 * start and stop keeps every piece from the start on.
 */
public final class Clips extends Module {
	private static final RenderPipeline PIPE = RenderPipeline.builder().withLocation(FgfClient.id("pipeline/copy")).withVertexShader(FgfClient.id("core/scene")).withFragmentShader(FgfClient.id("core/copy"))
			.withUniform("FgfScene", UniformType.UNIFORM_BUFFER).withSampler("Picture").withCull(false).withDepthWrite(false)
			.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES).build();
	private static final String[] ENCODERS = {"h264_nvenc", "h264_amf", "h264_qsv", "libx264"};
	private static final int BUFFERS = 4;
	public static Clips module;
	private final Setting.Num seconds = num("seconds", "Length", 30, 10, 120, 5, " s"), fps = num("fps", "Frames per second", 60, 30, 60, 30, "");
	private final Setting.Choice height = choice("height", "Height", 1, "720", "1080", "1440");
	private final Setting.Bool game = bool("sound_game", "Sound of the game", true), music = bool("sound_music", "Sound of Spotify", false),
			discord = bool("sound_discord", "Sound of Discord (ask the others first)", false), mic = bool("sound_mic", "My microphone", false);
	private static final int LONGEST = 30 * 60; // seconds of one recording
	private final Scene scene = new Scene();
	private Sound sound;
	/** Start of a running recording, 0 = only the replay buffer. */
	private long since;
	/** The same moment by the file clock: older pieces do not belong to the recording. */
	private long sinceWall;
	/** The replay was off before the recording, so it goes off again after it. */
	private boolean restoreOff;
	/** Writes the sound of a recording, away from the render thread. */
	private final java.util.concurrent.ExecutorService writer = java.util.concurrent.Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("Atomic clip track").factory());
	private java.io.OutputStream track;
	private Path trackFile;
	private long trackEnd;
	private volatile Recorder recorder;
	private volatile String state = "Off";
	private long next;

	private static final class Slot {
		final GpuBuffer buffer;
		volatile boolean busy;

		Slot(GpuBuffer b) {
			buffer = b;
		}
	}

	private final class Recorder {
		final int w, h, rate;
		final Scene.Target target;
		final Slot[] slots = new Slot[BUFFERS];
		final BlockingQueue<byte[]> full = new ArrayBlockingQueue<>(BUFFERS), empty = new ArrayBlockingQueue<>(BUFFERS + 1);
		volatile boolean dead;
		volatile Process process;
		final Thread thread;
		/** When the encoder took its first frame: second 0 of the video pieces. */
		volatile long began;

		Recorder(int w, int h) {
			this.w = w;
			this.h = h;
			rate = fps.i();
			target = new Scene.Target("fgf clip", w, h);
			for (int i = 0; i < BUFFERS; i++) {
				slots[i] = new Slot(RenderSystem.getDevice().createBuffer(() -> "fgf clip", GpuBuffer.USAGE_COPY_DST | GpuBuffer.USAGE_MAP_READ, (long) w * h * 4));
				empty.add(new byte[w * h * 4]);
			}
			thread = new Thread(this::run, "Atomic clips");
			thread.setDaemon(true);
			thread.start();
		}

		private void run() {
			Path exe = ffmpeg();
			if (exe == null) {
				state = "ffmpeg is not installed";
				dead = true;
				return;
			}
			for (String enc : ENCODERS) {
				if (dead) return;
				try {
					if (since == 0) clear();
					Files.createDirectories(ring());
					List<String> c = new ArrayList<>(List.of(exe.toString(), "-hide_banner", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgba", "-video_size", w + "x" + h, "-use_wallclock_as_timestamps", "1",
							"-i", "pipe:0", "-vf", "vflip,format=yuv420p", "-fps_mode", "cfr", "-r", Integer.toString(rate), "-c:v", enc, "-g", Integer.toString(rate * 2), "-muxdelay", "0", "-muxpreload", "0", "-b:v", System.getProperty("fgf.clip.rate") != null ? System.getProperty("fgf.clip.rate") : h > 1100 ? "24M" : h > 800 ? "14M" : "8M"));
					if (enc.equals("libx264")) c.addAll(List.of("-preset", "ultrafast"));
					c.addAll(List.of("-f", "segment", "-segment_time", "2", "-segment_format", "mpegts", "-flush_packets", "1", ring().resolve("part" + System.currentTimeMillis() + "-%05d.ts").toString()));
					Process p = new ProcessBuilder(c).redirectErrorStream(true).redirectOutput(ring().resolve("log.txt").toFile()).start();
					process = p;
					long start = System.nanoTime(), pruned = start;
					try (OutputStream out = p.getOutputStream()) {
						while (!dead) {
							byte[] b = full.poll(200, TimeUnit.MILLISECONDS);
							if (b != null) {
								out.write(b);
								if (began == 0) {
									out.flush();
									began = System.nanoTime();
								}
								empty.offer(b);
							}
							if (System.nanoTime() - pruned > 2_000_000_000L) {
								pruned = System.nanoTime();
								prune();
							}
							if (!p.isAlive()) throw new IOException("encoder ended");
							if (System.nanoTime() - start > 2_500_000_000L) state = "Recording";
						}
					} catch (IOException e) {
						if (dead) return;
						FgfClient.LOG.info("Clip encoder {} cannot be used here", enc);
						if (System.nanoTime() - start > 20_000_000_000L) break; // worked before, so another encoder will not help
						continue;
					} finally {
						if (!p.waitFor(2, TimeUnit.SECONDS)) p.destroyForcibly();
					}
					return;
				} catch (IOException e) {
					FgfClient.LOG.warn("Clips cannot start", e);
				} catch (InterruptedException e) {
					return;
				}
			}
			state = "The video encoder does not start";
			dead = true;
		}

		void close() {
			dead = true;
			target.close();
			for (Slot s : slots) if (!s.busy) s.buffer.close(); // a busy one is closed by its callback
		}
	}

	public Clips() {
		super("clips", "Replay clips", Category.GENERAL, Cost.MEDIUM, Risk.SAFE, false, "Keeps the last seconds of the game as video on this PC. Save them with a key, or record from start to stop. Needs ffmpeg. You choose which sound goes with it.");
		group("Pictures and clips");
		module = this;
	}

	/** A source beyond the game is switched on. */
	public boolean wantsMore() {
		return music.v || discord.v || mic.v;
	}

	public static String state() {
		return module.state;
	}

	public static Path folder() {
		return FabricLoader.getInstance().getGameDir().resolve("clips");
	}

	private static Path ring() {
		return Config.dir().resolve("clip-parts");
	}

	/** Only from PATH, never from the current folder. */
	public static Path ffmpeg() {
		boolean win = System.getProperty("os.name").startsWith("Windows");
		if (Files.isRegularFile(FfmpegInstall.installed())) return FfmpegInstall.installed();
		for (String d : System.getenv().getOrDefault("PATH", System.getenv().getOrDefault("Path", "")).split(File.pathSeparator)) try {
			Path p = Path.of(d.replace("\"", "")).resolve(win ? "ffmpeg.exe" : "ffmpeg");
			if (p.isAbsolute() && Files.isRegularFile(p)) return p;
		} catch (RuntimeException e) {
			// broken PATH entry
		}
		return null;
	}

	private static void clear() throws IOException {
		if (!Files.isDirectory(ring())) return;
		try (var s = Files.list(ring())) {
			for (Path p : s.filter(f -> f.getFileName().toString().matches("part[\\d-]+\\.ts")).toList()) p.toFile().delete(); // one still held by an ending encoder goes later
		}
	}

	@Override
	protected void onToggle(boolean on) {
		Recorder r = recorder;
		recorder = null;
		boolean save = !on && since != 0; // switched off in the middle of a recording: keep what there is
		if (r != null) r.close();
		if (save) {
			restoreOff = false;
			write(since, r);
			since = 0;
		}
		if (!on) quietSound();
		state = on ? "Starting" : "Off";
	}

	public static int compile() {
		return RenderSystem.getDevice().precompilePipeline(PIPE).isValid() ? 0 : 1;
	}

	/** Once per frame after everything is drawn. Costs one small copy when a picture is due. */
	public static void frame() {
		if (module != null && module.on()) module.capture();
	}

	private void capture() {
		var main = Minecraft.getInstance().getMainRenderTarget();
		long now = System.nanoTime();
		if (now < next) return;
		int h = Math.min(main.height, Integer.parseInt(height.get())) & ~1, w = Math.round((float) main.width * h / main.height) & ~1;
		if (w < 64 || h < 64) return;
		if (since != 0 && now - since > LONGEST * 1_000_000_000L) toggleRecording();
		Recorder r = recorder;
		if (r != null && !r.dead && since == 0 && (r.w != w || r.h != h || r.rate != fps.i())) {
			r.close();
			r = null;
		}
		if (r != null && r.dead) {
			quietSound(); // no encoder, so nothing is listened to
			return;
		}
		if (r == null) recorder = r = new Recorder(w, h);
		listen();
		long step = 1_000_000_000L / r.rate;
		next = Math.max(next + step, now);
		Slot free = null;
		for (Slot s : r.slots) if (!s.busy) free = s;
		if (free == null) return;
		scene.sun.set(w, h, 0, 0);
		var ubo = scene.upload();
		var enc = RenderSystem.getDevice().createCommandEncoder();
		try (RenderPass p = enc.createRenderPass(() -> "fgf clip", r.target.view, OptionalInt.empty())) {
			p.setPipeline(PIPE);
			p.setUniform("FgfScene", ubo);
			p.bindTexture("Picture", main.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			p.draw(0, 3);
		}
		Slot s = free;
		Recorder to = r;
		s.busy = true;
		enc.copyTextureToBuffer(r.target.texture, s.buffer, 0, () -> {
			if (!to.dead) {
				byte[] b = to.empty.poll();
				if (b != null) try (var view = RenderSystem.getDevice().createCommandEncoder().mapBuffer(s.buffer, true, false)) {
					view.data().get(b);
					to.full.offer(b);
				}
			}
			s.busy = false;
			if (to.dead) s.buffer.close();
		}, 0);
	}

	/** Saves in progress; the pieces stay while one is copying them. */
	private final java.util.concurrent.atomic.AtomicInteger saving = new java.util.concurrent.atomic.AtomicInteger();

	/** Drops the oldest pieces beyond what the replay or the recording needs. */
	private void prune() {
		if (saving.get() > 0) return;
		try (var s = Files.list(ring())) {
			List<Path> parts = new ArrayList<>(s.filter(p -> p.toString().endsWith(".ts")).sorted(Comparator.comparingLong(p -> p.toFile().lastModified())).toList());
			for (int i = 0; i < parts.size() - keep() - 1; i++) parts.get(i).toFile().delete();
		} catch (IOException e) {
			FgfClient.LOG.debug("Old clip pieces", e);
		}
	}

	/** Pieces the recorder keeps: the replay length, or everything while a recording runs. */
	private int keep() {
		return (since != 0 ? LONGEST : seconds.i()) / 2 + 2;
	}

	private java.util.Set<String> sources() {
		var out = new java.util.LinkedHashSet<String>();
		if (game.v) out.add("game");
		if (!dev.fgf.core.Permission.CLIPS.granted()) return out; // everything beyond the game needs a yes first
		if (music.v) out.add("music");
		if (Minecraft.getInstance().level == null) return out; // people are only heard where the mark can be seen
		if (discord.v) out.add("discord");
		if (mic.v) out.add("mic");
		return out;
	}

	private java.util.Set<String> listening = java.util.Set.of();

	/** Starts or changes the sound capture, and feeds the file of a running recording. */
	private void listen() {
		var want = sources();
		if (!want.equals(listening)) {
			quietSound();
			listening = want;
			if (!want.isEmpty()) sound = new Sound(want, 130);
		}
		long now = System.nanoTime();
		if (track != null && now - trackEnd > 1_500_000_000L) feed(now - 500_000_000L);
	}

	/** Appends the sound up to this time to the running recording, silence where no source is chosen. */
	private void feed(long to) {
		byte[] heard = sound != null ? sound.ring.read(trackEnd, to) : new byte[(int) ((to - trackEnd) / 1e9 * dev.fgf.audio.Listener.RATE) * 4];
		trackEnd = to;
		java.io.OutputStream out = track;
		writer.execute(() -> {
			try {
				out.write(heard);
			} catch (IOException e) {
				FgfClient.LOG.warn("Sound of the recording", e);
			}
		});
	}

	private void quietSound() {
		if (sound != null) sound.close();
		sound = null;
		listening = java.util.Set.of();
	}

	/** What the screen says while something is recorded, or null. */
	public static String badge() {
		if (module == null || !module.on()) return null;
		boolean voice = module.listening.contains("mic"), talk = module.listening.contains("discord");
		String more = (voice ? " · " + T.t("Microphone") : "") + (talk ? " · Discord" : "");
		if (module.since != 0) {
			long s = (System.nanoTime() - module.since) / 1_000_000_000L;
			return "REC " + s / 60 + ":" + String.format(java.util.Locale.ROOT, "%02d", s % 60) + more;
		}
		return more.isEmpty() ? null : T.t("Replay") + more; // the plain replay buffer stays quiet unless it hears people
	}

	/** The mark at the bottom right. Drawn even with the HUD hidden, a recording is never a secret. */
	public static void mark(net.minecraft.client.gui.GuiGraphics g) {
		String rec = badge();
		if (rec == null) return;
		float k = g.guiHeight() / 540f, vw = g.guiWidth() / k;
		g.pose().pushMatrix();
		g.pose().scale(k, k);
		MARK.begin(g);
		float bw = MARK.width(dev.fgf.ui.SdfFont.BOLD, rec, 9) + 24, bx = vw - bw - 6, by = 540 - 74;
		MARK.rect(bx, by, bw, 17, 8.5f, 0xD0101018);
		MARK.circle(bx + 10, by + 8.5f, 3.5f, dev.fgf.ui.Theme.BAD);
		MARK.text(dev.fgf.ui.SdfFont.BOLD, rec, bx + 18, by + 3.6f, 9, 0xFFFFFFFF);
		MARK.flush();
		g.pose().popMatrix();
	}

	private static final dev.fgf.ui.Draw MARK = new dev.fgf.ui.Draw();

	public static boolean recording() {
		return module.since != 0;
	}

	/** Starts a recording, or stops the running one and saves it. */
	public static void toggleRecording() {
		Clips c = module;
		if (c.since != 0) {
			c.write(c.since, null);
			c.since = 0;
			return;
		}
		if (ffmpeg() == null) {
			Toasts.bad(T.t("Clips") + ": " + T.t("ffmpeg is not installed"));
			return;
		}
		if (folder().toFile().getUsableSpace() != 0 && folder().toFile().getUsableSpace() < 3_000_000_000L) {
			Toasts.bad(T.t("Less than 3 GB are free, the recording does not start."));
			return;
		}
		c.restoreOff = !c.on();
		c.setEnabled(true);
		c.since = System.nanoTime();
		c.sinceWall = System.currentTimeMillis();
		try {
			Files.createDirectories(Config.dir());
			c.trackFile = Files.createTempFile(Config.dir(), "recording", ".pcm");
			c.track = Files.newOutputStream(c.trackFile);
			c.trackEnd = c.since;
		} catch (IOException e) {
			FgfClient.LOG.warn("Sound of the recording", e);
		}
		Toasts.good(T.t("Recording starts"));
	}

	/** Joins the pieces into one mp4. */
	public static void save() {
		if (!module.on() || !module.state.equals("Recording")) {
			Toasts.bad(T.t("Clips") + ": " + T.t(module.state));
			return;
		}
		module.write(0, null);
	}

	private static int shot;

	/** A screenshot of the game without the menu: taken a few ticks after it closed. */
	public static void shootSoon() {
		shot = 4;
	}

	public static void tick(Minecraft mc) {
		if (shot > 0 && --shot == 0) net.minecraft.client.Screenshot.grab(mc.gameDirectory, mc.getMainRenderTarget(), m -> mc.execute(() -> mc.gui.getChat().addMessage(m)));
	}

	/** The time stamp a video piece begins with, in seconds. */
	private static double start(Path piece) throws IOException, InterruptedException {
		var m = java.util.regex.Pattern.compile("start: ([\\d.]+)").matcher(probe(piece));
		return m.find() ? Double.parseDouble(m.group(1)) : 0;
	}

	private static String probe(Path video) throws IOException, InterruptedException {
		Process p = new ProcessBuilder(ffmpeg().toString(), "-hide_banner", "-i", video.toString()).redirectErrorStream(true).start();
		String said = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
		p.waitFor(10, TimeUnit.SECONDS);
		return said;
	}

	/** Length of a video, read from what ffmpeg says about it. */
	static double length(Path video) throws IOException, InterruptedException {
		String said = probe(video);
		var m = java.util.regex.Pattern.compile("Duration: (\\d+):(\\d+):(\\d+(\\.\\d+)?)").matcher(said);
		return m.find() ? Integer.parseInt(m.group(1)) * 3600 + Integer.parseInt(m.group(2)) * 60 + Double.parseDouble(m.group(3)) : 0;
	}

	/** from = 0: the last seconds. Otherwise everything since the recording started at that time. */
	private void write(long from, Recorder ending) {
		Recorder made = ending != null ? ending : recorder;
		long began = made == null ? 0 : made.began;
		long end = System.nanoTime(), wall = sinceWall;
		int want = from == 0 ? seconds.i() / 2 + 1 : Integer.MAX_VALUE;
		Sound heard = sound;
		Path file = null;
		java.util.concurrent.Future<?> closed = null;
		if (from != 0 && track != null) {
			feed(end);
			java.io.OutputStream out = track;
			closed = writer.submit(() -> {
				out.close();
				return null;
			});
			file = trackFile;
			track = null;
		}
		Path pcm = file;
		java.util.concurrent.Future<?> written = closed;
		boolean off = from != 0 && restoreOff;
		saving.incrementAndGet();
		Thread.ofPlatform().daemon().name("Atomic clip save").start(() -> {
			Path video = null;
			try {
				if (ending != null) ending.thread.join(3000); // the encoder is just writing its last piece
				if (written != null) written.get(20, TimeUnit.SECONDS);
				video = Files.createTempFile(Config.dir(), "clip-video", ".mp4");
				List<Path> parts;
				try (var s = Files.list(ring())) {
					parts = new ArrayList<>(s.filter(p -> p.toString().endsWith(".ts") && (from == 0 || p.toFile().lastModified() >= wall)).sorted(Comparator.comparingLong(p -> p.toFile().lastModified())).toList());
				}
				while (parts.size() > want) parts.removeFirst();
				Files.createDirectories(folder());
				Path out = free(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss")));
				boolean withSound = pcm != null || from == 0 && heard != null;
				Path first = withSound ? video : out;
				Process p = new ProcessBuilder(ffmpeg().toString(), "-hide_banner", "-loglevel", "error", "-y", "-f", "mpegts", "-i", "pipe:0", "-c", "copy", "-movflags", "+faststart", first.toString())
						.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
				try (OutputStream o = p.getOutputStream()) {
					for (Path part : parts) Files.copy(part, o);
				}
				boolean ok = p.waitFor(120, TimeUnit.SECONDS) && p.exitValue() == 0 && Files.size(first) > 0;
				if (ok && withSound) {
					double length = length(video);
					// the time stamps of the first piece say when the video starts; the encoder lags, so its end does not
					long starts = began != 0 ? began + (long) (start(parts.getFirst()) * 1e9) : end - (long) (length * 1e9);
					var mux = new ProcessBuilder(ffmpeg().toString(), "-hide_banner", "-loglevel", "error", "-n", "-i", video.toString(), "-f", "s16le", "-ar", Integer.toString(dev.fgf.audio.Listener.RATE), "-ac", "2", "-i", "pipe:0",
							"-c:v", "copy", "-c:a", "aac", "-b:a", "160k", "-shortest", "-movflags", "+faststart", out.toString())
							.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
					try (OutputStream o = mux.getOutputStream()) {
						if (pcm == null) o.write(heard.ring.read(starts, starts + (long) (length * 1e9)));
						else {
							// the video begins with the piece that was running when the recording started
							long lead = Math.round((from - starts) / 1e9 * dev.fgf.audio.Listener.RATE) * 4;
							if (lead > 0) o.write(new byte[(int) lead]);
							try (var in = Files.newInputStream(pcm)) {
								if (lead < 0) in.skipNBytes(-lead);
								in.transferTo(o);
							}
						}
					}
					ok = mux.waitFor(120, TimeUnit.SECONDS) && mux.exitValue() == 0 && Files.size(out) > 0;
				}
				if (ok) Toasts.good(T.t("Clip saved") + ": " + out.getFileName());
				else Toasts.bad(T.t("The clip could not be saved"));
			} catch (IOException | InterruptedException | RuntimeException | java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
				FgfClient.LOG.warn("Clip", e);
				Toasts.bad(T.t("The clip could not be saved"));
			} finally {
				saving.decrementAndGet();
				try {
					if (video != null) Files.deleteIfExists(video);
					if (pcm != null) Files.deleteIfExists(pcm);
				} catch (IOException e) {
					FgfClient.LOG.warn("Clip leftovers", e);
				}
				if (off) Minecraft.getInstance().execute(() -> {
					if (since == 0) setEnabled(false);
				});
			}
		});
	}

	/** A file name that is not taken yet. */
	private static Path free(String stamp) {
		Path out = folder().resolve(stamp + ".mp4");
		for (int n = 2; Files.exists(out); n++) out = folder().resolve(stamp + "_" + n + ".mp4");
		return out;
	}
}
