package dev.fgf.look;

import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import dev.fgf.ui.Theme;
import net.minecraft.util.Mth;

/** Own way to stand, run, jump and land. Only the picture of a player changes, never the movement. */
public final class Stance extends Module implements dev.fgf.ui.OverlayScreen.Custom {
	public static Stance module;
	private final Setting.Choice idle = choice("idle", "Standing", 1, "Vanilla", "Relaxed", "Arms crossed", "Hands on hips", "Looking around", "Stretching", "Hands behind the head", "Tapping a foot",
			"At ease", "On guard", "Deep in thought", "Cold feet", "Loosening up", "Hands behind the back"), run = choice("run", "Running", 1, "Vanilla", "Sprinter", "Arms back", "Cool", "Leaps", "Skater", "Flying hero", "Wild arms",
			"Full sprint", "Light jog", "Low charge", "Long bounds", "Hobby horse"),
			walk = choice("walk", "Walking", 1, "Vanilla", "Loose", "March", "Tiptoe", "Bouncy", "Swagger", "Zombie", "Sneaky",
			"Easy stroll", "Heavy boots", "Tightrope", "On the prowl", "Show walk"), hit = choice("hit", "Hitting", 1, "Vanilla", "Chop", "Slash left and right", "Thrust", "Uppercut", "Kick", "Hammer with both hands", "Backhand", "Fists left and right", "Scissors",
			"Heavy cut", "Rising cut", "Wide sweep", "Backhand cut", "Lunge", "Two-handed smash", "Spinning cut", "Quick jab", "Haymaker", "Hammer throw");
	private final Setting.Num amount = num("amount", "Strength of the motion", 100, 20, 160, 10, "%");
	private final dev.fgf.menu.Figure figure = new dev.fgf.menu.Figure();
	private final Setting.Bool jump = bool("jump", "Jump and landing", true);
	private final Setting.Choice leap = choice("jump_style", "In the air", 0, "Open arms", "Tucked in", "Star", "Vanilla",
			"Long leap", "Knees up", "Swan", "Corkscrew", "Somersault", "Hero landing"), hurt = choice("hurt", "Getting hit", 1, "Vanilla", "Flinch", "Stagger", "Shake it off"),
			afk = choice("afk", "Away for a while", 2, "Nothing", "Takes a chair", "Takes a chair and falls asleep");
	private final Setting.Choice sneak = choice("sneak", "Sneak", 0, "Vanilla", "Stalker"), swim = choice("swim", "Swim", 0, "Vanilla", "Front crawl"), glide = choice("glide", "Elytra", 0, "Vanilla", "Sky diver"),
			climb = choice("climb", "Climbing", 0, "Vanilla", "Hand over hand");
	private final Setting.Bool blink = bool("blink", "Players blink", true);
	private final Setting.Num after = num("afk_after", "Away after", 60, 10, 300, 10, " s");

	public Stance() {
		super("stance", "Movement animations", Category.COSMETICS, Cost.NONE, Risk.SAFE, false, "Own motions for standing, walking, running, hitting, jumping and landing. Others with Atomic Client see them too, the hits themselves stay the same.");
		group("Outfit");
		module = this;
	}

	/** The choices for the others: standing, running, walking, hitting, jumping, strength. Empty while switched off. */
	String shared() {
		return on() ? old(idle, OLD, "112251") + "." + old(run, OLD, "11244") + "." + old(walk, OLD, "12375") + "." + old(hit, OLD + 2, "1427362386") + "." + (code(old(leap, 4, "012110"))) + "." + Math.round(amount.f()) : "";
	}

	/** That many motions were in the lists when others began to read them, the hits have two more. */
	private static final int OLD = 8;

	/** Older versions know only the first motions. For a newer one they get the most similar of those. */
	private static int old(Setting.Choice c, int known, String like) {
		return c.v < known ? c.v : like.charAt(c.v - known) - '0';
	}

	/** The newer motions for the others: standing, walking, running, jumping, hitting, and one bit each for sneaking, swimming, elytra and climbing. Empty = none. */
	String fresh() {
		if (!on()) return "";
		String s = Math.max(0, idle.v - OLD + 1) + "." + Math.max(0, walk.v - OLD + 1) + "." + Math.max(0, run.v - OLD + 1) + "." + (jump.v ? Math.max(0, leap.v - 3) : 0) + "." + Math.max(0, hit.v - OLD - 1) + "." + (sneak.v | swim.v << 1 | glide.v << 2 | climb.v << 3);
		return s.equals("0.0.0.0.0.0") ? "" : s;
	}

