package dev.fgf.media;

import dev.fgf.media.ClipRules.Entry;
import dev.fgf.media.ClipRules.Kind;
import dev.fgf.media.ClipRules.Planner;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClipRulesTest {
	private static ClipRules.Settings only(Set<Kind> on, double pause) {
		return new ClipRules.Settings() {
			public boolean on(Kind k) {
				return on.contains(k);
			}

			public double before(Kind k) {
				return k.before;
			}

			public double after(Kind k) {
				return k.after;
			}

			public double pause() {
				return pause;
			}
		};
	}

	@Test
	void everythingIsOffUntilTurnedOn() {
		var p = new Planner(only(EnumSet.noneOf(Kind.class), 10), 120);
		assertFalse(p.submit(Kind.KILL, 100, 100, "", 1));
		assertNull(p.due(1000));
	}

	@Test
	void closeEventsBecomeOneClip() {
		var p = new Planner(only(EnumSet.allOf(Kind.class), 10), 120);
		assertTrue(p.submit(Kind.KILL, 100, 100, "", 1));
		assertNull(p.due(103)); // the kill's 4 s after run to 104
		assertTrue(p.submit(Kind.DEATH, 103, 103, "", 1));
		assertNull(p.due(105)); // the death pushed the end to 106
		var plan = p.due(106);
		assertNotNull(plan);
		assertEquals(91, plan.from(), 1e-9); // death at 103 minus 12 s before
		assertEquals(106, plan.to(), 1e-9);
		assertEquals(Kind.DEATH, plan.main());
		assertEquals(Set.of(Kind.KILL, Kind.DEATH), plan.kinds().keySet());
	}

	@Test
	void pauseDropsEventsAfterAClipAndLetsLaterOnesThrough() {
		var p = new Planner(only(EnumSet.allOf(Kind.class), 20), 120);
		p.submit(Kind.KILL, 100, 100, "", 1);
		assertNotNull(p.due(104));
		assertFalse(p.submit(Kind.KILL, 115, 115, "", 1)); // 11 s after the clip, pause is 20 s
		assertTrue(p.submit(Kind.KILL, 125, 125, "", 1));
		assertNotNull(p.due(129));
	}

	@Test
	void aRowOfKillsReachesBackToTheFirstEvenWithSingleKillsOff() {
		var p = new Planner(only(EnumSet.of(Kind.MULTI), 10), 120);
		var row = new ClipRules.Streak(8);
		assertEquals(1, row.add(100));
		assertFalse(p.submit(Kind.KILL, 100, 100, "", 1));
		assertEquals(2, row.add(105));
		assertEquals(3, row.add(111));
		assertTrue(p.submit(Kind.MULTI, 111, row.first(), "", 3));
		var plan = p.due(115);
		assertEquals(100 - 10, plan.from(), 1e-9);
		assertEquals("Triple kill, mcpvp.club", ClipRules.title(plan, "mcpvp.club"));
		assertEquals(1, row.add(130)); // a long gap starts a new row
	}

	@Test
	void oneClipNeverGetsLongerThanAllowed() {
		var p = new Planner(only(EnumSet.of(Kind.KILL), 10), 30);
		for (int t = 100; t < 200; t += 3) p.submit(Kind.KILL, t, t, "", 1);
		var plan = p.due(1000);
		assertTrue(plan.to() - plan.from() <= 30 + 1e-9);
		assertEquals(199 + 4, plan.to(), 1e-9);
	}

	@Test
	void flushEndsAnOpenClipNow() {
		var p = new Planner(only(EnumSet.of(Kind.DEATH), 10), 120);
		p.submit(Kind.DEATH, 50, 50, "", 1);
		var plan = p.flush(52);
		assertEquals(52, plan.to(), 1e-9);
		assertFalse(p.pending());
	}

	@Test
	void namesSayWhatAndWhere() {
		var p = new Planner(only(EnumSet.allOf(Kind.class), 10), 120);
		p.submit(Kind.BOSS, 10, 10, "Ender Dragon", 1);
		assertEquals("Ender Dragon killed, Lab", ClipRules.title(p.due(100), "Lab"));
		assertEquals("Kill", ClipRules.title(new ClipRules.Plan(0, 1, java.util.Map.of(Kind.KILL, ""), 1), ""));
		assertEquals("Atomic mcpvp.club25565", ClipRules.fileSafe("Atomic: mcpvp.club:25565?"));
	}

	@Test
	void storageLimitRemovesOnlyOldAutomaticClipsThatAreNotFavourites() {
		List<Entry> all = List.of(
				new Entry("old-auto", 400, 1, true, false),
				new Entry("old-fav", 400, 2, true, true),
				new Entry("manual", 400, 3, false, false),
				new Entry("new-auto", 400, 4, true, false));
		assertEquals(List.of("old-auto"), ClipRules.trim(all, 1200));
		assertEquals(List.of("old-auto", "new-auto"), ClipRules.trim(all, 100)); // the rest cannot be removed
		assertEquals(List.of(), ClipRules.trim(all, 5000));
		assertEquals(List.of(), ClipRules.trim(all, 0)); // 0 = no limit
	}

	@Test
	void pausesAreCutOutOfTimesAndExpressions() {
		var gaps = List.of(new double[]{10, 15}, new double[]{20, 22});
		assertEquals(5, ClipRules.shift(5, gaps), 1e-9);
		assertEquals(-1, ClipRules.shift(12, gaps), 1e-9);
		assertEquals(10 + 1, ClipRules.shift(16, gaps), 1e-9);
		assertEquals(30 - 7, ClipRules.shift(30, gaps), 1e-9);
		assertEquals("not(between(t,10.000,15.000)+between(t,20.000,22.000))", ClipRules.keep(gaps));
	}
}
