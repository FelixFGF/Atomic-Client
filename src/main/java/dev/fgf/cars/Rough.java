package dev.fgf.cars;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** What a car does to the world of the host: weak blocks burst, mobs fly. Only where this PC is the server. */
public final class Rough {
	/** Below this speed a car pushes instead of hitting. */
	static final float SLOW = 2.5f;
	private static final RenderStateDataKey<Turn> TURN = RenderStateDataKey.create(() -> "atomic-client:hit");
	private static final Map<Integer, Integer> HIT = new HashMap<>(); // mob, ticks until it can be hit again
	private static final Map<Integer, Hit> SEEN = new HashMap<>();

	private Rough() {
	}

	/** How fast a car has to be to go through this block, in blocks a second. Containers and anything solid hold. */
	static float needed(BlockState s, float hardness) {
		if (hardness < 0 || s.hasBlockEntity()) return Float.MAX_VALUE;
		if (s.is(BlockTags.LEAVES) || s.is(BlockTags.IMPERMEABLE) || s.is(BlockTags.WOOL) || s.is(BlockTags.SNOW) || s.is(BlockTags.CROPS) || s.is(Blocks.GLASS_PANE)) return 4;
		if (s.is(BlockTags.WOODEN_FENCES) || s.is(BlockTags.FENCE_GATES) || s.is(BlockTags.WOODEN_DOORS) || s.is(BlockTags.WOODEN_TRAPDOORS)) return 9;
		if (s.is(BlockTags.PLANKS) || s.is(BlockTags.WOODEN_SLABS) || s.is(BlockTags.WOODEN_STAIRS)) return 16;
		return hardness <= 0.35f ? 5 : hardness <= 1 && !s.is(BlockTags.MINEABLE_WITH_PICKAXE) && !s.is(BlockTags.MINEABLE_WITH_SHOVEL) ? 8 : Float.MAX_VALUE;
	}

	/** One block in the way of the own car. It is gone at once here, the server drops it a moment later. */
	static boolean block(BlockPos at, float speed) {
		var mc = Minecraft.getInstance();
		var server = mc.getSingleplayerServer();
		ClientLevel level = mc.level;
		if (server == null || level == null || mc.player == null || !mc.player.mayBuild()) return false;
		BlockState s = level.getBlockState(at);
		if (s.isAir() || s.getCollisionShape(level, at).isEmpty() || speed < needed(s, s.getDestroySpeed(level, at))) return false;
		UUID id = mc.player.getUUID();
		var where = level.dimension();
		level.setBlock(at, Blocks.AIR.defaultBlockState(), 0);
		server.execute(() -> {
			var world = server.getLevel(where);
			ServerPlayer who = server.getPlayerList().getPlayer(id);
			if (world == null || who == null) return;
			if (world.mayInteract(who, at)) world.destroyBlock(at, true, who, 512);
			else world.sendBlockUpdated(at, world.getBlockState(at), world.getBlockState(at), 3); // shows the block again
		});
		return true;
	}

	static void tick() {
		HIT.replaceAll((k, v) -> v - 1);
		HIT.values().removeIf(v -> v <= 0);
		if (!SEEN.isEmpty()) SEEN.values().removeIf(h -> System.currentTimeMillis() - h.born > 8000);
	}

