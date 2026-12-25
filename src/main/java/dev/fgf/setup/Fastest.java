package dev.fgf.setup;

import dev.fgf.core.Modules;
import dev.fgf.core.Permission;
import dev.fgf.core.T;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Toasts;
import dev.fgf.ui.Ui;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.server.level.ParticleStatus;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;

/** The two steps behind "Fastest game options": what is changed in the game, then what Windows and Java can do. */
public final class Fastest {
	/** 0 closed, 1 game options, 2 Windows and Java. */
	private static int stage;
	private record Item(String title, String why, boolean look, Runnable apply) {
	}

	private static final boolean[] ON = new boolean[16];
	private static final boolean[] SYSTEM = {true, true, true, true, false};
	private static boolean seeded;
	private static List<Item> items;

	private Fastest() {
	}

	public static boolean open() {
		return stage > 0;
	}

	public static void next() {
		stage = 2;
	}

	public static void close() {
		stage = 0;
	}

	public static void begin() {
		stage = 1;
		items = null;
	}

	private static List<Item> items() {
		if (items != null) return items;
		Options o = Minecraft.getInstance().options;
		var l = new ArrayList<Item>();
		l.add(new Item("VSync off", "The frame rate is no longer tied to the monitor and the picture comes without delay. Fast movement can tear.", false, () -> Presets.option(o.enableVsync(), false)));
		l.add(new Item("No frame limit", "The game may draw as many pictures per second as the PC can.", false, () -> Presets.option(o.framerateLimit(), 260)));
		l.add(new Item("Chunks built in the background", "New and changed blocks are built by other processor cores and never stop the picture.", false, () -> Presets.option(o.prioritizeChunkUpdates(), PrioritizeChunkUpdates.NONE)));
		l.add(new Item("Auto quality", "Takes particles, weather and lyrics effects down by itself, only while the frame rate is low.", false, () -> {
			var m = Modules.get("adaptive");
			if (m != null) m.setEnabled(true);
		}));
		l.add(new Item("Clouds off", "Clouds are drawn every picture.", true, () -> Presets.option(o.cloudStatus(), CloudStatus.OFF)));
		l.add(new Item("Fewer particles", "Smoke, sparks and splashes cost much when many are in view.", true, () -> Presets.option(o.particles(), ParticleStatus.MINIMAL)));
		l.add(new Item("No entity shadows", "The dark circle under mobs and players.", true, () -> Presets.option(o.entityShadows(), false)));
		l.add(new Item("Simple lighting", "Smooth shading of block corners off.", true, () -> Presets.option(o.ambientOcclusion(), false)));
		l.add(new Item("Fast leaves", "Leaves without the hole pattern.", true, () -> Presets.option(o.cutoutLeaves(), false)));
		l.add(new Item("Simple transparency", "Water and glass without sorting by depth.", true, () -> Presets.option(o.improvedTransparency(), false)));
		l.add(new Item("Less rain range", "Rain and snow only close around you.", true, () -> Presets.option(o.weatherRadius(), 3)));
		l.add(new Item("Mobs seen up to 75 %", "Mobs far away disappear earlier.", true, () -> Presets.option(o.entityDistanceScaling(), 0.75)));
		l.add(new Item("Menu background blur off", "Menus have a plain dark background.", true, () -> Presets.option(o.menuBackgroundBlurriness(), 0)));
		if (!seeded) {
			seeded = true;
			for (int i = 0; i < l.size(); i++) ON[i] = !l.get(i).look;
		}
		return items = l;
	}

	public static void draw(Ui u, float x, float y, float w, float h) {
		if (stage == 1) games(u, x, y, w, h);
		else windows(u, x, y, w, h);
	}

