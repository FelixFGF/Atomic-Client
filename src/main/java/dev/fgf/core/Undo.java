package dev.fgf.core;

import com.google.gson.JsonObject;

import java.util.ArrayDeque;
import java.util.Deque;

/** Ctrl+Z and Ctrl+Y for everything that is stored per module: switches, settings, places on the HUD. */
public final class Undo {
	private static final int MOST = 100;
	private static final Deque<JsonObject> PAST = new ArrayDeque<>(), FUTURE = new ArrayDeque<>();
	private static JsonObject now;
	private static String profile;

	private Undo() {
	}

	/** Remembers the settings if they are not the ones seen last. Called after every click and key in our screens. */
	public static void note() {
		JsonObject s = Config.snapshot();
		if (!Config.profile().equals(profile)) { // another profile has its own past
			profile = Config.profile();
			PAST.clear();
			FUTURE.clear();
		} else if (!s.equals(now)) {
			PAST.push(now);
			if (PAST.size() > MOST) PAST.removeLast();
			FUTURE.clear();
		}
		now = s;
	}

	public static boolean back() {
		return step(PAST, FUTURE);
	}

	public static boolean forward() {
		return step(FUTURE, PAST);
	}

	private static boolean step(Deque<JsonObject> from, Deque<JsonObject> to) {
		note();
		if (from.isEmpty()) return false;
		to.push(now);
		Config.apply(from.pop());
		now = Config.snapshot();
		return true;
	}
}
