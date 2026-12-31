package dev.fgf.cars;

import dev.fgf.FgfClient;
import dev.fgf.core.T;
import dev.fgf.ui.Page;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;
import net.minecraft.client.Minecraft;

/** All cars: what they can do, put one down, open it, take it away. */
public final class Garage implements Page {
	private int shown;

	@Override
	public String title() {
		return "Garage";
	}

	@Override
	public String words() {
		return "car cars auto autos gt sedan hyper gullwing sportwagen drive fahren vehicle fahrzeug";
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		Cars m = Cars.module;
		Spec s = Spec.READY[shown];
		float list = Math.min(190, w * 0.36f), pw = w - list - 12, ph = Math.min(pw * 9 / 16, h - 74);
		var tex = Minecraft.getInstance().getTextureManager().getTexture(FgfClient.id("textures/cars/" + s.id() + ".png"));
		u.rect(x, y, pw, ph, Theme.R, 0xFF0B141A);
		u.image(tex.getTextureView(), x + (pw - ph * 16 / 9) / 2, y, ph * 16 / 9, ph, Theme.R, 0xFFFFFFFF);
		u.gradV(x, y + ph - 40, pw, 40, 0, 0x000B141A, 0xF00B141A);
		u.text(SdfFont.WIDE, s.name(), x + 12, y + ph - 22, 13, 0xFFFFFFFF);
		if (Spec.READY.length > 1) {
			if (u.button("car-back", "<", x + pw - 54, y + ph - 26, 20, 20, false)) shown = Math.floorMod(shown - 1, Spec.READY.length);
			if (u.button("car-next", ">", x + pw - 28, y + ph - 26, 20, 20, false)) shown = (shown + 1) % Spec.READY.length;
		}
		String[][] facts = {{"Power", Math.round(power(s) * 1.36f) + " PS"}, {"Limiter", Math.round(s.redline()) + " rpm"}, {"Weight", Math.round(s.mass()) + " kg"}, {"Gears", String.valueOf(s.gears().length)}};
		float fw = pw / facts.length;
		for (int i = 0; i < facts.length; i++) {
			u.text(SdfFont.BOLD, facts[i][1], x + i * fw, y + ph + 9, 11, Theme.TEXT);
			u.text(SdfFont.TEXT, T.t(facts[i][0]), x + i * fw, y + ph + 23, 7.5f, Theme.MUTED);
		}
		boolean ok = Cars.allowed() && m.on();
		int tier = Cars.locked(s.id());
		if (tier > 0) u.wrap(SdfFont.TEXT, T.t("Comes with tier %s of the Pass.").formatted(tier), x, y + ph + 42, 8.5f, pw, 11, Theme.MUTED);
		else if (ok) {
			if (u.button("car-put", T.t("Put it in front of me"), x, y + ph + 38, Math.min(170, pw), 24, true) && m.spawn(s.id()) != null) Minecraft.getInstance().setScreen(null);
		} else u.wrap(SdfFont.TEXT, T.t(m.on() ? "Cars drive in worlds you play yourself. Open a singleplayer world first." : "Switch on Cars in the settings below first."), x, y + ph + 42, 8.5f, pw, 11, Theme.MUTED);

		float lx = x + pw + 12, ly = y;
		u.text(SdfFont.BOLD, T.t("In this world"), lx, ly, 9.5f, Theme.TEXT);
		ly += 16;
		var p = Minecraft.getInstance().player;
		if (m.list().isEmpty() || p == null) {
			u.wrap(SdfFont.TEXT, T.t("No car here yet. The ones you put down stay where you park them."), lx, ly, 8.5f, list, 11, Theme.MUTED);
			return;
		}
		float off = u.scroll(Ui.id("car-list", 0), lx, ly, list, h - 16, m.list().size() * 50);
		u.scissor(lx, ly, list, h - 16);
		Parked gone = null, here = null, mend = null;
		for (int i = 0; i < m.list().size(); i++) {
			Parked c = m.list().get(i);
			float cy = ly + i * 50 - off;
			u.rect(lx, cy, list - 6, 44, Theme.R, Theme.wash(0x14));
			u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, c.car.spec.name(), 9, list - 60), lx + 8, cy + 6, 9, Theme.TEXT);
			u.right(SdfFont.TEXT, Math.round(Math.sqrt(p.distanceToSqr(c.car.x, c.car.y, c.car.z))) + " m", lx + list - 14, cy + 7, 8, Theme.MUTED);
			boolean broken = m.broken(c);
			float bw = (list - 26) / 3;
			if (u.button("car-here-" + i, T.t("Bring here"), lx + 6, cy + 21, broken ? bw : 76, 18, false)) here = c;
			if (u.button("car-gone-" + i, T.t("Remove"), broken ? lx + 10 + bw : lx + 86, cy + 21, broken ? bw : 60, 18, false)) gone = c;
			if (broken && u.button("car-mend-" + i, T.t("Repair"), lx + 14 + 2 * bw, cy + 21, bw, 18, true)) mend = c;
		}
		u.endScissor();
		if (gone != null) m.remove(gone);
		if (here != null) m.bring(here);
		if (mend != null && m.repair(mend) || here != null) Minecraft.getInstance().setScreen(null); // there is something to see
	}

	/** kW at the best point of the curve. */
	private static float power(Spec s) {
		float best = 0;
		for (float r = s.idle(); r <= s.redline(); r += 100) best = Math.max(best, s.torque(r) * r / 9549);
		return best;
	}
}
