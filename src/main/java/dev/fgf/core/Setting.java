package dev.fgf.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** One typed, serialisable option of a module. The settings screen, search, profiles and the agent all read these descriptors. */
public abstract class Setting {
	public final String id, name;

	/** Null = always listed. Otherwise the settings page leaves this one out while it answers false. */
	public java.util.function.BooleanSupplier shown;

	protected Setting(String id, String name) {
		this.id = id;
		this.name = name;
	}

	public abstract JsonElement save();

	/** Must ignore wrong types, a config is user editable. */
	public abstract void load(JsonElement e);

	public abstract void reset();

	/** Not the value it came with. */
	public final boolean changed() {
		return switch (this) {
			case Bool b -> b.v != b.def;
			case Num n -> Math.abs(n.v - n.def) > 0.00005;
			case Choice c -> c.v != c.def;
			case Color c -> c.v != c.def;
			case Text t -> !t.v.equals(t.def);
			case Key k -> k.v != k.def;
			default -> true;
		};
	}

	/** Parses text input (agent, wizard). Returns false if the value does not fit. */
	public boolean parse(String text) {
		JsonElement before = save();
		load(new JsonPrimitive(text));
		return !save().equals(before) || before.getAsString().equalsIgnoreCase(text);
	}

	public String hint() {
		return "text";
	}

	public static final class Bool extends Setting {
		public boolean v;
		public final boolean def;

		public Bool(String id, String name, boolean def) {
			super(id, name);
			this.v = this.def = def;
		}

		@Override
		public JsonElement save() {
			return new JsonPrimitive(v);
		}

		@Override
		public void load(JsonElement e) {
			String s = e.getAsString();
			if (s.equalsIgnoreCase("true") || s.equalsIgnoreCase("false")) v = Boolean.parseBoolean(s);
		}

		@Override
		public void reset() {
			v = def;
		}

		@Override
		public String hint() {
			return "true|false";
		}
	}

	public static final class Num extends Setting {
		public double v;
		public final double def, min, max, step;
		public final String unit;

		public Num(String id, String name, double def, double min, double max, double step, String unit) {
			super(id, name);
			this.v = this.def = def;
			this.min = min;
			this.max = max;
			this.step = step;
			this.unit = unit;
		}

		public void set(double value) {
			if (Double.isNaN(value)) return;
			v = Math.clamp(Math.round(value / step) * step, min, max);
		}

		public float f() {
			return (float) v;
		}

		public int i() {
			return (int) Math.round(v);
		}

		public String text() {
			String s = step >= 1 ? Integer.toString(i()) : String.format(java.util.Locale.ROOT, step >= 0.1 ? "%.1f" : "%.2f", v);
			return s + unit;
		}

		@Override
		public JsonElement save() {
			return new JsonPrimitive(Math.round(v * 10000) / 10000.0);
		}

		@Override
		public void load(JsonElement e) {
			try {
				set(e.getAsDouble());
			} catch (NumberFormatException ignored) {
				// keep the old value
			}
		}

		@Override
		public void reset() {
			v = def;
		}

		@Override
		public String hint() {
			return min + ".." + max;
		}
	}

	public static final class Choice extends Setting {
		public String[] options;
		public int v;
		public final int def;
		/** A choice from the file that is not in the list yet (it comes later, for example from the catalog) and where the player left it. */
		private String wanted;
		private int loadedAt = -1;

		public Choice(String id, String name, int def, String... options) {
			super(id, name);
			this.options = options;
			this.v = this.def = def;
		}

		public String get() {
			return options[v];
		}

		/** The list grew: keeps what is chosen, or finds the choice that was saved before the list was complete. */
		public void setOptions(String[] now) {
			String keep = wanted != null && v == loadedAt ? wanted : options[v];
			options = now;
			for (int i = 0; i < now.length; i++) if (now[i].equalsIgnoreCase(keep)) {
				v = i;
				wanted = null;
				return;
			}
			v = Math.min(v, now.length - 1);
		}

		public boolean is(String option) {
			return options[v].equals(option);
		}

		@Override
		public JsonElement save() {
			return new JsonPrimitive(wanted != null && v == loadedAt ? wanted : options[v]);
		}

		@Override
		public void load(JsonElement e) {
			String s = e.getAsString();
			wanted = null;
			if (s.equals("Cherry grove")) s = "Sakura"; // the scene was renamed
			if (s.equals("Atomic coins")) s = "Atomic icons";
			if (s.equals("Creator")) s = "Media"; // the capes of 30 December
			if (s.equals("Beta Tester")) s = "Closed Beta";
			boolean found = false;
			for (int i = 0; i < options.length; i++) if (options[i].equalsIgnoreCase(s)) {
				v = i;
				found = true;
			}
			if (!found) wanted = s;
			loadedAt = v;
		}

		@Override
		public void reset() {
			v = def;
		}

		@Override
		public String hint() {
			return String.join("|", options);
		}
	}

	/** ARGB colour. */
	public static final class Color extends Setting {
		public int v;
		public final int def;

		public Color(String id, String name, int def) {
			super(id, name);
			this.v = this.def = def;
		}

		@Override
		public JsonElement save() {
			return new JsonPrimitive(String.format("#%08X", v));
		}

		@Override
		public void load(JsonElement e) {
			String s = e.getAsString().replace("#", "");
			try {
				long l = Long.parseLong(s, 16);
				if (s.length() == 8) v = (int) l;
				else if (s.length() == 6) v = 0xFF000000 | (int) l;
			} catch (NumberFormatException ignored) {
				// keep the old value
			}
		}

		@Override
		public void reset() {
			v = def;
		}

		@Override
		public String hint() {
			return "#AARRGGBB";
		}
	}

	public static final class Text extends Setting {
		public String v;
		public final String def;

		public Text(String id, String name, String def) {
			super(id, name);
			this.v = this.def = def;
		}

		@Override
		public JsonElement save() {
			return new JsonPrimitive(v);
		}

		@Override
		public void load(JsonElement e) {
			v = e.getAsString();
		}

		@Override
		public void reset() {
			v = def;
		}
	}

	/** GLFW key code, -1 = unbound. */
	public static final class Key extends Setting {
		public int v;
		public final int def;

		public Key(String id, String name, int def) {
			super(id, name);
			this.v = this.def = def;
		}

		@Override
		public JsonElement save() {
			return new JsonPrimitive(v);
		}

		@Override
		public void load(JsonElement e) {
			try {
				v = e.getAsInt();
			} catch (NumberFormatException ignored) {
				// keep the old value
			}
		}

		@Override
		public void reset() {
			v = def;
		}

		@Override
		public String hint() {
			return "GLFW key code, -1 = none";
		}
	}
}
