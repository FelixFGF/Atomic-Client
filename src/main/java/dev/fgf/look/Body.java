package dev.fgf.look;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import static dev.fgf.look.Keys.*;

/**
 * Mixes the clips of {@link Gaits} for one player: what the game says goes in, one pose comes out. Every clip is worked out
 * by itself and the finished parts are blended, so no hand wanders through a shoulder on the way. What starts at once, like
 * a hit, takes over the difference to the last picture and lets it die away. No Minecraft classes here, a test runs everything.
 */
public final class Body {
	/** Chosen clips, counted from 1. 0 = not one of these. */
	public int idle, walk, run, jump, hit;
	public boolean stalk, crawl, dive, ladder;

	/** nanoTime of the last frame and the points of the light behind the blade, kept here for the game side. */
	long at;
	final float[] light = new float[Swings.POINTS];

	/** This frame: walk position of the game, 0..1 speed, seconds since the last frame, height, 0..1 through a swing. */
	public float pos, speed, dt, attack;
	public double y;
	/** back: walks backwards. busy: the game needs the arms, for a bow or a shield. off: sits, sleeps, dances. */
	public boolean back, sprint, ground = true, sneak, swim, glide, climb, busy, off;
	/** 1 = as written. */
	public float amount = 1;

	/** What to draw, and how much of it reaches the upper body, the legs and the arms. */
	public final Rig out = new Rig();
	public float whole, legs, arms = 1;
	/** Seconds since the last hit began. */
	public float hitT = 9;

	/** The pose without turns and flips, the clip being added, the last picture and what it had more than the new one. */
	private final float[] now = new float[ALL], add = new float[ALL], last = new float[ALL], gap = new float[ALL];
	private static final int SPIN = Rig.PACK, FLIP = SPIN + 1, WHOLE = SPIN + 2, LEGS = SPIN + 3, ALL = SPIN + 4;
	private final Rig clip = new Rig();
	private final float[] s = clip.c;
	private final Quaternionf q = new Quaternionf();
	private double steps, rungs, still, age;
	private float lastPos, lastAttack, dir = 1, go, fast, low, wet, wind, climbs, air, airT, landT = 9, land, gone;
	private float spin, flip, gapT = 9, gapTime = 1;
	private double lastY;
	private boolean started, flew, jumped, round;

	private static float soft(float x) {
		x = Math.clamp(x, 0, 1);
		return x * x * (3 - 2 * x);
	}

	private static float rad(float d) {
		return d * (float) (Math.PI / 180);
	}

	/** The same turn as at most half a circle. */
	private static float around(float d) {
		return d - 360 * (float) Math.rint(d / 360);
	}

	private float ease(float a, boolean on, float rate) {
		return a + ((on ? 1 : 0) - a) * (1 - (float) Math.exp(-rate * dt));
	}

	private static Gaits.Clip pick(Gaits.Clip[] all, int i) {
		return i > 0 && i <= all.length ? all[i - 1] : null;
	}

	/** Works out a clip. Its turn around itself is kept apart and returned, or blending would take the short way round. */
	private float solve(Keys k, double at, float breath) {
		k.sample(at, s);
		float turn = s[TURN];
		s[TURN] = 0;
		float b = (float) Math.sin(age * 2.1) * breath;
		s[CP] -= 0.8f * b;
		s[RSHRUG] += 0.12f * b;
		s[LSHRUG] += 0.12f * b;
		for (int i = CP; i <= TILT; i++) s[i] *= amount;
		s[HYAW] *= amount;
		s[HR] *= amount;
		clip.solve().pack(add);
		return turn;
	}

	/** Blends towards the clip that was just worked out: head, chest and arms by up, hips and legs by down. */
	private void mix(float up, float down) {
		for (int i = 0; i < Rig.PACK; i++) now[i] += (add[i] - now[i]) * (i < Rig.RLEG * 7 ? up : down);
	}

	/** The next clip takes over by k. Without a clip the pose stays and only the weight goes. */
	private void over(Keys k, double at, float breath, float by) {
		if (k != null) {
			solve(k, at, breath);
			mix(by, by);
		}
		whole += ((k != null ? 1 : 0) - whole) * by;
	}

	private static Keys keys(Gaits.Clip c) {
		return c == null ? null : c.keys();
	}

