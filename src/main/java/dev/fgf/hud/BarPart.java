package dev.fgf.hud;

import dev.fgf.core.Module;
import dev.fgf.ui.Draw;
import dev.fgf.ui.Theme;

/** Lets the HUD editor move one of the bars. The bars stand at the hotbar and use the scale of the game. Exists only inside the editor. */
final class BarPart extends HudModule {
	private final Bars.Bar bar;

	BarPart(Bars.Bar bar) {
		super("edit_" + bar.id, bar.name, Cost.NONE, Risk.SAFE, bar.on(), 0.5f, 0.9f, bar.desc);
		this.bar = bar;
	}

	@Override
	protected Module subject() {
		return bar;
	}

	@Override
	public float scale() {
		return 1;
	}

	@Override
	public void scaleBy(double d) {
		bar.width.set(bar.width.v * (1 + d));
		bar.height.set(bar.height.v * (1 + d));
	}

	@Override
	protected void onToggle(boolean on) {
		if (bar != null) bar.setEnabled(on);
	}

	/** Units of the editor per unit of the game. */
	private static float unit(float vh) {
		return vh / Math.max(1, mc().getWindow().getGuiScaledHeight()) * dev.fgf.view.View.hudFactor();
	}

	@Override
	void load(float vw, float vh) {
		float k = unit(vh);
		w = bar.width.f() * k;
		h = Math.max(6, bar.height.f() * k);
		x.v = Math.clamp(bar.left(vw / k) * k / Math.max(1, vw - w), 0, 1);
		y.v = Math.clamp(bar.top(vh / k) * k / Math.max(1, vh - h), 0, 1);
	}

	@Override
	void store(float vw, float vh) {
		float k = unit(vh);
		bar.moveX.v = Math.clamp(bar.moveX.v + x.v * (vw - w) / k - bar.left(vw / k), bar.moveX.min, bar.moveX.max);
		bar.moveY.v = Math.clamp(bar.moveY.v + y.v * (vh - h) / k - bar.top(vh / k), bar.moveY.min, bar.moveY.max);
	}

	@Override
	protected boolean layout(Draw d, boolean demo) {
		return true;
	}

	@Override
	protected void paint(Draw d, boolean demo) {
		var mode = mc().gameMode;
		if (bar.kind == 5) {
			d.flush();
			var pose = d.g.pose();
			pose.pushMatrix();
			pose.scale(w / bar.width.f(), w / bar.width.f());
			bar.totem(d.g, 0, 0, 7, false);
			pose.popMatrix();
			return;
		}
		if (mode == null || !mode.canHurtPlayer() || bar.kind == 2 || bar.kind == 4) d.rect(0, 0, w, h, bar.round.f(), Theme.alpha(bar.color.v, 0.6f)); // the real one is not on screen
	}
}
