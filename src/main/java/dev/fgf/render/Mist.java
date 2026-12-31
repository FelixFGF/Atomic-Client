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
import dev.fgf.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;

import java.util.OptionalInt;

/** Coloured mist and glowing dust. One full-screen pass that reads the depth of the finished world, plus a handful of soft dots. */
public final class Mist extends Module implements Air.Effect {
	private static final int SIZE = new Std140SizeCalculator().putMat4f().putVec4().putVec4().putVec4().putVec4().get();
	private static final RenderPipeline PIPE = RenderPipeline.builder().withLocation(FgfClient.id("pipeline/mist"))
			.withVertexShader(Identifier.withDefaultNamespace("core/screenquad")).withFragmentShader(FgfClient.id("core/mist")).withUniform("FgfMist", UniformType.UNIFORM_BUFFER)
			.withSampler("Depth").withBlend(BlendFunction.TRANSLUCENT).withDepthWrite(false).withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
			.withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES).build();
	private static final int[][] COLORS = {{0, 0}, {0xFF1F6E96, 0xFF123C55}, {0xFFC04F86, 0xFF55224F}, {0xFF3F7FD0, 0xFF1C2F63}, {0xFFBFD8E8, 0xFF8FA9C4}, {0xFFE09A5A, 0xFF8A4A5E}, {0xFF4FA07A, 0xFF1F4A46}, {0xFFA02A30, 0xFF2E0B12}, {0xFF9DBBDD, 0xFF10192A}};
	private final Setting.Choice look = choice("look", "Colours", 8, "Own colours", "Violet", "Rose", "Blue", "Frost", "Evening", "Forest", "Red", "Glacier");
	private final Setting.Color near = color("near", "Own colour on the horizon", 0xFF1F6E96), far = color("far", "Own colour above and near", 0xFF123C55);
	private final Setting.Num density = num("density", "Density", 45, 2, 100, 1, "%"), start = num("start", "Begins at", 6, 0, 64, 1, " blocks"), height = num("height", "Height", 8, 4, 200, 2, " blocks"),
			sky = num("sky", "Over the sky", 100, 0, 100, 5, "%"), move = num("move", "Swirls", 70, 0, 100, 5, "%"), dust = num("dust", "Glowing dust", 60, 0, 160, 10, ""), dustSize = num("dust_size", "Size of the dust", 100, 30, 300, 10, "%");
	private GpuBuffer ubo;
	private final Matrix4f world = new Matrix4f();
	private double floor = Double.NaN;
	private float before;

	public Mist() {
		super("mist", "Color haze", Category.SKY, Cost.LOW, Risk.SAFE, false, "A bank of haze with drifting clouds in your colours: bright on the horizon, clear around you, with glowing dust. You see less than without it, never more. Off under water and while a shader pack is active.");
		Air.add(this);
	}

	public static int compile() {
		return RenderSystem.getDevice().precompilePipeline(PIPE).isValid() ? 0 : 1;
	}

	private int color(int i) {
		return look.v == 0 ? i == 0 ? near.v : far.v : COLORS[look.v][i];
	}

	private boolean hidden() {
		var mc = Minecraft.getInstance();
		return !on() && !Weather.morning() || mc.level == null || Skies.shaderPack.getAsBoolean() || dev.fgf.look.Crown.active() || mc.gameRenderer.getMainCamera().getFluidInCamera() != FogType.NONE;
	}

	/** Called while the shared effects are collected, so the mist lies under everything that glows. */
	@Override
	public void draw(Air normal, Air glow, float partial) {
		if (hidden()) return;
		var mc = Minecraft.getInstance();
		var target = mc.getMainRenderTarget();
		var device = RenderSystem.getDevice();
		if (ubo == null) ubo = device.createBuffer(() -> "fgf mist", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, SIZE);
		Project.matrix(world);
		world.invert();
		var cam = mc.gameRenderer.getMainCamera().position();
		boolean own = on(); // else the preset "Morning mist" of the fog changer, in the colour of the sky
		var fog = Wet.horizon();
		int a = own ? color(0) : Theme.mix(0xFF000000 | (int) (fog.x * 255) << 16 | (int) (fog.y * 255) << 8 | (int) (fog.z * 255), 0xFF9DBBDD, 0.55f), b = own ? color(1) : Theme.mix(a, 0xFF000000, 0.72f);
		float thick = own ? density.f() / 100 : 0.45f, t = Scene.time();
		// the bank lies on the ground below the player and follows slowly, in caves it lies at the feet
		double ground = Math.min(mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, Mth.floor(cam.x), Mth.floor(cam.z)), cam.y - 1.6);
		if (ground <= mc.level.getMinY()) ground = Math.min(mc.level.getSeaLevel(), cam.y);
		floor = Double.isNaN(floor) || Math.abs(floor - ground) > 60 ? ground : floor + (ground - floor) * (1 - Math.exp(-Mth.clamp(t - before, 0, 0.2f) * 1.2));
		before = t;
		try (MemoryStack stack = MemoryStack.stackPush()) {
			device.createCommandEncoder().writeToBuffer(ubo.slice(), Std140Builder.onStack(stack, SIZE).putMat4f(world)
					.putVec4((float) Mth.positiveModulo(cam.x, 4096), (float) cam.y, (float) Mth.positiveModulo(cam.z, 4096), t)
					.putVec4((a >> 16 & 255) / 255f, (a >> 8 & 255) / 255f, (a & 255) / 255f, thick * thick * 0.16f)
					.putVec4((b >> 16 & 255) / 255f, (b >> 8 & 255) / 255f, (b & 255) / 255f, own ? sky.f() / 100 : 1)
					.putVec4(own ? start.f() : 6, own ? height.f() : 8, Card.level() == 0 ? 0 : own ? move.f() / 100 : 0.7f, (float) (cam.y - floor)).get());
		}
		try (RenderPass p = device.createCommandEncoder().createRenderPass(() -> "fgf mist", target.getColorTextureView(), OptionalInt.empty())) {
			p.setPipeline(PIPE);
			p.setUniform("FgfMist", ubo);
			p.bindTexture("Depth", target.getDepthTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			p.draw(0, 3);
		}
		if (!own) return;
		// dust stands in the world: a box of 28 blocks around the camera that repeats
		int light = Theme.mix(a, 0xFFFFFFFF, 0.55f);
		for (int i = 0; i < dust.i(); i++) {
			float r1 = rnd(i, 1), r2 = rnd(i, 2), r3 = rnd(i, 3), r4 = rnd(i, 4);
			float x = wrap(r1 * 28 + 0.5f * Mth.sin(t * 0.3f + r4 * 9), cam.x), y = wrap(r2 * 28 + t * (0.10f + 0.2f * r4), cam.y), z = wrap(r3 * 28 + 0.5f * Mth.cos(t * 0.26f + r1 * 9), cam.z);
			float d = Mth.sqrt(x * x + y * y + z * z), fade = Mth.clamp((14 - d) / 5, 0, 1) * Mth.clamp((d - 0.8f) / 1.2f, 0, 1);
			glow.billboard(x, y, z, (0.03f + 0.05f * r4) * dustSize.f() / 100, 0, Theme.alpha(light, fade * (0.35f + 0.35f * Mth.sin(t * (0.8f + r2) + r3 * 20))), Air.DOT + 0.9f);
		}
	}

	private static float rnd(int i, int k) {
		return Mth.frac(Mth.sin(i * 12.9898f + k * 78.233f) * 43758.547f);
	}

	private static float wrap(float v, double cam) {
		return (float) (Mth.positiveModulo(v - cam, 28.0) - 14);
	}
}
