package dev.fgf.social;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DiscordTest {
	@Test
	void invitationsFromOthersAreChecked() {
		String id = "123e4567-e89b-12d3-a456-426614174000";
		assertArrayEquals(new String[]{"world", id, "Anna"}, Discord.read("world|" + id + "|Anna"));
		assertArrayEquals(new String[]{"server", "play.example.net:25565"}, Discord.read("server|play.example.net:25565"));
		for (String s : new String[]{"", "world", "world|x|Anna", "world|" + id + "|An na", "server|", "server|a b", "server|a.net|b", "file|c", "server|http://a.net/x"}) assertNull(Discord.read(s), s);
	}
}
