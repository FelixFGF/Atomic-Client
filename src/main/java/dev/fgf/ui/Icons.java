package dev.fgf.ui;

import java.util.HashMap;
import java.util.Map;

/** Line icons on a 24 unit grid: "x0 y0 x1 y1 ..." polylines separated by '|', "o cx cy r" rings, "f cx cy r" dots. */
public final class Icons {
	private static final Map<String, Object[]> SHAPES = new HashMap<>();

	private Icons() {
	}

	static {
		add("general", "4 7 20 7|4 17 20 17|o 9 7 2.6|o 15 17 2.6");
		add("hud", "3 5 21 5 21 19 3 19 3 5|6 8.5 10 8.5|14 15.5 18 15.5|6 15.5 8 15.5");
		add("sky", "4 18 8 11 12 15 16 8 20 18|f 7 5.5 1.3|f 17 4 1|f 12.5 7 .9");
		add("lyrics", "4 6 20 6|4 11 15 11|4 16 18 16|4 21 10 21");
		add("music", "9 18 9 5 19 3 19 16|o 6.5 18 2.5|o 16.5 16 2.5");
		add("performance", "13 2 5 13 12 13 10 22 19 10 12 10 13 2");
		add("cosmetics", "12 6 12 20|12 8 4 4 3 12 7 13 6 17 12 15|12 8 20 4 21 12 17 13 18 17 12 15");
		add("social", "o 9 8 3.4|3 20 4 15.5 9 14 14 15.5 15 20|o 17 9 2.4|17 14 20.5 15.5 21 19");
		add("ai", "12 3 14 10 21 12 14 14 12 21 10 14 3 12 10 10 12 3");
		add("server", "4 4 20 4 20 10 4 10 4 4|4 14 20 14 20 20 4 20 4 14|f 7.5 7 1|f 7.5 17 1");
		add("keys", "3 7 21 7 21 17 3 17 3 7|7 14 17 14|f 7 10.5 .9|f 12 10.5 .9|f 17 10.5 .9");
		add("profiles", "5 4 19 4 19 20 12 16 5 20 5 4");
		add("search", "o 10 10 6|14.5 14.5 20 20");
		add("close", "6 6 18 18|18 6 6 18");
		add("back", "14 5 7 12 14 19");
		add("next", "10 5 17 12 10 19");
		add("down", "6 9 12 15 18 9");
		add("check", "5 13 10 18 19 7");
		add("plus", "12 5 12 19|5 12 19 12");
		add("minus", "5 12 19 12");
		add("pen", "4 20 5.5 15 15 5.5 18.5 9 9 18.5 4 20|13 7.5 16.5 11");
		add("crop", "7 3 7 17 21 17|3 7 17 7 17 21");
		add("line", "5 19 19 5");
		add("arrow", "5 19 19 5|10 5 19 5 19 14");
		add("frame", "4 6 20 6 20 18 4 18 4 6");
		add("marker", "4 20 20 20|8 15 15 5 19 8 12 17 8 17 8 15");
		add("text", "5 8 5 5 19 5 19 8|12 5 12 19|9 19 15 19");
		add("trash", "5 7 19 7|9 7 9 4 15 4 15 7|7 7 8 20 16 20 17 7");
		add("edit", "4 20 5 15 16 4 20 8 9 19 4 20");
		add("play", "8 5 19 12 8 19 8 5");
		add("pause", "9 5 9 19|15 5 15 19");
		add("skip", "6 5 15 12 6 19 6 5|18 5 18 19");
		add("prev", "18 5 9 12 18 19 18 5|6 5 6 19");
		add("heart", "12 20 4 12 4 7 8 5 12 9 16 5 20 7 20 12 12 20");
		add("image", "3 5 21 5 21 19 3 19 3 5|3 16 9 11 13 15 16 12 21 16|o 16.5 9 1.4");
		add("camera", "3 8 7 8 9 5 15 5 17 8 21 8 21 19 3 19 3 8|o 12 13.2 3.6|f 18 10.8 1");
		add("record", "o 12 12 9|f 12 12 4.6");
		add("clip", "3 9 21 9 21 20 3 20 3 9|3 9 4 4 21 6 21 9|8 4.5 10 9|14 5.2 16 9");
		add("box", "12 3 20 7.5 20 16.5 12 21 4 16.5 4 7.5 12 3|4 7.5 12 12 20 7.5|12 12 12 21");
		add("bell", "6 17 6 10 8 6 12 5 16 6 18 10 18 17 6 17|10 20 14 20");
		add("send", "4 12 20 4 14 20 11 13 4 12|11 13 20 4");
		add("shield", "12 3 19 6 19 12 12 21 5 12 5 6 12 3");
		add("refresh", "19 12 17 7 12 5 7 7 5 12 7 17 12 19 16 17.5|19 6 19 12 13.5 11");
		add("folder", "3 6 10 6 12 8.5 21 8.5 21 19 3 19 3 6");
		add("eye", "2 12 7 7 12 5.5 17 7 22 12 17 17 12 18.5 7 17 2 12|o 12 12 3");
		add("power", "12 3 12 12|7 6.5 4.5 11 5.5 16 9 19.5 15 19.5 18.5 16 19.5 11 17 6.5");
		add("globe", "o 12 12 9|3 12 21 12|12 3 8 8 8 16 12 21|12 3 16 8 16 16 12 21");
		add("user", "o 12 8 4|4 21 5.5 16 12 14 18.5 16 20 21");
		add("download", "12 4 12 15|7 10.5 12 15.5 17 10.5|5 20 19 20");
		add("undo", "8 5 4 9 8 13|4 9 15 9 19 12 19 16 16 19 10 19");
		add("volume", "4 9 8 9 13 5 13 19 8 15 4 15 4 9|16.5 9 18 12 16.5 15");
		add("gear", "4 7 14 7|18 7 20 7|16 5 16 9|4 12 7 12|11 12 20 12|9 10 9 14|4 17 13 17|17 17 20 17|15 15 15 19");
		add("shirt", "8 4 4 7 6 11 8 10 8 20 16 20 16 10 18 11 20 7 16 4 14 6 12 6.6 10 6 8 4");
		add("chart", "4 20 20 20|7 20 7 13|12 20 12 6|17 20 17 10");
		add("wifi", "4 10 8 7 12 6 16 7 20 10|7 13.5 12 11 17 13.5|12 17 12 17.6");
		add("flag", "6 21 6 4 18 5.5 15 9 18 13 6 13");
		add("link", "10 14 14 10|8 11 5.5 13.5 5 16.5 7.5 19 10.5 18.5 13 16|11 8 13.5 5.5 16.5 5 19 7.5 18.5 10.5 16 13");
		add("exit", "14 4 6 4 6 20 14 20|11 12 20 12|16.5 8.5 20 12 16.5 15.5");
		add("mic", "9 5 10 3.5 12 3 14 3.5 15 5 15 11 14 12.5 12 13 10 12.5 9 11 9 5|5.5 11 6.5 14.5 9 16.5 12 17 15 16.5 17.5 14.5 18.5 11|12 17 12 21|8.5 21 15.5 21");
		add("mic_off", "9 5 10 3.5 12 3 14 3.5 15 5 15 11 14 12.5 12 13 10 12.5 9 11 9 5|5.5 11 6.5 14.5 9 16.5 12 17 15 16.5 17.5 14.5 18.5 11|12 17 12 21|4 3 20 21");
		add("mute", "4 9 8 9 13 5 13 19 8 15 4 15 4 9|16 9.5 21 14.5|21 9.5 16 14.5");
		add("offline", "3 9 7.5 6 12 5 16.5 6 21 9|6.5 13 9 11.5 12 11 15 11.5 17.5 13|f 12 18 1.6|4 3 20 21");
		add("lock", "6 11 18 11 18 20 6 20 6 11|8.5 11 8.5 7 10 4.8 12 4 14 4.8 15.5 7 15.5 11|f 12 15.5 1.5");
		add("star", "12 3.5 14.6 9.2 20.8 9.9 16.2 14 17.5 20.2 12 17 6.5 20.2 7.8 14 3.2 9.9 9.4 9.2 12 3.5");
		add("star_on", "12 3.5 14.6 9.2 20.8 9.9 16.2 14 17.5 20.2 12 17 6.5 20.2 7.8 14 3.2 9.9 9.4 9.2 12 3.5|f 12 12.5 4.6|12 6 12 12|6 11 12 12|18 11 12 12|8 18 12 12|16 18 12 12");
		add("move", "12 3 12 21|3 12 21 12|9 6 12 3 15 6|9 18 12 21 15 18|6 9 3 12 6 15|18 9 21 12 18 15");
	}

