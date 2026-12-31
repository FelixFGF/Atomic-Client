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

/** The settings window (right shift). Six places along the top, on the left only what belongs to the open one, then the content. */
public final class OverlayScreen extends FgfScreen {
	/** Extra views per category, filled by the features. */
	public static final Map<Category, List<Page>> PAGES = new EnumMap<>(Category.class);
	public static Category category = Category.START;
	private static int view; // 0 = first page if the category has one
	private static Module selected;
	private final StringBuilder search = new StringBuilder();
	private final Spring slide = Spring.smooth(0);
	private String searchKey = "";

	// ---- motion: one system for the whole menu. Everything runs on the clock of the menu (Anim.now), so it is the same at every frame rate ----
	/** The marker on the top row and in the rail: two edges on two springs, the leading one is quicker, so it stretches on the way. */
	private final Spring topA = new Spring(0, 190, 23.5f), topB = new Spring(0, 190, 23.5f), railA = new Spring(0, 190, 23.5f), railB = new Spring(0, 190, 23.5f), railFade = Spring.smooth(0);
	private boolean topInit, railInit;
	/** The lit row of the rail, as it was found in the last frame: place in the column, height, left edge, width. */
	private float litU, litH, litX, litW, railTop;
	private boolean lit, litNow;
	private float nextU, nextH, nextX, nextW;
	private static final Map<Category, List<Group>> GROUPS = new EnumMap<>(Category.class);
	/** A page change: where we were, where we are, which way, and what was on show (it leaves while the new page comes in). */
	private int lastPlace = Integer.MIN_VALUE, moveDir;
	private Category lastCat, ghostCat;
	private int lastView, ghostView;
	private Module lastSel, ghostSel;
	private boolean lastSearching, ghostSearching, moving;
	private long moveAt;
	/** What the page that was on show carried into the change: how visible it was and how far it was shifted. */
	private float ghostFade = 1, ghostShift, shown = 1, shift;
	/** Seconds since the new page started to come in, large when nothing moves. It staggers the cards. */
	private float enterT = 99;
	private float muteMx, muteMy, muteDt, muteScroll;
	private boolean muteDown, muteClicked, muteRight, muteReleased, muteDoubled;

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
		watch();
		boolean season = Season.on();
		float s = 0.94f + 0.06f * in, w = Math.min(vw - 28, 924), h = vh - (season ? 62 : 48), x = (vw - w) / 2, y = (vh - h) / 2 + (season ? 4 : 0);
		var pose = ui.g.pose();
		pose.pushMatrix();
		pose.translate(vw / 2, vh / 2);
		pose.scale(s, s);
		pose.translate(-vw / 2, -vh / 2);
		if (ui.pressed(GLFW.GLFW_KEY_F) && !ui.typing()) ui.focusField(1);
		ui.glow(x, y + 6, w, h, Theme.R_LARGE, 26, 0x80000000);
		ui.glass(x, y, w, h, Theme.R_LARGE, Theme.alpha(Theme.WINDOW, Theme.solid));
		// light from below, like in a reactor pool
		ui.gradV(x + 1, y + h * 0.5f, w - 2, h * 0.5f - 1, Theme.R_LARGE, Theme.alpha(Theme.accent, 0), Theme.alpha(Theme.accent, 0.10f));
		ui.glow(x + 30, y + h, w - 60, 1, 0, 22, Theme.alpha(Theme.accent, 0.22f));
		float rail = 146, head = 46;
		ui.rect(x + 1, y + 1, w - 2, head, Theme.R_LARGE - 1, Theme.alpha(Theme.SIDE, 0.85f));
		ui.rect(x + 1, y + head, rail, h - head - 1, Theme.R_LARGE - 1, Theme.alpha(Theme.SIDE, 0.45f));
		head(x, y, w, head, rail);
		column(x, y + head + 8, rail, h - head - 38);
		foot(x, y, rail, h);
		content(x + rail + 16, y + head + 12, w - rail - 32, h - head - 22);
		if (season) {
			Season.snowEdge(ui, x + 6, y + 1, w - 12);
			Season.lights(ui, x + 8, y + 2, w - 16, ui.time);
		}
		pose.popMatrix();
	}

	/** The places along the top. A category that is in none of them belongs to the last one. */
	private record Section(String title, String icon, Category... of) {
	}

	private static final Section[] SECTIONS = {
			new Section("Start", "star", Category.START),
			new Section("Modules", "box", Category.MODULES, Category.HUD),
			new Section("Character", "shirt", Category.COSMETICS),
			new Section("World", "sky", Category.SKY, Category.MUSIC),
			new Section("Friends", "social", Category.SOCIAL, Category.MEDIA),
			new Section("Client", "general", Category.PERFORMANCE, Category.KEYS, Category.MODS, Category.PROFILES, Category.SERVER, Category.AI),
	};

	private static int section(Category c) {
		for (int i = 0; i < SECTIONS.length; i++) if (List.of(SECTIONS[i].of).contains(c)) return i;
		return SECTIONS.length - 1;
	}

	private void head(float x, float y, float w, float h, float rail) {
		Icons.logo(ui, x + 24, y + 10, 26, Theme.logo, Theme.TEXT);
		ui.text(SdfFont.WIDE, "ATOMIC", x + 45, y + 17, 13, Theme.TEXT);
		float find = Math.min(170, w * 0.23f), tx = x + rail, tw = Math.min(84, (w - rail - find - 48) / SECTIONS.length);
		int now = search.isEmpty() ? section(category) : -1;
		if (now >= 0) { // the lit cell glides to the open place and stretches a little on the way
			if (!topInit) {
				topA.snap(tx + now * tw);
				topB.snap(tx + (now + 1) * tw);
				topInit = true;
			}
			glide(topA, topB, tx + now * tw, tx + (now + 1) * tw, ui.dt);
			float at = topA.value, cw = Math.max(8, topB.value - topA.value);
			ui.gradV(at + 3, y + 5, cw - 6, h - 6, Theme.R, Theme.alpha(Theme.accent, 0.03f), Theme.alpha(Theme.accent, 0.30f));
			ui.glow(at + 10, y + h - 1, cw - 20, 1, 0, 8, Theme.alpha(Theme.accent, 0.5f));
			ui.rect(at + 6, y + h - 2, cw - 12, 2, 0, Theme.accent);
		}
		for (int i = 0; i < SECTIONS.length; i++) {
			int id = Ui.id("section", i);
			float cx = tx + i * tw;
			if (ui.hot(id, cx + 2, y + 4, tw - 4, h - 6) && i != now) {
				go(SECTIONS[i].of[0], first(SECTIONS[i].of[0]));
				ui.click();
			}
			float hov = Anim.clamp01(ui.follow(id, i == now || ui.over(cx + 2, y + 4, tw - 4, h - 6) || ui.focused(id) ? 1 : 0, false));
			int col = Theme.mix(Theme.MUTED, Theme.TEXT, hov);
			Icons.draw(ui, SECTIONS[i].icon, cx + tw / 2 - 7.5f, y + 10 - hov, 15, i == now ? Theme.accent : col);
			ui.center(i == now ? SdfFont.BOLD : SdfFont.TEXT, T.t(SECTIONS[i].title), cx + tw / 2, y + 28, 8.6f, col);
		}
		if (ui.field(1, search, T.t("Search all settings (F)"), x + w - find - 34, y + 13, find, 21, false)) selected = null;
		if (ui.iconButton("close", "close", x + w - 28, y + 13, 21, null, false)) onClose();
	}

	/** Everything of the open place, one under the other: categories, their pages, the groups of a long list. */
	private void column(float x, float y, float w, float h) {
		int sid = Ui.id("column", section(category));
		float all = ui.spring(sid ^ 0x99, 0, false).value, off = ui.scroll(sid, x, y, w - 3, h, all), cy = y - off;
		railTop = y - off;
		litNow = false;
		ui.scissor(x, y, w, h);
		marker();
		Section s = SECTIONS[section(category)];
		for (Category c : s.of) {
			List<Page> pages = PAGES.getOrDefault(c, List.of());
			boolean open = c == category && search.isEmpty(), many = s.of.length > 1;
			if (many) {
				if (row(Ui.id("cat", c.ordinal()), T.t(c.title), c.icon, null, x + 8, cy, w - 16, 25, open, open && !c.list() && pages.size() < 2) && !open) go(c, first(c));
				cy += 27;
			}
			float o = many ? Anim.clamp01(ui.follow(Ui.id("catopen", c.ordinal()), open ? 1 : 0, false)) : 1; // the entries under a heading unfold and fold
			if (o > 0.01f) cy += entries(c, pages, x, cy, w, open, many, o);
		}
		lit = litNow;
		litU = nextU;
		litH = nextH;
		litX = nextX;
		litW = nextW;
		ui.endScissor();
		ui.spring(sid ^ 0x99, 0, false).snap(cy + off - y + 6);
	}

	/** The pages of one category and the headings of its list. Returns the height they take now (o = how far they are unfolded). */
	private float entries(Category c, List<Page> pages, float x, float y, float w, boolean open, boolean many, float o) {
		boolean list = false;
		for (Module m : Modules.all()) if (m.category == c) {
			list = true;
			break;
		}
		int n = pages.size() + (list ? 1 : 0);
		float a0 = ui.alpha, used = 0;
		ui.alpha = a0 * o * o; // fading faster than they unfold, so folded rows do not show on top of each other
		if (n > 1 || !many) for (int k = 0; k < n; k++) {
			int i = !c.list() ? k : k == 0 ? n - 1 : k - 1; // there the list comes first
			boolean at = open && i == view;
			if (row(Ui.id("tab" + c.ordinal(), i), T.t(i < pages.size() ? pages.get(i).title() : "All modules"), null, null, x + (many ? 20 : 8), y + used * o, w - (many ? 28 : 16), 21, at, at) && !at && open) go(c, i);
			used += 22;
		}
		List<Group> groups = null;
		if (c.list() && open && view >= pages.size() && !byName) GROUPS.put(c, groups = groups());
		else if (open) GROUPS.remove(c);
		else groups = GROUPS.get(c); // folding: the headings go away with the rest, not before
		if (groups != null) {
			used += 3;
			for (Group g : groups) {
				boolean at = open && g.name.equals(seen);
				if (row(Ui.id("group" + c.ordinal(), g.name.hashCode()), T.t(g.name), null, g.on + "/" + g.all, x + 30, y + used * o, w - 38, 18, at, false) && open) jump = g.name;
				used += 18;
			}
			used += 5;
		}
		ui.alpha = a0;
		return used * o;
	}

	/** The lit row of the rail is one marker that glides from the old row to the new one. It uses the row found in the last frame. */
	private void marker() {
		float dt = ui.dt, fade = railFade.to(lit ? 1 : 0, dt);
		if (!lit && fade < 0.01f) return;
		if (!railInit) {
			railA.snap(litU);
			railB.snap(litU + litH);
			railInit = true;
		}
		if (lit) glide(railA, railB, litU, litU + litH, dt);
		float x = ui.follow(Ui.id("rail", 1), litX, false), w = ui.follow(Ui.id("rail", 2), litW, false), top = railTop + railA.value, hh = Math.max(4, railB.value - railA.value);
		float a0 = ui.alpha;
		ui.alpha = a0 * fade;
		ui.rect(x, top, w, hh, Theme.R, Theme.wash(0x26));
		ui.rect(x, top + hh / 2 - hh * 0.3f, 2, hh * 0.6f, 0, Theme.accent);
		ui.alpha = a0;
	}

	/** Moves the two edges of a marker. The edge in front of the move is the quicker one. */
	private static void glide(Spring a, Spring b, float from, float to, float dt) {
		boolean forward = to > b.value + 0.01f || from > a.value + 0.01f;
		boolean back = to < b.value - 0.01f || from < a.value - 0.01f;
		if (forward != back) { // standing still keeps what the springs have
			a.stiffness = forward ? 190 : 480;
			a.damping = forward ? 23.5f : 37;
			b.stiffness = forward ? 480 : 190;
			b.damping = forward ? 37 : 23.5f;
		}
		a.to(from, dt);
		b.to(to, dt);
	}

	private boolean row(int id, String name, String icon, String count, float x, float y, float w, float h, boolean open, boolean lit) {
		boolean hit = ui.hot(id, x, y, w, h);
		if (hit) ui.click();
		float hov = Anim.clamp01(ui.follow(id, ui.over(x, y, w, h) || ui.focused(id) ? 1 : 0, false)), now = Anim.clamp01(ui.follow(id ^ 0x600, open ? 1 : 0, false));
		if (hov > 0.01f) ui.rect(x, y, w, h, Theme.R, Theme.wash(Math.round(0x14 * hov)));
		if (lit) { // the marker comes here
			litNow = true;
			nextU = y - railTop;
			nextH = h;
			nextX = x;
			nextW = w;
		}
		int col = Theme.mix(Theme.MUTED, Theme.TEXT, Math.max(hov, now));
		float size = h > 20 ? 9.4f : 8.5f, tx = x + 9, room = w - 14;
		if (icon != null) {
			Icons.draw(ui, icon, x + 8, y + h / 2 - 6, 12, Theme.mix(col, Theme.accent, now));
			tx += 17;
			room -= 17;
		}
		if (count != null) {
			float cw = ui.width(SdfFont.TEXT, count, 7.6f);
			ui.text(SdfFont.TEXT, count, x + w - cw - 5, y + h / 2 - 4.7f, 7.6f, Theme.FAINT);
			room -= cw + 4;
		}
		SdfFont f = open ? SdfFont.BOLD : SdfFont.TEXT;
		ui.text(f, ui.fit(f, name, size, room), tx, y + h / 2 - size * 0.66f, size, col);
		return hit;
	}

	private record Group(String name, int on, int all) {
	}

	/** The headings of the open list in their order, with how many are switched on. */
	private List<Group> groups() {
		var out = new java.util.LinkedHashMap<String, int[]>();
		for (Module m : visible()) {
			String g = heading(m);
			if (g.isEmpty()) continue;
			int[] n = out.computeIfAbsent(g, k -> new int[2]);
			if (m.enabled()) n[0]++;
			n[1]++;
		}
		return out.entrySet().stream().map(e -> new Group(e.getKey(), e.getValue()[0], e.getValue()[1])).toList();
	}

	private void foot(float x, float y, float w, float h) {
		for (int i = 0; i < 2; i++) {
			boolean now = T.german() == (i == 1);
			float lx = x + w - 44 + i * 20;
			ui.text(now ? SdfFont.BOLD : SdfFont.TEXT, i == 0 ? "EN" : "DE", lx, y + h - 20, 8, now ? Theme.accent : ui.over(lx - 4, y + h - 24, 19, 17) ? Theme.TEXT : Theme.FAINT);
			if (ui.hot(Ui.id("language", i), lx - 4, y + h - 24, 19, 17)) T.choose(i == 1);
		}
		if (dev.fgf.social.Relay.connected() && dev.fgf.social.Relay.rank == dev.fgf.social.Badge.DEVELOPER) {
			if (ui.button("developer", "Developer", x + 10, y + h - 26, 76, 19, false)) minecraft.setScreen(at(parent, Category.SOCIAL, "Developer"));
		} else ui.text(SdfFont.TEXT, ui.fit(SdfFont.TEXT, T.t("Profile") + ": " + Config.profile(), 8, w - 66), x + 14, y + h - 20, 8, Theme.FAINT);
	}

	/** Looks at where the menu stands now. A new place starts a move: the page that was on show leaves, the new one comes in from the other side. */
	private void watch() {
		int now = place(category, view);
		if (lastPlace != Integer.MIN_VALUE && now != lastPlace && Anim.show()) {
			ghostCat = lastCat;
			ghostView = lastView;
			ghostSel = lastSel;
			ghostSearching = lastSearching;
			ghostFade = moving ? shown : 1; // a second click in the middle of a move takes over from what is visible, nothing pops
			ghostShift = moving ? shift : 0;
			moveDir = Integer.signum(now - lastPlace);
			moveAt = Anim.now();
			moving = true;
		}
		lastPlace = now;
		lastCat = category;
		lastView = view;
		lastSel = selected;
		lastSearching = !search.isEmpty();
	}

	/** The place of a page along the rail, top to bottom, as one number. */
	private static int place(Category c, int v) {
		List<Page> pages = PAGES.getOrDefault(c, List.of());
		int pos = c.list() ? (v >= pages.size() ? 0 : v + 1) : v, s = section(c);
		return s * 10000 + List.of(SECTIONS[s].of).indexOf(c) * 100 + pos;
	}

	private void content(float x, float y, float w, float h) {
		float dur = Anim.motion == 1 ? 0.15f : 0.25f, t = moving ? (Anim.now() - moveAt) / 1e9f : dur;
		if (!Anim.show() || t >= dur) {
			moving = false;
			enterT = 99;
			shown = 1;
			shift = 0;
			body(x, y, w, h);
			return;
		}
		float p = t / dur, out = Anim.clamp01(p / 0.4f), in = Anim.outCubic((p - 0.25f) / 0.75f);
		if (out < 1 && !ghostSearching) ghost(x, y, w, h, out);
		shown = in;
		shift = moveDir * 34 * (1 - in);
		enterT = Anim.motion > 1 ? Math.max(0, t - 0.25f * dur) : 99;
		var pose = ui.g.pose();
		pose.pushMatrix();
		pose.translate(shift, 0);
		float a0 = ui.alpha, mx0 = ui.mx;
		ui.alpha = a0 * in;
		ui.mx = mx0 - shift; // the pointer is in the page's own coordinates, so a click hits what it shows
		body(x, y, w, h);
		ui.mx = mx0;
		ui.alpha = a0;
		pose.popMatrix();
	}

	/** The page that was on show, drawn once more on its way out. It cannot be touched and nothing in it moves on. */
	private void ghost(float x, float y, float w, float h, float out) {
		Category c0 = category;
		int v0 = view;
		Module s0 = selected, h0 = hint;
		boolean r0 = reveal;
		String j0 = jump, g0 = seen;
		category = ghostCat;
		view = ghostView;
		selected = ghostSel;
		muteMx = ui.mx;
		muteMy = ui.my;
		muteDt = ui.dt;
		muteScroll = ui.scroll;
		muteDown = ui.down;
		muteClicked = ui.clicked;
		muteRight = ui.rightClicked;
		muteReleased = ui.released;
		muteDoubled = ui.doubled;
		ui.mx = ui.my = -9999;
		ui.dt = 0;
		ui.scroll = 0;
		ui.down = ui.clicked = ui.rightClicked = ui.released = ui.doubled = false;
		float gone = Anim.outCubic(out), a0 = ui.alpha, e0 = enterT;
		enterT = 99;
		var pose = ui.g.pose();
		pose.pushMatrix();
		pose.translate(ghostShift - moveDir * 20 * gone, 0);
		ui.alpha = a0 * ghostFade * (1 - gone);
		body(x, y, w, h);
		pose.popMatrix();
		ui.alpha = a0;
		enterT = e0;
		ui.mx = muteMx;
		ui.my = muteMy;
		ui.dt = muteDt;
		ui.scroll = muteScroll;
		ui.down = muteDown;
		ui.clicked = muteClicked;
		ui.rightClicked = muteRight;
		ui.released = muteReleased;
		ui.doubled = muteDoubled;
		category = c0;
		view = v0;
		selected = s0;
		hint = h0;
		reveal = r0;
		jump = j0;
		seen = g0;
	}

	private void body(float x, float y, float w, float h) {
		List<Page> pages = PAGES.getOrDefault(category, List.of());
		boolean searching = !search.isEmpty();
		List<Module> modules = visible();
		if (!searching && modules.isEmpty() && view >= pages.size()) view = 0;
		if (!searchKey.contentEquals(search)) {
			searchKey = search.toString();
			slide.snap(0.4f);
		}
		boolean list = searching || view >= pages.size();
		String title = T.t(searching ? "Search" : list || pages.size() == 1 || pages.get(view).title().equals("Overview") ? category.title : pages.get(view).title());
		ui.text(SdfFont.WIDE, title, x, y, 16, Theme.TEXT);
		if (list && !searching && !modules.isEmpty()) {
			int on = 0;
			for (Module m : modules) if (m.enabled()) on++;
			ui.text(SdfFont.TEXT, on + " " + T.t("of") + " " + modules.size() + " " + T.t("on"), x + ui.width(SdfFont.WIDE, title, 16) + 10, y + 6, 9, Theme.MUTED);
			float az = ui.width(SdfFont.TEXT, "A-Z", 8.7f) + 18, only = ui.width(SdfFont.TEXT, T.t("Only on"), 8.7f) + 18;
			if (category.list() && ui.button("by-name", "A-Z", x + w - az, y, az, 19, byName)) byName = !byName;
			if (category.list() && ui.button("only-on", T.t("Only on"), x + w - az - only - 5, y, only, 19, onlyOn)) onlyOn = !onlyOn;
		}
		float off = slide.to(0, ui.dt), before = ui.alpha, top = 29, cy = y + top, ch = h - top;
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
		if (selected != null && !list.contains(selected)) selected = null;
		if (list.isEmpty()) {
			ui.text(SdfFont.TEXT, T.t("No setting has this name. Try a shorter word."), x, y + 8, 9.5f, Theme.MUTED);
			return;
		}
		String last = null;
		h -= 24;
		hint = null;
		float open = Anim.clamp01(ui.follow(Ui.id("drawer", 0), selected != null ? 1 : 0, false));
		float side = Math.min(288, w * 0.5f), gridW = selected != null ? w - side - 14 : w;
		int cols = Math.max(1, (int) ((gridW - 6 + GAP) / (106 + GAP)));
		float tw = (gridW - 6 - (cols - 1) * GAP) / cols, cy = 0;
		int sid = Ui.id("modules", category.ordinal()), col = 0;
		SPOTS.clear();
		int rowNo = 0;
		for (Module m : list) {
			String g = heading(m);
			if (!g.equals(last) && !g.isEmpty()) {
				if (col > 0) cy += TILE + GAP;
				col = 0;
				if (g.equals(jump)) {
					ui.spring(sid, 0, false).target = cy;
					jump = null;
				}
				SPOTS.add(new Spot(null, g, 0, cy));
				cy += 22;
			}
			last = g;
			if (reveal && m == selected && search.isEmpty()) {
				ui.spring(sid, 0, false).snap(Math.max(0, cy - h / 3));
				reveal = false;
			}
			SPOTS.add(new Spot(m, null, col * (tw + GAP), cy));
			SPOTS.get(SPOTS.size() - 1).order = rowNo + col;
			if (++col == cols) {
				col = 0;
				rowNo++;
				cy += TILE + GAP;
			}
		}
		if (col > 0) cy += TILE + GAP;
		float scroll = ui.scroll(sid, x, y, gridW + 5, h, cy + 4);
		ui.scissor(x - 3, y, gridW + 6, h);
		float wide = ui.follow(Ui.id("tilew", 0), tw, false);
		// three layers for the whole grid: plates, items, words. That is three draws, not three per tile
		for (int i = 0; i < SPOTS.size(); i++) {
			Spot p = SPOTS.get(i);
			if (p.m == null) {
				p.sx = p.x;
				p.sy = p.y;
			} else { // tiles glide to their new place when the grid changes
				p.sx = ui.follow(Ui.id(p.m.id, 11), p.x, false);
				p.sy = ui.follow(Ui.id(p.m.id, 12), p.y, false);
			}
			p.sx += x;
			p.sy += y - scroll;
			p.arrive = p.m == null ? 1 : Anim.stagger(enterT, p.order, 0.022f, 0.16f); // one after the other, from the corner
			p.sy += (1 - p.arrive) * 14;
			p.seen = p.sy > y - TILE - 4 && p.sy < y + h + 4;
			if (p.seen && p.m != null) {
				float a0 = ui.alpha;
				ui.alpha = a0 * p.arrive;
				plate(p.m, p.sx, p.sy, wide);
				ui.alpha = a0;
			}
		}
		ui.flush();
		var pose = ui.g.pose();
		for (Spot p : SPOTS) if (p.seen && p.m != null && ui.alpha * p.arrive > 0.6f) { // an item cannot fade, it shows once its card is mostly there
			pose.pushMatrix();
			pose.translate(p.sx + wide / 2 - 16, p.sy + (ui.over(p.sx, p.sy, wide, TILE) ? 5 : 7)); // the item rises a little under the pointer
			pose.scale(2, 2);
			ui.g.renderItem(Tokens.of(p.m), 0, 0);
			pose.popMatrix();
		}
		ui.g.nextStratum();
		for (Spot p : SPOTS) if (p.seen) {
			float a0 = ui.alpha;
			ui.alpha = a0 * p.arrive;
			if (p.m == null) ui.text(SdfFont.BOLD, T.t(p.head), p.sx + 1, p.sy + 6, 9, Theme.MUTED);
			else tile(p.m, p.sx, p.sy, wide);
			ui.alpha = a0;
		}
		ui.endScissor();
		seen = null;
		for (Spot p : SPOTS) if (p.head != null && (seen == null || p.y <= scroll + 24)) seen = p.head;
		// one line explains what is under the pointer
		Module say = hint;
		Icons.draw(ui, "general", x, y + h + 9, 9, say == null ? Theme.FAINT : Theme.accent);
		ui.text(SdfFont.TEXT, ui.fit(SdfFont.TEXT, say == null ? T.t("Click switches, right click opens the settings.") : T.t(say.name) + ": " + T.t(say.desc), 8.8f, gridW - 18), x + 15, y + h + 8, 8.8f, say == null ? Theme.FAINT : Theme.MUTED);
		if (selected != null) {
			float a = ui.alpha;
			ui.alpha = a * open;
			inspector(selected, x + w - side + (1 - open) * 44 + off * 12, y, side, h + 24);
			ui.alpha = a;
		}
	}

	private static final float TILE = 80, GAP = 8, SHOW = 45;
	/** The heading at the top of the list right now, and the module under the pointer. */
	private static String seen;
	private Module hint;
	private static final List<Spot> SPOTS = new ArrayList<>();

	/** One place in the grid: a module or a heading. */
	private static final class Spot {
		final Module m;
		final String head;
		final float x, y;
		float sx, sy, arrive = 1;
		int order;
		boolean seen;

		Spot(Module m, String head, float x, float y) {
			this.m = m;
			this.head = head;
			this.x = x;
			this.y = y;
		}
	}

	private void plate(Module m, float x, float y, float w) {
		int id = Ui.id(m.id, 1);
		float lit = Anim.clamp01(ui.follow(id ^ 0x500, m.enabled() ? 1 : 0, false)), hov = Anim.clamp01(ui.follow(id, ui.over(x, y, w, TILE) || ui.focused(id) ? 1 : 0, false));
		int light = m.blocked() ? Theme.WARN : Theme.accent;
		if (lit > 0.01f) ui.glow(x + 8, y + TILE - 1, w - 16, 1, 0, 9, Theme.alpha(light, 0.32f * lit));
		ui.rect(x, y, w, TILE, Theme.R, Theme.mix(Theme.wash(0x12), Theme.wash(0x22), hov));
		if (lit > 0.01f) { // the light rises from below when it is switched on
			float up = (TILE - 2) * lit;
			ui.gradV(x + 1, y + TILE - 1 - up, w - 2, up, Theme.R, Theme.alpha(light, 0.02f), Theme.alpha(light, 0.30f * lit));
			float bar = (w - 12) * lit;
			ui.rect(x + (w - bar) / 2, y + TILE - 2.4f, bar, 1.4f, 0, light);
		}
		ui.rect(x + 1, y + 1, w - 2, SHOW, Theme.R - 1, Theme.alpha(Theme.SIDE, 0.6f)); // the window with the item
		if (lit > 0.01f) ui.gradV(x + 1, y + 1, w - 2, SHOW, Theme.R - 1, Theme.alpha(light, 0), Theme.alpha(light, 0.42f * lit));
		ui.ring(x, y, w, TILE, Theme.R, m == selected ? 1.2f : 0.7f, m == selected ? Theme.accent : Theme.mix(Theme.wash(0x1C), Theme.alpha(light, 0.45f), lit));
	}

	/** Left click switches, the gear or a right click opens the settings. */
	private void tile(Module m, float x, float y, float w) {
		int id = Ui.id(m.id, 1);
		boolean over = ui.over(x, y, w, TILE), on = m.enabled(), star = star(m);
		float lit = Anim.clamp01(ui.follow(id ^ 0x500, on ? 1 : 0, false));
		if (lit < 0.99f) ui.rect(x + 1, y + 1, w - 2, SHOW, Theme.R - 1, Theme.alpha(Theme.SIDE, 0.5f * (1 - lit))); // an unlit cell is dark
		if (over) hint = m;
		ui.center(SdfFont.BOLD, ui.fit(SdfFont.BOLD, T.t(m.name), 8.9f, w - 10), x + w / 2, y + SHOW + 6, 8.9f, m.blocked() ? Theme.WARN : Theme.mix(Theme.MUTED, Theme.TEXT, 0.35f + 0.65f * lit));
		String second;
		if (search.isEmpty()) second = T.t(m.blocked() ? "Blocked" : m.fixed ? "Settings" : on ? "On" : "Off");
		else {
			Setting s = dev.fgf.core.Find.setting(search.toString(), m); // where it is, and which setting was meant
			second = s == null ? T.t(m.group.isEmpty() ? m.category.title : m.group) : T.t(s.name);
		}
		ui.text(SdfFont.TEXT, ui.fit(SdfFont.TEXT, second, 8, w - 32), x + 9, y + TILE - 15.5f, 8, m.blocked() ? Theme.WARN : on && search.isEmpty() ? Theme.accent : Theme.FAINT);
		boolean gear = ui.iconButton("gear" + m.id, "general", x + w - 20, y + TILE - 20, 16, T.t("Settings"), m == selected);
		boolean fav = (over || star) && ui.iconButton("star" + m.id, star ? "star_on" : "star", x + w - 20, y + 4, 16, star ? T.t("Remove from favourites") : T.t("Add to favourites"), false);
		if (fav) {
			JsonArray a = Config.list("favorites");
			if (star) a.remove(new JsonPrimitive(m.id));
			else a.add(m.id);
		} else if (gear || ui.rightClicked && over) {
			selected = m == selected ? null : m;
			if (selected != null) used(m);
			ui.click();
		} else if (!(ui.over(x + w - 21, y, 21, 22) || ui.over(x + w - 21, y + TILE - 21, 21, 21)) && ui.hot(id, x, y, w, TILE)) {
			if (m.fixed) selected = m;
			else m.setEnabled(!on);
			ui.click();
		}
	}

	private String heading(Module m) {
		if (byName && search.isEmpty()) return ""; // sorted by name the groups are mixed
		return !search.isEmpty() ? "" : star(m) ? "Favourites" : m.group;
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
			if (!(m instanceof Custom c && c.shows() && !c.both()) && Preview.draw(ui, m, x + 10, y + 10, w - 20, ph)) {
				y += ph + 8;
				h -= ph + 8;
			}
		}
		float px = x + 14, pw = w - 28, py = y + 13;
		ui.text(SdfFont.BOLD, ui.fit(SdfFont.BOLD, T.t(m.name), 13.5f, pw - 84), px, py, 13.5f, Theme.TEXT);
		float rx = x + w - 14;
		if (!live) {
			rx -= 18;
			if (ui.iconButton("drawer-close", "close", rx, py, 18, T.t("Close"), false)) selected = null;
			rx -= 6;
		}
		if (!m.fixed && ui.toggle(Ui.id(m.id, 2), m.enabled(), rx - 26, py + 2)) m.setEnabled(!m.enabled());
		if (!m.settings.isEmpty() && ui.iconButton("reset", "undo", rx - 49, py, 18, T.t("Reset to defaults"), false)) m.settings.forEach(Setting::reset);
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

		/** True if this part stands on top and the usual preview stays as well. */
		default boolean both() {
			return false;
		}
	}
}
