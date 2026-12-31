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
import org.lwjgl.system.MemoryStack;

import java.util.OptionalInt;

/** Soft light on block edges. One full-screen pass that only reads the depth of the finished world. */
public final class Edges extends Module {
	private static final int SIZE = new Std140SizeCalculator().putMat4f().putVec4().putVec4().putVec4().putVec4().putVec4().putVec4().putVec4().get();
	private static final RenderPipeline PIPE = RenderPipeline.builder().withLocation(FgfClient.id("pipeline/edges"))
			.withVertexShader(Identifier.withDefaultNamespace("core/screenquad")).withFragmentShader(FgfClient.id("core/edges")).withUniform("FgfEdges", UniformType.UNIFORM_BUFFER)
			.withSampler("Depth").withBlend(BlendFunction.TRANSLUCENT).withDepthWrite(false).withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
			.withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES).build();
	private final Setting.Num strength = num("strength", "Strength", 28, 5, 100, 1, "%"), width = num("width", "Width", 1.5, 1, 5, 0.5, " px");
	private final Setting.Bool all = bool("all", "Lines between all blocks", true);
	private final Setting.Num inner = num("inner", "Strength of these lines", 10, 2, 60, 1, "%"), range = num("range", "Distance", 64, 16, 192, 8, " blocks");
	private final Setting.Color color = color("color", "Colour", 0xFFFFFFFF);
	private GpuBuffer ubo;
	private final Matrix4f world = new Matrix4f();

	public Edges() {
		super("block_edges", "Block edges", Category.SKY, Cost.LOW, Risk.SAFE, true, "A light shine on the edges of blocks makes the world livelier. Only on blocks you can already see. Off while a shader pack is active.");
		WorldRenderEvents.END_MAIN.register(ctx -> dev.fgf.core.Safe.run("block edges", dev.fgf.cars.Mirror.drawing() ? () -> {} : this::draw));
	}

	public static int compile() {
		return RenderSystem.getDevice().precompilePipeline(PIPE).isValid() ? 0 : 1;
	}

	private void draw() {
		var mc = Minecraft.getInstance();
		if (!on() || mc.level == null || Skies.shaderPack.getAsBoolean() || dev.fgf.look.Finale.active()) return;
		var target = mc.getMainRenderTarget();
		var device = RenderSystem.getDevice();
		if (ubo == null) ubo = device.createBuffer(() -> "fgf edges", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, SIZE);
		Project.matrix(world);
		world.invert();
		var cam = mc.gameRenderer.getMainCamera().position();
		int c = color.v;
		try (MemoryStack stack = MemoryStack.stackPush()) {
			var car = dev.fgf.cars.Cars.places(4);
			device.createCommandEncoder().writeToBuffer(ubo.slice(), Std140Builder.onStack(stack, SIZE).putMat4f(world)
					.putVec4((float) (cam.x - Math.floor(cam.x)), (float) (cam.y - Math.floor(cam.y)), (float) (cam.z - Math.floor(cam.z)), range.f())
					.putVec4(strength.f() / 100, width.f() * Math.max(1, target.height / 1080f), all.v ? 1 : 0, inner.f() / 100)
					.putVec4((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f, 1).putVec4(car[0]).putVec4(car[1]).putVec4(car[2]).putVec4(car[3]).get());
		}
		try (RenderPass p = device.createCommandEncoder().createRenderPass(() -> "fgf edges", target.getColorTextureView(), OptionalInt.empty())) {
			p.setPipeline(PIPE);
			p.setUniform("FgfEdges", ubo);
			p.bindTexture("Depth", target.getDepthTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			p.draw(0, 3);
		}
	}
}
