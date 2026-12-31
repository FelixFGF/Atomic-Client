package dev.fgf.menu;

import dev.fgf.FgfClient;
import dev.fgf.core.Category;
import dev.fgf.core.Config;
import dev.fgf.core.T;
import dev.fgf.ui.Anim;
import dev.fgf.ui.FgfScreen;
import dev.fgf.ui.Icons;
import dev.fgf.ui.OverlayScreen;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Season;
import dev.fgf.ui.Spring;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;

import java.util.List;

/** Title screen: list left, own player right, scene behind. Worlds and servers open as panels in the same picture. */
public final class MenuScreen extends FgfScreen {
	enum View {HOME, WORLDS, SERVERS}

	private static final String[] NAMES = {"Singleplayer", "Multiplayer", "Friends", "Wardrobe", "Mods", "Options", "Quit game"};
	private static boolean seen;
	private static View start = View.HOME;
	private View view = start;
	private final Spring slide = new Spring(0, 170, 25);
	private final BigList list = new BigList("menu", NAMES.length);
	private final Figure figure = new Figure();
	private final Worlds worlds = new Worlds(this);
	private final Servers servers = new Servers(this);
	private float age;
	public float zoom = 1;
	private boolean grabbed;
	private float lastX;

	public MenuScreen() {
		super("Atomic Client", null);
		start = View.HOME;
		if (view != View.HOME) slide.snap(1);
	}

	/** Called for every screen change. */
	public static Screen replace(Screen next) {
		var mc = net.minecraft.client.Minecraft.getInstance();
		next = PauseMenu.replace(next);
		if (next != null && next == vanilla) return next;
		if (Scenes.module == null || !Scenes.module.on() || !Scenes.module.title.v) return next;
		boolean title = next instanceof TitleScreen || next == null && mc.level == null && mc.screen != null && seen;
		// the game opens its own lists after leaving a server or a world, ours stand in the menu
		if (mc.level == null && next instanceof net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen) start = View.SERVERS;
		else if (mc.level == null && next instanceof net.minecraft.client.gui.screens.worldselection.SelectWorldScreen) start = View.WORLDS;
		else if (!title) return next;
		seen = true;
		return dev.fgf.setup.SetupScreen.needed() ? new dev.fgf.setup.SetupScreen(new MenuScreen()) : new MenuScreen();
	}

	/** Opens the menu with a panel: HOME, WORLDS or SERVERS. */
	public static void open(String view) {
		returnTo(View.valueOf(view));
		net.minecraft.client.Minecraft.getInstance().setScreen(new MenuScreen());
	}

	/** Comes back to the server list after a failed connection. */
	static void returnTo(View v) {
		start = v;
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return true;
	}

	@Override
	public void onClose() {
		if (view != View.HOME) go(View.HOME);
	}

	void go(View v) {
		if (v == View.WORLDS) worlds.load();
		if (v == View.SERVERS) servers.load();
		if (v != View.HOME) view = v;
		else worlds.close();
		target = v == View.HOME ? 0 : 1; // camera, figure and page move there, nothing is cut or faded over
		if (v == View.HOME) list.hit = -1;
		Scenes.aim(v == View.SERVERS ? 2 : 1, target);
		if (age == 0) slide.snap(target);
	}

	private float target;

	void open(Screen s) {
		minecraft.setScreen(s);
	}

