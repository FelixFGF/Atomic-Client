package dev.fgf.look;

import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PetTest {
	@Test
	void everyKindHasABodyAndDoesSeveralThings() {
		for (int k = 1; k < Wear.PETS.length; k++) {
			assertNotNull(Pet.body(k));
			var seen = EnumSet.noneOf(Pet.Act.class);
			for (int s = 0; s < 400; s++) seen.add(Pet.choose(Pet.seed(new UUID(5, k)), k, s, 300, false));
			assertTrue(seen.size() >= 2, Wear.PETS[k] + " " + seen);
			assertFalse(seen.contains(Pet.Act.FOLLOW));
		}
	}

	@Test
	void sleepsWhenTheOwnerStandsLong() {
		assertEquals(Pet.Act.SLEEP, Pet.choose(1, 4, 2, 1000, false));
		assertNotEquals(Pet.Act.SLEEP, Pet.choose(1, 4, 2, 0, false));
	}

	@Test
	void bothSidesSeeTheSameGame() {
		var seen = EnumSet.noneOf(Pet.Act.class);
		for (long t = 0; t < 16000; t += 160) {
			Pet.Act g = Pet.game(12345, 67890, t);
			assertEquals(g, Pet.game(67890, 12345, t + 159));
			if (g != null) seen.add(g);
		}
		assertEquals(EnumSet.of(Pet.Act.CHASE, Pet.Act.SNIFF, Pet.Act.NEAR, Pet.Act.NAP), seen);
	}

	@Test
	void pairsAreMutualAndDoNotDependOnTheOrder() {
		var r = new java.util.Random(4);
		for (int round = 0; round < 500; round++) {
			int n = 1 + r.nextInt(8);
			double[] a = new double[n * 2], b = new double[n * 2];
			long[] sa = new long[n], sb = new long[n];
			for (int i = 0; i < n; i++) {
				sa[i] = sb[n - 1 - i] = 100 + r.nextInt(1000) * 10L + i;
				a[i * 2] = b[(n - 1 - i) * 2] = r.nextInt(12); // whole numbers: many equal distances
				a[i * 2 + 1] = b[(n - 1 - i) * 2 + 1] = r.nextInt(12);
			}
			int[] wa = new int[n], wb = new int[n];
			Pet.pairs(a, sa, n, wa);
			Pet.pairs(b, sb, n, wb);
			for (int i = 0; i < n; i++) {
				if (wa[i] >= 0) assertEquals(i, wa[wa[i]]);
				assertEquals(wa[i], wb[n - 1 - i] < 0 ? -1 : n - 1 - wb[n - 1 - i]);
			}
		}
	}
}
