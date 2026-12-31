package dev.fgf.hud;

import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.ui.Draw;
import dev.fgf.ui.Theme;
import net.minecraft.client.Minecraft;

/** A movable HUD part. Position is a share of the free screen space, so parts stay at their edge in every window size. */
public abstract class HudModule extends Module {
	public final Setting.Num x, y;
	protected final Setting.Num scale;
	public final Setting.Choice back;
	protected final Setting.Color color;
	private static final String[] ANCHORS = {"Automatic", "Top left", "Top", "Top right", "Left", "Middle", "Right", "Bottom left", "Bottom", "Bottom right"};
	public final Setting.Choice anchor;
	private final Setting.Bool own;
	private final Setting.Color fill;
	private final Setting.Num fillStrength, radius, padding, border, opacity;
	private final Setting.Color borderColor;
	private final Setting.Bool shadow;
	/** The place as the editor read it: only a changed one is written back. */
	double readX, readY;
	/** How far this part has appeared, 0..1. */
	float shownFor;
	/** Size of the last layout, unscaled. */
	public float w = 40, h = 14;

	protected HudModule(String id, String name, Cost cost, Risk risk, boolean on, float px, float py, String desc) {
		this(id, name, Category.HUD, cost, risk, on, px, py, desc);
	}

	protected HudModule(String id, String name, Category category, Cost cost, Risk risk, boolean on, float px, float py, String desc) {
		super(id, name, category, cost, risk, on, desc);
		x = num("x", "Horizontal position", px, 0, 1, 0.0001, "");
		y = num("y", "Vertical position", py, 0, 1, 0.0001, "");
		scale = num("scale", "Size", 1, 0.5, 2.5, 0.05, "x");
		back = choice("background", "Background", 1, "None", "Flat", "Glass");
		color = color("color", "Text colour", 0xFFECEEFF);
		anchor = choice("anchor", "Anchor point", 0, ANCHORS);
		own = bool("own_style", "Own style for this part", false);
		fill = color("own_fill", "Background colour", 0xFF10122A);
		fillStrength = num("own_fill_strength", "Background strength", 55, 0, 100, 1, "%");
		radius = num("own_radius", "Corner radius", 5, 0, 16, 1, "");
		padding = num("own_padding", "Padding", 0, 0, 10, 1, "");
		border = num("own_border", "Border", 0, 0, 3, 0.1, "");
		borderColor = color("own_border_color", "Border colour", 0x60FFFFFF);
		shadow = bool("own_shadow", "Shadow", false);
		opacity = num("own_opacity", "Opacity", 100, 20, 100, 1, "%");
		for (Setting s : new Setting[]{fill, fillStrength, radius, padding, border, borderColor, shadow, opacity}) s.shown = () -> own.v;
	}

	/** Before the editor reads the place, and after it changed it. Only for parts whose place is kept elsewhere. */
	void load(float vw, float vh) {
	}

	void store(float vw, float vh) {
	}

	/** Left edge of the part on a screen of this size. */
	public float left(float vw) {
		return Snap.place(x.v, vw, w * scale(), anchor.v == 0 ? -1 : (anchor.v - 1) % 3 / 2f);
	}

	public float top(float vh) {
		return Snap.place(y.v, vh, h * scale(), anchor.v == 0 ? -1 : (anchor.v - 1) / 3 / 2f);
	}

	/** Puts the upper left corner here. Finer than the slider step, so parts line up exactly. */
	void put(float px, float py, float vw, float vh) {
		x.v = Snap.share(px, vw, w * scale(), anchor.v == 0 ? -1 : (anchor.v - 1) % 3 / 2f);
		y.v = Snap.share(py, vh, h * scale(), anchor.v == 0 ? -1 : (anchor.v - 1) / 3 / 2f);
	}

	/** Background, border and shadow in the chosen style, then the part itself. Padding grows outwards only. */
	void frame(Draw d, boolean demo) {
		HudStyle all = HudStyle.module;
		int style = own.v ? 6 : all == null ? 0 : all.style.v;
		// kind of background (0 none, 1 flat, 2 glass), its colour, corners, padding, border
		int kind = back.v, tint = Theme.glass(back.v == 2 ? 0x90 : 0x8C), line = 0;
		float r = back.v == 2 ? 6 : 5, pad = 0, edge = 0, alpha = all == null ? 1 : all.opacity.f() / 100;
		boolean shade = false;
		switch (style) {
			case 1 -> kind = 0; // Minimal
			case 2 -> { // Glass
				kind = 2;
				tint = Theme.glass(0x90);
				r = 8;
				pad = 1;
			}
			case 3 -> { // Compact
				kind = 1;
				tint = Theme.glass(0x80);
				r = 2;
				pad = -1;
			}
			case 4 -> { // Modern
				kind = 2;
				tint = Theme.glass(0xA0);
				r = 10;
				pad = 3;
				edge = 0.8f;
				line = Theme.alpha(Theme.accent, 0.55f);
				shade = true;
			}
			case 5 -> { // Classic
				kind = 1;
				tint = 0x90000000;
				r = 0;
				pad = 1;
			}
			case 6 -> { // the values of the part, or of the HUD style module
				boolean mine = own.v;
				kind = (mine ? fillStrength : all.fillStrength).v <= 0 ? 0 : back.v == 2 ? 2 : 1;
				tint = (mine ? fill : all.fill).v & 0xFFFFFF | (int) Math.round((mine ? fillStrength : all.fillStrength).v * 2.55) << 24;
				r = (mine ? radius : all.radius).f();
				pad = (mine ? padding : all.padding).f();
				edge = (mine ? border : all.border).f();
				line = (mine ? borderColor : all.borderColor).v;
				shade = (mine ? shadow : all.shadow).v;
				if (mine) alpha = opacity.f() / 100;
			}
			default -> {
			}
		}
		float before = d.alpha, px = -pad, py = -pad, pw = w + 2 * pad, ph = h + 2 * pad;
		d.alpha = before * alpha;
		try {
			if (shade) d.glow(px, py + 2, pw, ph, r, 8, 0x90000010);
			if (kind == 1) d.rect(px, py, pw, ph, r, tint);
			else if (kind == 2) d.glass(px, py, pw, ph, r, tint);
			if (edge > 0) d.ring(px, py, pw, ph, r, edge, line);
			if (kind != 0) Fx.draw(d, Fx.On.HUD, px, py, pw, ph, r);
			paint(d, demo);
		} finally {
			d.alpha = before;
		}
	}

	public float scale() {
		return scale.f();
	}

	public void scaleBy(double d) {
		scale.set(scale.v + d);
	}

	/** Place and size as they came, also for parts whose place their own module keeps. */
	void resetPlace() {
		Module m = subject();
		for (String id : java.util.List.of("x", "y", "scale", "anchor", "move_x", "move_y", "off_x", "off_y", "off_scale", "width", "height", "size")) {
			Setting s = m.setting(id);
			if (s != null) s.reset();
		}
	}

	/** Sets w and h. Return false to hide the part this frame. demo = the editor is open and wants something to show. */
	protected abstract boolean layout(Draw d, boolean demo);

	/** Draws at 0,0. */
	protected abstract void paint(Draw d, boolean demo);

	/** The module whose settings the editor shows. */
	protected Module subject() {
		return this;
	}

	protected static Minecraft mc() {
		return Minecraft.getInstance();
	}
}
