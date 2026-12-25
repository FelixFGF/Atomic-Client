package dev.fgf.ui;

import dev.fgf.core.Category;
import dev.fgf.core.Config;
import dev.fgf.core.Module;
import dev.fgf.core.Modules;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import com.google.gson.JsonArray;
import com.google.gson.JsonPrimitive;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The settings window (right shift). Three columns read left to right: where, what, how. */
public final class OverlayScreen extends FgfScreen {
	/** Extra views per category, filled by the features. */
	public static final Map<Category, List<Page>> PAGES = new EnumMap<>(Category.class);
	public static Category category = Category.START;
	private static int view; // 0 = first page if the category has one
	private static Module selected;
	private final StringBuilder search = new StringBuilder();
	private final Spring slide = Spring.smooth(0);
	private String searchKey = "";

	/** The menu stays where it was left for this long, then it starts on the start page again. */
	static final long KEEP = 120_000_000_000L;
	private static long closed;
	private static String lastSearch = "";
	/** True when a page was chosen on purpose just now, then nothing is reset. */
	private static boolean chosen;

	public OverlayScreen(Screen parent) {
		super("Atomic Client", parent);
		boolean old = closed != 0 && System.nanoTime() - closed > KEEP;
		if (old && !chosen) {
			category = Category.START;
			view = 0;
			selected = null;
			lastSearch = "";
		}
		if (chosen) lastSearch = ""; // a page opened on purpose starts without the old search
		chosen = false;
		search.append(lastSearch);
	}

	/** Only for the tests: as if the menu had been closed a long time ago. */
	public static void expireForTest() {
		closed = System.nanoTime() - KEEP - 1_000_000_000L;
	}

	@Override
	public void removed() {
		if (live) live(false);
		closed = System.nanoTime();
		lastSearch = search.toString();
		chosen = false;
		super.removed();
	}

	public static void page(Category c, Page p) {
		PAGES.computeIfAbsent(c, k -> new ArrayList<>()).add(p);
	}

	public static void show(Category c, int v) {
		chosen = true;
		category = c;
		view = v;
		selected = null;
		List<Page> pages = PAGES.getOrDefault(c, List.of());
		if (v < pages.size()) pages.get(v).opened();
	}

	/** Opens a page by its title. */
	public static OverlayScreen at(Screen parent, Category c, String title) {
		List<Category> all = new ArrayList<>(List.of(Category.values()));
		all.remove(c);
		all.addFirst(c); // titles are unique, the category is only the first guess
		for (Category k : all) {
			List<Page> pages = PAGES.getOrDefault(k, List.of());
			for (int i = 0; i < pages.size(); i++) if (pages.get(i).title().equals(title)) {
				show(k, i);
				return new OverlayScreen(parent);
			}
		}
		for (Module m : Modules.all()) if (m.group.equals(title) && (selected == null || !selected.group.equals(title) || m.order() < selected.order())) show(m); // a heading in one of the lists
		if (selected == null || !selected.group.equals(title)) show(c, first(c));
		return new OverlayScreen(parent);
	}

	private static int first(Category c) {
		return c.list() ? PAGES.getOrDefault(c, List.of()).size() : 0;
	}

	/** Opens the settings of one module. */
	public static void show(Module m) {
		show(m.category, PAGES.getOrDefault(m.category, List.of()).size());
		selected = m;
		reveal = true;
		used(m);
	}

	/** The modules opened last, newest first, for the start page. */
	static void used(Module m) {
		JsonArray list = Config.list("recent");
		java.util.List<String> ids = new ArrayList<>(List.of(m.id));
		list.forEach(e -> {
			if (!e.getAsString().equals(m.id) && ids.size() < 6) ids.add(e.getAsString());
		});
		while (!list.isEmpty()) list.remove(0);
		ids.forEach(list::add);
	}

	/** The module list shows only what is switched on. */
	private static boolean onlyOn, byName;

	/** The list still has to scroll to the selected module, or to a heading. */
	private static boolean reveal;
	private String jump;

	/** The settings of one module, with the way back to where one came from. */
	public static OverlayScreen module(Screen parent, Module m) {
		show(m);
		return new OverlayScreen(parent);
	}

	/** Opens the search with these words. */
	public static OverlayScreen search(Screen parent, String words) {
		OverlayScreen s = new OverlayScreen(parent);
		s.search.setLength(0);
		s.search.append(words);
		return s;
	}

