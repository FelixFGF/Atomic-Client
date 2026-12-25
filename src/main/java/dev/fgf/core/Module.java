package dev.fgf.core;

import java.util.ArrayList;
import java.util.List;

/** A switchable feature. Everything the user can turn on is a Module, so config, profiles, policy, search and docs come for free. */
public class Module {
	/** Rough frame-time cost, shown next to the switch. */
	public enum Cost { NONE, LOW, MEDIUM, HIGH }

	/** What a strict server could object to. Anything but SAFE can be blocked per server address. */
	public enum Risk {
		SAFE("Purely visual or outside the game"), INFO("Shows extra information"), CAMERA("Changes the camera"), INPUT("Changes input comfort");

		public final String why;

		Risk(String why) {
			this.why = why;
		}
	}

	public final String id, name, desc;
	public Category category;
	/** Place in the settings, set by Sorting. */
	int order;
	public final Cost cost;
	public final Risk risk;
	public final boolean defaultOn;
	public final List<Setting> settings = new ArrayList<>();
	/** Key that switches the module on and off. Only in our own settings, not in the game's controls. */
	public final Setting.Key bind = new Setting.Key("bind", "Key to switch it on and off", -1);
	/** Last state of that key, so holding it switches once. */
	boolean held;
	private boolean enabled;
	private boolean blocked;
	/** Always on: no switch, preset, profile, command or server rule turns it off. */
	public boolean fixed;

	public Module(String id, String name, Category category, Cost cost, Risk risk, boolean defaultOn, String desc) {
		this.id = id;
		this.name = name;
		this.category = category;
		this.cost = cost;
		this.risk = risk;
		this.defaultOn = defaultOn;
		this.enabled = defaultOn;
		this.desc = desc;
	}

	/** What the user chose. */
	public final boolean enabled() {
		return enabled;
	}

	/** Chosen and not blocked on this server. Features ask this one. */
	public final boolean on() {
		return enabled && !blocked;
	}

	public final boolean blocked() {
		return blocked;
	}

	public final void setEnabled(boolean value) {
		boolean before = on();
		enabled = value || fixed;
		if (before != on()) onToggle(on());
	}

	final void setBlocked(boolean value) {
		boolean before = on();
		blocked = value && !fixed;
		if (before != on()) onToggle(on());
	}

	protected void onToggle(boolean on) {
	}

	/** 20 times per second while on. */
	public void tick() {
	}

	/** Heading under which the settings list shows this module. */
	public String group = "";

	protected final void group(String name) {
		group = name;
	}

	public final int order() {
		return order;
	}

	public Setting setting(String settingId) {
		for (Setting s : settings) if (s.id.equals(settingId)) return s;
		return null;
	}

	private <T extends Setting> T add(T s) {
		settings.add(s);
		return s;
	}

	protected final Setting.Bool bool(String id, String name, boolean def) {
		return add(new Setting.Bool(id, name, def));
	}

	protected final Setting.Num num(String id, String name, double def, double min, double max, double step, String unit) {
		return add(new Setting.Num(id, name, def, min, max, step, unit));
	}

	protected final Setting.Choice choice(String id, String name, int def, String... options) {
		return add(new Setting.Choice(id, name, def, options));
	}

	protected final Setting.Color color(String id, String name, int def) {
		return add(new Setting.Color(id, name, def));
	}

	protected final Setting.Text text(String id, String name, String def) {
		return add(new Setting.Text(id, name, def));
	}

	protected final Setting.Key key(String id, String name, int def) {
		return add(new Setting.Key(id, name, def));
	}
}
