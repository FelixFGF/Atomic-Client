package dev.fgf.look;

import com.google.gson.JsonObject;
import dev.fgf.core.Config;
import dev.fgf.core.T;
import dev.fgf.menu.Figure;
import dev.fgf.ui.FgfScreen;
import dev.fgf.ui.Page;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Toasts;
import dev.fgf.ui.Ui;

import java.util.ArrayList;
import java.util.List;

/** Whole outfits under a name: skin, wings, cape, hat, back and pet together. One click puts everything on. */
public final class Looks implements Page {
	private static final int MOST = 40;
	private final StringBuilder name = new StringBuilder();
	private final List<Figure> figures = new ArrayList<>();
	private int sure = -1;
	private final StringBuilder renamed = new StringBuilder();
	private int renaming = -1;

	private static List<Wear.Part> parts() {
		return List.of(Wear.hat, Wear.wings, Wear.cape, Wear.back, Wear.pet, Wear.outfit);
	}

	@Override
	public String title() {
		return "My outfits";
	}

	@Override
	public String words() {
		return "outfit speichern profil skin flügel cape zusammen look save set";
	}

	@Override
	public void opened() {
		Skins.load();
		sure = -1;
	}

	/** What is worn now. Names instead of numbers, so new things in the lists change nothing. */
	static JsonObject now(String name) {
		JsonObject o = new JsonObject();
		o.addProperty("name", name);
		for (Wear.Part p : parts()) {
			JsonObject t = new JsonObject();
			t.addProperty("on", p.enabled());
			t.addProperty("kind", p.kind.options[p.kind.v]);
			if (p.size != null) t.addProperty("size", p.size.v);
			o.add(p.id, t);
		}
		if (!Skins.worn().isEmpty()) {
			o.addProperty("skin", Skins.worn());
			o.addProperty("slim", Config.global.has("skin_slim") && Config.global.get("skin_slim").getAsBoolean());
		}
		return o;
	}

	private static int kind(Wear.Part p, JsonObject o) {
		return o.get(p.id) instanceof JsonObject t ? List.of(p.kind.options).indexOf(Config.string(t, "kind", "")) : -1;
	}

	private static boolean on(Wear.Part p, JsonObject o) {
		return o.get(p.id) instanceof JsonObject t && t.has("on") && t.get("on").getAsBoolean() && kind(p, o) >= 0;
	}

	static void apply(JsonObject o) {
		for (Wear.Part p : parts()) {
			if (!(o.get(p.id) instanceof JsonObject t)) continue;
			int k = kind(p, o);
			if (k >= 0) p.kind.v = k;
			if (p.size != null && t.has("size")) p.size.set(t.get("size").getAsDouble());
			p.setEnabled(on(p, o));
		}
		Config.save();
	}

	private static Skins.Item skin(JsonObject o) {
		String id = Config.string(o, "skin", "");
		return Skins.items.stream().filter(i -> i.id().equals(id)).findFirst().orElse(null);
	}

	private static boolean slim(JsonObject o) {
		return o.has("slim") && o.get("slim").getAsBoolean();
	}

