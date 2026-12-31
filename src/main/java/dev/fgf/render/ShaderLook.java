package dev.fgf.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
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
import org.lwjgl.system.MemoryStack;

import java.util.OptionalInt;

/** Shader-pack-like touches without a shader pack: waves on water, soft corner shading, glow and lens flare. Off unless switched on. */
public final class ShaderLook extends Module {
	private static final int SIZE = new Std140SizeCalculator().putMat4f().putMat4f().putVec4().putVec4().putVec4().putVec4().putVec4().putVec4().get();
	private static final RenderPipeline PIPE = RenderPipeline.builder().withLocation(FgfClient.id("pipeline/shader_look")).withVertexShader(Identifier.withDefaultNamespace("core/screenquad"))
			.withFragmentShader(FgfClient.id("core/shader_look")).withDepthWrite(false).withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES)
			.withUniform("FgfLook", UniformType.UNIFORM_BUFFER).withSampler("Picture").withSampler("Depth").withSampler("Ground").withSampler("Solid").withoutBlend().build();
	public static ShaderLook module;

	private final Setting.Choice quality = choice("quality", "Quality (lower for weak PCs)", 1, "Low", "Medium", "High");
	private final Setting.Num waves = num("waves", "Water waves", 100, 0, 200, 10, "%"), speed = num("wave_speed", "Speed of the waves", 100, 20, 300, 10, "%"),
			glints = num("glints", "Sparkle on the water", 100, 0, 200, 10, "%"), light = num("light", "Soft light and corners", 100, 0, 200, 10, "%"),
			reach = num("light_reach", "Size of the corner shade", 100, 40, 200, 10, "%"), rays = num("rays", "Sun rays", 100, 0, 200, 10, "%"),
			length = num("ray_length", "Length of the sun rays", 100, 30, 150, 10, "%"), bright = num("bright", "Brighter towards the sun", 100, 0, 200, 10, "%"),
			glow = num("glow", "Glow of bright things", 30, 0, 200, 10, "%"), flare = num("flare", "Lens flare of the sun", 100, 0, 200, 10, "%"),
			size = num("flare_size", "Size of the lens flare", 100, 40, 200, 10, "%"), ring = num("halo", "Rainbow ring", 35, 0, 200, 5, "%"),
			discs = num("discs", "Coloured light spots", 50, 0, 200, 10, "%"), star = num("star", "Rays around the sun", 100, 0, 200, 10, "%");
	private final Setting.Choice colour = choice("sun_colour", "Colour of the sunlight", 0, "Warm", "White", "Golden", "Cool");
	private final Matrix4f screen = new Matrix4f(), world = new Matrix4f();
	private Scene.Target copy;
	private GpuBuffer ubo;
	/** Depth without glass, ice and water: the sun is seen through them. */
	private GpuTexture solid;
	private GpuTextureView solidView;

	public ShaderLook() {
		super("shader_look", "Shader look", Category.SKY, Cost.HIGH, Risk.SAFE, false, "Looks more like with a shader pack: moving waves on water, soft shading in corners, glow, sun rays, a lens flare and a brighter picture when you look into the sun. Costs frames. Off while a shader pack is active.");
		module = this;
		WorldRenderEvents.BEFORE_TRANSLUCENT.register(ctx -> {
			if (!dev.fgf.cars.Mirror.drawing()) keep();
		});
		WorldRenderEvents.END_MAIN.register(ctx -> {
			if (!dev.fgf.cars.Mirror.drawing()) draw();
		});
	}

	public static boolean compiles() {
		return RenderSystem.getDevice().precompilePipeline(PIPE).isValid();
	}

	@Override
	public void tick() {
		Ground.tick();
	}

	private void keep() {
		var mc = Minecraft.getInstance();
		if (!on() || mc.level == null || Skies.shaderPack.getAsBoolean()) return;
		var depth = mc.getMainRenderTarget().getDepthTexture();
		var device = RenderSystem.getDevice();
		int w = depth.getWidth(0), h = depth.getHeight(0);
		if (solid == null || solid.getWidth(0) != w || solid.getHeight(0) != h) {
			if (solid != null) {
				solidView.close();
				solid.close();
			}
			solid = device.createTexture("fgf look depth", GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST, depth.getFormat(), w, h, 1, 1);
			solidView = device.createTextureView(solid);
		}
		device.createCommandEncoder().copyTextureToTexture(depth, solid, 0, 0, 0, 0, 0, w, h);
	}

	private void draw() {
		var mc = Minecraft.getInstance();
		if (!on() || mc.level == null || Skies.shaderPack.getAsBoolean()) return;
		if (Ground.view() == null) Ground.tick();
		Ground.frame();
		if (Ground.view() == null || solidView == null) return;
		var target = mc.getMainRenderTarget();
		if (copy == null || copy.width != target.width || copy.height != target.height) {
			if (copy != null) copy.close();
			copy = new Scene.Target("fgf look", target.width, target.height);
		}
		var device = RenderSystem.getDevice();
		if (ubo == null) ubo = device.createBuffer(() -> "fgf look", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, SIZE);
		Project.matrix(screen);
		screen.invert(world);
		var cam = mc.gameRenderer.getMainCamera().position();
		float angle = Skies.state == null ? 0 : Skies.state.sunAngle;
		float sx = (float) -Math.sin(angle), sy = (float) Math.cos(angle);
		// the sun shines only above the horizon, not in rain and only in worlds that have one
		float shine = Skies.state == null || !mc.level.dimensionType().hasSkyLight() ? 0 : Math.clamp(sy * 4 + 0.1f, 0, 1) * (1 - mc.level.getRainLevel(1));
		device.createCommandEncoder().copyTextureToTexture(target.getColorTexture(), copy.texture, 0, 0, 0, 0, 0, target.width, target.height);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			device.createCommandEncoder().writeToBuffer(ubo.slice(), Std140Builder.onStack(stack, SIZE).putMat4f(screen).putMat4f(world)
					.putVec4((float) (cam.x - Math.floor(cam.x / 256) * 256), (float) (cam.y - Math.floor(cam.y / 256) * 256), (float) (cam.z - Math.floor(cam.z / 256) * 256), Scene.time())
					.putVec4(sx, sy, 0, shine).putVec4(waves.f() / 100, light.f() / 100, flare.f() / 100, glow.f() / 100).putVec4(rays.f() / 100, bright.f() / 100, quality.v, speed.f() / 100)
					.putVec4(size.f() / 100, ring.f() / 100, discs.f() / 100, star.f() / 100).putVec4(length.f() / 100, glints.f() / 100, reach.f() / 100, colour.v).get());
		}
		var near = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		try (RenderPass p = device.createCommandEncoder().createRenderPass(() -> "fgf look", target.getColorTextureView(), OptionalInt.empty())) {
			p.setPipeline(PIPE);
			p.setUniform("FgfLook", ubo);
			p.bindTexture("Picture", copy.view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			p.bindTexture("Depth", target.getDepthTextureView(), near);
			p.bindTexture("Ground", Ground.view(), near);
			p.bindTexture("Solid", solidView, near);
			p.draw(0, 3);
		}
	}
}
