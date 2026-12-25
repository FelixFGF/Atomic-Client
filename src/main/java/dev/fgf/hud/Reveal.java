package dev.fgf.hud;

import dev.fgf.ui.Anim;
import net.minecraft.client.gui.GuiGraphics;

/** Opening and closing of a panel. Turning round halfway starts from where the panel is. */
public final class Reveal {
	public static final String[] WAYS = {"From the nearest edge", "From above", "From below", "From the left", "From the right", "Grow", "Unfold", "None"};
	private float p;
	private long last;
	private boolean cut;

	/** Moves on by the time since the last call. Returns true while something is visible. */
	public boolean step(boolean want, int millis) {
		long now = System.nanoTime();
		// one slow frame (a big list loads its heads) must not jump over the whole animation
		float dt = last == 0 || now - last > 500_000_000L ? 0 : Math.min(60, (now - last) / 1e6f);
		if (last == 0 || now - last > 500_000_000L && !(want && p > 0)) p = 0; // an open panel stays open through a lag spike
		last = now;
		if (!Anim.enabled || millis <= 0) p = want ? 1 : 0;
		else p = Anim.clamp01(p + (want ? dt : -dt * 1.5f) / millis);
		return want || p > 0;
	}

	/** x and y are the middle of the upper edge of the panel. */
	public void begin(GuiGraphics g, int way, float x, float y, float size) {
		float w = g.guiWidth(), h = g.guiHeight(), away = 1 - Anim.outCubic(p), scale = size;
		if (way == 0) way = Math.abs(x / w - 0.5f) < 0.18f ? 1 : x < w / 2 ? 3 : 4;
		float dx = way == 3 ? -away * (x + w * 0.25f) : way == 4 ? away * (w - x + w * 0.25f) : 0, dy = way == 1 ? -away * 24 : way == 2 ? away * (h - y) : 0;
		if (way == 5) scale *= p >= 1 ? 1 : 0.6f + 0.4f * Anim.outBack(p);
		cut = (way == 6 || way == 1) && p < 1; // from above unfolds too: a long flight from off screen looked like popping up late
		if (cut) g.enableScissor(0, 0, Math.round(w), Math.max(1, Math.round(y - 4 + (h - y) * Anim.outCubic(p) * 0.8f)));
		g.pose().pushMatrix();
		g.pose().translate(x + dx, y + dy);
		g.pose().scale(scale, scale);
	}

	public void end(GuiGraphics g) {
		g.pose().popMatrix();
		if (cut) g.disableScissor();
		cut = false;
	}
}
