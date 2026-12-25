package dev.fgf.media;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/** Changes to one picture: crop (shares of the size), filter, frame, text boxes. */
public final class Edit {
	static final String[] FILTERS = {"None", "Warm", "Cold", "Vivid", "Black and white", "Old film", "Winter"}, FRAMES = {"None", "White", "Instant photo", "Christmas"}, FONTS = {"SansSerif", "Serif", "Monospaced", "Impact", "Arial Black", "Comic Sans MS", "Segoe Script"};
	float l, t, r = 1, b = 1;
	int filter, frame;
	/** A text box. x and y are its middle as parts of the picture, size is the letter height as a part of its height. */
	record Box(float x, float y, float size, int font, int color, String text) {
	}

	java.util.List<Box> boxes = new java.util.ArrayList<>();
	/** Drawn on the picture. Points are parts of its width and height, size is a part of the height. */
	record Stroke(int tool, int color, float size, java.util.List<float[]> points) {
	}

	/** Tools: 0 crop, 1 pen, 2 marker, 3 line, 4 arrow, 5 box. Tool 6 makes text boxes, not strokes. */
	java.util.List<Stroke> strokes = new java.util.ArrayList<>();

	Edit copy() {
		Edit e = new Edit();
		e.l = l;
		e.t = t;
		e.r = r;
		e.b = b;
		e.filter = filter;
		e.frame = frame;
		e.boxes = new java.util.ArrayList<>(boxes);
		e.strokes = new java.util.ArrayList<>(strokes);
		return e;
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof Edit e && l == e.l && t == e.t && r == e.r && b == e.b && filter == e.filter && frame == e.frame && boxes.equals(e.boxes);
	}

	@Override
	public int hashCode() {
		return boxes.hashCode() + filter * 31 + frame;
	}

	public static byte[] png(BufferedImage i) throws IOException {
		var out = new ByteArrayOutputStream();
		ImageIO.write(i, "png", out);
		return out.toByteArray();
	}