	/**
	 * Mobs in front of, under or beside a moving car: small ones and those that lie on the road are pressed flat, others fly, the light ones far.
	 * Everybody sees it, only the PC of the host does the damage. Returns about how many kilograms were hit in this tick.
	 */
	static float mobs(Car c, UUID driver) {
		var mc = Minecraft.getInstance();
		var server = mc.getSingleplayerServer();
		float speed = c.speed(), all = 0;
		if (speed < SLOW) return 0;
		double far = c.spec.nose() + 1;
		for (LivingEntity e : mc.level.getEntitiesOfClass(LivingEntity.class, new AABB(c.x - far, c.y - 0.3, c.z - far, c.x + far, c.y + c.spec.height() * 0.8, c.z + far))) {
			if (e instanceof Player || e instanceof ArmorStand || HIT.containsKey(e.getId())) continue;
			Hit before = SEEN.get(e.getId());
			if (!e.isAlive() && (before == null || before.flat || !e.onGround())) continue;
			double r = Math.toRadians(c.yaw), dx = e.getX() - c.x, dz = e.getZ() - c.z, half = e.getBbWidth() / 2;
			double ahead = -Math.sin(r) * dx + Math.cos(r) * dz, right = -Math.cos(r) * dx - Math.sin(r) * dz;
			if (Math.abs(right) > c.spec.halfWidth() + half || ahead > c.spec.nose() + half + speed * 0.05 || ahead < -c.spec.tail() - half) continue;
			if (dx * c.vx + dz * c.vz < -0.3 * speed) continue; // the car already leaves it behind
			if (e.onGround() && e.getY() > c.y + (c.spec.van() ? 0.3 : 0.5)) continue; // stands on the car or in it
			int id = e.getId();
			float size = e.getBbWidth() * e.getBbWidth() * e.getBbHeight();
			boolean flat = speed > 4 && (e.getBbHeight() < 0.85f || !e.isAlive());
			HIT.put(id, 10);
			SEEN.put(id, new Hit(System.currentTimeMillis(), flat, (float) (Math.random() * 2 - 1), Math.min(1100, speed * 38) / (0.6f + size)));
			all += flat ? size * 60 : size * 450;
			if (server == null) continue;
			float hurt = damage(speed, flat), light = 1.25f / (1 + size * 0.35f);
			double side = Math.signum(right) * speed * 0.2 / 20, up = Math.min(1.05, 0.16 + speed * 0.021) * light, on = Math.min(1.15, light) / 20;
			double wx = c.vx * on - Math.cos(r) * side, wz = c.vz * on - Math.sin(r) * side;
			var where = mc.level.dimension();
			server.execute(() -> {
				var world = server.getLevel(where);
				if (world == null || !(world.getEntity(id) instanceof LivingEntity mob)) return;
				ServerPlayer by = server.getPlayerList().getPlayer(driver);
				if (mob.isAlive()) {
					mob.hurtServer(world, by == null ? world.damageSources().generic() : world.damageSources().playerAttack(by), hurt);
					if (mob.isDeadOrDying()) mob.deathTime = flat ? -40 : -30; // stays to be seen for a moment
				}
				if (flat) {
					mob.setDeltaMovement(0, 0, 0);
					world.playSound(null, mob.blockPosition(), SoundEvents.SLIME_BLOCK_BREAK, SoundSource.NEUTRAL, 0.9f, 0.7f);
				} else {
					mob.setDeltaMovement(wx, up, wz);
					mob.setOnGround(false);
				}
				mob.hurtMarked = true;
			});
		}
		return all;
	}

	/** Half hearts. A cow has 10: it lives at 36 km/h and does not at 45. */
	static float damage(float speed, boolean flat) {
		float fast = Math.max(0, speed - SLOW * 0.8f);
		return Math.min(80, fast * fast * 0.11f * (flat ? 5 : 1));
	}

	/** One that was hit: when, how it turns in the air. */
	record Hit(long born, boolean flat, float lean, float spin) {
	}

	private record Turn(boolean flat, float angle, float lean) {
	}

	/** Takes over from the mob what the picture needs. */
	public static void look(LivingEntity e, LivingEntityRenderState s, float partial) {
		Hit h = SEEN.isEmpty() ? null : SEEN.get(e.getId());
		float age = h == null ? 0 : (System.currentTimeMillis() - h.born) / 1000f;
		if (h == null || age > 6 || h.flat && e.isAlive() && age > 1.5f || !h.flat && age > 0.2f && e.onGround()) {
			if (h != null && e.isAlive()) SEEN.remove(e.getId());
			s.setData(TURN, null);
			return;
		}
		s.setData(TURN, new Turn(h.flat, age * h.spin, h.lean));
		s.deathTime = 0; // it does not tip over on top of that
	}

	public static void turn(LivingEntityRenderState s, PoseStack pose) {
		Turn t = s.getData(TURN);
		if (t == null) return;
		if (t.flat) {
			pose.scale(1.35f, 0.06f, 1.35f);
			return;
		}
		pose.translate(0, s.boundingBoxHeight / 2, 0);
		pose.mulPose(Axis.of(new Vector3f(1, 0.25f * t.lean, t.lean).normalize()).rotationDegrees(t.angle));
		pose.translate(0, -s.boundingBoxHeight / 2, 0);
	}
}
