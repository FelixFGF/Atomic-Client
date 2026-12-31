package dev.fgf.hud;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.fgf.core.Category;
import dev.fgf.core.Config;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import dev.fgf.render.Project;
import dev.fgf.ui.Draw;
import dev.fgf.ui.Page;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Toasts;
import dev.fgf.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.storage.LevelResource;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** Places you saved yourself, per server or world and per dimension. */
public final class Waypoints extends Module {
	public record Point(String name, int x, int y, int z, String dim, int color, boolean hidden) {
	}

	private static final int[] COLORS = {0xFF00C8FF, 0xFFE8463F, 0xFF6FE3B4, 0xFFFFC46B, 0xFFFF6B8A, 0xFF5CC8FF, 0xFFFFFFFF, 0xFFFF9A5C};
	private static Waypoints self;
	private static final List<Point> ALL = new ArrayList<>();
	private static List<Point> here = List.of();
	private static String loaded = "";
	private final Setting.Num far = num("distance", "Visible up to", 3000, 100, 10000, 100, " m");
	private final Setting.Bool beam = bool("labels", "Labels in the world", true);
	private final Setting.Bool pillar = bool("pillar", "Pillar of light", true), always = bool("names", "Always show the name", true);
	final Setting.Bool map = bool("map", "On the minimap", true);
	private final Setting.Num size = num("size", "Size of the marks", 1, 0.5, 2.5, 0.1, "x");
	private final Setting.Bool death = bool("death", "Save place of death", true);
	private boolean dead;
	/** Places of death you have been away from: only those disappear when you come back. */
	private final java.util.Set<Point> armed = new java.util.HashSet<>();
	private int carried;

	public Waypoints() {
		super("waypoints", "Waypoints", Category.HUD, Cost.NONE, Risk.INFO, true, "Marks places you saved. B saves the place where you stand, N opens the list.");
		self = this;
	}