	static int[] fresh(String s) {
		String[] a = s.split("\\.");
		if (a.length != 6) return null;
		int[] v = new int[6];
		try {
			for (int i = 0; i < 6; i++) v[i] = Math.clamp(Integer.parseInt(a[i]), 0, 99); // Body ignores a number it does not know
		} catch (NumberFormatException e) {
			return null;
		}
		return v;
	}

	/** Tells the mixer which clips this player has chosen. */
	private void choose(Body b, int[] o, float strength) {
		b.idle = o == null ? Math.max(0, idle.v - OLD + 1) : o[0];
		b.walk = o == null ? Math.max(0, walk.v - OLD + 1) : o[1];
		b.run = o == null ? Math.max(0, run.v - OLD + 1) : o[2];
		b.jump = o == null ? jump.v ? Math.max(0, leap.v - 3) : 0 : o[3];
		b.hit = o == null ? Math.max(0, hit.v - OLD - 1) : o[4];
		int bits = o == null ? sneak.v | swim.v << 1 | glide.v << 2 | climb.v << 3 : o[5];
		b.stalk = (bits & 1) != 0;
		b.crawl = (bits & 2) != 0;
		b.dive = (bits & 4) != 0;
		b.ladder = (bits & 8) != 0;
		b.amount = strength;
	}

	boolean blinks() {
		return on() && blink.v;
	}

	/** Jump, hurt, away and its time in one number: older clients only ask whether it is zero. */
	private int code(int air) {
		return (jump.v ? 1 + air : 0) + 10 * hurt.v + 100 * afk.v + 1000 * (after.i() / 10);
	}

	/** Reads the choices of another player, null if there are none or they make no sense. */
	static int[] read(String s) {
		String[] a = s.split("\\.");
		if (a.length != 6) return null;
		int[] v = new int[6];
		try {
			for (int i = 0; i < 6; i++) v[i] = Math.clamp(Integer.parseInt(a[i]), 0, i == 5 ? 160 : i == 4 ? 30999 : 9); // a number without a motion does nothing
		} catch (NumberFormatException e) {
			return null;
		}
		return v;
	}

	void pose(PlayerModel m, AvatarRenderState s, Outfit.Worn w) {
		boolean mine = w.o == Wear.own;
		int[] o = w.o.stance;
		if (mine ? !on() && !w.preview : o == null) return;
		choose(w.body, mine ? null : w.o.moves == null ? NONE : w.o.moves, (mine ? amount.f() : o[5]) / 100);
		simple(m, s, w, w.body, mine, o);
		Steps.pose(m, s, w);
	}

	private static final int[] NONE = new int[6];

