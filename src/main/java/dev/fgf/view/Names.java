package dev.fgf.view;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.render.Scene;
import dev.fgf.ui.Theme;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** Look of the names above heads. Which names are shown, and whether through walls, stays exactly as the game decides. */
public final class Names extends Module implements dev.fgf.ui.OverlayScreen.Custom {
	public static Names self;
	/** Set while the game draws a name. */
	private static final int VANILLA = 0, CLASSIC = 1, LIQUID = 2, FLAT = 3, LINE = 4, TEXT = 5;
	private final Setting.Choice style = choice("style", "Look", CLASSIC, "Minecraft", "Classic", "Liquid glass", "Flat", "Only a line", "Only text");
	private final Setting.Num size = num("size", "Size", 1, 0.5, 1.8, 0.05, "x"), strength = num("strength", "Background strength", 55, 10, 95, 5, "%"), round = num("round", "Round corners", 100, 0, 100, 10, "%");
	private final Setting.Bool tint = bool("tint", "Tint with my accent colour", true), sheen = bool("sheen", "Moving light", true), shadow = bool("shadow", "Text shadow", true);
	private final Setting.Color edge = color("edge", "Edge colour", 0xFF8FE3FF), back = color("back", "Background colour (without tint)", 0xFF14161C);
	private final Setting.Bool share = bool("share", "Other Atomic users see my look", true), others = bool("others", "Show the looks of others", true);
	private final Setting.Bool own = bool("own_text", "Own text colour", false);
	private final Setting.Color text = color("text", "Text colour", 0xFFFFFFFF);
	private final Setting.Num up = num("up", "Height above the head", 0, -10, 40, 1, ""), wide = num("wide", "Space at the sides", 4, 1, 14, 0.5, ""), tall = num("tall", "Space above and below", 2.5, 0, 8, 0.5, "");
	/** How far the background lies behind the text. Grows with the distance, depth gets coarser far away. */
	private static float deep;

	public Names() {
		super("name_tags", "Name tags", Category.SOCIAL, Cost.NONE, Risk.SAFE, true, "Your own name tag, other Atomic users see it on you: classic, liquid glass, flat or only text. Shows no names the game would hide.");
		self = this;
	}

	public static float scale() {
		return self != null && self.on() ? self.size.f() : 1;
	}

	public static float raise() {
		return self != null && self.on() ? self.up.f() / 40 : 0;
	}

	/** The look of one name. The own one travels with the outfit, so other Atomic users see it on you. */
	public record Plate(int style, int edge, int back, int text, int round, int strength, boolean sheen) {
		public String encode() {
			return style + "," + Integer.toHexString(edge) + "," + Integer.toHexString(back) + "," + Integer.toHexString(text) + "," + round + "," + strength + "," + (sheen ? 1 : 0);
		}

		/** Null for anything that is not a valid look. */
		public static Plate decode(String s) {
			try {
				String[] a = s.split(",");
				if (a.length != 7) return null;
				int style = Integer.parseInt(a[0]);
				if (style < CLASSIC || style > TEXT) return null;
				int text = Integer.parseUnsignedInt(a[3], 16);
				return new Plate(style, Integer.parseUnsignedInt(a[1], 16) | 0xFF000000, Integer.parseUnsignedInt(a[2], 16) | 0xFF000000, text == 0 ? 0 : text | 0xFF000000,
						Math.clamp(Integer.parseInt(a[4]), 0, 100), Math.clamp(Integer.parseInt(a[5]), 10, 95), a[6].equals("1"));
			} catch (NumberFormatException e) {
				return null;
			}
		}
	}

	private static final String MARK = "atomic-name:";
	private static Plate now;

	private Plate mine() {
		return new Plate(style.v, edge.v | 0xFF000000, tint.v ? Theme.mix(0xFF12141C, Theme.accent, 0.34f) | 0xFF000000 : back.v | 0xFF000000, own.v ? text.v | 0xFF000000 : 0, round.i(), strength.i(), sheen.v);
	}

	/** What the relay may show to others, empty if it should stay private or is the look of the game. */
	public static String shared() {
		return self != null && self.on() && self.share.v && self.style.v != VANILLA ? self.mine().encode() : "";
	}

	/** Remembers whose name this is. Only in the picture, never in the chat. */
	public static net.minecraft.network.chat.Component sign(java.util.UUID id, net.minecraft.network.chat.Component c) {
		return net.minecraft.network.chat.Component.empty().withStyle(s -> s.withInsertion(MARK + id)).append(c);
	}

	/** Chooses the look for this name. False: the game draws it as always. */
	public static boolean begin(net.minecraft.network.chat.Component c) {
		if (self == null || !self.on()) return false;
		now = null;
		String s = c.getStyle().getInsertion();
		if (self.others.v && s != null && s.startsWith(MARK)) {
			var o = dev.fgf.look.Wear.OTHERS.get(java.util.UUID.fromString(s.substring(MARK.length())));
			if (o != null) now = o.plate;
		}
		if (now == null) now = self.mine();
		return now.style != VANILLA;
	}

