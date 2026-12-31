package dev.fgf.ui;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import dev.fgf.FgfClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.GuiElementRenderState;
import net.minecraft.client.renderer.RenderPipelines;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Interface drawing. Shapes, text, glass and one image go into a single vertex batch in painter's order,
 * so a whole screen or HUD is one draw call. Vertex arrays are pooled, drawing does not allocate per shape.
 */
public class Draw {
	private static final VertexFormat FORMAT = VertexFormat.builder().add("Position", VertexFormatElement.POSITION).add("Color", VertexFormatElement.COLOR)
			.add("UV0", VertexFormatElement.UV0).add("UV1", VertexFormatElement.UV1).add("UV2", VertexFormatElement.UV2)
			.add("LineWidth", VertexFormatElement.LINE_WIDTH).build();
	private static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET).withLocation(FgfClient.id("pipeline/ui"))
			.withVertexShader(FgfClient.id("core/ui")).withFragmentShader(FgfClient.id("core/ui"))
			.withSampler("Sampler1").withSampler("Sampler2").withVertexFormat(FORMAT, VertexFormat.Mode.QUADS).build();
	private static final int STRIDE = 8;
	private static final List<int[]> POOL = new ArrayList<>();
	private static final List<int[]> LENT = new ArrayList<>();
	private static final int FILL = Float.floatToRawIntBits(0), RING = Float.floatToRawIntBits(1), GLOW = Float.floatToRawIntBits(2),
			GLASS = Float.floatToRawIntBits(3), TEXT = Float.floatToRawIntBits(4), IMAGE = Float.floatToRawIntBits(5), PART = Float.floatToRawIntBits(6);

	public GuiGraphics g;
	/** Multiplied into every colour, for fades. */
	public float alpha = 1;
	private Matrix3x2fStack pose;
	private int[] v = new int[0];
	private int n;
	private float minX, minY, maxX, maxY;
	private boolean glass;
	private GpuTextureView image;
	/** Own screens cut their corners in steps, HUD parts keep the radius the player chose. */
	public boolean stepped;

	/** Dots and knobs stay round, everything else gets the cut corners. */
	private float corner(float w, float h, float r) {
		float small = Math.min(w, h);
		return !stepped || r <= 0 || r >= small / 2 - 0.05f && Math.max(w, h) < small * 2.5f ? r : Math.max(Theme.step(r), -small / 4);
	}

	public Draw begin(GuiGraphics graphics) {
		g = graphics;
		pose = graphics.pose();
		alpha = 1;
		return this;
	}

	/** Called once per frame after the interface was drawn: vertex arrays may be reused. */
	public static void endFrame() {
		POOL.addAll(LENT);
		LENT.clear();
	}

	// ---- shapes ----

	public void rect(float x, float y, float w, float h, float r, int c) {
		box(x, y, w, h, r, 0, 0, FILL, c, c, c, c);
	}

	public void gradV(float x, float y, float w, float h, float r, int top, int bottom) {
		box(x, y, w, h, r, 0, 0, FILL, top, bottom, bottom, top);
	}

	public void gradH(float x, float y, float w, float h, float r, int left, int right) {
		box(x, y, w, h, r, 0, 0, FILL, left, left, right, right);
	}

	public void ring(float x, float y, float w, float h, float r, float thickness, int c) {
		box(x, y, w, h, r, thickness, 0, RING, c, c, c, c);
	}

	public void glow(float x, float y, float w, float h, float r, float soft, int c) {
		box(x, y, w, h, r, soft, soft, GLOW, c, c, c, c);
	}

	/** Frosted panel. tint alpha = how much of the tint covers the blurred background. */
	public void glass(float x, float y, float w, float h, float r, int tint) {
		if (!Ui.glassEnabled) {
			rect(x, y, w, h, r, Theme.alpha(tint | 0xFF000000, 0.86f));
			ring(x, y, w, h, r, 0.7f, Theme.LINE);
			return;
		}
		glass = true;
		float a = alpha;
		alpha = 1; // the fade travels separately, tint strength must stay
		box(x, y, w, h, r, a, 0, GLASS, tint, tint, tint, tint);
		alpha = a;
	}

	public void image(GpuTextureView texture, float x, float y, float w, float h, float r, int tint) {
		if (texture == null) return;
		if (image != null && image != texture) flush();
		image = texture;
		box(x, y, w, h, r, 0, 0, IMAGE, tint, tint, tint, tint);
	}

	/** Part of a texture, cut to a rounded box. u and v are texture shares. */
	public void imagePart(GpuTextureView texture, float x, float y, float w, float h, float r, int tint, float u0, float v0, float u1, float v1) {
		if (image != null && image != texture) flush();
		image = texture;
		int size = pack(w / 2, h / 2), prm = pack(corner(w, h, r), 1), c = color(tint);
		// the corners carry texture coordinates, the shader gets the box position from them and UV1/UV2
		need(4);
		vertex(x, y, u0, v0, c, size, prm, PART);
		vertex(x, y + h, u0, v1, c, size, prm, PART);
		vertex(x + w, y + h, u1, v1, c, size, prm, PART);
		vertex(x + w, y, u1, v0, c, size, prm, PART);
	}

	/** Line with round ends. */
	public void line(float x0, float y0, float x1, float y1, float width, int c) {
		float dx = x1 - x0, dy = y1 - y0, len = (float) Math.sqrt(dx * dx + dy * dy);
		if (len < 1e-4f) {
			dx = 1;
			dy = 0;
		} else {
			dx /= len;
			dy /= len;
		}
		float hw = len / 2 + width / 2, hh = width / 2, cx = (x0 + x1) / 2, cy = (y0 + y1) / 2, e = 1;
		int col = color(c), size = pack(hw, hh), prm = pack(hh, 0);
		need(4);
		for (int i = 0; i < 4; i++) {
			float lx = (i < 2 ? -1 : 1) * (hw + e), ly = (i == 0 || i == 3 ? -1 : 1) * (hh + e);
			vertex(cx + lx * dx - ly * dy, cy + lx * dy + ly * dx, lx, ly, col, size, prm, FILL);
		}
	}

	public void circle(float cx, float cy, float r, int c) {
		rect(cx - r, cy - r, 2 * r, 2 * r, r, c);
	}

	private void box(float x, float y, float w, float h, float r, float p, float grow, int kind, int c0, int c1, int c2, int c3) {
		if (w <= 0 || h <= 0 || alpha <= 0.002f) return;
		float hw = w / 2, hh = h / 2, cx = x + hw, cy = y + hh, e = grow + 0.75f;
		int size = pack(hw, hh), prm = pack(corner(w, h, r), p);
		need(4);
		vertex(x - e, y - e, -hw - e, -hh - e, color(c0), size, prm, kind);
		vertex(x - e, y + h + e, -hw - e, hh + e, color(c1), size, prm, kind);
		vertex(x + w + e, y + h + e, hw + e, hh + e, color(c2), size, prm, kind);
		vertex(x + w + e, y - e, hw + e, -hh - e, color(c3), size, prm, kind);
	}

	// ---- text ----

	public void text(SdfFont f, String s, float x, float y, float size, int c) {
		text(f, s, x, y, size, c, 0, 0, 0);
	}

	/** y is the top of the line. weight and glow are 0..1. */
	public void text(SdfFont f, String s, float x, float y, float size, int c, float spacing, float weight, float glow) {
		if (s == null || s.isEmpty() || alpha <= 0.002f) return;
		if (!f.covers(s)) {
			vanilla(s, x, y, size, c);
			return;
		}
		int col = color(c), prm = pack(weight, glow);
		for (int i = 0; i < s.length(); ) {
			int cp = s.codePointAt(i);
			SdfFont.Glyph q = f.glyph(cp);
			i += Character.charCount(cp);
			if (q == null) continue;
			if (q.w() > 0) {
				need(4);
				float x0 = x + q.x() * size, y0 = y + q.y() * size, x1 = x0 + q.w() * size, y1 = y0 + q.h() * size;
				vertex(x0, y0, q.u0(), q.v0(), col, 0, prm, TEXT);
				vertex(x0, y1, q.u0(), q.v1(), col, 0, prm, TEXT);
				vertex(x1, y1, q.u1(), q.v1(), col, 0, prm, TEXT);
				vertex(x1, y0, q.u1(), q.v0(), col, 0, prm, TEXT);
			}
			x += q.advance() * size + spacing;
		}
	}

	/** Characters outside the bundled fonts (Japanese titles, emoji) use the game font. */
	private void vanilla(String s, float x, float y, float size, int c) {
		flush();
		float k = size / 10.5f;
		pose.pushMatrix();
		pose.translate(x, y + size * 0.12f);
		pose.scale(k, k);
		g.drawString(Minecraft.getInstance().font, s, 0, 0, Theme.alpha(c, alpha), false);
		pose.popMatrix();
	}

	public float width(SdfFont f, String s, float size) {
		return f.covers(s) ? f.width(s, size, 0) : Minecraft.getInstance().font.width(s) * size / 10.5f;
	}

	public void center(SdfFont f, String s, float cx, float y, float size, int c) {
		text(f, s, cx - width(f, s, size) / 2, y, size, c);
	}

	public void right(SdfFont f, String s, float x, float y, float size, int c) {
		text(f, s, x - width(f, s, size), y, size, c);
	}

	/** Shortened with an ellipsis if it does not fit. */
	public String fit(SdfFont f, String s, float size, float max) {
		if (width(f, s, size) <= max) return s;
		int end = s.length();
		while (end > 0 && width(f, s.substring(0, end) + "…", size) > max) end--;
		return s.substring(0, end).stripTrailing() + "…";
	}

	/** Word wrap. Returns the height used. */
	public float wrap(SdfFont f, String s, float x, float y, float size, float max, float lineHeight, int c) {
		float top = y;
		for (String para : s.split("\n", -1)) {
			StringBuilder line = new StringBuilder();
			for (String word : para.split(" ")) {
				String next = line.isEmpty() ? word : line + " " + word;
				if (!line.isEmpty() && width(f, next, size) > max) {
					text(f, line.toString(), x, y, size, c);
					y += lineHeight;
					line = new StringBuilder(word);
				} else line = new StringBuilder(next);
			}
			text(f, line.toString(), x, y, size, c);
			y += lineHeight;
		}
		return y - top;
	}

	// ---- clipping and submission ----

	public void clip(float x, float y, float w, float h) {
		flush();
		g.enableScissor((int) Math.floor(x), (int) Math.floor(y), (int) Math.ceil(x + w), (int) Math.ceil(y + h));
	}

	public void unclip() {
		flush();
		g.disableScissor();
	}

	private int color(int argb) {
		return alpha >= 1 ? argb : Theme.alpha(argb, alpha);
	}

	private static int pack(float a, float b) {
		return (Math.round(a * 16) & 0xFFFF) | (Math.round(b * 16) & 0xFFFF) << 16;
	}

	private void need(int vertices) {
		if ((n + vertices) * STRIDE <= v.length) return;
		int[] bigger = null;
		for (int i = POOL.size() - 1; i >= 0 && bigger == null; i--) if (POOL.get(i).length >= (n + vertices) * STRIDE) bigger = POOL.remove(i);
		if (bigger == null) bigger = new int[Math.max(v.length * 2, 1024 * STRIDE)];
		System.arraycopy(v, 0, bigger, 0, n * STRIDE);
		if (v.length > 0) POOL.add(v);
		v = bigger;
	}

	private void vertex(float x, float y, float lu, float lv, int c, int uv1, int uv2, int kind) {
		float px = pose.m00 * x + pose.m10 * y + pose.m20, py = pose.m01 * x + pose.m11 * y + pose.m21;
		if (n == 0) {
			minX = maxX = px;
			minY = maxY = py;
		} else {
			minX = Math.min(minX, px);
			maxX = Math.max(maxX, px);
			minY = Math.min(minY, py);
			maxY = Math.max(maxY, py);
		}
		int o = n++ * STRIDE;
		v[o] = Float.floatToRawIntBits(px);
		v[o + 1] = Float.floatToRawIntBits(py);
		v[o + 2] = c;
		v[o + 3] = Float.floatToRawIntBits(lu);
		v[o + 4] = Float.floatToRawIntBits(lv);
		v[o + 5] = uv1;
		v[o + 6] = uv2;
		v[o + 7] = kind;
	}

	/** Hands the batch to the game. Needed before vanilla draws on top and at the end of a screen. */
	public void flush() {
		if (n == 0) return;
		ScreenRectangle area = new ScreenRectangle((int) Math.floor(minX), (int) Math.floor(minY), (int) Math.ceil(maxX - minX) + 1, (int) Math.ceil(maxY - minY) + 1);
		ScreenRectangle scissor = g.scissorStack.peek();
		ScreenRectangle bounds = scissor == null ? area : scissor.intersection(area);
		if (bounds != null) {
			var linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
			GpuTextureView atlas = SdfFont.atlas();
			g.guiRenderState.submitGuiElement(new Batch(v, n, new TextureSetup(atlas, Glass.view(glass), image == null ? atlas : image, linear, linear, linear), scissor, bounds));
			LENT.add(v);
			v = new int[0];
		}
		n = 0;
		glass = false;
		image = null;
	}

	private record Batch(int[] v, int n, TextureSetup textureSetup, ScreenRectangle scissorArea, ScreenRectangle bounds) implements GuiElementRenderState {
		@Override
		public RenderPipeline pipeline() {
			return PIPELINE;
		}

		@Override
		public void buildVertices(VertexConsumer out) {
			for (int o = 0, end = n * STRIDE; o < end; o += STRIDE) {
				out.addVertex(Float.intBitsToFloat(v[o]), Float.intBitsToFloat(v[o + 1]), 0).setColor(v[o + 2])
						.setUv(Float.intBitsToFloat(v[o + 3]), Float.intBitsToFloat(v[o + 4]))
						.setUv1((short) v[o + 5], (short) (v[o + 5] >> 16)).setUv2((short) v[o + 6], (short) (v[o + 6] >> 16))
						.setLineWidth(Float.intBitsToFloat(v[o + 7]));
			}
		}
	}
}
