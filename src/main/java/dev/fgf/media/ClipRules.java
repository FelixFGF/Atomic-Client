package dev.fgf.media;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Logic of the automatic clips without any game class: what counts, how events join to one clip, the pause, the storage limit, the names. Times are seconds on one clock. */
public final class ClipRules {
	private ClipRules() {
	}

	/** Event kinds in the order the name prefers them. */
	public enum Kind {
		BOSS("boss", "Dragon or wither killed", 20, 10),
		MULTI("multi", "Several kills in a row", 10, 4),
		WIN("win", "Round won", 15, 8),
		TOTEM("totem", "Totem used", 8, 4),
		ESCAPE("escape", "Close escape", 12, 4),
		DEATH("death", "Death", 12, 3),
		KILL("kill", "Kill", 8, 4),
		RARE("rare", "Rare drop or ancient debris", 6, 4),
		JOURNEY("journey", "New Atomic Pass level", 8, 6),
		ADVANCEMENT("advancement", "Advancement", 6, 4);

		public final String id, label;
		public final int before, after;

		Kind(String id, String label, int before, int after) {
			this.id = id;
			this.label = label;
			this.before = before;
			this.after = after;
		}

		public static Kind of(String id) {
			for (Kind k : values()) if (k.id.equals(id)) return k;
			return null;
		}
	}

	/** What the player chose for each kind. */
	public interface Settings {
		boolean on(Kind k);

		double before(Kind k);

		double after(Kind k);

		/** Seconds that must pass after a clip before the next one may start. */
		double pause();
	}

	/** One clip to save: the time span, what happened in it. */
	public record Plan(double from, double to, Map<Kind, String> kinds, int kills) {
		public Kind main() {
			return kinds.keySet().stream().min(Comparator.naturalOrder()).orElse(Kind.KILL);
		}
	}

	/** Collects events, joins close ones and keeps a pause between clips. */
	public static final class Planner {
		private final Settings s;
		private final double longest;
		private double issued = -1e12;
		private double from, to;
		private int kills;
		private Map<Kind, String> open;

		public Planner(Settings s, double longest) {
			this.s = s;
			this.longest = longest;
		}

		/** An event at this time. first = where the thing began (the first kill of a row). Returns whether it was taken. */
		public boolean submit(Kind k, double at, double first, String detail, int count) {
			if (!s.on(k)) return false;
			double a = Math.min(first, at) - s.before(k), b = at + s.after(k);
			if (open == null) {
				if (at - issued < s.pause()) return false;
				open = new EnumMap<>(Kind.class);
				from = a;
				to = b;
				kills = 0;
			} else {
				from = Math.min(from, a);
				to = Math.max(to, b);
				if (to - from > longest) from = to - longest; // never longer than allowed, the newest part stays
			}
			open.merge(k, detail == null ? "" : detail, (x, y) -> y.isEmpty() ? x : y);
			kills = Math.max(kills, count);
			return true;
		}

		/** The clip that is ready now, or null. It is ready when the last event's seconds after have passed. */
		public Plan due(double now) {
			if (open == null || now < to) return null;
			return close(now);
		}

		/** Ends an open clip right now (the world is left, the module goes off). */
		public Plan flush(double now) {
			if (open == null) return null;
			to = Math.min(to, now);
			return close(now);
		}

		private Plan close(double now) {
			var p = new Plan(from, to, new LinkedHashMap<>(open), kills);
			open = null;
			issued = now;
			return p;
		}

		public boolean pending() {
			return open != null;
		}
	}

	/** Kills close together. */
	public static final class Streak {
		private final double gap;
		private double last = -1e12, first;
		private int n;

		public Streak(double gap) {
			this.gap = gap;
		}

		/** A kill now: how many in the row so far. */
		public int add(double t) {
			if (t - last > gap) {
				n = 0;
				first = t;
			}
			last = t;
			return ++n;
		}

		public double first() {
			return first;
		}
	}

	/** The name of the clip from what happened and where. */
	public static String title(Plan p, String where) {
		Kind k = p.main();
		String d = p.kinds().get(k);
		String what = switch (k) {
			case MULTI -> switch (p.kills()) {
				case 2 -> "Double kill";
				case 3 -> "Triple kill";
				case 4 -> "Quad kill";
				case 5 -> "Penta kill";
				default -> p.kills() + " kills";
			};
			case BOSS -> d.isEmpty() ? "Boss killed" : d + " killed";
			case RARE -> d.isEmpty() ? "Rare drop" : d;
			case ADVANCEMENT -> d.isEmpty() ? "Advancement" : "Advancement: " + d;
			case JOURNEY -> d.isEmpty() ? "New Pass level" : "Pass " + d;
			case WIN -> "Round won";
			case TOTEM -> "Totem used";
			case ESCAPE -> "Close escape";
			case DEATH -> "Death";
			default -> "Kill";
		};
		return where == null || where.isBlank() ? what : what + ", " + where;
	}

	/** A name that is safe as a file name: no characters Windows refuses, no colon of a port. */
	public static String fileSafe(String s) {
		String t = s.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "").replaceAll("\\s+", " ").strip();
		return t.length() > 80 ? t.substring(0, 80).strip() : t;
	}

	/** A clip in the folder as the storage limit sees it. */
	public record Entry(String id, long size, long time, boolean auto, boolean favourite) {
	}

	/** Which clips to delete so that all together fit the limit. Only automatic clips that are not favourites, oldest first. */
	public static List<String> trim(List<Entry> all, long limit) {
		long total = all.stream().mapToLong(Entry::size).sum();
		var out = new ArrayList<String>();
		if (limit <= 0) return out;
		for (Entry e : all.stream().filter(e -> e.auto() && !e.favourite()).sorted(Comparator.comparingLong(Entry::time)).toList()) {
			if (total <= limit) break;
			out.add(e.id());
			total -= e.size();
		}
		return out;
	}

	/** Seconds in the finished video for a time in the video as recorded, with the pauses (start, end in seconds) cut out. -1 if it lies inside a pause. */
	public static double shift(double t, List<double[]> pauses) {
		double lost = 0;
		for (double[] g : pauses) {
			if (t >= g[1]) lost += g[1] - g[0];
			else if (t > g[0]) return -1;
		}
		return t - lost;
	}

	/** ffmpeg expression for select and aselect that drops the pauses. */
	public static String keep(List<double[]> pauses) {
		var sb = new StringBuilder("not(");
		for (int i = 0; i < pauses.size(); i++) sb.append(i > 0 ? "+" : "").append(String.format(java.util.Locale.ROOT, "between(t,%.3f,%.3f)", pauses.get(i)[0], pauses.get(i)[1]));
		return sb.append(')').toString();
	}
}
