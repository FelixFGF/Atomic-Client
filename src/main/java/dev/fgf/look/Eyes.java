package dev.fgf.look;

import java.util.function.IntBinaryOperator;

/**
 * Finds the eyes on a skin. They are the pair of spots, mirrored around the nose, that stand out most from the face
 * around them. All values in face pixels: row from the top, from and to counted from the middle outwards.
 */
public record Eyes(int row, int tall, int from, int to) {
	/** Masks and faces without a clear pair. */
	public static final Eyes USUAL = new Eyes(4, 1, 1, 3);

	/** Front of the head as it is seen, with the second layer. */
	private static int[][] face(IntBinaryOperator pixel) {
		int[][] face = new int[8][8];
		for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) {
			int over = pixel.applyAsInt(40 + x, 8 + y);
			face[y][x] = (over >>> 24) > 127 ? over : pixel.applyAsInt(8 + x, 8 + y);
		}
		return face;
	}

	/** pixel = ARGB of the 64x64 skin at x, y. */
	public static Eyes find(IntBinaryOperator pixel) {
		int[][] face = face(pixel);
		Eyes best = USUAL;
		float top = 60; // less contrast than this is shading, not an eye
		for (int row = 2; row <= 5; row++) for (int from = 0; from <= 2; from++) for (int to = from + 1; to <= Math.min(4, from + 2); to++) {
			float in = 0, weak = 999;
			for (int i = from; i < to; i++) for (int x : new int[]{3 - i, 4 + i}) {
				// against the cheek below and the bridge of the nose, which are skin on nearly every face
				float d = Math.min(apart(face[row][x], face[row + 1][x]), from > 0 ? apart(face[row][x], face[row][x < 4 ? 3 : 4]) : 999);
				in += d;
				weak = Math.min(weak, d);
			}
			float score = (0.5f * in / (2 * (to - from)) + 0.5f * weak) * (1 - 0.12f * Math.abs(row - 4)) * (from == 0 ? 0.7f : 1) * (to - from == 2 ? 1.35f : 1);
			if (score > top) {
				top = score;
				best = new Eyes(row, 1, from, to);
			}
		}
		return top == 60 ? USUAL : best.grown(face);
	}

	/** The search may stop at the white or at the iris: takes the other half and further rows of the same colours along. */
	private Eyes grown(int[][] face) {
		int a = from, b = to, first = row, last = row;
		if (b - a == 1) {
			float in = a > 1 ? out(face, a - 1) : 0, side = b < 4 ? out(face, b) : 0;
			if (Math.max(in, side) > 25) {
				if (in >= side) a--;
				else b++;
			}
		}
		while (first > 2 && same(face, first - 1, a, b)) first--;
		while (last < 6 && last - first < 2 && same(face, last + 1, a, b)) last++;
		return new Eyes(first, last - first + 1, a, b);
	}

	private float out(int[][] face, int i) {
		return Math.min(apart(face[row][3 - i], face[row + 1][3 - i]), apart(face[row][4 + i], face[row + 1][4 + i]));
	}

	private boolean same(int[][] face, int y, int a, int b) {
		for (int i = a; i < b; i++) for (int x : new int[]{3 - i, 4 + i}) if (apart(face[y][x], face[row][x]) > 40) return false;
		return true;
	}

	private static float apart(int a, int b) {
		int r = (a >> 16 & 255) - (b >> 16 & 255), g = (a >> 8 & 255) - (b >> 8 & 255), l = (a & 255) - (b & 255);
		return (float) Math.sqrt(r * r + g * g + l * l);
	}
}
