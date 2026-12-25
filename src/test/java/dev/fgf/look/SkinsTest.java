package dev.fgf.look;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SkinsTest {
	@Test
	void readsTheAnswerAndRefusesEverythingElse() {
		String hash = "ab".repeat(32);
		assertEquals(hash + "s", Skins.read("{\"skins\":[{\"state\":\"INACTIVE\",\"url\":\"http://x/" + "cd".repeat(32) + "\",\"variant\":\"CLASSIC\"},{\"state\":\"ACTIVE\",\"url\":\"http://textures.minecraft.net/texture/" + hash + "\",\"variant\":\"SLIM\"}]}"));
		for (String s : new String[]{"", "{}", "[]", "{\"skins\":[{\"state\":\"ACTIVE\",\"url\":\"http://x/../evil\"}]}"}) assertFalse(Skins.valid(Skins.read(s)), s);
		for (String s : new String[]{"", "../" + hash + "s", hash, hash + "x", hash.toUpperCase() + "s", hash + "s?x"}) assertFalse(Skins.valid(s), s);
		byte[] png = new byte[64];
		System.arraycopy(new byte[]{(byte) 0x89, 'P', 'N', 'G'}, 0, png, 0, 4);
		png[19] = png[23] = 64;
		assertNull(Skins.problem(png));
		png[23] = 32;
		assertNotNull(Skins.problem(png));
		assertNotNull(Skins.problem(new byte[4]));
	}
}
