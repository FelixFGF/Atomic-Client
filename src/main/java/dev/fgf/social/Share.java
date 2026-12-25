package dev.fgf.social;

import com.google.gson.JsonObject;
import dev.fgf.FgfClient;
import dev.fgf.core.Config;
import dev.fgf.core.T;
import dev.fgf.setup.Pages;
import dev.fgf.ui.Toasts;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Sends resource packs, shader packs and profiles to a friend. Nothing moves before the friend said yes, and no program files get through. */
public final class Share {
	static final long MAX = 300L << 20;

	/** kind: pack, shader, profile. */
	record Offer(UUID friend, String kind, String name, long size, Path file, byte[] data) {
	}

	private static final Map<Integer, Offer> OFFERS = new ConcurrentHashMap<>();
	private static final Map<String, Offer> WANTED = new ConcurrentHashMap<>();
	private static int count;
	/** What is moving right now, empty if nothing. */
	public static volatile String status = "";
	public static volatile float progress;

	private Share() {
	}

	public static Path folder(String kind) {
		return Minecraft.getInstance().gameDirectory.toPath().resolve(kind.equals("shader") ? "shaderpacks" : "resourcepacks");
	}

	public static List<Path> files(String kind) {
		try (var s = Files.list(folder(kind))) {
			return s.filter(p -> p.getFileName().toString().endsWith(".zip") && Files.isRegularFile(p)).sorted().toList();
		} catch (IOException e) {
			return List.of();
		}
	}

	public static void offer(UUID friend, String kind, Path file) {
		byte[] data = file == null ? Pages.encode(Config.changes()).getBytes(StandardCharsets.UTF_8) : null;
		try {
			long size = file == null ? data.length : Files.size(file);
			if (size > MAX) {
				Toasts.bad(T.t("This file is too big (300 MB at most)"));
				return;
			}
			String name = clean(file == null ? Config.profile() : file.getFileName().toString());
			OFFERS.put(++count, new Offer(friend, kind, name, size, file, data));
			Relay.module.send("NOTE", friend, "offer", count + ";" + kind + ";" + size);
			Toasts.info(T.t("Offered. It is sent when your friend says yes."));
		} catch (IOException e) {
			Toasts.bad(T.t("This did not work"));
		}
	}

	/** Letters, digits and a few signs: never a path. */
	static String clean(String s) {
		s = s.replaceAll("[^\\p{L}\\p{N} ._+()\\-]", "_").replaceAll("^[. ]+", "");
		return s.isEmpty() ? "file" : s.substring(Math.max(0, s.length() - 80));
	}

	/** Null if the text makes no sense. */
	static Offer parse(UUID from, String text) {
		String[] p = text.split(";", 3);
		if (p.length != 3 || !p[0].matches("\\d{1,6}") || !p[1].matches("pack|shader|profile") || !p[2].matches("\\d{1,10}")) return null;
		long size = Long.parseLong(p[2]);
		return size < 1 || size > (p[1].equals("profile") ? 200_000 : MAX) ? null : new Offer(from, p[1], "", size, null, null);
	}

	/** The user said yes to an offer. */
	static void take(UUID from, String text) {
		Offer o = parse(from, text);
		if (o == null) return;
		String ref = "offer:" + text.substring(0, text.indexOf(';'));
		WANTED.put(from + ref, o);
		Relay.module.send("LINK", from, ref);
	}

	static void linked(Tunnel.End end, UUID peer, String peerName, String ref) {
		boolean mine = end.first();
		Offer o = mine ? WANTED.remove(peer + ref) : OFFERS.get(Integer.parseInt(ref.substring(6)));
		if (o == null || !o.friend.equals(peer)) return;
		Thread.ofPlatform().daemon().name("fgf share").start(() -> {
			status = o.name;
			progress = 0;
			try {
				if (mine) receive(end, o, peerName);
				else send(end, o);
			} catch (IOException | RuntimeException e) {
				FgfClient.LOG.warn("Sharing stopped: {}", e.toString());
				Minecraft.getInstance().execute(() -> Toasts.bad(T.t("The transfer broke off")));
			} finally {
				status = "";
			}
		});
	}

