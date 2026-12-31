package dev.fgf.core;

import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ConfigTest {
	private static final class Demo extends Module {
		final Setting.Num size = num("size", "Size", 5, 1, 10, 1, "");
		final Setting.Choice kind = choice("kind", "Kind", 0, "A", "B");

		Demo() {
			super("demo", "Demo", Category.GENERAL, Cost.NONE, Risk.CAMERA, true, "");
		}
	}

	@Test
	void badValuesNeverGetThrough() {
		Demo d = new Demo();
		d.size.load(new JsonPrimitive("9999"));
		assertEquals(10, d.size.v);
		d.size.load(new JsonPrimitive("abc"));
		assertEquals(10, d.size.v);
		d.kind.load(new JsonPrimitive("C"));
		assertEquals(0, d.kind.v);
	}

	@Test
	void oldProfilesGetFriendsBackAndKeepTheRest() {
		var p = JsonParser.parseString("{\"_version\":5,\"relay\":{\"on\":false,\"address\":\"x\"},\"ripples\":{\"on\":true},\"bar_life\":{\"on\":false},\"hud_totem\":{\"on\":false,\"width\":16,\"move_x\":9}}").getAsJsonObject();
		var n = Config.upgrade(p);
		assertTrue(n.getAsJsonObject("relay").get("on").getAsBoolean() && n.getAsJsonObject("relay").has("address"));
		assertFalse(n.has("ripples"));
		assertFalse(n.getAsJsonObject("bar_life").get("on").getAsBoolean(), "own choice stays");
		assertTrue(n.getAsJsonObject("hud_totem").has("move_x") && !n.getAsJsonObject("hud_totem").has("width"));
	}

	@Test
	void profilesAndServerRules(@TempDir Path dir) throws Exception {
		Demo d = Modules.get("demo") instanceof Demo old ? old : Modules.add(new Demo());
		Files.createDirectories(dir);
		Files.writeString(dir.resolve("config.json"), "{ broken");
		Config.init(dir); // a broken file must not stop the game
		d.size.set(7);
		Config.save();
		Config.useProfile("PvP");
		d.size.set(2);
		Config.useProfile(Config.DEFAULT_PROFILE);
		assertEquals(7, d.size.v);
		var rule = Config.editServerRule("Play.Example.net:25565");
		rule.add("blocked", JsonParser.parseString("[\"demo\"]"));
		Config.enterServer("play.example.net");
		assertTrue(d.enabled() && !d.on(), "rule of the server");
		Config.enterServer(null);
		assertTrue(d.on());
		assertFalse(Config.safe("../../x").contains("/"));
	}

	@Test
	void pixelIsTheStandardOnceAndGoneThingsAreTakenOff() {
		var p = JsonParser.parseString("{\"_version\":9,\"emotes\":{\"on\":true,\"models\":\"Smooth\"},\"fog\":{\"on\":true},\"hat\":{\"on\":true,\"kind\":\"Glasses 2027\"},\"back\":{\"on\":true,\"kind\":\"Guitar\"}}").getAsJsonObject();
		var n = Config.upgrade(p);
		assertFalse(n.getAsJsonObject("emotes").has("models"));
		assertTrue(n.getAsJsonObject("fog").get("on").getAsBoolean(), "older steps do not run again");
		assertFalse(n.getAsJsonObject("hat").get("on").getAsBoolean());
		assertTrue(n.getAsJsonObject("back").get("on").getAsBoolean());
	}

	@Test
	void ringsAndSparksGoOffOnce() {
		var n = Config.upgrade(JsonParser.parseString("{\"_version\":10,\"beat_fx\":{\"on\":true},\"hit_fx\":{\"on\":true},\"aura\":{\"on\":true,\"palette\":\"Christmas\"}}").getAsJsonObject());
		assertFalse(n.getAsJsonObject("beat_fx").get("on").getAsBoolean() || n.getAsJsonObject("hit_fx").get("on").getAsBoolean());
		assertTrue(n.getAsJsonObject("aura").get("on").getAsBoolean() && !n.getAsJsonObject("aura").has("palette"));
		assertTrue(Config.upgrade(JsonParser.parseString("{\"_version\":11,\"beat_fx\":{\"on\":true}}").getAsJsonObject()).getAsJsonObject("beat_fx").get("on").getAsBoolean());
	}

	@Test
	void oldProfilesLoseTheFogOnce() {
		var p = JsonParser.parseString("{\"_version\":8,\"fog\":{\"on\":true,\"preset\":3},\"mist\":{\"on\":true}}").getAsJsonObject();
		var n = Config.upgrade(p);
		assertFalse(n.getAsJsonObject("fog").get("on").getAsBoolean() || n.getAsJsonObject("mist").get("on").getAsBoolean());
		assertTrue(n.getAsJsonObject("fog").has("preset"));
	}
}
