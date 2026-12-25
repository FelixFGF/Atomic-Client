package dev.fgf.media;

import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import dev.fgf.menu.Pictures;
import dev.fgf.setup.Modrinth;
import dev.fgf.ui.Page;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Toasts;
import dev.fgf.ui.Ui;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Screenshots as a gallery with a small editor. The original file is never changed. */
public final class Gallery implements Page {
	/** The share button. Pictures go to the Atomic service and are deleted there after two days. */
	public static final class Upload extends Module {
		public Upload() {
			super("picture_upload", "Share pictures", Category.GENERAL, Cost.NONE, Risk.SAFE, true, "A Share button for your screenshots. It uploads the picture, copies a link to its page and the picture is deleted after 2 days. Everybody with the link can see it.");
			group("Pictures and clips");
			upload = this;
		}
	}

	private static Upload upload;
	private List<Path> files = List.of();
	private Path open, renaming;
	private final StringBuilder find = new StringBuilder(), rename = new StringBuilder();
	private int sort;
	private boolean favouritesOnly;
	private static final String[] SORTS = {"Newest first", "Oldest first", "By name", "Largest first"};
	private BufferedImage source;
	private Edit edit = new Edit();
	private Edit shown;
	private int version, asked;
	private boolean busy;
	private float dragX, dragY;
	private boolean dragging;
	private static final String[] TOOLS = {"crop", "pen", "marker", "line", "arrow", "frame", "text"}, TOOL_NAMES = {"Crop", "Pen", "Marker", "Line", "Arrow", "Box", "Text box"};
	private static final int[] INK = {0xFFFFFFFF, 0xFF101218, 0xFFFF4D5A, 0xFFFFB02E, 0xFFFFE94A, 0xFF48D17A, 0xFF4AA8FF, 0xFFB07CFF};
	private static int tool;
	private int ink = 2;
	private static Gallery last;
	private final dev.fgf.core.Setting.Num thick = new dev.fgf.core.Setting.Num("thick", "Thickness", 1.2, 0.2, 8, 0.1, "");
	private Edit.Stroke stroke;
	private int picked = -1;
	private boolean moving;
	private final dev.fgf.core.Setting.Num letters = new dev.fgf.core.Setting.Num("letters", "Size", 8, 2, 30, 0.5, "");
	private final StringBuilder text = new StringBuilder();
	private static Gallery self;

	public Gallery() {
		self = this;
	}

	// ---- the chat line after F2 ----

	private static final String MARK = "|atomic:";

	/** "Saved screenshot as name.png" becomes a line with buttons. Everything else passes unchanged. */
	public static net.minecraft.network.chat.Component shotLine(net.minecraft.network.chat.Component c) {
		if (!(c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t) || !t.getKey().equals("screenshot.success") || t.getArgs().length == 0
				|| !(t.getArgs()[0] instanceof net.minecraft.network.chat.Component name) || !(name.getStyle().getClickEvent() instanceof net.minecraft.network.chat.ClickEvent.OpenFile f)) return c;
		String path = f.file().getAbsolutePath();
		var line = net.minecraft.network.chat.Component.empty().append(T.t("Screenshot saved")).append("  ");
		if (upload != null && upload.on()) line.append(button("Share", 0x6FE08A, path, "share"));
		return line.append(button("Open", 0xA294FF, path, "view")).append(button("Folder", 0xFFD27A, path, "folder")).append(button("Delete", 0xFF6B73, path, "delete"));
	}

	private static net.minecraft.network.chat.Component button(String label, int color, String path, String what) {
		return net.minecraft.network.chat.Component.literal("[" + T.t(label) + "] ").withStyle(s -> s.withColor(color).withClickEvent(new net.minecraft.network.chat.ClickEvent.OpenFile(path + MARK + what)));
	}

