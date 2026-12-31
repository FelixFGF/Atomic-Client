package dev.fgf.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.fgf.FgfClient;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * config.json holds global state (active profile, server rules, saved lines), profiles/NAME.json holds module states.
 * Files are written to a temporary file first, a crash while saving cannot destroy them.
 */
public final class Config {
	public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	public static final String DEFAULT_PROFILE = "Default";
	private static Path dir;
	/** Free-form global data: "servers", "saved", "history", "consent", ... */
	public static JsonObject global = new JsonObject();
	private static String profile = DEFAULT_PROFILE;
	private static String chosenProfile = DEFAULT_PROFILE;

	private Config() {
	}

	public static void init(Path directory) {
		dir = directory;
		global = read(dir.resolve("config.json"));
		profile = chosenProfile = safe(string(global, "profile", DEFAULT_PROFILE));
		loadProfile(profile);
	}

	public static Path dir() {
		return dir;
	}

	public static String profile() {
		return profile;
	}

	public static List<String> profiles() {
		List<String> out = new ArrayList<>();
		try (Stream<Path> s = Files.list(dir.resolve("profiles"))) {
			s.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".json")).map(n -> n.substring(0, n.length() - 5)).sorted().forEach(out::add);
		} catch (IOException ignored) {
			// no profiles yet
		}
		if (!out.contains(profile)) out.add(profile);
		return out;
	}

	/** File-name safe profile name. */
	public static String safe(String name) {
		String s = name.replaceAll("[^\\p{L}\\p{N} _+-]", "").strip();
		return s.isEmpty() ? DEFAULT_PROFILE : s.substring(0, Math.min(32, s.length()));
	}

	public static JsonObject snapshot() {
		JsonObject modules = new JsonObject();
		for (Module m : Modules.all()) {
			JsonObject o = new JsonObject();
			o.addProperty("on", m.enabled());
			for (Setting s : m.settings) o.add(s.id, s.save());
			if (m.bind.changed()) o.add(m.bind.id, m.bind.save());
			modules.add(m.id, o);
		}
		return modules;
	}

	/** Only what differs from a fresh start. apply() fills in the rest. */
	public static JsonObject changes() {
		JsonObject modules = new JsonObject();
		for (Module m : Modules.all()) {
			JsonObject o = new JsonObject();
			if (m.enabled() != m.defaultOn) o.addProperty("on", m.enabled());
			for (Setting s : m.settings) if (s.changed()) o.add(s.id, s.save());
			if (m.bind.changed()) o.add(m.bind.id, m.bind.save());
			if (!o.isEmpty()) modules.add(m.id, o);
		}
		return modules;
	}

	public static void apply(JsonObject modules) {
		for (Module m : Modules.all()) {
			JsonObject o = modules.has(m.id) && modules.get(m.id).isJsonObject() ? modules.getAsJsonObject(m.id) : new JsonObject();
			for (Setting s : m.settings) {
				s.reset();
				if (o.has(s.id) && o.get(s.id).isJsonPrimitive()) s.load(o.get(s.id));
			}
			m.bind.reset();
			if (o.has(m.bind.id) && o.get(m.bind.id).isJsonPrimitive()) m.bind.load(o.get(m.bind.id));
			m.setEnabled(o.has("on") && o.get("on").isJsonPrimitive() ? o.get("on").getAsBoolean() : m.defaultOn);
		}
	}

	private static void loadProfile(String name) {
		profile = name;
		apply(upgrade(read(dir.resolve("profiles").resolve(name + ".json"))));
	}

	private static final int VERSION = 11;

	/** Old profiles hold every value, also untouched ones. Settings that got a new meaning start with their new default once. */
	static JsonObject upgrade(JsonObject p) {
		int v = p.has("_version") ? p.get("_version").getAsInt() : 1;
		if (p.isEmpty() || v >= VERSION) return p;
		// beat rings and own hit sparks are off from now on, the aura starts in ice. Whoever wants them switches them on again.
		for (String id : new String[]{"beat_fx", "hit_fx"}) if (p.get(id) instanceof JsonObject o) o.addProperty("on", false);
		if (p.get("aura") instanceof JsonObject o && string(o, "palette", "").equals("Christmas")) o.remove("palette");
		if (v >= 10) return p;
		if (p.get("emotes") instanceof JsonObject o && string(o, "models", "").equals("Smooth")) o.remove("models"); // was the old default, stored for everybody
		for (String id : new String[]{"hat", "back"}) if (p.get(id) instanceof JsonObject o && dev.fgf.look.Wear.GONE.contains(string(o, "kind", ""))) {
			o.remove("kind");
			o.addProperty("on", false);
		}
		if (v >= 9) return p;
		for (String id : new String[]{"mist", "fog"}) if (p.get(id) instanceof JsonObject o) o.addProperty("on", false); // the preset "Pretty" used to switch fog on
		if (v >= 8) return p;
		for (String on : new String[]{"voice", "picture_upload"}) if (p.get(on) instanceof JsonObject o) o.addProperty("on", true);
		if (v >= 7) return p;
		if (p.get("flat_buttons") instanceof JsonObject o) o.addProperty("on", true); // presets switched the own look of the option screens off
		if (v >= 6) return p;
		p.remove("ripples");
		// presets of older versions switched these off without saying so: friends looked offline and Discord could not invite
		for (String id : new String[]{"relay", "world_host", "discord", "hud_effects"}) if (p.get(id) instanceof JsonObject o) o.addProperty("on", true);
		if (p.get("hud_totem") instanceof JsonObject o) for (String s : new String[]{"width", "height", "text"}) o.remove(s);
		if (v >= 5) return p;
		for (String id : new String[]{"bar_life", "bar_food", "bar_armor", "bar_level", "bar_air", "hud_totem", "name_tags"}) p.remove(id);
		if (v >= 4) return p;
		p.remove("particles");
		if (v >= 3) return p;
		for (String id : new String[]{"less", "crystals", "outline"}) p.remove(id);
		if (p.has("sky") && p.get("sky").isJsonObject()) { // skies were added before "Own colours"
			JsonObject sky = p.getAsJsonObject("sky");
			if (sky.has("style") && sky.get("style").getAsString().equals("27")) sky.addProperty("style", 30);
		}
		if (v >= 2) return p;
		for (String id : new String[]{"beat_fx", "hat", "wings"}) p.remove(id);
		if (p.has("sky_lyrics") && p.get("sky_lyrics").isJsonObject()) for (String s : new String[]{"pulse", "glow"}) p.getAsJsonObject("sky_lyrics").remove(s);
		return p;
	}

	private static void saveProfile() {
		JsonObject p = snapshot();
		p.addProperty("_version", VERSION);
		write(dir.resolve("profiles").resolve(profile + ".json"), p);
	}

	/** Switches by user choice. A new name starts as a copy of the current settings. */
	public static void useProfile(String name) {
		save();
		String n = safe(name);
		if (Files.exists(dir.resolve("profiles").resolve(n + ".json"))) loadProfile(n);
		else profile = n;
		chosenProfile = n;
		save();
	}

	public static void deleteProfile(String name) {
		if (name.equals(profile)) return;
		try {
			Files.deleteIfExists(dir.resolve("profiles").resolve(safe(name) + ".json"));
		} catch (IOException e) {
			FgfClient.LOG.warn("Could not delete profile {}", name, e);
		}
	}

	/** A second profile with the same content. Returns its name. */
	public static String copyProfile(String name) {
		save();
		String base = safe(name), n = base;
		for (int i = 2; Files.exists(dir.resolve("profiles").resolve(n + ".json")); i++) n = safe(base.substring(0, Math.min(29, base.length())) + " " + i);
		try {
			Files.copy(dir.resolve("profiles").resolve(base + ".json"), dir.resolve("profiles").resolve(n + ".json"));
		} catch (IOException e) {
			FgfClient.LOG.warn("Could not copy profile {}", name, e);
		}
		return n;
	}

	/** False if the new name is taken or the file cannot be moved. Server rules follow the new name. */
	public static boolean renameProfile(String name, String to) {
		save();
		String from = safe(name), n = safe(to);
		Path dir = Config.dir.resolve("profiles");
		if (Files.exists(dir.resolve(n + ".json")) || name.isBlank()) return false;
		try {
			Files.move(dir.resolve(from + ".json"), dir.resolve(n + ".json"));
		} catch (IOException e) {
			FgfClient.LOG.warn("Could not rename profile {}", name, e);
			return false;
		}
		if (profile.equals(name)) profile = n;
		if (chosenProfile.equals(name)) chosenProfile = n;
		for (String host : serverHosts()) {
			JsonObject rule = servers().getAsJsonObject(host);
			if (string(rule, "profile", "").equals(name)) rule.addProperty("profile", n);
		}
		save();
		return true;
	}

	public static void save() {
		if (dir == null) return;
		global.addProperty("profile", chosenProfile);
		saveProfile();
		write(dir.resolve("config.json"), global);
	}

	// ---- servers ----

	private static JsonObject servers() {
		if (!global.has("servers") || !global.get("servers").isJsonObject()) global.add("servers", new JsonObject());
		return global.getAsJsonObject("servers");
	}

	public static String host(String address) {
		String a = address.toLowerCase(Locale.ROOT).strip();
		int colon = a.lastIndexOf(':');
		if (colon > 0 && a.indexOf(':') == colon) a = a.substring(0, colon);
		return a.endsWith(".") ? a.substring(0, a.length() - 1) : a;
	}

	/** Rule for this address: exact host first, then parent domains (mc.example.net uses the rule of example.net). */
	public static JsonObject serverRule(String address) {
		String h = host(address);
		while (true) {
			if (servers().has(h)) return servers().getAsJsonObject(h);
			int dot = h.indexOf('.');
			if (dot < 0 || h.indexOf('.', dot + 1) < 0) return null;
			h = h.substring(dot + 1);
		}
	}

	public static JsonObject editServerRule(String address) {
		String h = host(address);
		if (!servers().has(h)) {
			JsonObject o = new JsonObject();
			o.addProperty("profile", "");
			o.add("blocked", new JsonArray());
			servers().add(h, o);
		}
		JsonObject o = servers().getAsJsonObject(h);
		if (!o.has("blocked")) o.add("blocked", new JsonArray()); // rules written by hand may lack it
		return o;
	}

	public static void removeServerRule(String address) {
		servers().remove(host(address));
	}

	public static java.util.Set<String> serverHosts() {
		return servers().keySet();
	}

	/** address == null: singleplayer or menu. */
	public static void enterServer(String address) {
		JsonObject rule = address == null ? null : serverRule(address);
		String want = rule == null ? "" : string(rule, "profile", "");
		String target = want.isEmpty() ? chosenProfile : safe(want);
		if (!target.equals(profile)) {
			saveProfile();
			loadProfile(target);
		}
		List<String> ids = new ArrayList<>();
		if (rule != null && rule.has("blocked")) for (JsonElement e : rule.getAsJsonArray("blocked")) ids.add(e.getAsString());
		Modules.applyPolicy(m -> ids.contains(m.id));
	}

	// ---- files ----

	public static String string(JsonObject o, String key, String def) {
		return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : def;
	}

	public static boolean flag(String key) {
		return global.has(key) && global.get(key).isJsonPrimitive() && global.get(key).getAsBoolean();
	}

	public static JsonArray list(String key) {
		if (!global.has(key) || !global.get(key).isJsonArray()) global.add(key, new JsonArray());
		return global.getAsJsonArray(key);
	}

	public static JsonObject read(Path p) {
		if (!Files.exists(p)) return new JsonObject();
		try {
			JsonElement e = JsonParser.parseString(Files.readString(p));
			if (e.isJsonObject()) return e.getAsJsonObject();
		} catch (IOException | RuntimeException e) {
			FgfClient.LOG.warn("{} is damaged, keeping a copy and starting fresh", p.getFileName());
			try {
				Files.copy(p, p.resolveSibling(p.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {
				// the copy is only a courtesy
			}
		}
		return new JsonObject();
	}

	public static synchronized void write(Path p, JsonElement e) {
		try {
			Files.createDirectories(p.getParent());
			Path tmp = p.resolveSibling(p.getFileName() + ".tmp");
			Files.writeString(tmp, GSON.toJson(e));
			Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException ex) {
			FgfClient.LOG.error("Could not write {}", p.getFileName(), ex);
		}
	}
}
