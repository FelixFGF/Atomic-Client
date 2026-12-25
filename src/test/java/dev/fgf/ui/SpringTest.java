package dev.fgf.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SpringTest {
	@Test
	void settlesAtEveryFrameRate() {
		for (int fps : new int[]{10, 30, 60, 240, 5000}) {
			Spring s = Spring.bouncy(0);
			float top = 0;
			for (int i = 0; i < fps * 3; i++) top = Math.max(top, s.to(1, 1f / fps));
			assertEquals(1, s.value, 0.01f, fps + " fps");
			assertTrue(top < 1.6f, "overshoot " + top + " at " + fps);
		}
	}
}
