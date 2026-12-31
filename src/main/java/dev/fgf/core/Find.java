package dev.fgf.core;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Search in the settings: several words in any order, umlauts, small typing mistakes and everyday words for things that have another name here. */
public final class Find {
	/** Everyday words, German and English, for modules. */
	private static final Map<String, String> WORDS = new HashMap<>();

	static {
		String[][] all = {
				{"outline", "block overlay hitbox rahmen umrandung kasten auswahl selection highlight kante linie ziel block outline block outline selection box"},
				{"block_edges", "block overlay kanten rand linien weisse shade umrandung edges ecken bright block edges bright outline edges"},
				{"less", "overlay feuer flammen niedrig low fire shield schild bossbar boss sicht view low fire low fire no fire overlay shield"},
				{"effect_particles", "effekt effektpartikel trankpartikel trank wirbel potion swirls effect particles colour farbe groesse ausblenden"}, {"particles", "partikel explosion rauch totem abbauen block breaking teilchen filter weg aus particle filter particle filter less particles"},
				{"totem_pop", "totem pop animation gross klein groesse size"},
				{"item_lock", "item lock sperren sperre wegwerfen fallen lassen drop q schutz sichern"},
				{"items", "schwert sword totem schild shield groesse size item gegenstand hand boden drop axt mace bogen custom"},
				{"glass_hand", "glas hand arm shader leuchten glow transparent chams glass hand chams transparent hand"}, {"hands", "hand arm schwung swing position old alte 1.8 animation schlag hand and swing old animations 1.7 swing view model"},
				{"hit_fx", "treffer hit partikel effekt kritisch"}, {"ripples", "welle wasser fadenkreuz crosshair hit ripple water waves on hits water waves shockwave"}, {"hit_sound", "treffer ton sound geraeusch"}, {"key_sounds", "tasten klick tastatur maus ton sound geraeusch clicky keystroke sounds mechanical keyboard mouse click right click tasten klick blue brown red switch typewriter"},
				{"crystals", "end crystal kristall pvp durchsichtig modell"}, {"crosshair", "fadenkreuz visier zielkreuz punkt"},
				{"bar_life", "herzen herz leben hp health hearts balken bar"}, {"bar_food", "hunger essen food keule balken bar"}, {"bar_armor", "ruestung armor balken bar"},
				{"bar_level", "level xp erfahrung experience balken bar"}, {"bar_air", "luft atem blasen bubbles unterwasser balken"}, {"hotbar", "leiste slots inventar unten clean hotbar clean hotbar"}, {"shulker_view", "shulkerbox shulker box tooltip preview peek look into boxes kiste inhalt hineinschauen vorschau contents shulker box preview shulkerbox tooltip look into box"},
				{"hud_health", "herzen leben hp zahl health"}, {"hud_saturation", "saettigung hunger essen"}, {"hud_effects", "trank potion effekt effects status wirkung"}, {"warnings", "warnung alarm wenig leben kaputt"},
				{"hud_fps", "fps bilder frames leistung"}, {"hud_ping", "ping ms latenz verbindung"}, {"hud_cps", "cps klicks clicks"}, {"hud_keys", "tasten keystrokes wasd keys"}, {"hud_combo", "combo treffer"}, {"hud_reach", "reichweite reach abstand"},
				{"hud_totem", "totem zaehler counter anzahl"}, {"hud_armor", "ruestung haltbarkeit durability armor status"}, {"armor_alarm", "ruestung kaputt warnung ton sound break breaking armor alarm low durability"}, {"hud_helmet", "helm helmet haltbarkeit"}, {"hud_chestplate", "brustplatte chestplate elytra haltbarkeit"}, {"hud_leggings", "hose leggings haltbarkeit"}, {"hud_boots", "schuhe stiefel boots haltbarkeit"}, {"hud_mainhand", "haupthand hand main hand schwert werkzeug haltbarkeit ruestung"}, {"hud_offhand", "nebenhand offhand zweite hand schild totem haltbarkeit ruestung"}, {"hud_info", "koordinaten coords xyz biom position richtung"}, {"hud_compass", "kompass richtung norden"},
				{"hud_minimap", "karte map radar minimap"}, {"waypoints", "wegpunkte marker punkt home base beam"}, {"hud_clock", "uhr zeit uhrzeit time"}, {"hud_day", "tag tage day counter"}, {"hud_memory", "ram speicher"}, {"hud_server", "ip server adresse"},
				{"hud_inventory", "inventar inventory anzeige slots rucksack"}, {"hud_pickups", "aufgehoben eingesammelt pickup log item gegenstand"}, {"hud_graph", "frametime graph fps ruckler lag diagramm"}, {"hud_death", "tod gestorben death koordinaten grab letzter tod"},
				{"hud_trip", "strecke weg gelaufen distanz spruenge jumps statistik"}, {"hud_xp", "xp erfahrung level punkte"}, {"hud_light", "licht lichtlevel light level helligkeit"}, {"hud_weather", "wetter regen sturm weather"},
				{"footprints", "fussabdruecke fussspuren spuren steps laufen"}, {"petals", "blaetter kirschbluete laub herbst konfetti leaves cherry"}, {"item_glow", "item licht strahl beam seltenheit rarity loot boden"},
				{"redstone", "signal staerke strength observer beobachter dispenser spender trichter hopper pfeil richtung redstone helper redstone helper signal strength"},
				{"chat", "nachricht message schrift chat"}, {"player_list", "tab tablist tabliste spielerliste liste"}, {"scoreboard", "sidebar punkte seite anzeige"}, {"advancements", "erfolge achievements meldung toast fortschritt"},
				{"name_tags", "nametag name schild namensschild kopf"}, {"badge", "abzeichen atom icon symbol tab developer rang f5 eigener name aura"}, {"tiers", "tier mctiers rang rank pvp tierlist ht lt"},
				{"wings", "fluegel wings drache dragon engel"}, {"hat", "hut muetze hoerner horns kopf"}, {"cape", "umhang cape mantel"}, {"back", "ruecken rucksack gitarre"}, {"pet", "haustier begleiter tier roboter pinguin"}, {"own_model", "blockbench bbmodel 3d eigenes modell"}, {"stance", "laufen gehen animation haltung schlagen schlaganimation laufanimation run walk hit attack stehen walk and hit animations walk run hit animation"},
				{"aura", "aura leuchten ring um mich glow"}, {"trail", "spur schweif trail streifen"}, {"flying_lines", "linien licht fliegen würfel leuchten lines cubes neon"}, {"path_trace", "weg pfad boden jump path spur"}, {"jump_rings", "sprung landung kreis jump circle springen"}, {"ambient", "gluehwuermchen partikel luft"}, {"emotes", "tanz tanzen dance emote"}, {"puppet", "dummy bot puppe fake spieler test"},
				{"sky", "himmel sterne aurora galaxie mond sonne skybox weihnachten"}, {"volume_clouds", "wolken clouds real clouds real volumetric clouds"}, {"time_changer", "zeit uhrzeit nacht tag day night time time of day time of day night"}, {"midnight", "silvester feuerwerk neujahr"},
				{"mist", "nebel fog farbe bunt dunst staub color violet coloured mist coloured mist fog color"}, {"fog", "nebel sicht dunst entfernung fog presets fog presets mist"}, {"no_fog", "kein nebel aus wasser unterwasser lava klare sicht underwater clear"}, {"weather", "wetter regen schnee schneefall rain snow real weather real weather rain snow"}, {"snow_cover", "schnee boden decke snow cover snow cover ground"}, {"clean_f3", "f3 debug bildschirm koordinaten sauber clean clean f3 screen clean debug screen"}, {"builder", "axiom noclip durch bloecke fliegen flugtempo geschwindigkeit kreativ creative fly speed builder flight builder noclip fly speed axiom"}, {"clear_water", "wasser durchsichtig transparent durchsehen oberflaeche water"},
				{"reflections", "spiegelung reflexion glanz nass eis wasser raytracing rtx shader boden"}, {"world_look", "farbe saettigung kontrast helligkeit filter bild world colours world colours saturation contrast filter"}, {"motion_blur", "unschaerfe verwischen bewegung"}, {"fullbright", "hell helligkeit gamma licht nacht brightness brightness gamma night vision"},
				{"music", "spotify lied song musik"}, {"now_playing", "spotify karte cover lied oben anzeige"}, {"visualizer", "equalizer balken musik visualizer equalizer bars"}, {"beat_fx", "beat takt bass puls bounce kreis kreise ringe um mich spieler wellen beat circles music pulse bass circles"}, {"feet", "fuesse fuss partikel punkte lichter aura boden lights at the feet particles foot glow sparkles around me feet particles foot aura fussleuchten leuchten am fuss feet glow"}, {"sky_lyrics", "lyrics text songtext liedtext woerter himmel"},
				{"relay", "freunde friends online atomic verbindung"}, {"world_host", "hosten welt server einladen essential lan world for friends world for friends lan essential e4mc"}, {"discord", "discord status presence discord status discord status activity rpc"}, {"voice", "voice chat sprachchat mikrofon simple lautsprecher speaker voice chat look voice chat look simple voice"}, {"hud_voice", "voice chat mikrofon mute stumm reden gruen icon symbol"},
				{"hey_atomic", "sprache mikrofon hey ki ai assistent hoeren jarvis"}, {"zoom", "vergroessern fernglas zoomify naeher"}, {"freelook", "umsehen kamera perspektive 360"}, {"arrival", "spawn einflug animation beitreten welt arrival flight arrival flight spawn intro"}, {"calm_camera", "wackeln schaden tilt fov bobbing view calm camera calm camera no hurt cam bobbing"},
				{"sprint", "rennen toggle laufen sprinten"}, {"sneak", "schleichen ducken shift toggle"}, {"interface", "animation menue farbe design glas ton oberflaeche overlay"}, {"menu", "hauptmenue hintergrund titelbild beenden quit schliessen szene menu scenes menu scenes main menu panorama schliessanimation schliessen animation ende verlassen ausgang closing close exit shutdown ending title screen startbildschirm vanilla original minecraft menue wechseln umschalten switch"}, {"pause_menu", "escape esc pausenmenue menue pause vanilla original minecraft menue mod menu modmenu mods wechseln umschalten switch"},
				{"gui_scale", "gui groesse inventar skalierung scale kiste"}, {"flat_buttons", "knoepfe buttons vanilla menue own buttons on vanilla screens vanilla buttons style"}, {"borderless", "vollbild fullscreen fenster randlos f11"}, {"clips", "video aufnahme replay aufnehmen"}, {"picture_upload", "screenshot teilen hochladen bild"}, {"adaptive", "fps automatisch qualitaet leistung performance adaptive quality adaptive fps boost"},
		};
		for (String[] s : all) WORDS.put(s[0], s[1]);
	}

