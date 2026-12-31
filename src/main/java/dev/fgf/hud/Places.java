package dev.fgf.hud;

import dev.fgf.FgfClient;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Modules;
import dev.fgf.core.Setting;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;

/**
 * Place and size of every part of the game's own HUD, and the looks of hearts and hunger.
 * Nothing changes while a part keeps its defaults: the game draws, we only move the pose around it.
 */
public final class Places extends Module {
	public static Places self;
	public static final int LIFE = 0, ARMOR = 1, FOOD = 2, AIR = 3, MOUNT = 4, XP_BAR = 5, XP_NUMBER = 6, ITEM = 7, ACTION = 8, BOSS = 9;
	private static final String[] NAMES = {"Hearts", "Armor", "Hunger", "Air bubbles", "Mount hearts", "Experience bar", "Experience level", "Name of the held item", "Action bar text", "Boss bar"};
	private static final String[] IDS = {"life", "armor", "food", "air", "mount", "xp_bar", "xp_number", "item", "action", "boss"};
	public static final String[] STYLES = {"Vanilla", "Glossy", "Outline", "Gem", "Minimal"};
	private static final Identifier[] HEART_SHEET = new Identifier[5], FOOD_SHEET = new Identifier[5];
	private static final Map<Identifier, Integer> KINDS = new HashMap<>();

	static {
		for (int i = 1; i < 5; i++) {
			HEART_SHEET[i] = FgfClient.id("textures/gui/hud/hearts_" + STYLES[i].toLowerCase() + ".png");
			FOOD_SHEET[i] = FgfClient.id("textures/gui/hud/food_" + STYLES[i].toLowerCase() + ".png");
		}
	}

	public final Setting.Choice hearts = choice("hearts", "Heart style", 0, STYLES), hunger = choice("hunger", "Hunger style", 0, STYLES);
	public final Setting.Bool soft = bool("soft", "Soft animation when your life changes", true);
	public final Place[] part = new Place[NAMES.length];
	/** Health and the hearts that changed, for the animation. */
	private float lastLife = -1;
	private int low, high, direction, baseX, baseY, line;
	private long changed;

	public static final class Place {
		public final int kind;
		public final Setting.Num moveX, moveY, scale;
		public final Setting.Bool show;

		Place(Places m, int kind) {
			this.kind = kind;
			String id = IDS[kind], name = NAMES[kind];
			show = m.bool(id + "_show", name + ": show", true);
			moveX = m.num(id + "_x", name + ": move sideways", 0, -600, 600, 1, "");
			moveY = m.num(id + "_y", name + ": move up and down", 0, -600, 600, 1, "");
			scale = m.num(id + "_scale", name + ": size", 1, 0.5, 2.5, 0.05, "x");
		}

		public String name() {
			return NAMES[kind];
		}

		/** Where the game draws this part when nothing was changed, in its own units. */
		public float left(int gw, int gh) {
			return switch (kind) {
				case LIFE, ARMOR, XP_BAR, BOSS -> gw / 2f - 91;
				case FOOD, AIR, MOUNT -> gw / 2f + 10;
				case XP_NUMBER -> gw / 2f - 10;
				case ITEM -> gw / 2f - 50;
				default -> gw / 2f - 70;
			};
		}

		public float top(int gw, int gh) {
			return switch (kind) {
				case LIFE, FOOD, MOUNT -> gh - 39;
				case ARMOR, AIR -> gh - 49;
				case XP_BAR -> gh - 29;
				case XP_NUMBER -> gh - 35;
				case ITEM -> gh - 59 + (Minecraft.getInstance().gameMode != null && !Minecraft.getInstance().gameMode.canHurtPlayer() ? 14 : 0);
				case ACTION -> gh - 68;
				default -> 12;
			};
		}

		public float width() {
			return switch (kind) {
				case LIFE, ARMOR, FOOD, AIR, MOUNT -> 81;
				case XP_BAR, BOSS -> 182;
				case XP_NUMBER -> 20;
				case ITEM -> 100;
				default -> 140;
			};
		}

		public float height() {
			return switch (kind) {
				case XP_BAR -> 5;
				case XP_NUMBER -> 8;
				case ITEM, ACTION -> 10;
				case BOSS -> 19;
				default -> 9;
			};
		}

		public void reset() {
			show.reset();
			moveX.reset();
			moveY.reset();
			scale.reset();
		}

		/** Starts the move and the size around the game's own drawing. False: the part is hidden, draw nothing. */
		public boolean begin(GuiGraphics g) {
			if (!show.v) return false;
			float s = scale.f(), mx = moveX.f(), my = moveY.f();
			if (s == 1 && mx == 0 && my == 0) {
				g.pose().pushMatrix();
				return true;
			}
			float l = left(g.guiWidth(), g.guiHeight()), t = top(g.guiWidth(), g.guiHeight());
			g.pose().pushMatrix();
			g.pose().translate(l + mx, t + my);
			g.pose().scale(s, s);
			g.pose().translate(-l, -t);
			return true;
		}

