package dev.fgf.menu;

import dev.fgf.core.T;
import dev.fgf.setup.Modrinth;
import dev.fgf.social.Links;
import dev.fgf.ui.FgfScreen;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import net.minecraft.client.gui.screens.Screen;

/** A newer version is on Modrinth: install it now or be asked again in two days. Nothing is downloaded before the click. */
public final class UpdateScreen extends FgfScreen {
	private final Modrinth.Release next;
	private volatile long done = -1; // bytes loaded, -1 = not started
	private volatile String problem;
	private volatile boolean installed;

	public UpdateScreen(Screen parent, Modrinth.Release next) {
		super("Update available", parent);
		this.next = next;
	}

	private void install() {
		done = 0;
		problem = null;
		Modrinth.POOL.submit(() -> {
			try {
				Modrinth.install(next, n -> done = n);
				installed = true;
			} catch (Exception e) {
				problem = e.getMessage() == null ? e.toString() : e.getMessage();
				done = -1;
			}
		});
	}

	@Override
	protected void draw(float in) {
		boolean beta = next.file() == null;
		float w = 400, h = 214, x = (vw - w) / 2, y = (vh - h) / 2;
		ui.rect(x, y, w, h, 14, 0xF2101119);
		ui.text(SdfFont.BOLD, T.t("Update available") + "  " + next.version(), x + 20, y + 18, 14, Theme.TEXT);
		String say = installed ? T.t("Installed. It starts with the next launch of the game.")
				: problem != null ? problem
				: done >= 0 ? T.t("Downloading") + "... " + (next.size() > 0 ? Math.min(100, done * 100 / next.size()) : 0) + " %"
				: beta ? T.t("A beta build for testers. The browser opens this address after you confirm it:") + "\n" + next.url()
				: T.t("Downloaded from Modrinth and checked. The old file is set aside when the game closes.");
		ui.wrap(SdfFont.TEXT, say, x + 20, y + 46, 9.5f, w - 40, 13, installed ? Theme.GOOD : problem != null ? Theme.BAD : Theme.MUTED);
		if (done >= 0 && !installed) {
			ui.rect(x + 20, y + 96, w - 40, 8, 4, Theme.wash(0x22));
			ui.rect(x + 20, y + 96, Math.max(8, (w - 40) * (next.size() > 0 ? Math.min(1f, (float) done / next.size()) : 0)), 8, 4, Theme.accent);
		}
		if (installed) {
			if (ui.button("update-quit", T.t("Close the game now"), x + 20, y + 130, w - 40, 30, true)) minecraft.stop();
			if (ui.button("update-on", T.t("Keep playing"), x + 20, y + 168, w - 40, 26, false)) onClose();
		} else if (done < 0) {
			if (ui.button("update-now", T.t(beta ? "Open the beta build" : "Update now"), x + 20, y + 130, w - 40, 30, true)) {
				if (beta) Links.open(this, next.url());
				else install();
			}
			if (ui.button("update-later", T.t("Remind me in 2 days"), x + 20, y + 168, w - 40, 26, false)) {
				dev.fgf.social.UpdateCheck.later();
				onClose();
			}
			if (problem != null && ui.button("update-page", T.t("Open Modrinth"), x + 20, y + 102, w - 40, 22, false)) Links.open(this, Links.MODRINTH);
		}
	}
}
