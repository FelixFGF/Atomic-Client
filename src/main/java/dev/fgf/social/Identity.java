package dev.fgf.social;

import com.google.gson.JsonObject;
import com.sun.jna.Platform;
import com.sun.jna.platform.win32.Crypt32Util;
import dev.fgf.core.Config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/** The key that proves to friends that a line really ends at this game. The private half stays on this PC, on Windows encrypted for this user. */
final class Identity {
	private static KeyPair own;

	private Identity() {
	}

	static synchronized KeyPair own() {
		if (own != null) return own;
		Path file = Config.dir().resolve("identity.json");
		// one key per person on this PC, not one per game folder: friends would be warned about a "new key" after every change of launcher
		String roaming = System.getenv("APPDATA");
		if (roaming != null && !net.fabricmc.loader.api.FabricLoader.getInstance().isDevelopmentEnvironment()) {
			Path shared = Path.of(roaming, "AtomicClient", "identity.json");
			try {
				if (!Files.exists(shared) && Files.exists(file)) {
					Files.createDirectories(shared.getParent());
					Files.copy(file, shared);
				}
				file = shared;
			} catch (java.io.IOException e) {
				dev.fgf.FgfClient.LOG.warn("The key for friends stays in the game folder: {}", e.toString());
			}
		}
		try {
			JsonObject o = Files.exists(file) ? Config.read(file) : new JsonObject();
			if (o.has("private")) try {
				byte[] secret = Base64.getDecoder().decode(o.get("private").getAsString());
				if (Platform.isWindows()) secret = Crypt32Util.cryptUnprotectData(secret);
				return own = new KeyPair(key(o.get("public").getAsString()), KeyFactory.getInstance("Ed25519").generatePrivate(new PKCS8EncodedKeySpec(secret)));
			} catch (RuntimeException | GeneralSecurityException e) {
				dev.fgf.FgfClient.LOG.warn("The key for friends cannot be read, a new one is made");
			}
			KeyPair k = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
			byte[] secret = k.getPrivate().getEncoded();
			if (Platform.isWindows()) secret = Crypt32Util.cryptProtectData(secret);
			o = new JsonObject();
			o.addProperty("public", text(k.getPublic()));
			o.addProperty("private", Base64.getEncoder().encodeToString(secret));
			Config.write(file, o);
			if (!Platform.isWindows()) file.toFile().setReadable(false, false);
			if (!Platform.isWindows()) file.toFile().setReadable(true, true);
			return own = k;
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	static String text(PublicKey k) {
		return Base64.getEncoder().encodeToString(k.getEncoded());
	}

	static PublicKey key(String text) throws GeneralSecurityException {
		return KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(text)));
	}

	/** Same six groups on both sides. If they differ, somebody sits in between. */
	static String code(String a, String b) {
		try {
			MessageDigest d = MessageDigest.getInstance("SHA-256");
			byte[] h = d.digest(((a.compareTo(b) < 0 ? a + b : b + a) + "fgf-code").getBytes(java.nio.charset.StandardCharsets.UTF_8));
			StringBuilder s = new StringBuilder();
			for (int i = 0; i < 6; i++) s.append(i > 0 ? " " : "").append(String.format("%05d", ((h[i * 4] & 255L) << 24 | (h[i * 4 + 1] & 255) << 16 | (h[i * 4 + 2] & 255) << 8 | h[i * 4 + 3] & 255) % 100000));
			return s.toString();
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}
}
