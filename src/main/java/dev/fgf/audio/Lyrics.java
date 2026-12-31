package dev.fgf.audio;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Timed lyrics. Word times come from the file if it has them, otherwise they are spread over the line by length and marked as estimated. */
public record Lyrics(List<Line> lines, boolean exactWords) {
	public static final Lyrics NONE = new Lyrics(List.of(), false);

	public record Word(double start, double end, String text) {
	}

	public record Line(double start, double end, String text, List<Word> words) {
	}

	private static final Pattern STAMP = Pattern.compile("\\[(\\d{1,3}):(\\d{1,2}(?:[.:]\\d{1,3})?)]"), WORD = Pattern.compile("<(\\d{1,3}):(\\d{1,2}(?:[.:]\\d{1,3})?)>([^<]*)");

	private static double seconds(String min, String sec) {
		return Integer.parseInt(min) * 60 + Double.parseDouble(sec.replace(':', '.'));
	}

	/** Reads LRC text. Lines can carry several stamps, stamps inside a line give word times. */
	public static Lyrics parse(String lrc) {
		record Raw(double at, String text) {
		}
		List<Raw> raw = new ArrayList<>();
		for (String s : lrc.split("\\R")) {
			Matcher m = STAMP.matcher(s);
			List<Double> at = new ArrayList<>();
			int end = 0;
			while (m.find() && m.start() == end) {
				at.add(seconds(m.group(1), m.group(2)));
				end = m.end();
				while (end < s.length() && s.charAt(end) == ' ' && end + 1 < s.length() && s.charAt(end + 1) == '[') end++;
				m.region(end, s.length());
			}
			String text = s.substring(end).strip();
			for (double t : at) raw.add(new Raw(t, text));
		}
		raw.sort(Comparator.comparingDouble(Raw::at));
		List<Line> lines = new ArrayList<>();
		boolean exact = false;
		for (int i = 0; i < raw.size(); i++) {
			Raw r = raw.get(i);
			double next = i + 1 < raw.size() ? raw.get(i + 1).at : r.at + 6;
			if (r.text.isEmpty()) continue; // pause, the line before ends there
			List<Word> words = new ArrayList<>();
			Matcher m = WORD.matcher(r.text);
			while (m.find()) {
				double t = seconds(m.group(1), m.group(2));
				if (!words.isEmpty()) {
					Word last = words.removeLast();
					words.add(new Word(last.start, t, last.text));
				}
				if (!m.group(3).isBlank()) words.add(new Word(t, next, m.group(3).strip()));
			}
			if (!words.isEmpty()) exact = true;
			else words = spread(r.text, r.at, next);
			String plain = r.text.replaceAll("<[^>]*>", "").replaceAll("\\s+", " ").strip();
			lines.add(new Line(r.at, words.getLast().end, plain, words));
		}
		return new Lyrics(List.copyOf(lines), exact);
	}

	/** Sung time follows syllables, not letters. */
	static int syllables(String word) {
		int n = 0;
		boolean vowel = false;
		for (int i = 0; i < word.length(); ) {
			int c = word.codePointAt(i);
			i += Character.charCount(c);
			if (c >= 0x3040 && c <= 0x9FFF || c >= 0xAC00 && c <= 0xD7A3) { // Japanese, Chinese, Korean: one sign, one syllable
				n++;
				vowel = false;
				continue;
			}
			boolean v = "aeiouyäöüàáâãåèéêëìíîïòóôõùúûæøœаеёиоуыэюя".indexOf(Character.toLowerCase(c)) >= 0;
			if (v && !vowel) n++;
			vowel = v;
		}
		String w = word.toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}]", "");
		if (n > 1 && w.length() > 3 && w.endsWith("e") && !w.endsWith("le") && !w.endsWith("ee")) n--; // "love", "time"
		return Math.max(1, n);
	}

	private static List<Word> spread(String text, double start, double next) {
		String[] parts = text.split("\\s+");
		double[] weight = new double[parts.length];
		double total = 0;
		for (int i = 0; i < parts.length; i++) total += weight[i] = syllables(parts[i]) + 0.3;
		double span = Math.min(Math.max(0.2, next - start) * 0.94, total * 0.3 + 0.2), at = start; // singers rarely stretch words over a long gap
		List<Word> out = new ArrayList<>();
		for (int i = 0; i < parts.length; i++) {
			double d = span * weight[i] / total;
			out.add(new Word(at, at + d, parts[i]));
			at += d;
		}
		return out;
	}

	/** The longest a word waits for the voice. */
	public static final double WAIT = 0.45;

	/**
	 * How many words of the line are sung at this time. Word times from the file are used as they are. Estimated ones also wait for
	 * the voice in the sound (voice = false while nobody is heard singing), never longer than WAIT and never before their time.
	 */
	public int sung(Line line, double t, boolean voice, int before) {
		int n = Math.max(0, before);
		while (n < line.words().size()) {
			double at = line.words().get(n).start();
			if (t < at || !exactWords && !voice && t < at + WAIT) break;
			n++;
		}
		return n;
	}

	/** Index of the last line that started, -1 before the first. */
	public int at(double time) {
		int lo = 0, hi = lines.size() - 1, found = -1;
		while (lo <= hi) {
			int mid = lo + hi >>> 1;
			if (lines.get(mid).start <= time) {
				found = mid;
				lo = mid + 1;
			} else hi = mid - 1;
		}
		return found;
	}

	/** Best match of a LRCLIB answer (one object or a list), null if none has times or fits the length. */
	public static String pick(String json, double length) {
		JsonElement e = JsonParser.parseString(json);
		JsonArray all = new JsonArray();
		if (e.isJsonArray()) all = e.getAsJsonArray();
		else all.add(e);
		String best = null;
		double off = 6; // another version of the song would run out of time
		for (JsonElement x : all) {
			if (!x.isJsonObject()) continue;
			JsonObject o = x.getAsJsonObject();
			if (!o.has("syncedLyrics") || o.get("syncedLyrics").isJsonNull()) continue;
			double d = length <= 0 || !o.has("duration") || o.get("duration").isJsonNull() ? 0 : Math.abs(o.get("duration").getAsDouble() - length);
			if (d < off) {
				off = d;
				best = o.get("syncedLyrics").getAsString();
			}
		}
		return best;
	}
}
