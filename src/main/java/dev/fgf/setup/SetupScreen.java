package dev.fgf.setup;

import com.google.gson.JsonObject;
import dev.fgf.core.Config;
import dev.fgf.core.Permission;
import dev.fgf.core.T;
import dev.fgf.ui.Anim;
import dev.fgf.ui.FgfScreen;
import dev.fgf.ui.Icons;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Season;
import dev.fgf.ui.Spring;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Toasts;
import dev.fgf.ui.Ui;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;

/** First start: asks before anything is read, sent or changed. Can be repeated from General. */
public final class SetupScreen extends FgfScreen {
	private static final String[] STEPS = {"Start", "Style", "Permissions", "This PC", "Faster mods", "Summary"};

	/** Measured or known use, licence as listed on Modrinth. */
	private record Boost(String slug, String name, String licence, String why, boolean on) {
	}

	private static final Boost[] BOOSTS = {
			new Boost("sodium", "Sodium", "PolyForm Shield", "New chunk renderer. By far the largest gain in our tests.", true),
			new Boost("lithium", "Lithium", "LGPL-3.0", "Lighter game logic, steadier frame times.", true),
			new Boost("immediatelyfast", "ImmediatelyFast", "LGPL-3.0", "Faster interface, text and entities.", true),
			new Boost("badoptimizations", "BadOptimizations", "ISC", "Skips work for unchanged light and sky.", true),
			new Boost("entityculling", "EntityCulling", "tr7zw Protective License", "Skips entities behind walls. Helps in full places.", true),
			new Boost("ferrite-core", "FerriteCore", "MIT", "Less memory use. No FPS gain in our tests.", false),
			new Boost("dynamic-fps", "Dynamic FPS", "MIT", "Saves power while the window is in the background.", false),
			new Boost("iris", "Iris", "LGPL-3.0", "Needed for shader packs. Our sky pauses while one is active.", false),
	};
	private final boolean[] pick = new boolean[BOOSTS.length];
	private final List<String> files = new ArrayList<>(), problems = new ArrayList<>();
	private final Spring slide = Spring.smooth(0);
	private final JsonObject before = Config.snapshot().deepCopy(), rights;
	private final int downloadsBefore = Config.list("downloads").size();
	private int step, preset = -1;
	private boolean guided = true, loading, undone;

	public SetupScreen(Screen parent) {
		super("Atomic setup", parent);
		if (!Config.global.has("permissions")) Config.global.add("permissions", new JsonObject());
		rights = Config.global.getAsJsonObject("permissions").deepCopy();
		for (int i = 0; i < pick.length; i++) pick[i] = BOOSTS[i].on;
		if (Config.flag("setup_done") && Consent.open() > 0) {
			step = 2; // an update brought a new permission: ask only that
			guided = false;
		}
	}

	/** True at the first start and whenever there is something the user was never asked. */
	public static boolean needed() {
		return !Config.flag("setup_done") || Consent.open() > 0;
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}

	/** Jump to a page. */
	public void step(int s) {
		go(s);
	}

	private void go(int s) {
		slide.snap(s > step ? 1 : -1);
		step = s;
		if (s == 3) Hardware.read();
	}

	private void finish() {
		for (Permission p : Permission.values()) if (!p.decided()) p.set(false);
		Config.global.addProperty("setup_done", true);
		Config.save();
		leave(null);
	}

