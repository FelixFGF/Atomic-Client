package dev.fgf.look;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OutfitTest {
	private static final String OLD = "Halo;None;Guitar;Fox;None;1.0;1.0;0;;1;;;;;Plasma";

	@Test
	void styleOfTheOtherPlayer() {
		assertTrue(Outfit.decode(OLD, null).pixel, "an older version sends no style");
		assertTrue(Outfit.decode(OLD + ";", null).pixel);
		assertFalse(Outfit.decode(OLD + ";s", null).pixel);
		assertEquals("Plasma", Wear.OUTFITS[Outfit.decode(OLD + ";s;later", null).outfit]);
	}

	@Test
	void theLongestLookFitsThroughTheRelay() {
		String all = "";
		for (String[] names : new String[][]{Wear.HATS, Wear.WINGS, Wear.BACKS, Wear.PETS, Wear.OUTFITS}) all += java.util.Arrays.stream(names).max(java.util.Comparator.comparingInt(String::length)).orElseThrow() + ";";
		assertTrue(all.length() < 150, "the relay drops looks over 300 letters, capes, emotes and numbers need the rest: " + all);
	}

	@Test
	void goneThingsAreNotWorn() {
		for (String n : Wear.GONE) {
			Outfit o = Outfit.decode(n + ";None;" + n + ";None;None;1;1;0;;0", null);
			assertEquals(0, o.hat + o.back, n);
		}
		assertEquals(Wear.HATS.length, Wear.HAT_FILES.length);
		assertEquals(Wear.BACKS.length, Wear.BACK_FILES.length);
		assertEquals(Wear.PETS.length, Wear.PET_FILES.length);
		assertEquals(Wear.OUTFITS.length, Wear.OUTFIT_FILES.length);
	}
}
