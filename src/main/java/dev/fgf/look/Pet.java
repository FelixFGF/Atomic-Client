package dev.fgf.look;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * One living pet, only a picture: nothing is sent. What it does next comes from the id of its owner and the time of the world, how it gets there from the
 * blocks around it. Every client works out the same plan from that, so all of them see about the same.
 */
final class Pet {
	/** What a pet is busy with. */
	enum Act {FOLLOW, STROLL, LOOK, SIT, GROOM, SCRATCH, STRETCH, SLEEP, SHAKE, POUNCE, FETCH, SLIDE, PERCH, HAPPY, CHASE, SNIFF, NEAR, NAP}

	/** How it is built and moves. */
	enum Body {FOUR, WADDLE, HOP, BIRD, HOVER}

	/** Per entry of Wear.PETS: body, speed of a stroll, height of the hips, how far behind the middle they are, and its habits (first letters, more often = likes it more). */
	private record Kind(Body body, float speed, float hip, float back, String habits) {
	}

	private static final Kind[] KINDS = {null,
			new Kind(Body.HOP, 0.09f, 0, 0, "WWWLLLHH"), // Snowman
			new Kind(Body.WADDLE, 0.08f, 0.06f, 0, "WWWLLDDDDGIT"), // Penguin: slides on its belly
			new Kind(Body.HOVER, 0.11f, 0, 0, "WWWLLLH"), // Robot
			new Kind(Body.FOUR, 0.11f, 0.22f, 0.17f, "WWWLLIIGCTPPFFF"), // Fox: fetches
			new Kind(Body.FOUR, 0.045f, 0.15f, 0.17f, "WWLLLIIIT"), // Turtle: goes into its shell
			new Kind(Body.HOVER, 0.13f, 0, 0, "WWWWLLH"), // Scout drone
			new Kind(Body.HOVER, 0.14f, 0, 0, "WWWWLLHH"), // Mini Drone
			new Kind(Body.HOVER, 0.08f, 0, 0, "WWLL"), // Cores
			new Kind(Body.HOVER, 0.08f, 0, 0, "WWLL"), // Quantum Ring
			new Kind(Body.HOVER, 0.10f, 0, 0, "WWLLLLL"), // Eye: looks at everything
			new Kind(Body.BIRD, 0.12f, 0.20f, 0, "WWWLLIIGTHH"), // Tiny Dragon
			new Kind(Body.HOVER, 0.06f, 0, 0, "WWL"), // Lantern
			new Kind(Body.HOVER, 0.08f, 0, 0, "WWWLLHH"), // Ghost
			new Kind(Body.HOP, 0.09f, 0, 0, "WWWLLHHP"), // Baby Slime
			new Kind(Body.BIRD, 0.13f, 0.10f, 0, "WWLLGEEEEE"), // Owl: sits on the shoulder
			new Kind(Body.FOUR, 0.12f, 0.24f, 0.16f, "WWWLLIIGGGCTPPPP")}; // Snow Fox: washes itself like a cat and jumps after things

	/** The parts of the pose: turns in degrees, places in blocks. */
	static final int PITCH = 0, ROLL = 1, LIFT = 2, HEAD_X = 3, HEAD_Y = 4, HEAD_Z = 5, ARM_R = 6, ARM_L = 7, LEG_R = 8, LEG_L = 9, SPREAD = 10, TAIL = 11, SQUASH = 12, TUCK = 13, POSE = 14;
	private static final int SLOT = 100, GAME = 160;

	/** Set by the frame sheets: every pet does this. */
	static Act only;

	double x, y, z, xo, yo, zo;
	float yaw, yawo, stride, strideo, pace, paceo;
	final float[] pose = new float[POSE], poseo = new float[POSE];
	boolean placed;
	Act act = Act.LOOK;
	/** Ticks since this began. */
	int since;
	/** The ball or the butterfly it plays with, if there is one: 1 = ball, 2 = butterfly. */
	int toy;
	double toyX, toyY, toyZ, toyXo, toyYo, toyZo;
	boolean swims;

	// how the owner behaves, seen by everybody
	int calm;
	private double ownerX, ownerZ, ownerY;
	/** Where the owner last walked to (Minecraft yaw). Looking around does not turn it. */
	private float heading = Float.NaN;
	/** The owner is in the air and this pet cannot fly by itself: it flies or glides along. */
	boolean flying;
	/** The own pet in the first person: it walks a little ahead, where it is seen. */
	boolean ahead;

	private int wet, watched, glad, tiredOfIt, stuck, dirt;
	private long slot = Long.MIN_VALUE;
	private double goalX, goalY, goalZ, fall, side = 1;
	private long roll;

	// ---- the plan: only from what every client knows ----

