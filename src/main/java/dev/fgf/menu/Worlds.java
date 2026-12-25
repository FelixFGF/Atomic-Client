package dev.fgf.menu;

import dev.fgf.core.T;
import dev.fgf.ui.Anim;
import dev.fgf.ui.Icons;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.world.level.storage.LevelSummary;

import java.nio.file.Files;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** The list of own worlds. */
final class Worlds {
	private final MenuScreen menu;
	private final StringBuilder search = new StringBuilder();
	private List<LevelSummary> all;
	private float age;

	Worlds(MenuScreen menu) {
		this.menu = menu;
	}

	void load() {
		all = null;
		age = 0;
		search.setLength(0);
		var mc = Minecraft.getInstance();
		try {
			mc.getLevelSource().loadLevelSummaries(mc.getLevelSource().findLevelCandidates()).whenCompleteAsync((l, e) -> all = l == null ? List.of() : l, mc);
		} catch (Exception e) {
			all = List.of();
		}
	}

	void close() {
	}

	void draw(Ui u, float x, float y, float w, float h) {
		var mc = Minecraft.getInstance();
		age += u.dt;
		u.text(SdfFont.WIDE, T.t("Singleplayer"), x, y, 18, Theme.TEXT);
		u.field(Ui.id("world-search", 0), search, T.t("Search a world"), x + w - 330, y, 150, 22, false);
		if (u.button("world-new", T.t("New world"), x + w - 172, y, 88, 22, true)) CreateWorldScreen.openFresh(mc, () -> mc.setScreen(new MenuScreen()));
		if (u.button("world-more", T.t("Manage"), x + w - 78, y, 78, 22, false)) menu.open(new SelectWorldScreen(menu));
		float top = y + 36, area = h - 36;
		if (all == null) {
			u.text(SdfFont.TEXT, T.t("Reading your worlds"), x, top + 8, 10, Theme.MUTED);
			return;
		}
		String q = search.toString().toLowerCase(Locale.ROOT).strip();
		var shown = all.stream().filter(l -> q.isEmpty() || l.getLevelName().toLowerCase(Locale.ROOT).contains(q)).toList();
		if (shown.isEmpty()) {
			u.text(SdfFont.TEXT, T.t(all.isEmpty() ? "No world yet. Create your first one." : "No world has this name."), x, top + 8, 10, Theme.MUTED);
			return;
		}
		float off = u.scroll(Ui.id("worlds", 0), x, top, w, area, shown.size() * 54), all0 = u.alpha;
		u.scissor(x, top, w, area);
		for (int i = 0; i < shown.size(); i++) {
			LevelSummary l = shown.get(i);
			float ry = top + i * 54 - off;
			if (ry < top - 54 || ry > top + area) continue;
			float in = Anim.enabled ? Anim.outCubic(Anim.stagger(age, Math.min(i, 9), 0.05f, 0.35f)) : 1;
			u.alpha = all0 * in;
			ry += (1 - in) * 18;
			boolean over = u.over(x, ry, w - 6, 49);
			u.rect(x, ry, w - 6, 49, Theme.R, Theme.wash(over ? 0x28 : 0x12));
			var icon = Pictures.get("world/" + l.getLevelId(), () -> {
				try {
					return Files.exists(l.getIcon()) ? Files.readAllBytes(l.getIcon()) : null;
				} catch (java.io.IOException e) {
					return null;
				}
			});
			if (icon != null) u.image(icon, x + 6, ry + 6, 37, 37, 3, 0xFFFFFFFF);
			else {
				u.rect(x + 6, ry + 6, 37, 37, 3, Theme.wash(0x20));
				Icons.draw(u, "image", x + 16, ry + 16, 17, Theme.FAINT);
			}
			u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, l.getLevelName(), 11.5f, w - 170), x + 54, ry + 9, 11.5f, Theme.TEXT);
			String line = l.getGameMode().getLongDisplayName().getString() + (l.isHardcore() ? ", " + T.t("Hardcore") : "") + (l.getLastPlayed() > 0 ? ", " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(l.getLastPlayed())) : "") + ", " + l.getWorldVersionName().getString();
			u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, line, 8.8f, w - 170), x + 54, ry + 27, 8.8f, Theme.MUTED);
			if (l.primaryActionActive() && (u.button("world" + l.getLevelId(), T.t("Play"), x + w - 92, ry + 12, 76, 25, over)))
				mc.createWorldOpenFlows().openWorld(l.getLevelId(), () -> mc.setScreen(new MenuScreen()));
		}
		u.alpha = all0;
		u.endScissor();
	}
}
