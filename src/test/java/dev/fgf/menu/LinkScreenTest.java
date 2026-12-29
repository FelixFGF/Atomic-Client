package dev.fgf.menu;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LinkScreenTest {
	@Test
	void codeIsUppercaseSixCharactersNoSpaces() {
		assertEquals("ABC123", LinkScreen.clean("abc 123"));
		assertEquals("ABCDEF", LinkScreen.clean("abcdefgh"));
		assertEquals("A2B", LinkScreen.clean(" a-2_b "));
		assertEquals("", LinkScreen.clean(""));
	}
}
