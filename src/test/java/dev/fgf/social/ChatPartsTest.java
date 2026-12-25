package dev.fgf.social;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatPartsTest {
	@Test
	void piecesFitOldClientsAndLinksStayWhole() {
		var parts = Chats.parts("word ".repeat(90).strip() + " " + "x".repeat(400));
		assertTrue(parts.stream().allMatch(p -> p.length() <= 160), parts.toString());
		assertEquals(90, parts.stream().mapToInt(p -> p.split("word", -1).length - 1).sum());
		String link = "https://example.org/" + "a".repeat(200);
		assertTrue(Chats.parts("look " + link).contains(link));
	}
}
