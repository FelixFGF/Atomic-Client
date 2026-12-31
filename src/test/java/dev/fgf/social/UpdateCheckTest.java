package dev.fgf.social;

import dev.fgf.setup.Modrinth.Release;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UpdateCheckTest {
	private static final String LINK = "https://atomic-relay.felixfgf-live.workers.dev/beta/atomic.jar";
	private static final Release MODRINTH = new Release("0.2.0", "https://cdn.modrinth.com/a.jar", "a.jar", "x", 1);

	private static String json(String version, String link) {
		return "{\"version\":\"" + version + "\",\"link\":\"" + link + "\"}";
	}

	private static Release run(boolean tester, int status, String body) {
		return UpdateCheck.pick(tester, () -> UpdateCheck.read(status, body, "0.2.0-beta.2"), () -> MODRINTH);
	}

	@Test
	void testersGetTheNewerBetaBuild() {
		assertEquals("0.2.0-beta.3", run(true, 200, json("0.2.0-beta.3", LINK)).version());
	}

	@Test
	void everybodyElseGetsModrinth() {
		assertSame(MODRINTH, UpdateCheck.pick(false, () -> fail("the relay must not be asked"), () -> MODRINTH));
	}

	@Test
	void everyFailureFallsBackToModrinth() {
		assertSame(MODRINTH, run(true, 404, ""));
		assertSame(MODRINTH, run(true, 200, "<html>"));
		assertSame(MODRINTH, run(true, 200, json("0.2.0-beta.2", LINK)));
		assertSame(MODRINTH, run(true, 200, json("0.2.0-beta.3", "https://example.com/a.jar")));
	}

	@Test
	void onlyOfficialAddresses() {
		assertTrue(Links.build(LINK));
		assertTrue(Links.build("https://modrinth.com/project/atomic-client/version/1"));
		for (String bad : new String[]{"http://modrinth.com/project/atomic-client", "https://modrinth.com/project/atomic-clientx", "https://atomic-relay.felixfgf-live.workers.dev@example.com/", "https://atomic-mc.netlify.app/../x", "file:///c:/a.jar", null})
			assertFalse(Links.build(bad), bad);
	}
}
