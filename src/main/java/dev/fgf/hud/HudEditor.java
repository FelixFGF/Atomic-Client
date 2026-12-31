package dev.fgf.hud;

import com.mojang.blaze3d.platform.InputConstants;
import dev.fgf.core.Module;
import dev.fgf.core.Config;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import dev.fgf.core.Undo;
import dev.fgf.ui.FgfScreen;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Drag parts, the mouse wheel or the corner changes the size, they click into place at edges, the middle, each other and the grid.
 * Shift+click or a frame selects several, the right button opens a menu, Ctrl+Z takes back.
 */
public final class HudEditor extends FgfScreen {
	private final List<HudModule> parts = new ArrayList<>();
	private final Set<String> picked = new LinkedHashSet<>();
	/** The part last clicked: its settings and tools are shown. */
	private String main;
	/** Where the dragged parts stood when the drag began, as screen places. */
	private final Map<HudModule, float[]> from = new LinkedHashMap<>();
	private HudModule held, sizing;
	private float startX, startY, startScale, scroll, guideX = Float.NaN, guideY = Float.NaN;
	private boolean details, moved, framing;
	private float menuX = -1, menuY;
	private boolean layouts; // the menu shows the layouts instead of the part actions
	private long resetAt;

	public HudEditor(Screen parent) {
		super("HUD editor", parent);
		build();
	}

	/** The editor-only parts read the state of their module once, so they are made again after undo. */
	private void build() {
		parts.clear();
		parts.addAll(Hud.parts());
		parts.add(new PanelPart(Vanilla.playerList));
		parts.add(new PanelPart(Vanilla.scoreboard));
		int[] kinds = {Places.LIFE, Places.FOOD, Places.ARMOR, Places.XP_BAR, Places.AIR};
		for (Bars.Bar b : Bars.all) {
			if (b.kind == 5 || b.on() && b.look.v != 4) parts.add(new BarPart(b)); // an own bar, or the totem
			else parts.add(new PlacePart(Places.of(kinds[b.kind])));
		}
		boolean ownLevel = Bars.all.get(3).on() && Bars.all.get(3).look.v != 4;
		for (int kind : new int[]{Places.MOUNT, Places.XP_NUMBER, Places.ITEM, Places.ACTION, Places.BOSS}) if (kind != Places.XP_NUMBER || !ownLevel) parts.add(new PlacePart(Places.of(kind)));
		parts.add(new HotbarPart(false));
		parts.add(new HotbarPart(true));
	}

	private HudModule part(String id) {
		for (HudModule m : parts) if (m.id.equals(id) && m.on()) return m;
		return null;
	}

	private static boolean down(int key) {
		return InputConstants.isKeyDown(mc().getWindow(), key);
	}

	private static boolean shift() {
		return down(GLFW.GLFW_KEY_LEFT_SHIFT) || down(GLFW.GLFW_KEY_RIGHT_SHIFT);
	}

	@Override
	protected boolean busy() {
		return down(GLFW.GLFW_KEY_LEFT) || down(GLFW.GLFW_KEY_RIGHT) || down(GLFW.GLFW_KEY_UP) || down(GLFW.GLFW_KEY_DOWN);
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		boolean done = super.keyPressed(e);
		if (control(e) && !ui.typing()) build();
		return done;
	}

	private static boolean hit(HudModule m, float mx, float my, float w, float h) {
		float x = m.left(w), y = m.top(h), s = m.scale();
		return mx >= x && my >= y && mx < x + m.w * s && my < y + m.h * s;
	}

	/** Players list, scoreboard, bars and hotbar are drawn by their own modules: no anchor, and only some can be sized. */
	private static boolean resizable(HudModule m) {
		return !(m instanceof BarPart);
	}

	private void select(HudModule m, boolean add) {
		var style = HudStyle.module;
		if (!add) picked.clear();
		if (add && picked.contains(m.id)) picked.removeAll(style.groupOf(m.id));
		else picked.addAll(style.groupOf(m.id));
		main = picked.contains(m.id) ? m.id : null;
	}

	private List<HudModule> selection() {
		List<HudModule> out = new ArrayList<>();
		for (HudModule m : parts) if (m.on() && picked.contains(m.id)) out.add(m);
		return out;
	}