	/** The first generation of motions, written straight into the parts. Does nothing where a clip was chosen. */
	private void simple(PlayerModel m, AvatarRenderState s, Outfit.Worn w, Body b, boolean mine, int[] o) {
		if (s.isUsingItem) return; // shield up, bow drawn, eating: the arms of the game must be seen
		int standing = b.idle > 0 ? 0 : mine ? idle.v : o[0], running = b.run > 0 ? 0 : mine ? run.v : o[1], walking = b.walk > 0 ? 0 : mine ? walk.v : o[2], hits = b.hit > 0 ? 0 : mine ? hit.v : o[3];
		int code = mine ? code(leap.v) : o[4];
		boolean jumps = b.jump == 0 && code % 10 != 0;
		float strength = (mine ? amount.f() : o[5]) / 100;
		Motion a = w.o.motion; // every player keeps their own steps
		long now = System.nanoTime();
		float dt = Math.min(0.05f, (now - a.posed) / 1e9f), t = s.ageInTicks / 20;
		a.posed = now;
		if (s.isPassenger || s.isVisuallySwimming || w.flying || s.isCrouching) {
			a.awaySince = now;
			a.chair = 0;
			return;
		}
		// away: nothing moves, not even the eyes
		float look = s.bodyRot + s.yRot;
		if (w.speed > 0.05f || !w.ground || s.attackTime > 0 || s.hasRedOverlay || Math.abs(Mth.wrapDegrees(look - a.look)) > 0.5f || Math.abs(s.xRot - a.tilt) > 0.5f || a.awaySince == 0) {
			a.awaySince = now;
			a.look = look;
			a.tilt = s.xRot;
		}
		int away = code / 100 % 10, wait = code / 1000 > 0 ? 10 * (code / 1000) : 60;
		if (w.away) a.awaySince = now - (wait + 3) * 1_000_000_000L;
		boolean gone = away > 0 && now - a.awaySince > wait * 1_000_000_000L;
		a.chair = Mth.clamp(a.chair + (gone ? 1.1f : -4) * dt, 0, 1);
		if (w.ground && !a.was) a.land = 1;
		a.was = w.ground;
		float land = a.land = Math.max(0, a.land - dt * 3.5f);
		float air = a.air = Mth.clamp(a.air + (w.ground ? -6 : 5) * dt, 0, 1);
		float still = a.still = Mth.clamp(a.still + (w.speed < 0.08f && w.ground && s.attackTime <= 0 ? 4 : -7) * dt, 0, 1);
		boolean free = s.rightHandItemState.isEmpty() && s.leftHandItemState.isEmpty();
		float breath = 0.03f * Mth.sin(t * 1.8f);
		if (still > 0 && a.chair <= 0) switch (standing) {
			case 1 -> {
				m.leftLeg.zRot = mix(m.leftLeg.zRot, -0.07f, still);
				m.rightLeg.zRot = mix(m.rightLeg.zRot, 0.07f, still);
				m.leftArm.zRot = mix(m.leftArm.zRot, -0.10f - breath, still);
				m.rightArm.zRot = mix(m.rightArm.zRot, 0.10f + breath, still);
				m.body.yRot += 0.05f * Mth.sin(t * 0.7f) * still;
			}
			case 2 -> {
				if (free) {
					arm(m.rightArm, -0.95f + breath, -0.75f, 0, still);
					arm(m.leftArm, -0.80f + breath, 0.75f, 0, still);
				}
			}
			case 3 -> {
				if (free) {
					arm(m.rightArm, 0.10f, 0.35f, 0.62f + breath, still);
					arm(m.leftArm, 0.10f, -0.35f, -0.62f - breath, still);
				}
			}
			case 4 -> { // the head wanders, the weight moves from leg to leg
				m.head.yRot += (0.75f * Mth.sin(t * 0.55f) + 0.15f * Mth.sin(t * 1.9f)) * still;
				m.head.xRot += 0.12f * Mth.sin(t * 0.8f) * still;
				m.body.zRot += 0.04f * Mth.sin(t * 0.55f) * still;
				m.leftLeg.zRot -= 0.06f * still;
				m.rightLeg.zRot += 0.06f * still;
			}
			case 5 -> { // every nine seconds a long stretch
				float k = Mth.clamp(Mth.sin((t % 9) / 3.2f * Mth.PI) * 1.6f, 0, 1) * (t % 9 < 3.2f ? 1 : 0) * still;
				if (free) {
					arm(m.rightArm, -2.95f, 0, 0.42f + breath, k);
					arm(m.leftArm, -2.95f, 0, -0.42f - breath, k);
				}
				m.head.xRot -= 0.35f * k;
				m.body.xRot -= 0.06f * k;
			}
			case 6 -> {
				if (free) {
					arm(m.rightArm, -2.75f + breath, -0.85f, 0.35f, still);
					arm(m.leftArm, -2.75f + breath, 0.85f, -0.35f, still);
				}
				m.head.xRot -= 0.12f * still;
				m.leftLeg.zRot -= 0.05f * still;
			}
			case 7 -> {
				float tap = Math.max(0, Mth.sin(t * 9)) * (t % 5 < 2.5f ? 1 : 0);
				m.rightLeg.xRot -= 0.16f * tap * still;
				m.rightLeg.zRot += 0.07f * still;
				m.head.zRot += 0.06f * Mth.sin(t * 2.2f) * still;
				if (free) arm(m.leftArm, 0.10f, -0.35f, -0.62f, still);
			}
			default -> {
			}
		}
		a.fast = Mth.clamp(a.fast + (w.sprint ? 6 : -6) * dt, 0, 1);
		float go = w.ground ? Mth.clamp(w.speed * 3, 0, 1) * a.fast : 0, step = Mth.cos(s.walkAnimationPos * 0.6662f);
		if (go > 0) switch (running) {
			case 1 -> {
				m.rightArm.xRot = mix(m.rightArm.xRot, -0.75f + step * 1.05f, go * (s.attackTime > 0 ? 0 : 1));
				m.leftArm.xRot = mix(m.leftArm.xRot, -0.75f - step * 1.05f, go);
				m.head.xRot -= 0.05f * go;
			}
			case 2 -> {
				if (s.attackTime <= 0) arm(m.rightArm, 1.15f + 0.06f * step, 0, 0.22f, go);
				arm(m.leftArm, 1.15f - 0.06f * step, 0, -0.22f, go);
			}
			case 4 -> { // long flying steps
				m.rightLeg.xRot = mix(m.rightLeg.xRot, 1.25f * step, go);
				m.leftLeg.xRot = mix(m.leftLeg.xRot, -1.25f * step, go);
				m.rightArm.xRot = mix(m.rightArm.xRot, -1.4f * step, go * (s.attackTime > 0 ? 0 : 1));
				m.leftArm.xRot = mix(m.leftArm.xRot, 1.4f * step, go);
				m.rightArm.zRot += 0.25f * go;
				m.leftArm.zRot -= 0.25f * go;
			}
			case 5 -> { // pushes off sideways, the body leans over the standing leg
				m.rightLeg.xRot = mix(m.rightLeg.xRot, 0.55f * Math.max(0, step), go);
				m.leftLeg.xRot = mix(m.leftLeg.xRot, 0.55f * Math.max(0, -step), go);
				m.rightLeg.zRot += 0.42f * Math.max(0, step) * go;
				m.leftLeg.zRot -= 0.42f * Math.max(0, -step) * go;
				m.body.zRot += 0.10f * step * go;
				if (s.attackTime <= 0) arm(m.rightArm, 0.75f * step, 0, 0.30f, go);
				arm(m.leftArm, -0.75f * step, 0, -0.30f, go);
			}
			case 3 -> {
				m.body.zRot += 0.06f * step * go;
				m.rightArm.zRot += 0.16f * go;
				m.leftArm.zRot -= 0.16f * go;
			}
			case 6 -> { // one fist ahead
				if (s.attackTime <= 0) arm(m.rightArm, -3.0f, 0, 0.08f, go);
				arm(m.leftArm, 0.55f, 0, -0.10f, go);
				m.head.xRot -= 0.12f * go;
			}
			case 7 -> {
				if (s.attackTime <= 0) arm(m.rightArm, -2.5f + 0.9f * Mth.sin(t * 11), 0, 0.5f + 0.3f * Mth.cos(t * 13), go);
				arm(m.leftArm, -2.5f + 0.9f * Mth.cos(t * 12), 0, -0.5f - 0.3f * Mth.sin(t * 10), go);
				m.head.zRot += 0.14f * Mth.sin(t * 7) * go;
			}
			default -> {
			}
		}
		walking(m, Mth.clamp((w.speed - 0.05f) * 7, 0, 1) * (1 - go) * (w.ground ? 1 : 0), s, walking, strength);
		hitting(m, s.attackTime, a, hits, strength);
		hurting(m, a, s.hasRedOverlay, code / 10 % 10, strength, dt);
		if (a.chair > 0) sit(m, a.chair, away == 2 && now - a.awaySince > (wait + 6) * 1_000_000_000L, a, t, dt);
		else a.doze = 0;
		if (!jumps) return;
		int style = code % 10;
		if (air > 0 && style == 2) {
			m.rightLeg.xRot = mix(m.rightLeg.xRot, -1.35f, air);
			m.leftLeg.xRot = mix(m.leftLeg.xRot, -1.15f, air);
			arm(m.rightArm, -0.9f, -0.3f, 0.2f, air);
			arm(m.leftArm, -0.9f, 0.3f, -0.2f, air);
			m.head.xRot += 0.25f * air;
		} else if (air > 0 && style == 3) {
			arm(m.rightArm, 0, 0, 2.2f, air);
			arm(m.leftArm, 0, 0, -2.2f, air);
			m.rightLeg.zRot = mix(m.rightLeg.zRot, 0.6f, air);
			m.leftLeg.zRot = mix(m.leftLeg.zRot, -0.6f, air);
		} else if (air > 0 && style != 4) {
			float rise = Mth.clamp(w.up * 2.2f, -1, 1);
			m.rightArm.zRot += (0.30f - 0.25f * Math.min(0, rise)) * air;
			m.leftArm.zRot -= (0.30f - 0.25f * Math.min(0, rise)) * air;
			m.rightLeg.xRot = mix(m.rightLeg.xRot, -0.35f * (1 + rise), air * 0.8f);
			m.leftLeg.xRot = mix(m.leftLeg.xRot, 0.35f * (1 + rise), air * 0.8f);
		}
		if (land > 0) {
			float k = Mth.sin(land * Mth.PI) * 0.5f;
			m.rightArm.zRot += 0.5f * k;
			m.leftArm.zRot -= 0.5f * k;
			m.head.xRot += 0.35f * k;
		}
	}

