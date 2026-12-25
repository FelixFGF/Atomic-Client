package dev.fgf.render;

import dev.fgf.FgfClient;
import dev.fgf.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/** Fireworks made of light, drawn only. Every star follows a formula of its age, so a shell costs no memory while it flies. */
public final class Fireworks {
	public static final int PEONY = 0, WILLOW = 1, RING = 2, ATOM = 3, PALM = 4, CRACKLE = 5, DOUBLE = 6, SPIRAL = 7, YEAR = 8, HEART = 9, KINDS = 8;
	private static final int[] COLORS = {0xFFFFC65C, 0xFFFF6B5E, 0xFF6EE7FF, 0xFF9B8CFF, 0xFF7CF2A4, 0xFFFF8FD2, 0xFFFFF1D0, 0xFF5E9BFF};
	private static final Shell[] SHELLS = new Shell[72];
	private static final float[] A = new float[3], B = new float[3];
	private static int next;
	/** Light that falls from the open shells onto the world, red, green, blue. */
	public static final float[] LIGHT = new float[3];
	/** 0..1, set by the show that is running. */
	public static float volume = 0.6f;

	private static final class Shell {
		double x, y, z;
		float rise, size, born, facing;
		int kind, first, second, stars;
		long seed;
		boolean launched, burst, crackled;
		String text;
	}

	/** Strokes of the digits in a box of 1 x 2, from the top left. */
	static final float[][][] DIGITS = {{{0, 0, 1, 0, 1, 2, 0, 2, 0, 0}}, {{0.2f, 0.4f, 0.6f, 0, 0.6f, 2}}, {{0, 0.3f, 0.3f, 0, 0.7f, 0, 1, 0.3f, 1, 0.8f, 0, 2, 1, 2}}, {{0, 0, 1, 0, 0.45f, 0.85f, 1, 1.2f, 1, 1.7f, 0.7f, 2, 0, 2}}, {{0.7f, 2, 0.7f, 0, 0, 1.35f, 1, 1.35f}},
			{{1, 0, 0, 0, 0, 0.9f, 0.7f, 0.9f, 1, 1.2f, 1, 1.7f, 0.7f, 2, 0, 2}}, {{1, 0, 0.3f, 0.3f, 0, 1, 0, 2, 1, 2, 1, 1.1f, 0, 1.1f}}, {{0, 0, 1, 0, 0.35f, 2}}, {{0, 0, 1, 0, 1, 2, 0, 2, 0, 0}, {0, 1, 1, 1}}, {{1, 0.95f, 0, 0.95f, 0, 0, 1, 0, 1, 1.2f, 0.7f, 2}}};

	private Fireworks() {
	}

	public static void init() {
		Air.add(Fireworks::draw);
	}

	/** Fires one shell. It rises for rise seconds and opens at the given point. size in blocks. */
	public static void fire(double x, double y, double z, float rise, float size, int kind, int color, int second, String text) {
		Shell s = new Shell();
		s.x = x;
		s.y = y;
		s.z = z;
		s.rise = rise;
		s.size = size;
		s.kind = kind;
		s.first = color;
		s.second = second;
		s.seed = System.nanoTime();
		s.born = Scene.time();
		s.stars = kind == CRACKLE ? 130 : kind == PALM ? 26 : kind == YEAR ? 220 : 96;
		s.text = text;
		var p = Minecraft.getInstance().player;
		s.facing = p == null ? 0 : (float) Math.atan2(p.getZ() - z, p.getX() - x);
		SHELLS[next = (next + 1) % SHELLS.length] = s;
	}

	public static void fire(double x, double y, double z, float rise, float size, Random r) {
		int c = COLORS[r.nextInt(COLORS.length)], d = COLORS[r.nextInt(COLORS.length)];
		fire(x, y, z, rise, size, r.nextInt(KINDS), c, d, null);
	}

	public static void clear() {
		java.util.Arrays.fill(SHELLS, null);
	}

	public static int active() {
		int n = 0;
		for (Shell s : SHELLS) if (s != null) n++;
		return n;
	}

