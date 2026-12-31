package dev.fgf.ui;

import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Modules;
import dev.fgf.core.T;
import dev.fgf.hud.HudEditor;
import net.minecraft.client.Minecraft;

import java.util.List;

/** First page of the settings: the things people look for, in words they would use. */
public final class HomePage implements Page {
	private record Way(String icon, String name, String what, Runnable go) {
	}

	private static Way page(String icon, String name, String what, Category c, String title) {
		return new Way(icon, name, what, () -> OverlayScreen.at(null, c, title));
	}

	private static Way module(String icon, String name, String what, String id) {
		return new Way(icon, name, what, () -> {
			Module m = Modules.get(id);
			if (m != null) OverlayScreen.show(m);
		});
	}

	private static final Way[] WAYS = {
			page("star", "Clips", "The last seconds as a video", Category.MEDIA, "Clips"),
			page("eye", "Pictures", "Screenshots: draw, write, share", Category.MEDIA, "Pictures"),
			page("social", "Friends and chat", "Who is online, messages, link, play together", Category.SOCIAL, "Friends"),
			page("user", "Atomic AI", "Ask the helper, let it change settings", Category.AI, "Helper"),
			page("box", "All modules", "Every function of the client with its switch and key", Category.MODULES, "Around me"),
			page("sky", "Music and lyrics", "The song you hear, its words in the game", Category.MUSIC, "Player"),
			page("box", "Sword, totem, shield, items", "Size, place and glow of every item in the hand and on the ground", Category.HUD, "Items"),
			new Way("move", "Move the HUD", "Drag FPS, map, keys and everything else where you want it", () -> Minecraft.getInstance().setScreen(new HudEditor(Minecraft.getInstance().screen))),
			page("eye", "Effects on and off", "Sky, wet ground, weather and shaders, one switch for all", Category.SKY, "Effects"),
			page("sky", "Choose a sky", "All skies with a preview", Category.SKY, "Gallery"),
			page("shirt", "Wings, capes, hats, pets", "Try on and wear, with your own figure next to it", Category.COSMETICS, "Wardrobe"),
			page("cosmetics", "Aura, trail, jump rings", "Everything that glows around you", Category.MODULES, "Around me"),
			page("heart", "Hearts, hunger, armor, level", "As bars, each one with its own look", Category.HUD, "Life and hotbar"),
			page("profiles", "Change the preset", "PvP, Max FPS, Pretty or Minimal, any time", Category.PROFILES, "Presets and profiles"),
			page("star", "Emotes", "Dances and scenes for the emote wheel", Category.COSMETICS, "Emotes"),
			module("lyrics", "Lyrics in the world", "Nine ways to show the words of the song", "sky_lyrics"),
			page("globe", "Waypoints", "Save, rename, show and delete places", Category.HUD, "Waypoints"),
			module("user", "Name tags", "Look, size and colours of the names above heads", "name_tags"),
			module("sky", "Coloured mist", "Dense mist in your colours and glowing dust", "mist"),
			module("send", "Chat", "Look, size, motion and player list", "chat"),
			module("social", "Player list behind Tab", "How it opens, place, size, me on top", "player_list"),
			module("exit", "Closing the game", "How the picture closes, with a preview", "menu"),
			module("undo", "Atomic or Minecraft menus", "Title screen and Escape menu, switch any time", "menu"),
			module("hud", "Hotbar", "Four looks, colour and motion", "hotbar"),
			module("plus", "Crosshair", "Shape, size, colour and motion", "crosshair"),
			page("download", "Mods, packs and shaders", "Search, versions and updates from Modrinth", Category.GENERAL, "Mods"),
			page("keys", "Keys", "Every key of the client", Category.KEYS, "Keys"),
			page("performance", "More FPS", "Measured values and what costs most", Category.PERFORMANCE, "Overview"),
			page("shield", "Permissions", "What the client may do, change it any time", Category.GENERAL, "Permissions"),
	};

