package dev.fgf.relay;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Exchanger;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Small WebSocket relay for Atomic Client. Keeps everything in memory and only while a user is connected: account id, name,
 * outfit text and status. Worlds and files of friends pass through a pipe without being stored. No chat, no log of users. Messages are lines of fields separated by tabs.
 *
 * <p>java -jar relay.jar [port] [bind address] [--no-login]. Default 25580 on 127.0.0.1. Put a TLS proxy in front of it
 * before it is reachable from outside. --no-login skips the Mojang check and is refused on any other address than loopback.
 */
public final class Relay implements AutoCloseable {
	private static final int MAX_USERS = 2000, MAX_MESSAGE = 16384, MAX_SEEN = 250, PER_SECOND = 60, ASKS = 8, FLOOD = 2000, MAX_PIPES = 500;
	private static final Set<String> NOTES = Set.of("world", "knock", "offer", "msg", "came");
	private static final Pattern NAME = Pattern.compile("\\w{2,16}");
	private final ServerSocket socket;
	private final boolean login;
	private final Map<UUID, User> users = new ConcurrentHashMap<>();
	/** One-time keys for a direct line between two friends. */
	private final Map<String, Line> lines = new ConcurrentHashMap<>();
	private final AtomicInteger pipes = new AtomicInteger();
	private static final String OWNER_NAME = "FelixFGF";
	private static final int OWNER = 9, MAX_RANKS = 1000;
	/** Things that belong to a rank, a higher rank may wear the things of the lower ones. Nothing else depends on ranks. */
	private static final Map<String, Integer> NEEDS = Map.of("Developer", OWNER, "Co-Creator", 4, "Idea bulb", 4, "Nucleus", 3, "Nucleus orbit", 3, "VIP", 2, "VIP crown", 2, "Supporter", 1, "Supporter spark", 1);
	/** Name in small letters to rank. shortcut: gone after a restart, the relay for Cloudflare keeps them. */
	private final Map<String, Rank> ranks = new ConcurrentHashMap<>();

	/** Accounts that connected since the start, for the number of players. shortcut: gone after a restart, the relay for Cloudflare keeps the number. */
	private final java.util.Set<UUID> met = ConcurrentHashMap.newKeySet();

	private void tellCount() {
		for (User u : users.values()) u.send("COUNT", users.size(), met.size());
	}

	private record Rank(String name, int rank) {
	}
	private final Map<InetAddress, Integer> waiting = new ConcurrentHashMap<>();
	private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
	private final SecureRandom random = new SecureRandom();

	public static void main(String[] args) throws IOException {
		List<String> a = new ArrayList<>(List.of(args));
		boolean login = !a.remove("--no-login");
		int port = a.isEmpty() ? 25580 : Integer.parseInt(a.get(0));
		Relay r = new Relay(port, a.size() > 1 ? a.get(1) : "127.0.0.1", login);
		System.out.println("Atomic relay on " + r.socket.getLocalSocketAddress() + (login ? "" : ", accounts are not checked"));
	}

	public Relay(int port, String bind, boolean login) throws IOException {
		InetAddress address = InetAddress.getByName(bind);
		if (!login && !address.isLoopbackAddress()) throw new IllegalArgumentException("--no-login works only on a loopback address");
		this.login = login;
		socket = new ServerSocket();
		socket.bind(new InetSocketAddress(address, port), 100);
		Thread.ofPlatform().name("relay accept").start(this::accept);
	}

	public int port() {
		return socket.getLocalPort();
	}

	@Override
	public void close() throws IOException {
		socket.close();
		for (User u : users.values()) u.kill();
	}

	private void accept() {
		while (!socket.isClosed()) {
			try {
				Socket s = socket.accept();
				Thread.ofVirtual().start(() -> serve(s));
			} catch (IOException e) {
				if (!socket.isClosed()) System.err.println("accept: " + e.getMessage());
			}
		}
	}

