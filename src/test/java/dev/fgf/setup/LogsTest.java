package dev.fgf.setup;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LogsTest {
	@Test
	void hidesPrivateThings() {
		String home = System.getProperty("user.home");
		String s = Logs.clean("path " + home + "/x token=abcdefghijklmnopqrst eyJhbGciOiJI.eyJzdWIiOiIx.SflKxwRJ");
		assertFalse(s.contains(home) || s.contains("abcdefghijkl") || s.contains("eyJhb"), s);
	}
}
