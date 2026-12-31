package dev.fgf.look;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Draws contact sheets of the emotes without the game, a second instead of minutes: run main with an output folder and
 * emote ids. Columns are moments of the loop, seen from the front; the lower row is seen from the side.
 */
final class Sheet {
	private static final int W = 150, H = 170;
	private static final float[][] BOX = {{-4, 0, -4, 4, 8, 4}, {-4, -12, -2, 4, 0, 2}, {-1, -10, -2, 3, 2, 2}, {-3, -10, -2, 1, 2, 2}, {-2, -12, -2, 2, 0, 2}, {-2, -12, -2, 2, 0, 2}};
	private static final int[] PAINT = {0xD9A07A, 0x2E9C96, 0xE0AC86, 0xC98B62, 0x3B4A9A, 0x55307A};

	public static void main(String[] a) throws Exception {
		int cols = Integer.getInteger("cols", 8);
		for (int i = 1; i < a.length; i += 3) {
			int rows = Math.min(3, a.length - i);
			BufferedImage img = new BufferedImage(W * cols, 2 * H * rows, BufferedImage.TYPE_INT_RGB);
			StringBuilder name = new StringBuilder();
			for (int r = 0; r < rows; r++) {
				String id = a[i + r];
				Keys k = Moves.ALL.stream().filter(s -> s.id().equals(id)).findFirst().orElseThrow().keys();
				double from = Double.parseDouble(System.getProperty("from", "0")), to = Double.parseDouble(System.getProperty("to", "" + k.len));
				for (int c = 0; c < cols; c++) for (int side = 0; side < 2; side++) {
					double t = from + (to - from) * c / cols;
					draw(img, c * W, (2 * r + side) * H, new Rig().pose(k, t), side == 0 ? 0.35f : 1.45f);
					var g = img.createGraphics();
					g.setColor(Color.WHITE);
					g.drawString(side == 0 && c == 0 ? id : side == 0 ? String.format("%.2f", t) : "", c * W + 4, (2 * r + side) * H + 13);
					g.dispose();
				}
				name.append(name.isEmpty() ? "" : "-").append(id);
			}
			javax.imageio.ImageIO.write(img, "png", new File(a[0], name + ".png"));
		}
	}

	static void draw(BufferedImage img, int ox, int oy, Rig rig, float view) {
		float[] z = new float[W * H];
		java.util.Arrays.fill(z, 1e9f);
		for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) img.setRGB(ox + x, oy + y, 0x23242E);
		Quaternionf cam = new Quaternionf().rotationX(0.16f).rotateY((float) Math.PI + view);
		// the ground, a tile every 8 pixels
		for (int gx = -2; gx < 2; gx++) for (int gz = -2; gz < 2; gz++) quad(img, ox, oy, z, cam, (gx + gz & 1) == 0 ? 0x3A3C4A : 0x323440, 1, new Vector3f(gx * 8, 0, gz * 8), new Vector3f(gx * 8 + 8, 0, gz * 8), new Vector3f(gx * 8 + 8, 0, gz * 8 + 8), new Vector3f(gx * 8, 0, gz * 8 + 8));
		for (int p = 0; p < 6; p++) {
			float[] b = BOX[p];
			Vector3f[] v = new Vector3f[8];
			for (int i = 0; i < 8; i++) {
				v[i] = new Vector3f((i & 1) == 0 ? b[0] : b[3], ((i & 2) == 0 ? b[1] : b[4]) * rig.tall[p], (i & 4) == 0 ? b[2] : b[5]);
				rig.rot[p].transform(v[i]).add(rig.pos[p]).sub(0, 12, 0);
				rig.turn.transform(v[i]).add(rig.hips);
			}
			int[][] f = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};
			float[] light = {1, 0.7f, 0.5f, 1.12f, 0.82f, 0.82f};
			for (int i = 0; i < 6; i++) quad(img, ox, oy, z, cam, PAINT[p], light[i], v[f[i][0]], v[f[i][1]], v[f[i][2]], v[f[i][3]]);
			if (p == 0) for (int e = 0; e < 2; e++) { // eyes show where the head looks
				Vector3f[] q = {new Vector3f(e == 0 ? -3 : 1, 3, -4.05f), new Vector3f(e == 0 ? -1 : 3, 3, -4.05f), new Vector3f(e == 0 ? -1 : 3, 4.3f, -4.05f), new Vector3f(e == 0 ? -3 : 1, 4.3f, -4.05f)};
				for (var x : q) {
					rig.rot[0].transform(x).add(rig.pos[0]).sub(0, 12, 0);
					rig.turn.transform(x).add(rig.hips);
				}
				quad(img, ox, oy, z, cam, 0x202040, 1, q[0], q[1], q[2], q[3]);
			}
			if (p == 2 || p == 3) { // hands darker, so contacts can be judged
				Vector3f h = new Vector3f(rig.hand[p - 2]).sub(0, 12, 0);
				rig.turn.transform(h).add(rig.hips);
			}
		}
	}

	private static void quad(BufferedImage img, int ox, int oy, float[] z, Quaternionf cam, int rgb, float l, Vector3f a, Vector3f b, Vector3f c, Vector3f d) {
		int col = 0;
		for (int s = 16; s >= 0; s -= 8) col |= Math.min(255, (int) ((rgb >> s & 255) * l)) << s;
		tri(img, ox, oy, z, cam, col, a, b, c);
		tri(img, ox, oy, z, cam, col, a, c, d);
	}

	private static void tri(BufferedImage img, int ox, int oy, float[] z, Quaternionf cam, int col, Vector3f... p) {
		float[] x = new float[3], y = new float[3], d = new float[3];
		for (int i = 0; i < 3; i++) {
			Vector3f v = cam.transform(new Vector3f(p[i]));
			x[i] = W / 2f + v.x * 3.6f;
			y[i] = H - 24 - v.y * 3.6f;
			d[i] = -v.z;
		}
		float area = (x[1] - x[0]) * (y[2] - y[0]) - (x[2] - x[0]) * (y[1] - y[0]);
		if (Math.abs(area) < 1e-4f) return;
		int x0 = Math.max(0, (int) Math.min(x[0], Math.min(x[1], x[2]))), x1 = Math.min(W - 1, (int) Math.max(x[0], Math.max(x[1], x[2])) + 1);
		int y0 = Math.max(0, (int) Math.min(y[0], Math.min(y[1], y[2]))), y1 = Math.min(H - 1, (int) Math.max(y[0], Math.max(y[1], y[2])) + 1);
		for (int py = y0; py <= y1; py++) for (int px = x0; px <= x1; px++) {
			float u = ((x[1] - px) * (y[2] - py) - (x[2] - px) * (y[1] - py)) / area, v = ((x[2] - px) * (y[0] - py) - (x[0] - px) * (y[2] - py)) / area, w = 1 - u - v;
			if (u < 0 || v < 0 || w < 0) continue;
			float depth = u * d[0] + v * d[1] + w * d[2];
			if (depth >= z[py * W + px]) continue;
			z[py * W + px] = depth;
			img.setRGB(ox + px, oy + py, col);
		}
	}
}
