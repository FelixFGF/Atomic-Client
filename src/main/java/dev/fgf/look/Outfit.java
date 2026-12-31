package dev.fgf.look;

import dev.fgf.FgfClient;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

/** What one player wears and does. Sent through the relay as a short text, so every field must survive bad input. */
public final class Outfit {
	public static final RenderStateDataKey<Worn> KEY = RenderStateDataKey.create(() -> FgfClient.ID + ":outfit");

	public int hat, wings, back, pet, cape, outfit;
	public float hatSize = 1, wingSize = 1;
	public int paint, aura;
	public String emote = "";
	/** Arrow model of another player as {model, size %, turns}, null for the plain arrow. */
	int[] arrow;
	public long since; // nanoTime of the start of the emote
	/** Pictures and tests: the beat position to show instead of the music, NaN = real. */
	public double freeze = Double.NaN;
	public float yaw;
	/** When the facing of the emote was last turned along with the head (nanoseconds), for the smooth turn. */
	public long yawAt;
	/** Whose emote this player joined, null = an own one, and the seat in the circle, 1 to 7. See Circle. */
	public java.util.UUID lead;
	public int seat;
	public int orbit;
	/** Look of the name, null = none sent. */
	public dev.fgf.view.Names.Plate plate;
	/** Code of a skin put on while playing, see Skins. */
	public String skin = "";
	/** Walk and hit animations of another player, null = none. The own ones are read from the settings. */
	int[] stance;
	/** The newer motions of another player, null = none. */
	int[] moves;
	/** Shared by all versions of the same player's outfit, so nothing jumps when a new text arrives. */
	public Motion motion = new Motion();
	/** Style of the 3D models this player chose. Versions that do not send it mean the standard. */
	public boolean pixel = true;

	/** One player in one frame. */
	public static final class Worn {
		/** 1 = floats without weight, only in menus. */
		public float hover;
		public final Outfit o;
		public final Emotes.Emote emote;
		public final Emotes.Move move;
		/** The emote was stopped a moment ago and is blending out. */
		public final boolean fading;
		public final com.mojang.blaze3d.vertex.PoseStack base = new com.mojang.blaze3d.vertex.PoseStack();
		public float speed, up;
		public boolean ground, flying, based, armored, armorOver, sprint, climb, back;
		/** A preview brings its own, or it would shake the player in the world. */
		public Body body;
		/** The motions of this frame are worked out. Set from outside, the body keeps still. */
		public boolean stepped;
		/** A preview of the movement animations: they show even when switched off, and "away" without waiting. */
		public boolean preview, away;
		/** Drawn by a menu figure: the shared model may still hide its head from the cockpit view. */
		public boolean menu;
		/** The player here does not want to see this cape. */
		boolean noCape;
		/** Sits in the circle of another player: the fire is drawn there. */
		boolean guest;
		/** The style the things of this player are drawn in here. */
		boolean pixel;
		/** Atomic Link: 1 = holds the hand of a linked player on the right, -1 on the left. */
		int hold;

		public Worn(Outfit o) {
			this.o = o;
			pixel = o == Wear.own ? Emotes.pixel() : o.pixel;
			body = o.motion.body;
			Emotes.Emote now = Emotes.get(o.emote), shown = now;
			float t = o == Wear.own && Finale.active() ? Finale.t : (System.nanoTime() - o.since) / 1e9f, out = 1;
			Motion mo = o.motion;
			if (now != null) {
				mo.last = now;
				mo.lastT = t;
				mo.endAt = 0;
			} else if (mo.last != null) { // a stopped emote that moves on for a moment while its pose blends back to normal
				long at = System.nanoTime();
				if (mo.endAt == 0) mo.endAt = at;
				float gone = (at - mo.endAt) / 1e9f;
				if (gone < Fresh.OUT && mo.last instanceof Fresh.Keyed) {
					shown = mo.last;
					t = mo.lastT + gone;
					out = 1 - gone / Fresh.OUT;
				} else mo.last = null;
			}
			emote = shown;
			fading = now == null && shown != null;
			move = shown == null ? null : new Emotes.Move(t, o.freeze);
			if (move != null) move.out = out;
		}
	}

	public String encode() {
		String s = String.join(";", Wear.HATS[hat], Wear.WINGS[wings], Wear.BACKS[back], Wear.PETS[pet], Wear.CAPES[cape], Float.toString(hatSize), Float.toString(wingSize),
				Integer.toHexString(paint), emote.equals(Finale.ID) || emote.equals(Crown.ID) ? "" : emote, // the cutscenes stay on this computer
				Integer.toString(orbit), dev.fgf.view.Names.shared(), Skins.code(), Stance.module == null ? "" : Stance.module.shared(), Arrows.module == null ? "" : Arrows.module.shared(), Wear.OUTFITS[outfit], Emotes.pixel() ? "" : "s"), more = Stance.module == null ? "" : Stance.module.fresh();
		// older versions do not read the last part. A text above 300 would be thrown away as a whole.
		return more.isEmpty() || s.length() + 1 + more.length() > 300 ? s : s + ";" + more;
	}

	private static int index(String[] list, String s) {
		for (int i = 0; i < list.length; i++) if (list[i].equals(s)) return i;
		return 0;
	}

	/** Reads the text of another player. Unknown parts are simply not worn. */
	public static Outfit decode(String s, Outfit before) {
		Outfit o = new Outfit();
		if (before != null) o.motion = before.motion;
		String[] a = s.split(";", -1);
		if (a.length < 10 || s.length() > 300) return o;
		o.hat = index(Wear.HATS, a[0]);
		o.wings = index(Wear.WINGS, a[1]);
		o.back = index(Wear.BACKS, a[2]);
		o.pet = index(Wear.PETS, a[3]);
		// names of older versions
		o.cape = index(Wear.CAPES, a[4].equals("Creator") ? "Media" : a[4].equals("Beta Tester") ? Wear.BETA : a[4]);
		try {
			o.hatSize = size(a[5]);
			o.wingSize = size(a[6]);
			o.paint = Integer.parseUnsignedInt(a[7], 16);
			o.orbit = Math.floorMod(Integer.parseInt(a[9]), Emotes.ORBITS.length);
		} catch (NumberFormatException e) {
			o.hatSize = o.wingSize = 1;
		}
		if (a.length > 10) o.plate = dev.fgf.view.Names.Plate.decode(a[10]);
		if (a.length > 11 && Skins.valid(a[11])) o.skin = a[11];
		if (a.length > 12) o.stance = Stance.read(a[12]);
		if (a.length > 13) o.arrow = Arrows.read(a[13]);
		if (a.length > 14) o.outfit = index(Wear.OUTFITS, a[14]);
		if (a.length > 15) o.pixel = !a[15].equals("s");
		if (a.length > 16) o.moves = Stance.fresh(a[16]);
		o.emote = Emotes.get(a[8]) == null || a[8].equals(Finale.ID) || a[8].equals(Crown.ID) ? "" : a[8];
		boolean same = before != null && before.emote.equals(o.emote);
		o.since = same ? before.since : System.nanoTime();
		o.yaw = same ? before.yaw : Float.NaN;
		return o;
	}

	private static float size(String s) {
		float f = Float.parseFloat(s);
		return Float.isFinite(f) ? Math.clamp(f, 0.5f, 1.8f) : 1;
	}
}