	private static Outfit preview(JsonObject o, Outfit before) {
		Outfit f = Outfit.decode(Wear.own.encode(), before);
		f.emote = "";
		f.hat = on(Wear.hat, o) ? kind(Wear.hat, o) + 1 : 0;
		f.wings = on(Wear.wings, o) ? kind(Wear.wings, o) + 1 : 0;
		f.cape = on(Wear.cape, o) ? kind(Wear.cape, o) + 1 : 0;
		f.back = on(Wear.back, o) ? kind(Wear.back, o) + 1 : 0;
		f.outfit = on(Wear.outfit, o) ? kind(Wear.outfit, o) + 1 : 0;
		f.pet = 0;
		return f;
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		var all = Config.list("outfits");
		boolean enter = u.line(Ui.id("look-name", 0), name, T.t("Name of the outfit"), x, y, 220, 24);
		String n = name.toString().strip();
		boolean ok = !n.isEmpty() && n.length() <= 30 && all.size() < MOST;
		if ((u.button("look-save", T.t("Save what I wear now"), x + 228, y, 150, 24, ok) || enter) && ok) {
			for (int i = all.size() - 1; i >= 0; i--) if (Config.string(all.get(i).getAsJsonObject(), "name", "").equalsIgnoreCase(n)) all.remove(i);
			all.add(now(n));
			name.setLength(0);
			u.blur();
			Config.save();
			Toasts.good(T.t("Outfit saved") + ": " + n);
		}
		u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t("Skin, wings, cape, hat, back and pet together."), 9, w - 396), x + 390, y + 8, 9, Theme.MUTED);
		float top = y + 34, area = h - 34;
		if (all.isEmpty()) {
			u.wrap(SdfFont.TEXT, T.t("Nothing saved yet. Choose a skin and things in the wardrobe, then save them here under a name."), x, top + 8, 10, w, 14, Theme.MUTED);
			return;
		}
		int cols = Math.max(2, (int) (w / 150));
		float cw = (w - 8 - (cols - 1) * 8) / cols, ch = 206, off = u.scroll(Ui.id("looks", 0), x, top, w, area, (all.size() + cols - 1) / cols * (ch + 8));
		while (figures.size() < all.size()) figures.add(new Figure());
		u.scissor(x, top, w, area);
		for (int i = 0; i < all.size(); i++) {
			float cx = x + i % cols * (cw + 8), cy = top + i / cols * (ch + 8) - off;
			if (cy > top + area || cy + ch < top) continue;
			JsonObject o = all.get(i).getAsJsonObject();
			String name = Config.string(o, "name", "");
			var skin = skin(o);
			boolean over = u.over(cx, cy, cw, ch) && u.over(x, top, w, area);
			u.rect(cx, cy, cw, ch, Theme.R, Theme.wash(over ? 0x1C : 0x10));
			u.ring(cx, cy, cw, ch, Theme.R, 0.7f, over ? Theme.accent : Theme.LINE);
			if (cy > top - 20 && cy + ch - 40 < top + area) { // a figure is not cut at the edge of the list
				Figure f = figures.get(i);
				f.wear = preview(o, f.wear);
				f.look = skin == null ? null : skin.skin(slim(o));
				f.draw(u.g, cx, cy + 14, cw, ch - 66, FgfScreen.unit, u.mx, u.my, u.dt);
			}
			if (renaming == i) {
				if (u.line(Ui.id("look-rename", 0), renamed, T.t("Name"), cx + 6, cy + ch - 50, cw - 52, 18) || u.iconButton("look-ren-ok", "pen", cx + cw - 44, cy + ch - 50, 18, T.t("Save name"), true)) {
					String to = renamed.toString().strip();
					boolean taken = false;
					for (int j = 0; j < all.size(); j++) taken |= j != i && Config.string(all.get(j).getAsJsonObject(), "name", "").equalsIgnoreCase(to);
					if (taken) Toasts.bad(T.t("This name is already taken."));
					else if (!to.isEmpty() && to.length() <= 30) {
						o.addProperty("name", to);
						Config.save();
					}
					renaming = -1;
					u.blur();
				}
			} else {
				u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, name, 10, cw - 54), cx + 10, cy + ch - 46, 10, Theme.TEXT);
				if (u.iconButton("look-ren" + i, "pen", cx + cw - 46, cy + ch - 50, 18, T.t("Rename"), false)) {
					renaming = i;
					renamed.setLength(0);
					renamed.append(name);
				}
			}
			if (u.iconButton("look-del" + i, "trash", cx + cw - 26, cy + ch - 50, 18, T.t(sure == i ? "Click again to delete" : "Delete"), sure == i)) {
				if (sure == i) {
					all.remove(i);
					Config.save();
					renaming = -1;
					sure = -1;
					break;
				}
				sure = i;
			}
			boolean sends = skin != null && !(Skins.worn().equals(skin.id()));
			if (u.button("look-wear" + i, T.t(Skins.busy() ? "Sending" : "Put on"), cx + 8, cy + ch - 28, cw - 16, 21, true) && !Skins.busy()) {
				apply(o);
				if (sends) Skins.wear(skin, slim(o));
				else Toasts.good(T.t("Outfit is on") + ": " + name);
			}
			if (sends && over) u.tip(cx + 8, cy + ch - 28, cw - 16, 21, T.t("The click also sends this skin to Mojang."));
		}
		u.endScissor();
	}
}