	@Override
	public void onFilesDrop(List<java.nio.file.Path> files) {
		if (!dev.fgf.look.Skins.drop(files)) return;
		minecraft.setScreen(at(parent, Category.COSMETICS, "Skins"));
	}

	private void go(Category c, int v) {
		show(c, v);
		search.setLength(0);
		slide.snap(1);
	}

	/** Only the settings of one module stay, the game behind them shows every change as it is made. */
	private boolean live, swing;
	private net.minecraft.client.CameraType camera;
	private long swung;

	private void live(boolean on) {
		live = on;
		if (on) {
			camera = minecraft.options.getCameraType();
			swing = true;
		} else if (camera != null) {
			minecraft.options.setCameraType(camera);
			camera = null;
		}
	}

	/** Only for the tests. */
	public static void liveForTest(Screen s) {
		((OverlayScreen) s).live(true);
	}

	private void drawLive() {
		float w = Math.min(290, vw * 0.4f), h = vh - 20, x = 10, y = 10;
		ui.glass(x, y, w, h, Theme.R_LARGE, Theme.alpha(Theme.WINDOW, Theme.solid));
		if (ui.button("live-back", T.t("Back"), x + 8, y + 8, 60, 20, false)) live(false);
		if (ui.button("live-view", T.t("Camera"), x + 74, y + 8, 70, 20, false)) minecraft.options.setCameraType(minecraft.options.getCameraType().cycle());
		if (ui.button("live-swing", T.t("Keep swinging"), x + 150, y + 8, w - 158, 20, swing)) swing = !swing;
		var p = minecraft.player;
		// only the picture: nothing is sent to the server
		if (swing && p != null && System.currentTimeMillis() - swung > 900) {
			swung = System.currentTimeMillis();
			p.swingingArm = net.minecraft.world.InteractionHand.MAIN_HAND;
			p.swingTime = -1;
			p.swinging = true;
		}
		if (selected != null) inspector(selected, x, y + 34, w, h - 34);
	}

	@Override
	protected void draw(float in) {
		ui.alpha = Anim.clamp01(in);
		if (live && minecraft.level != null && selected != null) {
			drawLive();
			return;
		}
		ui.rect(-2, -2, vw + 4, vh + 4, 0, 0x70060B0E);
		boolean season = Season.on();
		float s = 0.94f + 0.06f * in, w = Math.min(vw - 40, 880), h = vh - (season ? 62 : 48), x = (vw - w) / 2, y = (vh - h) / 2 + (season ? 4 : 0);
		var pose = ui.g.pose();
		pose.pushMatrix();
		pose.translate(vw / 2, vh / 2);
		pose.scale(s, s);
		pose.translate(-vw / 2, -vh / 2);
		if (ui.pressed(GLFW.GLFW_KEY_F) && !ui.typing()) ui.focusField(1);
		ui.glow(x, y + 6, w, h, Theme.R_LARGE, 26, 0x80000000);
		ui.glass(x, y, w, h, Theme.R_LARGE, Theme.alpha(Theme.WINDOW, Theme.solid));
		float rail = 156;
		ui.rect(x + 1, y + 1, rail, h - 2, Theme.R_LARGE - 1, Theme.alpha(Theme.SIDE, 0.75f));
		rail(x, y, rail, h);
		content(x + rail + 18, y + 16, w - rail - 36, h - 30);
		if (season) {
			Season.snowEdge(ui, x + 6, y + 1, w - 12);
			Season.lights(ui, x + 8, y + 2, w - 16, ui.time);
		}
		pose.popMatrix();
	}

