package dev.fgf.ui;

import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;

/** Short messages at the top centre. The log keeps the last ones for the notification list in the menu. */
public final class Toasts {
	private static final class Toast {
		final String icon, text;
		final int color;
		final long born = Util.getMillis();
		final Spring in = Spring.bouncy(0);
		java.util.UUID face;
		String name;
		/** What a click does, null for a plain message. */
		Runnable act;
		/** A clip toast: the picture, and what "Share" does. act is "Open". */
		java.util.function.Supplier<com.mojang.blaze3d.textures.GpuTextureView> picture;
		Runnable share;
		float x, y, w, openX, shareX;

		Toast(String icon, String text, int color) {
			this.icon = icon;
			this.text = text;
			this.color = color;
		}
	}

	private static final List<Toast> LIVE = new ArrayList<>();
	public static final List<String> LOG = new ArrayList<>();
	private static long last;

	private Toasts() {
	}

	public static void info(String text) {
		show("bell", text, Theme.accent);
	}

	public static void good(String text) {
		show("check", text, Theme.GOOD);
	}

	public static void bad(String text) {
		show("close", text, Theme.BAD);
	}

	/** Larger message with the face of a friend. */
	public static void friend(java.util.UUID id, String name, String text) {
		show("social", text, Theme.GOOD);
		Toast t = LIVE.getLast();
		t.face = id;
		t.name = name;
		LOG.set(0, name + " " + text);
		net.minecraft.client.Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME.value(), 1.5f, 0.35f));
	}

	/** A message that asks for something: a click on it, or the key, opens the question. It stays longer. Client thread. */
	public static void ask(String text, Runnable act) {
		show("social", text, Theme.accent);
		LIVE.getLast().act = act;
	}

	/** A saved clip: its picture, the text, "Open" (the key opens it too) and "Share". Client thread. */
	public static void clip(String text, java.util.function.Supplier<com.mojang.blaze3d.textures.GpuTextureView> picture, Runnable open, Runnable share) {
		show("check", text, Theme.GOOD);
		Toast t = LIVE.getLast();
		t.picture = picture;
		t.act = open;
		t.share = share;
	}

	/** A click at this place of the toast layer (540 high). True if it hit a message that asks for something. */
	public static boolean click(float mx, float my) {
		for (Toast t : LIVE) {
			if (t.picture != null) {
				if (my >= t.y + 24 && my < t.y + 44 && mx >= t.shareX && mx < t.shareX + 44) return runShare(t);
				if (my >= t.y + 24 && my < t.y + 44 && mx >= t.openX && mx < t.openX + 44) return run(t);
			}
			if (t.act != null && t.picture == null && mx >= t.x && mx < t.x + t.w && my >= t.y && my < t.y + 22) return run(t);
		}
		return false;
	}

	/** The key: the newest question. */
	public static void answerNewest() {
		for (int i = LIVE.size() - 1; i >= 0; i--) if (LIVE.get(i).act != null) {
			run(LIVE.get(i));
			return;
		}
	}

	private static boolean runShare(Toast t) {
		LIVE.remove(t);
		t.share.run();
		return true;
	}

	private static boolean run(Toast t) {
		LIVE.remove(t);
		t.act.run();
		return true;
	}

	/** Safe from any thread. */
	public static void show(String icon, String text, int color) {
		var mc = net.minecraft.client.Minecraft.getInstance();
		if (!mc.isSameThread()) {
			mc.execute(() -> show(icon, text, color));
			return;
		}
		if (LIVE.size() > 3) LIVE.removeFirst();
		LIVE.add(new Toast(icon, text, color));
		LOG.addFirst(text);
		if (LOG.size() > 40) LOG.removeLast();
	}

	public static boolean any() {
		return !LIVE.isEmpty();
	}

	public static void draw(Draw d, float width, float top) {
		long now = Util.getMillis();
		float dt = Math.min(0.1f, (now - last) / 1000f);
		last = now;
		if (LIVE.isEmpty()) return;
		float y = top;
		for (int i = 0; i < LIVE.size(); i++) {
			Toast t = LIVE.get(i);
			long age = now - t.born;
			int stays = t.act != null ? 12000 : t.face == null ? 3200 : 5000;
			float in = t.in.to(age < stays ? 1 : 0, dt);
			if (age > stays && in < 0.02f) {
				LIVE.remove(i--);
				continue;
			}
			if (t.face != null) {
				float w = Math.max(d.width(SdfFont.BOLD, t.name, 11), d.width(SdfFont.TEXT, t.text, 9) + 9) + 54, x = (width - w) / 2, yy = y - (1 - in) * 40, before = d.alpha;
				d.alpha = before * Anim.clamp01(in);
				d.glow(x, yy + 2, w, 36, 9, 14, 0x66000010);
				d.glass(x, yy, w, 36, 9, Theme.glass(0xD0));
				Faces.draw(d, t.face, x + 7, yy + 6, 24);
				d.text(SdfFont.BOLD, t.name, x + 40, yy + 6, 11, Theme.TEXT);
				d.rect(x + 40, yy + 23.5f, 5, 5, 2.5f, Theme.GOOD);
				d.text(SdfFont.TEXT, t.text, x + 49, yy + 20.5f, 9, Theme.MUTED);
				d.alpha = before;
				y += 40 * Anim.clamp01(in);
				continue;
			}
			if (t.picture != null) {
				String s = d.fit(SdfFont.TEXT, t.text, 9, 250);
				float w = Math.max(d.width(SdfFont.TEXT, s, 9) + 104, 190), x = (width - w) / 2, yy = y - (1 - in) * 24, before = d.alpha;
				t.x = x;
				t.y = yy;
				t.w = w;
				t.openX = x + 84;
				t.shareX = x + 134;
				d.alpha = before * Anim.clamp01(in);
				d.glow(x, yy + 2, w, 48, 11, 12, 0x66000010);
				d.glass(x, yy, w, 48, 11, Theme.glass(0xD0));
				d.rect(x + 5, yy + 5, 68, 38, 5, 0xFF101018);
				var pic = t.picture.get();
				if (pic != null) d.image(pic, x + 5, yy + 5, 68, 38, 5, 0xFFFFFFFF);
				Icons.draw(d, t.icon, x + 82, yy + 6, 11, t.color);
				d.text(SdfFont.TEXT, s, x + 96, yy + 6.2f, 9, Theme.TEXT);
				d.rect(t.openX, yy + 24, 44, 18, 9, Theme.wash(0x30));
				d.text(SdfFont.BOLD, dev.fgf.core.T.t("Open"), t.openX + 22 - d.width(SdfFont.BOLD, dev.fgf.core.T.t("Open"), 8.5f) / 2, yy + 28, 8.5f, Theme.TEXT);
				d.rect(t.shareX, yy + 24, 44, 18, 9, Theme.accent);
				d.text(SdfFont.BOLD, dev.fgf.core.T.t("Share"), t.shareX + 22 - d.width(SdfFont.BOLD, dev.fgf.core.T.t("Share"), 8.5f) / 2, yy + 28, 8.5f, Theme.TEXT);
				d.alpha = before;
				y += 52 * Anim.clamp01(in);
				continue;
			}
			String s = d.fit(SdfFont.TEXT, t.text, 9, 360);
			float w = d.width(SdfFont.TEXT, s, 9) + 36, x = (width - w) / 2, yy = y - (1 - in) * 24;
			t.x = x;
			t.y = yy;
			t.w = w;
			float before = d.alpha;
			d.alpha = before * Anim.clamp01(in);
			d.glow(x, yy + 2, w, 22, 11, 12, 0x66000010);
			d.glass(x, yy, w, 22, 11, Theme.glass(0xC0));
			Icons.draw(d, t.icon, x + 9, yy + 5.5f, 11, t.color);
			d.text(SdfFont.TEXT, s, x + 25, yy + 5.2f, 9, Theme.TEXT);
			d.alpha = before;
			y += 26 * Anim.clamp01(in);
		}
	}
}
