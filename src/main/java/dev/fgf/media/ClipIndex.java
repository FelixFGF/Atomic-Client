package dev.fgf.media;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What the client knows about each clip: event, server, time, markers, favourite, made by itself. One small file in the clips folder. */
final class ClipIndex {
	/** event is a ClipRules.Kind id, or "" for a clip saved by hand. */
	static final class Meta {
		String title = "", event = "", server = "";
		long time;
		List<Double> markers = new ArrayList<>();
		boolean favourite, auto;
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private final Path file;
	private final Map<String, Meta> all = new LinkedHashMap<>();

	ClipIndex(Path folder) {
		file = folder.resolve("atomic-index.json");
		try {
			if (Files.isRegularFile(file)) {
				Map<String, Meta> read = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), new TypeToken<LinkedHashMap<String, Meta>>() {
				}.getType());
				if (read != null) all.putAll(read);
			}
		} catch (IOException | RuntimeException e) {
			all.clear(); // a damaged file only loses the extras, never a clip
		}
	}

	synchronized Meta get(String name) {
		return all.get(name);
	}

	synchronized void put(String name, Meta m) {
		all.put(name, m);
		save();
	}

	synchronized void rename(String from, String to) {
		Meta m = all.remove(from);
		if (m != null) {
			all.put(to, m);
			save();
		}
	}

	synchronized void remove(String name) {
		if (all.remove(name) != null) save();
	}

	/** Drops entries of clips that are gone, for example deleted in the file manager. */
	synchronized void forget(java.util.Set<String> present) {
		if (all.keySet().removeIf(n -> !present.contains(n))) save();
	}

	synchronized void save() {
		try {
			Files.createDirectories(file.getParent());
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(tmp, GSON.toJson(all), StandardCharsets.UTF_8);
			Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			dev.fgf.FgfClient.LOG.debug("Clip index not saved", e);
		}
	}
}