	/** The colour the game wants, or the own one with the same transparency. */
	public static int tone(int c) {
		return now.text != 0 ? c & 0xFF000000 | now.text & 0xFFFFFF : c;
	}

	public static boolean shadowed() {
		return self.shadow.v;
	}

	/** Background behind a text of this width that starts at x, y. */
	public static void back(Matrix4f m, MultiBufferSource out, boolean through, float x, float y, float w, int light) {
		int s = now.style;
		if (s == TEXT) return;
		float far = m.m30() * m.m30() + m.m31() * m.m31() + m.m32() * m.m32();
		deep = -0.06f - far * 0.00012f;
		VertexConsumer v = out.getBuffer(through ? RenderTypes.textBackgroundSeeThrough() : RenderTypes.textBackground());
		float a = now.strength / 100f, l = x - self.wide.f(), r = x + w - 1 + self.wide.f(), t = y - self.tall.f(), b = y + 7.5f + self.tall.f();
		int e = now.edge;
		if (s == LINE) {
			strip(v, m, l, b - 1.2f, r, b, Theme.alpha(e, 0.95f), Theme.alpha(e, 0.95f), light, deep);
			return;
		}
		if (s == CLASSIC) {
			strip(v, m, l, t, r, b, Theme.alpha(0xFF101014, a), Theme.alpha(0xFF101014, a), light, deep);
			strip(v, m, l, t, r, t + 0.7f, Theme.alpha(e, 0.9f), Theme.alpha(e, 0.9f), light, deep * 0.7f);
			strip(v, m, l, b - 0.7f, r, b, Theme.alpha(e, 0.9f), Theme.alpha(e, 0.9f), light, deep * 0.7f);
			strip(v, m, l, t, l + 0.7f, b, Theme.alpha(e, 0.9f), Theme.alpha(e, 0.9f), light, deep * 0.7f);
			strip(v, m, r - 0.7f, t, r, b, Theme.alpha(e, 0.9f), Theme.alpha(e, 0.9f), light, deep * 0.7f);
			return;
		}
		int base = now.back;
		if (s == FLAT) {
			pill(v, m, l, t, r, b, Theme.alpha(base, a), Theme.alpha(base, a), light, deep);
			return;
		}
		// glass: every face has its own place, because the game sorts them and overlapping ones would flicker
		float h = b - t, rad = h / 2 * now.round / 100f, rim = 0.8f, at = Mth.frac(Scene.time() * 0.22f + x * 0.013f) * 1.8f - 0.4f, mid = l + (r - l) * at, wide = now.sheen ? 7 : 0;
		int n = 14, light0 = Theme.alpha(Theme.mix(e, 0xFFFFFFFF, 0.45f), 0.8f), light1 = Theme.alpha(e, 0.35f);
		strip(v, m, l + rad, t - rim, r - rad, t, light0, light0, light, deep);
		strip(v, m, l + rad, b, r - rad, b + rim, light1, light1, light, deep);
		for (int i = 0; i < n; i++) {
			float p0 = (float) i / n, p1 = (float) (i + 1) / n, y0 = t + h * p0, y1 = t + h * p1, a0 = inset(y0, t, b, rad), a1 = inset(y1, t, b, rad);
			int rim0 = Theme.mix(light0, light1, p0), rim1 = Theme.mix(light0, light1, p1);
			quad(v, m, l + a0 - rim, l + a1 - rim, l + a0, l + a1, y0, y1, rim0, rim1, rim0, rim1, light);
			quad(v, m, r - a0, r - a1, r - a0 + rim, r - a1 + rim, y0, y1, rim0, rim1, rim0, rim1, light);
			int c0 = glass(base, a, p0), c1 = glass(base, a, p1), s0 = Theme.mix(c0, 0xFFFFFFFF, 0.38f), s1 = Theme.mix(c1, 0xFFFFFFFF, 0.38f);
			float low = l + Math.max(a0, a1), high = r - Math.max(a0, a1), x0 = Math.clamp(mid - wide, low, high), x1 = Math.clamp(mid, low, high), x2 = Math.clamp(mid + wide, low, high);
			quad(v, m, l + a0, l + a1, x0, x0, y0, y1, c0, c1, c0, c1, light);
			if (x1 > x0) quad(v, m, x0, x0, x1, x1, y0, y1, c0, c1, s0, s1, light);
			if (x2 > x1) quad(v, m, x1, x1, x2, x2, y0, y1, s0, s1, c0, c1, light);
			quad(v, m, x2, x2, r - a0, r - a1, y0, y1, c0, c1, c0, c1, light);
		}
	}

