package dev.fgf.agent;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FirstTest {
	@Test
	void oneShortSentence() {
		assertEquals("Mir geht es gut!", Agent.first("**Mir geht es gut!** Was kann ich für dich tun? Ich helfe gern."));
		assertEquals("Version 1.21.11 ist aktuell.", Agent.first("Version 1.21.11 ist aktuell. Mehr nicht."));
		assertEquals("", Agent.first("  "));
		assertTrue(Agent.first("wort ".repeat(100)).length() <= 200);
	}
}