	@Override
	protected void draw(float in) {
		HudStyle style = HudStyle.module;
		ui.alpha = Math.min(1, in);
		ui.rect(0, 0, vw, vh, 0, 0x50060718);
		// the HUD uses 540 units like this screen, unless the interface size was changed
		float f = vh / 540f, w = vw / f, h = 540;
		var pose = ui.g.pose();
		pose.pushMatrix();
		pose.scale(f, f);
		if (style.grid.v) {
			float step = style.gridSize.f();
			for (float x = step; x < w; x += step) ui.rect(x, 0, 0.5f, h, 0, Theme.wash(0x10));
			for (float y = step; y < h; y += step) ui.rect(0, y, w, 0.5f, 0, Theme.wash(0x10));
		}
		ui.rect(w / 2 - 0.4f, 0, 0.8f, h, 0, Theme.wash(0x30));
		ui.rect(0, h / 2 - 0.4f, w, 0.8f, 0, Theme.wash(0x30));
		for (HudModule m : parts) {
			m.load(w, h);
			m.readX = m.x.v;
			m.readY = m.y.v;
		}
		Hud.draw(ui, parts, w, h, true);
		pose.popMatrix();
		float mx = ui.mx / f, my = ui.my / f;
		picked.removeIf(id -> part(id) == null);
		if (main != null && !picked.contains(main)) main = null;
		HudModule one = main == null ? null : part(main);

		float bw = Math.min(vw - 16, 770), bx = (vw - bw) / 2;
		if (barY < 0) barY = movedY >= 0 ? movedY : free(bx, bw, f);
		barY = Math.clamp(barY, 6, vh - 34);
		boolean away = (held != null || sizing != null) && moved; // while a part moves the bar is out of the way
		boolean onBar = !away && ui.over(bx, barY, bw, 28);
		float[] box = one == null || away || menuX >= 0 ? null : tools(one, f);
		boolean onTools = box != null && ui.over(box[0], box[1], 84, 20);
		boolean onPanel = details && one != null && ui.over(panelX(one), 40, 250, vh - 92);
		List<Item> menu = menuX < 0 ? List.of() : layouts ? layouts() : menu(w, h);
		boolean onMenu = menuX >= 0 && ui.over(menuX, menuY, 132, menu.size() * 18 + 8);
		HudModule over = null;
		if (!onBar && !onMenu && !onPanel) for (HudModule m : parts) if (m.on() && hit(m, mx, my, w, h)) over = m;
		boolean onCorner = one != null && picked.size() == 1 && resizable(one) && !style.locked(one.id)
				&& Math.abs(mx - one.left(w) - one.w * one.scale()) < 5 && Math.abs(my - one.top(h) - one.h * one.scale()) < 5;

		if (ui.clicked && onBar && !onTools && ui.mx < bx + bw - 380) barHeld = ui.my - barY;
		if (!ui.down) barHeld = Float.NaN;
		if (!Float.isNaN(barHeld)) movedY = barY = Math.clamp(ui.my - barHeld, 6, vh - 34);
		if (ui.clicked && menuX >= 0 && !onMenu) menuX = -1;
		if (ui.clicked && !onBar && !onTools && !onPanel && !onMenu && !ui.popupOpen()) {
			moved = false;
			startX = mx;
			startY = my;
			if (onCorner) {
				sizing = one;
				startScale = one.scale();
			} else if (over == null) {
				framing = true;
				if (!shift()) picked.clear();
				main = null;
			} else {
				if (!picked.contains(over.id) || shift()) select(over, shift());
				else main = over.id;
				if (ui.doubled) details = true;
				held = picked.contains(over.id) && !style.locked(over.id) ? over : null;
				from.clear();
				if (held != null) for (HudModule m : selection()) if (!style.locked(m.id)) from.put(m, new float[]{m.left(w), m.top(h)});
			}
		}
		if (ui.rightClicked && over != null) {
			if (!picked.contains(over.id)) select(over, false);
			else main = over.id;
			menuX = Math.min(ui.mx, vw - 140);
			menuY = Math.min(ui.my, vh - 190);
			layouts = false;
		}

		guideX = guideY = Float.NaN;
		if (!ui.down) {
			if (framing && moved) for (HudModule m : parts) {
				float x = m.left(w), y = m.top(h), s = m.scale();
				if (m.on() && x < Math.max(mx, startX) && x + m.w * s > Math.min(mx, startX) && y < Math.max(my, startY) && y + m.h * s > Math.min(my, startY)) {
					picked.addAll(style.groupOf(m.id));
					main = m.id;
				}
			}
			held = sizing = null;
			framing = false;
		}
		if (ui.down && Math.abs(mx - startX) + Math.abs(my - startY) > 2) moved = true;
		if (held != null && moved) drag(held, mx - startX, my - startY, w, h);
		if (sizing != null && moved) {
			float grow = Math.max((mx - sizing.left(w)) / Math.max(1, sizing.w), (my - sizing.top(h)) / Math.max(1, sizing.h));
			sizing.scaleBy(Math.round((Math.max(0.5f, grow) - sizing.scale()) * 20) / 20f);
		}
		HudModule target = held != null ? held : over;
		if (target != null && ui.scroll != 0 && !onPanel) target.scaleBy(ui.scroll * 0.05);
		if (!ui.typing() && !picked.isEmpty()) keys(w, h);

		for (HudModule m : parts) {
			if (!m.on()) continue;
			float s = m.scale() * f, x = m.left(w) * f, y = m.top(h) * f, mw = m.w * s, mh = m.h * s;
			boolean sel = picked.contains(m.id);
			ui.ring(x - 1, y - 1, mw + 2, mh + 2, 6, m == target || sel ? 1.2f : 0.6f, sel || m == target ? Theme.accent : Theme.LINE);
			if (style.locked(m.id) && (sel || m == over)) ui.text(SdfFont.BOLD, T.t("Locked"), x + 2, y + mh + 2, 8, Theme.MUTED);
			if (m == target || sel && m.id.equals(main) && !away) label(m, x, y, mw, mh, w, h);
		}
		if (one != null && picked.size() == 1 && resizable(one) && !style.locked(one.id))
			ui.rect((one.left(w) + one.w * one.scale()) * f - 3, (one.top(h) + one.h * one.scale()) * f - 3, 6, 6, 2, Theme.accent);
		if (!Float.isNaN(guideX)) ui.rect(guideX * f - 0.4f, 0, 0.8f, vh, 0, Theme.accent);
		if (!Float.isNaN(guideY)) ui.rect(0, guideY * f - 0.4f, vw, 0.8f, 0, Theme.accent);
		if (framing && moved) {
			float x = Math.min(mx, startX) * f, y = Math.min(my, startY) * f, fw = Math.abs(mx - startX) * f, fh = Math.abs(my - startY) * f;
			ui.rect(x, y, fw, fh, 2, Theme.alpha(Theme.accent, 0.15f));
			ui.ring(x, y, fw, fh, 2, 0.8f, Theme.accent);
		}

		if (box != null) {
			ui.glass(box[0], box[1], 84, 20, 5, Theme.glass(0xF0));
			if (ui.iconButton("hud-set", "general", box[0] + 63, box[1] + 2, 16, T.t("Settings"), details)) {
				details = !details;
				scroll = 0;
			}
			if (ui.iconButton("hud-less", "minus", box[0] + 2, box[1] + 2, 16, T.t("Smaller"), false)) one.scaleBy(-0.1);
			if (ui.iconButton("hud-more", "plus", box[0] + 21, box[1] + 2, 16, T.t("Bigger"), false)) one.scaleBy(0.1);
			if (ui.iconButton("hud-x", "close", box[0] + 42, box[1] + 2, 16, T.t("Remove"), false)) hide(List.of(one));
		}
		if (details && one != null && held == null) panel(one.subject(), panelX(one), onPanel);
		if (menuX >= 0) {
			ui.glass(menuX, menuY, 132, menu.size() * 18 + 8, 6, Theme.glass(0xF6));
			for (int i = 0; i < menu.size(); i++) {
				if (ui.button("hud-menu" + i, T.t(menu.get(i).label), menuX + 4, menuY + 4 + i * 18, 124, 17, false)) {
					menu.get(i).action.run();
					menuX = -1;
				}
			}
		}
		if (!away) bar(bx, bw);
		// last, after keys, menu and buttons: writing an unmoved part back would leave rounding crumbs in the undo history
		for (HudModule m : parts) if (m.on() && (m.x.v != m.readX || m.y.v != m.readY)) m.store(w, h);
	}

