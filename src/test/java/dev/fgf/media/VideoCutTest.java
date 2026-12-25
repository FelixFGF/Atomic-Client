package dev.fgf.media;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class VideoCutTest {
	private static String run(String... c) throws IOException, InterruptedException {
		Process p = new ProcessBuilder(c).redirectErrorStream(true).start();
		String said = new String(p.getInputStream().readAllBytes());
		p.waitFor();
		return said;
	}

	@Test
	void cutsWithTextAndKeepsTheOriginal(@TempDir Path dir) throws Exception {
		try {
			run("ffmpeg", "-version");
		} catch (IOException e) {
			assumeTrue(false, "no ffmpeg");
		}
		Path in = dir.resolve("a.mp4");
		run("ffmpeg", "-f", "lavfi", "-i", "testsrc=size=320x180:rate=30:duration=4", "-f", "lavfi", "-i", "sine=duration=4", "-pix_fmt", "yuv420p", "-shortest", in.toString());
		long size = Files.size(in);
		Path out = VideoCut.copyName(in);
		assertTrue(VideoCut.shareRate(120) * 120 / 8 < 17_000_000L);
		assertTrue(VideoCut.save(Path.of("ffmpeg"), in, out, 1, 2.5, new Edit.Box(0.5f, 0.8f, 0.1f, 0, 0xFFFFFF, "Hello")));
		assertTrue(run("ffmpeg", "-hide_banner", "-i", out.toString()).contains("Duration: 00:00:01.5"));
		assertEquals(size, Files.size(in));
		assertEquals("a cut 2.mp4", VideoCut.copyName(in).getFileName().toString());
		Path joined = VideoCut.copyName(in, " joined");
		assertTrue(VideoCut.join(Path.of("ffmpeg"), java.util.List.of(in, out), joined));
		assertFalse(VideoCut.join(Path.of("ffmpeg"), java.util.List.of(in, out), joined), "never over a file that is there");
		assertFalse(VideoCut.save(Path.of("ffmpeg"), in, out, 0, 1, null), "never over a file that is there");
	}
}
