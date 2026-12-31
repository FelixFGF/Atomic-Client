package dev.fgf.render;

import dev.fgf.audio.Beat;
import dev.fgf.audio.Lyrics;
import dev.fgf.audio.Music;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.ui.Anim;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * The sung words as 3D letters in front of you, jumbled, as one line or moving. They stay above the ground and in front of
 * walls. When the line is over, the song changes or stops, the letters leave on their own clock, so nothing hangs in the air.
 */
public final class SkyLyrics extends Module implements Air.Effect {
	private static final int MAX = 64;
	private static final int[] FESTIVE = {0xFFFF5A4C, 0xFFFFF4E0, 0xFF6BD27C, 0xFFFFCB5C};
	private static final String[] ENDS = {"Fall to the ground", "Fade in the air", "Turn to dust", "Sink down", "Mix"};

	private static final int JUMBLED = 0, LINE = 1, SLAM = 2, RISE = 3, ORBIT = 4, SPIRAL = 5, PAST = 6, GIANT = 7, MIX = 8;

	private final Setting.Choice mode = choice("mode", "Mode", JUMBLED, "Jumbled", "One line", "Slam", "Rising", "Around you", "Spiral", "Fly past", "Giant in the sky", "Mix");
	private final Setting.Num chaos = num("chaos", "How jumbled", 0.8, 0, 1, 0.1, "");
	private final Setting.Num life = num("life", "Time in the air (moving modes)", 3.5, 1, 9, 0.5, " s");
	private final Setting.Choice place = choice("place", "Place", 0, "Stays in front of you", "Stands in the world", "High in the sky");
	private final Setting.Bool keepFree = bool("keep_free", "Keep out of blocks", true);
	private final Setting.Choice entrance = choice("entrance", "Appear", 0, "Letter by letter", "Rise", "Drop in", "Grow");
	private final Setting.Choice ending = choice("ending", "Disappear", 0, ENDS);
	private final Setting.Choice font = choice("font", "Font", 0, "Wide", "Bold", "Text", "Tech", "Brush");
	private final Setting.Choice paint = choice("paint", "Colour", 0, "Cover colour", "White", "Own colour", "Rainbow", "Christmas");
	private final Setting.Color own = color("color", "Own colour", 0xFFFFFFFF);
	private final Setting.Num size = num("size", "Word size", 1, 0.4, 2.5, 0.1, "x");
	private final Setting.Num far = num("distance", "Distance", 7, 3, 60, 0.5, " blocks");
	private final Setting.Num high = num("height", "Height above your eyes", 0.7, -1, 40, 0.1, " blocks");
	private final Setting.Num stay = num("stay", "Stays after the line", 0.8, 0, 5, 0.2, " s");
	private final Setting.Num glow = num("glow", "Glow", 0.4, 0, 1, 0.1, "");
	private final Setting.Num depth = num("depth", "3D depth", 0.22, 0, 0.6, 0.02, "");
	private final Setting.Num pulse = num("pulse", "Jump on the beat", 0.2, 0, 1, 0.1, "");
	private final Setting.Bool shadow = bool("shadow", "Shadow on the ground", true), alphabets = bool("alphabets", "Show Russian, Japanese, Korean and Chinese letters", true);

	/** Where a line stands: centre of its lowest row, looking direction, size of a letter, height of the ground. */
	private static final class Stand {
		double x, y, z, ground, ex, ey, ez; // e = your eyes when the line began
		float yaw, em, half = 3; // half = half width of the line in letter sizes
		int rows;

		Stand copy() {
			Stand s = new Stand();
			s.x = x;
			s.y = y;
			s.z = z;
			s.ground = ground;
			s.ex = ex;
			s.ey = ey;
			s.ez = ez;
			s.yaw = yaw;
			s.em = em;
			s.rows = rows;
			s.half = half;
			return s;
		}
	}

