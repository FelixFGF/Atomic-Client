package dev.fgf.audio;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.sun.jna.Platform;
import dev.fgf.FgfClient;
import dev.fgf.core.Category;
import dev.fgf.core.Config;
import dev.fgf.core.Module;
import dev.fgf.core.Permission;
import dev.fgf.core.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Connects the running player with the client: song, cover, lyrics, buttons and beat. Works on own threads, starts only what the user allowed. */
public final class Music extends Module {
	private static final String APP = System.getProperty("fgf.player", "spotify"); // tests use an own player
	public static Music module;
	private static volatile Media.Now now;
	private static volatile Lyrics lyrics = Lyrics.NONE;
	private static volatile String lyricsState = "", problem = "";
	private static volatile float volume = -1;
	private static final LinkedBlockingQueue<Consumer<Media>> CLICKS = new LinkedBlockingQueue<>();
	private static Thread watcher, listener;
	private static DynamicTexture cover;
	private static int color = 0xFF9C8CFF;
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();

	private final Setting.Num delay = num("delay", "Sound delay (Bluetooth)", 0, -100, 400, 5, " ms");
	private final Setting.Num words = num("lyrics_offset", "Shift lyrics", 0, -2000, 2000, 50, " ms");

	public Music() {
		super("music", "Spotify connection", Category.MUSIC, Cost.LOW, Risk.SAFE, true, "Reads the running Spotify app on this PC. Free and premium work, no login needed. Each part needs your permission.");
		group("Connection");
		module = this;
	}

	@Override
	public void tick() {
		Beat.delay = delay.v / 1000;
		if (!Platform.isWindows()) return;
		if (Permission.MEDIA.granted() && (watcher == null || !watcher.isAlive())) (watcher = thread("Atomic music", Music::watch)).start();
		if (Permission.AUDIO.granted() && (listener == null || !listener.isAlive())) (listener = thread("Atomic beat", Music::listen)).start();
	}

	private static Thread thread(String name, Runnable r) {
		Thread t = new Thread(r, name);
		t.setDaemon(true);
		return t;
	}

	private static boolean wants(Permission p) {
		return module.on() && p.granted();
	}

	// ---- state for the interface ----

	public static boolean active() {
		return now != null && !now.title().isEmpty();
	}

	public static boolean playing() {
		return active() && now.playing();
	}

	public static String title() {
		return active() ? now.title() : "";
	}

	public static String artist() {
		return active() ? now.artist() : "";
	}

	public static double length() {
		return active() ? now.length() : 0;
	}

	/** Song position in seconds at this moment. */
	public static double position() {
		Media.Now n = now;
		if (n == null) return 0;
		double p = n.position() + (n.playing() ? (System.nanoTime() - n.at()) / 1e9 : 0);
		return n.length() > 0 ? Math.min(p, n.length()) : p;
	}

	/** Position for lyrics, including the user's corrections. */
	public static double lyricTime() {
		return position() + (module.words.v - module.delay.v) / 1000;
	}

	public static Lyrics lyrics() {
		return active() ? lyrics : Lyrics.NONE;
	}

	/** What happened to the lyrics search, empty while everything is fine. */
	public static String lyricsState() {
		return lyricsState;
	}

	public static String problem() {
		return problem;
	}

	public static GpuTextureView cover() {
		return active() && cover != null ? cover.getTextureView() : null;
	}

	/** Strongest colour of the cover, readable on dark. */
	public static int coverColor() {
		return color;
	}

	public static float volume() {
		return volume;
	}

	// ---- buttons ----

	public static void playPause() {
		CLICKS.add(Media::playPause);
	}

	public static void next() {
		CLICKS.add(Media::next);
	}

	public static void previous() {
		CLICKS.add(Media::previous);
	}

	public static void seek(double seconds) {
		CLICKS.add(m -> m.seek(seconds));
	}

	public static void volume(float v) {
		volume = v;
		CLICKS.add(m -> Media.volume(pids(), v));
	}

	// ---- threads ----

