package dev.fgf.setup;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.fgf.core.Config;
import dev.fgf.core.T;
import dev.fgf.menu.Pictures;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** One Modrinth project inside the game: description, versions, pictures and links, loaded live from the official API. */
final class ProjectPage {
	private static final String[] TABS = {"Description", "Versions", "Pictures", "Links"};

	/** kind: h heading, p text, l list entry, i picture, r line. */
	record Block(char kind, String text) {
	}

	record Version(String id, String number, String type, String date, long downloads) {
	}

	final String id;
	final Modrinth.Kind kind;
	private JsonObject project;
	private List<Block> body = List.of();
	private float[] heights = {};
	private List<Version> versions;
	private String problem = "";
	private int tab;

	ProjectPage(String id, Modrinth.Kind kind, int tab) {
		this.id = id;
		this.kind = kind;
		this.tab = tab;
		Modrinth.POOL.execute(() -> {
			try {
				JsonObject p = Modrinth.project(id);
				var b = blocks(Config.string(p, "body", ""));
				var v = Modrinth.versions(id, kind);
				Minecraft.getInstance().execute(() -> {
					project = p;
					body = b;
					heights = new float[b.size()];
					versions = v;
				});
			} catch (Exception e) {
				Minecraft.getInstance().execute(() -> problem = e.getMessage() == null ? e.toString() : e.getMessage());
			}
		});
	}

	/** The few parts of Markdown that descriptions really use. Pictures count only from the file server of Modrinth. */
	static List<Block> blocks(String md) {
		var out = new ArrayList<Block>();
		String s = md.replace("\r", "").replaceAll("(?s)<!--.*?-->", "").replaceAll("(?i)<img[^>]*?src=[\"']([^\"']+)[\"'][^>]*>", "\n![]($1)\n").replaceAll("(?i)<br\\s*/?>|</p>|</h\\d>|</li>|</center>|</div>|</summary>", "\n\n")
				.replaceAll("(?i)<h[1-6][^>]*>", "\n# ").replaceAll("(?i)<li[^>]*>", "\n- ").replaceAll("<[^>\n]{1,300}>", "");
		var image = Pattern.compile("!\\[[^\\]]*\\]\\(\\s*([^)\\s]+)[^)]*\\)");
		StringBuilder para = new StringBuilder();
		boolean code = false;
		for (String line : (s + "\n\n").split("\n", -1)) {
			String t = line.strip();
			if (t.startsWith("```")) {
				code = !code;
				t = "";
			}
			var m = image.matcher(t);
			var pictures = new ArrayList<String>();
			while (m.find()) if (m.group(1).startsWith("https://cdn.modrinth.com/")) pictures.add(m.group(1));
			t = plain(image.matcher(t).replaceAll(""));
			boolean head = t.matches("#{1,6}\\s+.*"), item = t.matches("([-*+]|\\d+[.)])\\s+.*"), rule = t.matches("([-*_]\\s*){3,}"), table = t.startsWith("|");
			if (t.isEmpty() || head || item || rule || table || code || !pictures.isEmpty()) {
				if (!para.isEmpty()) out.add(new Block('p', para.toString()));
				para.setLength(0);
			}
			if (rule) out.add(new Block('r', ""));
			else if (head) out.add(new Block('h', t.replaceFirst("#{1,6}\\s+", "").replaceAll("\\s*#+$", "")));
			else if (item) out.add(new Block('l', t.replaceFirst("([-*+]|\\d+[.)])\\s+", "")));
			else if (table) {
				if (!t.matches("[|:\\-\\s]+")) out.add(new Block('p', t.replaceAll("^\\||\\|$", "").replaceAll("\\s*\\|\\s*", "   ").strip()));
			} else if (!t.isEmpty()) {
				if (code) out.add(new Block('p', t));
				else para.append(para.isEmpty() ? "" : " ").append(t);
			}
			for (String p : pictures) out.add(new Block('i', p));
			if (out.size() > 600) break;
		}
		return out;
	}

	private static String plain(String t) {
		return t.replaceAll("\\[!?\\[?([^\\]]*)\\]?\\]\\([^)]*\\)", "$1").replaceAll("\\[\\s*\\]\\([^)]*\\)", "").replaceAll("(\\*\\*|__|~~|`)", "").replaceAll("(?<![\\w*])[*_](\\S[^*_]*)[*_](?!\\w)", "$1").replaceAll("^>\\s?", "")
				.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").strip();
	}

