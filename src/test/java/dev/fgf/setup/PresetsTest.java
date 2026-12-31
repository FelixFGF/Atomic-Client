package dev.fgf.setup;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;

class PresetsTest {
	@Test
	void prettyHoldsNothingPersonalAndNoPurple() {
		var p = Presets.pretty();
		for (String id : Set.of("fake_fps", "clips", "borderless", "relay", "bow_path", "hat", "cape")) assertFalse(p.has(id), id);
		for (String c : Set.of("8876F2", "6E5BFF", "B7A8FF", "6A4FC0", "3B2A78", "9D8CFF")) assertFalse(p.toString().toUpperCase().contains(c), c);
	}
}
