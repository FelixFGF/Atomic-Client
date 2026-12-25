package dev.fgf.social;

import com.google.gson.JsonParser;
import dev.fgf.core.Config;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpectateTest {
	@Test
	void onlyNamesOfPublicServersAreAsked() {
		assertTrue(Bigs.fit("mc.example.net"));
		assertTrue(Bigs.fit("mc.example.net:25570"));
		for (String bad : new String[]{"8.8.8.8", "play.aternos.me", "x.minehut.gg:25565", "localhost", "127.0.0.1:25565", "192.168.1.5", "[::1]", "printer.local", "nodots", "", "@"})
			assertFalse(Bigs.fit(bad), bad);
	}

	@Test
	void recipeComesFromTheConfigAndIsChecked() {
		assertEquals(Spectate.DEFAULT, Spectate.recipe("mc.example.net"));
		Config.global.add("spectate", JsonParser.parseString("{\"*\":[\"/watch {name}\"],\"big.net\":[\"/spectate {name}\",\"/tp {name}\",\"say {name}\",\"/x {evil}\",\"/ok\"]}"));
		assertEquals(List.of("/watch {name}"), Spectate.recipe("other.example.org"));
		assertEquals(List.of("/spectate {name}", "/tp {name}", "/ok"), Spectate.recipe("Play.Big.Net:25565"));
		assertEquals("/spectate Anna", Spectate.command("/spectate {name}", "Anna"));
		Config.global.remove("spectate");
	}
}
