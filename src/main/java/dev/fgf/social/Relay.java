package dev.fgf.social;

import com.google.gson.JsonObject;
import dev.fgf.FgfClient;
import dev.fgf.core.Category;
import dev.fgf.core.Config;
import dev.fgf.core.Module;
import dev.fgf.core.Permission;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import dev.fgf.look.Outfit;
import dev.fgf.look.Wear;
import dev.fgf.ui.Toasts;
import net.minecraft.client.Minecraft;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;

/** Connection to the Atomic relay: looks, emotes and status of other Atomic users. Only after the permission was given. */
public final class Relay extends Module implements WebSocket.Listener {
	public record Friend(UUID id, String name, boolean online, String server) {
	}

	/** kind: friend, server, party, world, knock, offer, emote. */
	public record Request(String kind, UUID id, String name, String server) {
		public String text() {
			if (kind.equals("offer")) {
				Share.Offer o = Share.parse(id, server);
				return name + " " + T.t("wants to send you") + ": " + (o == null ? "?" : o.kind().equals("profile") ? T.t("Profile") : T.t(o.kind().equals("pack") ? "Resource pack" : "Shader pack") + ", " + Math.max(1, o.size() >> 20) + " MB");
			}
			return name + " " + T.t(switch (kind) {
				case "friend" -> "wants to be your friend";
				case "party" -> "wants to link with you";
				case "world" -> "invites you to an own world";
				case "knock" -> "wants to join your world";
				default -> "invites you to";
			}) + (server.isEmpty() ? "" : " " + server);
		}
	}

	public static Relay module;

	/** Tells a friend that you are on the way to them: "join" or "watch". Older versions ignore it. */
	/** A shared picture for the Atomic players on the same server. */
	static void picture(String link) {
		if (module != null) module.send("PIC", link);
	}

	public static void came(java.util.UUID friend, String how) {
		if (module != null) module.send("NOTE", friend, "came", how);
	}
	/** Every connected Atomic user around you: account id and checked name. */
	public static final Map<UUID, String> USERS = new ConcurrentHashMap<>();
	/** Ranks of the players around, sent by the relay. */
	public static final Map<UUID, Integer> RANK = new ConcurrentHashMap<>();
	/** The own rank. */
	public static int rank;

	public record Ranked(String name, int rank, boolean online) {
	}

	/** Everybody with a rank, only the maker of the client gets this list. */
	public static List<Ranked> ranked = List.of();
	private static DevPage devPage;
	private static String giving;

	public static void askRanks() {
		module.send("RANKS");
	}

	/** One row of the developer page: what the relay knows of a player. */
	public record Person(String name, boolean online, int rank, int level, int xp, int tier, boolean premium, boolean beta, String discord) {
	}

	/** Answer to the last search of the developer page, only the maker of the client gets it. */
	public static volatile List<Person> people = List.of();
	private static String peopleFor = "";

	public static void askPeople(String query) {
		peopleFor = query;
		if (connected()) module.send("PEOPLE", query);
	}

	/** Changes one thing of a player: level, xp (plus or minus), tier, premium, beta (0 or 1) or unlock. The relay checks the account and every value. */
	public static void admin(String name, String field, String value) {
		if (!connected()) {
			Toasts.bad(T.t("Not connected to the relay. Try again in a moment."));
			return;
		}
		module.send("ADMIN", name, field, value);
	}

