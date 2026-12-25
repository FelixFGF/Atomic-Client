package dev.fgf.relay;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class RelayTest {
	/** The Java relay, or with RELAY_CLOUD=1 the version for Cloudflare on its local test bench. Both must pass the same tests. */
	private static final class Server implements AutoCloseable {
		private Relay java;
		private Process node;
		private int port;

		Server() throws Exception {
			if (System.getenv("RELAY_CLOUD") == null) {
				java = new Relay(0, "127.0.0.1", false);
				port = java.port();
				return;
			}
			node = new ProcessBuilder("node", "cloud/local.mjs").redirectError(ProcessBuilder.Redirect.INHERIT).start();
			port = Integer.parseInt(node.inputReader().readLine().substring(5));
		}

		int port() {
			return port;
		}

		@Override
		public void close() throws Exception {
			if (java != null) java.close();
			if (node != null) node.destroy();
		}
	}

	private static final class Client implements WebSocket.Listener {
		final BlockingQueue<String> got = new LinkedBlockingQueue<>();
		final UUID id = UUID.randomUUID();
		final WebSocket ws;
		volatile String count = "";
		private final StringBuilder part = new StringBuilder();

		Client(Server r, String name) throws Exception {
			ws = HttpClient.newHttpClient().newWebSocketBuilder().buildAsync(URI.create("ws://127.0.0.1:" + r.port()), this).get(5, TimeUnit.SECONDS);
			say("HELLO\t1\t" + name + "\t" + id);
			assertEquals("WELCOME\t" + name, next());
			assertEquals("RANK\t" + (name.equals("FelixFGF") ? 9 : 0), next());
		}

		void say(String s) throws Exception {
			ws.sendText(s, true).get(5, TimeUnit.SECONDS);
		}

		String next() throws Exception {
			String s = got.poll(5, TimeUnit.SECONDS);
			assertNotNull(s, "no answer");
			return s;
		}

		/** Waits for the first message and takes everything that follows shortly after. */
		void settle() throws Exception {
			next();
			while (got.poll(200, TimeUnit.MILLISECONDS) != null) ;
		}

		void quiet() throws Exception {
			assertNull(got.poll(200, TimeUnit.MILLISECONDS));
		}

		@Override
		public CompletionStage<?> onText(WebSocket w, CharSequence s, boolean last) {
			part.append(s);
			if (last) {
				if (part.toString().startsWith("COUNT\t")) count = part.toString(); // comes at any time
				else got.add(part.toString());
				part.setLength(0);
			}
			w.request(1);
			return null;
		}
	}

	@Test
	void sharesLooksStatusAndParty() throws Exception {
		try (Server r = new Server()) {
			Client a = new Client(r, "Anna"), b = new Client(r, "Ben"), c = new Client(r, "Cleo");
			String look = "Santa hat;None;None;None;None;1.0;1.0;0;dance;2";
			a.say("LOOK\t" + look);
			b.say("SEE\t" + a.id);
			assertTrue(b.next().startsWith("USER\t" + a.id + "\tAnna\t" + look + "\t"));
			c.quiet(); // did not ask

			a.say("STATE\tplay.example.net");
			a.say("FRIENDS\t" + b.id);
			b.quiet(); // one-sided friendship shows nothing
			b.say("ASK\tanna");
			assertEquals("ASKED\t" + b.id + "\tBen", a.next());
			a.say("YES\t" + b.id);
			assertEquals("ADDED\t" + a.id + "\tAnna", b.next());
			b.say("FRIENDS\t" + a.id);
			assertEquals("FRIEND\t" + a.id + "\tAnna\t1\tplay.example.net\t", b.next());
			assertEquals("FRIEND\t" + b.id + "\tBen\t1\t\t", a.next());

			a.say("INVITE\t" + b.id);
			assertEquals("INVITED\t" + a.id + "\tAnna\tplay.example.net", b.next());
			a.say("INVITE\t" + c.id);
			c.quiet(); // not a friend

			a.say("PARTY\tinvite\t" + b.id);
			a.next();
			assertEquals("PARTYASK\t" + a.id + "\tAnna", b.next());
			c.say("PARTY\tjoin\t" + a.id);
			c.quiet(); // not invited
			b.say("PARTY\tjoin\t" + a.id);
			assertTrue(b.next().contains("Ben"));
			a.next();

			a.ws.abort();
			String x = b.next() + b.next() + b.next();
			assertTrue(x.contains("GONE") && x.contains("FRIEND\t" + a.id + "\tAnna\t0") && x.contains("PARTY\t" + b.id), x);
		}
	}

	@org.junit.jupiter.api.RepeatedTest(3)
	void friendsGetOnePipe() throws Exception {
		try (Server r = new Server()) {
			Client a = new Client(r, "Anna"), b = new Client(r, "Ben");
			a.say("NOTE\t" + b.id + "\tworld\tMy world");
			a.say("LINK\t" + b.id + "\tworld");
			b.quiet(); // strangers can neither write nor connect
			a.say("FRIENDS\t" + b.id);
			b.say("FRIENDS\t" + a.id);
			a.settle();
			b.settle(); // both sides may report the friendship twice when they register at the same moment
			a.say("NOTE\t" + b.id + "\tchat\thello");
			b.quiet(); // only the known kinds
			a.say("NOTE\t" + b.id + "\tworld\tMy world");
			assertEquals("NOTE\t" + a.id + "\tAnna\tworld\tMy world", b.next());
			a.say("LINK\t" + b.id + "\tworld");
			String[] la = a.next().split("\t"), lb = b.next().split("\t");
			assertEquals(la[1], lb[1]);
			assertEquals("1", la[4]);
			assertEquals("0", lb[4]);

			byte[] data = new byte[3_000_001];
			new java.util.Random(5).nextBytes(data);
			var got = new java.io.ByteArrayOutputStream();
			var done = new java.util.concurrent.CountDownLatch(1);
			WebSocket in = HttpClient.newHttpClient().newWebSocketBuilder().buildAsync(URI.create("ws://127.0.0.1:" + r.port()), new WebSocket.Listener() {
				@Override
				public CompletionStage<?> onBinary(WebSocket w, java.nio.ByteBuffer d, boolean last) {
					byte[] x = new byte[d.remaining()];
					d.get(x);
					got.writeBytes(x);
					if (got.size() >= data.length) done.countDown();
					w.request(1);
					return null;
				}
			}).get(5, TimeUnit.SECONDS);
			in.sendText("PIPE\t" + lb[1], true).get(5, TimeUnit.SECONDS);
			WebSocket out = HttpClient.newHttpClient().newWebSocketBuilder().buildAsync(URI.create("ws://127.0.0.1:" + r.port()), new WebSocket.Listener() {
			}).get(5, TimeUnit.SECONDS);
			out.sendText("PIPE\t" + la[1], true).get(5, TimeUnit.SECONDS);
			for (int i = 0; i < data.length; i += 50_000) out.sendBinary(java.nio.ByteBuffer.wrap(data, i, Math.min(50_000, data.length - i)), true).get(5, TimeUnit.SECONDS);
			assertTrue(done.await(20, TimeUnit.SECONDS));
			assertArrayEquals(data, got.toByteArray());
		}
	}

	@Test
	void countsPlayers() throws Exception {
		try (Server r = new Server()) {
			Client a = new Client(r, "Anna"), b = new Client(r, "Ben");
			for (int i = 0; i < 400 && !"COUNT\t2\t2".equals(a.count); i++) Thread.sleep(20);
			assertEquals("COUNT\t2\t2", a.count);
			b.ws.abort();
			for (int i = 0; i < 400 && !"COUNT\t1\t2".equals(a.count); i++) Thread.sleep(20);
			assertEquals("COUNT\t1\t2", a.count);
		}
	}

	/** Pictures exist only on the Cloudflare version. */
	@Test
	void sharesPictures() throws Exception {
		org.junit.jupiter.api.Assumptions.assumeTrue(System.getenv("RELAY_CLOUD") != null);
		try (Server r = new Server()) {
			Client a = new Client(r, "Anna"), b = new Client(r, "Ben");
			var http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
			String base = "http://127.0.0.1:" + r.port();
			byte[] pic = new byte[2_500_000];
			new java.util.Random(1).nextBytes(pic);
			pic[0] = (byte) 0xFF;
			pic[1] = (byte) 0xD8;
			pic[2] = (byte) 0xFF;
			assertEquals(403, post(http, base + "/up/" + "0".repeat(32), pic).statusCode()); // nobody without a ticket
			a.say("SHOT");
			String key = a.next().split("\t")[1];
			var up = post(http, base + "/up/" + key, pic);
			assertEquals(200, up.statusCode());
			String page = up.body(), id = page.substring(page.lastIndexOf('/') + 1);
			assertEquals(403, post(http, base + "/up/" + key, pic).statusCode()); // works once
			var got = http.send(java.net.http.HttpRequest.newBuilder(URI.create(base + "/i/" + id)).build(), java.net.http.HttpResponse.BodyHandlers.ofByteArray());
			assertArrayEquals(pic, got.body());
			assertEquals("image/jpeg", got.headers().firstValue("content-type").orElse(""));
			var html = http.send(java.net.http.HttpRequest.newBuilder(URI.create(page)).header("Accept-Language", "de-DE,de").build(), java.net.http.HttpResponse.BodyHandlers.ofString());
			assertTrue(html.body().contains("nach 2 Tagen") && html.body().contains("/i/" + id));
			b.say("SHOT");
			assertEquals(415, post(http, base + "/up/" + b.next().split("\t")[1], "<html>".getBytes()).statusCode()); // pictures only
			b.say("UNSHOT\t" + id);
			b.quiet();
			assertEquals(200, status(http, page)); // not the one who shared it
			a.say("UNSHOT\t" + id);
			a.quiet();
			assertEquals(404, status(http, page));
			assertEquals(200, status(http, base + "/"));
		}
	}

	private static java.net.http.HttpResponse<String> post(HttpClient http, String to, byte[] body) throws Exception {
		return http.send(java.net.http.HttpRequest.newBuilder(URI.create(to)).POST(java.net.http.HttpRequest.BodyPublishers.ofByteArray(body)).build(), java.net.http.HttpResponse.BodyHandlers.ofString());
	}

	private static int status(HttpClient http, String at) throws Exception {
		return http.send(java.net.http.HttpRequest.newBuilder(URI.create(at)).build(), java.net.http.HttpResponse.BodyHandlers.discarding()).statusCode();
	}

	@Test
	void onlyTheOwnerGivesRanks() throws Exception {
		try (Server r = new Server()) {
			Client f = new Client(r, "FelixFGF"), a = new Client(r, "Anna"), b = new Client(r, "Ben");
			String gold = "VIP crown;None;None;None;VIP;1.0;1.0;0;;0", bare = "None;None;None;None;None;1.0;1.0;0;;0";
			a.say("LOOK\t" + gold);
			a.quiet(); // b asks only after the look has arrived
			b.say("SEE\t" + a.id);
			assertTrue(b.next().startsWith("USER\t" + a.id + "\tAnna\t" + bare + "\t"));
			a.say("SETRANK\tAnna\t3");
			a.say("RANKS");
			a.quiet(); // everybody else is ignored
			f.say("SETRANK\tanna\t2");
			assertEquals("RANK\t2", a.next());
			assertEquals("RANKS\tAnna,2,1", f.next());
			String seen = b.next();
			assertTrue(seen.contains(gold) && seen.endsWith("\t2"), seen);
			f.say("SETRANK\tCleo\t1"); // not online yet
			assertTrue(f.next().contains("Cleo,1,0"));
			f.say("SETRANK\tAnna\t0");
			assertEquals("RANK\t0", a.next());
			assertTrue(b.next().contains(bare));
			f.next();
			f.say("SETRANK\tFelixFGF\t0"); // the owner cannot lose it by accident
			f.quiet();
		}
	}

	@Test
	void findsPeopleWhoWantToBeFound() throws Exception {
		try (Server r = new Server()) {
			Client a = new Client(r, "Anna"), b = new Client(r, "Annika"), c = new Client(r, "Ben");
			c.say("FIND\tann");
			assertTrue(c.next().matches("FOUND\tann\t(?=.*" + a.id + ",Anna)(?=.*" + b.id + ",Annika).*"));
			b.say("HIDE\t1");
			b.say("FIND\tben");
			assertEquals("FOUND\tben\t" + c.id + ",Ben", b.next());
			c.say("FIND\t");
			assertEquals("FOUND\t\t" + a.id + ",Anna", c.next());
			c.say("ASK\tAnna");
			a.next();
			a.say("NO\t" + c.id);
			assertEquals("REFUSED\t" + a.id + "\tAnna", c.next());
		}
	}

	@Test
	void developerCapeBelongsToOnePerson() throws Exception {
		try (Server r = new Server()) {
			Client a = new Client(r, "Anna"), f = new Client(r, "FelixFGF"), b = new Client(r, "Ben");
			b.say("SEE\t" + a.id + "," + f.id);
			b.settle();
			a.say("LOOK\tNone;None;None;None;Developer;1.0;1.0;0;;0");
			assertTrue(b.next().contains("\tNone;None;None;None;None;"));
			f.say("LOOK\tNone;None;None;None;Developer;1.0;1.0;0;;0");
			assertTrue(b.next().contains(";Developer;"));
		}
	}

	@Test
	void refusesOpenRelayWithoutLogin() {
		assertThrows(IllegalArgumentException.class, () -> new Relay(0, "0.0.0.0", false));
	}

	@Test
	void dropsFloods() throws Exception {
		try (Server r = new Server()) {
			Client a = new Client(r, "Anna");
			assertThrows(Exception.class, () -> {
				for (int i = 0; i < 3000; i++) a.say("SEE\t");
			});
		}
	}
}
