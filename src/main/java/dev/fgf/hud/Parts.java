package dev.fgf.hud;

import dev.fgf.core.Module.Cost;
import dev.fgf.core.Module.Risk;
import dev.fgf.core.Modules;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import dev.fgf.perf.FrameStats;
import dev.fgf.ui.Draw;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Spring;
import dev.fgf.ui.Theme;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** The HUD parts. Texts are built once per tick, not per frame. */
public final class Parts {
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	/** Every piece that can be shown, and the part that shows only this one. */
	private static final EquipmentSlot[] PIECES = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
	private static final String[] PIECE_NAMES = {"helmet", "chestplate", "leggings", "boots", "main hand", "offhand"}, PIECE_IDS = {"hud_helmet", "hud_chestplate", "hud_leggings", "hud_boots", "hud_mainhand", "hud_offhand"};
	private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

	private Parts() {
	}

	/** "Label value" in one small pill. */
	static final class Line extends HudModule {
		private final String label;
		private final Supplier<String> value;
		private String text = "";

		Line(String id, String name, String label, boolean on, Risk risk, float px, float py, String desc, Supplier<String> value) {
			super(id, name, Cost.NONE, risk, on, px, py, desc);
			this.label = label;
			this.value = value;
		}

		@Override
		public void tick() {
			if (mc().player == null) return;
			String s = value.get();
			text = s == null ? "" : s;
		}

		@Override
		protected boolean layout(Draw d, boolean demo) {
			if (text.isEmpty() && !demo) return false;
			w = Hud.labelWidth(d, label, text.isEmpty() ? "-" : text) + 14;
			h = 17;
			return true;
		}

		@Override
		protected void paint(Draw d, boolean demo) {
			Hud.label(d, label, text.isEmpty() ? "-" : text, 7, 3.2f, color.v);
		}
	}

	private static final class Fps extends HudModule {
		private final Setting.Bool detail = bool("detail", "Min, max and 1% low", true);
		private final Setting.Bool graph = bool("graph", "Frame time graph", false);
		private String fps = "0", low = "";

		Fps() {
			super("hud_fps", "FPS", Cost.NONE, Risk.SAFE, true, 1, 0.012f, "Measured frame rate, twice per second. Never estimated.");
		}

		@Override
		public void tick() {
			fps = Integer.toString(dev.fgf.perf.FakeFps.shown(FrameStats.fps));
			low = T.t("min") + " " + FrameStats.min + "  " + T.t("max") + " " + FrameStats.max + "  1% " + FrameStats.low1;
		}

		@Override
		protected boolean layout(Draw d, boolean demo) {
			w = Math.max(Hud.labelWidth(d, "FPS", fps) + 14, detail.v ? d.width(SdfFont.TEXT, low, 7) + 14 : 0);
			if (graph.v) w = Math.max(w, 114);
			h = 17 + (detail.v ? 10 : 0) + (graph.v ? 28 : 0);
			return true;
		}

		@Override
		protected void paint(Draw d, boolean demo) {
			Hud.label(d, "FPS", fps, 7, 3.2f, color.v);
			if (detail.v) d.text(SdfFont.TEXT, low, 7, 15.5f, 7, Theme.MUTED);
			if (!graph.v) return;
			float base = h - 4, avg = Math.max(0.05f, FrameStats.frameMs);
			for (int i = 0; i < 100; i++) {
				float ms = FrameStats.ms(i), bar = Math.min(24, ms / avg * 8);
				d.rect(7 + (99 - i), base - bar, 1, bar, 0, ms > avg * 2.5f ? Theme.BAD : ms > avg * 1.5f ? Theme.WARN : Theme.accent);
			}
		}
	}

	private static final class Info extends HudModule {
		private final Setting.Bool biome = bool("biome", "Biome", true), dir = bool("direction", "Direction", true), nether = bool("nether", "Nether coordinates", false),
				time = bool("time", "World time", true);
		private final List<String> labels = new ArrayList<>(), values = new ArrayList<>();

		Info() {
			super("hud_info", "Coordinates and biome", Cost.NONE, Risk.INFO, true, 0.004f, 0.12f, "Position, biome, facing and world time. All values vanilla shows on F3.");
		}