	/** Returns false if the page was closed. */
	boolean draw(Ui u, float x, float y, float w, float h, ModsPage page) {
		if (u.iconButton("project-back", "back", x, y, 22, T.t("Back"), false)) return false;
		if (project == null) {
			u.text(SdfFont.TEXT, T.t(problem.isEmpty() ? "Loading" : problem), x + 34, y + 6, 10, Theme.MUTED);
			return true;
		}
		String title = Config.string(project, "title", ""), icon = Config.string(project, "raw_icon_url", "");
		var picture = icon.isEmpty() ? null : Pictures.get("modrinth/" + id, () -> Modrinth.icon(icon));
		if (picture != null) u.image(picture, x + 30, y, 40, 40, 4, 0xFFFFFFFF);
		else u.rect(x + 30, y, 40, 40, 4, Theme.wash(0x20));
		float bx = x + w - 124, tw = w - 80 - 134;
		u.text(SdfFont.WIDE, u.fit(SdfFont.WIDE, title, 14, tw), x + 80, y + 2, 14, Theme.TEXT);
		u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, Config.string(project, "description", ""), 8.6f, tw), x + 80, y + 21, 8.6f, Theme.MUTED);
		JsonElement lic = project.get("license");
		u.text(SdfFont.TEXT, String.format("%,d", project.get("downloads").getAsLong()) + " " + T.t("downloads") + "   " + (lic != null && lic.isJsonObject() ? Config.string(lic.getAsJsonObject(), "id", "") : ""), x + 80, y + 33, 7.8f, Theme.FAINT);
		Have have = Have.of(id, Config.string(project, "slug", ""), title, kind);
		if (versions != null && !versions.isEmpty()) {
			Version best = versions.stream().filter(v -> v.type.equals("release")).findFirst().orElse(versions.getFirst());
			act(u, "project-main", best, have, bx, y, 124, 21, page, true);
		}
		String slug = Config.string(project, "slug", id);
		if (slug.matches("[\\w!@$()`.+,\"\\-']{2,64}") && u.button("project-web", T.t("Open in browser"), bx, y + 24, 124, 18, false)) Util.getPlatform().openUri("https://modrinth.com/" + kind.type + "/" + java.net.URLEncoder.encode(slug, java.nio.charset.StandardCharsets.UTF_8));
		float tx = x;
		for (int i = 0; i < TABS.length; i++) {
			String t = T.t(TABS[i]);
			float bw = u.width(SdfFont.BOLD, t, 9.5f);
			boolean over = u.over(tx - 4, y + 50, bw + 8, 20);
			u.text(SdfFont.BOLD, t, tx, y + 54, 9.5f, i == tab ? Theme.TEXT : over ? Theme.MUTED : Theme.FAINT);
			if (i == tab) u.rect(tx, y + 68, bw, 2, 1, Theme.accent);
			if (u.hot(Ui.id("project-tab", i), tx - 4, y + 50, bw + 8, 20)) tab = i;
			tx += bw + 20;
		}
		float top = y + 78, area = h - 78;
		switch (tab) {
			case 0 -> description(u, x, top, w, area);
			case 1 -> versions(u, x, top, w, area, have, page);
			case 2 -> gallery(u, x, top, w, area);
			default -> links(u, x, top, w);
		}
		return true;
	}

	private void act(Ui u, String key, Version v, Have have, float x, float y, float w, float h, ModsPage page, boolean primary) {
		boolean busy = page.busy.contains(id), loaded = page.done.contains(v.id), same = have != null && (v.id.equals(have.versionId) || have.versionId == null && !have.version.isEmpty() && v.number.contains(have.version));
		String label = busy ? "Loading" : loaded ? "Apply on the mods page" : same ? "Installed" : have != null ? primary ? "Update" : "Change to this" : "Install";
		if (kind != Modrinth.Kind.MOD && loaded) label = "Loaded";
		if (u.button(key, T.t(label), x, y, w, h, primary && !same && !loaded) && !busy && !loaded && !same) page.get(id, Config.string(project, "title", ""), v.id, kind, have);
	}

	private void description(Ui u, float x, float y, float w, float h) {
		float all = 10;
		for (float f : heights) all += f == 0 ? 20 : f;
		float off = u.scroll(Ui.id("project-body", 0), x, y, w, h, all), at = y - off, tw = Math.min(w - 16, 620);
		u.scissor(x, y, w, h);
		for (int i = 0; i < body.size(); i++) {
			Block b = body.get(i);
			if (heights[i] > 0 && (at + heights[i] < y || at > y + h)) {
				at += heights[i];
				continue;
			}
			if (at > y + h) break;
			float used = switch (b.kind) {
				case 'h' -> 8 + u.wrap(SdfFont.BOLD, b.text, x, at + 8, 12.5f, tw, 16, Theme.TEXT) + 4;
				case 'l' -> {
					u.circle(x + 5, at + 6, 1.6f, Theme.accent);
					yield u.wrap(SdfFont.TEXT, b.text, x + 14, at, 9.2f, tw - 14, 13.5f, Theme.TEXT) + 3;
				}
				case 'i' -> image(u, b.text, x, at, tw, 260);
				case 'r' -> {
					u.rect(x, at + 6, tw, 1, 0, Theme.wash(0x28));
					yield 14;
				}
				default -> u.wrap(SdfFont.TEXT, b.text, x, at, 9.2f, tw, 13.5f, Theme.MUTED) + 7;
			};
			heights[i] = Math.max(1, used);
			at += used;
		}
		u.endScissor();
	}

	private static float image(Ui u, String url, float x, float y, float w, float max) {
		var t = Pictures.get("modrinth-image/" + url, () -> Modrinth.icon(url, 1000));
		if (t == null) return 1;
		float iw = t.getWidth(0) * 0.5f, ih = t.getHeight(0) * 0.5f, f = Math.min(1, Math.min(w / iw, max / ih));
		u.image(t, x, y, iw * f, ih * f, 3, 0xFFFFFFFF);
		return ih * f + 8;
	}

	private void versions(Ui u, float x, float y, float w, float h, Have have, ModsPage page) {
		if (versions == null || versions.isEmpty()) {
			u.text(SdfFont.TEXT, T.t("No version for") + " " + Modrinth.GAME, x, y + 4, 10, Theme.MUTED);
			return;
		}
		float off = u.scroll(Ui.id("project-versions", 0), x, y, w, h, versions.size() * 32);
		u.scissor(x, y, w, h);
		for (int i = 0; i < versions.size(); i++) {
			Version v = versions.get(i);
			float ry = y + i * 32 - off;
			if (ry < y - 32 || ry > y + h) continue;
			boolean mine = have != null && v.id.equals(have.versionId);
			u.rect(x, ry, w - 6, 28, Theme.R, mine ? Theme.alpha(Theme.accent, 0.22f) : Theme.wash(0x12));
			u.circle(x + 12, ry + 14, 3, v.type.equals("release") ? Theme.GOOD : v.type.equals("beta") ? Theme.WARN : Theme.BAD);
			u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, v.number, 9.5f, w - 260), x + 22, ry + 8, 9.5f, Theme.TEXT);
			u.right(SdfFont.TEXT, T.t(v.type.equals("release") ? "Stable" : v.type.equals("beta") ? "Beta" : "Alpha") + "   " + v.date, x + w - 122, ry + 9, 8.4f, Theme.FAINT);
			act(u, "project-v" + v.id, v, have, x + w - 112, ry + 4, 100, 20, page, false);
		}
		u.endScissor();
	}

	private void gallery(Ui u, float x, float y, float w, float h) {
		JsonArray g = project.has("gallery") && project.get("gallery").isJsonArray() ? project.getAsJsonArray("gallery") : new JsonArray();
		if (g.isEmpty()) u.text(SdfFont.TEXT, T.t("This project has no pictures"), x, y + 4, 10, Theme.MUTED);
		float cw = (w - 16) / 2, ch = cw * 9 / 16 + 18;
		float off = u.scroll(Ui.id("project-gallery", 0), x, y, w, h, (g.size() + 1) / 2 * ch);
		u.scissor(x, y, w, h);
		for (int i = 0; i < g.size(); i++) {
			JsonObject o = g.get(i).getAsJsonObject();
			float gx = x + i % 2 * (cw + 8), gy = y + i / 2 * ch - off;
			if (gy > y + h || gy + ch < y) continue;
			String url = Config.string(o, "raw_url", Config.string(o, "url", ""));
			var t = Pictures.get("modrinth-image/" + url, () -> Modrinth.icon(url, 1000));
			u.rect(gx, gy, cw, ch - 18, 3, Theme.wash(0x14));
			if (t != null) {
				float f = Math.min(cw / t.getWidth(0), (ch - 18) / t.getHeight(0)), iw = t.getWidth(0) * f, ih = t.getHeight(0) * f;
				u.image(t, gx + (cw - iw) / 2, gy + (ch - 18 - ih) / 2, iw, ih, 3, 0xFFFFFFFF);
			} else u.center(SdfFont.TEXT, T.t("Only visible in the browser"), gx + cw / 2, gy + ch / 2 - 14, 8.5f, Theme.FAINT); // WebP
			u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, Config.string(o, "title", ""), 8, cw), gx, gy + ch - 15, 8, Theme.MUTED);
		}
		u.endScissor();
	}

	private void links(Ui u, float x, float y, float w) {
		String[][] all = {{"source_url", "Source code"}, {"issues_url", "Report a problem"}, {"wiki_url", "Wiki"}, {"discord_url", "Discord"}};
		for (String[] l : all) {
			String url = Config.string(project, l[1].isEmpty() ? "" : l[0], "");
			if (!url.startsWith("https://")) continue;
			if (u.button("project-" + l[0], T.t(l[1]), x, y, 130, 21, false)) Util.getPlatform().openUri(url);
			u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, url, 8.6f, w - 146), x + 140, y + 6, 8.6f, Theme.FAINT); // the full address before anything opens
			y += 28;
		}
	}
}
