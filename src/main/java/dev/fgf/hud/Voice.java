package dev.fgf.hud;

import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.ui.Draw;
import dev.fgf.ui.Icons;
import dev.fgf.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

/**
 * Own look for Simple Voice Chat if the player has it installed. Nothing of that mod is included or changed:
 * its pictures are recognised by name when they are drawn and own symbols are drawn in their place.
 */
public final class Voice extends Module {
	public static Voice self;
	private static final Draw DRAW = new Draw();
	private final Setting.Bool back = bool("back", "Dark spot behind the symbols", true);
	private final Setting.Bool own = bool("own_color", "Own colour", false);
	// a new id: the old one was on by default and took the icons away, so what is saved under it is not used any more
	private final Setting.Bool sign = bool("hide_signs", "Hide the signs of the mod on the screen", false);
	private final Setting.Color color = color("color", "Colour while speaking", 0xFF6FE3A5);

	public Voice() {
		super("voice", "Voice chat icons", Category.SOCIAL, Cost.NONE, Risk.SAFE, true, "Own symbols and panels for the mod Simple Voice Chat. Does nothing if you do not have that mod.");
		self = this;
	}

	public static boolean screen() {
		var s = Minecraft.getInstance().screen;
		return self != null && self.on() && s != null && s.getClass().getName().startsWith("de.maxhenkel.voicechat");
	}

	/** Dark text of the original panels would vanish on ours. */
	public static int text(int c) {
		if ((c >>> 24) == 0 || !screen()) return c;
		int light = ((c >> 16 & 255) * 3 + (c >> 8 & 255) * 6 + (c & 255)) / 10;
		return light < 0x60 ? c & 0xFF000000 | Theme.TEXT & 0xFFFFFF : c;
	}

	/** Whatever that mod draws while playing. Its file names change between versions, so only the owner of the picture counts. */
	private static boolean hidden(Identifier id) {
		return id.getNamespace().equals("voicechat") && self != null && self.on() && self.sign.v && Minecraft.getInstance().screen == null;
	}

	private static void begin(GuiGraphics g) {
		DRAW.begin(g);
	}

	/** Buttons, fields and scroll bars of the game on the screens of that mod. True if drawn here. */
	public static boolean sprite(GuiGraphics g, Identifier id, int x, int y, int w, int h) {
		if (hidden(id)) return true;
		if (!screen() || !id.getNamespace().equals("minecraft") || !id.getPath().startsWith("widget/")) return false;
		String p = id.getPath().substring(7);
		boolean hot = p.endsWith("highlighted"), off = p.endsWith("disabled");
		begin(g);
		if (p.startsWith("button") || p.startsWith("slider")) {
			boolean knob = p.startsWith("slider_handle");
			DRAW.rect(x, y, w, h, knob ? 2 : 4, knob ? hot ? 0xFFFFFFFF : 0xFFD8D6E6 : off ? Theme.glass(0x70) : hot ? Theme.accent : Theme.glass(0xD8));
			if (!knob) DRAW.ring(x, y, w, h, 4, 0.6f, Theme.wash(hot ? 0x60 : 0x2A));
		} else if (p.startsWith("text_field")) {
			DRAW.rect(x, y, w, h, 4, Theme.glass(0xC8));
			DRAW.ring(x, y, w, h, 4, hot ? 1 : 0.6f, hot ? Theme.accent : Theme.wash(0x30));
		} else if (p.equals("scroller")) DRAW.rect(x + 1, y, w - 2, h, (w - 2) / 2f, Theme.accent);
		else if (p.equals("scroller_background")) DRAW.rect(x + 1, y, w - 2, h, (w - 2) / 2f, Theme.wash(0x18));
		else {
			DRAW.flush();
			return false;
		}
		DRAW.flush();
		return true;
	}

	/** Grey rows of the lists. Coloured areas (volume meter, player heads) stay. */
	public static boolean fill(GuiGraphics g, int x0, int y0, int x1, int y1, int c) {
		if (inside || !screen()) return false;
		int w = Math.abs(x1 - x0), h = Math.abs(y1 - y0), r = c >> 16 & 255, gr = c >> 8 & 255, b = c & 255;
		if (w < 60 || h < 14 || h > 60 || c >>> 24 == 0 || Math.max(r, Math.max(gr, b)) - Math.min(r, Math.min(gr, b)) > 12) return false;
		inside = true;
		try {
			begin(g);
			DRAW.rect(Math.min(x0, x1) + 1, Math.min(y0, y1) + 0.5f, w - 2, h - 1, 4, Theme.wash(r > 0x55 ? 0x34 : 0x16));
			DRAW.flush();
		} finally {
			inside = false;
		}
		return true;
	}

	private static boolean inside;

	/** Returns true if the picture was replaced. */
	public static boolean draw(GuiGraphics g, Identifier id, int x, int y, int w, int h) {
		if (self == null || !self.on() || !id.getNamespace().equals("voicechat")) return false;
		if (hidden(id)) return true;
		String p = id.getPath();
		if (p.startsWith("textures/gui/")) {
			if (w <= 14 && h >= 12) { // handle of the scroll bar
				DRAW.begin(g);
				DRAW.rect(x + 1, y, w - 2, h, (w - 2) / 2f, Theme.accent);
				DRAW.flush();
				return true;
			}
			if (w < 100) return false;
			DRAW.begin(g);
			if (h < 40) { // lists are put together from strips
				DRAW.rect(x, y, w, h, 0, Theme.glass(0xE8));
				DRAW.flush();
				return true;
			}
			DRAW.glass(x, y, w, h, 6, Theme.glass(0xE8));
			DRAW.ring(x, y, w, h, 6, 0.6f, Theme.wash(0x30));
			DRAW.flush();
			return true;
		}
		if (!p.startsWith("textures/icons/") || !p.endsWith(".png")) return false;
		String n = p.substring(15, p.length() - 4), icon = icon(n);
		if (icon == null) return false;
		int speak = self.own.v ? self.color.v | 0xFF000000 : Theme.GOOD;
		int c = n.contains("off") || n.equals("disconnected") || n.equals("leave") ? Theme.BAD : n.contains("whisper") ? Theme.WARN : n.equals("microphone") || n.equals("speaker") ? speak : 0xFFFFFFFF;
		DRAW.begin(g);
		boolean hud = !n.endsWith("_button") && Minecraft.getInstance().screen == null;
		if (hud && self.back.v) DRAW.glass(x - 1, y - 1, w + 2, h + 2, (h + 2) / 2f, Theme.glass(0xA0));
		float in = hud ? w * 0.14f : 0;
		Icons.draw(DRAW, icon, x + in, y + in, w - 2 * in, c);
		DRAW.flush();
		return true;
	}

	/** Buttons carry on and off in one sheet, so only pictures with a single symbol are listed. */
	static String icon(String n) {
		return switch (n) {
			case "microphone", "microphone_whisper" -> "mic";
			case "microphone_off", "microphone_forced_off" -> "mic_off";
			case "speaker", "speaker_whisper" -> "volume";
			case "speaker_off", "speaker_forced_off", "speaker_small_off" -> "mute";
			case "disconnected" -> "offline";
			case "group" -> "social";
			case "lock" -> "lock";
			case "leave" -> "power";
			default -> null;
		};
	}
}