		private void add(String l, String v) {
			labels.add(l);
			values.add(v);
		}

		@Override
		public void tick() {
			var p = mc().player;
			var level = mc().level;
			if (p == null || level == null) return;
			labels.clear();
			values.clear();
			if (p.isReducedDebugInfo()) { // the server hides coordinates, so do we
				add("XYZ", "-");
				return;
			}
			BlockPos b = p.blockPosition();
			add("XYZ", b.getX() + " " + b.getY() + " " + b.getZ());
			if (nether.v) {
				boolean in = level.dimension() == net.minecraft.world.level.Level.NETHER;
				add(in ? "Overworld" : "Nether", (in ? b.getX() * 8 : Math.floorDiv(b.getX(), 8)) + " " + (in ? b.getZ() * 8 : Math.floorDiv(b.getZ(), 8)));
			}
			if (biome.v) level.getBiome(b).unwrapKey().ifPresent(k -> add("Biome",
					net.minecraft.network.chat.Component.translatable("biome." + k.identifier().getNamespace() + "." + k.identifier().getPath()).getString()));
			if (dir.v) add("Facing", T.t(switch (p.getDirection()) {
				case NORTH -> "North";
				case SOUTH -> "South";
				case WEST -> "West";
				default -> "East";
			}));
			if (time.v) {
				long t = (dev.fgf.view.Extras.worldTime(level) + 6000) % 24000;
				add("Time", String.format("%02d:%02d", t / 1000, t % 1000 * 60 / 1000));
			}
		}

		@Override
		protected boolean layout(Draw d, boolean demo) {
			w = 40;
			for (int i = 0; i < labels.size(); i++) w = Math.max(w, Hud.labelWidth(d, labels.get(i), values.get(i)) + 14);
			h = 5 + labels.size() * 12.5f;
			return !labels.isEmpty();
		}

		@Override
		protected void paint(Draw d, boolean demo) {
			for (int i = 0; i < labels.size(); i++) Hud.label(d, labels.get(i), values.get(i), 7, 3.2f + i * 12.5f, color.v);
		}
	}

	/** Item icon with a short text next to it. */
	private abstract static class Stacks extends HudModule {
		protected final List<ItemStack> items = new ArrayList<>();
		protected final List<String> texts = new ArrayList<>();
		protected final List<Integer> colors = new ArrayList<>();
		/** What is left of each, 1 = new, below 0 = nothing that wears out. */
		private final List<Float> shares = new ArrayList<>();
		protected int look, tint;
		private final Setting.Bool row = bool("row", "Side by side", false);

		Stacks(String id, String name, Risk risk, boolean on, float px, float py, String desc) {
			super(id, name, Cost.LOW, risk, on, px, py, desc);
		}

		protected void clear() {
			items.clear();
			texts.clear();
			colors.clear();
			shares.clear();
		}

		protected void add(ItemStack s, String text, int c) {
			add(s, text, c, -1);
		}

		private void add(ItemStack s, String text, int c, float share) {
			shares.add(share);
			items.add(s);
			texts.add(text);
			colors.add(c);
		}

		private boolean bar(int i) {
			return look > 0 && shares.get(i) >= 0;
		}

		private boolean number(int i) {
			return !texts.get(i).isEmpty() && look != 1;
		}

		private float cell(Draw d, int i) {
			return 20 + (bar(i) ? 33 : 0) + (number(i) ? d.width(SdfFont.BOLD, texts.get(i), 9) + 5 : 0);
		}

		@Override
		protected boolean layout(Draw d, boolean demo) {
			if (items.isEmpty()) {
				if (!demo) return false;
				w = 50;
				h = 20;
				return true;
			}
			w = 0;
			for (int i = 0; i < items.size(); i++) w = row.v ? w + cell(d, i) : Math.max(w, cell(d, i));
			w += 4;
			h = row.v ? 20 : items.size() * 18 + 2;
			return true;
		}