	@Override
	protected void draw(float in) {
		if (Scenes.closing()) return;
		if (view != View.HOME && age == 0) go(view);
		age += ui.dt;
		float s = Anim.show() ? slide.to(target, ui.dt) : target;
		if (target == 0 && s < 0.02f) view = View.HOME;
		zoom = 1;
		if (target == 0) Scenes.aim(0, 0); // back from a page of its own: the camera flies home
		if (ui.clicked && Scenes.moving()) {
			Scenes.skip(); // a second click ends the flight at once, the click itself still acts
			slide.snap(target);
			s = target;
		}
		Scenes.side = target == 0 ? 0 : view == View.SERVERS ? 1 : -1;
		boolean season = Season.on();
		// calm area behind the list so every scene stays readable
		ui.gradH(-1, -1, vw * 0.5f, vh + 2, 0, 0xB0080A12, 0x00080A12);
		figure(s);
		home(1 - Anim.clamp01(s * 2.5f), s);
		if (view != View.HOME) {
			float before = ui.alpha, a = Anim.clamp01((s - 0.25f) * 1.8f), w = Math.min(vw - 60, Math.max(620, vw * 0.70f)), h = vh - 70, x = 30, y = 35;
			ui.alpha = a;
			boolean dead = target == 0; // on its way out the page does not take clicks
			float smx = ui.mx, smy = ui.my;
			boolean sclick = ui.clicked, sdown = ui.down;
			if (dead) {
				ui.mx = ui.my = -9999;
				ui.clicked = ui.down = false;
			}
			var pose = ui.g.pose();
			pose.pushMatrix();
			pose.translate(-(1 - s) * 90, 0); // the list leaves to the left, the page follows from there
			ui.glow(x, y + 6, w, h, Theme.R_LARGE, 26, 0x80000000);
			ui.glass(x, y, w, h, Theme.R_LARGE, Theme.alpha(Theme.WINDOW, Theme.solid));
			if (ui.iconButton("menu-back", "back", x + 16, y + 17, 22, T.t("Back"), false)) go(View.HOME);
			if (view == View.WORLDS) worlds.draw(ui, x + 48, y + 16, w - 66, h - 32);
			else servers.draw(ui, x + 48, y + 16, w - 66, h - 32);
			if (season) {
				Season.snowEdge(ui, x + 6, y + 1, w - 12);
				Season.lights(ui, x + 8, y + 2, w - 16, ui.time);
			}
			pose.popMatrix();
			if (dead) {
				ui.mx = smx;
				ui.my = smy;
				ui.clicked = sclick;
				ui.down = sdown;
			}
			ui.alpha = before;
		}
	}

	/** The figure never disappears: it floats from its place in the menu to a smaller one beside the page. */
	private void figure(float s) {
		float in = Anim.enabled ? Anim.outCubic(Anim.clamp01((age - 0.05f) / 0.7f)) : 1, mid = Anim.enabled ? 4 * Anim.clamp01(s) * (1 - Anim.clamp01(s)) : 0;
		float h = vh * Anim.lerp(0.84f, 0.50f, s), cx = Anim.lerp(vw - vw * 0.07f - Math.min(300, vw * 0.32f) / 2, vw - vw * 0.13f, s), y = Anim.lerp(vh * 0.13f, vh * 0.30f, s) - 46 * mid + (1 - in) * 60;
		float side = view == View.SERVERS ? 1 : -1;
		figure.lean = 0.22f * side * mid;
		figure.fly = Math.max(mid, 0.25f * s);
		figure.hover = Scenes.module.floats.v && Anim.enabled ? 1 : 0;
		float before = figure.turn;
		figure.turn += side * 360 * Anim.inOut(Anim.clamp01(s)) + 14 * s;
		ui.flush();
		ui.g.pose().pushMatrix();
		ui.g.pose().identity();
		figure.draw(ui.g, cx - h * 0.3f, y + 5 * s * net.minecraft.util.Mth.sin(ui.time * 1.3f), h * 0.6f, h, k, ui.mx, ui.my, ui.dt);
		ui.g.pose().popMatrix();
		figure.turn = before + (figure.turn - before - side * 360 * Anim.inOut(Anim.clamp01(s)) - 14 * s);
	}

	private void home(float show, float s) {
		if (show <= 0.01f) return;
		float all = ui.alpha;
		ui.alpha = all * show;
		float x = 46 - s * 60;
		float first = Anim.enabled ? Anim.outCubic(Anim.clamp01(age / 0.5f)) : 1;
		ui.alpha = all * show * first;
		Icons.logo(ui, x, 42, 46, Theme.logo, Theme.TEXT);
		ui.text(SdfFont.WIDE, "Atomic Client", x + 60, 45, 31, 0xFFFFFFFF);
		if (Season.now() != Season.Kind.NONE) ui.text(SdfFont.TEXT, T.t(Season.now().greeting), x + 62, 80, 10, 0xFFE9D9B0);
		boolean live = target == 0;
		int pressed = list.draw(ui, NAMES, 2, x + 14, Math.max(112, (vh - BigList.height(NAMES.length, 2)) / 2 + 8), age, live);
		if (pressed >= 0) press(pressed);
		ui.alpha = all * show * first;
		scene(x, live);
		extras(live);
		icons(live);
		var newer = dev.fgf.social.UpdateCheck.newer();
		if (live && dev.fgf.social.UpdateCheck.ask()) net.minecraft.client.Minecraft.getInstance().setScreen(new UpdateScreen(this, newer));
		if (newer != null) {
			String say = T.t("Update available") + " " + newer.version();
			float uw = ui.width(SdfFont.BOLD, say, 9.5f) + 30;
			if (ui.button(Ui.id("title-update", 0), say, "download", vw - 20 - uw, vh - 48, uw, 24, true) && live) net.minecraft.client.Minecraft.getInstance().setScreen(new UpdateScreen(this, newer));
		}
		float fw = Math.min(300, vw * 0.32f), fh = vh * 0.84f, fx = vw - fw - vw * 0.07f, fy = vh * 0.13f;
		boolean over = ui.over(fx, fy, fw, fh - 30);
		if (ui.clicked && over && live) {
			grabbed = true;
			lastX = ui.mx;
		}
		if (!ui.down) grabbed = false;
		if (grabbed) {
			figure.turn += (ui.mx - lastX) * 0.9f;
			figure.drag = (ui.mx - lastX) * 0.9f / Math.max(0.005f, ui.dt);
			lastX = ui.mx;
		}
		String version = "Atomic Client " + FabricLoader.getInstance().getModContainer(FgfClient.ID).map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("") + (dev.fgf.social.Relay.unofficial ? " (modified)" : "") + "  Minecraft 1.21.11";
		ui.right(SdfFont.TEXT, version, vw - 20, vh - 22, 8, 0xB0FFFFFF);
		players();
		ui.alpha = all;
	}

