package dev.fgf.view;

import dev.fgf.render.Fireworks;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * The firework show after midnight, written like a score: an opening with the new year in the sky, movements that each have one idea,
 * and a finale that gets denser, holds its breath and ends in gold. The year is the seed, so everybody sees the same show at the same second.
 */
final class FireShow {
	private static final int GOLD = 0xFFFFC46A, ICE = 0xFF6EE7FF, WHITE = 0xFFFFF1D0;

	private record Cue(double at, Runnable go) {
	}

	private final List<Cue> cues = new ArrayList<>();
	private final Random random;
	private final LocalPlayer player;
	private final float far, size, amount, spread;
	private final double yaw;
	private double x, y, z;
	private int next;

	FireShow(LocalPlayer p, double end, float far, float size, float amount, boolean around, int year) {
		player = p;
		random = new Random(year == 0 ? 2027 : year);
		this.far = far;
		this.size = far / 110 * size * 1.45f;
		this.amount = amount;
		spread = around ? 3.1f : 1;
		yaw = Math.toRadians(p.getYRot());
		x = p.getX();
		y = p.getY();
		z = p.getZ();
		opening(year);
		double t = 13, last = end - 17;
		int[] order = {0, 1, 2, 3, 4, 5};
		for (int k = 0; t < last - 6; k++) {
			if (k % 6 == 0) for (int i = 5; i > 0; i--) { // every idea once before one comes back
				int j = random.nextInt(i + 1), o = order[i];
				order[i] = order[j];
				order[j] = o;
			}
			double from = t;
			t += movement(order[k % 6], t) + 1.2;
			for (double fill = from + 0.4; fill < t; fill += 0.95 / Math.max(0.2, amount)) any(fill); // the sky is never empty behind the idea
		}
		finale(Math.max(13, last), year);
		cues.sort(Comparator.comparingDouble(Cue::at));
	}

	void run(double t, LocalPlayer p) {
		if (p.distanceToSqr(x, y, z) > 45 * 45) { // the show comes along when somebody walks away
			x = p.getX();
			y = p.getY();
			z = p.getZ();
		}
		for (; next < cues.size() && cues.get(next).at <= t; next++) if (t - cues.get(next).at < 1.2) cues.get(next).go.run(); // who comes later starts in the middle
	}

	private void cue(double at, Runnable go) {
		cues.add(new Cue(at, go));
	}

	private int many(int n) {
		return Math.max(1, Math.round(n * amount));
	}

	// ---- score ----

	private void opening(int year) {
		if (year != 0) shell(0, 0, 0.44, 1.4f, 34, Fireworks.YEAR, 0xFFFFD27A, 0xFFFFFFFF, Integer.toString(year));
		for (int s = -1; s <= 1; s += 2) {
			for (int i = 0; i < 6; i++) mine(0.1 + i * 0.13, s * (0.18 + i * 0.13), i % 2 == 0 ? GOLD : ICE);
			shell(0.5, s * 0.42, 0.34, 0.9f, 22, Fireworks.WILLOW, GOLD, GOLD, null);
			shell(0.9, s * 0.72, 0.30, 0.9f, 20, Fireworks.WILLOW, GOLD, GOLD, null);
		}
		for (int k = 0; k < 4; k++) fan(3.4 + k * 1.1, (k % 2 == 0 ? -1 : 1) * 0.4, 7, 0.9f, k % 2 == 0 ? ICE : GOLD);
		for (int i = 0; i < many(12); i++) any(6.5 + i * 0.42);
	}

