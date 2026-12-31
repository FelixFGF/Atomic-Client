package dev.fgf.hud;

import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Modules;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import dev.fgf.ui.Draw;
import dev.fgf.ui.OverlayScreen;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Spring;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/** Life, food, armor, level and air as bars. Every bar is its own module: off means the icons of the game. Shows only values the game shows as well. */
public final class Bars {
	public static List<Bar> all = List.of();
	private static final Draw DRAW = new Draw();
	private static final ItemStack TOTEM = new ItemStack(Items.TOTEM_OF_UNDYING);

	private Bars() {
	}

	public static final class Bar extends Module implements OverlayScreen.Custom {
		final int kind; // 0 life, 1 food, 2 armor, 3 level, 4 air, 5 totem count
		final Setting.Choice look = choice("look", "Look", 0, "Flat", "Shine", "Parts", "Glass", "Vanilla");
		final Setting.Color color;
		final Setting.Num width, height, round = num("round", "Round corners", 2, 0, 8, 0.5, ""), strength = num("strength", "Background", 62, 0, 100, 2, "%");
		final Setting.Choice number;
		final Setting.Num text;
		final Setting.Bool smooth = bool("smooth", "Moves softly", true), full = bool("full", "Hide while full", false);
		public final Setting.Num moveX = num("move_x", "Move sideways", 0, -400, 400, 1, ""), moveY = num("move_y", "Move up and down", 0, -400, 100, 1, "");
		private final Setting.Bool states, locator, warn, zero;
		private final Spring value = Spring.smooth(1), extra = Spring.smooth(0);
		private long last;

		private Bar(int kind, String id, String name, int color, float w, float h, int number, String desc) {
			super(id, name, Category.HUD, Cost.NONE, Risk.SAFE, true, desc);
			this.kind = kind;
			this.color = color("color", "Colour", color);
			width = num("width", "Width", w, kind == 5 ? 6 : 30, 220, 1, "");
			height = num("height", "Height", h, 2, 24, 0.5, "");
			this.number = choice("number", "Number", number, "None", "Value", "Value and maximum");
			text = num("text", "Size of the number", kind == 5 ? 6.5 : 6, 3, 12, 0.5, "");
			states = kind == 0 ? bool("states", "Other colour when poisoned, withered or frozen", true) : null;
			warn = kind == 5 ? bool("warn", "Red when the offhand is empty", true) : null;
			zero = kind == 5 ? bool("zero", "Also show zero", false) : null;
			locator = kind == 3 ? bool("locator", "Also instead of the player locator", false) : null;
		}

		float left(float gw) {
			return switch (kind) {
				case 1, 4 -> gw / 2 + 91 - width.f();
				case 3, 5 -> gw / 2 - width.f() / 2;
				default -> gw / 2 - 91;
			} + moveX.f();
		}

		float top(float gh) {
			return gh - switch (kind) {
				case 0, 1 -> 31.5f + height.f();
				case 3 -> 30.5f;
				case 5 -> 32 + height.f() + (all.size() > 3 && !own(all.get(3)) ? 4 : 0); // the green number of the game stands higher than ours
				default -> 41.5f + height.f();
			} + moveY.f();
		}