	private static void send(Tunnel.End end, Offer o) throws IOException {
		try (Tunnel t = new Tunnel(end); var in = o.file == null ? new java.io.ByteArrayInputStream(o.data) : Files.newInputStream(o.file)) {
			byte[] name = o.name.getBytes(StandardCharsets.UTF_8), b = new byte[16384];
			t.write(name, name.length); // the name travels sealed too
			long sum = 0;
			for (int n; (n = in.read(b)) >= 0; progress = (float) (sum += n) / o.size) t.write(b, n);
			if (t.read() == null) throw new IOException("the friend did not confirm");
		}
		Minecraft.getInstance().execute(() -> Toasts.good(T.t("Sent") + ": " + o.name));
	}

	private static void receive(Tunnel.End end, Offer o, String from) throws IOException {
		Path tmp = Files.createTempFile(Files.createDirectories(Config.dir().resolve("incoming")), "share", ".part");
		try {
			String name;
			try (Tunnel t = new Tunnel(end); OutputStream out = Files.newOutputStream(tmp)) {
				byte[] b = t.read();
				if (b == null || b.length > 400) throw new IOException("name");
				name = clean(new String(b, StandardCharsets.UTF_8));
				status = name;
				for (long sum = 0; sum < o.size; progress = (float) sum / o.size) {
					if ((b = t.read()) == null) throw new IOException("incomplete");
					if ((sum += b.length) > o.size) throw new IOException("more than announced");
					out.write(b);
				}
				t.write(new byte[]{1}, 1);
			}
			if (o.kind.equals("profile")) {
				JsonObject p = Pages.decode(Files.readString(tmp));
				if (p == null) throw new IOException("no profile");
				Minecraft.getInstance().execute(() -> {
					Config.useProfile(from + " " + (Config.profiles().size() + 1));
					Config.apply(p);
					Config.save();
					Toasts.good(T.t("Profile") + ": " + Config.profile());
				});
				return;
			}
			check(tmp, o.kind);
			String base = name.endsWith(".zip") ? name.substring(0, name.length() - 4) : name;
			Path dir = Files.createDirectories(folder(o.kind)), to = dir.resolve(base + ".zip");
			for (int i = 2; Files.exists(to); i++) to = dir.resolve(base + " " + i + ".zip"); // never replaces a file
			Files.move(tmp, to);
			Path at = to;
			Minecraft.getInstance().execute(() -> {
				if (o.kind.equals("pack")) Minecraft.getInstance().getResourcePackRepository().reload();
				Toasts.good(at.getFileName() + " " + T.t("loaded, turn it on under Packs"));
			});
		} finally {
			Files.deleteIfExists(tmp);
		}
	}

	/** A pack holds pictures, sounds, models, text and shader code. Anything that could be started as a program is refused. */
	static void check(Path zip, String kind) throws IOException {
		try (ZipFile z = new ZipFile(zip.toFile())) {
			long sum = 0;
			boolean right = false;
			if (z.size() > 200_000) throw new IOException("too many files");
			for (var it = z.entries(); it.hasMoreElements(); ) {
				ZipEntry e = it.nextElement();
				String n = e.getName().toLowerCase(java.util.Locale.ROOT);
				if (n.contains("..") || n.startsWith("/") || n.contains(":") || n.matches(".*\\.(jar|class|exe|dll|so|dylib|bat|cmd|com|ps1|sh|vbs|js|jse|wsf|hta|scr|msi|lnk|pif|reg)")) throw new IOException("not allowed in a pack: " + e.getName());
				sum += Math.max(0, e.getSize());
				if (sum > 4L << 30) throw new IOException("too big when unpacked");
				right |= kind.equals("shader") ? n.contains("shaders/") : n.equals("pack.mcmeta");
			}
			if (!right) throw new IOException("not a " + kind);
		}
	}
}
