package dev.fgf.social;

import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

/**
 * Reports kills for the level. The client only says "I killed something"; the relay checks the limits (progress.js) and keeps the score.
 * Hostile mobs give a little, players more, animals nothing. A kill counts if the thing you hit last dies within five seconds.
 */
public final class Gameplay {
	private static LivingEntity victim;
	private static int waiting;

	private Gameplay() {
	}

	public static void register() {
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide() && player == Minecraft.getInstance().player && entity instanceof LivingEntity l && l != player) {
				victim = l;
				waiting = 100;
			}
			return InteractionResult.PASS;
		});
	}

	/** XP for a thing that died. */
	static int worth(LivingEntity e) {
		return e instanceof Player ? 10 : e instanceof Enemy ? 3 : 0;
	}

	public static void tick() {
		var v = victim;
		if (v == null) return;
		if (v.isDeadOrDying() || v.isRemoved() && v.getHealth() <= 0) {
			victim = null;
			int xp = worth(v);
			if (xp > 0) Quests.kill();
			if (xp > 0 && Relay.connected()) {
				Relay.module.send("XP", "kill", xp);
				Progress.refreshSoon();
			}
		} else if (--waiting <= 0) victim = null;
	}
}
