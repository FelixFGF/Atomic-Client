package dev.fgf.ui;

import dev.fgf.core.Setting;
import dev.fgf.core.T;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Immediate-mode widgets on top of Draw. A widget is one call that draws itself and reports what happened;
 * only its springs are kept between frames. Tab and Enter work on every hotspot.
 */
public final class Ui extends Draw {
	public static boolean glassEnabled = true;
	public static boolean sounds = true;

	public float mx, my, dt, time;
	public boolean down, clicked, rightClicked, released, doubled;
	public float scroll;
	private final List<KeyEvent> keys = new ArrayList<>();
	private final StringBuilder typed = new StringBuilder();
	private final Int2ObjectOpenHashMap<Spring> springs = new Int2ObjectOpenHashMap<>();
	private final IntArrayList order = new IntArrayList();
	private int focus, active, lastFocus;
	private boolean activate, clipped;
	private float clipX, clipY, clipW, clipH;
	private int openChoice, captureKey;
	private String tooltip;
	private Runnable popup;
	private float px, py, pw, ph; // popup area swallows clicks for everything below it
	private boolean popupWasOpen;
	private int caret;
	private float screenH = 540;

	public void frame(float delta) {
		dt = delta;
		time += delta;
		order.clear();
		hoverBefore.clear();
		hoverBefore.addAll(hoverNow);
		hoverNow.clear();
		tooltip = null;
		popup = null;
		popupWasOpen = openChoice != 0;
	}