	private void keys(float w, float h) {
		if (ui.pressed(GLFW.GLFW_KEY_DELETE) || ui.pressed(GLFW.GLFW_KEY_BACKSPACE)) {
			hide(selection());
			return;
		}
		int sx = (ui.pressed(GLFW.GLFW_KEY_RIGHT) ? 1 : 0) - (ui.pressed(GLFW.GLFW_KEY_LEFT) ? 1 : 0);
		int sy = (ui.pressed(GLFW.GLFW_KEY_DOWN) ? 1 : 0) - (ui.pressed(GLFW.GLFW_KEY_UP) ? 1 : 0);
		if (sx == 0 && sy == 0) return;
		float step = shift() ? 0.25f : down(GLFW.GLFW_KEY_LEFT_CONTROL) ? 10 : 1;
		for (HudModule m : selection()) if (!HudStyle.module.locked(m.id)) m.put(m.left(w) + sx * step, m.top(h) + sy * step, w, h);
	}

	/** Moves everything that was picked up by the same way, the grabbed part clicks into place. */
	private void drag(HudModule m, float dx, float dy, float w, float h) {
		var style = HudStyle.module;
		float[] start = from.get(m);
		if (start == null) return;
		float x = start[0] + dx, y = start[1] + dy;
		if (style.snap.v) {
			List<float[]> xs = new ArrayList<>(), ys = new ArrayList<>();
			for (HudModule o : parts) {
				if (!o.on() || from.containsKey(o)) continue;
				xs.add(new float[]{o.left(w), o.w * o.scale()});
				ys.add(new float[]{o.top(h), o.h * o.scale()});
			}
			float grid = style.grid.v ? style.gridSize.f() : 0;
			var a = Snap.snap(x, m.w * m.scale(), w, xs.toArray(float[][]::new), grid, 4);
			var b = Snap.snap(y, m.h * m.scale(), h, ys.toArray(float[][]::new), grid, 4);
			x = a.pos();
			y = b.pos();
			guideX = a.line();
			guideY = b.line();
		}
		float lowX = w, lowY = h, highX = 0, highY = 0;
		for (var e : from.entrySet()) {
			float s = e.getKey().scale();
			lowX = Math.min(lowX, e.getValue()[0]);
			lowY = Math.min(lowY, e.getValue()[1]);
			highX = Math.max(highX, e.getValue()[0] + e.getKey().w * s);
			highY = Math.max(highY, e.getValue()[1] + e.getKey().h * s);
		}
		float mx = Snap.clamp(x - start[0], lowX, highX, w), my = Snap.clamp(y - start[1], lowY, highY, h);
		for (var e : from.entrySet()) e.getKey().put(e.getValue()[0] + mx, e.getValue()[1] + my, w, h);
	}

