package dev.fgf.social;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.fgf.FgfClient;
import dev.fgf.core.Permission;
import net.minecraft.client.Minecraft;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Level, season tier and what they unlock. The relay decides, the client only shows what it says. The numbers of the own account are kept on
 * disk, so unlocked things stay unlocked offline. Rewards of the pass come from the catalog of the relay site, so they change without a new version.
 */
public final class Progress {
	public record Reward(int tier, boolean premium, String type, String name) {
	}

	public record Info(String name, int level, int xp, int tier, int seasonXp, boolean premium) {
		static final Info NONE = new Info("", 0, 0, 0, 0, false);
	}

	private static final String BASE = "https://atomic-relay.felixfgf-live.workers.dev/api/";
	private static volatile List<Reward> rewards = List.of();
	private static volatile Info self = Info.NONE;
	private static final Map<String, Info> OTHERS = new ConcurrentHashMap<>();
	private static final Map<String, Long> ASKED = new ConcurrentHashMap<>();
	private static final Set<String> WANTED = ConcurrentHashMap.newKeySet();
	private static volatile long selfAt, othersAt;
	private static volatile boolean busy;

	private Progress() {
	}

	/** Pure rule: a reward is reached at its tier, a premium one only with the premium flag. */
	public static boolean reached(Reward r, int tier, boolean premium) {
		return tier >= r.tier() && (!r.premium() || premium);
	}

	/** Asks the relay for the own numbers again in a few seconds, after something that gives XP. */
	public static void refreshSoon() {
		selfAt = Math.min(selfAt, System.currentTimeMillis() - 300_000 + 3000);
	}

	public static void setRewards(List<Reward> list) {
		rewards = List.copyOf(list);
	}

	public static List<Reward> rewards() {
		return rewards;
	}

	public static Reward rewardFor(String name) {
		for (Reward r : rewards) if (r.name().equals(name)) return r;
		return null;
	}

	/** True unless the thing belongs to the pass and its tier is not reached. */
	public static boolean unlocked(String name) {
		Reward r = rewardFor(name);
		return r == null || reached(r, self.tier(), self.premium());
	}

	public static Info self() {
		return self;
	}

	/** Level of another player, 0 while unknown. Asks the relay in the background, with the relay allowed only. */
	public static int levelOf(String name) {
		if (name == null) return 0;
		String low = name.toLowerCase(Locale.ROOT);
		Info i = OTHERS.get(low);
		long now = System.currentTimeMillis();
		if ((i == null || now - ASKED.getOrDefault(low, 0L) > 300_000) && Permission.RELAY.granted() && WANTED.size() < 40) WANTED.add(low);
		return i == null ? 0 : i.level();
	}

	/** Every tick: starts the background work now and then. */
	public static void tick() {
		if (busy || !Permission.RELAY.granted()) return;
		long now = System.currentTimeMillis();
		boolean mine = now - selfAt > 300_000, others = !WANTED.isEmpty() && now - othersAt > 10_000;
		if (!mine && !others) return;
		busy = true;
		if (mine) selfAt = now;
		if (others) othersAt = now;
		var names = new ArrayList<>(WANTED);
		WANTED.clear();
		Thread t = new Thread(() -> {
			try {
				if (mine) {
					String user = Minecraft.getInstance().getUser().getName();
					for (Info i : fetch("player/" + URLEncoder.encode(user, StandardCharsets.UTF_8))) {
						Info before = self;
						self = i;
						if (before.level() > 0) announce(before, i);
					}
				}
				if (!names.isEmpty()) for (Info i : fetch("players?names=" + URLEncoder.encode(String.join(",", names), StandardCharsets.UTF_8))) {
					OTHERS.put(i.name().toLowerCase(Locale.ROOT), i);
					ASKED.put(i.name().toLowerCase(Locale.ROOT), System.currentTimeMillis());
				}
			} catch (Exception e) {
				FgfClient.LOG.debug("Progress not loaded: {}", e.toString());
			} finally {
				busy = false;
			}
		}, "atomic-progress");
		t.setDaemon(true);
		t.start();
	}

	/** A short message when the level or the tier went up. The first load after the start says nothing. */
	private static void announce(Info before, Info now) {
		Minecraft.getInstance().execute(() -> {
			if (now.level() > before.level()) dev.fgf.ui.Toasts.good(dev.fgf.core.T.t("Level up") + "! " + dev.fgf.core.T.t("Level") + " " + now.level());
			if (now.tier() > before.tier()) {
				boolean reward = rewards.stream().anyMatch(r -> r.tier() > before.tier() && r.tier() <= now.tier() && (!r.premium() || now.premium()));
				dev.fgf.ui.Toasts.good(dev.fgf.core.T.t("Battle Pass tier") + " " + now.tier() + (reward ? " - " + dev.fgf.core.T.t("new reward unlocked") : ""));
			}
		});
	}

	private static List<Info> fetch(String path) throws Exception {
		var r = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build().send(HttpRequest.newBuilder(URI.create(BASE + path)).timeout(Duration.ofSeconds(8)).build(), HttpResponse.BodyHandlers.ofString());
		var out = new ArrayList<Info>();
		if (r.statusCode() != 200) return out;
		JsonArray a = JsonParser.parseString(r.body()).getAsJsonArray();
		for (JsonElement e : a) {
			var o = e.getAsJsonObject();
			String name = o.get("name").getAsString();
			if (name.matches("\\w{2,16}")) out.add(new Info(name, o.get("level").getAsInt(), o.get("xp").getAsInt(), o.get("tier").getAsInt(), o.get("seasonXp").getAsInt(), o.get("premium").getAsBoolean()));
		}
		return out;
	}
}
