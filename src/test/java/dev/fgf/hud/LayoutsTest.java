package dev.fgf.hud;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LayoutsTest {
	@Test
	void aLayoutCodeChangesOnlyTheHud() {
		var now = JsonParser.parseString("{\"hud_fps\":{\"x\":0.1},\"hud_ping\":{\"x\":0.2},\"sky\":{\"on\":true}}").getAsJsonObject();
		var code = JsonParser.parseString("{\"hud_fps\":{\"x\":0.9},\"sky\":{\"on\":false},\"relay\":{\"url\":\"x\"}}").getAsJsonObject();
		var ids = List.of("hud_fps", "hud_ping");
		assertEquals("{\"sky\":{\"on\":true},\"hud_fps\":{\"x\":0.9}}", Layouts.merge(now, code, ids).toString());
		assertEquals("{\"hud_fps\":{\"x\":0.9}}", Layouts.keep(code, ids).toString());
	}
}
