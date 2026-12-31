package dev.fgf.look;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MovesTest {
	private static final Set<String> GROUPS = Set.of("Dance", "Funny", "Victory", "Chill", "Dramatic", "Troll", "Gestures", "Atomic"), RARE = Set.of("Common", "Rare", "Epic", "Legendary");

	@Test
	void theList() {
		assertEquals(45, Moves.ALL.size());
		var ids = new HashSet<String>();
		var names = new HashSet<String>();
		for (var s : Moves.ALL) {
			assertTrue(ids.add(s.id()) && names.add(s.name()), s.id());
			assertTrue(GROUPS.contains(s.group()) && RARE.contains(s.rarity()), s.id());
		}
		assertEquals(10, Moves.ALL.stream().filter(Moves.Spec::free).count());
		assertTrue(Moves.ALL.stream().filter(s -> s.group().equals("Dance")).count() >= 18);
		assertEquals("Legendary", Moves.ALL.stream().filter(s -> s.id().equals("scuba")).findFirst().orElseThrow().rarity());
	}

	/** The Atomic Journey takes ids and rarities from this file. */
	@Test
	void theDocument() throws java.io.IOException {
		var list = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(java.nio.file.Path.of("docs/new-emotes.json"))).getAsJsonObject().getAsJsonArray("emotes");
		assertEquals(Moves.ALL.size(), list.size());
		for (int i = 0; i < list.size(); i++) {
			var s = Moves.ALL.get(i);
			var o = list.get(i).getAsJsonObject();
			assertEquals(List.of(s.id(), s.name(), s.group(), s.rarity(), "" + s.free()), List.of(o.get("id").getAsString(), o.get("name").getAsString(), o.get("group").getAsString(), o.get("rarity").getAsString(), "" + o.get("free").getAsBoolean()));
		}
	}

	/** The loop closes, no part jumps between two frames at 60 fps, planted feet stay, hands and feet reach their points. */
	@TestFactory
	Stream<DynamicTest> motion() {
		return Moves.ALL.stream().map(s -> DynamicTest.dynamicTest(s.id(), () -> {
			var r = Check.of(s.keys());
			assertTrue(r.close() < 0.01, "loop jumps: " + r);
			assertTrue(r.ok(), r.toString());
		}));
	}

	/** Dances of a slow song and gestures alike: something moves all the time, nothing stands frozen for a second. */
	@Test
	void neverFrozen() {
		for (var s : Moves.ALL) {
			Rig a = new Rig(), b = new Rig();
			for (double t = 0; t < s.keys().len; t += 0.25) {
				a.pose(s.keys(), t);
				b.pose(s.keys(), t + 1);
				double d = 0;
				for (int p : List.of(Rig.HEAD, Rig.RARM, Rig.LARM)) d += Math.toDegrees(2 * Math.acos(Math.min(1, Math.abs(a.turn.mul(a.rot[p], new org.joml.Quaternionf()).dot(b.turn.mul(b.rot[p], new org.joml.Quaternionf()))))));
				for (double u = t + 0.2; d < 0.3 && u < t + 1; u += 0.2) {
					b.pose(s.keys(), u);
					d += a.hips.distance(b.hips) * 10 + Math.toDegrees(2 * Math.acos(Math.min(1, Math.abs(a.rot[Rig.HEAD].dot(b.rot[Rig.HEAD])))));
				}
				assertTrue(d >= 0.3, s.id() + " stands still at " + t);
			}
		}
	}
}
