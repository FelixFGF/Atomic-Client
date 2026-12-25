package dev.fgf.hud;

import dev.fgf.ui.Draw;

/** Labels that sit on world positions, drawn below the HUD parts. */
final class Overlays {
	private Overlays() {
	}

	static void draw(Draw d, float vw, float vh, float partial) {
		Waypoints.labels(d, vw, vh);
	}
}