	/** Draws popups and tooltip, then forgets this frame's input. */
	public void end(float width, float height) {
		screenH = height;
		if (popup != null) popup.run();
		else openChoice = 0;
		// a moment on the same thing first, so moving the mouse across the page stays calm
		if (tooltip == null || !tooltip.equals(waiting)) waitingSince = time;
		waiting = tooltip;
		if (tooltip != null && !down && time - waitingSince > 0.35f) {
			float w = Math.min(220, width(SdfFont.TEXT, tooltip, 8) + 15), x = Math.min(mx + 10, width - w - 6), y = Math.min(my + 12, height - 26);
			glow(x, y + 2, w, 18, 6, 10, 0x80000010);
			rect(x, y, w, 18, 6, Theme.glass(0xFA));
			ring(x, y, w, 18, 6, 0.7f, Theme.LINE);
			text(SdfFont.TEXT, fit(SdfFont.TEXT, tooltip, 8, w - 14), x + 7, y + 4.2f, 8, Theme.TEXT);
		}
		for (int i = 0; i < keys.size(); i++) {
			KeyEvent k = keys.get(i);
			if (k.key() == GLFW.GLFW_KEY_TAB && !order.isEmpty()) {
				int at = order.indexOf(focus), step = (k.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0 ? -1 : 1;
				focus = order.getInt(at < 0 ? 0 : Math.floorMod(at + step, order.size()));
			}
		}
		activate = false;
		for (int i = 0; i < keys.size(); i++) activate |= keys.get(i).key() == GLFW.GLFW_KEY_ENTER || keys.get(i).key() == GLFW.GLFW_KEY_KP_ENTER;
		keys.clear();
		typed.setLength(0);
		clicked = rightClicked = released = doubled = false;
		scroll = 0;
		if (!down) active = 0;
	}

	// ---- input from the screen ----

	public void press(int button) {
		if (button == 0) {
			down = clicked = true;
			focus = 0;
		} else if (button == 1) rightClicked = true;
	}

	/** The screen went away while the button was held: its release goes somewhere else. */
	public void drop() {
		down = clicked = rightClicked = false;
		active = 0;
	}

	public void release(int button) {
		if (button == 0) {
			down = false;
			released = true;
		}
	}

	public void key(KeyEvent e) {
		keys.add(e);
	}

	public void type(String s) {
		typed.append(s);
	}

	public boolean pressed(int glfwKey) {
		for (int i = 0; i < keys.size(); i++) if (keys.get(i).key() == glfwKey) return true;
		return false;
	}

	/** True while keys belong to a text field or key capture, so the screen must not treat them as shortcuts. */
	public boolean typing() {
		return lastFocus != 0 || captureKey != 0;
	}

	public boolean popupOpen() {
		return openChoice != 0;
	}

	public void closePopup() {
		openChoice = 0;
	}

	// ---- building blocks ----

	public static int id(String s, int i) {
		// widgets derive their springs with id ^ constant, so neighbouring rows must not get neighbouring ids
		int h = it.unimi.dsi.fastutil.HashCommon.murmurHash3(s.hashCode() * 31 + i);
		return h == 0 ? 1 : h;
	}

	public Spring spring(int id, float initial, boolean bouncy) {
		Spring s = springs.get(id);
		if (s == null) springs.put(id, s = bouncy ? Spring.bouncy(initial) : Spring.smooth(initial));
		return s;
	}

	/** Spring that follows target and starts there. */
	public float follow(int id, float target, boolean bouncy) {
		return spring(id, target, bouncy).to(target, dt);
	}

	public boolean over(float x, float y, float w, float h) {
		if (popupWasOpen && !inPopup && mx >= px && mx < px + pw && my >= py && my < py + ph) return false;
		if (clipped && !inPopup && (mx < clipX || my < clipY || mx >= clipX + clipW || my >= clipY + clipH)) return false;
		return mx >= x && my >= y && mx < x + w && my < y + h;
	}

	private boolean inPopup;

	/** Registers a hotspot. Returns true in the frame it was clicked or activated by keyboard. */
	public boolean hot(int id, float x, float y, float w, float h) {
		order.add(id);
		if (over(x, y, w, h) && !(popupWasOpen && !inPopup)) {
			hoverNow.add(id);
			if (!hoverBefore.contains(id) && hoverNow.size() == 1) hoverSound();
		}
		if (clicked && over(x, y, w, h) && !(popupWasOpen && !inPopup)) {
			active = id;
			return true;
		}
		return activate && focus == id;
	}

	public boolean focused(int id) {
		return focus == id;
	}

	private static final String[] TONES = {"ui.tick", "ui.soft", "ui.glass", "ui.wood"};
	private static int clickTone, hoverTone = 1;
	private static float toneVolume = 0.6f;
	private static long lastHover;

	public static void tones(int click, int hover, float volume) {
		clickTone = click;
		hoverTone = hover;
		toneVolume = volume;
	}

	/** One of the own tones, numbered from 1. */
	private static void tone(int which, float pitch, float volume) {
		var event = net.minecraft.sounds.SoundEvent.createVariableRangeEvent(dev.fgf.FgfClient.id(TONES[which - 1]));
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
	}

	private final java.util.Set<Integer> hoverNow = new java.util.HashSet<>(), hoverBefore = new java.util.HashSet<>();

	private static final float[] PITCHES = {0.94f, 0.99f, 1.05f, 1.11f, 1.17f};
	private static int lastPitch;

	private static void hoverSound() {
		long now = System.currentTimeMillis();
		if (!sounds || hoverTone == 0 || now - lastHover < 45) return;
		lastHover = now;
		// five pitches, never the same twice in a row, so moving over a menu does not get tiring
		lastPitch = (lastPitch + 1 + java.util.concurrent.ThreadLocalRandom.current().nextInt(PITCHES.length - 1)) % PITCHES.length;
		tone(hoverTone, PITCHES[lastPitch], toneVolume * 0.45f);
	}

	public void click() {
		if (!sounds) return;
		if (clickTone == 0) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.6f, 0.2f * toneVolume));
		else tone(clickTone, 0.9f, toneVolume);
	}

	private String waiting;
	private float waitingSince;

	public void tip(float x, float y, float w, float h, String s) {
		if (over(x, y, w, h)) tooltip = s;
	}

	private void focusRing(int id, float x, float y, float w, float h, float r) {
		if (focus == id && lastFocus != id) ring(x - 2, y - 2, w + 4, h + 4, r + 2, 1.2f, Theme.accent);
	}

	public void scissor(float x, float y, float w, float h) {
		clip(x, y, w, h);
		clipped = true;
		clipX = x;
		clipY = y;
		clipW = w;
		clipH = h;
	}

	public void endScissor() {
		unclip();
		clipped = false;
	}

	/** Scrolls an area of the given content height. Returns the current offset to subtract from y. */
	public float scroll(int id, float x, float y, float w, float h, float content) {
		Spring s = spring(id, 0, false);
		float max = Math.max(0, content - h);
		if (scroll != 0 && over(x, y, w, h)) s.target -= scroll * 34;
		s.target = Math.clamp(s.target, 0, max);
		s.to(s.target, dt);
		if (max > 1) {
			float bar = Math.max(18, h * h / content), by = y + (h - bar) * Math.clamp(s.value / max, 0, 1);
			rect(x + w - 2.5f, by, 2, bar, 1, Theme.alpha(Theme.accent, over(x, y, w, h) ? 0.8f : 0.35f));
		}
		return s.value;
	}

	// ---- widgets ----

	public boolean button(String key, String label, float x, float y, float w, float h, boolean primary) {
		return button(id(key, 0), label, null, x, y, w, h, primary);
	}

	/** Hover lifts, press squeezes, release bounces back. */
	public boolean button(int id, String label, String icon, float x, float y, float w, float h, boolean primary) {
		boolean over = over(x, y, w, h), hit = hot(id, x, y, w, h), held = down && active == id && over;
		float hover = follow(id ^ 0x51, over || focus == id ? 1 : 0, false), press = follow(id ^ 0x77, held ? 1 : 0, true);
		var p = g.pose();
		p.pushMatrix();
		float s = 1 + 0.025f * hover - 0.055f * press, cx = x + w / 2, cy = y + h / 2;
		p.translate(cx, cy);
		p.scale(s, s);
		p.translate(-cx, -cy);
		float r = Math.min(Theme.R, h / 2);
		if (primary) rect(x, y, w, h, r, Theme.mix(Theme.accent, 0xFFFFFFFF, 0.16f * Anim.clamp01(hover)));
		else {
			rect(x, y, w, h, r, Theme.mix(Theme.wash(0x1E), Theme.alpha(Theme.accent, 0.30f), Anim.clamp01(hover)));
			if (hover > 0.01f) ring(x, y, w, h, r, 0.8f, Theme.alpha(Theme.accent, 0.75f * Anim.clamp01(hover)));
		}
		float size = Math.min(10, h * 0.46f), tw = width(SdfFont.TEXT, label, size), iw = icon == null ? 0 : size + (label.isEmpty() ? 1 : 6);
		float tx = cx - (tw + iw) / 2;
		int col = primary ? Theme.on(Theme.accent) : Theme.TEXT;
		if (icon != null) Icons.draw(this, icon, tx, cy - (size + 1) / 2, size + 1, col);
		text(primary ? SdfFont.BOLD : SdfFont.TEXT, label, tx + iw, cy - size * 0.62f, size, col);
		p.popMatrix();
		focusRing(id, x, y, w, h, r);
		if (hit) click();
		return hit;
	}

	public boolean iconButton(String key, String icon, float x, float y, float size, String tooltipText, boolean on) {
		int id = id(key, 7);
		boolean over = over(x, y, size, size), hit = hot(id, x, y, size, size);
		float hover = Anim.clamp01(follow(id ^ 0x51, over || focus == id ? 1 : 0, false)), press = follow(id ^ 0x77, down && active == id ? 1 : 0, true);
		rect(x, y, size, size, Theme.R, on ? Theme.mix(Theme.accent, 0xFFFFFFFF, 0.16f * hover) : Theme.alpha(Theme.accent, 0.28f * hover));
		float s = size * (0.56f - 0.07f * press);
		Icons.draw(this, icon, x + (size - s) / 2, y + (size - s) / 2, s, on ? Theme.on(Theme.accent) : Theme.mix(Theme.MUTED, Theme.TEXT, hover));
		focusRing(id, x, y, size, size, Theme.R);
		if (tooltipText != null && over) tooltip = tooltipText;
		if (hit) click();
		return hit;
	}

	/** Returns true if it was clicked, the caller flips the value. */
	public boolean toggle(int id, boolean on, float x, float y) {
		float w = 26, h = 14;
		boolean hit = hot(id, x - 3, y - 3, w + 6, h + 6);
		float t = follow(id ^ 0x33, on ? 1 : 0, true), c = Anim.clamp01(t), near = Anim.clamp01(follow(id ^ 0x51, over(x - 3, y - 3, w + 6, h + 6) || focus == id ? 1 : 0, false));
		if (near > 0.01f) ring(x - 1.5f, y - 1.5f, w + 3, h + 3, stepped ? 4 : 8.5f, 1, Theme.alpha(Theme.accent, 0.7f * near));
		if (stepped) { // a lever in a slot, lit from below when it is on
			rect(x, y + 1, w, h - 2, 3, Theme.mix(Theme.wash(0x26), Theme.alpha(Theme.accent, 0.42f), c));
			if (c > 0.02f) glow(x + 3, y + h - 2, w - 6, 1, 0, 7, Theme.alpha(Theme.accent, 0.55f * c));
			rect(x + 2, y + h - 3, w - 4, 1, 0, Theme.alpha(Theme.accent, c));
			rect(x + 2 + (w - 4 - 9) * t, y + 3, 9, h - 7, 2, Theme.mix(Theme.MUTED, 0xFFFFFFFF, c));
			focusRing(id, x, y, w, h, 3);
			if (hit) click();
			return hit;
		}
		if (c > 0.02f) glow(x, y, w, h, 7, 8, Theme.alpha(Theme.accent, 0.5f * c)); // the only lit thing on the page
		rect(x, y, w, h, 7, Theme.mix(Theme.wash(0x30), Theme.accent, c));
		float stretch = Math.min(4, Math.abs(spring(id ^ 0x33, 0, true).velocity) * 0.35f), kw = 10 + stretch;
		rect(x + 2 + (w - 4 - 10) * t - stretch / 2, y + 2, kw, 10, 5, Theme.mix(Theme.MUTED, 0xFFFFFFFF, c));
		focusRing(id, x, y, w, h, 7);
		if (hit) click();
		return hit;
	}

	/** Returns true while the value changes. */
	public boolean slider(int id, Setting.Num s, float x, float y, float w) {
		order.add(id);
		boolean changed = false;
		if (clicked && over(x - 4, y - 5, w + 8, 14) && !popupWasOpen) active = id;
		if (active == id && (down || clicked)) { // a quick click can start and end within one frame
			double before = s.v;
			s.set(s.min + (s.max - s.min) * Math.clamp((mx - x) / w, 0, 1));
			changed = before != s.v;
		}
		if (focus == id) {
			if (pressed(GLFW.GLFW_KEY_LEFT)) s.set(s.v - s.step);
			if (pressed(GLFW.GLFW_KEY_RIGHT)) s.set(s.v + s.step);
			changed |= pressed(GLFW.GLFW_KEY_LEFT) || pressed(GLFW.GLFW_KEY_RIGHT);
		}
		float t = follow(id ^ 0x21, (float) ((s.v - s.min) / (s.max - s.min)), true), at = x + w * Math.clamp(t, -0.01f, 1.01f);
		float grab = follow(id ^ 0x22, active == id && down ? 1 : over(x - 4, y - 5, w + 8, 14) || focus == id ? 0.5f : 0, true);
		rect(x, y, w, 4, 2, Theme.wash(0x38));
		rect(x, y, Math.max(4, at - x), 4, 2, Theme.accent);
		float r = 4.6f + 1.6f * grab;
		if (stepped) rect(at - r * 0.62f, y + 2 - r * 1.1f, r * 1.24f, r * 2.2f, 2, 0xFFFBFCFC);
		else circle(at, y + 2, r, 0xFFFBFCFC);
		focusRing(id, x, y - 3, w, 10, 4);
		return changed;
	}

	/** Few short options are shown side by side, more open a list. Returns the index picked in this frame or -1. */
	public int choice(int id, String[] options, int current, float x, float y, float w) {
		float h = 18, total = 0;
		for (String o : options) total += width(SdfFont.TEXT, T.t(o), 8) + 14;
		int picked = -1;
		if (options.length <= 4 && total <= w) {
			float sx = x + w - total;
			rect(sx, y, total, h, 6, Theme.wash(0x2A));
			float cx = sx, markX = sx, markW = 10;
			for (int i = 0; i < options.length; i++) {
				float ow = width(SdfFont.TEXT, T.t(options[i]), 8) + 14;
				if (i == current) {
					markX = cx;
					markW = ow;
				}
				cx += ow;
			}
			float ox = follow(id ^ 0x41, markX - sx, true), ow2 = follow(id ^ 0x42, markW, true);
			rect(sx + ox + 1, y + 1, ow2 - 2, h - 2, 4, Theme.accent);
			cx = sx;
			for (int i = 0; i < options.length; i++) {
				float ow = width(SdfFont.TEXT, T.t(options[i]), 8) + 14;
				if (hot(id + i + 1, cx, y, ow, h) && i != current) {
					picked = i;
					click();
				}
				float near = i == current ? 0 : Anim.clamp01(follow((id + i + 1) ^ 0x5100, over(cx, y, ow, h) ? 1 : 0, false));
				if (near > 0.01f) rect(cx + 1, y + 1, ow - 2, h - 2, 4, Theme.alpha(Theme.accent, 0.28f * near));
				focusRing(id + i + 1, cx, y, ow, h, 5);
				text(SdfFont.TEXT, T.t(options[i]), cx + 7, y + 4.2f, 8, i == current ? Theme.on(Theme.accent) : Theme.mix(Theme.MUTED, Theme.TEXT, near));
				cx += ow;
			}
			return picked;
		}
		float bw = Math.min(w, 130), bx = x + w - bw;
		boolean open = openChoice == id;
		if (hot(id, bx, y, bw, h)) {
			openChoice = open ? 0 : id;
			click();
		}
		float near = Anim.clamp01(follow(id ^ 0x51, over(bx, y, bw, h) || open || focus == id ? 1 : 0, false));
		rect(bx, y, bw, h, 6, Theme.mix(Theme.wash(0x2E), Theme.alpha(Theme.accent, 0.30f), near));
		ring(bx, y, bw, h, 6, 0.7f, Theme.mix(Theme.LINE, Theme.accent, 0.8f * near));
		text(SdfFont.TEXT, fit(SdfFont.TEXT, T.t(options[current]), 8, bw - 24), bx + 8, y + 4.2f, 8, Theme.TEXT);
		Icons.draw(this, "down", bx + bw - 14, y + 5, 8, Theme.MUTED);
		focusRing(id, bx, y, bw, h, 6);
		int from = pendingPick;
		if (pendingId == id) {
			pendingId = 0;
			picked = from;
		}
		if (openChoice == id) {
			float lh = Math.min(options.length * 16 + 6, 170);
			float ly = y + h + 3 + lh > screenH - 4 && y - 3 - lh > 4 ? y - 3 - lh : y + h + 3;
			px = bx;
			py = ly;
			pw = bw;
			ph = lh;
			popup = () -> list(id, options, current, bx, ly, bw, lh);
		}
		return picked;
	}

	private int pendingId, pendingPick;

	private void list(int id, String[] options, int current, float x, float y, float w, float h) {
		inPopup = true;
		glow(x, y + 3, w, h, 8, 14, 0x90000010);
		rect(x, y, w, h, 8, Theme.glass(0xFA));
		ring(x, y, w, h, 8, 0.7f, Theme.LINE);
		float off = scroll(id ^ 0x66, x, y, w, h, options.length * 16 + 6);
		clip(x, y + 2, w, h - 4);
		for (int i = 0; i < options.length; i++) {
			float oy = y + 3 + i * 16 - off;
			if (oy < y - 16 || oy > y + h) continue;
			boolean over = over(x, oy, w, 16) && over(x, y, w, h);
			if (over || i == current) rect(x + 3, oy, w - 6, 15, 5, Theme.alpha(Theme.accent, over ? 0.45f : 0.22f));
			text(SdfFont.TEXT, fit(SdfFont.TEXT, T.t(options[i]), 8, w - 16), x + 9, oy + 3, 8, Theme.TEXT);
			if (over && clicked) {
				pendingId = id;
				pendingPick = i;
				openChoice = 0;
				click();
			}
		}
		unclip();
		if (clicked && popupWasOpen && !over(x, y, w, h)) openChoice = 0; // not the click that opened it
		inPopup = false;
	}

	private int anchor, lastField; // the selection runs from anchor to caret
	private float lastFieldClick = -1;

	private static int step(CharSequence s, int at, int dir, boolean word) {
		if (dir < 0 ? at <= 0 : at >= s.length()) return at;
		if (!word) return Character.offsetByCodePoints(s, at, dir);
		int i = at;
		if (dir < 0) {
			while (i > 0 && s.charAt(i - 1) == ' ') i--;
			while (i > 0 && s.charAt(i - 1) != ' ') i--;
		} else {
			while (i < s.length() && s.charAt(i) != ' ') i++;
			while (i < s.length() && s.charAt(i) == ' ') i++;
		}
		return i;
	}

	/** Position in the text that is closest to x. */
	private int caretAt(String shown, float x, float size) {
		int best = 0;
		float gap = Math.abs(x);
		for (int i = 0; i < shown.length(); ) {
			i = shown.offsetByCodePoints(i, 1);
			float d = Math.abs(width(SdfFont.TEXT, shown.substring(0, i), size) - x);
			if (d < gap) {
				gap = d;
				best = i;
			}
		}
		return best;
	}

	private void replace(StringBuilder value, String with) {
		int from = Math.min(caret, anchor);
		value.replace(from, Math.max(caret, anchor), with);
		caret = anchor = from + with.length();
	}

	/** Text field with mouse selection, double click, Ctrl+A/C/X/V and Shift+arrows. Returns true when the text changed. */
	public boolean field(int id, StringBuilder value, String hint, float x, float y, float w, float h, boolean secret) {
		boolean mouse = clicked, hit = hot(id, x, y, w, h);
		if (hit) focus = id;
		boolean has = focus == id, changed = false;
		float size = Math.min(9.5f, h * 0.5f);
		if (has) {
			fieldFocus = id;
			caret = Math.min(caret, value.length());
			anchor = Math.min(anchor, value.length());
			if (lastField != id) caret = anchor = value.length();
			lastField = id;
			String now = secret ? "•".repeat(value.length()) : value.toString();
			float before = Math.max(0, width(SdfFont.TEXT, now.substring(0, caret), size) - (w - 20));
			if (hit && mouse) {
				caret = anchor = caretAt(now, mx - x - 8 + before, size);
				if (time - lastFieldClick < 0.35f) {
					anchor = 0;
					caret = value.length();
					active = 0; // keeps the selection while the button is still down
				}
				lastFieldClick = time;
			} else if (down && active == id) caret = caretAt(now, mx - x - 8 + before, size);
			if (!typed.isEmpty()) {
				replace(value, typed.toString());
				changed = true;
			}
			for (int i = 0; i < keys.size(); i++) {
				KeyEvent k = keys.get(i);
				boolean ctrl = (k.modifiers() & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0, shift = (k.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0, marked = caret != anchor;
				int to = -1;
				switch (k.key()) {
					case GLFW.GLFW_KEY_BACKSPACE, GLFW.GLFW_KEY_DELETE -> {
						if (!marked) anchor = step(value, caret, k.key() == GLFW.GLFW_KEY_DELETE ? 1 : -1, ctrl);
						changed |= caret != anchor;
						replace(value, "");
					}
					case GLFW.GLFW_KEY_LEFT -> to = marked && !shift ? Math.min(caret, anchor) : step(value, caret, -1, ctrl);
					case GLFW.GLFW_KEY_RIGHT -> to = marked && !shift ? Math.max(caret, anchor) : step(value, caret, 1, ctrl);
					case GLFW.GLFW_KEY_HOME -> to = 0;
					case GLFW.GLFW_KEY_END -> to = value.length();
					default -> {
						// by letter, so it also fits keyboards where A and Q are swapped
						String letter = ctrl ? GLFW.glfwGetKeyName(k.key(), k.scancode()) : null;
						if (letter == null) break;
						var board = Minecraft.getInstance().keyboardHandler;
						switch (letter) {
							case "a" -> {
								anchor = 0;
								caret = value.length();
							}
							case "c", "x" -> {
								if (!marked || secret) break;
								board.setClipboard(value.substring(Math.min(caret, anchor), Math.max(caret, anchor)));
								if (letter.equals("x")) {
									replace(value, "");
									changed = true;
								}
							}
							case "v" -> {
								replace(value, board.getClipboard().replaceAll("\\R", " ").replaceAll("\\p{Cntrl}", ""));
								changed = true;
							}
							default -> { }
						}
					}
				}
				if (to >= 0) {
					caret = to;
					if (!shift) anchor = to;
				}
			}
		}
		float f = Anim.clamp01(follow(id ^ 0x13, has ? 1 : 0, false));
		rect(x, y, w, h, 7, Theme.wash(0x2A));
		ring(x, y, w, h, 7, 0.8f, Theme.mix(Theme.LINE, Theme.accent, f));
		String shown = secret ? "•".repeat(value.length()) : value.toString();
		float ty = y + h / 2 - size * 0.62f;
		if (shown.isEmpty()) text(SdfFont.TEXT, hint, x + 8, ty, size, Theme.FAINT);
		float cx = has ? width(SdfFont.TEXT, shown.substring(0, caret), size) : 0, shift = Math.max(0, cx - (w - 20));
		clip(x + 4, y, w - 8, h);
		if (has && caret != anchor) {
			float ax = width(SdfFont.TEXT, shown.substring(0, anchor), size);
			rect(x + 8 - shift + Math.min(ax, cx), y + h / 2 - size * 0.72f, Math.abs(cx - ax), size * 1.44f, 2, Theme.alpha(Theme.accent, 0.55f));
		}
		text(SdfFont.TEXT, shown, x + 8 - shift, ty, size, Theme.TEXT);
		if (has && time % 1f < 0.55f) rect(x + 8 + cx - shift, y + h / 2 - size * 0.6f, 1, size * 1.2f, 0.5f, Theme.accent);
		unclip();
		if (clipped) clip(clipX, clipY, clipW, clipH);
		return changed;
	}

	/** Text field that returns true only when Enter is pressed in it. */
	public boolean line(int id, StringBuilder value, String hint, float x, float y, float w, float h) {
		field(id, value, hint, x, y, w, h, false);
		return focus == id && (pressed(GLFW.GLFW_KEY_ENTER) || pressed(GLFW.GLFW_KEY_KP_ENTER));
	}

	private int fieldFocus;

	public void focusField(int id) {
		focus = id;
		lastField = 0; // the caret starts at the end
	}

	public void blur() {
		focus = lastField = 0;
	}

	/** Must run before widgets of a frame, remembers whether a text field owned the keyboard in the last one. */
	public void rollFocus() {
		lastFocus = fieldFocus;
		fieldFocus = 0;
	}

	/** Returns the new key code, -1 for "none", or MIN_VALUE if nothing was captured. */
	public int keyField(int id, String label, float x, float y, float w) {
		if (hot(id, x, y, w, 18)) captureKey = captureKey == id ? 0 : id;
		boolean on = captureKey == id;
		int out = Integer.MIN_VALUE;
		if (on) for (int i = 0; i < keys.size(); i++) {
			int k = keys.get(i).key();
			if (k == GLFW.GLFW_KEY_ENTER && focus == id) continue;
			out = k == GLFW.GLFW_KEY_ESCAPE ? -1 : k;
			captureKey = 0;
		}
		rect(x, y, w, 18, 6, on ? Theme.alpha(Theme.accent, 0.5f) : Theme.wash(0x2E));
		ring(x, y, w, 18, 6, 0.7f, Theme.LINE);
		String s = on ? T.t("Press a key") : label;
		center(SdfFont.TEXT, fit(SdfFont.TEXT, s, 8, w - 8), x + w / 2, y + 4.2f, 8, Theme.TEXT);
		focusRing(id, x, y, w, 18, 6);
		return out;
	}

	private static final int[] SWATCHES = {0xFFFFFFFF, 0xFF00C8FF, 0xFFE8463F, 0xFFE07F4F, 0xFFFFDD6B, 0xFFB9CF5A, 0xFF58B06A, 0xFF7CC4E6, 0xFF3C82C4, 0xFF1B262C};

	/** Swatches plus hue strip and alpha strip. Returns true while the colour changes. Height 32. */
	public boolean color(int id, Setting.Color c, float x, float y, float w) {
		boolean changed = false;
		float step = 15;
		for (int i = 0; i < SWATCHES.length; i++) {
			float sx = x + i * step;
			boolean sel = (c.v & 0xFFFFFF) == (SWATCHES[i] & 0xFFFFFF);
			if (hot(id + i + 1, sx, y, 12, 12)) {
				c.v = c.v & 0xFF000000 | SWATCHES[i] & 0xFFFFFF;
				changed = true;
				click();
			}
			if (sel) ring(sx - 1.5f, y - 1.5f, 15, 15, 7.5f, 1, Theme.TEXT);
			circle(sx + 6, y + 6, 5.5f, SWATCHES[i]);
		}
		float hw = w * 0.62f, hy = y + 20;
		for (int i = 0; i < 6; i++) gradH(x + hw * i / 6 - 0.3f, hy, hw / 6 + 0.6f, 7, 0, Theme.hsv(i / 6f, 0.75f, 1), Theme.hsv((i + 1) / 6f, 0.75f, 1));
		if (clicked && over(x, hy - 3, hw, 13)) active = id;
		if (active == id && (down || clicked)) {
			c.v = c.v & 0xFF000000 | Theme.hsv(Math.clamp((mx - x) / hw, 0, 0.999f), 0.75f, 1) & 0xFFFFFF;
			changed = true;
		}
		float ax = x + hw + 10, aw = w - hw - 10;
		gradH(ax, hy, aw, 7, 3, 0x30FFFFFF, c.v | 0xFF000000);
		if (clicked && over(ax, hy - 3, aw, 13)) active = id ^ 0x5000;
		if (active == (id ^ 0x5000) && (down || clicked)) {
			c.v = c.v & 0xFFFFFF | Math.round(255 * Math.clamp((mx - ax) / aw, 0, 1)) << 24;
			changed = true;
		}
		circle(ax + aw * (c.v >>> 24) / 255f, hy + 3.5f, 4.5f, 0xFFFFFFFF);
		return changed;
	}

	/** Draws one setting as a labelled row. Returns its height. */
	public float setting(Setting s, int id, float x, float y, float w) {
		if (s.shown != null && !s.shown.getAsBoolean()) return -4; // the callers add a gap of 4 per row
		text(SdfFont.TEXT, T.t(s.name), x, y + 5, 9, Theme.TEXT);
		switch (s) {
			case Setting.Bool b -> {
				if (toggle(id, b.v, x + w - 26, y + 3)) b.v = !b.v;
				return 24;
			}
			case Setting.Num n -> {
				right(SdfFont.TEXT, n.text(), x + w, y + 5, 8.5f, Theme.MUTED);
				slider(id, n, x + 2, y + 21, w - 4);
				return 34;
			}
			case Setting.Choice c -> {
				float lw = width(SdfFont.TEXT, T.t(s.name), 9) + 12;
				int pick = choice(id, c.options, c.v, x + lw, y + 1, w - lw);
				if (pick >= 0) c.v = pick;
				return 25;
			}
			case Setting.Color c -> {
				rect(x + w - 22, y + 4, 22, 11, 4, c.v);
				ring(x + w - 22, y + 4, 22, 11, 4, 0.7f, Theme.LINE);
				color(id, c, x, y + 20, w);
				return 56;
			}
			case Setting.Text t -> {
				StringBuilder sb = new StringBuilder(t.v);
				if (field(id, sb, "", x, y + 18, w, 19, false)) t.v = sb.toString();
				return 43;
			}
			case Setting.Key k -> {
				int got = keyField(id, keyName(k.v), x + w - 90, y + 1, 90);
				if (got != Integer.MIN_VALUE) k.v = got;
				return 25;
			}
			default -> {
				return 0;
			}
		}
	}

	public static String keyName(int glfw) {
		return glfw < 0 ? T.t("None") : com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(glfw).getDisplayName().getString();
	}
}
