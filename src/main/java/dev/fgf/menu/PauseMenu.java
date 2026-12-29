package dev.fgf.menu;

import java.util.Map;
import java.util.LinkedHashMap;
import dev.fgf.ui.Spring;
import dev.fgf.core.Setting;
import dev.fgf.core.Module;
import dev.fgf.core.Config;
import com.google.gson.JsonObject;
import dev.fgf.audio.Music;
import dev.fgf.core.Category;
import dev.fgf.core.T;
import dev.fgf.hud.HudEditor;
import dev.fgf.ui.Anim;
import dev.fgf.ui.FgfScreen;
import dev.fgf.ui.Icons;
import dev.fgf.ui.OverlayScreen;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Season;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.social.SocialInteractionsScreen;
import net.minecraft.client.multiplayer.ClientLevel;


/** Escape menu. The way back is the largest button, the four things you need most are tiles, the rest is one line each. Every part can be moved, resized and hidden. */
public final class PauseMenu extends FgfScreen {
	/** Look and motion of the menu. */
	public static final class Style extends Module {
		private final Setting.Choice come = choice("come", "Buttons appear", 0, "Fly in", "Rise", "Unfold", "Fade", "At once"), look = choice("look", "Buttons", 0, "Glass", "Solid", "Frame only", "Accent");
		private final Setting.Num speed = num("speed", "Speed", 1, 0.4, 3, 0.1, "x"), dark = num("dark", "Darken the world", 45, 0, 90, 5, "%"), round = num("round", "Corners", 7, 0, 18, 1, "");
		private final Setting.Bool icons = bool("icons", "Moving icons", true), hints = bool("hints", "Explanations", true);

		public Style() {
			super("pause_menu", "Escape menu", Category.GENERAL, Cost.NONE, Risk.SAFE, true, "Look and motion of the Escape menu. The pencil in the menu moves, resizes and hides its buttons. Off shows the menu of the game.");
			group("Menus");
			style = this;
		}
	}

	private record Entry(String id, String icon, String name, String desc, Runnable run) {
	}

	/** Place of one part. x counts from the right edge when right is set, so it stays there on wide screens. */
	private static final class Box {
		float x, y, w, h;
		boolean right, hidden;

		Box(float x, float y, float w, float h, boolean right) {
			this.x = x;
			this.y = y;
			this.w = w;
			this.h = h;
			this.right = right;
		}

		float left(float vw) {
			return right ? vw - x : x;
		}
	}

	public static Style style;
	/** One more opening of the original menu, for buttons that a server adds. */
	private static boolean original;
	private final Figure figure = new Figure();
	private final Map<String, Entry> entries = new LinkedHashMap<>();
	private final Map<String, Box> boxes = new LinkedHashMap<>();
	private float age, lastX, dx, dy;
	private final Servers servers = new Servers(this);
	private boolean hop, edit, sizing;
	private String held, picked;
	private final Spring side = new Spring(0, 260, 27);

	public PauseMenu() {
		super("Pause", null);
	}

	static Screen replace(Screen next) {
		if (next == null || next.getClass() != PauseScreen.class || !((PauseScreen) next).showsPauseMenu() || style == null || !style.on()) return next;
		if (original) {
			original = false;
			return next;
		}
		return new PauseMenu();
	}

	private void add(String id, String icon, String name, String desc, Runnable run) {
		entries.put(id, new Entry(id, icon, name, desc, run));
	}

