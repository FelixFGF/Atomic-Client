package dev.fgf.look;

import java.util.ArrayList;
import java.util.List;

/** The second set of emotes: what they are called, where they belong, and their choreography. {@link Fresh} puts them into the game. */
public final class Moves {
	private Moves() {
	}

	/** free = a basic gesture everybody has, the others are for the Atomic Journey. */
	public record Spec(String id, String name, String group, String rarity, boolean free, Keys keys) {
	}

	public static final List<Spec> ALL = new ArrayList<>();

	static void add(String id, String name, String group, String rarity, Keys keys) {
		ALL.add(new Spec(id, name, group, rarity, group.equals("Gestures"), keys.done()));
	}

	/** A part of a circle or a slide written as keys: channel c gets a value every "step" from a to b. */
	interface Path {
		float at(float t);
	}

	static void path(Keys k, int c, float a, float b, float step, Path p) {
		for (float t = a; t <= b + 1e-3f; t += step) k.one(c, t, p.at(t));
	}

	/** Snaps into a pose at time t with a touch too much, settles, and holds it until "until". */
	static void hit(Keys k, int c, float t, float until, float x, float y, float z) {
		k.tri(c, t, x, y, z, until, x, y, z);
	}

	static float sin(float turns) {
		return (float) Math.sin(2 * Math.PI * turns);
	}

	static float cos(float turns) {
		return (float) Math.cos(2 * Math.PI * turns);
	}

	static {
		MovesDance.all();
		MovesPlay.all();
	}
}