	/** One idea. Returns how long it takes. */
	private double movement(int kind, double t) {
		int a = Fireworks.color(random), b = Fireworks.color(random);
		switch (kind) {
			case 0 -> { // fans that cross each other, then their stars answer from above
				for (int k = 0; k < 6; k++) for (int i = -2; i <= 2; i++) if (Math.abs(i) % 2 == k % 2) fan(t + k * 0.8, i * 0.32, 5, 0.75f, k % 2 == 0 ? a : b);
				for (int i = 0; i < many(6); i++) shell(t + 3 + i * 0.5, (random.nextDouble() - 0.5) * 1.7, 0.42, 1, 18, Fireworks.CROSSETTE, a, b, null);
				return 7;
			}
			case 1 -> { // rings that run from left to right and back
				for (int i = 0; i < 7; i++) {
					shell(t + i * 0.24, -0.9 + i * 0.3, 0.36, 0.8f, 15, Fireworks.SATURN, a, b, null);
					shell(t + 3.2 + i * 0.24, 0.9 - i * 0.3, 0.46, 0.8f, 17, Fireworks.RING, b, WHITE, null);
				}
				return 6.4;
			}
			case 2 -> { // gold hangs in the sky, white flashes in front of it
				for (int i = -2; i <= 2; i++) shell(t + Math.abs(i) * 0.35, i * 0.42, 0.50 - Math.abs(i) * 0.05, 1.3f, 27, Fireworks.WILLOW, GOLD, GOLD, null);
				for (int i = 0; i < many(5); i++) shell(t + 2.6 + i * 0.45, (random.nextDouble() - 0.5) * 1.6, 0.34, 0.9f, 19, Fireworks.STROBE, WHITE, WHITE, null);
				return 8;
			}
			case 3 -> { // palms from the ground up
				for (int i = 0; i < 8; i++) mine(t + i * 0.16, -0.84 + i * 0.24, i % 2 == 0 ? a : b);
				for (int i = 0; i < many(7); i++) shell(t + 1.2 + i * 0.55, (i % 2 == 0 ? -1 : 1) * (0.15 + 0.1 * i), 0.38 + 0.03 * (i % 3), 1, 19, i % 2 == 0 ? Fireworks.PALM : Fireworks.CRACKLE, a, b, null);
				return 6.5;
			}
			case 4 -> { // the atom between hearts and small atoms
				shell(t, 0, 0.5, 1.5f, 36, Fireworks.ATOM, ICE, WHITE, null);
				for (int s = -1; s <= 1; s += 2) {
					shell(t + 1.4, s * 0.62, 0.38, 1, 16, Fireworks.ATOM, a, WHITE, null);
					shell(t + 2.6, s * 0.36, 0.33, 1, 15, Fireworks.HEART, 0xFFFF6B7E, 0xFFFF8FD2, null);
					fan(t + 3.4, s * 0.7, 5, 0.7f, ICE);
				}
				return 6;
			}
			default -> { // every star opens again
				for (int i = 0; i < many(8); i++) shell(t + i * 0.6, (random.nextDouble() - 0.5) * 1.9, 0.34 + random.nextDouble() * 0.18, 1.1f, 22, Fireworks.STAGES, i % 2 == 0 ? a : b, i % 2 == 0 ? b : a, null);
				return 7;
			}
		}
	}

	private void finale(double t, int year) {
		for (int i = 0; i < many(46); i++) any(t + 11 * Math.pow(i / (double) many(46), 0.62)); // closer and closer together
		for (int k = 0; k < 10; k++) for (int s = -1; s <= 1; s += 2) fan(t + 1 + k, s * (0.25 + 0.06 * k), 5 + k / 3, 0.8f + k * 0.03f, k % 2 == 0 ? GOLD : ICE);
		double end = t + 12.6; // one breath of dark before the last picture
		for (int i = -4; i <= 4; i++) {
			mine(end, i * 0.2, GOLD);
			shell(end + 0.1, i * 0.24, 0.5 - Math.abs(i) * 0.035, 0.9f, 30, Fireworks.WILLOW, GOLD, GOLD, null);
		}
		shell(end, 0, 0.62, 1.1f, 46, Fireworks.ATOM, ICE, WHITE, null);
	}

	// ---- instruments ----

	private void any(double t) {
		double turn = (random.nextDouble() - 0.5) * 2, high = 0.28 + random.nextDouble() * 0.28;
		float rise = 0.9f + random.nextFloat() * 0.6f, wide = 14 + random.nextFloat() * 12;
		Random own = new Random(random.nextLong());
		cue(t, () -> {
			double yaw = this.yaw + turn * spread;
			Fireworks.fire(x - Math.sin(yaw) * far, y + far * high * 1.12, z + Math.cos(yaw) * far, rise, wide * size, own);
		});
	}

	private void shell(double t, double turn, double high, float rise, float wide, int kind, int a, int b, String text) {
		cue(t, () -> {
			double yaw = this.yaw + turn * spread;
			Fireworks.fire(x - Math.sin(yaw) * far, y + far * high * 1.12, z + Math.cos(yaw) * far, rise, wide * size, kind, a, b, text);
		});
	}

	private double ground(double px, double pz) {
		var level = player.level();
		return level.hasChunk((int) Math.floor(px) >> 4, (int) Math.floor(pz) >> 4) ? level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(px), (int) Math.floor(pz)) : y;
	}

	private void mine(double t, double turn, int color) {
		cue(t, () -> {
			double yaw = this.yaw + turn * spread, d = far * 0.7, px = x - Math.sin(yaw) * d, pz = z + Math.cos(yaw) * d;
			Fireworks.fire(px, ground(px, pz), pz, 0, 20 * size, Fireworks.MINE, color, WHITE, null);
		});
	}

	/** Comets that leave one place at the same time like the fingers of a hand. */
	private void fan(double t, double turn, int n, float power, int color) {
		cue(t, () -> {
			double yaw = this.yaw + turn * spread, d = far * 0.7, px = x - Math.sin(yaw) * d, pz = z + Math.cos(yaw) * d, py = ground(px, pz);
			float rx = (float) -Math.cos(yaw), rz = (float) -Math.sin(yaw), v = 27 * power * (float) Math.sqrt(size);
			for (int i = 0; i < n; i++) {
				double lean = n == 1 ? 0 : (i / (n - 1.0) - 0.5) * 1.25;
				float side = (float) Math.sin(lean) * v, up = (float) Math.cos(lean) * v;
				Fireworks.comet(px, py, pz, rx * side, up, rz * side, 2.1f * power, 0.24f * size, color);
			}
			Fireworks.sound("launch", px, py, pz, 0.45f, 1.1f);
		});
	}
}