	@Override
	public String title() {
		return "Start";
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		float inner = w - 8;
		int cols = Math.max(2, (int) (inner / 150));
		float tw = (inner - (cols - 1) * 8) / cols, th = 62;
		List<Module> mine = chosen("favorites"), last = chosen("recent");
		last.removeAll(mine);
		float chips = (mine.isEmpty() ? 0 : 26) + (last.isEmpty() ? 0 : 26);
		float off = u.scroll(Ui.id("home", 0), x, y, w, h, 36 + chips + (WAYS.length + cols - 1) / cols * (th + 8));
		u.scissor(x, y, w, h);
		float cy = y - off;
		long on = Modules.all().stream().filter(Module::enabled).count();
		u.text(SdfFont.BOLD, T.t("%s of %s functions are on").formatted(on, Modules.all().size()), x, cy + 2, 11, Theme.TEXT);
		u.right(SdfFont.TEXT, T.t("Profile") + ": " + dev.fgf.core.Config.profile(), x + inner - 184, cy + 4, 8.6f, Theme.MUTED);
		if (u.button(Ui.id("home-link", 0), T.t("Link account"), "user", x + inner - 176, cy - 2, 98, 20, false)) net.minecraft.client.Minecraft.getInstance().setScreen(new dev.fgf.menu.LinkScreen(net.minecraft.client.Minecraft.getInstance().screen));
		if (u.button(Ui.id("home-discord", 0), "Discord", "link", x + inner - 72, cy - 2, 72, 20, false)) dev.fgf.social.Links.open(net.minecraft.client.Minecraft.getInstance().screen, dev.fgf.social.Links.DISCORD);
		u.text(SdfFont.TEXT, T.t("Everything the client can do, one click away."), x, cy + 17, 8.6f, Theme.MUTED);
		cy += 34;
		cy = chips(u, "Favourites", mine, x, cy, inner);
		cy = chips(u, "Used last", last, x, cy, inner);
		for (int i = 0; i < WAYS.length; i++) {
			Way a = WAYS[i];
			float cx = x + i % cols * (tw + 8), ty = cy + i / cols * (th + 8);
			if (ty > y + h || ty + th < y) continue;
			int id = Ui.id("home-way", i);
			boolean over = u.over(cx, ty, tw, th) && u.over(x, y, w, h);
			float hov = Anim.clamp01(u.follow(id, over || u.focused(id) ? 1 : 0, false));
			u.rect(cx, ty, tw, th, Theme.R_LARGE, Theme.wash(0x12));
			if (hov > 0.01f) {
				u.rect(cx, ty, tw, th, Theme.R_LARGE, Theme.alpha(Theme.accent, 0.14f * hov));
				u.ring(cx, ty, tw, th, Theme.R_LARGE, 0.8f, Theme.alpha(Theme.accent, 0.7f * hov));
			}
			Icons.draw(u, a.icon, cx + 9, ty + 8 - hov, 17, Theme.mix(Theme.accent, Theme.TEXT, 0.3f * hov));
			u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, T.t(a.name), 9.8f, tw - 16), cx + 9, ty + 30, 9.8f, Theme.TEXT);
			u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t(a.what), 7.6f, tw - 16), cx + 9, ty + 45, 7.6f, Theme.MUTED);
			if (u.width(SdfFont.TEXT, T.t(a.what), 7.6f) > tw - 16) u.tip(cx, ty, tw, th, T.t(a.what));
			if (u.hot(id, cx, ty, tw, th)) {
				u.click();
				a.go.run();
				break;
			}
		}
		u.endScissor();
	}

	private static List<Module> chosen(String list) {
		var out = new java.util.ArrayList<Module>();
		dev.fgf.core.Config.list(list).forEach(e -> {
			Module m = Modules.get(e.getAsString());
			if (m != null) out.add(m);
		});
		return out;
	}

	/** One row of names that lead straight to their settings. */
	private static float chips(Ui u, String head, List<Module> list, float x, float y, float w) {
		if (list.isEmpty()) return y;
		u.text(SdfFont.BOLD, T.t(head), x, y + 5, 8.6f, Theme.FAINT);
		float at = x + Math.max(62, u.width(SdfFont.BOLD, T.t(head), 8.6f) + 12);
		for (Module m : list) {
			float bw = u.width(SdfFont.TEXT, T.t(m.name), 8.7f) + 18;
			if (at + bw > x + w) break;
			if (u.button("home-" + head + m.id, T.t(m.name), at, y, bw, 19, false)) OverlayScreen.show(m);
			at += bw + 5;
		}
		return y + 26;
	}
}