		public void end(GuiGraphics g) {
			g.pose().popMatrix();
		}
	}

	public Places() {
		super("hud_parts", "Hearts, hunger and HUD parts", Category.HUD, Cost.NONE, Risk.SAFE, true,
				"Style of hearts and hunger, and place and size of every part of the game's HUD. Move them in the HUD editor. Vanilla stays the default.");
		self = this;
		for (int i = 0; i < part.length; i++) {
			if (i == 0) group("Hearts and hunger");
			part[i] = new Place(this, i);
		}
	}

	public static void register() {
		Modules.add(new Places());
	}

	public static Place of(int kind) {
		return self.part[kind];
	}

	// ---- hearts and hunger ----

	/** Once per frame, before the hearts: notes where they stand and what changed. */
	public static void heartsBegin(Player p, int x, int y, int lineHeight) {
		var m = self;
		if (m == null) return;
		m.baseX = x;
		m.baseY = y;
		m.line = Math.max(1, lineHeight);
		float now = p.getHealth();
		if (m.lastLife >= 0 && Math.abs(now - m.lastLife) >= 0.5f) {
			m.low = (int) Math.floor(Math.min(now, m.lastLife) / 2);
			m.high = (int) Math.ceil(Math.max(now, m.lastLife) / 2);
			m.direction = now < m.lastLife ? -1 : 1;
			m.changed = System.nanoTime();
		}
		m.lastLife = now;
	}

	/** Bits: type 0 container, 1 normal, 2 poisoned, 3 withered, 4 absorbing, 5 frozen, then 8 half, 16 blinking, 32 hardcore. -1: not a heart. */
	private static int kind(Identifier sprite) {
		Integer k = KINDS.get(sprite);
		if (k != null) return k;
		String s = sprite.getPath();
		int v = -1;
		if (s.startsWith("hud/heart/") && !s.contains("vehicle")) {
			v = s.contains("container") ? 0 : s.contains("poisoned") ? 2 : s.contains("withered") ? 3 : s.contains("absorbing") ? 4 : s.contains("frozen") ? 5 : 1;
			if (s.contains("half")) v |= 8;
			if (s.contains("blinking")) v |= 16;
			if (s.contains("hardcore")) v |= 32;
		} else if (s.startsWith("hud/food_")) {
			v = 64 | (s.contains("empty") ? 0 : s.contains("half") ? 1 : 2) | (s.contains("hunger") ? 8 : 0);
		}
		KINDS.put(sprite, v);
		return v;
	}

	/** True when the heart was drawn here, in our style or with the soft move. */
	public static boolean heart(GuiGraphics g, RenderPipeline pipe, Identifier sprite, int x, int y) {
		var m = self;
		if (m == null || !m.on()) return false;
		int k = kind(sprite);
		if (k < 0 || k >= 64) return false;
		int style = m.hearts.v;
		float s = 1;
		if (m.soft.v && m.changed != 0) {
			int col = Math.round((x - m.baseX) / 8f), row = Math.round((m.baseY - y) / (float) m.line);
			int i = Math.max(0, row) * 10 + col;
			float age = (System.nanoTime() - m.changed) / 1e6f - (i - m.low) * 22;
			if (i >= m.low && i < m.high && age > 0 && age < 420) s = 1 + 0.3f * m.direction * (float) Math.sin(Math.PI * age / 420);
		}
		if (style == 0 && s == 1) return false;
		g.pose().pushMatrix();
		g.pose().translate(x + 4.5f, y + 4.5f);
		g.pose().scale(s, s);
		if (style == 0) g.blitSprite(pipe, sprite, -4, -4, 9, 9);
		else {
			int type = k & 7, col = type == 0 ? (k >> 5 & 1) * 2 + (k >> 4 & 1) : (k >> 5 & 1) * 4 + (k >> 4 & 1) * 2 + (k >> 3 & 1);
			g.blit(RenderPipelines.GUI_TEXTURED, HEART_SHEET[style], -4, -4, col * 9, type * 9, 9, 9, 72, 54);
		}
		g.pose().popMatrix();
		return true;
	}

	/** One drumstick: empty, half or full, with the hunger look when the effect is on. */
	public static boolean food(GuiGraphics g, Identifier sprite, int x, int y) {
		var m = self;
		if (m == null || !m.on() || m.hunger.v == 0) return false;
		int k = kind(sprite);
		if (k < 64) return false;
		g.blit(RenderPipelines.GUI_TEXTURED, FOOD_SHEET[m.hunger.v], x, y, (k & 3) * 9, (k >> 3 & 1) * 9, 9, 9, 27, 18);
		return true;
	}
}
