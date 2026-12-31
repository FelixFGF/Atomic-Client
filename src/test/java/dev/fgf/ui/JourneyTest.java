package dev.fgf.ui;

import dev.fgf.social.Progress;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JourneyTest {
	@Test
	void barFillsOverAllTiersThenPerStar() {
		assertEquals(0, BattlePassPage.fill(0));
		assertEquals(0.5f, BattlePassPage.fill(25_000), 1e-4);
		assertEquals(0, BattlePassPage.fill(50_000), 1e-4);
		assertEquals(0.5f, BattlePassPage.fill(50_000 + 25_000 + 12_500), 1e-4);
	}

	@Test
	void everyRewardOfATierHasItsPlace() {
		float[] at = new float[Progress.TIERS + 2];
		BattlePassPage.columns(List.of(new Progress.Reward(1, false, "hat", "A"), new Progress.Reward(1, false, "hat", "B"), new Progress.Reward(1, true, "hat", "C"), new Progress.Reward(100, true, "hat", "D")), at);
		float one = at[3] - at[2];
		assertEquals(2 * one, at[2] - at[1]);
		assertEquals(one, at[101] - at[100]);
		assertEquals(101 * one, at[101]);
	}
}
