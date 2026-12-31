package dev.fgf.hud;

import dev.fgf.core.Config;
import dev.fgf.core.Module.Cost;
import dev.fgf.core.Module.Risk;
import dev.fgf.core.Modules;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import dev.fgf.perf.FrameStats;
import dev.fgf.ui.Draw;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** More displays. Like all others they only show what this player's own game knows about this player. */
public final class Extra {
	private static double walked;
	private static int jumps;
	private static boolean ground = true;

	private Extra() {
	}

	private static Minecraft mc() {
		return Minecraft.getInstance();
	}

	public static void register() {
		Modules.add(new Pack());
		Modules.add(new Pickups());
		Modules.add(new Graph());
		Modules.add(new Death());
		Modules.add(new Trip());
		Modules.add(new Parts.Line("hud_xp", "Points to the next level", "Next level", false, Risk.INFO, 0.30f, 0.94f, "Experience points that are missing for the next level.", () -> {
			var p = mc().player;
			return Integer.toString(Math.max(1, Mth.ceil(p.getXpNeededForNextLevel() * (1 - p.experienceProgress))));
		}));
		Modules.add(new Parts.Line("hud_light", "Light at your feet", "Light", false, Risk.INFO, 0.004f, 0.38f, "Light of blocks and light of the sky where you stand, as on the F3 screen.", () -> {
			var at = mc().player.blockPosition();
			return mc().level.getBrightness(LightLayer.BLOCK, at) + " / " + mc().level.getBrightness(LightLayer.SKY, at);
		}));
		Modules.add(new Parts.Line("hud_weather", "Weather", "Weather", false, Risk.INFO, 1, 0.25f, "Sun, rain or storm in the world you are in.", () -> T.t(mc().level.isThundering() ? "Storm" : mc().level.isRaining() ? "Rain" : "Clear")));
	}

	/** The main part of the own inventory as a small grid. */
	private static final class Pack extends HudModule {
		private final Setting.Bool empty = bool("empty", "Also when it is empty", false);

		Pack() {
			super("hud_inventory", "Inventory", Cost.LOW, Risk.INFO, false, 0.004f, 0.70f, "Your own inventory as a small grid, without opening it.");
		}

		@Override
		protected boolean layout(Draw d, boolean demo) {
			w = 9 * 18 + 8;
			h = 3 * 18 + 8;
			if (demo || empty.v) return true;
			var inv = mc().player.getInventory();
			for (int i = 9; i < 36; i++) if (!inv.getItem(i).isEmpty()) return true;
			return false;
		}

		@Override
		protected void paint(Draw d, boolean demo) {
			for (int i = 0; i < 27; i++) d.rect(4 + i % 9 * 18, 4 + i / 9 * 18, 17, 17, 3, Theme.wash(0x14));
			d.flush();
			if (mc().player == null) return;
			var inv = mc().player.getInventory();
			for (int i = 0; i < 27; i++) {
				ItemStack s = inv.getItem(i + 9);
				if (s.isEmpty()) continue;
				d.g.renderItem(s, 4 + i % 9 * 18, 4 + i / 9 * 18);
				d.g.renderItemDecorations(mc().font, s, 4 + i % 9 * 18, 4 + i / 9 * 18);
			}
		}
	}

	/** What was picked up during the last seconds. Compares the own inventory with the tick before. */
	private static final class Pickups extends HudModule {
		private static final class Row {
			ItemStack item;
			int count;
			long at;
		}

		private final Setting.Num stay = num("stay", "Stays for", 4, 1, 15, 0.5, " s"), rows = num("rows", "Lines", 5, 1, 10, 1, "");
		private final List<Row> list = new ArrayList<>();
		private Map<net.minecraft.world.item.Item, Integer> before;
		private Object world;

		Pickups() {
			super("hud_pickups", "Picked up", Cost.LOW, Risk.INFO, false, 1, 0.60f, "Lists the items you just picked up and how many.");
		}

