package dev.fgf.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import dev.fgf.FgfClient;
import dev.fgf.core.Safe;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * Cosmetics in the world: every part of a model lies once in the memory of the graphics card and is drawn there for all
 * players in one call. Only the places of the parts are sent each frame. Menus and shader packs keep the way of the game.
 */
public final class Instances {
	/** Position, colour, normal, and one number: gloss (below 1), +2 painted surface, +4 light source. */
	private static final VertexFormat FORMAT = VertexFormat.builder().add("Position", VertexFormatElement.POSITION).add("Color", VertexFormatElement.COLOR)
			.add("Normal", VertexFormatElement.NORMAL).padding(1).add("LineWidth", VertexFormatElement.LINE_WIDTH).build();
	public static final int STRIDE = 24;
	private static final int ONE = 64, MOST = 256, BLOCK = ONE * MOST; // 16 KB is the size every card has
	private static final RenderPipeline SOLID = pipe("cosmetic").withSampler("Sampler2").withoutBlend().withDepthWrite(true).build(),
			LIGHT = pipe("cosmetic_light").withShaderDefine("EMISSIVE").withBlend(BlendFunction.TRANSLUCENT).withDepthWrite(false).build(),
			// afterwards only the depth: water, ice, haze and reflections would take a see-through wing for the ground behind it and paint over it
			SHAPE = pipe("cosmetic_shape").withShaderDefine("EMISSIVE").withoutBlend().withColorWrite(false).withDepthWrite(true).build();
	private static final Vector4f WHITE = new Vector4f(1);
	private static final Vector3f ZERO = new Vector3f();
	private static final Matrix4f SAME = new Matrix4f();
	private static final List<Mesh> SOLIDS = new ArrayList<>(), LIGHTS = new ArrayList<>();
	private static MappableRingBuffer places;
	private static boolean open;

	private Instances() {
	}

	private static RenderPipeline.Builder pipe(String name) {
		return RenderPipeline.builder(RenderPipelines.MATRICES_FOG_LIGHT_DIR_SNIPPET).withLocation(FgfClient.id("pipeline/" + name)).withVertexShader(FgfClient.id("core/cosmetic")).withFragmentShader(FgfClient.id("core/cosmetic"))
				.withUniform("FgfPlaces", UniformType.UNIFORM_BUFFER).withCull(false).withVertexFormat(FORMAT, VertexFormat.Mode.TRIANGLES);
	}

	public static void init() {
		WorldRenderEvents.START_MAIN.register(ctx -> {
			clear(SOLIDS);
			clear(LIGHTS);
			open = !Skies.shaderPack.getAsBoolean();
		});
		WorldRenderEvents.AFTER_ENTITIES.register(ctx -> Safe.run("cosmetics light", () -> {
			draw(LIGHTS, LIGHT);
			draw(LIGHTS, SHAPE);
		}));
	}

	/** Before everything else of the entities, so that name tags and see-through things come on top. */
	public static void solids() {
		open = false;
		Safe.run("cosmetics", () -> {
			upload();
			draw(SOLIDS, SOLID);
		});
	}

	/** True while the world collects its entities. */
	public static boolean open() {
		return open;
	}

	/** Triangles of one part with one kind of material. */
	public static final class Mesh {
		private ByteBuffer raw;
		private GpuBuffer vertices, indices;
		private int count, used;
		private VertexFormat.IndexType type;
		private float[] at = new float[16];
		private int offset;

		/** raw: three vertices per triangle in STRIDE, taken over by this mesh. */
		public Mesh(ByteBuffer raw) {
			this.raw = raw;
		}

		public boolean empty() {
			return raw != null && raw.limit() == 0;
		}

		public void add(boolean light, Matrix4f m, int brightness, int paint) {
			if (used * 16 == at.length) at = java.util.Arrays.copyOf(at, at.length * 2);
			if (used == 0) (light ? LIGHTS : SOLIDS).add(this);
			int i = used++ * 16;
			// the last row of a place is always 0 0 0 1, so the three others are enough
			at[i] = m.m00(); at[i + 1] = m.m10(); at[i + 2] = m.m20(); at[i + 3] = m.m30();
			at[i + 4] = m.m01(); at[i + 5] = m.m11(); at[i + 6] = m.m21(); at[i + 7] = m.m31();
			at[i + 8] = m.m02(); at[i + 9] = m.m12(); at[i + 10] = m.m22(); at[i + 11] = m.m32();
			at[i + 12] = brightness & 0xFFFF; at[i + 13] = brightness >>> 16; at[i + 14] = paint & 0xFFFFFF; at[i + 15] = paint == 0 ? 0 : 1;
		}

