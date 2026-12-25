package dev.fgf.setup;

import dev.fgf.core.T;
import dev.fgf.ui.Page;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Util;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Log of this session and help for the last crash. Reads only files in the Minecraft folder, only while the page is open. */
public final class Logs implements Page {
	private static final String[] FILTER = {"All", "Warnings", "Errors"};
	private List<String> lines = List.of(), crash = List.of();
	private Path report;
	private int filter = 2;

	@Override
	public String title() {
		return "Log";
	}

	private static Path game() {
		return FabricLoader.getInstance().getGameDir();
	}

	/** Last part of latest.log without the name of the Windows user and without tokens. */
	public static List<String> tail(int max) {
		try (RandomAccessFile f = new RandomAccessFile(game().resolve("logs/latest.log").toFile(), "r")) {
			int n = (int) Math.min(f.length(), 300_000);
			byte[] b = new byte[n];
			f.seek(f.length() - n);
			f.readFully(b);
			List<String> all = clean(new String(b, StandardCharsets.UTF_8)).lines().toList();
			return all.subList(Math.max(0, all.size() - max), all.size());
		} catch (IOException e) {
			return List.of();
		}
	}

	public static String clean(String s) {
		String home = System.getProperty("user.home", "");
		if (home.length() > 3) s = s.replace(home, "~").replace(home.replace('\\', '/'), "~");
		return s.replaceAll("eyJ[\\w-]{8,}\\.[\\w-]+\\.[\\w-]+", "[token]").replaceAll("(?i)(token|key|secret|password)([\"'=: ]+)[\\w.\\-]{12,}", "$1$2[hidden]");
	}

	@Override
	public void opened() {
		List<String> out = new ArrayList<>();
		boolean keep = false;
		for (String l : tail(3000)) {
			boolean head = l.startsWith("["), warn = l.contains("/WARN]"), error = l.contains("/ERROR]") || l.contains("/FATAL]");
			if (head) keep = filter == 0 || error || filter == 1 && warn;
			if (keep) out.add(l.replace("\t", "    "));
		}
		lines = out.subList(Math.max(0, out.size() - 600), out.size());
		report = null;
		crash = List.of();
		Path dir = game().resolve("crash-reports");
		if (Files.isDirectory(dir)) try (var s = Files.list(dir)) {
			report = s.filter(p -> p.toString().endsWith(".txt")).max(Comparator.comparingLong(p -> p.toFile().lastModified())).orElse(null);
			if (report != null) crash = explain(Files.readString(report));
		} catch (IOException e) {
			report = null;
		}
	}

	/** What a crash report says in plain words: short text, cause, mods in the trace, advice. */
	public static List<String> explain(String r) {
		List<String> out = new ArrayList<>();
		Matcher d = Pattern.compile("(?m)^Description: (.+)$").matcher(r);
		if (d.find()) out.add(d.group(1).strip());
		Matcher c = Pattern.compile("(?m)^(?:Caused by: )?([\\w.$]+(?:Exception|Error)[^\\r\\n]*)").matcher(r);
		String cause = "";
		while (c.find()) cause = c.group(1); // the last cause is the first thing that went wrong
		if (!cause.isEmpty()) out.add(clean(cause));
		Set<String> mods = new LinkedHashSet<>();
		Matcher m = Pattern.compile("\\$([a-z][\\w-]+)\\$|mixin\\.([a-z][\\w-]+)").matcher(r);
		while (m.find()) {
			String id = m.group(1) != null ? m.group(1) : m.group(2);
			if (FabricLoader.getInstance().isModLoaded(id)) mods.add(id);
		}
		if (!mods.isEmpty()) out.add(T.t("Mods in the error") + ": " + String.join(", ", mods));
		String all = r + cause;
		out.add(T.t(all.contains("OutOfMemoryError") ? "Give Minecraft more memory in the launcher (-Xmx), 4 GB is a good start."
				: all.contains("MixinApplyError") || all.contains("InvalidInjection") || all.contains("MixinTransformerError") ? "Two mods change the same place, or a mod is made for another game version. Update or remove the mods named above."
				: all.contains("NoSuchMethodError") || all.contains("NoClassDefFoundError") || all.contains("ClassNotFoundException") ? "A mod does not fit this game version or misses another mod. Update it."
				: all.contains("GLFW error") || all.contains("OpenGL") || all.contains("nvoglv") ? "Update the graphics driver and start without shaders."
				: !mods.isEmpty() ? "Remove the mod named above once and start again to check whether it is the reason." : "Start once without other mods. If it runs then, add them back one after the other."));
		return out;
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		int p = u.choice(Ui.id("log-filter", 0), FILTER, filter, x, y - 2, 210);
		if (p >= 0) {
			filter = p;
			opened();
		}
		if (u.button("log-new", T.t("Read again"), x + w - 186, y - 3, 86, 21, false)) opened();
		if (u.button("log-folder", T.t("Open folder"), x + w - 94, y - 3, 88, 21, false)) Util.getPlatform().openPath(game().resolve("logs"));
		float top = y + 28;
		if (report != null) {
			float ch = 24 + crash.size() * 13;
			u.rect(x, top, w - 6, ch, Theme.R, Theme.wash(0x16));
			u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, T.t("Last crash") + ": " + report.getFileName().toString().replace("crash-", "").replace(".txt", ""), 9.5f, w - 110), x + 11, top + 6, 9.5f, Theme.TEXT);
			for (int i = 0; i < crash.size(); i++) u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, crash.get(i), 8.6f, w - 30), x + 11, top + 21 + i * 13, 8.6f, i == crash.size() - 1 ? Theme.TEXT : Theme.MUTED);
			if (u.button("crash-open", T.t("Open"), x + w - 76, top + 4, 60, 18, false)) Util.getPlatform().openPath(report);
			top += ch + 8;
		}
		if (lines.isEmpty()) u.text(SdfFont.TEXT, T.t("Nothing of this kind in the log."), x, top + 4, 10, Theme.GOOD);
		float area = y + h - top, off = u.scroll(Ui.id("log", 0), x, top, w, area, lines.size() * 12.5f);
		u.scissor(x, top, w, area);
		for (int i = Math.max(0, (int) (off / 12.5f)); i < lines.size(); i++) {
			float ry = top + i * 12.5f - off;
			if (ry > top + area) break;
			String l = lines.get(i);
			u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, l, 8.4f, w - 12), x, ry, 8.4f, l.contains("/ERROR]") || l.contains("/FATAL]") ? Theme.BAD : l.contains("/WARN]") ? Theme.WARN : Theme.MUTED);
		}
		u.endScissor();
	}
}
