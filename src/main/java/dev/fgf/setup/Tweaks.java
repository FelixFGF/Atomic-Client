package dev.fgf.setup;

import com.google.gson.JsonObject;
import dev.fgf.core.Config;
import dev.fgf.core.T;
import dev.fgf.ui.Toasts;
import net.minecraft.client.Minecraft;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * A few Windows settings for this game that cost no picture quality. Only after the user allowed it, only the ones ticked,
 * from a fixed list of programs of Windows (nothing the user typed goes into a command), and every one can be undone.
 */
public final class Tweaks {
	public enum Tweak {
		POWER("Power plan: High performance", "Keeps the processor clock up. On a laptop on battery this uses more power."),
		GAME_MODE("Windows Game Mode on", "Tells Windows to favour the game over background work."),
		GPU("Use the fast graphics card for Java", "On a PC with two graphics chips the game then runs on the strong one, not the one in the processor."),
		PRIORITY("Game priority: High", "Windows gives this game processor time first. Until the game is closed."),
		CAPTURE("Xbox Game Bar capture off", "Stops Windows from recording in the background. Use Atomic clips instead.");

		public final String title, why;

		Tweak(String title, String why) {
			this.title = title;
			this.why = why;
		}
	}

	private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
		var t = new Thread(r, "Atomic system tweaks");
		t.setDaemon(true);
		return t;
	});
	private static final String HIGH = "8c5e7fda-e8bf-4a96-9a85-a6e23a8c635c";
	/** What is going on right now, for the page. */
	public static volatile String status = "";

	private Tweaks() {
	}

	public static boolean windows() {
		return System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).startsWith("windows");
	}

	record Result(int code, String out) {
	}

	/** One program of Windows, without a shell. */
	static Result run(String exe, String... args) {
		String root = System.getenv("SystemRoot") == null ? "C:\\Windows" : System.getenv("SystemRoot");
		List<String> cmd = new ArrayList<>();
		cmd.add(exe.equals("powershell") ? root + "\\System32\\WindowsPowerShell\\v1.0\\powershell.exe" : root + "\\System32\\" + exe + ".exe");
		cmd.addAll(List.of(args));
		try {
			Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
			String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
			if (!p.waitFor(15, TimeUnit.SECONDS)) {
				p.destroyForcibly();
				return new Result(-1, "timeout");
			}
			return new Result(p.exitValue(), out);
		} catch (java.io.IOException | InterruptedException e) {
			return new Result(-1, String.valueOf(e.getMessage()));
		}
	}

	// ---- registry ----

	/** "TYPE|data" of a value, or null if it is not there. */
	static String regGet(String key, String name) {
		Result r = run("reg", "query", key, "/v", name);
		if (r.code != 0) return null;
		for (String line : r.out.split("\\R")) {
			String t = line.strip();
			if (!t.startsWith(name)) continue;
			String[] p = t.substring(name.length()).strip().split("\\s{2,}|\\s+", 2);
			if (p.length == 2 && p[0].startsWith("REG_")) return p[0] + "|" + p[1].strip();
		}
		return null;
	}

	static boolean regSet(String key, String name, String type, String data) {
		return run("reg", "add", key, "/v", name, "/t", type, "/d", data, "/f").code == 0;
	}

	static boolean regDelete(String key, String name) {
		return run("reg", "delete", key, "/v", name, "/f").code == 0;
	}

	private static boolean regRestore(String key, String name, String old) {
		if (old == null || old.isEmpty()) return regDelete(key, name) || regGet(key, name) == null;
		String[] p = old.split("\\|", 2);
		return regSet(key, name, p[0], p[1]);
	}

	/** The places that change, as {key, name, type, data}. */
	static String[][] values(Tweak t, String javaPath) {
		return switch (t) {
			case GAME_MODE -> new String[][]{{"HKCU\\Software\\Microsoft\\GameBar", "AutoGameModeEnabled", "REG_DWORD", "1"}, {"HKCU\\Software\\Microsoft\\GameBar", "AllowAutoGameMode", "REG_DWORD", "1"}};
			case GPU -> javaPath == null ? new String[0][] : new String[][]{{"HKCU\\Software\\Microsoft\\DirectX\\UserGpuPreferences", javaPath, "REG_SZ", "GpuPreference=2;"}};
			case CAPTURE -> new String[][]{{"HKCU\\System\\GameConfigStore", "GameDVR_Enabled", "REG_DWORD", "0"}, {"HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\GameDVR", "AppCaptureEnabled", "REG_DWORD", "0"}};
			default -> new String[0][];
		};
	}

	static String activePlan() {
		Result r = run("powercfg", "/getactivescheme");
		var m = java.util.regex.Pattern.compile("([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})").matcher(r.out);
		return r.code == 0 && m.find() ? m.group(1).toLowerCase(java.util.Locale.ROOT) : null;
	}

	// ---- state: what was there before, so that it can be put back ----

	private static JsonObject saved() {
		if (!Config.global.has("system_tweaks") || !Config.global.get("system_tweaks").isJsonObject()) Config.global.add("system_tweaks", new JsonObject());
		return Config.global.getAsJsonObject("system_tweaks");
	}

	public static boolean applied(Tweak t) {
		return saved().has(t.name());
	}

	public static boolean any() {
		return !saved().isEmpty();
	}

	private static String javaPath() {
		return ProcessHandle.current().info().command().map(c -> Path.of(c).toAbsolutePath().toString()).orElse(null);
	}

	/** Applies the ticked ones in the background and tells what happened. */
	public static void apply(List<Tweak> list) {
		status = T.t("Working...");
		POOL.execute(() -> {
			var ok = new ArrayList<String>();
			var bad = new ArrayList<String>();
			for (Tweak t : list) {
				if (applied(t)) continue;
				try {
					(applyOne(t) ? ok : bad).add(T.t(t.title));
				} catch (RuntimeException e) {
					bad.add(T.t(t.title));
				}
			}
			Minecraft.getInstance().execute(() -> {
				Config.save();
				status = "";
				if (!ok.isEmpty()) Toasts.good(T.t("Changed") + ": " + String.join(", ", ok));
				if (!bad.isEmpty()) Toasts.bad(T.t("Not possible on this PC") + ": " + String.join(", ", bad));
			});
		});
	}

	private static boolean applyOne(Tweak t) {
		JsonObject before = new JsonObject();
		switch (t) {
			case POWER -> {
				String old = activePlan();
				if (old == null) return false;
				if (!old.equals(HIGH)) { // already on it: nothing to change and nothing to put back
					if (run("powercfg", "/setactive", HIGH).code != 0) return false;
					before.addProperty("plan", old);
				}
			}
			case PRIORITY -> {
				if (run("powershell", "-NoProfile", "-NonInteractive", "-Command", "(Get-Process -Id " + ProcessHandle.current().pid() + ").PriorityClass = 'High'").code != 0) return false;
			}
			default -> {
				String[][] v = values(t, javaPath());
				if (v.length == 0) return false;
				var olds = new com.google.gson.JsonArray();
				for (String[] r : v) {
					String old = regGet(r[0], r[1]);
					if (!regSet(r[0], r[1], r[2], r[3])) return false;
					var o = new JsonObject();
					o.addProperty("key", r[0]);
					o.addProperty("name", r[1]);
					if (old != null) o.addProperty("old", old);
					olds.add(o);
				}
				before.add("values", olds);
			}
		}
		saved().add(t.name(), before);
		return true;
	}

	/** Puts everything back as it was. */
	public static void undo() {
		status = T.t("Working...");
		POOL.execute(() -> {
			var bad = new ArrayList<String>();
			for (Tweak t : Tweak.values()) {
				if (!applied(t)) continue;
				JsonObject b = saved().getAsJsonObject(t.name());
				boolean ok = true;
				if (t == Tweak.PRIORITY) ok = run("powershell", "-NoProfile", "-NonInteractive", "-Command", "(Get-Process -Id " + ProcessHandle.current().pid() + ").PriorityClass = 'Normal'").code == 0;
				else if (b.has("plan")) ok = run("powercfg", "/setactive", b.get("plan").getAsString()).code == 0;
				if (b.has("values")) for (var e : b.getAsJsonArray("values")) {
					JsonObject o = e.getAsJsonObject();
					ok &= regRestore(o.get("key").getAsString(), o.get("name").getAsString(), o.has("old") ? o.get("old").getAsString() : null);
				}
				if (ok) saved().remove(t.name());
				else bad.add(T.t(t.title));
			}
			Minecraft.getInstance().execute(() -> {
				Config.save();
				status = "";
				if (bad.isEmpty()) Toasts.good(T.t("Windows settings are back as they were"));
				else Toasts.bad(T.t("Not put back") + ": " + String.join(", ", bad));
			});
		});
	}
}
