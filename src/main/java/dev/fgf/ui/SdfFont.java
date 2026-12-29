package dev.fgf.ui;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import dev.fgf.FgfClient;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import org.lwjgl.stb.STBTTFontinfo;
import org.lwjgl.stb.STBTruetype;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;

/** TrueType glyphs as distance fields in one shared atlas: sharp at every size, with outline and glow for free, in 2D and in the world. */
public final class SdfFont {
	public static final int ATLAS = 2048;
	/** Pixel height the glyphs are baked at, and the field's reach around them. */
	private static final int BAKE = 44, PAD = 9;
	private static GpuTexture texture;
	private static GpuTextureView view;
	private static int penX = 1, penY = 1, rowH;

	public static final SdfFont TEXT = new SdfFont("archivo-medium");
	public static final SdfFont BOLD = new SdfFont("archivo-bold");
	public static final SdfFont WIDE = new SdfFont("archivo-wide");
	public static final SdfFont TECH = new SdfFont("orbitron");
	public static final SdfFont BRUSH = new SdfFont("brush");

	/** Offsets and size are in em (1 = font size), u/v in atlas space. */
	public record Glyph(float x, float y, float w, float h, float u0, float v0, float u1, float v1, float advance) {
	}

	private final String file;
	private STBTTFontinfo info;
	private ByteBuffer data; // must outlive info
	private float scale, ascent;
	private final Int2ObjectOpenHashMap<Glyph> glyphs = new Int2ObjectOpenHashMap<>();
	private final Glyph[] ascii = new Glyph[128];

	private SdfFont(String file) {
		this.file = file;
	}

	/** A font file of the system: only used for characters the bundled fonts do not have. */
	private java.nio.file.Path system;

	private SdfFont(java.nio.file.Path system) {
		this.file = system.getFileName().toString();
		this.system = system;
	}

	/** Cyrillic, Greek, Japanese, Korean and Chinese come from fonts of the PC. Off: such characters are skipped like before. */
	public static volatile boolean otherAlphabets = true;
	private static final String[] SYSTEM_FONTS = {"segoeui.ttf", "arial.ttf", "YuGothM.ttc", "meiryo.ttc", "msgothic.ttc", "malgun.ttf", "msyh.ttc", "simsun.ttc", "SimsunExtG.ttf"};
	private static java.util.List<SdfFont> extra;

	private static java.util.List<SdfFont> extra() {
		if (extra != null) return extra;
		var list = new java.util.ArrayList<SdfFont>();
		String root = System.getenv().getOrDefault("WINDIR", "C:\\Windows");
		for (String name : SYSTEM_FONTS) {
			java.nio.file.Path p = java.nio.file.Path.of(root, "Fonts", name);
			if (java.nio.file.Files.isRegularFile(p)) list.add(new SdfFont(p));
		}
		return extra = list;
	}

	private Glyph elsewhere(int cp) {
		if (!otherAlphabets || system != null) return null;
		for (SdfFont f : extra()) try {
			Glyph g = f.glyph(cp);
			if (g != null) return g;
		} catch (RuntimeException e) {
			FgfClient.LOG.warn("Font {} cannot be read: {}", f.file, e.toString());
		}
		return null;
	}

	public static SdfFont byName(String name) {
		return switch (name) {
			case "Bold" -> BOLD;
			case "Wide" -> WIDE;
			case "Tech" -> TECH;
			case "Brush" -> BRUSH;
			default -> TEXT;
		};
	}

