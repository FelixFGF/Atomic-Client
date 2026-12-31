package dev.fgf.look;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.function.IntBinaryOperator;

/** Players blink: two lids in the colour of the cheek close over the eyes of the skin. */
final class Lids {
	/** over: the second layer covers the eyes, the lid lies on top of it. */
	private record Lid(Eyes eyes, int left, int right, boolean over) {
	}

	private static final Map<Identifier, Lid> SKINS = new HashMap<>();

	private Lids() {
	}

	/** Each skin is read once. */
	private static Lid of(Identifier id) {
		Lid l = SKINS.get(id);
		if (l != null) return l;
		if (SKINS.size() > 300) SKINS.clear();
		var mc = Minecraft.getInstance();
		if (mc.getTextureManager().getTexture(id) instanceof DynamicTexture d) {
			if (d.getPixels() == null) return null;
			l = read(d.getPixels()::getPixel);
		} else try (var in = mc.getResourceManager().open(id); var img = NativeImage.read(in)) {
			l = read(img::getPixel);
		} catch (IOException e) {
			return null; // still loading
		}
		SKINS.put(id, l);
		return l;
	}

	private static Lid read(IntBinaryOperator pixel) {
		Eyes e = Eyes.find(pixel);
		int row = Math.min(7, e.row() + e.tall()), x = e.from();
		boolean over = false;
		for (int i = e.from(); i < e.to(); i++) over |= pixel.applyAsInt(40 + 3 - i, 8 + e.row()) >>> 24 > 127 || pixel.applyAsInt(44 + i, 8 + e.row()) >>> 24 > 127;
		return new Lid(e, dark(pixel, 3 - x, row), dark(pixel, 4 + x, row), over);
	}

	/** The cheek below the eye, a little in shadow. */
	private static int dark(IntBinaryOperator pixel, int x, int row) {
		int c = pixel.applyAsInt(40 + x, 8 + row);
		if (c >>> 24 < 128) c = pixel.applyAsInt(8 + x, 8 + row);
		return 0xFF000000 | (int) ((c >> 16 & 255) * 0.88f) << 16 | (int) ((c >> 8 & 255) * 0.86f) << 8 | (int) ((c & 255) * 0.86f);
	}

	/** 0 = open, 1 = shut. Every player has an own rhythm, now and then twice in a row. */
	private static float shut(double t, int who) {
		double beat = 3.1 + (who & 7) * 0.23, at = t + (who >> 3 & 63) * 0.37;
		long n = (long) Math.floor(at / beat);
		float x = (float) (at - n * beat), one = blink(x);
		return (n * 7 + who) % 5 == 0 ? Math.max(one, blink(x - 0.24f)) : one;
	}

	private static float blink(float x) {
		return x < 0 || x > 0.17f ? 0 : Mth.clamp(Math.min(x / 0.05f, (0.17f - x) / 0.07f), 0, 1);
	}

	/** The stack is at the neck, as the head hangs on it. */
	static void draw(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState s, float sleep) {
		var id = s.skin.body().texturePath();
		float k = Math.max(sleep, shut(System.nanoTime() / 1e9, id.hashCode() & 0xFFFF));
		if (k <= 0) return;
		Lid l = of(id);
		if (l == null) return;
		Eyes e = l.eyes;
		float z = -(l.over ? 4.53f : 4.02f) / 16, top = (-8 + e.row()) / 16f * (l.over ? 1.0625f : 1), low = top + e.tall() * k / 16f, wide = l.over ? 1.125f / 16 : 1 / 16f;
		int red = OverlayTexture.pack(0, s.hasRedOverlay ? 3 : 10);
		out.submitCustomGeometry(pose, RenderTypes.entityCutoutNoCull(Model3d.WHITE), (m, v) -> {
			for (int side = -1; side <= 1; side += 2) for (int q = 0; q < 4; q++) {
				float x = side * (q == 0 || q == 3 ? e.from() : e.to()) * wide;
				v.addVertex(m, x, q < 2 ? top : low, z).setColor(side < 0 ? l.left : l.right).setUv(0.5f, 0.5f).setOverlay(red).setLight(light).setNormal(m, 0, 0, -1);
			}
		});
	}
}