		/** Equal corners are kept once, which spares the card about half of the work. */
		private void send() {
			int n = raw.limit() / STRIDE;
			int[] order = new int[n];
			var seen = new HashMap<ByteBuffer, Integer>(n * 2);
			ByteBuffer small = MemoryUtil.memAlloc(raw.limit());
			for (int i = 0; i < n; i++) {
				ByteBuffer one = raw.slice(i * STRIDE, STRIDE);
				Integer old = seen.putIfAbsent(one, seen.size());
				if (old == null) small.put(one.duplicate());
				order[i] = old == null ? seen.size() - 1 : old;
			}
			small.flip();
			boolean wide = seen.size() > 65535;
			ByteBuffer index = MemoryUtil.memAlloc(n * (wide ? 4 : 2));
			for (int o : order) {
				if (wide) index.putInt(o);
				else index.putShort((short) o);
			}
			index.flip();
			vertices = RenderSystem.getDevice().createBuffer(() -> "fgf cosmetic", GpuBuffer.USAGE_VERTEX, small);
			indices = RenderSystem.getDevice().createBuffer(() -> "fgf cosmetic index", GpuBuffer.USAGE_INDEX, index);
			MemoryUtil.memFree(small);
			MemoryUtil.memFree(index);
			raw = null;
			count = n;
			type = wide ? VertexFormat.IndexType.INT : VertexFormat.IndexType.SHORT;
		}
	}

	private static void clear(List<Mesh> all) {
		for (int i = 0; i < all.size(); i++) all.get(i).used = 0;
		all.clear();
	}

	private static int step() {
		return Math.max(ONE, RenderSystem.getDevice().getUniformOffsetAlignment());
	}

	private static int place(List<Mesh> all, int from) {
		int step = step();
		for (int i = 0; i < all.size(); i++) {
			Mesh m = all.get(i);
			m.offset = from;
			from = (from + m.used * ONE + step - 1) / step * step;
		}
		return from;
	}

	private static void upload() {
		int size = place(LIGHTS, place(SOLIDS, 0));
		if (size == 0) return;
		if (places == null || places.size() < size + BLOCK) {
			if (places != null) places.close();
			places = new MappableRingBuffer(() -> "fgf cosmetic places", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, size * 2 + BLOCK);
		}
		places.rotate();
		try (var view = RenderSystem.getDevice().createCommandEncoder().mapBuffer(places.currentBuffer(), false, true)) {
			for (List<Mesh> all : List.of(SOLIDS, LIGHTS)) for (Mesh m : all) view.data().slice(m.offset, m.used * ONE).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer().put(m.at, 0, m.used * 16);
		}
	}

	private static void draw(List<Mesh> all, RenderPipeline pipeline) {
		if (all.isEmpty()) return;
		for (int i = 0; i < all.size(); i++) if (all.get(i).raw != null) all.get(i).send();
		var mc = Minecraft.getInstance();
		var target = mc.getMainRenderTarget();
		GpuBufferSlice move = RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrix(), WHITE, ZERO, SAME);
		GpuBuffer buffer = places.currentBuffer();
		try (RenderPass r = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "fgf cosmetics", target.getColorTextureView(), OptionalInt.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
			r.setPipeline(pipeline);
			RenderSystem.bindDefaultUniforms(r);
			r.setUniform("DynamicTransforms", move);
			if (pipeline == SOLID) r.bindTexture("Sampler2", mc.gameRenderer.lightTexture().getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			for (int i = 0; i < all.size(); i++) {
				Mesh m = all.get(i);
				r.setVertexBuffer(0, m.vertices);
				r.setIndexBuffer(m.indices, m.type);
				for (int n = 0; n < m.used; n += MOST) {
					r.setUniform("FgfPlaces", buffer.slice(m.offset + (long) n * ONE, BLOCK));
					r.drawIndexed(0, 0, m.count, Math.min(MOST, m.used - n));
				}
			}
		}
	}

	/** For the test: number of pipelines that do not compile. */
	public static int compile() {
		var d = RenderSystem.getDevice();
		return (d.precompilePipeline(SOLID).isValid() ? 0 : 1) + (d.precompilePipeline(LIGHT).isValid() ? 0 : 1) + (d.precompilePipeline(SHAPE).isValid() ? 0 : 1);
	}
}
