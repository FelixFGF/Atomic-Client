package dev.fgf.social;

import dev.fgf.core.Permission;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** TikTok profiles of the creators of the Atomic Client programme. The relay publishes name and handle the creator gave when applying. */
public final class Creators {
	private static final Map<String, String> HANDLES = new ConcurrentHashMap<>();
	private static volatile long loaded;
	private static volatile boolean loading;

	private Creators() {
	}

	/** The TikTok name (without @) of a creator, or null. Loads the list in the background, at most every ten minutes, and only with the relay allowed. */
	public static String handle(String name) {
		if (name == null) return null;
		long now = System.currentTimeMillis();
		if (!loading && now - loaded > 600_000 && Permission.RELAY.granted()) {
			loading = true;
			loaded = now;
			Thread t = new Thread(Creators::load, "atomic-creators");
			t.setDaemon(true);
			t.start();
		}
		return HANDLES.get(name.toLowerCase(Locale.ROOT));
	}

	/** Only a plain TikTok profile address is ever built from it. */
	public static URI profile(String handle) {
		return URI.create("https://www.tiktok.com/@" + handle);
	}

	private static void load() {
		try {
			var r = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build().send(HttpRequest.newBuilder(URI.create("https://atomic-relay.felixfgf-live.workers.dev/api/creators")).timeout(Duration.ofSeconds(8)).build(), HttpResponse.BodyHandlers.ofString());
			if (r.statusCode() != 200) return;
			JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
			var fresh = new java.util.HashMap<String, String>();
			for (var e : o.entrySet()) if (e.getValue().isJsonPrimitive() && e.getValue().getAsString().matches("[\\w.]{2,24}")) fresh.put(e.getKey().toLowerCase(Locale.ROOT), e.getValue().getAsString());
			HANDLES.keySet().retainAll(fresh.keySet());
			HANDLES.putAll(fresh);
		} catch (Exception e) {
			dev.fgf.FgfClient.LOG.debug("Creator list not loaded: {}", e.toString());
		} finally {
			loading = false;
		}
	}
}