	private Find() {
	}

	public static String plain(String s) {
		return s.toLowerCase(Locale.ROOT).replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss").replaceAll("[^a-z0-9. ]", " ").replaceAll("\\s+", " ").strip();
	}

	/** How well one typed word fits a text: 1 whole word, less for the start or the middle of a word or a typing mistake, 0 not at all. */
	private static float word(String q, String text) {
		float best = 0;
		for (String w : text.split(" ")) {
			if (w.equals(q)) return 1;
			if (w.startsWith(q)) best = Math.max(best, 0.85f);
			else if (q.length() > 2 && w.contains(q)) best = Math.max(best, 0.6f);
			else if (q.length() > 3 && w.length() > 3 && q.startsWith(w)) best = Math.max(best, 0.55f); // "wegpunktmenue" finds "wegpunkt"
			else if (q.length() > 3 && Math.abs(w.length() - q.length()) < 3 && mistakes(q, w) <= (q.length() > 6 ? 2 : 1)) best = Math.max(best, 0.5f);
		}
		return best;
	}

	/** Typed wrong, missing, too many or swapped letters. */
	static int mistakes(String a, String b) {
		int[][] d = new int[a.length() + 1][b.length() + 1];
		for (int i = 0; i <= a.length(); i++) for (int j = 0; j <= b.length(); j++) {
			if (i == 0 || j == 0) {
				d[i][j] = i + j;
				continue;
			}
			int same = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
			d[i][j] = Math.min(Math.min(d[i - 1][j], d[i][j - 1]) + 1, d[i - 1][j - 1] + same);
			if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
		}
		return d[a.length()][b.length()];
	}