		private void draw(GuiGraphics g) {
			if (!(Minecraft.getInstance().getCameraEntity() instanceof Player p)) return;
			if (kind == 5) {
				var bag = p.getInventory();
				int n = 0;
				for (int i = 0; i < bag.getContainerSize(); i++) if (bag.getItem(i).is(Items.TOTEM_OF_UNDYING)) n += bag.getItem(i).getCount();
				if (n > 0 || zero.v) totem(g, left(g.guiWidth()), top(g.guiHeight()), n, warn.v && !p.getOffhandItem().is(Items.TOTEM_OF_UNDYING));
				return;
			}
			float now, max, more = 0;
			int c = color.v;
			switch (kind) {
				case 0 -> {
					now = p.getHealth();
					max = Math.max(now, (float) p.getAttributeValue(Attributes.MAX_HEALTH));
					more = p.getAbsorptionAmount();
					if (states.v) c = p.hasEffect(MobEffects.POISON) ? 0xFF7FA83A : p.hasEffect(MobEffects.WITHER) ? 0xFF4A4348 : p.isFullyFrozen() ? 0xFF7CC4E6 : c;
				}
				case 1 -> {
					now = p.getFoodData().getFoodLevel();
					max = 20;
					if (p.hasEffect(MobEffects.HUNGER)) c = 0xFF7F8A3C;
				}
				case 2 -> {
					now = p.getArmorValue();
					max = 20;
					if (now <= 0) return;
				}
				case 3 -> {
					now = p.experienceProgress;
					max = 1;
				}
				default -> {
					max = p.getMaxAirSupply();
					now = Math.clamp(p.getAirSupply(), 0, max);
					if (now >= max && !p.isEyeInFluid(net.minecraft.tags.FluidTags.WATER)) return;
				}
			}
			if (full.v && now >= max && more <= 0) return;
			long t = System.nanoTime();
			float dt = Math.min(0.1f, (t - last) / 1e9f), f = Mth.clamp(now / max, 0, 1), over = more / max;
			last = t;
			if (!smooth.v || dt >= 0.1f) {
				value.snap(f);
				extra.snap(over);
			}
			String s = kind == 3 ? p.experienceLevel > 0 || number.v == 2 ? Integer.toString(p.experienceLevel) : "" : kind == 4 ? Math.round(now * 100 / max) + "%"
					: Mth.ceil(now) + (more > 0 ? "+" + Mth.ceil(more) : "") + (number.v == 2 ? " / " + Mth.ceil(max) : "");
			DRAW.begin(g);
			paint(DRAW, left(g.guiWidth()), top(g.guiHeight()), value.to(f, dt), extra.to(over, dt), c, number.v == 0 ? "" : s, f <= 0.2f && kind < 2 ? 0.5f + 0.5f * Mth.sin(t / 1.4e8f) : 0);
			DRAW.flush();
		}

		/** The picture of the totem with how many are left in the inventory. */
		void totem(GuiGraphics g, float x, float y, int n, boolean empty) {
			float k = width.f() / 16;
			var pose = g.pose();
			pose.pushMatrix();
			pose.translate(x, y);
			pose.scale(k, k);
			g.renderItem(TOTEM, 0, 0);
			pose.popMatrix();
			if (number.v == 0) return;
			g.nextStratum();
			String s = Integer.toString(n);
			float size = text.f(), tx = x + (width.f() - DRAW.width(SdfFont.BOLD, s, size)) / 2, ty = y + (height.f() - size) / 2 + 1; // on the belly of the totem
			DRAW.begin(g);
			for (int i = 0; i < 8; i++) DRAW.text(SdfFont.BOLD, s, tx + 0.7f * Mth.cos(i * Mth.PI / 4), ty + 0.7f * Mth.sin(i * Mth.PI / 4), size, 0xE0000000); // dark edge, readable on gold
			DRAW.text(SdfFont.BOLD, s, tx, ty, size, empty ? Theme.BAD : color.v);
			DRAW.flush();
		}

		private void paint(Draw d, float x, float y, float f, float over, int c, String s, float alarm) {
			float w = width.f(), h = height.f(), r = Math.min(round.f(), h / 2);
			int back = strength.i() * 255 / 100 << 24 | 0x101218;
			if (look.v == 3) d.glass(x, y, w, h, r, back);
			else d.rect(x, y, w, h, r, back);
			Fx.draw(d, Fx.On.BARS, x, y, w, h, r);
			f = Mth.clamp(f, 0, 1);
			int main = Theme.mix(c, 0xFFFFFFFF, 0.35f * alarm);
			if (look.v == 2) {
				float part = w / 10;
				for (int i = 0; i < 10; i++) {
					float k = Mth.clamp(f * 10 - i, 0, 1);
					if (k > 0.02f) d.rect(x + i * part + 0.5f, y, (part - 1) * k, h, Math.min(r, 1.5f), main);
				}
			} else if (f > 0.004f) {
				float fw = Math.max(w * f, Math.min(w, 2 * r));
				d.rect(x, y, fw, h, r, look.v == 3 ? Theme.alpha(main, 0.75f) : main);
				if (look.v == 1) d.rect(x + r * 0.6f, y + h * 0.14f, Math.max(0, fw - r * 1.2f), h * 0.30f, h * 0.15f, 0x50FFFFFF);
			}
			if (over > 0.004f) d.rect(x, y + h - Math.max(1, h * 0.28f), w * Math.min(1, over), Math.max(1, h * 0.28f), Math.min(r, h * 0.14f), 0xFFF2C14E);
			if (s.isEmpty()) return;
			float size = text.f(), ty = y + h / 2 - size * 0.62f;
			if (size > h + 2.5f) ty = y - size * 1.05f; // too thin for a number inside
			d.center(SdfFont.BOLD, s, x + w / 2 + 0.4f, ty + 0.4f, size, 0x90000000);
			d.center(SdfFont.BOLD, s, x + w / 2, ty, size, 0xFFFFFFFF);
		}

