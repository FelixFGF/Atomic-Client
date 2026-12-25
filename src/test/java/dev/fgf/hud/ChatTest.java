package dev.fgf.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatTest {
	@Test
	void atomicSignKeepsMentions() {
		assertTrue(Chat.mentions("12:34 ⚛ <Anna> @Felix hi", "Felix"));
		assertEquals("Anna", Chat.sender("12:34 ⚛ <Anna> hi"));
		assertEquals("Anna", Chat.sender("[VIP] Anna: hi"));
	}
}
