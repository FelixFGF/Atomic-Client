package dev.fgf.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.fgf.FgfClient;
import net.minecraft.client.Minecraft;

import java.util.OptionalInt;

/** The whole sky as a small picture, sharp and in two softer copies. It does not know where the camera looks, so what is mirrored stays when the camera turns. */
final class SkyMap {
	private static final float EVERY = 0.05f; // seconds, the sky moves slowly
	private static final RenderPipeline PLAIN = pipe(0).withUniform("FgfScene", UniformType.UNIFORM_BUFFER).build(), SOFT = pipe(1).withSampler("Map").build();
	private static final Scene SCENE = new Scene();
	private static final Scene.Target[] MAPS = new Scene.Target[3];
	private static float last = -1;
	/** The map is painted in strips, one in every frame, and then made soft: all at once was a small stop 20 times a second. */
	private static final int STRIPS = 4;
	private static int part;

	private SkyMap() {
	}

	private static RenderPipeline.Builder pipe(int kind) {
		return RenderPipeline.builder().withLocation(FgfClient.id("pipeline/skymap_" + kind)).withVertexShader(FgfClient.id("core/skymap")).withFragmentShader(FgfClient.id("core/skymap")).withShaderDefine("KIND", kind)
				.withoutBlend().withCull(false).withDepthWrite(false).withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES);
	}

	static int compile() {
		var d = RenderSystem.getDevice();
		return (d.precompilePipeline(PLAIN).isValid() ? 0 : 1) + (d.precompilePipeline(SOFT).isValid() ? 0 : 1);
	}

	/** 0 sharp, 1 soft, 2 very soft. */
	static GpuTextureView view(int i) {
		return MAPS[i].view;
	}

	static void update() {
		float now = Scene.time();
		int size = Wet.module.quality.v == 0 ? 512 : 1024;
		if (MAPS[0] == null || MAPS[0].width != size) {
			for (int i = 0; i < 3; i++) {
				if (MAPS[i] != null) MAPS[i].close();
				MAPS[i] = new Scene.Target("fgf sky map " + i, size >> i * 2, size >> i * 2);
			}
			paint(0, size);
			soften();
			part = 0;
			last = now;
			return;
		}
		if (part == 0) {
			if (now >= last && now - last < EVERY) return;
			last = now;
		}
		if (part < STRIPS) paint(part * size / STRIPS, size / STRIPS);
		else soften();
		part = (part + 1) % (STRIPS + 1);
	}

	private static void paint(int from, int rows) {
		var level = Minecraft.getInstance().level;
		var state = Skies.state;
		var device = RenderSystem.getDevice();
		Scene.argb(SCENE.a, level != null && level.dimensionType().hasSkyLight() && state != null ? state.skyColor : 0);
		SCENE.b.set(Wet.horizon());
		if (!level.dimensionType().hasSkyLight()) SCENE.a.set(SCENE.b); // nether and end: nothing but haze above
		boolean bodies = state != null && level.dimensionType().hasSkyLight() && !Skies.replacesBodies();
		float dry = bodies ? 1 : 0, sun = state == null ? 0 : state.sunAngle, moon = state == null ? 0 : state.moonAngle;
		SCENE.sun.set(-Math.sin(sun) * dry, Math.cos(sun) * dry, 0, 0);
		SCENE.moon.set(-Math.sin(moon) * dry, Math.cos(moon) * dry, 0, 0);
		var ubo = SCENE.upload();
		try (RenderPass p = device.createCommandEncoder().createRenderPass(() -> "fgf sky map", MAPS[0].view, OptionalInt.empty())) {
			p.setPipeline(PLAIN);
			p.setUniform("FgfScene", ubo);
			p.enableScissor(0, from, MAPS[0].width, rows);
			p.draw(0, 3);
		}
		Skies.map(MAPS[0].view, from, MAPS[0].width, rows);
	}

	private static void soften() {
		var device = RenderSystem.getDevice();
		for (int i = 1; i < 3; i++) {
			int n = i;
			try (RenderPass p = device.createCommandEncoder().createRenderPass(() -> "fgf sky map soft", MAPS[n].view, OptionalInt.empty())) {
				p.setPipeline(SOFT);
				p.bindTexture("Map", MAPS[n - 1].view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
				p.draw(0, 3);
			}
		}
	}
}