	/** Small enough for the service: at most 2560 wide, and a JPEG carries no hidden notes. */
	public static byte[] jpeg(BufferedImage i) throws IOException {
		if (i == null) throw new IOException("no picture");
		int w = Math.min(2560, i.getWidth()), h = Math.max(1, Math.round(i.getHeight() * (w / (float) i.getWidth())));
		BufferedImage flat = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = flat.createGraphics();
		g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g.drawImage(i, 0, 0, w, h, null);
		g.dispose();
		var writer = javax.imageio.ImageIO.getImageWritersByFormatName("jpg").next();
		try {
			for (float q = 0.93f; ; q -= 0.12f) {
				var out = new java.io.ByteArrayOutputStream();
				var how = writer.getDefaultWriteParam();
				how.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT);
				how.setCompressionQuality(q);
				try (var stream = javax.imageio.ImageIO.createImageOutputStream(out)) {
					writer.setOutput(stream);
					writer.write(null, new javax.imageio.IIOImage(flat, null, null), how);
				}
				if (out.size() < 4_000_000 || q < 0.4f) return out.toByteArray();
			}
		} finally {
			writer.dispose();
		}
	}

	public static BufferedImage fit(BufferedImage i, int max) {
		float s = Math.min(1, (float) max / Math.max(i.getWidth(), i.getHeight()));
		return scaled(i, 0, 0, i.getWidth(), i.getHeight(), Math.max(1, Math.round(i.getWidth() * s)), Math.max(1, Math.round(i.getHeight() * s)));
	}

	private static BufferedImage scaled(BufferedImage i, int x0, int y0, int x1, int y1, int w, int h) {
		BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = o.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.drawImage(i, 0, 0, w, h, x0, y0, x1, y1, null);
		g.dispose();
		return o;
	}

	BufferedImage apply(BufferedImage in) {
		int x0 = Math.round(in.getWidth() * l), y0 = Math.round(in.getHeight() * t), w = Math.max(8, Math.round(in.getWidth() * (r - l))), h = Math.max(8, Math.round(in.getHeight() * (b - t)));
		w = Math.min(w, in.getWidth() - x0);
		h = Math.min(h, in.getHeight() - y0);
		BufferedImage i = scaled(in, x0, y0, x0 + w, y0 + h, w, h);
		if (filter > 0) {
			int[] px = i.getRGB(0, 0, w, h, null, 0, w);
			for (int n = 0; n < px.length; n++) px[n] = tone(px[n]);
			i.setRGB(0, 0, w, h, px, 0, w);
		}
		paint(i, in.getWidth(), in.getHeight(), x0, y0);
		int edge = border(w, h)[0], foot = border(w, h)[1];
		BufferedImage o = new BufferedImage(w + 2 * edge, h + edge + foot, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = o.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setColor(frame == 3 ? new Color(0x7C1F2B) : new Color(0xF7F6F2));
		g.fillRect(0, 0, o.getWidth(), o.getHeight());
		g.drawImage(i, edge, edge, null);
		if (frame == 3) lights(g, o.getWidth(), o.getHeight(), edge);
		g.dispose();
		return o;
	}

	/** Border around a picture of this size: left, right and top are equal, the lower one can be wider. */
	int[] border(int w, int h) {
		int edge = frame == 0 ? 0 : Math.round(Math.min(w, h) * (frame == 2 ? 0.06f : 0.04f));
		return new int[]{edge, frame == 2 ? edge * 3 : edge};
	}

	void paint(BufferedImage i, int w, int h, int x0, int y0) {
		if (strokes.isEmpty() && boxes.isEmpty()) return;
		Graphics2D g = i.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.translate(-x0, -y0);
		for (Stroke s : strokes) {
			g.setColor(new Color(s.color & 0xFFFFFF | (s.tool == 2 ? 0x66000000 : 0xFF000000), true));
			g.setStroke(new BasicStroke(Math.max(1, s.size * h), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			var path = new java.awt.geom.Path2D.Float();
			for (float[] l : lines(s, (float) w / h)) {
				var p = path.getCurrentPoint();
				if (p == null || Math.abs(p.getX() - l[0] * w) + Math.abs(p.getY() - l[1] * h) > 0.01) path.moveTo(l[0] * w, l[1] * h);
				path.lineTo(l[2] * w, l[3] * h);
			}
			g.draw(path); // one path, so a marker does not get darker where it overlaps itself
		}
		for (Box b : boxes) {
			if (b.text.isBlank()) continue;
			g.setFont(font(b, h));
			float[] r = bounds(b, w, h);
			var shape = g.getFont().createGlyphVector(g.getFontRenderContext(), b.text).getOutline(r[0] * w, r[1] * h + g.getFontMetrics().getAscent());
			g.setColor(new Color(0, 0, 0, 170)); // a dark rim keeps light text readable on snow and sky
			g.setStroke(new BasicStroke(b.size * h * 0.12f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			if ((b.color & 0xFFFFFF) != 0x101218) g.draw(shape);
			g.setColor(new Color(b.color | 0xFF000000, true));
			g.fill(shape);
		}
		g.dispose();
	}

	private static Font font(Box b, int h) {
		return new Font(FONTS[b.font], Font.BOLD, 1).deriveFont(Math.max(1, b.size * h));
	}

	/** The place of a box as parts x0 y0 x1 y1 of a picture of this size. */
	static float[] bounds(Box b, int w, int h) {
		var at = font(b, h).getStringBounds(b.text.isBlank() ? "Text" : b.text, new java.awt.font.FontRenderContext(null, true, true));
		float bw = (float) at.getWidth() / w, bh = (float) at.getHeight() / h;
		return new float[]{b.x - bw / 2, b.y - bh / 2, b.x + bw / 2, b.y + bh / 2};
	}

	/** Every tool as straight pieces x0 y0 x1 y1. */
	static java.util.List<float[]> lines(Stroke s, float aspect) {
		var out = new java.util.ArrayList<float[]>();
		var p = s.points;
		if (p.isEmpty()) return out;
		float[] a = p.getFirst(), b = p.getLast();
		if (s.tool <= 2) {
			if (p.size() == 1) out.add(new float[]{a[0], a[1], a[0], a[1]});
			for (int i = 1; i < p.size(); i++) out.add(new float[]{p.get(i - 1)[0], p.get(i - 1)[1], p.get(i)[0], p.get(i)[1]});
		} else if (s.tool == 5) {
			out.add(new float[]{a[0], a[1], b[0], a[1]});
			out.add(new float[]{b[0], a[1], b[0], b[1]});
			out.add(new float[]{b[0], b[1], a[0], b[1]});
			out.add(new float[]{a[0], b[1], a[0], a[1]});
		} else {
			out.add(new float[]{a[0], a[1], b[0], b[1]});
			double dx = (b[0] - a[0]) * aspect, dy = b[1] - a[1], len = Math.hypot(dx, dy), head = Math.min(len * 0.4, 0.03 + s.size * 3);
			if (s.tool == 4 && len > 0.001) for (int side = -1; side <= 1; side += 2) {
				double t = Math.atan2(dy, dx) + Math.PI + side * 0.5;
				out.add(new float[]{b[0], b[1], (float) (b[0] + Math.cos(t) * head / aspect), (float) (b[1] + Math.sin(t) * head)});
			}
		}
		return out;
	}

	private static void lights(Graphics2D g, int w, int h, int edge) {
		Color[] c = {new Color(0xFFD27A), new Color(0xE84A4A), new Color(0x4CC46C), new Color(0x7FC8FF)};
		int n = 0, d = Math.max(3, edge / 2);
		for (int x = edge; x < w - edge / 2; x += edge * 2, n++) {
			g.setColor(c[n % 4]);
			g.fillOval(x - d / 2, edge / 2 - d / 2, d, d);
			g.fillOval(x - d / 2, h - edge / 2 - d / 2, d, d);
		}
		for (int y = edge * 2; y < h - edge; y += edge * 2, n++) {
			g.setColor(c[n % 4]);
			g.fillOval(edge / 2 - d / 2, y - d / 2, d, d);
			g.fillOval(w - edge / 2 - d / 2, y - d / 2, d, d);
		}
	}

	private int tone(int p) {
		float r = (p >> 16 & 255) / 255f, g = (p >> 8 & 255) / 255f, b = (p & 255) / 255f, l = 0.299f * r + 0.587f * g + 0.114f * b;
		switch (filter) {
			case 1 -> {
				r *= 1.10f;
				b *= 0.86f;
			}
			case 2 -> {
				r *= 0.88f;
				b *= 1.12f;
			}
			case 3 -> {
				r = l + (r - l) * 1.45f;
				g = l + (g - l) * 1.45f;
				b = l + (b - l) * 1.45f;
			}
			case 4 -> r = g = b = (l - 0.5f) * 1.1f + 0.5f;
			case 5 -> {
				r = l * 1.05f + 0.05f;
				g = l * 0.92f + 0.04f;
				b = l * 0.72f + 0.04f;
			}
			default -> {
				float s = l * l * 0.35f; // bright areas turn to snow
				r = (l + (r - l) * 0.7f) * 0.94f + s;
				g = (l + (g - l) * 0.7f) * 0.99f + s;
				b = (l + (b - l) * 0.7f) * 1.08f + s;
			}
		}
		return 0xFF000000 | c(r) << 16 | c(g) << 8 | c(b);
	}

	private static int c(float v) {
		return Math.clamp(Math.round(v * 255), 0, 255);
	}
}
