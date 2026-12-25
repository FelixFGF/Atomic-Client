package dev.fgf.social;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TiersTest {
	private static final String JSON = "{\"name\":\"X\",\"rankings\":{\"bow\":{\"tier\":4,\"pos\":0,\"retired\":false},\"speed\":{\"tier\":1,\"pos\":0,\"retired\":true},\"bed\":{\"tier\":3,\"pos\":1,\"retired\":false},\"odd\":{\"tier\":99,\"pos\":0},\"empty\":{},\"none\":null}}";

	@Test
	void picksTheBestTier() {
		var all = Tiers.read(JSON);
		assertEquals(3, all.size());
		assertEquals("RHT1", Tiers.pick(all, "", true).text());
		assertEquals("LT3", Tiers.pick(all, "", false).text());
		assertEquals("HT4", Tiers.pick(all, "bow", false).text());
		assertNull(Tiers.pick(all, "speed", false));
		assertNull(Tiers.pick(all, "trident", true));
		assertTrue(Tiers.read("{}").isEmpty());
	}

	@Test
	void platesSurviveBadInput() {
		var p = new dev.fgf.view.Names.Plate(2, 0xFFB7A8FF, 0xFF101010, 0, 100, 55, true);
		assertEquals(p, dev.fgf.view.Names.Plate.decode(p.encode()));
		for (String s : new String[]{"", "1,2", "9,ffffffff,ffffffff,0,1,1,1", "2,zz,ff,0,1,1,1", "0,ffffffff,ffffffff,0,1,1,1"}) assertNull(dev.fgf.view.Names.Plate.decode(s), s);
		assertEquals(95, dev.fgf.view.Names.Plate.decode("2,ff,ff,0,900,900,1").strength());
	}
}