		@Override
		protected void paint(Draw d, boolean demo) {
			if (items.isEmpty()) d.text(SdfFont.TEXT, T.t(name), 5, 5, 7.5f, Theme.FAINT);
			float x = 3, y = 2;
			for (int i = 0; i < items.size(); i++) {
				float tx = x + 19;
				if (bar(i)) {
					float share = shares.get(i);
					d.rect(tx, y + 6, 30, 4, 2, 0x80000000);
					d.rect(tx, y + 6, Math.max(1.5f, 30 * share), 4, 2, wear(share));
					tx += 33;
				}
				if (number(i)) d.text(SdfFont.BOLD, texts.get(i), tx, y + 3, 9, colors.get(i));
				if (row.v) x += cell(d, i);
				else y += 18;
			}
			d.flush();
			x = 3;
			y = 2;
			for (int i = 0; i < items.size(); i++) {
				d.g.pose().pushMatrix();
				d.g.pose().translate(x, y);
				d.g.renderItem(items.get(i), 0, 0);
				d.g.pose().popMatrix();
				if (row.v) x += cell(d, i);
				else y += 18;
			}
		}

		protected void durability(ItemStack s, boolean percent, int normal) {
			if (s.isEmpty()) return;
			if (!s.isDamageableItem()) {
				add(s, s.getCount() > 1 ? Integer.toString(s.getCount()) : "", normal);
				return;
			}
			int left = s.getMaxDamage() - s.getDamageValue();
			float share = left / (float) s.getMaxDamage();
			int c = tint == 1 ? wear(share) : tint == 2 ? normal : share > 0.5f ? normal : share > 0.2f ? Theme.WARN : Theme.BAD;
			add(s, percent ? Math.round(share * 100) + "%" : Integer.toString(left), c, share);
		}

		/** From red over yellow to green, with what is left. */
		private static int wear(float share) {
			return 0xFF000000 | net.minecraft.util.Mth.hsvToRgb(Math.clamp(share, 0, 1) / 3, 0.75f, 1);
		}
	}

	private static final class Armor extends Stacks {
		private final Setting.Bool percent = bool("percent", "Show percent", true);
		private final Setting.Choice style = choice("look", "Style", 0, "Numbers", "Bars", "Bars and numbers"), how = choice("tint", "Colour of the number", 0, "Only when low", "Follows the durability", "Always the same");
		private final EquipmentSlot[] slots;
		/** Only in the part for everything: which pieces it shows. */
		private final Setting.Bool[] show;

		Armor() {
			super("hud_armor", "Armor durability", Risk.INFO, true, 0.996f, 0.95f, "Your own armor and hands with what is left of them. A piece that has its own part on the screen is left out here.");
			slots = PIECES;
			show = new Setting.Bool[PIECES.length];
			for (int i = 0; i < PIECES.length; i++) show[i] = bool("show_" + PIECES[i].getName(), "Show: " + PIECE_NAMES[i], i < 4);
		}

		/** One piece on its own, to put wherever you like. */
		Armor(String id, String name, float px, float py, EquipmentSlot slot) {
			super(id, name, Risk.INFO, false, px, py, "Only this one, movable on its own.");
			slots = new EquipmentSlot[]{slot};
			show = null;
		}

		@Override
		public void tick() {
			clear();
			look = style.v;
			tint = how.v;
			if (mc().player != null) for (int i = 0; i < slots.length; i++) if (show == null || show[i].v && !dev.fgf.core.Modules.get(PIECE_IDS[i]).on()) durability(mc().player.getItemBySlot(slots[i]), percent.v, color.v);
		}
	}

	/** A sound each time you are hit while a piece of your armor is almost broken. */
	private static final class Alarm extends dev.fgf.core.Module {
		private static final net.minecraft.sounds.SoundEvent[] SOUNDS = {sound("alarm"), sound("crack"), sound("bell")};
		private final Setting.Choice kind = choice("sound", "Sound", 0, "Alarm", "Cracking metal", "Bell");
		private final Setting.Num below = num("below", "Warn below", 3, 1, 50, 1, " %"), volume = num("volume", "Volume", 80, 10, 100, 5, " %");
		private int hurt, heard = -1;

		Alarm() {
			super("armor_alarm", "Armor break warning", dev.fgf.core.Category.HUD, Cost.NONE, Risk.INFO, true, "Plays a warning on every hit you take while a piece of your armor is about to break.");
		}

		private static net.minecraft.sounds.SoundEvent sound(String name) {
			return net.minecraft.sounds.SoundEvent.createVariableRangeEvent(dev.fgf.FgfClient.id("armor." + name));
		}

