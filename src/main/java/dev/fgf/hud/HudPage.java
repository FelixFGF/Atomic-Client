package dev.fgf.hud;

import dev.fgf.core.T;
import dev.fgf.ui.Page;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;
import net.minecraft.client.Minecraft;

/** Switches for all HUD parts at a glance and the way into the editor. */
public final class HudPage implements Page {
	@Override
	public String title() {
		return "Layout";
	}

	@Override
	public String words() {
		return "move hud position verschieben";
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		var mc = Minecraft.getInstance();
		if (u.button(Ui.id("hud-edit", 0), T.t("Open HUD editor"), "move", x, y, 170, 28, true)) mc.setScreen(new HudEditor(mc.screen));
		u.text(SdfFont.TEXT, T.t("Click a picture for its settings. The editor moves parts directly on the screen."), x + 184, y + 9, 9, Theme.MUTED);
		var parts = Hud.parts();
		int cols = Math.max(2, (int) (w / 170));
		float ch = 84, cw = (w - (cols - 1) * 8 - 6) / cols, off = u.scroll(Ui.id("hud-parts", 0), x, y + 40, w, h - 40, (parts.size() + cols - 1) / cols * (ch + 8));
		u.scissor(x - 2, y + 38, w + 2, h - 38);
		for (int i = 0; i < parts.size(); i++) {
			HudModule m = parts.get(i);
			float cx = x + i % cols * (cw + 8), cy = y + 42 + i / cols * (ch + 8) - off;
			if (cy > y + h || cy + ch < y + 38) continue;
			boolean over = u.over(cx, cy, cw, ch) && u.my > y + 38;
			u.rect(cx, cy, cw, ch, Theme.R, Theme.glass(0x9A));
			u.ring(cx, cy, cw, ch, Theme.R, 0.7f, over ? Theme.accent : Theme.LINE);
			float before = u.alpha;
			u.alpha = before * (m.enabled() ? 1 : 0.45f);
			Hud.preview(u, m, cx + 8, cy + 6, cw - 16, ch - 36, true);
			u.alpha = before;
			u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t(m.name), 9.5f, cw - 50), cx + 11, cy + ch - 20, 9.5f, m.enabled() ? Theme.TEXT : Theme.MUTED);
			if (u.toggle(Ui.id("hud-part", i), m.enabled(), cx + cw - 36, cy + ch - 21)) m.setEnabled(!m.enabled());
			else if (u.hot(Ui.id("hud-open", i), cx, cy, cw, ch)) {
				u.click();
				dev.fgf.ui.OverlayScreen.show(m); // all its settings with the same picture
				break;
			}
		}
		u.endScissor();
	}
}