	private void rail(float x, float y, float w, float h) {
		Icons.logo(ui, x + 25, y + 21, 29, Theme.logo, Theme.TEXT);
		ui.text(SdfFont.WIDE, "ATOMIC", x + 50, y + 24, 14, Theme.TEXT);
		List<Category> all = java.util.Arrays.stream(Category.values()).filter(c -> c.list() || PAGES.containsKey(c)).toList();
		float top = y + 58, gap = 7, rowH = Math.min(27, (h - 58 - 30 - 3 * gap) / all.size());
		float at = ui.follow(11, all.indexOf(category) * rowH + gaps(category) * gap, true);
		if (search.isEmpty()) ui.rect(x + 8, top + at, w - 16, rowH - 2, Theme.R, Theme.wash(0x26));
		for (Category c : all) {
			float cy = top + all.indexOf(c) * rowH + gaps(c) * gap;
			if (c.first()) ui.rect(x + 16, cy - gap / 2 - 1, w - 32, 0.8f, 0, Theme.wash(0x1C));
			int id = Ui.id("cat", c.ordinal());
			boolean sel = c == category && search.isEmpty();
			if (ui.hot(id, x + 8, cy, w - 16, rowH - 2) && !sel) {
				go(c, first(c));
				ui.click();
			}
			float hov = Anim.clamp01(ui.follow(id, ui.over(x + 8, cy, w - 16, rowH) || ui.focused(id) ? 1 : 0, false));
			int col = sel ? Theme.TEXT : Theme.mix(Theme.MUTED, Theme.TEXT, hov);
			Icons.draw(ui, c.icon, x + 16, cy + rowH / 2 - 7f, 12, sel ? Theme.accent : col);
			ui.text(sel ? SdfFont.BOLD : SdfFont.TEXT, T.t(c.title), x + 36, cy + rowH / 2 - 6.8f, 9.5f, col);
		}
		for (int i = 0; i < 2; i++) {
			boolean now = T.german() == (i == 1);
			float lx = x + w - 48 + i * 20;
			ui.text(now ? SdfFont.BOLD : SdfFont.TEXT, i == 0 ? "EN" : "DE", lx, y + h - 22, 8, now ? Theme.accent : ui.over(lx - 4, y + h - 26, 19, 17) ? Theme.TEXT : Theme.FAINT);
			if (ui.hot(Ui.id("language", i), lx - 4, y + h - 26, 19, 17)) T.choose(i == 1);
		}
		if (dev.fgf.social.Relay.connected() && dev.fgf.social.Relay.rank == dev.fgf.social.Badge.DEVELOPER) {
			if (ui.button("developer", "Developer", x + 12, y + h - 28, 76, 19, false)) minecraft.setScreen(at(parent, Category.SOCIAL, "Developer"));
		} else ui.text(SdfFont.TEXT, ui.fit(SdfFont.TEXT, T.t("Profile") + ": " + Config.profile(), 8, w - 72), x + 16, y + h - 22, 8, Theme.FAINT);
	}

	private static int gaps(Category c) {
		int n = 0;
		for (Category o : Category.values()) if (o.first() && o.ordinal() <= c.ordinal()) n++;
		return n;
	}

	private void content(float x, float y, float w, float h) {
		List<Page> pages = PAGES.getOrDefault(category, List.of());
		boolean searching = !search.isEmpty();
		List<Module> modules = visible();
		if (!searching && modules.isEmpty() && view >= pages.size()) view = 0;
		String title = searching ? T.t("Search") : T.t(category.title);
		ui.text(SdfFont.WIDE, title, x, y, 18, Theme.TEXT);
		if (ui.field(1, search, T.t("Search all settings (F)"), x + w - 214, y, 184, 21, false)) selected = null;
		if (ui.iconButton("close", "close", x + w - 21, y, 21, null, false)) onClose();
		if (!searchKey.contentEquals(search)) {
			searchKey = search.toString();
			slide.snap(0.4f);
		}
		int tabs = pages.size() + (modules.isEmpty() ? 0 : 1);
		if (!searching && tabs > 1) {
			float tx = x, line = 0, lineW = 0, ty = y + 27;
			view = Math.min(view, tabs - 1);
			for (int k = 0; k < tabs; k++) {
				int i = !category.list() ? k : k == 0 ? tabs - 1 : k - 1; // there the list comes first
				String n = T.t(i < pages.size() ? pages.get(i).title() : "All");
				float tw = ui.width(SdfFont.BOLD, n, 9.5f);
				int id = Ui.id("tab" + category.ordinal(), i);
				if (i == view) {
					line = tx;
					lineW = tw;
				} else if (ui.hot(id, tx - 6, ty, tw + 12, 24)) {
					go(category, i);
					ui.click();
				}
				ui.text(i == view ? SdfFont.BOLD : SdfFont.TEXT, n, tx, ty + 6, 9.5f, i == view || ui.over(tx - 6, ty, tw + 12, 24) ? Theme.TEXT : Theme.MUTED);
				tx += tw + 17;
			}
			ui.rect(ui.follow(Ui.id("tabline", category.ordinal()), line, true), ty + 20, ui.follow(Ui.id("tabwide", category.ordinal()), lineW, true), 2, 1, Theme.accent);
		}
		float off = slide.to(0, ui.dt), before = ui.alpha, top = !searching && tabs > 1 ? 58 : 38, cy = y + top, ch = h - top;
		ui.alpha = before * (1 - Anim.clamp01(off));
		if (!searching && view < pages.size()) pages.get(view).draw(ui, x, cy + off * 10, w, ch);
		else modules(modules, x, cy, w, ch, off);
		ui.alpha = before;
	}