	private static String world() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.getCurrentServer() != null) return "server:" + Config.host(mc.getCurrentServer().ip);
		if (mc.getSingleplayerServer() != null) return "world:" + mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName();
		return "";
	}

	private static JsonObject store() {
		if (!Config.global.has("waypoints") || !Config.global.get("waypoints").isJsonObject()) Config.global.add("waypoints", new JsonObject());
		return Config.global.getAsJsonObject("waypoints");
	}

	private static void load(String key) {
		loaded = key;
		ALL.clear();
		if (!store().has(key)) return;
		for (JsonElement e : store().getAsJsonArray(key)) {
			try {
				JsonObject o = e.getAsJsonObject();
				ALL.add(new Point(o.get("name").getAsString(), o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt(), o.get("dim").getAsString(), o.get("color").getAsInt(), o.has("hidden") && o.get("hidden").getAsBoolean()));
			} catch (RuntimeException ignored) {
				// one broken entry must not hide the others
			}
		}
	}

	private static void store(String key) {
		JsonArray a = new JsonArray();
		for (Point p : ALL) {
			JsonObject o = new JsonObject();
			o.addProperty("name", p.name);
			o.addProperty("x", p.x);
			o.addProperty("y", p.y);
			o.addProperty("z", p.z);
			o.addProperty("dim", p.dim);
			o.addProperty("color", p.color);
			if (p.hidden) o.addProperty("hidden", true);
			a.add(o);
		}
		store().add(key, a);
		Config.save();
		refresh();
	}

	private static void refresh() {
		var level = Minecraft.getInstance().level;
		if (level == null) {
			here = List.of();
			return;
		}
		String dim = level.dimension().identifier().toString();
		here = ALL.stream().filter(p -> !p.hidden && p.dim.equals(dim)).toList();
	}

	public static void add(String name, BlockPos at) {
		if (loaded.isEmpty()) return;
		String n = name.isBlank() ? T.t("Point") + " " + (ALL.size() + 1) : name.strip();
		ALL.add(new Point(n, at.getX(), at.getY(), at.getZ(), Minecraft.getInstance().level.dimension().identifier().toString(), COLORS[ALL.size() % COLORS.length], false));
		store(loaded);
		Toasts.good(T.t("Waypoint saved") + ": " + n);
	}

	/** Points of the current world and dimension, empty while the module is off. */
	public static List<Point> here() {
		return self != null && self.on() ? here : List.of();
	}

	static boolean onMap() {
		return self != null && self.map.v;
	}

	@Override
	public void tick() {
		var mc = Minecraft.getInstance();
		if (mc.player == null) {
			loaded = "";
			return;
		}
		String key = world();
		if (!key.equals(loaded)) load(key);
		refresh();
		if (mc.player.isDeadOrDying() && !dead && death.v) add(T.t("Death"), mc.player.blockPosition());
		dead = mc.player.isDeadOrDying();
		if (dead) return;
		int before = carried;
		carried = 0;
		var inv = mc.player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) carried += inv.getItem(i).getCount();
		for (Point p : here) {
			if (!p.name.equals("Death") && !p.name.equals(T.t("Death"))) continue;
			double flat = Math.hypot(mc.player.getX() - p.x - 0.5, mc.player.getZ() - p.z - 0.5);
			if (flat > 8) armed.add(p);
			double up = Math.abs(mc.player.getY() - p.y);
			if (flat < 3.5 && up < 5 && armed.remove(p) || carried > before && mc.player.tickCount > 40 && mc.screen == null && flat < 12 && up < 8) { // or an item from there is back
				ALL.remove(p);
				store(loaded);
				Toasts.info(T.t("Back at your place of death, the mark is gone"));
				break;
			}
		}
	}

	static String letter(Point p) {
		return p.name.isBlank() ? "?" : p.name.substring(0, p.name.offsetByCodePoints(0, 1)).toUpperCase(java.util.Locale.ROOT);
	}

	static void labels(Draw d, float vw, float vh) {
		if (self == null || !self.on() || !self.beam.v) return;
		for (Point p : here) {
			Vector3f s = Project.screen(p.x + 0.5, p.y + 1.6, p.z + 0.5, vw, vh);
			if (s == null || s.z > self.far.v || s.z < 3) continue;
			boolean aim = Math.abs(s.x - vw / 2) < 30 && Math.abs(s.y - vh / 2) < 30;
			String dist = s.z < 1000 ? Math.round(s.z) + " m" : String.format(java.util.Locale.ROOT, "%.1f km", s.z / 1000);
			float before = d.alpha, k = self.size.f() * (aim ? 1.15f : 1);
			if (self.pillar.v) {
				Vector3f foot = Project.screen(p.x + 0.5, p.y, p.z + 0.5, vw, vh), top = Project.screen(p.x + 0.5, p.y + 90, p.z + 0.5, vw, vh);
				if (foot != null && top != null) {
					float wide = Math.clamp(90 / s.z, 1.4f, 9);
					d.line(foot.x, foot.y, top.x, top.y, wide * 2.4f, Theme.alpha(p.color, 0.13f));
					d.line(foot.x, foot.y, top.x, top.y, wide, Theme.alpha(p.color, 0.42f));
				}
			}
			d.alpha = before * (aim ? 1 : 0.88f);
			float a = 9 * k;
			d.rect(s.x - a - 1.2f, s.y - a - 1.2f, 2 * a + 2.4f, 2 * a + 2.4f, 5 * k, 0xE0101218);
			d.rect(s.x - a, s.y - a, 2 * a, 2 * a, 4 * k, p.color);
			d.center(SdfFont.WIDE, letter(p), s.x, s.y - 6.2f * k, 11 * k, Theme.on(p.color));
			if (aim || self.always.v) {
				String n = p.name + "  " + dist;
				float w = d.width(SdfFont.BOLD, n, 8.5f * k) + 12;
				d.rect(s.x - w / 2, s.y + a + 3, w, 14 * k, 4, 0xC0101218);
				d.center(SdfFont.BOLD, n, s.x, s.y + a + 4.6f, 8.5f * k, 0xFFFFFFFF);
			}
			d.alpha = before;
		}
	}

	public static final class Editor implements Page {
		private final StringBuilder name = new StringBuilder(), edit = new StringBuilder();
		private int open = -1, ask = -1;

		@Override
		public String title() {
			return "Waypoints";
		}

		@Override
		public String words() {
			return "waypoint wegpunkt marker place ort koordinaten";
		}

		@Override
		public void opened() {
			open = ask = -1;
		}

		private static void set(int i, Point p) {
			ALL.set(i, p);
			store(loaded);
		}

		@Override
		public void draw(Ui u, float x, float y, float w, float h) {
			var p = Minecraft.getInstance().player;
			if (p == null || loaded.isEmpty()) {
				u.text(SdfFont.TEXT, T.t("Join a world to edit its waypoints."), x, y + 6, 10, Theme.MUTED);
				return;
			}
			u.field(Ui.id("wp-name", 0), name, T.t("Name of the new point"), x, y, w - 136, 24, false);
			if (u.button(Ui.id("wp-add", 0), T.t("Save here"), "plus", x + w - 128, y, 124, 24, true)) {
				add(name.toString(), p.blockPosition());
				name.setLength(0);
			}
			if (ALL.isEmpty()) {
				u.text(SdfFont.TEXT, T.t("No places yet. Save one here or press B while playing."), x, y + 40, 10, Theme.MUTED);
				return;
			}
			float ly = y + 36, lh = h - 36, all = 0;
			for (int i = 0; i < ALL.size(); i++) all += i == open ? 78 : 40;
			float off = u.scroll(Ui.id("wps", 0), x, ly, w, lh, all), ry = ly - off;
			u.scissor(x, ly, w, lh);
			for (int i = 0; i < ALL.size(); i++) {
				Point q = ALL.get(i);
				float rh = i == open ? 74 : 36, step = rh + 4, bx = x + w - 10;
				if (ry + rh < ly || ry > ly + lh) {
					ry += step;
					continue;
				}
				u.rect(x, ry, w - 6, rh, Theme.R, Theme.wash(i == open ? 0x1E : 0x12));
				u.rect(x + 8, ry + 8, 20, 20, 4, q.hidden ? Theme.alpha(q.color, 0.35f) : q.color);
				u.center(SdfFont.WIDE, letter(q), x + 18, ry + 11.5f, 11, Theme.on(q.color));
				u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, q.name, 10, w - 330), x + 37, ry + 5, 10, q.hidden ? Theme.MUTED : Theme.TEXT);
				boolean near = q.dim.equals(p.level().dimension().identifier().toString());
				u.text(SdfFont.TEXT, q.x + " " + q.y + " " + q.z + "   " + (near ? Math.round(Math.sqrt(p.distanceToSqr(q.x, q.y, q.z))) + " m" : q.dim.replace("minecraft:", "")), x + 37, ry + 20, 8.3f, Theme.MUTED);
				if (u.button("wp-del" + i, T.t(ask == i ? "Really delete?" : "Delete"), bx - 92, ry + 8, 86, 20, ask == i)) {
					if (ask == i) {
						ALL.remove(i);
						store(loaded);
						Toasts.info(T.t("Deleted") + ": " + q.name);
						open = ask = -1;
						break;
					}
					ask = i;
				}
				if (u.button("wp-edit" + i, T.t(open == i ? "Done" : "Change"), bx - 164, ry + 8, 66, 20, false)) {
					if (open == i) open = -1;
					else {
						open = i;
						ask = -1;
						edit.setLength(0);
						edit.append(q.name);
					}
				}
				if (u.button("wp-show" + i, T.t(q.hidden ? "Show" : "Hide"), bx - 236, ry + 8, 66, 20, false)) set(i, new Point(q.name, q.x, q.y, q.z, q.dim, q.color, !q.hidden));
				if (i == open) {
					u.field(Ui.id("wp-rename", 0), edit, T.t("Name"), x + 37, ry + 43, 190, 22, false);
					String n = edit.toString().strip();
					if (!n.isEmpty() && !n.equals(q.name)) set(i, new Point(n, q.x, q.y, q.z, q.dim, q.color, q.hidden));
					for (int c = 0; c < COLORS.length; c++) {
						float cx = x + 250 + c * 24;
						u.circle(cx, ry + 54, 8, COLORS[c]);
						if (COLORS[c] == q.color) u.ring(cx - 11, ry + 43, 22, 22, 11, 1.5f, Theme.TEXT);
						if (u.hot(Ui.id("wp-color", c), cx - 11, ry + 43, 22, 22)) set(i, new Point(q.name, q.x, q.y, q.z, q.dim, COLORS[c], q.hidden));
					}
				}
				ry += step;
			}
			u.endScissor();
		}
	}
}
