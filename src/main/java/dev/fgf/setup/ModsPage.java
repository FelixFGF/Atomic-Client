package dev.fgf.setup;

import com.google.gson.JsonObject;
import dev.fgf.core.Config;
import dev.fgf.core.Permission;
import dev.fgf.core.T;
import dev.fgf.menu.Pictures;
import dev.fgf.ui.Icons;
import dev.fgf.ui.Page;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Toasts;
import dev.fgf.ui.Ui;
import net.minecraft.client.Minecraft;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Search and install from Modrinth, and what is installed. */
public final class ModsPage implements Page {
	private static final String[] TABS = {"Mods", "Resource packs", "Shaders", "Installed", "Loaded by Atomic"};
	private final StringBuilder query = new StringBuilder();
	private List<Modrinth.Hit> hits = List.of();
	/** Projects that are loading, and projects and versions that were loaded since the start. */
	final Set<String> busy = new HashSet<>(), done = new HashSet<>();
	private ProjectPage open;
	private String checking = "";
	private String asked, problem = "";
	private static int tab;
	private float wait;

	@Override
	public String title() {
		return "Mods";
	}

	@Override
	public String words() {
		return "modrinth mod update install version";
	}

	// where the player last was, so that a restart of the game comes back there
	private static float scrolled, scrollBack = -1;
	private static String words = "", wordsBack;
	private boolean loading, more;

	static String where() {
		return tab + "|" + scrolled + "|" + words.replace('|', ' ').replace('"', ' ');
	}

	static void restore(String t, String s, String q) {
		try {
			tab = Math.clamp(Integer.parseInt(t), 0, 4);
			scrollBack = Float.parseFloat(s);
			wordsBack = q;
		} catch (NumberFormatException e) {
			tab = 0;
		}
	}

	static void showInstalled() {
		tab = 3;
	}

	@Override
	public void opened() {
		asked = null;
		Modrinth.POOL.execute(() -> {
			Have.scan();
			if (known()) check();
		});
	}

	/** The player agreed once that fingerprints of the installed files are compared. */
	private static boolean known() {
		return Permission.MODRINTH.granted() && Config.global.has("mods_check");
	}

