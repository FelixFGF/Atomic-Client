package dev.fgf.look;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The movement clips and the mixer between them, without the game. */
class BodyTest {
	private static final String[] MODES = {"stand", "walk", "run", "jump", "sneak", "swim", "glide", "climb", "runjump"};

	private static List<Gaits.Clip> all() {
		var l = new ArrayList<Gaits.Clip>();
		for (var a : List.of(Gaits.WALKS, Gaits.RUNS, Gaits.JUMPS, Gaits.HITS, Gaits.IDLES)) l.addAll(List.of(a));
		l.addAll(List.of(Gaits.SNEAK, Gaits.SWIM, Gaits.GLIDE, Gaits.CLIMB));
		return l;
	}

	/** Degrees the part that turned most has turned. */
	private static double turned(Rig a, Quaternionf[] was) {
		double most = 0;
		for (int i = 0; i < 6; i++) {
			var q = a.turn.mul(a.rot[i], new Quaternionf());
			if (was[i] != null) most = Math.max(most, Math.toDegrees(2 * Math.acos(Math.min(1, Math.abs(q.dot(was[i]))))));
			was[i] = q;
		}
		return most;
	}

	/** The Atomic Journey takes the names from this file. */
	@Test
	void theDocument() throws java.io.IOException {
		var list = com.google.gson.JsonParser.parseString(Files.readString(Path.of("docs/new-emotes.json"))).getAsJsonObject().getAsJsonArray("motions");
		var names = new ArrayList<String>();
		for (var e : list) names.add(e.getAsJsonObject().get("name").getAsString());
		assertEquals(all().stream().map(Gaits.Clip::name).toList(), names);
		assertEquals(5, Gaits.SOMERSAULT);
		assertEquals("Somersault", Gaits.JUMPS[Gaits.SOMERSAULT - 1].name());
	}

	/** Walks and runs: the loop closes and a foot on the ground goes back exactly as fast as the ground does. */
	@Test
	void feetStay() {
		for (var c : all().subList(0, 10)) {
			float way = List.of(Gaits.WALKS).contains(c) ? Gaits.WALK : Gaits.RUN, step = 1 / 60f;
			Rig a = new Rig(), b = new Rig();
			a.pose(c.keys(), 0);
			b.pose(c.keys(), 1);
			assertTrue(a.hips.distance(b.hips) < 0.01, c.name());
			int planted = 0;
			for (float t = 0; t < 1; t += step) {
				a.pose(c.keys(), t);
				b.pose(c.keys(), t + step);
				for (int f = Keys.RF; f <= Keys.LF; f += 3) {
					if (a.c[f + 1] > 0.02 || b.c[f + 1] > 0.02 || a.c[Keys.AIR] > 0.02) continue;
					planted++;
					assertEquals(way, Math.abs(b.c[f + 2] - a.c[f + 2]) / step, way * 0.02, c.name() + " slides at " + t);
				}
			}
			assertTrue(planted > 10, c.name() + " never stands on a foot");
		}
	}

	/** A player who does everything at random: from any motion into any other nothing jumps at 60 fps. Strikes are quick on purpose. */
	@Test
	void noJumps() {
		var r = new Random(7);
		for (int run = 0; run < 60; run++) {
			Body b = new Body();
			b.idle = 1 + r.nextInt(6);
			b.walk = 1 + r.nextInt(5);
			b.run = 1 + r.nextInt(5);
			b.jump = 1 + r.nextInt(6);
			b.hit = 1 + r.nextInt(10);
			b.stalk = b.crawl = b.dive = b.ladder = true;
			b.dt = 1 / 60f;
			var was = new Quaternionf[6];
			var hips = new Vector3f();
			String mode = "stand";
			double left = 0.5, up = 0;
			float swing = 0;
			for (int f = 0; f < 60 * 40; f++) {
				if ((left -= b.dt) < 0) {
					mode = MODES[r.nextInt(MODES.length)];
					left = 0.4 + r.nextDouble() * 1.5;
					b.back = r.nextInt(4) == 0;
					if (mode.contains("jump") && b.ground) {
						up = 8.4;
						b.y += 0.01;
						b.ground = false;
					}
				}
				b.sprint = mode.startsWith("run");
				b.sneak = mode.equals("sneak");
				b.swim = mode.equals("swim");
				b.glide = mode.equals("glide");
				b.climb = mode.equals("climb");
				float want = b.sprint ? 1 : b.sneak ? 0.26f : mode.equals("stand") || mode.equals("jump") || b.climb ? 0 : 0.86f;
				b.speed += (want - b.speed) * 0.13f;
				b.pos += b.speed / 3;
				if (b.climb) {
					b.ground = false;
					b.y += 2 / 60.0;
					up = 0;
				} else if (!b.ground) {
					b.y += up / 60;
					up -= 28 / 60.0;
					b.ground = up < -8.4;
				}
				if (swing > 0) swing = swing + 1 / 18f >= 1 ? 0 : swing + 1 / 18f;
				if (r.nextInt(50) == 0) swing = 0.01f;
				b.attack = swing;
				b.update();
				double d = turned(b.out, was), way = f == 0 ? 0 : hips.distance(b.out.hips);
				hips.set(b.out.hips);
				assertTrue(d < (b.hitT < 0.7f ? 135 : 62) && way < 8, "jumps by " + d + " degrees, " + way + " px in " + mode + ", run " + run + " frame " + f + ", hit " + b.hitT);
			}
		}
	}

	/** Out of sight in the middle of a jump, back again on the ground: no landing is played after the fact. */
	@Test
	void backAfterAWhile() {
		Body b = new Body(), calm = new Body();
		b.jump = calm.jump = 6;
		b.idle = calm.idle = 1;
		b.dt = calm.dt = 1 / 60f;
		b.ground = false;
		for (int f = 0; f < 30; f++) b.update();
		b.ground = true;
		b.dt = 5;
		for (int f = 0; f < 40; f++) {
			b.update();
			b.dt = 1 / 60f;
			calm.update();
			assertTrue(Math.abs(b.out.hips.y - calm.out.hips.y) < 0.5, "lands at frame " + f);
		}
	}

	/** Without a chosen motion the pose of the game stays. */
	@Test
	void nothingChosen() {
		Body b = new Body();
		b.dt = 1 / 60f;
		b.speed = 0.86f;
		for (int f = 0; f < 200; f++) {
			b.pos += 0.3f;
			b.ground = f % 60 < 40;
			b.update();
			assertEquals(0, b.whole + b.legs, 1e-4);
		}
	}
}
