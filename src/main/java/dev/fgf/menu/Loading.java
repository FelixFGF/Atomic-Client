package dev.fgf.menu;

import dev.fgf.core.T;
import dev.fgf.ui.Anim;
import dev.fgf.ui.Draw;
import dev.fgf.ui.Icons;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** One loading picture for everything the game waits for. It keeps moving while the game changes from one waiting screen to the next. */
public final class Loading {
	private static final String[] TIPS = {"Right shift moves the HUD and leads to all settings.", "Hold C to zoom, the mouse wheel zooms further.", "Press N for your waypoints.", "Drag HUD parts where you want them: settings, Move the HUD.",
			"Every effect can be switched off on the page Effects.", "Escape has Switch server, so you never need the title screen."};
	private static final Draw DRAW = new Draw();
	private static String target = "", status = "";
	private static float age, bar, veil;
	private static long last;
	private static int tip;

	private Loading() {
	}

	public static boolean active() {
		return Scenes.module != null && Scenes.module.on() && Scenes.module.loading.v;
	}

	/** Name of the place the player travels to. */
	static void to(String name) {
		target = name;
	}

	private static float step() {
		long now = System.nanoTime();
		float dt = (now - last) / 1e9f;
		if (last == 0 || dt > 1.5f) { // a new wait, not the next screen of the same one
			age = bar = 0;
			tip = (int) Math.floorMod(now / 1000, TIPS.length);
		}
		last = now;
		dt = Math.min(dt, 0.1f);
		age += dt;
		return dt;
	}

	/** progress below 0: unknown. */
	public static void draw(GuiGraphics g, Component what, float progress) {
		float dt = step();
		status = what == null ? "" : what.getString();
		bar = progress < 0 ? bar : Math.max(bar, bar + (progress - bar) * Math.min(1, dt * 9));
		veil = 1;
		if (Minecraft.getInstance().level == null) Scenes.show(1.25f);
		paint(g, 1, progress < 0 && bar < 0.01f);
	}

	/** After arriving: the picture opens to the world. Called with the HUD. */
	public static void leave(GuiGraphics g) {
		if (veil <= 0 || !active()) return;
		float dt = Math.min(0.05f, (System.nanoTime() - last) / 1e9f);
		last = System.nanoTime();
		veil = Anim.enabled ? veil - dt / 0.6f : 0;
		bar = 1;
		age += dt;
		if (veil > 0) paint(g, Anim.inOut(veil), false);
		else target = "";
	}

	private static void paint(GuiGraphics g, float a, boolean unknown) {
		Draw d = DRAW;
		float k = g.guiHeight() / 540f, w = g.guiWidth() / k, h = 540, cx = w / 2, cy = h * 0.43f;
		var pose = g.pose();
		pose.pushMatrix();
		pose.scale(k, k);
		d.begin(g);
		d.alpha = a;
		boolean world = Minecraft.getInstance().level != null;
		d.rect(-1, -1, w + 2, h + 2, 0, world ? 0xFF0C0D13 : 0x9A0A0B10);
		float in = Anim.enabled ? Anim.outCubic(Anim.clamp01(age / 0.5f)) : 1, open = 1 + (1 - a) * 1.6f;
		// the atom: three orbits that turn, electrons run on them
		for (int o = 0; o < 3; o++) {
			float turn = o * Mth.PI / 3 + (Anim.enabled ? age * 0.35f : 0), rx = 62 * in * open, ry = 23 * in * open, px = 0, py = 0;
			for (int i = 0; i <= 48; i++) {
				float t = i * Mth.TWO_PI / 48, ex = Mth.cos(t) * rx, ey = Mth.sin(t) * ry, x = cx + ex * Mth.cos(turn) - ey * Mth.sin(turn), y = cy + ex * Mth.sin(turn) + ey * Mth.cos(turn);
				if (i > 0) d.line(px, py, x, y, 1.5f, Theme.alpha(Theme.logo, 0.55f));
				px = x;
				py = y;
			}
			for (int tail = 0; tail < 7; tail++) {
				float t = age * 2.6f + o * 2.1f - tail * 0.075f, ex = Mth.cos(t) * rx, ey = Mth.sin(t) * ry, x = cx + ex * Mth.cos(turn) - ey * Mth.sin(turn), y = cy + ex * Mth.sin(turn) + ey * Mth.cos(turn);
				d.circle(x, y, 3.8f - tail * 0.45f, Theme.alpha(tail == 0 ? 0xFFFFFFFF : Theme.logo, 1 - tail / 7f));
			}
		}
		float beat = 1 + 0.08f * Mth.sin(age * 3.2f);
		d.glow(cx - 8, cy - 8, 16, 16, 8, 22, Theme.alpha(Theme.logo, 0.6f));
		d.circle(cx, cy, 8.5f * beat * in * open, 0xFFFFFFFF);
		String title = target.isEmpty() ? "ATOMIC" : target;
		float ty = cy + 96;
		d.center(SdfFont.WIDE, d.fit(SdfFont.WIDE, title, 21, w * 0.8f), cx, ty + 8 * (1 - in), 21, 0xFFFFFFFF);
		d.center(SdfFont.TEXT, d.fit(SdfFont.TEXT, status, 10, w * 0.8f), cx, ty + 30, 10, 0xC8FFFFFF);
		float bw = 220, bx = cx - bw / 2, by = ty + 54;
		d.rect(bx, by, bw, 5, 2.5f, 0x26FFFFFF);
		if (unknown) {
			float p = Mth.frac(age * 0.7f), l = Math.max(0, p * 1.4f - 0.4f), r = Math.min(1, p * 1.4f);
			d.rect(bx + bw * l, by, bw * (r - l), 5, 2.5f, Theme.accent);
		} else {
			float done = bw * Anim.clamp01(bar);
			if (done >= 5) d.glow(bx + done - 5, by, 5, 5, 2.5f, 9, Theme.alpha(Theme.accent, 0.6f));
			d.rect(bx, by, done, 5, 2.5f, Theme.accent);
		}
		d.center(SdfFont.TEXT, T.t(TIPS[tip]), cx, h - 44, 9, 0x90FFFFFF);
		d.alpha = 1;
		d.flush();
		pose.popMatrix();
	}
}