	/** Bottom right: friends and everybody with Atomic. Only real numbers from the relay, nothing without it. */
	private void players() {
		if (!dev.fgf.social.Relay.connected()) return;
		var friends = dev.fgf.social.Relay.FRIENDS.values();
		int there = (int) friends.stream().filter(f -> f.online()).count();
		float y = vh - 66;
		if (dev.fgf.social.Relay.total() > 0) {
			line(y, "globe", T.t("Atomic players worldwide"), String.format("%,d", dev.fgf.social.Relay.online()), " " + T.t("online"), String.format("  /  %,d ", dev.fgf.social.Relay.total()) + T.t("in total"), dev.fgf.social.Relay.online() > 0);
			y -= 36;
		}
		line(y, "social", T.t("Your friends"), Integer.toString(there), "/" + friends.size(), " " + T.t("online"), there > 0);
	}

	/** One pill: icon, name on the left, the number that counts in green on the right with a pulsing dot. */
	private void line(float y, String icon, String what, String now, String of, String rest, boolean good) {
		float a = ui.width(SdfFont.TEXT, what, 10), n = ui.width(SdfFont.BOLD, now, 13), o = ui.width(SdfFont.BOLD, of, 10), r = ui.width(SdfFont.TEXT, rest, 9);
		float w = a + n + o + r + 70, x = vw - 20 - w;
		ui.rect(x, y, w, 30, 15, 0xA80C0D15);
		ui.rect(x + 5, y + 5, 20, 20, 10, good ? 0x3339E58C : 0x22FFFFFF);
		dev.fgf.ui.Icons.draw(ui, icon, x + 9, y + 9, 12, good ? Theme.GOOD : 0xD0FFFFFF);
		ui.text(SdfFont.TEXT, what, x + 31, y + 9.5f, 10, 0xD0FFFFFF);
		float vx = x + 40 + a;
		if (good) {
			float beat = (float) (System.nanoTime() % 1_800_000_000L) / 1_800_000_000L;
			ui.circle(vx + 3, y + 15, 3 + 4 * beat, Theme.alpha(Theme.GOOD, 0.35f * (1 - beat)));
		}
		ui.circle(vx + 3, y + 15, 3, good ? Theme.GOOD : Theme.FAINT);
		vx += 10;
		ui.text(SdfFont.BOLD, now, vx, y + 7.5f, 13, good ? Theme.GOOD : 0xFFFFFFFF);
		ui.text(SdfFont.BOLD, of, vx + n, y + 9.5f, 10, 0xFFFFFFFF);
		ui.text(SdfFont.TEXT, rest, vx + n + o, y + 10, 9, 0x90FFFFFF);
	}

	private List<ModButtons.Extra> extras = List.of();

	@Override
	protected void init() {
		super.init();
		list.hit = -1;
		extras = ModButtons.of(net.minecraft.client.gui.screens.TitleScreen::new, width, height);
	}

	/** The game's own title screen, asked for by the button below: there the buttons of other mods are real ones. */
	private static Screen vanilla;

