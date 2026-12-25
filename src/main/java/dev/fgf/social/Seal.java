package dev.fgf.social;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;

/**
 * End-to-end encryption between two friends. Fresh X25519 keys for every line, signed with the Ed25519 key each side keeps,
 * then AES-256-GCM with one key and a counter per direction. The relay in between sees only sealed bytes and cannot swap a key unnoticed.
 */
final class Seal {
	private static final int PART = 16384, KEY = 44, SIGNATURE = 64;
	private final DataInputStream in;
	private final OutputStream out;
	private final SecretKeySpec sendKey, readKey;
	private long sent, got;

	/** first: true on exactly one of the two sides. context: something both know, here the key of the line. */
	Seal(InputStream in, OutputStream out, boolean first, String context, KeyPair me, PublicKey friend) throws IOException, GeneralSecurityException {
		this.in = new DataInputStream(in);
		this.out = out;
		KeyPair fresh = KeyPairGenerator.getInstance("X25519").generateKeyPair();
		byte[] mine = fresh.getPublic().getEncoded();
		out.write(mine);
		out.flush();
		byte[] theirs = read(KEY);

		MessageDigest d = MessageDigest.getInstance("SHA-256");
		d.update(("fgf-tunnel-1\0" + context + "\0").getBytes(StandardCharsets.UTF_8));
		d.update(first ? mine : theirs);
		d.update(first ? theirs : mine);
		d.update((first ? me.getPublic() : friend).getEncoded());
		d.update((first ? friend : me.getPublic()).getEncoded());
		byte[] all = d.digest();

		Signature s = Signature.getInstance("Ed25519");
		s.initSign(me.getPrivate());
		s.update((byte) (first ? 1 : 2));
		s.update(all);
		out.write(s.sign());
		out.flush();
		s.initVerify(friend);
		s.update((byte) (first ? 2 : 1));
		s.update(all);
		if (!s.verify(read(SIGNATURE))) throw new GeneralSecurityException("this is not your friend");

		KeyAgreement a = KeyAgreement.getInstance("X25519");
		a.init(fresh.getPrivate());
		a.doPhase(KeyFactory.getInstance("X25519").generatePublic(new X509EncodedKeySpec(theirs)), true);
		byte[] base = hmac(all, a.generateSecret()); // HKDF: extract, then one block per direction
		SecretKeySpec one = new SecretKeySpec(hmac(base, "first\1".getBytes(StandardCharsets.UTF_8)), "AES"), two = new SecretKeySpec(hmac(base, "second\1".getBytes(StandardCharsets.UTF_8)), "AES");
		sendKey = first ? one : two;
		readKey = first ? two : one;
	}

	private static byte[] hmac(byte[] key, byte[] data) throws GeneralSecurityException {
		Mac m = Mac.getInstance("HmacSHA256");
		m.init(new SecretKeySpec(key, "HmacSHA256"));
		return m.doFinal(data);
	}

	private byte[] read(int n) throws IOException {
		byte[] b = in.readNBytes(n);
		if (b.length < n) throw new IOException("the line ended");
		return b;
	}

	private static Cipher cipher(int mode, SecretKeySpec key, long number) throws GeneralSecurityException {
		Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
		c.init(mode, key, new GCMParameterSpec(128, ByteBuffer.allocate(12).putLong(4, number).array())); // a number is never used twice with one key
		return c;
	}

	void write(byte[] b, int off, int n) throws IOException {
		try {
			for (int k; n > 0; off += k, n -= k) {
				k = Math.min(n, PART);
				byte[] f = new byte[2 + k + 16];
				f[0] = (byte) (k + 16 >> 8);
				f[1] = (byte) (k + 16);
				cipher(Cipher.ENCRYPT_MODE, sendKey, sent++).doFinal(b, off, k, f, 2);
				out.write(f);
			}
			out.flush();
		} catch (GeneralSecurityException e) {
			throw new IOException(e);
		}
	}

	/** Next piece, null at the end. Changed, repeated or missing pieces break the line. */
	byte[] read() throws IOException {
		int a = in.read();
		if (a < 0) return null;
		int n = a << 8 | in.readUnsignedByte();
		if (n < 17 || n > PART + 16) throw new IOException("sealed piece");
		try {
			return cipher(Cipher.DECRYPT_MODE, readKey, got++).doFinal(read(n));
		} catch (GeneralSecurityException e) {
			throw new IOException("sealed piece was changed", e);
		}
	}
}
