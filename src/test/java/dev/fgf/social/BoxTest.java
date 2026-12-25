package dev.fgf.social;

import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BoxTest {
	private static KeyPair key() throws Exception {
		return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
	}

	@Test
	void firstMessageExchangesKeysAndArrivesSealed() throws Exception {
		UUID a = UUID.randomUUID(), b = UUID.randomUUID();
		KeyPair ka = key(), kb = key();
		Box anna = new Box(a, ka), ben = new Box(b, kb);

		String ask = anna.out(b, "secret words 🎄");
		assertTrue(ask.startsWith(Box.ASK) && ask.length() <= 160);
		var atBen = ben.in(a, ka.getPublic(), ask);
		var atAnna = anna.in(b, kb.getPublic(), atBen.reply().getFirst());
		String sealed = atAnna.reply().getFirst();
		assertTrue(sealed.startsWith(Box.SEALED));
		assertFalse(sealed.contains("secret"));
		assertEquals("secret words 🎄", ben.in(a, ka.getPublic(), sealed).text());

		// after a reconnect one side has forgotten: the next message asks again and arrives
		ben.forget(a);
		anna.forgetAll();
		var again = ben.in(a, ka.getPublic(), anna.out(b, "after"));
		var back = anna.in(b, kb.getPublic(), again.reply().getFirst());
		assertEquals("after", ben.in(a, ka.getPublic(), back.reply().getFirst()).text());
		sealed = anna.out(b, "secret words 🎄");

		// the longest message of the chat fits the limit of the relay
		assertTrue(anna.out(b, "€".repeat(160)).length() <= 800);
		// changed, reflected and plain lines give nothing
		char last = sealed.charAt(10) == 'A' ? 'B' : 'A';
		assertNull(ben.in(a, ka.getPublic(), sealed.substring(0, 10) + last + sealed.substring(11)).text());
		assertNull(anna.in(b, kb.getPublic(), sealed).text());
		assertNull(ben.in(a, ka.getPublic(), "plain text").text());
	}

	@Test
	void aKeySignedBySomebodyElseIsRefused() throws Exception {
		UUID a = UUID.randomUUID(), b = UUID.randomUUID();
		KeyPair ka = key(), stranger = key();
		Box fake = new Box(a, stranger), ben = new Box(b, key());
		assertTrue(ben.in(a, ka.getPublic(), fake.out(b, "hi")).reply().isEmpty());
	}
}
