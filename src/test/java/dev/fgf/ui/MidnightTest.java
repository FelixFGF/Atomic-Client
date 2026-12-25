package dev.fgf.ui;

import dev.fgf.view.Midnight;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MidnightTest {
	@Test
	void countsToTheNewYear() {
		assertEquals(-10, Midnight.since(LocalDateTime.of(2026, 12, 31, 23, 59, 50)), 0.01);
		assertEquals(0, Midnight.since(LocalDateTime.of(2027, 1, 1, 0, 0, 0)), 0.01);
		assertEquals(90, Midnight.since(LocalDateTime.of(2027, 1, 1, 0, 1, 30)), 0.01);
		assertTrue(Midnight.since(LocalDateTime.of(2026, 12, 30, 0, 0, 0)) < -86400);
		assertTrue(Midnight.since(LocalDateTime.of(2027, 7, 1, 0, 0, 0)) > 86400);
	}

	@org.junit.jupiter.api.Test
	void theYearIsRightEveryYear() {
		for (int y = 2026; y < 2060; y++) {
			org.junit.jupiter.api.Assertions.assertEquals(y + 1, dev.fgf.view.Midnight.year(java.time.LocalDate.of(y, 12, 31)));
			org.junit.jupiter.api.Assertions.assertEquals(y + 1, dev.fgf.view.Midnight.year(java.time.LocalDate.of(y + 1, 1, 1)));
		}
	}
}