	/** One answer row, null when it is not a person. */
	static Person person(String row) {
		String[] p = row.split(",", -1);
		if (p.length != 9 || !p[0].matches("\\w{2,16}")) return null;
		try {
			return new Person(p[0], p[1].equals("1"), Math.max(0, Math.min(Integer.parseInt(p[2]), 9)), Integer.parseInt(p[3]), Integer.parseInt(p[4]), Integer.parseInt(p[5]), p[6].equals("1"), p[7].equals("1"), p[8]);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	public static void setRank(String name, int to) {
		if (!connected()) {
			Toasts.bad(T.t("Not connected to the relay. Try again in a moment."));
			return;
		}
		giving = name;
		module.send("SETRANK", name, to);
	}
	public static final Map<UUID, Friend> FRIENDS = new LinkedHashMap<>();
	/** Public keys of friends. The first one counts, a different one later has to be confirmed. */
	public static final Map<UUID, String> KEYS = new ConcurrentHashMap<>(), NEW_KEYS = new ConcurrentHashMap<>();
	public static final List<Request> REQUESTS = new ArrayList<>();
	public static final List<Friend> PARTY = new ArrayList<>();
	/** Own requests without an answer, small letters. They are repeated while both are online, the relay stores nothing. */
	public static final java.util.Set<String> SENT = new java.util.LinkedHashSet<>();
	/** Answer to the last search: who uses Atomic right now. */
	public static List<Friend> found = List.of();
	public static String foundFor;
	public static String state = "Off";
	/** The relay refused this jar: it was changed and built by somebody else. Everything else works. */
	public static boolean unofficial;

	/** Fingerprint of the running jar, "dev" when the classes lie in folders. */
	private static String build() {
		try {
			var path = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(FgfClient.ID).orElseThrow().getOrigin().getPaths().get(0);
			if (!java.nio.file.Files.isRegularFile(path)) return "dev";
			return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(java.nio.file.Files.readAllBytes(path)));
		} catch (Exception e) {
			return "dev";
		}
	}

	private final Setting.Text address = text("address", "Own server (experts, empty = Atomic)", "");
	/** The free Atomic server everybody uses. Cloudflare Worker on a free account, see docs/RELAY.md. */
	private static final String ATOMIC = "wss://atomic-relay.felixfgf-live.workers.dev";
	private final Setting.Bool server = bool("server", "Friends see my server", true);
	private final Setting.Bool tellOnline = bool("tell_online", "Tell me when a friend comes online", true);
	private final Setting.Bool findable = bool("findable", "Others can find me by name", true);
	private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
	private final StringBuilder part = new StringBuilder();
	private volatile WebSocket socket;
	private CompletableFuture<?> sending = CompletableFuture.completedFuture(null);
	/** Players with Atomic: connected now, and all that ever connected. Counted by the relay. */
	private static volatile int online, total;
	private boolean ready, busy;

	public static int online() {
		return online;
	}

	public static int total() {
		return total;
	}

	private int wait, fails, ticks;
	/** Last sign of life of the relay, and when each friend was last seen online. */
	private volatile long heard;
	private static final Map<UUID, Long> LAST = new java.util.HashMap<>();
	private static String askedFor;
	private static long askedAt;
	private String sentLook = "", sentState = "?", sentSeen = "?", sentHide = "?", used = "";
	private boolean byHand;

	public Relay() {
		super("relay", "Atomic friends", Category.SOCIAL, Cost.NONE, Risk.SAFE, true, "Shows outfits, emotes and badges of other Atomic users and the status of your friends. Connects by itself after your permission. Free, encrypted, nobody sees your IP address.");
		module = this;
	}

	public static boolean connected() {
		return module.ready;
	}

	/** Address in use, null while there is none. */
	URI uri() {
		return uri(used);
	}

	private static URI uri(String s) {
		try {
			URI u = URI.create(s.strip());
			if (u.getHost() == null) return null;
			boolean local = List.of("localhost", "127.0.0.1", "[::1]").contains(u.getHost());
			return "wss".equals(u.getScheme()) || "ws".equals(u.getScheme()) && local ? u : null;
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	@Override
	public void tick() {
		dev.fgf.core.Safe.run("cars of others", CarLink::tick);
		Bigs.tick();
		Spectate.tick();
		if (++ticks % 5 != 0) return;
		String want = Permission.RELAY.granted() ? (address.v.isBlank() ? ATOMIC : address.v.strip()) : "";
		if (!want.equals(used)) {
			close();
			used = want;
			wait = fails = 0;
		}
		if (!Permission.RELAY.granted()) {
			state = "Not allowed";
			return;
		}
		if (want.isEmpty()) {
			state = "Atomic Friends is not online yet";
			return;
		}
		if (socket == null) {
			if (!busy && (wait -= 5) <= 0) connect(want);
			return;
		}
		if (ticks % 400 == 0) socket.sendPing(ByteBuffer.allocate(0));
		if (System.nanoTime() - heard > 75_000_000_000L) { // the line is dead without anybody saying so, for example after standby
			FgfClient.LOG.warn("No sign of life from the relay for 75 s, connecting again");
			socket.abort();
			lost("The connection to the relay broke");
			return;
		}
		if (ready) push();
	}

	private void connect(String want) {
		URI u = uri(want);
		if (u == null) {
			state = "The address must start with wss://";
			return;
		}
		busy = true;
		part.setLength(0); // half a message of the old line
		state = "Connecting";
		http.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(8)).buildAsync(u, this).whenCompleteAsync((ws, e) -> {
			busy = false;
			if (e != null) {
				lost("The relay does not answer");
				return;
			}
			socket = ws;
			heard = System.nanoTime();
			sending = CompletableFuture.completedFuture(null); // a message stuck on the old line must not hold up the new one
			var user = Minecraft.getInstance().getUser();
			Chats.reconnected();
			send("HELLO", "1", user.getName(), user.getProfileId());
		}, Minecraft.getInstance());
	}

	private void lost(String why) {
		socket = null;
		ready = false;
		state = why;
		wait = 20 * Math.min(120, 5 << Math.min(5, fails++));
		clear();
	}

	private static void clear() {
		USERS.clear();
		RANK.clear();
		Wear.OTHERS.clear();
		PARTY.clear();
		FRIENDS.replaceAll((id, f) -> {
			if (f.online) LAST.put(id, System.nanoTime());
			return new Friend(id, f.name, false, "");
		});
		found = List.of();
		foundFor = null;
	}

	private void close() {
		WebSocket s = socket;
		socket = null;
		ready = false;
		if (s != null) s.abort();
		clear();
		REQUESTS.clear();
	}

	@Override
	protected void onToggle(boolean on) {
		if (!on) {
			close();
			used = "";
			state = "Off";
		}
	}

	public void send(Object... fields) {
		WebSocket s = socket;
		if (s == null) return;
		StringBuilder b = new StringBuilder();
		for (Object o : fields) b.append(b.isEmpty() ? "" : "\t").append(o);
		sending = sending.exceptionally(e -> null).thenCompose(x -> s.sendText(b, true));
	}

	private static volatile CompletableFuture<String> ticket;

	/** Uploads a JPEG and returns the address of its page. Not on the render thread. */
	public static String share(byte[] jpeg) throws java.io.IOException, InterruptedException {
		return share(jpeg, "image/jpeg");
	}

	/** A picture or a short video for two days. The answer is its link. */
	public static String share(byte[] data, String type) throws java.io.IOException, InterruptedException {
		if (!connected()) throw new java.io.IOException(T.t(Permission.RELAY.granted() ? "Atomic friends is not connected" : "Allow Atomic friends first"));
		var t = ticket = new CompletableFuture<>();
		module.send("SHOT");
		String key;
		try {
			key = t.get(10, java.util.concurrent.TimeUnit.SECONDS);
		} catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
			throw new java.io.IOException(T.t("The service does not answer"));
		}
		if (!key.matches("[0-9a-f]{32}")) throw new java.io.IOException(T.t(key.equals("many") ? "You can share 20 pictures an hour" : "Wait a moment and try again"));
		URI relay = module.uri();
		if (relay == null) throw new java.io.IOException(T.t("The service does not answer"));
		URI to = URI.create((relay.getScheme().equals("wss") ? "https://" : "http://") + relay.getRawAuthority() + "/up/" + key);
		var r = module.http.send(java.net.http.HttpRequest.newBuilder(to).version(HttpClient.Version.HTTP_1_1).timeout(Duration.ofSeconds(180)).header("Content-Type", type).POST(java.net.http.HttpRequest.BodyPublishers.ofByteArray(data)).build(), java.net.http.HttpResponse.BodyHandlers.ofString());
		if (r.statusCode() == 429) throw new java.io.IOException(T.t("You can share 5 videos a day"));
		if (r.statusCode() != 200 || !r.body().matches("https?://[\\w.:-]+/p/\\w{12}")) throw new java.io.IOException(r.statusCode() == 507 ? T.t("The picture service is full, try again later") : "HTTP " + r.statusCode());
		return r.body();
	}

	/** Server names are shown to others, bare IP addresses never: they often belong to somebody's home. */
	static String shown(String address) {
		String host = net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(address).getHost();
		return host.matches("[0-9.]+|.*:.*|localhost|") ? "" : address;
	}

	/** Is the line free? What is new every moment waits for that, or old news would pile up. */
	boolean idle() {
		return ready && sending.isDone();
	}

	/** Asks the players who stand near into the emote that was just started. */
	public static void gather() {
		if (!connected() || !dev.fgf.look.Emotes.shared(Wear.own.emote)) return;
		String look = Wear.own.encode();
		if (!look.equals(module.sentLook)) module.send("LOOK", module.sentLook = look); // the relay must know the emote first
		module.send("GATHER");
		Toasts.info(T.t("Players near you are invited"));
	}

	/** Sends only what changed. */
	private void push() {
		var mc = Minecraft.getInstance();
		String look = Wear.own.encode();
		if (!look.equals(sentLook)) send("LOOK", sentLook = look);
		String hide = findable.v ? "0" : "1";
		if (!hide.equals(sentHide)) send("HIDE", sentHide = hide);
		if (ticks % 1200 == 0) for (String n : SENT.stream().limit(10).toList()) send("ASK", n);
		if (ticks % 40 != 0) return;
		String where = server.v && Host.active() ? "@" : server.v && mc.getCurrentServer() != null && !mc.getCurrentServer().isLan() ? shown(mc.getCurrentServer().ip) : "";
		if (!where.equals(sentState)) send("STATE", sentState = where);
		StringBuilder ids = new StringBuilder();
		if (mc.getConnection() != null) mc.getConnection().getOnlinePlayers().stream().map(p -> p.getProfile().id()).filter(id -> !id.equals(mc.getUser().getProfileId())).sorted().limit(250)
				.forEach(id -> ids.append(ids.isEmpty() ? "" : ",").append(id));
		if (!ids.toString().equals(sentSeen)) {
			sentSeen = ids.toString();
			USERS.keySet().removeIf(id -> !sentSeen.contains(id.toString()));
			RANK.keySet().retainAll(USERS.keySet());
			Wear.OTHERS.keySet().removeIf(id -> !sentSeen.contains(id.toString()));
			send("SEE", sentSeen);
		}
	}

	// ---- friends ----

	public static void loadFriends() {
		FRIENDS.clear();
		SENT.clear();
		for (var e : Config.list("friend_requests")) if (e.isJsonPrimitive() && e.getAsString().matches("\\w{2,16}")) SENT.add(low(e.getAsString()));
		for (var e : Config.list("friends")) try {
			JsonObject o = e.getAsJsonObject();
			UUID id = UUID.fromString(o.get("id").getAsString());
			FRIENDS.put(id, new Friend(id, o.get("name").getAsString(), false, ""));
			if (o.has("key")) KEYS.put(id, o.get("key").getAsString());
		} catch (RuntimeException x) {
			// one broken entry must not hide the others
		}
	}

	/**
	 * The list saved for the account. The first time this install meets the relay its own entries are added to it, later the relay's list
	 * counts, after what was changed here while there was no connection ("friend_ops").
	 */
	private void synced(String friends, String sent) {
		String me = Minecraft.getInstance().getUser().getProfileId().toString(), of = Config.string(Config.global, "friends_of", "");
		Map<UUID, String> list = new LinkedHashMap<>();
		for (String e : friends.split(";")) {
			String[] p = e.split(",");
			if (p.length == 2) try {
				list.put(UUID.fromString(p[0]), p[1]);
			} catch (IllegalArgumentException broken) {
				// one broken entry does not cost the whole list
			}
		}
		java.util.Set<String> wanted = new java.util.LinkedHashSet<>(java.util.Arrays.asList(sent.split(";")));
		wanted.remove("");
		var ops = Config.list("friend_ops");
		if (of.isEmpty()) { // entries from before the list lived on the relay
			FRIENDS.values().forEach(f -> ops.add("KEEP\t" + f.id + "," + f.name));
			SENT.forEach(n -> ops.add("WANT\t" + n));
		} else if (!of.equals(me)) while (!ops.isEmpty()) ops.remove(0); // another account: nothing of the old one moves over
		for (var op : ops) {
			String[] o = op.getAsString().split("\t");
			if (o.length != 2) continue;
			switch (o[0]) {
				case "KEEP" -> {
					String[] p = o[1].split(",");
					list.put(UUID.fromString(p[0]), p[1]);
				}
				case "DROP" -> list.remove(UUID.fromString(o[1]));
				case "WANT" -> wanted.add(o[1]);
				case "UNWANT" -> wanted.remove(o[1]);
				default -> {
				}
			}
			send((Object[]) o);
		}
		while (!ops.isEmpty()) ops.remove(0);
		Config.global.addProperty("friends_of", me);
		Map<UUID, Friend> now = new LinkedHashMap<>();
		list.forEach((id, name) -> now.put(id, FRIENDS.containsKey(id) ? FRIENDS.get(id) : new Friend(id, name, false, "")));
		FRIENDS.clear();
		FRIENDS.putAll(now);
		SENT.clear();
		SENT.addAll(wanted);
		store();
		sendFriends();
		for (String n : SENT.stream().limit(10).toList()) send("ASK", n);
	}

	/** A change of the saved list: sent at once, or kept until the relay is there again. */
	private static void change(String what, String value) {
		if (module.ready) module.send(what, value);
		else {
			Config.list("friend_ops").add(what + "\t" + value);
			Config.save();
		}
	}

	/** The user compared the codes and trusts the new key. */
	public static void trust(UUID id) {
		String k = NEW_KEYS.remove(id);
		if (k != null) KEYS.put(id, k);
		store();
	}

	/** What both friends can compare, null while the key is unknown. */
	public static String code(UUID id) {
		String k = NEW_KEYS.getOrDefault(id, KEYS.get(id));
		return k == null ? null : Identity.code(Identity.text(Identity.own().getPublic()), k);
	}

	private static void saveFriends() {
		store();
		module.sendFriends();
	}

	private static void store() {
		var list = Config.list("friends");
		while (!list.isEmpty()) list.remove(0);
		for (Friend f : FRIENDS.values()) {
			JsonObject o = new JsonObject();
			o.addProperty("id", f.id.toString());
			o.addProperty("name", f.name);
			if (KEYS.containsKey(f.id)) o.addProperty("key", KEYS.get(f.id));
			list.add(o);
		}
		var sent = Config.list("friend_requests");
		while (!sent.isEmpty()) sent.remove(0);
		SENT.forEach(sent::add);
		Config.save();
	}

	private void sendFriends() {
		send("FRIENDS", String.join(",", FRIENDS.keySet().stream().map(UUID::toString).toList()));
	}

	public static void add(UUID id, String name) {
		FRIENDS.put(id, new Friend(id, name, false, ""));
		SENT.remove(low(name));
		change("KEEP", id + "," + name);
		change("UNWANT", low(name));
		saveFriends();
	}

	private static String low(String name) {
		return name.toLowerCase(java.util.Locale.ROOT);
	}

	/** Asks somebody to become a friend. */
	public static void request(String name) {
		String n = name.strip();
		if (!n.matches("\\w{2,16}")) {
			Toasts.bad(T.t("This is not a player name"));
			return;
		}
		if (n.equalsIgnoreCase(Minecraft.getInstance().getUser().getName())) return;
		if (FRIENDS.values().stream().anyMatch(f -> f.online && f.name.equalsIgnoreCase(n))) { // offline can also mean that the other side lost the friendship, so asking again is allowed
			Toasts.info(n + " " + T.t("is already your friend"));
			return;
		}
		SENT.add(low(n));
		change("WANT", low(n));
		store();
		module.byHand = true;
		module.send("ASK", n);
		Toasts.info(T.t("Request sent") + ": " + n);
	}

	public static void cancel(String name) {
		SENT.remove(low(name));
		change("UNWANT", low(name));
		store();
	}

	/** May be called in every frame: asks when the text changed, and again every 5 s. */
	public static void find(String start) {
		String s = start.strip();
		long since = System.nanoTime() - askedAt;
		if (!connected() || since < 250_000_000L || s.equals(askedFor) && since < 5_000_000_000L) return;
		askedFor = s;
		askedAt = System.nanoTime();
		module.send("FIND", s);
	}

	public static void remove(UUID id) {
		FRIENDS.remove(id);
		KEYS.remove(id);
		NEW_KEYS.remove(id);
		change("DROP", id.toString());
		saveFriends();
	}

	public static void answer(Request r, boolean yes) {
		REQUESTS.remove(r);
		if (!yes) {
			if (r.kind.equals("friend")) module.send("NO", r.id);
			return;
		}
		switch (r.kind) {
			case "friend" -> {
				module.send("YES", r.id);
				add(r.id, r.name);
			}
			case "party" -> module.send("PARTY", "join", r.id);
			case "world" -> Host.knock(r.id);
			case "knock" -> Host.letIn(r.id);
			case "emote" -> module.send("JOIN", r.id);
			case "offer" -> Share.take(r.id, r.server);
			default -> dev.fgf.menu.Servers.join(new dev.fgf.menu.MenuScreen(), new net.minecraft.client.multiplayer.ServerData(r.server, r.server, net.minecraft.client.multiplayer.ServerData.Type.OTHER));
		}
	}

	// ---- messages ----

	private void handle(String[] a) {
		switch (a[0]) {
			case "CHECK" -> {
				if (a.length > 3) send("BUILD", build()); // older relays do not ask and would not understand it
				if (a.length > 2 && a[2].equals("key")) prove(a[1]);
				else login(a[1]);
			}
			case "WELCOME" -> {
				ready = true;
				CarLink.reset();
				unofficial = false;
				fails = 0;
				state = "Connected";
				sentLook = "";
				askedFor = null;
				sentState = sentSeen = "?";
				send("HIDE", sentHide = findable.v ? "0" : "1");
				send("KEY", Identity.text(Identity.own().getPublic()));
				sendFriends();
				for (String n : SENT.stream().limit(10).toList()) send("ASK", n);
			}
			case "LIST" -> synced(a[1], a.length > 2 ? a[2] : "");
			case "FOUND" -> {
				List<Friend> l = new ArrayList<>();
				for (String m : a[2].split(";")) {
					String[] p = m.split(",");
					if (p.length == 2) l.add(new Friend(UUID.fromString(p[0]), p[1], true, ""));
				}
				l.sort((p, q) -> p.name.compareToIgnoreCase(q.name));
				found = l;
				foundFor = a[1];
			}
			case "TICKET" -> {
				var t = ticket;
				if (t != null) t.complete(a[1].isEmpty() ? a.length > 2 ? a[2] : "" : a[1]);
			}
			case "COUNT" -> {
				online = Integer.parseInt(a[1]);
				total = Integer.parseInt(a[2]);
			}
			case "RANK" -> {
				int now = Integer.parseInt(a[1]);
				if (now > rank && now < Badge.RANKS.length) Toasts.good(T.t("You are now") + " " + Badge.RANKS[now] + ". " + T.t("Your new things are in the wardrobe."));
				rank = now;
				if (now == Badge.DEVELOPER && devPage == null) dev.fgf.ui.OverlayScreen.page(dev.fgf.core.Category.SOCIAL, devPage = new DevPage());
				if (now == Badge.DEVELOPER) askRanks();
			}
			case "RANKS" -> {
				List<Ranked> l = new ArrayList<>();
				for (String m : a[1].split(";")) {
					String[] p = m.split(",");
					if (p.length == 3) l.add(new Ranked(p[0], Math.clamp(Integer.parseInt(p[1]), 1, Badge.RANKS.length - 1), p[2].equals("1")));
				}
				l.sort((p, q) -> p.rank != q.rank ? q.rank - p.rank : p.name.compareToIgnoreCase(q.name));
				ranked = l;
				if (devPage != null) askPeople(peopleFor);
				if (giving == null) return; // the answer to a change, so it really arrived
				Ranked now = l.stream().filter(r -> r.name.equalsIgnoreCase(giving)).findFirst().orElse(null);
				Toasts.good(giving + ": " + (now == null ? T.t("no rank any more") : Badge.RANKS[now.rank]));
				giving = null;
			}
			case "PEOPLE" -> {
				List<Person> l = new ArrayList<>();
				if (a.length > 1) for (String m : a[1].split(";")) {
					Person p = person(m);
					if (p != null) l.add(p);
				}
				people = l;
			}
			case "ADMIN" -> {
				if (a[2].startsWith("!")) {
					Toasts.bad(a[1] + ": " + T.t("not found, nothing saved"));
					return;
				}
				Progress.refreshSoon();
				Toasts.good(a[1] + ": " + T.t("saved"));
				askPeople(peopleFor);
			}
			case "USER" -> {
				UUID id = UUID.fromString(a[1]);
				USERS.put(id, a[2]);
				Outfit o = Outfit.decode(a[3], Wear.OTHERS.get(id));
				RANK.put(id, a.length > 5 ? Integer.parseInt(a[5]) : 0);
				o.since = System.nanoTime() - Math.clamp(Long.parseLong(a[4]), 0, 3_600_000) * 1_000_000L;
				String[] circle = a.length > 6 ? a[6].split(",") : new String[0];
				if (circle.length == 2) {
					o.lead = UUID.fromString(circle[0]);
					o.seat = Math.clamp(Integer.parseInt(circle[1]), 1, 7);
				}
				Wear.OTHERS.put(id, o);
			}
			case "GONE" -> {
				USERS.remove(UUID.fromString(a[1]));
				RANK.remove(UUID.fromString(a[1]));
				Wear.OTHERS.remove(UUID.fromString(a[1]));
			}
			case "FRIEND" -> {
				UUID id = UUID.fromString(a[1]);
				if (a[3].equals("1")) Discord.met(id);
				Friend old = FRIENDS.get(id);
				if (old == null) return;
				boolean on = a[3].equals("1");
				if (!on) Chats.left(id);
				if (!on && old.online) LAST.put(id, System.nanoTime());
				// a short break of either connection is no news
				if (on && !old.online && tellOnline.v && System.nanoTime() - LAST.getOrDefault(id, System.nanoTime() - 91_000_000_000L) > 90_000_000_000L) Toasts.friend(id, a[2], T.t("is online"));
				FRIENDS.put(id, new Friend(id, a[2], on, a[4]));
				String key = on && a.length > 5 ? a[5] : "";
				if (key.isEmpty() || key.equals(NEW_KEYS.get(id))) return;
				if (key.equals(KEYS.get(id))) NEW_KEYS.remove(id);
				else if (KEYS.putIfAbsent(id, key) == null) store();
				else {
					NEW_KEYS.put(id, key);
					Toasts.bad(a[2] + ": " + T.t("new security key. Compare the code before you play or share."));
				}
			}
			case "ASKED" -> {
				Request r = new Request("friend", UUID.fromString(a[1]), a[2], "");
				if (FRIENDS.containsKey(r.id) || SENT.contains(low(r.name))) { // both want it
					if (SENT.remove(low(r.name)) | !FRIENDS.containsKey(r.id)) Toasts.good(a[2] + " " + T.t("is now your friend"));
					answer(r, true);
				} else if (REQUESTS.stream().noneMatch(o -> o.kind.equals("friend") && o.id.equals(r.id))) ask(r);
			}
			case "REFUSED" -> {
				if (SENT.remove(low(a[2]))) {
					store();
					Toasts.info(a[2] + " " + T.t("said no to your request"));
				}
			}
			case "ADDED" -> {
				if (!SENT.remove(low(a[2]))) return; // only people you asked can become friends by themselves
				add(UUID.fromString(a[1]), a[2]);
				Toasts.good(a[2] + " " + T.t("is now your friend"));
			}
			case "PIC" -> Shots.receive(a[2], a[3]);
			case "CAR" -> CarLink.hear(a);
			case "GATHER" -> { // somebody on this server asks everybody: only those who stand near are meant
				var e = dev.fgf.look.Emotes.get(a[3]);
				UUID id = UUID.fromString(a[1]);
				if (dev.fgf.look.Emotes.shared(a[3]) && dev.fgf.look.Circle.near(id)) ask(new Request("emote", id, a[2], T.t(e.name)));
			}
			case "SEAT" -> {
				if (a.length > 4) dev.fgf.look.Emotes.join(UUID.fromString(a[1]), Math.clamp(Integer.parseInt(a[2]), 1, 7), a[4], System.nanoTime() - Math.clamp(Long.parseLong(a[3]), 0, 3_600_000) * 1_000_000L);
				else Toasts.info(T.t("This emote is over or the circle is full"));
			}
			case "INVITED" -> {
				UUID from = UUID.fromString(a[1]);
				ask(new Request("server", from, a[2], a[3]));
				if (FRIENDS.containsKey(from)) Chats.invited(from, false, "server", a[3]);
			}
			case "PARTYASK" -> ask(new Request("party", UUID.fromString(a[1]), a[2], ""));
			case "NOTE" -> {
				UUID id = UUID.fromString(a[1]);
				if (!FRIENDS.containsKey(id)) return;
				switch (a[3]) {
					case "world" -> {
						ask(new Request("world", id, a[2], a[4].replaceAll("\\p{Cntrl}", "")));
						Chats.invited(id, false, "world", a[4]);
					}
					case "knock" -> Host.knocked(id, a[2]);
					case "cars" -> CarLink.answer(id, a[4].equals("1"));
					case "msg" -> Chats.receive(id, a[2], a[4]);
					case "came" -> { // like "your friend joined you"
						if (a[4].equals("join")) Toasts.show("social", a[2] + " " + T.t("is joining you"), dev.fgf.ui.Theme.accent);
						else if (a[4].equals("watch")) Toasts.show("social", a[2] + " " + T.t("is watching you now"), dev.fgf.ui.Theme.accent);
					}
					case "offer" -> {
						if (Share.parse(id, a[4]) != null) ask(new Request("offer", id, a[2], a[4]));
					}
					default -> {
					}
				}
			}
			case "LINK" -> {
				Friend f = FRIENDS.get(UUID.fromString(a[2]));
				if (f == null) return;
				if (NEW_KEYS.containsKey(f.id) || !KEYS.containsKey(f.id)) {
					Toasts.bad(f.name + ": " + T.t("new security key. Compare the code before you play or share."));
					return;
				}
				Tunnel.End end = new Tunnel.End(uri(), a[1], a[4].equals("1"), KEYS.get(f.id));
				if (end.relay() == null) return;
				if (a[3].equals("world")) Host.linked(end, f.id, f.name);
				else if (a[3].matches("voice:\\d{4,5}")) Host.voiceLinked(end, f.id, Integer.parseInt(a[3].substring(6)));
				else if (a[3].matches("offer:\\d{1,6}")) Share.linked(end, f.id, f.name, a[3]);
			}
			case "PARTY" -> {
				PARTY.clear();
				for (String m : a[1].split(";")) {
					String[] p = m.split(",");
					if (p.length == 2) PARTY.add(new Friend(UUID.fromString(p[0]), p[1], true, ""));
				}
			}
			case "ERROR" -> {
				if (byHand) Toasts.info(T.t("Not online right now. The request arrives as soon as you are both online."));
				byHand = false;
			}
			default -> {
			}
		}
	}

	static void ask(Request r) {
		REQUESTS.removeIf(o -> o.kind.equals(r.kind) && o.id.equals(r.id));
		if (REQUESTS.size() >= 20) return;
		REQUESTS.add(r);
		var mc = Minecraft.getInstance();
		mc.execute(() -> Toasts.ask(r.text() + "  -  " + T.t("click or press") + " " + dev.fgf.FgfClient.notification.getTranslatedKeyMessage().getString(), () -> confirm(r)));
	}

	/** "Really join?" for a message that was clicked. */
	private static void confirm(Request r) {
		if (!REQUESTS.contains(r)) return; // answered in the friends list meanwhile
		var mc = Minecraft.getInstance();
		var back = mc.screen;
		boolean join = r.kind().equals("world") || r.kind().equals("server");
		mc.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(yes -> {
			mc.setScreen(back);
			if (REQUESTS.contains(r)) answer(r, yes);
		}, net.minecraft.network.chat.Component.literal(r.text()), net.minecraft.network.chat.Component.empty(),
				net.minecraft.network.chat.Component.literal(T.t(join ? "Join" : "Accept")), net.minecraft.network.chat.Component.literal(T.t("Decline"))));
	}

