package dev.fgf.setup;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.fgf.FgfClient;
import dev.fgf.core.Config;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.metadata.ModOrigin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** What is installed: loaded mods and the files in the folders for resource packs and shaders. */
final class Have {
	/** Newest first list of the last scan. */
	static volatile List<Have> all = List.of();
	/** Id inside the mod file, empty for packs. */
	final String mod;
	final String name, version, desc;
	/** Null for a mod that is not a file in the mods folder. */
	final Path file;
	final Modrinth.Kind kind;
	/** The file is in the folder but switched off. */
	boolean off;
	/** Filled after asking Modrinth. */
	volatile String project, versionId, newest, newestId;

	private Have(String mod, String name, String version, String desc, Path file, Modrinth.Kind kind) {
		this.mod = mod;
		this.name = name;
		this.version = version;
		this.desc = desc;
		this.file = file;
		this.kind = kind;
	}

	/** Without network, reads only names. */
	static void scan() {
		var old = all;
		var out = new ArrayList<Have>();
		Path game = FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize();
		for (var c : FabricLoader.getInstance().getAllMods()) {
			if (c.getContainingMod().isPresent() || c.getMetadata().getType().equals("builtin")) continue;
			Path f = c.getOrigin().getKind() == ModOrigin.Kind.PATH && c.getOrigin().getPaths().size() == 1 ? c.getOrigin().getPaths().getFirst().toAbsolutePath().normalize() : null;
			if (f != null && (!f.startsWith(game.resolve("mods")) || !Files.isRegularFile(f) || c.getMetadata().getId().equals(FgfClient.ID))) f = null;
			out.add(new Have(c.getMetadata().getId(), c.getMetadata().getName(), c.getMetadata().getVersion().getFriendlyString(), c.getMetadata().getDescription().replace('\n', ' '), f, Modrinth.Kind.MOD));
		}
		try (var files = Files.newDirectoryStream(game.resolve("mods"), "*.jar" + Swap.OFF)) {
			for (Path f : files) {
				String n = f.getFileName().toString();
				Have h = new Have("", n.substring(0, n.length() - Swap.OFF.length() - 4), "", "Switched off", f, Modrinth.Kind.MOD);
				h.off = true;
				out.add(h);
			}
		} catch (IOException e) {
			// the folder does not exist yet
		}
		for (var k : new Modrinth.Kind[]{Modrinth.Kind.PACK, Modrinth.Kind.SHADER}) try (var files = Files.newDirectoryStream(game.resolve(k.folder), "*.zip")) {
			for (Path f : files) out.add(new Have("", f.getFileName().toString().replaceAll("(?i)\\.zip$", ""), "", k == Modrinth.Kind.PACK ? "Resource pack" : "Shader pack", f, k));
		} catch (IOException e) {
			// the folder does not exist yet
		}
		for (var k : new Modrinth.Kind[]{Modrinth.Kind.PACK, Modrinth.Kind.SHADER}) try (var files = Files.newDirectoryStream(game.resolve(k.folder), "*.zip" + Swap.OFF)) {
			for (Path f : files) {
				String n = f.getFileName().toString();
				Have h = new Have("", n.substring(0, n.length() - Swap.OFF.length() - 4), "", "Switched off", f, k);
				h.off = true;
				out.add(h);
			}
		} catch (IOException e) {
			// the folder does not exist yet
		}
		out.sort(Comparator.comparing((Have h) -> h.kind).thenComparing(h -> h.name, String.CASE_INSENSITIVE_ORDER));
		for (Have h : out) for (Have o : old) if (h.file != null && h.file.equals(o.file)) {
			h.project = o.project;
			h.versionId = o.versionId;
			h.newest = o.newest;
			h.newestId = o.newestId;
		}
		all = out;
	}

	/** The installed one of a project, no matter who installed it. Known by its fingerprint, otherwise by the id or the name inside the file. */
	static Have of(String project, String slug, String title, Modrinth.Kind kind) {
		for (Have h : all) if (project.equals(h.project)) return h;
		for (Have h : all) if (h.project == null && h.kind == kind && (kind == Modrinth.Kind.MOD ? same(h.mod, h.name, slug, title) : samePack(h.name, slug, title))) return h;
		return null;
	}

	private static String plain(String s) {
		return s.toLowerCase(java.util.Locale.ROOT).replaceAll("\\(.*?\\)|\\[.*?]", "").replaceAll("[^\\p{L}\\p{N}]", "");
	}

	static boolean same(String id, String name, String slug, String title) {
		String i = plain(id), n = plain(name), s = plain(slug), t = plain(title);
		return !i.isEmpty() && (i.equals(s) || i.equals(t)) || !n.isEmpty() && (n.equals(t) || n.equals(s));
	}

	/** Pack files carry their version in the name: "Fresh-Animations-v1.9.zip". */
	static boolean samePack(String file, String slug, String title) {
		String f = plain(file.replaceAll("(?i)[ _-]*(v|r)?\\d+([._]\\d+)*.*$", ""));
		return f.length() > 2 && (f.equals(plain(slug)) || f.equals(plain(title)));
	}

	/** Asks Modrinth which projects the files belong to and whether there is something newer. Sends only SHA-512 sums. */
	static void check() throws IOException, InterruptedException {
		var list = all;
		var hashes = new java.util.HashMap<String, Have>();
		for (Have h : list) if (h.file != null && Files.isRegularFile(h.file)) hashes.put(Modrinth.sha512(h.file), h);
		if (hashes.isEmpty()) return;
		JsonObject ask = new JsonObject();
		JsonArray sums = new JsonArray();
		hashes.keySet().forEach(sums::add);
		ask.add("hashes", sums);
		ask.addProperty("algorithm", "sha512");
		for (var e : Modrinth.post("version_files", ask).entrySet()) {
			Have h = hashes.get(e.getKey());
			if (h == null) continue;
			h.project = Config.string(e.getValue().getAsJsonObject(), "project_id", null);
			h.versionId = Config.string(e.getValue().getAsJsonObject(), "id", null);
		}
		for (var kind : Modrinth.Kind.values()) {
			JsonArray some = new JsonArray();
			hashes.forEach((s, h) -> {
				if (h.kind == kind && h.project != null) some.add(s);
			});
			if (some.isEmpty()) continue;
			ask.add("hashes", some);
			JsonArray versions = new JsonArray(), loaders = new JsonArray();
			versions.add(Modrinth.GAME);
			for (String l : kind == Modrinth.Kind.MOD ? new String[]{"fabric"} : kind == Modrinth.Kind.PACK ? new String[]{"minecraft"} : new String[]{"iris", "optifine"}) loaders.add(l);
			ask.add("game_versions", versions);
			ask.add("loaders", loaders);
			for (var e : Modrinth.post("version_files/update", ask).entrySet()) {
				Have h = hashes.get(e.getKey());
				JsonObject v = e.getValue().getAsJsonObject();
				String id = Config.string(v, "id", "");
				if (h == null) continue;
				h.newestId = id.equals(h.versionId) ? null : id;
				h.newest = h.newestId == null ? null : Config.string(v, "version_number", "");
			}
		}
	}
}