		@Override
		public void tick() {
			long now = System.nanoTime();
			list.removeIf(r -> now - r.at > stay.v * 1e9);
			var p = mc().player;
			if (p == null || mc().screen != null || world != mc().level) { // moving items in a chest is not picking up
				before = null;
				world = mc().level;
				return;
			}
			Map<net.minecraft.world.item.Item, Integer> all = new HashMap<>();
			var inv = p.getInventory();
			for (int i = 0; i < inv.getContainerSize(); i++) {
				ItemStack s = inv.getItem(i);
				if (!s.isEmpty()) all.merge(s.getItem(), s.getCount(), Integer::sum);
			}
			if (before != null) all.forEach((item, n) -> {
				int more = n - before.getOrDefault(item, 0);
				if (more <= 0) return;
				Row r = list.stream().filter(o -> o.item.is(item)).findFirst().orElse(null);
				if (r == null) {
					r = new Row();
					r.item = new ItemStack(item);
					list.addFirst(r);
				}
				r.count += more;
				r.at = now;
			});
			before = all;
			while (list.size() > rows.i()) list.removeLast();
		}

		@Override
		protected boolean layout(Draw d, boolean demo) {
			if (list.isEmpty() && !demo) return false;
			w = 90;
			for (Row r : list) w = Math.max(w, 48 + d.width(SdfFont.TEXT, r.item.getHoverName().getString(), 8.5f));
			h = Math.max(1, list.size()) * 19 + 4;
			return true;
		}

		@Override
		protected void paint(Draw d, boolean demo) {
			if (list.isEmpty()) {
				d.text(SdfFont.TEXT, T.t("Picked up"), 8, 6.5f, 8.5f, Theme.MUTED);
				return;
			}
			long now = System.nanoTime();
			for (int i = 0; i < list.size(); i++) {
				Row r = list.get(i);
				float left = (float) (stay.v - (now - r.at) / 1e9), a = Mth.clamp(left * 2, 0, 1);
				d.text(SdfFont.BOLD, "+" + r.count, 24, 6 + i * 19, 8.5f, Theme.alpha(Theme.GOOD, a));
				d.text(SdfFont.TEXT, r.item.getHoverName().getString(), 46, 6 + i * 19, 8.5f, Theme.alpha(color.v, a));
			}
			d.flush();
			for (int i = 0; i < list.size(); i++) d.g.renderItem(list.get(i).item, 4, 4 + i * 19);
		}
	}

	/** Every bar is one measured frame. */
	private static final class Graph extends HudModule {
		private final Setting.Num top = num("top", "Upper edge", 20, 4, 100, 1, " ms");

		Graph() {
			super("hud_graph", "Frame time graph", Cost.LOW, Risk.SAFE, false, 1, 0.06f, "The measured time of the last 100 frames. High bars are stutters.");
		}

		@Override
		protected boolean layout(Draw d, boolean demo) {
			w = 116;
			h = 46;
			return true;
		}

		@Override
		protected void paint(Draw d, boolean demo) {
			for (int i = 0; i < 100; i++) {
				float ms = FrameStats.ms(99 - i), high = Mth.clamp(ms / top.f(), 0.02f, 1) * 28;
				d.rect(8 + i, 40 - high, 1, high, 0, ms < 8 ? Theme.GOOD : ms < 20 ? color.v : Theme.BAD);
			}
			d.text(SdfFont.TEXT, String.format(Locale.ROOT, "%.2f ms", FrameStats.frameMs), 8, 2.5f, 7, Theme.MUTED);
		}
	}

	/** Way back to the place of the last own death. The server tells the player this place for the recovery compass. */
	private static final class Death extends HudModule {
		/** The death place that was reached already, kept over a restart. */
		private static final String DONE = "death_done";
		private String text = "";
		private float turn;
		private boolean here;
		private int carried;

		Death() {
			super("hud_death", "Last death", Cost.NONE, Risk.INFO, false, 0.5f, 0.11f, "Arrow, distance and coordinates of the place where you died last. Goes away when you are there or pick up an item there.");
		}

