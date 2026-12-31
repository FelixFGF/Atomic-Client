package dev.fgf.hud;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemLockTest {
	@Test
	void onlyLockedItemsAreHeldBack() {
		var locked = Set.of("minecraft:diamond_sword");
		assertTrue(ItemLock.stops(locked, "minecraft:diamond_sword", true));
		assertFalse(ItemLock.stops(locked, "minecraft:dirt", true));
		assertFalse(ItemLock.stops(locked, "minecraft:diamond_sword", false));
	}

	@Test
	void searchFindsBothLanguagesAndTheId() {
		String[] names = {"minecraft:diamond_sword", "Diamond Sword", "Diamantschwert"};
		assertTrue(ItemLock.matches("diamond sword", names));
		assertTrue(ItemLock.matches("SCHWERT", names));
		assertTrue(ItemLock.matches("diamond_sw", names));
		assertFalse(ItemLock.matches("apfel", names));
	}
}
