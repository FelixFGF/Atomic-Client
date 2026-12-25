package dev.fgf.setup;

import dev.fgf.core.Permission;
import dev.fgf.core.T;
import dev.fgf.ui.Page;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;

/** One yes or no for everything that leaves the game. */
public final class Consent implements Page {
	@Override
	public String title() {
		return "Permissions";
	}

	@Override
	public String words() {
		return "permission erlaubnis spotify discord";
	}

	public static int open() {
		int n = 0;
		for (Permission p : Permission.values()) if (!p.decided()) n++;
		return n;
	}

	public static int granted() {
		int n = 0;
		for (Permission p : Permission.values()) if (p.granted()) n++;
		return n;
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		u.wrap(SdfFont.TEXT, T.t("The client only does what you allow here. You can change every answer at any time, it counts at once."), x, y - 4, 9.2f, w - 170, 12, Theme.MUTED);
		if (u.button("setup-again", T.t("Start the setup again"), x + w - 156, y - 5, 150, 21, false)) net.minecraft.client.Minecraft.getInstance().setScreen(new SetupScreen(net.minecraft.client.Minecraft.getInstance().level == null ? new dev.fgf.menu.MenuScreen() : null));
		list(u, x, y + 24, w, h - 24);
	}

	static void list(Ui u, float x, float y, float w, float h) {
		float row = 64;
		Permission[] all = Permission.values();
		float off = u.scroll(Ui.id("consent", 0), x, y, w, h, all.length * row);
		u.scissor(x, y, w, h);
		for (int i = 0; i < all.length; i++) {
			Permission p = all[i];
			float ry = y + i * row - off, tw = w - 150;
			if (ry < y - row || ry > y + h) continue;
			u.rect(x, ry, w - 6, row - 5, Theme.R, Theme.wash(p.decided() ? 0x10 : 0x22));
			u.text(SdfFont.BOLD, T.t(p.title), x + 11, ry + 7, 10.5f, Theme.TEXT);
			float used = u.wrap(SdfFont.TEXT, T.t(p.what), x + 11, ry + 22, 8.4f, tw, 11, Theme.MUTED);
			u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t(p.where), 8.4f, tw), x + 11, ry + 22 + Math.min(used, 22) + 1, 8.4f, Theme.FAINT);
			boolean yes = p.granted(), no = p.decided() && !yes;
			if (choice(u, "no" + i, T.t("No"), x + w - 124, ry + 19, no)) p.set(false);
			if (choice(u, "yes" + i, T.t("Yes"), x + w - 68, ry + 19, yes)) p.set(true);
		}
		u.endScissor();
	}

	private static boolean choice(Ui u, String key, String label, float x, float y, boolean on) {
		return u.button("consent-" + key, label, x, y, 50, 21, on) && !on;
	}
}
