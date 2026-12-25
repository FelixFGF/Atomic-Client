package dev.fgf.core;

/** Rail of the settings, top to bottom. Every module is either in HUD or in MODULES, Sorting decides which. The others are pages. */
public enum Category {
	START("Start", "star"), PROFILES("Presets and profiles", "profiles"),
	HUD("HUD", "hud"), MODULES("Modules", "box"),
	COSMETICS("My character", "shirt"), SKY("Skies", "sky"), MUSIC("Music and lyrics", "music"), SOCIAL("Friends", "social"), AI("Atomic AI", "ai"),
	MODS("Mods and packs", "download"), MEDIA("Pictures and clips", "image"), KEYS("Keys", "keys"), PERFORMANCE("Performance", "performance"), SERVER("Server rules", "server"),
	/** Only where modules come from, Sorting moves them. Without pages they are not in the rail. */
	HANDS("Hands and items", "box"), GENERAL("Game and menus", "general");

	public final String title, icon;

	Category(String title, String icon) {
		this.title = title;
		this.icon = icon;
	}

	/** A small gap in the rail before these: settings, places, client. */
	public boolean first() {
		return this == HUD || this == COSMETICS || this == MODS;
	}

	/** These open as one long list. */
	public boolean list() {
		return this == HUD || this == MODULES;
	}
}
