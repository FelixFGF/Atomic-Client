package dev.fgf.look;

import dev.fgf.audio.Beat;
import dev.fgf.core.T;
import dev.fgf.ui.Anim;
import dev.fgf.ui.FgfScreen;
import dev.fgf.ui.Icons;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/** Hold the key, point, let go. The mouse wheel, the arrows and the arrow keys turn to more emotes. */
public final class EmoteWheel extends FgfScreen {
	private static final int SLOTS = 8;
	private static int page;
	private final KeyMapping key;
	private int over = -1, old = -1, way = 1;
	private float turn = 1;

	/** Editing: click a place of the wheel, then the emote that shall be there. */
	private final boolean edit;
	private final EmotePreview preview = new EmotePreview();
	private int place = -1, listed = -1; // the emote of the list under the mouse
	private final StringBuilder find = new StringBuilder();
	private String found = "";

	private boolean matches(Emotes.Emote e) {
		return dev.fgf.core.Find.has(e.name + " " + T.t(e.name) + " " + e.group + " " + T.t(e.group) + " " + Emotes.words(e), find);
	}

	public EmoteWheel(KeyMapping key) {
		super("Emotes", null);
		this.key = key;
		edit = false;
	}

	private EmoteWheel(net.minecraft.client.gui.screens.Screen parent) {
		super("Emotes", parent);
		key = null;
		edit = true;
	}

	public static EmoteWheel edit(net.minecraft.client.gui.screens.Screen parent) {
		return new EmoteWheel(parent);
	}

	/** Where the middle of the wheel is. Editing moves it left, the list stands beside it. */
	private float middle() {
		return edit ? vw / 2 - 90 : vw / 2;
	}

	private static int pages() {
		return (Emotes.wheel().size() + SLOTS - 1) / SLOTS;
	}

	/** Turns the wheel to the next or the previous emotes. */
	public void turn(int by) {
		turn(by, Math.floorMod(page + by, Math.max(1, pages())));
	}

	private void turn(int by, int to) {
		if (pages() < 2 || by == 0) return;
		old = page;
		way = by;
		page = to;
		turn = Anim.enabled ? 0 : 1;
		ui.click();
	}

	/** One set of emotes. shift = turned out of its place, show = 0..1. */
	private void set(int p, float cx, float cy, float r, float shift, float show, boolean live) {
		float all = ui.alpha;
		ui.alpha = all * show;
		for (int i = 0; i < SLOTS && p * SLOTS + i < Emotes.wheel().size(); i++) {
			var e = Emotes.wheel().get(p * SLOTS + i);
			boolean empty = Emotes.hole(e), fits = find.isEmpty() || !empty && matches(e);
			boolean on = live && (i == over || edit && p * SLOTS + i == place);
			double a = i * Math.PI * 2 / SLOTS - Math.PI / 2 + shift;
			float grow = live ? ui.follow(Ui.id("wheel", i), on ? 1 : 0, true) : 0, size = 0.7f + 0.3f * show, w = (112 + 10 * grow) * size, h = (40 + 5 * grow) * size, mx = cx + (float) Math.cos(a) * r * 1.25f, y = cy + (float) Math.sin(a) * r - h / 2;
			ui.rect(mx - w / 2, y, w, h, Theme.R, on ? Theme.accent : empty ? Theme.wash(0x10) : Theme.glass(0xE6));
			if (empty) {
				ui.center(SdfFont.TEXT, T.t("Empty"), mx, y + h / 2 - 5, 8.5f, Theme.FAINT);
				continue;
			}
			if (!fits) ui.rect(mx - w / 2, y, w, h, Theme.R, Theme.alpha(0xFF000000, 0.45f));
			if (edit && live && !e.group.equals("Ultimate") && ui.iconButton("wheel-x-" + i, "close", mx + w / 2 - 15, y + 3, 12, T.t("Take off the wheel"), false)) {
				Emotes.star(e);
				break;
			}
			int c = on ? Theme.on(Theme.accent) : Theme.TEXT;
			// the picture of the dance left of its name; without a picture the group stands below as before
			float art = h - 6;
			boolean locked = Emotes.locked(e);
			if (locked) dev.fgf.ui.Icons.draw(ui, "lock", mx + w / 2 - 13, y + 3, 10, Theme.alpha(c, 0.7f));
			boolean pictured = dev.fgf.ui.Art.draw(ui, "emote/" + e.id, mx - w / 2 + 3, y + 3, art, locked ? 0x66FFFFFF : 0xFFFFFFFF);
			float tx = pictured ? mx + art / 2 : mx, room = pictured ? w - art - 12 : w - 12;
			ui.center(SdfFont.BOLD, ui.fit(SdfFont.BOLD, T.t(e.name), 9.5f * size, room), tx, y + h / 2 - 11 * size, 9.5f * size, c);
			ui.center(SdfFont.TEXT, ui.fit(SdfFont.TEXT, T.t(e.group), 7.5f * size, room), tx, y + h / 2 + 3 * size, 7.5f * size, Theme.alpha(c, 0.7f));
		}
		ui.alpha = all;
	}

