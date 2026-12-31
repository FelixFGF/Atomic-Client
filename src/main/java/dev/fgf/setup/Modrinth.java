package dev.fgf.setup;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.fgf.core.Config;
import dev.fgf.core.Permission;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipFile;

/** Official Modrinth API. Every call checks the permission first, every file is checked against its SHA-512 before it lands in a game folder. */
public final class Modrinth {
	public enum Kind {
		MOD("Mods", "mod", "mods", ".jar"), PACK("Resource packs", "resourcepack", "resourcepacks", ".zip"), SHADER("Shaders", "shader", "shaderpacks", ".zip");
		public final String title, type, folder, ending;

		Kind(String title, String type, String folder, String ending) {
			this.title = title;
			this.type = type;
			this.folder = folder;
			this.ending = ending;
		}
	}

	public record Hit(String id, String slug, String title, String desc, String icon, String author, long downloads) {
	}

	public static final ExecutorService POOL = Executors.newFixedThreadPool(2, r -> {
		Thread t = new Thread(r, "Atomic downloads");
		t.setDaemon(true);
		return t;
	});
	static final String GAME = "1.21.11";
	private static final String API = "https://api.modrinth.com/v2/", FABRIC_API = "P7dR8mSH";
	private static final long LIMIT = 256L << 20;
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NEVER).build();

	private Modrinth() {
	}

	private static void allowed() throws IOException {
		if (!Permission.MODRINTH.granted()) throw new IOException("Not allowed. Turn on \"Mod browser\" under General, Permissions.");
	}

	private static HttpRequest request(URI uri) {
		return HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(60)).header("User-Agent", "atomic-client/0.1.0").build();
	}

	static JsonElement json(String path) throws IOException, InterruptedException {
		HttpResponse<String> r = HTTP.send(request(URI.create(API + path)), HttpResponse.BodyHandlers.ofString());
		if (r.statusCode() != 200) throw new IOException("modrinth.com answered " + r.statusCode());
		return JsonParser.parseString(r.body());
	}

	static JsonObject post(String path, JsonObject body) throws IOException, InterruptedException {
		allowed();
		HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(API + path)).timeout(Duration.ofSeconds(60)).header("User-Agent", "atomic-client/0.1.0").header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(), HttpResponse.BodyHandlers.ofString());
		if (r.statusCode() != 200) throw new IOException("modrinth.com answered " + r.statusCode());
		return JsonParser.parseString(r.body()).getAsJsonObject();
	}

	static JsonObject project(String id) throws IOException, InterruptedException {
		allowed();
		return json("project/" + enc(id)).getAsJsonObject();
	}

	/** All versions for this Minecraft version, newest first. */
	static List<ProjectPage.Version> versions(String id, Kind kind) throws IOException, InterruptedException {
		allowed();
		List<ProjectPage.Version> out = new ArrayList<>();
		for (JsonElement e : json("project/" + enc(id) + "/version?game_versions=" + enc("[\"" + GAME + "\"]") + (kind == Kind.MOD ? "&loaders=" + enc("[\"fabric\"]") : "")).getAsJsonArray()) {
			JsonObject v = e.getAsJsonObject();
			String date = Config.string(v, "date_published", "");
			out.add(new ProjectPage.Version(v.get("id").getAsString(), Config.string(v, "version_number", ""), Config.string(v, "version_type", ""), date.length() > 10 ? date.substring(0, 10) : date, v.get("downloads").getAsLong()));
		}
		return out;
	}

	static String sha512(Path p) throws IOException {
		try (InputStream in = Files.newInputStream(p)) {
			MessageDigest md = MessageDigest.getInstance("SHA-512");
			byte[] b = new byte[1 << 16];
			for (int n; (n = in.read(b)) > 0; ) md.update(b, 0, n);
			return HexFormat.of().formatHex(md.digest());
		} catch (java.security.NoSuchAlgorithmException e) {
			throw new IOException(e);
		}
	}

	private static String enc(String s) {
		return URLEncoder.encode(s, StandardCharsets.UTF_8);
	}

	static final int PAGE = 30;

	public static List<Hit> search(String query, Kind kind) throws IOException, InterruptedException {
		return search(query, kind, 0);
	}

	/** One page of results, starting at result number `from`. */
	public static List<Hit> search(String query, Kind kind, int from) throws IOException, InterruptedException {
		allowed();
		String facets = "[[\"project_type:" + kind.type + "\"],[\"versions:" + GAME + "\"]" + (kind == Kind.MOD ? ",[\"categories:fabric\"],[\"client_side:required\",\"client_side:optional\"]" : "") + "]";
		List<Hit> out = new ArrayList<>();
		JsonArray hits = json("search?limit=" + PAGE + "&offset=" + from + "&query=" + enc(query) + "&facets=" + enc(facets)).getAsJsonObject().getAsJsonArray("hits");
		// the search only names small WebP icons, which neither the game nor Java can read; the project knows the original file
		JsonArray ids = new JsonArray();
		for (JsonElement e : hits) ids.add(e.getAsJsonObject().get("project_id").getAsString());
		java.util.Map<String, String> icons = new java.util.HashMap<>();
		if (!ids.isEmpty()) for (JsonElement e : json("projects?ids=" + enc(ids.toString())).getAsJsonArray()) {
			String raw = Config.string(e.getAsJsonObject(), "raw_icon_url", "");
			if (!raw.isEmpty()) icons.put(e.getAsJsonObject().get("id").getAsString(), raw);
		}
		for (JsonElement e : hits) {
			JsonObject o = e.getAsJsonObject();
			out.add(new Hit(o.get("project_id").getAsString(), Config.string(o, "slug", ""), Config.string(o, "title", ""), Config.string(o, "description", ""), icons.getOrDefault(o.get("project_id").getAsString(), Config.string(o, "icon_url", "")), Config.string(o, "author", ""), o.get("downloads").getAsLong()));
		}
		return out;
	}

	/** Icons come only from the Modrinth file server. Returns a small PNG. */
	public static byte[] icon(String url) {
		return icon(url, 128);
	}

	/** Longest side in pixels. */
	static byte[] icon(String url, int size) {
		if (!url.startsWith("https://cdn.modrinth.com/") || !Permission.MODRINTH.granted()) return null;
		try {
			HttpResponse<byte[]> r = HTTP.send(request(URI.create(url)), HttpResponse.BodyHandlers.ofByteArray());
			return r.statusCode() == 200 && r.body().length < 8 << 20 ? thumbnail(r.body(), size) : null;
		} catch (IOException | IllegalArgumentException e) {
			return null;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return null;
		}
	}

	static byte[] thumbnail(byte[] file) throws IOException {
		return thumbnail(file, 128);
	}

	private static byte[] thumbnail(byte[] file, int size) throws IOException {
		try (var in = javax.imageio.ImageIO.createImageInputStream(new java.io.ByteArrayInputStream(file))) {
			var readers = javax.imageio.ImageIO.getImageReaders(in);
			if (!readers.hasNext()) return null;
			var reader = readers.next();
			try {
				reader.setInput(in);
				if ((long) reader.getWidth(0) * reader.getHeight(0) > 4096L * 4096) return null; // small file, giant picture
				return dev.fgf.media.Edit.png(dev.fgf.media.Edit.fit(reader.read(0), size));
			} finally {
				reader.dispose();
			}
		}
	}

	/** Installs a project and what it needs. Returns the names of the new files. */
	public static List<String> install(String project, Kind kind) throws IOException, InterruptedException {
		return install(project, null, kind, null);
	}

	/** version null = newest stable one. old = the file that is replaced. */
	static List<String> install(String project, String version, Kind kind, Path old) throws IOException, InterruptedException {
		allowed();
		List<String> done = new ArrayList<>();
		install(project, version, kind, new HashSet<>(old == null ? Set.of(FABRIC_API) : Set.of()), done, true, old);
		if (old != null) Swap.away(old);
		return done;
	}

	private static void install(String project, String version, Kind kind, Set<String> seen, List<String> done, boolean asked, Path old) throws IOException, InterruptedException {
		if (!seen.add(project) || !asked && project.equals(FABRIC_API)) return;
		JsonObject v;
		if (version != null) v = json("version/" + enc(version)).getAsJsonObject();
		else {
			JsonArray all = json("project/" + enc(project) + "/version?game_versions=" + enc("[\"" + GAME + "\"]") + (kind == Kind.MOD ? "&loaders=" + enc("[\"fabric\"]") : "")).getAsJsonArray();
			if (all.isEmpty()) throw new IOException("No version for " + GAME);
			v = all.get(0).getAsJsonObject();
			for (JsonElement e : all) if (Config.string(e.getAsJsonObject(), "version_type", "").equals("release")) {
				v = e.getAsJsonObject();
				break;
			}
		}
		JsonObject file = null;
		for (JsonElement e : v.getAsJsonArray("files")) if (file == null || e.getAsJsonObject().get("primary").getAsBoolean()) file = e.getAsJsonObject();
		if (file == null) throw new IOException("This version has no file");
		String name = file.get("filename").getAsString(), url = file.get("url").getAsString(), sha = file.getAsJsonObject("hashes").get("sha512").getAsString();
		if (!name.matches("[\\p{L}\\p{N} ._+\\-()\\[\\]!',&#]{1,160}") || name.startsWith(".") || !name.toLowerCase(java.util.Locale.ROOT).endsWith(kind.ending)) throw new IOException("Unexpected file name");
		if (!url.startsWith("https://cdn.modrinth.com/")) throw new IOException("Unexpected download address");
		Path dir = FabricLoader.getInstance().getGameDir().resolve(kind.folder).toAbsolutePath().normalize(), to = dir.resolve(name).normalize();
		if (!to.startsWith(dir)) throw new IOException("Unexpected file name");
		Files.createDirectories(dir);
		if (Files.exists(to)) {
			if (asked) throw new IOException("Already there: " + name);
			return;
		}
		Path tmp = Files.createTempFile(dir, "fgf", ".part");
		try {
			HttpResponse<InputStream> r = HTTP.send(request(URI.create(url)), HttpResponse.BodyHandlers.ofInputStream());
			MessageDigest md = MessageDigest.getInstance("SHA-512");
			try (InputStream in = r.body(); var out = Files.newOutputStream(tmp)) {
				if (r.statusCode() != 200) throw new IOException("Download answered " + r.statusCode());
				byte[] buf = new byte[1 << 16];
				long total = 0;
				for (int n; (n = in.read(buf)) > 0; ) {
					if ((total += n) > LIMIT) throw new IOException("File is larger than 256 MB");
					md.update(buf, 0, n);
					out.write(buf, 0, n);
				}
			}
			if (!HexFormat.of().formatHex(md.digest()).equalsIgnoreCase(sha)) throw new IOException("Hash does not match, file was thrown away: " + name);
			if (kind == Kind.MOD && old == null) {
				String id = modId(tmp);
				if (id != null && FabricLoader.getInstance().isModLoaded(id)) {
					if (asked) throw new IOException("Already installed: " + id);
					return;
				}
			}
			Files.move(tmp, to, StandardCopyOption.ATOMIC_MOVE);
			if (kind == Kind.MOD) Swap.added(to);
		} catch (java.security.NoSuchAlgorithmException e) {
			throw new IOException(e);
		} finally {
			Files.deleteIfExists(tmp);
		}
		JsonObject note = new JsonObject();
		note.addProperty("file", name);
		note.addProperty("folder", kind.folder);
		note.addProperty("sha512", sha);
		note.addProperty("project", project);
		synchronized (Modrinth.class) {
			Config.list("downloads").add(note);
		}
		done.add(name);
		if (kind == Kind.MOD) for (JsonElement e : v.getAsJsonArray("dependencies")) {
			JsonObject d = e.getAsJsonObject();
			if (!Config.string(d, "dependency_type", "").equals("required") || d.get("project_id") == null || d.get("project_id").isJsonNull()) continue;
			String fixed = d.get("version_id") == null || d.get("version_id").isJsonNull() ? null : d.get("version_id").getAsString();
			install(d.get("project_id").getAsString(), fixed, Kind.MOD, seen, done, false, null);
		}
	}

	private static String modId(Path jar) {
		try (ZipFile z = new ZipFile(jar.toFile())) {
			var e = z.getEntry("fabric.mod.json");
			if (e == null) return null;
			return Config.string(JsonParser.parseString(new String(z.getInputStream(e).readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject(), "id", null);
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	/** Takes out a file this client downloaded, and only if it is still the same file. Mods go into the folder .atomic-old. */
	public static String remove(JsonObject note) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve(Config.string(note, "folder", "mods")).toAbsolutePath().normalize(), p = dir.resolve(Config.string(note, "file", "")).normalize();
		if (!p.startsWith(FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize()) || p.equals(dir)) return "Unexpected path";
		try {
			if (Files.exists(p)) {
				MessageDigest md = MessageDigest.getInstance("SHA-512");
				if (!HexFormat.of().formatHex(md.digest(Files.readAllBytes(p))).equalsIgnoreCase(Config.string(note, "sha512", ""))) return "The file was changed since the download, it stays";
				if (Config.string(note, "folder", "").equals("mods")) Swap.away(p);
				else Files.delete(p);
			}
		} catch (IOException | java.security.NoSuchAlgorithmException e) {
			return "The game is using this file. Close Minecraft and delete it in the folder " + Config.string(note, "folder", "mods");
		}
		Config.list("downloads").remove(note);
		Config.save();
		return null;
	}

	public record Release(String version, String url, String file, String sha512, long size) {
	}

	/** The newest release of this client on Modrinth if it is newer than the running one, else null. */
	public static String own() {
		return FabricLoader.getInstance().getModContainer("atomic-client").orElseThrow().getMetadata().getVersion().getFriendlyString();
	}

	public static boolean isNewer(String version, String own) throws net.fabricmc.loader.api.VersionParsingException {
		return net.fabricmc.loader.api.Version.parse(version).compareTo(net.fabricmc.loader.api.Version.parse(own)) > 0;
	}

	public static Release latest() {
		if (!Permission.UPDATES.granted()) return null;
		try {
			JsonArray all = json("project/pyjVtrA6/version?game_versions=" + enc("[\"" + GAME + "\"]")).getAsJsonArray();
			if (all.isEmpty()) return null;
			JsonObject v = all.get(0).getAsJsonObject();
			String newest = v.get("version_number").getAsString();
			if (!isNewer(newest, own())) return null;
			JsonObject f = v.getAsJsonArray("files").get(0).getAsJsonObject();
			for (JsonElement e : v.getAsJsonArray("files")) if (e.getAsJsonObject().get("primary").getAsBoolean()) f = e.getAsJsonObject();
			return new Release(newest, f.get("url").getAsString(), f.get("filename").getAsString(), f.getAsJsonObject("hashes").get("sha512").getAsString(), f.get("size").getAsLong());
		} catch (IOException | RuntimeException | net.fabricmc.loader.api.VersionParsingException e) {
			return null;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return null;
		}
	}

	/** Puts the new jar beside the running one. It only counts with the right checksum; the old jar leaves after the game closed. */
	public static void install(Release r, java.util.function.LongConsumer loaded) throws IOException, InterruptedException {
		Path own = FabricLoader.getInstance().getModContainer("atomic-client").orElseThrow().getOrigin().getPaths().getFirst();
		if (!Files.isRegularFile(own) || !own.toString().endsWith(".jar")) throw new IOException("This copy does not run from a jar in the mods folder");
		if (!r.url().startsWith("https://cdn.modrinth.com/") || !r.file().matches("[A-Za-z0-9._+-]+\\.jar")) throw new IOException("Modrinth sent an unexpected file");
		Path target = own.resolveSibling(r.file()), part = own.resolveSibling(r.file() + ".part");
		if (target.equals(own)) throw new IOException("The new file has the name of the running one");
		HttpResponse<InputStream> res = HTTP.send(request(URI.create(r.url())), HttpResponse.BodyHandlers.ofInputStream());
		if (res.statusCode() != 200) throw new IOException("modrinth.com answered " + res.statusCode());
		try (InputStream in = res.body(); var out = Files.newOutputStream(part)) {
			byte[] b = new byte[1 << 16];
			long total = 0;
			for (int n; (n = in.read(b)) > 0; ) {
				if ((total += n) > LIMIT) throw new IOException("File too large");
				out.write(b, 0, n);
				loaded.accept(total);
			}
		}
		if (!sha512(part).equalsIgnoreCase(r.sha512())) {
			Files.delete(part);
			throw new IOException("Download damaged, nothing was changed");
		}
		Files.move(part, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		Swap.replaceSelf(own, target);
	}
}
