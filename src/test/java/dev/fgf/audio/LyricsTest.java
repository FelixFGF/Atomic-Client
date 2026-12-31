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

	/** A pop song with a voice that sings the words of a line later than guessed: words never come before their time and follow the voice. */
	@Test
	void wordsWaitForTheVoice() {
		Lyrics l = Lyrics.parse("[00:02.00]banana banana banana banana\n[00:08.00]end\n");
		var line = l.lines().getFirst();
		double[] starts = line.words().stream().mapToDouble(Lyrics.Word::start).toArray();
		// each word is really sung 0.25 s after the guess
		BeatTracker t = new BeatTracker();
		int shown = 0;
		for (int i = 0; i < 6 * BeatTracker.RATE; i++) {
			double now = (double) i / BeatTracker.RATE;
			boolean sings = false;
			for (double s0 : starts) sings |= now >= s0 + 0.25 && now < s0 + 0.45;
			double v = 0.02 * Math.sin(2 * Math.PI * 90 * now);
			if (sings) v += 0.3 * Math.sin(2 * Math.PI * 440 * now) + 0.2 * Math.sin(2 * Math.PI * 880 * now) + 0.1 * Math.sin(2 * Math.PI * 1760 * now);
			if (!t.add((float) v)) continue;
			int n = l.sung(line, now, now < starts[0] + 0.25 || t.voice, shown);
			for (; shown < n; shown++) {
				double late = now - (starts[shown] + 0.25);
				assertTrue(now >= starts[shown], "early");
				assertTrue(shown == 0 || late > -0.01 && late < 0.2, "word " + shown + " " + late);
			}
		}
		assertEquals(4, shown);
		assertEquals(4, Lyrics.syllables("Atomicbeat"));
		assertEquals(1, Lyrics.syllables("love"));
		assertEquals(3, Lyrics.syllables("ありが"));
	}
}