	@Override
	protected void draw(float in) {
		int pages = pages();
		page = Math.min(page, pages - 1);
		if (ui.scroll != 0 && !(edit && ui.mx > middle() + 240)) turn(-(int) Math.signum(ui.scroll));
		if (ui.pressed(org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT)) turn(1);
		if (ui.pressed(org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT)) turn(-1);
		turn = Math.min(1, turn + ui.dt / 0.38f);
		float cx = middle(), cy = vh / 2 - 12, r = 142 * in, dx = ui.mx - cx, dy = ui.my - cy, t = Anim.outCubic(turn), step = (float) (Math.PI * 2 / SLOTS) * 1.6f;
		ui.alpha = Math.min(1, in);
		over = dx * dx + dy * dy < 45 * 45 || arrow() != 0 ? -1 : Math.floorMod(Math.round((float) (Math.atan2(dy, dx) + Math.PI / 2) / (float) (Math.PI * 2 / SLOTS)), SLOTS);
		if (page * SLOTS + over >= Emotes.wheel().size() || over >= 0 && Emotes.hole(Emotes.wheel().get(page * SLOTS + over)) && !edit) over = -1;
		// a new search turns the wheel to the first emote it finds
		if (!find.toString().equals(found)) {
			found = find.toString();
			if (!found.isEmpty()) for (int k = 0; k < Emotes.wheel().size(); k++) if (!Emotes.hole(Emotes.wheel().get(k)) && matches(Emotes.wheel().get(k))) {
				if (k / SLOTS != page) turn(k / SLOTS > page ? 1 : -1, k / SLOTS);
				break;
			}
		}
		if (edit) over = slotAt(cx, cy);
		// the old set turns out of the wheel, the new one turns in from the other side
		if (turn < 1 && old >= 0) set(old, cx, cy, r * (1 + 0.35f * t), -way * step * t, 1 - t, false);
		set(page, cx, cy, r * (0.65f + 0.35f * t), way * step * (1 - t), Math.max(0.01f, t), true);
		// the middle shows what the emote under the mouse looks like, on the own skin
		Emotes.Emote seen = over >= 0 ? Emotes.wheel().get(page * SLOTS + over) : listed >= 0 ? Emotes.choice().get(listed) : edit && place >= 0 ? Emotes.wheel().get(place) : null;
		if (seen != null && Emotes.hole(seen)) seen = null;
		ui.line(Ui.id("wheel-find", 0), find, T.t("Search emotes"), cx - 90, cy + 166, 180, 18);
		if (seen != null) preview.draw(ui, seen, cx - 60, cy - 100, 120, 150);
		float low = seen != null ? cy + 60 : cy - 12;
		ui.center(SdfFont.WIDE, ui.fit(SdfFont.WIDE, seen == null ? T.t("Emotes") : T.t(seen.name), 13, 170), cx, low, 13, Theme.TEXT);
		ui.center(SdfFont.TEXT, Beat.steady() ? Math.round(Beat.bpm()) + " BPM" : T.t("No beat, own pace"), cx, low + 18, 8.5f, Theme.MUTED);
		if (!edit && seen != null && Emotes.shared(seen.id) && Circle.anybody()) ui.center(SdfFont.TEXT, T.t("Right click: invite players near you"), cx, low + 31, 8.5f, Theme.accent);
		if (edit) list(cx + 250, cy - 150, 150, 300);
		if (pages < 2) return;
		// the bar below shows that there is more, and how to get there
		float w = 330, x = cx - w / 2, y = cy + 196;
		ui.glass(x, y, w, 44, 10, Theme.glass(0xD8));
		for (int side = -1; side <= 1; side += 2) {
			boolean hot = arrow() == side;
			float push = side * (turn < 1 && way == side ? 5 * (float) Math.sin(turn * Math.PI) : 1.5f * (float) Math.sin(ui.time * 3)), ax = side < 0 ? x + 8 : x + w - 38;
			ui.rect(ax, y + 7, 30, 30, 7, hot ? Theme.accent : Theme.wash(0x22));
			Icons.draw(ui, side < 0 ? "back" : "next", ax + 7 + push, y + 14, 16, hot ? Theme.on(Theme.accent) : Theme.TEXT);
		}
		// a mouse whose wheel moves
		float wx = x + 52, wheel = (ui.time * 0.9f) % 1;
		ui.ring(wx, y + 11, 15, 23, 7.5f, 1.3f, Theme.TEXT);
		ui.rect(wx + 6.4f, y + 14.5f + 6 * wheel, 2.2f, 5, 1.1f, Theme.alpha(Theme.accent, 1 - wheel * 0.8f));
		ui.text(SdfFont.BOLD, T.t("Turn the mouse wheel for more"), wx + 25, y + 9, 10, Theme.TEXT);
		float at = Anim.enabled ? ui.follow(Ui.id("wheel-page", 0), page, true) : page;
		for (int i = 0; i < pages; i++) ui.circle(wx + 28 + i * 13, y + 31, 2.4f, Theme.FAINT);
		ui.rect(wx + 28 + at * 13 - 5, y + 28.4f, 10, 5.2f, 2.6f, Theme.accent);
		ui.text(SdfFont.TEXT, (page + 1) + " / " + pages, wx + 32 + pages * 13, y + 26.5f, 8.5f, Theme.MUTED);
	}

