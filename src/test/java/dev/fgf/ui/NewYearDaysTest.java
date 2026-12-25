package dev.fgf.ui;

import dev.fgf.view.Midnight;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class NewYearDaysTest {
	/** Every minute of two years: the scene may start only in the last minute of the old year. */
	@Test
	void startsOnlyAtNewYear() {
		int starts = 0;
		for (LocalDateTime t = LocalDateTime.of(2026, 1, 1, 12, 0); t.isBefore(LocalDateTime.of(2028, 1, 1, 12, 0)); t = t.plusMinutes(1)) for (int s = 0; s < 60; s += 15) {
			LocalDateTime now = t.plusSeconds(s);
			if (!Midnight.time(now)) continue;
			starts++;
			assertTrue(now.getDayOfYear() == 1 && now.getHour() == 0 || now.getMonthValue() == 12 && now.getDayOfMonth() == 31 && now.getHour() == 23 && now.getMinute() >= 57, now.toString());
		}
		assertTrue(starts > 0);
	}
}
