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

	/** A page or file below one of the official addresses: where a beta build may lie. */
	public static boolean build(String url) {
		if (url == null || !url.startsWith("https://") || url.contains("..") || !url.matches("[\\w:/.~+-]+")) return false; // no user part, query or escape
		for (String o : OFFICIAL) if (url.equals(o) || url.startsWith(o.endsWith("/") ? o : o + "/")) return true;
		return url.equals("https://modrinth.com/mod/atomic-client") || url.startsWith("https://modrinth.com/mod/atomic-client/");
	}

	public static void open(Screen back, String url) {
		if (!official(url) && !build(url)) {
			Toasts.bad(T.t("This address is not allowed"));
			return;
		}
		ConfirmLinkScreen.confirmLinkNow(back, URI.create(url));
	}
}
