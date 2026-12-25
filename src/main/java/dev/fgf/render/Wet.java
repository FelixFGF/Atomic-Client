package dev.fgf.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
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
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;

import java.util.OptionalInt;

/** Reflections on the ground. One full-screen pass over the finished world, no change to blocks or light. */
public final class Wet extends Module {
	public static Wet module;
	private static final int SIZE = new Std140SizeCalculator().putMat4f().putMat4f().putVec4().putVec4().putVec4().putVec4().putVec4().putVec4().get();
	private static RenderPipeline.Builder pipe(String name, String shader) {
		return RenderPipeline.builder().withLocation(FgfClient.id("pipeline/" + name)).withVertexShader(Identifier.withDefaultNamespace("core/screenquad")).withFragmentShader(FgfClient.id("core/" + shader))
				.withDepthWrite(false).withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES);
	}

	private static RenderPipeline.Builder trace(String name) {
		return pipe(name, "wet").withUniform("FgfWet", UniformType.UNIFORM_BUFFER).withSampler("Picture").withSampler("Depth").withSampler("Ground");
	}

	/** Straight onto the picture, or into a picture of half the size that JOIN puts on top. */
	private static final RenderPipeline PIPE = trace("wet").withBlend(BlendFunction.TRANSLUCENT).build(), HALF = trace("wet_half").withoutBlend().build(),
			JOIN = pipe("wet_join", "clouds_join").withSampler("Clouds").withSampler("Depth").withBlend(BlendFunction.TRANSLUCENT).build();
	/** Steps, refining steps, soft samples, pixels per ray. */
	private static final int[][] QUALITY = {{14, 3, 1, 2}, {26, 4, 4, 2}, {40, 5, 6, 1}, {80, 7, 14, 1}};

	private final Setting.Choice where = choice("where", "Where", 0, "All ground", "Puddles");
	private final Setting.Choice when = choice("when", "When", 0, "Always", "When it rains");
	public final Setting.Choice quality = choice("quality", "Quality", 1, "Low", "Medium", "High", "Ultra", "Own");
	private final Setting.Num strength = num("strength", "Reflection", 70, 10, 100, 5, "%");
	private final Setting.Num ice = num("ice", "On ice and glass", 130, 0, 200, 5, "%"), polished = num("polished", "On polished blocks and metal", 100, 0, 200, 5, "%"), stone = num("stone", "On stone and wood", 60, 0, 200, 5, "%"),
			grass = num("grass", "On grass, sand and snow", 30, 0, 200, 5, "%"), water = num("water", "On water", 100, 0, 200, 5, "%");
	private final Setting.Bool onWater = bool("water_on", "Reflections on water", true);
	private final Setting.Num soft = num("soft", "Softness on rough ground", 100, 0, 200, 10, "%"), cracks = num("cracks", "Cracks in ice", 40, 0, 100, 5, "%");
	private final Setting.Num rays = num("rays", "Own quality: steps per ray", 40, 8, 120, 2, ""), samples = num("samples", "Own quality: soft samples", 6, 1, 24, 1, "");
	private final Setting.Bool half = bool("half", "Own quality: half resolution", false);
	private final Setting.Num rough = num("rough", "Ripples", 0.4, 0, 2, 0.1, "");
	private final Setting.Num dark = num("dark", "Wet darkness", 25, 0, 70, 5, "%");
	private final Setting.Num range = num("range", "Distance", 48, 16, 128, 8, " blocks");
	private Scene.Target copy, small;
	private GpuBuffer ubo;
	private final Matrix4f screen = new Matrix4f(), world = new Matrix4f();
	private static final Vector4f FOG = new Vector4f(0.4f, 0.5f, 0.7f, 1);

	public Wet() {
		super("reflections", "Ground reflections", Category.SKY, Cost.HIGH, Risk.SAFE, false, "Glossy ground that mirrors buildings, players and the sky with traced rays. Ice mirrors most, grass least. Low and Medium trace at half resolution and cost far less. Off while a shader pack is active.");
		module = this;
		WorldRenderEvents.END_MAIN.register(ctx -> {
			if (!dev.fgf.look.Finale.mirrors()) draw();
		});
	}

	public static void fog(Vector4f c) {
		FOG.set(c);
	}

	public static int compile() {
		var d = RenderSystem.getDevice();
		return (d.precompilePipeline(PIPE).isValid() ? 0 : 1) + (d.precompilePipeline(HALF).isValid() ? 0 : 1) + (d.precompilePipeline(JOIN).isValid() ? 0 : 1);
	}

	@Override
	public void tick() {
		Ground.tick();
	}

	/** During the cutscene the light effects are mirrored too, so this runs after them. */
	static void after() {
		if (dev.fgf.look.Finale.mirrors()) module.draw();
	}

	private void draw() {
		var mc = Minecraft.getInstance();
		boolean film = dev.fgf.look.Finale.mirrors();
		if (!on() && !film || mc.level == null || Skies.shaderPack.getAsBoolean()) return;
		float power = film ? 0.85f * Math.min(1, dev.fgf.look.Finale.dark() * 1.2f) : strength.f() / 100 * (when.v == 1 ? mc.level.getRainLevel(1) : 1);
		if (power < 0.02f) return;
		if (Ground.view() == null) Ground.tick();
		if (Ground.view() == null) return;
		int[] q = film ? new int[]{40, 5, 1, 1} : quality.v == 4 ? new int[]{rays.i(), 5, samples.i(), half.v ? 2 : 1} : QUALITY[quality.v];
		float day = film ? 1 - 0.97f * dev.fgf.look.Finale.dark() : 1; // the mirrored sky gets dark with the scene
		var target = mc.getMainRenderTarget();
		if (copy == null || copy.width != target.width || copy.height != target.height) {
			if (copy != null) copy.close();
			copy = new Scene.Target("fgf wet", target.width, target.height);
		}
		var device = RenderSystem.getDevice();
		if (ubo == null) ubo = device.createBuffer(() -> "fgf wet", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, SIZE);
		Project.matrix(screen);
		screen.invert(world);
		var cam = mc.gameRenderer.getMainCamera().position();
		// Cam.y: 1 the cutscene, 0 always, -1 rain only and it rains on the camera, -2 rain only and the camera is dry
		var feet = net.minecraft.core.BlockPos.containing(cam);
		float mode = film ? 1 : when.v != 1 ? 0 : mc.level.getBiome(feet).value().getPrecipitationAt(feet, mc.level.getSeaLevel()) == net.minecraft.world.level.biome.Biome.Precipitation.RAIN ? -1 : -2;
		device.createCommandEncoder().copyTextureToTexture(target.getColorTexture(), copy.texture, 0, 0, 0, 0, 0, target.width, target.height);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			device.createCommandEncoder().writeToBuffer(ubo.slice(), Std140Builder.onStack(stack, SIZE).putMat4f(screen).putMat4f(world)
					.putVec4((float) (cam.x - Math.floor(cam.x / 256) * 256), mode, (float) (cam.z - Math.floor(cam.z / 256) * 256), Scene.time())
					.putVec4(power, rough.f(), film ? 0 : where.v, dark.f() / 100).putVec4(FOG.x * day, FOG.y * day, FOG.z * day, range.f())
					.putVec4(ice.f() / 100, polished.f() / 100, stone.f() / 100, grass.f() / 100).putVec4(q[0], q[1], q[2], q[3])
					.putVec4((float) (cam.y - Math.floor(cam.y / 256) * 256), film || onWater.v ? water.f() / 100 : 0, soft.f() / 100, cracks.f() / 100).get());
		}
		boolean less = q[3] == 2;
		int sw = (target.width + 1) / 2, sh = (target.height + 1) / 2;
		if (less && (small == null || small.width != sw || small.height != sh)) {
			if (small != null) small.close();
			small = new Scene.Target("fgf wet small", sw, sh);
		}
		var near = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		try (RenderPass p = device.createCommandEncoder().createRenderPass(() -> "fgf wet", less ? small.view : target.getColorTextureView(), less ? OptionalInt.of(0) : OptionalInt.empty())) {
			p.setPipeline(less ? HALF : PIPE);
			p.setUniform("FgfWet", ubo);
			p.bindTexture("Ground", Ground.view(), near);
			p.bindTexture("Picture", copy.view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			p.bindTexture("Depth", target.getDepthTextureView(), near);
			p.draw(0, 3);
		}
		if (less) try (RenderPass p = device.createCommandEncoder().createRenderPass(() -> "fgf wet join", target.getColorTextureView(), OptionalInt.empty())) {
			p.setPipeline(JOIN);
			p.bindTexture("Clouds", small.view, near);
			p.bindTexture("Depth", target.getDepthTextureView(), near);
			p.draw(0, 3);
		}
	}
}
