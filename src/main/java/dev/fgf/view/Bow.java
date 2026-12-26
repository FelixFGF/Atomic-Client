package dev.fgf.view;

import dev.fgf.FgfClient;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Modules;
import dev.fgf.core.Safe;
import dev.fgf.core.Setting;
import dev.fgf.render.Project;
import dev.fgf.ui.Draw;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** For bows: how far the string is drawn, under the crosshair, and (off at first) the way the arrow will fly. */
public final class Bow {
	private static final Draw DRAW = new Draw();
	private static Charge charge;
	private static Path path;

	private Bow() {
	}

	public static void register() {
		charge = Modules.add(new Charge());
		path = Modules.add(new Path());
		HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, FgfClient.id("bow"), (g, t) -> Safe.run("bow", () -> draw(g, t.getGameTimeDeltaPartialTick(false))));
	}

	/** 0..1 while a bow or trident is drawn or a crossbow loaded, below 0 otherwise. */
	private static float drawn(LocalPlayer p, float partial) {
		var item = p.getUseItem();
		// the game can stay "using" for a while after the item left the hand: then there is nothing to show
		if (!p.isUsingItem() || !net.minecraft.world.item.ItemStack.isSameItem(item, p.getItemInHand(p.getUsedItemHand()))) return -1;
		float ticks = p.getTicksUsingItem() + partial;
		if (item.getItem() instanceof BowItem) return BowItem.getPowerForTime((int) ticks);
		if (item.getItem() instanceof CrossbowItem) return Math.min(1, ticks / CrossbowItem.getChargeDuration(item, p));
		return item.is(Items.TRIDENT) ? Math.min(1, ticks / 10) : -1;
	}

	private static void draw(GuiGraphics g, float partial) {
		var mc = Minecraft.getInstance();
		var p = mc.player;
		if (p == null || mc.options.hideGui || !mc.options.getCameraType().isFirstPerson()) return;
		float power = drawn(p, partial);
		boolean loaded = CrossbowItem.isCharged(p.getMainHandItem()) || CrossbowItem.isCharged(p.getOffhandItem());
		boolean aim = path.on() && (power >= 0.1f || loaded);
		if (power < 0 && !aim) return;
		DRAW.begin(g);
		if (aim) path.draw(DRAW, g, p, partial, power, loaded);
		if (power >= 0 && charge.on()) charge.draw(DRAW, g.guiWidth() / 2f, g.guiHeight() / 2f, power);
		DRAW.flush();
	}

	public static final class Charge extends Module {
		private final Setting.Choice shape = choice("shape", "Shape", 0, "Bar", "Ring");
		private final Setting.Num size = num("size", "Size", 100, 50, 250, 10, "%"), below = num("below", "Distance from the crosshair", 9, 4, 40, 1, "");
		private final Setting.Color color = color("color", "Colour", 0xFFFFFFFF), full = color("full", "Colour when fully drawn", 0xFF6FE08A);

		Charge() {
			super("bow_charge", "Bow charge", Category.HUD, Cost.NONE, Risk.SAFE, true, "Under the crosshair you see how far your bow, crossbow or trident is drawn.");
		}

		private void draw(Draw d, float cx, float cy, float power) {
			float s = size.f() / 100;
			int c = power >= 1 ? full.v : color.v;
			if (shape.v == 0) {
				float w = 18 * s, x = cx - w / 2, y = cy + below.f();
				d.rect(x - 1, y - 1, w + 2, 3 * s + 2, 1.5f, 0x90000000);
				d.rect(x, y, w * power, 3 * s, 1, c);
			} else {
				float r = 6 * s, y = cy + below.f() + r;
				for (int i = 0; i < 24; i++) {
					float a = i * Mth.TWO_PI / 24 - Mth.HALF_PI, b = (i + 1) * Mth.TWO_PI / 24 - Mth.HALF_PI;
					d.line(cx + Mth.cos(a) * r, y + Mth.sin(a) * r, cx + Mth.cos(b) * r, y + Mth.sin(b) * r, 1.6f * s, i < power * 24 ? c : 0x50000000);
				}
			}
		}
	}

	public static final class Path extends Module {
		private final Setting.Color color = color("color", "Colour", 0xD0FFFFFF), hit = color("hit", "Colour on players and mobs", 0xFFFF5A5A);
		private final Setting.Num width = num("width", "Thickness", 1.2, 0.5, 4, 0.1, "");

		Path() {
			// servers may forbid this as an unfair help: it is off until chosen, and it can be blocked like every input aid
			super("bow_path", "Arrow flight path", Category.HUD, Cost.LOW, Risk.INPUT, false, "A line shows where your arrow or trident will fly. Many servers count this as an unfair advantage, check their rules first.");
		}

		private void draw(Draw d, GuiGraphics g, LocalPlayer p, float partial, float power, boolean loaded) {
			// the game's own numbers: speed by how far it is drawn, 1 % drag and gravity 0.05 per tick
			double speed = p.getUseItem().is(Items.TRIDENT) ? 2.5 : p.getUseItem().getItem() instanceof BowItem ? power * 3 : loaded ? 3.15 : 0;
			if (speed <= 0) return;
			Vec3 pos = p.getEyePosition(partial).subtract(0, 0.1, 0), move = p.getViewVector(partial).scale(speed);
			var level = p.level();
			float w = g.guiWidth(), h = g.guiHeight();
			float lx = w / 2, ly = h / 2;
			boolean living = false;
			for (int tick = 0; tick < 100; tick++) {
				Vec3 next = pos.add(move);
				HitResult block = level.clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
				if (block.getType() != HitResult.Type.MISS) next = block.getLocation();
				var entity = ProjectileUtil.getEntityHitResult(level, p, pos, next, new net.minecraft.world.phys.AABB(pos, next).inflate(1),
						e -> e instanceof net.minecraft.world.entity.LivingEntity && e != p && !e.isInvisible() && e.isPickable(), 0.3f);
				if (entity != null) {
					next = entity.getLocation();
					living = true;
				}
				var s = Project.screen(next.x, next.y, next.z, w, h);
				if (s != null) {
					if (tick > 0) d.line(lx, ly, s.x, s.y, width.f(), living ? hit.v : color.v);
					lx = s.x;
					ly = s.y;
				}
				if (living || block.getType() != HitResult.Type.MISS) {
					if (s != null) d.ring(s.x - 3, s.y - 3, 6, 6, 3, 1, living ? hit.v : color.v);
					return;
				}
				pos = next;
				move = move.scale(0.99).subtract(0, 0.05, 0);
			}
		}
	}
}
