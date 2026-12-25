package dev.fgf.agent;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CommandsTest {
	private static final List<String> KNOWN = List.of("nächstes Lied", "öffne die Einstellungen", "Minimap aus", "Minimap an");

	@Test
	void takesTheReadingThatIsAKnownSentence() {
		assertEquals("Minimap aus", Commands.guess(List.of("Minimum aus", "Mini Map aus"), KNOWN));
		assertEquals("nächstes Lied", Commands.guess(List.of("nächstes Glied"), KNOWN));
		assertNull(Commands.guess(List.of("was ist das beste Schwert", "was ist das Beste"), KNOWN));
		assertNull(Commands.guess(List.of(), KNOWN));
	}
}