	@Override
	protected void init() {
		entries.clear();
		boolean local = minecraft.isLocalServer();
		add("back", "play", "Back to game", "Escape does the same", () -> leave(null));
		add("servers", "globe", "Switch server", "Without the title screen", this::hop);
		add("friends", "social", "Friends", "Invite or visit them", () -> minecraft.setScreen(OverlayScreen.at(this, Category.SOCIAL, "Friends")));
		add("settings", "general", "Settings", "Everything of the client", () -> minecraft.setScreen(new OverlayScreen(this)));
		add("wardrobe", "shirt", "Wardrobe", "Wings, capes, pets", () -> minecraft.setScreen(OverlayScreen.at(this, Category.COSMETICS, "Wardrobe")));
		add("hud", "move", "Move the HUD", "Place and size of every display", () -> minecraft.setScreen(new HudEditor(this)));
		add("effects", "sky", "Effects", "Sky, weather and light on or off", () -> minecraft.setScreen(OverlayScreen.at(this, Category.SKY, "Effects")));
		add("options", "gear", "Game options", "Video, sound, controls, language", () -> minecraft.setScreen(new OptionsScreen(this, minecraft.options)));
		add("advancements", "star", "Advancements", "What you have reached", () -> minecraft.setScreen(new AdvancementsScreen(minecraft.player.connection.getAdvancements(), this)));
		add("stats", "chart", "Statistics", "Your numbers in this world", () -> minecraft.setScreen(new StatsScreen(this, minecraft.player.getStats())));
		if (minecraft.hasSingleplayerServer()) add("extra", "wifi", "Host world", "Play together with friends", () -> minecraft.setScreen(OverlayScreen.at(this, Category.SOCIAL, "My world")));
		else add("extra", "flag", "Report players", "Hide or report players", () -> minecraft.setScreen(new SocialInteractionsScreen(this)));
		add("quit", "exit", local ? "Save and quit" : "Disconnect", "Back to the title screen", this::quit);
		add("pass", "star", "Battle Pass", "Season tier and rewards", () -> minecraft.setScreen(OverlayScreen.at(this, Category.COSMETICS, "Battle Pass")));
		add("discord", "link", "Discord", "Opens the community server", () -> dev.fgf.social.Links.open(this, dev.fgf.social.Links.DISCORD));
		add("shot", "camera", "Screenshot", "Without this menu", () -> leave(() -> {
			minecraft.setScreen(null);
			dev.fgf.media.Clips.shootSoon();
		}));
		add("record", "record", dev.fgf.media.Clips.recording() ? "Stop recording" : "Start recording", "Video from start to stop", () -> {
			dev.fgf.media.Clips.toggleRecording();
			leave(null);
		});
		add("replay", "undo", "Save replay", "The last seconds as video", () -> {
			dev.fgf.media.Clips.save();
			leave(null);
		});
		add("gallery", "image", "Screenshots", "Look, edit, share", () -> minecraft.setScreen(OverlayScreen.at(this, Category.MEDIA, "Pictures")));
		add("clips", "clip", "Clips", "Watch your videos", () -> minecraft.setScreen(OverlayScreen.at(this, Category.MEDIA, "Clips")));
		add("capture", "general", "Capture settings", "Length, quality and sound", () -> minecraft.setScreen(dev.fgf.ui.OverlayScreen.module(this, dev.fgf.media.Clips.module)));
		if (fromServer()) add("server", "link", "Server menu", "Links and menus of this server", () -> {
			original = true;
			minecraft.setScreen(new PauseScreen(true));
		});
		boxes.clear();
		boxes.put("back", new Box(40, 92, 420, 54, false));
		String[] tiles = {"servers", "friends", "settings", "wardrobe"};
		for (int i = 0; i < 4; i++) boxes.put(tiles[i], new Box(40 + i * 107, 154, 99, 96, false));
		boxes.put("quit", new Box(40, 262, 206, 34, false));
		boxes.put("server", new Box(254, 262, 206, 34, false));
		// everything small sits bottom right in two rows of squares, nothing under "leave"
		String[][] corner = {{"hud", "effects", "options", "advancements", "stats", "extra"}, {"shot", "record", "replay", "gallery", "clips", "capture"}, {"pass", "discord"}};
		for (int row = 0; row < 2; row++) for (int i = 0; i < 6; i++) boxes.put(corner[row][i], new Box(353 - i * 53, 419 + row * 53, 48, 48, true));
		if (minecraft.hasSingleplayerServer()) { // hosting sits bottom left, its square in the top row closes up
			for (int i = 0; i < 5; i++) boxes.put(corner[0][i], new Box(353 - (i + 1) * 53, 419, 48, 48, true));
			boxes.put("extra", new Box(40, 486, 206, 34, false));
		}
		boxes.put("pass", new Box(353, 366, 48, 48, true));
		boxes.put("discord", new Box(300, 366, 48, 48, true));
		boxes.put("figure", new Box(350, 50, 280, 235, true));
		boxes.put("song", new Box(339, 328, 305, 60, true));
		if (Config.global.get("pause") instanceof JsonObject all) for (var e : boxes.entrySet()) place(e.getKey(), e.getValue(), all);
		// a layout saved before the small squares existed leaves the music card under them: lift it above
		Box song = boxes.get("song");
		for (int pass = 0; pass < 2; pass++) for (String[] row : corner) for (String id : row) {
			Box c = boxes.get(id);
			if (!c.hidden && c.right == song.right && song.x > c.x - c.w && c.x > song.x - song.w && song.y < c.y + c.h && c.y < song.y + song.h) song.y = c.y - song.h - 6;
		}
		int n = 0;
		for (var e : ModButtons.of(() -> new PauseScreen(true), width, height)) {
			String id = "mod-" + e.name();
			entries.put(id, new Entry(id, "box", e.name(), "From another mod", e.press()));
			boxes.computeIfAbsent(id, k -> new Box(0, 0, 124, 26, true));
			if (!(Config.global.get("pause") instanceof JsonObject all) || !all.has(id)) {
				boxes.get(id).x = 180 + n % 3 * 132; // top right, leaving stays the last button on the left
				boxes.get(id).y = 18 + n / 3 * 32;
			} else place(id, boxes.get(id), all);
			n++;
		}
	}

