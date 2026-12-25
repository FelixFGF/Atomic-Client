package dev.fgf.social;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Seals short messages between two friends. Each game makes a fresh X25519 key when it starts and hands it over signed with its
 * lasting Ed25519 key (the one the friend already knows). From both keys comes one AES-256-GCM key. The relay only sees sealed text.
 * The fresh keys are never written down, so what was sent earlier cannot be opened later.
 * Lines: "k1?" asks for the key of the other side, "k1!" answers, "e1:" is a sealed message.
 */
final class Box {
	static final String ASK = "k1?", ANSWER = "k1!", SEALED = "e1:";
	private static final int PUB = 44, SIGNATURE = 64, IV = 12, WAITING = 20;
	private static final SecureRandom RANDOM = new SecureRandom();

	/** reply: a line to send back, or null. text: a readable message that arrived, or null. */
	record Got(List<String> reply, String text) {
	}

	private final UUID me;
	private final KeyPair signing;
	private final KeyPair fresh;
	private final Map<UUID, SecretKeySpec> keys = new HashMap<>();
	private final Map<UUID, List<String>> waiting = new HashMap<>();

	Box(UUID me, KeyPair signing) {
		this.me = me;
		this.signing = signing;
		try {
			fresh = KeyPairGenerator.getInstance("X25519").generateKeyPair();
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	/** The line to send for this message. Without their key it is kept and only the question goes out. */
	synchronized String out(UUID to, String text) {
		SecretKeySpec key = keys.get(to);
		if (key != null) return seal(key, to, text);
		List<String> list = waiting.computeIfAbsent(to, x -> new ArrayList<>());
		if (list.size() < WAITING) list.add(text);
		return hello(ASK, to);
	}

	/** A line from a friend. theirs: their lasting key. Anything unsigned, unsealed or changed gives nothing. */
	synchronized Got in(UUID from, PublicKey theirs, String line) {
		List<String> reply = new ArrayList<>();
		try {
			if (line.startsWith(ASK) || line.startsWith(ANSWER)) {
				byte[] b = Base64.getDecoder().decode(line.substring(3));
				if (b.length != PUB + SIGNATURE) return new Got(reply, null);
				byte[] pub = Arrays.copyOf(b, PUB);
				Signature s = Signature.getInstance("Ed25519");
				s.initVerify(theirs);
				s.update(signed(from, me, pub));
				if (!s.verify(b, PUB, SIGNATURE)) return new Got(reply, null);
				SecretKeySpec key = derive(fresh.getPrivate(), KeyFactory.getInstance("X25519").generatePublic(new X509EncodedKeySpec(pub)));
				keys.put(from, key);
				if (line.startsWith(ASK)) reply.add(hello(ANSWER, from));
				List<String> list = waiting.remove(from);
				if (list != null) for (String t : list) reply.add(seal(key, from, t));
				return new Got(reply, null);
			}
			SecretKeySpec key = keys.get(from);
			if (!line.startsWith(SEALED)) return new Got(reply, null);
			if (key == null) {
				reply.add(hello(ASK, from));
				return new Got(reply, null);
			}
			byte[] b = Base64.getDecoder().decode(line.substring(3));
			Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
			c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, b, 0, IV));
			c.updateAAD(way(from, me));
			return new Got(reply, new String(c.doFinal(b, IV, b.length - IV), StandardCharsets.UTF_8));
		} catch (GeneralSecurityException | IllegalArgumentException e) {
			// their key changed or somebody played with the line: ask for the key again
			if (line.startsWith(SEALED)) {
				keys.remove(from);
				reply.add(hello(ASK, from));
			}
			return new Got(reply, null);
		}
	}

	/** They left: their next start has another key. */
	synchronized void forget(UUID id) {
		keys.remove(id);
		waiting.remove(id);
	}

	synchronized void forgetAll() {
		keys.clear();
	}

	private String hello(String kind, UUID to) {
		try {
			byte[] pub = fresh.getPublic().getEncoded();
			Signature s = Signature.getInstance("Ed25519");
			s.initSign(signing.getPrivate());
			s.update(signed(me, to, pub));
			return kind + Base64.getEncoder().encodeToString(ByteBuffer.allocate(PUB + SIGNATURE).put(pub).put(s.sign()).array());
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	private String seal(SecretKeySpec key, UUID to, String text) {
		try {
			byte[] iv = new byte[IV];
			RANDOM.nextBytes(iv);
			Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
			c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
			c.updateAAD(way(me, to));
			byte[] sealed = c.doFinal(text.getBytes(StandardCharsets.UTF_8));
			return SEALED + Base64.getEncoder().encodeToString(ByteBuffer.allocate(IV + sealed.length).put(iv).put(sealed).array());
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	private static byte[] way(UUID from, UUID to) {
		return ("atomic-chat-1\0" + from + "\0" + to).getBytes(StandardCharsets.UTF_8);
	}

	private static byte[] signed(UUID from, UUID to, byte[] pub) {
		byte[] way = way(from, to);
		return ByteBuffer.allocate(way.length + pub.length).put(way).put(pub).array();
	}

	private static SecretKeySpec derive(PrivateKey mine, PublicKey theirs) throws GeneralSecurityException {
		KeyAgreement a = KeyAgreement.getInstance("X25519");
		a.init(mine);
		a.doPhase(theirs, true);
		Mac m = Mac.getInstance("HmacSHA256");
		m.init(new SecretKeySpec("atomic-chat-1".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
		return new SecretKeySpec(m.doFinal(a.generateSecret()), "AES");
	}
}
