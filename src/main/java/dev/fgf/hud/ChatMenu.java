package dev.fgf.hud;

import dev.fgf.core.T;
import dev.fgf.ui.Draw;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Toasts;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Right click on a message: copy it, mark single words, translate them or answer the sender. */
final class ChatMenu {
	private static final int W = 230, LINE = 11;
	private static final Draw DRAW = new Draw();

	private record Word(String text, int x, int y, int w) {
	}

	private final ChatScreen screen;
	private final int height;
	private final List<Word> words = new ArrayList<>();
	private final java.util.BitSet marked = new java.util.BitSet();
	private String message;
	private int left, top, textEnd;

	private ChatMenu(ChatScreen s, int h) {
		screen = s;
		height = h;
	}

	static void attach(ChatScreen s, int h) {
		var m = new ChatMenu(s, h);
		ScreenEvents.afterRender(s).register((x, g, mx, my, dt) -> m.draw(g, mx, my));
		ScreenMouseEvents.allowMouseClick(s).register((x, e) -> m.click(e.x(), e.y(), e.button()));
	}

	private void open(String text, double x, double y) {
		message = text;
		marked.clear();
		words.clear();
		var font = Minecraft.getInstance().font;
		left = (int) Math.min(x, screen.width - W - 4);
		int cx = 0, cy = 0;
		for (String s : text.split(" +")) {
			int w = Math.min(W - 16, font.width(s));
			if (cx + w > W - 16 && cx > 0) {
				cx = 0;
				cy += LINE;
			}
			if (cy > 8 * LINE) break;
			words.add(new Word(s, cx, cy, w));
			cx += w + 4;
		}
		textEnd = cy + LINE;
		top = (int) Math.clamp(y - textEnd - 30, 4, Math.max(4, height - textEnd - 40));
	}

	/** The marked words, or the whole message. */
	private String picked() {
		if (marked.isEmpty()) return message;
		var b = new StringBuilder();
		marked.stream().forEach(i -> b.append(b.isEmpty() ? "" : " ").append(words.get(i).text));
		return b.toString();
	}

	private String[] actions() {
		return Chat.sender(message) == null ? new String[]{"Copy", "Translate", "Close"} : new String[]{"Copy", "Translate", "Reply", "Close"};
	}

	private void draw(GuiGraphics g, int mx, int my) {
		if (message == null) return;
		var font = Minecraft.getInstance().font;
		int h = textEnd + 34;
		DRAW.begin(g);
		DRAW.glass(left, top, W, h, 4, Theme.glass(0xEC));
		for (int i = 0; i < words.size(); i++) {
			Word w = words.get(i);
			if (marked.get(i)) DRAW.rect(left + 7 + w.x, top + 7 + w.y, w.w + 2, LINE - 1, 2, Theme.alpha(Theme.accent, 0.7f));
		}
		var names = actions();
		float bw = (W - 16f - (names.length - 1) * 4) / names.length;
		for (int i = 0; i < names.length; i++) {
			float x = left + 8 + i * (bw + 4), y = top + h - 21;
			DRAW.rect(x, y, bw, 15, 3, Theme.wash(mx >= x && mx < x + bw && my >= y && my < y + 15 ? 0x44 : 0x20));
			DRAW.center(SdfFont.BOLD, T.t(names[i]), x + bw / 2, y + 4, 7.5f, Theme.TEXT);
		}
		DRAW.flush();
		for (Word w : words) g.drawString(font, w.text, left + 8 + w.x, top + 8 + w.y, 0xFFFFFFFF, true);
	}

	/** Returns false if the click was used. */
	private boolean click(double mx, double my, int button) {
		var mc = Minecraft.getInstance();
		if (button == 1) {
			String text = ((Chat.Lines) mc.gui.getChat()).fgf$at(mx, my);
			if (text == null) {
				message = null;
				return true;
			}
			open(text, mx, my);
			return false;
		}
		if (message == null || button != 0) return true;
		int h = textEnd + 34;
		if (mx < left || mx >= left + W || my < top || my >= top + h) {
			message = null;
			return true;
		}
		for (int i = 0; i < words.size(); i++) {
			Word w = words.get(i);
			if (mx >= left + 7 + w.x && mx < left + 10 + w.x + w.w && my >= top + 7 + w.y && my < top + 6 + w.y + LINE) {
				marked.flip(i);
				return false;
			}
		}
		if (my < top + h - 21) return false;
		var names = actions();
		int i = Math.clamp((int) ((mx - left - 8) / ((W - 16f + 4) / names.length)), 0, names.length - 1);
		switch (names[i]) {
			case "Copy" -> {
				mc.keyboardHandler.setClipboard(picked());
				Toasts.info(T.t("Message copied"));
			}
			// the game shows the address and asks before the browser opens, so nothing leaves without a yes
			case "Translate" -> net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(screen, URI.create("https://translate.google.com/?sl=auto&tl="
					+ mc.getLanguageManager().getSelected().split("_")[0] + "&op=translate&text=" + URLEncoder.encode(picked(), StandardCharsets.UTF_8)));
			case "Reply" -> {
				String said = Chat.quote(picked());
				screen.insertText("@" + Chat.sender(message) + " (\"" + (said.length() > 30 ? said.substring(0, 30) + "..." : said).replace('§', ' ') + "\") ", true);
			}
			default -> {
			}
		}
		message = null;
		return false;
	}
}
