package dev.fgf.social;

import dev.fgf.FgfClient;
import dev.fgf.setup.Modrinth;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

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
			Thread t = new Thread(() -> newer = Modrinth.latest(), "atomic-update");
			t.setDaemon(true);
			t.start();
		}
		return newer;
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
