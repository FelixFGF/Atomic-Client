package dev.fgf.social;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.fgf.FgfClient;
import dev.fgf.audio.Music;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Permission;
import dev.fgf.core.Setting;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Rich Presence over the official local pipe of the Discord app. No login, no token, nothing is changed in Discord. */
public final class Discord extends Module implements dev.fgf.ui.OverlayScreen.Custom {
	@Override
	public boolean shows() {
		return false;
	}

	public static Discord module;
	public static volatile String state = "Off";
	/** Public number of the Atomic Client application, its name is what Discord shows. */
	private static final String ATOMIC = "1585847902922735679";
	private static final String DOWNLOAD = "https://modrinth.com/project/atomic-client";
	/** The blue icon by its address. The picture stored at Discord under the name "atomic" is still the old violet one. */
	static final String ICON = "https://atomic-relay.felixfgf-live.workers.dev/icon.png";
	/** New for every start of the game, so old invitations end. */
	private final String party = UUID.randomUUID().toString();
	private final Setting.Bool server = bool("server", "Show the server address (friends can join through Discord)", false), song = bool("song", "Show the song", true);
	private final long start = System.currentTimeMillis() / 1000;
	private volatile String wanted = "";
	private volatile Thread thread;
	private int ticks;

	public Discord() {
		super("discord", "Discord Rich Presence", Category.SOCIAL, Cost.NONE, Risk.SAFE, true, "Shows Atomic Client in your Discord profile. Works without signing in, the Discord app only has to run.");
		module = this;
	}

	@Override
	public void tick() {
		if (++ticks % 40 != 0) return;
		if (!Permission.DISCORD.granted()) {
			stop();
			state = "Not allowed";
			return;
		}
		var mc = Minecraft.getInstance();
		JsonObject a = new JsonObject(), times = new JsonObject();
		a.addProperty("details", mc.level == null ? "In the menu" : mc.getSingleplayerServer() != null ? "Singleplayer" : server.v && mc.getCurrentServer() != null && !Relay.shown(mc.getCurrentServer().ip).isEmpty() ? "On " + mc.getCurrentServer().ip : "Multiplayer");
		String playing = song.v && Music.playing() ? "♪ " + Music.title() + " - " + Music.artist() : "";
		times.addProperty("start", start);
		a.add("timestamps", times);
		JsonObject pictures = new JsonObject();
		pictures.addProperty("large_image", ICON);
		pictures.addProperty("large_text", "Atomic Client for Minecraft " + net.minecraft.SharedConstants.getCurrentVersion().name());
		a.add("assets", pictures);
		String secret = secret();
		// with an invitation Discord uses the second line for the group, so server and song share the first one
		if (!playing.isEmpty()) a.addProperty(secret.isEmpty() ? "state" : "details", cut(secret.isEmpty() ? playing : a.get("details").getAsString() + " · " + playing));
		if (!secret.isEmpty()) { // Discord shows either the invitation or a button
			JsonObject group = new JsonObject(), secrets = new JsonObject();
			var size = new com.google.gson.JsonArray();
			int here = mc.getConnection() == null ? 1 : Math.max(1, mc.getConnection().getOnlinePlayers().size());
			size.add(here);
			size.add(Math.max(here + 1, Host.possible() ? 8 : 100));
			group.addProperty("id", party + (Host.possible() ? "w" : "s"));
			group.add("size", size);
			secrets.addProperty("join", secret);
			// Discord allows no link buttons next to an invitation: the picture and the first line lead to the download instead
			pictures.addProperty("large_url", DOWNLOAD);
			pictures.addProperty("large_text", "Download Atomic Client");
			a.addProperty("details_url", DOWNLOAD);
			a.add("party", group);
			a.add("secrets", secrets);
		} else {
			JsonObject b = new JsonObject();
			b.addProperty("label", "Download Atomic Client");
			b.addProperty("url", DOWNLOAD);
			var buttons = new com.google.gson.JsonArray();
			buttons.add(b);
			a.add("buttons", buttons);
		}
		wanted = a.toString();
		if (thread == null) {
			Thread t = new Thread(this::run, "Atomic Discord");
			t.setDaemon(true);
			thread = t;
			t.start();
		}
	}

