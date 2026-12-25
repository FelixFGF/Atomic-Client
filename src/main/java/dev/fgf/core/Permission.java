package dev.fgf.core;

import com.google.gson.JsonObject;

/** Everything that reaches outside the game. Nothing here happens before the user said yes to exactly this point, and a yes can be taken back any time. */
public enum Permission {
	MEDIA("Show the current song", "Reads title, artist, cover and position of the Spotify app from Windows. Can press play, pause and skip when you click them.", "Stays on this PC."),
	AUDIO("Hear the beat of Spotify", "Listens to the sound of the Spotify app only, never to the microphone or other programs, and calculates beat and volume from it.", "Stays in memory for 10 seconds. This records and sends nothing."),
	CLIPS("Sound of other programs in clips", "Records Spotify, Discord or your microphone into your videos, only the ones you switch on in the clip settings.", "Stays on this PC in the clips you save, unless you press Share on a clip. The replay keeps the last two minutes in memory. Ask the people you talk to before you record them."),
	LYRICS("Look up lyrics", "Sends artist, title, album and length of the current song to lrclib.net.", "Your name is not sent. Found lyrics are kept in the Atomic folder."),
	DISCORD("Show the game in Discord", "Tells the Discord app on this PC what you play. You choose whether server and song are included.", "Discord shows it to your friends. If you invite somebody there, the invitation carries your player name or the address of the server."),
	RELAY("Atomic friends", "Connects to the Atomic relay so other Atomic users see your cosmetics, emotes and status.", "Sends your account ID and name, cosmetic IDs, status, and the account IDs of players around you to find their looks. Never the game chat. Messages you write to friends are encrypted from game to game, the relay passes them on without keeping them, and both PCs keep the history in config/atomic-client/messages.json. Other Atomic users can find you by name while you are online, you can switch that off. The relay saves your friend list and open requests so they are the same on every PC, and the ranks the developer gave."),
	HOST("World for friends", "Lets friends you invite join the world you are playing. The connection runs through the Atomic relay and is encrypted from game to game.", "Friends never see your IP address. The relay needs it for the connection like every website, but does not store or show it."),
	HARDWARE("Check this PC once", "Reads processor, graphics card, memory, Java version and monitor to suggest settings.", "Stays on this PC. Nothing is changed without a click."),
	MODRINTH("Mod browser", "Searches modrinth.com and downloads what you click into the Minecraft folder. Every file is checked against its hash.", "Sends only your search words. If you let your installed mods be checked, also the fingerprints of those files."),
	SKIN("Change my skin", "Sends the skin file you choose to Mojang with your Minecraft login, like the page on minecraft.net.", "Atomic users around you get only the number of the picture and load it from Mojang."),
	TIERS("Look up PvP tiers", "Asks the tier list you choose (subtiers.net) for the tiers of players you see.", "Sends the public account IDs of these players, never yours unless you look at yourself."),
	UPDATES("Look for updates", "Asks modrinth.com once per start whether a newer Atomic Client exists.", "Downloads nothing by itself."),
	MIC("Microphone for Hey Atomic", "Listens all the time while the game runs, so you can say Hey Atomic. Windows turns the sound into words on this PC. Words without the name before them are thrown away at once.", "No sound is saved or sent. Only a sentence after Hey Atomic goes to your AI service, if you connected one."),
	SYSTEM("Change Windows settings for the game", "Lets Atomic change a few Windows settings for this game when you click Apply in Performance: power plan, Game Mode, graphics card for Java, game priority, background capture. You see the list before and tick each one.", "Changes only these settings, only on this PC, and puts each one back with one click on Undo."),
	AI("AI helper", "Sends what you type to the AI service you enter yourself, plus game settings and logs you attach.", "Every change is shown first and needs a click on Confirm.");

	public final String title, what, where;

	Permission(String title, String what, String where) {
		this.title = title;
		this.what = what;
		this.where = where;
	}

	private static JsonObject store() {
		if (!Config.global.has("permissions") || !Config.global.get("permissions").isJsonObject()) Config.global.add("permissions", new JsonObject());
		return Config.global.getAsJsonObject("permissions");
	}

	public boolean granted() {
		JsonObject o = store();
		return o.has(name()) && o.get(name()).getAsBoolean();
	}

	/** False until the user answered yes or no. */
	public boolean decided() {
		return store().has(name());
	}

	public void set(boolean yes) {
		store().addProperty(name(), yes);
		Config.save();
	}
}
