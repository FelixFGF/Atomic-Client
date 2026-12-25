package dev.fgf.view;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * Water you can look through. Water is an animated texture: the game copies its frames into the block atlas every few ticks,
 * so it is enough to write thinner frames. Works at once, without loading the textures again, also with Sodium.
 * shortcut: a resource pack with still water (no animation) stays as it is.
 */
public final class ClearWater extends Module {
	public static ClearWater module;
	public final Setting.Num see = num("see", "See-through", 40, 10, 60, 5, "%");

	private final Setting.Num light = num("under_light", "Light under water", 50, 0, 100, 5, "%"), sight = num("under_sight", "Sight under water", 40, 0, 100, 5, "%");

	/** The loaded water textures and how much was taken out of each. */
	private static final class Water {
		NativeImage[] mips;
		Int2ObjectMap<GpuTextureView> frames;
		int width, height, out;
	}

	private static final Map<Identifier, Water> WATER = new HashMap<>();

	public ClearWater() {
		super("clear_water", "Clear water", Category.SKY, Cost.NONE, Risk.INFO, false, "See through the water surface, and light and far sight under water.");
		module = this;
	}

	@Override
	public void tick() {
		apply(see.i());
	}

	@Override
	protected void onToggle(boolean on) {
		apply(on ? see.i() : 0);
	}

	private static boolean under(net.minecraft.client.Camera camera) {
		return module != null && module.on() && camera.getFluidInCamera() == net.minecraft.world.level.material.FogType.WATER;
	}

	/** How bright it is under water, the same way night vision does it. */
	public static float light(float vanilla) {
		return under(net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera()) ? Math.max(vanilla, module.light.f() / 100) : vanilla;
	}

	public static void color(net.minecraft.client.Camera camera, org.joml.Vector4f fog) {
		if (!under(camera)) return;
		float k = 1 + module.light.f() / 100 * 1.5f;
		fog.set(Math.min(1, fog.x * k), Math.min(1, fog.y * k), Math.min(1, fog.z * k), fog.w);
	}

	public static void sight(net.minecraft.client.Camera camera, net.minecraft.client.renderer.fog.FogData data) {
		if (!under(camera)) return;
		float more = module.sight.f() / 100;
		data.environmentalStart += more * 48;
		data.environmentalEnd += more * 256;
	}

	/** Called whenever the game builds the animation of a sprite, so after every loading of the textures. */
	public static void loaded(Identifier name, NativeImage[] mips, Int2ObjectMap<GpuTextureView> frames, int width, int height) {
		if (!name.getNamespace().equals("minecraft") || !name.getPath().equals("block/water_still") && !name.getPath().equals("block/water_flow")) return;
		Water w = new Water();
		w.mips = mips;
		w.frames = frames;
		w.width = width;
		w.height = height;
		WATER.put(name, w);
	}

	private static void apply(int out) {
		for (Water w : WATER.values()) {
			if (w.out == out) continue;
			w.out = out;
			for (var frame : w.frames.int2ObjectEntrySet()) write(w, frame.getIntKey(), frame.getValue(), out);
		}
	}

	private static void write(Water w, int frame, GpuTextureView view, int out) {
		var texture = view.texture();
		if (texture.isClosed()) return;
		int inRow = w.mips[0].getWidth() / w.width;
		for (int m = 0; m < Math.min(w.mips.length, texture.getMipLevels()); m++) {
			int width = w.width >> m, height = w.height >> m, left = frame % inRow * width, top = frame / inRow * height;
			try (NativeImage part = new NativeImage(width, height, false)) {
				for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
					int c = w.mips[m].getPixel(left + x, top + y), a = (c >>> 24) * (100 - out) / 100;
					part.setPixel(x, y, c & 0xFFFFFF | a << 24);
				}
				RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, part, m, 0, 0, 0, width, height, 0, 0);
			}
		}
	}
}
