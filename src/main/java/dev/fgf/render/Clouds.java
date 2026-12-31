package dev.fgf.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.platform.NativeImage;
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
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;

import java.util.OptionalInt;
import java.util.Random;

/** Clouds you can fly through. They stand at a fixed height of the world and hide behind mountains. */
public final class Clouds extends Module {
	private static final int SIZE = new Std140SizeCalculator().putMat4f().putVec4().putVec4().putVec4().putVec4().putVec4().putVec4().get();
	/** The field repeats after this many blocks, 256 cells of 128. */
	private static final double WRAP = 32768;
	private static final RenderPipeline MARCH = pipe("clouds").withUniform("FgfClouds", UniformType.UNIFORM_BUFFER).withSampler("Depth").withSampler("Noise").build(),
			JOIN = pipe("clouds_join").withSampler("Clouds").withSampler("Depth").withBlend(BlendFunction.TRANSLUCENT).build();
	/** Sun, light from above, light from below, height of the sun. */
	private record Light(float[] sun, float[] high, float[] low, float up) {
	}

	private static final Light[] LIGHTS = {
			new Light(new float[]{2.5f, 1.36f, 0.62f}, new float[]{0.62f, 0.60f, 0.86f}, new float[]{0.62f, 0.38f, 0.40f}, 0.20f),
			new Light(new float[]{2.1f, 2.0f, 1.85f}, new float[]{0.75f, 0.88f, 1.08f}, new float[]{0.48f, 0.54f, 0.64f}, 0.75f),
			new Light(new float[]{2.2f, 1.02f, 1.18f}, new float[]{0.70f, 0.52f, 0.94f}, new float[]{0.72f, 0.36f, 0.56f}, 0.16f),
			new Light(new float[]{0.42f, 0.54f, 0.86f}, new float[]{0.10f, 0.14f, 0.27f}, new float[]{0.05f, 0.06f, 0.13f}, 0.55f)};
	/** Index of the sky that always brings these clouds. */
	static final int SKY = 27;
	public static Clouds module;
	private final Setting.Choice light = choice("light", "Light", 0, "Golden hour", "Day", "Pink evening", "Moonlight");
	private final Setting.Num height = num("height", "Height", 190, 100, 400, 5, ""), thick = num("thick", "Thickness", 110, 30, 250, 5, " blocks"), cover = num("cover", "Amount", 64, 10, 95, 1, "%"),
			dense = num("dense", "Density", 50, 10, 100, 5, "%"), wind = num("wind", "Wind", 1, 0, 6, 0.1, "x"), far = num("far", "Distance", 2200, 600, 4000, 100, " blocks");
	private final Setting.Choice quality = choice("quality", "Quality", 1, "Fast", "Good", "Best");
	private Scene.Target half, noise;
	private GpuBuffer ubo;
	private double drift;
	private float last;
	private final Matrix4f world = new Matrix4f();

	public Clouds() {
		super("volume_clouds", "3D clouds", Category.SKY, Cost.MEDIUM, Risk.SAFE, false, "Clouds with real depth at their own height. Fly up and through them. Works with every sky, the sky Sea of clouds always has them.");
		module = this;
		WorldRenderEvents.END_MAIN.register(ctx -> dev.fgf.core.Safe.run("clouds", dev.fgf.cars.Mirror.drawing() ? () -> {} : this::draw));
	}

	private static RenderPipeline.Builder pipe(String name) {
		return RenderPipeline.builder().withLocation(FgfClient.id("pipeline/" + name)).withVertexShader(Identifier.withDefaultNamespace("core/screenquad")).withFragmentShader(FgfClient.id("core/" + name))
				.withDepthWrite(false).withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES);
	}

	public static int compile() {
		var d = RenderSystem.getDevice();
		return (d.precompilePipeline(MARCH).isValid() ? 0 : 1) + (d.precompilePipeline(JOIN).isValid() ? 0 : 1);
	}

	private static boolean sky() {
		return Skies.active() && Skies.module.style() == SKY && Skies.strength() > 0.01f;
	}

	/** Vanilla clouds would stand inside these. */
	public static boolean shown() {
		var mc = Minecraft.getInstance();
		return module != null && (module.on() || sky()) && mc.level != null && mc.level.dimension() == Level.OVERWORLD && !Skies.shaderPack.getAsBoolean() && !dev.fgf.look.Finale.active();
	}

	private void noise() {
		int n = 256;
		byte[] v = new byte[n * n];
		new Random(20261224).nextBytes(v);
		try (NativeImage im = new NativeImage(n, n, false)) {
			for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
				int r = v[y * n + x] & 255, g = v[(y + 89) % n * n + (x + 41) % n] & 255; // the next layer
				im.setPixel(x, y, 0xFF000000 | r << 16 | g << 8);
			}
			noise = new Scene.Target("fgf cloud noise", n, n);
			RenderSystem.getDevice().createCommandEncoder().writeToTexture(noise.texture, im);
		}
	}

	private void draw() {
		float now = Scene.time(), dt = Math.clamp(now - last, 0, 0.1f);
		last = now;
		if (!shown()) return;
		drift = (drift + dt * 2.2 * wind.v) % WRAP;
		var mc = Minecraft.getInstance();
		var target = mc.getMainRenderTarget();
		int w = (target.width + 1) / 2, h = (target.height + 1) / 2;
		if (half == null || half.width != w || half.height != h) {
			if (half != null) half.close();
			half = new Scene.Target("fgf clouds", w, h);
		}
		if (noise == null) noise();
		var device = RenderSystem.getDevice();
		if (ubo == null) ubo = device.createBuffer(() -> "fgf clouds", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, SIZE);
		Project.matrix(world);
		world.invert();
		var cam = mc.gameRenderer.getMainCamera().position();
		Light l = LIGHTS[light.v];
		Vector3f sun = new Vector3f(-0.86f, l.up, -0.42f).normalize();
		float bottom = (float) (height.v - cam.y);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			device.createCommandEncoder().writeToBuffer(ubo.slice(), Std140Builder.onStack(stack, SIZE).putMat4f(world)
					.putVec4((float) wrap(cam.x + drift), 0, (float) wrap(cam.z + drift * 0.35), now)
					.putVec4(bottom, bottom + thick.f(), cover.f() / 100, 1)
					.putVec4(sun.x, sun.y, sun.z, new int[]{56, 96, 150}[quality.v])
					.putVec4(l.sun[0], l.sun[1], l.sun[2], 0.02f + 0.10f * dense.f() / 100)
					.putVec4(l.high[0], l.high[1], l.high[2], far.f())
					.putVec4(l.low[0], l.low[1], l.low[2], on() ? 1 : Skies.strength()).get());
		}
		var near = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		try (RenderPass p = device.createCommandEncoder().createRenderPass(() -> "fgf clouds", half.view, OptionalInt.empty())) {
			p.setPipeline(MARCH);
			p.setUniform("FgfClouds", ubo);
			p.bindTexture("Depth", target.getDepthTextureView(), near);
			p.bindTexture("Noise", noise.view, RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR));
			p.draw(0, 3);
		}
		try (RenderPass p = device.createCommandEncoder().createRenderPass(() -> "fgf clouds join", target.getColorTextureView(), OptionalInt.empty())) {
			p.setPipeline(JOIN);
			p.bindTexture("Clouds", half.view, near);
			p.bindTexture("Depth", target.getDepthTextureView(), near);
			p.draw(0, 3);
		}
	}

	private static double wrap(double v) {
		return v - Math.floor(v / WRAP) * WRAP;
	}
}
