package dev.fgf.hud;

import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** One look for all HUD parts, and what the HUD editor remembers: grid, locked parts and groups. */
public final class HudStyle extends Module {
	public static HudStyle module;

	final Setting.Choice style = choice("style", "Style of all parts", 0, "Each part its own", "Minimal", "Glass", "Compact", "Modern", "Classic", "Custom");
	final Setting.Color fill = color("fill", "Background colour", 0xFF10122A);
	final Setting.Num fillStrength = num("fill_strength", "Background strength", 55, 0, 100, 1, "%");
	final Setting.Num radius = num("radius", "Corner radius", 5, 0, 16, 1, "");
	final Setting.Num padding = num("padding", "Padding", 0, 0, 10, 1, "");
	final Setting.Num border = num("border", "Border", 0, 0, 3, 0.1, "");
	final Setting.Color borderColor = color("border_color", "Border colour", 0x60FFFFFF);
	final Setting.Bool shadow = bool("shadow", "Shadow", false);
	final Setting.Num opacity = num("opacity", "Opacity of the parts", 100, 20, 100, 1, "%");
	final Setting.Choice appear = choice("appear", "Appear animation", 1, "None", "Fade", "Slide", "Pop");
	final Setting.Num speed = num("speed", "Animation speed", 1, 0.25, 3, 0.05, "x");
	public final Setting.Bool snap = bool("snap", "Editor: snap to edges and parts", true);
	public final Setting.Bool grid = bool("grid", "Editor: grid", false);
	public final Setting.Num gridSize = num("grid_size", "Editor: grid size", 10, 4, 40, 1, "");
	private final Setting.Text locked = text("locked", "Locked parts", "");
	private final Setting.Text groups = text("groups", "Groups of parts", "");

	public HudStyle() {
		super("hud_style", "HUD style", Category.HUD, Cost.NONE, Risk.SAFE, true, "One look for all HUD parts: background, corners, border, shadow and how they appear.");
		fixed = true;
		module = this;
		for (Setting s : new Setting[]{fill, fillStrength, radius, padding, border, borderColor, shadow}) s.shown = () -> style.v == 6;
		for (Setting s : new Setting[]{locked, groups}) s.shown = () -> false;
		gridSize.shown = () -> grid.v;
	}

	public boolean locked(String id) {
		return List.of(locked.v.split(",")).contains(id);
	}

	public void lock(String id, boolean on) {
		Set<String> set = new LinkedHashSet<>(List.of(locked.v.split(",")));
		if (on) set.add(id);
		else set.remove(id);
		set.remove("");
		locked.v = String.join(",", set);
	}

	/** The ids that move together with this one, itself included. */
	public Set<String> groupOf(String id) {
		for (String g : groups.v.split(";")) {
			List<String> ids = List.of(g.split(","));
			if (ids.contains(id)) return new LinkedHashSet<>(ids);
		}
		return new LinkedHashSet<>(List.of(id));
	}

	/** Makes one group of these ids; a single id only leaves its group. */
	public void join(java.util.Collection<String> ids) {
		List<String> out = new ArrayList<>();
		for (String g : groups.v.split(";")) {
			List<String> rest = new ArrayList<>(List.of(g.split(",")));
			rest.removeAll(ids);
			if (rest.size() > 1) out.add(String.join(",", rest));
		}
		if (ids.size() > 1) out.add(String.join(",", ids));
		groups.v = String.join(";", out);
	}
}
