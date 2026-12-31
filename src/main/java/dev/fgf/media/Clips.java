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
	private final Setting.Num seconds = num("seconds", "Length of the buffer", 30, 10, 300, 5, " s");
	private final Setting.Choice fps = choice("fps", "Frames per second", 1, "30", "60", "120"), height = choice("height", "Height", 1, "720", "1080", "1440", "Native"),
			rate = choice("bitrate", "Bit rate", 0, "Automatic", "4 Mbit/s", "8 Mbit/s", "14 Mbit/s", "24 Mbit/s", "40 Mbit/s", "80 Mbit/s"),
			encoder = choice("encoder", "Video encoder", 0, "Automatic", "NVIDIA", "AMD", "Intel", "Software");
	private final Setting.Bool game = bool("sound_game", "Sound of the game", true), music = bool("sound_music", "Sound of Spotify", false),
			discord = bool("sound_discord", "Sound of Discord (ask the others first)", false), mic = bool("sound_mic", "My microphone", false),
			tracks = bool("sound_tracks", "Separate sound tracks for game, music, Discord and microphone (needs more memory)", false),
			picture = bool("with_picture", "A picture with every clip saved by key", false);
	private final Setting.Num pause = num("auto_pause", "Automatic clips: pause between two clips", 20, 5, 300, 5, " s"),
			limit = num("auto_limit", "Automatic clips: storage limit, the oldest automatic clips that are not favourites are deleted above it, 0 = no limit", 0, 0, 500, 5, " GB");
	private final java.util.Map<ClipRules.Kind, Setting.Bool> autoOn = new java.util.EnumMap<>(ClipRules.Kind.class);
	private final java.util.Map<ClipRules.Kind, Setting.Num> autoBefore = new java.util.EnumMap<>(ClipRules.Kind.class), autoAfter = new java.util.EnumMap<>(ClipRules.Kind.class);
	/** What is saved for the keys, in the order of the key rows. */
	public static final String[][] KEYS = {{"clip", "Save the last seconds"}, {"clip_short", "Save the last 10 seconds"}, {"clip_long", "Save a long clip"}, {"record", "Start or stop a recording"},
			{"record_pause", "Pause or go on"}, {"marker", "Set a marker"}, {"clip_mic", "Switch the microphone"}, {"photo", "Take a picture"}};
	public static net.minecraft.client.KeyMapping[] keys = new net.minecraft.client.KeyMapping[0];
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
	/** The sound of a recording: "mix" and, when asked for, one file per source. */
	private final java.util.Map<String, Track> files = new java.util.LinkedHashMap<>();
	/** Pauses of the recording (start, end) and markers, on the nano clock. 0 as end = still paused. */
	private final java.util.List<long[]> pauses = new ArrayList<>();
	private final java.util.List<Long> marks = new ArrayList<>();
	private volatile long savedAt;
	private volatile String usedEncoder = "";
	private volatile Path lastClip;
	private ClipRules.Planner planner;

	private record Track(Path file, OutputStream out) {
	}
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
		final String setup;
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
			rate = Integer.parseInt(fps.get());
			setup = setup();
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
			for (String enc : encoders()) {
				if (dead) return;
				try {
					if (since == 0) clear();
					Files.createDirectories(ring());
					List<String> c = new ArrayList<>(List.of(exe.toString(), "-hide_banner", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgba", "-video_size", w + "x" + h, "-use_wallclock_as_timestamps", "1",
							"-i", "pipe:0", "-vf", "vflip,format=yuv420p", "-fps_mode", "cfr", "-r", Integer.toString(rate), "-c:v", enc, "-g", Integer.toString(rate * 2), "-muxdelay", "0", "-muxpreload", "0", "-b:v", bits(h, rate)));
						usedEncoder = enc;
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
		for (var k : ClipRules.Kind.values()) {
			var on = bool("auto_" + k.id, "Automatic clip: " + k.label, false);
			var before = num("auto_" + k.id + "_before", k.label + ": seconds before", k.before, 0, 60, 1, " s");
			var after = num("auto_" + k.id + "_after", k.label + ": seconds after", k.after, 0, 30, 1, " s");
			before.shown = after.shown = () -> on.v;
			autoOn.put(k, on);
			autoBefore.put(k, before);
			autoAfter.put(k, after);
		}
		planner = new ClipRules.Planner(new ClipRules.Settings() {
			@Override
			public boolean on(ClipRules.Kind k) {
				return autoOn.get(k).v;
			}

			@Override
			public double before(ClipRules.Kind k) {
				return autoBefore.get(k).v;
			}

			@Override
			public double after(ClipRules.Kind k) {
				return autoAfter.get(k).v;
			}

			@Override
			public double pause() {
				return pause.v;
			}
		}, 120);
		module = this;
	}

	/** Called from the start of the client: makes the keys. None of them is set, except the old one for "save". */
	public static void registerKeys(java.util.function.BiFunction<String, Integer, net.minecraft.client.KeyMapping> make) {
		keys = new net.minecraft.client.KeyMapping[KEYS.length];
		for (int i = 0; i < KEYS.length; i++) keys[i] = make.apply(KEYS[i][0], i == 0 ? org.lwjgl.glfw.GLFW.GLFW_KEY_F8 : org.lwjgl.glfw.GLFW.GLFW_KEY_UNKNOWN);
	}

	/** Setting of the quality that needs a new recorder when it changes. */
	private String setup() {
		return fps.get() + "|" + height.get() + "|" + rate.get() + "|" + encoder.get();
	}

	/** Encoders to try in this order, the last is always the software one. */
	private List<String> encoders() {
		return switch (encoder.get()) {
			case "NVIDIA" -> List.of("h264_nvenc", "libx264");
			case "AMD" -> List.of("h264_amf", "libx264");
			case "Intel" -> List.of("h264_qsv", "libx264");
			case "Software" -> List.of("libx264");
			default -> List.of(ENCODERS);
		};
	}

	/** Bit rate of the picture for ffmpeg. */
	private String bits(int h, int fps) {
		if (System.getProperty("fgf.clip.rate") != null) return System.getProperty("fgf.clip.rate");
		if (!rate.is("Automatic")) return rate.get().replace(" Mbit/s", "M");
		int base = h > 1800 ? 40 : h > 1100 ? 24 : h > 800 ? 14 : 8;
		return (fps > 60 ? base * 3 / 2 : base) + "M";
	}

	/** Seconds the buffer must hold: what the player chose, the long clip, and the longest automatic clip. */
	private int keepSeconds() {
		int most = Math.max(seconds.i(), 60);
		for (var k : ClipRules.Kind.values()) if (autoOn.get(k).v) most = Math.max(most, (int) (autoBefore.get(k).v + autoAfter.get(k).v) + 6);
		return most;
	}

	boolean wants(ClipRules.Kind k) {
		return autoOn.get(k).v;
	}

	boolean anyAuto() {
		for (var b : autoOn.values()) if (b.v) return true;
		return false;
	}

	/** A source beyond the game is switched on. */
	public boolean wantsMore() {
		return music.v || discord.v || mic.v;
	}

	public static String encoderName() {
		return module.usedEncoder;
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
			if (paused()) pauses.getLast()[1] = System.nanoTime();
			write(since, r, 0, 0, meta(false, "", "Recording"));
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
		int h = (height.is("Native") ? main.height : Math.min(main.height, Integer.parseInt(height.get()))) & ~1, w = Math.round((float) main.width * h / main.height) & ~1;
		if (w < 64 || h < 64) return;
		if (since != 0 && now - since > LONGEST * 1_000_000_000L) toggleRecording();
		Recorder r = recorder;
		if (r != null && !r.dead && since == 0 && (r.w != w || r.h != h || !r.setup.equals(setup()))) {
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
		return (since != 0 ? LONGEST : keepSeconds()) / 2 + 2;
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

	/** Starts or changes the sound capture, and feeds the files of a running recording. The ring stays when only the sources change. */
	private void listen() {
		var want = sources();
		int ring = keepSeconds() + 10;
		if (sound != null && (sound.seconds != ring || sound.separate != tracks.v)) quietSound();
		if (!want.equals(listening) || sound == null && !want.isEmpty()) {
			listening = want;
			if (want.isEmpty()) quietSound();
			else {
				if (sound == null) sound = new Sound(ring, tracks.v);
				sound.set(want);
			}
		}
		long now = System.nanoTime();
		if (!files.isEmpty() && now - trackEnd > 1_500_000_000L) feed(now - 500_000_000L);
	}

	/** Appends the sound up to this time to the running recording, silence where no source is chosen. */
	private void feed(long to) {
		long from = trackEnd;
		trackEnd = to;
		for (var e : files.entrySet()) {
			AudioRing ring = sound == null ? null : e.getKey().equals("mix") ? sound.ring : sound.of(e.getKey());
			byte[] heard = ring != null ? ring.read(from, to) : new byte[(int) ((to - from) / 1e9 * dev.fgf.audio.Listener.RATE) * 4];
			OutputStream out = e.getValue().out();
			writer.execute(() -> {
				try {
					out.write(heard);
				} catch (IOException ex) {
					FgfClient.LOG.warn("Sound of the recording", ex);
				}
			});
		}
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
			String paused = module.paused() ? T.t("PAUSED") : "REC";
			return paused + " " + time(module.recorded()) + more;
		}
		return more.isEmpty() ? null : T.t("Replay") + more; // the plain replay buffer stays quiet unless it hears people
	}

	private static String time(long s) {
		return s / 60 + ":" + String.format(java.util.Locale.ROOT, "%02d", s % 60);
	}

	/** Seconds of the recording without the pauses. */
	private long recorded() {
		long now = System.nanoTime(), lost = 0;
		for (long[] p : pauses) lost += (p[1] == 0 ? now : p[1]) - p[0];
		return (now - since - lost) / 1_000_000_000L;
	}

	public boolean paused() {
		return !pauses.isEmpty() && pauses.getLast()[1] == 0;
	}

	/** The small state for the HUD: buffer, recording with time, microphone, saved. Null when there is nothing to say. */
	public static String hud() {
		if (module == null || !module.on()) return null;
		var out = new ArrayList<String>();
		if (module.since != 0) out.add((module.paused() ? T.t("Paused") : T.t("Recording")) + " " + time(module.recorded()));
		else if (module.state.equals("Recording")) out.add(T.t("Buffer") + " " + module.seconds.i() + " s");
		else out.add(T.t(module.state));
		if (module.listening.contains("mic")) out.add(T.t("Microphone"));
		if (module.listening.contains("discord")) out.add("Discord");
		if (System.nanoTime() - module.savedAt < 4_000_000_000L) out.add(T.t("Saved"));
		return String.join(" · ", out);
	}

	private static dev.fgf.core.Module hudPart;

	/** The mark at the bottom right. It stays for a recording of other people, and in place of the HUD part while that is hidden. */
	public static void mark(net.minecraft.client.gui.GuiGraphics g) {
		String rec = badge();
		if (rec == null) return;
		if (hudPart == null) hudPart = dev.fgf.core.Modules.get("hud_clips");
		if (hudPart != null && hudPart.on() && !Minecraft.getInstance().options.hideGui && !module.listening.contains("mic") && !module.listening.contains("discord")) return; // the part says it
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
			long now = System.nanoTime();
			if (c.paused()) c.pauses.getLast()[1] = now;
			c.write(c.since, null, 0, 0, c.meta(false, "", "Recording"));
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
		c.pauses.clear();
		c.marks.clear();
		try {
			Files.createDirectories(Config.dir());
			c.files.clear();
			var names = new ArrayList<>(List.of("mix"));
			if (c.tracks.v) names.addAll(c.sources());
			for (String n : names) {
				Path f = Files.createTempFile(Config.dir(), "recording", ".pcm");
				c.files.put(n, new Track(f, Files.newOutputStream(f)));
			}
			c.trackEnd = c.since;
		} catch (IOException e) {
			FgfClient.LOG.warn("Sound of the recording", e);
		}
		Toasts.good(T.t("Recording starts"));
	}

	/** Pauses the running recording, or goes on. */
	public static void togglePause() {
		Clips c = module;
		if (c.since == 0) {
			Toasts.info(T.t("No recording is running"));
			return;
		}
		long now = System.nanoTime();
		if (c.paused()) c.pauses.getLast()[1] = now;
		else c.pauses.add(new long[]{now, 0});
		Toasts.info(T.t(c.paused() ? "Recording paused" : "Recording goes on"));
	}

	/** A marker in the running recording. */
	public static void marker() {
		Clips c = module;
		if (c.since == 0 || c.paused()) {
			Toasts.info(T.t("Markers can be set while a recording runs"));
			return;
		}
		c.marks.add(System.nanoTime());
		Toasts.info(T.t("Marker") + " " + c.marks.size());
	}

	/** The microphone for the clips on or off. It still needs the permission of the page. */
	public static void toggleMic() {
		Clips c = module;
		if (!dev.fgf.core.Permission.CLIPS.granted()) {
			Toasts.bad(T.t("Allow the microphone on the Clips page first"));
			return;
		}
		c.mic.v = !c.mic.v;
		Config.save();
		Toasts.info(T.t("Microphone") + ": " + T.t(c.mic.v ? "On" : "Off"));
	}

	/** A picture of the game at this moment. */
	public static void photo() {
		var mc = Minecraft.getInstance();
		net.minecraft.client.Screenshot.grab(mc.gameDirectory, mc.getMainRenderTarget(), m -> mc.execute(() -> mc.gui.getChat().addMessage(m)));
	}

	/** Joins the last seconds into one mp4. */
	public static void save() {
		saveLast(module.seconds.i());
	}

	/** The last seconds as far as the buffer goes. 0 or less: the whole buffer. */
	public static void saveLast(int sec) {
		if (!module.on() || !module.state.equals("Recording")) {
			Toasts.bad(T.t("Clips") + ": " + T.t(module.state));
			return;
		}
		long now = System.nanoTime();
		module.write(0, null, now - Math.min(sec, module.keepSeconds()) * 1_000_000_000L, now, module.meta(false, "", "Replay"));
		if (module.picture.v) photo();
	}

	public static void saveLong() {
		saveLast(Math.max(60, module.seconds.i()));
	}

	/** A name, server and time to go with a clip. */
	private ClipIndex.Meta meta(boolean auto, String event, String what) {
		var m = new ClipIndex.Meta();
		m.auto = auto;
		m.event = event;
		m.server = where();
		m.time = System.currentTimeMillis();
		m.title = what + (m.server.isEmpty() ? "" : ", " + m.server);
		return m;
	}

	/** The server address without the port, or the world for a single player game. */
	static String where() {
		var mc = Minecraft.getInstance();
		if (mc.getCurrentServer() != null) return mc.getCurrentServer().ip.replaceAll(":\\d+$", "");
		return mc.level == null ? "" : T.t("Singleplayer");
	}

	private static int shot;

	/** A screenshot of the game without the menu: taken a few ticks after it closed. */
	public static void shootSoon() {
		shot = 4;
	}

	public static void tick(Minecraft mc) {
		if (shot > 0 && --shot == 0) photo();
		var k = keys;
		if (k.length < KEYS.length || module == null) return;
		while (k[0].consumeClick()) save();
		while (k[1].consumeClick()) saveLast(10);
		while (k[2].consumeClick()) saveLong();
		while (k[3].consumeClick()) toggleRecording();
		while (k[4].consumeClick()) togglePause();
		while (k[5].consumeClick()) marker();
		while (k[6].consumeClick()) toggleMic();
		while (k[7].consumeClick()) photo();
		if (module.on()) ClipEvents.tick(mc, module);
	}

	/** An event happened: the planner joins it with close ones. Safe to call when the clips are off. */
	public static void event(ClipRules.Kind kind, String detail, int count, double first) {
		if (module == null || !module.on() || !module.anyAuto()) return;
		module.planner.submit(kind, System.nanoTime() / 1e9, first, detail, count);
	}

	/** Saves what the planner says is ready. Once per tick. */
	void autoTick() {
		var plan = planner.due(System.nanoTime() / 1e9);
		if (plan == null) return;
		if (!state.equals("Recording")) return;
		long now = System.nanoTime();
		double late = now / 1e9;
		var meta = meta(true, plan.main().id, "");
		meta.title = ClipRules.title(plan, meta.server);
		write(0, null, now - (long) ((late - plan.from()) * 1e9), now - (long) ((late - plan.to()) * 1e9), meta);
	}

	/** Own clips (made by itself, not favourites) beyond the storage limit go, oldest first. */
	private void trim() {
		if (limit.v <= 0) return;
		try (var s = Files.list(folder())) {
			var all = new ArrayList<ClipRules.Entry>();
			for (Path p : s.filter(f -> f.toString().endsWith(".mp4")).toList()) {
				var m = index().get(p.getFileName().toString());
				all.add(new ClipRules.Entry(p.getFileName().toString(), p.toFile().length(), p.toFile().lastModified(), m != null && m.auto, m != null && m.favourite));
			}
			for (String name : ClipRules.trim(all, (long) (limit.v * 1_000_000_000L))) {
				Files.deleteIfExists(folder().resolve(name));
				index().remove(name);
			}
		} catch (IOException e) {
			FgfClient.LOG.warn("Storage limit", e);
		}
	}

	private static ClipIndex index;

	/** The index file as text, for the tests. */
	public static String indexText() {
		try {
			return Files.readString(folder().resolve("atomic-index.json"));
		} catch (IOException e) {
			return "";
		}
	}

	static synchronized ClipIndex index() {
		if (index == null) index = new ClipIndex(folder());
		return index;
	}

	/** The time stamp a video piece begins with, in seconds. */
	private static double start(Path piece) throws IOException, InterruptedException {
		var m = java.util.regex.Pattern.compile("start: ([\\d.]+)").matcher(probe(piece));
		return m.find() ? Double.parseDouble(m.group(1)) : 0;
	}

	private static String probe(Path video) throws IOException, InterruptedException {
		return said(10, ffmpeg().toString(), "-hide_banner", "-i", video.toString());
	}

	/** Runs a short command and returns what it prints. One that hangs is ended after the time, then its output closes too. */
	static String said(int seconds, String... command) throws IOException {
		Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
		p.onExit().orTimeout(seconds, TimeUnit.SECONDS).whenCompleteAsync((done, late) -> { // the thread that reports the end has almost no stack
			if (late != null) p.destroyForcibly();
		});
		return new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
	}

	/** Length of a video, read from what ffmpeg says about it. */
	static double length(Path video) throws IOException, InterruptedException {
		String said = probe(video);
		var m = java.util.regex.Pattern.compile("Duration: (\\d+):(\\d+):(\\d+(\\.\\d+)?)").matcher(said);
		return m.find() ? Integer.parseInt(m.group(1)) * 3600 + Integer.parseInt(m.group(2)) * 60 + Double.parseDouble(m.group(3)) : 0;
	}

	/** Where a time on the nano clock lies on the clock of the file dates. */
	private static long wall(long nano, long nowNano, long nowMs) {
		return nowMs - (nowNano - nano) / 1_000_000;
	}

	/**
	 * from != 0: everything since the recording started at that time, with its pauses and markers.
	 * Otherwise the pieces between winFrom and winTo (nano clock). meta says what the clip is.
	 */
	private void write(long from, Recorder ending, long winFrom, long winTo, ClipIndex.Meta meta) {
		Recorder made = ending != null ? ending : recorder;
		long began = made == null ? 0 : made.began;
		long end = System.nanoTime(), nowMs = System.currentTimeMillis(), wall = sinceWall;
		boolean whole = from != 0;
		long wallFrom = wall(winFrom, end, nowMs), wallTo = wall(winTo, end, nowMs) + 2500;
		var cut = whole ? List.copyOf(pauses) : List.<long[]>of();
		var marked = whole ? List.copyOf(marks) : List.<Long>of();
		Sound heard = sound;
		var pcm = new java.util.LinkedHashMap<String, Path>();
		java.util.concurrent.Future<?> closed = null;
		if (whole && !files.isEmpty()) {
			feed(end);
			var open = new ArrayList<>(files.values());
			closed = writer.submit(() -> {
				for (Track t : open) t.out().close();
				return null;
			});
			for (var e : files.entrySet()) pcm.put(e.getKey(), e.getValue().file());
			files.clear();
		}
		java.util.concurrent.Future<?> written = closed;
		boolean off = whole && restoreOff;
		boolean split = tracks.v && heard != null && heard.separate;
		saving.incrementAndGet();
		Thread.ofPlatform().daemon().name("Atomic clip save").start(() -> {
			Path video = null;
			var temps = new ArrayList<Path>();
			try {
				if (ending != null) ending.thread.join(3000); // the encoder is just writing its last piece
				if (written != null) written.get(20, TimeUnit.SECONDS);
				video = Files.createTempFile(Config.dir(), "clip-video", ".mp4");
				List<Path> parts;
				try (var s = Files.list(ring())) {
					parts = new ArrayList<>(s.filter(p -> p.toString().endsWith(".ts") && (whole ? p.toFile().lastModified() >= wall : p.toFile().lastModified() >= wallFrom && p.toFile().lastModified() <= wallTo))
							.sorted(Comparator.comparingLong(p -> p.toFile().lastModified())).toList());
				}
				if (parts.isEmpty()) throw new IOException("no pieces");
				Files.createDirectories(folder());
				String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss"));
				Path out = free(meta.auto ? ClipRules.fileSafe(meta.title) + " " + stamp : stamp);
				boolean withSound = !pcm.isEmpty() || !whole && heard != null;
				boolean needs = withSound || !cut.isEmpty();
				Path first = needs ? video : out;
				Process p = new ProcessBuilder(ffmpeg().toString(), "-hide_banner", "-loglevel", "error", "-y", "-f", "mpegts", "-i", "pipe:0", "-c", "copy", "-movflags", "+faststart", first.toString())
						.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
				try (OutputStream o = p.getOutputStream()) {
					for (Path part : parts) Files.copy(part, o);
				}
				boolean ok = p.waitFor(120, TimeUnit.SECONDS) && p.exitValue() == 0 && Files.size(first) > 0;
				if (ok && needs) {
					double length = length(video);
					// the time stamps of the first piece say when the video starts; the encoder lags, so its end does not
					long starts = began != 0 ? began + (long) (start(parts.getFirst()) * 1e9) : end - (long) (length * 1e9);
					var inputs = new ArrayList<String>();
					var names = new ArrayList<String>();
					if (withSound) {
						var want = new ArrayList<>(List.of("mix"));
						if (split) want.addAll(heard.names());
						for (String n : whole ? new ArrayList<>(pcm.keySet()) : want) {
							Path f;
							if (whole) {
								// the video begins with the piece that was running when the recording started
								long lead = Math.round((from - starts) / 1e9 * dev.fgf.audio.Listener.RATE) * 4;
								f = Files.createTempFile(Config.dir(), "clip-sound", ".pcm");
								temps.add(f);
								try (OutputStream o = Files.newOutputStream(f); var in = Files.newInputStream(pcm.get(n))) {
									if (lead > 0) o.write(new byte[(int) lead]);
									else if (lead < 0) in.skipNBytes(-lead);
									in.transferTo(o);
								}
							} else {
								AudioRing r = n.equals("mix") ? heard.ring : heard.of(n);
								if (r == null) continue;
								f = Files.createTempFile(Config.dir(), "clip-sound", ".pcm");
								temps.add(f);
								Files.write(f, r.read(starts, starts + (long) (length * 1e9)));
							}
							inputs.addAll(List.of("-f", "s16le", "-ar", Integer.toString(dev.fgf.audio.Listener.RATE), "-ac", "2", "-i", f.toString()));
							names.add(n);
						}
					}
					// pauses as seconds in the video, then what is left of them after cutting
					var gaps = new ArrayList<double[]>();
					for (long[] pz : cut) gaps.add(new double[]{(pz[0] - starts) / 1e9, ((pz[1] == 0 ? end : pz[1]) - starts) / 1e9});
					for (long m : marked) {
						double t = ClipRules.shift((m - starts) / 1e9, gaps);
						if (t >= 0 && t <= length) meta.markers.add(Math.round(t * 10) / 10.0);
					}
					boolean cutting = !gaps.isEmpty();
					for (String enc : cutting ? ENCODERS : new String[]{"copy"}) {
						var c = new ArrayList<>(List.of(ffmpeg().toString(), "-hide_banner", "-loglevel", "error", "-n", "-i", video.toString()));
						c.addAll(inputs);
						if (cutting) {
							String keep = ClipRules.keep(gaps);
							var f = new StringBuilder("[0:v]select='" + keep + "',setpts=N/FRAME_RATE/TB[v]");
							for (int i = 0; i < names.size(); i++) f.append(";[").append(i + 1).append(":a]aselect='").append(keep).append("',asetpts=N/SR/TB[a").append(i).append("]");
							c.addAll(List.of("-filter_complex", f.toString(), "-map", "[v]"));
							for (int i = 0; i < names.size(); i++) c.addAll(List.of("-map", "[a" + i + "]"));
							c.addAll(List.of("-c:v", enc, "-b:v", "14M"));
						} else {
							c.addAll(List.of("-map", "0:v"));
							for (int i = 0; i < names.size(); i++) c.addAll(List.of("-map", Integer.toString(i + 1) + ":a"));
							c.addAll(List.of("-c:v", "copy"));
						}
						for (int i = 0; i < names.size(); i++) c.addAll(List.of("-metadata:s:a:" + i, "title=" + T.t(names.get(i).equals("mix") ? "All sound" : names.get(i))));
						if (!names.isEmpty()) c.addAll(List.of("-c:a", "aac", "-b:a", "160k", "-shortest"));
						Path making = ring().resolve("making-" + out.getFileName()); // a clip is seen only when it is complete
						temps.add(making);
						Files.deleteIfExists(making);
						c.addAll(List.of("-movflags", "+faststart", making.toString()));
						var mux = new ProcessBuilder(c).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
						ok = mux.waitFor(whole ? 600 : 120, TimeUnit.SECONDS) && mux.exitValue() == 0 && Files.size(making) > 0;
						if (ok) {
							Files.move(making, out);
							break;
						}
						mux.destroyForcibly();
					}
				}
				if (ok) {
					index().put(out.getFileName().toString(), meta);
					lastClip = out;
					saved(out, meta);
				} else Toasts.bad(T.t("The clip could not be saved"));
			} catch (IOException | InterruptedException | RuntimeException | java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
				FgfClient.LOG.warn("Clip", e);
				Toasts.bad(T.t("The clip could not be saved"));
			} finally {
				saving.decrementAndGet();
				try {
					if (video != null) Files.deleteIfExists(video);
					for (Path f : pcm.values()) Files.deleteIfExists(f);
					for (Path f : temps) Files.deleteIfExists(f);
				} catch (IOException e) {
					FgfClient.LOG.warn("Clip leftovers", e);
				}
				if (off) Minecraft.getInstance().execute(() -> {
					if (since == 0) setEnabled(false);
				});
			}
		});
	}

	/** On the game thread: sound, the toast with picture, the storage limit. */
	private void saved(Path out, ClipIndex.Meta meta) {
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> {
			savedAt = System.nanoTime();
			mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP, 1.4f, 0.6f));
			String key = ClipPage.keyOf(out);
			Toasts.clip(T.t("Clip saved") + ": " + meta.title, () -> dev.fgf.menu.Pictures.get(key, () -> ClipPage.thumb(out, key)), () -> ClipPage.open(out, false), () -> ClipPage.open(out, true));
		});
		if (meta.auto) trim();
	}

	/** A file name that is not taken yet. */
	private static Path free(String stamp) {
		Path out = folder().resolve(stamp + ".mp4");
		for (int n = 2; Files.exists(out); n++) out = folder().resolve(stamp + "_" + n + ".mp4");
		return out;
	}
}
