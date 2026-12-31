package dev.fgf.setup;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.platform.InputConstants;
import dev.fgf.core.Config;
import dev.fgf.core.Module;
import dev.fgf.core.Modules;
import dev.fgf.core.Permission;
import dev.fgf.core.T;
import dev.fgf.perf.FrameStats;
import dev.fgf.ui.Page;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Toasts;
import dev.fgf.ui.Ui;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.repository.Pack;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/** The smaller pages of the settings window. */
public final class Pages {
	private Pages() {
	}

	/** Resource packs and shader packs. */
	public static final class Packs implements Page {
		@Override
		public String title() {
			return "Packs";
		}

		@Override
		public void opened() {
			Minecraft.getInstance().getResourcePackRepository().reload();
		}

		@Override
		public void draw(Ui u, float x, float y, float w, float h) {
			var mc = Minecraft.getInstance();
			var repo = mc.getResourcePackRepository();
			float half = w / 2 - 10;
			u.text(SdfFont.BOLD, T.t("Resource packs"), x, y, 11, Theme.TEXT);
			List<Pack> packs = new ArrayList<>(repo.getAvailablePacks());
			packs.removeIf(p -> p.isRequired() || p.isFixedPosition());
			float off = u.scroll(Ui.id("packs", 0), x, y + 20, half, h - 20, packs.size() * 30);
			u.scissor(x, y + 20, half, h - 20);
			for (int i = 0; i < packs.size(); i++) {
				Pack p = packs.get(i);
				float ry = y + 20 + i * 30 - off;
				boolean on = repo.getSelectedPacks().contains(p);
				u.rect(x, ry, half - 6, 26, Theme.R, Theme.wash(0x12));
				u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, p.getTitle().getString(), 9.5f, half - 60), x + 9, ry + 7, 9.5f, on ? Theme.TEXT : Theme.MUTED);
				if (u.toggle(Ui.id("pack" + p.getId(), 0), on, x + half - 40, ry + 6)) pack(p.getId(), !on);
			}
			u.endScissor();
			float sx = x + half + 20;
			u.text(SdfFont.BOLD, T.t("Shader packs"), sx, y, 11, Theme.TEXT);
			if (!Shaders.available()) {
				u.wrap(SdfFont.TEXT, T.t("Shader packs need the mod Iris. You find it on the page Mods."), sx, y + 22, 9.5f, half, 14, Theme.MUTED);
				return;
			}
			String now = Shaders.current();
			List<String> all = Shaders.packs();
			if (all.isEmpty()) u.wrap(SdfFont.TEXT, T.t("No shader pack yet. Search one on the page Mods."), sx, y + 22, 9.5f, half, 14, Theme.MUTED);
			for (int i = 0; i < all.size(); i++) {
				float ry = y + 20 + i * 30;
				boolean on = all.get(i).equals(now);
				u.rect(sx, ry, half - 6, 26, Theme.R, Theme.wash(0x12));
				u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, all.get(i), 9.5f, half - 60), sx + 9, ry + 7, 9.5f, on ? Theme.TEXT : Theme.MUTED);
				if (u.toggle(Ui.id("shader" + all.get(i), 0), on, sx + half - 40, ry + 6)) {
					String bad = Shaders.use(on ? "" : all.get(i));
					if (bad != null) Toasts.bad(T.t(bad));
				}
			}
		}
	}

	/** Same steps as the vanilla pack screen. */
	public static boolean pack(String id, boolean on) {
		var mc = Minecraft.getInstance();
		var repo = mc.getResourcePackRepository();
		boolean ok = on ? repo.addPack(id) : repo.removePack(id);
		if (ok) mc.options.updateResourcePacks(repo);
		return ok;
	}

	/** All keys of the game, grouped, with a search and a mark for double use. */
	public static final class Keys implements Page {
		private final StringBuilder search = new StringBuilder();

		@Override
		public String title() {
			return "Keys";
		}

		@Override
		public void draw(Ui u, float x, float y, float w, float h) {
			var o = Minecraft.getInstance().options;
			u.field(Ui.id("keys-search", 0), search, T.t("Search a key or action"), x, y, 220, 21, false);
			u.text(SdfFont.TEXT, T.t("Click a field and press a key. Escape clears it."), x + 234, y + 6, 8.8f, Theme.FAINT);
			String q = search.toString().toLowerCase(Locale.ROOT).strip();
			KeyMapping[] all = o.keyMappings.clone();
			Arrays.sort(all);
			List<KeyMapping> list = new ArrayList<>();
			for (KeyMapping k : all) if (q.isEmpty() || (T.vanilla(k.getName()) + " " + k.getTranslatedKeyMessage().getString()).toLowerCase(Locale.ROOT).contains(q)) list.add(k);
			float content = 0;
			KeyMapping.Category last = null;
			for (KeyMapping k : list) {
				content += k.getCategory().equals(last) ? 25 : 49;
				last = k.getCategory();
			}
			float top = y + 30, area = h - 30, ry = top - u.scroll(Ui.id("keys", 0), x, top, w, area, content);
			u.scissor(x, top, w, area);
			last = null;
			for (KeyMapping k : list) {
				if (!k.getCategory().equals(last)) {
					last = k.getCategory();
					u.text(SdfFont.BOLD, last.label().getString(), x, ry + 8, 9, Theme.FAINT);
					ry += 24;
				}
				if (ry > top - 25 && ry < top + area) {
					boolean twice = false;
					if (!k.isUnbound()) for (KeyMapping other : all) if (other != k && other.same(k)) twice = true;
					u.text(SdfFont.TEXT, T.vanilla(k.getName()), x + 6, ry + 5, 9.5f, Theme.TEXT);
					if (twice) u.right(SdfFont.TEXT, T.t("used twice"), x + w - 160, ry + 6, 8.3f, Theme.WARN);
					int got = u.keyField(Ui.id("key" + k.getName(), 0), k.getTranslatedKeyMessage().getString(), x + w - 150, ry + 2, 110);
					if (got != Integer.MIN_VALUE) bind(k, got < 0 ? InputConstants.UNKNOWN : InputConstants.Type.KEYSYM.getOrCreate(got));
					if (!k.isDefault() && u.iconButton("key-reset" + k.getName(), "undo", x + w - 34, ry + 2, 18, T.t("Reset"), false)) bind(k, k.getDefaultKey());
				}
				ry += 25;
			}
			u.endScissor();
		}
	}

	public static void bind(KeyMapping k, InputConstants.Key key) {
		k.setKey(key);
		KeyMapping.resetMapping();
		Minecraft.getInstance().options.save();
	}

	public static final class Profiles implements Page {
		private final StringBuilder name = new StringBuilder(), code = new StringBuilder();
		private String ask = "", hint = "", renaming = "";
		private final StringBuilder renamed = new StringBuilder();

		@Override
		public String title() {
			return "Presets and profiles";
		}

		/** The pen puts the name into a field in the row itself. */
		private void rename(Ui u, String p) {
			renaming = p;
			renamed.setLength(0);
			renamed.append(p);
		}

		private void renameDone() {
			String to = renamed.toString().strip();
			if (!to.isEmpty() && !to.equals(renaming) && !Config.renameProfile(renaming, to)) Toasts.bad(T.t("This name is already taken."));
			renaming = "";
		}

		@Override
		public String words() {
			return "preset pvp fps pretty schön minimal voreinstellung profile share code teilen";
		}

		@Override
		public void draw(Ui u, float x, float y, float w, float h) {
			u.text(SdfFont.BOLD, T.t("Preset"), x, y, 11, Theme.TEXT);
			u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t(hint), 8.8f, w - 90), x + 62, y + 2, 8.8f, Theme.MUTED);
			float cw = (w - 6 - 3 * 8) / 4;
			String over = "One click switches all modules to this style. Undo brings everything back.";
			for (int i = 0; i < 4; i++) { // 4 = own, nothing to switch
				var p = Presets.ALL[i];
				float cx = x + i * (cw + 8);
				if (u.over(cx, y + 18, cw, 30)) over = p.desc();
				if (u.button(Ui.id("preset-now", i), T.t(p.name()), p.icon(), cx, y + 18, cw, 30, Presets.current() == i)) {
					Presets.undo();
					Presets.apply(i);
					Config.save();
					Toasts.good(T.t("Preset") + ": " + T.t(p.name()));
				}
			}
			hint = over;
			u.center(SdfFont.BOLD, T.t("Recommended"), x + Presets.PRETTY * (cw + 8) + cw / 2, y + 51, 8, Theme.accent);
			if (Presets.canBack() && u.button("preset-back", T.t("Undo"), x + w - 76, y - 5, 70, 19, false)) {
				Presets.back();
				Config.save();
			}
			y += 64;
			u.text(SdfFont.BOLD, T.t("Profiles"), x, y, 11, Theme.TEXT);
			y += 18;
			u.wrap(SdfFont.TEXT, T.t("A profile keeps every switch and value. A new one starts as a copy of the current one."), x, y, 9.2f, w, 13, Theme.MUTED);
			boolean enter = u.line(Ui.id("profile-name", 0), name, T.t("Name of the new profile"), x, y + 24, 220, 22);
			if ((u.button("profile-new", T.t("Create"), x + 228, y + 24, 80, 22, true) || enter) && !name.toString().isBlank()) {
				Config.useProfile(name.toString());
				name.setLength(0);
			}
			float ry = y + 58;
			for (String p : Config.profiles()) {
				boolean on = p.equals(Config.profile());
				u.rect(x, ry, w - 6, 30, Theme.R, Theme.wash(on ? 0x26 : 0x12));
				if (p.equals(renaming)) {
					boolean done = u.line(Ui.id("profile-rename", 0), renamed, T.t("Name"), x + 8, ry + 4, 220, 22);
					if (u.button("profile-ren-ok", T.t("Save name"), x + 234, ry + 4, 90, 22, true) || done) renameDone();
					if (u.button("profile-ren-no", T.t("Cancel"), x + 328, ry + 4, 74, 22, false)) renaming = "";
					ry += 34;
					continue;
				}
				u.text(on ? SdfFont.BOLD : SdfFont.TEXT, p, x + 12, ry + 9, 10.5f, Theme.TEXT);
				if (on) {
					u.right(SdfFont.TEXT, T.t("Active"), x + w - 24, ry + 10, 9, Theme.accent);
					if (u.iconButton("profile-ren" + p, "pen", x + w - 166, ry + 5, 20, T.t("Rename"), false)) rename(u, p);
					if (u.iconButton("profile-dup" + p, "plus", x + w - 142, ry + 5, 20, T.t("Duplicate"), false)) Toasts.good(Config.copyProfile(p));
				}
				else if (ask.equals(p)) {
					if (u.button("profile-del-yes" + p, T.t("Delete"), x + w - 90, ry + 4, 74, 22, true)) Config.deleteProfile(p);
					if (u.button("profile-del-no" + p, T.t("Keep"), x + w - 170, ry + 4, 74, 22, false)) ask = "";
				} else {
					if (u.button("profile-use" + p, T.t("Use"), x + w - 90, ry + 4, 74, 22, false)) Config.useProfile(p);
					if (u.iconButton("profile-ren" + p, "pen", x + w - 166, ry + 5, 20, T.t("Rename"), false)) rename(u, p);
					if (u.iconButton("profile-dup" + p, "plus", x + w - 142, ry + 5, 20, T.t("Duplicate"), false)) Toasts.good(Config.copyProfile(p));
					if (u.iconButton("profile-del" + p, "trash", x + w - 118, ry + 5, 20, T.t("Delete"), false)) ask = p;
				}
				ry += 34;
			}
			ry += 12;
			u.text(SdfFont.BOLD, T.t("Share"), x, ry, 11, Theme.TEXT);
			u.text(SdfFont.TEXT, T.t("Copy the code, send it in any chat. Your friend copies it and presses the second button."), x + 50, ry + 2, 8.8f, Theme.MUTED);
			if (u.button("profile-copy", T.t("Copy the code of this profile"), x, ry + 20, 190, 23, false)) {
				Minecraft.getInstance().keyboardHandler.setClipboard(encode(Config.changes()));
				Toasts.good(T.t("Copied"));
			}
			if (u.button("profile-paste", T.t("Use the code from the clipboard"), x + 200, ry + 20, 200, 23, false)) {
				JsonObject o = decode(Minecraft.getInstance().keyboardHandler.getClipboard());
				if (o == null) Toasts.bad(T.t("The clipboard holds no complete profile code. Copy the whole code again."));
				else {
					Config.useProfile("Shared " + (Config.profiles().size() + 1));
					Config.apply(o);
					Config.save();
					Toasts.good(Config.profile());
				}
			}
		}
	}

	/** Without addresses and file names, in both directions: a code must not tell or change where data goes. */
	private static JsonObject shared(JsonObject o) {
		JsonObject out = o.deepCopy();
		for (String id : new String[]{"relay", "discord", "picture_upload", "own_model"}) out.remove(id);
		return out;
	}

	/** Module values only: no permissions, keys, servers or names of the user. */
	public static String encode(JsonObject o) {
		var out = new ByteArrayOutputStream();
		var best = new java.util.zip.Deflater(9);
		try (var z = new DeflaterOutputStream(out, best)) {
			z.write(shared(o).toString().getBytes(StandardCharsets.UTF_8));
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
		return "ATOM1-" + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
	}

	/** Null if it is not a code. Unknown modules and values are ignored when it is applied. */
	public static JsonObject decode(String s) {
		if (s.length() > 200_000) return null;
		JsonObject o = open(s); // chats put other words around a code or break it into lines
		return o != null ? o : open(s.replaceAll("[^A-Za-z0-9_-]", ""));
	}

	private static JsonObject open(String s) {
		var m = java.util.regex.Pattern.compile("ATOM1-([A-Za-z0-9_-]+)").matcher(s);
		if (!m.find()) return null;
		try (var z = new InflaterInputStream(new ByteArrayInputStream(Base64.getUrlDecoder().decode(m.group(1))))) {
			return shared(JsonParser.parseString(new String(z.readNBytes(2_000_000), StandardCharsets.UTF_8)).getAsJsonObject());
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	/** Rules per server: profile and blocked modules. */
	public static final class Rules implements Page {
		private final StringBuilder host = new StringBuilder();
		private String open;

		@Override
		public String title() {
			return "Rules";
		}

		@Override
		public void draw(Ui u, float x, float y, float w, float h) {
			var mc = Minecraft.getInstance();
			float lw = 190;
			boolean enter = u.line(Ui.id("rule-host", 0), host, T.t("Server address"), x, y, lw - 58, 21);
			if ((u.button("rule-add", T.t("Add"), x + lw - 52, y, 52, 21, true) || enter) && !host.toString().isBlank()) {
				open = Config.host(host.toString());
				Config.editServerRule(open);
				host.setLength(0);
			}
			float ry = y + 30;
			if (mc.getCurrentServer() != null && Config.serverRule(mc.getCurrentServer().ip) == null) {
				if (u.button("rule-here", T.t("Rule for this server"), x, ry, lw, 22, false)) {
					open = Config.host(mc.getCurrentServer().ip);
					Config.editServerRule(open);
				}
				ry += 30;
			}
			for (String s : List.copyOf(Config.serverHosts())) {
				boolean sel = s.equals(open);
				if (sel || u.over(x, ry, lw, 24)) u.rect(x, ry, lw, 24, Theme.R, Theme.wash(sel ? 0x2A : 0x16));
				u.text(sel ? SdfFont.BOLD : SdfFont.TEXT, u.fit(SdfFont.TEXT, s, 9.5f, lw - 40), x + 9, ry + 6, 9.5f, Theme.TEXT);
				if (u.iconButton("rule-del" + s, "trash", x + lw - 24, ry + 3, 18, T.t("Delete"), false)) {
					Config.removeServerRule(s);
					if (sel) open = null;
					refresh();
				} else if (u.hot(Ui.id("rule" + s, 0), x, ry, lw - 28, 24)) open = s;
				ry += 27;
			}
			float rx = x + lw + 20, rw = w - lw - 26;
			if (open == null || !Config.serverHosts().contains(open)) {
				u.wrap(SdfFont.TEXT, T.t("Some servers forbid single features. Add the address and choose what is switched off there. It happens by itself when you join and is undone when you leave."), rx, y + 4, 10, rw, 15, Theme.MUTED);
				return;
			}
			JsonObject rule = Config.editServerRule(open);
			u.text(SdfFont.BOLD, open, rx, y + 2, 12, Theme.TEXT);
			List<String> names = new ArrayList<>(Config.profiles());
			names.addFirst(T.t("Unchanged"));
			String[] opt = names.toArray(String[]::new);
			int cur = Math.max(0, names.indexOf(Config.string(rule, "profile", "")));
			u.text(SdfFont.TEXT, T.t("Profile"), rx, y + 30, 9.5f, Theme.TEXT);
			int pick = u.choice(Ui.id("rule-profile" + open, 0), opt, cur, rx + 70, y + 26, rw - 70);
			if (pick >= 0) {
				rule.addProperty("profile", pick == 0 ? "" : opt[pick]);
				refresh();
			}
			u.text(SdfFont.TEXT, T.t("Switched off on this server"), rx, y + 56, 9, Theme.FAINT);
			if (u.button("rule-risky", T.t("Switch off everything risky"), rx + rw - 170, y + 51, 170, 21, false)) {
				for (Module m : Modules.all()) if (m.risk != Module.Risk.SAFE) block(rule, m.id, true);
				refresh();
			}
			List<Module> mods = new ArrayList<>(Modules.all());
			mods.sort((a, b) -> b.risk.ordinal() - a.risk.ordinal());
			float top = y + 78, area = h - 78, off = u.scroll(Ui.id("rule-mods" + open, 0), rx, top, rw, area, mods.size() * 24);
			u.scissor(rx, top, rw, area);
			for (int i = 0; i < mods.size(); i++) {
				Module m = mods.get(i);
				float my = top + i * 24 - off;
				if (my < top - 24 || my > top + area) continue;
				boolean blocked = rule.getAsJsonArray("blocked").contains(new JsonPrimitive(m.id));
				u.text(SdfFont.TEXT, T.t(m.name), rx + 4, my + 5, 9.5f, blocked ? Theme.TEXT : Theme.MUTED);
				if (m.risk != Module.Risk.SAFE) u.right(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t(m.risk.why), 8, rw - 230), rx + rw - 48, my + 6, 8, Theme.WARN);
				if (u.toggle(Ui.id("rule-mod" + m.id, 0), blocked, rx + rw - 38, my + 5)) {
					block(rule, m.id, !blocked);
					refresh();
				}
			}
			u.endScissor();
		}

		private static void block(JsonObject rule, String id, boolean on) {
			JsonArray a = rule.getAsJsonArray("blocked");
			JsonPrimitive p = new JsonPrimitive(id);
			if (!on) a.remove(p);
			else if (!a.contains(p)) a.add(p);
		}

		private static void refresh() {
			var s = Minecraft.getInstance().getCurrentServer();
			Config.enterServer(s == null ? null : s.ip);
			Config.save();
		}
	}

	/** Measured frame times and quick actions. */
	public static final class Performance implements Page {
		@Override
		public String title() {
			return "Overview";
		}

		@Override
		public void draw(Ui u, float x, float y, float w, float h) {
			if (Fastest.open()) {
				Fastest.draw(u, x, y, w, h);
				return;
			}
			String[][] n = {{Integer.toString(FrameStats.fps), "FPS"}, {Integer.toString(FrameStats.low1), "1% low"}, {String.format(Locale.ROOT, "%.2f ms", FrameStats.frameMs), "Frame time"}};
			for (int i = 0; i < n.length; i++) {
				u.text(SdfFont.WIDE, n[i][0], x + i * 130, y, 21, Theme.TEXT);
				u.text(SdfFont.TEXT, T.t(n[i][1]), x + i * 130, y + 27, 9, Theme.FAINT);
			}
			if (u.button("perf-fast", T.t("Fastest game options"), x + w - 170, y, 164, 24, true)) Fastest.begin();
			if (u.button("perf-menu", T.t("Menu and closing"), x + w - 340, y, 164, 24, false)) dev.fgf.ui.OverlayScreen.show(dev.fgf.menu.Scenes.module);
			if (Presets.changed() > 0 && u.button("perf-undo", T.t("Undo"), x + w - 170, y + 28, 164, 22, false)) Presets.undo();
			float gy = y + 56, gh = 74;
			u.rect(x, gy, w - 6, gh, Theme.R, Theme.wash(0x12));
			for (int i = 0; i < 240; i++) {
				float ms = FrameStats.ms(i);
				if (ms <= 0) continue;
				float bh = Math.min(gh - 8, ms * 4);
				u.rect(x + w - 10 - (i + 1) * (w - 14) / 240, gy + gh - 4 - bh, (w - 14) / 240 - 0.4f, bh, 0, ms > 16.7f ? Theme.BAD : ms > 6.9f ? Theme.WARN : Theme.GOOD);
			}
			float ty = gy + gh + 14;
			if (!Permission.HARDWARE.granted()) {
				u.wrap(SdfFont.TEXT, T.t(Permission.HARDWARE.what) + " " + T.t(Permission.HARDWARE.where), x, ty, 9.5f, w - 130, 14, Theme.MUTED);
				if (u.button("perf-check", T.t("Check this PC"), x + w - 116, ty, 110, 24, false)) Permission.HARDWARE.set(true);
				return;
			}
			Hardware.read();
			SetupScreen.hardwareList(u, x, ty, w, y + h - ty);
		}
	}

	/** Everything the client told you in this session. */
	public static final class Messages implements Page {
		@Override
		public String title() {
			return "Messages";
		}

		@Override
		public void draw(Ui u, float x, float y, float w, float h) {
			var log = Toasts.LOG;
			if (log.isEmpty()) u.text(SdfFont.TEXT, T.t("No messages in this session."), x, y, 10, Theme.MUTED);
			float off = u.scroll(Ui.id("messages", 0), x, y, w, h, log.size() * 22);
			u.scissor(x, y, w, h);
			for (int i = 0; i < log.size(); i++) u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, log.get(log.size() - 1 - i), 10, w - 10), x, y + i * 22 - off, 10, Theme.TEXT);
			u.endScissor();
		}
	}
}
