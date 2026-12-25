package dev.fgf.view;

import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.look.Wear;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.ClientMannequin;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.component.ResolvableProfile;

/** A doll that exists only in this client. It takes hits but never fights back, and clicks on it stay on this PC. */
public final class Puppet extends Module {
	private static final int ID = -7_734_211;
	private final Setting.Bool look = bool("look", "Looks at me", true), sneak = bool("sneak", "Sneaks", false), name = bool("name", "Name above the head", true);
	private final Setting.Num knock = num("power", "Knockback (0 = stands still)", 25, 0, 150, 5, "%");
	private ClientMannequin doll;
	private double vx, vy, vz, floor;

	public Puppet() {
		super("puppet", "Test puppet", Category.COSMETICS, Cost.NONE, Risk.SAFE, false, "Puts a doll with your skin in front of you, to look at outfit, emotes and effects. Other players and the server do not see it.");
		group("Outfit");
		Wear.puppet = ID;
		// after everybody else, so the hit effects of the client see the hit too. FAIL keeps it on this PC, no packet goes out
		var late = dev.fgf.FgfClient.id("puppet");
		AttackEntityCallback.EVENT.addPhaseOrdering(net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE, late);
		AttackEntityCallback.EVENT.register(late, (p, l, hand, e, hit) -> {
			if (e != doll) return InteractionResult.PASS;
			if (l.isClientSide() && p == Minecraft.getInstance().player) hit(p);
			return InteractionResult.FAIL;
		});
		UseEntityCallback.EVENT.register((p, l, hand, e, hit) -> e == doll ? InteractionResult.FAIL : InteractionResult.PASS);
	}

	/** Like a hit on a player: red flash, sound, sparks, a step back. Nothing is counted and nobody is told. */
	private void hit(net.minecraft.world.entity.player.Player p) {
		float power = p.getAttackStrengthScale(0.5f);
		boolean strong = power > 0.9f, crit = strong && p.fallDistance > 0 && !p.onGround() && !p.onClimbable() && !p.isInWater() && !p.isSprinting();
		p.resetAttackStrengthTicker();
		if (doll.hurtTime > doll.hurtDuration / 2) return; // the same short protection a player has
		doll.animateHurt(0);
		doll.hurtTime = doll.hurtDuration = 10;
		var l = p.level();
		var kind = net.minecraft.sounds.SoundSource.PLAYERS;
		l.playLocalSound(doll.getX(), doll.getY(), doll.getZ(), net.minecraft.sounds.SoundEvents.PLAYER_HURT, kind, 1, 0.95f + 0.1f * l.random.nextFloat(), false);
		l.playLocalSound(p.getX(), p.getY(), p.getZ(), crit ? net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_CRIT : !strong ? net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_WEAK : p.isSprinting() ? net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_KNOCKBACK : net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_STRONG, kind, 1, 1, false);
		if (crit) Minecraft.getInstance().particleEngine.createTrackingEmitter(doll, net.minecraft.core.particles.ParticleTypes.CRIT);
		if (knock.v <= 0) return;
		double much = knock.v / 100;
		double yaw = Math.toRadians(p.getYRot()), k = p.isSprinting() && strong ? 0.75 * much : 0.4 * much;
		vx = vx / 2 - Math.sin(yaw) * k;
		vz = vz / 2 + Math.cos(yaw) * k;
		vy = Math.min(0.4, vy / 2 + 0.4 * Math.min(1, much));
	}

	/** The world stops it, it cannot be pushed through walls. */
	private void slide() {
		if (vx * vx + vz * vz + vy * vy < 1e-5 && doll.onGround()) return;
		doll.setDeltaMovement(vx, vy, vz);
		doll.move(net.minecraft.world.entity.MoverType.SELF, doll.getDeltaMovement());
		if (doll.horizontalCollision) vx = vz = 0;
		boolean down = doll.onGround();
		vx *= down ? 0.546 : 0.91;
		vz *= down ? 0.546 : 0.91;
		vy = down ? 0 : (vy - 0.08) * 0.98;
		doll.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
		if (doll.getY() < floor - 24) doll.setPos(doll.getX(), floor, doll.getZ());
	}

	@Override
	public void tick() {
		var mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) return;
		if (doll == null || doll.level() != mc.level || doll.isRemoved()) {
			doll = new ClientMannequin(mc.level, mc.playerSkinRenderCache());
			doll.setId(ID);
			((dev.fgf.mixin.MannequinInvoker) doll).fgf$hideDescription(true);
			doll.setComponent(DataComponents.PROFILE, ResolvableProfile.createResolved(mc.getGameProfile()));
			var front = mc.player.position().add(net.minecraft.world.phys.Vec3.directionFromRotation(0, mc.player.getYRot()).scale(3));
			doll.snapTo(front.x, mc.player.getY(), front.z, mc.player.getYRot() + 180, 0);
			mc.level.addEntity(doll);
			vx = vy = vz = 0;
			floor = doll.getY();
		}
		slide();
		doll.setCustomName(Component.literal("Atomic"));
		doll.setCustomNameVisible(name.v);
		doll.setPose(sneak.v ? net.minecraft.world.entity.Pose.CROUCHING : net.minecraft.world.entity.Pose.STANDING);
		if (!look.v) return;
		var to = mc.player.getEyePosition().subtract(doll.getEyePosition());
		float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z)), pitch = (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance()));
		doll.setYRot(yaw);
		doll.setYHeadRot(yaw);
		doll.setYBodyRot(yaw);
		doll.setXRot(pitch);
	}

	@Override
	protected void onToggle(boolean on) {
		var mc = Minecraft.getInstance();
		if (!on && doll != null && mc.level != null && doll.level() == mc.level) mc.level.removeEntity(ID, Entity.RemovalReason.DISCARDED);
		doll = null;
	}
}