	private static void watch() {
		Media media = null;
		String key = "";
		int round = 0;
		try {
			media = new Media(APP);
			while (wants(Permission.MEDIA)) {
				Media.Now n = media.read(), old = now;
				if (n != null && old != null && n.playing() && (!old.playing() || Math.abs(n.position() - old.position() - (n.at() - old.at()) / 1e9) > 1.5)) Beat.anew = true;
				now = n;
				String k = n == null ? "" : n.title() + "\n" + n.artist();
				if (!k.equals(key) && !k.isBlank()) {
					key = k;
					Beat.song++;
					Beat.anew = true;
					lyrics = Lyrics.NONE;
					Thread.sleep(350); // the player fills in cover and length a moment later
					n = media.read();
					now = n;
					if (n != null) {
						cover(media.cover());
						Media.Now song = n;
						thread("Atomic lyrics", () -> load(song)).start();
						History.played(n.title(), n.artist());
					}
				}
				if (round++ % 20 == 0 && n != null) volume = Media.volume(pids(), -1);
				problem = "";
				Consumer<Media> click = CLICKS.poll(300, TimeUnit.MILLISECONDS);
				while (click != null) {
					click.accept(media);
					click = CLICKS.poll();
				}
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (RuntimeException | LinkageError e) {
			problem = String.valueOf(e.getMessage());
			FgfClient.LOG.warn("Music connection stopped: {}", e.toString());
			pause();
		} finally {
			now = null;
			if (media != null) media.close();
		}
	}

	private static void pause() {
		try {
			Thread.sleep(5000);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private static void listen() {
		try {
			while (wants(Permission.AUDIO)) {
				long pid = root();
				if (pid < 0) {
					Thread.sleep(2000);
					continue;
				}
				Listener.run(pid, Listener.beat(new BeatTracker()), () -> wants(Permission.AUDIO) && ProcessHandle.of(pid).isPresent());
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (RuntimeException | LinkageError e) {
			problem = String.valueOf(e.getMessage());
			FgfClient.LOG.warn("Beat listener stopped: {}", e.toString());
			pause();
		}
	}

	private static boolean player(ProcessHandle p) {
		return p.info().command().map(c -> c.toLowerCase(java.util.Locale.ROOT).endsWith(APP + ".exe")).orElse(false);
	}

	/** Main process of the player, its helpers make the sound. */
	private static long root() {
		String fixed = System.getProperty("fgf.player.pid");
		if (fixed != null) return Long.parseLong(fixed);
		return ProcessHandle.allProcesses().filter(Music::player).filter(p -> p.parent().map(q -> !player(q)).orElse(true)).mapToLong(ProcessHandle::pid).findFirst().orElse(-1);
	}

	private static Set<Long> pids() {
		Set<Long> out = new HashSet<>();
		long r = root();
		out.add(r);
		ProcessHandle.of(r).ifPresent(p -> p.descendants().forEach(c -> out.add(c.pid())));
		return out;
	}

	private static void cover(byte[] bytes) {
		NativeImage read = null;
		if (bytes != null) try {
			read = decode(bytes);
		} catch (IOException e) {
			FgfClient.LOG.debug("cover not readable", e);
		}
		NativeImage img = read;
		int c = img == null ? 0xFF9C8CFF : strongest(img);
		Minecraft.getInstance().execute(() -> {
			if (cover != null) cover.close();
			cover = img == null ? null : new DynamicTexture(() -> "fgf cover", img);
			color = c;
		});
	}

	/** Players send PNG or JPEG, the game's reader only takes PNG. */
	private static NativeImage decode(byte[] bytes) throws IOException {
		var img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(bytes));
		if (img == null) throw new IOException("unknown image");
		int w = Math.min(img.getWidth(), 640), h = Math.min(img.getHeight(), 640);
		NativeImage out = new NativeImage(w, h, false);
		for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) out.setPixel(x, y, img.getRGB(x * img.getWidth() / w, y * img.getHeight() / h) | 0xFF000000);
		return out;
	}

	private static int strongest(NativeImage img) {
		float[] weight = new float[24], hsv = new float[3];
		for (int y = 0; y < img.getHeight(); y += 9) for (int x = 0; x < img.getWidth(); x += 9) {
			int p = img.getPixel(x, y);
			java.awt.Color.RGBtoHSB(p >> 16 & 255, p >> 8 & 255, p & 255, hsv);
			weight[(int) (hsv[0] * 23.99f)] += hsv[1] * hsv[1] * hsv[2];
		}
		int best = 0;
		float sum = 0;
		for (int i = 0; i < 24; i++) {
			sum += weight[i];
			if (weight[i] > weight[best]) best = i;
		}
		return sum < 4 ? 0xFFF1F0F6 : java.awt.Color.HSBtoRGB((best + 0.5f) / 24, 0.55f, 1);
	}

	// ---- lyrics ----

	/** A song that only exists in tests. */
	public static void pretend(double position, boolean playing) {
		now = new Media.Now("Test song", "Nobody", "", 60, position, System.nanoTime(), playing);
	}

	/** Lines that only exist in tests. */
	public static void pretend(Lyrics l) {
		lyrics = l;
	}

	/** For tests and own files. */
	public static void use(Lyrics l) {
		lyrics = l;
		lyricsState = "";
	}

	/** Searches again, after the permission was given. */
	public static void reload() {
		Media.Now n = now;
		if (n != null) thread("Atomic lyrics", () -> load(n)).start();
	}

	private static void load(Media.Now song) {
		if (song.title().isEmpty()) return;
		try {
			Path file = Config.dir().resolve("lyrics").resolve(Config.safe(song.artist() + " - " + song.title()) + ".lrc");
			String text = Files.exists(file) ? Files.readString(file) : null;
			if (text == null) {
				if (!Permission.LYRICS.granted()) {
					lyricsState = "Allow the lyrics search to see lyrics here.";
					return;
				}
				lyricsState = "Looking for lyrics";
				String q = "?track_name=" + enc(song.title()) + "&artist_name=" + enc(song.artist());
				String one = get("https://lrclib.net/api/get" + q + "&album_name=" + enc(song.album()) + "&duration=" + Math.round(song.length()));
				if (one != null) text = Lyrics.pick(one, song.length());
				if (text == null) {
					String all = get("https://lrclib.net/api/search" + q);
					if (all != null) text = Lyrics.pick(all, song.length());
				}
				if (text != null) {
					Files.createDirectories(file.getParent());
					Files.writeString(file, text);
				}
			}
			Media.Now n = now;
			if (n == null || !n.title().equals(song.title())) return; // skipped meanwhile
			lyrics = text == null ? Lyrics.NONE : Lyrics.parse(text);
			lyricsState = lyrics.lines().isEmpty() ? "No timed lyrics for this song." : "";
		} catch (IOException | RuntimeException e) {
			lyricsState = "The lyrics service did not answer.";
			FgfClient.LOG.warn("Lyrics: {}", e.toString());
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private static String enc(String s) {
		return URLEncoder.encode(s, StandardCharsets.UTF_8);
	}

	private static String get(String url) throws IOException, InterruptedException {
		var r = HTTP.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(12)).header("User-Agent", "atomic-client/0.1.0").build(), HttpResponse.BodyHandlers.ofString());
		if (r.statusCode() == 404) return null;
		if (r.statusCode() != 200) throw new IOException("HTTP " + r.statusCode());
		return r.body();
	}
}
