package dev.fgf.social;

import org.junit.jupiter.api.Test;

import static dev.fgf.social.Beta.Answer.*;
import static dev.fgf.social.Beta.Entry.*;
import static dev.fgf.social.Beta.decide;
import static org.junit.jupiter.api.Assertions.assertEquals;

class BetaTest {
	static final long NOW = 1_800_000_000_000L, DAY = 86_400_000L;

	@Test
	void entrance() {
		assertEquals(IN, decide(false, false, GOT, false, false, 0, NOW), "version without Beta");
		assertEquals(IN, decide(true, true, NONE, false, false, 0, NOW), "owner");
		assertEquals(CHECKING, decide(true, false, PENDING, false, false, 0, NOW));
		assertEquals(LINK, decide(true, false, GOT, false, true, 0, NOW));
		assertEquals(ROLE, decide(true, false, GOT, true, false, 0, NOW));
		assertEquals(IN, decide(true, false, GOT, true, true, 0, NOW));
		assertEquals(IN, decide(true, false, NONE, false, false, NOW - 6 * DAY, NOW), "offline within 7 days");
		assertEquals(OFFLINE, decide(true, false, NONE, false, false, NOW - 8 * DAY, NOW), "offline after 7 days");
		assertEquals(OFFLINE, decide(true, false, NONE, false, false, 0, NOW), "offline, never in");
	}
}