	private void open() {
		if (info != null) return;
		try (InputStream in = system != null ? java.nio.file.Files.newInputStream(system) : SdfFont.class.getResourceAsStream("/assets/atomic-client/fonts/" + file + ".ttf")) {
			byte[] bytes = in.readAllBytes();
			data = MemoryUtil.memAlloc(bytes.length).put(bytes).flip();
		} catch (IOException e) {
			throw new IllegalStateException("font " + file, e);
		}
		STBTTFontinfo i = STBTTFontinfo.create();
		if (!STBTruetype.stbtt_InitFont(i, data, Math.max(0, STBTruetype.stbtt_GetFontOffsetForIndex(data, 0)))) throw new IllegalStateException("font " + file);
		scale = STBTruetype.stbtt_ScaleForPixelHeight(i, BAKE);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			IntBuffer a = stack.mallocInt(1), d = stack.mallocInt(1), g = stack.mallocInt(1);
			STBTruetype.stbtt_GetFontVMetrics(i, a, d, g);
			ascent = a.get(0) * scale / BAKE;
		}
		info = i;
	}

	public static GpuTextureView atlas() {
		if (view == null) {
			texture = RenderSystem.getDevice().createTexture("fgf glyphs", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, TextureFormat.RED8, ATLAS, ATLAS, 1, 1);
			view = RenderSystem.getDevice().createTextureView(texture);
			ByteBuffer zero = MemoryUtil.memCalloc(ATLAS * ATLAS);
			RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, zero, NativeImage.Format.LUMINANCE, 0, 0, 0, 0, ATLAS, ATLAS);
			MemoryUtil.memFree(zero);
		}
		return view;
	}

	/** null if this font has no such character. */
	public Glyph glyph(int cp) {
		if (cp < 128) {
			Glyph g = ascii[cp];
			return g != null ? g : (ascii[cp] = bake(cp));
		}
		if (!glyphs.containsKey(cp)) glyphs.put(cp, bake(cp));
		Glyph g = glyphs.get(cp);
		return g != null ? g : elsewhere(cp);
	}

	private Glyph bake(int cp) {
		open();
		int index = STBTruetype.stbtt_FindGlyphIndex(info, cp);
		if (index == 0 && cp > 32) return null;
		try (MemoryStack stack = MemoryStack.stackPush()) {
			IntBuffer w = stack.callocInt(1), h = stack.callocInt(1), x = stack.callocInt(1), y = stack.callocInt(1), adv = stack.callocInt(1);
			STBTruetype.stbtt_GetGlyphHMetrics(info, index, adv, null);
			float advance = adv.get(0) * scale / BAKE;
			ByteBuffer sdf = STBTruetype.stbtt_GetGlyphSDF(info, scale, index, PAD, (byte) 180, 180f / PAD, w, h, x, y);
			if (sdf == null) return new Glyph(0, 0, 0, 0, 0, 0, 0, 0, advance);
			int gw = w.get(0), gh = h.get(0);
			atlas();
			if (penX + gw + 1 > ATLAS) {
				penX = 1;
				penY += rowH + 1;
				rowH = 0;
			}
			if (penY + gh + 1 > ATLAS) {
				STBTruetype.stbtt_FreeSDF(sdf);
				FgfClient.LOG.warn("Glyph atlas is full");
				return null;
			}
			RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, sdf, NativeImage.Format.LUMINANCE, 0, 0, penX, penY, gw, gh);
			STBTruetype.stbtt_FreeSDF(sdf);
			Glyph g = new Glyph((float) x.get(0) / BAKE, (float) y.get(0) / BAKE + ascent, (float) gw / BAKE, (float) gh / BAKE,
					(float) penX / ATLAS, (float) penY / ATLAS, (float) (penX + gw) / ATLAS, (float) (penY + gh) / ATLAS, advance);
			penX += gw + 1;
			rowH = Math.max(rowH, gh);
			return g;
		}
	}

	/** True if every character can be drawn with this font. */
	public boolean covers(String s) {
		for (int i = 0; i < s.length(); ) {
			int cp = s.codePointAt(i);
			if (cp >= 128 && glyph(cp) == null) return false;
			i += Character.charCount(cp);
		}
		return true;
	}

	public float width(String s, float size, float spacing) {
		float w = 0;
		int n = 0;
		for (int i = 0; i < s.length(); ) {
			int cp = s.codePointAt(i);
			Glyph g = glyph(cp);
			if (g != null) w += g.advance;
			n++;
			i += Character.charCount(cp);
		}
		return w * size + Math.max(0, n - 1) * spacing;
	}
}