		@Override
		public float inspect(Ui u, float x, float y, float w) {
			u.text(SdfFont.TEXT, T.t("Preview"), x, y + 4, 9, Theme.MUTED);
			float k = Math.min(1.6f, w / width.f());
			var pose = u.g.pose();
			u.flush();
			pose.pushMatrix();
			pose.translate(x, y + 30);
			pose.scale(k, k);
			if (kind == 5) totem(u.g, 0, 0, 7, false);
			else paint(u, 0, 0, 0.7f, kind == 0 ? 0.2f : 0, color.v, number.v == 0 ? "" : new String[]{"14+4", "14", "14", "30", "70%"}[kind] + (number.v == 2 && kind < 3 ? " / 20" : ""), 0);
			u.flush();
			pose.popMatrix();
			return 40 + height.f() * k;
		}
	}

	/** What the game draws, at the place and size the user gave this part. */
	private static void game(net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement old, GuiGraphics g, net.minecraft.client.DeltaTracker t, int kind) {
		var place = Places.self == null || !Places.self.on() ? null : Places.of(kind);
		if (place == null) old.render(g, t);
		else if (place.begin(g)) {
			old.render(g, t);
			place.end(g);
		}
	}

	/** True while this client draws the bar. False: the game does, and the number of the level belongs to it as well. */
	private static boolean own(Bar b) {
		var mc = Minecraft.getInstance();
		if (!b.on() || b.look.v == 4) return false; // look 4: the game's own hearts, food or XP bar, at the place and size of the HUD parts
		if (b.kind != 3 || mc.player == null) return true;
		// the same place also holds the jump bar of a horse and the player locator
		return mc.gameMode != null && mc.gameMode.hasExperience() && mc.player.jumpableVehicle() == null && (b.locator.v || !mc.player.connection.getWaypointManager().hasWaypoints());
	}

	private static Bar add(Identifier element, Bar b) {
		Modules.add(b);
		HudElementRegistry.replaceElement(element, old -> (g, t) -> {
			if (own(b)) try {
				b.draw(g);
			} catch (RuntimeException e) {
				dev.fgf.core.Safe.failed(b, e);
			}
			else game(old, g, t, b.kind == 0 ? Places.LIFE : b.kind == 1 ? Places.FOOD : b.kind == 2 ? Places.ARMOR : b.kind == 3 ? Places.XP_BAR : Places.AIR);
		});
		return b;
	}

	public static void register() {
		Bar level, totem = new Bar(5, "hud_totem", "Totem counter", 0xFFFFFFFF, 12, 12, 1, "How many totems are left in your inventory, in the middle between life and food.");
		Modules.add(totem);
		HudElementRegistry.attachElementAfter(VanillaHudElements.INFO_BAR, Identifier.fromNamespaceAndPath(dev.fgf.FgfClient.ID, "totem_count"), (g, t) -> {
			var mc = Minecraft.getInstance();
			if (totem.on() && !mc.options.hideGui && mc.gameMode != null && mc.gameMode.canHurtPlayer()) dev.fgf.core.Safe.run("totem count", () -> totem.draw(g));
		});
		all = List.of(
				add(VanillaHudElements.HEALTH_BAR, new Bar(0, "bar_life", "Life bar", 0xFFE8384F, 81, 7, 1, "Your life as a bar instead of hearts. Golden hearts are the thin line at the bottom.")),
				add(VanillaHudElements.FOOD_BAR, new Bar(1, "bar_food", "Hunger bar", 0xFFE0952F, 81, 7, 1, "Your food as a bar instead of drumsticks.")),
				add(VanillaHudElements.ARMOR_BAR, new Bar(2, "bar_armor", "Armor bar", 0xFFA9BDE6, 81, 7, 1, "Your armor points as a bar instead of shirts.")),
				level = add(VanillaHudElements.INFO_BAR, new Bar(3, "bar_level", "Level bar", 0xFF7CC75B, 182, 5.5f, 1, "Experience and level as a bar.")),
				add(VanillaHudElements.AIR_BAR, new Bar(4, "bar_air", "Air bar", 0xFF62B6E8, 81, 7, 0, "Air under water as a bar instead of bubbles.")),
				totem);
		HudElementRegistry.replaceElement(VanillaHudElements.EXPERIENCE_LEVEL, old -> (g, t) -> {
			if (!own(level)) game(old, g, t, Places.XP_NUMBER);
		});
	}
}