	/** A click on one of these buttons. False = not ours. */
	public static boolean shotClick(net.minecraft.network.chat.ClickEvent e) {
		if (!(e instanceof net.minecraft.network.chat.ClickEvent.OpenFile f) || !f.path().contains(MARK)) return false;
		String[] a = f.path().split(java.util.regex.Pattern.quote(MARK), 2);
		Path p = Path.of(a[0]).toAbsolutePath().normalize();
		var mc = Minecraft.getInstance();
		if (self == null || !p.startsWith(folder().toAbsolutePath().normalize()) || !Files.isRegularFile(p)) {
			Toasts.bad(T.t("This picture is gone"));
			return true;
		}
		switch (a[1]) {
			case "folder" -> Util.getPlatform().openPath(p.getParent());
			case "view" -> {
				mc.setScreen(dev.fgf.ui.OverlayScreen.at(null, Category.GENERAL, self.title()));
				self.start(p);
			}
			case "share" -> {
				String link = online(p);
				if (link != null) copied(link);
				else ask("Share this picture?", "It is uploaded to the Atomic service. Everybody with the link can see it. It is deleted after 2 days.", () -> self.share(p));
			}
			case "delete" -> ask("Delete this picture?", "This cannot be undone.", () -> {
				try {
					Files.delete(p);
					Toasts.good(T.t("Deleted"));
				} catch (IOException x) {
					Toasts.bad(T.t("This did not work") + ": " + x.getMessage());
				}
			});
			default -> {
			}
		}
		return true;
	}

