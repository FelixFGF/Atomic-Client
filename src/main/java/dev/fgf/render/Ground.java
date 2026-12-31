package dev.fgf.render;

import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.IdentityHashMap;
import java.util.Map;

/** Small map of what the ground around the player is made of, so the reflections know ice from grass. Reads only blocks the client has anyway. */
final class Ground {
	static final int SIZE = 128, ROUGH = 1, PLAIN = 2, POLISHED = 3, ICE = 4, WATER = 5;
	private static final int ROWS = 8; // per tick, the whole map is new every 0.8 s
	private static final Map<Block, Integer> KINDS = new IdentityHashMap<>();
	private static DynamicTexture texture;
	private static ClientLevel level;
	private static int row, left;
	private static long done = -1;

	private Ground() {
	}

	static int kind(BlockState s) {
		if (s.getFluidState().is(FluidTags.WATER)) return WATER;
		return KINDS.computeIfAbsent(s.getBlock(), b -> {
			String id = BuiltInRegistries.BLOCK.getKey(b).getPath();
			SoundType sound = s.getSoundType();
			if (s.is(BlockTags.ICE) || id.endsWith("glass") || sound == SoundType.GLASS) return ICE;
			if (sound == SoundType.METAL || sound == SoundType.COPPER || sound == SoundType.AMETHYST || sound == SoundType.NETHERITE_BLOCK || id.contains("polished") || id.contains("smooth") || id.contains("quartz") || id.contains("tiles")
					|| id.contains("glazed") || id.contains("prismarine") || id.endsWith("concrete") || id.contains("obsidian") || id.endsWith("_block") && (id.startsWith("diamond") || id.startsWith("emerald") || id.startsWith("lapis"))) return POLISHED;
			if (sound == SoundType.GRASS || sound == SoundType.GRAVEL || sound == SoundType.SAND || sound == SoundType.SNOW || sound == SoundType.WOOL || sound == SoundType.ROOTED_DIRT || sound == SoundType.MOSS || s.is(BlockTags.DIRT)) return ROUGH;
			return PLAIN;
		});
	}

	static void tick() {
		var mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) return;
		if (texture != null && level == mc.level && done == mc.level.getGameTime()) return; // more than one effect asks for it
		done = mc.level.getGameTime();
		if (texture == null) texture = new DynamicTexture("fgf ground", SIZE, SIZE, true);
		if (level != mc.level) {
			level = mc.level;
			left = SIZE;
			scan(SIZE);
			return;
		}
		scan(left); // at a low frame rate some rows are still waiting
		left = ROWS;
	}

	/** One row in every frame: all rows of a tick in one frame were a small stop, 20 times a second. */
	static void frame() {
		if (left > 0 && level == Minecraft.getInstance().level) scan(1);
	}

	private static void scan(int rows) {
		var mc = Minecraft.getInstance();
		if (rows == 0 || mc.player == null) return;
		left -= rows;
		var px = texture.getPixels();
		var at = new BlockPos.MutableBlockPos();
		int cx = mc.player.getBlockX(), cy = mc.player.getBlockY(), cz = mc.player.getBlockZ();
		for (int r = 0; r < rows; r++) {
			row = (row + 1) % SIZE;
			int z = cz - SIZE / 2 + Math.floorMod(row - (cz - SIZE / 2), SIZE);
			for (int i = 0; i < SIZE; i++) {
				int x = cx - SIZE / 2 + i, kind = 0, height = 0;
				boolean free = false;
				for (int y = cy + 4; y >= cy - 20; y--) {
					BlockState s = level.getBlockState(at.set(x, y, z));
					boolean solid = !s.isAir() && (!s.getFluidState().isEmpty() || s.canOcclude() || kind(s) == ICE);
					if (solid && free) {
						kind = kind(s);
						height = y & 255;
						break;
					}
					free = !solid;
				}
				// blue: rain falls on this column. A desert stays dry while it rains next door.
				at.set(x, kind == 0 ? cy : (cy + (byte) (height - cy)), z);
				int rains = level.getBiome(at).value().getPrecipitationAt(at, level.getSeaLevel()) == net.minecraft.world.level.biome.Biome.Precipitation.RAIN ? 255 : 0;
				// alpha: how much of the sky is seen from there, a floor under a roof mirrors no stars
				int open = kind == 0 ? 15 : level.getBrightness(net.minecraft.world.level.LightLayer.SKY, at.above());
				px.setPixel(Math.floorMod(x, SIZE), Math.floorMod(z, SIZE), open * 17 << 24 | kind * 40 << 16 | height << 8 | rains);
			}
		}
		if (left == 0) texture.upload();
	}

	static GpuTextureView view() {
		return texture == null ? null : texture.getTextureView();
	}
}
