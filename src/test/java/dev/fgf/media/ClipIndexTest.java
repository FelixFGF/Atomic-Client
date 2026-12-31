package dev.fgf.media;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClipIndexTest {
	@Test
	void keepsRenamesAndForgets(@TempDir Path dir) throws Exception {
		var i = new ClipIndex(dir);
		var m = new ClipIndex.Meta();
		m.title = "Triple kill";
		m.auto = true;
		m.markers.add(4.5);
		i.put("a.mp4", m);
		var again = new ClipIndex(dir); // read back from the file
		assertEquals("Triple kill", again.get("a.mp4").title);
		assertEquals(4.5, again.get("a.mp4").markers.getFirst());
		again.rename("a.mp4", "b.mp4");
		assertNull(again.get("a.mp4"));
		assertNotNull(new ClipIndex(dir).get("b.mp4"));
		again.forget(Set.of());
		assertNull(new ClipIndex(dir).get("b.mp4"));
	}

	@Test
	void aDamagedFileLosesOnlyTheExtras(@TempDir Path dir) throws Exception {
		Files.writeString(dir.resolve("atomic-index.json"), "{ not json");
		assertNull(new ClipIndex(dir).get("x.mp4"));
		assertTrue(Files.exists(dir.resolve("atomic-index.json")));
	}
}