	/** Every typed word must fit somewhere. weights belong to the texts. 0 = no hit. */
	public static float score(String query, String[] texts, float[] weights) {
		String q = plain(query);
		String meant = q.replaceAll("\\b(a|an|the|at|of|on|in|to|my|for|with|und|der|die|das|am|an|mit|fuer|meine?)\\b", " ").strip();
		if (!meant.isEmpty()) q = meant.replaceAll(" +", " "); // filler words do not have to fit
		if (q.isEmpty()) return 0;
		float sum = 0;
		int n = 0;
		for (String w : q.split(" ")) {
			float best = 0;
			for (int i = 0; i < texts.length; i++) best = Math.max(best, word(w, texts[i]) * weights[i]);
			if (best == 0) return 0;
			sum += best;
			n++;
		}
		return sum / n;
	}

	/** A short list filter: every word of the query must appear, small typing mistakes are fine. */
	public static boolean has(String text, CharSequence query) {
		String q = plain(query.toString()).strip();
		return q.isEmpty() || score(q, new String[]{plain(text)}, new float[]{1}) > 0;
	}

	private static final Map<String, String[]> TEXTS = new HashMap<>();
	private static final float[] WEIGHTS = {10, 7, 3.5f, 2, 1};
	private static boolean german;

	private static String[] texts(Module m) {
		if (german != T.german()) {
			german = T.german();
			TEXTS.clear();
		}
		return TEXTS.computeIfAbsent(m.id, id -> {
			StringBuilder s = new StringBuilder();
			for (Setting x : m.settings) s.append(x.name).append(' ').append(T.german(x.name)).append(' ');
			return new String[]{plain(m.name + " " + T.german(m.name)), WORDS.getOrDefault(m.id, ""), plain(s.toString()), plain(m.group + " " + T.german(m.group) + " " + m.category.title + " " + T.german(m.category.title)), plain(m.desc + " " + T.german(m.desc))};
		});
	}

	public static float module(String query, Module m) {
		return score(query, texts(m), WEIGHTS);
	}

	/** The setting of the module that is meant, if it was not found by its own name. */
	public static Setting setting(String query, Module m) {
		String[] t = texts(m);
		if (score(query, new String[]{t[0], t[1]}, new float[]{1, 1}) > 0) return null;
		Setting best = null;
		float top = 0;
		for (Setting s : m.settings) for (String w : plain(query).split(" ")) {
			float f = word(w, plain(s.name + " " + T.german(s.name)));
			if (f > top) {
				top = f;
				best = s;
			}
		}
		return best;
	}

	static List<String> known() {
		return List.copyOf(WORDS.keySet());
	}
}
