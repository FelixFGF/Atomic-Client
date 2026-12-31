package dev.fgf.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import dev.fgf.FgfClient;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * Everything light that floats in the world: 3D words, trails, rings, sparks. All features write into two shared
 * vertex arrays (normal and glowing), so any number of effects costs two draw calls. Coordinates are relative to the camera.
 */
public final class Air {
	public static final float SOLID = 0, LETTER = 1, DOT = 2, RING = 3, RIBBON = 4, CRYSTAL = 5, PLASMA = 6;
	private static final VertexFormat FORMAT = VertexFormat.builder().add("Position", VertexFormatElement.POSITION).add("Color", VertexFormatElement.COLOR)
			.add("UV0", VertexFormatElement.UV0).add("LineWidth", VertexFormatElement.LINE_WIDTH).build();
	private static final int STRIDE = 28, MAX = 60000; // vertices per layer
	private static final RenderPipeline NORMAL = pipe("air", BlendFunction.TRANSLUCENT), GLOW = pipe("air_glow", BlendFunction.LIGHTNING);
	private static final Vector4f WHITE = new Vector4f(1);
	private static final Vector3f ZERO = new Vector3f(), P = new Vector3f();
	private static final Matrix4f IDENTITY = new Matrix4f();

	/** Draws one effect. partial = part of the current tick. */
	public interface Effect {
		void draw(Air normal, Air glow, float partial);
	}

	private static final List<Effect> EFFECTS = new ArrayList<>();
	private static final Air A = new Air(NORMAL), B = new Air(GLOW);

	private final RenderPipeline pipeline;
	private ByteBuffer data;
	private GpuBuffer buffer;
	private int n;

	private Air(RenderPipeline p) {
		pipeline = p;
	}