	public static void sound(String name, double x, double y, double z, float loud, float pitch) {
		if (volume * loud <= 0.01f) return;
		var mc = Minecraft.getInstance();
		var cam = mc.gameRenderer.getMainCamera().position();
		double far = cam.distanceTo(new Vec3(x, y, z)), k = far > 24 ? 24 / far : 1; // direction stays, the game would mute anything farther away
		var at = new SimpleSoundInstance(FgfClient.id("firework." + name), SoundSource.AMBIENT, Math.min(1, volume * loud * (float) Math.max(0.35, Math.min(1, 90 / Math.max(1, far)))), pitch, RandomSource.create(), false, 0,
				SoundInstance.Attenuation.NONE, cam.x + (x - cam.x) * k, cam.y + (y - cam.y) * k, cam.z + (z - cam.z) * k, false);
		int late = (int) (far / 340 * 20); // sound needs time, so the flash comes first
		if (late > 0) mc.getSoundManager().playDelayed(at, late);
		else mc.getSoundManager().play(at);
	}

	private static float rnd(long seed, int i, int k) {
		long h = seed + i * 0x9E3779B97F4A7C15L + k * 0xC2B2AE3D27D4EB4FL;
		h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
		h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
		return ((h ^ h >>> 31) >>> 40) / (float) (1 << 24);
	}

	/** Direction and speed of star i, length 1 = edge of the shell. */
	private static void star(Shell s, int i, float[] o) {
		float u = i / (float) s.stars, sin = Mth.sin(s.facing), cos = Mth.cos(s.facing);
		switch (s.kind) {
			case RING, HEART -> {
				float a = u * Mth.TWO_PI, px = Mth.cos(a), py = Mth.sin(a);
				if (s.kind == HEART) {
					px = Mth.sin(a) * Mth.sin(a) * Mth.sin(a);
					py = (13 * Mth.cos(a) - 5 * Mth.cos(2 * a) - 2 * Mth.cos(3 * a) - Mth.cos(4 * a)) / 16;
				}
				float tilt = s.kind == HEART ? 0 : 0.5f;
				o[0] = -sin * px + cos * py * tilt;
				o[1] = py;
				o[2] = cos * px + sin * py * tilt;
			}
			case ATOM -> {
				int ring = i % 4;
				if (ring == 3) { // core
					sphere(s, i, o);
					for (int k = 0; k < 3; k++) o[k] *= 0.2f;
					return;
				}
				float a = i / 4 * Mth.TWO_PI / (s.stars / 4), turn = ring * Mth.PI / 3, ex = Mth.cos(a), ey = Mth.sin(a) * 0.38f, px = ex * Mth.cos(turn) - ey * Mth.sin(turn), py = ex * Mth.sin(turn) + ey * Mth.cos(turn);
				o[0] = -sin * px;
				o[1] = py;
				o[2] = cos * px;
			}
			case SPIRAL -> {
				float a = u * Mth.TWO_PI * 5, r = 0.15f + 0.85f * u;
				o[0] = Mth.cos(a) * r;
				o[1] = (u - 0.5f) * 0.9f;
				o[2] = Mth.sin(a) * r;
			}
			case DOUBLE -> {
				sphere(s, i, o);
				float k = i % 3 == 0 ? 0.45f : 1;
				for (int j = 0; j < 3; j++) o[j] *= k;
			}
			case YEAR -> digits(s, i, o, sin, cos);
			default -> {
				sphere(s, i, o);
				float k = 0.86f + 0.14f * rnd(s.seed, i, 5);
				for (int j = 0; j < 3; j++) o[j] *= k;
			}
		}
	}

	private static void sphere(Shell s, int i, float[] o) {
		float y = 1 - 2 * (i + 0.5f) / s.stars, r = Mth.sqrt(1 - y * y), a = i * 2.39996f + s.seed % 7;
		o[0] = Mth.cos(a) * r;
		o[1] = y;
		o[2] = Mth.sin(a) * r;
	}

