package dev.fgf.ui;

import com.google.gson.JsonParser;
import dev.fgf.look.Emotes;
import dev.fgf.social.Progress;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every reward of the catalog must show something in the big preview and the tile: an emote that exists, a cosmetic with a place in its list, a car with a spec. */
class PassPreviewTest {
	@Test
	void everyRewardHasAWorkingPreview() throws Exception {
		dev.fgf.look.NewYear.emotes();
		var bad = new ArrayList<String>();
		var rewards = JsonParser.parseString(Files.readString(Path.of("relay/cloud/site/catalog.json"))).getAsJsonObject().getAsJsonObject("journey").getAsJsonArray("rewards");
		for (var e : rewards) {
			var o = e.getAsJsonObject();
			var r = new Progress.Reward(o.get("tier").getAsInt(), o.get("track").getAsString().equals("premium"), o.get("type").getAsString(), o.get("name").getAsString());
			if (!BattlePassPage.known(r)) bad.add(r.type() + " " + r.name());
		}
		assertTrue(bad.isEmpty(), "no preview: " + bad);
	}
}