	private static void add(String name, String spec) {
		String[] parts = spec.split("\\|");
		Object[] out = new Object[parts.length];
		for (int p = 0; p < parts.length; p++) {
			String s = parts[p];
			char kind = Character.isLetter(s.charAt(0)) ? s.charAt(0) : 'l';
			String[] nums = (kind == 'l' ? s : s.substring(2)).split(" ");
			float[] f = new float[nums.length + 1];
			f[0] = kind;
			for (int i = 0; i < nums.length; i++) f[i + 1] = Float.parseFloat(nums[i]);
			out[p] = f;
		}
		SHAPES.put(name, out);
	}

	/** turn in radians, part 0..1 = how much of every line is drawn already. */
	public static void draw(Draw d, String name, float x, float y, float size, int color, float turn, float part) {
		Object[] shape = SHAPES.get(name);
		if (shape == null || part <= 0) return;
		if (turn == 0 && part >= 1) {
			draw(d, name, x, y, size, color);
			return;
		}
		float k = size / 24f, w = 1.7f * k, c = (float) Math.cos(turn) * k, s = (float) Math.sin(turn) * k, cx = x + size / 2, cy = y + size / 2;
		for (Object piece : shape) {
			float[] f = (float[]) piece;
			if (f[0] == 'o' || f[0] == 'f') {
				float px = f[1] - 12, py = f[2] - 12, r = f[3] * k * part, ox = cx + px * c - py * s, oy = cy + px * s + py * c;
				if (f[0] == 'o') d.ring(ox - r, oy - r, 2 * r, 2 * r, r, w, color);
				else d.circle(ox, oy, r, color);
				continue;
			}
			float all = 0;
			for (int i = 1; i + 3 < f.length; i += 2) all += (float) Math.hypot(f[i + 2] - f[i], f[i + 3] - f[i + 1]);
			float left = all * Math.min(1, part);
			for (int i = 1; i + 3 < f.length && left > 0; i += 2) {
				float l = (float) Math.hypot(f[i + 2] - f[i], f[i + 3] - f[i + 1]), t = l <= 0 ? 1 : Math.min(1, left / l);
				float ax = f[i] - 12, ay = f[i + 1] - 12, bx = ax + (f[i + 2] - f[i]) * t, by = ay + (f[i + 3] - f[i + 1]) * t;
				d.line(cx + ax * c - ay * s, cy + ax * s + ay * c, cx + bx * c - by * s, cy + bx * s + by * c, w, color);
				left -= l;
			}
		}
	}