	private List<Module> visible() {
		String q = search.toString().strip();
		List<Module> out = new ArrayList<>(), rest = new ArrayList<>();
		if (!q.isEmpty()) { // best hit first
			java.util.Map<Module, Float> score = new java.util.HashMap<>();
			for (Module m : Modules.all()) {
				float f = dev.fgf.core.Find.module(q, m);
				if (f > 0) score.put(m, f);
			}
			float top = score.values().stream().max(Float::compare).orElse(0f);
			score.values().removeIf(f -> f < 0.3f * top); // weak hits only hide the good ones
			rest.addAll(score.keySet());
			rest.sort(java.util.Comparator.<Module>comparingDouble(m -> -score.get(m)).thenComparingInt(Module::order));
			return rest;
		}
		for (Module m : Modules.all()) if (m.category == category) (star(m) ? out : rest).add(m);
		rest.sort(java.util.Comparator.comparingInt(Module::order));
		out.addAll(rest);
		if (q.isEmpty() && byName && category.list()) out.sort(java.util.Comparator.comparing(m -> T.t(m.name), String.CASE_INSENSITIVE_ORDER));
		if (q.isEmpty() && onlyOn && category.list() && out.stream().anyMatch(Module::enabled)) out.removeIf(x -> !x.enabled());
		return out;
	}

	private static boolean star(Module m) {
		return Config.list("favorites").contains(new JsonPrimitive(m.id));
	}

	/** Pages whose title or usual words fit the search. Returns the height used. */
	private float found(float x, float y, float w) {
		String q = search.toString();
		float px = x, py = y;
		if (q.strip().length() < 2) return 0;
		for (var e : PAGES.entrySet()) for (int i = 0; i < e.getValue().size(); i++) {
			Page p = e.getValue().get(i);
			if (dev.fgf.core.Find.score(q, new String[]{dev.fgf.core.Find.plain(p.title() + " " + T.german(p.title()) + " " + p.words() + " " + e.getKey().title + " " + T.german(e.getKey().title))}, new float[]{1}) == 0) continue;
			String n = T.t(e.getKey().title) + ": " + T.t(p.title());
			float bw = ui.width(SdfFont.BOLD, n, 9) + 38;
			if (px + bw > x + w) {
				if (py > y) return 62;
				px = x;
				py += 28;
			}
			if (ui.button(Ui.id("found" + e.getKey().ordinal(), i), n, e.getKey().icon, px, py, bw, 24, false)) {
				go(e.getKey(), i);
				return 34;
			}
			px += bw + 6;
		}
		return px > x || py > y ? py - y + 34 : 0;
	}

	private void modules(List<Module> list, float x, float y, float w, float h, float off) {
		float up = search.isEmpty() ? 0 : found(x, y, w);
		y += up;
		h -= up;
		float listW = Math.round(w * 0.47f), ix = x + listW + 18, iw = w - listW - 18;
		if (selected == null || !list.contains(selected)) selected = list.isEmpty() ? null : list.getFirst();
		if (list.isEmpty()) {
			ui.text(SdfFont.TEXT, T.t("No setting has this name. Try a shorter word."), x, y + 8, 9.5f, Theme.MUTED);
			return;
		}
		float rowH = search.isEmpty() ? 27 : 36, content = 0;
		String last = null;
		if (search.isEmpty() && category.list()) { // jumps, so nobody has to know where something is
			List<String> heads = list.stream().map(this::heading).filter(g -> !g.isEmpty()).distinct().toList();
			float first = ui.width(SdfFont.TEXT, T.t("Only on"), 8.7f) + 18, hx = x, hy = y;
			if (ui.button("only-on", T.t("Only on"), hx, hy, first, 19, onlyOn)) onlyOn = !onlyOn;
			hx += first + 5;
			float az = ui.width(SdfFont.TEXT, "A-Z", 8.7f) + 18;
			if (ui.button("by-name", "A-Z", hx, hy, az, 19, byName)) byName = !byName;
			hx += az + 12;
			for (String g : heads) {
				float bw = ui.width(SdfFont.TEXT, T.t(g), 8.7f) + 18;
				if (hx + bw > x + w) {
					hx = x;
					hy += 22;
				}
				if (ui.button("jump" + g, T.t(g), hx, hy, bw, 19, false)) jump = g;
				hx += bw + 5;
			}
			h -= hy + 27 - y;
			y = hy + 27;
		}
		int sid = Ui.id("modules", category.ordinal());
		for (Module m : list) {
			String g = heading(m);
			if (!g.equals(last) && !g.isEmpty()) {
				if (g.equals(jump)) {
					ui.spring(sid, 0, false).target = content;
					selected = m;
					jump = null;
				}
				content += 24;
			}
			last = g;
			if (reveal && m == selected && search.isEmpty()) {
				ui.spring(sid, 0, false).snap(Math.max(0, content - h / 3));
				reveal = false;
			}
			content += rowH;
		}
		float scroll = ui.scroll(sid, x, y, listW + 7, h, content + 6), cy = y - scroll;
		ui.scissor(x - 4, y, listW + 4, h);
		last = null;
		for (Module m : list) {
			String g = heading(m);
			if (!g.equals(last) && !g.isEmpty()) {
				ui.text(SdfFont.BOLD, T.t(g), x + 9, cy + 8, 8.5f, Theme.FAINT);
				cy += 24;
			}
			last = g;
			if (cy > y - rowH && cy < y + h) row(m, x, cy, listW, rowH - 2);
			cy += rowH;
		}
		ui.endScissor();
		if (selected != null) inspector(selected, ix + off * 12, y, iw, h);
	}