	/** What a guest gets after a click on Join. It opens no door by itself: worlds let in confirmed friends only. */
	private String secret() {
		var mc = Minecraft.getInstance();
		if (mc.level == null) return "";
		if (Host.possible()) return Relay.connected() && Host.module.on() ? "world|" + mc.getUser().getProfileId() + "|" + mc.getUser().getName() : "";
		var s = mc.getCurrentServer();
		return s == null || !server.v || s.isLan() || Host.visiting(s) || Relay.shown(s.ip).isEmpty() ? "" : "server|" + s.ip;
	}

	/** What can be done right now, in plain words. */
	private String hint() {
		var mc = Minecraft.getInstance();
		if (!on()) return "Switched off";
		if (!Permission.DISCORD.granted()) return "Allow Discord first, then your status appears.";
		if (!"Connected".equals(state)) return state;
		if (mc.level == null) return "Join a world or a server, then you can invite from Discord.";
		if (!secret().isEmpty()) return "Ready. In Discord, click the plus next to the message field and choose Atomic Client. Your friend needs Discord and Atomic Client running.";
		return Host.possible() ? "Your friends come in through Atomic friends. Allow it and wait until it is connected." : server.v ? "This address is a bare IP or a private network, so it is not shared." : "Switch on the server address, then you can invite friends to this server.";
	}

	@Override
	public float inspect(dev.fgf.ui.Ui u, float x, float y, float w) {
		float h = 8;
		if (!Permission.DISCORD.granted() && u.button("discord-allow", dev.fgf.core.T.t("Allow"), x, y + h, 90, 22, true)) Permission.DISCORD.set(true);
		if (!Permission.DISCORD.granted()) h += 30;
		return h + u.wrap(dev.fgf.ui.SdfFont.TEXT, dev.fgf.core.T.t(hint()), x, y + h, 9, w, 13, dev.fgf.ui.Theme.TEXT) + 8;
	}

	/** Host of an invitation that was accepted before the friendship. */
	private static UUID waiting;
	private static long waitingUntil;

	/** The relay says that this friend is online. */
	static void met(UUID id) {
		if (!id.equals(waiting) || System.nanoTime() > waitingUntil || !Relay.FRIENDS.containsKey(id)) return;
		waiting = null;
		Minecraft.getInstance().execute(() -> Host.knock(id));
	}

	/** kind, then account and name of a world or the address of a server. Null: not from this client. */
	static String[] read(String secret) {
		String[] a = secret.split("\\|", -1);
		if (a.length == 3 && a[0].equals("world") && a[1].matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}") && a[2].matches("\\w{2,16}")) return a;
		return a.length == 2 && a[0].equals("server") && a[1].matches("[A-Za-z0-9.-]{3,100}(:\\d{1,5})?") ? a : null;
	}

	/** The player clicked Join in Discord. The words come from somebody else, so nothing starts without another click here. */
	private static void join(String secret) {
		String[] a = read(secret);
		if (a == null) return;
		if (a[0].equals("server")) {
			if (!Relay.shown(a[1]).isEmpty()) Relay.ask(new Relay.Request("server", new UUID(0, 0), "Discord", a[1]));
			return;
		}
		UUID host = UUID.fromString(a[1]);
		if (!Relay.connected()) dev.fgf.ui.Toasts.bad(dev.fgf.core.T.t("Allow Atomic friends first to join the world of a friend"));
		else if (Relay.FRIENDS.containsKey(host)) Host.knock(host);
		else {
			waiting = host;
			waitingUntil = System.nanoTime() + 180_000_000_000L;
			Relay.request(a[2]);
			dev.fgf.ui.Toasts.info(dev.fgf.core.T.t("Worlds are for friends. As soon as your request is accepted, you go in."));
		}
	}

	private static String cut(String s) {
		return s.length() > 120 ? s.substring(0, 120) : s;
	}

	private void stop() {
		Thread t = thread;
		thread = null;
		if (t != null) t.interrupt();
	}

	@Override
	protected void onToggle(boolean on) {
		if (on) return;
		stop();
		state = "Off";
	}

