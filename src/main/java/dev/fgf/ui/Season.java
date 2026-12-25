package dev.fgf.ui;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

/** Decoration for the days of the year. It comes and goes by the date. */
public final class Season {
	public enum Kind {
		NONE(""), CHRISTMAS("Merry Christmas"), NEW_YEAR("Happy New Year"), THANKSGIVING("Happy Thanksgiving"), SUMMER("Summer time");
		public final String greeting;

		Kind(String greeting) {
			this.greeting = greeting;
		}
	}

	/** 0 = by date, 1 = always Christmas, 2 = never, then New Year, Thanksgiving, summer. */
	public static int mode;
	private static final int[] BULBS = {0xFFF2503F, 0xFFF6C453, 0xFF5DBB63, 0xFF5AB4E0, 0xFFF08A3C};

	private Season() {
	}

	/** Christmas until 27 December, New Year from 28 December to 2 January, Thanksgiving in the week of the fourth Thursday of November, summer from June to August. */
	public static Kind at(LocalDate d) {
		int m = d.getMonthValue(), day = d.getDayOfMonth();
		if (m == 12) return day <= 27 ? Kind.CHRISTMAS : Kind.NEW_YEAR;
		if (m == 1 && day <= 2) return Kind.NEW_YEAR;
		if (m == 11) {
			LocalDate thursday = d.with(TemporalAdjusters.dayOfWeekInMonth(4, DayOfWeek.THURSDAY));
			return !d.isBefore(thursday.minusDays(3)) && !d.isAfter(thursday.plusDays(3)) ? Kind.THANKSGIVING : Kind.NONE;
		}
		return m >= 6 && m <= 8 ? Kind.SUMMER : Kind.NONE;
	}

	public static Kind now() {
		return switch (mode) {
			case 0 -> at(LocalDate.now());
			case 1 -> Kind.CHRISTMAS;
			case 3 -> Kind.NEW_YEAR;
			case 4 -> Kind.THANKSGIVING;
			case 5 -> Kind.SUMMER;
			default -> Kind.NONE;
		};
	}

	static int scene(Kind k, int plain) {
		return k == Kind.CHRISTMAS ? 6 : k == Kind.NEW_YEAR ? 7 : plain;
	}

	/** Menu scene of a season. */
	public static int scene(Kind k) {
		return scene(k, 0);
	}

	/** Sky of a season. */
	public static int sky(Kind k) {
		return k == Kind.CHRISTMAS ? 1 : k == Kind.NEW_YEAR ? 31 : SKY;
	}

	/** Sky outside the seasons. */
	private static final int SKY = 22;

	/** Christmas by the calendar. */
	public static boolean date() {
		return at(LocalDate.now()) == Kind.CHRISTMAS;
	}

	/** Christmas decoration is shown. */
	public static boolean on() {
		return now() == Kind.CHRISTMAS;
	}

	/** Light string that hangs in arcs from an upper edge. The bulbs light up in turns. */
	public static void lights(Draw d, float x, float y, float w, float time) {
		int arcs = Math.max(2, Math.round(w / 92));
		float aw = w / arcs, sag = 7;
		int k = 0;
		for (int a = 0; a < arcs; a++) {
			float px = x + a * aw, py = y;
			for (int i = 1; i <= 8; i++) {
				float t = i / 8f, nx = x + (a + t) * aw, ny = y + sag * 4 * t * (1 - t);
				d.line(px, py, nx, ny, 0.9f, 0xFF1D3B2C);
				if (i % 2 == 1) {
					int c = BULBS[k % BULBS.length];
					float lit = Anim.enabled ? 0.45f + 0.55f * Anim.clamp01(0.5f + 0.9f * (float) Math.sin(time * 1.9f + k * 1.7f)) : 1;
					float bx = (px + nx) / 2, by = (py + ny) / 2 + 2.6f;
					d.glow(bx - 1.6f, by - 1.6f, 3.2f, 4.4f, 1.6f, 7, Theme.alpha(c, 0.55f * lit));
					d.rect(bx - 0.9f, by - 2.2f, 1.8f, 1.6f, 0.3f, 0xFF1D3B2C);
					d.rect(bx - 1.6f, by - 1f, 3.2f, 4.6f, 1.6f, Theme.mix(Theme.mix(c, 0xFF000000, 0.55f), Theme.mix(c, 0xFFFFFFFF, 0.25f), lit));
					k++;
				}
				px = nx;
				py = ny;
			}
		}
	}

	/** Snow lying on an upper edge. */
	public static void snowEdge(Draw d, float x, float y, float w) {
		for (int i = 0; i * 11 < w - 8; i++) {
			float r = 3 + 2.4f * hash(i * 7 + 3), bx = x + 4 + i * 11 + 3 * hash(i);
			d.rect(bx - 1, y - r * 0.62f, Math.min(15, x + w - bx - 3), r * 1.15f, r * 0.55f, 0xFFF3F8FA);
		}
	}

	/** Falling flakes over a whole area, pure function of time. */
	public static void flakes(Draw d, float w, float h, float time, int count, float strength) {
		for (int i = 0; i < count; i++) {
			float z = 0.35f + 0.65f * hash(i * 3 + 1), speed = 14 + 26 * z;
			float y = (hash(i * 5 + 2) * h + time * speed) % (h + 12) - 6;
			float x = Math.floorMod((int) ((hash(i) * w + Math.sin(time * 0.6 + i) * 14 + time * 7 * z) * 8), (int) (w * 8)) / 8f;
			d.circle(x, y, 0.7f + 1.5f * z, Theme.alpha(0xFFFFFFFF, strength * z));
		}
	}

	private static float hash(int i) {
		int h = i * 0x9E3779B1;
		h ^= h >>> 15;
		h *= 0x85EBCA77;
		return (h >>> 8 & 0xFFFF) / 65535f;
	}
}
