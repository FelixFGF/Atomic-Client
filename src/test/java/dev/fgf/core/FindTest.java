package dev.fgf.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FindTest {
	private static float f(String q, String... texts) {
		float[] w = new float[texts.length];
		java.util.Arrays.fill(w, 1);
		return Find.score(q, texts, w);
	}

	@Test
	void understandsWhatPeopleType() {
		String outline = "block outline block rahmen";
		assertTrue(f("overlay", outline, "block overlay hitbox") > 0);
		assertTrue(f("Block Overlay", outline, "block overlay hitbox") > 0);
		assertTrue(f("RAHMEN block", outline) > 0, "any order, any case");
		assertTrue(f("blokc", outline) > 0, "swapped letters");
		assertTrue(f("Flügel", "wings fluegel") > 0);
		assertTrue(f("fluegel", Find.plain("Flügel")) > 0);
		assertTrue(f("lights at the feed", "feet particles lights") > 0, "filler words and a slip");
		assertEquals(0, f("block banane", outline), "every word has to fit");
		assertEquals(0, f("", outline));
		assertEquals(0, f("xy", outline));
		assertTrue(f("block", "block outline") > f("bloc", "block outline"));
		assertEquals(1, Find.mistakes("totme", "totem"));
	}
}
