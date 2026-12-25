package dev.fgf.audio;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LyricsTest {
	@Test
	void linesAndEstimatedWords() {
		Lyrics l = Lyrics.parse("[ti:x]\n[00:10.50]one two three\n[00:14.00]\n[01:02.25][00:20.00] again\r\nno stamp");
		assertEquals(3, l.lines().size());
		assertFalse(l.exactWords());
		assertEquals(10.5, l.lines().get(0).start());
		assertEquals(3, l.lines().get(0).words().size());
		assertTrue(l.lines().get(0).end() <= 14);
		assertEquals(62.25, l.lines().get(2).start());
		assertEquals(-1, l.at(5));
		assertEquals(0, l.at(15));
		assertEquals(2, l.at(99));
	}

	@Test
	void exactWords() {
		Lyrics l = Lyrics.parse("[00:01.00] <00:01.00> hey <00:01.40> you <00:02.00>");
		assertTrue(l.exactWords());
		assertEquals("hey you", l.lines().getFirst().text());
		assertEquals(1.4, l.lines().getFirst().words().get(0).end(), 1e-9);
		assertEquals(2.0, l.lines().getFirst().words().get(1).end(), 1e-9);
	}

	@Test
	void picksVersionWithRightLength() {
		String json = "[{\"duration\":300,\"syncedLyrics\":\"long\"},{\"duration\":181,\"syncedLyrics\":\"right\"},{\"duration\":180,\"syncedLyrics\":null}]";
		assertEquals("right", Lyrics.pick(json, 180));
		assertNull(Lyrics.pick("{\"duration\":90,\"syncedLyrics\":\"x\"}", 180));
	}
}