	@Override
	protected void draw(float in) {
		ui.alpha = Anim.clamp01(in);
		ui.rect(-2, -2, vw + 4, vh + 4, 0, 0x50060B0E);
		float w = Math.min(vw - 40, 760), h = Math.min(vh - 50, 460), x = (vw - w) / 2, y = (vh - h) / 2;
		ui.glow(x, y + 6, w, h, Theme.R_LARGE, 26, 0x80000000);
		ui.glass(x, y, w, h, Theme.R_LARGE, Theme.alpha(Theme.WINDOW, Math.max(0.95f, Theme.solid)));
		float rail = 150;
		ui.rect(x + 1, y + 1, rail, h - 2, Theme.R_LARGE - 1, Theme.alpha(Theme.SIDE, 0.75f));
		Icons.logo(ui, x + 27, y + 21, 29, Theme.logo, Theme.TEXT);
		ui.text(SdfFont.WIDE, "ATOMIC", x + 52, y + 24, 14, Theme.TEXT);
		for (int i = 0; i < STEPS.length; i++) {
			float sy = y + 76 + i * 34;
			boolean skipped = !guided && i != 0 && i != 2;
			int c = i == step ? Theme.TEXT : skipped ? Theme.alpha(Theme.FAINT, 0.5f) : i < step ? Theme.MUTED : Theme.FAINT;
			if (i < STEPS.length - 1) ui.rect(x + 25.4f, sy + 15, 1.2f, 20, 0, Theme.wash(i < step ? 0x80 : 0x28));
			ui.circle(x + 26, sy + 6, i == step ? 5.5f : 4, i <= step && !skipped ? Theme.accent : Theme.wash(0x40));
			ui.text(i == step ? SdfFont.BOLD : SdfFont.TEXT, T.t(STEPS[i]), x + 42, sy, 10, c);
		}
		float off = slide.to(0, ui.dt), cx = x + rail + 24 + off * 26, cw = w - rail - 46, cy = y + 24, ch = h - 86, base = ui.alpha;
		ui.alpha = base * (1 - Anim.clamp01(Math.abs(off)));
		switch (step) {
			case 0 -> start(cx, cy, cw);
			case 1 -> presets(cx, cy, cw);
			case 2 -> {
				ui.text(SdfFont.WIDE, T.t("What may the client do?"), cx, cy, 17, Theme.TEXT);
				ui.text(SdfFont.TEXT, T.t("Nothing of this happens without your yes. Everything starts at no."), cx, cy + 24, 9.2f, Theme.MUTED);
				Consent.list(ui, cx, cy + 44, cw, ch - 44);
			}
			case 3 -> hardware(cx, cy, cw, ch);
			case 4 -> mods(cx, cy, cw, ch);
			default -> summary(cx, cy, cw, ch);
		}
		ui.alpha = base;
		buttons(x + rail + 24, y + h - 44, w - rail - 46);
		if (Season.on()) {
			Season.snowEdge(ui, x + 6, y + 1, w - 12);
			Season.lights(ui, x + 8, y + 2, w - 16, ui.time);
		}
	}

	private void buttons(float x, float y, float w) {
		if (step == 0) return;
		if (step > 0 && !undone && !(step == 2 && !guided) && ui.button("setup-back", T.t("Back"), x, y, 80, 26, false)) go(step - 1);
		if (step == 2) {
			int open = Consent.open();
			if (open > 0 && ui.button("setup-rest", T.t("No to the rest"), x + w - 250, y, 120, 26, false)) for (Permission p : Permission.values()) if (!p.decided()) p.set(false);
			String label = open > 0 ? open + " " + T.t("open") : T.t(guided ? "Next" : "Done");
			if (ui.button("setup-next", label, x + w - 120, y, 120, 26, open == 0) && open == 0) {
				if (guided) go(3);
				else finish();
			}
			return;
		}
		if (step == 5) {
			if (ui.button("setup-done", T.t("Done"), x + w - 120, y, 120, 26, true)) finish();
			return;
		}
		if (ui.button("setup-next", T.t("Next"), x + w - 120, y, 120, 26, !loading) && !loading) go(step + 1);
	}

	private void start(float x, float y, float w) {
		if (!T.chosen()) {
			ui.text(SdfFont.WIDE, "Language", x, y + 40, 23, Theme.TEXT);
			ui.wrap(SdfFont.TEXT, "You can change it any time at the bottom left of the settings.\nDu kannst sie jederzeit unten links in den Einstellungen ändern.", x, y + 78, 10.5f, w - 20, 16, Theme.MUTED);
			if (ui.button("setup-en", "English", x, y + 130, 150, 32, true)) T.choose(false);
			if (ui.button("setup-de", "Deutsch", x + 162, y + 130, 150, 32, false)) T.choose(true);
			return;
		}
		ui.wrap(SdfFont.WIDE, T.t("Shall I set everything up for you?"), x, y + 40, 23, w, 30, Theme.TEXT);
		ui.wrap(SdfFont.TEXT, T.t("It takes about two minutes. You see every step, nothing on this PC is read or changed before you say yes, and the last page can undo everything."), x, y + 112, 10.5f, w - 20, 16, Theme.MUTED);
		if (ui.button("setup-yes", T.t("Yes, guide me"), x, y + 186, 150, 32, true)) {
			guided = true;
			go(1);
		}
		if (ui.button("setup-no", T.t("No, I do it myself"), x + 162, y + 186, 150, 32, false)) {
			guided = false;
			go(2);
		}
	}

