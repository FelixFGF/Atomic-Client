package dev.fgf.hud;

import dev.fgf.FgfClient;
import dev.fgf.core.Module;
import dev.fgf.core.Modules;
import dev.fgf.core.T;
import dev.fgf.ui.Draw;
import dev.fgf.ui.FgfScreen;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Toasts;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/** Draws all active HUD parts in one batch below the chat. */
public final class Hud {
	private static final Draw DRAW = new Draw();
	private static List<HudModule> parts;


	private Hud() {
	}

	public static void init() {
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, FgfClient.id("hud"), Hud::render);
		// over everything, also the chat: on the way to a friend nothing of the arrival is to be seen
		HudElementRegistry.addLast(FgfClient.id("spectate_cover"), (g, t) -> dev.fgf.social.Spectate.cover(g));
	}

	public static List<HudModule> parts() {
		if (parts == null) {
			parts = new ArrayList<>();
			for (Module m : Modules.all()) if (m instanceof HudModule h) parts.add(h);
		}
		return parts;
	}

	private static void render(GuiGraphics g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && mc.screen == null) dev.fgf.menu.Loading.leave(g);
		if (dev.fgf.view.Arrival.flying() || dev.fgf.look.Crown.active() || mc.options.hideGui || mc.player == null || mc.screen instanceof FgfScreen || mc.getDebugOverlay().showDebugScreen()) return;
		float k = g.guiHeight() / 540f;
		g.pose().pushMatrix();
		g.pose().scale(k, k);
		DRAW.begin(g);
		float vw = g.guiWidth() / k, vh = 540;
		dev.fgf.render.BeatFx.edge(DRAW, vw, vh);
		Overlays.draw(DRAW, vw, vh, delta.getGameTimeDeltaPartialTick(false));
		draw(DRAW, parts(), vw, vh, false);
		dev.fgf.view.Midnight.draw(DRAW, vw, vh);
		dev.fgf.agent.Ear.draw(DRAW, vw, vh, delta.getRealtimeDeltaTicks() / 20);
		if (!(mc.screen instanceof FgfScreen)) Toasts.draw(DRAW, vw, 10);
		DRAW.flush();
		g.pose().popMatrix();
	}

	private static long last;

	static void draw(Draw d, List<HudModule> all, float vw, float vh, boolean demo) {
		long now = System.nanoTime();
		float step = Math.min(0.1f, (now - last) / 1e9f);
		if (!demo) last = now;
		HudStyle style = HudStyle.module;
		int appear = style == null || demo ? 0 : style.appear.v;
		for (int i = 0; i < all.size(); i++) {
			HudModule m = all.get(i);
			if (!m.on() || !demo && (Vanilla.playerList.open && m.id.equals("hud_compass") || m.id.equals("hud_minimap") && System.nanoTime() - Vanilla.listDrawn < 200_000_000L) || !layout(m, d, demo)) { // the player list opens in their place
				if (!demo) m.shownFor = 0;
				continue;
			}
			float s = m.scale(), t = 1, before = d.alpha, mx = m.left(vw), my = m.top(vh);
			if (appear != 0 && m.shownFor < 1) {
				m.shownFor = Math.min(1, m.shownFor + step * 4 * style.speed.f());
				t = 1 - (1 - m.shownFor) * (1 - m.shownFor);
				d.alpha = before * t;
				if (appear == 2) mx += (mx + m.w * s / 2 < vw / 2 ? -14 : 14) * (1 - t); // in from the nearer side
			}
			var p = d.g.pose();
			p.pushMatrix();
			p.translate(mx, my);
			p.scale(s, s);
			if (appear == 3 && t < 1) p.scaleAround(0.8f + 0.2f * t, m.w / 2, m.h / 2);
			try {
				m.frame(d, demo);
			} catch (RuntimeException | LinkageError e) {
				dev.fgf.core.Safe.failed(m, e);
			} finally {
				p.popMatrix();
				d.alpha = before;
			}
		}
	}

	/** Draws a part as large as it fits into a box, with example values if it has nothing to show. */
	public static void preview(Draw d, HudModule m, float x, float y, float w, float h, boolean center) {
		if (!layout(m, d, true)) return;
		float s = Math.min(1.5f, Math.min(w / Math.max(1, m.w), h / Math.max(1, m.h)));
		var p = d.g.pose();
		p.pushMatrix();
		p.translate(center ? x + (w - m.w * s) / 2 : x, y + (h - m.h * s) / 2);
		p.scale(s, s);
		try {
			m.frame(d, true);
		} catch (RuntimeException | LinkageError e) {
			dev.fgf.core.Safe.failed(m, e);
		} finally {
			p.popMatrix();
		}
	}

	private static boolean layout(HudModule m, Draw d, boolean demo) {
		try {
			return m.layout(d, demo);
		} catch (RuntimeException | LinkageError e) {
			dev.fgf.core.Safe.failed(m, e);
			return false;
		}
	}

	static void label(Draw d, String label, String value, float x, float y, int color) {
		String l = T.t(label);
		d.text(SdfFont.TEXT, l, x, y, 9, Theme.mix(color, Theme.accent, 0.65f));
		d.text(SdfFont.BOLD, value, x + d.width(SdfFont.TEXT, l, 9) + 4, y, 9, color);
	}

	static float labelWidth(Draw d, String label, String value) {
		return d.width(SdfFont.TEXT, T.t(label), 9) + 4 + d.width(SdfFont.BOLD, value, 9);
	}
}
