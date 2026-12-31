package dev.fgf.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.fgf.FgfClient;
import dev.fgf.look.Finale;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;

import java.util.OptionalInt;

/** Two screen passes of the ultimate emote: darkness by distance under the light effects, then lens, flash and film bars on top. */
public final class FinalePass {
	private static final RenderPipeline PIPE = RenderPipeline.builder().withLocation(FgfClient.id("pipeline/finale")).withVertexShader(FgfClient.id("core/scene")).withFragmentShader(FgfClient.id("core/finale"))
			.withUniform("FgfScene", UniformType.UNIFORM_BUFFER).withSampler("Picture").withSampler("Depth").withSampler("Near").withSampler("Wide").withCull(false).withDepthWrite(false)
			.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES).build();
	private static final RenderPipeline GLOW = RenderPipeline.builder().withLocation(FgfClient.id("pipeline/finale_glow")).withVertexShader(FgfClient.id("core/scene")).withFragmentShader(FgfClient.id("core/finale_glow"))
			.withUniform("FgfScene", UniformType.UNIFORM_BUFFER).withSampler("Picture").withCull(false).withDepthWrite(false)
			.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES).build();
	private static final Scene SCENE = new Scene();
	/** Picture, then two sizes of blurred light with one spare each. */
	private static Scene.Target copy, near, near2, wide, wide2;

	private static void close() {
		for (var t : new Scene.Target[]{copy, near, near2, wide, wide2}) if (t != null) t.close();
		copy = near = near2 = wide = wide2 = null;
	}

	private static void blur(Scene.Target from, Scene.Target to, float dx, float dy, boolean first) {
		SCENE.clock.set(dx / from.width, dy / from.height, first ? 1 : 0, 0);
		SCENE.view.set(1, 1, to.width, to.height);
		var ubo = SCENE.upload();
		try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "fgf finale glow", to.view, OptionalInt.empty())) {
			p.setPipeline(GLOW);
			p.setUniform("FgfScene", ubo);
			p.bindTexture("Picture", from.view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			p.draw(0, 3);
		}
	}

	private FinalePass() {
	}

	/** Must be registered before Air, so the glow is not darkened. */
	public static void init() {
		WorldRenderEvents.END_MAIN.register(ctx -> {
			if (!dev.fgf.cars.Mirror.drawing()) draw(0);
		});
	}

	public static int compile() {
		return RenderSystem.getDevice().precompilePipeline(PIPE).isValid() && RenderSystem.getDevice().precompilePipeline(GLOW).isValid() ? 0 : 1;
	}

	/** After the world, before the interface. */
	public static void lens() {
		draw(1);
	}

	private static void draw(int step) {
		var mc = Minecraft.getInstance();
		if (!Finale.screen() || mc.level == null || mc.player == null) {
			if (copy != null && !Finale.active()) close();
			return;
		}
		var main = mc.getMainRenderTarget();
		if (copy == null || copy.width != main.width || copy.height != main.height) {
			close();
			copy = new Scene.Target("fgf finale", main.width, main.height);
			int w = Math.max(8, main.width), h = Math.max(8, main.height);
			near = new Scene.Target("fgf glow", w / 3, h / 3);
			near2 = new Scene.Target("fgf glow", w / 3, h / 3);
			wide = new Scene.Target("fgf glow", w / 8, h / 8);
			wide2 = new Scene.Target("fgf glow", w / 8, h / 8);
		}
		var enc = RenderSystem.getDevice().createCommandEncoder();
		enc.copyTextureToTexture(main.getColorTexture(), copy.texture, 0, 0, 0, 0, 0, main.width, main.height);
		if (step == 1) {
			blur(copy, near, 1, 1, true);
			for (int i = 0; i < 2; i++) {
				blur(near, near2, 1 + i, 0, false);
				blur(near2, near, 0, 1 + i, false);
			}
			blur(near, wide, 1, 0, false);
			for (int i = 0; i < 3; i++) {
				blur(wide, wide2, 1 + i * 1.5f, 0, false);
				blur(wide2, wide, 0, 1 + i * 1.5f, false);
			}
		}
		float away = (float) mc.gameRenderer.getMainCamera().position().distanceTo(mc.player.position().add(0, 1, 0));
		SCENE.clock.set(Finale.t, step, away, step == 0 ? Finale.front() : Finale.orbits());
		SCENE.view.set((float) main.width / main.height, 0, Finale.point(), 0);
		SCENE.music.set(Finale.dark(), Finale.flash(), Finale.warp(), Finale.bars());
		SCENE.show.set(Finale.drain(), Finale.blackout(), Finale.power(), (float) Math.tan(Math.toRadians(Finale.fov(mc.options.fov().get())) / 2));
		if (step == 0) { // lamps that mirror in the armour: three electrons and the core of the weapon
			var cam = mc.gameRenderer.getMainCamera();
			var back = cam.rotation().conjugate(new org.joml.Quaternionf());
			float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
			Finale.lamp(0, partial, back, SCENE.sun);
			Finale.lamp(1, partial, back, SCENE.moon);
			Finale.lamp(2, partial, back, SCENE.a);
			Finale.lamp(3, partial, back, SCENE.b);
			var up = new org.joml.Vector3f(0, 1, 0).rotate(back);
			SCENE.c.set(up.x, up.y, up.z, Finale.shine());
			Finale.centre(partial, back, SCENE.view);
			if (Finale.erased() > 0) Finale.grid(partial, back, SCENE);
		} else Finale.grid(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false), mc.gameRenderer.getMainCamera().rotation().conjugate(new org.joml.Quaternionf()), SCENE);
		var ubo = SCENE.upload();
		var samplers = RenderSystem.getSamplerCache();
		try (RenderPass p = enc.createRenderPass(() -> "fgf finale", main.getColorTextureView(), OptionalInt.empty())) {
			p.setPipeline(PIPE);
			p.setUniform("FgfScene", ubo);
			p.bindTexture("Picture", copy.view, samplers.getClampToEdge(FilterMode.LINEAR));
			p.bindTexture("Depth", main.getDepthTextureView(), samplers.getClampToEdge(FilterMode.NEAREST));
			p.bindTexture("Near", near.view, samplers.getClampToEdge(FilterMode.LINEAR));
			p.bindTexture("Wide", wide.view, samplers.getClampToEdge(FilterMode.LINEAR));
			p.draw(0, 3);
		}
	}
}
