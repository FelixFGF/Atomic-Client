package dev.fgf.social;

import dev.fgf.FgfClient;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Permission;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import dev.fgf.ui.Toasts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.HttpUtil;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Opens the own single player world for friends. The game itself is the server, as with "Open to LAN", but it listens only on
 * this PC and friends come in through a {@link Tunnel}. Accounts are checked by Mojang as on any server, and only invited ones get in.
 */
public final class Host extends Module {
	public static Host module;
	/** Accounts that may join this world until it is closed. */
	private static final Set<UUID> ALLOWED = ConcurrentHashMap.newKeySet();
	private static volatile Set<UUID> friends = Set.of();
	private static volatile IntegratedServer open;
	private static int port, ticks;
	/** True only while the world is being opened by this class. */
	public static boolean opening;
	private static UUID wanted;
	private static String visited = "";
	private static UUID visitedId;
	private static long wantedUntil;

	private final Setting.Choice who = choice("who", "Who may join", 0, "Invited friends", "All friends");
	private final Setting.Bool commands = bool("commands", "Guests may use commands", false);
	/** Only does something with the mod Simple Voice Chat on both sides. */
	final Setting.Bool voice = bool("voice", "Voice chat for guests", true);
	final Setting.Choice slots = choice("slots", "Players at most", 6, "2", "3", "4", "5", "6", "7", "8");
	final Setting.Choice mode = choice("mode", "Game mode of guests", 0, "As the world", "Survival", "Creative", "Adventure", "Spectator");
	final Setting.Choice difficulty = choice("difficulty", "Difficulty", 0, "As the world", "Peaceful", "Easy", "Normal", "Hard");

	private static net.minecraft.world.level.GameType mode(IntegratedServer s) {
		return module.mode.v == 0 ? s.getWorldData().getGameType() : net.minecraft.world.level.GameType.byId(new int[]{0, 1, 2, 3}[module.mode.v - 1]);
	}

	/** Takes the settings over, for a world that is already open. */
	static void apply() {
		if (open != null && !module.voice.v) closeVoice();
		else if (open != null && VOICE.isEmpty()) ALLOWED.forEach(Host::offerVoice); // switched on again: guests who are already here
		IntegratedServer s = open != null ? open : Minecraft.getInstance().getSingleplayerServer();
		if (s == null || open == null) return;
		s.execute(() -> {
			if (module.difficulty.v > 0) s.setDifficulty(net.minecraft.world.Difficulty.byId(module.difficulty.v - 1), true);
			s.getPlayerList().setAllowCommandsForAllPlayers(module.commands.v);
			if (module.mode.v > 0) for (var p : s.getPlayerList().getPlayers()) if (!s.isSingleplayerOwner(p.nameAndId())) p.setGameMode(mode(s));
		});
	}

	Setting.Choice who() {
		return who;
	}

	Setting.Bool commands() {
		return commands;
	}