	private void presets(float x, float y, float w) {
		ui.text(SdfFont.WIDE, T.t("How do you play?"), x, y, 17, Theme.TEXT);
		ui.text(SdfFont.TEXT, T.t("This switches modules on and off. You can change each one later with right shift."), x, y + 24, 9.2f, Theme.MUTED);
		for (int i = 0; i < Presets.ALL.length; i++) {
			var p = Presets.ALL[i];
			float ry = y + 48 + i * 57;
			boolean sel = i == preset, over = ui.over(x, ry, w, 51);
			ui.rect(x, ry, w, 51, Theme.R, sel ? Theme.alpha(Theme.accent, 0.28f) : Theme.wash(over ? 0x26 : 0x12));
			if (sel) ui.ring(x, ry, w, 51, Theme.R, 1.2f, Theme.accent);
			Icons.draw(ui, p.icon(), x + 15, ry + 16, 19, sel ? Theme.TEXT : Theme.MUTED);
			ui.text(SdfFont.BOLD, T.t(p.name()), x + 50, ry + 9, 12, Theme.TEXT);
			if (p.name().equals("Pretty")) ui.right(SdfFont.BOLD, T.t("Recommended"), x + w - 12, ry + 10, 9.5f, Theme.accent);
			ui.text(SdfFont.TEXT, ui.fit(SdfFont.TEXT, T.t(p.desc()), 9, w - 60), x + 50, ry + 28, 9, Theme.MUTED);
			if (ui.hot(Ui.id("preset", i), x, ry, w, 51)) {
				if (preset >= 0) {
					Config.apply(before);
					Presets.undo();
				}
				preset = i;
				Presets.apply(i);
				ui.click();
			}
		}
	}

	private void hardware(float x, float y, float w, float h) {
		ui.text(SdfFont.WIDE, T.t("This PC"), x, y, 17, Theme.TEXT);
		if (!Permission.HARDWARE.granted()) {
			ui.wrap(SdfFont.TEXT, T.t("You said no to the hardware check, so nothing was read. Go on with Next, or go back and allow it."), x, y + 30, 10, w, 15, Theme.MUTED);
			return;
		}
		Hardware.read();
		hardwareList(ui, x, y + 28, w, h - 28);
	}

	/** Also used on the performance page. */
	static void hardwareList(Ui ui, float x, float y, float w, float h) {
		String[][] rows = {{"Processor", Hardware.cpu}, {"Graphics card", Hardware.gpu}, {"Memory", Hardware.ram}, {"Java", Hardware.java}, {"Screen", Hardware.screen}};
		for (int i = 0; i < rows.length; i++) {
			ui.text(SdfFont.TEXT, T.t(rows[i][0]), x, y + i * 16, 9, Theme.FAINT);
			ui.text(SdfFont.TEXT, rows[i][1] == null ? "..." : ui.fit(SdfFont.TEXT, rows[i][1], 9, w - 100), x + 96, y + i * 16, 9, Theme.TEXT);
		}
		float ty = y + 90, area = h - 90, off = ui.scroll(Ui.id("tips", 0), x, ty, w, area, Hardware.tips.size() * 42);
		ui.scissor(x, ty, w, area);
		for (int i = 0; i < Hardware.tips.size(); i++) {
			var t = Hardware.tips.get(i);
			float ry = ty + i * 42 - off;
			ui.rect(x, ry, w - 6, 38, Theme.R, Theme.wash(0x12));
			ui.text(SdfFont.BOLD, T.t(t.title()), x + 10, ry + 6, 9.8f, Theme.TEXT);
			ui.wrap(SdfFont.TEXT, T.t(t.why()), x + 10, ry + 20, 8.3f, w - 110, 10, Theme.MUTED);
			if (t.apply() != null && ui.button("tip" + i, T.t(t.title().startsWith("Java") ? "Copy" : "Apply"), x + w - 82, ry + 8, 68, 21, false)) {
				t.apply().run();
				Toasts.good(T.t(t.title()));
				net.minecraft.client.Minecraft.getInstance().options.save();
			}
		}
		ui.endScissor();
	}

