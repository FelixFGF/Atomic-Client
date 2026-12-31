package dev.fgf.social;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.fgf.core.Config;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Closed beta: while the version says "Beta", only testers get in. The relay says it (Discord linked and the Beta Tester role the bot sets).
 * The maker always gets in. Without an answer, whoever got in within the last 7 days still does. Once in, nothing locks during the game.
 */
public final class Beta {
	public enum Entry { IN, LINK, ROLE, CHECKING, OFFLINE }

	public enum Answer { PENDING, NONE, GOT }

	public static final long GRACE = 7L * 86_400_000L;

	private Beta() {
	}

	/** Pure: what the entrance does. lastIn = when this player was let in last, 0 for never. */
	public static Entry decide(boolean betaVersion, boolean owner, Answer answer, boolean linked, boolean beta, long lastIn, long now) {
		if (!betaVersion || owner) return Entry.IN;
		return switch (answer) {
			case PENDING -> Entry.CHECKING;
			case NONE -> lastIn > 0 && now - lastIn < GRACE ? Entry.IN : Entry.OFFLINE;
			case GOT -> !linked ? Entry.LINK : beta ? Entry.IN : Entry.ROLE;
		};
	}

	static boolean betaVersion() {
		return FabricLoader.getInstance().getModContainer("atomic-client").map(c -> c.getMetadata().getVersion().getFriendlyString().contains("Beta")).orElse(false);
	}

	public static volatile boolean entered;
	public static volatile Answer answer = Answer.PENDING;
	public static volatile String tag = "";
	private static volatile boolean linked, beta, maker, busy;

	/** True until the player is let in. Never in development, never in a version without "Beta". */
	public static boolean locked() {
		return !entered && (!FabricLoader.getInstance().isDevelopmentEnvironment() || Boolean.getBoolean("atomic.gate")) && betaVersion();
	}

	private static String uuid() {
		return Minecraft.getInstance().getUser().getProfileId().toString();
	}

	private static long lastIn() {
		var o = Config.global.has("beta_in") ? Config.global.getAsJsonObject("beta_in") : null;
		return o != null && o.has(uuid()) ? o.get(uuid()).getAsLong() : 0;
	}

	/** What the entrance says now. A real "yes" is remembered for the 7 days without a relay. */
	public static Entry now() {
		boolean owner = maker || Badge.owner(Minecraft.getInstance().getUser().getProfileId());
		Entry e = decide(betaVersion(), owner, answer, linked, beta, lastIn(), System.currentTimeMillis());
		if (e == Entry.IN && !entered) {
			entered = true;
			if (answer == Answer.GOT) {
				if (!Config.global.has("beta_in")) Config.global.add("beta_in", new JsonObject());
				Config.global.getAsJsonObject("beta_in").addProperty(uuid(), System.currentTimeMillis());
				Config.save();
			}
		}
		return e;
	}

	/** Asks the relay about the own account in the background. */
	public static void check() {
		if (busy) return;
		busy = true;
		String name = Minecraft.getInstance().getUser().getName();
		Thread t = new Thread(() -> {
			try {
				var req = HttpRequest.newBuilder(URI.create("https://atomic-relay.felixfgf-live.workers.dev/api/player/" + java.net.URLEncoder.encode(name, java.nio.charset.StandardCharsets.UTF_8))).timeout(Duration.ofSeconds(8)).build();
				var res = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build().send(req, HttpResponse.BodyHandlers.ofString());
				if (res.statusCode() != 200) {
					answer = Answer.NONE;
					return;
				}
				JsonElement el = JsonParser.parseString(res.body());
				JsonObject o = el.isJsonArray() ? el.getAsJsonArray().get(0).getAsJsonObject() : el.getAsJsonObject();
				tag = o.has("discord") ? o.get("discord").getAsString() : "";
				linked = !tag.isEmpty();
				maker = o.has("owner") && o.get("owner").getAsBoolean();
				beta = o.has("beta") && o.get("beta").getAsBoolean();
				answer = Answer.GOT;
			} catch (Exception e) {
				answer = Answer.NONE;
			} finally {
				busy = false;
			}
		}, "atomic-beta");
		t.setDaemon(true);
		t.start();
	}
}