	/** Once per frame and player, after the fields above are set. */
	public void update() {
		// not drawn for a while: what was going on then is over
		boolean first = !started || dt > 0.5f;
		if (first) {
			flew = jumped = round = false;
			air = land = spin = flip = 0;
			landT = hitT = gapT = 9;
			started = true;
			lastPos = pos;
			lastY = y;
			lastAttack = attack;
		}
		dt = Math.clamp(dt, 0, 0.05f);
		age += dt;
		dir += ((back ? -1 : 1) - dir) * (1 - (float) Math.exp(-12 * dt));
		float way = pos - lastPos;
		if (way > 0 && way < 8) steps += way * 0.6662f / (2 * Math.PI) * dir; // a larger one is a teleport
		lastPos = pos;
		double rise = y - lastY;
		if (Math.abs(rise) < 2) rungs += rise / 0.85;
		lastY = y;
		go += (soft((speed - 0.03f) * 6) - go) * (1 - (float) Math.exp(-13 * dt));
		if (go < 0.001f) go = 0;
		fast = ease(fast, sprint, 9);
		low = ease(low, sneak, 12);
		wet = ease(wet, swim, 9);
		wind = ease(wind, glide, 7);
		climbs = ease(climbs, climb && !ground, 10);
		still = go > 0.98f ? 0 : still + dt;

		boolean flies = !ground && !swim && !glide && !climb && !off;
		float fade = 0;
		if (flies) {
			if (!flew) {
				airT = 0;
				fade = 0.16f;
			}
			airT += dt;
			if (airT > 0.05f) jumped = true; // a step down is not a jump
		} else {
			if (jumped && ground && airT > 0.22f) landT = 0;
			if (flew) fade = 0.14f;
			jumped = false;
		}
		flew = flies;
		air = ease(air, flies && jumped, flies ? 16 : 15);
		Gaits.Clip leap = pick(Gaits.JUMPS, jump);
		landT += dt;
		land = ease(land, leap != null && landT < leap.time() - 0.12f && ground, landT < 0.2f ? 24 : 13);

		spin = flip = 0;
		Keys k = keys(pick(Gaits.IDLES, idle));
		solve(k == null ? Gaits.IDLES[0].keys() : k, k == null ? 0 : still, 0);
		System.arraycopy(add, 0, now, 0, Rig.PACK);
		whole = k == null ? 0 : 1;
		if (go > 0) {
			float runs = go * fast;
			if (runs < 0.999f) over(keys(pick(Gaits.WALKS, walk)), steps, 1, (go - runs) / (1 - runs));
			if (runs > 0.001f) over(keys(pick(Gaits.RUNS, run)), steps, 1, runs);
		}
		if (low > 0.001f) over(stalk ? Gaits.SNEAK.keys() : null, steps * Gaits.SNEAK.steps(), 1, low);
		if (air > 0.001f) {
			if (leap != null) {
				float turn = solve(leap.keys(), airT, 0);
				mix(air, air);
				if (flies) {
					spin = turn;
					if (jump == Gaits.SOMERSAULT) flip = Gaits.flip(airT);
				}
			}
			whole += ((leap != null ? 1 : 0) - whole) * air;
		}
		if (land > 0.001f && leap != null) {
			solve(leap.end(), Math.min(landT, leap.time()), 0);
			// who runs on keeps running, only the upper body gives way
			mix(land * (1 - 0.5f * go), land * (1 - go));
			whole += (1 - whole) * land;
		}
		if (climbs > 0.001f) over(ladder ? Gaits.CLIMB.keys() : null, rungs, 0, climbs);
		if (wet > 0.001f) over(crawl ? Gaits.SWIM.keys() : null, steps * 0.8, 0, wet);
		if (wind > 0.001f) over(dive ? Gaits.GLIDE.keys() : null, age, 0, wind);
		legs = whole;
		if (blow((1 - go) * (1 - air) * (1 - low) * (1 - climbs) * (1 - wet) * (1 - wind))) fade = 0.075f;
		now[SPIN] = spin;
		now[FLIP] = flip;
		now[WHOLE] = whole;
		now[LEGS] = legs;
		if (!first) settle(fade);
		System.arraycopy(now, 0, last, 0, ALL);
		spin = now[SPIN];
		flip = now[FLIP];
		whole = Math.clamp(now[WHOLE], 0, 1);
		legs = Math.clamp(now[LEGS], 0, 1);
		out.unpack(now);
		q.rotationY(rad(-spin)).rotateX(rad(-flip));
		out.hips.y -= 13; // over the belly
		q.transform(out.hips);
		out.hips.y += 13;
		out.turn.premul(q);
		gone = ease(gone, off, 12);
		// an old kind of hit moves the arms by itself
		arms = ease(arms, !busy && !(attack > 0 && hit == 0), attack > 0 ? 40 : 14);
	}

	/** 1 = nothing takes the player out of these motions. */
	public float shown() {
		return 1 - gone;
	}

	/** Puts the hit on top. stand: how much the legs are free to join in. True in the frame in which one begins. */
	private boolean blow(float stand) {
		Gaits.Clip h = pick(Gaits.HITS, hit);
		boolean begins = attack > 0 && (lastAttack <= 0 || attack < lastAttack - 0.03f) && h != null;
		if (begins) {
			hitT = 0;
			round = stand > 0.5f;
		}
		else hitT += dt;
		lastAttack = attack;
		if (h == null || hitT >= h.time()) return false;
		float turn = solve(h.keys(), hitT, 0), end = 1 - soft((hitT - h.time() + 0.17f) / 0.17f);
		mix(end, end * stand);
		if (round) spin += hitT > 0.38f ? around(turn) * end : turn; // a turn that began is finished, also on the way
		whole += (1 - whole) * end;
		legs += (1 - legs) * end * stand;
		return begins;
	}

	/** fade > 0: something began or ended in this frame, the difference to the last picture dies away in that time. */
	private void settle(float fade) {
		if (fade > 0) {
			for (int i = 0; i < ALL; i++) gap[i] = last[i] - now[i];
			gap[SPIN] = around(gap[SPIN]);
			gap[FLIP] = around(gap[FLIP]);
			gapT = 0;
			gapTime = fade;
		}
		if (gapT >= gapTime) return;
		gapT += dt;
		float k = 1 - soft(gapT / gapTime);
		for (int i = 0; i < ALL; i++) now[i] += gap[i] * k;
	}

	/** Middle of the right hand on the stage, in pixels. */
	public Vector3f hand(Vector3f to) {
		return out.turn.transform(out.rot[Rig.RARM].transform(to.set(1, -9 * out.tall[Rig.RARM], 0)).add(out.pos[Rig.RARM]).sub(0, 12, 0)).add(out.hips);
	}
}