	private void mods(float x, float y, float w, float h) {
		ui.text(SdfFont.WIDE, T.t("Faster mods"), x, y, 17, Theme.TEXT);
		if (!Permission.MODRINTH.granted()) {
			ui.wrap(SdfFont.TEXT, T.t("You said no to downloads from modrinth.com. Go on with Next, or go back and allow it."), x, y + 30, 10, w, 15, Theme.MUTED);
			return;
		}
		ui.wrap(SdfFont.TEXT, T.t("Made by other people and loaded from modrinth.com into your mods folder. Every file is checked. They work after a restart."), x, y + 24, 9.2f, w, 13, Theme.MUTED);
		float ty = y + 54;
		for (int i = 0; i < BOOSTS.length; i++) {
			Boost b = BOOSTS[i];
			float ry = ty + i * 33;
			boolean there = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded(b.slug.replace("-", "")) || net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded(b.slug);
			ui.text(SdfFont.BOLD, b.name, x, ry + 2, 10, there ? Theme.FAINT : Theme.TEXT);
			ui.text(SdfFont.TEXT, b.licence, x + ui.width(SdfFont.BOLD, b.name, 10) + 8, ry + 3.5f, 8, Theme.FAINT);
			ui.text(SdfFont.TEXT, ui.fit(SdfFont.TEXT, T.t(b.why), 8.6f, w - 50), x, ry + 16, 8.6f, Theme.MUTED);
			if (there) ui.right(SdfFont.TEXT, T.t("Installed"), x + w, ry + 6, 8.6f, Theme.GOOD);
			else if (ui.toggle(Ui.id("boost", i), pick[i], x + w - 28, ry + 5) && !loading) pick[i] = !pick[i];
		}
		float by = y + h - 20;
		if (ui.button("boost-load", T.t(loading ? "Loading" : "Load selected"), x, by, 120, 24, !loading) && !loading) load();
		String state = problems.isEmpty() ? files.isEmpty() ? "" : files.size() + " " + T.t("files loaded") : problems.getLast();
		ui.text(SdfFont.TEXT, ui.fit(SdfFont.TEXT, state, 8.8f, w - 140), x + 132, by + 6, 8.8f, problems.isEmpty() ? Theme.GOOD : Theme.WARN);
	}

	private void load() {
		loading = true;
		problems.clear();
		List<Boost> todo = new ArrayList<>();
		for (int i = 0; i < BOOSTS.length; i++) if (pick[i] && !net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded(BOOSTS[i].slug)) todo.add(BOOSTS[i]);
		Modrinth.POOL.execute(() -> {
			for (Boost b : todo) {
				try {
					List<String> got = Modrinth.install(b.slug, Modrinth.Kind.MOD);
					mc().execute(() -> files.addAll(got));
				} catch (Exception e) {
					mc().execute(() -> problems.add(b.name + ": " + e.getMessage()));
				}
			}
			mc().execute(() -> {
				loading = false;
				Config.save();
			});
		});
	}

	private void summary(float x, float y, float w, float h) {
		ui.text(SdfFont.WIDE, T.t("Summary"), x, y, 17, Theme.TEXT);
		List<String> lines = new ArrayList<>();
		if (undone) lines.add(T.t("Everything is back to how it was before."));
		else {
			lines.add(T.t("Style") + ": " + (preset < 0 ? T.t("unchanged") : T.t(Presets.ALL[preset].name())));
			lines.add(T.t("Allowed") + ": " + Consent.granted() + " / " + Permission.values().length);
			for (Permission p : Permission.values()) if (p.granted()) lines.add("    " + T.t(p.title));
			lines.add(T.t("Changed game options") + ": " + Presets.changed());
			lines.add(T.t("Loaded files") + ": " + files.size());
			for (String f : files) lines.add("    " + f);
			if (!files.isEmpty()) lines.add(T.t("Restart Minecraft so the new mods start."));
		}
		float off = ui.scroll(Ui.id("summary", 0), x, y + 32, w, h - 70, lines.size() * 17);
		ui.scissor(x, y + 32, w, h - 70);
		for (int i = 0; i < lines.size(); i++) ui.text(SdfFont.TEXT, ui.fit(SdfFont.TEXT, lines.get(i), 10, w), x, y + 34 + i * 17 - off, 10, lines.get(i).startsWith(" ") ? Theme.MUTED : Theme.TEXT);
		ui.endScissor();
		if (!undone && ui.button("setup-undo", T.t("Undo everything"), x, y + h - 28, 130, 25, false)) {
			Config.apply(before);
			Presets.undo();
			Config.global.add("permissions", rights.deepCopy());
			for (int i = Config.list("downloads").size() - 1; i >= downloadsBefore; i--) {
				String bad = Modrinth.remove(Config.list("downloads").get(i).getAsJsonObject());
				if (bad != null) Toasts.bad(T.t(bad));
			}
			undone = true;
			files.clear();
		}
	}
}