	private String heading(Module m) {
		if (byName && search.isEmpty()) return ""; // sorted by name the groups are mixed
		return !search.isEmpty() ? "" : star(m) ? "Favourites" : m.group;
	}

	private void row(Module m, float x, float y, float w, float h) {
		int id = Ui.id(m.id, 1);
		boolean over = ui.over(x, y, w, h), sel = m == selected, on = m.enabled(), star = star(m);
		float hov = Anim.clamp01(ui.follow(id, over || ui.focused(id) ? 1 : 0, false));
		if (sel) ui.rect(x, y, w, h, Theme.R, Theme.wash(0x26));
		else if (hov > 0.01f) ui.rect(x, y, w, h, Theme.R, Theme.alpha(Theme.wash(0x16), hov));
		if (m.fixed) ui.right(SdfFont.TEXT, T.t("Always on"), x + w - 8, y + h / 2 - 5, 8, Theme.FAINT);
		if (!m.fixed && ui.toggle(id ^ 0x100, on, x + w - 34, y + h / 2 - 7)) m.setEnabled(!on);
		else if (!m.fixed && (over || star) && ui.iconButton("star" + m.id, star ? "star_on" : "star", x + w - 56, y + h / 2 - 8, 16, star ? T.t("Remove from favourites") : T.t("Add to favourites"), false)) {
			JsonArray a = Config.list("favorites");
			if (star) a.remove(new JsonPrimitive(m.id));
			else a.add(m.id);
		} else if (ui.hot(id, x, y, w - 60, h)) {
			selected = m;
			used(m);
			ui.click();
		}
		if (ui.rightClicked && over) m.settings.forEach(Setting::reset);
		ui.text(SdfFont.TEXT, ui.fit(SdfFont.TEXT, T.t(m.name), 10, w - 70), x + 9, search.isEmpty() ? y + h / 2 - 7 : y + 5, 10, m.blocked() ? Theme.WARN : on ? Theme.TEXT : Theme.MUTED);
		if (search.isEmpty()) return;
		Setting s = dev.fgf.core.Find.setting(search.toString(), m); // where it is, and which setting was meant
		ui.text(SdfFont.TEXT, ui.fit(SdfFont.TEXT, T.t(m.category.title) + (m.group.isEmpty() ? "" : "  /  " + T.t(m.group)) + (s == null ? "" : "  /  " + T.t(s.name)), 8, w - 70), x + 9, y + 19, 8, Theme.FAINT);
	}

