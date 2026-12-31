package dev.fgf.ui;

import dev.fgf.audio.Beat;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import dev.fgf.look.Outfit;
import dev.fgf.look.Wear;
import dev.fgf.menu.Figure;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Small moving picture of what a module does, above its settings. It follows the settings while they are changed. Things that change the
 * world are recordings from the game itself, the same place without and with the module (test parts shots0 to shots3, tools/previews.py).
 * Things on the player are shown on the own figure.
 */
final class Preview {
	private static final Figure FIGURE = new Figure();
	private static final float TAU = Mth.TWO_PI;
	private static Ui u;
	private static Module m;
	private static float x, y, w, h, t;
	private static String emote = "";
	private static long since;

	private Preview() {
	}

	private static final java.util.Set<String> KNOWN = java.util.Set.of("armor_alarm", "hud_style", "midnight", "builder", "discord", "items", "glass_hand", "hands", "shulker_view", "ripples", "hit_sound", "crystals", "less", "totem_pop", "particles", "outline", "wings", "hat", "cape", "back", "pet", "own_model", "hide_armor", "feet", "beat_fx", "aura", "trail", "path_trace", "ambient", "badge", "tiers", "emotes", "critical_mass", "midnight_crown", "puppet", "sky", "volume_clouds", "time_changer", "mist", "fog", "no_fog", "weather", "snow_cover", "clear_water", "clean_f3", "effect_particles", "reflections", "block_edges", "world_look", "motion_blur", "fullbright", "music", "sky_lyrics", "relay", "world_host", "voice", "hey_atomic", "zoom", "freelook", "arrival", "calm_camera", "sprint", "sneak", "interface", "menu", "pause_menu", "gui_scale", "flat_buttons", "borderless", "clips", "picture_upload", "adaptive", "footprints", "petals", "item_glow", "waypoints", "hotbar", "scoreboard", "player_list", "redstone", "advancements");

	static boolean known(String id) {
		return KNOWN.contains(id);
	}

	/** False if there is nothing to show. */
	static boolean draw(Ui ui, Module module, float left, float top, float wide, float high) {
		if (!known(module.id)) return false;
		if (m != module) dev.fgf.menu.Pictures.forget("preview/"); // one module at a time
		u = ui;
		m = module;
		t = ui.time;
		box(left, top, wide, high);
		u.rect(x, y, w, h, Theme.R, 0xFF12141A);
		u.scissor(x + 1, y + 1, w - 2, h - 2);
		paint();
		u.endScissor();
		return true;
	}

	private static void box(float bx, float by, float bw, float bh) {
		x = bx;
		y = by;
		w = bw;
		h = bh;
	}

	/** Another cut-out instead of the current one, they would add up otherwise. */
	private static void cut(float bx, float by, float bw, float bh) {
		u.endScissor();
		u.scissor(bx, by, bw, bh);
	}

	// ---- settings of the module ----

	private static float num(String id, float other) {
		return m.setting(id) instanceof Setting.Num s ? s.f() : other;
	}

	private static boolean flag(String id) {
		return m.setting(id) instanceof Setting.Bool s && s.v;
	}

	private static int pick(String id) {
		return m.setting(id) instanceof Setting.Choice s ? s.v : 0;
	}

	private static int color(String id, int other) {
		return m.setting(id) instanceof Setting.Color s ? s.v : other;
	}

	// ---- parts ----

	private interface Side {
		void draw(boolean on);
	}

	/** Left without, right with the module. */
	private static void both(Side s) {
		float fx = x, fw = w, half = w / 2;
		for (int i = 0; i < 2; i++) {
			box(fx + i * half, y, half, h);
			cut(x + (i == 0 ? 1 : 0.5f), y + 1, w - 1.5f, h - 2);
			s.draw(i == 1);
			String l = T.t(i == 0 ? "Off" : "On");
			float lw = u.width(SdfFont.BOLD, l, 8) + 10;
			u.rect(x + 5, y + 5, lw, 13, 4, 0xA0101218);
			u.text(SdfFont.BOLD, l, x + 10, y + 7.5f, 8, i == 0 ? 0xFFC8CCD6 : 0xFFFFFFFF);
		}
		box(fx, y, fw, h);
		cut(x + 1, y + 1, w - 2, h - 2);
		u.rect(x + half - 0.5f, y, 1, h, 0, 0x90FFFFFF);
	}



	private static final java.util.Map<Item, ItemStack> STACKS = new java.util.IdentityHashMap<>();

	private static void item(Item i, float cx, float cy, float size, float turn) {
		u.flush();
		var pose = u.g.pose();
		pose.pushMatrix();
		pose.translate(cx, cy);
		pose.rotate(turn);
		pose.scale(size / 16);
		u.g.renderItem(STACKS.computeIfAbsent(i, ItemStack::new), -8, -8);
		pose.popMatrix();
	}

