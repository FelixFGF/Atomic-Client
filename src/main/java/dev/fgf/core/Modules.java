package dev.fgf.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The one list of features. */
public final class Modules {
	private static final Map<String, Module> ALL = new LinkedHashMap<>();
	private static final List<Module> LIST = new ArrayList<>();

	private Modules() {
	}

	public static <T extends Module> T add(T m) {
		if (ALL.putIfAbsent(m.id, m) != null) throw new IllegalStateException("duplicate module " + m.id);
		LIST.add(m);
		return m;
	}

	public static List<Module> all() {
		return Collections.unmodifiableList(LIST);
	}

	public static Module get(String id) {
		return ALL.get(id);
	}

	public static void tick() {
		for (int i = 0; i < LIST.size(); i++) {
			Module m = LIST.get(i);
			if (!m.on()) continue;
			try {
				m.tick();
			} catch (RuntimeException | LinkageError e) {
				Safe.failed(m, e);
			}
		}
	}

	/** Switches modules whose own key was just pressed. Returns the ones that changed. */
	public static List<Module> keys(java.util.function.IntPredicate down) {
		List<Module> out = new ArrayList<>();
		for (Module m : LIST) {
			boolean now = m.bind.v >= 0 && !m.fixed && down.test(m.bind.v);
			if (now && !m.held) {
				m.setEnabled(!m.enabled());
				out.add(m);
			}
			m.held = now;
		}
		return out;
	}

	/** Applies the block list of the current server. */
	public static void applyPolicy(java.util.function.Predicate<Module> blocked) {
		for (Module m : LIST) m.setBlocked(blocked.test(m));
	}
}