	private static void place(String id, Box b, JsonObject all) {
		if (all.get(id) instanceof JsonObject o) try {
			b.x = o.get("x").getAsFloat();
			b.y = o.get("y").getAsFloat();
			b.w = Math.clamp(o.get("w").getAsFloat(), 30, 700);
			b.h = Math.clamp(o.get("h").getAsFloat(), 26, 520);
			b.right = o.get("right").getAsBoolean();
			b.hidden = o.get("hidden").getAsBoolean() && !id.equals("quit");
		} catch (RuntimeException broken) {
			dev.fgf.FgfClient.LOG.warn("Place of {} in the Escape menu is unreadable", id);
		}
	}

	private void store() {
		JsonObject all = new JsonObject();
		boxes.forEach((id, b) -> {
			JsonObject o = new JsonObject();
			o.addProperty("x", b.x);
			o.addProperty("y", b.y);
			o.addProperty("w", b.w);
			o.addProperty("h", b.h);
			o.addProperty("right", b.right);
			o.addProperty("hidden", b.hidden);
			all.add(id, o);
		});
		Config.global.add("pause", all);
		Config.save();
	}

	private void quit() {
		minecraft.getReportingContext().draftReportHandled(minecraft, this, () -> minecraft.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE), true);
	}

	private static final Map<String, String> SHORT = Map.ofEntries(Map.entry("shot", "Photo"), Map.entry("record", "Record"), Map.entry("replay", "Replay"), Map.entry("gallery", "Pictures"), Map.entry("capture", "Capture"), Map.entry("hud", "HUD"), Map.entry("options", "MC Options"), Map.entry("advancements", "Goals"), Map.entry("stats", "Stats"), Map.entry("extra", "Players"), Map.entry("pass", "Pass"), Map.entry("discord", "Discord"));

	/** Draws one button in the shape its size allows. n = order of appearing. */
	private boolean button(Entry e, Box b, int n, float out) {
		int id = Ui.id("pause-" + e.id, 0), way = Anim.enabled ? style.come.v : 4;
		float t = way == 4 ? 1 : Anim.stagger(age * style.speed.f(), n, 0.035f, 0.42f), in = way == 3 ? t : way == 4 ? 1 : Anim.outBack(t), gone = way == 4 ? 0 : out, w = b.w, h = b.h, x = b.left(vw), y = b.y, all = ui.alpha;
		boolean over = !hop && !edit && (ui.over(x, y, w, h) || ui.focused(id)), hit = !hop && !edit && ui.hot(id, x, y, w, h);
		if (way == 0) x += (b.right ? 1 : -1) * 380 * (1 - in + gone);
		if (way == 1) y += 150 * (1 - in + gone);
		float hov = Anim.enabled ? ui.spring(id ^ 0x51, 0, true).to(over ? 1 : 0, ui.dt) : over ? 1 : 0, push = over && ui.down ? 1.5f : -1.2f * hov;
		if (way == 2) push += Math.min(w, h) / 2 * (1 - Math.min(1, in) + gone);
		ui.alpha = all * Anim.clamp01(t * 1.6f) * (1 - gone);
		float bx = x + push, by = y + push, bw = Math.max(1, w - 2 * push), bh = Math.max(1, h - 2 * push), r = Math.min(style.round.f(), bh / 2), lit = Anim.clamp01(hov);
		boolean bad = e.id.equals("quit"), first = e.id.equals("back");
		int glow = bad ? Theme.BAD : Theme.accent, fill = switch (style.look.v) {
			case 1 -> Theme.alpha(Theme.WINDOW, 0.96f);
			case 2 -> Theme.alpha(Theme.WINDOW, 0.15f);
			case 3 -> Theme.alpha(Theme.accent, 0.55f);
			default -> Theme.glass(0x9A);
		};
		if (first && style.look.v != 2) fill = Theme.accent;
		if (hov > 0.01f) ui.glow(bx, by + 2, bw, bh, r, 14, Theme.alpha(glow, 0.38f * lit));
		if (style.look.v == 0 && !first) ui.glass(bx, by, bw, bh, r, Theme.mix(fill, Theme.alpha(glow, 0.75f), lit * 0.8f));
		else ui.rect(bx, by, bw, bh, r, first ? Theme.mix(fill, 0xFFFFFFFF, 0.14f * lit) : Theme.mix(fill, glow, lit * 0.8f));
		if (style.look.v == 2 || hov > 0.02f) ui.ring(bx, by, bw, bh, r, 1, style.look.v == 2 ? Theme.mix(Theme.LINE, 0xFFFFFFFF, lit) : Theme.alpha(0xFFFFFFFF, 0.45f * lit));
		// the icon draws itself, then answers the mouse
		int ink = first && style.look.v != 2 ? Theme.on(Theme.accent) : 0xFFFFFFFF, sign = first ? ink : Theme.mix(bad ? Theme.BAD : Theme.logo, 0xFFFFFFFF, lit);
		float draw = style.icons.v && Anim.enabled ? Anim.clamp01((age * style.speed.f() - 0.035f * n - 0.18f) / 0.5f) : 1, turn = 0, hop = 0, slide = 0;
		if (style.icons.v && Anim.enabled) switch (e.icon) {
			case "gear", "star", "general" -> turn = hov * (e.icon.equals("general") ? 0.35f : 1.05f);
			case "globe", "link", "wifi" -> turn = over ? 0.16f * (float) Math.sin(ui.time * 5) : 0;
			case "play", "exit" -> slide = 3 * hov;
			default -> hop = over ? 1.6f * Math.abs((float) Math.sin(ui.time * 4.5f)) : 0;
		}
		String name = T.t(e.name);
		if (w < 44 || h < 44 && w < 62) {
			float s = Math.min(w, h) * 0.5f;
			Icons.draw(ui, e.icon, x + (w - s) / 2 + slide, y + (h - s) / 2 - hop, s, sign, turn, draw);
			if (over) ui.tip(x, y, w, h, name);
		} else if (w <= 72 && h <= 72) { // the small squares: a large sign and one word under it
			float s = w * 0.42f;
			Icons.draw(ui, e.icon, x + (w - s) / 2 + slide, y + h * 0.16f - hop, s, sign, turn, draw);
			String word = ui.fit(SdfFont.BOLD, T.t(SHORT.getOrDefault(e.id, e.name)), 7.4f, w - 4);
			ui.text(SdfFont.BOLD, word, x + (w - ui.width(SdfFont.BOLD, word, 7.4f)) / 2, y + h - 13, 7.4f, ink);
			if (over) ui.tip(x, y, w, h, name);
		} else if (h >= 70 && w < h * 1.9f) {
			float s = Math.min(34, h * 0.33f) * (1 + 0.08f * hov);
			Icons.draw(ui, e.icon, x + 12 + slide, y + 13 - hop, s, sign, turn, draw);
			ui.text(SdfFont.BOLD, ui.fit(SdfFont.BOLD, name, 11, w - 20), x + 12, y + h - (style.hints.v ? 34 : 23), 11, ink);
			if (style.hints.v) ui.text(SdfFont.TEXT, ui.fit(SdfFont.TEXT, T.t(e.desc), 8, w - 18), x + 12, y + h - 18, 8, Theme.alpha(ink, 0.68f));
		} else {
			boolean two = h >= 44 && style.hints.v;
			float s = Math.min(h * 0.46f, 26), size = h >= 44 ? 14 : 10.5f, tx = x + h * 0.27f + s + 11;
			Icons.draw(ui, e.icon, x + h * 0.27f + slide, y + (h - s) / 2 - hop, s, sign, turn, draw);
			ui.text(SdfFont.BOLD, ui.fit(SdfFont.BOLD, name, size, x + w - tx - 8), tx, y + h / 2 - (two ? size + 0.5f : size * 0.56f), size, ink);
			if (two) ui.text(SdfFont.TEXT, ui.fit(SdfFont.TEXT, T.t(e.desc), 9, x + w - tx - 8), tx, y + h / 2 + 4, 9, Theme.alpha(ink, 0.75f));
			else if (over && style.hints.v) ui.tip(x, y, w, h, T.t(e.desc));
		}
		ui.alpha = all;
		return hit;
	}

	private boolean fromServer() {
		if (!minecraft.player.connection.serverLinks().isEmpty()) return true;
		return minecraft.player.connection.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.DIALOG).get(net.minecraft.tags.DialogTags.PAUSE_SCREEN_ADDITIONS).map(s -> s.size() > 0).orElse(false);
	}

	@Override
	public void tick() {
		if (hop) servers.tick();
	}

	@Override
	public void removed() {
		servers.stop();
		super.removed();
	}

	@Override
	public void onClose() {
		if (hop) hop();
		else if (edit) edit(false);
		else super.onClose();
	}

	@Override
	public boolean isPauseScreen() {
		return true;
	}

	/** Mode in which the parts are moved. */
	public void edit(boolean on) {
		edit = on;
		held = picked = null;
		if (on && hop) hop();
		if (!on) store();
	}

	/** Opens or closes the server list. */
	public void hop() {
		hop = !hop;
		if (hop) servers.load();
		else servers.stop();
	}

	private boolean there(String id) {
		return entries.containsKey(id) || id.equals("figure") || id.equals("song");
	}

	private String label(String id) {
		return T.t(id.equals("figure") ? "Your player" : id.equals("song") ? "Song" : entries.get(id).name);
	}

	/** Snaps an edge to the edges of the other parts, otherwise to a grid of 4. */
	private float snap(float v, float size, boolean across) {
		float best = 5, to = Math.round(v / 4) * 4;
		for (var e : boxes.entrySet()) {
			Box b = e.getValue();
			if (e.getKey().equals(held) || b.hidden || !there(e.getKey())) continue;
			float a = across ? b.left(vw) : b.y, z = a + (across ? b.w : b.h);
			for (float c : new float[]{a, z + 8, a - 8 - size, z - size}) if (Math.abs(c - v) < best) {
				best = Math.abs(c - v);
				to = c;
			}
		}
		return to;
	}

	private void arrange() {
		String over = null;
		float barW = Math.min(vw - 40, 720), barX = (vw - barW) / 2, barY = vh - 66;
		boolean onBar = ui.over(barX, barY, barW, 58);
		for (var e : boxes.entrySet()) {
			Box b = e.getValue();
			if (!b.hidden && there(e.getKey()) && ui.over(b.left(vw), b.y, b.w, b.h) && (over == null || b.w * b.h < boxes.get(over).w * boxes.get(over).h)) over = e.getKey();
		}
		Box sel = picked == null ? null : boxes.get(picked);
		boolean onX = sel != null && !picked.equals("quit") && ui.over(sel.left(vw) + sel.w - 9, sel.y - 9, 18, 18), corner = sel != null && ui.over(sel.left(vw) + sel.w - 8, sel.y + sel.h - 8, 16, 16);
		if (ui.clicked && !onBar) {
			if (onX) {
				sel.hidden = true;
				picked = null;
				sel = null;
				ui.click();
			} else {
				if (!corner) picked = over;
				held = picked;
				sizing = corner;
				sel = picked == null ? null : boxes.get(picked);
				if (sel != null) {
					dx = sizing ? sel.w - ui.mx : ui.mx - sel.left(vw);
					dy = sizing ? sel.h - ui.my : ui.my - sel.y;
				}
			}
		}
		if (!ui.down) held = null;
		if (held != null && sel != null) {
			if (sizing) {
				sel.w = Math.clamp(Math.round((ui.mx + dx) / 4) * 4, 34, 700);
				sel.h = Math.clamp(Math.round((ui.my + dy) / 4) * 4, 28, 500);
			} else {
				float nx = Math.clamp(snap(ui.mx - dx, sel.w, true), 0, Math.max(0, vw - sel.w));
				sel.right = nx + sel.w / 2 > vw / 2;
				sel.x = sel.right ? vw - nx : nx;
				sel.y = Math.clamp(snap(ui.my - dy, sel.h, false), 0, Math.max(0, vh - sel.h));
			}
		}
		if (over != null && ui.scroll != 0 && !onBar) {
			Box b = boxes.get(over);
			float f = 1 + 0.06f * Math.signum(ui.scroll);
			b.w = Math.clamp(b.w * f, 34, 700);
			b.h = Math.clamp(b.h * f, 28, 500);
		}
		for (var e : boxes.entrySet()) {
			Box b = e.getValue();
			if (b.hidden || !there(e.getKey())) continue;
			boolean on = e.getKey().equals(picked);
			ui.ring(b.left(vw) - 1, b.y - 1, b.w + 2, b.h + 2, 6, on ? 1.6f : 0.8f, on || e.getKey().equals(over) ? Theme.accent : 0x60FFFFFF);
		}
		if (sel != null) {
			float x = sel.left(vw);
			ui.circle(x + sel.w, sel.y + sel.h, 5, 0xFFFFFFFF);
			ui.circle(x + sel.w, sel.y + sel.h, 3.4f, Theme.accent);
			if (!picked.equals("quit")) {
				ui.circle(x + sel.w, sel.y, 8, Theme.BAD);
				Icons.draw(ui, "close", x + sel.w - 5, sel.y - 5, 10, 0xFFFFFFFF);
			}
		}
		ui.glass(barX, barY, barW, 58, 8, Theme.glass(0xE6));
		ui.text(SdfFont.TEXT, ui.fit(SdfFont.TEXT, T.t("Hold and drag to move. Drag the dot or use the mouse wheel for the size. X hides a part."), 9, barW - 190), barX + 12, barY + 10, 9, Theme.TEXT);
		if (ui.button("pause-reset", T.t("Reset"), barX + barW - 160, barY + 6, 70, 20, false)) {
			Config.global.remove("pause");
			picked = null;
			init();
		}
		if (ui.button(Ui.id("pause-done", 0), T.t("Done"), "check", barX + barW - 84, barY + 6, 74, 20, true)) edit(false);
		float cx = barX + 12;
		boolean none = true;
		for (var e : boxes.entrySet()) {
			if (!e.getValue().hidden || !there(e.getKey())) continue;
			none = false;
			float cw = ui.width(SdfFont.TEXT, label(e.getKey()), 9) + 26;
			if (cx + cw > barX + barW - 8) break;
			if (ui.button(Ui.id("pause-add-" + e.getKey(), 0), label(e.getKey()), "plus", cx, barY + 32, cw, 19, false)) {
				e.getValue().hidden = false;
				picked = e.getKey();
			}
			cx += cw + 6;
		}
		if (none) ui.text(SdfFont.TEXT, T.t("Hidden parts wait here."), cx, barY + 37, 8.5f, Theme.MUTED);
	}

	@Override
	protected void draw(float in) {
		if (minecraft.player == null) return;
		float a = Anim.clamp01(in), dark = style.dark.f() / 100;
		age += ui.dt;
		ui.alpha = a;
		ui.rect(-1, -1, vw + 2, vh + 2, 0, Theme.alpha(0xFF0A0B10, dark));
		ui.gradH(-1, -1, vw * 0.6f, vh + 2, 0, Theme.alpha(0xFF0A0B10, dark * 0.9f), 0x000A0B10);
		float out = age > 0.6f ? 1 - a : 0, fromTop = Anim.enabled ? 70 * (1 - Anim.outBack(Anim.clamp01(age / 0.45f))) + 70 * out : 0;
		Icons.logo(ui, 57, 33 - fromTop, 34, Theme.logo, Theme.TEXT);
		{ // bottom left, under the buttons: always, so a stream shows which client it is
			Icons.logo(ui, 18, vh - 18, 12, Theme.logo, Theme.TEXT);
			ui.text(SdfFont.WIDE, "Atomic Client", 28, vh - 17, 9, 0xD0FFFFFF);
		}
		boolean local = minecraft.isLocalServer();
		var server = minecraft.getCurrentServer();
		String where = local && minecraft.getSingleplayerServer() != null ? minecraft.getSingleplayerServer().getWorldData().getLevelName() : server != null ? server.name : T.t("Multiplayer");
		ui.text(SdfFont.WIDE, ui.fit(SdfFont.WIDE, where, 20, 330), 90, 29 - fromTop, 20, 0xFFFFFFFF);
		var info = minecraft.player.connection.getPlayerInfo(minecraft.player.getUUID());
		String line = T.t("Day") + " " + minecraft.level.getDayTime() / 24000 + (local ? "" : "   " + minecraft.player.connection.getOnlinePlayers().size() + " " + T.t("players") + (info == null ? "" : "   " + info.getLatency() + " ms"));
		ui.text(SdfFont.TEXT, line, 90, 55 - fromTop, 10, 0xD0FFFFFF);
		float open = Anim.enabled ? side.to(hop ? 1 : 0, ui.dt) : hop ? 1 : 0, late = Anim.enabled ? 1 - Anim.outBack(Anim.clamp01((age - 0.08f) / 0.55f)) : 0;
		Box f = boxes.get("figure"), s = boxes.get("song");
		if (!f.hidden) {
			float fx = f.left(vw) + (f.w + vw * 0.15f) * Math.max(late + out, open);
			if (!hop && !edit && ui.down && ui.over(fx, f.y, f.w, f.h)) figure.turn += (ui.mx - lastX) * 0.9f;
			if (a > 0.05f && open < 0.95f) {
				ui.flush();
				ui.g.pose().pushMatrix();
				ui.g.pose().identity();
				figure.draw(ui.g, fx - 90, f.y, f.w + 180, f.h, k, ui.mx, ui.my, ui.dt);
				ui.g.pose().popMatrix();
			}
		}
		lastX = ui.mx;
		if (!s.hidden && (Music.active() || edit)) song(s.left(vw), s.y + 140 * Math.max(late + out, open), Math.max(200, s.w));
		Runnable go = null;
		int n = 0;
		for (Entry e : entries.values()) {
			Box b = boxes.get(e.id);
			if (!b.hidden && button(e, b, n++, out)) go = e.run;
		}
		if (!edit && !hop && ui.iconButton("pause-edit", "edit", vw - 44, 18 - fromTop, 26, T.t("Arrange this menu"), false)) edit(true);
		if (open > 0.01f) {
			float sw = Math.min(600, vw - 400), px = vw - 30 - sw + (sw + 40) * (1 - open), before = ui.alpha;
			ui.alpha = before * Anim.clamp01(open);
			ui.glass(px, 30, sw, vh - 60, Theme.R_LARGE, Theme.alpha(Theme.WINDOW, Theme.solid));
			servers.draw(ui, px + 18, 46, sw - 36, vh - 92);
			ui.alpha = before;
		}
		if (Season.on() && !edit) Season.lights(ui, 0, -2, vw, ui.time);
		if (edit) arrange();
		if (go != null) {
			ui.click();
			go.run();
		}
	}

	private void song(float x, float y, float w) {
		ui.glass(x, y, w, 60, Theme.R, Theme.glass(0xA0));
		var cover = Music.cover();
		if (cover != null) ui.image(cover, x + 7, y + 7, 46, 46, 3, 0xFFFFFFFF);
		else Icons.draw(ui, "music", x + 20, y + 20, 20, Theme.FAINT);
		float tw = w - 62 - 96;
		ui.text(SdfFont.BOLD, ui.fit(SdfFont.BOLD, Music.title(), 11, tw), x + 62, y + 13, 11, Theme.TEXT);
		ui.text(SdfFont.TEXT, ui.fit(SdfFont.TEXT, Music.artist(), 9, tw), x + 62, y + 28, 9, Theme.MUTED);
		if (ui.iconButton("pause-prev", "prev", x + w - 90, y + 14, 24, T.t("Previous song"), false)) Music.previous();
		if (ui.iconButton("pause-play", Music.playing() ? "pause" : "play", x + w - 62, y + 14, 24, T.t("Play or pause"), false)) Music.playPause();
		if (ui.iconButton("pause-next", "skip", x + w - 34, y + 14, 24, T.t("Next song"), false)) Music.next();
		float done = Music.length() > 0 ? Anim.clamp01((float) (Music.position() / Music.length())) : 0;
		ui.rect(x + 62, y + 49, w - 72, 2.5f, 1.2f, Theme.wash(0x30));
		ui.rect(x + 62, y + 49, (w - 72) * done, 2.5f, 1.2f, Theme.accent);
	}
}