	static long mix(long a, long b) {
		long v = a + b * 0x9E3779B97F4A7C15L;
		v = (v ^ v >>> 30) * 0xBF58476D1CE4E5B9L;
		v = (v ^ v >>> 27) * 0x94D049BB133111EBL;
		return (v ^ v >>> 31) & Long.MAX_VALUE;
	}

	static long seed(java.util.UUID id) {
		return mix(id.getMostSignificantBits(), id.getLeastSignificantBits());
	}

	static Body body(int kind) {
		return KINDS[kind].body;
	}

	/** What a pet alone does in this stretch of time. calm: ticks since the owner moved. */
	static Act choose(long seed, int kind, long slot, int calm, boolean dirty) {
		Kind k = KINDS[kind];
		long r = mix(seed, slot);
		boolean sleeps = k.body != Body.HOVER;
		if (sleeps && calm > 900) return Act.SLEEP;
		if (dirty && k.habits.indexOf('G') >= 0 && r % 2 == 0) return Act.GROOM;
		long mood = mix(seed, slot / 12 + 7777) % 8; // lasts a minute
		if (mood == 0 && sleeps && calm > 200 && r % 3 != 0) return r % 3 == 1 ? Act.SLEEP : Act.SIT; // tired
		return switch (k.habits.charAt((int) (r / 16 % k.habits.length()))) {
			case 'W' -> Act.STROLL;
			case 'I' -> Act.SIT;
			case 'G' -> Act.GROOM;
			case 'C' -> Act.SCRATCH;
			case 'T' -> Act.STRETCH;
			case 'P' -> Act.POUNCE;
			case 'F' -> Act.FETCH;
			case 'D' -> Act.SLIDE;
			case 'E' -> Act.PERCH;
			case 'H' -> Act.HAPPY;
			default -> Act.LOOK;
		};
	}

	/** What two pets do together, null = each for itself. The order of the two does not matter. */
	static Act game(long a, long b, long time) {
		long r = mix(a ^ b, time / GAME);
		return switch ((int) (r % 10)) {
			case 0, 1, 2 -> Act.CHASE;
			case 3, 4 -> Act.SNIFF;
			case 5, 6 -> Act.NEAR;
			case 7 -> Act.NAP;
			default -> null;
		};
	}

	/** Who plays with whom: two that are nearest to each other. at: x, z of the owners one after the other. Result: index of the other one, -1 = nobody. */
	static void pairs(double[] at, long[] seeds, int n, int[] out) {
		for (int i = 0; i < n; i++) {
			out[i] = -1;
			double best = 6.5 * 6.5; // further apart the games would pull them over the leash
			for (int j = 0; j < n; j++) {
				double dx = at[i * 2] - at[j * 2], dz = at[i * 2 + 1] - at[j * 2 + 1], d = dx * dx + dz * dz;
				if (j != i && (d < best || d == best && out[i] >= 0 && seeds[j] < seeds[out[i]])) {
					best = d;
					out[i] = j;
				}
			}
		}
		for (int i = 0; i < n; i++) if (out[i] >= 0 && out[out[i]] != i && out[i] < n) out[i] |= 1 << 30; // marked first, so the order of the list changes nothing
		for (int i = 0; i < n; i++) if (out[i] >= 1 << 30) out[i] = -1;
	}

	// ---- one tick ----

	void look(Player p) {
		double dx = p.getX() - ownerX, dz = p.getZ() - ownerZ;
		ownerX = p.getX();
		ownerZ = p.getZ();
		calm = dx * dx + dz * dz > 0.0016 ? 0 : calm + 1;
		ownerY = p.getY();
		if (Float.isNaN(heading)) heading = p.getYRot();
		else if (dx * dx + dz * dz > 0.0016) heading += Mth.wrapDegrees(to(dx, dz) - heading) * 0.2f;
	}

