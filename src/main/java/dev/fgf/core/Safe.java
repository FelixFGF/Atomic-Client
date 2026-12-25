package dev.fgf.core;

import dev.fgf.FgfClient;
import dev.fgf.ui.Toasts;

import java.util.HashMap;
import java.util.Map;

/** A mistake in one effect must not end the game. The effect is switched off after a few failures and the reason is in the log. */
public final class Safe {
	/** The tests want to see every mistake. */
	private static final boolean STRICT = System.getProperty("fabric.client.gametest") != null;
	private static final Map<String, Integer> COUNT = new HashMap<>();

	private Safe() {
	}

	/** what = a module or a plain name. */
	public static void failed(Object what, Throwable e) {
		if (STRICT) throw e instanceof RuntimeException r ? r : new RuntimeException(e);
		Module m = what instanceof Module x ? x : null;
		String name = m != null ? m.id : String.valueOf(what);
		int n = COUNT.merge(name, 1, Integer::sum);
		if (n <= 3) FgfClient.LOG.error("{} failed ({})", name, n, e);
		if (n != 3) return;
		if (m != null) m.setEnabled(false);
		Toasts.bad(T.t("Switched off after an error, details are in the log") + ": " + (m != null ? T.t(m.name) : name));
	}

	/** Runs a drawing step that belongs to no single module. After three failures it is left out until the next start. */
	public static void run(String name, Runnable r) {
		if (!COUNT.isEmpty() && COUNT.getOrDefault(name, 0) >= 3) return;
		try {
			r.run();
		} catch (RuntimeException | LinkageError e) {
			failed(name, e);
		}
	}
}
