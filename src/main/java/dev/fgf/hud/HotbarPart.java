package dev.fgf.hud;

import dev.fgf.core.Module;
import dev.fgf.ui.Draw;
import dev.fgf.ui.Theme;
import net.minecraft.world.entity.HumanoidArm;

/** Lets the HUD editor move the hotbar, or the slot of the other hand on its own. Exists only inside the editor. */
final class HotbarPart extends HudModule {
	private final boolean offhand;

	HotbarPart(boolean offhand) {
		super(offhand ? "edit_offhand" : "edit_hotbar", offhand ? "Offhand slot" : "Custom hotbar", Cost.NONE, Risk.SAFE, Vanilla.hotbar.on(), 0.5f, 1,
				offhand ? "The slot of your other hand." : "Your hotbar.");
		this.offhand = offhand;
	}

	@Override
	protected Module subject() {
		return Vanilla.hotbar;
	}

	@Override
	public float scale() {
		return (offhand ? Vanilla.hotbar.offScale : Vanilla.hotbar.scale).f();
	}

	@Override
	public void scaleBy(double d) {
		var s = offhand ? Vanilla.hotbar.offScale : Vanilla.hotbar.scale;
		s.set(s.v + d);
	}

	@Override
	void resetPlace() {
		var b = Vanilla.hotbar;
		for (var s : offhand ? new dev.fgf.core.Setting[]{b.offX, b.offY, b.offScale} : new dev.fgf.core.Setting[]{b.moveX, b.moveY, b.scale}) s.reset();
	}

	@Override
	protected void onToggle(boolean on) {
		if (Vanilla.hotbar != null) Vanilla.hotbar.setEnabled(on);
	}

	/** Units of the editor per unit of the game. */
	private static float unit(float vh) {
		return vh / Math.max(1, mc().getWindow().getGuiScaledHeight()) * dev.fgf.view.View.hudFactor();
	}

	private float gameLeft(float gw) {
		var bar = Vanilla.hotbar;
		if (!offhand) return gw / 2 - 91 + bar.moveX.f();
		boolean right = mc().player == null || mc().player.getMainArm() == HumanoidArm.RIGHT;
		return (right ? gw / 2 - 91 - 29 : gw / 2 + 91 + 7) + bar.moveX.f() + bar.offX.f();
	}

	private float gameTop(float gh) {
		return gh - 22 + Vanilla.hotbar.moveY.f() + (offhand ? Vanilla.hotbar.offY.f() : 0);
	}

	@Override
	void load(float vw, float vh) {
		float k = unit(vh);
		w = (offhand ? 22 : 182) * k;
		h = 22 * k;
		x.v = Math.clamp(gameLeft(vw / k) * k / Math.max(1, vw - w * scale()), 0, 1);
		y.v = Math.clamp(gameTop(vh / k) * k / Math.max(1, vh - h * scale()), 0, 1);
	}

	@Override
	void store(float vw, float vh) {
		float k = unit(vh), dx = (float) x.v * (vw - w * scale()) / k - gameLeft(vw / k), dy = (float) y.v * (vh - h * scale()) / k - gameTop(vh / k);
		if (Math.abs(dx) < 0.01f && Math.abs(dy) < 0.01f) return;
		var bar = Vanilla.hotbar;
		var mx = offhand ? bar.offX : bar.moveX;
		var my = offhand ? bar.offY : bar.moveY;
		mx.v = Math.clamp(mx.v + dx, mx.min, mx.max);
		my.v = Math.clamp(my.v + dy, my.min, my.max);
	}

	@Override
	protected boolean layout(Draw d, boolean demo) {
		return true;
	}

	@Override
	protected void paint(Draw d, boolean demo) {
		var mode = mc().gameMode;
		if (mode == null || offhand && mc().player != null && mc().player.getOffhandItem().isEmpty()) d.rect(0, 0, w, h, 4, Theme.alpha(0xFFFFFFFF, 0.25f)); // the real one is not on screen
	}
}