	private void run() {
		Thread me = Thread.currentThread();
		while (thread == me) {
			boolean met = false;
			for (int i = 0; i < 10 && !met && thread == me; i++) {
				try (RandomAccessFile pipe = new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + i, "rw")) {
					met = true;
					talk(pipe, me);
				} catch (IOException e) {
					// this pipe does not exist or Discord closed it
				} catch (InterruptedException e) {
					return;
				}
			}
			if (thread == me && !met) state = "The Discord app is not running";
			try {
				Thread.sleep(20_000);
			} catch (InterruptedException e) {
				return;
			}
		}
	}

	private void talk(RandomAccessFile pipe, Thread me) throws IOException, InterruptedException {
		JsonObject hello = new JsonObject();
		hello.addProperty("v", 1);
		hello.addProperty("client_id", ATOMIC);
		JsonObject answer = ask(pipe, 0, hello);
		if (!answer.has("evt") || !"READY".equals(answer.get("evt").getAsString())) {
			state = "Discord does not know this application ID";
			return;
		}
		state = "Connected";
		JsonObject listen = new JsonObject();
		listen.addProperty("cmd", "SUBSCRIBE");
		listen.addProperty("evt", "ACTIVITY_JOIN");
		listen.add("args", new JsonObject());
		listen.addProperty("nonce", UUID.randomUUID().toString());
		JsonObject heard = ask(pipe, 1, listen);
		if (heard.has("evt") && heard.get("evt").isJsonPrimitive() && "ERROR".equals(heard.get("evt").getAsString())) FgfClient.LOG.warn("Discord does not pass on invitations: {}", heard.get("data"));
		var waiting = new java.io.FileInputStream(pipe.getFD()); // only asked how much is there, reading would block the pipe
		String sent = null;
		long next = 0;
		while (thread == me) {
			String now = wanted;
			while (waiting.available() >= 8) event(read(pipe));
			if (!now.equals(sent) && System.nanoTime() >= next) { // Discord takes about one change per 15 s and keeps the newest
				next = System.nanoTime() + 5_000_000_000L;
				set(pipe, JsonParser.parseString(now).getAsJsonObject());
				sent = now;
			}
			Thread.sleep(500);
		}
		set(pipe, null);
	}

	private static void set(RandomAccessFile pipe, JsonObject activity) throws IOException {
		JsonObject args = new JsonObject(), o = new JsonObject();
		args.addProperty("pid", ProcessHandle.current().pid());
		if (activity != null) args.add("activity", activity);
		o.addProperty("cmd", "SET_ACTIVITY");
		o.add("args", args);
		o.addProperty("nonce", UUID.randomUUID().toString());
		JsonObject r = ask(pipe, 1, o);
		if (r.has("evt") && r.get("evt").isJsonPrimitive() && "ERROR".equals(r.get("evt").getAsString())) FgfClient.LOG.warn("Discord refused the status: {}", r.get("data"));
		else if (activity != null) FgfClient.LOG.debug("Discord shows the picture {}", r.has("data") && r.get("data") instanceof JsonObject d && d.get("assets") instanceof JsonObject a ? a.get("large_image") : null);
	}

	/** Package-visible frame format: op, length, JSON, all little endian. */
	static byte[] frame(int op, String json) {
		byte[] b = json.getBytes(StandardCharsets.UTF_8);
		return ByteBuffer.allocate(8 + b.length).order(ByteOrder.LITTLE_ENDIAN).putInt(op).putInt(b.length).put(b).array();
	}

	private static JsonObject ask(RandomAccessFile pipe, int op, JsonObject o) throws IOException {
		pipe.write(frame(op, o.toString()));
		String nonce = o.has("nonce") ? o.get("nonce").getAsString() : null;
		while (true) {
			JsonObject r = read(pipe);
			// something may happen in Discord between question and answer
			if (nonce == null || r.has("nonce") && r.get("nonce").isJsonPrimitive() && nonce.equals(r.get("nonce").getAsString())) return r;
			event(r);
		}
	}

	private static void event(JsonObject o) {
		if (!o.has("evt") || !o.get("evt").isJsonPrimitive() || !"ACTIVITY_JOIN".equals(o.get("evt").getAsString()) || !o.has("data") || !o.get("data").isJsonObject()) return;
		String secret = dev.fgf.core.Config.string(o.getAsJsonObject("data"), "secret", "");
		FgfClient.LOG.info("Discord: an invitation was accepted");
		Minecraft.getInstance().execute(() -> join(secret));
	}

	private static JsonObject read(RandomAccessFile pipe) throws IOException {
		byte[] head = new byte[8];
		pipe.readFully(head);
		ByteBuffer b = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN);
		b.getInt();
		int n = b.getInt();
		if (n < 0 || n > 1 << 20) throw new IOException("size");
		byte[] data = new byte[n];
		pipe.readFully(data);
		try {
			return JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (RuntimeException e) {
			throw new IOException(e);
		}
	}
}