	/** Name, size and place of a part, and the gaps to the screen edges while it moves. */
	private void label(HudModule m, float x, float y, float mw, float mh, float w, float h) {
		String s = T.t(m.name) + "  " + Math.round(m.scale() * 100) + "%  x " + Math.round(m.left(w)) + "  y " + Math.round(m.top(h));
		if (m == held && moved) {
			float right = w - m.left(w) - m.w * m.scale(), under = h - m.top(h) - m.h * m.scale();
			s += "  " + T.t("gaps") + " " + Math.round(Math.min(m.left(w), right)) + " / " + Math.round(Math.min(m.top(h), under));
		}
		float tw = ui.width(SdfFont.TEXT, s, 8) + 10, tx = Math.clamp(x, 2, Math.max(2, vw - tw - 2)), ty = y > 20 ? y - 17 : y + mh + 4;
		ui.rect(tx, ty, tw, 14, 4, Theme.glass(0xF0));
		ui.text(SdfFont.TEXT, s, tx + 5, ty + 2.6f, 8, Theme.TEXT);
	}

	private record Item(String label, Runnable action) {
	}

	private List<Item> layouts() {
		List<Item> out = new ArrayList<>();
		for (var l : Layouts.ALL) out.add(new Item("Layout: " + l.name(), () -> {
			Layouts.apply(l);
			build();
		}));
		out.add(new Item("Copy layout code", () -> {
			minecraft.keyboardHandler.setClipboard(dev.fgf.setup.Pages.encode(Layouts.export()));
			dev.fgf.ui.Toasts.good(T.t("Copied"));
		}));
		out.add(new Item("Paste layout code", () -> {
			var code = dev.fgf.setup.Pages.decode(minecraft.keyboardHandler.getClipboard());
			if (code != null && Layouts.load(code)) {
				Config.save();
				build();
			} else dev.fgf.ui.Toasts.bad(T.t("The clipboard holds no HUD layout code."));
		}));
		return out;
	}