	/** other and buddy: the player and pet it plays with, or null. */
	void tick(Player p, int kind, Player other, Pet buddy) {
		Level level = p.level();
		Kind k = KINDS[kind];
		long time = level.getGameTime(), seed = seed(p.getUUID());
		boolean flies = k.body == Body.BIRD || k.body == Body.HOVER;
		xo = x;
		yo = y;
		zo = z;
		yawo = yaw;
		strideo = stride;
		paceo = pace;
		toyXo = toyX;
		toyYo = toyY;
		toyZo = toyZ;
		System.arraycopy(pose, 0, poseo, 0, POSE);
		double far = Math.sqrt(p.distanceToSqr(x, p.getY(), z));
		boolean air = !flies && (p.isFallFlying() || p.getAbilities().flying || !p.onGround() && Double.isNaN(floor(p, p.getX(), p.getY(), p.getZ())));
		if (!placed || far > 14 || Math.abs(p.getY() - y) > 9 || stuck > 40 && far > 3) {
			flying = air;
			arrive(p, flies);
			return;
		}
		if (air) { // no walking in the air: beside the owner, a little behind and below, gliding
			flying = true;
			float h = heading * Mth.DEG_TO_RAD;
			double gx = p.getX() - Mth.cos(h) * 1.1 + Mth.sin(h) * 0.7, gz = p.getZ() - Mth.sin(h) * 1.1 - Mth.cos(h) * 0.7, gy = p.getY() + 0.35 + 0.15 * Math.sin(time * 0.15 + seed % 7);
			x += (gx - x) * 0.45;
			y += (gy - y) * 0.45;
			z += (gz - z) * 0.45;
			yaw += Mth.wrapDegrees(heading - yaw) * 0.3f;
			act = Act.FOLLOW;
			since = 0;
			toy = 0;
			pace += (0 - pace) * 0.3f; // legs hang still: walking, hopping and waddling all come from the pace
			java.util.Arrays.fill(want, 0);
			want[PITCH] = 24;
			want[SPREAD] = 62;
			want[LEG_R] = want[LEG_L] = 42;
			want[ARM_R] = want[ARM_L] = -60;
			want[TAIL] = 14 * Mth.sin(time * 0.4f);
			want[HEAD_X] = -18;
			for (int i = 0; i < POSE; i++) pose[i] += (want[i] - pose[i]) * 0.25f;
			return;
		}
		if (flying) { // lands
			flying = false;
			fall = 0;
		}

		Act want = plan(p, k, kind, seed, time, far, other, buddy, level);
		if (want != act) {
			act = want;
			since = 0;
			toy = 0;
		} else since++;

		double speed = goal(p, k, seed, time, far, other, level);
		if (act == Act.PERCH && perched(p)) {
			ride(p);
			pace = 0;
		} else {
			double moved = flies ? fly(p, k, speed) : walk(p, speed, level);
			pace += ((float) Math.min(1, moved / 0.16) - pace) * 0.35f;
			stride += (float) (moved * (k.body == Body.FOUR ? 9 : 11));
			if (moved > 0.02 && !flies && !swims) dirt++;
		}
		face(p, k.body, other, buddy, seed);
		posture(k, seed, time);
		if (swims && time % 6 == 0 && pace > 0.2f) drops(level, 2);
	}

	private Act plan(Player p, Kind k, int kind, long seed, long time, double far, Player other, Pet buddy, Level level) {
		boolean flies = k.body == Body.BIRD || k.body == Body.HOVER;
		if (swims) wet = 30;
		else if (wet > 0) {
			wet--;
			if (!flies && wet > 4) {
				if (wet % 4 == 0) drops(level, 5);
				return Act.SHAKE;
			}
		}
		if (only != null) {
			if (act != only) {
				roll = mix(seed, 3);
				fresh(p, k, only, level);
			}
			return only;
		}
		if (act == Act.PERCH && calm < 10 && since < 1200) return Act.PERCH; // the bird rides along
		// in the first person it does not stay behind your back: it comes round to where you see it
		if (ahead && glad == 0 && behind(p)) return Act.FOLLOW; // also while you stand: a stroll never ends behind you
		if (calm < 10 && far > 1.7 || far > 5.5 || act == Act.FOLLOW && far > 1.9 && since < 200) return Act.FOLLOW;
		// somebody looks at it
		if (tiredOfIt > 0) tiredOfIt--;
		if (glad > 0) {
			glad--;
			return Act.HAPPY;
		}
		watched = act != Act.SLEEP && act != Act.PERCH && tiredOfIt == 0 && seen(level) ? watched + 1 : 0;
		if (watched > 9) {
			watched = 0;
			glad = 36;
			tiredOfIt = 260;
			level.addParticle(ParticleTypes.HEART, x, y + 0.9, z, 0, 0.02, 0);
			return Act.HAPPY;
		}
		if (other != null && calm >= 10 && buddy.calm >= 10) {
			Act game = game(seed, seed(other.getUUID()), time);
			if (game != null) return game;
		}
		long now = (time + seed % SLOT) / SLOT;
		if (now != slot || act == Act.FOLLOW || act == Act.SHAKE || act.compareTo(Act.CHASE) >= 0) {
			slot = now;
			roll = mix(seed, now * 31 + 5);
			Act next = choose(seed, kind, now, calm, dirt > 900);
			if (next == Act.GROOM) dirt = 0;
			fresh(p, k, next, level);
			return next;
		}
		return act == Act.HAPPY ? Act.LOOK : act;
	}

	/** Somebody strokes it: hearts, a little hop, once around for joy. */
	void stroke(Level level) {
		glad = 46;
		tiredOfIt = 100;
		if (act != Act.HAPPY) {
			act = Act.HAPPY;
			since = 0;
		}
		for (int i = 0; i < 3; i++) level.addParticle(ParticleTypes.HEART, x + (level.random.nextDouble() - 0.5) * 0.7, y + 0.6 + level.random.nextDouble() * 0.3, z + (level.random.nextDouble() - 0.5) * 0.6, 0, 0.05, 0);
		level.playLocalSound(x, y, z, net.minecraft.sounds.SoundEvents.CAT_PURR, net.minecraft.sounds.SoundSource.NEUTRAL, 0.5f, 1.3f, false);
	}

