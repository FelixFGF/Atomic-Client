package dev.fgf.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Interface text. English lives in the code, German in de.json keyed by the English text. */
public final class T {
	private static final Map<String, String> DE = new HashMap<>();
	private static boolean german;
	/** Texts without a translation, only collected in tests. */
	public static final java.util.Set<String> MISSING = Boolean.getBoolean("fgf.missing") ? java.util.concurrent.ConcurrentHashMap.newKeySet() : null;

	private T() {
	}

	static {
		try (InputStream in = T.class.getResourceAsStream("/assets/atomic-client/de.json")) {
			if (in != null) {
				JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
				o.entrySet().forEach(e -> DE.put(e.getKey(), e.getValue().getAsString()));
			}
		} catch (Exception e) {
			dev.fgf.FgfClient.LOG.warn("German texts not loaded", e);
		}
	}

	/** English unless the player chose German. */
	public static void load() {
		german = Config.string(Config.global, "language", "en").equals("de");
	}

	public static boolean chosen() {
		return Config.global.has("language");
	}

	public static boolean german() {
		return german;
	}

	public static void choose(boolean de) {
		german = de;
		Config.global.addProperty("language", de ? "de" : "en");
		Config.save();
	}

	public static String t(String english) {
		if (!german) return english;
		if (MISSING != null && !DE.containsKey(english)) MISSING.add(english);
		return DE.getOrDefault(english, english);
	}

	/** German text, whatever language is chosen. */
	public static String german(String english) {
		return DE.getOrDefault(english, english);
	}

	/** Text of the game itself, in the language of the game. */
	public static String vanilla(String key) {
		return net.minecraft.client.resources.language.I18n.get(key);
	}

	public static String t(String english, Object... args) {
		return String.format(t(english), args);
	}
}