	public Host() {
		super("world_host", "World hosting", Category.SOCIAL, Cost.LOW, Risk.SAFE, true, "Opens your single player world for friends, also without a public address. It runs on this PC and ends when you leave the world.");
		module = this;
		// the game has /op and /deop only for dedicated servers
		net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> {
			if (environment != net.minecraft.commands.Commands.CommandSelection.INTEGRATED) return;
			// for the owner of the world only: guests with commands or OP must not hand out OP
			var vanilla = new com.mojang.brigadier.CommandDispatcher<net.minecraft.commands.CommandSourceStack>();
			net.minecraft.server.commands.OpCommand.register(vanilla);
			net.minecraft.server.commands.DeOpCommands.register(vanilla);
			for (var command : vanilla.getRoot().getChildren()) {
				var own = net.minecraft.commands.Commands.literal(command.getName())
						.requires(src -> src.getPlayer() != null && src.getServer().isSingleplayerOwner(src.getPlayer().nameAndId()));
				command.getChildren().forEach(own::then);
				dispatcher.register(own);
			}
		});
		net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			if (server == open && mode.v > 0 && !server.isSingleplayerOwner(handler.player.nameAndId())) handler.player.setGameMode(mode((IntegratedServer) server));
		});
		// leaving the world: take the OP back while the server still runs, ops.json outlives it
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			if (server != open) return;
			OPS.forEach(server.getPlayerList()::deop);
			for (var p : server.getPlayerList().getPlayers()) if (!server.isSingleplayerOwner(p.nameAndId())) server.getPlayerList().deop(p.nameAndId());
			OPS.clear();
			KICKED.clear();
			ALLOWED.clear();
			open = null;
			waiting = null;
		});
	}

	public static boolean active() {
		return open != null;
	}

	public static boolean possible() {
		return Minecraft.getInstance().getSingleplayerServer() != null;
	}

	public static void start() {
		var mc = Minecraft.getInstance();
		IntegratedServer s = mc.getSingleplayerServer();
		if (s == null || active() || !module.on() || !Permission.HOST.granted()) return;
		if (s.isPublished()) port = s.getPort();
		else {
			port = HttpUtil.getAvailablePort();
			opening = true;
			try {
				if (!s.publishServer(mode(s), module.commands.v, port)) {
					Toasts.bad(T.t("The world could not be opened"));
					return;
				}
			} finally {
				opening = false;
			}
		}
		ALLOWED.clear();
		open = s;
		apply();
		Toasts.good(T.t("Your world is open for friends"));
		if (waiting != null) {
			invite(waiting);
			Toasts.info(T.t("Invitation sent"));
			waiting = null;
		}
	}

	/** Nobody can join any more and guests are sent away. */
	public static void stop() {
		IntegratedServer s = open;
		if (s == null) return;
		open = null;
		closeVoice();
		ALLOWED.clear();
		KICKED.clear();
		Relay.REQUESTS.removeIf(r -> r.kind().equals("knock"));
		if (s == Minecraft.getInstance().getSingleplayerServer()) s.execute(() -> {
			OPS.forEach(s.getPlayerList()::deop);
			OPS.clear();
			for (var p : java.util.List.copyOf(s.getPlayerList().getPlayers())) if (!s.isSingleplayerOwner(p.nameAndId())) {
				s.getPlayerList().deop(p.nameAndId()); // also OP given with /op
				p.connection.disconnect(Component.literal(T.t("The world was closed")));
			}
		});
	}

	@Override
	public void tick() {
		if (++ticks % 20 != 0) return;
		friends = Set.copyOf(Relay.FRIENDS.keySet());
		if (open != null && (open != Minecraft.getInstance().getSingleplayerServer() || !Permission.HOST.granted())) stop();
	}

	@Override
	protected void onToggle(boolean on) {
		if (!on) stop();
	}

	/** Called by the server for every login. Null lets the account in. */
	public static Component refuse(UUID id, String name) {
		IntegratedServer s = open;
		if (s != null && s.getPlayerList().getPlayerCount() >= module.slots.v + 2) return Component.literal(T.t("This world is full."));
		if (s == null) return null; // a plain LAN world is not ours to guard
		if (ALLOWED.contains(id) || module.who.v == 1 && friends.contains(id) && !KICKED.contains(id)) return null;
		FgfClient.LOG.info("{} was not invited and stays outside", name);
		return Component.literal(T.t("Only invited friends can join this world."));
	}

	/** Guests who got OP while the world was open, taken back when it closes (ops.json outlives the world). */
	private static final Set<net.minecraft.server.players.NameAndId> OPS = ConcurrentHashMap.newKeySet();

	static void op(net.minecraft.server.players.NameAndId who, boolean on) {
		IntegratedServer s = open;
		if (s == null) return;
		if (on) OPS.add(who);
		s.execute(() -> {
			if (on) s.getPlayerList().op(who);
			else s.getPlayerList().deop(who);
		});
	}

	/** Sent away by the host, stays out until the world closes or the host invites again. */
	private static final Set<UUID> KICKED = ConcurrentHashMap.newKeySet();

	static void kick(net.minecraft.server.level.ServerPlayer p) {
		IntegratedServer s = open;
		if (s == null) return;
		KICKED.add(p.getUUID());
		ALLOWED.remove(p.getUUID());
		s.execute(() -> p.connection.disconnect(Component.literal(T.t("The host removed you"))));
	}

	/** "/kick name" typed by the host in the own open world: the guest goes out and stays out until invited again. */
	public static boolean kickCommand(String command) {
		IntegratedServer s = open;
		if (s == null) return false;
		String[] p = command.strip().split("\\s+", 3);
		if (p.length < 2 || !p[0].equalsIgnoreCase("kick")) return false;
		var who = s.getPlayerList().getPlayerByName(p[1]);
		if (who == null || s.isSingleplayerOwner(who.nameAndId())) return false; // the game answers by itself
		kick(who);
		Toasts.info(who.nameAndId().name() + " " + T.t("was sent out"));
		return true;
	}

	/** True while the game is in the world of a friend. */
	public static boolean visiting(ServerData s) {
		return s != null && s.ip.equals(visited);
	}

	/** The friend whose world this is, null if it is not one. */
	public static UUID visitedHost(ServerData s) {
		return visiting(s) ? visitedId : null;
	}

	/** Who gets an invitation as soon as the world is open. */
	private static UUID waiting;

	/** "Invite" in the friends list, in an own world: opens it, invites, and nothing else has to be pressed. */
	public static void openFor(UUID friend) {
		if (active()) {
			invite(friend);
			Toasts.info(T.t("Invitation sent"));
			return;
		}
		waiting = friend;
		if (!Permission.HOST.granted()) return; // the page that opens asks first, then the button there invites
		if (!module.on()) module.setEnabled(true);
		start();
	}

	public static void invite(UUID friend) {
		if (!active()) return;
		KICKED.remove(friend);
		ALLOWED.add(friend);
		var s = open;
		String name = s == null ? "" : s.getWorldData().getLevelName().replaceAll("[\\p{Cntrl}§]", "");
		if (name.length() > 40) name = name.substring(0, 40);
		Relay.module.send("NOTE", friend, "world", name);
		Chats.invited(friend, true, "world", name);
	}

	// ---- through the relay ----

	/** Guest: asks to come in. */
	public static void knock(UUID host) {
		wanted = host;
		wantedUntil = System.nanoTime() + 120_000_000_000L;
		Relay.module.send("NOTE", host, "knock", "");
		Toasts.info(T.t("Asking the host"));
	}

	/** Host: a friend asks to come in. */
	static void knocked(UUID id, String name) {
		if (!active() && (!possible() || !module.on())) return;
		if (KICKED.contains(id)) return;
		if (active() && ALLOWED.contains(id) || active() && module.who.v > 0) letIn(id);
		else Relay.ask(new Relay.Request("knock", id, name, ""));
	}

	static void letIn(UUID id) {
		if (!active()) { // the yes of the player also opens the world
			if (!Permission.HOST.granted()) Permission.HOST.set(true);
			start();
		}
		if (!active()) return;
		ALLOWED.add(id);
		Relay.module.send("LINK", id, "world");
		offerVoice(id);
	}

	private static void offerVoice(UUID id) {
		int p = module.voice.v ? voicePort() : 0;
		if (p > 0) Relay.module.send("LINK", id, "voice:" + p);
	}

	// ---- voice chat of the mod Simple Voice Chat ----

	private static final Set<java.net.DatagramSocket> VOICE = ConcurrentHashMap.newKeySet();
	/** True while this game is on the way into or inside the world of a friend. */
	private static volatile boolean inVisit;

	private static int testPort, testShift;

	/** Only for the tests, which run without the voice mod and with both games on one PC. */
	public static void testVoice(int serverPort, int guestShift) {
		testPort = serverPort;
		testShift = guestShift;
	}

	public static boolean voiceMod() {
		return testPort > 0 || testShift > 0 || net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("voicechat");
	}

	/** The local port of the voice server of the own world, 0 if there is none. Asked by name: the mod is not part of this client. */
	private static int voicePort() {
		if (testPort > 0) return testPort;
		if (!voiceMod()) return 0;
		try {
			Object events = Class.forName("de.maxhenkel.voicechat.Voicechat").getField("SERVER").get(null);
			Object server = events.getClass().getMethod("getServer").invoke(events);
			return server == null ? 0 : (int) server.getClass().getMethod("getPort").invoke(server);
		} catch (ReflectiveOperationException | RuntimeException e) {
			FgfClient.LOG.warn("Voice chat port not found: {}", e.toString());
			return 0;
		}
	}

	private static void closeVoice() {
		VOICE.forEach(java.net.DatagramSocket::close);
		VOICE.clear();
	}

	/** Both sides: the second line, only for voice. The host says in it which local port the guest has to listen on. */
	static void voiceLinked(Tunnel.End end, UUID peer, int asked) {
		var loop = InetAddress.getLoopbackAddress();
		java.net.DatagramSocket udp = null;
		try {
			if (end.first()) {
				int p = voicePort();
				if (!active() || !module.voice.v || !ALLOWED.contains(peer) || p <= 0) return;
				udp = new java.net.DatagramSocket(new java.net.InetSocketAddress(loop, 0));
				udp.connect(loop, p);
			} else {
				if (!inVisit || !peer.equals(visitedId) || !voiceMod() || asked < 1024 || asked > 65535) return;
				udp = new java.net.DatagramSocket(new java.net.InetSocketAddress(loop, asked + testShift));
			}
		} catch (IOException e) {
			FgfClient.LOG.warn("Voice chat not connected: {}", e.getMessage());
			if (udp != null) udp.close();
			return;
		}
		var socket = udp;
		VOICE.add(socket);
		Thread.ofPlatform().daemon().name("fgf voice line").start(() -> {
			try {
				Tunnel.voice(end, socket);
			} catch (IOException e) {
				FgfClient.LOG.warn("Voice chat line: {}", e.getMessage());
			} finally {
				VOICE.remove(socket);
			}
		});
	}

	/** Both sides: the relay has a line ready. */
	static void linked(Tunnel.End end, UUID peer, String name) {
		if (end.first()) {
			if (!active()) return;
			Toasts.show("social", name + " " + T.t("is joining you"), dev.fgf.ui.Theme.accent);
			int p = port;
			Thread.ofPlatform().daemon().name("fgf guest").start(() -> {
				try {
					Tunnel.bridge(end, new Socket(InetAddress.getLoopbackAddress(), p));
				} catch (IOException e) {
					FgfClient.LOG.warn("Guest not connected: {}", e.getMessage());
				}
			});
			return;
		}
		if (!peer.equals(wanted) || System.nanoTime() > wantedUntil) return; // nobody can pull this player into a world
		wanted = null;
		try {
			ServerSocket door = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
			door.setSoTimeout(18_000); // the relay waits 20 s for both ends
			Thread.ofPlatform().daemon().name("fgf host").start(() -> {
				try (door) {
					Tunnel.bridge(end, door.accept());
				} catch (IOException e) {
					FgfClient.LOG.warn("World of the friend not reached: {}", e.getMessage());
				} finally {
					inVisit = false;
					closeVoice();
				}
			});
			visited = "127.0.0.1:" + door.getLocalPort();
			visitedId = peer;
			inVisit = true;
			dev.fgf.menu.Servers.join(new dev.fgf.menu.MenuScreen(), new ServerData(T.t("World of") + " " + name, visited, ServerData.Type.OTHER));
		} catch (IOException e) {
			Toasts.bad(T.t("This did not work"));
		}
	}
}