	private static final class Flying {
		int[] letters = {};
		double born, left; // seconds of the own clock, left = 0 while the word stands
		float sung, x, y, z, scale, yaw, roll, width, seed, lift;
		int row, color, end, mode;
		Stand at;
	}

	private final Flying[] words = new Flying[MAX];
	private int next, line = -1, word = -1, song = -1;
	private int[] rows = {};
	private float[] places = {};
	/** Jumbled: x, y, z, scale, yaw, roll of every word. */
	private float[][] spots = {};
	private int lineMode;
	private Stand stand = new Stand();
	private boolean standing;
	private double last, clock, quiet;
	private long frame;
	private final Matrix4f m = new Matrix4f(), one = new Matrix4f(), dark = new Matrix4f();

	public SkyLyrics() {
		super("sky_lyrics", "3D lyrics", Category.MUSIC, Cost.LOW, Risk.SAFE, true, "The sung line stands in front of you while the song plays. Hide it per server on the Server page.");
		Air.add(this);
	}

	private SdfFont font() {
		return switch (font.v) {
			case 0 -> SdfFont.WIDE;
			case 1 -> SdfFont.BOLD;
			case 3 -> SdfFont.TECH;
			case 4 -> SdfFont.BRUSH;
			default -> SdfFont.TEXT;
		};
	}

	/** Words that are visible right now, for tests. */
	public int visible() {
		int n = 0;
		for (Flying f : words) if (f != null && f.letters.length > 0) n++;
		return n;
	}

	/** Breaks the line into centred rows, so words never cover each other. */
	private void layout(Lyrics.Line l) {
		int n = l.words().size(), row = 0, first = 0;
		rows = new int[n];
		places = new float[n];
		float x = 0;
		for (int i = 0; i <= n; i++) {
			float wide = i < n ? font().width(l.words().get(i).text(), 1, 0) + 0.45f : 0;
			if (i == n || x + wide > 11 && i > first) {
				for (int k = first; k < i; k++) places[k] -= x / 2;
				if (i == n) break;
				row++;
				first = i;
				x = 0;
			}
			rows[i] = row;
			places[i] = x + wide / 2;
			x += wide;
		}
		stand.rows = row + 1;
		lineMode = mode.v == MIX ? new int[]{JUMBLED, SLAM, RISE, ORBIT, SPIRAL}[Math.floorMod(line * 3 + (line >> 2), 5)] : mode.v;
		if (lineMode == JUMBLED) jumble(l);
		stand.half = 1;
		for (int i = 0; i < n; i++) {
			float wide = font().width(l.words().get(i).text(), 1, 0) / 2;
			stand.half = Math.max(stand.half, lineMode == JUMBLED ? Math.abs(spots[i][0]) + wide * spots[i][3] : Math.abs(places[i]) + wide);
		}
	}

	/** Throws the words around a loose reading order. Every word takes the free spot closest to where it belongs. */
	private void jumble(Lyrics.Line l) {
		int n = rows.length;
		float c = chaos.f(), top = (stand.rows - 1) * 1.7f;
		spots = new float[n][];
		for (int i = 0; i < n; i++) {
			int seed = line * 131 + i * 17;
			float scale = 1 + c * (1.1f * hash(seed + 1) - 0.4f), w = (font().width(l.words().get(i).text(), 1, 0) + 0.35f) * scale / 2, h = 0.62f * scale, best = Float.MAX_VALUE, bx = 0, by = 0;
			float wx = places[i] * 1.15f, wy = top - rows[i] * 1.7f;
			for (int k = 0; k < 90; k++) {
				float reach = c * (1 + k * 0.05f), x = wx + (hash(seed * 7 + k * 2) - 0.5f) * 5 * reach, y = Math.max(0, wy + (hash(seed * 5 + k * 3 + 1) - 0.5f) * 3.4f * reach), cost = Math.abs(x - wx) * 0.4f + Math.abs(y - wy) * 0.6f;
				if (k < 12) cost *= 0.3f; // the first tries may lie anywhere, otherwise all would end in reading order
				for (int j = 0; j < i; j++) {
					float[] o = spots[j];
					float ox = w + o[6] - Math.abs(x - o[0]), oy = h + 0.62f * o[3] - Math.abs(y - o[1]);
					if (ox > 0 && oy > 0) cost += 40 + 20 * Math.min(ox, oy);
				}
				if (cost < best) {
					best = cost;
					bx = x;
					by = y;
				}
			}
			spots[i] = new float[]{bx, by, (hash(seed + 5) - 0.5f) * 3 * c, scale, (hash(seed + 6) - 0.5f) * 0.9f * c, (hash(seed + 7) - 0.5f) * 0.5f * c, w};
		}
		for (float[] o : spots) stand.rows = Math.max(stand.rows, (int) Math.ceil((o[1] + o[3]) / 1.25f));
	}