	private static void games(Ui u, float x, float y, float w, float h) {
		u.text(SdfFont.WIDE, T.t("Fastest game options"), x, y, 16, Theme.TEXT);
		u.wrap(SdfFont.TEXT, T.t("The first group changes only what is behind the picture: it looks the same. The second group changes the look a little, and is off until you tick it. Everything can be undone."), x, y + 26, 9.3f, w - 10, 14, Theme.MUTED);
		float top = y + 70, area = h - 70 - 36, rowH = 40;
		var l = items();
		boolean heading = false;
		float off = u.scroll(Ui.id("fast-list", 0), x, top, w, area, l.size() * rowH + 40);
		u.scissor(x, top, w, area);
		float ry = top - off;
		for (int i = 0; i < l.size(); i++) {
			if (!heading && l.get(i).look) {
				heading = true;
				ry += 14;
				u.text(SdfFont.BOLD, T.t("Small changes of the look"), x, ry, 10, Theme.TEXT);
				ry += 20;
			} else if (i == 0) {
				u.text(SdfFont.BOLD, T.t("Same picture"), x, ry, 10, Theme.TEXT);
				ry += 20;
			}
			var it = l.get(i);
			u.rect(x, ry, w - 8, rowH - 4, Theme.R, Theme.wash(0x12));
			u.text(SdfFont.BOLD, T.t(it.title), x + 10, ry + 5, 9.8f, Theme.TEXT);
			u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t(it.why), 8.3f, w - 90), x + 10, ry + 20, 8.3f, Theme.MUTED);
			if (u.toggle(Ui.id("fast-item", i), ON[i], x + w - 44, ry + 8)) ON[i] = !ON[i];
			ry += rowH;
		}
		u.endScissor();
		float by = y + h - 28;
		if (u.button("fast-back", T.t("Cancel"), x, by, 90, 24, false)) stage = 0;
		if (u.button("fast-apply", T.t("Apply"), x + w - 340, by, 110, 24, true)) {
			for (int i = 0; i < l.size(); i++) if (ON[i]) l.get(i).apply.run();
			Minecraft.getInstance().options.save();
			Toasts.good(T.t("Changed game options") + ": " + Presets.changed());
		}
		if (Presets.changed() > 0 && u.button("fast-undo", T.t("Undo"), x + w - 226, by, 80, 24, false)) Presets.undo();
		if (u.button("fast-next", T.t("Windows and Java"), x + w - 140, by, 132, 24, false)) stage = 2;
	}

	private static void windows(Ui u, float x, float y, float w, float h) {
		u.text(SdfFont.WIDE, T.t("Windows and Java"), x, y, 16, Theme.TEXT);
		if (!Tweaks.windows()) {
			u.wrap(SdfFont.TEXT, T.t("The Windows settings are only for Windows."), x, y + 28, 9.5f, w - 10, 14, Theme.MUTED);
		} else if (!Permission.SYSTEM.granted()) {
			u.wrap(SdfFont.TEXT, T.t(Permission.SYSTEM.what) + " " + T.t(Permission.SYSTEM.where), x, y + 28, 9.5f, w - 10, 14, Theme.MUTED);
			if (u.button("fast-allow", T.t("Allow"), x, y + 100, 110, 26, true)) Permission.SYSTEM.set(true);
		} else {
			u.wrap(SdfFont.TEXT, T.t("None of these change the picture. Tick what you want, then Apply."), x, y + 26, 9.3f, w - 10, 14, Theme.MUTED);
			var all = Tweaks.Tweak.values();
			for (int i = 0; i < all.length; i++) {
				float ry = y + 52 + i * 40;
				u.rect(x, ry, w - 8, 36, Theme.R, Theme.wash(0x12));
				u.text(SdfFont.BOLD, T.t(all[i].title) + (Tweaks.applied(all[i]) ? "  (" + T.t("on") + ")" : ""), x + 10, ry + 5, 9.8f, Theme.TEXT);
				u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t(all[i].why), 8.3f, w - 90), x + 10, ry + 20, 8.3f, Theme.MUTED);
				if (u.toggle(Ui.id("fast-sys", i), SYSTEM[i], x + w - 44, ry + 7)) SYSTEM[i] = !SYSTEM[i];
			}
			float by = y + 52 + all.length * 40 + 4;
			boolean busy = !Tweaks.status.isEmpty();
			if (u.button("fast-sys-apply", T.t(busy ? Tweaks.status : "Apply"), x, by, 110, 24, !busy) && !busy) {
				var pick = new ArrayList<Tweaks.Tweak>();
				for (int i = 0; i < all.length; i++) if (SYSTEM[i]) pick.add(all[i]);
				Tweaks.apply(pick);
			}
			if (Tweaks.any() && !busy && u.button("fast-sys-undo", T.t("Undo all"), x + 120, by, 100, 24, false)) Tweaks.undo();
		}
		float jy = y + 52 + (Tweaks.windows() && Permission.SYSTEM.granted() ? Tweaks.Tweak.values().length * 40 + 40 : 130);
		u.text(SdfFont.BOLD, T.t("Java arguments"), x, jy, 10, Theme.TEXT);
		u.wrap(SdfFont.TEXT, T.t("A running game cannot change its own Java arguments. Paste these into the Java arguments of your launcher. Usual values, not measured on this PC."), x, jy + 16, 8.6f, w - 10, 12, Theme.MUTED);
		String now = String.join(" ", ManagementFactory.getRuntimeMXBean().getInputArguments().stream().filter(a -> a.startsWith("-X")).toList());
		u.text(SdfFont.TEXT, T.t("Now") + ": " + u.fit(SdfFont.TEXT, now.isEmpty() ? "-" : now, 8.3f, w - 60), x, jy + 44, 8.3f, Theme.FAINT);
		Hardware.read();
		String rec = Hardware.jvm.isEmpty() ? "-Xms4G -Xmx4G -XX:+UseG1GC -XX:MaxGCPauseMillis=30" : Hardware.jvm;
		u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, rec, 8.3f, w - 130), x, jy + 62, 8.3f, Theme.TEXT);
		if (u.button("fast-copy", T.t("Copy"), x + w - 100, jy + 56, 90, 22, false)) {
			Minecraft.getInstance().keyboardHandler.setClipboard(rec);
			Toasts.good(T.t("Copied"));
		}
		if (u.button("fast-done", T.t("Close"), x, y + h - 28, 90, 24, false)) stage = 0;
		if (u.button("fast-prev", T.t("Back"), x + 100, y + h - 28, 90, 24, false)) stage = 1;
	}
}
