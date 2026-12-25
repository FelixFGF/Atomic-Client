package dev.fgf.setup;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SwapTest {
	@Test
	void switchesOffAndOn(@TempDir Path dir) throws Exception {
		Path mod = Files.writeString(dir.resolve("a.jar"), "a"), off = dir.resolve("a.jar.disabled");
		int before = Swap.changes();
		Swap.toggle(mod);
		assertTrue(Files.exists(off) && !Files.exists(mod));
		assertEquals(before + 1, Swap.changes());
		Swap.toggle(off);
		assertTrue(Files.exists(mod) && !Files.exists(off));
		assertEquals(before, Swap.changes()); // back to where the game started
	}

	@Test
	void takesOutWithoutDeleting(@TempDir Path dir) throws Exception {
		Path mod = Files.writeString(dir.resolve("b.jar"), "b");
		Swap.away(mod);
		assertEquals("b", Files.readString(dir.resolve(".atomic-old/b.jar")));
	}

	@Test
	void startsWithoutTheOldWorld() {
		assertEquals(List.of("--username", "Anna", "--accessToken", "x"), Again.arguments(List.of("--username", "Anna", "--width", "854", "--quickPlaySingleplayer", "Old", "--accessToken", "x", "--quickPlayPath=log.json")));
		assertFalse(Again.keep("-agentlib:jdwp=transport=dt_socket"));
		assertTrue(Again.keep("-Xmx4G"));
	}
}
