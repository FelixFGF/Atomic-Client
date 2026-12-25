package dev.fgf.view;

import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DayClockTest {
	@Test
	void noonMidnightMorning() {
		assertEquals(6000, DayClock.ticks(LocalTime.NOON));
		assertEquals(18000, DayClock.ticks(LocalTime.MIDNIGHT));
		assertEquals(0, DayClock.ticks(LocalTime.of(6, 0)));
	}
}