	public static void draw(Draw d, String name, float x, float y, float size, int color) {
		Object[] shape = SHAPES.get(name);
		if (shape == null) return;
		float k = size / 24f, w = 1.7f * k;
		for (Object part : shape) {
			float[] f = (float[]) part;
			if (f[0] == 'o') d.ring(x + (f[1] - f[3]) * k, y + (f[2] - f[3]) * k, 2 * f[3] * k, 2 * f[3] * k, f[3] * k, w, color);
			else if (f[0] == 'f') d.circle(x + f[1] * k, y + f[2] * k, f[3] * k, color);
			else for (int i = 1; i + 3 < f.length; i += 2) d.line(x + f[i] * k, y + f[i + 1] * k, x + f[i + 2] * k, y + f[i + 3] * k, w, color);
		}
	}

	private static final float[] ORBITS = new float[3 * 37 * 2];

	static {
		for (int o = 0; o < 3; o++) for (int i = 0; i <= 36; i++) {
			double a = 2 * Math.PI * i / 36 - Math.PI / 6, r = Math.toRadians(90 + o * 120), x = Math.cos(a), y = 0.40 * Math.sin(a);
			ORBITS[(o * 37 + i) * 2] = (float) (x * Math.cos(r) - y * Math.sin(r));
			ORBITS[(o * 37 + i) * 2 + 1] = (float) -(x * Math.sin(r) + y * Math.cos(r));
		}
	}

	/** The emblem of tools/icons.py. x = middle, y = upper edge, size = height. */
	public static void logo(Draw d, float x, float y, float size, int orbit, int core) {
		float k = size / 2.1f, cy = y + size / 2;
		for (int o = 0; o < 3; o++) {
			for (int i = 0; i < 36; i++) {
				int j = (o * 37 + i) * 2;
				float w = 2 * (0.034f + 0.052f * (0.5f - 0.5f * (float) Math.cos(2 * Math.PI * (i + 0.5) / 36))) * k;
				d.line(x + ORBITS[j] * k, cy + ORBITS[j + 1] * k, x + ORBITS[j + 2] * k, cy + ORBITS[j + 3] * k, Math.max(w, 0.8f), orbit);
			}
			int e = o * 37 * 2;
			d.circle(x + ORBITS[e] * k, cy + ORBITS[e + 1] * k, 0.115f * k, core);
		}
		d.circle(x, cy, 0.185f * k, core);
	}
}
