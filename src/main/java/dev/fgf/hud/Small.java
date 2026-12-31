package dev.fgf.hud;

import dev.fgf.FgfClient;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Module.Cost;
import dev.fgf.core.Module.Risk;
import dev.fgf.core.Modules;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import dev.fgf.ui.Draw;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.TooltipComponentCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.Locale;
import java.util.Optional;

/** The many small things a client has. Everything shows only what this player's own game already knows. */
public final class Small {
	private static final long START = System.nanoTime();
	private static double speed;
	private static int combo, quiet, waiting;
	private static double distance = -1;
	private static LivingEntity target;
	private static KeyMapping watchKey;
	private static long watchStart, watchSum;
	private static Module shulker;

	private Small() {
	}

	private static Minecraft mc() {
		return Minecraft.getInstance();
	}

	public static String clock(long seconds) {
		return seconds >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60) : String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
	}

	private static int count(java.util.function.Predicate<ItemStack> what) {
		int n = 0;
		var inv = mc().player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (what.test(inv.getItem(i))) n += inv.getItem(i).getCount();
		return n;
	}

	public static void register() {
		Modules.add(new Watermark());
		Watermark.containers();
		Fx.register();
		watchKey = FgfClient.key("stopwatch", -1);
		Modules.add(new Parts.Line("hud_speed", "Speed", "Speed", false, Risk.INFO, 0.004f, 0.34f, "How fast you move over the ground, in blocks per second.", () -> String.format(Locale.ROOT, "%.1f", speed)));
		Modules.add(new Parts.Line("hud_session", "Play time", "Played", false, Risk.SAFE, 1, 0.11f, "Time since the game was started.", () -> clock((System.nanoTime() - START) / 1_000_000_000L)));
		Modules.add(new Parts.Line("hud_stopwatch", "Stopwatch", "Watch", false, Risk.SAFE, 1, 0.145f, "Starts and stops with its own key, a long stop sets it to zero. Choose the key under Keys.", () -> clock(watch() / 1_000_000_000L)));
		Modules.add(new Parts.Line("hud_memory", "Memory", "Memory", false, Risk.SAFE, 1, 0.18f, "Memory the game uses and may use.", () -> {
			var r = Runtime.getRuntime();
			return (r.totalMemory() - r.freeMemory() >> 20) + " / " + (r.maxMemory() >> 20) + " MB";
		}));
		Modules.add(new Parts.Line("hud_clips", "Clip state", "Clips", true, Risk.SAFE, 0.004f, 0.335f, "Shows that the clip buffer runs, the recording time, the microphone and that a clip was saved. Nothing is shown while the clips are off.", dev.fgf.media.Clips::hud));
		Modules.add(new Parts.Line("hud_combo", "Hits in a row", "Combo", false, Risk.INFO, 0.62f, 0.62f, "Your own hits in a row. Goes back to zero when you are hit or after three seconds.", () -> combo == 0 ? null : Integer.toString(combo)));
		Modules.add(new Parts.Line("hud_reach", "Distance of the last hit", "Distance", false, Risk.INFO, 0.62f, 0.66f, "How far away your last hit landed. Only after the hit, it changes nothing about your reach.",
				() -> distance < 0 ? null : String.format(Locale.ROOT, "%.2f", distance)));
		Modules.add(new Parts.Line("hud_saturation", "Saturation", "Saturation", false, Risk.INFO, 0.70f, 0.94f, "Hidden part of your own food bar.", () -> String.format(Locale.ROOT, "%.1f", mc().player.getFoodData().getSaturationLevel())));
		Modules.add(new Parts.Line("hud_arrows", "Arrows", "Arrows", false, Risk.INFO, 0.70f, 0.985f, "Arrows in your own inventory.", () -> {
			int n = count(s -> s.is(ItemTags.ARROWS));
			return n == 0 ? null : Integer.toString(n);
		}));
		Modules.add(new Parts.Line("hud_pack", "Resource pack", "Pack", false, Risk.SAFE, 1, 0.215f, "Name of the top resource pack.", () -> {
			String last = null;
			for (var p : mc().getResourcePackRepository().getSelectedPacks()) if (p.getId().startsWith("file/")) last = p.getTitle().getString();
			return last;
		}));
		Modules.add(new Block());
		Modules.add(new Warnings());
		shulker = Modules.add(new Module("shulker_view", "Shulker preview", Category.HUD, Cost.NONE, Risk.INFO, true, "Shows the content of a shulker box as a grid when you point at it in the inventory.") {
		});
		Modules.add(new Sneak());
		TooltipComponentCallback.EVENT.register(c -> c instanceof Box b ? new Grid(b) : null);
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide() && player == mc().player && entity instanceof LivingEntity l) {
				target = l;
				waiting = 10;
				HitResult h = mc().hitResult;
				if (h != null && h.getType() == HitResult.Type.ENTITY) distance = h.getLocation().distanceTo(player.getEyePosition());
			}
			return InteractionResult.PASS;
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> tick());
	}

	private static long watch() {
		return watchSum + (watchStart == 0 ? 0 : System.nanoTime() - watchStart);
	}

	private static int held;

	private static void tick() {
		var p = mc().player;
		while (watchKey.consumeClick()) {
			if (watchStart == 0) watchStart = System.nanoTime();
			else {
				watchSum = watch();
				watchStart = 0;
			}
		}
		held = watchKey.isDown() ? held + 1 : 0;
		if (held == 15) watchStart = watchSum = 0;
		if (p == null) {
			combo = 0;
			target = null;
			distance = -1;
			return;
		}
		double dx = p.getX() - p.xo, dz = p.getZ() - p.zo;
		speed += (Math.sqrt(dx * dx + dz * dz) * 20 - speed) * 0.35;
		// a hit counts when the target really flinches, not when the mouse is clicked
		if (target != null && waiting > 0) {
			waiting--;
			if (target.hurtTime > 0 && target.hurtTime >= target.hurtDuration - 1) {
				combo++;
				quiet = waiting = 0;
			}
		}
		if (++quiet > 60 || p.hurtTime > 0 && p.hurtTime == p.hurtDuration) combo = 0;
	}

	/** Name and picture of the block in the crosshair, as on the F3 screen. */
	private static final class Block extends HudModule {
		private final Setting.Bool id = bool("id", "Technical name", false);
		private ItemStack icon = ItemStack.EMPTY;
		private String name = "", tech = "";

		Block() {
			super("hud_block", "Block in view", Cost.LOW, Risk.INFO, false, 0.5f, 0.07f, "Name of the block you look at within your reach.");
		}

		@Override
		public void tick() {
			name = "";
			if (mc().level == null || !(mc().hitResult instanceof BlockHitResult h) || h.getType() != HitResult.Type.BLOCK) return;
			var s = mc().level.getBlockState(h.getBlockPos());
			icon = new ItemStack(s.getBlock());
			name = s.getBlock().getName().getString();
			tech = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString();
		}

		@Override
		protected boolean layout(Draw d, boolean demo) {
			if (name.isEmpty() && !demo) return false;
			w = 30 + Math.max(d.width(SdfFont.BOLD, name.isEmpty() ? T.t("Block") : name, 9), id.v ? d.width(SdfFont.TEXT, tech, 7) : 0) + 8;
			h = 24;
			return true;
		}

		@Override
		protected void paint(Draw d, boolean demo) {
			d.text(SdfFont.BOLD, name.isEmpty() ? T.t("Block") : name, 28, id.v ? 4 : 7, 9, color.v);
			if (id.v) d.text(SdfFont.TEXT, tech, 28, 14, 7, Theme.MUTED);
			d.flush();
			if (!icon.isEmpty()) d.g.renderItem(icon, 5, 4);
		}
	}

	/** Short notes about yourself: little health, tools about to break, no food. */
	private static final class Warnings extends HudModule {
		private final Setting.Num hearts = num("hearts", "Below hearts", 3, 0, 10, 0.5, ""), tool = num("tool", "Durability below", 10, 0, 50, 1, "%"), food = num("food", "Food below", 3, 0, 10, 0.5, "");
		private String text = "";

		Warnings() {
			super("warnings", "Warnings", Cost.NONE, Risk.INFO, true, 0.5f, 0.69f, "Tells you when you have little health or food, or when armor or a tool is about to break.");
		}

		@Override
		public void tick() {
			var p = mc().player;
			text = "";
			if (p == null || p.isCreative() || p.isSpectator()) return;
			if (p.getHealth() / 2 < hearts.v) text = T.t("Little health");
			else {
				for (EquipmentSlot s : EquipmentSlot.values()) {
					ItemStack i = p.getItemBySlot(s);
					if (i.isDamageableItem() && (i.getMaxDamage() - i.getDamageValue()) * 100.0 / i.getMaxDamage() < tool.v) text = i.getHoverName().getString() + " " + T.t("is about to break");
				}
				if (text.isEmpty() && p.getFoodData().getFoodLevel() / 2.0 < food.v) text = T.t("Eat something");
			}
		}

		@Override
		protected boolean layout(Draw d, boolean demo) {
			if (text.isEmpty() && !demo) return false;
			w = d.width(SdfFont.BOLD, text.isEmpty() ? T.t("Little health") : text, 9.5f) + 26;
			h = 19;
			return true;
		}

		@Override
		protected void paint(Draw d, boolean demo) {
			float a = 0.65f + 0.35f * Mth.sin(System.nanoTime() / 1_000_000 % 100_000 / 160f);
			d.circle(11, h / 2, 3, Theme.alpha(Theme.BAD, a));
			d.text(SdfFont.BOLD, text.isEmpty() ? T.t("Little health") : text, 19, 4.5f, 9.5f, Theme.TEXT);
		}
	}

	private static final class Sneak extends Module {
		Sneak() {
			super("sneak", "Toggle sneak", Category.GENERAL, Cost.NONE, Risk.INPUT, false, "One press sneaks, the next press stands up. This is the option of the game itself, only easier to find.");
		}

		@Override
		public void tick() {
			var o = mc().options.toggleCrouch();
			if (!o.get()) o.set(true);
		}

		@Override
		protected void onToggle(boolean on) {
			if (!on && mc() != null && mc().options != null) mc().options.toggleCrouch().set(false);
		}
	}

	// ---- boxes ----

	private record Box(NonNullList<ItemStack> items) implements TooltipComponent {
	}

	/** Content of a box for its tooltip. The server sent it with the item. */
	public static Optional<TooltipComponent> box(ItemStack s) {
		if (shulker == null || !shulker.on()) return Optional.empty();
		var c = s.get(DataComponents.CONTAINER);
		if (c == null || c.nonEmptyStream().findAny().isEmpty()) return Optional.empty();
		NonNullList<ItemStack> all = NonNullList.withSize(27, ItemStack.EMPTY);
		c.copyInto(all);
		return Optional.of(new Box(all));
	}

	private record Grid(Box box) implements ClientTooltipComponent {
		@Override
		public int getHeight(Font f) {
			return 3 * 18 + 4;
		}

		@Override
		public int getWidth(Font f) {
			return 9 * 18;
		}

		@Override
		public void renderImage(Font f, int x, int y, int w, int h, GuiGraphics g) {
			for (int i = 0; i < 27; i++) {
				int px = x + i % 9 * 18, py = y + i / 9 * 18;
				g.fill(px, py, px + 17, py + 17, 0x30FFFFFF);
				ItemStack s = box.items.get(i);
				if (s.isEmpty()) continue;
				g.renderItem(s, px, py);
				g.renderItemDecorations(f, s, px, py);
			}
		}
	}
}
