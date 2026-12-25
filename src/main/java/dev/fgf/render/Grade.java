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
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import net.minecraft.client.Minecraft;

import java.util.OptionalInt;

/** Colours of the finished picture and motion blur, one pass for both, before the interface is drawn. */
public final class Grade {
	private static final RenderPipeline PIPE = RenderPipeline.builder().withLocation(FgfClient.id("pipeline/grade")).withVertexShader(FgfClient.id("core/scene")).withFragmentShader(FgfClient.id("core/grade"))
			.withUniform("FgfScene", UniformType.UNIFORM_BUFFER).withSampler("Picture").withSampler("Before").withCull(false).withDepthWrite(false)
			.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES).build();
	private static final Scene SCENE = new Scene();
	private static Look look;
	private static Blur blur;
	private static Scene.Target picture, before;
	private static boolean fresh = true;
	private static long last;

	private Grade() {
	}

	public static final class Look extends Module {
		private final Setting.Num saturation = num("saturation", "Colour strength", 115, 0, 200, 5, "%"), contrast = num("contrast", "Contrast", 104, 80, 130, 2, "%"),
				vignette = num("vignette", "Darker edges", 15, 0, 100, 5, "%"), mix = num("mix", "Tint strength", 0, 0, 60, 2, "%");
		private final Setting.Color tint = color("tint", "Tint", 0xFF9CC8FF);

		public Look() {
			super("world_look", "Color correction", Category.SKY, Cost.LOW, Risk.SAFE, false, "Changes colour strength, contrast and tint of the picture. It never makes dark places brighter.");
			group("Picture");
			look = this;
		}
	}

	public static final class Blur extends Module {
		private final Setting.Num amount = num("amount", "Strength", 45, 10, 85, 5, "%");

		public Blur() {
			super("motion_blur", "Motion blur", Category.SKY, Cost.LOW, Risk.SAFE, false, "Mixes the last pictures into the current one. The same strength at every frame rate.");
			group("Picture");
			blur = this;
		}
	}

	public static int compile() {
		return RenderSystem.getDevice().precompilePipeline(PIPE).isValid() ? 0 : 1;
	}

	public static void draw() {
		var mc = Minecraft.getInstance();
		if (mc.level == null || !look.on() && !blur.on()) {
			fresh = true;
			return;
		}
		var main = mc.getMainRenderTarget();
		if (picture == null || picture.width != main.width || picture.height != main.height) {
			if (picture != null) {
				picture.close();
				before.close();
			}
			picture = new Scene.Target("fgf grade", main.width, main.height);
			before = new Scene.Target("fgf before", main.width, main.height);
			fresh = true;
		}
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - last) / 1e9f), keep = blur.on() && !fresh ? (float) Math.pow(blur.amount.f() / 100, dt * 60) : 0;
		last = now;
		var enc = RenderSystem.getDevice().createCommandEncoder();
		enc.copyTextureToTexture(main.getColorTexture(), picture.texture, 0, 0, 0, 0, 0, main.width, main.height);
		SCENE.clock.set(look.on() ? look.saturation.f() / 100 : 1, look.on() ? look.contrast.f() / 100 : 1, look.on() ? look.vignette.f() / 100 : 0, keep);
		Scene.argb(SCENE.a, look.tint.v);
		SCENE.a.w = look.on() ? look.mix.f() / 100 : 0;
		SCENE.view.set((float) main.width / main.height, 1, 0, 1);
		var ubo = SCENE.upload();
		var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		try (RenderPass p = enc.createRenderPass(() -> "fgf grade", main.getColorTextureView(), OptionalInt.empty())) {
			p.setPipeline(PIPE);
			p.setUniform("FgfScene", ubo);
			p.bindTexture("Picture", picture.view, sampler);
			p.bindTexture("Before", before.view, sampler);
			p.draw(0, 3);
		}
		if (blur.on()) enc.copyTextureToTexture(main.getColorTexture(), before.texture, 0, 0, 0, 0, 0, main.width, main.height);
		fresh = !blur.on();
	}
}
