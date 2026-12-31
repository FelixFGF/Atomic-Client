package dev.fgf.cars;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.fgf.FgfClient;
import dev.fgf.render.Project;
import dev.fgf.render.Scene;
import dev.fgf.render.Skies;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.LightLayer;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/** Draws the cars: light and shadow on the ground, then everything solid, later the glass over the water and the sky. */
final class CarRender {
	private static final int BEAMS = 4, SHADES = 8; // as in car_block.glsl and car_light.fsh
	private static final int SIZE = 2 * 64 + (10 + 6 + 2 * BEAMS) * 16, LIGHT = 64 + (1 + 5 * SHADES) * 16;
	private static final float FAR = 160, REACH = 46;
	private static final RenderPipeline SOLID = pipe("car").withoutBlend().withDepthWrite(true).build(), GLASS = pipe("car_glass").withBlend(BlendFunction.TRANSLUCENT).withDepthWrite(false).build();
	private static final RenderPipeline GROUND = RenderPipeline.builder().withLocation(FgfClient.id("pipeline/car_light")).withVertexShader(Identifier.withDefaultNamespace("core/screenquad")).withFragmentShader(FgfClient.id("core/car_light"))
			.withUniform("FgfCarLight", UniformType.UNIFORM_BUFFER).withSampler("Picture").withSampler("Depth").withoutBlend()
			.withDepthWrite(false).withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES).build();
	private static final Vector4f SOFT = new Vector4f(1), HARD = new Vector4f(0); // whether a crash bends the part
	private static final List<GpuBuffer> BLOCKS = new ArrayList<>(), LIGHTS = new ArrayList<>();
	private static final Matrix4f SCREEN = new Matrix4f(), WORLD = new Matrix4f(), MIRROR = new Matrix4f();
	private static final List<Parked> SEEN = new ArrayList<>();
	private static Scene.Target copy; // of this pass
	private static final Scene.Target[] copies = new Scene.Target[2]; // of the screen and of the mirrors
	static float wet;

	private CarRender() {
	}

	private static RenderPipeline.Builder pipe(String name) {
		return RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET).withLocation(FgfClient.id("pipeline/" + name)).withVertexShader(FgfClient.id("core/car")).withFragmentShader(FgfClient.id("core/car"))
				.withUniform("FgfCar", UniformType.UNIFORM_BUFFER).withSampler("Picture").withSampler("Mirror").withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST).withCull(false).withVertexFormat(CarModel.FORMAT, VertexFormat.Mode.TRIANGLES);
	}

	static int compile() {
		var d = RenderSystem.getDevice();
		return (d.precompilePipeline(SOLID).isValid() ? 0 : 1) + (d.precompilePipeline(GLASS).isValid() ? 0 : 1) + (d.precompilePipeline(GROUND).isValid() ? 0 : 1);
	}

	/** Before water and glass of the world. */
	static void solid(List<Parked> cars, float partial) {
		SEEN.clear();
		var mc = Minecraft.getInstance();
		if (cars.isEmpty() || mc.level == null) return;
		var cam = Project.camera();
		for (Parked p : cars) {
			Car c = p.car;
			double dx = c.x - cam.x, dy = c.y - cam.y, dz = c.z - cam.z;
			CarModel m = CarModel.get(c.spec.id());
			if (m == null || dx * dx + dy * dy + dz * dz > FAR * FAR) continue;
			p.place(m, cam.x, cam.y, cam.z, partial);
			SEEN.add(p);
		}
		if (SEEN.isEmpty()) return;
		Project.matrix(SCREEN);
		SCREEN.invert(WORLD);
		picture();
		SEEN.sort(java.util.Comparator.comparingDouble(p -> p.root.m30() * p.root.m30() + p.root.m32() * p.root.m32())); // the nearest get the light
		ground();
		picture();
		for (int i = 0; i < SEEN.size(); i++) {
			fill(i, SEEN.get(i));
			draw(i, SEEN.get(i), false);
		}
	}

	static void glass() {
		if (SEEN.isEmpty()) return;
		picture();
		for (int i = 0; i < SEEN.size(); i++) draw(i, SEEN.get(i), true);
	}

	private static void picture() {
		var target = Minecraft.getInstance().getMainRenderTarget();
		Scene.Target copy = copies[Mirror.drawing() ? 1 : 0];
		if (copy == null || copy.width != target.width || copy.height != target.height) {
			if (copy != null) copy.close();
			copies[Mirror.drawing() ? 1 : 0] = copy = new Scene.Target("fgf cars", target.width, target.height);
		}
		CarRender.copy = copy;
		RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(target.getColorTexture(), copy.texture, 0, 0, 0, 0, 0, target.width, target.height);
	}

	private static GpuBuffer block(List<GpuBuffer> all, int i, int size) {
		while (all.size() <= i) all.add(RenderSystem.getDevice().createBuffer(() -> "fgf car block", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, size));
		return all.get(i);
	}

	/** Shadows and lamps of the nearest cars in one pass, so that they add up. */
	private static void ground() {
		var target = Minecraft.getInstance().getMainRenderTarget();
		var device = RenderSystem.getDevice();
		GpuBuffer ubo = block(LIGHTS, 0, LIGHT);
		int n = Math.min(SEEN.size(), SHADES);
		Vector4f[][] v = new Vector4f[5][SHADES];
		for (int i = 0; i < SHADES; i++) {
			if (i >= n) {
				for (int k = 0; k < 5; k++) v[k][i] = new Vector4f();
				continue;
			}
			Parked p = SEEN.get(i);
			Car c = p.car;
			Vector3f lamp = place(p, "lamp");
			v[0][i] = new Vector4f(p.root.m30(), p.root.m31() - (p.pit == null ? 0 : p.pit.lift(Cars.partial())), p.root.m32(), (c.grounded ? 0.9f : 0.35f) * (p.pit == null ? 1 : p.pit.there(Cars.partial())));
			v[1][i] = new Vector4f(p.root.transformDirection(0, 0, -1, new Vector3f()).normalize(), (c.spec.nose() + c.spec.tail()) / 2);
			v[2][i] = new Vector4f(p.root.transformDirection(1, 0, 0, new Vector3f()).normalize(), c.spec.halfWidth());
			v[3][i] = new Vector4f(p.lamps ? 1 : 0, c.running && (c.brake > 0.05f || c.handbrake) ? 1 : 0, c.running && c.gear < 0 ? 1 : 0, !blinks() ? 0 : p.hazard ? 2 : p.blink);
			v[4][i] = new Vector4f(-lamp.z * Spec.BIG, c.spec.tail(), lamp.y * Spec.BIG, REACH);
		}
		try (MemoryStack stack = MemoryStack.stackPush()) {
			var b = Std140Builder.onStack(stack, LIGHT).putMat4f(WORLD).putVec4(n, wet, 1 - Skies.day(), 0);
			for (var row : v) for (Vector4f q : row) b.putVec4(q);
			device.createCommandEncoder().writeToBuffer(ubo.slice(), b.get());
		}
		try (RenderPass r = device.createCommandEncoder().createRenderPass(() -> "fgf car light", target.getColorTextureView(), OptionalInt.empty())) {
			r.setPipeline(GROUND);
			r.setUniform("FgfCarLight", ubo);
			r.bindTexture("Picture", copy.view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			r.bindTexture("Depth", target.getDepthTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			r.draw(0, 3);
		}
	}

	/** The same beat as in the shader. */
	static boolean blinks() {
		float t = Scene.time() * 1.45f;
		return t - (float) Math.floor(t) >= 0.5f;
	}

	/** Where the model marks something, in the closed car. */
	static Vector3f place(Parked p, String name) {
		CarModel m = CarModel.get(p.car.spec.id());
		var at = m == null ? null : m.part(name);
		return at == null ? new Vector3f(0, 0.62f, -p.car.spec.nose() / Spec.BIG) : at.pivot;
	}

	private static void fill(int i, Parked p) {
		var mc = Minecraft.getInstance();
		var level = mc.level;
		Car c = p.car;
		BlockPos at = BlockPos.containing(c.x, c.y + 1.3, c.z);
		float day = Skies.day(), sky = level.dimensionType().hasSkyLight() ? level.getBrightness(LightLayer.SKY, at) / 15f : 0.5f, lamp = level.getBrightness(LightLayer.BLOCK, at) / 15f;
		float clear = 1 - level.getRainLevel(1) * 0.75f, dusk = Math.max(0.10f, day);
		int floor = level.getBlockState(BlockPos.containing(c.x, c.y - 0.2, c.z)).getMapColor(level, BlockPos.containing(c.x, c.y - 0.2, c.z)).col;
		Vector4f fog = dev.fgf.render.Wet.horizon();
		float turn = Skies.sunAngle(), sx = (float) -Math.sin(turn), sy = (float) Math.cos(turn), up = sy > 0 ? 1 : -1; // at night the moon
		float power = (sy > 0 ? day : 0.10f) * clear * Math.min(1, Math.abs(sy) * 4);
		float len = (float) Math.sqrt(sx * sx + sy * sy + 0.12f);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			var b = Std140Builder.onStack(stack, SIZE).putMat4f(SCREEN).putMat4f(Mirror.MATRIX)
					.putVec4(lamp, sky, day, wet * sky).putVec4(sx * up / len, sy * up / len, 0.35f / len, power)
					.putVec4(0.16f * dusk * dusk, 0.33f * dusk * dusk, 0.72f * dusk, Scene.time()).putVec4(fog.x * fog.x, fog.y * fog.y, fog.z * fog.z, level.getRainLevel(1))
					.putVec4((floor >> 16 & 255) / 255f * 0.35f * dusk, (floor >> 8 & 255) / 255f * 0.35f * dusk, (floor & 255) / 255f * 0.35f * dusk, 1)
					.putVec4(p.lamps ? 1 : 0, c.running && (c.brake > 0.05f || c.handbrake) ? 1 : 0, p.hazard || p.blink < 0 ? 1 : 0, p.hazard || p.blink > 0 ? 1 : 0)
					.putVec4(c.running && c.gear < 0 ? 1 : 0, c.running ? 1 : 0, Cars.seated(p) ? 1 : 0, Cars.driven(p) && Mirror.picture() != null && !Mirror.drawing() ? 1 : 0)
					.putVec4(c.rpm, c.spec.redline(), Cars.shown(c), c.gear).putVec4(c.dents[0], c.dents[1], c.dents[2], c.dents[3])
					.putVec4(p.pit == null ? new Vector4f() : p.pit.work(c, Cars.partial()));
			wipers(b, p);
			beams(b, p);
			RenderSystem.getDevice().createCommandEncoder().writeToBuffer(block(BLOCKS, i, SIZE).slice(), b.get());
		}
	}

	/** What the shader needs to know which part of the glass a blade has just dried. */
	private static void wipers(Std140Builder b, Parked p) {
		CarModel m = CarModel.get(p.car.spec.id());
		for (String k : new String[]{"a", "b"}) {
			var arm = m == null ? null : m.part("wiper_" + k);
			var tip = m == null ? null : m.part("blade_" + k);
			if (arm == null || tip == null || p.phase == 0) {
				b.putVec4(0, 0, 0, 0).putVec4(0, 0, 0, 0).putVec4(0, 0, 0, 0);
				continue;
			}
			b.putVec4(arm.pivot.x, arm.pivot.y, arm.pivot.z, p.phase).putVec4(tip.pivot.x - arm.pivot.x, tip.pivot.y - arm.pivot.y, tip.pivot.z - arm.pivot.z, arm.far).putVec4(arm.axis.x, arm.axis.y, arm.axis.z, p.both ? 2 : 1);
		}
	}

	/** The head lamps of the other cars. */
	private static void beams(Std140Builder b, Parked p) {
		Vector4f[] at = new Vector4f[BEAMS], to = new Vector4f[BEAMS];
		int n = 0;
		for (Parked o : SEEN) {
			if (o == p || !o.lamps || n >= BEAMS) continue;
			Vector3f lamp = o.root.transformPosition(place(o, "lamp").mul(0, 1, 1, new Vector3f()));
			float dx = lamp.x - p.root.m30(), dz = lamp.z - p.root.m32();
			if (dx * dx + dz * dz > REACH * REACH) continue;
			at[n] = new Vector4f(lamp, 2.0f);
			to[n++] = new Vector4f(o.root.transformDirection(0, 0, -1, new Vector3f()).normalize(), o.car.spec.halfWidth() * 0.7f);
		}
		for (Vector4f[] row : new Vector4f[][]{at, to}) for (Vector4f q : row) b.putVec4(q == null ? new Vector4f() : q);
	}

	private static void draw(int index, Parked p, boolean glass) {
		CarModel m = CarModel.get(p.car.spec.id());
		if (m == null) return;
		var target = Minecraft.getInstance().getMainRenderTarget();
		var view = RenderSystem.getModelViewMatrix();
		GpuBufferSlice[] moves = new GpuBufferSlice[m.parts.length];
		for (int i = 0; i < moves.length; i++) if ((glass ? m.parts[i].clear : m.parts[i].solid) > 0) moves[i] = RenderSystem.getDynamicUniforms().writeTransform(view, m.parts[i].name.startsWith("wheel_") || m.parts[i].name.startsWith("hub_") ? HARD : SOFT, m.parts[i].pivot, p.at[i]);
		try (RenderPass r = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "fgf car", target.getColorTextureView(), OptionalInt.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
			r.setPipeline(glass ? GLASS : SOLID);
			RenderSystem.bindDefaultUniforms(r);
			r.setUniform("FgfCar", block(BLOCKS, index, SIZE));
			r.bindTexture("Picture", copy.view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			r.bindTexture("Mirror", Mirror.picture() != null && !Mirror.drawing() ? Mirror.picture().getColorTextureView() : copy.view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			for (int i = 0; i < moves.length; i++) {
				if (moves[i] == null) continue;
				var part = m.parts[i];
				r.setUniform("DynamicTransforms", moves[i]);
				r.setVertexBuffer(0, part.vertexBuffer);
				r.setIndexBuffer(part.indexBuffer, part.wide ? VertexFormat.IndexType.INT : VertexFormat.IndexType.SHORT);
				r.drawIndexed(0, glass ? part.solid : 0, glass ? part.clear : part.solid, 1);
			}
		}
	}

	/** Matrix of a part in this frame, null when the car is not drawn. */
	static Matrix4f part(Parked p, String name) {
		CarModel m = SEEN.contains(p) ? CarModel.get(p.car.spec.id()) : null;
		if (m != null) for (int i = 0; i < m.parts.length; i++) if (m.parts[i].name.equals(name)) return p.at[i];
		return null;
	}

	static List<Parked> seen() {
		return SEEN;
	}
}
