package dev.fgf.media;

import dev.fgf.media.ClipRules.Kind;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Notices what happens in the game and tells the clips: kills, death, close escape, totem, round won, advancement, rare finds, bosses, journey levels. Costs nothing while no automatic clip is switched on. */
public final class ClipEvents {
	private static final Set<Item> RARE = Set.of(Items.ANCIENT_DEBRIS, Items.NETHERITE_SCRAP, Items.ELYTRA, Items.NETHER_STAR, Items.ENCHANTED_GOLDEN_APPLE, Items.DRAGON_EGG,
			Items.HEART_OF_THE_SEA, Items.TRIDENT, Items.SHULKER_SHELL, Items.BEACON, Items.MACE);
	/** Texts of a won round: titles and messages of the game itself, never what players write. */
	private static final Pattern WON = Pattern.compile("\\b(victory|you (have )?won|you win|winner|has won the game|wins the game|du hast gewonnen|du gewinnst|sieg)\\b");
	private static final ClipRules.Streak ROW = new ClipRules.Streak(8);
	private static LivingEntity victim;
	private static int waiting, tick;
	private static boolean dead, low, fired;
	private static double lowAt;
	private static Object lastAdvancement;
	private static net.minecraft.client.multiplayer.ClientLevel level;
	private static final Map<Item, Integer> HAVE = new HashMap<>();
	private static final Set<Integer> BOSSES = new HashSet<>();

	private ClipEvents() {
	}

	private static double now() {
		return System.nanoTime() / 1e9;
	}

	public static void register() {
		AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
			if (world.isClientSide() && player == Minecraft.getInstance().player && entity instanceof LivingEntity l && l != player) {
				victim = l;
				waiting = 100;
			}
			return InteractionResult.PASS;
		});
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> text(message.getString()));
	}

	/** The totem of the player popped (from the particle hook). */
	public static void totem() {
		Clips.event(Kind.TOTEM, "", 1, now());
	}

	/** Text of a title or a message of the game. */
	public static void text(String s) {
		if (s != null && WON.matcher(s.toLowerCase(Locale.ROOT)).find()) Clips.event(Kind.WIN, "", 1, now());
	}

	/** A new advancement toast, once per advancement. */
	public static void advancement(Object id, String title) {
		if (id == lastAdvancement) return;
		lastAdvancement = id;
		Clips.event(Kind.ADVANCEMENT, title, 1, now());
	}

	/** The level of the Atomic Journey went up. It is read every few minutes, so the clip shows the message more than the cause. */
	public static void journey(int levelNow) {
		Clips.event(Kind.JOURNEY, "level " + levelNow, 1, now());
	}

	static void tick(Minecraft mc, Clips c) {
		if (c.anyAuto() && mc.player != null && mc.level != null) {
			double t = now();
			var p = mc.player;
			if (victim != null) {
				if (victim.isDeadOrDying() || victim.isRemoved() && victim.getHealth() <= 0) {
					if (victim instanceof Player || victim instanceof Enemy) {
						int n = ROW.add(t);
						Clips.event(Kind.KILL, victim.getName().getString(), 1, t);
						if (n >= 2) Clips.event(Kind.MULTI, "", n, ROW.first());
					}
					victim = null;
				} else if (--waiting <= 0) victim = null;
			}
			if (p.isDeadOrDying() != dead) {
				dead = p.isDeadOrDying();
				if (dead) Clips.event(Kind.DEATH, "", 1, t);
			}
			float hp = p.getHealth();
			if (!low && !fired && hp > 0 && hp <= 4 && mc.gameMode != null && mc.gameMode.canHurtPlayer()) {
				low = true;
				lowAt = t;
			}
			if (low && hp <= 0) low = false;
			if (low && t - lowAt >= 5) {
				low = false;
				fired = true;
				Clips.event(Kind.ESCAPE, "", 1, lowAt);
			}
			if (hp >= 12) fired = false;
			if (++tick % 10 == 0) scan(mc, c);
		}
		c.autoTick();
	}

	/** Twice a second: bosses in sight, and rare things that came into the bag. */
	private static void scan(Minecraft mc, Clips c) {
		if (mc.level != level) {
			level = mc.level;
			HAVE.clear();
			BOSSES.clear();
		}
		if (c.wants(Kind.BOSS)) for (Entity e : mc.level.entitiesForRendering()) {
			if ((e instanceof EnderDragon || e instanceof WitherBoss) && ((LivingEntity) e).isDeadOrDying() && BOSSES.add(e.getId()) && e.distanceTo(mc.player) < 200)
				Clips.event(Kind.BOSS, e.getName().getString(), 1, now());
		}
		if (!c.wants(Kind.RARE)) return;
		boolean first = HAVE.isEmpty();
		var inv = mc.player.getInventory();
		Map<Item, Integer> now = new HashMap<>();
		Map<Item, String> names = new HashMap<>();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			var s = inv.getItem(i);
			if (s.isEmpty() || !RARE.contains(s.getItem())) continue;
			now.merge(s.getItem(), s.getCount(), Integer::sum);
			names.put(s.getItem(), s.getHoverName().getString());
		}
		boolean shelf = mc.screen instanceof AbstractContainerScreen<?>; // moving things around is not a find
		if (!first && !shelf) for (var e : now.entrySet()) if (e.getValue() > HAVE.getOrDefault(e.getKey(), 0)) Clips.event(Kind.RARE, names.get(e.getKey()), 1, now());
		HAVE.clear();
		HAVE.putAll(now);
		if (HAVE.isEmpty()) HAVE.put(Items.AIR, 0); // marks that the first look is done
	}
}
