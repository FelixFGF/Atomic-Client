package dev.fgf.media;

import dev.fgf.FgfClient;
import dev.fgf.ui.Toasts;
import net.fabricmc.loader.api.FabricLoader;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.zip.ZipInputStream;

/** One click installs the free program ffmpeg next to the client config. Only when the player presses the button. */
public final class FfmpegInstall {
	private static final String BASE = "https://github.com/BtbN/FFmpeg-Builds/releases/download/latest/", FILE = "ffmpeg-master-latest-win64-gpl.zip";
	public static volatile boolean running;
	public static volatile float progress;
	public static volatile String error = "";

	private FfmpegInstall() {
	}

	public static boolean supported() {
		return System.getProperty("os.name").startsWith("Windows") && System.getProperty("os.arch").contains("64");
	}

	public static Path installed() {
		return FabricLoader.getInstance().getConfigDir().resolve("atomic-client").resolve("tools").resolve("ffmpeg.exe");
	}

	public static void start(Runnable done) {
		if (running || !supported()) return;
		running = true;
		progress = 0;
		error = "";
		Thread t = new Thread(() -> {
			try {
				download();
				Toasts.good("ffmpeg installed");
			} catch (Exception e) {
				error = e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage());
				FgfClient.LOG.warn("ffmpeg install failed: {}", e.toString());
			} finally {
				running = false;
				done.run();
			}
		}, "atomic-ffmpeg");
		t.setDaemon(true);
		t.start();
	}

	private static void download() throws Exception {
		Path dir = installed().getParent(), zip = dir.resolve("ffmpeg.zip.part");
		Files.createDirectories(dir);
		var http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.ALWAYS).build();
		String sums = http.send(HttpRequest.newBuilder(URI.create(BASE + "checksums.sha256")).build(), HttpResponse.BodyHandlers.ofString()).body(), want = null;
		for (String line : sums.split("\\R")) if (line.trim().endsWith(FILE)) want = line.trim().split("\\s+")[0].toLowerCase(java.util.Locale.ROOT);
		if (want == null) throw new IllegalStateException("no checksum published");
		var r = http.send(HttpRequest.newBuilder(URI.create(BASE + FILE)).build(), HttpResponse.BodyHandlers.ofInputStream());
		if (r.statusCode() != 200) throw new IllegalStateException("HTTP " + r.statusCode());
		long total = r.headers().firstValueAsLong("content-length").orElse(0), got = 0;
		var sha = MessageDigest.getInstance("SHA-256");
		try (InputStream in = r.body(); var out = Files.newOutputStream(zip)) {
			byte[] buf = new byte[1 << 16];
			for (int n; (n = in.read(buf)) > 0; ) {
				out.write(buf, 0, n);
				sha.update(buf, 0, n);
				got += n;
				if (total > 0) progress = got / (float) total * 0.9f;
			}
		}
		if (!HexFormat.of().formatHex(sha.digest()).equals(want)) {
			Files.deleteIfExists(zip);
			throw new IllegalStateException("checksum does not match");
		}
		try (var z = new ZipInputStream(Files.newInputStream(zip))) {
			for (var e = z.getNextEntry(); e != null; e = z.getNextEntry()) {
				if (e.isDirectory() || !e.getName().endsWith("/bin/ffmpeg.exe")) continue;
				Path tmp = dir.resolve("ffmpeg.exe.part");
				Files.copy(z, tmp, StandardCopyOption.REPLACE_EXISTING);
				Files.move(tmp, installed(), StandardCopyOption.REPLACE_EXISTING);
				progress = 1;
				Files.deleteIfExists(zip);
				return;
			}
		}
		Files.deleteIfExists(zip);
		throw new IllegalStateException("ffmpeg.exe not in the download");
	}
}
