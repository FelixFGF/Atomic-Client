package dev.fgf.social;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PeopleTest {
	private static Progress.Info info(String json) {
		return Progress.info(JsonParser.parseString(json).getAsJsonObject());
	}

	@Test
	void betaOnlyWhenTheRelaySaysSo() {
		assertTrue(info("{\"name\":\"Alex\",\"level\":3,\"xp\":10,\"tier\":1,\"seasonXp\":5,\"premium\":false,\"beta\":true}").beta());
		assertFalse(info("{\"name\":\"Alex\",\"level\":3,\"xp\":10,\"tier\":1,\"seasonXp\":5,\"premium\":false}").beta()); // an old relay says nothing
		assertFalse(info("{\"name\":\"Alex\",\"level\":3,\"xp\":10,\"tier\":1,\"seasonXp\":5,\"premium\":false,\"beta\":false}").beta());
	}

	@Test
	void linkedDiscordShowsPremiumAtOnce() {
		var i = info("{\"name\":\"Alex\",\"level\":3,\"xp\":10,\"tier\":1,\"seasonXp\":5,\"premium\":true,\"discord\":\"felix\"}");
		assertTrue(i.premium());
		assertEquals("felix", i.discord());
	}

	@Test
	void ranksNamesColoursAndTextsStayTogether() {
		assertEquals(Badge.RANKS.length, Badge.COLORS.length);
		assertEquals(Badge.RANKS.length, Badge.INFO.length); // the developer page crashed when one list had a rank more
		for (int i = 1; i < Badge.RANKS.length; i++) assertFalse(Badge.INFO[i].isBlank(), Badge.RANKS[i]);
	}

	@Test
	void personRowOfTheRelay() {
		var p = Relay.person("Alex,1,5,12,3600,7,1,1,felix");
		assertEquals(new Relay.Person("Alex", true, 5, 12, 3600, 7, true, true, "felix"), p);
		assertNull(Relay.person("Alex,1,5"));
		assertNull(Relay.person("<b>,1,5,12,3600,7,1,1,x"));
		assertNull(Relay.person("Alex,1,x,12,3600,7,1,1,x"));
		assertEquals(9, Relay.person("FelixFGF,1,9,1,0,0,0,0,").rank());
	}
}
