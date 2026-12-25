package dev.fgf.agent;

import com.google.gson.JsonObject;
import com.sun.jna.Platform;
import com.sun.jna.platform.win32.Crypt32Util;
import dev.fgf.core.Config;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

/** The API key, encrypted by Windows for this user account. It is never logged, never part of a profile and never shown again. */
final class Secret {
	private Secret() {
	}

	private static Path file() {
		return Config.dir().resolve("secret.json");
	}

	static boolean possible() {
		return Platform.isWindows();
	}

	static boolean exists() {
		return Files.exists(file());
	}

	static void save(String key) {
		if (!possible()) throw new IllegalStateException("no key store");
		JsonObject o = new JsonObject();
		o.addProperty("ai", Base64.getEncoder().encodeToString(Crypt32Util.cryptProtectData(key.getBytes(StandardCharsets.UTF_8))));
		Config.write(file(), o);
	}

	static String load() {
		if (!possible() || !exists()) return "";
		try {
			return new String(Crypt32Util.cryptUnprotectData(Base64.getDecoder().decode(Config.string(Config.read(file()), "ai", ""))), StandardCharsets.UTF_8);
		} catch (RuntimeException e) {
			return "";
		}
	}

	static void forget() {
		try {
			Files.deleteIfExists(file());
		} catch (java.io.IOException e) {
			throw new IllegalStateException(e);
		}
	}
}
