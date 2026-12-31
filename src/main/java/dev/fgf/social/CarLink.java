package dev.fgf.social;

import dev.fgf.cars.Cars;
import net.minecraft.client.Minecraft;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Cars of the players in the same world, over the relay: the own ones ten times a second while something moves, the others as they come in.
 * Cars exist in own worlds and in worlds of friends who allow them, so nothing is shown anywhere else.
 */
final class CarLink {
	/** The last word of a player about the own cars. */
	private record Heard(String where, List<String> texts) {
	}

	private static final Map<UUID, Heard> HEARD = new HashMap<>();
	/** What the host told the guests, and what the host told us. */
	private static final Map<UUID, Boolean> TOLD = new HashMap<>(), ANSWER = new HashMap<>();
	private static String sent = "", stand = "";
	private static int ticks;

	private CarLink() {
	}

	private static String where() {
		return Minecraft.getInstance().level.dimension().identifier().toString();
	}

	private static UUID host() {
		return Host.visitedHost(Minecraft.getInstance().getCurrentServer());
	}

	static void tick() {
		var mc = Minecraft.getInstance();
		Cars cars = Cars.module;
		if (cars == null) return;
		ticks++;
		if (mc.level == null || mc.player == null) {
			tell("none", List.of());
			TOLD.clear();
			stand = "";
			return;
		}
		UUID host = host();
		cars.invited(host != null && ANSWER.getOrDefault(host, false));
		if (ticks % 20 == 0) invite(mc, cars);
		HEARD.keySet().removeIf(id -> {
			boolean gone = !Relay.USERS.containsKey(id);
			if (gone) cars.forget(id);
			return gone;
		});
		String now = where() + Host.active() + cars.friendsMayDrive() + host + Cars.allowed();
		if (!now.equals(stand)) {
			stand = now;
			HEARD.keySet().forEach(CarLink::show);
		}
		if (ticks % 2 != 0) return;
		if (Relay.USERS.isEmpty()) sent = ""; // nobody here to see it, whoever comes gets everything
		else if (Relay.module.idle()) {
			List<String> own = Cars.allowed() && cars.on() ? cars.states() : List.of();
			tell(where(), own.subList(0, Math.min(8, own.size())));
		}
	}

	/** Only what changed. Without cars one short message, so the others take them away. */
	private static void tell(String where, List<String> texts) {
		String text = texts.isEmpty() ? "" : where + "\t" + String.join("\t", texts);
		if (text.equals(sent)) return;
		if (Relay.connected()) Relay.module.send("CAR", text.isEmpty() ? where : text);
		sent = text;
	}

	/** The host tells every friend in the world whether cars are allowed, and again when the switch changes. */
	private static void invite(Minecraft mc, Cars cars) {
		if (!Host.active() || mc.getSingleplayerServer() == null) {
			TOLD.clear();
			return;
		}
		TOLD.keySet().retainAll(Relay.USERS.keySet());
		for (UUID id : Relay.USERS.keySet()) {
			var f = Relay.FRIENDS.get(id);
			boolean may = cars.friendsMayDrive();
			if (f == null || !f.online() || Boolean.valueOf(may).equals(TOLD.put(id, may))) continue;
			Relay.module.send("NOTE", id, "cars", may ? "1" : "0");
		}
	}

	static void answer(UUID host, boolean may) {
		ANSWER.put(host, may);
	}

	/** CAR, id, dimension, one text for every car. */
	static void hear(String[] a) {
		UUID id = UUID.fromString(a[1]);
		HEARD.put(id, new Heard(a[2], List.of(a).subList(3, a.length)));
		show(id);
	}

	private static void show(UUID id) {
		var mc = Minecraft.getInstance();
		if (Cars.module == null || mc.level == null) return;
		Heard h = HEARD.get(id);
		UUID host = host();
		boolean may = Host.active() ? Cars.module.friendsMayDrive() : id.equals(host) || Cars.allowed() && host != null;
		if (may && !h.texts.isEmpty() && h.where.equals(where())) Cars.module.show(id, h.texts);
		else Cars.module.forget(id);
	}

	/** A new line to the relay: it knows nothing of the own cars yet. */
	static void reset() {
		sent = "";
		TOLD.clear();
	}
}
