package dev.fgf.media;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class AudioRingTest {
	private static final long S = 1_000_000_000L;

	@Test
	void sourcesMixByTimeAndGapsStaySilent() {
		var ring = new AudioRing(10, 2, 0); // 10 frames a second, 2 seconds
		ring.add(S / 2, new short[]{100, 200, 100, 200}, 2);
		ring.add(S / 2, new short[]{5, 32767}, 1);
		byte[] out = ring.read(S / 5, S); // frames 2..10
		assertEquals(8 * 4, out.length);
		assertEquals(0, out[0]);
		assertEquals(105, out[3 * 4]); // frame 5, left
		assertArrayEquals(new byte[]{(byte) 0xff, 0x7f}, new byte[]{out[3 * 4 + 2], out[3 * 4 + 3]}); // clipped, not wrapped
		assertEquals(100, out[4 * 4]);
		assertEquals(0, out[5 * 4]);
	}

	@Test
	void oldSoundDoesNotComeRound() {
		var ring = new AudioRing(10, 2, 0);
		ring.add(0, new short[]{9, 9}, 1);
		ring.add(5 * S, new short[]{7, 7}, 1);
		byte[] out = ring.read(3 * S, 6 * S);
		assertEquals(7, out[20 * 4]);
		for (int i = 0; i < 20; i++) assertEquals(0, out[i * 4], "frame " + i);
	}
}
