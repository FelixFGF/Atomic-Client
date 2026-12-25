package dev.fgf.hud;

import dev.fgf.core.Module;
import dev.fgf.core.T;
import dev.fgf.ui.Draw;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import net.minecraft.world.scores.DisplaySlot;

/** Lets the HUD editor move the player list and the scoreboard, which the game draws itself. Exists only inside the editor. */
final class PanelPart extends HudModule {
	private final Vanilla.Panel panel;
	private final boolean list;
	private final int before;

	PanelPart(Vanilla.Panel panel) {
		super("edit_" + panel.id, panel.name, Cost.NONE, Risk.SAFE, panel.on() && panel.style.v != 3, 0.5f, 0.02f, panel.desc);
		this.panel = panel;
		list = panel == Vanilla.playerList;
		before = panel.style.v == 3 ? 1 : panel.style.v;
		w = list ? 330 : 150;
		h = list ? 120 : 112;
	}

	@Override
	protected Module subject() {
		return panel;
	}

	@Override
	public float scale() {
		return panel.size.f();
	}

	@Override
	public void scaleBy(double d) {
		panel.size.set(panel.size.v + d);
	}

	@Override
	protected void onToggle(boolean on) {
		if (panel == null) return; // called while the module is built
		if (on) panel.setEnabled(true);
		panel.style.v = on ? before : 3;
	}

	/** Top edge of the panel before it was moved. */
	private float gameTop(float vh) {
		return list ? 10 * vh / Math.max(1, mc().getWindow().getGuiScaledHeight()) : vh / 2 - h * scale() / 2;
	}

	@Override
	void load(float vw, float vh) {
		float mw = w * scale(), mh = h * scale(), px = list ? vw * (0.5f + panel.moveX.f() / 100) - mw / 2 : (panel.side.v == 1 ? 4 : vw - mw - 4) + vw * panel.moveX.f() / 100, py = gameTop(vh) + vh * panel.moveY.f() / 100;
		x.v = Math.clamp(px / Math.max(1, vw - mw), 0, 1);
		y.v = Math.clamp(py / Math.max(1, vh - mh), 0, 1);
	}

	@Override
	void store(float vw, float vh) {
		float mw = w * scale(), mh = h * scale(), px = x.f() * (vw - mw), py = y.f() * (vh - mh);
		if (list) panel.moveX.v = Math.clamp((px + mw / 2) / vw * 100 - 50, -50, 50);
		else {
			panel.side.v = px + mw / 2 < vw / 2 ? 1 : 0;
			panel.moveX.v = Math.clamp((px - (panel.side.v == 1 ? 4 : vw - mw - 4)) / vw * 100, -50, 50);
		}
		panel.moveY.v = Math.clamp((py - gameTop(vh)) / vh * 100, panel.moveY.min, panel.moveY.max);
	}

	@Override
	protected boolean layout(Draw d, boolean demo) {
		return true;
	}

	@Override
	protected void paint(Draw d, boolean demo) {
		if (!list && mc().level != null && mc().level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR) != null) return; // the real one is on screen
		if (panel.style.v == 1) d.glass(0, 0, w, h, panel.round.f(), Theme.glass(panel.strength.i() * 255 / 100));
		else if (panel.style.v == 0) d.rect(0, 0, w, h, 0, 0x60000000);
		if (panel.edge.v) d.ring(0, 0, w, h, panel.round.f(), 0.8f, Theme.accent);
		d.center(SdfFont.BOLD, T.t(name), w / 2, 7, 10, Theme.TEXT);
		int rows = list ? 5 : 7;
		for (int i = 0; i < rows * (list ? 2 : 1); i++) {
			float px = list ? 10 + i / rows * 160 : 10, py = 26 + i % rows * (list ? 17 : 12), pw = list ? 150 : w - 20;
			if (list) d.rect(px, py, pw, 14, 3, Theme.wash(0x18));
			d.rect(px + 4, py + 4, (list ? 60 : 50) + i * 13 % 40, 5, 2.5f, Theme.wash(0x70));
			d.rect(px + pw - 20, py + 4, 16, 5, 2.5f, list ? Theme.alpha(Theme.GOOD, 0.8f) : Theme.wash(0x50));
		}
	}
}
