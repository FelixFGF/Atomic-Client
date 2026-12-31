package dev.fgf.social;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class XpTest {
	@Test
	void theDailyLimitsShownAreTheOnesOfTheRelay() throws IOException {
		String js = Files.readString(Path.of("relay/cloud/progress.js"));
		for (var s : Progress.Source.values()) {
			var m = Pattern.compile(s.key + ": \\{ gap: [\\d_]+, max: (\\d+), daily: (\\d+)").matcher(js);
			assertTrue(m.find(), s.key);
			assertEquals(s.daily, Integer.parseInt(m.group(2)), s.key);
		}
		assertTrue(Progress.Source.TASK.how.contains(Integer.toString(Quests.XP)));
	}

	@Test
	void whatCameSinceTheLastLook() {
		var p = Progress.Source.PLAY;
		var k = Progress.Source.KILL;
		assertEquals(Map.of(p, 10), Progress.gained(Map.of(p, 20, k, 5), Map.of(p, 30, k, 5)));
		assertEquals(Map.of(p, 10), Progress.gained(Map.of(p, 150), Map.of(p, 10))); // a new day
		assertEquals(Map.of(p, 10, k, 7), Progress.gained(Map.of(), Progress.today(JsonParser.parseString("{\"today\":{\"play\":10,\"kill\":7,\"other\":3}}").getAsJsonObject())));
	}
}
