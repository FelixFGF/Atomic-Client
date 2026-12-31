package dev.fgf.social;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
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

	/** discord: the linked Discord name, or null. beta: a beta tester. premium comes from the relay and is also true for a linked Discord account. stars: how often the player went on after the last tier. */
	public record Info(String name, int level, int xp, int tier, int seasonXp, boolean premium, String discord, boolean beta, int stars, String betaKind) {
		static final Info NONE = new Info("", 0, 0, 0, 0, false, null, false, 0);

		/** betaKind: "closed" (accepted before the public beta), "public" or "" for no tester. An older relay says nothing: a tester is closed then. */
		public Info(String name, int level, int xp, int tier, int seasonXp, boolean premium, String discord, boolean beta, int stars) {
			this(name, level, xp, tier, seasonXp, premium, discord, beta, stars, beta ? "closed" : "");
		}
	}

	private static final String BASE = "https://atomic-relay.felixfgf-live.workers.dev/api/";
	private static volatile List<Reward> rewards = List.of();
	private static volatile Info self = Info.NONE;
	private static final Map<String, Info> OTHERS = new ConcurrentHashMap<>();
	private static final Map<String, Long> ASKED = new ConcurrentHashMap<>();
	private static final Set<String> WANTED = ConcurrentHashMap.newKeySet();
	private static volatile long selfAt, soonAt, othersAt;
	private static volatile boolean busy;

	private Progress() {
	}

	/** Pure rule: a reward is reached at its tier, a premium one only with the premium flag. */
	public static boolean reached(Reward r, int tier, boolean premium) {
		return tier >= r.tier() && (!r.premium() || premium);
	}

	/** Asks the relay for the own numbers again in a few seconds, after something that gives XP. */
	public static void refreshSoon() {
		soonAt = System.currentTimeMillis() + 3000;
	}

	/** The player card or the wardrobe was opened: look now, so a new beta tester sees the badge and the cape without a restart. */
	public static void look(String card) {
		if (System.currentTimeMillis() - selfAt > 5000) soonAt = 1;
		if (card != null) ASKED.remove(card.toLowerCase(Locale.ROOT));
	}

	/** Pure rule: is it time to ask for the own numbers? Every minute in a menu, else every five. soonAt: asked for before that, 0 = no. */
	static boolean due(long now, long selfAt, long soonAt, boolean menu) {
		return now - selfAt > (menu ? 60_000 : 300_000) || soonAt > 0 && now >= soonAt;
	}

	/** The own account was just linked: show it at once, the relay confirms on the next look. */
	public static void linked(String tag) {
		Info i = self;
		self = new Info(i.name(), i.level(), i.xp(), i.tier(), i.seasonXp(), true, tag == null || tag.isBlank() ? "discord" : tag, i.beta(), i.stars(), i.betaKind()); // the premium track comes with the link
		soonAt = 1;
	}

	public static void setRewards(List<Reward> list) {
		rewards = List.copyOf(list);
	}

	public static List<Reward> rewards() {
		return rewards;
	}

	/** What gives XP and how much of it a day. The same numbers as RULES in progress.js, a test compares them. */
	public enum Source {
		PLAY("play", 150, "Play time", "10 XP every 5 minutes"),
		TASK("task", 100, "Quests", "33 XP for each daily quest"),
		KILL("kill", 100, "Defeating mobs", "up to 10 XP for each"),
		DISCORD("discord", 50, "Messages in Discord", "up to 25 XP, once a minute");

		public final String key, what, how;
		public final int daily;

		Source(String key, int daily, String what, String how) {
			this.key = key;
			this.daily = daily;
			this.what = what;
			this.how = how;
		}
	}

	/** XP of today by source, from the last answer of the relay. */
	private static volatile Map<Source, Integer> today = Map.of();

	public static int today(Source s) {
		return today.getOrDefault(s, 0);
	}

	static Map<Source, Integer> today(JsonObject o) {
		var out = new java.util.EnumMap<Source, Integer>(Source.class);
		if (o.get("today") instanceof JsonObject t) for (Source s : Source.values()) if (t.has(s.key)) out.put(s, Math.clamp(t.get(s.key).getAsInt(), 0, s.daily));
		return out;
	}

	/** The note "+N XP: what" for everything that came since the last look. */
	public static void announce(Map<Source, Integer> was, Map<Source, Integer> now) {
		gained(was, now).forEach((s, n) -> Minecraft.getInstance().execute(() -> dev.fgf.ui.Toasts.good("+" + n + " XP: " + dev.fgf.core.T.t(s.what))));
	}

	/** Pure: what came since the last look, by source. A new day counts from nothing. */
	static Map<Source, Integer> gained(Map<Source, Integer> before, Map<Source, Integer> now) {
		var out = new java.util.EnumMap<Source, Integer>(Source.class);
		for (var e : now.entrySet()) {
			int was = before.getOrDefault(e.getKey(), 0), got = e.getValue() < was ? e.getValue() : e.getValue() - was;
			if (got > 0) out.put(e.getKey(), got);
		}
		return out;
	}

	/** The Journey never starts again: 100 tiers, then a star for every 25,000 XP. The same numbers as on the relay. */
	public static final int TIERS = 100, TIER_XP = 500, STAR_XP = 25_000;

	/**
	 * Takes the list of rewards over. Things that were free until now and that this player wears or has on the emote wheel stay theirs, once per account.
	 * before: the rewards that were locked already, the same list on a new install.
	 */
	public static void start(List<Reward> list, List<Reward> before) {
		setRewards(list);
		if (!claimed().add(MARK)) return;
		store(MARK);
		for (Reward r : list) if (before.stream().noneMatch(b -> key(b).equals(key(r))) && dev.fgf.look.Wear.uses(r.type(), r.name()) && claimed().add(key(r))) store(key(r));
	}

	/** A line of the own file, not a reward: this account was asked what it keeps. */
	private static final String MARK = "#journey";

	/** Did this player get it? Things to wear by name ("Crown"), emotes as "emote.Scuba", cars as "car.gt3". Also for things that only come by being there, like the New Year scene. */
	public static boolean owns(String name) {
		return claimed().contains(name);
	}

	public static void earn(String name) {
		if (!claimed().add(name)) return;
		store(name);
		TELL.add(name);
	}

	public static Reward rewardFor(String name) {
		for (Reward r : rewards) if (!r.type().equals("emote") && !r.type().equals("car") && r.name().equals(name)) return r;
		return null;
	}

	/** True unless the thing belongs to the pass and was not claimed yet. */
	public static boolean unlocked(String name) {
		return rewardFor(name) == null || claimed().contains(name);
	}

	/** Emotes and things to wear can share a name, so an emote is looked up and kept under its own key. */
	public static Reward emoteFor(String name) {
		for (Reward r : rewards) if (r.type().equals("emote") && r.name().equals(name)) return r;
		return null;
	}

	private static String key(Reward r) {
		return r.type().equals("emote") || r.type().equals("car") ? r.type() + "." + r.name() : r.name();
	}

	public static boolean owned(Reward r) {
		return claimed().contains(key(r));
	}

	/** Reached on the pass but not taken yet. */
	public static boolean claimable(Reward r) {
		return reached(r, self.tier(), self.premium()) && !owned(r);
	}

	/** Takes a reached reward. It stays taken after the season: kept on disk and on the relay. */
	public static boolean claim(Reward r) {
		if (!claimable(r)) return false;
		claimed().add(key(r));
		store(key(r));
		TELL.add(key(r));
		if (r.type().equals("emote")) dev.fgf.look.Emotes.got(r.name());
		return true;
	}

	/** Claims the relay does not know yet. One per tick: all at once would be too fast for it, and it would close the line. */
	private static final java.util.Queue<String> TELL = new java.util.concurrent.ConcurrentLinkedQueue<>();
	/** Told again once per start of the game, not for ever. */
	private static final Set<String> TOLD = ConcurrentHashMap.newKeySet();

	/** Tier of a car on the Pass, 0 when it is not on it. */
	public static int carTier(String id) {
		for (Reward r : rewards) if (r.type().equals("car") && r.name().equals(id)) return r.tier();
		return 0;
	}

	private static Set<String> taken;
	private static String takenBy;

	private static synchronized Set<String> claimed() {
		var mc = Minecraft.getInstance();
		String me = mc == null ? "" : mc.getUser().getName();
		if (taken == null || !me.equals(takenBy)) {
			taken = ConcurrentHashMap.newKeySet();
			takenBy = me;
			try {
				if (mc != null && Files.exists(file())) for (String line : Files.readAllLines(file())) if (line.startsWith(me + "\t")) taken.add(line.substring(me.length() + 1));
			} catch (IOException e) {
				FgfClient.LOG.warn("Claimed rewards not read: {}", e.toString());
			}
		}
		return taken;
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("atomic-client").resolve("pass-claims.txt");
	}

	private static synchronized void store(String reward) {
		try {
			Files.createDirectories(file().getParent());
			Files.writeString(file(), takenBy + "\t" + reward + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		} catch (IOException e) {
			FgfClient.LOG.warn("Claimed reward not saved: {}", e.toString());
		}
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

	/** "closed", "public" or "": which beta the player is in. The own account is known at once. */
	public static String betaKindOf(String name) {
		if (name == null) return "";
		if (name.equalsIgnoreCase(self.name())) return self.betaKind();
		levelOf(name);
		Info i = OTHERS.get(name.toLowerCase(Locale.ROOT));
		return i == null ? "" : i.betaKind();
	}

	/** Beta tester? Asks the relay in the background like the level, the own account is known at once. */
	public static boolean betaOf(String name) {
		if (name == null) return false;
		if (name.equalsIgnoreCase(self.name())) return self.beta();
		levelOf(name);
		Info i = OTHERS.get(name.toLowerCase(Locale.ROOT));
		return i != null && i.beta();
	}

	/** Every tick: starts the background work now and then. */
	public static void tick() {
		if (!TELL.isEmpty() && Relay.connected()) Relay.module.send("CLAIM", TELL.poll());
		if (busy || !Permission.RELAY.granted()) return;
		long now = System.currentTimeMillis();
		boolean mine = due(now, selfAt, soonAt, Minecraft.getInstance().screen != null), others = !WANTED.isEmpty() && now - othersAt > 10_000;
		if (!mine && !others) return;
		busy = true;
		if (mine) {
			selfAt = now;
			soonAt = 0;
		}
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
						if (before.level() > 0 && !before.beta() && i.beta()) UpdateCheck.again();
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
			if (now.level() > before.level()) dev.fgf.media.ClipEvents.journey(now.level());
			if (now.level() > before.level()) dev.fgf.ui.Toasts.good(dev.fgf.core.T.t("Level up") + "! " + dev.fgf.core.T.t("Level") + " " + now.level());
			if (now.tier() > before.tier()) {
				boolean reward = rewards.stream().anyMatch(r -> r.tier() > before.tier() && r.tier() <= now.tier() && (!r.premium() || now.premium()));
				dev.fgf.ui.Toasts.good(dev.fgf.core.T.t("Atomic Pass tier") + " " + now.tier() + (reward ? " - " + dev.fgf.core.T.t("new reward to claim") : ""));
			}
		});
	}

	/** One answer of the relay. Never trusted for more than showing: the relay decides premium and beta. */
	static Info info(JsonObject o) {
		String name = o.get("name").getAsString();
		var i = new Info(name, o.get("level").getAsInt(), o.get("xp").getAsInt(), o.get("tier").getAsInt(), o.get("seasonXp").getAsInt(), o.get("premium").getAsBoolean(), o.has("discord") ? o.get("discord").getAsString().replaceAll("[^\\w.\\-@ #]", "").substring(0, Math.min(32, o.get("discord").getAsString().replaceAll("[^\\w.\\-@ #]", "").length())) : null, o.has("beta") && o.get("beta").getAsBoolean(), o.has("prestige") ? Math.max(0, o.get("prestige").getAsInt()) : 0);
		return o.has("betaKind") && i.beta() ? new Info(i.name(), i.level(), i.xp(), i.tier(), i.seasonXp(), i.premium(), i.discord(), true, i.stars(), o.get("betaKind").getAsString().equals("public") ? "public" : "closed") : i;
	}

	private static List<Info> fetch(String path) throws Exception {
		var r = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build().send(HttpRequest.newBuilder(URI.create(BASE + path)).timeout(Duration.ofSeconds(8)).build(), HttpResponse.BodyHandlers.ofString());
		var out = new ArrayList<Info>();
		if (r.statusCode() != 200) return out;
		JsonArray a = JsonParser.parseString(r.body()).getAsJsonArray();
		for (JsonElement e : a) {
			var o = e.getAsJsonObject();
			String name = o.get("name").getAsString();
			claimed(); // loads the list of this account before the comparison
			if (name.equalsIgnoreCase(takenBy)) {
				var there = new java.util.HashSet<String>();
				if (o.has("claimed")) for (JsonElement c : o.getAsJsonArray("claimed")) there.add(c.getAsString());
				for (String c : there) if (claimed().add(c)) store(c);
				for (String c : claimed()) if (!there.contains(c) && !c.startsWith("#") && TOLD.add(c)) TELL.add(c); // claimed without a connection
			}
			if (path.startsWith("player/") && name.equalsIgnoreCase(Minecraft.getInstance().getUser().getName())) {
				var was = today;
				today = today(o);
				if (self.level() > 0) announce(was, today);
			}
			if (name.matches("\\w{2,16}")) out.add(info(o));
		}
		return out;
	}
}