	/** -1 or 1 while the mouse is on an arrow of the bar. */
	private int arrow() {
		float x = middle() - 165, y = vh / 2 + 184;
		if (pages() < 2 || ui.my < y || ui.my > y + 44) return 0;
		return ui.mx >= x && ui.mx < x + 44 ? -1 : ui.mx > x + 286 && ui.mx <= x + 330 ? 1 : 0;
	}

	private void pick(boolean together) {
		if (over >= 0 && !Emotes.hole(Emotes.wheel().get(page * SLOTS + over))) {
			String id = Emotes.wheel().get(page * SLOTS + over).id;
			Emotes.play(id);
			if (together && Wear.own.emote.equals(id)) dev.fgf.social.Relay.gather();
		}
		onClose();
	}

	/** The place of the wheel the mouse really is on, -1 for none. */
	private int slotAt(float cx, float cy) {
		for (int i = 0; i < SLOTS && page * SLOTS + i < Emotes.wheel().size(); i++) {
			double a = i * Math.PI * 2 / SLOTS - Math.PI / 2;
			if (Math.abs(ui.mx - cx - (float) Math.cos(a) * 177.5f) < 56 && Math.abs(ui.my - cy - (float) Math.sin(a) * 142) < 20) return i;
		}
		return -1;
	}

	private void list(float x, float y, float w, float h) {
		ui.text(SdfFont.TEXT, ui.fit(SdfFont.TEXT, T.t(place < 0 ? "Click a place on the wheel." : "Now pick its emote."), 9, w), x, y - 16, 9, Theme.MUTED);
		var shownList = Emotes.choice().stream().filter(this::matches).toList();
		float off = ui.scroll(Ui.id("wheel-list", 0), x, y, w, h - 26, shownList.size() * 24);
		ui.scissor(x, y, w, h - 26);
		listed = -1;
		for (int i = 0; i < shownList.size(); i++) {
			var e = shownList.get(i);
			float top = y + i * 24 - off;
			if (ui.mx >= x && ui.mx < x + w && ui.my >= Math.max(y, top) && ui.my < Math.min(y + h - 26, top + 21)) listed = Emotes.choice().indexOf(e);
			if (ui.button("wheel-pick-" + e.id, ui.fit(SdfFont.BOLD, T.t(e.name) + "  (" + T.t(e.group) + ")", 9, w - 8), x, y + i * 24 - off, w, 21, place >= 0 && e == Emotes.wheel().get(place)) && place >= 0 && ui.my >= y && ui.my < y + h - 26) {
				if (e.group.equals("Ultimate") || !Emotes.wheel().get(place).group.equals("Ultimate") || Emotes.starred(e)) Emotes.swap(Emotes.wheel().get(place), e); // the big one cannot leave the wheel
				break; // the list is new now
			}
		}
		ui.endScissor();
		if (Emotes.sorted() && ui.button("wheel-unsort", T.t("Usual order"), x, y + h - 20, w / 2 - 3, 20, false)) Emotes.unsort();
		if (ui.button("wheel-done", T.t("Done"), x + w / 2 + 3, y + h - 20, w / 2 - 3, 20, true)) onClose();
	}

	@Override
	public boolean keyReleased(KeyEvent e) {
		if (edit) return super.keyReleased(e);
		if (KeyBindingHelper.getBoundKeyOf(key).getValue() == e.key() && !ui.focused(Ui.id("wheel-find", 0)) && find.isEmpty()) pick(false);
		return true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
		int side = arrow();
		if (side != 0) turn(side);
		else if (!edit) {
			if (ui.mx < middle() - 90 || ui.mx > middle() + 90 || ui.my < vh / 2 + 154 || ui.my > vh / 2 + 172) {
				if (ui.typing()) ui.blur(); // a click outside leaves the field first
				else pick(e.button() == 1);
			} else return super.mouseClicked(e, doubled); // on the search field: focus it
		}
		else {
			int i = slotAt(middle(), vh / 2 - 12);
			if (i < 0) return super.mouseClicked(e, doubled);
			place = page * SLOTS + i;
			ui.click();
		}
		return true;
	}
}
