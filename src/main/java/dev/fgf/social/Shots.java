package dev.fgf.social;

import dev.fgf.core.T;
import dev.fgf.menu.Pictures;
import dev.fgf.ui.FgfScreen;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Toasts;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

import java.net.URI;
import java.util.regex.Pattern;

/**
 * Shared pictures in the game chat: the link never goes to the Minecraft server. The relay passes it to the Atomic players who are on
 * the same server, everybody else sees nothing. A click shows the picture in the game.
 */
public final class Shots {
	private static final Pattern LINK = Pattern.compile("https?://[^\\s\"<>]+/p/\\w{12}");
	/** After a link of "Send to chat" in the own message line. */
	private static final String SEND = "#send";

	private Shots() {
	}

	public static void register() {
		ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
			var m = LINK.matcher(message);
			while (m.find()) if (Chats.picture(m.group())) {
				send(m.group());
				return false;
			}
			return true;
		});
	}

	private static void send(String link) {
		if (!Relay.connected()) {
			Toasts.bad(T.t("Not sent: Atomic friends is not connected"));
			return;
		}
		Relay.picture(link);
		line(Component.literal(T.t("You sent a picture to Atomic players here")), link);
	}

	/** Called by the line to the relay. */
	static void receive(String name, String link) {
		if (Chats.picture(link)) line(Component.literal(name + " " + T.t("sent a picture")), link);
	}

	private static void line(Component what, String link) {
		Minecraft.getInstance().gui.getChat().addMessage(Component.literal("[Atomic] ").withColor(0xA294FF).append(what.copy().withColor(0xECEEFF))
				.append(Component.literal("  [" + T.t("Open") + "]").withStyle(s -> s.withColor(0x6FE08A).withClickEvent(new ClickEvent.OpenUrl(URI.create(link))))));
	}

	/** The line under an own shared picture that sends it to the chat. */
	public static ClickEvent sendClick(String link) {
		return new ClickEvent.OpenUrl(URI.create(link + SEND));
	}

	/** A click on a link: our own pictures open in the game. True if handled. */
	public static boolean click(URI uri) {
		String s = uri.toString();
		boolean send = s.endsWith(SEND);
		if (send) s = s.substring(0, s.length() - SEND.length());
		if (!Chats.picture(s)) return false;
		if (send) send(s);
		else {
			var mc = Minecraft.getInstance();
			mc.setScreen(new View(mc.screen, s));
		}
		return true;
	}

	private static final class View extends FgfScreen {
		private final String link;

		View(Screen parent, String link) {
			super("Picture", parent);
			this.link = link;
		}

		@Override
		protected void draw(float in) {
			ui.alpha = Math.clamp(in, 0, 1);
			ui.rect(-2, -2, vw + 4, vh + 4, 0, 0xD0060B0E);
			var tex = Pictures.get("chat:" + link, () -> Chats.fetch(link));
			if (tex == null) ui.center(SdfFont.TEXT, T.t("Loading the picture. If nothing comes, it has been deleted."), vw / 2, vh / 2, 10, Theme.MUTED);
			else {
				float aspect = Pictures.aspect("chat:" + link), w = Math.min(vw - 60, (vh - 80) * aspect), h = w / aspect;
				ui.image(tex, (vw - w) / 2, (vh - h) / 2 - 12, w, h, 8, 0xFFFFFFFF);
			}
			if (ui.button("shot-close", T.t("Close"), vw / 2 - 50, vh - 34, 100, 22, false)) onClose();
		}
	}
}
