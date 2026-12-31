package dev.fgf.cars;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.phys.AABB;

/** The blocks under and around a car. */
final class Road implements Car.Ground {
	/** What the tyres roll on, names as in the sound files. */
	enum Kind {
		STONE(1, true), EARTH(0.66f, false), GRASS(0.60f, false), SAND(0.50f, false), GRAVEL(0.62f, false), SNOW(0.34f, false), ICE(0.13f, true), WOOD(0.88f, true), GLASS(0.80f, true), METAL(0.82f, true), WATER(0.35f, false);

		final float grip;
		final boolean hard;

		Kind(float grip, boolean hard) {
			this.grip = grip;
			this.hard = hard;
		}
	}

	/** Breaks a block in the own world. False: not allowed, or it holds. */
	interface Hammer {
		boolean hit(BlockPos at, float speed);
	}

	Hammer hammer = (at, speed) -> false;
	ClientLevel level;
	float climb = 1.05f;
	Kind kind = Kind.STONE;
	private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();

	@Override
	public double top(double x, double y, double z, double up) {
		int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
		double fx = x - bx, fz = z - bz, best = y - 4;
		for (int by = (int) Math.floor(y + up); by >= Math.floor(y) - 4; by--) {
			var shape = level.getBlockState(at.set(bx, by, bz)).getCollisionShape(level, at);
			if (shape.isEmpty()) continue;
			for (AABB b : shape.toAabbs())
				if (fx >= b.minX && fx <= b.maxX && fz >= b.minZ && fz <= b.maxZ && by + b.maxY <= y + up + 1e-6) best = Math.max(best, by + b.maxY);
			if (best > y - 4) return best;
		}
		return best;
	}

	@Override
	public boolean wall(double x, double y, double z) {
		int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
		double fx = x - bx, fz = z - bz;
		for (int by = (int) Math.floor(y); by <= Math.floor(y + 1.15); by++) {
			var shape = level.getBlockState(at.set(bx, by, bz)).getCollisionShape(level, at);
			if (shape.isEmpty()) continue;
			for (AABB b : shape.toAabbs())
				if (fx >= b.minX && fx <= b.maxX && fz >= b.minZ && fz <= b.maxZ && by + b.maxY > y + climb + 0.02 && by + b.minY < y + 1.15) return true;
		}
		return false;
	}

	@Override
	public boolean smash(double x, double y, double z, float speed) {
		boolean any = false;
		for (int by = (int) Math.floor(y + 0.05); by <= Math.floor(y + 1.15); by++) any |= hammer.hit(new BlockPos((int) Math.floor(x), by, (int) Math.floor(z)), speed);
		return any;
	}

	@Override
	public float grip(double x, double y, double z) {
		var s = level.getBlockState(at.set(Math.floor(x), Math.floor(y - 0.05), Math.floor(z)));
		var sound = s.getSoundType();
		if (!level.getFluidState(BlockPos.containing(x, y + 0.2, z)).isEmpty()) kind = Kind.WATER;
		else if (s.getBlock().getFriction() > 0.9f) kind = Kind.ICE;
		else if (s.is(BlockTags.SNOW) || sound == SoundType.SNOW || sound == SoundType.POWDER_SNOW) kind = Kind.SNOW;
		else if (s.is(BlockTags.SAND)) kind = Kind.SAND;
		else if (sound == SoundType.GRASS) kind = Kind.GRASS;
		else if (s.is(BlockTags.DIRT) || sound == SoundType.ROOTED_DIRT || sound == SoundType.MUD) kind = Kind.EARTH;
		else if (sound == SoundType.GRAVEL) kind = Kind.GRAVEL;
		else if (sound == SoundType.WOOD || s.is(BlockTags.PLANKS)) kind = Kind.WOOD;
		else if (sound == SoundType.GLASS) kind = Kind.GLASS;
		else if (sound == SoundType.METAL || sound == SoundType.IRON || sound == SoundType.COPPER || sound == SoundType.NETHERITE_BLOCK) kind = Kind.METAL;
		else kind = Kind.STONE;
		return kind.grip * (level.isRainingAt(BlockPos.containing(x, y + 1.4, z)) ? 0.78f : 1);
	}
}
