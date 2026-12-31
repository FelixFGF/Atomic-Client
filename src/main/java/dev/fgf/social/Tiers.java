package dev.fgf.social;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.fgf.FgfClient;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Permission;
import dev.fgf.core.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** PvP tiers from a public list at names and in the player list. Shows only what the list publishes, asks for each player once. */
public final class Tiers extends Module {
	/** tier 1..5, high or low. */
	public record Tier(String mode, int tier, boolean low, boolean retired) {
		public String text() {
			return (retired ? "R" : "") + (low ? "LT" : "HT") + tier;
		}

		/** Smaller is better. */
		int order() {
			return tier * 2 + (low ? 1 : 0);
		}
	}

	private static final String[] MODES = {"", "minecart", "dia_crystal", "debuff", "elytra", "speed", "creeper", "manhunt", "dia_smp", "bow", "bed", "og_vanilla", "trident"};
	private static final int[] COLORS = {0xFFFFFF, 0xF2C14E, 0xC9D3E0, 0xD9925A, 0x8FA3C4, 0x7F8796};
	private static final Map<UUID, Map<String, Tier>> KNOWN = new ConcurrentHashMap<>();
	private static final Set<UUID> ASKED = ConcurrentHashMap.newKeySet();
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NEVER).build();
	private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Atomic tiers");
		t.setDaemon(true);
		return t;
	});
	private static volatile long pause;
	private static Tiers self;

	private final Setting.Choice mode = choice("mode", "Mode", 0, "Best of all", "Minecart", "Diamond vanilla", "DeBuff", "Elytra", "Speed", "Creeper", "Manhunt", "Diamond SMP", "Bow", "Bed", "OG vanilla", "Trident");
	private final Setting.Bool head = bool("head", "Above the head", true), list = bool("list", "In the player list", true), own = bool("own", "At my own name", true), retired = bool("retired", "Also retired tiers", true), name = bool("mode_name", "Name of the mode", false);
	private final Setting.Choice place = choice("place", "Place", 0, "Before the name", "After the name");
	private final Setting.Bool one = bool("one_color", "One colour for all", false);
	private final Setting.Color color = color("color", "Colour", 0xFF8FE3FF);

	public Tiers() {
		super("tiers", "PvP tiers", Category.SOCIAL, Cost.NONE, Risk.INFO, true, "Tiers of players from the public list subtiers.net. Needs the permission \"Look up PvP tiers\".");
		self = this;
	}

	/** Reads the answer of the list. Unknown or broken parts are left out. */
	static Map<String, Tier> read(String json) {
		Map<String, Tier> out = new ConcurrentHashMap<>();
		JsonObject o = JsonParser.parseString(json).getAsJsonObject();
		if (!o.has("rankings") || !o.get("rankings").isJsonObject()) return out;
		for (var e : o.getAsJsonObject("rankings").entrySet()) {
			if (!e.getValue().isJsonObject()) continue;
			JsonObject r = e.getValue().getAsJsonObject();
			if (!r.has("tier") || !r.has("pos")) continue;
			int t = r.get("tier").getAsInt();
			if (t >= 1 && t <= 5) out.put(e.getKey(), new Tier(e.getKey(), t, r.get("pos").getAsInt() != 0, r.has("retired") && r.get("retired").getAsBoolean()));
		}
		return out;
	}

	static Tier pick(Map<String, Tier> all, String mode, boolean retired) {
		if (!mode.isEmpty()) {
			Tier t = all.get(mode);
			return t != null && (retired || !t.retired) ? t : null;
		}
		Tier best = null;
		for (Tier t : all.values()) if ((retired || !t.retired) && (best == null || t.order() < best.order())) best = t;
		return best;
	}

	private static void ask(UUID id) {
		if (id.version() != 4 || System.nanoTime() < pause || ASKED.size() > 2000 || !ASKED.add(id)) return; // only real accounts have version 4
		POOL.submit(() -> {
			try {
				var r = HTTP.send(HttpRequest.newBuilder(URI.create("https://subtiers.net/api/v2/profile/" + id.toString().replace("-", ""))).timeout(Duration.ofSeconds(10)).header("User-Agent", "atomic-client/0.1.0").build(), HttpResponse.BodyHandlers.ofString());
				if (r.statusCode() == 200) KNOWN.put(id, read(r.body()));
				else if (r.statusCode() != 404) { // busy: try this player again later
					ASKED.remove(id);
					pause = System.nanoTime() + 60_000_000_000L;
				}
				Thread.sleep(150);
			} catch (java.io.IOException | RuntimeException e) {
				ASKED.remove(id);
				pause = System.nanoTime() + 60_000_000_000L;
				FgfClient.LOG.info("The tier list does not answer: {}", e.toString());
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		});
	}

	static Component mark(UUID id, Component c, boolean overHead) {
		if (self == null || !self.on() || !(overHead ? self.head : self.list).v || !Permission.TIERS.granted()) return c;
		if (!self.own.v && id.equals(Minecraft.getInstance().getUser().getProfileId())) return c;
		var all = KNOWN.get(id);
		if (all == null) {
			ask(id);
			return c;
		}
		Tier t = pick(all, MODES[self.mode.v], self.retired.v);
		if (t == null) return c;
		String s = t.text() + (self.name.v ? " " + t.mode.replace('_', ' ') : "");
		var tag = Component.literal(self.place.v == 0 ? s + " " : " " + s).withStyle(Style.EMPTY.withColor(self.one.v ? self.color.v & 0xFFFFFF : COLORS[t.tier]));
		return self.place.v == 0 ? Component.empty().append(tag).append(c) : Component.empty().append(c).append(tag);
	}

	/** Every tier of a player for the card in the chat, empty while unknown or not allowed. */
	public static java.util.List<String> all(UUID id) {
		if (self == null || !self.on() || !Permission.TIERS.granted()) return java.util.List.of();
		var all = KNOWN.get(id);
		if (all == null) {
			ask(id);
			return java.util.List.of();
		}
		return all.values().stream().sorted(java.util.Comparator.comparingInt(Tier::order)).map(t -> t.mode.replace('_', ' ') + "  " + t.text()).toList();
	}

	/** Only for tests. */
	public static void put(UUID id, String json) {
		ASKED.add(id);
		KNOWN.put(id, read(json));
	}
}
