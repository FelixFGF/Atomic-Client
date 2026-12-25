package dev.fgf.social;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class SealTest {
	private static KeyPair pair() throws Exception {
		return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
	}

	private static CompletableFuture<Seal> seal(InputStream in, OutputStream out, boolean first, String context, KeyPair me, KeyPair friend) {
		return CompletableFuture.supplyAsync(() -> {
			try {
				return new Seal(in, out, first, context, me, friend.getPublic());
			} catch (Exception e) {
				try {
					out.close();
				} catch (IOException x) {
					// closed
				}
				throw new CompletionException(e);
			}
		});
	}

	/** a and b with everything a sends recorded, as the relay could do it. */
	private static Seal[] line(KeyPair a, KeyPair b, KeyPair aExpects, KeyPair bExpects, String ca, String cb, OutputStream spy, int flip) throws Exception {
		PipedInputStream toB = new PipedInputStream(1 << 20), toA = new PipedInputStream(1 << 20);
		OutputStream outA = new PipedOutputStream(toB) {
			int count;

			@Override
			public void write(byte[] d, int off, int n) throws IOException {
				byte[] c = java.util.Arrays.copyOfRange(d, off, off + n);
				if (flip >= 0 && count <= flip && flip < count + n) c[flip - count] ^= 1;
				count += n;
				spy.write(c);
				super.write(c, 0, n);
			}
		}, outB = new PipedOutputStream(toA);
		var x = seal(toA, outA, true, ca, a, aExpects);
		var y = seal(toB, outB, false, cb, b, bExpects);
		return new Seal[]{x.get(5, TimeUnit.SECONDS), y.get(5, TimeUnit.SECONDS)};
	}

	@Test
	void friendsReadItNobodyElse() throws Exception {
		KeyPair a = pair(), b = pair();
		var spy = new ByteArrayOutputStream();
		Seal[] s = line(a, b, b, a, "k", "k", spy, -1);
		byte[] text = "my secret world".getBytes(StandardCharsets.UTF_8);
		s[0].write(text, 0, text.length);
		s[0].write(text, 0, text.length);
		assertArrayEquals(text, s[1].read());
		assertArrayEquals(text, s[1].read());
		s[1].write(text, 0, 2);
		assertEquals(2, s[0].read().length);
		String seen = spy.toString(StandardCharsets.ISO_8859_1);
		assertFalse(seen.contains("secret"));
		int n = 2 + text.length + 16, all = seen.length();
		assertNotEquals(seen.substring(all - n), seen.substring(all - 2 * n, all - n), "same text looks the same");
	}

	@Test
	void wrongFriendWrongLineAndChangesFail() throws Exception {
		KeyPair a = pair(), b = pair(), stranger = pair();
		assertThrows(Exception.class, () -> line(a, stranger, b, a, "k", "k", OutputStream.nullOutputStream(), -1)); // somebody in between
		assertThrows(Exception.class, () -> line(a, b, b, a, "k", "other", OutputStream.nullOutputStream(), -1));
		assertThrows(Exception.class, () -> line(a, b, b, a, "k", "k", OutputStream.nullOutputStream(), 40)); // changed fresh key
		Seal[] s = line(a, b, b, a, "k", "k", OutputStream.nullOutputStream(), 44 + 64 + 5);
		s[0].write(new byte[100], 0, 100);
		assertThrows(IOException.class, () -> s[1].read());
	}

	@Test
	void codeIsTheSameOnBothSides() throws Exception {
		String a = Identity.text(pair().getPublic()), b = Identity.text(pair().getPublic()), c = Identity.text(pair().getPublic());
		assertEquals(Identity.code(a, b), Identity.code(b, a));
		assertNotEquals(Identity.code(a, b), Identity.code(a, c));
		assertTrue(Identity.code(a, b).matches("(\\d{5} ){5}\\d{5}"));
	}

	@Test
	void packsWithoutPrograms() throws Exception {
		Share.check(zip("pack.mcmeta", "assets/x/textures/a.png"), "pack");
		Share.check(zip("shaders/final.fsh"), "shader");
		for (String bad : new String[]{"assets/run.exe", "mods/x.JAR", "../../x.png", "C:/x.png", "a.lnk"}) assertThrows(IOException.class, () -> Share.check(zip("pack.mcmeta", bad), "pack"), bad);
		assertThrows(IOException.class, () -> Share.check(zip("a.png"), "pack"));
		assertFalse(Share.clean("..\\..\\mods/evil.zip").matches(".*[\\\\/].*|\\..*"));
	}

	private static Path zip(String... names) throws IOException {
		Path p = Files.createTempFile("fgf", ".zip");
		p.toFile().deleteOnExit();
		try (var z = new ZipOutputStream(Files.newOutputStream(p))) {
			for (String n : names) z.putNextEntry(new ZipEntry(n));
		}
		return p;
	}
}