	private boolean behind(Player p) {
		float h = heading * Mth.DEG_TO_RAD;
		return (x - p.getX()) * -Mth.sin(h) + (z - p.getZ()) * Mth.cos(h) < 0.9;
	}

	private boolean seen(Level level) {
		for (Player q : level.players()) {
			if (q.isInvisible() || q.isSpectator()) continue;
			double dx = x - q.getX(), dy = y + 0.3 - q.getEyeY(), dz = z - q.getZ(), d = Math.sqrt(dx * dx + dy * dy + dz * dz);
			if (d > 6 || d < 0.5) continue;
			float a = q.getYRot() * Mth.DEG_TO_RAD, b = q.getXRot() * Mth.DEG_TO_RAD;
			if ((dx * -Mth.sin(a) * Mth.cos(b) + dy * -Mth.sin(b) + dz * Mth.cos(a) * Mth.cos(b)) / d > 0.995) return true;
		}
		return false;
	}

	/** Picks the place for something new. */
	private void fresh(Player p, Kind k, Act next, Level level) {
		double a = roll % 1000 / 1000.0 * Math.PI * 2, r = 1.3 + roll / 1000 % 1000 / 1000.0 * 2.4;
		if (ahead && !Float.isNaN(heading)) { // in the first person every goal lies in the half in front of you (about 100 degrees to each side)
			float h = heading * Mth.DEG_TO_RAD;
			a = Math.atan2(Mth.cos(h), -Mth.sin(h)) + (a - Math.PI) * 0.55;
		}
		stuck = 0;
		goalX = x;
		goalZ = z;
		goalY = p.getY() + 0.9 + roll / 1_000_000 % 100 / 100.0 * 0.9;
		switch (next) {
			case STROLL, FETCH, SLIDE, POUNCE -> {
				goalX = p.getX() + Math.cos(a) * r;
				goalZ = p.getZ() + Math.sin(a) * r;
				if (next == Act.POUNCE) for (ItemEntity i : level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(x - 4, y - 1, z - 4, x + 4, y + 2, z + 4))) {
					goalX = i.getX();
					goalZ = i.getZ();
					roll |= 1; // odd: a real thing, no butterfly
					return;
				}
				if (next == Act.POUNCE) roll &= ~1L;
			}
			default -> {
			}
		}
	}

	/** Sets where it wants to be right now, returns how fast it goes there. */
	private double goal(Player p, Kind k, long seed, long time, double far, Player other, Level level) {
		float a = p.yBodyRot * Mth.DEG_TO_RAD;
		boolean flies = k.body == Body.BIRD || k.body == Body.HOVER;
		if (act.compareTo(Act.CHASE) >= 0 && other != null) return together(p, k, seed, time, other);
		switch (act) {
			case FOLLOW -> {
				float h = heading * Mth.DEG_TO_RAD;
				double front = ahead ? 1.9 : -0.5;
				goalX = p.getX() - Mth.cos(h) * 1.0 - Mth.sin(h) * front;
				goalZ = p.getZ() - Mth.sin(h) * 1.0 + Mth.cos(h) * front;
				goalY = p.getY() + 1.2;
				double dx = goalX - x, dz = goalZ - z;
				return 0.05 + Math.sqrt(dx * dx + dz * dz) * 0.22;
			}
			case STROLL -> {
				return k.speed;
			}
			case SLIDE -> {
				return since < 12 ? 0 : 0.2 * Math.max(0, 1 - (since - 12) / 50.0);
			}
			case POUNCE -> {
				if ((roll & 1) == 0) { // a butterfly dances over the place
					toy = 2;
					double t = time * 0.13;
					toyX = goalX + Math.sin(t) * 0.45;
					toyZ = goalZ + Math.cos(t * 0.77) * 0.45;
					toyY = y + 0.62 + 0.22 * Math.sin(t * 1.9);
					if (since == 0) keepToy();
				}
				double dx = goalX - x, dz = goalZ - z;
				return dx * dx + dz * dz > 0.5 ? k.speed * 1.4 : since % 34 > 22 && since % 34 < 30 ? 0.05 : 0;
			}
			case FETCH -> {
				return fetch(p, k);
			}
			case PERCH -> {
				goalX = p.getX() - Mth.cos(a) * 0.5;
				goalZ = p.getZ() - Mth.sin(a) * 0.5;
				goalY = p.getY() + shoulder(p);
				return 0.05 + far * 0.2;
			}
			default -> {
				if (flies && k.body == Body.BIRD && act != Act.LOOK && act != Act.HAPPY) goalY = -1e6; // lands
				return 0;
			}
		}
	}

	/** The owner throws a ball, the pet brings it back and lays it down. */
	private double fetch(Player p, Kind k) {
		toy = 1;
		double bx = p.getX(), bz = p.getZ();
		if (since == 0) stage = 0;
		if (since < 14) {
			double t = since / 14.0;
			toyX = Mth.lerp(t, bx, goalX);
			toyZ = Mth.lerp(t, bz, goalZ);
			toyY = Mth.lerp(t, p.getY() + 1.2, y + 0.08) + Math.sin(t * Math.PI) * 0.7;
			if (since == 0) keepToy();
			return 0;
		}
		if (stage == 0) {
			double g = floor(p, goalX, y, goalZ);
			toyX = goalX;
			toyZ = goalZ;
			if (!Double.isNaN(g)) toyY = g + 0.08;
			if (Math.hypot(goalX - x, goalZ - z) < 0.45 || stuck > 12) stage = 1;
			return 0.17;
		}
		double dx = bx - x, dz = bz - z, d = Math.sqrt(dx * dx + dz * dz);
		if (stage == 1) {
			goalX = bx - dx / Math.max(d, 0.01) * 0.9;
			goalZ = bz - dz / Math.max(d, 0.01) * 0.9;
			float a = yaw * Mth.DEG_TO_RAD;
			toyX = x - Mth.sin(a) * 0.5;
			toyZ = z + Mth.cos(a) * 0.5;
			toyY = y + 0.40;
			if (d < 1.15) stage = 2;
			return 0.15;
		}
		goalX = x;
		goalZ = z;
		double g = floor(p, toyX, y, toyZ);
		toyY = Math.max(toyY - 0.1, (Double.isNaN(g) ? y : g) + 0.08);
		return 0;
	}

	private int stage;

	private void keepToy() {
		toyXo = toyX;
		toyYo = toyY;
		toyZo = toyZ;
	}

	private double together(Player p, Kind k, long seed, long time, Player other) {
		long theirs = seed(other.getUUID()), r = mix(seed ^ theirs, time / GAME);
		boolean first = seed < theirs;
		double dx = other.getX() - p.getX(), dz = other.getZ() - p.getZ(), d = Math.max(0.01, Math.sqrt(dx * dx + dz * dz)), s = first ? 1 : -1;
		double mx = (p.getX() + other.getX()) / 2, mz = (p.getZ() + other.getZ()) / 2, ax = s * dx / d, az = s * dz / d; // the line between the owners, the same for both
		if (d < 2.4) { // no room between them: beside them
			mx -= az * 1.5;
			mz += ax * 1.5;
		}
		goalY = Math.min(p.getY(), other.getY()) + 0.9;
		if (k.body == Body.BIRD && act != Act.CHASE) goalY = -1e6;
		long t = time % GAME;
		if (act == Act.CHASE) {
			boolean leads = first == t < GAME / 2; // then the other way round
			double w = (r % 2 == 0 ? 1 : -1) * 0.105, at = r % 63 / 10.0 + time * w - (leads ? 0 : Math.signum(w) * 0.75), wide = 1.5 + 0.35 * Math.sin(time * 0.05);
			goalX = mx + Math.cos(at) * wide;
			goalZ = mz + Math.sin(at) * wide;
			return 0.21;
		}
		boolean across = act == Act.SNIFF;
		double gap = act == Act.SNIFF ? 0.46 : 0.37;
		if (act == Act.SNIFF && t > 60) { // round each other once
			double turn = (t - 60) * 0.05;
			goalX = mx + s * gap * 1.2 * (ax * Math.cos(turn) - az * Math.sin(turn));
			goalZ = mz + s * gap * 1.2 * (az * Math.cos(turn) + ax * Math.sin(turn));
			return 0.08;
		}
		goalX = mx + s * gap * (across ? ax : -az);
		goalZ = mz + s * gap * (across ? az : ax);
		return Math.max(k.speed, 0.13);
	}

	// ---- moving ----

	private void arrive(Player p, boolean flies) {
		float a = heading * Mth.DEG_TO_RAD;
		x = p.getX() - Mth.cos(a) * 1.0 - (ahead ? Mth.sin(a) * 1.9 : 0);
		z = p.getZ() - Mth.sin(a) * 1.0 + (ahead ? Mth.cos(a) * 1.9 : 0);
		double g = floor(p, x, p.getY(), z);
		if (!free(p.level(), p, p.getX(), p.getY() + 0.5, p.getZ(), x, z) || Double.isNaN(g)) { // a wall or an edge beside the owner
			x = p.getX();
			z = p.getZ();
			g = floor(p, x, p.getY(), z);
		}
		if (!flies && Double.isNaN(g) && !flying) { // the owner climbs or swims over a hole: no pet until there is ground again
			placed = false;
			return;
		}
		y = flies ? p.getY() + 1.2 : flying ? p.getY() + 0.35 : g;
		xo = x;
		yo = y;
		zo = z;
		yaw = yawo = p.yBodyRot;
		pace = paceo = 0;
		fall = 0;
		stuck = 0;
		toy = 0;
		act = Act.LOOK;
		since = 0;
		slot = Long.MIN_VALUE;
		goalX = x;
		goalZ = z;
		goalY = y;
		placed = true;
	}

	private static final double[] TURNS = {0, 0.7, -0.7, 1.4, -1.4, 2.1, -2.1};

	/** One step on the ground towards the goal, around whatever is in the way. Returns how far it came. */
	private double walk(Player p, double speed, Level level) {
		double dx = goalX - x, dz = goalZ - z, d = Math.sqrt(dx * dx + dz * dz), moved = 0;
		if (swims) speed *= 0.8;
		if (d > 0.05 && speed > 0.001) {
			double step = Math.min(d, speed), a = Math.atan2(dz, dx);
			boolean found = false;
			for (double t : TURNS) {
				double b = a + t * side, nx = x + Math.cos(b) * step, nz = z + Math.sin(b) * step;
				double g = floor(p, nx + Math.cos(b) * 0.12, y, nz + Math.sin(b) * 0.12);
				if (Double.isNaN(g) || g - y > 1.1 || y - g > (act == Act.FOLLOW ? 3.5 : 1.2)) continue;
				// above the next step of a stair, and far enough ahead for the nose
				if (!free(level, p, x, Math.max(y, g) + 0.55, z, nx + Math.cos(b) * 0.38, nz + Math.sin(b) * 0.38)) continue;
				if (t < 0) side = -side; // stays on the side it chose
				x = nx;
				z = nz;
				moved = step;
				found = true;
				stuck = t == 0 ? Math.max(0, stuck - 1) : stuck + 1;
				break;
			}
			if (!found) stuck++;
		}
		double g = floor(p, x, y, z);
		if (Double.isNaN(g)) g = y - 0.5; // nothing below: it falls, until it is brought back
		if (g >= y) {
			y += Math.max(Math.min(g - y, 0.3), (g - y) * 0.75); // a hop up, never through the edge
			fall = 0;
		} else {
			fall = Math.min(fall + 0.06, 0.7);
			y = Math.max(g, y - fall);
			if (y == g) fall = 0;
		}
		return moved;
	}

	private double fly(Player p, Kind k, double speed) {
		double g = floor(p, x, y, z), ty = goalY;
		if (!Double.isNaN(g)) ty = goalY < -1e5 ? g : act == Act.PERCH ? goalY : Math.max(ty, g + 0.35);
		else if (goalY < -1e5) ty = y;
		double dx = goalX - x, dz = goalZ - z, d = Math.sqrt(dx * dx + dz * dz), moved = 0;
		if (d > 0.05 && speed > 0.001) {
			double step = Math.min(d, speed), nx = x + dx / d * step, nz = z + dz / d * step;
			if (free(p.level(), p, x, y + 0.3, z, nx + dx / d * 0.25, nz + dz / d * 0.25)) {
				x = nx;
				z = nz;
				moved = step;
				stuck = Math.max(0, stuck - 1);
			} else {
				stuck++;
				ty = y + 0.5; // over it
			}
		}
		swims = false;
		y += Mth.clamp((ty - y) * 0.16, -0.25, 0.25);
		return moved;
	}

	private static double shoulder(Player p) {
		return p.isCrouching() ? 1.14 : 1.42;
	}

	private boolean perched(Player p) {
		double dx = goalX - x, dy = goalY - y, dz = goalZ - z;
		return since > 4 && (sits || dx * dx + dy * dy + dz * dz < 0.02);
	}

	private boolean sits;

	private void ride(Player p) {
		sits = true;
		x = goalX;
		y = goalY;
		z = goalZ;
	}

	/** Height of the ground or of the water that carries it, NaN = nothing there or inside a block. */
	private double floor(Player p, double x, double y, double z) {
		Level level = p.level();
		Vec3 from = new Vec3(x, y + 1.15, z);
		var hit = level.clip(new ClipContext(from, from.add(0, -5, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
		double g = hit.getType() == HitResult.Type.MISS ? Double.NaN : hit.isInside() ? Double.NaN : hit.getLocation().y;
		var at = new BlockPos.MutableBlockPos();
		boolean water = false;
		for (int i = Mth.floor(y + 1.1), low = Mth.floor(y - 1.6); i >= low; i--) {
			var f = level.getFluidState(at.set(Mth.floor(x), i, Mth.floor(z)));
			if (!f.is(FluidTags.WATER)) continue;
			double top = i + f.getHeight(level, at);
			if (Double.isNaN(g) || top - g > 0.32) {
				g = top - 0.24;
				water = true;
			}
			break;
		}
		swims = water && y - g < 0.35;
		return g;
	}

	private static boolean free(Level level, Player p, double x, double y, double z, double tx, double tz) {
		return level.clip(new ClipContext(new Vec3(x, y, z), new Vec3(tx, y, tz), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
	}

	private void drops(Level level, int n) {
		for (int i = 0; i < n; i++) level.addParticle(ParticleTypes.SPLASH, x + (level.random.nextDouble() - 0.5) * 0.6, y + 0.3, z + (level.random.nextDouble() - 0.5) * 0.6, 0, 0.1, 0);
	}

	// ---- how it looks ----

	private static float to(double dx, double dz) {
		return (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90;
	}

	private float eyeX, eyeY;

	private void face(Player p, Body body, Player other, Pet buddy, long seed) {
		if (act != Act.PERCH) sits = false;
		float want = yaw;
		double tx = p.getX(), ty = p.getEyeY(), tz = p.getZ();
		boolean moves = x != xo || z != zo;
		if (sits) want = p.yBodyRot;
		else if (moves && Math.hypot(x - xo, z - zo) > 0.015) want = to(x - xo, z - zo);
		else if (act == Act.SNIFF && buddy != null) want = to(buddy.x - x, buddy.z - z);
		else if (act == Act.NEAR || act == Act.NAP) want = seed(p.getUUID()) < seed(other == null ? p.getUUID() : other.getUUID()) || buddy == null ? to(tx - x, tz - z) : buddy.yaw;
		else if (act == Act.POUNCE) want = to((toy == 2 ? toyX : goalX) - x, (toy == 2 ? toyZ : goalZ) - z);
		else if (act == Act.FOLLOW || act == Act.FETCH || act == Act.HAPPY || act == Act.SIT) want = to(tx - x, tz - z);
		if (act == Act.HAPPY && since < 40 && since > 6 && since % 40 < 27) yaw += 18; // once around for joy
		else yaw += Mth.wrapDegrees(want - yaw) * (sits ? 1 : 0.22f);
		// eyes: at the toy, at the other pet, at the owner, or around
		if (toy != 0 && !(toy == 1 && stage == 2)) { // the ball is back: now it looks up at you
			tx = toyX;
			ty = toyY;
			tz = toyZ;
		} else if (act.compareTo(Act.CHASE) >= 0 && buddy != null) {
			tx = buddy.x;
			ty = buddy.y + 0.35;
			tz = buddy.z;
		} else if (act == Act.STROLL || act == Act.LOOK && (since / 34 + roll) % 3 != 0) {
			double a = mix(roll, since / 34) % 628 / 100.0;
			tx = x + Math.cos(a) * 3;
			ty = y + 0.4;
			tz = z + Math.sin(a) * 3;
		}
		double dx = tx - x, dz = tz - z;
		eyeY = Mth.clamp(Mth.wrapDegrees(to(dx, dz) - yaw), -62, 62);
		eyeX = Mth.clamp((float) (Mth.atan2(ty - y - 0.45, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG), -30, body == Body.FOUR ? 38 : 24);
	}

	private final float[] want = new float[POSE];

	private void posture(Kind k, long seed, long time) {
		java.util.Arrays.fill(want, 0);
		float t = since, wag = Mth.sin(t * 0.9f);
		boolean four = k.body == Body.FOUR, turtle = k == KINDS[5];
		want[HEAD_X] = eyeX;
		want[HEAD_Y] = eyeY;
		want[TAIL] = 9 * Mth.sin(time * 0.12f + seed % 7);
		if (swims) {
			want[PITCH] = four ? 9 : 0;
			want[HEAD_X] += 8;
			want[ARM_R] = want[LEG_L] = 38 * Mth.sin(time * 0.55f);
			want[ARM_L] = want[LEG_R] = -want[ARM_R];
			want[LIFT] = 0.025f * Mth.sin(time * 0.17f);
		} else switch (act) {
			case SIT, NEAR -> {
				if (pace < 0.25f) sit(k, turtle);
				if (act == Act.NEAR) want[HEAD_Z] = 8 * Mth.sin(t * 0.07f);
			}
			case GROOM -> { // licks a paw, then the side
				sit(k, false);
				boolean paw = since % 100 < 50;
				float lick = Mth.sin(t * 0.75f);
				want[HEAD_Y] = paw ? -14 : 66;
				want[HEAD_X] = (paw ? -26 : -34) + 11 * lick;
				if (paw) want[four ? ARM_R : SPREAD] = 58 + 10 * lick;
			}
			case SCRATCH -> {
				sit(k, false);
				want[LEG_R] = 118 + 26 * Mth.sin(t * 1.9f);
				want[HEAD_Z] = -26;
				want[HEAD_X] = -8;
				want[HEAD_Y] = -28;
			}
			case STRETCH -> { // like a cat: chest down, back up. Birds spread everything
				float in = Mth.sin(Math.min(1, t / 60) * Mth.PI);
				if (four) {
					want[PITCH] = -17 * in;
					want[ARM_R] = want[ARM_L] = 64 * in;
					want[HEAD_X] = 26 * in;
					want[TAIL] = 0;
				} else {
					want[SPREAD] = 85 * in;
					want[HEAD_X] = 28 * in;
					want[SQUASH] = 0.08f * in;
				}
			}
			case SLEEP, NAP -> {
				if (pace < 0.25f) sleep(k, turtle, time);
			}
			case SHAKE -> {
				float s = Mth.sin(t * 2.1f);
				want[ROLL] = 17 * s;
				want[HEAD_Z] = -24 * s;
				want[TAIL] = 40 * s;
				want[SPREAD] = 30;
			}
			case POUNCE -> {
				int at = since % 34;
				boolean near = pace < 0.4f;
				if (near && at < 20) { // low, the back wiggles
					want[LIFT] = -0.05f;
					want[ROLL] = 5 * Mth.sin(t * 1.3f);
					want[SQUASH] = -0.06f;
					want[TAIL] = 26 * wag;
				} else if (near && at < 30) {
					want[LIFT] = 0.42f * Mth.sin((at - 20) / 10f * Mth.PI);
					want[PITCH] = 24 - 5 * (at - 20);
					want[ARM_R] = want[ARM_L] = 70;
					want[LEG_R] = want[LEG_L] = -40;
				}
			}
			case FETCH -> {
				want[TAIL] = 38 * wag;
				if (stage == 2) sit(k, false);
				if (since < 14) want[LIFT] = 0.07f * Math.abs(Mth.sin(t * 0.8f));
			}
			case SLIDE -> {
				if (since > 6 && since < 70) { // falls on the belly and slides
					want[PITCH] = -82;
					want[LIFT] = 0.17f;
					want[HEAD_X] = 62;
					want[HEAD_Y] = 0;
					want[SPREAD] = 24;
					want[LEG_R] = want[LEG_L] = -30;
				}
			}
			case PERCH -> {
				want[HEAD_Y] = 58 * Mth.sin(time * 0.045f);
				want[HEAD_Z] = 14 * Mth.sin(time * 0.031f + 2);
				if (sits) want[SPREAD] = -1;
			}
			case HAPPY -> {
				want[LIFT] = 0.16f * Math.abs(Mth.sin(t * 0.42f));
				want[TAIL] = 44 * wag;
				want[SPREAD] = 40 + 24 * wag;
				want[HEAD_X] = 14;
			}
			case SNIFF -> {
				want[HEAD_X] = -10 + 7 * Mth.sin(t * 1.1f);
				want[HEAD_Y] *= 0.5f;
				want[TAIL] = 30 * wag;
				want[PITCH] = four ? -4 : 0;
			}
			case CHASE -> {
				want[TAIL] = 24 * wag;
				want[LIFT] = four ? 0.07f * Math.abs(Mth.sin(stride * 0.5f)) : 0;
			}
			default -> {
			}
		}
		boolean quick = act == Act.SHAKE || act == Act.SCRATCH || act == Act.POUNCE;
		for (int i = 0; i < POSE; i++) pose[i] += (want[i] - pose[i]) * (i >= HEAD_X && i <= HEAD_Z ? 0.25f : quick ? 0.6f : 0.28f);
	}

	private void sit(Kind k, boolean hides) {
		if (hides) { // the turtle draws everything in
			want[LIFT] = -0.09f;
			want[TUCK] = 1;
			want[HEAD_X] = want[HEAD_Y] = 0;
		} else if (k.body == Body.FOUR) {
			want[PITCH] = 27;
			want[LIFT] = -k.hip * 0.5f;
			want[LEG_R] = want[LEG_L] = 38;
			want[ARM_R] = want[ARM_L] = -27;
			want[HEAD_X] = eyeX - 24;
		} else if (k.body == Body.WADDLE || k.body == Body.BIRD) {
			want[LIFT] = -k.hip * 0.8f;
			want[LEG_R] = want[LEG_L] = 78;
		}
	}

	private void sleep(Kind k, boolean hides, long time) {
		float breath = 0.03f * Mth.sin(time * 0.09f);
		if (hides) sit(k, true);
		else if (k.body == Body.FOUR) { // rolled up, the tail around it
			want[LIFT] = -k.hip * 0.72f;
			want[ARM_R] = want[ARM_L] = want[LEG_R] = want[LEG_L] = 82;
			want[HEAD_Y] = 64;
			want[HEAD_X] = -22;
			want[HEAD_Z] = 12;
			want[TAIL] = -76;
		} else {
			sit(k, false);
			want[HEAD_X] = -24;
			want[HEAD_Y] = 0;
			if (k.body == Body.HOP) breath -= 0.1f;
		}
		want[SQUASH] = breath;
	}

	static float hip(int kind) {
		return KINDS[kind].hip;
	}

	static float back(int kind) {
		return KINDS[kind].back;
	}
}
