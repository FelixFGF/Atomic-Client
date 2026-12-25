package dev.fgf.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import net.minecraft.util.Util;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;

/** Uniform block shared by the sky and menu shaders. Set the fields, then upload() once per draw. */
public final class Scene {
	private static final int SIZE = new Std140SizeCalculator().putVec4().putVec4().putVec4().putVec4().putVec4().putVec4().putVec4().putVec4().putVec4().get();
	private static GpuBuffer buffer;
	public final Vector4f clock = new Vector4f(0, 1, 1, 1), music = new Vector4f(), sun = new Vector4f(0, -1, 0, 0), moon = new Vector4f(0, 1, 0, 0),
			show = new Vector4f(1, 0, 1, 0), a = new Vector4f(), b = new Vector4f(), c = new Vector4f(), view = new Vector4f(1, 1, 0, 1);

	public GpuBuffer upload() {
		if (buffer == null) buffer = RenderSystem.getDevice().createBuffer(() -> "fgf scene", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, SIZE);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(), Std140Builder.onStack(stack, SIZE)
					.putVec4(clock).putVec4(music).putVec4(sun).putVec4(moon).putVec4(show).putVec4(a).putVec4(b).putVec4(c).putVec4(view).get());
		}
		return buffer;
	}

	/** Seconds since start, wrapped before floats get coarse. */
	public static float time() {
		return (Util.getMillis() % 3_600_000L) / 1000f;
	}

	public static void argb(Vector4f to, int c) {
		to.set((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f, (c >>> 24) / 255f);
	}

	/** Small colour texture to draw into and to use in the interface. */
	public static final class Target {
		public final GpuTexture texture;
		public final GpuTextureView view;
		public final int width, height;

		public Target(String name, int width, int height) {
			this.width = width;
			this.height = height;
			texture = RenderSystem.getDevice().createTexture(name, GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC,
					TextureFormat.RGBA8, width, height, 1, 1);
			view = RenderSystem.getDevice().createTextureView(texture);
		}

		public void close() {
			view.close();
			texture.close();
		}
	}
}
