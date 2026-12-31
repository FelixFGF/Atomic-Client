package dev.fgf.menu;

import dev.fgf.core.Permission;
import dev.fgf.core.T;
import dev.fgf.social.Beta;
import dev.fgf.social.Links;
import dev.fgf.ui.FgfScreen;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** "Closed beta": nothing else opens before the relay says this player is a tester. Escape does not close it. */
public final class BetaGate extends FgfScreen {
	private long asked;
	private boolean leaving;

	public BetaGate() {
		super("Closed beta", null);
	}

	/** Called for every screen the game wants to open: while the entrance is locked only this one, the link screens and the first setup may open. */
	public static Screen guard(Screen next) {
		if (!Beta.locked()) return next;
		var mc = Minecraft.getInstance();
		if (next instanceof BetaGate || next instanceof LinkScreen || next instanceof net.minecraft.client.gui.screens.ConfirmLinkScreen || next != null && next.getClass().getName().startsWith("dev.fgf.setup")) return next;
		return mc.screen instanceof BetaGate g ? g : new BetaGate();
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}

	@Override
	public void onClose() {
		if (leaving) super.onClose();
	}

	@Override
	protected void draw(float in) {
		var mc = Minecraft.getInstance();
		boolean allowed = Permission.RELAY.granted();
		long now = System.currentTimeMillis();
		if (allowed && now - asked > 15_000) {
			asked = now;
			Beta.check();
		}
		Beta.Entry e = allowed ? Beta.now() : Beta.Entry.OFFLINE;
		if (e == Beta.Entry.IN && !leaving) {
			leaving = true;
			mc.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
			return;
		}
		float w = 440, h = 300, x = (vw - w) / 2, y = (vh - h) / 2;
		ui.rect(x, y, w, h, 14, 0xF2101119);
		ui.text(SdfFont.BOLD, T.t("Closed beta"), x + 20, y + 18, 16, Theme.TEXT);
		String say = !allowed ? T.t("Atomic friends must be allowed to check your beta access.") : switch (e) {
			case LINK -> T.t("This version is for beta testers. Link your Discord account first.");
			case ROLE -> T.t("Your Discord @%s does not have the Beta Tester role yet. Apply in our Discord.").formatted(Beta.tag);
			case CHECKING -> T.t("Checking") + "...";
			default -> T.t("Relay not reachable. Try again.");
		};
		ui.wrap(SdfFont.TEXT, say, x + 20, y + 52, 11, w - 40, 15, e == Beta.Entry.CHECKING ? Theme.MUTED : Theme.BAD);
		float by = y + 120, bw = w - 40;
		if (!allowed) {
			if (ui.button("beta-allow", T.t("Allow Atomic friends"), x + 20, by, bw, 28, true)) Permission.RELAY.set(true);
		} else {
			if (e == Beta.Entry.LINK && ui.button("beta-link", T.t("Link Discord"), x + 20, by, bw, 28, true)) mc.setScreen(new LinkScreen(this));
			if (ui.button("beta-again", T.t("Check again"), x + 20, by + 36, bw, 28, e != Beta.Entry.LINK)) {
				asked = now;
				Beta.check();
			}
		}
		if (ui.button("beta-discord", T.t("Open Discord"), x + 20, by + 72, bw, 28, false)) Links.open(this, Links.DISCORD);
		if (ui.button("beta-quit", T.t("Quit game"), x + 20, by + 108, bw, 28, false)) mc.stop();
	}
}