	private static void walking(PlayerModel m, float k, AvatarRenderState s, int walk, float a) {
		if (k <= 0 || walk == 0) return;
		float p = s.walkAnimationPos * 0.6662f, step = Mth.cos(p), twice = Mth.sin(2 * p);
		boolean free = s.attackTime <= 0;
		switch (walk) {
			case 1 -> { // shoulders roll against the hips
				m.body.zRot += 0.05f * a * step * k;
				m.body.yRot += 0.12f * a * step * k;
				m.head.zRot -= 0.04f * a * step * k;
				if (free) m.rightArm.xRot = mix(m.rightArm.xRot, -0.65f * a * step - 0.12f, k);
				m.leftArm.xRot = mix(m.leftArm.xRot, 0.65f * a * step - 0.12f, k);
				m.rightArm.zRot += 0.10f * k;
				m.leftArm.zRot -= 0.10f * k;
			}
			case 2 -> { // stiff arms, high knees
				if (free) m.rightArm.xRot = mix(m.rightArm.xRot, -1.15f * a * step, k);
				m.leftArm.xRot = mix(m.leftArm.xRot, 1.15f * a * step, k);
				m.rightLeg.xRot = mix(m.rightLeg.xRot, step < 0 ? 1.20f * a * step : 0.30f * step, k);
				m.leftLeg.xRot = mix(m.leftLeg.xRot, step > 0 ? -1.20f * a * step : -0.30f * step, k);
			}
			case 3 -> { // hands up in front, small careful steps
				if (free) arm(m.rightArm, -1.05f + 0.10f * twice, -0.25f, 0.10f, k);
				arm(m.leftArm, -1.05f - 0.10f * twice, 0.25f, -0.10f, k);
				m.rightLeg.xRot = mix(m.rightLeg.xRot, 0.38f * a * step, k);
				m.leftLeg.xRot = mix(m.leftLeg.xRot, -0.38f * a * step, k);
				m.head.yRot += 0.30f * a * Mth.sin(p * 0.35f) * k;
			}
			case 4 -> { // happy, the arms fly out with every step
				m.rightArm.zRot += (0.30f + 0.28f * twice) * a * k;
				m.leftArm.zRot -= (0.30f + 0.28f * twice) * a * k;
				m.head.zRot += 0.10f * a * step * k;
				m.head.y -= 0.5f * a * Math.abs(twice) * k;
			}
			case 5 -> { // wide shoulders, big swings
				m.body.yRot += 0.24f * a * step * k;
				m.body.zRot += 0.08f * a * step * k;
				if (free) arm(m.rightArm, -0.9f * a * step, 0, 0.32f, k);
				arm(m.leftArm, 0.9f * a * step, 0, -0.32f, k);
				m.head.xRot -= 0.10f * k;
				m.head.zRot -= 0.07f * a * step * k;
			}
			case 6 -> { // arms out, the legs drag
				if (free) arm(m.rightArm, -1.55f + 0.08f * twice, -0.06f, 0, k);
				arm(m.leftArm, -1.55f - 0.08f * twice, 0.06f, 0, k);
				m.rightLeg.xRot = mix(m.rightLeg.xRot, 0.45f * a * step, k);
				m.leftLeg.xRot = mix(m.leftLeg.xRot, -0.20f * a * step, k);
				m.head.zRot += 0.22f * k;
			}
			case 7 -> { // ducked, arms held close, the head checks left and right
				m.head.xRot += 0.15f * k;
				m.head.yRot += 0.55f * a * Mth.sin(p * 0.25f) * k;
				if (free) arm(m.rightArm, -0.55f, -0.35f, 0.18f, k);
				arm(m.leftArm, -0.55f, 0.35f, -0.18f, k);
				m.rightLeg.xRot = mix(m.rightLeg.xRot, 0.85f * a * step, k);
				m.leftLeg.xRot = mix(m.leftLeg.xRot, -0.85f * a * step, k);
			}
			default -> {
			}
		}
	}

