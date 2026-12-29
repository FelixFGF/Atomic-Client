package dev.fgf.social;

import dev.fgf.setup.Modrinth;

/** Looks once per start for a newer version on Modrinth (with updates allowed) and remembers the answer for the title screen. */
public final class UpdateCheck {
	private static volatile String newer;
	private static boolean started;

	private UpdateCheck() {
	}

	/** The newer version number, or null. Starts the check on the first call. */
	public static String newer() {
		if (!started) {
			started = true;
			Thread t = new Thread(() -> newer = Modrinth.update(), "atomic-update");
			t.setDaemon(true);
			t.start();
		}
		return newer;
	}
}
