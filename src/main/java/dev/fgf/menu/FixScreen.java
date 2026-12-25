package dev.fgf.menu;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.fgf.core.T;
import dev.fgf.ui.FgfScreen;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Toasts;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Util;

import java.net.URI;
import java.util.Locale;

/**
 * "The background looks wrong": says which graphics card and driver run, leads to the driver page of its maker and offers the still picture.
 * The client does not download or start installers itself: a mod that runs programs from the internet is a risk for its users, and a driver is for its maker to install.
 */
public final class FixScreen extends FgfScreen {
	public FixScreen(Screen parent) {
		super("Fix the background", parent);
	}

	/** The page where the maker of this card offers the driver. */
	static String driverPage(String card) {
		String c = card.toLowerCase(Locale.ROOT);
		if (c.contains("nvidia") || c.contains("geforce")) return "https://www.nvidia.com/Download/index.aspx";
		if (c.contains("amd") || c.contains("radeon") || c.contains("ati ")) return "https://www.amd.com/en/support/download/drivers.html";
		if (c.contains("intel")) return "https://www.intel.com/content/www/us/en/support/detect.html";
		return "ms-settings:windowsupdate";
	}

	@Override
	protected void draw(float in) {
		var d = RenderSystem.getDevice();
		float w = 420, h = 236, x = (vw - w) / 2, y = (vh - h) / 2;
		ui.rect(x, y, w, h, 14, 0xF2101119);
		ui.text(SdfFont.BOLD, T.t("Fix the background"), x + 20, y + 18, 14, Theme.TEXT);
		ui.text(SdfFont.TEXT, ui.fit(SdfFont.TEXT, T.t("Graphics card") + ": " + d.getRenderer(), 9.5f, w - 40), x + 20, y + 44, 9.5f, Theme.MUTED);
		ui.text(SdfFont.TEXT, ui.fit(SdfFont.TEXT, T.t("Driver") + ": " + d.getVersion(), 9.5f, w - 40), x + 20, y + 58, 9.5f, Theme.MUTED);
		String say = Scenes.weak() ? "Windows has no real graphics driver for this PC. Install the driver of the maker, until then a still picture is shown."
				: "An old graphics driver is the usual reason. Get the newest one from its maker, install it and restart the PC. Close the game first: the screen can go black while installing.";
		ui.wrap(SdfFont.TEXT, T.t(say), x + 20, y + 78, 9.2f, w - 40, 12, Theme.TEXT);
		if (ui.button("fix-driver", T.t("Open the driver page"), x + 20, y + 128, w - 40, 24, true)) Util.getPlatform().openUri(URI.create(driverPage(d.getVendor() + " " + d.getRenderer())));
		// without a driver there is nothing to try: the still picture is shown anyway
		if (!Scenes.weak() && ui.button("fix-still", T.t(Scenes.still() ? "Try the moving background again" : "Use a still picture (works without a graphics card)"), x + 20, y + 158, w - 40, 24, false)) {
			Scenes.module.still.v = !Scenes.module.still.v;
			dev.fgf.core.Config.save();
			if (!Scenes.module.still.v) Toasts.info(Scenes.repair());
		}
		if (ui.button("fix-close", T.t("Close"), x + 20, y + 196, w - 40, 22, false)) onClose();
	}
}
