package dev.fgf.view;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import dev.fgf.ui.Draw;
import dev.fgf.ui.SdfFont;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** A tidy F3 screen: small cards with only the lines one chose. With one of the charts open the game's own screen stays. */
public final class CleanF3 extends Module {
	public static CleanF3 module;
	// at the start only the most important lines are on
	private final Setting.Bool fps = bool("show_fps", "FPS", true), xyz = bool("show_xyz", "XYZ", true), facing = bool("show_facing", "Facing", true), biome = bool("show_biome", "Biome", true),
			chunk = bool("show_chunk", "Chunk", false), light = bool("show_light", "Light", false), day = bool("show_day", "Day", false), entities = bool("show_entities", "Entities", false),
			memory = bool("show_memory", "Memory", false), ping = bool("show_ping", "Ping", false), version = bool("show_version", "Minecraft version", false), java = bool("show_java", "Java", false),
			graphics = bool("show_graphics", "Graphics", false);
	private final Setting.Choice where = choice("where", "Position", 0, "Both sides", "Left", "Right");
	private final Setting.Num size = num("size", "Text size", 1, 0.7, 1.6, 0.05, "x");
	private final Setting.Color accent = color("accent", "Colour of the names", 0xFF9D8CFF), text = color("text", "Colour of the values", 0xFFFFFFFF), card = color("card", "Background colour", 0xFF101018);
	private final Setting.Num back = num("back", "Background", 70, 0, 100, 5, "%");
	private final Draw draw = new Draw();

	CleanF3() {
		super("clean_f3", "Custom F3", Category.HUD, Cost.NONE, Risk.INFO, true, "Replaces the F3 text. Choose every line, the colours, the size and the side.");
		module = this;
	}

	/** True when this screen was drawn in place of the game's own. */
	public static boolean draw(GuiGraphics g) {
		var mc = Minecraft.getInstance();
		var overlay = mc.getDebugOverlay();
		if (module == null || !module.on() || mc.player == null || mc.level == null || !overlay.showDebugScreen()
				|| overlay.showProfilerChart() || overlay.showFpsCharts() || overlay.showNetworkCharts()) return false;
		module.paint(g, mc);
		return true;
	}

	/** The chosen lines with sample values, for the settings page. */
	public void preview(Draw d, float x, float y, float w, float h) {
		List<String[]> rows = new ArrayList<>();
		sample(rows, fps, "FPS", "240  4.2 ms");
		sample(rows, xyz, "XYZ", "128.50  64.00  -32.50");
		sample(rows, chunk, T.t("Chunk"), "8  -3");
		sample(rows, facing, T.t("Facing"), T.t("North") + "  180 / 0");
		sample(rows, biome, T.t("Biome"), "plains");
		sample(rows, light, T.t("Light"), "0  /  15");
		sample(rows, day, T.t("Day"), "12");
		sample(rows, entities, T.t("Entities"), "34");
		sample(rows, memory, T.t("Memory"), "1200 / 4096 MB");
		sample(rows, ping, "Ping", "24 ms");
		sample(rows, version, "Minecraft", "1.21.11");
		sample(rows, java, "Java", "21");
		sample(rows, graphics, T.t("Graphics"), "GPU");
		if (rows.isEmpty()) return;
		// as many lines as fit
		card(d, rows.subList(0, Math.min(rows.size(), (int) ((h - 20) / 14))), where.v == 2 ? x + w - width(d, rows) - 8 : x + 8, y + 8);
	}

	private static void sample(List<String[]> rows, Setting.Bool on, String name, String value) {
		if (on.v) rows.add(new String[]{name, value});
	}

	private void paint(GuiGraphics g, Minecraft mc) {
		var p = mc.player;
		var level = mc.level;
		BlockPos at = p.blockPosition();
		boolean secret = mc.showOnlyReducedInfo(); // the server may hide the place
		List<String[]> left = new ArrayList<>(), right = new ArrayList<>();
		if (fps.v) left.add(new String[]{"FPS", dev.fgf.perf.FakeFps.shown(mc.getFps()) + "  " + String.format(Locale.ROOT, "%.1f ms", 1000f / Math.max(1, dev.fgf.perf.FakeFps.shown(mc.getFps())))});
		if (xyz.v && !secret) left.add(new String[]{"XYZ", String.format(Locale.ROOT, "%.2f  %.2f  %.2f", p.getX(), p.getY(), p.getZ())});
		if (chunk.v && !secret) left.add(new String[]{T.t("Chunk"), (at.getX() >> 4) + "  " + (at.getZ() >> 4)});
		if (facing.v) left.add(new String[]{T.t("Facing"), T.t(capital(p.getDirection().getName())) + String.format(Locale.ROOT, "  %.0f / %.0f", ((p.getYRot() % 360) + 540) % 360 - 180, p.getXRot())});
		if (biome.v) left.add(new String[]{T.t("Biome"), level.getBiome(at).unwrapKey().map(k -> k.identifier().getPath().replace('_', ' ')).orElse("?")});
		if (light.v) left.add(new String[]{T.t("Light"), level.getBrightness(LightLayer.BLOCK, at) + "  /  " + level.getBrightness(LightLayer.SKY, at)});
		if (day.v) left.add(new String[]{T.t("Day"), String.valueOf(level.getDayTime() / 24000)});
		if (entities.v) left.add(new String[]{T.t("Entities"), String.valueOf(level.getEntityCount())});
		var run = Runtime.getRuntime();
		if (memory.v) right.add(new String[]{T.t("Memory"), (run.totalMemory() - run.freeMemory()) / 1048576 + " / " + run.maxMemory() / 1048576 + " MB"});
		var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(p.getUUID());
		if (ping.v && info != null) right.add(new String[]{"Ping", info.getLatency() + " ms"});
		if (version.v) right.add(new String[]{"Minecraft", SharedConstants.getCurrentVersion().name()});
		if (java.v) right.add(new String[]{"Java", System.getProperty("java.version")});
		if (graphics.v) right.add(new String[]{T.t("Graphics"), RenderSystem.getDevice().getRenderer()});
		if (where.v != 0) { // one card
			left.addAll(right);
			right.clear();
		}

		float k = g.guiHeight() / 540f * size.f(), vw = g.guiWidth() / k;
		g.pose().pushMatrix();
		g.pose().scale(k, k);
		draw.begin(g);
		if (!left.isEmpty()) card(draw, left, where.v == 2 ? vw - width(draw, left) - 8 : 8, 8);
		if (!right.isEmpty()) card(draw, right, vw - width(draw, right) - 8, 8);
		draw.flush();
		g.pose().popMatrix();
	}

	private static float width(Draw d, List<String[]> rows) {
		float w = 0;
		for (String[] r : rows) w = Math.max(w, 70 + d.width(SdfFont.TEXT, r[1], 9));
		return w + 18;
	}

	private void card(Draw d, List<String[]> rows, float x, float y) {
		d.rect(x, y, width(d, rows), rows.size() * 14 + 12, 7, (int) (back.f() * 2.55f) << 24 | card.v & 0xFFFFFF);
		for (String[] r : rows) {
			d.text(SdfFont.BOLD, r[0], x + 9, y + 9, 9, accent.v);
			d.text(SdfFont.TEXT, r[1], x + 79, y + 9, 9, text.v);
			y += 14;
		}
	}

	private static String capital(String s) {
		return Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}
}
