package dev.fgf.social;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.fgf.core.Config;
import dev.fgf.core.T;
import dev.fgf.menu.Servers;
import dev.fgf.ui.Toasts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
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

	/** The question before anything is sent. */
	public static void ask(Relay.Friend f) {
		var mc = Minecraft.getInstance();
		var back = mc.screen;
		List<String> list = recipe(f.server());
		var shown = new StringBuilder();
		for (String c : list) shown.append('\n').append(command(c, f.name()));
		mc.setScreen(new ConfirmScreen(yes -> {
			mc.setScreen(back);
			if (yes) start(f, list);
		}, Component.literal(T.t("Watch") + " " + f.name() + "?"),
				Component.literal(T.t("Joins") + " " + f.server() + ". " + T.t("Then these commands are sent once, nothing else:") + shown + "\n" + T.t("Whether you may watch is up to the server.")),
				Component.literal(T.t("Spectate")), Component.literal(T.t("Cancel"))));
	}

	private static void start(Relay.Friend f, List<String> list) {
		job = new Job(Config.host(f.server()), f.name(), f.id(), list);
		since = 0;
		Servers.join(new net.minecraft.client.gui.screens.TitleScreen(), new ServerData(f.server(), f.server(), ServerData.Type.OTHER));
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
		if (ticks < 100) return; // a server has its own welcome first
		// on a big network the friend is often in another lobby and not in the list: after a while the command goes out anyway, the server answers
		if (ticks < 200 && mc.getConnection().getPlayerInfo(job.name) == null) return;
		if (job.first == 0) job.first = ticks;
		int step = (ticks - job.first) / 40, left = (ticks - job.first) % 40;
		if (left != 0) return;
		if (step >= job.commands.size()) {
			Toasts.info(T.t("Sent") + ": " + String.join("  ", job.commands.stream().map(c -> command(c, job.name)).toList()));
			job = null;
			return;
		}
		if (step == 0) Relay.came(job.friend, "watch");
		mc.getConnection().sendCommand(command(job.commands.get(step), job.name).substring(1));
	}
}