	private static void key(String s, float cx, float cy, boolean down) {
		u.rect(cx - 13, cy - 11 + (down ? 2 : 0), 26, 22, 4, down ? Theme.accent : 0xFF2A2E38);
		u.ring(cx - 13, cy - 11 + (down ? 2 : 0), 26, 22, 4, 0.8f, 0x60FFFFFF);
		u.center(SdfFont.BOLD, s, cx, cy - 5 + (down ? 2 : 0), 10, 0xFFFFFFFF);
	}

	private static void cross(float cx, float cy) {
		u.rect(cx - 4, cy - 0.5f, 8, 1, 0, 0xE0FFFFFF);
		u.rect(cx - 0.5f, cy - 4, 1, 8, 0, 0xE0FFFFFF);
	}

	private static void figure(Outfit o, float turn, float walk) {
		FIGURE.wear = o;
		FIGURE.turn = turn;
		FIGURE.walk = walk;
		u.flush(); // the picture behind it first
		FIGURE.draw(u.g, x, y + 8, w, h - 12, FgfScreen.unit, x + w / 2 + 30 * Mth.sin(t * 0.7f), y + h * 0.4f, u.dt);
	}

	private static Outfit own() {
		Outfit o = Outfit.decode(Wear.own.encode(), FIGURE.wear);
		o.emote = "";
		o.pet = 0;
		return o;
	}

	/** The figure, showing only this part on or as it is set. */
	private static void worn(int kind, float turn) {
		Outfit o = own();
		int k = pick("kind") + 1;
		switch (kind) {
			case 0 -> o.hat = k;
			case 1 -> o.wings = k;
			case 2 -> o.cape = k;
			case 3 -> o.back = k;
			default -> o.pet = k;
		}
		if (kind == 0) o.hatSize = num("size", 1);
		if (kind == 1) o.wingSize = num("size", 1);
		figure(o, turn + 25 * Mth.sin(t * 0.8f), 0);
	}

	private static void dots(int n, float rx, float ry, float speed, float size, java.util.function.IntUnaryOperator colors, float jump) {
		float cx = x + w / 2, cy = y + h - 16;
		for (int i = 0; i < n; i++) {
			float a = i * TAU / n + t * speed;
			u.circle(cx + Mth.cos(a) * rx, cy + Mth.sin(a) * ry - jump * (0.5f + 0.5f * Mth.sin(t * 2 + i * 1.7f)), size, colors.applyAsInt(i));
		}
	}

	private static void oval(float cx, float cy, float rx, float ry, float width, int col) {
		for (int i = 0; i < 36; i++) {
			float a = i * TAU / 36, b = (i + 1) * TAU / 36;
			u.line(cx + Mth.cos(a) * rx, cy + Mth.sin(a) * ry, cx + Mth.cos(b) * rx, cy + Mth.sin(b) * ry, width, col);
		}
	}

	private static void window(float bx, float by, float bw, float bh, float r) {
		u.rect(bx, by, bw, bh, r, Theme.alpha(Theme.SIDE | 0xFF000000, 0.95f));
		u.ring(bx, by, bw, bh, r, 0.8f, Theme.LINE);
	}

	private static void bars(float bx, float by, float bw, float bh, int n, int col) {
		boolean live = Beat.steady();
		for (int i = 0; i < n; i++) {
			float v = live ? Beat.BANDS[i * Beat.BANDS.length / n] : 0.25f + 0.2f * Mth.sin(t * 2 + i * 0.6f);
			u.rect(bx + bw * i / n, by + bh * (1 - v), bw / n * 0.65f, bh * v + 1, 1, col);
		}
	}