	private void serve(Socket s) {
		User u = null;
		InetAddress from = s.getInetAddress();
		boolean counted = false;
		try (s) {
			s.setSoTimeout(10_000);
			s.setTcpNoDelay(true);
			if (waiting.merge(from, 1, Integer::sum) > 20 && !from.isLoopbackAddress() || users.size() >= MAX_USERS) return;
			counted = true;
			DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream()));
			if (!upgrade(in, s.getOutputStream())) return;
			u = new User(s);
			String first = u.read(in);
			if (first != null && first.startsWith("PIPE\t")) {
				waiting.merge(from, -1, Integer::sum);
				counted = false;
				// real threads: on Windows a virtual thread can miss the wake-up of a blocked write and hang forever
				String key = first.split("\t")[1]; // a third field offers flow control, not needed here: the threads below read only as fast as the other side
				Thread t = Thread.ofPlatform().daemon().name("relay pipe").start(() -> {
					try {
						pipe(key, s, in);
					} catch (IOException | RuntimeException e) {
						// one side is gone
					}
				});
				t.join();
				return;
			}
			u.hello(first, in);
			waiting.merge(from, -1, Integer::sum);
			counted = false;
			s.setSoTimeout(90_000); // clients ping every 30 s
			for (String m; (m = u.read(in)) != null; ) u.handle(m.split("\t", -1));
		} catch (IOException | InterruptedException | RuntimeException e) {
			// a broken connection ends like a closed one
		} finally {
			if (counted) waiting.merge(from, -1, Integer::sum);
			waiting.remove(from, 0);
			if (u != null) u.gone();
		}
	}

	/** HTTP request to WebSocket. */
	private static boolean upgrade(DataInputStream in, OutputStream out) throws IOException {
		StringBuilder head = new StringBuilder();
		while (head.indexOf("\r\n\r\n") < 0) {
			int c = in.read();
			if (c < 0 || head.length() > 8192) return false;
			head.append((char) c);
		}
		Matcher key = Pattern.compile("(?im)^Sec-WebSocket-Key: *([A-Za-z0-9+/=]{16,64}) *$").matcher(head.toString().replace("\r", ""));
		// browsers always send an origin, the client never does: no web page may talk to a local relay
		boolean page = Pattern.compile("(?im)^Origin:").matcher(head).find();
		if (!key.find() || page) {
			out.write("HTTP/1.1 400 Bad Request\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
			return false;
		}
		String accept = Base64.getEncoder().encodeToString(sha1(key.group(1) + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"));
		out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: " + accept + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
		out.flush();
		return true;
	}

	private static byte[] sha1(String s) {
		try {
			return MessageDigest.getInstance("SHA-1").digest(s.getBytes(StandardCharsets.UTF_8));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Never the bare number: a relay could otherwise pass on the login number of a real Minecraft server. */
	public static String loginId(String nonce) {
		return HexFormat.of().formatHex(sha1("fgf-relay:" + nonce));
	}

	private static List<UUID> ids(String s, int max) {
		List<UUID> out = new ArrayList<>();
		for (String p : s.split(",")) {
			if (out.size() >= max) break;
			if (p.length() == 36) try {
				out.add(UUID.fromString(p));
			} catch (IllegalArgumentException e) {
				// skip
			}
		}
		return out;
	}

	private record Line(Exchanger<Socket> meet, long since) {
	}

	/** Passes the bytes of one friend to the other until one side ends. Reads only as fast as the other side takes them. */
	private void pipe(String key, Socket s, DataInputStream in) throws IOException {
		Line line = lines.get(key);
		if (line == null || pipes.get() >= 2 * MAX_PIPES) return;
		Socket other;
		try {
			other = line.meet.exchange(s, 20, TimeUnit.SECONDS);
		} catch (InterruptedException | TimeoutException e) {
			return;
		} finally {
			lines.remove(key);
		}
		pipes.incrementAndGet();
		try {
			s.setSoTimeout(0);
			OutputStream o = other.getOutputStream();
			byte[] buffer = new byte[32768];
			while (true) {
				int b0 = in.read();
				if (b0 < 0) break;
				int b1 = in.readUnsignedByte(), op = b0 & 15;
				long n = b1 & 127;
				if (n == 126) n = in.readUnsignedShort();
				else if (n == 127) n = in.readLong();
				if ((b1 & 128) == 0 || n < 0 || n > 1 << 20) break;
				byte[] mask = in.readNBytes(4);
				if (op == 8) break;
				for (int left = (int) n; left > 0; ) {
					int k = Math.min(left, buffer.length);
					in.readFully(buffer, 0, k);
					for (int i = 0; i < k; i++) buffer[i] ^= mask[i & 3];
					if (op <= 2) {
						byte[] head = k < 126 ? new byte[]{(byte) 0x82, (byte) k} : new byte[]{(byte) 0x82, 126, (byte) (k >> 8), (byte) k};
						o.write(head);
						o.write(buffer, 0, k);
					}
					left -= k; // buffer.length is a multiple of 4, so the mask stays in step
				}
			}
			o.write(new byte[]{(byte) 0x88, 0});
			o.flush();
			Thread.sleep(3000); // lets the last bytes arrive before the socket closes
		} catch (IOException | InterruptedException e) {
			// one side is gone
		} finally {
			pipes.decrementAndGet();
			other.close();
		}
	}

	private static final class Party {
		final Set<User> members = new LinkedHashSet<>();
		final Set<UUID> asked = new HashSet<>();
	}

	private final class User {
		final Socket socket;
		final BlockingQueue<byte[]> out = new ArrayBlockingQueue<>(400);
		UUID id;
		String name = "";
		volatile String outfit = "", server = "", key = "";
		volatile long emoteSince;
		volatile Set<UUID> friends = Set.of(), seen = Set.of();
		Party party;
		private long window;
		private int count, asks;

		User(Socket s) {
			socket = s;
			Thread.ofVirtual().start(() -> {
				try {
					OutputStream o = s.getOutputStream();
					while (!s.isClosed()) {
						o.write(out.take());
						if (out.isEmpty()) o.flush();
					}
				} catch (IOException | InterruptedException e) {
					kill();
				}
			});
		}

		void kill() {
			try {
				socket.close();
			} catch (IOException e) {
				// already closed
			}
		}

		private void frame(int op, byte[] b) {
			byte[] f = new byte[b.length + (b.length < 126 ? 2 : 4)];
			f[0] = (byte) (0x80 | op);
			if (b.length < 126) f[1] = (byte) b.length;
			else {
				f[1] = 126;
				f[2] = (byte) (b.length >> 8);
				f[3] = (byte) b.length;
			}
			System.arraycopy(b, 0, f, f.length - b.length, b.length);
			if (!out.offer(f)) kill(); // reads too slowly
		}

		void send(Object... fields) {
			StringBuilder s = new StringBuilder();
			for (Object o : fields) s.append(s.isEmpty() ? "" : "\t").append(o);
			byte[] b = s.toString().getBytes(StandardCharsets.UTF_8);
			if (b.length < 65536) frame(1, b);
		}

		private volatile boolean hidden;
		private volatile int rank;
		private volatile String wish = "";

		/** Next text message, null at the end. */
		String read(DataInputStream in) throws IOException {
			byte[] all = new byte[0];
			while (true) {
				int b0 = in.read();
				if (b0 < 0) return null;
				int b1 = in.readUnsignedByte(), op = b0 & 15, n = b1 & 127;
				if (n == 126) n = in.readUnsignedShort();
				if (n == 127 || (b1 & 128) == 0 || all.length + n > MAX_MESSAGE) throw new IOException("frame");
				byte[] mask = in.readNBytes(4), data = in.readNBytes(n);
				if (mask.length < 4 || data.length < n) return null;
				for (int i = 0; i < n; i++) data[i] ^= mask[i & 3];
				long now = System.nanoTime();
				if (now - window > 1_000_000_000L) {
					window = now;
					count = asks = 0;
				}
				if (++count > FLOOD) throw new IOException("too fast");
				if (op == 8) return null;
				if (op == 9) frame(10, data.length < 126 ? data : new byte[0]);
				if (op > 2) continue;
				byte[] joined = java.util.Arrays.copyOf(all, all.length + n);
				System.arraycopy(data, 0, joined, all.length, n);
				all = joined;
				if ((b0 & 128) != 0) return new String(all, StandardCharsets.UTF_8);
			}
		}

		void hello(String m, DataInputStream in) throws IOException {
			String[] a = m == null ? new String[0] : m.split("\t", -1);
			if (a.length != 4 || !a[0].equals("HELLO") || !a[1].equals("1") || !NAME.matcher(a[2]).matches()) throw new IOException("hello");
			UUID claimed = UUID.fromString(a[3]);
			String verified = a[2];
			if (login) {
				byte[] n = new byte[20];
				random.nextBytes(n);
				String nonce = HexFormat.of().formatHex(n);
				send("CHECK", nonce);
				if (!"READY".equals(read(in))) throw new IOException("ready");
				verified = check(claimed, a[2], loginId(nonce));
			}
			name = verified;
			id = claimed;
			User old = users.put(id, this);
			if (old != null) old.kill();
			send("WELCOME", name);
			Rank r = ranks.get(low(name));
			rank = name.equals(OWNER_NAME) ? OWNER : r == null ? 0 : r.rank;
			send("RANK", rank);
			met.add(id);
			tellCount();
		}

		private String check(UUID claimed, String name, String serverId) throws IOException {
			try {
				HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create("https://sessionserver.mojang.com/session/minecraft/hasJoined?username=" + name + "&serverId=" + serverId))
						.timeout(Duration.ofSeconds(10)).build(), HttpResponse.BodyHandlers.ofString());
				Matcher id = Pattern.compile("\"id\"\\s*:\\s*\"([0-9a-f]{32})\"").matcher(r.body()), nm = Pattern.compile("\"name\"\\s*:\\s*\"(\\w{2,16})\"").matcher(r.body());
				if (r.statusCode() != 200 || !id.find() || !nm.find() || !id.group(1).equals(claimed.toString().replace("-", ""))) throw new IOException("account");
				return nm.group(1);
			} catch (InterruptedException e) {
				throw new IOException(e);
			}
		}

		void handle(String[] a) throws IOException {
			String x = a.length > 1 ? a[1] : "";
			if (a[0].equals("FIND") || a[0].equals("RANKS")) { // questions only cost an answer, too many stay unanswered
				if (++asks > ASKS) return;
			} else if (count - asks > PER_SECOND) throw new IOException("too fast");
			switch (a[0]) {
				case "LOOK" -> look(x);
				case "STATE" -> {
					server = x.length() < 120 && x.matches("[\\w.:\\-]*|@") ? x : "";
					for (UUID f : friends) if (mutual(f)) tell(users.get(f));
				}
				case "KEY" -> { // public half, friends compare it themselves
					if (x.matches("[A-Za-z0-9+/=]{40,80}")) key = x;
					for (UUID f : friends) if (mutual(f)) tell(users.get(f));
				}
				case "FRIENDS" -> friends(new HashSet<>(ids(x, MAX_SEEN)));
				case "SEE" -> see(new HashSet<>(ids(x, MAX_SEEN)));
				case "ASK" -> users.values().stream().filter(u -> u.name.equalsIgnoreCase(x) && u != this).findFirst()
						.ifPresentOrElse(u -> u.send("ASKED", id, name), () -> send("ERROR", "offline"));
				case "YES" -> to(x, u -> u.send("ADDED", id, name));
				case "NO" -> to(x, u -> u.send("REFUSED", id, name));
				case "HIDE" -> hidden = x.equals("1");
				case "FIND" -> { // who uses Atomic right now: names only, no status, nobody who switched it off
					if (x.matches("\\w{0,16}")) send("FOUND", x, users.values().stream().filter(u -> u != this && !u.hidden && u.name.toLowerCase(java.util.Locale.ROOT).startsWith(x.toLowerCase(java.util.Locale.ROOT)))
							.limit(20).map(u -> u.id + "," + u.name).collect(java.util.stream.Collectors.joining(";")));
				}
				case "INVITE" -> to(x, u -> {
					if (mutual(u.id) && !server.isEmpty()) u.send("INVITED", id, name, server);
				});
				case "NOTE" -> to(x, u -> {
					if (mutual(u.id) && a.length == 4 && NOTES.contains(a[2]) && a[3].length() <= (a[2].equals("msg") ? 800 : 160)) u.send("NOTE", id, name, a[2], a[3]);
				});
				case "LINK" -> to(x, u -> {
					if (mutual(u.id) && a.length == 3 && a[2].matches("[a-z0-9:]{1,24}")) link(u, a[2]);
				});
				case "PARTY" -> party(x, a.length > 2 ? a[2] : "");
				case "RANKS" -> {
					if (rank == OWNER) ranks();
				}
				case "SETRANK" -> {
					if (rank == OWNER && NAME.matcher(x).matches() && a.length > 2 && a[2].matches("[0-4]")) setRank(x, Integer.parseInt(a[2]));
				}
				default -> {
				}
			}
		}

		private void to(String target, java.util.function.Consumer<User> then) {
			for (UUID t : ids(target, 1)) {
				User u = users.get(t);
				if (u != null) then.accept(u);
			}
		}

		/** The one who said yes sends LINK. Both get the same secret key and open a pipe with it. */
		private void link(User u, String what) {
			long now = System.nanoTime();
			lines.values().removeIf(l -> now - l.since > 60_000_000_000L);
			if (lines.size() >= 2 * MAX_PIPES) return;
			byte[] b = new byte[24];
			random.nextBytes(b);
			String key = HexFormat.of().formatHex(b);
			lines.put(key, new Line(new Exchanger<>(), now));
			send("LINK", key, u.id, what, 1);
			u.send("LINK", key, id, what, 0);
		}

		private void look(String s) {
			if (s.length() > 300) return;
			wish = s;
			String[] p = s.split(";", -1);
			for (int i = 0; i < Math.min(5, p.length); i++) if (NEEDS.getOrDefault(p[i], 0) > rank) p[i] = "None";
			s = String.join(";", p);
			String before = emote(outfit), now = emote(s);
			if (!now.equals(before)) emoteSince = System.nanoTime();
			outfit = s;
			for (User u : users.values()) if (u.seen.contains(id)) show(u);
		}

		private String emote(String s) {
			String[] p = s.split(";", -1);
			return p.length > 8 ? p[8] : "";
		}

		/** Sends this user's look to u, with the age of the emote so everybody dances in step. */
		private void show(User u) {
			u.send("USER", id, name, outfit, (System.nanoTime() - emoteSince) / 1_000_000, rank);
		}

		private static String low(String s) {
			return s.toLowerCase(java.util.Locale.ROOT);
		}

		/** Only for the owner: everybody with a rank. */
		private void ranks() {
			send("RANKS", ranks.values().stream().map(r -> r.name + "," + r.rank + "," + (users.values().stream().anyMatch(u -> u.name.equalsIgnoreCase(r.name)) ? 1 : 0)).collect(java.util.stream.Collectors.joining(";")));
		}

		private void setRank(String who, int to) {
			User u = users.values().stream().filter(o -> o.name.equalsIgnoreCase(who)).findFirst().orElse(null);
			if (u != null && u.rank == OWNER) return;
			ranks.remove(low(who));
			if (to > 0 && ranks.size() < MAX_RANKS) ranks.put(low(who), new Rank(u == null ? who : u.name, to));
			if (u != null) {
				u.rank = to;
				u.send("RANK", to);
				u.look(u.wish);
			}
			ranks();
		}

		private void see(Set<UUID> now) {
			Set<UUID> before = seen;
			seen = now;
			for (UUID t : now) {
				User u = users.get(t);
				if (u != null && u != this && !before.contains(t)) u.show(this);
			}
		}

		/** Status is visible only if both have each other in the list. */
		private boolean mutual(UUID other) {
			User u = users.get(other);
			return u != null && friends.contains(other) && u.friends.contains(id);
		}

		private void tell(User u) {
			if (u != null) u.send("FRIEND", id, name, 1, server, key);
		}

		private void friends(Set<UUID> now) {
			Set<UUID> before = friends;
			friends = now;
			for (UUID f : now) if (mutual(f)) {
				users.get(f).tell(this);
				if (!before.contains(f)) tell(users.get(f));
			}
			for (UUID f : before) {
				User u = users.get(f);
				if (!now.contains(f) && u != null && u.friends.contains(id)) u.send("FRIEND", id, name, 0, "");
			}
		}

		private void party(String what, String target) {
			synchronized (users) {
				switch (what) {
					case "invite" -> to(target, u -> {
						if (!mutual(u.id)) return;
						if (party == null) {
							party = new Party();
							party.members.add(this);
							update(party);
						}
						if (party.members.size() >= 12) return;
						party.asked.add(u.id);
						u.send("PARTYASK", id, name);
					});
					case "join" -> to(target, u -> {
						if (u.party == null || !u.party.asked.remove(id)) return;
						leave();
						party = u.party;
						party.members.add(this);
						update(party);
					});
					case "leave" -> leave();
					default -> {
					}
				}
			}
		}

		private void leave() {
			Party p = party;
			if (p == null) return;
			party = null;
			p.members.remove(this);
			send("PARTY", "");
			update(p);
		}

		private void update(Party p) {
			StringBuilder s = new StringBuilder();
			for (User m : p.members) s.append(s.isEmpty() ? "" : ";").append(m.id).append(',').append(m.name);
			for (User m : p.members) m.send("PARTY", s);
		}

		void gone() {
			kill();
			if (id == null || !users.remove(id, this)) return;
			tellCount();
			synchronized (users) {
				leave();
			}
			for (User u : users.values()) {
				if (u.seen.contains(id)) u.send("GONE", id);
				if (friends.contains(u.id) && u.friends.contains(id)) u.send("FRIEND", id, name, 0, "");
			}
		}
	}
}
