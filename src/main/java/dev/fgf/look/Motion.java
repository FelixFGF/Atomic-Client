package dev.fgf.look;

/** What keeps moving between two frames for one player: the beat of the wings, the tricks and the pet. */
public final class Motion {
	/** The movement clips of this player. */
	final Body body = new Body();
	/** 0 = walks, 1 = runs, and what is between them. */
	float fast;
	// the walk and hit animations of this player
	float air, land, still;
	/** The last emote of this player, how far it had come, and since when it is over (0 = still playing). */
	Emotes.Emote last;
	float lastT;
	long endAt;
	/** Away from the keyboard: since when, where the eyes were, how far the chair and the sleep have come. */
	long awaySince;
	float look, tilt, chair, doze, hurt;
	boolean wasRed;
	boolean was = true, left, hitting;
	long posed;

	float wingPhase, wingSpeed = 2, wingWide = 7, wingOpen = 34;
	long wingAt;
	/** Cloth in the world and in menus, where the same player is drawn turned and larger. */
	final Cloak cloak = new Cloak(), menuCloak = new Cloak();

	final Pet pet = new Pet();

	private double jumpFrom;
	private long jumpAt;
	private boolean flown;
	float flip;
	int trick = -1;

	/** Once per frame: every real jump starts the next trick, stepping down a block does not. */
	void jump(boolean ground, double py) {
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - jumpAt) / 1e9f);
		jumpAt = now;
		if (ground) {
			jumpFrom = py;
			flown = false;
		} else if (!flown && py - jumpFrom > 0.12) {
			flown = true;
			trick = (trick + 1) % 4;
			flip = 0.001f;
		}
		if (flip > 0) flip += dt / (ground ? 0.2f : 0.46f); // a short jump ends it faster, it never stops halfway
		if (flip >= 1) flip = 0;
	}
}