	/** A short answer of the body to the red flash of a hit. */
	private static void hurting(PlayerModel m, Motion a, boolean red, int way, float strength, float dt) {
		if (red && !a.wasRed) a.hurt = 1;
		a.wasRed = red;
		a.hurt = Math.max(0, a.hurt - dt * 2.4f);
		if (a.hurt <= 0 || way == 0) return;
		float k = Mth.sin(a.hurt * Mth.PI) * strength;
		switch (way) {
			case 1 -> {
				m.head.xRot += 0.45f * k;
				arm(m.rightArm, -1.5f, -0.5f, 0.1f, Math.min(1, k));
				arm(m.leftArm, -1.5f, 0.5f, -0.1f, Math.min(1, k));
			}
			case 2 -> {
				m.body.zRot += 0.18f * Mth.sin(a.hurt * 14) * k;
				m.head.zRot -= 0.30f * Mth.sin(a.hurt * 14) * k;
				m.rightArm.zRot += 0.9f * k;
				m.leftArm.zRot -= 0.9f * k;
				m.rightLeg.xRot -= 0.35f * k;
			}
			default -> {
				m.head.yRot += 0.6f * Mth.sin(a.hurt * 22) * k;
				m.body.yRot += 0.12f * Mth.sin(a.hurt * 22) * k;
			}
		}
	}

