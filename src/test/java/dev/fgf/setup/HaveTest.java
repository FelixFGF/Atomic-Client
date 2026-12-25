package dev.fgf.setup;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HaveTest {
	@Test
	void knowsModsItDidNotInstall() {
		assertTrue(Have.same("sodium", "Sodium", "sodium", "Sodium"));
		assertTrue(Have.same("sodium-extra", "Sodium Extra", "sodium-extra", "Sodium Extra"));
		assertTrue(Have.same("voicechat", "Simple Voice Chat", "simple-voice-chat", "Simple Voice Chat"));
		assertTrue(Have.same("fabric-api", "Fabric API", "fabric-api", "Fabric API"));
		assertTrue(Have.same("entityculling", "EntityCulling", "entityculling", "Entity Culling"));
		assertFalse(Have.same("sodium", "Sodium", "sodium-extra", "Sodium Extra"));
		assertFalse(Have.same("", "", "x", "Y"));
		assertTrue(Have.samePack("Fresh-Animations_v1.9.4", "fresh-animations", "Fresh Animations"));
		assertTrue(Have.samePack("ComplementaryUnbound_r5.6.1", "complementary-unbound", "Complementary Shaders - Unbound"));
		assertFalse(Have.samePack("12", "x", "Y"));
	}
}
