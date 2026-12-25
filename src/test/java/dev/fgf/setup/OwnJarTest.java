package dev.fgf.setup;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class OwnJarTest {
	@TempDir
	Path dir;

	private Path jar(String name, String entry) throws IOException {
		Path p = dir.resolve(name);
		try (var z = new ZipOutputStream(Files.newOutputStream(p))) {
			z.putNextEntry(new ZipEntry(entry));
		}
		return p;
	}

	@Test
	void onlyFabricModsAndNoOverwrite() throws IOException {
		Path mods = dir.resolve("mods"), mod = jar("a.jar", "fabric.mod.json");
		assertNull(OwnJar.add(mod, mods));
		assertTrue(Files.exists(mods.resolve("a.jar")));
		assertNotNull(OwnJar.add(mod, mods));
		assertNotNull(OwnJar.add(jar("b.jar", "other.txt"), mods));
		assertNotNull(OwnJar.add(Files.writeString(dir.resolve("c.jar"), "not a zip"), mods));
		assertFalse(Files.exists(mods.resolve("b.jar")));
	}
}
