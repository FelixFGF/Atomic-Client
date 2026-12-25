package dev.fgf.setup;

import com.mojang.blaze3d.platform.NativeImage;
import dev.fgf.FgfClient;
import dev.fgf.core.Config;
import dev.fgf.core.T;
import dev.fgf.ui.Toasts;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.level.storage.LevelResource;
import org.lwjgl.glfw.GLFW;

import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Changes mods without the player leaving: a curtain with the last picture covers the window, behind it the game closes, the files are
 * moved and the same game starts again on the same page or in the same world. Java cannot load mods into a running game, and two games
 * at once would need double the memory and block each other's files, so it is one after the other.
 */
public final class Again {
	private static final String READY = "atomic.again.ready", PLACE = "atomic.again.place", MORE = "atomic.again.more";
	/** The friend whose world we were in, asked again as soon as the service is there. */
	private static java.util.UUID back;
	private static int patience;
	private static boolean arrived;
	private static int calm;
	private static Path waitingFor;

	private Again() {
	}

	/** Command of the running game with the same memory, folders and account. The account key only travels in memory, never into a file or log. */
	static List<String> command(List<String> play, String place, String more, Path ready) {
		List<String> cmd = new ArrayList<>();
		cmd.add(Swap.java());
		for (String a : ManagementFactory.getRuntimeMXBean().getInputArguments()) if (keep(a)) cmd.add(a);
		cmd.add("-D" + READY + "=" + ready);
		cmd.add("-D" + PLACE + "=" + place);
		cmd.add("-D" + MORE + "=" + more);
		cmd.add("-Dfabric.noGui=true"); // a mod that does not fit ends the start at once, then the curtain takes it out
		boolean dev = FabricLoader.getInstance().isDevelopmentEnvironment();
		cmd.add(dev ? "net.fabricmc.devlaunchinjector.Main" : "net.fabricmc.loader.impl.launch.knot.KnotClient");
		if (!dev) cmd.addAll(arguments(List.of(FabricLoader.getInstance().getLaunchArguments(false))));
		cmd.addAll(play);
		return cmd;
	}

	static boolean keep(String jvm) {
		return !jvm.startsWith("-agentlib:jdwp") && !jvm.startsWith("-Dfabric.client.gametest") && !jvm.startsWith("-Dfgftest.") && !jvm.startsWith("-Datomic.again.");
	}

	/** Without the size of the window and without the world of the first start. */
	static List<String> arguments(List<String> all) {
		List<String> out = new ArrayList<>();
		for (int i = 0; i < all.size(); i++) {
			String a = all.get(i);
			if (a.startsWith("--quickPlay") || a.equals("--width") || a.equals("--height") || a.equals("--server") || a.equals("--port")) {
				if (!a.contains("=")) i++;
			} else out.add(a);
		}
		return out;
	}

	public static void start() {
		Minecraft mc = Minecraft.getInstance();
		if (Swap.handed) return;
		Screenshot.takeScreenshot(mc.getMainRenderTarget(), picture -> mc.execute(() -> start(picture)));
	}

