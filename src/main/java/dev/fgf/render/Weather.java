package dev.fgf.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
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
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.fgf.FgfClient;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Modules;
import dev.fgf.core.Setting;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;

import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Random;

/** Snowfall, rain, snow cover and fog presets. Only drawn, the world itself never changes. */
public final class Weather {
	private static final int MAP = 64, MAX = 24000, COVER = 28;
	private static final int UBO_SIZE = new Std140SizeCalculator().putVec4().putVec4().putVec4().putVec4().putVec4().get();
	private static final RenderPipeline[] DROPS = {drops("snow", 0), drops("rain", 1), drops("splash", 2)};
	private static final RenderPipeline COVER_PIPE = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET).withLocation(FgfClient.id("pipeline/snow_cover"))
			.withVertexShader(FgfClient.id("core/cover")).withFragmentShader(FgfClient.id("core/cover")).withUniform("FgfWeather", UniformType.UNIFORM_BUFFER)
			.withSampler("Heights").withCull(false).withDepthBias(-1, -1).withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS).build();
	private static final Vector4f WHITE = new Vector4f(1);
	private static final Vector3f ZERO = new Vector3f();
	private static final Matrix4f IDENTITY = new Matrix4f();

	public static Fall fall;
	public static Cover cover;
	public static Fog fog;
	public static NoFog noFog;
	private static GpuBuffer seeds, ubo, coverMesh;
	private static int coverIndices;
	private static Scene.Target heights;
	private static NativeImage pixels;
	private static int mapX, mapY, mapZ, mapAge;
	private static int coverX = Integer.MIN_VALUE, coverY, coverZ, coverAge;
	private static float grown;

	private Weather() {
	}

	public static final class Fall extends Module {
		final Setting.Choice kind = choice("kind", "Kind", 0, "By biome", "Snow", "Rain");
		final Setting.Choice when = choice("when", "When", 0, "When it rains", "Always");
		final Setting.Bool snow = bool("show_snow", "Show snow", true), showRain = bool("show_rain", "Show rain", true);
		final Setting.Num amount = num("amount", "Amount", 50, 5, 100, 5, "%");
		final Setting.Num size = num("size", "Flake size", 1, 0.5, 2.5, 0.1, "x");
		final Setting.Num wind = num("wind", "Wind", 0.8, 0, 4, 0.1, "");
		final Setting.Num turbulence = num("turbulence", "Turbulence", 0.5, 0, 1.5, 0.1, "");
		final Setting.Num speed = num("speed", "Snow speed", 1, 0.2, 2, 0.1, "x");
		final Setting.Num rain = num("rain_speed", "Rain speed", 1, 0.4, 3, 0.1, "x");
		final Setting.Bool splash = bool("splash", "Rain splashes", true);

		Fall() {
			super("weather", "Weather changer", Category.SKY, Cost.LOW, Risk.SAFE, true, "Snow and rain with wind, turbulence and landing. Moved by the graphics card, replaces the vanilla sheets.");
		}
	}

	public static final class Cover extends Module {
		final Setting.Choice when = choice("when", "When", 0, "When it snows", "Always");
		final Setting.Num height = num("height", "Height", 0.12, 0.03, 0.4, 0.01, "");
		final Setting.Num time = num("time", "Build-up time", 30, 0, 180, 10, "s");

		Cover() {
			super("snow_cover", "Snow layer", Category.SKY, Cost.LOW, Risk.SAFE, false, "Lays a drawn snow layer on the ground around you. Blocks stay as they are.");
		}
	}

	public static final class Fog extends Module {
		final Setting.Choice preset = choice("preset", "Preset", 1, "Clear", "Light haze", "Morning mist", "Dense", "Horror");

		Fog() {
			super("fog", "Fog changer", Category.SKY, Cost.NONE, Risk.INFO, false, "Changes the fog in air. Water, lava, blindness and darkness stay vanilla.");
		}
	}

	public static final class NoFog extends Module {
		final Setting.Bool air = bool("air", "In air and at the world edge", true), water = bool("water", "Under water", true), lava = bool("lava", "In lava", true);

		NoFog() {
			super("no_fog", "No fog", Category.SKY, Cost.NONE, Risk.INFO, true, "Clear view in air, under water and in lava. Blindness and darkness stay vanilla. Fog presets win over it in air.");
		}
	}

	/** Whether the fog of this place is taken away. Blindness and darkness are part of the game and always stay. */
	public static boolean clear(net.minecraft.client.Camera camera) {
		if (noFog == null || !noFog.on()) return false;
		if (camera.entity() instanceof net.minecraft.world.entity.LivingEntity e && (e.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS) || e.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS))) return false;
		return switch (camera.getFluidInCamera()) {
			case WATER -> noFog.water.v;
			case LAVA -> noFog.lava.v;
			case NONE, ATMOSPHERIC -> noFog.air.v && !(fog != null && fog.on());
			default -> false;
		};
	}

	public static void register() {
		fall = Modules.add(new Fall());
		cover = Modules.add(new Cover());
		fog = Modules.add(new Fog());
		noFog = Modules.add(new NoFog());
		WorldRenderEvents.BEFORE_ENTITIES.register(ctx -> dev.fgf.core.Safe.run("snow cover", Weather::drawCover));
		WorldRenderEvents.END_MAIN.register(ctx -> dev.fgf.core.Safe.run("weather", Weather::drawFall));
	}

	private static RenderPipeline drops(String name, int kind) {
		return RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET).withLocation(FgfClient.id("pipeline/" + name))
				.withVertexShader(FgfClient.id("core/flake")).withFragmentShader(FgfClient.id("core/flake")).withShaderDefine("KIND", kind)
				.withUniform("FgfWeather", UniformType.UNIFORM_BUFFER).withSampler("Heights").withBlend(BlendFunction.TRANSLUCENT)
				.withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST).withDepthWrite(false).withCull(false)
				.withVertexFormat(DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS).build();
	}

	/** This preset is a real bank of haze, drawn by Mist, and no veil over everything. */
	static boolean morning() {
		return fog != null && fog.on() && fog.preset.v == 2;
	}

	public static void fog(FogData data, float distance) {
		if (fog == null || !fog.on() || morning()) return;
		float start, end;
		switch (fog.preset.v) {
			case 0 -> {
				start = distance * 4;
				end = distance * 5;
			}
			case 1 -> {
				start = distance * 0.35f;
				end = distance * 1.4f;
			}
			case 3 -> {
				start = 0;
				end = Math.min(distance, 48);
			}
			default -> {
				start = 0;
				end = Math.min(distance, 22);
			}
		}
		data.environmentalStart = fog.preset.v == 0 ? Math.max(start, data.environmentalStart) : Math.min(start, data.environmentalStart);
		data.environmentalEnd = fog.preset.v == 0 ? Math.max(end, data.environmentalEnd) : Math.min(end, data.environmentalEnd);
	}

	/** Intensity 0..1 of the falling weather. */
	private static float intensity(ClientLevel level, float partial) {
		return fall.when.v == 1 ? 1 : level.getRainLevel(partial);
	}

	static boolean splashes() {
		return fall != null && fall.on() && fall.splash.v;
	}

	/** 0..1, how much it rains. Where it falls is said by the biome. */
	static float rain(ClientLevel level) {
		return noRain() || fall != null && fall.on() && fall.kind.v == 1 ? 0 : fall != null && fall.on() ? intensity(level, 1) : level.getRainLevel(1);
	}

	/** Vanilla sheets are skipped while ours fall. */
	public static boolean replacesVanilla() {
		return fall != null && fall.on();
	}

	/** Rain switched off: no splashes and no rain sound either. */
	public static boolean noRain() {
		return fall != null && fall.on() && !fall.showRain.v;
	}

	private static float skyLight(ClientLevel level) {
		return Math.max(0.86f, 1 - level.getSkyDarken() / 15f * 1.05f); // snow stays readable at night
	}

	/** Height, light and precipitation type around the camera, refreshed a few times per second. */
	private static void updateMap(ClientLevel level, Vec3 cam) {
		int cx = (int) Math.floor(cam.x), cz = (int) Math.floor(cam.z), cy = (int) Math.floor(cam.y);
		boolean moved = Math.abs(cx - mapX - MAP / 2) > 6 || Math.abs(cz - mapZ - MAP / 2) > 6 || Math.abs(cy - mapY - 128) > 60;
		if (heights == null) {
			heights = new Scene.Target("fgf weather map", MAP, MAP);
			pixels = new NativeImage(MAP, MAP, false);
			moved = true;
		}
		if (!moved && ++mapAge < 200 && level.getGameTime() % 40 != 0) return;
		if (!moved && lastMap == level.getGameTime() / 40) return;
		lastMap = level.getGameTime() / 40;
		mapAge = 0;
		mapX = cx - MAP / 2;
		mapY = cy - 128;
		mapZ = cz - MAP / 2;
		var pos = new BlockPos.MutableBlockPos();
		for (int z = 0; z < MAP; z++) for (int x = 0; x < MAP; x++) {
			int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING, mapX + x, mapZ + z);
			int type = fall.kind.v;
			pos.set(mapX + x, Math.max(h, cy), mapZ + z);
			int kind;
			if (type != 0) kind = type == 1 ? 255 : 128;
			else {
				Biome.Precipitation p = level.getBiome(pos).value().getPrecipitationAt(pos, level.getSeaLevel());
				kind = p == Biome.Precipitation.SNOW ? 255 : p == Biome.Precipitation.RAIN ? 128 : 0;
			}
			int sky = level.getBrightness(LightLayer.SKY, pos) * 17, block = level.getBrightness(LightLayer.BLOCK, pos) * 17;
			pixels.setPixelABGR(x, z, Math.clamp(h - mapY, 0, 255) | sky << 8 | block << 16 | kind << 24);
		}
		RenderSystem.getDevice().createCommandEncoder().writeToTexture(heights.texture, pixels);
	}

	private static long lastMap = -1;

	private static GpuBuffer uniforms(Vec3 cam, float size, float alpha, float light, float radius, float fallSpeed, float turbulence, float mx, float my, float mz, int color) {
		if (ubo == null) ubo = RenderSystem.getDevice().createBuffer(() -> "fgf weather", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UBO_SIZE);
		double box = radius * 2;
		float gust = 1 + 0.35f * (float) Math.sin(Scene.time() * 0.21);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			RenderSystem.getDevice().createCommandEncoder().writeToBuffer(ubo.slice(), Std140Builder.onStack(stack, UBO_SIZE)
					.putVec4((float) mod(cam.x, box), (float) mod(cam.y, box), (float) mod(cam.z, box), Scene.time())
					.putVec4(fall.wind.f(), fall.wind.f() * 0.45f * gust, fallSpeed, turbulence)
					.putVec4(size, alpha, light, radius)
					.putVec4(mx, my, mz, MAP)
					.putVec4((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, 1).get());
		}
		return ubo;
	}

	private static double mod(double a, double b) {
		double m = a % b;
		return m < 0 ? m + b : m;
	}

	private static void drawFall() {
		var mc = Minecraft.getInstance();
		if (fall == null || !fall.on() || mc.level == null || !mc.level.dimensionType().hasSkyLight() || Skies.shaderPack.getAsBoolean()) return;
		float power = intensity(mc.level, 1);
		if (power <= 0.01f) return;
		Vec3 cam = mc.gameRenderer.getMainCamera().position();
		updateMap(mc.level, cam);
		if (seeds == null) {
			try (ByteBufferBuilder mem = new ByteBufferBuilder(MAX * 4 * 12)) {
				BufferBuilder b = new BufferBuilder(mem, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
				Random r = new Random(5);
				for (int i = 0; i < MAX; i++) {
					float x = r.nextFloat(), y = r.nextFloat(), z = r.nextFloat();
					for (int k = 0; k < 4; k++) b.addVertex(x, y, z);
				}
				try (MeshData mesh = b.buildOrThrow()) {
					seeds = RenderSystem.getDevice().createBuffer(() -> "fgf drops", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
				}
			}
		}
		float light = skyLight(mc.level);
		int n = Math.max(200, (int) (MAX * fall.amount.f() / 100f * power)) * dev.fgf.perf.Adaptive.percent() / 100;
		float mx = (float) (mapX - cam.x), my = (float) (mapY - cam.y), mz = (float) (mapZ - cam.z), s = fall.speed.f();
		if (fall.snow.v) drops(DROPS[0], uniforms(cam, 0.055f * fall.size.f(), 0.95f, light, 17, 2.1f * s, fall.turbulence.f(), mx, my, mz, 0xF6F9FF), n);
		if (!fall.showRain.v) return;
		drops(DROPS[1], uniforms(cam, 0.45f, 0.62f, light, 17, 19f * fall.rain.f(), 0, mx, my, mz, 0xA9C2F2), n);
		if (fall.splash.v) drops(DROPS[2], uniforms(cam, 0, 0.85f, light, 17, 19f * fall.rain.f(), 0, mx, my, mz, 0xC6D8FF), n);
	}

	private static void drops(RenderPipeline pipe, GpuBuffer u, int count) {
		var target = Minecraft.getInstance().getMainRenderTarget();
		GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrix(), WHITE, ZERO, IDENTITY);
		var index = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
		GpuBuffer ib = index.getBuffer(count * 6);
		try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "fgf weather", target.getColorTextureView(), OptionalInt.empty(),
				target.getDepthTextureView(), OptionalDouble.empty())) {
			p.setPipeline(pipe);
			RenderSystem.bindDefaultUniforms(p);
			p.setUniform("DynamicTransforms", transforms);
			p.setUniform("FgfWeather", u);
			p.bindTexture("Heights", heights.view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			p.setVertexBuffer(0, pipe == COVER_PIPE ? coverMesh : seeds);
			p.setIndexBuffer(ib, index.type());
			p.drawIndexed(0, 0, count * 6, pipe == DROPS[2] ? 8 : 1); // a ring and seven droplets
		}
	}

	// ---- snow cover ----

	private static void drawCover() {
		var mc = Minecraft.getInstance();
		if (cover == null || !cover.on() || mc.level == null || !mc.level.dimensionType().hasSkyLight() || Skies.shaderPack.getAsBoolean()) {
			grown = 0;
			return;
		}
		Vec3 cam = mc.gameRenderer.getMainCamera().position();
		boolean snowing = cover.when.v == 1 || intensity(mc.level, 1) > 0.2f && (fall.kind.v == 1 || fall.kind.v == 0 && snowy(mc.level, mc.gameRenderer.getMainCamera().blockPosition()));
		float dt = Math.min(0.1f, mc.getDeltaTracker().getRealtimeDeltaTicks() / 20f), full = Math.max(0.2f, cover.time.f());
		grown = Math.clamp(grown + (snowing ? dt / full : -dt / 20f), 0, 1);
		if (grown <= 0.01f) return;
		int cx = (int) Math.floor(cam.x), cz = (int) Math.floor(cam.z);
		if (Math.abs(cx - coverX) > 3 || Math.abs(cz - coverZ) > 3 || mc.level.getGameTime() / 100 != coverAge) { // the rebuild costs a frame, so rarely
			coverAge = (int) (mc.level.getGameTime() / 100);
			buildCover(mc.level, cx, (int) Math.floor(cam.y), cz);
		}
		if (coverIndices == 0) return;
		if (heights == null) updateMap(mc.level, cam);
		drops(COVER_PIPE, uniforms(cam, 1, grown, Math.clamp(1 - mc.level.getSkyDarken() / 11f, 0, 1), 16, 1, 0, // box 32: the grain pattern repeats with it
				(float) (coverX - cam.x), (float) (coverY - cam.y), (float) (coverZ - cam.z), 0xF4F8FF), coverIndices / 6);
	}

	private static boolean snowy(ClientLevel level, BlockPos at) {
		return level.getBiome(at).value().getPrecipitationAt(at, level.getSeaLevel()) == Biome.Precipitation.SNOW;
	}

	/** One low box per covered column: top and the sides that are visible. */
	private static void buildCover(ClientLevel level, int cx, int cy, int cz) {
		coverX = cx;
		coverY = cy;
		coverZ = cz;
		int w = 2 * COVER + 3;
		int[] top = new int[w * w];
		var pos = new BlockPos.MutableBlockPos();
		for (int z = 0; z < w; z++) for (int x = 0; x < w; x++) {
			int bx = cx - COVER - 1 + x, bz = cz - COVER - 1 + z, h = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz);
			pos.set(bx, h - 1, bz);
			BlockState s = level.getBlockState(pos);
			// real snow lies here: a second, drawn layer inside it looks broken
			boolean ok = Math.abs(h - cy) < 40 && s.getFluidState().isEmpty() && !level.getBlockState(pos.above()).is(net.minecraft.world.level.block.Blocks.SNOW)
					&& !s.is(net.minecraft.world.level.block.Blocks.SNOW) && (s.getBlock() instanceof LeavesBlock || s.isFaceSturdy(level, pos, Direction.UP));
			top[z * w + x] = ok ? h - cy : Integer.MIN_VALUE;
		}
		float hgt = cover.height.f();
		try (ByteBufferBuilder mem = new ByteBufferBuilder(w * w * 4 * 16 * 2)) {
			BufferBuilder b = new BufferBuilder(mem, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
			int quads = 0;
			for (int z = 1; z < w - 1; z++) for (int x = 1; x < w - 1; x++) {
				int h = top[z * w + x];
				if (h == Integer.MIN_VALUE) continue;
				float rx = x - COVER - 1, rz = z - COVER - 1, d = (float) Math.sqrt(rx * rx + rz * rz) / COVER;
				if (d > 1) continue;
				int fade = (int) (255 * Math.clamp((1 - d) * 3.2f, 0, 1));
				pos.set(cx + (int) rx, h + cy, cz + (int) rz);
				int sky = level.getBrightness(LightLayer.SKY, pos) * 17, block = level.getBrightness(LightLayer.BLOCK, pos) * 17;
				int up = net.minecraft.util.ARGB.color(fade, sky, block, 255);
				float[] y = new float[4];
				for (int c = 0; c < 4; c++) { // shared corner heights give soft drifts
					int ox = c == 0 || c == 1 ? -1 : 1, oz = c == 0 || c == 3 ? -1 : 1;
					boolean edge = top[z * w + x + ox] != h || top[(z + oz) * w + x] != h || top[(z + oz) * w + x + ox] != h;
					double wx = cx + rx + (ox > 0 ? 1 : 0), wz = cz + rz + (oz > 0 ? 1 : 0);
					float n = 0.72f + 0.28f * (float) (Math.sin(wx * 0.9 + wz * 0.35) * Math.cos(wz * 0.7 - wx * 0.2));
					y[c] = h + hgt * n * (edge ? 0.45f : 1);
				}
				b.addVertex(rx, y[0], rz).setColor(up);
				b.addVertex(rx, y[1], rz + 1).setColor(up);
				b.addVertex(rx + 1, y[2], rz + 1).setColor(up);
				b.addVertex(rx + 1, y[3], rz).setColor(up);
				quads++;
				quads += side(b, top[z * w + x - 1] < h, rx, rz, y[0], rx, rz + 1, y[1], h, sky, block, fade);
				quads += side(b, top[z * w + x + 1] < h, rx + 1, rz + 1, y[2], rx + 1, rz, y[3], h, sky, block, fade);
				quads += side(b, top[(z - 1) * w + x] < h, rx + 1, rz, y[3], rx, rz, y[0], h, sky, block, fade);
				quads += side(b, top[(z + 1) * w + x] < h, rx, rz + 1, y[1], rx + 1, rz + 1, y[2], h, sky, block, fade);
			}
			if (coverMesh != null) coverMesh.close();
			coverMesh = null;
			coverIndices = quads * 6;
			if (quads > 0) try (MeshData mesh = b.buildOrThrow()) {
				coverMesh = RenderSystem.getDevice().createBuffer(() -> "fgf snow cover", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
			}
		}
	}

	private static int side(BufferBuilder b, boolean visible, float x0, float z0, float y0, float x1, float z1, float y1, int h, int sky, int block, int fade) {
		if (!visible) return 0;
		int c = net.minecraft.util.ARGB.color(fade, sky, block, 205);
		b.addVertex(x0, y0, z0).setColor(c);
		b.addVertex(x0, h, z0).setColor(c);
		b.addVertex(x1, h, z1).setColor(c);
		b.addVertex(x1, y1, z1).setColor(c);
		return 1;
	}

	public static int compileAll() {
		int bad = 0;
		for (RenderPipeline p : DROPS) if (!RenderSystem.getDevice().precompilePipeline(p).isValid()) bad++;
		return RenderSystem.getDevice().precompilePipeline(COVER_PIPE).isValid() ? bad : bad + 1;
	}
}