	private List<Item> menu(float w, float h) {
		var style = HudStyle.module;
		List<HudModule> sel = selection();
		HudModule m = main == null ? null : part(main);
		if (m == null || sel.isEmpty()) {
			menuX = -1;
			return List.of();
		}
		List<Item> out = new ArrayList<>();
		out.add(new Item("Settings", () -> {
			details = true;
			scroll = 0;
		}));
		boolean locked = style.locked(m.id);
		out.add(new Item(locked ? "Unlock" : "Lock", () -> sel.forEach(o -> style.lock(o.id, !locked))));
		out.add(new Item("Hide", () -> hide(sel)));
		out.add(new Item("Reset place and size", () -> sel.forEach(HudEditor::reset)));
		if (sel.size() == 1) {
			out.add(new Item("Centre horizontally", () -> m.put((w - m.w * m.scale()) / 2, m.top(h), w, h)));
			out.add(new Item("Centre vertically", () -> m.put(m.left(w), (h - m.h * m.scale()) / 2, w, h)));
		} else {
			out.add(new Item("Align left edges", () -> sel.forEach(o -> o.put(m.left(w), o.top(h), w, h))));
			out.add(new Item("Align right edges", () -> sel.forEach(o -> o.put(m.left(w) + m.w * m.scale() - o.w * o.scale(), o.top(h), w, h))));
			out.add(new Item("Align top edges", () -> sel.forEach(o -> o.put(o.left(w), m.top(h), w, h))));
			out.add(new Item("Stack below each other", () -> {
				float y = m.top(h);
				for (HudModule o : sel.stream().sorted(java.util.Comparator.comparingDouble(a -> a.top(h))).toList()) {
					o.put(m.left(w), y, w, h);
					y += o.h * o.scale() + 3;
				}
			}));
		}
		boolean grouped = style.groupOf(m.id).size() > 1;
		if (sel.size() > 1 || grouped) out.add(new Item(grouped ? "Ungroup" : "Group", () -> style.join(grouped ? style.groupOf(m.id) : sel.stream().map(o -> o.id).toList())));
		return out;
	}

	/** Place and size as they came, also for parts whose place their own module keeps. */
	private static void reset(HudModule part) {
		part.resetPlace();
	}

	private void hide(List<HudModule> list) {
		list.forEach(m -> m.setEnabled(false));
		picked.clear();
		main = null;
		held = null;
		lastHide = System.nanoTime();
	}

	private long lastHide;

	private void panel(Module m, float px, boolean onPanel) {
		float ph = vh - 92;
		ui.glass(px, 40, 250, ph, Theme.R_LARGE, Theme.alpha(Theme.WINDOW, 0.95f));
		ui.text(SdfFont.BOLD, T.t(m.name), px + 12, 50, 12, Theme.TEXT);
		ui.clip(px, 70, 250, ph - 34);
		float y = 74 - scroll, top = y;
		for (int i = 0; i < m.settings.size(); i++) y += ui.setting(m.settings.get(i), Ui.id(m.id, 9000 + i * 64), px + 12, y, 226) + 4;
		ui.unclip();
		if (onPanel) scroll = Math.clamp(scroll - ui.scroll * 26, 0, Math.max(0, y - top - ph + 40));
	}

