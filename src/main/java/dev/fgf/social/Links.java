package dev.fgf.social;

import dev.fgf.core.T;
import dev.fgf.ui.Toasts;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;

import java.net.URI;
import java.util.Set;

/** The only web addresses the buttons of the client may open. The game always shows the full address and asks first. */
public final class Links {
	public static final String DISCORD = "https://dsc.gg/atomic-client", MODRINTH = "https://modrinth.com/project/atomic-client";
	private static final Set<String> OFFICIAL = Set.of(DISCORD, MODRINTH, "https://atomic-relay.felixfgf-live.workers.dev/", "https://atomic-mc.netlify.app/");

	private Links() {
	}

	public static boolean official(String url) {
		return OFFICIAL.contains(url);
	}

	public static void open(Screen back, String url) {
		if (!official(url)) {
			Toasts.bad(T.t("This address is not allowed"));
			return;
		}
		ConfirmLinkScreen.confirmLinkNow(back, URI.create(url));
	}
}