	private static void digits(Shell s, int i, float[] o, float sin, float cos) {
		int n = s.text.length(), per = Math.max(1, s.stars / n), digit = Math.min(n - 1, i / per);
		float along = (i % per) / (float) per, px = 0, py = 0;
		float[][] lines = DIGITS[Math.clamp(s.text.charAt(digit) - '0', 0, 9)];
		float all = 0;
		for (float[] l : lines) for (int k = 0; k + 3 < l.length; k += 2) all += (float) Math.hypot(l[k + 2] - l[k], l[k + 3] - l[k + 1]);
		float want = along * all;
		out:
		for (float[] l : lines) for (int k = 0; k + 3 < l.length; k += 2) {
			float len = (float) Math.hypot(l[k + 2] - l[k], l[k + 3] - l[k + 1]);
			if (want <= len) {
				px = l[k] + (l[k + 2] - l[k]) * want / Math.max(1e-4f, len);
				py = l[k + 1] + (l[k + 3] - l[k + 1]) * want / Math.max(1e-4f, len);
				break out;
			}
			want -= len;
		}
		float across = (digit - (n - 1) / 2f) * 0.72f + (px - 0.5f) * 0.46f;
		o[0] = sin * across; // reads from left to right for the player
		o[1] = 0.46f - py * 0.46f;
		o[2] = -cos * across;
	}

	/** Streak that always turns its flat side to the camera. Coordinates relative to the camera. */
	public static void streak(Air g, float x0, float y0, float z0, float x1, float y1, float z1, float w0, float w1, int c0, int c1) {
		float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0, nx = dy * z1 - dz * y1, ny = dz * x1 - dx * z1, nz = dx * y1 - dy * x1, l = Mth.sqrt(nx * nx + ny * ny + nz * nz);
		if (l < 1e-6f) return;
		nx /= l;
		ny /= l;
		nz /= l;
		g.vertex(x0 + nx * w0, y0 + ny * w0, z0 + nz * w0, 0, 1, c0, Air.RIBBON + 0.6f);
		g.vertex(x0 - nx * w0, y0 - ny * w0, z0 - nz * w0, 0, -1, c0, Air.RIBBON + 0.6f);
		g.vertex(x1 - nx * w1, y1 - ny * w1, z1 - nz * w1, 0, -1, c1, Air.RIBBON + 0.6f);
		g.vertex(x1 + nx * w1, y1 + ny * w1, z1 + nz * w1, 0, 1, c1, Air.RIBBON + 0.6f);
	}

	private static float life(int kind) {
		return kind == WILLOW ? 4.4f : kind == PALM ? 3.4f : kind == YEAR ? 5.5f : kind == CRACKLE ? 2.8f : 2.5f;
	}

	private static void place(Shell s, float[] dir, float t, float[] o) {
		boolean stay = s.kind == YEAR || s.kind == HEART || s.kind == ATOM;
		float slow = s.kind == WILLOW ? 1.5f : s.kind == PALM ? 1.9f : 2.8f, out = s.size * (1 - (float) Math.exp(-slow * t)), fall = s.size * (s.kind == WILLOW ? 0.115f : s.kind == PALM ? 0.12f : stay ? 0.012f : 0.05f) * t * t;
		o[0] = dir[0] * out;
		o[1] = dir[1] * out - fall;
		o[2] = dir[2] * out;
	}

