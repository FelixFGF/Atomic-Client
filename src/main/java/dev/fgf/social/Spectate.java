package dev.fgf.social;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.fgf.core.Config;
import dev.fgf.core.T;
import dev.fgf.menu.Servers;
import dev.fgf.ui.Toasts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * "Spectate" at a friend on a big public server: join the server, and type the commands that server offers for watching a player,
 * once, the same ones the player is shown before. The server decides: where players may not do it, it says so and nothing happens.
 */
public final class Spectate {
	/** Commands of a server in config.json under "spectate": {"host.of.server": ["/command {name}"]}, "*" for all others. */
	static final List<String> DEFAULT = List.of("/spectate {name}");
	private static final int MAX_COMMANDS = 4;
	private static Job job;

	private static final class Job {
		final String host, name;
		final java.util.UUID friend;
		final List<String> commands;
		final long armed = System.nanoTime();
		int first;

		Job(String host, String name, java.util.UUID friend, List<String> commands) {
			this.friend = friend;
			this.host = host;
			this.name = name;
			this.commands = commands;
		}
	}

	private static int since;

	private Spectate() {
	}

	/** The commands for this address, as they stand after checks: each starts with "/", is short, and has no other placeholder. */
	static List<String> recipe(String address) {
		String host = Config.host(address);
		List<String> found = null;
		if (Config.global.has("spectate") && Config.global.get("spectate").isJsonObject()) {
			JsonObject all = Config.global.getAsJsonObject("spectate");
			for (var e : all.entrySet()) {
				String k = e.getKey().toLowerCase(java.util.Locale.ROOT);
				if (!k.equals("*") && (host.equals(k) || host.endsWith("." + k))) found = clean(e.getValue());
			}
			if (found == null && all.has("*")) found = clean(all.get("*"));
		}
		return found == null || found.isEmpty() ? DEFAULT : found;
	}

	private static List<String> clean(JsonElement e) {
		var out = new ArrayList<String>();
		if (!e.isJsonArray()) return out;
		for (JsonElement c : (JsonArray) e) {
			if (!c.isJsonPrimitive() || out.size() >= MAX_COMMANDS) continue;
			String s = c.getAsString().strip();
			if (s.length() > 1 && s.length() <= 100 && s.startsWith("/") && s.chars().noneMatch(ch -> ch < 32) && s.replace("{name}", "").indexOf('{') < 0) out.add(s);
		}
		return out;
	}

	static String command(String template, String name) {
		return template.replace("{name}", name);
	}

	/** True if the button belongs here: a friend on a big public server. */
	public static boolean offer(Relay.Friend f) {
		return f.name().matches("\\w{1,16}") && Bigs.big(f.server());
	}

	/** One click: join and watch. The loading picture stays until the commands are out, so it feels like one jump. */
	public static void start(Relay.Friend f) {
		job = new Job(Config.host(f.server()), f.name(), f.id(), recipe(f.server()));
		since = 0;
		Servers.join(new net.minecraft.client.gui.screens.TitleScreen(), new ServerData(T.t("Spectating") + " " + f.name(), f.server(), ServerData.Type.OTHER));
	}

	/** Hides the arrival behind the loading picture. Drawn with the HUD. True while it does. */
	public static boolean cover(net.minecraft.client.gui.GuiGraphics g) {
		if (job == null) return false;
		dev.fgf.menu.Loading.draw(g, Component.literal(T.t("Spectating") + " " + job.name), -1);
		return true;
	}

	/** Every tick: waits for the world and for the friend to show in the player list, then types. */
	static void tick() {
		if (job == null) return;
		var mc = Minecraft.getInstance();
		if (System.nanoTime() - job.armed > 120_000_000_000L) {
			job = null;
			return;
		}
		if (mc.player == null || mc.getConnection() == null) return; // still on the way in
		var server = mc.getCurrentServer();
		if (server == null || !Config.host(server.ip).equals(job.host)) {
			job = null; // another place: it is not ours any more
			return;
		}
		int ticks = ++since;
		if (ticks < 20) return; // a moment, or the server is not listening yet
		// on a big network the friend is often in another lobby and not in the list: after a while the command goes out anyway, the server answers
		if (ticks < 80 && job.first == 0 && mc.getConnection().getPlayerInfo(job.name) == null) return;
		if (job.first == 0) job.first = ticks;
		int step = (ticks - job.first) / 40, left = (ticks - job.first) % 40;
		if (left != 0) return;
		if (step >= job.commands.size()) { // one step later: the server has moved the player, the picture may open
			Toasts.info(T.t("Sent") + ": " + String.join("  ", job.commands.stream().map(c -> command(c, job.name)).toList()));
			job = null;
			return;
		}
		if (step == 0) Relay.came(job.friend, "watch");
		mc.getConnection().sendCommand(command(job.commands.get(step), job.name).substring(1));
	}
}