		private void play() {
			mc().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SOUNDS[kind.v], 1, volume.f() / 100));
		}

		@Override
		public void tick() {
			var p = mc().player;
			if (p == null) {
				heard = -1;
				return;
			}
			if (heard >= 0 && heard != kind.v) play(); // picking a sound lets you hear it
			heard = kind.v;
			int now = p.hurtTime;
			if (now > hurt) for (EquipmentSlot s : ARMOR) {
				ItemStack i = p.getItemBySlot(s);
				if (i.isDamageableItem() && (i.getMaxDamage() - i.getDamageValue()) * 100f / i.getMaxDamage() <= below.f()) {
					play();
					break;
				}
			}
			hurt = now;
		}
	}

	private static final class Held extends Stacks {
		private final Setting.Bool percent = bool("percent", "Show percent", false);

		Held() {
			super("hud_held", "Held items", Risk.INFO, false, 0.865f, 0.95f, "Main hand and offhand with durability or count.");
		}

		@Override
		public void tick() {
			clear();
			if (mc().player == null) return;
			durability(mc().player.getMainHandItem(), percent.v, color.v);
			durability(mc().player.getOffhandItem(), percent.v, color.v);
		}
	}

	private static final class Effects extends HudModule {
		private record Row(net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> kind, String name, String level, String time, int left, boolean good) {
		}

		private final Setting.Choice look = choice("look", "Style", 0, "List", "Icons with time", "Icons only", "Compact list"), way = choice("way", "Direction", 0, "Below each other", "Side by side"), order = choice("order", "Order", 0, "Longest first", "Shortest first", "Good ones first");
		private final Setting.Bool names = bool("names", "Name", true), levels = bool("levels", "Level", true), times = bool("times", "Remaining time", true), bar = bool("bar", "Bar for the time", true), tint = bool("tint", "Name in the colour of the effect", false),
				blink = bool("blink", "Blink before the end", true), beacon = bool("beacon", "Show effects of beacons", true), bad = bool("bad", "Red edge on bad effects", true);
		private final Setting.Num icon = num("icon", "Icon size", 18, 10, 32, 1, ""), gap = num("gap", "Space between", 5, 0, 16, 1, ""), warn = num("warn", "Warn before the end", 10, 0, 60, 1, " s");
		private final java.util.Map<net.minecraft.world.effect.MobEffect, Integer> longest = new java.util.IdentityHashMap<>();
		private List<Row> rows = List.of();
		private static final List<Row> DEMO = List.of(new Row(net.minecraft.world.effect.MobEffects.STRENGTH, "Strength", "II", "1:28", 1760, true), new Row(net.minecraft.world.effect.MobEffects.SPEED, "Speed", "II", "0:52", 1040, true),
				new Row(net.minecraft.world.effect.MobEffects.POISON, "Poison", "", "0:07", 140, false));

		Effects() {
			super("hud_effects", "Potion effects", Cost.LOW, Risk.INFO, true, 0.996f, 0.113f, "Your own effects with level and remaining time. Four styles, every part can be switched off.");
		}

		private static String roman(int n) {
			String[] r = {"", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
			return n >= 0 && n < r.length ? r[n] : Integer.toString(n + 1);
		}

		@Override
		public void tick() {
			if (mc().player == null) {
				rows = List.of();
				return;
			}
			var all = new ArrayList<Row>();
			for (MobEffectInstance e : mc().player.getActiveEffects()) {
				if (!e.showIcon() || e.isAmbient() && !beacon.v) continue;
				int left = e.isInfiniteDuration() ? Integer.MAX_VALUE : e.getDuration();
				var kind = e.getEffect().value();
				longest.merge(kind, left, Math::max);
				all.add(new Row(e.getEffect(), kind.getDisplayName().getString(), roman(e.getAmplifier()), MobEffectUtil.formatDuration(e, 1, mc().level.tickRateManager().tickrate()).getString(), left, kind.isBeneficial()));
			}
			longest.keySet().removeIf(k -> all.stream().noneMatch(r -> r.kind.value() == k));
			all.sort(switch (order.v) {
				case 0 -> java.util.Comparator.comparingInt((Row r) -> r.left).reversed();
				case 1 -> java.util.Comparator.comparingInt(Row::left);
				default -> java.util.Comparator.comparing((Row r) -> !r.good).thenComparing(java.util.Comparator.comparingInt(Row::left).reversed());
			});
			rows = all;
		}

		private String title(Row r) {
			return ((names.v ? r.name : "") + (levels.v && !r.level.isEmpty() ? " " + r.level : "")).trim();
		}

		private float wide(Draw d, Row r) {
			float i = icon.f();
			return switch (look.v) {
				case 0 -> i + 6 + Math.max(d.width(SdfFont.BOLD, title(r), 8.5f), times.v ? d.width(SdfFont.TEXT, r.time, 7.5f) : 0);
				case 1 -> Math.max(i, d.width(SdfFont.BOLD, r.time, 7.5f));
				case 2 -> i;
				default -> i * 0.62f + 5 + d.width(SdfFont.BOLD, title(r), 8.5f) + (times.v ? 7 + d.width(SdfFont.TEXT, r.time, 8.5f) : 0);
			};
		}

		private float tall() {
			float i = icon.f();
			return (look.v == 0 ? Math.max(i, 20) : look.v == 1 ? i + (times.v ? 10 : 0) : look.v == 2 ? i : Math.max(11, i * 0.62f)) + (bar.v ? 3 : 0);
		}

		private List<Row> shown(boolean demo) {
			return demo && rows.isEmpty() ? DEMO : rows;
		}

		@Override
		protected boolean layout(Draw d, boolean demo) {
			var all = shown(demo);
			w = h = 0;
			for (Row r : all) if (way.v == 0) w = Math.max(w, wide(d, r));
			else w += wide(d, r) + gap.f();
			w += way.v == 0 ? 6 : 6 - gap.f();
			h = way.v == 0 ? all.size() * (tall() + gap.f()) - gap.f() + 6 : tall() + 6;
			return !all.isEmpty();
		}

		@Override
		protected void paint(Draw d, boolean demo) {
			float at = 3, i = icon.f(), high = tall(), all = d.alpha;
			boolean right = way.v == 0 && x.v > 0.6 && look.v != 0 && look.v != 3; // icons keep to the edge of the screen
			for (int pass = 0; pass < 2; pass++) { // vanilla sprites come after our own batch
				at = 3;
				for (Row r : shown(demo)) {
					float wd = wide(d, r), px = way.v == 0 ? right ? w - 3 - wd : 3 : at, py = way.v == 0 ? at : 3, s = look.v == 3 ? i * 0.62f : i, ix = look.v == 1 ? px + (wd - s) / 2 : px;
					at += way.v == 0 ? high + gap.f() : wd + gap.f();
					boolean soon = r.left < warn.f() * 20;
					float a = soon && blink.v ? 0.45f + 0.55f * Math.abs((float) Math.sin(System.nanoTime() / 1e9 * 5)) : 1;
					if (pass == 1) {
						d.g.pose().pushMatrix();
						d.g.pose().translate(ix, py);
						d.g.pose().scale(s / 18, s / 18);
						d.g.blitSprite(RenderPipelines.GUI_TEXTURED, Gui.getMobEffectSprite(r.kind), 0, 0, 18, 18, net.minecraft.util.ARGB.white(a * all));
						d.g.pose().popMatrix();
						continue;
					}
					int own = 0xFF000000 | r.kind.value().getColor(), ink = tint.v ? Theme.mix(own, 0xFFFFFFFF, 0.35f) : color.v, late = soon ? Theme.BAD : Theme.MUTED;
					if (bad.v && !r.good) d.ring(ix - 1.5f, py - 1.5f, s + 3, s + 3, 4, 1, Theme.BAD);
					if (look.v == 0) {
						boolean two = times.v && !title(r).isEmpty();
						d.text(SdfFont.BOLD, title(r), px + s + 6, py + (two ? 0 : s / 2 - 5), 8.5f, ink);
						if (times.v) d.text(SdfFont.TEXT, r.time, px + s + 6, py + (two ? 10 : s / 2 - 4), 7.5f, late);
					} else if (look.v == 1 && times.v) d.center(SdfFont.BOLD, r.time, px + wd / 2, py + s + 1.5f, 7.5f, soon ? Theme.BAD : color.v);
					else if (look.v == 3) {
						d.text(SdfFont.BOLD, title(r), px + s + 5, py + s / 2 - 5, 8.5f, ink);
						if (times.v) d.text(SdfFont.TEXT, r.time, px + wd - d.width(SdfFont.TEXT, r.time, 8.5f), py + s / 2 - 5, 8.5f, late);
					}
					if (bar.v && r.left != Integer.MAX_VALUE) {
						float full = longest.getOrDefault(r.kind.value(), 1800), k = Math.clamp(r.left / Math.max(1, full), 0, 1);
						d.rect(px, py + high - 2, wd, 1.6f, 0.8f, Theme.wash(0x30));
						d.rect(px, py + high - 2, wd * k, 1.6f, 0.8f, soon ? Theme.BAD : own);
					}
				}
				if (pass == 0) d.flush();
			}
		}
	}

	private static final class Keys extends HudModule {
		private final Setting.Bool mouse = bool("mouse", "Mouse buttons", true), space = bool("space", "Space bar", true), cps = bool("cps", "Clicks per second inside the mouse keys", true), ripple = bool("ripple", "Light ripple when pressed", true);
		private final Setting.Color on = color("pressed", "Pressed colour", 0xFF00C8FF);
		private final Setting.Choice look = choice("look", "Key style", 0, "Soft", "Flat", "Outline", "Keycap", "Text only");
		private final Spring[] springs = new Spring[7];
		private final long[] pressedAt = new long[7];
		private final boolean[] was = new boolean[7];
		private long last;

		Keys() {
			super("hud_keys", "Keystrokes", Cost.LOW, Risk.INFO, false, 0.996f, 0.80f, "Shows which movement and mouse keys you press.");
			for (int i = 0; i < 7; i++) springs[i] = Spring.bouncy(0);
			back.v = 0;
		}

		@Override
		protected boolean layout(Draw d, boolean demo) {
			w = 70;
			h = 46 + (mouse.v ? 24 : 0) + (space.v ? 14 : 0);
			return true;
		}

		@Override
		protected void paint(Draw d, boolean demo) {
			var o = mc().options;
			long now = System.nanoTime();
			float dt = Math.min(0.1f, (now - last) / 1e9f);
			last = now;
			key(d, 0, o.keyUp, 24, 0, 22, 22, dt, null, null);
			key(d, 1, o.keyLeft, 0, 24, 22, 22, dt, null, null);
			key(d, 2, o.keyDown, 24, 24, 22, 22, dt, null, null);
			key(d, 3, o.keyRight, 48, 24, 22, 22, dt, null, null);
			float y = 48;
			if (mouse.v) {
				key(d, 4, o.keyAttack, 0, y, 34, 22, dt, "LMB", cps.v ? Clicks.left() + " CPS" : null);
				key(d, 5, o.keyUse, 36, y, 34, 22, dt, "RMB", cps.v ? Clicks.right() + " CPS" : null);
				y += 24;
			}
			if (space.v) key(d, 6, o.keyJump, 0, y, 70, 12, dt, "", null);
		}

		private void key(Draw d, int i, KeyMapping k, float x, float y, float kw, float kh, float dt, String text, String small) {
			boolean down = k.isDown();
			long now = System.nanoTime();
			if (down && !was[i]) pressedAt[i] = now;
			was[i] = down;
			float t = springs[i].to(down ? 1 : 0, dt), c = Math.clamp(t, 0, 1), sink = Math.clamp(t, 0, 1.15f);
			// the key goes down by up to 1.6 px and gets a little smaller; the keycap style shows its edge shrinking
			float in = 0.9f * sink, dy = 1.6f * sink, edge = look.v == 3 ? 2.2f * (1 - Math.min(1, sink)) : 0;
			float rx = x + in, ry = y + in + dy - edge, rw = kw - 2 * in, rh = kh - 2 * in - dy + edge;
			int fill = Theme.mix(Theme.glass(look.v == 1 ? 0xB0 : 0x8C), on.v, c);
			switch (look.v) {
				case 2 -> {
					d.rect(rx, ry, rw, rh, 5, Theme.mix(Theme.glass(0x30), on.v, c * 0.8f));
					d.ring(rx, ry, rw, rh, 5, 1.1f, Theme.mix(Theme.wash(0x70), on.v, c));
				}
				case 3 -> {
					d.rect(x, y + 2.2f, kw, kh - 2.2f, 5, Theme.glass(0xE0)); // the base the cap sits on
					d.rect(rx, ry, rw, rh - 0.5f, 4, Theme.mix(Theme.mix(Theme.glass(0xD0), 0xFFFFFFFF, 0.1f), on.v, c));
					d.ring(rx, ry, rw, rh - 0.5f, 4, 0.7f, Theme.LINE);
				}
				case 4 -> d.rect(rx, ry, rw, rh, 5, Theme.alpha(on.v, 0.35f * c));
				default -> {
					d.rect(rx, ry, rw, rh, look.v == 1 ? 2 : 5, fill);
					d.ring(rx, ry, rw, rh, look.v == 1 ? 2 : 5, 0.7f, Theme.LINE);
				}
			}
			if (ripple.v && pressedAt[i] != 0) {
				float age = (now - pressedAt[i]) / 320e6f;
				if (age < 1) {
					float g = 1 + 5 * age;
					d.ring(x - g, y - g, kw + 2 * g, kh + 2 * g, 5 + g, 1.1f, Theme.alpha(on.v, 0.55f * (1 - age) * (1 - age)));
				}
			}
			String s = text != null ? text : k.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT);
			float size = text == null ? 10 : small != null ? 7 : 7.5f;
			float mid = ry + rh / 2;
			if (!s.isEmpty()) d.center(SdfFont.BOLD, d.fit(SdfFont.BOLD, s, size, kw - 3), x + kw / 2, small != null ? ry + 3 : mid - size * 0.62f, size, color.v);
			else d.rect(x + kw / 2 - 12, mid - 0.7f, 24, 1.4f, 0.7f, color.v);
			if (small != null) d.center(SdfFont.TEXT, small, x + kw / 2, ry + rh - 9.5f, 6.5f, Theme.alpha(color.v, 0.75f));
		}
	}

	private static final class Compass extends HudModule {
		private static final String[] NAMES = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};

		Compass() {
			super("hud_compass", "Compass", Cost.NONE, Risk.SAFE, true, 0.5f, 0.012f, "A band with the directions and your waypoints.");
			back.v = 0;
		}

		@Override
		protected boolean layout(Draw d, boolean demo) {
			w = 220;
			h = 22;
			return true;
		}

		@Override
		protected void paint(Draw d, boolean demo) {
			var p = mc().player;
			if (p == null) return;
			float yaw = Mth.wrapDegrees(p.getViewYRot(mc().getDeltaTracker().getGameTimeDeltaPartialTick(true)));
			for (int a = 0; a < 360; a += 15) {
				float off = Mth.wrapDegrees(a - yaw);
				if (Math.abs(off) > 88) continue;
				float x = 110 + off * 1.22f, fade = 1 - Math.abs(off) / 88f;
				boolean main = a % 45 == 0;
				if (main) d.center(a % 90 == 0 ? SdfFont.BOLD : SdfFont.TEXT, NAMES[a / 45], x, a % 90 == 0 ? 3 : 4.5f, a % 90 == 0 ? 11 : 8, Theme.alpha(a == 180 ? Theme.accent : color.v, fade));
				else d.rect(x - 0.4f, 7, 0.8f, 5, 0.4f, Theme.alpha(Theme.MUTED, fade * 0.8f));
			}
			for (Waypoints.Point w : Waypoints.here()) {
				float off = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-(w.x() + 0.5 - p.getX()), w.z() + 0.5 - p.getZ())) - yaw);
				if (Math.abs(off) < 88) d.circle(110 + off * 1.22f, 19, 2, w.color());
			}
			d.rect(109.3f, 17, 1.4f, 4, 0.7f, Theme.accent);
		}
	}

	private static final class Health extends HudModule {
		private String text = "";
		private int col;

		Health() {
			super("hud_health", "Health as number", Cost.NONE, Risk.INFO, false, 0.38f, 0.90f, "Your own hearts as a number. Hidden where vanilla shows no health bar, never shows other players.");
		}

		@Override
		public void tick() {
			var p = mc().player;
			if (p == null || mc().gameMode == null || !mc().gameMode.canHurtPlayer()) {
				text = "";
				return;
			}
			float hp = p.getHealth() / 2, abs = p.getAbsorptionAmount() / 2;
			text = String.format(java.util.Locale.ROOT, "%.1f", hp) + (abs > 0 ? String.format(java.util.Locale.ROOT, " +%.1f", abs) : "");
			float s = p.getHealth() / Math.max(1, p.getMaxHealth());
			col = s > 0.6f ? color.v : s > 0.3f ? Theme.WARN : Theme.BAD;
		}

		@Override
		protected boolean layout(Draw d, boolean demo) {
			w = d.width(SdfFont.BOLD, text.isEmpty() ? "10.0" : text, 10) + 26;
			h = 17;
			return demo || !text.isEmpty();
		}

		@Override
		protected void paint(Draw d, boolean demo) {
			d.circle(9.3f, 7, 2.5f, Theme.BAD);
			d.circle(13.3f, 7, 2.5f, Theme.BAD);
			d.line(8.2f, 8.4f, 11.3f, 11.6f, 2.4f, Theme.BAD);
			d.line(14.4f, 8.4f, 11.3f, 11.6f, 2.4f, Theme.BAD);
			d.text(SdfFont.BOLD, text.isEmpty() ? "10.0" : text, 20, 2.8f, 10, col);
		}
	}

	private static int ping() {
		var c = mc().getConnection();
		PlayerInfo i = c == null || mc().player == null ? null : c.getPlayerInfo(mc().player.getUUID());
		return i == null ? 0 : i.getLatency();
	}

	private static Minecraft mc() {
		return Minecraft.getInstance();
	}

	public static void register() {
		Modules.add(new Fps());
		Modules.add(new Line("hud_ping", "Ping", "Ping", true, Risk.INFO, 0.004f, 0.012f, "Latency the server reports for you.", () -> mc().hasSingleplayerServer() ? null : ping() + " ms"));
		Modules.add(new Line("hud_players", "Player count", "Players", true, Risk.INFO, 0.004f, 0.048f, "Players in the player list of the server.",
				() -> mc().getConnection() == null ? null : Integer.toString(mc().getConnection().getOnlinePlayers().size())));
		Modules.add(new Line("hud_server", "Server address", "Server", false, Risk.INFO, 0.004f, 0.084f, "Address you are connected to.",
				() -> mc().getCurrentServer() == null ? null : mc().getCurrentServer().ip));
		Modules.add(new Line("hud_clock", "Clock", "Clock", true, Risk.SAFE, 1, 0.075f, "Time of your computer.", () -> LocalTime.now().format(CLOCK)));
		Modules.add(new Line("hud_day", "Day counter", "Day", true, Risk.INFO, 0.004f, 0.30f, "Days this world is old.", () -> Long.toString(dev.fgf.view.Extras.worldTime(mc().level) / 24000L)));
		Modules.add(new Line("hud_cps", "CPS counter", "CPS", false, Risk.INFO, 0.915f, 0.79f, "Counts your own clicks of the last second. Never clicks for you.", () -> Clicks.left() + " | " + Clicks.right()));
		Modules.add(new Info());
		Modules.add(new Armor());
		Modules.add(new Armor("hud_helmet", "Helmet durability", 0.93f, 0.83f, EquipmentSlot.HEAD));
		Modules.add(new Armor("hud_chestplate", "Chestplate durability", 0.93f, 0.87f, EquipmentSlot.CHEST));
		Modules.add(new Armor("hud_leggings", "Leggings durability", 0.93f, 0.91f, EquipmentSlot.LEGS));
		Modules.add(new Armor("hud_boots", "Boots durability", 0.93f, 0.95f, EquipmentSlot.FEET));
		Modules.add(new Armor("hud_mainhand", "Main hand durability", 0.865f, 0.91f, EquipmentSlot.MAINHAND));
		Modules.add(new Armor("hud_offhand", "Offhand durability", 0.865f, 0.95f, EquipmentSlot.OFFHAND));
		Modules.add(new Alarm());
		Modules.add(new Held());
		Modules.add(new Effects());
		Modules.add(new Keys());
		Modules.add(new Compass());
		Modules.add(new Health());
	}
}
