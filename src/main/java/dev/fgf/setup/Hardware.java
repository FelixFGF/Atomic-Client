package dev.fgf.setup;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.fgf.core.Permission;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

/** Reads this PC once, only after a yes. Changes nothing, every tip needs its own click. */
public final class Hardware {
	/** apply == null: only to read. */
	public record Tip(String title, String why, Runnable apply) {
	}

	public static String cpu, gpu, ram, java, screen;
	public static List<Tip> tips = List.of();
	public static String jvm = "";
	private static boolean asked;

	private Hardware() {
	}

	/** Call on the render thread. */
	public static void read() {
		if (asked || !Permission.HARDWARE.granted()) return;
		asked = true;
		var mc = Minecraft.getInstance();
		gpu = RenderSystem.getDevice().getRenderer().replaceAll("/PCIe.*", "");
		var mode = mc.getWindow().findBestMonitor() == null ? null : mc.getWindow().findBestMonitor().getCurrentMode();
		screen = mc.getWindow().getWidth() + " x " + mc.getWindow().getHeight() + (mode == null ? "" : ", " + mode.getRefreshRate() + " Hz");
		java = System.getProperty("java.version") + ", " + (Runtime.getRuntime().maxMemory() >> 20) + " MB for Minecraft";
		Modrinth.POOL.execute(() -> {
			String c = "?";
			long gb = 0;
			int threads = Runtime.getRuntime().availableProcessors();
			try {
				var hw = new oshi.SystemInfo().getHardware();
				c = hw.getProcessor().getProcessorIdentifier().getName().strip();
				gb = Math.round(hw.getMemory().getTotal() / 1073741824.0);
			} catch (Throwable ignored) {
				// some systems do not answer, the rest still works
			}
			String name = c;
			long mem = gb;
			mc.execute(() -> {
				cpu = name + ", " + threads + " threads";
				ram = mem + " GB";
				build(mem, threads);
			});
		});
	}

	private static void build(long gb, int threads) {
		var o = Minecraft.getInstance().options;
		List<Tip> t = new ArrayList<>();
		boolean strong = threads >= 12 && gb >= 16;
		int far = strong ? 12 : 8;
		if (o.enableVsync().get()) t.add(new Tip("Turn off VSync", "VSync ties the frame rate to the monitor and adds delay.", () -> Presets.option(o.enableVsync(), false)));
		if (o.renderDistance().get() > far) t.add(new Tip("Render distance " + far, "Now " + o.renderDistance().get() + ". Chunks are the largest part of the work per frame.", () -> Presets.option(o.renderDistance(), far)));
		if (o.simulationDistance().get() > 8) t.add(new Tip("Simulation distance 8", "Only matters in your own worlds, there it saves processor time.", () -> Presets.option(o.simulationDistance(), 8)));
		if (o.framerateLimit().get() < 260) t.add(new Tip("Frame limit unlimited", "Now " + o.framerateLimit().get() + ".", () -> Presets.option(o.framerateLimit(), 260)));
		int heap = gb >= 24 ? 6 : gb >= 12 ? 4 : 2;
		jvm = "-Xms" + heap + "G -Xmx" + heap + "G -XX:+UseG1GC -XX:MaxGCPauseMillis=30 -XX:G1NewSizePercent=30 -XX:G1ReservePercent=20 -XX:+ParallelRefProcEnabled";
		t.add(new Tip("Java arguments", "Put them into your launcher yourself. Copy them with the button. Usual values, not measured on this PC.", () -> Minecraft.getInstance().keyboardHandler.setClipboard(jvm)));
		t.add(new Tip("Windows power plan", "\"Best performance\" under Settings, System, Power keeps the processor clock up.", null));
		t.add(new Tip("Graphics driver", "Keep it current through the app of your graphics card maker.", null));
		tips = t;
	}
}
