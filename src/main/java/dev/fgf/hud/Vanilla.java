package dev.fgf.hud;

import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Modules;
import dev.fgf.core.Setting;
import dev.fgf.ui.Anim;
import dev.fgf.ui.Draw;
import dev.fgf.ui.OverlayScreen;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Spring;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

/** Own look for parts the game already has: hotbar, crosshair, scoreboard, player list. */
public final class Vanilla {
	public static Hotbar hotbar;
	public static Crosshair crosshair;
	public static Panel scoreboard, playerList;
	/** When the player list was last really drawn, it is not while alone in the own world or when hidden. */
	public static long listDrawn;
	private static final Draw DRAW = new Draw();

	private Vanilla() {
	}

	public static void register() {
		hotbar = Modules.add(new Hotbar());
		crosshair = Modules.add(new Crosshair());
		scoreboard = Modules.add(new Panel("scoreboard", "Scoreboard", "Look, size and side of the sidebar the server sends.", "Hide the red numbers", true));
		playerList = Modules.add(new Panel("player_list", "Player list", "Look and size of the list behind Tab.", "Ping as number", true));
		HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, old -> (g, t) -> {
			if (hotbar.on() && hotbar.look.v != 3 && Minecraft.getInstance().gameMode != null && Minecraft.getInstance().gameMode.getPlayerMode() != GameType.SPECTATOR) hotbar.render(g, t);
			else if (hotbar.on()) {
				float k = hotbar.scale.f(), bx = g.guiWidth() / 2f - 91, by = g.guiHeight() - 22;
				g.pose().pushMatrix();
				g.pose().translate(hotbar.moveX.f() + bx, hotbar.moveY.f() + by);
				g.pose().scale(k, k);
				g.pose().translate(-bx, -by);
				old.render(g, t);
				g.pose().popMatrix();
			} else old.render(g, t);
		});
		part(VanillaHudElements.MOUNT_HEALTH, Places.MOUNT);
		part(VanillaHudElements.HELD_ITEM_TOOLTIP, Places.ITEM);
		part(VanillaHudElements.OVERLAY_MESSAGE, Places.ACTION);
		HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, old -> (g, t) -> {
			if (crosshair.on() && crosshair.shape.v != 0) crosshair.render(g);
			else old.render(g, t);
			if (crosshair.on()) crosshair.marker(g);
		});
		HudElementRegistry.replaceElement(VanillaHudElements.STATUS_EFFECTS, old -> (g, t) -> {
			Module own = Modules.get("hud_effects");
			if (own == null || !own.on()) old.render(g, t);
		});
	}

	/** A part of the game's HUD that only moves, grows or hides. */
	private static void part(net.minecraft.resources.Identifier element, int kind) {
		HudElementRegistry.replaceElement(element, old -> (g, t) -> {
			var place = Places.self == null || !Places.self.on() ? null : Places.of(kind);
			if (place == null) old.render(g, t);
			else if (place.begin(g)) {
				old.render(g, t);
				place.end(g);
			}
		});
	}

	/** The slot of the other hand when the classic hotbar draws it: cancels the size of the bar, adds its own place and size. The caller pops. */
	public static void offhandBegin(GuiGraphics g) {
		var pose = g.pose();
		pose.pushMatrix();
		var h = hotbar;
		var mc = Minecraft.getInstance();
		if (h == null || !h.on() || mc.player == null) return;
		float bs = h.scale.f(), os = h.offScale.f(), bx = g.guiWidth() / 2f - 91, by = g.guiHeight() - 22;
		if (bs != 1) {
			pose.translate(bx, by);
			pose.scale(1 / bs, 1 / bs);
			pose.translate(-bx, -by);
		}
		pose.translate(h.offX.f(), h.offY.f());
		if (os != 1) {
			float ax = mc.player.getMainArm() == HumanoidArm.RIGHT ? bx - 29 : bx + 182, ay = g.guiHeight() - 23;
			pose.translate(ax, ay);
			pose.scale(os, os);
			pose.translate(-ax, -ay);
		}
	}

	public static final class Panel extends Module {
		public final Setting.Choice style = choice("style", "Style", 1, "Classic", "Atomic", "No background", "Hidden");
		public final Setting.Bool option;
		public final Setting.Num size = num("size", "Size", 1, 0.5, 1.6, 0.05, "x"), strength = num("strength", "Background", 56, 0, 100, 2, "%"), round = num("round", "Corner radius", 4, 0, 10, 1, "");
		public final Setting.Bool edge = bool("edge", "Coloured edge", false);
		public final Setting.Choice side;
		public final Setting.Bool header;
		public final Setting.Num rows;
		public final Setting.Choice way, close;
		public final Setting.Num time = num("time", "Length of the animation", 240, 60, 900, 20, " ms");
		public final Setting.Num moveX, moveY;
		public final Setting.Bool toggle, first;
		public final Reveal reveal = new Reveal();
		public boolean open;
		private boolean held;

		Panel(String id, String name, String desc, String option, boolean def) {
			super(id, name, Category.HUD, Cost.NONE, Risk.SAFE, true, desc);
			this.option = bool("option", option, def);
			boolean list = id.equals("player_list");
			side = list ? null : choice("side", "Side", 0, "Right", "Left");
			header = list ? bool("header", "Text above and below", true) : null;
			rows = list ? num("rows", "Rows per column", 20, 5, 40, 1, "") : null;
			way = choice("way", "Opens", list ? 1 : 0, Reveal.WAYS);
			close = list ? choice("close", "Closes", 0, "The same way back", "Shrinks", "At once") : null;
			moveX = num("move_x", "Place left or right", 0, -50, 50, 1, "%");
			moveY = num("move_y", "Place up or down", 0, list ? 0 : -50, list ? 80 : 50, 1, "%");
			toggle = list ? bool("toggle", "Tab opens and closes instead of holding", false) : null;
			first = list ? bool("first", "Me on top", false) : null;
		}
	}

	/** Replaces the question "is Tab down": also true while the list still closes. */
	public static boolean tab(boolean down) {
		Panel p = playerList;
		if (p == null || !p.on() || FabricLoader.getInstance().isModLoaded("tabshift")) return down;
		if (p.toggle.v) {
			if (down && !p.held && Minecraft.getInstance().screen == null) p.open = !p.open;
			p.held = down;
		} else p.open = down;
		boolean seen = p.reveal.step(p.open, p.way.v == 7 ? 0 : p.time.i());
		return p.open || seen && p.close.v != 2;
	}

	/** Panel in the coordinates of vanilla code. */
	public static void panel(Panel p, GuiGraphics g, int x0, int y0, int x1, int y1) {
		if (p.style.v != 1) return;
		DRAW.begin(g);
		DRAW.glass(x0, y0, x1 - x0, y1 - y0, p.round.f(), Theme.glass(p.strength.i() * 255 / 100));
		if (p.edge.v) DRAW.ring(x0, y0, x1 - x0, y1 - y0, p.round.f(), 0.8f, Theme.accent);
		Fx.draw(DRAW, p == playerList ? Fx.On.LIST : Fx.On.BOARD, x0, y0, x1 - x0, y1 - y0, p.round.f());
		DRAW.flush();
	}

	public static void ping(GuiGraphics g, float right, float y, int ms) {
		DRAW.begin(g);
		String s = ms < 0 ? "?" : Integer.toString(ms);
		DRAW.right(SdfFont.BOLD, s, right, y + 0.6f, 6, ms < 0 ? Theme.FAINT : ms < 80 ? Theme.GOOD : ms < 180 ? Theme.WARN : Theme.BAD);
		DRAW.flush();
	}

	public static final class Hotbar extends Module {
		private final Setting.Choice look = choice("look", "Style", 0, "Bar", "Single slots", "Only a line", "Classic");
		private final Setting.Num strength = num("strength", "Background", 62, 0, 100, 2, "%"), grow = num("grow", "Selected item grows", 14, 0, 40, 2, "%");
		private final Setting.Bool own = bool("own_color", "Own colour", false);
		private final Setting.Color color = color("color", "Colour of the selection", 0xFFFFFFFF);
		private final Setting.Bool bounce = bool("bounce", "Bouncing selection", true);
		private final Setting.Num round = num("round", "Corner radius", 4, 0, 11, 1, "");
		private final Setting.Bool numbers = bool("numbers", "Slot numbers", false);
		/** Set in the HUD editor. The offhand moves along with the hotbar and can go its own way on top of that. */
		final Setting.Num moveX = num("move_x", "Move sideways", 0, -600, 600, 1, ""), moveY = num("move_y", "Move up and down", 0, -600, 0, 1, ""),
				offX = num("off_x", "Offhand sideways", 0, -600, 600, 1, ""), offY = num("off_y", "Offhand up and down", 0, -600, 0, 1, "");
		final Setting.Num scale = num("scale", "Size of the hotbar", 1, 0.5, 2.5, 0.05, "x"), offScale = num("off_scale", "Size of the offhand slot", 1, 0.5, 2.5, 0.05, "x");
		private final Spring slot = Spring.bouncy(0);
		private final float[] lift = new float[9];
		private long last;

		Hotbar() {
			super("hotbar", "Custom hotbar", Category.HUD, Cost.NONE, Risk.SAFE, true, "Four looks. The chosen item rises a little and a line slides below it. Same place as vanilla.");
		}

		void render(GuiGraphics g, DeltaTracker delta) {
			float k = scale.f(), bx = g.guiWidth() / 2f - 91, by = g.guiHeight() - 22;
			g.pose().pushMatrix();
			g.pose().translate(moveX.f(), moveY.f());
			g.pose().pushMatrix();
			g.pose().translate(bx, by);
			g.pose().scale(k, k);
			g.pose().translate(-bx, -by);
			paintBar(g, delta);
			g.pose().popMatrix();
			paintOffhand(g, delta);
			g.pose().popMatrix();
		}

		private void paintBar(GuiGraphics g, DeltaTracker delta) {
			if (!(Minecraft.getInstance().getCameraEntity() instanceof Player p)) return;
			long now = System.nanoTime();
			float dt = Math.min(0.1f, (now - last) / 1e9f), r = round.f();
			last = now;
			float x = g.guiWidth() / 2f - 91, y = g.guiHeight() - 22;
			Draw d = DRAW;
			d.begin(g);
			int back = Theme.glass(strength.i() * 255 / 100), mark = own.v ? color.v | 0xFF000000 : Theme.accent;
			if (look.v == 0) d.glass(x, y, 182, 21, r, back);
			else if (look.v == 1) for (int i = 0; i < 9; i++) d.glass(x + 1.5f + i * 20, y + 0.5f, 19, 20, r, back);
			if (look.v < 2) Fx.draw(d, Fx.On.HOTBAR, x, y, 182, 21, r);
			float target = p.getInventory().getSelectedSlot() * 20, at = bounce.v ? slot.to(target, dt) : target;
			if (!bounce.v) slot.snap(target);
			if (look.v < 2) d.rect(x + 1.5f + at, y + 0.5f, 19, 20, Math.max(0, r - 0.5f), 0x30FFFFFF);
			d.rect(x + 5 + at, y + 18.6f, 12, 1.6f, 0.8f, mark);
			boolean left = p.getMainArm() == HumanoidArm.RIGHT;
			float charge = Minecraft.getInstance().player.getAttackStrengthScale(0);
			if (charge < 1 && Minecraft.getInstance().options.attackIndicator().get() == net.minecraft.client.AttackIndicatorStatus.HOTBAR) {
				float cx = left ? x + 188 : x - 9;
				d.rect(cx, y + 1, 3, 19, 1.5f, 0x60000000);
				d.rect(cx, y + 1 + 19 * (1 - charge), 3, 19 * charge, 1.5f, mark);
			}
			if (numbers.v) for (int i = 0; i < 9; i++) d.text(SdfFont.TEXT, Integer.toString(i + 1), x + 3 + i * 20, y + 1, 5, Theme.MUTED);
			d.flush();
			int ix = g.guiWidth() / 2 - 90 + 2, iy = g.guiHeight() - 19;
			for (int i = 0; i < 9; i++) {
				lift[i] += ((i == p.getInventory().getSelectedSlot() ? 1 : 0) - lift[i]) * (Anim.enabled ? Math.min(1, dt * 18) : 1);
				float f = 1 + grow.f() / 100 * lift[i];
				g.pose().pushMatrix();
				g.pose().translate(ix + i * 20 + 8, iy + 8 - 1.5f * lift[i]);
				g.pose().scale(f, f);
				g.pose().translate(-(ix + i * 20 + 8), -(iy + 8));
				item(g, p, p.getInventory().getItem(i), ix + i * 20, iy, i + 1, delta);
				g.pose().popMatrix();
			}
		}

		/** The slot of the other hand: its own place and size, apart from the bar. */
		private void paintOffhand(GuiGraphics g, DeltaTracker delta) {
			if (!(Minecraft.getInstance().getCameraEntity() instanceof Player p) || p.getOffhandItem().isEmpty()) return;
			float x = g.guiWidth() / 2f - 91, y = g.guiHeight() - 22, r = round.f(), os = offScale.f();
			float ox = (p.getMainArm() == HumanoidArm.RIGHT ? x - 29 : x + 182 + 7) + offX.f(), oy = y + offY.f();
			g.pose().pushMatrix();
			g.pose().translate(ox, oy);
			g.pose().scale(os, os);
			g.pose().translate(-ox, -oy);
			if (look.v < 2) {
				Draw d = DRAW;
				d.begin(g);
				d.glass(ox, oy, 22, 21, r, Theme.glass(strength.i() * 255 / 100));
				Fx.draw(d, Fx.On.HOTBAR, ox, oy, 22, 21, r);
				d.flush();
			}
			item(g, p, p.getOffhandItem(), Math.round(ox) + 3, g.guiHeight() - 19 + Math.round(offY.f()), 10, delta);
			g.pose().popMatrix();
		}

		private static void item(GuiGraphics g, Player p, ItemStack s, int x, int y, int seed, DeltaTracker delta) {
			if (s.isEmpty()) return;
			float pop = s.getPopTime() - delta.getGameTimeDeltaPartialTick(false);
			if (pop > 0) {
				float f = 1 + pop / 5;
				g.pose().pushMatrix();
				g.pose().translate(x + 8, y + 12);
				g.pose().scale(1 / f, (f + 1) / 2);
				g.pose().translate(-(x + 8), -(y + 12));
			}
			g.renderItem(p, s, x, y, seed);
			if (pop > 0) g.pose().popMatrix();
			g.renderItemDecorations(Minecraft.getInstance().font, s, x, y);
		}
	}

	public static final class Crosshair extends Module implements OverlayScreen.Custom {
		public final Setting.Choice shape = choice("shape", "Shape", 1, "Classic", "Cross", "T shape", "Dot", "Circle", "Cross and dot", "Corners");
		private final Setting.Num size = num("size", "Length", 5, 1, 16, 0.5, ""), gap = num("gap", "Gap", 2.5, 0, 12, 0.5, ""), thick = num("thickness", "Thickness", 1.4, 0.5, 6, 0.1, "");
		private final Setting.Color color = color("color", "Colour", 0xFFFFFFFF);
		private final Setting.Bool outline = bool("outline", "Outline", true);
		private final Setting.Choice dynamic = choice("dynamic", "Dynamic", 1, "Off", "On movement", "On attack", "Both");
		private final Setting.Color outlineColor = color("outline_color", "Outline colour", 0xB0000000);
		private final Spring spread = Spring.bouncy(0);
		private final Setting.Bool hits = bool("hits", "Mark hits", false);
		private final Setting.Color hitColor = color("hit_color", "Colour of the hit mark", 0xFFFFFFFF);
		private final Setting.Bool dot = bool("dot", "Dot in the middle", false);
		private final Setting.Num opacity = num("opacity", "Opacity", 100, 10, 100, 5, "%"), turn = num("turn", "Turned by", 0, 0, 90, 5, "°"), spin = num("spin", "Spins", 0, -360, 360, 15, "°/s");
		// movement
		private final Setting.Num moving = num("moving", "Opens when walking", 1, 0, 3, 0.1, "x"), attacking = num("attacking", "Opens after a hit", 1, 0, 3, 0.1, "x"),
				jumping = num("jumping", "Opens in the air", 0, 0, 12, 0.5, ""), sneaking = num("sneaking", "Closes when sneaking", 0, 0, 8, 0.5, "");
		private final Setting.Num sprinting = num("sprinting", "Opens when sprinting", 0, 0, 12, 0.5, ""), sprintTurn = num("sprint_turn", "Turns when sprinting", 0, 0, 90, 5, "°");
		private final Setting.Bool sprintOwn = bool("sprint_own", "Own colour when sprinting", false);
		private final Setting.Color sprintColor = color("sprint_color", "Colour when sprinting", 0xFF7FD4FF);
		// looking at somebody, only what is in reach: the game knows that anyway
		private final Setting.Bool onTarget = bool("on_target", "Changes on players and mobs", true);
		private final Setting.Color mobColor = color("mob_color", "Colour on mobs", 0xFFFFB04A), playerColor = color("player_color", "Colour on players", 0xFFFF4A4A);
		private final Setting.Num targetSize = num("target_gap", "Opens or closes on a target", -1, -6, 6, 0.5, ""), targetTurn = num("target_turn", "Turns on a target", 0, 0, 90, 5, "°");
		private final Spring angle = Spring.bouncy(0);
		private long last, struck;

		/** Something of the player hit: a weapon, a hand or an arrow. */
		public void struck() {
			struck = System.nanoTime();
		}

		/** Four short strokes around the middle that fade after a hit. */
		void marker(GuiGraphics g) {
			float left = 1 - (System.nanoTime() - struck) / 250e6f;
			if (!hits.v || struck == 0 || left <= 0 || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
			float k = g.guiHeight() / 540f, a = 6 + 3 * left, b = a + 5;
			g.pose().pushMatrix();
			g.pose().translate(g.guiWidth() / 2f, g.guiHeight() / 2f);
			g.pose().scale(k, k);
			DRAW.begin(g);
			for (int i = 0; i < 4; i++) {
				float sx = i < 2 ? -1 : 1, sy = i % 2 == 0 ? -1 : 1;
				DRAW.line(sx * a, sy * a, sx * b, sy * b, 1.6f, Theme.alpha(hitColor.v, left));
			}
			DRAW.flush();
			g.pose().popMatrix();
		}

		Crosshair() {
			super("crosshair", "Crosshair", Category.HUD, Cost.NONE, Risk.SAFE, false, "Own crosshair. Classic keeps the vanilla one.");
			net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
				if (player == Minecraft.getInstance().player) struck();
				return net.minecraft.world.InteractionResult.PASS;
			});
		}

		void render(GuiGraphics g) {
			var mc = Minecraft.getInstance();
			if (!mc.options.getCameraType().isFirstPerson() || mc.gameMode == null || mc.gameMode.getPlayerMode() == GameType.SPECTATOR || mc.player == null) return;
			long now = System.nanoTime();
			float dt = Math.min(0.1f, (now - last) / 1e9f), want = 0;
			last = now;
			if (dynamic.v == 1 || dynamic.v == 3) want += Math.min(4, (float) mc.player.getDeltaMovement().horizontalDistance() * 14) * moving.f();
			if (dynamic.v >= 2) want += 4 * (1 - mc.player.getAttackStrengthScale(0)) * attacking.f();
			boolean run = mc.player.isSprinting();
			var seen = onTarget.v && mc.crosshairPickEntity instanceof net.minecraft.world.entity.LivingEntity e && !e.isInvisible() ? e : null;
			float degrees = turn.f();
			if (run) {
				want += sprinting.f();
				degrees += sprintTurn.f();
			}
			if (!mc.player.onGround() && !mc.player.getAbilities().flying) want += jumping.f();
			if (mc.player.isShiftKeyDown()) want -= sneaking.f();
			if (seen != null) {
				want += targetSize.f();
				degrees += targetTurn.f();
			}
			int tint = seen instanceof net.minecraft.world.entity.player.Player ? playerColor.v : seen != null ? mobColor.v : run && sprintOwn.v ? sprintColor.v : color.v;
			// never past the middle, the gap and the dot would turn inside out
			float s = Math.max(spread.to(want, dt), -Math.min(gap.f() * 1.6f, size.f() * 1.6f - 1)), k = g.guiHeight() / 540f;
			float rotation = angle.to(degrees, dt) + (spin.f() * (now / 1_000_000 % 360_000) / 1000f) % 360;
			g.pose().pushMatrix();
			g.pose().translate(g.guiWidth() / 2f, g.guiHeight() / 2f);
			g.pose().scale(k, k);
			g.pose().rotate((float) Math.toRadians(rotation));
			DRAW.begin(g);
			paint(DRAW, 0, 0, s, tint);
			DRAW.flush();
			g.pose().popMatrix();
		}

		private void paint(Draw d, float x, float y, float s, int tint) {
			float before = d.alpha;
			d.alpha = before * opacity.f() / 100;
			if (outline.v) shape(d, x, y, s, 0.8f, outlineColor.v);
			shape(d, x, y, s, 0, tint);
			if (dot.v && shape.v != 3 && shape.v != 5) {
				if (outline.v) d.circle(x, y, thick.f() * 0.8f + 0.8f, outlineColor.v);
				d.circle(x, y, thick.f() * 0.8f, tint);
			}
			d.alpha = before;
		}

		private void shape(Draw d, float x, float y, float s, float o, int c) {
			float l = size.f() * 1.6f, g = gap.f() * 1.6f + s, t = thick.f() * 1.2f;
			int v = shape.v;
			if (v == 1 || v == 2 || v == 5) {
				bar(d, x - g - l, y - t / 2, l, t, o, c);
				bar(d, x + g, y - t / 2, l, t, o, c);
				bar(d, x - t / 2, y + g, t, l, o, c);
				if (v != 2) bar(d, x - t / 2, y - g - l, t, l, o, c);
			}
			if (v == 3 || v == 5) d.circle(x, y, (v == 3 ? Math.max(1, l / 2.6f) + s * 0.4f : t * 0.7f) + o, c);
			if (v == 4) d.ring(x - l - s - o, y - l - s - o, 2 * (l + s + o), 2 * (l + s + o), l + s + o, t + 2 * o, c);
			if (v == 6) for (int i = 0; i < 4; i++) {
				float sx = i < 2 ? -1 : 1, sy = i % 2 == 0 ? -1 : 1, e = g + l;
				bar(d, sx < 0 ? x - e : x + e - l * 0.7f, y + sy * e - t / 2, l * 0.7f, t, o, c);
				bar(d, x + sx * e - t / 2, sy < 0 ? y - e : y + e - l * 0.7f, t, l * 0.7f, o, c);
			}
		}

		private static void bar(Draw d, float x, float y, float w, float h, float o, int c) {
			d.rect(x - o, y - o, w + 2 * o, h + 2 * o, 0.3f, c);
		}

		@Override
		public float inspect(Ui u, float x, float y, float w) {
			u.gradV(x, y + 4, w, 96, Theme.R, 0xFF6D8FB8, 0xFF5B7A4A);
			if (shape.v == 0) u.center(SdfFont.TEXT, dev.fgf.core.T.t("Classic"), x + w / 2, y + 46, 9, Theme.TEXT);
			else paint(u, x + w / 2, y + 52, 3 * (0.5f + 0.5f * (float) Math.sin(u.time * 3)) * (dynamic.v == 0 || !Anim.enabled ? 0 : 1), onTarget.v && (int) (u.time / 1.5f) % 2 == 1 ? playerColor.v : color.v);
			return 104;
		}
	}
}
