package dev.fgf.social;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.server.network.EventLoopGroupHolder;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Big public servers: a name (no number address), not a rented home server, and at least {@link #MIN} players online.
 * Only on those can a friend be watched without an invitation.
 */
public final class Bigs {
	public static final int MIN = 100;
	/** Hosts of small private servers, by the end of the name. */
	private static final String[] HOMES = {"aternos.me", "aternos.org", "aternos.host", "minehut.gg", "minehut.com", "falix.gg", "ploudos.me", "playit.gg", "playit.cloud", "ngrok.io", "ngrok.app", "ngrok-free.app", "joinmc.link", "pebble.host", "bloom.host", "apexmc.co", "pylex.me", "sparkedhost.us", "nodecraft.gg", "mc-host24.de", "gameserver.mx", "serv.gs", "hosted.gg"};
	private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
		var t = new Thread(r, "Atomic server check");
		t.setDaemon(true);
		return t;
	});
	private static final ServerStatusPinger PINGER = new ServerStatusPinger();
	/** Players online by address, -1 while asked or unknown. */
	private static final Map<String, Integer> ONLINE = new HashMap<>();
	private static final Map<String, Long> ASKED = new HashMap<>();

	private Bigs() {
	}

	/** True once the server has answered with enough players. Asks once a minute, never blocks. Client thread. */
	public static boolean big(String address) {
		if (address.isEmpty() || address.equals("@") || !fit(address)) return false;
		long now = System.nanoTime();
		Long before = ASKED.get(address);
		if (before == null || now - before > 60_000_000_000L) {
			ASKED.put(address, now);
			ask(address);
		}
		return ONLINE.getOrDefault(address, -1) >= MIN;
	}

	/** Only names of public servers are asked: no number address, not the own PC, not the home network, not a rented home server. */
	static boolean fit(String address) {
		String host = address.strip().toLowerCase(java.util.Locale.ROOT);
		int colon = host.lastIndexOf(':');
		if (colon > 0 && host.indexOf(':') == colon) host = host.substring(0, colon);
		if (host.isEmpty() || host.equals("localhost") || host.endsWith(".local") || host.endsWith(".localhost") || host.endsWith(".internal") || host.indexOf('[') >= 0 || host.indexOf(':') >= 0) return false;
		for (String home : HOMES) if (host.equals(home) || host.endsWith("." + home)) return false;
		if (host.matches("[0-9.]+")) return false; // a number address is a private game
		return host.contains(".") && host.length() <= 253;
	}

	private static void ask(String address) {
		var mc = Minecraft.getInstance();
		var data = new ServerData(address, address, ServerData.Type.OTHER);
		POOL.execute(() -> {
			try {
				PINGER.pingServer(data, () -> {
				}, () -> mc.execute(() -> ONLINE.put(address, data.players == null ? -1 : data.players.online())),
						EventLoopGroupHolder.remote(mc.options.useNativeTransport()));
			} catch (Exception e) {
				mc.execute(() -> ONLINE.put(address, -1));
			}
		});
	}

	/** Closes the connections that have answered. Client thread, from the relay tick. */
	static void tick() {
		if (!ASKED.isEmpty()) PINGER.tick();
	}

	static void clear() {
		PINGER.removeAll();
		ASKED.clear();
		ONLINE.clear();
	}
}
