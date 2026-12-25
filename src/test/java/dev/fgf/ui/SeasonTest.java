package dev.fgf.ui;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SeasonTest {
	private static void is(Season.Kind k, String... days) {
		for (String d : days) assertEquals(k, Season.at(LocalDate.parse(d)), d);
	}

	@Test
	void comesAndGoesByDate() {
		is(Season.Kind.CHRISTMAS, "2026-12-01", "2026-12-27", "2031-12-27");
		is(Season.Kind.NEW_YEAR, "2026-12-28", "2026-12-31", "2027-01-01", "2027-01-02");
		is(Season.Kind.THANKSGIVING, "2026-11-26", "2026-11-23", "2026-11-29", "2027-11-25");
		is(Season.Kind.NONE, "2027-01-03", "2026-11-22", "2026-11-30", "2026-05-31", "2026-09-01");
		is(Season.Kind.SUMMER, "2026-06-01", "2026-08-31");
	}
}