	private void spawn(Lyrics.Word w, int seed, int i) {
		Flying f = words[next] == null ? words[next] = new Flying() : words[next];
		next = (next + 1) % MAX;
		f.letters = w.text().codePoints().toArray();
		f.born = clock;
		f.left = 0;
		f.sung = (float) Mth.clamp(w.end() - w.start(), 0.12, 0.9);
		f.seed = hash(seed * 3 + 1);
		f.width = font().width(w.text(), 1, 0);
		f.mode = lineMode;
		f.row = rows[i];
		f.x = places[i];
		f.y = (stand.rows - 1 - f.row) * 1.25f;
		f.z = f.yaw = f.roll = 0;
		f.scale = 1;
		if (lineMode == JUMBLED) {
			float[] o = spots[i];
			f.x = o[0];
			f.y = o[1];
			f.z = o[2];
			f.scale = o[3];
			f.yaw = o[4];
			f.roll = o[5];
		}
		f.at = null;
		f.lift = 0;
		f.end = ending.v == ENDS.length - 1 ? (int) (hash(line * 7 + 3) * (ENDS.length - 1)) : ending.v;
		f.color = switch (paint.v) {
			case 1 -> 0xFFFFFFFF;
			case 2 -> own.v | 0xFF000000;
			case 3 -> Theme.hsv(hash(seed + 9), 0.55f, 1);
			case 4 -> FESTIVE[Math.floorMod(seed, FESTIVE.length)];
			default -> Theme.mix(Music.coverColor(), 0xFFFFFFFF, 0.45f);
		};
	}

	/** Lets the standing line go. It keeps its place and leaves from there. */
	private void release() {
		Stand s = null;
		for (Flying f : words) if (f != null && f.letters.length > 0 && f.at == null) {
			f.at = s == null ? s = stand.copy() : s;
			f.left = clock;
		}
		standing = false;
	}

	// ---- keeping out of blocks ----

	/** One way to leave the wished place: nearer (part of the distance), higher (blocks), turned (radians), smaller (part of the size). */
	private record Way(float near, float up, float turn, float small) {
		float cost() { // height costs most: a line far above you is out of sight
			return up * 2.5f + (1 - near) * 7 + Math.abs(turn) * 4 + (1 - small) * 7;
		}
	}

	private static final Way[] WAYS = ways();

	private static Way[] ways() {
		var list = new java.util.ArrayList<Way>();
		for (float near : new float[]{1, 0.8f, 0.62f, 0.46f, 0.33f, 0.22f})
			for (float up : new float[]{0, 0.5f, 1, 1.5f, 2, 3, 4, 5, 6, 8, 11, 15})
				for (float turn : new float[]{0, -0.35f, 0.35f, -0.75f, 0.75f, -1.3f, 1.3f})
					for (float small : new float[]{1, 0.72f, 0.5f, 0.34f}) list.add(new Way(near, up, turn, small));
		list.sort(java.util.Comparator.comparingDouble(Way::cost));
		return list.toArray(Way[]::new);
	}

