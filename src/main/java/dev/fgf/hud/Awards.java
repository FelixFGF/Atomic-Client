package dev.fgf.hud;

import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.ui.Draw;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Season;
import dev.fgf.ui.Theme;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.gui.GuiGraphics;

/** Look of the advancement messages in the corner. */
public final class Awards extends Module {
	public static Awards module;
	private static final Draw DRAW = new Draw();
	public final Setting.Choice style = choice("style", "Style", 1, "Classic", "Atomic", "Compact", "Hidden");
	private final Setting.Num strength = num("strength", "Background", 88, 20, 100, 2, "%");
	private final Setting.Bool bar = bool("bar", "Show remaining time", true);

	public Awards() {
		super("advancements", "Advancement messages", Category.HUD, Cost.NONE, Risk.SAFE, true, "How a new advancement is shown: classic, in the client style, compact or not at all.");
		module = this;
	}

	/** Returns true if vanilla must not draw. */
	public boolean draw(GuiGraphics g, DisplayInfo info, long shown) {
		if (!on() || style.v == 0 || info == null) return false;
		if (style.v == 3) return true;
		boolean small = style.v == 2, big = info.getType() == AdvancementType.CHALLENGE;
		float h = small ? 20 : 30, x = 2, w = 156, y = small ? 6 : 1;
		DRAW.begin(g);
		DRAW.rect(x, y, w, h, 5, Theme.glass(strength.i() * 255 / 100));
		int c = big ? 0xFFF2C14E : Theme.accent;
		if (Season.on() && !small) Season.snowEdge(DRAW, x + 3, y, w - 6);
		String title = info.getTitle().getString();
		if (small) DRAW.text(SdfFont.BOLD, DRAW.fit(SdfFont.BOLD, title, 7.5f, w - 30), x + 25, y + 5.5f, 7.5f, Theme.TEXT);
		else {
			DRAW.text(SdfFont.TEXT, info.getType().getDisplayName().getString(), x + 28, y + 5.5f, 6.5f, c);
			DRAW.text(SdfFont.BOLD, DRAW.fit(SdfFont.BOLD, title, 8, w - 34), x + 28, y + 14.5f, 8, Theme.TEXT);
		}
		if (bar.v) DRAW.rect(x + 5, y + h - 2.5f, (w - 10) * Math.clamp(1 - shown / 5000f, 0, 1), 1.2f, 0.6f, c);
		DRAW.flush();
		g.renderFakeItem(info.getIcon(), (int) x + (small ? 4 : 7), (int) y + (small ? 2 : 7));
		return true;
	}
}
