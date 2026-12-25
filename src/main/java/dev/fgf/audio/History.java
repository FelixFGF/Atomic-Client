package dev.fgf.audio;

import com.google.gson.JsonArray;
import com.google.gson.JsonPrimitive;
import dev.fgf.core.Config;
import net.minecraft.client.Minecraft;

/** Saved lyric lines and the songs played last. Kept in the local settings file only. */
public final class History {
	private History() {
	}

	public static JsonArray lines() {
		return Config.list("lyric_lines");
	}

	public static JsonArray songs() {
		return Config.list("songs");
	}

	public static void played(String title, String artist) {
		Minecraft.getInstance().execute(() -> put(songs(), title + "\n" + artist, 40));
	}

	public static boolean saved(String line) {
		return lines().contains(new JsonPrimitive(line + "\n" + Music.title()));
	}

	public static void toggle(String line) {
		String s = line + "\n" + Music.title();
		if (!lines().remove(new JsonPrimitive(s))) put(lines(), s, 200);
	}

	/** Newest first, no doubles. */
	private static void put(JsonArray a, String s, int max) {
		a.remove(new JsonPrimitive(s));
		JsonArray old = a.deepCopy();
		while (!a.isEmpty()) a.remove(a.size() - 1);
		a.add(s);
		for (int i = 0; i < Math.min(old.size(), max - 1); i++) a.add(old.get(i));
	}
}