	private Way way = new Way(1, 0, 0, 1);
	private double looked;
	private final BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();

	private static boolean blocked(Minecraft mc, double x, double y, double z) {
		var at = new BlockPos(Mth.floor(x), Mth.floor(y), Mth.floor(z));
		var state = mc.level.getBlockState(at);
		if (!state.getFluidState().isEmpty() && !mc.player.isUnderWater()) return true;
		var shape = state.getShape(mc.level, at);
		return !shape.isEmpty() && shape.bounds().move(at).inflate(0.04).contains(x, y, z);
	}

	/** Every place of the line's box, a third of a block apart, and the way to see it. */
	private boolean clear(Minecraft mc, Vec3 eye, double x, double y, double z, float yaw, float em) {
		float half = stand.half * em, low = -0.6f * em, top = (stand.rows * 1.25f - 0.4f) * em, deep = lineMode == JUMBLED ? 1.5f * chaos.f() * em : depth.f() * em;
		double rx = -Mth.cos(yaw), rz = Mth.sin(yaw), fx = Mth.sin(yaw), fz = Mth.cos(yaw);
		int across = Mth.ceil(2 * half / 0.45f), high = Mth.ceil((top - low) / 0.45f), back = Mth.ceil(2 * deep / 0.6f);
		for (int i = 0; i <= across; i++) for (int j = 0; j <= high; j++) for (int k = 0; k <= back; k++) {
			double u = -half + 2 * half * i / Math.max(1, across), v = low + (top - low) * j / Math.max(1, high), d = back == 0 ? 0 : -deep + 2 * deep * k / back;
			if (blocked(mc, x + rx * u + fx * d, y + v, z + rz * u + fz * d)) return false;
		}
		for (float u : new float[]{-half, 0, half}) for (float v : new float[]{low, top}) {
			var hit = mc.level.clip(new ClipContext(eye, new Vec3(x + rx * u, y + v, z + rz * u), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
			if (hit.getType() != HitResult.Type.MISS) return false;
		}
		return true;
	}

	/** The nearest free place to the wished one. Stays with the last one while it is free, so nothing jumps to and fro. */
	private void free(Minecraft mc, Vec3 eye, float yaw, float want, double wishY, float smooth) {
		Way found = null;
		if (smooth < 1 && clock - looked < 0.4 && at(mc, eye, yaw, want, wishY, way)) found = way;
		else {
			looked = clock;
			for (Way w : WAYS) {
				if (!at(mc, eye, yaw, want, wishY, w)) continue;
				// only move back when the better place is clearly better
				found = smooth < 1 && w.cost() > way.cost() - 0.8f && at(mc, eye, yaw, want, wishY, way) ? way : w;
				break;
			}
		}
		if (found == null) found = new Way(0.22f, 0, 0, 0.34f); // boxed in: small and close, the letters in blocks are left out
		way = found;
		float a = yaw + found.turn, dist = Math.max(1.6f, want * found.near), em = 0.11f * dist * size.f() * found.small;
		double x = eye.x + Mth.sin(a) * dist, y = height(eye, wishY, dist, want) + found.up, z = eye.z + Mth.cos(a) * dist, floor = y - 24;
		for (int i = -2; i <= 2; i++) {
			Vec3 top = new Vec3(x - Mth.cos(a) * stand.half * em * i / 2, y, z + Mth.sin(a) * stand.half * em * i / 2);
			var hit = mc.level.clip(new ClipContext(top, top.add(0, -24, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.ANY, mc.player));
			if (hit.getType() != HitResult.Type.MISS) floor = Math.max(floor, hit.getLocation().y);
		}
		stand.x += (x - stand.x) * smooth;
		stand.y += (y - stand.y) * smooth;
		stand.z += (z - stand.z) * smooth;
		stand.em += (em - stand.em) * smooth;
		stand.ground = floor;
		stand.yaw = yaw;
		shown = a;
	}

	/** A nearer line is also less high, so it is seen at the same angle. */
	private static double height(Vec3 eye, double wishY, float dist, float want) {
		return eye.y + (wishY - eye.y) * Math.min(1, dist / want);
	}

	/** The direction the line faces after giving way. */
	private float shown;

	private boolean at(Minecraft mc, Vec3 eye, float yaw, float want, double wishY, Way w) {
		float a = yaw + w.turn, dist = Math.max(1.6f, want * w.near), em = 0.11f * dist * size.f() * w.small;
		double y = height(eye, wishY, dist, want) + w.up;
		return clear(mc, eye, eye.x + Mth.sin(a) * dist, y, eye.z + Mth.cos(a) * dist, a, em);
	}

	/** Finds a free place ahead: closer in front of walls, above the ground, below the ceiling. */
	private void settle(Minecraft mc, Vec3 eye, float yaw, float smooth) {
		if (keepFree.v) {
			boolean sky = place.v == 2;
			free(mc, eye, yaw, sky ? Math.max(far.f(), 24) : far.f(), eye.y + high.v + (sky ? 14 : 0), smooth);
			return;
		}
		shown = yaw;
		float want = far.f(), dx = Mth.sin(yaw), dz = Mth.cos(yaw);
		double y = eye.y + high.v;
		if (place.v == 2) { // high in the sky: no walls or floor to mind, and large enough to read from below
			want = Math.max(want, 24);
			stand.em = 0.11f * want * size.f();
			stand.x = eye.x + dx * want;
			stand.z = eye.z + dz * want;
			stand.y = y + 14;
			stand.ground = eye.y - 64;
			stand.yaw = yaw;
			return;
		}
		Vec3 from = new Vec3(eye.x, y, eye.z);
		var hit = mc.level.clip(new ClipContext(from, from.add(dx * (want + 0.5), 0, dz * (want + 0.5)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
		float dist = hit.getType() == HitResult.Type.MISS ? want : Mth.clamp((float) hit.getLocation().distanceTo(from) - 0.5f, 1.5f, want);
		stand.em = 0.11f * dist * size.f();
		double x = eye.x + dx * dist, z = eye.z + dz * dist, tall = stand.rows * 1.25 * stand.em;
		Vec3 mid = new Vec3(x, y, z);
		var floor = mc.level.clip(new ClipContext(mid, mid.add(0, -24, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.ANY, mc.player));
		var roof = mc.level.clip(new ClipContext(mid, mid.add(0, tall + 1, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
		stand.ground = floor.getType() == HitResult.Type.MISS ? y - 24 : floor.getLocation().y;
		if (roof.getType() != HitResult.Type.MISS) y = Math.min(y, roof.getLocation().y - tall - 0.1);
		stand.x = x;
		stand.y = Math.max(y, stand.ground + 0.7 * stand.em + 0.2);
		stand.z = z;
		stand.yaw = yaw;
	}

	@Override
	public void draw(Air normal, Air bright, float partial) {
		dev.fgf.ui.SdfFont.otherAlphabets = alphabets.v;
		var mc = Minecraft.getInstance();
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - frame) / 1e9f);
		frame = now;
		clock += dt;
		if (!on() || mc.player == null || mc.level == null) {
			for (Flying f : words) if (f != null) f.letters = new int[0];
			standing = false;
			return;
		}
		var camera = mc.gameRenderer.getMainCamera();
		Vec3 cam = camera.position();
		quiet = Music.playing() ? 0 : quiet + dt;
		if (quiet > 0.25) { // paused, stopped or closed
			if (standing) release();
			line = Integer.MIN_VALUE;
		} else if (Music.playing()) sing(Music.lyrics(), Music.lyricTime());
		if (standing) {
			float look = (float) Math.toRadians(-camera.yRot());
			if (place.v == 0 && lineMode < SLAM) {
				float off = Mth.wrapDegrees((float) Math.toDegrees(look - stand.yaw)), free = 14; // small looks around do not drag the text along
				if (Math.abs(off) > free) stand.yaw += (float) Math.toRadians(off - Math.signum(off) * free) * (1 - (float) Math.exp(-7 * dt));
				settle(mc, cam, stand.yaw, 1 - (float) Math.exp(-9 * dt));
			}
		}
		for (Flying f : words) if (f != null && f.letters.length > 0) word(f, f.at == null ? stand : f.at, normal, bright, cam);
	}

	private void sing(Lyrics l, double t) {
		int now = l.at(t);
		if (song != Beat.song || Math.abs(t - last) > 1.5 || line == Integer.MIN_VALUE) { // new song or jump: no burst of old words
			if (standing) release();
			song = Beat.song;
			line = now;
			word = now < 0 ? -1 : l.sung(l.lines().get(now), t, true, 0) - 1;
			if (now >= 0) layout(l.lines().get(now));
		}
		last = t;
		if (now < 0) return;
		Lyrics.Line cur = l.lines().get(now);
		if (now != line) {
			if (standing) release();
			line = now;
			word = -1;
		}
		if (word < 0 || rows.length != cur.words().size()) layout(cur);
		int w = l.sung(cur, t, Beat.voice, word + 1) - 1;
		while (word < w) {
			word++;
			if (!standing) {
				var mc = Minecraft.getInstance();
				standing = true;
				Vec3 eye = mc.gameRenderer.getMainCamera().position();
				stand.ex = eye.x;
				stand.ey = eye.y;
				stand.ez = eye.z;
				settle(mc, mc.gameRenderer.getMainCamera().position(), (float) Math.toRadians(-mc.gameRenderer.getMainCamera().yRot()), 1);
			}
			spawn(cur.words().get(word), now * 131 + word * 17, word);
		}
		if (standing && lineMode <= SLAM && t > cur.end() + stay.v) release();
	}

	/** Pose of a moving word. Returns how visible it is. */
	private float move(Flying f, Stand s, float age, Vec3 cam) {
		float p = Math.min(1, age / life.f()), side = -f.x, dist = 10, up = 2, yaw = s.yaw, turn = 0, roll = (f.seed - 0.5f) * 0.25f, em = 1.2f, a = 1;
		switch (f.mode) {
			case SLAM -> {
				yaw += side * 0.13f;
				up = 0.6f + 1.6f * (s.rows - 1 - f.row) + 9 * (float) Math.exp(-9 * age);
				em *= 1 + 0.35f * (float) (Math.exp(-7 * age) * Math.cos(age * 22));
			}
			case RISE -> {
				yaw += side * 0.12f;
				up = 0.4f + 1.6f * (s.rows - 1 - f.row) + 5 * p;
				turn = 0.4f * (float) Math.sin(age * 1.3f + f.seed * 7);
			}
			case ORBIT -> {
				dist = 6.5f + 2 * f.seed;
				yaw += side * 0.15f + 0.3f + p * 3.4f;
				up = 0.8f + 2.4f * f.seed + 0.4f * (float) Math.sin(age * 1.7f + f.seed * 9);
				em = 1;
			}
			case SPIRAL -> {
				float q = p * 7.5f + f.seed * 0.5f;
				dist = 12 - 4 * p;
				yaw += side * 0.12f + 0.42f * (float) Math.sin(q);
				up = 3.6f + 2.4f * (float) Math.cos(q) + 2.5f * p;
				roll = 0.35f * (float) Math.sin(q);
			}
			case PAST -> {
				dist = 30 * (1 - p) * (1 - p) + 1.5f;
				yaw += side * 0.10f + (f.seed < 0.5f ? -0.7f : 0.7f) * p * p; // passes beside you, never through your face
				up = 1.4f + 1.4f * (s.rows - 1 - f.row);
				em = 1.6f;
				a = Anim.clamp01((dist - 1.5f) / 4);
			}
			default -> {
				dist = 58;
				yaw += side * 0.088f;
				up = 20 + 9 * (s.rows - 1 - f.row) + 3 * p;
				em = 4.9f;
				turn = 0.1f * (float) Math.sin(age * 0.9f);
			}
		}
		em *= size.f();
		boolean along = f.mode == ORBIT || f.mode == GIANT; // these keep their distance while you walk
		if (along && f.at == null) {
			s.ex = cam.x;
			s.ey = cam.y;
			s.ez = cam.z;
		}
		float ox = (float) (s.ex - cam.x), oz = (float) (s.ez - cam.z), x = ox + Mth.sin(yaw) * dist, z = oz + Mth.cos(yaw) * dist;
		double y = Math.max(s.ey + up, s.ground + 0.7 * em + 0.2);
		if (keepFree.v) { // rise above whatever is in the way, softly
			var mc = Minecraft.getInstance();
			float need = 0;
			while (need < 20 && blocked(mc, cam.x + x, y + need, cam.z + z)) need += 0.5f;
			f.lift += (need - f.lift) * (need > f.lift ? 0.3f : 0.04f);
			y += f.lift;
		}
		m.translation(x, (float) (y - cam.y), z).rotateY((float) Math.atan2(ox - x, oz - z) + turn).rotateX(f.mode == GIANT ? 0.3f : 0).rotateZ(roll).scale(em);
		return a;
	}

	private void word(Flying f, Stand s, Air normal, Air bright, Vec3 cam) {
		float age = (float) (clock - f.born), gone = f.at == null ? 0 : (float) (clock - f.left), leave = f.end == 0 ? 2.6f : f.end == 2 ? 1.5f : 0.8f;
		if (gone >= leave) {
			f.letters = new int[0];
			return;
		}
		SdfFont font = font();
		int n = f.letters.length;
		float beat = gone > 0 ? 1 : 1 + 0.10f * pulse.f() * Beat.beat, pen = -f.width / 2, seen = 1;
		if (f.mode < SLAM) m.translation((float) (s.x - cam.x), (float) (s.y - cam.y), (float) (s.z - cam.z)).rotateY((keepFree.v ? (float) Math.atan2(s.x - s.ex, s.z - s.ez) : s.yaw) + Mth.PI).scale(s.em).translate(f.x, f.y, f.z).rotateY(f.yaw).rotateZ(f.roll).scale(beat * f.scale);
		else {
			seen = move(f, s, age - gone, cam); // a word that leaves stops where it is
			m.scale(beat);
			if (gone == 0 && age > life.f()) {
				f.at = s.copy();
				f.left = clock;
			}
		}
		float em = m.getScale(at).x, dist = m.getTranslation(at).length(), floor = (float) (s.ground - cam.y);
		int slices = depth.f() < 0.01f ? 0 : Mth.clamp((int) (depth.f() * em * 420 / Math.max(3, dist)), 3, 9);
		for (int i = 0; i < n; i++) {
			float in = Anim.clamp01((age - (entrance.v == 0 ? f.sung * i / n : 0.03f * i)) / 0.16f), ease = Anim.outCubic(in), h = hash(i * 31 + (int) (f.seed * 4000)), h2 = hash(i * 17 + 7 + (int) (f.seed * 9000)), a = in * seen;
			float adv = font.width(Character.toString(f.letters[i]), 1, 0), mid = pen + adv / 2;
			one.set(m).translate(mid, 0, 0);
			switch (entrance.v) {
				case 1 -> one.translate(0, -0.8f * (1 - ease), 0);
				case 2 -> one.translate(0, 1.4f * (1 - ease), 0);
				case 3 -> one.scale(0.2f + 0.8f * Anim.outBack(in));
				default -> one.translate(0, 0.25f * (1 - ease), 0);
			}
			if (gone > 0) switch (f.end) {
				case 0 -> { // falls straight down, tips over, lies there and fades. Never towards you.
					float t = Math.max(0, gone - 0.22f * h), drop = 5.5f * t * t, way = Math.max(0.01f, one.m31() - floor - 0.06f * em), land = Math.min(1, drop / way), flat = Anim.clamp01((drop / way - 0.55f) / 0.45f);
					one.translateLocal(0, -Math.min(drop, way), 0).translate(0.25f * (h - 0.5f) * land, 0, -0.35f * h2 * land).rotateZ(((h2 - 0.5f) * 1.5f - f.roll) * land).rotateX(-1.52f * flat);
					a *= Anim.clamp01((leave - gone) / 0.7f);
				}
				case 1 -> a *= Anim.clamp01(1 - (gone - 0.2f * i / n) / 0.55f);
				case 2 -> {
					float t = Anim.clamp01((gone - 0.5f * i / n) / 0.35f);
					a *= 1 - t;
					if (t > 0 && t < 1) for (int k = 0; k < 7; k++) {
						float r = hash(i * 57 + k * 13 + 1), q = hash(i * 23 + k * 41 + 5);
						one.transformPosition((r - 0.5f) * adv, (q - 0.5f) * 0.7f + 0.9f * t * q, -0.6f * t * r, at);
						bright.billboard(at.x, at.y, at.z, 0.035f * em * (1.2f - t), 0, Theme.alpha(f.color, (1 - t) * 0.9f), Air.DOT + 0.9f);
					}
				}
				default -> {
					float t = Anim.clamp01(gone / leave);
					one.translate(0, -1.1f * t * t, 0);
					a *= 1 - t;
				}
			}
			if (keepFree.v && a > 0.01f) { // whatever still is inside a block (boxed in, on the way there) is not shown
			one.transformPosition(0, 0, 0, at);
			if (blocked(Minecraft.getInstance(), cam.x + at.x, cam.y + at.y, cam.z + at.z)) a = 0;
		}
		if (a > 0.01f) {
				if (shadow.v && f.mode != GIANT) shade(normal, font, f.letters[i], -adv / 2, s, cam, a);
				if (glow.v > 0) bright.letter(font, f.letters[i], -adv / 2, one, 0.01f, Theme.alpha(f.color, a * glow.f() * 0.35f), 0.95f);
				for (int k = slices; k > 0; k--) { // the sides get darker towards the back, like a lit solid
					float q = k / (float) slices;
					normal.letter(font, f.letters[i], -adv / 2, one, -depth.f() * q, Theme.alpha(Theme.mix(f.color, 0xFF0A0A12, 0.34f + 0.42f * q), a), 0);
				}
				normal.letter(font, f.letters[i], -adv / 2, one, 0, Theme.alpha(f.color, a), 0);
			}
			pen += adv;
		}
	}

	private final org.joml.Vector3f at = new org.joml.Vector3f();

	/** The real outline of the letter, thrown onto the ground away from you. */
	private void shade(Air normal, SdfFont font, int letter, float x, Stand s, Vec3 cam, float a) {
		float g = (float) (s.ground - cam.y) + 0.025f, high = one.m31() - g;
		if (high > 7) return;
		float lean = 0.55f, lx = lean * Mth.sin(s.yaw), lz = lean * Mth.cos(s.yaw);
		// x' = x + (y - g) * lx, y' = g, z' = z + (y - g) * lz
		dark.set(1, 0, 0, 0, lx, 0, lz, 0, 0, 0, 1, 0, -g * lx, g, -g * lz, 1).mul(one);
		normal.letter(font, letter, x, dark, 0, Theme.alpha(0xFF000000, 0.42f * a * (1 - Math.max(0, high) / 7)), 0.25f);
	}

	private static float hash(int i) {
		int h = i * 0x9E3779B1;
		h ^= h >>> 15;
		h *= 0x85EBCA77;
		h ^= h >>> 13;
		return (h >>> 8 & 0xFFFF) / 65536f;
	}
}