	/** On the chair that PlayerLook draws; after a while the head sinks. */
	private static void sit(PlayerModel m, float chair, boolean sleepy, Motion a, float t, float dt) {
		float k = chair * chair * (3 - 2 * chair);
		a.doze = Mth.clamp(a.doze + (sleepy ? 0.35f : -3) * dt, 0, 1);
		float z = a.doze, breath = Mth.sin(t * (z > 0.5f ? 1.1f : 1.8f));
		m.root().y += 3 * k;
		arm(m.rightLeg, -1.45f, 0.16f, 0.03f, k);
		arm(m.leftLeg, -1.45f, -0.16f, -0.03f, k);
		arm(m.rightArm, -0.55f + 0.02f * breath, -0.25f, 0.06f, k);
		arm(m.leftArm, -0.55f - 0.02f * breath, 0.25f, -0.06f, k);
		m.body.xRot = mix(m.body.xRot, 0, k);
		m.body.yRot = mix(m.body.yRot, 0, k);
		m.body.zRot = mix(m.body.zRot, 0, k);
		m.head.xRot = mix(m.head.xRot, 0.10f + 0.50f * z + 0.04f * breath * z, k);
		m.head.yRot = mix(m.head.yRot, (1 - z) * 0.45f * Mth.sin(t * 0.4f), k);
		m.head.zRot = mix(m.head.zRot, 0.22f * z, k);
	}

	/** t = 0..1 through one hit. */
	private static void hitting(PlayerModel m, float t, Motion o, int hit, float a) {
		boolean now = t > 0;
		if (now && !o.hitting) o.left = !o.left;
		o.hitting = now;
		if (!now || hit == 0) return;
		float k = Math.min(1, t * 7) * Math.min(1, (1 - t) * 3.5f), go = 1 - (1 - t) * (1 - t) * (1 - t), bow = Mth.sin(t * Mth.PI) * a;
		switch (hit) {
			case 1 -> {
				arm(m.rightArm, mix(-3.0f, -0.30f, go), -0.15f, 0.05f, k);
				m.body.xRot += 0.22f * bow;
				m.leftArm.xRot += 0.5f * bow;
			}
			case 2 -> {
				float side = o.left ? 1 : -1;
				arm(m.rightArm, -1.45f, side * mix(-1.25f, 0.95f, go), 0, k);
				m.body.yRot += side * mix(-0.40f, 0.40f, go) * k * a;
				m.leftArm.zRot -= 0.5f * bow;
			}
			case 3 -> {
				arm(m.rightArm, -1.57f, -0.10f, 0, k);
				m.rightArm.z -= 4 * bow; // the whole shoulder goes forward
				m.body.yRot -= 0.35f * bow;
				m.leftArm.xRot += 0.8f * bow;
			}
			case 4 -> {
				arm(m.rightArm, mix(0.75f, -2.75f, go), 0.10f, 0, k);
				m.body.xRot -= 0.16f * bow;
				m.head.xRot -= 0.20f * bow;
			}
			case 5 -> {
				m.rightLeg.xRot = mix(m.rightLeg.xRot, -1.55f, Math.min(1, bow));
				m.body.xRot -= 0.20f * bow;
				arm(m.rightArm, 0.45f, 0, 0.75f, k);
				arm(m.leftArm, -0.45f, 0, -0.75f, k);
			}
			case 6 -> {
				arm(m.rightArm, mix(-2.9f, -0.45f, go), -0.45f, 0, k);
				arm(m.leftArm, mix(-2.9f, -0.45f, go), 0.45f, 0, k);
				m.body.xRot += 0.35f * bow;
			}
			case 7 -> {
				arm(m.rightArm, -1.5f, mix(1.0f, -1.3f, go), 0.1f, k);
				m.body.yRot += mix(0.45f, -0.45f, go) * k * a;
				m.head.zRot += 0.08f * bow;
			}
			case 8 -> {
				var punch = o.left ? m.leftArm : m.rightArm;
				var guard = o.left ? m.rightArm : m.leftArm;
				float side = o.left ? 1 : -1;
				arm(punch, -1.57f, 0, 0, k);
				punch.z -= 3.5f * bow;
				arm(guard, -1.2f, side * 0.6f, 0, k);
				m.body.yRot += side * 0.30f * bow;
			}
			case 9 -> {
				arm(m.rightArm, -1.5f, mix(-1.1f, 0.6f, go), 0, k);
				arm(m.leftArm, -1.5f, mix(1.1f, -0.6f, go), 0, k);
				m.body.xRot += 0.12f * bow;
			}
			default -> {
			}
		}
	}

