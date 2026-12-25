package dev.fgf.social;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * One sealed line to a friend. Both sides call out to the relay, so no router has to be opened and neither side learns the
 * internet address of the other. Everything on it is encrypted by {@link Seal}.
 */
final class Tunnel implements WebSocket.Listener, AutoCloseable {
	/** One end as told by the relay. first: the side that said yes. */
	record End(URI relay, String key, boolean first, String friendKey) {
	}

	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
	private static final byte[] LAST = new byte[0];
	private final LinkedBlockingQueue<byte[]> queue = new LinkedBlockingQueue<>(); // stays short: the next piece is requested only after one was read
	private final WebSocket socket;
	private final Seal seal;
	/** Set when both sides count what they have read. Nobody sends more than WINDOW bytes ahead. */
	private static final long WINDOW = 2_000_000, STEP = 250_000;
	private volatile boolean flow, over;
	private long taken;
	private final Object room = new Object();

	Tunnel(End end) throws IOException {
		try {
			socket = HTTP.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(8)).buildAsync(end.relay, this).join();
			socket.sendText("PIPE\t" + end.key + "\t2", true).join();
			seal = new Seal(new Incoming(), new Outgoing(), end.first, end.key, Identity.own(), Identity.key(end.friendKey));
		} catch (CompletionException e) {
			throw new IOException(e.getCause());
		} catch (GeneralSecurityException e) {
			close();
			throw new IOException(e);
		}
	}

	private final class Outgoing extends OutputStream {
		private static final double SPEED = 4_000_000; // bytes per second, the relay cannot tell us when the other side is slower
		private long free = System.nanoTime(), sent;

		@Override
		public void write(int b) throws IOException {
			write(new byte[]{(byte) b}, 0, 1);
		}

		@Override
		public void write(byte[] b, int off, int n) throws IOException {
			try {
				long now = System.nanoTime();
				if (free - now > 200_000_000L) Thread.sleep((free - now) / 1_000_000 - 150);
				free = Math.max(free, now) + (long) (n / SPEED * 1e9);
				synchronized (room) {
					for (long end = now + 60_000_000_000L; flow && !over && sent - taken > WINDOW; ) {
						if (System.nanoTime() > end) throw new IOException("the other side stopped reading");
						room.wait(1000);
					}
				}
				sent += n;
				send(() -> socket.sendBinary(ByteBuffer.wrap(b, off, n), true)).join();
			} catch (InterruptedException e) {
				throw new IOException(e);
			} catch (CompletionException e) {
				throw new IOException(e.getCause());
			}
		}
	}

	private final class Incoming extends InputStream {
		private byte[] now = {};
		private int at;
		private long read, told;
		private java.util.concurrent.CompletableFuture<?> telling = java.util.concurrent.CompletableFuture.completedFuture(null);

		@Override
		public int read() throws IOException {
			byte[] b = new byte[1];
			return read(b, 0, 1) < 0 ? -1 : b[0] & 255;
		}

		@Override
		public int read(byte[] b, int off, int n) throws IOException {
			if (n == 0) return 0;
			while (at == now.length) {
				if (now == LAST) return -1;
				try {
					now = queue.take();
				} catch (InterruptedException e) {
					throw new IOException(e);
				}
				at = 0;
				if (now == LAST) continue;
				socket.request(1);
				read += now.length;
				if (flow && read - told > STEP) tell();
			}
			int k = Math.min(n, now.length - at);
			System.arraycopy(now, at, b, off, k);
			at += k;
			return k;
		}

		private void tell() {
			String n = Long.toString(told = read);
			// text and binary messages may not overlap in Java's client, so both wait for each other
			telling = telling.exceptionally(e -> null).thenCompose(x -> send(() -> socket.sendText(n, true)));
		}
	}

	private java.util.concurrent.CompletableFuture<?> last = java.util.concurrent.CompletableFuture.completedFuture(null);

	private synchronized java.util.concurrent.CompletableFuture<?> send(java.util.function.Supplier<java.util.concurrent.CompletableFuture<WebSocket>> what) {
		return last = last.exceptionally(e -> null).thenCompose(x -> what.get());
	}

	@Override
	public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
		String s = data.toString();
		synchronized (room) {
			if (s.equals("FLOW")) flow = true;
			else if (s.matches("\\d{1,15}")) taken = Math.max(taken, Long.parseLong(s));
			room.notifyAll();
		}
		ws.request(1);
		return null;
	}

	private void ended() {
		queue.add(LAST);
		synchronized (room) {
			over = true;
			room.notifyAll();
		}
	}

	void write(byte[] b, int n) throws IOException {
		seal.write(b, 0, n);
	}

	/** Null when the friend closed the line. */
	byte[] read() throws IOException {
		return seal.read();
	}

	@Override
	public void close() {
		if (socket == null) return;
		socket.sendClose(WebSocket.NORMAL_CLOSURE, "").orTimeout(3, TimeUnit.SECONDS).whenComplete((w, e) -> {
			if (e != null) socket.abort();
		});
	}

	/** Joins a TCP connection of the game with the line. */
	static void bridge(End end, java.net.Socket tcp) throws IOException {
		try (tcp) {
			tcp.setTcpNoDelay(true);
			try (Tunnel t = new Tunnel(end)) {
				// real threads: a virtual one can miss the wake-up of a blocked socket write on Windows
				Thread.ofPlatform().daemon().start(() -> {
					try (tcp) {
						OutputStream out = tcp.getOutputStream();
						for (byte[] b; (b = t.read()) != null; ) out.write(b);
					} catch (IOException e) {
						// one side left
					}
				});
				InputStream in = tcp.getInputStream();
				byte[] b = new byte[16384];
				try {
					for (int n; (n = in.read(b)) >= 0; ) t.write(b, n);
				} catch (IOException e) {
					// one side left
				}
			}
		}
	}

	/**
	 * Carries the packets of the voice chat over a line of their own. On the host the socket is connected to the voice server,
	 * on the guest it listens on the local port of that server, where the voice chat of the guest sends to.
	 */
	static void voice(End end, java.net.DatagramSocket udp) throws IOException {
		try (udp; Tunnel t = new Tunnel(end)) {
			var from = new java.util.concurrent.atomic.AtomicReference<java.net.SocketAddress>();
			Thread.ofPlatform().daemon().name("fgf voice").start(() -> {
				try (udp) {
					var rest = new java.io.ByteArrayOutputStream();
					for (byte[] b; (b = t.read()) != null; ) {
						rest.write(b);
						byte[] all = rest.toByteArray();
						int at = 0;
						for (int n; all.length - at >= 2 && all.length - at - 2 >= (n = (all[at] & 255) << 8 | all[at + 1] & 255); at += 2 + n) {
							var p = new java.net.DatagramPacket(all, at + 2, n);
							if (udp.isConnected()) udp.send(p);
							else if (from.get() != null) {
								p.setSocketAddress(from.get());
								udp.send(p);
							}
						}
						rest.reset();
						rest.write(all, at, all.length - at);
					}
				} catch (IOException e) {
					// one side left
				}
			});
			byte[] buf = new byte[2 + 8192];
			var packet = new java.net.DatagramPacket(buf, 2, 8192);
			while (!udp.isClosed()) {
				packet.setData(buf, 2, 8192);
				try {
					udp.receive(packet);
				} catch (java.net.PortUnreachableException e) {
					continue; // the voice server is not up yet
				} catch (java.net.SocketException e) {
					break;
				}
				if (!udp.isConnected()) from.set(packet.getSocketAddress());
				int n = packet.getLength();
				buf[0] = (byte) (n >> 8);
				buf[1] = (byte) n;
				t.write(buf, n + 2);
			}
		}
	}

	@Override
	public CompletionStage<?> onBinary(WebSocket ws, ByteBuffer data, boolean last) {
		byte[] b = new byte[data.remaining()];
		data.get(b);
		if (b.length > 0) queue.add(b);
		else ws.request(1);
		return null;
	}

	@Override
	public CompletionStage<?> onClose(WebSocket ws, int code, String reason) {
		dev.fgf.FgfClient.LOG.info("Line to a friend closed: {} {}", code, reason);
		ended();
		return null;
	}

	@Override
	public void onError(WebSocket ws, Throwable e) {
		dev.fgf.FgfClient.LOG.warn("Line to a friend broke: {}", e.toString());
		ended();
	}
}