	private void bar(float bx, float bw) {
		var style = HudStyle.module;
		float by = barY;
		for (int i = 0; i < 3; i++) ui.rect(bx + 7, by + 9 + i * 4, 6, 1.4f, 0.7f, Theme.MUTED);
		ui.glass(bx, by, bw, 28, 10, Theme.glass(0xC0));
		boolean removed = System.nanoTime() - lastHide < 6e9;
		if (ui.iconButton("hud-layouts", "profiles", bx + bw - 472, by + 5, 18, T.t("Layouts"), layouts && menuX >= 0)) {
			layouts = true;
			menuX = bx + bw - 500;
			menuY = by > vh / 2 ? by - (Layouts.ALL.size() + 2) * 18 - 12 : by + 32;
		}
		String hint = removed ? "Removed. Undo brings it back." : "Drag to move. Wheel: size. Shift+click: select more. Right click: menu.";
		ui.text(SdfFont.TEXT, ui.fit(SdfFont.TEXT, T.t(hint), 8, bw - 500), bx + 20, by + 8.5f, 8, Theme.TEXT);
		float x = bx + bw - 450;
		if (ui.iconButton("hud-undo", "undo", x, by + 5, 18, T.t("Undo"), false) && Undo.back()) build();
		if (ui.iconButton("hud-grid", "frame", x + 22, by + 5, 18, T.t("Grid"), style.grid.v)) style.grid.v = !style.grid.v;
		if (ui.iconButton("hud-style", "shirt", x + 44, by + 5, 18, T.t("HUD style"), "hud_style".equals(main))) minecraft.setScreen(dev.fgf.ui.OverlayScreen.at(this, style.category, "HUD style"));
		boolean sure = System.nanoTime() - resetAt < 3e9;
		if (ui.button(Ui.id("hud-reset", 0), T.t(sure ? "Really reset?" : "Reset layout"), "close", x + 68, by + 4, 90, 20, false)) {
			if (sure) {
				for (HudModule m : parts) {
					reset(m);
					style.lock(m.id, false);
				}
				build();
				resetAt = 0;
			} else resetAt = System.nanoTime();
		}
		if (ui.button(Ui.id("hud-settings", 0), T.t("All settings"), "general", bx + bw - 288, by + 4, 100, 20, true)) minecraft.setScreen(new dev.fgf.ui.OverlayScreen(null));
		if (ui.button(Ui.id("hud-character", 0), T.t("My character"), "shirt", bx + bw - 184, by + 4, 104, 20, false)) minecraft.setScreen(dev.fgf.ui.OverlayScreen.at(null, dev.fgf.core.Category.COSMETICS, "Wardrobe"));
		if (ui.button(Ui.id("hud-done", 0), T.t("Done"), "check", bx + bw - 76, by + 4, 70, 20, false)) onClose();
	}

	/** Height of the bar: where the user put it, otherwise a free place found when the editor opens. -1 = not yet. */
	private float barY = -1;
	private static float movedY = -1;
	private float barHeld = Float.NaN;

	/** The place with the fewest parts below the bar: the bottom, the top, then everything between. */
	private float free(float bx, float bw, float f) {
		float best = vh - 36, least = Float.MAX_VALUE;
		for (int i = 0; i < 24; i++) {
			float y = i == 0 ? vh - 36 : i == 1 ? 8 : vh - 36 - (i - 1) * (vh - 44) / 23, sum = 0;
			for (HudModule m : parts) {
				if (!m.on()) continue;
				float s = m.scale() * f, mw = m.w * s, mh = m.h * s, x = m.left(vw / f) * f, my = m.top(540) * f;
				sum += Math.max(0, Math.min(x + mw, bx + bw) - Math.max(x, bx)) * Math.max(0, Math.min(my + mh, y + 32) - Math.max(my, y - 4));
			}
			if (sum < least - 0.5f) {
				least = sum;
				best = y;
			}
		}
		return best;
	}

	/** The settings stand on the side where the part is not. */
	private float panelX(HudModule m) {
		return m.x.v > 0.5 ? 12 : vw - 262;
	}

	/** Place of the small tool row: at the right upper corner of the part, always on the screen. */
	private float[] tools(HudModule m, float f) {
		float s = m.scale() * f, mw = m.w * s, mh = m.h * s, x = m.left(vw / f) * f, y = m.top(540) * f;
		float tx = x + mw + 5 + 84 < vw ? x + mw + 5 : x - 89, ty = y;
		if (tx < 2) { // as wide as the screen: below or above
			tx = vw / 2 - 42;
			ty = y > 40 ? y - 42 : y + mh + 20;
		}
		return new float[]{tx, Math.clamp(ty, 2, vh - 60)};
	}
}
