package dev.fgf.look;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GroupTest {
	/** Everybody of a circle looks at the centre from the same distance, a pair stands face to face. */
	@Test
	void placesFaceTheCentre() {
		for (String id : new String[]{"circle_warm", "high_five"}) for (int seats = 2; seats <= 8; seats++) for (int i = 0; i < seats; i++) {
			var p = Group.place(id, i, seats);
			double r = Group.pair(id) ? Group.PAIR : Group.FIRE, yaw = Math.toRadians(p.yaw());
			assertEquals(0, p.x() - Math.sin(yaw) * r, 1e-6);
			assertEquals(0, p.z() + Math.cos(yaw) * r, 1e-6);
		}
		assertEquals(2 * Group.PAIR, Math.abs(Group.place("high_five", 1, 2).z() - Group.place("high_five", 0, 2).z()), 1e-6);
	}

	/** Who joins turns to the other one: Minecraft yaw, 0 = south, 90 = west. */
	@Test
	void facingIsMinecraftYaw() {
		assertEquals(0, Group.facing(0, 1), 1e-4);
		assertEquals(90, Group.facing(-1, 0), 1e-4);
		assertEquals(-90, Group.facing(1, 0), 1e-4);
	}
}
