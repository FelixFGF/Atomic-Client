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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** A ring on the ground at the reach of a hit: red while nobody is inside, green when somebody can be hit. */
public final class HitRange extends Module {
	private static HitRange module;
	private static final Draw DRAW = new Draw();
	private final Setting.Bool others = bool("others", "Rings around other players too", true), self = bool("self", "Ring around me", true);
	private final Setting.Color red = color("red", "Colour when nobody is in reach", 0xFFFF4B4B), green = color("green", "Colour when a hit is possible", 0xFF4BFF7A);
	private final Setting.Num width = num("width", "Ring thickness", 5, 1, 20, 0.5, " px"), opacity = num("opacity", "Opacity", 85, 20, 100, 5, " %"), extra = num("extra", "Ring size change", 0, -1, 2, 0.1, " blocks"), steps = num("steps", "Smoothness", 64, 24, 128, 8, "");
	private final Setting.Bool fill = bool("fill", "Soft inner band", true);

	private HitRange() {
		super("hit_range", "Hit range", Category.HUD, Cost.LOW, Risk.INFO, false, "A ring on the ground around you, as far as you can hit. It is red while nobody is inside and turns green when a player is close enough to be hit. Players get their own ring if you like.");
	}

	public static void register() {
		module = Modules.add(new HitRange());
		HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, FgfClient.id("hit_range"), (g, t) -> Safe.run("hit range", () -> module.draw(g, t.getGameTimeDeltaPartialTick(false))));
	}

	private static boolean reaches(Player from, Player to, double range) {
		return to.getBoundingBox().distanceToSqr(from.getEyePosition()) <= range * range;
	}

	private void draw(net.minecraft.client.gui.GuiGraphics g, float partial) {
		var mc = Minecraft.getInstance();
		var me = mc.player;
		if (!on() || me == null || mc.level == null || mc.options.hideGui) return;
		int w = g.guiWidth(), h = g.guiHeight();
		double range = me.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE), shown = Math.max(0.5, range + extra.f());
		DRAW.begin(g);
		boolean any = false;
		for (Player p : mc.level.players()) if (p != me && !p.isSpectator() && reaches(me, p, range)) any = true;
		if (self.v) ring(me, shown, any, w, h, partial);
		if (others.v) for (Player p : mc.level.players()) if (p != me && !p.isSpectator() && p.distanceToSqr(me) < 24 * 24) ring(p, shown, reaches(p, me, range), w, h, partial);
		DRAW.flush();
	}

	private void ring(Player p, double r, boolean hit, int w, int h, float partial) {
		double cx = net.minecraft.util.Mth.lerp(partial, p.xo, p.getX()), cy = net.minecraft.util.Mth.lerp(partial, p.yo, p.getY()) + 0.03, cz = net.minecraft.util.Mth.lerp(partial, p.zo, p.getZ());
		int c = (hit ? green.v : red.v) & 0xFFFFFF | Math.round(opacity.f() / 100 * 255) << 24;
		float[] last = null;
		int n = Math.round(steps.f());
		for (int i = 0; i <= n; i++) {
			double a = i * Math.PI * 2 / n;
			var s = Project.screen(cx + Math.cos(a) * r, cy, cz + Math.sin(a) * r, w, h);
			float[] now = s == null ? null : new float[]{s.x, s.y};
			if (last != null && now != null) {
				if (fill.v) DRAW.line(last[0], last[1], now[0], now[1], width.f() * 2.2f, c & 0xFFFFFF | (c >>> 24) * 28 / 100 << 24);
				DRAW.line(last[0], last[1], now[0], now[1], width.f(), c);
			}
			last = now;
		}
	}
}
