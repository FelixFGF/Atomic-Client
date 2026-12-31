package dev.fgf.hud;

import dev.fgf.core.Module;
import dev.fgf.ui.Draw;
import dev.fgf.ui.Theme;

/** Lets the HUD editor move, size and hide one part of the game's own HUD (hearts, hunger, air, XP, item name, boss bar...). Exists only inside the editor. */
final class PlacePart extends HudModule {
	private final Places.Place place;

	PlacePart(Places.Place place) {
		super("edit_part_" + place.kind, place.name(), Cost.NONE, Risk.SAFE, place.show.v, 0.5f, 0.9f, "A part of the game's HUD. Drag it, size it with the wheel, remove it with the cross.");
		this.place = place;
	}

	@Override
	protected Module subject() {
		return Places.self;
	}

	@Override
	public float scale() {
		return place.scale.f();
	}

	@Override
	public void scaleBy(double d) {
		place.scale.set(place.scale.v + d);
	}

	@Override
	protected void onToggle(boolean on) {
		if (place != null) place.show.v = on;
	}

	@Override
	void resetPlace() {
		place.reset();
	}

	/** Units of the editor per unit of the game. */
	private static float unit(float vh) {
		return vh / Math.max(1, mc().getWindow().getGuiScaledHeight()) * dev.fgf.view.View.hudFactor();
	}

	private float gameLeft(float gw, float gh) {
		return place.left((int) gw, (int) gh) + place.moveX.f();
	}

	private float gameTop(float gw, float gh) {
		return place.top((int) gw, (int) gh) + place.moveY.f();
	}

	@Override
	void load(float vw, float vh) {
		float k = unit(vh);
		w = place.width() * k;
		h = place.height() * k;
		x.v = Math.clamp(gameLeft(vw / k, vh / k) * k / Math.max(1, vw - w * scale()), 0, 1);
		y.v = Math.clamp(gameTop(vw / k, vh / k) * k / Math.max(1, vh - h * scale()), 0, 1);
	}

	@Override
	void store(float vw, float vh) {
		float k = unit(vh);
		place.moveX.set(place.moveX.v + x.v * (vw - w * scale()) / k - gameLeft(vw / k, vh / k));
		place.moveY.set(place.moveY.v + y.v * (vh - h * scale()) / k - gameTop(vw / k, vh / k));
	}

	@Override
	protected boolean layout(Draw d, boolean demo) {
		return true;
	}

	@Override
	protected void paint(Draw d, boolean demo) {
		d.rect(0, 0, w, h, 2, Theme.alpha(0xFFFFFFFF, 0.10f)); // the real one may not be on screen: air, boss bar, a message
	}
}