	private static void note(String s) {
		u.center(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t(s), 8.5f, w - 16), x + w / 2, y + h - 15, 8.5f, 0xE0FFFFFF);
	}

	private static float saw(float seconds) {
		return t / seconds % 1;
	}

	private static float soft(float v) {
		v = Mth.clamp(v, 0, 1);
		return v * v * (3 - 2 * v);
	}

	// ---- the modules ----

	private static final int FRAMES = 12;
	/** Recorded modules: which height of the picture matters, 0 top, 1 bottom. */
	private static final java.util.Map<String, Float> FILMS = new java.util.HashMap<>();

	static {
		for (String s : "glass_hand hands ripples crystals less totem_pop particles outline ambient volume_clouds time_changer mist fog no_fog weather snow_cover reflections block_edges world_look motion_blur fullbright sky_lyrics zoom interface menu pause_menu flat_buttons waypoints hotbar scoreboard player_list redstone advancements midnight_crown arrival footprints petals item_glow".split(" ")) FILMS.put(s, 0.5f);
		for (String s : new String[]{"player_list", "advancements"}) FILMS.put(s, 0f);
		for (String s : new String[]{"hotbar", "hands", "glass_hand"}) FILMS.put(s, 1f);
		FILMS.put("scoreboard", 0.62f);
		FILMS.put("sky_lyrics", 0.25f);
		FILMS.put("volume_clouds", 0.15f);
	}

	private static com.mojang.blaze3d.textures.GpuTextureView strip(String name) {
		return dev.fgf.menu.Pictures.get("preview/" + name, () -> {
			try (var in = Preview.class.getResourceAsStream("/assets/atomic-client/preview/" + name + ".jpg")) {
				return in == null ? null : in.readAllBytes();
			} catch (java.io.IOException e) {
				return null;
			}
		});
	}

	/** One picture of a recording, cut to the shape of the place. A strip has 4 x 3 pictures of 16:9. */
	private static boolean picture(String name, float bx, float by, float bw, float bh, float time, float high) {
		var tex = strip(name);
		if (tex == null) return false;
		int f = (int) (time * 7) % FRAMES;
		float want = bw / bh, have = 16 / 9f, pw = want > have ? 1 : want / have, ph = want > have ? have / want : 1;
		float u0 = (1 - pw) / 2, v0 = (1 - ph) * high, e = 0.004f;
		u.imagePart(tex, bx, by, bw, bh, 0, -1, (f % 4 + u0 + e) / 4, (f / 4 + v0 + e) / 3, (f % 4 + u0 + pw - e) / 4, (f / 4 + v0 + ph - e) / 3);
		return true;
	}

	private static void water(String name, int color) {
		var tex = strip("clear_water-" + name);
		float want = w / h, have = 16 / 9f, pw = want > have ? 1 : want / have, ph = want > have ? have / want : 1;
		if (tex != null) u.imagePart(tex, x, y, w, h, 0, color, (1 - pw) / 2, (1 - ph) / 2, (1 + pw) / 2, (1 + ph) / 2);
	}

	/** The recorded village as a background. */
	private static void day() {
		picture("fog-off", x, y, w, h, 0, 0.5f);
	}

	private static void film(float high) {
		if (m.id.equals("menu")) t *= 0.25f; // one scene after the other
		if (strip(m.id + "-off") == null || !picture(m.id + "-on", x, y, w, h, t, high)) {
			picture(m.id + "-one", x, y, w, h, t, high);
			return;
		}
		float p = t % 7, edge = p < 2 ? 0 : p < 3 ? soft(p - 2) : p < 6 ? 1 : 1 - soft(p - 6), mid = x + w * edge;
		if (edge < 1) {
			cut(mid, y + 1, x + w - 1 - mid, h - 2);
			picture(m.id + "-off", x, y, w, h, t, high);
			cut(x + 1, y + 1, w - 2, h - 2);
			if (edge > 0) u.rect(mid - 1, y, 2, h, 0, 0xFFFFFFFF);
		}
		String l = T.t(edge > 0.5f ? "On" : "Off");
		float lw = u.width(SdfFont.BOLD, l, 9) + 12;
		u.rect(x + 6, y + 6, lw, 15, 4, edge > 0.5f ? Theme.accent : 0xD0101218);
		u.text(SdfFont.BOLD, l, x + 12, y + 9, 9, edge > 0.5f ? Theme.on(Theme.accent) : 0xFFFFFFFF);
	}

	private static void paint() {
		Float high = FILMS.get(m.id);
		if (high != null) {
			film(high);
			return;
		}
		float cx = x + w / 2, cy = y + h / 2;
		switch (m.id) {
			case "clear_water" -> { // the same place without and with clear water, mixed by the slider
				water("off", -1);
				int see = dev.fgf.view.ClearWater.module.see.i();
				water("on", see * 255 / 60 << 24 | 0xFFFFFF);
				String l = see + " %";
				u.rect(x + 6, y + 6, u.width(SdfFont.BOLD, l, 9) + 12, 15, 4, 0xD0101218);
				u.text(SdfFont.BOLD, l, x + 12, y + 9, 9, 0xFFFFFFFF);
			}
			case "clean_f3" -> {
				day();
				dev.fgf.view.CleanF3.module.preview(u, x, y, w, h);
			}
			case "effect_particles" -> {
				day();
				dev.fgf.view.EffectParticles.module.preview(u, x, y, w, h);
			}
			case "armor_alarm" -> {
				float p = saw(1.6f), hit = p < 0.35f ? 1 - p / 0.35f : 0;
				item(Items.DIAMOND_CHESTPLATE, cx + 3 * hit * Mth.sin(t * 60), cy - 6, 46, 0);
				u.rect(cx - 30, cy + 24, 60, 5, 2, 0x80000000);
				u.rect(cx - 30, cy + 24, 6, 5, 2, 0xFFFF4040);
				if (hit > 0) for (int i = -1; i <= 1; i += 2) oval(cx, cy - 6, 34 + 26 * (1 - hit), 22 + 14 * (1 - hit), 1.6f, Theme.alpha(0xFFFF5050, hit * 0.8f));
				note("Sounds on every hit while a piece is nearly broken");
			}
			case "hud_style" -> {
				day();
				float bw = w * 0.42f, bx = x + (w - bw) / 2, rise = soft(saw(5) * 4);
				String[] lines = {"144 FPS", "XYZ 12 64 -8", "32 ms"};
				u.alpha *= rise;
				for (int i = 0; i < 3; i++) {
					float by = y + 14 + i * 26 + 8 * (1 - rise);
					window(bx, by, bw, 20, 7);
					u.center(SdfFont.BOLD, lines[i], cx, by + 5.5f, 9.5f, i == 1 ? Theme.accent : 0xFFFFFFFF);
				}
				u.alpha = 1;
			}
			case "midnight" -> {
				u.rect(x, y, w, h, 8, 0xFF0B1030);
				for (int b = 0; b < 3; b++) {
					float p = (t * 0.5f + b / 3f) % 1, fx = x + w * (0.22f + 0.28f * b), fy = y + h * (b == 1 ? 0.3f : 0.45f);
					int tint = new int[]{0xFFFFC857, 0xFFFF6FAE, 0xFF6FD3FF}[b];
					if (p < 0.3f) u.circle(fx, y + h - 4 - (y + h - 4 - fy) * p / 0.3f, 1.8f, tint);
					else for (int i = 0; i < 20; i++) {
						float a = i * TAU / 20, v = (p - 0.3f) / 0.7f, r = (i % 2 == 0 ? 30 : 20) * soft(v * 2);
						u.circle(fx + Mth.cos(a) * r, fy + Mth.sin(a) * r + 14 * v * v, 1.7f * (1 - v), Theme.alpha(tint, 1 - v));
					}
				}
			}
			case "builder" -> {
				day();
				float p = saw(4), ox = x;
				u.rect(cx - 14, cy - 26, 28, 52, 3, 0xC0707782);
				u.ring(cx - 14, cy - 26, 28, 52, 3, 1, 0xFF3A3F48);
				x += (p - 0.5f) * w * 0.7f;
				u.alpha *= Math.abs(p - 0.5f) < 0.09f ? 0.45f : 1;
				figure(own(), 90, 0);
				u.alpha = 1;
				x = ox;
				note("Creative, own world: through blocks, speed on keys");
			}
			case "discord" -> {
				float bw = w * 0.8f, bx = x + (w - bw) / 2, by = cy - 30;
				window(bx, by, bw, 60, 8);
				u.rect(bx + 10, by + 10, 40, 40, 8, 0xFF1B1E2A);
				for (int i = 0; i < 3; i++) atom(bx + 30, by + 30, 15, i);
				u.text(SdfFont.BOLD, "Atomic Client", bx + 60, by + 13, 11, 0xFFFFFFFF);
				u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t("Playing Minecraft"), 9, bw - 70), bx + 60, by + 28, 9, 0xC0FFFFFF);
				u.text(SdfFont.TEXT, "00:" + (10 + (int) t % 50), bx + 60, by + 41, 9, 0xC0FFFFFF);
				note("Shown in your Discord profile");
			}
			case "items" -> {
				float k = 0.75f + 0.45f * (0.5f + 0.5f * Mth.sin(t * 1.4f));
				item(Items.DIAMOND_SWORD, x + w * 0.2f, cy, 38 * k, 0);
				item(Items.TOTEM_OF_UNDYING, cx, cy, 38 * (1.95f - k), 0);
				item(Items.SHIELD, x + w * 0.8f, cy, 38 * k, 0);
				note("Every item has its own size");
			}
			case "shulker_view" -> {
				item(Items.SHULKER_BOX, x + 30, cy, 34, 0);
				float a = soft(Mth.sin(t * 1.2f) * 3 + 1.5f), s = Math.min(15, (w - 76) / 9), bx = x + 58;
				u.alpha *= a;
				window(bx, cy - 1.5f * s - 5, 9 * s + 10, 3 * s + 10, 5);
				Item[] in = {Items.DIAMOND, Items.GOLDEN_APPLE, Items.ENDER_PEARL, Items.ARROW, Items.OBSIDIAN, Items.EXPERIENCE_BOTTLE};
				for (int i = 0; i < 27; i++) u.ring(bx + 5 + i % 9 * s, cy + (i / 9 - 1.5f) * s, s - 1, s - 1, 2, 0.5f, 0x40FFFFFF);
				if (a > 0.9f) for (int i = 0; i < in.length; i++) item(in[i], bx + 5 + (i * 4 % 9 + 0.5f) * s, cy + (i % 3 - 1) * s, s * 0.8f, 0);
				u.alpha = 1;
			}
			case "hit_sound" -> {
				float p = saw(1.1f);
				item(Items.DIAMOND_SWORD, x + w * 0.3f, cy, 44, p < 0.25f ? -1.1f * Mth.sin(p * 4 * Mth.PI) : 0);
				for (int i = 0; i < 4; i++) {
					float v = p * 1.6f - 0.15f - i * 0.13f;
					if (v > 0 && v < 1) {
						float r = 8 + 34 * v;
						for (int k = -5; k < 5; k++) u.line(x + w * 0.5f + Mth.cos(k * 0.13f) * r, cy + Mth.sin(k * 0.13f) * r, x + w * 0.5f + Mth.cos((k + 1) * 0.13f) * r, cy + Mth.sin((k + 1) * 0.13f) * r, 1.6f, Theme.alpha(Theme.accent, (1 - v) * num("volume", 50) / 60));
					}
				}
			}
			case "wings" -> {
				day();
				worn(1, 150);
			}
			case "hat" -> {
				day();
				worn(0, 0);
			}
			case "cape" -> {
				day();
				worn(2, 155);
			}
			case "back" -> {
				day();
				worn(3, 150);
			}
			case "pet" -> {
				day();
				worn(4, 0);
			}
			case "own_model" -> {
				day();
				figure(own(), 0, 0);
				float s = 20;
				for (int i = 0; i < 2; i++) {
					float a = t * 0.9f + i * TAU / 4, dx = Mth.cos(a) * s;
					u.line(x + 34 - dx, y + 34, x + 34 + dx, y + 34, 1.2f, Theme.accent);
					u.line(x + 34 - dx, y + 34, x + 34 - dx, y + 62, 1.2f, Theme.accent);
					u.line(x + 34 + dx, y + 34, x + 34 + dx, y + 62, 1.2f, Theme.accent);
					u.line(x + 34 - dx, y + 62, x + 34 + dx, y + 62, 1.2f, Theme.accent);
				}
				u.center(SdfFont.TEXT, ".bbmodel", x + 34, y + 68, 8.5f, 0xFFFFFFFF);
			}
			case "hide_armor" -> both(on -> {
				day();
				FIGURE.armor = !on; // left as the game draws it, right with the module
				figure(own(), 20 * Mth.sin(t * 0.6f), 0);
				FIGURE.armor = false;
			});
			case "feet" -> {
				day();
				int n = (int) num("amount", 14), k = pick("palette"), own = color("color", -1) | 0xFF000000;
				figure(own(), 25 * Mth.sin(t * 0.5f), 0);
				dots(n, 38 * num("wide", 0.6f) / 0.6f, 9 * num("wide", 0.6f) / 0.6f, 0.7f * num("speed", 1), 1.5f * num("size", 1), i -> Theme.alpha(shade(k, i / (float) n, own), num("bright", 75) / 100), 45 * num("high", 0.2f));
			}
			case "beat_fx" -> {
				day();
				figure(own(), 0, 0);
				float every = 0.5f * (1 << pick("every")), life = num("life", 1);
				int col = flag("cover") ? Theme.accent : color("color", -1) | 0xFF000000;
				if (flag("rings")) for (int i = 0; i < 8; i++) {
					float p = (t % every + i * every) / life;
					if (p < 1) oval(cx, y + h - 16, (8 + 14 * num("size", 4) * (1 - (1 - p) * (1 - p))), (2 + 3.5f * num("size", 4) * (1 - (1 - p) * (1 - p))), 2.2f * num("line", 1) * (1 - p) + 0.2f, Theme.alpha(col, (1 - p) * num("bright", 100) / 100));
				}
				float s = t % every / 0.62f;
				if (flag("sparks") && s < 1) for (int i = 0; i < 14; i++) u.circle(cx + Mth.cos(i * 2.4f) * (22 + i * 3), y + h - 16 + Mth.sin(i * 2.4f) * 8 - 130 * (0.4f + i * 5 % 11 / 11f) * s * (1 - s), 1.8f * (1 - s), Theme.alpha(col, 1 - s));
				if (flag("equalizer")) bars(cx - 60, y + h - 34, 120, 22, 32, Theme.alpha(col, 0.7f));
			}
			case "aura" -> {
				day();
				figure(own(), 0, 0);
				float s = num("size", 1);
				int k = pick("palette"), own = color("color", -1) | 0xFF000000, kind = pick("kind");
				for (int i = 0; i < 48; i++) {
					float q = i * 0.618f % 1, p = (t * (kind == 1 ? 0.9f : 0.22f) + q * 7) % 1, a = i % 3 * TAU / 3 + t * 1.7f - i / 48f * 2.6f;
					if (kind == 0) u.circle(cx + Mth.cos(a) * 34 * s, cy + 16 * Mth.sin(t * 1.1f + i % 3 * 2.1f - i / 30f) + Mth.sin(a) * 7, 3 - i / 20f, Theme.alpha(shade(k, i % 3 / 3f, own), 1 - i / 48f));
					else if (kind == 1) u.circle(cx + Mth.cos(i * 2.4f) * 22 * s * (1 - 0.5f * p), y + h - 14 - p * h * 0.8f * s, 4 * (1 - p), Theme.alpha(shade(k, p, own), 0.7f * (1 - p)));
					else if (kind == 2) u.circle(cx + Mth.cos(i * 2.4f) * 44 * s * Mth.sqrt(q), y + h * p, 1.3f, 0xD0EAF6FF);
					else if (i < 4) oval(cx, y + h - 14 - (t * 0.4f + i / 4f) % 1 * h * 0.75f, 32 * s, 8 * s, 1.6f, Theme.alpha(shade(k, i / 4f, own), Mth.sin((t * 0.4f + i / 4f) % 1 * Mth.PI)));
				}
			}
			case "trail", "path_trace" -> {
				day();
				boolean path = m.id.equals("path_trace");
				float g = y + h - 12;
				int k = pick("palette"), own = color("color", 0xFF00C8FF) | 0xFF000000, n = path ? 1 : (int) num("bands", 3);
				for (int b = 0; b < n; b++) for (int i = 0; i < 26; i++) {
					float up = path ? 0 : 14 + 16 * b, a = t - i * 0.05f, x0 = cx - i * w * 0.02f, x1 = x0 - w * 0.02f;
					u.line(x0, g - up + (path ? 0 : 3 * Mth.sin(a * 5)), x1, g - up + (path ? 0 : 3 * Mth.sin((a - 0.05f) * 5)), path ? 2.5f : 3.5f * (1 - i / 26f), Theme.alpha(shade(k, (b + i / 26f) / n, own), 1 - i / 26f));
				}
				figure(own(), 80, t * 9);
			}
			case "badge", "tiers" -> {
				day();
				figure(own(), 15 * Mth.sin(t * 0.6f), 0);
				boolean tier = m.id.equals("tiers");
				cy = y + 32;
				float tw = u.width(SdfFont.BOLD, "Atomic", 13) + (tier ? 40 : 26);
				u.rect(cx - tw / 2 - 8, cy - 26, tw + 16, 24, 5, 0xB0101218);
				if (tier) {
					u.rect(cx - tw / 2, cy - 21, 28, 14, 4, 0xFFF2BB4A);
					u.center(SdfFont.BOLD, "HT3", cx - tw / 2 + 14, cy - 18.5f, 9, 0xFF1A1408);
				} else for (int i = 0; i < 3; i++) atom(cx - tw / 2 + 9, cy - 14, 8, i);
				u.text(SdfFont.BOLD, "Atomic", cx - tw / 2 + (tier ? 36 : 24), cy - 21, 13, 0xFFFFFFFF);
			}
			case "emotes" -> {
				day();
				String[] all = {"sparklers", "bottle"};
				String now = all[(int) (t / 7) % all.length];
				if (!now.equals(emote)) {
					emote = now;
					since = System.nanoTime();
				}
				Outfit o = own();
				o.emote = now;
				o.since = since;
				figure(o, 0, 0);
			}
			case "critical_mass" -> {
				day();
				figure(own(), 25 * Mth.sin(t * 0.8f), 0);
				for (int i = 0; i < 3; i++) atom(cx, cy, h * 0.42f, i);
			}
			case "puppet" -> {
				day();
				float p = saw(1.8f), back = p > 0.3f ? 0.24f * num("power", 25) * Mth.sin(Math.min(1, (p - 0.3f) * 2) * Mth.PI) : 0, ox = x;
				x += 10 + back;
				figure(own(), 10 + back, 0);
				x = ox;
				item(Items.DIAMOND_SWORD, cx - 46 + (p > 0.3f && p < 0.6f ? 16 : 0), cy, 38, p > 0.18f && p < 0.42f ? 1.2f * Mth.sin((p - 0.18f) / 0.24f * Mth.PI) : 0);
			}
			case "sky" -> dev.fgf.render.Skies.preview(u, x, y, w, h);
			case "music" -> {
				bars(x + 14, y + 16, w - 28, h - 34, 40, Theme.accent);
				note(Beat.steady() ? "Live from Spotify" : "Moves with Spotify when a song plays");
			}
			case "relay", "world_host" -> {
				day();
				boolean host = m.id.equals("world_host");
				float ox = x, ow = w, ly = cy;
				box(x, y, w * 0.4f, h);
				figure(own(), 25, 0);
				box(ox, y, ow, h);
				u.line(x + w * 0.34f, ly, x + w - 44, ly, 2, 0xD0FFFFFF);
				for (int i = 0; i < 6; i++) {
					float p = (t * 0.35f + i / 6f) % 1;
					u.circle(x + w * 0.34f + (w * 0.66f - 44) * (i % 2 == 0 ? p : 1 - p), ly, 2.6f, Theme.accent);
				}
				u.rect(x + w - 50, ly - 17, 34, 34, 17, 0xF020242E);
				Icons.draw(u, host ? "shield" : "social", x + w - 42, ly - 9, 18, 0xFFFFFFFF);
				note(host ? "Encrypted, nobody sees your address" : "Friends, looks and emotes");
			}
			case "voice" -> both(on -> {
				float bw = w * 0.74f, bx = x + (w - bw) / 2;
				for (int i = 0; i < 3; i++) {
					float by = y + h * 0.26f + i * h * 0.22f, bh = h * 0.17f, v = 0.3f + 0.3f * i;
					if (on) {
						u.rect(bx, by, bw, bh, 5, 0xFF262A35);
						u.rect(bx, by, bw * v, bh, 5, Theme.accent);
					} else {
						u.rect(bx, by, bw, bh, 0, 0xFF6F6F6F);
						u.ring(bx, by, bw, bh, 0, 1, 0xFF101010);
						u.rect(bx + bw * v, by, 5, bh, 0, 0xFFB8B8B8);
					}
				}
			});
			case "hey_atomic" -> {
				u.rect(x + 22, cy - 16, 14, 24, 7, 0xFFFFFFFF);
				u.line(x + 29, cy + 13, x + 29, cy + 20, 2, 0xFFFFFFFF);
				u.line(x + 22, cy + 20, x + 36, cy + 20, 2, 0xFFFFFFFF);
				float p = saw(4);
				for (int i = 0; i < 18; i++) {
					float a = p < 0.5f ? 3 + 15 * Math.abs(Mth.sin(t * 9 + i * 1.3f)) * Mth.sin((i + 1) / 19f * Mth.PI) : 2;
					u.rect(x + 50 + i * 4, cy - a / 2, 2.4f, a, 1.2f, Theme.accent);
				}
				float bx = x + 132, bw = x + w - 12 - bx;
				window(bx, cy - 24, bw, 20, 6);
				u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, "Hey Atomic", 9.5f, bw - 14), bx + 8, cy - 19, 9.5f, 0xFFFFFFFF);
				u.alpha = soft((p - 0.5f) * 8);
				u.rect(bx, cy + 4, bw, 20, 6, Theme.accent);
				u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t("Yes, what shall I do?"), 9, bw - 14), bx + 8, cy + 9, 9, 0xFFFFFFFF);
				u.alpha = 1;
			}
			case "freelook" -> {
				day();
				figure(own(), 150 * Mth.sin(t * 0.7f), 0);
				note("The camera turns, you keep walking straight");
			}
			case "calm_camera" -> both(on -> {
				float p = saw(1.4f), hurt = p < 0.35f ? 1 - p / 0.35f : 0, bob = !on || !flag("bob") ? 3.5f * Math.abs(Mth.sin(t * 6)) : 0, tilt = !on || !flag("tilt") ? hurt * 9 : 0, ox = x, oy = y, ow = w, oh = h;
				box(ox - 10 + tilt, oy - 8 + bob + tilt * 0.5f, ow + 20, oh + 16);
				day();
				box(ox, oy, ow, oh);
				if (hurt > 0) u.ring(x, y, w, h, 0, 5, Theme.alpha(0xFFFF3030, hurt * 0.5f));
				cross(x + w / 2, y + h / 2);
				note(on ? "The picture stays still" : "It bobs when you walk and tips when you are hit");
			});
			case "sprint", "sneak" -> {
				day();
				boolean run = m.id.equals("sprint");
				float ox = x, ow = w;
				box(x + w * 0.45f, y, w * 0.5f, h);
				figure(own(), run ? 80 : 20, run ? t * 12 : 0);
				box(ox, y, ow, h);
				key(run ? "Ctrl" : "Shift", x + w * 0.24f, y + h * 0.45f, saw(4) < 0.1f);
				note("Press once");
			}
			case "gui_scale" -> {
				float k = soft(0.5f + 0.9f * Mth.sin(t * 1.2f)), s = 7 + 5 * k;
				window(cx - 4.5f * s - 5, y + 10, 9 * s + 10, 3 * s + 10, 4);
				for (int i = 0; i < 27; i++) u.rect(cx + (i % 9 - 4.5f) * s + 0.5f, y + 15 + i / 9 * s, s - 1, s - 1, 1, 0x40FFFFFF);
				for (int i = 0; i < 9; i++) u.ring(cx + (i - 4.5f) * 11, y + h - 29, 10.4f, 10.4f, 1, 0.8f, i == 2 ? 0xFFFFFFFF : 0x70FFFFFF);
				note("The hotbar keeps its size");
			}
			case "borderless" -> {
				float k = soft(0.5f + 1.2f * Mth.sin(t * 1.1f)), mw = Math.min(w * 0.62f, h * 1.3f), mh = mw * 0.56f, mx = cx - mw / 2, my = y + 9;
				u.rect(mx - 4, my - 4, mw + 8, mh + 8, 5, 0xFF0A0B10);
				u.rect(mx, my, mw, mh, 0, 0xFF26506E);
				float ox = x, oy = y, ow = w, oh = h, z = 0.55f + 0.45f * k;
				box(cx - mw * z / 2, my + mh / 2 - mh * z / 2, mw * z, mh * z);
				cut(x, y, w, h);
				day();
				box(ox, oy, ow, oh);
				cut(x + 1, y + 1, w - 2, h - 2);
				if (k < 0.95f) u.rect(cx - mw * z / 2, my + mh / 2 - mh * z / 2 - 5, mw * z, 5, 0, Theme.alpha(0xFFE6E8EE, 1 - k));
				u.rect(cx - 14, my + mh + 4, 28, 6, 1, 0xFF20232B);
			}
			case "clips" -> {
				float ox = x, oy = y, ow = w, oh = h;
				box(cx - h * 0.6f, y + 8, h * 1.2f, h * 0.62f);
				cut(x, y, w, h);
				day();
				u.circle(x + w - 10, y + 10, 3.5f, Theme.alpha(0xFFFF4040, 0.5f + 0.5f * Mth.sin(t * 5)));
				box(ox, oy, ow, oh);
				cut(x + 1, y + 1, w - 2, h - 2);
				u.rect(x + 14, y + h - 17, w - 28, 5, 2.5f, 0x40FFFFFF);
				u.rect(x + 14 + (w - 28) * 0.6f, y + h - 17, (w - 28) * 0.4f, 5, 2.5f, Theme.accent);
			}
			case "picture_upload" -> {
				float p = soft(saw(3) * 1.4f), px = x + 20 + (w - 130) * p;
				Icons.draw(u, "globe", x + w - 52, cy - 18, 36, 0xFFFFFFFF);
				u.rect(px, cy - 17, 54, 34, 3, 0xFFFFFFFF);
				picture("fog-off", px + 2, cy - 15, 50, 30, 0, 0.5f);
			}
			case "adaptive" -> {
				float gw = w - 28, gy = y + h - 14;
				u.line(x + 14, y + h * 0.55f, x + w - 14, y + h * 0.55f, 0.8f, 0x60FFFFFF);
				for (int i = 0; i < 60; i++) {
					float a = i / 60f, b = (i + 1) / 60f, dip = 1 - 0.55f * (float) Math.exp(-90 * (a - 0.35f) * (a - 0.35f)), dip2 = 1 - 0.55f * (float) Math.exp(-90 * (b - 0.35f) * (b - 0.35f)), shown = saw(5) * 1.3f;
					if (a > shown) break;
					u.line(x + 14 + gw * a, gy - (h - 34) * dip * 0.9f, x + 14 + gw * b, gy - (h - 34) * dip2 * 0.9f, 1.8f, dip < 0.6f ? Theme.WARN : Theme.GOOD);
				}
				u.text(SdfFont.BOLD, "FPS", x + 14, y + 8, 9, 0xFFFFFFFF);
				note("Effects shrink until the FPS are back");
			}
			default -> {
			}
		}
	}

	private static int shade(int palette, float k, int own) {
		return switch (palette) {
			case 0 -> own;
			case 1 -> k < 0.34f ? 0xFFE84A4A : k < 0.67f ? 0xFFFFE9C0 : 0xFF45C46C;
			case 2 -> Theme.mix(0xFF7FD8FF, 0xFFFFFFFF, k);
			case 3 -> Theme.mix(0xFFFF5A2A, 0xFFFFD25A, k);
			default -> 0xFF000000 | Mth.hsvToRgb((k + t * 0.08f) % 1, 0.65f, 1);
		};
	}

	/** One of three orbits with its electron. */
	private static void atom(float cx, float cy, float r, int i) {
		float turn = i * Mth.PI / 3, cs = Mth.cos(turn), sn = Mth.sin(turn), e = t * 2 + i * 2;
		for (int k = 0; k < 20; k++) {
			float a = k * TAU / 20, b = (k + 1) * TAU / 20, ax = Mth.cos(a) * r, ay = Mth.sin(a) * r * 0.36f, bx = Mth.cos(b) * r, by = Mth.sin(b) * r * 0.36f;
			u.line(cx + ax * cs - ay * sn, cy + ax * sn + ay * cs, cx + bx * cs - by * sn, cy + bx * sn + by * cs, Math.max(0.6f, r * 0.06f), Theme.accent);
		}
		float ex = Mth.cos(e) * r, ey = Mth.sin(e) * r * 0.36f;
		u.circle(cx + ex * cs - ey * sn, cy + ex * sn + ey * cs, Math.max(1.1f, r * 0.12f), 0xFFFFFFFF);
	}
}