	private void inspector(Module m, float x, float y, float w, float h) {
		ui.rect(x, y, w, h, Theme.R, Theme.alpha(Theme.SIDE, 0.55f));
		if (live) {
			// the game behind is the preview
		} else if (m instanceof dev.fgf.hud.HudModule part && !Preview.known(m.id)) { // shows what it is while it is changed
			float ph = Math.min(96, h * 0.26f);
			ui.rect(x + 10, y + 10, w - 20, ph, Theme.R, Theme.wash(0x12));
			dev.fgf.hud.Hud.preview(ui, part, x + 18, y + 16, w - 36, ph - 12, true);
			y += ph + 8;
			h -= ph + 8;
		} else if (h > 200) {
			float ph = Math.min(136, h * 0.36f);
			if (!(m instanceof Custom c && c.shows()) && Preview.draw(ui, m, x + 10, y + 10, w - 20, ph)) {
				y += ph + 8;
				h -= ph + 8;
			}
		}
		float px = x + 14, pw = w - 28, py = y + 13;
		ui.text(SdfFont.BOLD, ui.fit(SdfFont.BOLD, T.t(m.name), 13.5f, pw - 60), px, py, 13.5f, Theme.TEXT);
		if (!m.fixed && ui.toggle(Ui.id(m.id, 2), m.enabled(), x + w - 40, py + 2)) m.setEnabled(!m.enabled());
		if (!m.settings.isEmpty() && ui.iconButton("reset", "undo", x + w - 63, py, 18, T.t("Reset to defaults"), false)) m.settings.forEach(Setting::reset);
		py += 22;
		py += ui.wrap(SdfFont.TEXT, T.t(m.desc), px, py, 8.8f, pw, 12.5f, Theme.MUTED) + 4;
		if (!live && minecraft.level != null && !m.settings.isEmpty()) {
			if (ui.button("live", T.t("Live in the game"), px, py, pw, 20, false)) live(true);
			py += 26;
		}
		if (m.blocked()) py += note(px, py, pw, "shield", T.t("Blocked on this server by your rule"), Theme.BAD);
		else if (m.risk != Module.Risk.SAFE) py += note(px, py, pw, "shield", T.t(m.risk.why), Theme.FAINT);
		if (m.cost == Module.Cost.MEDIUM || m.cost == Module.Cost.HIGH) py += note(px, py, pw, "performance", T.t(m.cost == Module.Cost.HIGH ? "Costs many FPS" : "Costs some FPS"), Theme.WARN);
		py += 6;
		if (m instanceof dev.fgf.hud.HudModule || m instanceof dev.fgf.hud.Bars.Bar) {
			if (ui.button("inspect-move", T.t("Move on the screen"), px, py, 138, 20, false)) minecraft.setScreen(new dev.fgf.hud.HudEditor(this));
			py += 26;
		}
		float areaH = y + h - 8 - py;
		int sid = Ui.id(m.id, 3);
		float content = ui.spring(sid ^ 0x99, 0, false).value, off = ui.scroll(sid, x, py, w - 3, areaH, content);
		ui.scissor(x + 2, py, w - 4, areaH);
		float sy = py - off + 2;
		if (m instanceof Custom c && c.shows()) sy += c.inspect(ui, px, sy, pw);
		for (int i = 0; i < m.settings.size(); i++) sy += ui.setting(m.settings.get(i), Ui.id(m.id, 100 + i * 64), px, sy, pw) + 4;
		if (m instanceof Custom c && !c.shows()) sy += c.inspect(ui, px, sy, pw);
		if (!m.fixed) {
			sy += ui.setting(m.bind, Ui.id(m.id, 4), px, sy, pw) + 4;
			String used = usedBy(m);
			if (used != null) sy += note(px, sy, pw, "shield", T.t("This key is also used by") + " " + used, Theme.WARN);
		}
		ui.endScissor();
		ui.spring(sid ^ 0x99, 0, false).snap(sy + off - py + 10);
	}

	/** What else listens on the module's key: the game, another mod or another module. Null if nothing does. */
	private String usedBy(Module m) {
		if (m.bind.v < 0) return null;
		String key = com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(m.bind.v).getName();
		var out = new java.util.ArrayList<String>();
		for (var k : minecraft.options.keyMappings) if (k.saveString().equals(key)) out.add(T.vanilla(k.getName()) + " (" + k.getCategory().label().getString() + ")");
		for (Module o : dev.fgf.core.Modules.all()) if (o != m && o.bind.v == m.bind.v) out.add(T.t(o.name));
		return out.isEmpty() ? null : String.join(", ", out);
	}

	private float note(float x, float y, float w, String icon, String s, int c) {
		Icons.draw(ui, icon, x, y + 1, 9, c);
		return ui.wrap(SdfFont.TEXT, s, x + 14, y, 8.3f, w - 14, 11.5f, c) + 3;
	}

	/** Modules that need more than settings rows (previews, editors) draw it below their settings and return the height. */
	public interface Custom {
		float inspect(Ui u, float x, float y, float w);

		/** True if this part already is a preview. */
		default boolean shows() {
			return true;
		}
	}
}