	/** Same proof a Minecraft server gets. The token goes only to Mojang, the relay sees just the result. */
	private void login(String nonce) {
		var mc = Minecraft.getInstance();
		CompletableFuture.runAsync(() -> {
			try {
				String id = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(("fgf-relay:" + nonce).getBytes(StandardCharsets.UTF_8)));
				mc.services().sessionService().joinServer(mc.getUser().getProfileId(), mc.getUser().getAccessToken(), id);
				mc.execute(() -> send("READY"));
			} catch (Exception e) {
				mc.execute(() -> {
					close();
					state = "Mojang did not confirm your account";
					wait = 20 * 120;
				});
			}
		});
	}

	/**
	 * Proof for the Atomic relay. Mojang does not answer Cloudflare, so the relay checks signatures instead: the player key of the game (signed by
	 * Mojang for this account) answers the question, the signed profile shows the name. No token and no secret key leaves the game.
	 */
	private void prove(String nonce) {
		var mc = Minecraft.getInstance();
		UUID me = mc.getUser().getProfileId();
		String host = uri().getAuthority();
		mc.getProfileKeyPairManager().prepareKeyPair().thenAcceptAsync(pair -> {
			try {
				var k = pair.orElseThrow();
				var d = k.publicKey().data();
				var profile = mc.services().sessionService().fetchProfile(me, true).profile().properties().get("textures").iterator().next();
				var sign = java.security.Signature.getInstance("SHA256withRSA");
				sign.initSign(k.privateKey());
				sign.update(("atomic-relay\n" + host + "\n" + nonce + "\n" + me).getBytes(StandardCharsets.UTF_8));
				var b64 = java.util.Base64.getEncoder();
				String expires = Long.toString(d.expiresAt().toEpochMilli()), key = b64.encodeToString(d.key().getEncoded()), by = b64.encodeToString(d.keySignature()), answer = b64.encodeToString(sign.sign());
				mc.execute(() -> send("PROOF", expires, key, by, answer, profile.value(), profile.signature()));
			} catch (Exception e) {
				throw new java.util.concurrent.CompletionException(e);
			}
		}).exceptionally(e -> {
			FgfClient.LOG.warn("No proof of the account for the relay: {}", e.toString());
			mc.execute(() -> {
				close();
				state = "Mojang did not confirm your account";
				wait = 20 * 60;
			});
			return null;
		});
	}

	@Override
	public CompletionStage<?> onPong(WebSocket ws, ByteBuffer data) {
		heard = System.nanoTime();
		ws.request(1);
		return null;
	}

	@Override
	public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
		heard = System.nanoTime();
		part.append(data);
		if (part.length() > 70000) {
			ws.abort();
			return null;
		}
		if (last) {
			String[] a = part.toString().split("\t", -1);
			part.setLength(0);
			Minecraft.getInstance().execute(() -> {
				try {
					handle(a);
				} catch (RuntimeException e) {
					FgfClient.LOG.warn("Relay sent a message that makes no sense: {}", a[0]);
				}
			});
		}
		ws.request(1);
		return null;
	}

	@Override
	public CompletionStage<?> onClose(WebSocket ws, int code, String reason) {
		Minecraft.getInstance().execute(() -> {
			if (ws != socket) return;
			FgfClient.LOG.warn("The relay closed the connection: {} {}", code, reason);
			if (code == 4009) {
				if (!unofficial) Toasts.info(T.t("Changed build: not connected to the Atomic server"));
				unofficial = true;
				lost("Changed build: not connected to the Atomic server");
				wait = 20 * 600;
			} else if (code == 4001) lost("The relay could not check your account");
			else if (code == 4002) { // two games with one account would throw each other out for ever
				lost("Your account is connected in another game");
				wait = 20 * 120;
			} else lost("The relay closed the connection");
		});
		return null;
	}

	@Override
	public void onError(WebSocket ws, Throwable e) {
		Minecraft.getInstance().execute(() -> {
			if (ws != socket) return;
			FgfClient.LOG.warn("The connection to the relay broke: {}", e.toString());
			lost("The connection to the relay broke");
		});
	}
}