	private static void start(NativeImage picture) {
		Minecraft mc = Minecraft.getInstance();
		if (Swap.handed) {
			picture.close();
			return;
		}
		try {
			Path dir = Files.createDirectories(FabricLoader.getInstance().getConfigDir().resolve(FgfClient.ID)), shot = dir.resolve("curtain.png"), ready = dir.resolve("ready");
			Files.deleteIfExists(ready);
			try (picture) {
				picture.writeToFile(shot);
			}
			int[] x = new int[1], y = new int[1], w = new int[1], h = new int[1];
			GLFW.glfwGetWindowPos(mc.getWindow().handle(), x, y);
			GLFW.glfwGetWindowSize(mc.getWindow().handle(), w, h);
			String place = x[0] + "," + y[0] + "," + w[0] + "," + h[0];
			List<String> play = new ArrayList<>();
			if (!mc.getWindow().isFullscreen()) play.addAll(List.of("--width", "" + w[0], "--height", "" + h[0]));
			if (mc.getSingleplayerServer() != null) play.addAll(List.of("--quickPlaySingleplayer", mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString()));
			else if (mc.getCurrentServer() != null && !mc.getCurrentServer().isLan() && !dev.fgf.social.Host.visiting(mc.getCurrentServer())) play.addAll(List.of("--quickPlayMultiplayer", mc.getCurrentServer().ip));
			Process p = new ProcessBuilder(Swap.java(), "-Xmx256m", "-Dsun.java2d.uiScale=1", "-Djava.awt.headless=false", "-cp", Swap.home(), Curtain.class.getName()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
			var out = new DataOutputStream(p.getOutputStream());
			out.writeLong(ProcessHandle.current().pid());
			out.writeUTF(shot.toString());
			out.writeUTF(ready.toString());
			for (int v : new int[]{x[0], y[0], w[0], h[0], dev.fgf.ui.Theme.accent}) out.writeInt(v);
			for (String s : new String[]{"Getting your mods ready", "One of the new mods stopped the game. It was taken out again.", "Minecraft did not start again. Please use your launcher."}) out.writeUTF(T.t(s));
			var moves = Swap.moves();
			out.writeInt(moves.size());
			for (var e : moves.entrySet()) {
				out.writeUTF(e.getKey().toString());
				out.writeUTF(e.getValue().toString());
			}
			var fresh = Swap.fresh();
			out.writeInt(fresh.size());
			for (Path f : fresh) out.writeUTF(f.toString());
			out.writeUTF(System.getProperty("java.class.path"));
			out.writeUTF(Path.of("").toAbsolutePath().toString());
			var friend = mc.getCurrentServer() == null ? null : dev.fgf.social.Host.visitedHost(mc.getCurrentServer());
			String more = ModsPage.where() + "|" + (dev.fgf.social.Host.active() ? 1 : 0) + "|" + (friend == null ? "" : friend);
			var cmd = command(play, place, more, ready);
			out.writeInt(cmd.size());
			for (String s : cmd) out.writeUTF(s);
			out.flush();
			Swap.handed = true;
			Config.save();
			Thread t = new Thread(() -> {
				boolean up = false;
				try {
					up = p.getInputStream().read() == 'k'; // the curtain covers the window
				} catch (IOException e) {
					// treated like a no
				}
				boolean covered = up;
				mc.execute(() -> {
					if (covered) mc.stop();
					else {
						Swap.handed = false;
						p.destroy();
						Toasts.bad(T.t("This did not work here. Restart Minecraft, then the mods are active."));
					}
				});
			}, "Atomic curtain");
			t.setDaemon(true);
			t.start();
		} catch (IOException | RuntimeException e) {
			Swap.handed = false;
			FgfClient.LOG.warn("Cannot start again: {}", e.getClass().getSimpleName()); // the message could hold the command
			Toasts.bad(T.t("This did not work here. Restart Minecraft, then the mods are active."));
		}
	}

	/** In the new game: go to the old place on the desktop, open the page and lift the curtain. */
	public static void tick(Minecraft mc) {
		if (back != null && --patience > 0 && dev.fgf.social.Relay.connected()) {
			dev.fgf.social.Host.knock(back); // the host still remembers the invitation
			back = null;
		}
		String ready = System.getProperty(READY);
		if (ready == null) return;
		if (waitingFor != null) {
			if (Files.exists(waitingFor)) return;
			waitingFor = null;
			System.clearProperty(READY);
			FgfClient.LOG.info("Curtain lifted, {} mods", FabricLoader.getInstance().getAllMods().size());
			GLFW.glfwFocusWindow(mc.getWindow().handle());
			return;
		}
		if (arrived || mc.getOverlay() != null || (mc.level == null ? mc.screen == null || mc.screen instanceof net.minecraft.client.gui.screens.ConnectScreen || mc.getSingleplayerServer() != null : mc.player == null || mc.screen instanceof net.minecraft.client.gui.screens.LevelLoadingScreen)) {
			calm = 0;
			return;
		}
		if (++calm < 12) return;
		arrived = true;
		String[] p = System.getProperty(PLACE, "").split(",");
		if (p.length == 4 && !mc.getWindow().isFullscreen()) {
			GLFW.glfwSetWindowPos(mc.getWindow().handle(), Integer.parseInt(p[0]), Integer.parseInt(p[1]));
			GLFW.glfwSetWindowSize(mc.getWindow().handle(), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
		}
		String[] m = System.getProperty(MORE, "").split("\\|", -1);
		if (m.length == 5) {
			ModsPage.restore(m[0], m[1], m[2]);
			if (m[3].equals("1")) dev.fgf.social.Host.start(); // the world was open for friends
			if (!m[4].isEmpty()) {
				back = java.util.UUID.fromString(m[4]);
				patience = 20 * 30;
			}
		}
		mc.setScreen(dev.fgf.ui.OverlayScreen.at(mc.screen, dev.fgf.core.Category.MODS, "Mods"));
		waitingFor = Path.of(ready);
		try {
			Files.writeString(waitingFor, "ready");
		} catch (IOException e) {
			waitingFor = null;
		}
	}
}