	/** Colour of the glass body from top (0) to bottom (1). */
	private static int glass(int base, float a, float p) {
		int c = Theme.alpha(Theme.mix(Theme.mix(base, 0xFFFFFFFF, 0.20f), base, p), Math.min(1, a + 0.15f * p));
		return Theme.mix(c, 0xE8FFFFFF, 0.36f * Math.max(0, 1 - Math.abs(p - 0.14f) * 5));
	}

	/** l0 r0 above, l1 r1 below. Colours: left above, left below, right above, right below. */
	private static void quad(VertexConsumer v, Matrix4f m, float l0, float l1, float r0, float r1, float t, float b, int la, int lb, int ra, int rb, int light) {
		v.addVertex(m, l0, t, deep).setColor(la).setLight(light);
		v.addVertex(m, l1, b, deep).setColor(lb).setLight(light);
		v.addVertex(m, r1, b, deep).setColor(rb).setLight(light);
		v.addVertex(m, r0, t, deep).setColor(ra).setLight(light);
	}

	/** Rounded bar made of flat strips, top to bottom in two colours. */
	private static void pill(VertexConsumer v, Matrix4f m, float l, float t, float r, float b, int top, int bottom, int light, float z) {
		float h = b - t, rad = h / 2 * now.round / 100f;
		int n = 12;
		for (int i = 0; i < n; i++) {
			float y0 = t + h * i / n, y1 = t + h * (i + 1) / n, a = inset(y0, t, b, rad), c = inset(y1, t, b, rad);
			int c0 = Theme.mix(top, bottom, (float) i / n), c1 = Theme.mix(top, bottom, (float) (i + 1) / n);
			v.addVertex(m, l + a, y0, z).setColor(c0).setLight(light);
			v.addVertex(m, l + c, y1, z).setColor(c1).setLight(light);
			v.addVertex(m, r - c, y1, z).setColor(c1).setLight(light);
			v.addVertex(m, r - a, y0, z).setColor(c0).setLight(light);
		}
	}

	/** How far the side is pulled in at this height. */
	private static float inset(float y, float t, float b, float rad) {
		float d = Math.max(0, rad - Math.min(y - t, b - y));
		return rad - Mth.sqrt(Math.max(0, rad * rad - d * d));
	}

	private static void strip(VertexConsumer v, Matrix4f m, float l, float t, float r, float b, int top, int bottom, int light, float z) {
		v.addVertex(m, l, t, z).setColor(top).setLight(light);
		v.addVertex(m, l, b, z).setColor(bottom).setLight(light);
		v.addVertex(m, r, b, z).setColor(bottom).setLight(light);
		v.addVertex(m, r, t, z).setColor(top).setLight(light);
	}

	@Override
	public float inspect(dev.fgf.ui.Ui u, float x, float y, float w) {
		var mc = net.minecraft.client.Minecraft.getInstance();
		String n = mc.getUser().getName();
		float k = 1.7f * Math.min(1.2f, size.f()), size = 8 * k, tw = u.width(dev.fgf.ui.SdfFont.BOLD, n, size), l = x + (w - tw) / 2 - wide.f() * k, t = y + 34 - tall.f() * k, bw = tw + 2 * wide.f() * k, bh = (7.5f + 2 * tall.f()) * k, r = bh / 2 * round.f() / 100;
		int e = edge.v, base = Theme.alpha(tint.v ? Theme.mix(0xFF12141C, Theme.accent, 0.34f) : back.v | 0xFF000000, strength.f() / 100);
		u.text(dev.fgf.ui.SdfFont.TEXT, dev.fgf.core.T.t("Preview"), x, y + 4, 9, Theme.MUTED);
		switch (style.v) {
			case VANILLA -> u.rect(l, t, bw, bh, 0, 0x40000000);
			case CLASSIC -> {
				u.rect(l, t, bw, bh, 0, base);
				u.ring(l, t, bw, bh, 0, 1, e);
			}
			case LIQUID -> {
				u.glass(l, t, bw, bh, r, base);
				u.ring(l, t, bw, bh, r, 1.2f, Theme.mix(e, 0xFFFFFFFF, 0.3f));
			}
			case FLAT -> u.rect(l, t, bw, bh, r, base);
			case LINE -> u.rect(l, t + bh - 2, bw, 2, 1, e);
			default -> { }
		}
		if (shadow.v) u.text(dev.fgf.ui.SdfFont.BOLD, n, l + wide.f() * k + 1, y + 35, size, 0xA0000000);
		u.text(dev.fgf.ui.SdfFont.BOLD, n, l + wide.f() * k, y + 34, size, own.v ? text.v | 0xFF000000 : 0xFFFFFFFF);
		return 48 + bh;
	}
}