	private void check() {
		checking = "Comparing with Modrinth";
		try {
			Have.check();
			checking = "";
		} catch (Exception e) {
			checking = "Modrinth did not answer: " + e.getMessage();
		}
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		if (open != null) {
			if (!open.draw(u, x, y, w, h, this)) open = null;
			return;
		}
		int pick = u.choice(Ui.id("mods-tab", 0), TABS, tab, x, y, Math.min(w, 150));
		if (pick >= 0) {
			tab = pick;
			asked = null;
			hits = List.of();
		}
		int changes = Swap.changes();
		if (changes > 0) {
			h -= 40;
			u.rect(x, y + h + 6, w - 6, 34, Theme.R, Theme.wash(0x22));
			u.text(SdfFont.BOLD, T.t(changes == 1 ? "1 change is waiting" : "%s changes are waiting").formatted(changes), x + 12, y + h + 11, 10, Theme.TEXT);
			u.text(SdfFont.TEXT, T.t("Takes as long as a start of the game. You come back to this place."), x + 12, y + h + 25, 8.2f, Theme.MUTED);
			if (u.button("mods-apply", T.t(Swap.handed ? "One moment" : "Apply now"), x + w - 122, y + h + 12, 106, 22, true)) Again.start();
		}
		if (tab == 3) {
			installed(u, x, y + 30, w, h - 30);
			return;
		}
		if (tab == 4) {
			loaded(u, x, y + 30, w, h - 30);
			return;
		}
		if (!Permission.MODRINTH.granted()) {
			u.wrap(SdfFont.TEXT, T.t(Permission.MODRINTH.what) + " " + T.t(Permission.MODRINTH.where), x, y + 34, 10, w - 40, 15, Theme.MUTED);
			if (u.button("mods-allow", T.t("Allow"), x, y + 74, 110, 26, true)) Permission.MODRINTH.set(true);
			return;
		}
		Modrinth.Kind kind = Modrinth.Kind.values()[tab];
		if (wordsBack != null) {
			query.setLength(0);
			query.append(wordsBack);
			wordsBack = null;
		}
		words = query.toString();
		boolean enter = u.line(Ui.id("mods-search", 0), query, T.t("Search on Modrinth"), x + 160, y - 1, w - 166, 21);
		String key = tab + "/" + query;
		if (!key.equals(asked)) {
			wait += u.dt;
			if (wait > 0.45f || enter || asked == null) {
				asked = key;
				wait = 0;
				String q = query.toString().strip();
				Modrinth.POOL.execute(() -> {
					try {
						var r = Modrinth.search(q, kind, 0);
						Minecraft.getInstance().execute(() -> {
							if (!key.equals(asked)) return;
							hits = r;
							more = r.size() == Modrinth.PAGE;
							loading = false;
							problem = r.isEmpty() ? "Nothing found for 1.21.11" : "";
						});
					} catch (Exception e) {
						Minecraft.getInstance().execute(() -> problem = "Modrinth did not answer: " + e.getMessage());
					}
				});
			}
		}
		float top = y + 30, area = h - 30;
		if (hits.isEmpty()) u.text(SdfFont.TEXT, T.t(problem.isEmpty() ? "Searching" : problem), x, top + 6, 10, Theme.MUTED);
		float off = u.scroll(Ui.id("mods-list", tab), x, top, w, area, hits.size() * 52);
		if (scrollBack >= 0 && !hits.isEmpty()) { // the list is loaded page by page until the old place is reached again
			var spring = u.spring(Ui.id("mods-list", tab), 0, false);
			spring.target = scrollBack;
			if (scrollBack <= hits.size() * 52 - area || !more) {
				spring.snap(scrollBack);
				scrollBack = -1;
			}
		}
		scrolled = scrollBack >= 0 ? scrollBack : off;
		// near the end the next page follows
		if (more && !loading && !hits.isEmpty() && (off > hits.size() * 52 - area - 160 || scrollBack >= 0)) {
			loading = true;
			String q = query.toString().strip();
			int from = hits.size();
			Modrinth.POOL.execute(() -> {
				List<Modrinth.Hit> r;
				try {
					r = Modrinth.search(q, kind, from);
				} catch (Exception e) {
					r = List.of();
				}
				var next = r;
				Minecraft.getInstance().execute(() -> {
					if (!key.equals(asked)) return;
					var all = new java.util.ArrayList<>(hits);
					all.addAll(next);
					hits = all;
					more = next.size() == Modrinth.PAGE;
					loading = false;
				});
			});
		}
		u.scissor(x, top, w, area);
		for (int i = 0; i < hits.size(); i++) {
			var m = hits.get(i);
			float ry = top + i * 52 - off;
			if (ry < top - 52 || ry > top + area) continue;
			boolean over = u.over(x, ry, w - 6, 47) && u.over(x, top, w, area);
			u.rect(x, ry, w - 6, 47, Theme.R, Theme.wash(over ? 0x22 : 0x12));
			var icon = m.icon().isEmpty() ? null : Pictures.get("modrinth/" + m.id(), () -> Modrinth.icon(m.icon()));
			if (icon != null) u.image(icon, x + 6, ry + 6, 35, 35, 4, 0xFFFFFFFF);
			else {
				u.rect(x + 6, ry + 6, 35, 35, 4, Theme.wash(0x20));
				u.center(SdfFont.WIDE, m.title().isEmpty() ? "?" : m.title().substring(0, 1), x + 23.5f, ry + 13, 17, Theme.MUTED); // most icons are WebP, the game reads only PNG
			}
			u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, m.title(), 10.5f, w - 260), x + 51, ry + 7, 10.5f, Theme.TEXT);
			u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, m.desc(), 8.6f, w - 160), x + 51, ry + 25, 8.6f, Theme.MUTED);
			u.right(SdfFont.TEXT, String.format("%,d", m.downloads()), x + w - 98, ry + 8, 8.4f, Theme.FAINT);
			Have have = Have.of(m.id(), m.slug(), m.title(), kind);
			boolean got = done.contains(m.id()), b = busy.contains(m.id());
			if (have != null && !got && !b) {
				u.right(SdfFont.BOLD, T.t("Installed"), x + w - 16, ry + 12, 9, Theme.GOOD);
				u.right(SdfFont.TEXT, have.newest != null ? T.t("New") + ": " + u.fit(SdfFont.TEXT, have.newest, 8, 70) : u.fit(SdfFont.TEXT, have.version, 8, 90), x + w - 16, ry + 26, 8, have.newest != null ? Theme.WARN : Theme.FAINT);
			} else if (u.button("mod-get" + m.id(), T.t(got ? "Loaded" : b ? "Loading" : "Install"), x + w - 88, ry + 13, 74, 21, !got && !b)) {
				if (!got && !b) get(m.id(), m.title(), null, kind, null);
			}
			if (u.clicked && over && !(have == null && u.over(x + w - 88, ry + 13, 74, 21))) open = new ProjectPage(m.id(), kind, 0);
		}
		u.endScissor();
	}

	/** version null = newest. have = the installed one that is replaced. */
	void get(String id, String title, String version, Modrinth.Kind kind, Have have) {
		if (have != null && have.file == null) {
			Toasts.bad(T.t("This mod is not a file in the mods folder"));
			return;
		}
		busy.add(id);
		Modrinth.POOL.execute(() -> {
			String bad = null;
			List<String> files = List.of();
			try {
				files = Modrinth.install(id, version, kind, have == null ? null : have.file);
			} catch (Exception e) {
				bad = e.getMessage();
			}
			String b = bad;
			int n = files.size();
			Minecraft.getInstance().execute(() -> {
				busy.remove(id);
				if (b != null) Toasts.bad(b);
				else {
					done.add(id);
					if (version != null) done.add(version);
					if (kind != Modrinth.Kind.MOD) opened();
					Config.save();
					Toasts.good(title + ": " + (kind == Modrinth.Kind.MOD ? n + " " + T.t("files loaded, click Apply now") : T.t("loaded, turn it on under Packs")));
				}
			});
		});
	}

	private void installed(Ui u, float x, float y, float w, float h) {
		var all = Have.all;
		long newer = all.stream().filter(a -> a.newest != null).count();
		if (!known()) {
			u.wrap(SdfFont.TEXT, T.t("Modrinth can tell which versions exist for your mods. For this only the fingerprints of the files are sent, no names."), x, y, 8.8f, w - 170, 12.5f, Theme.MUTED);
			if (u.button("mods-check", T.t("Check my mods"), x + w - 156, y + 2, 150, 21, true)) {
				Permission.MODRINTH.set(true);
				Config.global.addProperty("mods_check", true);
				Config.save();
				Modrinth.POOL.execute(this::check);
			}
		} else {
			u.text(SdfFont.TEXT, checking.isEmpty() ? all.size() + " " + T.t("installed") + (newer > 0 ? ", " + newer + " " + T.t("can be updated") : "") : T.t(checking), x, y + 6, 9.5f, Theme.MUTED);
			if (u.iconButton("mods-again", "refresh", x + w - 30, y, 22, T.t("Check again"), false)) Modrinth.POOL.execute(this::check);
		}
		y += 32;
		if (u.button("mods-jar", T.t("Add a .jar file"), x, y - 4, 130, 21, true)) OwnJar.pick();
		y += 24;
		h -= 56;
		float off = u.scroll(Ui.id("mods-in", 0), x, y, w, h, all.size() * 38);
		u.scissor(x, y, w, h);
		for (int i = 0; i < all.size(); i++) {
			Have m = all.get(i);
			float ry = y + i * 38 - off;
			if (ry < y - 38 || ry > y + h) continue;
			boolean over = u.over(x, ry, w - 6, 34) && u.over(x, y, w, h), more = m.newest != null && !done.contains(m.newestId);
			u.rect(x, ry, w - 6, 34, Theme.R, Theme.wash(over && m.project != null ? 0x22 : 0x12));
			u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, m.name, 10, w - 260), x + 9, ry + 5, 10, Theme.TEXT);
			u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t(m.desc), 8.2f, w - 260), x + 9, ry + 19, 8.2f, Theme.MUTED);
			u.right(SdfFont.TEXT, u.fit(SdfFont.TEXT, m.version, 8.5f, 80), x + w - 226, ry + 12, 8.5f, Theme.FAINT);
			boolean own = m.file != null && !m.mod.equals("fabric-api");
			if (own) {
				boolean on = Swap.waiting(m.file) == m.off;
				if (u.toggle(Ui.id("mod-on" + m.file.getFileName(), 0), on, x + w - 44, ry + 10)) {
					Swap.toggle(m.file);
					Modrinth.POOL.execute(Have::scan);
				}
			}
			boolean waits = m.file != null && Swap.waiting(m.file) || m.newestId != null && done.contains(m.newestId);
			if (waits) u.right(SdfFont.TEXT, T.t("Waits"), x + w - 134, ry + 12, 8.5f, Theme.WARN);
			else if (m.project != null && u.button("mod-more" + m.project, more ? T.t("Update") : T.t("Versions"), x + w - 218, ry + 7, 80, 20, more)) {
				if (more) get(m.project, m.name, m.newestId, m.kind, m);
				else open = new ProjectPage(m.project, m.kind, 1);
			}
			// two clicks: the first one asks. The file is moved to .atomic-old, not deleted
			if (own && !waits && u.button("mod-gone" + m.file.getFileName(), T.t(m.file.equals(sure) ? "Sure?" : "Uninstall"), x + w - 130, ry + 7, 72, 20, m.file.equals(sure))) {
				if (m.file.equals(sure)) {
					Swap.away(m.file);
					Modrinth.POOL.execute(Have::scan);
					sure = null;
				} else sure = m.file;
			}
			if (u.clicked && over && m.project != null && !u.over(x + w - 218, ry + 7, 218, 20)) open = new ProjectPage(m.project, m.kind, 0);
		}
		u.endScissor();
	}

	private java.nio.file.Path sure;

	private void loaded(Ui u, float x, float y, float w, float h) {
		var list = Config.list("downloads");
		if (list.isEmpty()) u.text(SdfFont.TEXT, T.t("Files you load here can be removed again on this page."), x, y + 6, 10, Theme.MUTED);
		float off = u.scroll(Ui.id("mods-own", 0), x, y, w, h, list.size() * 30);
		u.scissor(x, y, w, h);
		for (int i = 0; i < list.size(); i++) {
			JsonObject o = list.get(i).getAsJsonObject();
			float ry = y + i * 30 - off;
			u.rect(x, ry, w - 6, 26, Theme.R, Theme.wash(0x12));
			u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, Config.string(o, "file", ""), 9.5f, w - 200), x + 10, ry + 7, 9.5f, Theme.TEXT);
			u.right(SdfFont.TEXT, Config.string(o, "folder", ""), x + w - 90, ry + 8, 8.4f, Theme.FAINT);
			if (u.button("mod-remove" + i, T.t("Remove"), x + w - 80, ry + 3, 66, 20, false)) {
				String bad = Modrinth.remove(o);
				if (bad != null) Toasts.bad(T.t(bad));
				break;
			}
		}
		u.endScissor();
	}
}