		@Override
		public void tick() {
			var p = mc().player;
			text = "";
			if (p == null) return;
			if (p.isDeadOrDying()) { // a new death counts again, also on the same block
				Config.global.remove(DONE);
				return;
			}
			var inv = p.getInventory();
			int before = carried;
			carried = 0;
			for (int i = 0; i < inv.getContainerSize(); i++) carried += inv.getItem(i).getCount();
			if (p.getLastDeathLocation().isEmpty()) return;
			var at = p.getLastDeathLocation().get();
			String place = at.dimension().identifier() + " " + at.pos().toShortString();
			if (Config.global.has(DONE) && Config.global.get(DONE).getAsString().equals(place)) return;
			double far = at.dimension().equals(mc().level.dimension()) ? Math.sqrt(at.pos().distToCenterSqr(p.position())) : Double.MAX_VALUE;
			if (far < 4 || far < 12 && carried > before && p.tickCount > 40 && mc().screen == null) { // items roll away from the place, so picking up counts from further off
				Config.global.addProperty(DONE, place);
				Config.save();
				return;
			}
			here = at.dimension().equals(mc().level.dimension());
			var b = at.pos();
			double dx = b.getX() + 0.5 - p.getX(), dz = b.getZ() + 0.5 - p.getZ();
			turn = (float) (Math.atan2(dz, dx) - Math.toRadians(p.getYRot()) - Math.PI);
			text = b.getX() + " " + b.getY() + " " + b.getZ() + (here ? "   " + Math.round(Math.sqrt(dx * dx + dz * dz)) + " m" : "   " + T.t("Other dimension"));
		}

		@Override
		protected boolean layout(Draw d, boolean demo) {
			if (text.isEmpty() && !demo) return false;
			w = 30 + d.width(SdfFont.TEXT, text.isEmpty() ? T.t("Last death") : text, 8.5f);
			h = 18;
			return true;
		}

		@Override
		protected void paint(Draw d, boolean demo) {
			float c = Mth.cos(turn), s = Mth.sin(turn);
			if (here || demo) for (int side = -1; side <= 1; side += 2) d.line(12 + c * 5, 9 + s * 5, 12 - c * 3 - s * 4 * side, 9 - s * 3 + c * 4 * side, 1.6f, color.v);
			d.text(SdfFont.TEXT, text.isEmpty() ? T.t("Last death") : text, 23, 4.2f, 8.5f, Theme.TEXT);
		}
	}

	/** Own way since the game was started. */
	private static final class Trip extends HudModule {
		private String[] lines = {"0 m", "0"};

		Trip() {
			super("hud_trip", "Way and jumps", Cost.NONE, Risk.SAFE, false, 0.004f, 0.42f, "How far you walked and how often you jumped since the game was started.");
		}

		@Override
		public void tick() {
			var p = mc().player;
			if (p == null) return;
			double dx = p.getX() - p.xo, dz = p.getZ() - p.zo, way = Math.sqrt(dx * dx + dz * dz);
			if (way < 5) walked += way; // a teleport is no walk
			if (ground && !p.onGround() && p.getDeltaMovement().y > 0.2 && !p.getAbilities().flying) jumps++;
			ground = p.onGround();
			lines = new String[]{walked < 1000 ? Math.round(walked) + " m" : String.format(Locale.ROOT, "%.2f km", walked / 1000), Integer.toString(jumps)};
		}

		@Override
		protected boolean layout(Draw d, boolean demo) {
			w = Math.max(Hud.labelWidth(d, "Way", lines[0]), Hud.labelWidth(d, "Jumps", lines[1])) + 14;
			h = 29;
			return true;
		}

		@Override
		protected void paint(Draw d, boolean demo) {
			Hud.label(d, "Way", lines[0], 7, 3.2f, color.v);
			Hud.label(d, "Jumps", lines[1], 7, 15.2f, color.v);
		}
	}
}