	private void extras(boolean live) {
		float x = vw - 150, y = 52;
		if (ModButtons.MOD_MENU) {
			if (ui.button(Ui.id("mod-menu", 0), "Mod Menu", "box", x, y, 130, 21, false) && live) ModButtons.modMenu();
			y += 25;
		}
		if (!extras.isEmpty()) {
			if (ui.button(Ui.id("mod-menus", 0), T.t("Other mods"), "box", x, y, 130, 21, false) && live) {
				vanilla = new TitleScreen();
				open(vanilla);
			}
			y += 25;
		}
		if (ui.button(Ui.id("menu-vanilla", 0), T.t("Minecraft menu"), "undo", x, y, 130, 21, false) && live) {
			ModButtons.use(true, false);
			open(new TitleScreen());
		}
	}

	private void scene(float x, boolean live) {
		var info = Scenes.ALL[Scenes.module.scene.v];
		float y = vh - 48;
		Scenes.autoRepair();
		if (live && Scenes.failing()) {
			String say = T.t("The animated background does not run on this graphics card.");
			float cw = ui.width(SdfFont.TEXT, say, 9.5f) + 118;
			ui.rect(x, y - 38, cw, 28, 14, 0xB0101119);
			ui.text(SdfFont.TEXT, say, x + 14, y - 30, 9.5f, 0xFFFFFFFF);
			if (ui.button("scene-fix", T.t("Fix it"), x + cw - 92, y - 35, 84, 22, true)) minecraft.setScreen(new FixScreen(this));
		}
		if (live && ui.iconButton("scene-prev", "back", x, y + 3, 22, T.t("Previous scene"), false)) scene(-1);
		if (live && ui.iconButton("scene-next", "next", x + 25, y + 3, 22, T.t("Next scene"), false)) scene(1);
		ui.text(SdfFont.BOLD, T.t(info.name()), x + 58, y, 11.5f, 0xFFFFFFFF);
		ui.text(SdfFont.TEXT, T.t(info.desc()), x + 58, y + 15, 8.8f, 0xD0FFFFFF);
	}

	private void scene(int by) {
		var c = Scenes.module.scene;
		Change.back = by < 0;
		int from = c.v;
		c.v = Math.floorMod(c.v + by, c.options.length);
		Change.scene(from, c.v, ui.mx / vw, ui.my / vh);
		ui.click();
	}

	private void icons(boolean live) {
		String name = minecraft.getUser().getName();
		float w = ui.width(SdfFont.BOLD, name, 10) + 38, x = vw - 20 - w, y = 18;
		ui.rect(x, y, w, 26, 13, 0x8C101119);
		ui.circle(x + 14, y + 13, 3.2f, Theme.GOOD);
		ui.text(SdfFont.BOLD, name, x + 24, y + 7, 10, 0xFFFFFFFF);
		// only what the big list on the left does not already offer
		String[][] all = {{"image", "Screenshots and clips"}, {"bell", "Messages"}, {"star", "Atomic Pass"}, {"link", "Discord"}};
		for (int i = all.length - 1; i >= 0; i--) {
			x -= 31;
			boolean hit = ui.iconButton("menu-" + all[i][1], all[i][0], x, y + 1, 24, T.t(all[i][1]), false) && live;
			if (!hit) continue;
			switch (i) {
				case 0 -> open(OverlayScreen.at(this, Category.GENERAL, "Pictures"));
				case 1 -> open(OverlayScreen.at(this, Category.GENERAL, "Messages"));
				case 2 -> open(OverlayScreen.at(this, Category.COSMETICS, "Atomic Pass"));
				default -> dev.fgf.social.Links.open(this, dev.fgf.social.Links.DISCORD);
			}
		}
	}

	private void press(int i) {
		list.hit = i;
		Scenes.push(ui.mx / vw, ui.my / vh);
		if (i != 0 && i != 1) Scenes.aim(i == 2 ? 3 : i == 3 ? 4 : i == 4 ? 5 : 6, 1);
		switch (i) {
			case 0 -> go(View.WORLDS);
			case 1 -> go(View.SERVERS);
			case 2 -> open(OverlayScreen.at(this, Category.SOCIAL, "Friends"));
			case 3 -> open(OverlayScreen.at(this, Category.COSMETICS, "Wardrobe"));
			case 4 -> open(OverlayScreen.at(this, Category.GENERAL, "Mods"));
			case 5 -> open(new OptionsScreen(this, minecraft.options));
			default -> {
				Config.save();
				Scenes.quit();
			}
		}
	}

	@Override
	public void tick() {
		servers.tick();
	}

	@Override
	public void removed() {
		super.removed();
		servers.stop();
	}
}