	private static RenderPipeline pipe(String name, BlendFunction blend) {
		return RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET).withLocation(FgfClient.id("pipeline/" + name))
				.withVertexShader(FgfClient.id("core/world")).withFragmentShader(FgfClient.id("core/world")).withSampler("Sampler0").withBlend(blend)
				.withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST).withDepthWrite(false).withCull(false).withVertexFormat(FORMAT, VertexFormat.Mode.QUADS).build();
	}

	public static void add(Effect e) {
		EFFECTS.add(e);
	}

	public static void init() {
		WorldRenderEvents.END_MAIN.register(ctx -> {
			if (dev.fgf.cars.Mirror.drawing()) return;
			float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
			if (dev.fgf.look.Finale.active()) dev.fgf.look.Finale.effects(A, B, partial); // nothing else floats through the cutscene
			else for (int i = 0; i < EFFECTS.size(); i++) {
				Effect e = EFFECTS.get(i);
				try {
					e.draw(A, B, partial);
				} catch (RuntimeException | LinkageError x) {
					dev.fgf.core.Safe.failed(e, x);
				}
			}
			A.flush();
			B.flush();
			Wet.after();
		});
	}

	public static int compileAll() {
		return (RenderSystem.getDevice().precompilePipeline(NORMAL).isValid() ? 0 : 1) + (RenderSystem.getDevice().precompilePipeline(GLOW).isValid() ? 0 : 1);
	}

	public void vertex(float x, float y, float z, float u, float v, int argb, float kind) {
		if (n >= MAX) return;
		if (data == null) data = MemoryUtil.memAlloc(4096 * STRIDE);
		else if ((n + 1) * STRIDE > data.capacity()) data = MemoryUtil.memRealloc(data, data.capacity() * 2);
		int o = n++ * STRIDE;
		data.putFloat(o, x).putFloat(o + 4, y).putFloat(o + 8, z).putInt(o + 12, argb & 0xFF00FF00 | (argb & 255) << 16 | argb >> 16 & 255)
				.putFloat(o + 16, u).putFloat(o + 20, v).putFloat(o + 24, kind);
	}

	/** Flat sprite that spans two half axes. */
	public void sprite(float x, float y, float z, float ax, float ay, float az, float bx, float by, float bz, int argb, float kind) {
		if (argb >>> 24 < 2) return;
		vertex(x - ax + bx, y - ay + by, z - az + bz, -1, 1, argb, kind);
		vertex(x - ax - bx, y - ay - by, z - az - bz, -1, -1, argb, kind);
		vertex(x + ax - bx, y + ay - by, z + az - bz, 1, -1, argb, kind);
		vertex(x + ax + bx, y + ay + by, z + az + bz, 1, 1, argb, kind);
	}

	/** Sprite that faces the camera, r = half size. */
	public void billboard(float x, float y, float z, float r, float turn, int argb, float kind) {
		var cam = Minecraft.getInstance().gameRenderer.getMainCamera();
		var l = cam.leftVector();
		var u = cam.upVector();
		float c = (float) Math.cos(turn) * r, s = (float) Math.sin(turn) * r;
		sprite(x, y, z, -l.x() * c + u.x() * s, -l.y() * c + u.y() * s, -l.z() * c + u.z() * s, l.x() * s + u.x() * c, l.y() * s + u.y() * c, l.z() * s + u.z() * c, argb, kind);
	}

	/** Lies on the ground. */
	public void ground(float x, float y, float z, float r, int argb, float kind) {
		sprite(x, y, z, r, 0, 0, 0, 0, r, argb, kind);
	}

	/** One letter. m maps text space (x right, y up, z towards the reader, 1 = font size) to the world. Returns the advance. */
	public float letter(SdfFont f, int cp, float x, Matrix4f m, float z, int argb, float glow) {
		SdfFont.Glyph q = f.glyph(cp);
		if (q == null) return 0.3f;
		if (q.w() > 0 && argb >>> 24 > 1) {
			float x0 = x + q.x(), x1 = x0 + q.w(), y0 = 0.5f - q.y(), y1 = y0 - q.h(), k = LETTER + Math.min(0.99f, glow);
			corner(m, x0, y0, z, q.u0(), q.v0(), argb, k);
			corner(m, x0, y1, z, q.u0(), q.v1(), argb, k);
			corner(m, x1, y1, z, q.u1(), q.v1(), argb, k);
			corner(m, x1, y0, z, q.u1(), q.v0(), argb, k);
		}
		return q.advance();
	}

	private void corner(Matrix4f m, float x, float y, float z, float u, float v, int argb, float kind) {
		m.transformPosition(x, y, z, P);
		vertex(P.x, P.y, P.z, u, v, argb, kind);
	}

	/** Solid looking letter: darker slices behind the face give it depth. */
	public float letter3d(SdfFont f, int cp, float x, Matrix4f m, int face, float depth, int slices) {
		int side = Theme.mix(face, 0xFF000000 & face, 0.58f);
		for (int i = slices; i > 0; i--) letter(f, cp, x, m, -depth * i / slices, side, 0);
		return letter(f, cp, x, m, 0, face, 0);
	}

	private void flush() {
		if (n == 0) return;
		int bytes = n * STRIDE;
		var device = RenderSystem.getDevice();
		if (buffer == null || buffer.size() < bytes) {
			if (buffer != null) buffer.close();
			buffer = device.createBuffer(() -> "fgf air", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, Math.max(bytes, 4096 * STRIDE) * 3L / 2);
		}
		data.position(0).limit(bytes);
		device.createCommandEncoder().writeToBuffer(buffer.slice(0, bytes), data);
		data.clear();
		int count = n / 4 * 6;
		var atlas = SdfFont.atlas(); // may upload new letters, not allowed inside the pass
		n = 0;
		var target = Minecraft.getInstance().getMainRenderTarget();
		GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrix(), WHITE, ZERO, IDENTITY);
		var index = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
		GpuBuffer ib = index.getBuffer(count);
		try (RenderPass p = device.createCommandEncoder().createRenderPass(() -> "fgf air", target.getColorTextureView(), OptionalInt.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
			p.setPipeline(pipeline);
			RenderSystem.bindDefaultUniforms(p);
			p.setUniform("DynamicTransforms", transforms);
			p.bindTexture("Sampler0", atlas, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			p.setVertexBuffer(0, buffer);
			p.setIndexBuffer(ib, index.type());
			p.drawIndexed(0, 0, count, 1);
		}
	}
}
