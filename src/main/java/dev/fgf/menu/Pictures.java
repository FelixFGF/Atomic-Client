package dev.fgf.menu;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.textures.GpuTextureView;
import dev.fgf.FgfClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;

import java.io.ByteArrayInputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** Small picture cache for icons from files, servers and the mod browser. Decoding happens off the render thread. */
public final class Pictures {
	private static final Map<String, Entry> CACHE = new HashMap<>();

	private static final class Entry {
		DynamicTexture texture;
		int w, h;
		boolean bad;
		long at = System.nanoTime();
	}

	private Pictures() {
	}

	private static NativeImage decode(byte[] b) throws java.io.IOException {
		if (b.length < 4 || (b[0] & 0xFF) != 0xFF || (b[1] & 0xFF) != 0xD8) return NativeImage.read(new ByteArrayInputStream(b));
		// JPEG: the game only takes PNG, its library reads both
		var data = org.lwjgl.system.MemoryUtil.memAlloc(b.length).put(b).flip();
		int[] w = new int[1], h = new int[1], n = new int[1];
		try {
			if (!org.lwjgl.stb.STBImage.stbi_info_from_memory(data, w, h, n) || w[0] > 4096 || h[0] > 4096) return null;
			var pixels = org.lwjgl.stb.STBImage.stbi_load_from_memory(data, w, h, n, 4);
			return pixels == null ? null : new NativeImage(NativeImage.Format.RGBA, w[0], h[0], true, org.lwjgl.system.MemoryUtil.memAddress(pixels));
		} finally {
			org.lwjgl.system.MemoryUtil.memFree(data);
		}
	}

	/** Null while loading or if there is no usable picture. PNG and JPEG. */
	public static GpuTextureView get(String key, Supplier<byte[]> source) {
		Entry e = CACHE.get(key);
		if (e == null || e.bad && System.nanoTime() - e.at > 15e9) { // a failed download gets another chance
			Entry n = e = new Entry();
			CACHE.put(key, n);
			CompletableFuture.supplyAsync(() -> {
				try {
					byte[] b = source.get();
					return b == null ? null : decode(b);
				} catch (Exception x) {
					return null;
				}
			}).thenAcceptAsync(img -> {
				if (CACHE.get(key) != n) { // forgotten while it was loading
					if (img != null) img.close();
					return;
				}
				if (img == null || img.getWidth() > 4096 || img.getHeight() > 4096) {
					n.bad = true;
					if (img != null) img.close();
					return;
				}
				n.w = img.getWidth();
				n.h = img.getHeight();
				n.texture = new DynamicTexture(() -> FgfClient.ID + " " + key, img);
			}, Minecraft.getInstance());
		}
		return e.texture == null ? null : e.texture.getTextureView();
	}

	public static float aspect(String key) {
		Entry e = CACHE.get(key);
		return e == null || e.h == 0 ? 1 : (float) e.w / e.h;
	}

	public static void forget(String prefix) {
		CACHE.entrySet().removeIf(e -> {
			if (!e.getKey().startsWith(prefix)) return false;
			if (e.getValue().texture != null) e.getValue().texture.close();
			return true;
		});
	}
}
