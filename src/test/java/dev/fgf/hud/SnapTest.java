package dev.fgf.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SnapTest {
	@Test
	void placeAndShareAreReverse() {
		for (float fraction : new float[]{-1, 0, 0.5f, 1})
			for (float at : new float[]{0, 17, 300, 759})
				assertEquals(at, Snap.place(Snap.share(at, 960, 120, fraction), 960, 120, fraction), 0.01f, "anchor " + fraction + " at " + at);
		// a part anchored in the middle stays centred when its text grows
		double v = Snap.share(430, 960, 100, 0.5f);
		assertEquals(410, Snap.place(v, 960, 140, 0.5f), 0.01f);
		// left alone, a part keeps the edge it is near when its text grows or shrinks
		assertEquals(150, Snap.place(Snap.share(150, 960, 100, -1), 960, 160, -1), 0.01f);
		assertEquals(900, Snap.place(Snap.share(800, 960, 100, -1), 960, 160, -1) + 160, 0.01f);
				// nothing ever leaves the screen
		assertEquals(840, Snap.place(1, 960, 120, 0), 0.01f);
	}

	@Test
	void nearestLineWinsAndGridFills() {
		float[][] others = {{100, 50}};
		var hit = Snap.snap(102, 30, 960, others, 0, 4);
		assertEquals(100, hit.pos(), 0.001f);
		assertEquals(100, hit.line(), 0.001f);
		assertEquals(464, Snap.snap(466, 32, 960, others, 0, 4).pos(), 0.001f); // centre
		assertEquals(153, Snap.snap(154, 30, 960, others, 0, 4).pos(), 0.001f); // gap of 3 behind the other part
		var free = Snap.snap(303, 30, 960, others, 10, 4);
		assertEquals(300, free.pos(), 0.001f);
		assertTrue(Float.isNaN(free.line()));
	}

	@Test
	void aSelectionStaysOnTheScreen() {
		assertEquals(-20, Snap.clamp(-90, 20, 100, 960), 0.001f);
		assertEquals(860, Snap.clamp(2000, 20, 100, 960), 0.001f);
		assertEquals(5, Snap.clamp(5, 20, 100, 960), 0.001f);
	}
}
