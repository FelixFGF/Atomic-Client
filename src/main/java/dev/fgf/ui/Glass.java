package dev.fgf.ui;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.fgf.FgfClient;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.util.OptionalInt;

/** Blurred quarter-size copy of the frame behind the interface. Built at most once per frame and only when a glass panel is visible. */
public final class Glass {
	private static final GpuTexture[] TEX = new GpuTexture[3];
	private static final GpuTextureView[] VIEW = new GpuTextureView[3];
	private static final RenderPipeline DOWN = pipeline("down", 1.5f);
	private static final RenderPipeline WIDE = pipeline("wide", 2.5f);
	private static boolean requested;
	private static int width, height;
	private static long last;
	private static GpuTextureView drawn;

	private Glass() {
	}

	private static RenderPipeline pipeline(String name, float spread) {
		return RenderPipeline.builder().withLocation(FgfClient.id("pipeline/blur_" + name))
				.withVertexShader(Identifier.withDefaultNamespace("core/screenquad")).withFragmentShader(FgfClient.id("core/blur"))
				.withShaderDefine("SPREAD", spread).withSampler("InSampler")
				.withDepthWrite(false).withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
				.withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES).build();
	}

	/** Texture for this frame's glass. Its content is filled right before the interface is drawn. */
	static GpuTextureView view(boolean use) {
		RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
		if (VIEW[0] == null || width != main.width || height != main.height) {
			width = main.width;
			height = main.height;
			for (int i = 0; i < 3; i++) {
				if (VIEW[i] != null) {
					VIEW[i].close();
					TEX[i].close();
				}
				int div = i == 0 ? 4 : i == 1 ? 8 : 16;
				TEX[i] = RenderSystem.getDevice().createTexture("fgf glass " + div, GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING,
						TextureFormat.RGBA8, Math.max(1, width / div), Math.max(1, height / div), 1, 1);
				VIEW[i] = RenderSystem.getDevice().createTextureView(TEX[i]);
			}
		}
		requested |= use;
		return VIEW[0];
	}

	/** Called by GuiRendererMixin before the interface is drawn. */
	public static void capture() {
		if (!requested) return;
		requested = false;
		long now = System.nanoTime(); // at hundreds of frames per second nobody sees a blur that is some milliseconds old
		if (now - last < 8_000_000L && drawn == VIEW[0]) return;
		last = now;
		drawn = VIEW[0];
		RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
		if (VIEW[0] == null || main.width != width || main.height != height) return;
		pass(DOWN, main.getColorTextureView(), VIEW[0]);
		pass(DOWN, VIEW[0], VIEW[1]);
		pass(DOWN, VIEW[1], VIEW[2]);
		pass(WIDE, VIEW[2], VIEW[1]);
		pass(WIDE, VIEW[1], VIEW[0]);
	}

	private static void pass(RenderPipeline p, GpuTextureView from, GpuTextureView to) {
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "fgf blur", to, OptionalInt.empty())) {
			pass.setPipeline(p);
			pass.bindTexture("InSampler", from, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			pass.draw(0, 3);
		}
	}
}