	private static final String[] PARTS = {"Standing", "Walking", "Running", "Hitting", "Jumping", "Getting hit", "Away for a while", "Sneak", "Swim", "Elytra", "Climbing"};
	private int[] seen;
	private int changed = -1;
	private float until;

	/** Shows the motion that was just changed; left alone it goes through all of them. */
	@Override
	public float inspect(dev.fgf.ui.Ui u, float x, float y, float w) {
		int[] now = {idle.v, walk.v, run.v, hit.v, jump.v ? 1 : 0, leap.v, hurt.v, afk.v, sneak.v, swim.v, glide.v, climb.v};
		if (seen != null) for (int i = 0; i < now.length; i++) if (now[i] != seen[i]) {
			changed = i;
			until = u.time + 8;
		}
		seen = now;
		float t = u.time % 24;
		int part = u.time < until ? changed < 5 ? changed : changed - 1 : t < 3 ? 0 : t < 5.5f ? 1 : t < 8 ? 2 : t < 10.4f ? 3 : t < 13.2f ? 4 : t < 14.5f ? 5 : t < 16.5f ? 7 : t < 19 ? 8 : t < 21 ? 9 : t < 23 ? 10 : 6;
		figure.motions = true;
		figure.walk = part == 1 || part == 7 ? 0.30f : part == 2 || part == 8 ? 0.95f : 0;
		figure.hit = part == 3 ? Math.min(1, u.time % 1.2f / 0.3f) % 1 : 0;
		figure.sword = part == 3 && !(hit.v == 5 || hit.v == 8 || hit.v == OLD + 9 || hit.v == OLD + 10); // fists and kicks
		figure.air = part == 4 && u.time % 1.4f < 0.7f;
		figure.sneak = part == 7;
		figure.swim = part == 8;
		figure.glide = part == 9;
		figure.climb = part == 10;
		figure.hurt = part == 5 && u.time % 1.1f < 0.3f;
		figure.away = part == 6;
		figure.turn = part == 8 || part == 9 ? 75 : part == 10 ? 145 : 35;
		u.rect(x, y + 4, w, 190, Theme.R, Theme.wash(0x0E));
		u.text(dev.fgf.ui.SdfFont.TEXT, dev.fgf.core.T.t("Preview") + ": " + dev.fgf.core.T.t(PARTS[part]), x + 10, y + 12, 9, Theme.MUTED);
		figure.draw(u.g, x, y + 16, w, 176, dev.fgf.ui.FgfScreen.unit, u.mx, u.my, u.dt);
		return 200;
	}

	private static float mix(float a, float b, float t) {
		return a + (b - a) * t;
	}

	private static void arm(net.minecraft.client.model.geom.ModelPart p, float x, float y, float z, float t) {
		p.xRot = mix(p.xRot, x, t);
		p.yRot = mix(p.yRot, y, t);
		p.zRot = mix(p.zRot, z, t);
	}
}
