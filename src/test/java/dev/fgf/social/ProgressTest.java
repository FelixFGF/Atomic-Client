package dev.fgf.social;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProgressTest {
	@Test
	void freeRewardNeedsOnlyTheTier() {
		var r = new Progress.Reward(5, false, "cape", "Nebula");
		assertFalse(Progress.reached(r, 4, true));
		assertTrue(Progress.reached(r, 5, false));
	}

	@Test
	void premiumRewardNeedsTheFlagToo() {
		var r = new Progress.Reward(10, true, "hat", "Crown");
		assertFalse(Progress.reached(r, 50, false));
		assertFalse(Progress.reached(r, 9, true));
		assertTrue(Progress.reached(r, 10, true));
	}

	@Test
	void onlyOfficialAddressesOpen() {
		assertTrue(Links.official(Links.DISCORD));
		assertTrue(Links.official(Links.MODRINTH));
		assertFalse(Links.official("https://dsc.gg/atomic-client/evil"));
		assertFalse(Links.official("http://dsc.gg/atomic-client"));
		assertFalse(Links.official("https://example.com/"));
	}

	@Test
	void anUnpublishedThingIsNeverLocked() {
		assertTrue(Progress.unlocked("Some Cape Nobody Listed"));
	}
}
