package dev.fgf.social;

import dev.fgf.FgfClient;
import dev.fgf.setup.Modrinth;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.VersionParsingException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.function.Supplier;

/** Looks once per start for a newer version on Modrinth (with updates allowed) and remembers the answer for the title screen. */
public final class UpdateCheck {
	private static volatile Modrinth.Release newer;
	private static boolean started, asked;

	private UpdateCheck() {
	}

	/** The newer release, or null. Starts the check on the first call. */
	public static synchronized Modrinth.Release newer() {
		if (!started) {
			started = true;
			Thread t = new Thread(() -> newer = dev.fgf.core.Permission.UPDATES.granted() ? pick(tester(), UpdateCheck::beta, Modrinth::latest) : null, "atomic-update");
			t.setDaemon(true);
			t.start();
		}
		return newer;
	}

	/** The player just became a beta tester: look again, now with the beta build. */
	static synchronized void again() {
		started = asked = false;
	}

	/** Beta testers get the newest beta build. Everybody else, and every failure, gets what Modrinth says. */
	static Modrinth.Release pick(boolean tester, Supplier<Modrinth.Release> beta, Supplier<Modrinth.Release> modrinth) {
		Modrinth.Release b = tester ? beta.get() : null;
		return b != null ? b : modrinth.get();
	}

	/** Waits for the answer of the relay, at most 30 seconds. Runs on the thread of the check, the game goes on. */
	private static boolean tester() {
		for (int i = 0; i < 120 && dev.fgf.core.Permission.RELAY.granted(); i++) {
			if (Progress.self().level() > 0) return Progress.self().beta(); // level 0: no answer yet
			try {
				Thread.sleep(250);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				return false;
			}
		}
		return false;
	}

	private static Modrinth.Release beta() {
		try (var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build()) {
			var r = http.send(HttpRequest.newBuilder(URI.create("https://atomic-relay.felixfgf-live.workers.dev/api/beta-build")).timeout(Duration.ofSeconds(8)).build(), HttpResponse.BodyHandlers.ofString());
			return read(r.statusCode(), r.body(), Modrinth.own());
		} catch (IOException e) {
			return null;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return null;
		}
	}

	/** The beta build of an answer, or null when there is none, it is not newer, or its address is not an official one. A release without a file is opened in the browser. */
	static Modrinth.Release read(int status, String body, String own) {
		if (status != 200) return null;
		try {
			var o = JsonParser.parseString(body).getAsJsonObject();
			String version = o.get("version").getAsString(), link = o.get("link").getAsString();
			return Links.build(link) && Modrinth.isNewer(version, own) ? new Modrinth.Release(version, link, null, null, 0) : null;
		} catch (RuntimeException | VersionParsingException e) {
			return null;
		}
	}

	/** True once per start, when there is something newer and the player did not just ask for two quiet days. */
	public static boolean ask() {
		if (asked || newer() == null) return false;
		asked = true;
		try {
			return !Files.exists(file()) || System.currentTimeMillis() - Long.parseLong(Files.readString(file()).trim()) > 2 * 86_400_000L;
		} catch (IOException | NumberFormatException e) {
			return true;
		}
	}

	public static void later() {
		try {
			Files.createDirectories(file().getParent());
			Files.writeString(file(), Long.toString(System.currentTimeMillis()));
		} catch (IOException e) {
			FgfClient.LOG.warn("Reminder not saved: {}", e.toString());
		}
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("atomic-client").resolve("update-later.txt");
	}
}