	private static void draw(Air normal, Air glow, float partial) {
		var cam = Minecraft.getInstance().gameRenderer.getMainCamera().position();
		float now = Scene.time();
		float[] dir = new float[3];
		java.util.Arrays.fill(LIGHT, 0);
		for (int n = 0; n < SHELLS.length; n++) {
			Shell s = SHELLS[n];
			if (s == null) continue;
			float t = now - s.born, x = (float) (s.x - cam.x), y = (float) (s.y - cam.y), z = (float) (s.z - cam.z);
			if (t < 0) {
				SHELLS[n] = null;
				continue;
			}
			if (!s.launched) {
				s.launched = true;
				if (s.rise > 0.3f) sound("launch", s.x, s.y - s.size * 2, s.z, 0.35f, 0.85f + 0.3f * rnd(s.seed, 1, 1));
			}
			float px = Math.max(0.03f, s.size * 0.012f);
			if (t < s.rise) { // climbs with a wavering tail
				float k = t / s.rise, up = 1 - (1 - k) * (1 - k), h = s.size * 2.4f;
				for (int i = 0; i < 7; i++) {
					float a = Math.max(0, up - i * 0.03f), b = Math.max(0, up - (i + 1) * 0.03f), wa = Mth.sin(a * 22 + s.seed % 9) * px * 1.4f, wb = Mth.sin(b * 22 + s.seed % 9) * px * 1.4f;
					streak(glow, x + wa, y - h * (1 - a), z, x + wb, y - h * (1 - b), z, px * (1 - i / 8f), px * (1 - (i + 1) / 8f), Theme.alpha(0xFFFFD9A0, 0.9f * (1 - i / 7f)), Theme.alpha(0xFFFF9A50, 0.8f * (1 - (i + 1) / 7f)));
				}
				continue;
			}
			t -= s.rise;
			float life = life(s.kind);
			if (!s.burst) {
				s.burst = true;
				sound(rnd(s.seed, 2, 2) > 0.5f ? "burst_a" : "burst_b", s.x, s.y, s.z, 1, 0.8f + 0.4f * rnd(s.seed, 3, 3));
			}
			if (s.kind == CRACKLE && t > 0.7f && !s.crackled) {
				s.crackled = true;
				sound("crackle", s.x, s.y, s.z, 0.8f, 0.9f + 0.2f * rnd(s.seed, 4, 4));
			}
			if (t > life) {
				SHELLS[n] = null;
				continue;
			}
			float shine = (float) Math.exp(-t * 2.6f) * Math.min(1.2f, s.size * s.size / Math.max(40, x * x + y * y + z * z) * 9);
			for (int k = 0; k < 3; k++) LIGHT[k] = Math.min(1.6f, LIGHT[k] + (s.first >> 16 - 8 * k & 255) / 255f * shine);
			if (t < 0.28f) { // flash
				float f = 1 - t / 0.28f;
				glow.billboard(x, y, z, s.size * (0.5f + 1.1f * (1 - f)), 0, Theme.alpha(Theme.mix(s.first, 0xFFFFFFFF, 0.5f), f * 0.75f), Air.DOT + 0.95f);
			}
			float left = 1 - t / life, fade = left * left * (3 - 2 * left);
			for (int i = 0; i < s.stars; i++) {
				star(s, i, dir);
				place(s, dir, t, A);
				place(s, dir, Math.max(0, t - (s.kind == WILLOW || s.kind == PALM ? 0.55f : s.kind == YEAR ? 0.03f : 0.20f)), B);
				int c = s.kind == ATOM ? i % 4 == 3 ? 0xFFFFFFFF : s.first : s.kind == WILLOW ? 0xFFFFC46A : i % 3 == 0 ? s.second : s.first;
				float a = fade, size = px;
				if (s.kind == CRACKLE && t > 0.7f) a *= rnd(s.seed, i, (int) (t * 24)) > 0.55f ? 1.3f : 0.1f;
				else if (t > life * 0.45f) a *= 0.55f + 0.45f * rnd(s.seed, i, (int) (t * 16)); // glitter at the end
				if (s.kind == PALM) size *= 2.2f;
				int hot = Theme.alpha(Theme.mix(0xFFFFFFFF, c, Math.min(1, t * 2.4f)), Math.min(1, a));
				streak(glow, x + A[0], y + A[1], z + A[2], x + B[0], y + B[1], z + B[2], size, size * 0.2f, hot, Theme.alpha(c, 0));
				glow.billboard(x + A[0], y + A[1], z + A[2], size * 2.6f, 0, Theme.alpha(hot, Math.min(1, a * 0.8f)), Air.DOT + 0.9f);
			}
		}
	}
}
