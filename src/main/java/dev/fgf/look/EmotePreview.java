package dev.fgf.look;

import dev.fgf.menu.Figure;
import dev.fgf.ui.FgfScreen;
import dev.fgf.ui.Ui;

/** An emote shown on the own skin. Draws a copy of the outfit: nothing is played and nobody else sees it. */
final class EmotePreview {
	private final Figure figure = new Figure();
	private Outfit copy;

	void draw(Ui u, Emotes.Emote e, float x, float y, float w, float h) {
		if (copy == null || !copy.emote.equals(e.id)) {
			copy = Outfit.decode(Wear.own.encode(), null);
			copy.emote = e.id;
			copy.since = System.nanoTime();
		}
		if (e.length > 0 && (System.nanoTime() - copy.since) / 1e9f > e.length) copy.since = System.nanoTime();
		figure.wear = copy;
		float small = h / e.camera; // cars need the room a camera further away would give them
		figure.draw(u.g, x + (w - small * 0.6f) / 2, y + (h - small) / 2, small * 0.6f, small, FgfScreen.unit, u.mx, u.my, u.dt);
	}
}
