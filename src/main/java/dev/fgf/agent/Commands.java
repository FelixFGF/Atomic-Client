package dev.fgf.agent;

import dev.fgf.audio.Music;
import dev.fgf.core.Category;
import dev.fgf.core.Config;
import dev.fgf.core.Module;
import dev.fgf.core.Modules;
import dev.fgf.core.T;
import dev.fgf.look.Emotes;
import dev.fgf.perf.FrameStats;
import dev.fgf.ui.OverlayScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerList;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Sentences the client understands by itself, without any AI service. German and English, small hearing mistakes are fine. */
public final class Commands {
	private static final Set<String> ON = Set.of("an", "ein", "on", "aktiviere", "aktivieren", "einschalten", "anschalten", "enable"), OFF = Set.of("aus", "ab", "off", "deaktiviere", "deaktivieren", "ausschalten", "abschalten", "disable"),
			FILL = Set.of("mach", "mache", "schalte", "schalt", "bitte", "den", "die", "das", "der", "mal", "the", "turn", "switch", "please", "make", "my", "mein", "meine", "meinen");

	private Commands() {
	}

	static String plain(String s) {
		return s.toLowerCase(Locale.ROOT).replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss").replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").strip();
	}

	/** 1 for equal words, 0 for nothing in common. */
	static float alike(String a, String b) {
		if (a.equals(b)) return 1;
		int[] row = new int[b.length() + 1];
		for (int j = 0; j <= b.length(); j++) row[j] = j;
		for (int i = 1; i <= a.length(); i++) {
			int corner = row[0];
			row[0] = i;
			for (int j = 1; j <= b.length(); j++) {
				int up = row[j];
				row[j] = Math.min(Math.min(row[j], row[j - 1]) + 1, corner + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
				corner = up;
			}
		}
		return 1 - (float) row[b.length()] / Math.max(1, Math.max(a.length(), b.length()));
	}

	/** Best fitting name, or -1 when nothing is close enough or two names fit equally well. */
	static int find(String said, List<String> names) {
		int best = -1;
		float top = 0.74f;
		boolean twice = false;
		for (int i = 0; i < names.size(); i++) {
			String n = plain(names.get(i));
			if (n.isEmpty()) continue;
			float f = Math.max(alike(said, n), alike(said.replace(" ", ""), n.replace(" ", "")));
			if (f > top + 0.001f) {
				top = f;
				best = i;
				twice = false;
			} else if (best >= 0 && Math.abs(f - top) <= 0.001f) twice = true;
		}
		return twice ? -1 : best;
	}

	private static boolean has(String s, String... words) {
		for (String w : words) if ((" " + s + " ").contains(" " + w + " ")) return true;
		return false;
	}

	/** Sentences for the word list of the recognizer. */
	static List<String> phrases(boolean german) {
		List<String> l = new ArrayList<>(german
				? List.of("nächstes Lied", "voriges Lied", "Musik pause", "Musik weiter", "wie heißt das Lied", "öffne die Einstellungen", "öffne den Kleiderschrank", "öffne die Freunde", "öffne die Mods", "öffne die Wegpunkte",
				"wie spät ist es", "wo bin ich", "wie viel FPS habe ich", "wie ist mein Ping", "was kannst du", "Stopp", "abbrechen", "danke")
				: List.of("next song", "previous song", "pause the music", "resume the music", "what song is this", "open the settings", "open the wardrobe", "open friends", "open the mods", "open the waypoints",
				"what time is it", "where am I", "how many FPS do I have", "what is my ping", "what can you do", "stop", "cancel", "thank you"));
		for (Module m : Modules.all()) {
			if (Agent.CLOSED.contains(m.id)) continue;
			String n = (german ? T.german(m.name) : m.name).replaceAll("[^\\p{L}\\p{N} ]", " ").replaceAll("\\s+", " ").strip();
			if (n.isEmpty()) continue;
			l.add(german ? n + " an" : n + " on");
			l.add(german ? n + " aus" : n + " off");
			l.add(german ? "mach " + n + " an" : "turn on " + n);
			l.add(german ? "mach " + n + " aus" : "turn off " + n);
		}
		for (var e : Emotes.ALL) l.add((german ? "Emote " : "emote ") + e.name.replaceAll("[^\\p{L}\\p{N} ]", " ").strip());
		return l;
	}

	/** The known sentence that one of these readings sounds like, or null. */
	static String guess(List<String> heard, List<String> known) {
		String best = null;
		float top = 0.77f;
		for (String h : heard) for (String k : known) {
			String a = plain(h), b = plain(k);
			float f = Math.max(alike(a, b), alike(a.replace(" ", ""), b.replace(" ", "")));
			if (f > top) {
				top = f;
				best = k;
			}
		}
		return best;
	}

	/** Does it and returns the spoken answer. Null: not one of these sentences. */
	static String run(String said) {
		var mc = Minecraft.getInstance();
		String s = plain(said);
		if (has(s, "naechstes lied", "naechster song", "next song", "skip")) return music(Music::next, "Next song");
		if (has(s, "voriges lied", "letztes lied", "previous song")) return music(Music::previous, "Previous song");
		if (has(s, "musik pause", "pause the music", "musik stopp", "musik aus")) return music(() -> {
			if (Music.playing()) Music.playPause();
		}, "Paused");
		if (has(s, "musik weiter", "resume the music", "musik an")) return music(() -> {
			if (!Music.playing()) Music.playPause();
		}, "Playing");
		if (has(s, "wie heisst das lied", "welches lied", "what song")) return Music.active() ? Music.title() + ", " + Music.artist() : T.t("No song is playing");
		if (has(s, "wie spaet", "what time")) return LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
		if (has(s, "wo bin ich", "where am i") && mc.player != null) return "X " + mc.player.getBlockX() + ", Y " + mc.player.getBlockY() + ", Z " + mc.player.getBlockZ();
		if (has(s, "fps")) return FrameStats.fps + " FPS";
		if (has(s, "ping") && mc.player != null) {
			var i = mc.player.connection.getPlayerInfo(mc.player.getUUID());
			return i == null || mc.hasSingleplayerServer() ? T.t("You are playing alone") : i.getLatency() + " ms";
		}
		if (has(s, "was kannst du", "what can you do")) return T.t("Say for example: minimap off, next song, open the settings, or join and the name of a saved server.");
		if (has(s, "oeffne", "open", "zeig", "show")) {
			String page = has(s, "einstellungen", "settings", "optionen") ? "Start" : has(s, "kleiderschrank", "wardrobe", "cosmetics") ? "Wardrobe" : has(s, "freunde", "friends") ? "Friends" : has(s, "mods") ? "Mods" : has(s, "wegpunkte", "waypoints") ? "Waypoints" : null;
			if (page != null) for (Category c : Category.values()) for (var p : OverlayScreen.PAGES.getOrDefault(c, List.of())) if (p.title().equals(page)) {
				mc.setScreen(OverlayScreen.at(null, c, page));
				return T.t(page);
			}
		}
		if (s.startsWith("emote ")) {
			var names = Emotes.ALL.stream().map(e -> e.name).toList();
			int i = find(s.substring(6), names);
			if (i >= 0 && mc.player != null) {
				if (mc.screen != null) mc.setScreen(null);
				Emotes.play(Emotes.ALL.get(i).id);
				return "";
			}
		}
		if (has(s, "join", "verbinde", "server", "geh auf", "gehe auf")) {
			var list = new ServerList(mc);
			list.load();
			List<String> names = new ArrayList<>();
			for (int i = 0; i < list.size(); i++) names.add(list.get(i).name);
			String n = s.replaceAll("\\b(join|verbinde|mich|mit|dem|den|server|geh|gehe|auf|the|bitte|please)\\b", " ").replaceAll("\\s+", " ").strip();
			int i = find(n, names);
			if (i >= 0) {
				Agent.offer("join_server", "address", list.get(i).ip);
				return T.t("Please confirm with a click");
			}
		}
		return module(s);
	}

	private static String music(Runnable r, String done) {
		if (!Music.active()) return T.t("No song is playing");
		r.run();
		return T.t(done);
	}

	private static String module(String s) {
		Boolean on = null;
		List<String> rest = new ArrayList<>();
		for (String w : s.split(" ")) {
			if (ON.contains(w)) on = true;
			else if (OFF.contains(w)) on = false;
			else if (!FILL.contains(w)) rest.add(w);
		}
		if (on == null || rest.isEmpty()) return null;
		List<Module> all = Modules.all().stream().filter(m -> !Agent.CLOSED.contains(m.id)).toList();
		String said;
		int i = -1;
		for (int k = 0; k < rest.size() && i < 0; k++) { // the first words are often misheard, so they may be dropped
			said = String.join(" ", rest.subList(k, rest.size()));
			i = find(said, all.stream().map(m -> T.german(m.name)).toList());
			if (i < 0) i = find(said, all.stream().map(m -> m.name).toList());
		}
		if (i < 0) return null;
		Module m = all.get(i);
		m.setEnabled(on);
		Config.save();
		return T.t(m.name) + " " + T.t(on ? "on" : "off");
	}
}