	private static void ask(String title, String text, Runnable yes) {
		var mc = Minecraft.getInstance();
		var before = mc.screen;
		mc.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(ok -> {
			mc.setScreen(before instanceof net.minecraft.client.gui.screens.ChatScreen ? null : before);
			if (ok) yes.run();
		}, net.minecraft.network.chat.Component.literal(T.t(title)), net.minecraft.network.chat.Component.literal(T.t(text))));
	}

	@Override
	public String title() {
		return "Pictures";
	}

	@Override
	public String words() {
		return "screenshot bild foto malen paint draw";
	}

	private static Path folder() {
		return FabricLoader.getInstance().getGameDir().resolve("screenshots");
	}

	@Override
	public void opened() {
		refresh();
	}

	private void refresh() {
		ABOUT.clear();
		if (!Files.isDirectory(folder())) {
			files = List.of();
			return;
		}
		try (var s = Files.list(folder())) {
			Comparator<Path> time = Comparator.comparingLong(p -> p.toFile().lastModified());
			Comparator<Path> by = switch (sort) {
				case 1 -> time;
				case 2 -> Comparator.comparing(p -> p.getFileName().toString().toLowerCase(java.util.Locale.ROOT));
				case 3 -> Comparator.<Path>comparingLong(p -> p.toFile().length()).reversed();
				default -> time.reversed();
			};
			String q = find.toString().toLowerCase(java.util.Locale.ROOT).strip();
			files = s.filter(p -> p.toString().endsWith(".png") && p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).contains(q) && (!favouritesOnly || favourite(p))).sorted(by).limit(400).toList();
		} catch (IOException e) {
			files = List.of();
		}
	}

	private static boolean favourite(Path p) {
		return dev.fgf.core.Config.list("shot_favorites").contains(new com.google.gson.JsonPrimitive(p.getFileName().toString()));
	}

	private static final java.util.Map<Path, String> ABOUT = new java.util.HashMap<>();

	/** Width, height and size, from the first bytes of the PNG; read once per picture. */
	private static String about(Path p) {
		return ABOUT.computeIfAbsent(p, Gallery::read);
	}

	private static String read(Path p) {
		try (var in = new java.io.DataInputStream(Files.newInputStream(p))) {
			in.skipNBytes(16);
			return in.readInt() + " x " + in.readInt() + "  ·  " + String.format(java.util.Locale.ROOT, "%.1f MB", Files.size(p) / 1e6);
		} catch (IOException e) {
			return "";
		}
	}

	private void renamed(Path p) {
		String to = rename.toString().replaceAll("[\\\\/:*?\"<>|]", "").strip();
		renaming = null;
		if (to.isEmpty() || (to + ".png").equals(p.getFileName().toString())) return;
		try {
			boolean star = favourite(p);
			Files.move(p, p.resolveSibling(to + ".png")); // never over another picture
			if (star) {
				var list = dev.fgf.core.Config.list("shot_favorites");
				list.remove(new com.google.gson.JsonPrimitive(p.getFileName().toString()));
				list.add(to + ".png");
			}
		} catch (IOException e) {
			Toasts.bad(T.t("This name is taken or not allowed"));
		}
		refresh();
	}

	public static byte[] small(Path p) {
		try {
			return Edit.png(Edit.fit(ImageIO.read(p.toFile()), 320));
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		if (open != null) {
			editor(u, x, y, w, h);
			return;
		}
		if (u.field(Ui.id("pic-find", 0), find, T.t("Search pictures"), x, y - 4, 170, 21, false)) refresh();
		if (u.button("pic-sort", T.t(SORTS[sort]), x + 176, y - 4, 108, 21, false)) {
			sort = (sort + 1) % SORTS.length;
			refresh();
		}
		if (u.button("pic-favs", T.t("Favourites"), x + 290, y - 4, 84, 21, favouritesOnly)) {
			favouritesOnly = !favouritesOnly;
			refresh();
		}
		if (files.isEmpty()) u.text(SdfFont.TEXT, T.t(find.isEmpty() && !favouritesOnly ? "No screenshots yet. Press F2 in the game." : "No picture fits."), x, y + 28, 10, Theme.MUTED);
		if (u.button("pic-folder", T.t("Open folder"), x + w - 96, y - 4, 90, 21, false)) {
			try {
				Files.createDirectories(folder());
				Util.getPlatform().openPath(folder());
			} catch (IOException e) {
				Toasts.bad(T.t("The folder cannot be opened"));
			}
		}
		int cols = Math.max(2, (int) (w / 150));
		float cw = (w - 6 - (cols - 1) * 8) / cols, ch = cw * 9 / 16, top = y + 24, area = h - 24;
		float off = u.scroll(Ui.id("pics", 0), x, top, w, area, (files.size() + cols - 1) / cols * (ch + 24));
		u.scissor(x, top, w, area);
		for (int i = 0; i < files.size(); i++) {
			float px = x + i % cols * (cw + 8), py = top + i / cols * (ch + 24) - off;
			if (py < top - ch - 24 || py > top + area) continue;
			Path p = files.get(i);
			String key = "shot/" + p.getFileName();
			var view = Pictures.get(key, () -> small(p));
			boolean over = u.over(px, py, cw, ch);
			u.rect(px, py, cw, ch, Theme.R, Theme.wash(0x18));
			if (view != null) {
				float a = Pictures.aspect(key), iw = Math.min(cw, ch * a), ih = iw / a;
				u.image(view, px + (cw - iw) / 2, py + (ch - ih) / 2, iw, ih, Theme.R, 0xFFFFFFFF);
			}
			if (over) u.ring(px, py, cw, ch, Theme.R, 1.4f, Theme.accent);
			String base = p.getFileName().toString().replaceAll("\\.png$", "");
			if (p.equals(renaming)) {
				u.field(Ui.id("pic-name", 0), rename, T.t("Name"), px, py + ch + 2, cw - 24, 18, false);
				if (u.iconButton("pic-named", "check", px + cw - 20, py + ch + 2, 18, T.t("Save name"), false) || u.pressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER)) {
					renamed(p);
					break;
				}
			} else u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, base, 8, cw - 22), px + 2, py + ch + 4, 8, Theme.MUTED);
			boolean star = favourite(p);
			if ((over || star) && u.iconButton("pic-star" + i, star ? "star_on" : "star", px + 4, py + 4, 18, T.t(star ? "Remove from favourites" : "Add to favourites"), false)) {
				var list = dev.fgf.core.Config.list("shot_favorites");
				if (star) list.remove(new com.google.gson.JsonPrimitive(p.getFileName().toString()));
				else list.add(p.getFileName().toString());
				refresh();
				break;
			}
			boolean overName = u.over(px, py + ch, cw, 18);
			if (overName && !p.equals(renaming) && u.iconButton("pic-pen" + i, "pen", px + cw - 20, py + ch + 1, 17, T.t("Rename"), false)) {
				renaming = p;
				rename.setLength(0);
				rename.append(base);
			}
			if (over) u.tip(px, py + ch / 2, cw, ch / 2, about(p));
			String link = over && upload.on() ? online(p) : null;
			if (over && upload.on() && !busy && u.button("pic-share" + i, T.t(link == null ? "Share" : "Copy link"), px + cw - (link == null ? 58 : 76), py + 5, link == null ? 53 : 71, 19, true)) {
				if (link == null) share(p);
				else copied(link);
				continue;
			}
			if (u.hot(Ui.id("pic", i), px, py, cw, ch)) {
				u.click();
				start(p);
			}
		}
		u.endScissor();
	}

	/** For tests. */
	public static void tool(int t) {
		tool = t;
	}

	/** For tests: strokes on the open picture. */
	public static int drawn() {
		return last.edit.strokes.size();
	}

	private void start(Path p) {
		last = this;
		open = p;
		source = null;
		edit = new Edit();
		shown = null;
		asked = 0;
		text.setLength(0);
		picked = -1;
		moving = false;
		Pictures.forget("edit/");
		Modrinth.POOL.submit(() -> {
			try {
				BufferedImage i = ImageIO.read(p.toFile());
				Minecraft.getInstance().execute(() -> {
					if (p.equals(open)) source = i;
				});
			} catch (IOException | RuntimeException e) {
				Toasts.bad(T.t("This picture cannot be read"));
			}
		});
	}

	private void editor(Ui u, float x, float y, float w, float h) {
		float side = 190, pw = w - side - 14;
		if (source != null && !moving && !edit.equals(shown)) {
			shown = edit.copy();
			Edit now = shown;
			BufferedImage from = source;
			version++;
			Pictures.get("edit/" + version, () -> {
				try {
					Edit all = now.copy();
					all.l = all.t = 0;
					all.strokes.clear(); // drawn live on top, the text boxes are part of the shown picture
					all.r = all.b = 1; // the crop is drawn as a frame, so it can still be changed
					return Edit.png(all.apply(Edit.fit(from, 960)));
				} catch (IOException e) {
					return null;
				}
			});
		}
		String key = "edit/" + version;
		var view = source == null ? null : Pictures.get(key, () -> null);
		if (view == null && version > 1) view = Pictures.get(key = "edit/" + (version - 1), () -> null);
		if (view != null) {
			float a = Pictures.aspect(key), iw = Math.min(pw, (h - 4) * a), ih = iw / a, ix = x + (pw - iw) / 2, iy = y + (h - ih) / 2;
			u.image(view, ix, iy, iw, ih, 2, 0xFFFFFFFF);
			// inside the frame, which belongs to the picture that is shown
			int[] rim = edit.border(source.getWidth(), source.getHeight());
			float full = source.getWidth() + 2f * rim[0], unit = iw / full;
			ix += rim[0] * unit;
			iy += rim[0] * unit;
			iw = source.getWidth() * unit;
			ih = source.getHeight() * unit;
			sketch(u, ix, iy, iw, ih);
			if (tool == 6) boxes(u, ix, iy, iw, ih);
			if (tool == 0 && u.clicked && u.over(ix, iy, iw, ih)) {
				dragging = true;
				dragX = u.mx;
				dragY = u.my;
			}
			if (dragging) {
				float x0 = Math.clamp((Math.min(dragX, u.mx) - ix) / iw, 0, 1), x1 = Math.clamp((Math.max(dragX, u.mx) - ix) / iw, 0, 1), y0 = Math.clamp((Math.min(dragY, u.my) - iy) / ih, 0, 1), y1 = Math.clamp((Math.max(dragY, u.my) - iy) / ih, 0, 1);
				boolean big = x1 - x0 > 0.05f && y1 - y0 > 0.05f;
				edit.l = big ? x0 : 0;
				edit.t = big ? y0 : 0;
				edit.r = big ? x1 : 1;
				edit.b = big ? y1 : 1;
				if (!u.down) dragging = false;
				if (shown != null) {
					shown.l = edit.l;
					shown.t = edit.t;
					shown.r = edit.r;
					shown.b = edit.b;
				}
			}
			float cx0 = ix + iw * edit.l, cx1 = ix + iw * edit.r, cy0 = iy + ih * edit.t, cy1 = iy + ih * edit.b;
			int dark = 0xA0000000;
			u.rect(ix, iy, iw, cy0 - iy, 0, dark);
			u.rect(ix, cy1, iw, iy + ih - cy1, 0, dark);
			u.rect(ix, cy0, cx0 - ix, cy1 - cy0, 0, dark);
			u.rect(cx1, cy0, ix + iw - cx1, cy1 - cy0, 0, dark);
			if (edit.r - edit.l < 1 || edit.b - edit.t < 1) u.ring(cx0, cy0, cx1 - cx0, cy1 - cy0, 0, 1, 0xFFFFFFFF);
		}
		float sx = x + w - side, sy = y;
		if (u.button("edit-back", T.t("All pictures"), sx, sy, side - 6, 22, false)) {
			open = null;
			Pictures.forget("edit/");
			refresh();
			return;
		}
		sy += 29;
		for (int i = 0; i < TOOLS.length; i++) if (u.iconButton("edit-tool" + i, TOOLS[i], sx + i * 30, sy, 26, T.t(TOOL_NAMES[i]), tool == i)) tool = i;
		sy += 33;
		if (tool == 0) u.wrap(SdfFont.TEXT, T.t("Drag on the picture to crop. A click removes the crop."), sx, sy, 8.6f, side - 10, 12, Theme.MUTED);
		else if (tool == 6 && picked < 0) u.wrap(SdfFont.TEXT, T.t("Click on the picture to place a text box. Drag a box to move it."), sx, sy, 8.6f, side - 10, 12, Theme.MUTED);
		else {
			for (int i = 0; i < INK.length; i++) {
				float cx = sx + 9 + i * 22.5f;
				u.circle(cx, sy + 8, 7.5f, INK[i]);
				u.ring(cx - 8, sy, 16, 16, 8, 0.7f, Theme.wash(0x60));
				if (i == ink) u.ring(cx - 10.5f, sy - 2.5f, 21, 21, 10.5f, 1.5f, Theme.accent);
				if (u.hot(Ui.id("edit-ink", i), cx - 11, sy - 3, 22, 22)) {
					ink = i;
					if (tool == 6) change(edit.boxes.get(picked).size(), edit.boxes.get(picked).font(), INK[i]);
				}
			}
			if (tool != 6) {
				u.text(SdfFont.TEXT, T.t("Thickness"), sx, sy + 23, 8.6f, Theme.MUTED);
				u.slider(Ui.id("edit-thick", 0), thick, sx + 62, sy + 27, side - 74);
			} else {
				u.text(SdfFont.TEXT, T.t("Size"), sx, sy + 23, 8.6f, Theme.MUTED);
				var b = edit.boxes.get(picked);
				letters.v = b.size() * 100;
				u.slider(Ui.id("edit-letters", 0), letters, sx + 62, sy + 27, side - 74);
				if (Math.abs(letters.v - b.size() * 100) > 0.01) change(letters.f() / 100, b.font(), b.color());
			}
		}
		sy += 40;
		if (!edit.strokes.isEmpty()) {
			if (u.button("edit-undo", T.t("Undo"), sx, sy, (side - 12) / 2, 20, false)) edit.strokes.removeLast();
			if (u.button("edit-clear", T.t("Remove drawing"), sx + (side - 12) / 2 + 6, sy, (side - 12) / 2, 20, false)) edit.strokes.clear();
		}
		sy += 28;
		u.text(SdfFont.TEXT, T.t("Filter"), sx, sy + 3, 9, Theme.TEXT);
		int f = u.choice(Ui.id("edit-filter", 0), Edit.FILTERS, edit.filter, sx, sy, side - 6);
		if (f >= 0) edit.filter = f;
		u.text(SdfFont.TEXT, T.t("Frame"), sx, sy + 27, 9, Theme.TEXT);
		int r = u.choice(Ui.id("edit-frame", 0), Edit.FRAMES, edit.frame, sx + 50, sy + 24, side - 56);
		if (r >= 0) edit.frame = r;
		if (tool == 6 && picked >= 0) {
			var b = edit.boxes.get(picked);
			if (u.field(Ui.id("edit-text", 0), text, T.t("Your text"), sx, sy + 50, side - 6, 21, false)) {
				edit.boxes.set(picked, new Edit.Box(b.x(), b.y(), b.size(), b.font(), b.color(), text.toString()));
			}
			u.text(SdfFont.TEXT, T.t("Font"), sx, sy + 80, 9, Theme.TEXT);
			int font = u.choice(Ui.id("edit-font", 0), Edit.FONTS, b.font(), sx + 40, sy + 77, side - 46);
			if (font >= 0) change(b.size(), font, b.color());
			if (u.button("edit-unbox", T.t("Remove text box"), sx, sy + 102, side - 6, 20, false)) {
				edit.boxes.remove(picked);
				picked = -1;
			}
		}
		sy = y + h - 130;
		if (source == null || busy) return;
		if (u.button("edit-save", T.t("Save as a new picture"), sx, sy, side - 6, 25, true)) save(false);
		if (upload.on()) {
			if (u.button("edit-up", T.t("Share"), sx, sy + 30, side - 6, 22, false)) save(true);
			u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t("Copies a link. Deleted after 2 days."), 8, side - 6), sx, sy + 114, 8, Theme.MUTED);
		}
		if (u.button("edit-show", T.t("Open folder"), sx, sy + 58, side - 6, 22, false)) Util.getPlatform().openPath(folder());
		if (u.button("edit-del", T.t(asked == 2 ? "Really delete forever?" : "Delete original"), sx, sy + 86, side - 6, 22, asked == 2)) {
			if (asked == 2) {
				try {
					Files.deleteIfExists(open);
					Toasts.info(T.t("Deleted") + ": " + open.getFileName());
				} catch (IOException e) {
					Toasts.bad(T.t("The picture cannot be deleted"));
				}
				open = null;
				asked = 0;
				refresh();
			} else asked = 2;
		}
	}

	private void change(float size, int font, int color) {
		if (picked < 0) return;
		var b = edit.boxes.get(picked);
		edit.boxes.set(picked, new Edit.Box(b.x(), b.y(), size, font, color, b.text()));
	}

	/** Places, picks and moves the text boxes. */
	private void boxes(Ui u, float x, float y, float w, float h) {
		float px = (u.mx - x) / w, py = (u.my - y) / h;
		if (u.clicked && u.over(x, y, w, h) && !u.popupOpen()) {
			picked = -1;
			for (int i = edit.boxes.size() - 1; i >= 0 && picked < 0; i--) {
				float[] r = Edit.bounds(edit.boxes.get(i), source.getWidth(), source.getHeight());
				if (px >= r[0] && px <= r[2] && py >= r[1] && py <= r[3]) picked = i;
			}
			if (picked < 0) {
				edit.boxes.add(new Edit.Box(px, py, 0.08f, 0, INK[ink], "Text"));
				picked = edit.boxes.size() - 1;
			} else moving = true;
			var b = edit.boxes.get(picked);
			text.setLength(0);
			text.append(b.text());
			dragX = px - b.x();
			dragY = py - b.y();
		}
		if (picked < 0) return;
		if (moving) {
			var b = edit.boxes.get(picked);
			edit.boxes.set(picked, new Edit.Box(Math.clamp(px - dragX, 0, 1), Math.clamp(py - dragY, 0, 1), b.size(), b.font(), b.color(), b.text()));
			if (!u.down) moving = false;
		}
		float[] r = Edit.bounds(edit.boxes.get(picked), source.getWidth(), source.getHeight());
		u.ring(x + r[0] * w - 3, y + r[1] * h - 2, (r[2] - r[0]) * w + 6, (r[3] - r[1]) * h + 4, 3, 1.2f, Theme.accent);
	}

	/** The drawing on top of the picture, and the one that is being made. */
	private void sketch(Ui u, float x, float y, float w, float h) {
		if (tool > 0 && tool < 6) {
			float px = Math.clamp((u.mx - x) / w, 0, 1), py = Math.clamp((u.my - y) / h, 0, 1);
			if (u.clicked && u.over(x, y, w, h) && !u.popupOpen()) {
				stroke = new Edit.Stroke(tool, INK[ink], thick.f() / 100, new java.util.ArrayList<>());
				stroke.points().add(new float[]{px, py});
			} else if (stroke != null) {
				var p = stroke.points();
				float[] at = p.getLast();
				if (tool > 2 && p.size() > 1) p.removeLast();
				if (tool > 2 || Math.hypot((px - at[0]) * w, (py - at[1]) * h) > 1) p.add(new float[]{px, py});
			}
			if (stroke != null && !u.down) {
				edit.strokes.add(stroke);
				stroke = null;
			}
		} else stroke = null;
		u.scissor(x, y, w, h);
		for (Edit.Stroke s : edit.strokes) line(u, s, x, y, w, h);
		if (stroke != null) line(u, stroke, x, y, w, h);
		u.endScissor();
	}

	private static void line(Ui u, Edit.Stroke s, float x, float y, float w, float h) {
		int c = s.tool() == 2 ? Theme.alpha(s.color(), 0.4f) : s.color();
		for (float[] l : Edit.lines(s, w / h)) u.line(x + l[0] * w, y + l[1] * h, x + l[2] * w + 0.01f, y + l[3] * h, Math.max(0.6f, s.size() * h), c);
	}

	private void save(boolean send) {
		busy = true;
		Edit now = edit.copy();
		BufferedImage from = source;
		Path of = open;
		Modrinth.POOL.submit(() -> {
			try {
				if (send) {
					Toasts.info(T.t("Uploading"));
					copied(dev.fgf.social.Relay.share(Edit.jpeg(now.apply(from))));
					return;
				}
				byte[] b = Edit.png(now.apply(from));
				String name = of.getFileName().toString().replace(".png", "");
				Path to = null;
				for (int i = 1; to == null || Files.exists(to); i++) to = folder().resolve(name + "_edit" + i + ".png");
				Files.write(to, b);
				Toasts.good(T.t("Saved") + ": " + to.getFileName());
			} catch (IOException | RuntimeException e) {
				Toasts.bad(T.t("This did not work") + ": " + e.getMessage());
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			} finally {
				busy = false;
			}
		});
	}

	static void copied(String link) {
		var mc = Minecraft.getInstance();
		mc.execute(() -> {
			mc.keyboardHandler.setClipboard(link);
			if (mc.level == null) return;
			mc.gui.getChat().addMessage(net.minecraft.network.chat.Component.literal(T.t("Picture shared") + "  ")
					.append(net.minecraft.network.chat.Component.literal("[" + T.t("Copy link") + "] ").withStyle(s -> s.withColor(0x6FE08A).withClickEvent(new net.minecraft.network.chat.ClickEvent.CopyToClipboard(link))))
					.append(net.minecraft.network.chat.Component.literal("[" + T.t("Send to chat") + "] ").withStyle(s -> s.withColor(0x62E0FF).withClickEvent(dev.fgf.social.Shots.sendClick(link))))
					.append(net.minecraft.network.chat.Component.literal("[" + T.t("Open link") + "]").withStyle(s -> s.withColor(0xA294FF).withClickEvent(new net.minecraft.network.chat.ClickEvent.OpenUrl(java.net.URI.create(link))))));
		});
		Toasts.good(T.t("Link copied. The picture is deleted after 2 days."));
	}

	// pictures already online: file name -> "time link". Until the service deletes them they are not uploaded again.
	private static java.util.Properties links;

	private static java.nio.file.Path linkFile() {
		return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("atomic-client").resolve("shared.properties");
	}

	private static synchronized java.util.Properties links() {
		if (links == null) {
			links = new java.util.Properties();
			try (var in = Files.newBufferedReader(linkFile())) {
				links.load(in);
			} catch (IOException ignored) {
				// nothing shared yet
			}
		}
		return links;
	}

	/** The link of a picture that is still online, null otherwise. */
	static String online(Path p) {
		String[] e = links().getProperty(p.getFileName().toString(), "0 ").split(" ", 2);
		return System.currentTimeMillis() - Long.parseLong(e[0]) < 48 * 3600_000L ? e[1] : null;
	}

	static synchronized void remember(Path p, String link) {
		links().setProperty(p.getFileName().toString(), System.currentTimeMillis() + " " + link);
		try (var out = Files.newBufferedWriter(linkFile())) {
			links.store(out, null);
		} catch (IOException e) {
			dev.fgf.FgfClient.LOG.warn("Could not note the shared link: {}", e.toString());
		}
	}

	/** Shares a picture as it is, straight from the list. */
	private void share(Path p) {
		busy = true;
		Toasts.info(T.t("Uploading"));
		Modrinth.POOL.submit(() -> {
			try {
				String link = dev.fgf.social.Relay.share(Edit.jpeg(ImageIO.read(p.toFile())));
				remember(p, link);
				copied(link);
			} catch (IOException | RuntimeException e) {
				Toasts.bad(T.t("This did not work") + ": " + e.getMessage());
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			} finally {
				busy = false;
			}
		});
	}
}
