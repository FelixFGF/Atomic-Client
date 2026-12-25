package dev.fgf.hud;

import dev.fgf.core.Modules;
import dev.fgf.core.Module.Risk;
import dev.fgf.core.T;
import dev.fgf.ui.Draw;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import net.minecraft.client.Minecraft;

import java.lang.management.ManagementFactory;
import java.util.Locale;

/** Small read-outs of what the game already knows about you, your world and your PC. */
public final class More {
	private static final com.sun.management.OperatingSystemMXBean OS = ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean b ? b : null;

	private More() {
	}

	private static Minecraft mc() {
		return Minecraft.getInstance();
	}

	public static void register() {
		line("hud_dimension", "Dimension", "Dimension", Risk.INFO, 0.004f, 0.46f, "The world you are in: overworld, nether, end or a world of the server.", () -> {
			String id = mc().level.dimension().identifier().getPath();
			return switch (id) {
				case "overworld" -> T.t("Overworld");
				case "the_nether" -> T.t("Nether");
				case "the_end" -> T.t("The End");
				default -> id.replace('_', ' ');
			};
		});
		line("hud_vertical", "Climbing and falling speed", "Up/down", Risk.INFO, 0.004f, 0.50f, "How fast you move up (+) or down (-), in blocks per second.",
				() -> String.format(Locale.ROOT, "%+.1f", (mc().player.getY() - mc().player.yo) * 20));
		line("hud_state", "Movement state", "State", Risk.INFO, 0.004f, 0.54f, "Says whether you sprint, sneak, fly, swim or glide. Hidden while you just walk.", () -> {
			var p = mc().player;
			String s = p.isFallFlying() ? "Gliding" : p.getAbilities().flying ? "Flying" : p.isSwimming() ? "Swimming" : p.isShiftKeyDown() ? "Sneaking" : p.isSprinting() ? "Sprinting" : null;
			return s == null ? null : T.t(s);
		});
		line("hud_cooldown", "Attack cooldown", "Attack", Risk.INFO, 0.38f, 0.62f, "How much of your next hit is ready. Hidden when it is full.", () -> {
			float ready = mc().player.getAttackStrengthScale(0);
			return ready >= 1 ? null : Math.round(ready * 100) + " %";
		});
		line("hud_count", "Item counter", "In inventory", Risk.INFO, 0.70f, 0.90f, "How many of the item in your hand you carry in total.", () -> {
			var held = mc().player.getMainHandItem();
			if (held.isEmpty() || !held.isStackable()) return null;
			int n = 0;
			for (var s : mc().player.getInventory()) if (s.getItem() == held.getItem()) n += s.getCount();
			return Integer.toString(n);
		});
		line("hud_entities", "Entities", "Entities", Risk.SAFE, 1, 0.285f, "Creatures, items and other entities the game holds right now. Many of them cost FPS.",
				() -> Integer.toString(mc().level.getEntityCount()));
		line("hud_chunks", "Chunk parts drawn", "Chunks", Risk.SAFE, 1, 0.32f, "Parts of the world (16 x 16 x 16 blocks) the game draws right now.",
				() -> Integer.toString(mc().levelRenderer.countRenderedSections()));
		if (OS != null) line("hud_cpu", "Processor load", "CPU", Risk.SAFE, 1, 0.355f, "Share of the whole processor the game uses, measured by Java.", () -> {
			double load = OS.getProcessCpuLoad();
			return load < 0 ? null : Math.round(load * 100) + " %";
		});
		Modules.add(new PingGraph());
	}

	private static void line(String id, String name, String label, Risk risk, float x, float y, String desc, java.util.function.Supplier<String> value) {
		Modules.add(new Parts.Line(id, name, label, false, risk, x, y, desc, () -> mc().level == null ? null : value.get()));
	}

	/** The ping the server reports for you, once per second for the last minute. */
	private static final class PingGraph extends HudModule {
		private final int[] past = new int[60];
		private int at, count, ticks, now = -1;

		PingGraph() {
			super("hud_ping_graph", "Ping graph", dev.fgf.core.Module.Cost.NONE, Risk.INFO, false, 1, 0.40f, "Your ping over the last minute, as the server reports it.");
		}

		@Override
		public void tick() {
			if (ticks++ % 20 != 0 || mc().player == null || mc().getConnection() == null) return;
			var me = mc().getConnection().getPlayerInfo(mc().player.getUUID());
			if (me == null) return;
			now = me.getLatency();
			past[at] = now;
			at = (at + 1) % past.length;
			count = Math.min(past.length, count + 1);
		}

		@Override
		protected boolean layout(Draw d, boolean demo) {
			w = 124;
			h = 40;
			return demo || count > 0 && !mc().isLocalServer();
		}

		@Override
		protected void paint(Draw d, boolean demo) {
			boolean example = demo && count == 0;
			int top = 100;
			for (int i = 0; i < count; i++) top = Math.max(top, past[i]);
			d.text(SdfFont.BOLD, (example ? 42 : now) + " ms", 6, 3, 8.5f, color.v);
			for (int i = 0; i < past.length; i++) {
				int v = example ? 30 + i * 7 % 25 : i < past.length - count ? -1 : past[Math.floorMod(at - past.length + i, past.length)];
				if (v < 0) continue;
				float bar = Math.max(1, v * 23f / top);
				d.rect(3 + i * 2, 37 - bar, 1.5f, bar, 0, v < 80 ? Theme.GOOD : v < 180 ? Theme.WARN : Theme.BAD);
			}
		}
	}
}
