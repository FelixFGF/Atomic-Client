package dev.fgf.look;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.fgf.FgfClient;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.render.Air;
import dev.fgf.render.FinalePass;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Random;

/**
 * "Atomic", the ultimate emote. One clock drives pose, outfit, weapon, blocks, camera and screen pass, so every
 * picture depends only on t. Drawing only: nothing is sent and no block of the world is changed.
 */
public final class Finale extends Module {
	public static final String ID = "critical";
	public static final float LENGTH = 34, BLAST = 29.2f;
	private static final int CYAN = 0x5FE3FF, ULTRA = 0x7B4DFF, HOT = 0xF3ECFF, INK = 0xFF141A2B, INK_LIGHT = 0xFF232C47, COPPER = 0xFFC47A4A;
	private static final String TEXT = "ATOMIC";
	public static Finale module;

	private final Setting.Choice quality = choice("quality", "Effect quality", 2, "Low", "Medium", "High");
	private final Setting.Num density = num("density", "Particle density", 100, 0, 200, 10, "%");
	private final Setting.Bool camera = bool("camera", "Cinematic camera", true);
	private final Setting.Num shake = num("shake", "Camera shake", 100, 0, 150, 10, "%");
	private final Setting.Bool screen = bool("screen", "Darkness and flash", true);
	private final Setting.Bool mirror = bool("mirror", "Reflections on the ground", true);
	private final Setting.Num music = num("music", "Music", 80, 0, 100, 5, "%");
	private final Setting.Num sounds = num("sounds", "Sound effects", 90, 0, 100, 5, "%");
	private final Setting.Choice voice = choice("voice", "Voice", 0, "On", "Off");
	private final Setting.Choice length = choice("length", "Length", 0, "Full, 56 seconds", "Fast, 39 seconds");
	private final Setting.Bool words = bool("words", "Subtitles", true);
	private final Setting.Bool light = bool("light", "Performance mode", false);

	/** Position on the timeline, -1 when nothing plays. hold is only set by tests. */
	public static float t = -1, hold = -1;
	/** Seconds of the soundtrack. The held breath and the flight over the land take longer here than on the timeline t. */
	private static float real;
	/** On the clock of the soundtrack: the swish that swallows the picture, its end, the one blast. In between nothing sounds. */
	private static final float SWISH = 33.5f, BLACK = 34.4f, BOOM = 38;
	/** The same clock for everything after the release, which happens at 36.4 here. */
	private static float post;
	private static final float FULL = 55.6f, SHORT = 39;
	private static final float[][] CLOCK = {{-1, -1}, {0, 0}, {25, 25}, {26.4f, 26}, {29, 26.75f}, {32.1f, 27.45f}, {33.5f, 27.75f}, {34.4f, 28}, {BOOM, BLAST}, {39, 30}, {48.4f, 31.2f}, {49.9f, 31.6f}, {55.6f, LENGTH + 0.05f}, {65, 43}};
	private static long last;
	private static final Vector3f ORIGIN = new Vector3f(), P = new Vector3f(), Q = new Vector3f(), S = new Vector3f();
	private static float yaw, speed = 1;
	private static final java.util.List<SimpleSoundInstance> PLAYING = new java.util.ArrayList<>();

	public Finale() {
		super("critical_mass", "Atomic", Category.COSMETICS, Cost.HIGH, Risk.SAFE, true, "The ultimate emote: a cutscene with its own armour, weapon and camera. On servers only you see it. The flash can be turned off.");
		group("Emotes");
		module = this;
	}

	// ---- clock ----

	public static boolean active() {
		return t >= 0;
	}

	static void begin() {
		t = real = 0;
		last = System.nanoTime();
		survey();
		Blocks.collect();
		boolean fast = module.length.v == 1;
		speed = fast ? FULL / SHORT : 1;
		sound(fast ? "finale.music_fast" : "finale.music", module.music.f());
		sound(fast ? "finale.effects_fast" : "finale.effects", module.sounds.f());
		if (module.voice.v == 0) sound("finale.voice" + (fast ? "_fast" : ""), module.sounds.f());
	}

	private static void sound(String name, float volume) {
		if (volume <= 0) return;
		var s = new SimpleSoundInstance(FgfClient.id(name), SoundSource.PLAYERS, volume / 100, 1, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
		PLAYING.add(s);
		Minecraft.getInstance().getSoundManager().play(s);
	}

	private static int quality() {
		return module.light.v ? 0 : module.quality.v;
	}

	/** The only way out: end, walking, damage, leaving the world and turning the emote off all come through here. */
	static void end() {
		t = -1;
		Blocks.count = 0;
		for (var s : PLAYING) Minecraft.getInstance().getSoundManager().stop(s);
		PLAYING.clear();
	}

	/** Once per picture, before the camera is placed. */
	public static void frame() {
		if (!active()) return;
		var mc = Minecraft.getInstance();
		long now = System.nanoTime();
		if (!mc.isPaused()) real += Math.min(0.25f, (now - last) / 1e9f) * speed;
		t = curve(CLOCK, 1, real);
		post = real - 1.6f;
		last = now;
		if (hold >= 0) for (t = hold, real = 0; curve(CLOCK, 1, real) < hold; ) real += 0.02f;
		post = real - 1.6f;
		if (real > 30.6f && real < BOOM) for (var s : SoundSource.values()) if (s != SoundSource.PLAYERS) mc.getSoundManager().stop(null, s); // true silence, also from animals, wind and game music
		if (mc.player == null || t > LENGTH) Emotes.stop();
	}

	private static float ease(float a, float b) {
		return ease(t, a, b);
	}

	private static float ease(float t, float a, float b) {
		float x = Mth.clamp((t - a) / (b - a), 0, 1);
		return x * x * (3 - 2 * x);
	}

	private static float hash(int i) {
		float s = Mth.sin(i * 12.9898f) * 43758.547f;
		return s - Mth.floor(s);
	}

	private static int al(int rgb, float a) {
		return (int) (Mth.clamp(a, 0, 1) * 255) << 24 | rgb & 0xFFFFFF;
	}

	/** Smooth curve through rows {time, values...} that never overshoots a key. */
	static float curve(float[][] k, int c, float t) {
		int n = k.length - 1;
		if (t <= k[0][0]) return k[0][c];
		if (t >= k[n][0]) return k[n][c];
		int i = 0;
		while (t > k[i + 1][0]) i++;
		float h = k[i + 1][0] - k[i][0], x = (t - k[i][0]) / h, a = slope(k, c, i) * h, b = slope(k, c, i + 1) * h, x2 = x * x, x3 = x2 * x;
		return (2 * x3 - 3 * x2 + 1) * k[i][c] + (x3 - 2 * x2 + x) * a + (3 * x2 - 2 * x3) * k[i + 1][c] + (x3 - x2) * b;
	}

	private static float slope(float[][] k, int c, int i) {
		if (i == 0 || i == k.length - 1) return 0;
		float a = (k[i][c] - k[i - 1][c]) / (k[i][0] - k[i - 1][0]), b = (k[i + 1][c] - k[i][c]) / (k[i + 1][0] - k[i][0]);
		return a * b <= 0 ? 0 : 2 * a * b / (a + b);
	}

	// ---- camera ----

	/** time, angle around the player (0 = front), distance, height, target right, up, forward, field of view, roll. No cuts. */
	private static final float[][] CAMERA = {
			{0, 10, 1.15f, 1.62f, 0, 1.58f, 0, 40, 0}, {4, 22, 3.0f, 1.45f, 0, 1.15f, 0, 52, 0}, {6, 62, 3.4f, 0.9f, 0, 1.1f, 0, 52, -3}, {8, 115, 3.5f, 1.0f, 0, 1.15f, 0, 50, -3},
			{10, 150, 3.0f, 2.2f, 0.1f, 1.65f, 0, 48, 0}, {12, 232, 3.0f, 1.9f, 0, 1.6f, 0, 48, 3}, {14, 318, 2.9f, 1.8f, 0, 1.55f, 0, 46, 3}, {15.2f, 344, 3.8f, 1.1f, 0, 1.2f, 0, 55, 0},
			{17, 392, 2.4f, 1.0f, 0.8f, 1.35f, 0.3f, 44, -4}, {19, 405, 2.6f, 2.4f, 0.7f, 1.9f, 0.3f, 44, -4}, {20.5f, 394, 2.7f, 1.1f, 0.3f, 1.3f, 0.2f, 48, 0}, {22.5f, 368, 4.4f, 0.35f, 0, 2.0f, -0.6f, 68, 4},
			{25, 344, 10.5f, 1.5f, 0, 3.0f, 0, 62, 0}, {26, 346, 6.0f, 1.9f, 0, 2.4f, 0, 50, 0}, {27.45f, 374, 1.5f, 2.15f, 0, 2.12f, 0, 38, 0}, {27.75f, 373, 1.5f, 2.14f, 0, 2.12f, 0, 37, 0}, {28.4f, 370, 3.6f, 1.9f, 0, 2.0f, 0, 50, 0}, {29.1f, 380, 3.7f, 2.0f, 0, 2.35f, 0, 42, 0}, {30.4f, 380, 14, 3.4f, 0, 3.4f, 0, 76, 5},
			{32, 380, 8.5f, 3.6f, 0, 1.5f, 0, 58, 0}, {34, 360, 4, 2.5f, 0, 1.6f, 0, 70, 0}};

	/** The flight after the release, on the clock of the soundtrack: time, angle, distance, height, target up, field of view. */
	private static final float[][] FLIGHT = {{37.4f, 380, 16, 5, 4, 78}, {39.4f, 372, 52, 26, 18, 82}, {42, 364, 104, 46, 32, 74}, {46.6f, 352, 138, 60, 30, 64}, {48, 360, 138, 60, 30, 64}};

	/** 1 while the camera is far above the land. */
	private static float flight() {
		return ease(post, 37.5f, 39.2f) * (1 - ease(post, 46.9f, 47.9f));
	}

	private static float path(int near, int far) {
		return Mth.lerp(flight(), curve(CAMERA, near, t), curve(FLIGHT, far, post));
	}

	private static final float FRONT = 16;

	/** Radius of the front of light that rolls over the land, 0 = none. */
	public static float front() {
		float s = post - 36.5f;
		return !active() || s <= 0 || post > 46.8f ? 0 : 2 + FRONT * (float) Math.pow(s, 1.35);
	}

	/** Radius in which the picture of the world is already deleted. */
	public static float erased() {
		return !active() || post < 43 || post > 49.6f ? 0 : 300 * (float) Math.pow(ease(post, 43, 47.2f), 2);
	}

	/** Nothing but white, then the world comes back. */
	public static float blank() {
		return active() ? ease(post, 45.8f, 46.6f) * (1 - ease(post, 48.3f, 50)) : 0;
	}

	/** Black orbits that circle the screen and draw closer until nothing else is left, 0 to 1. */
	public static float orbits() {
		return active() && real < BLACK ? Mth.clamp((real - SWISH) / (BLACK - SWISH), 0, 1) : 0;
	}

	/** Size of the last point of light before the release. */
	public static float point() {
		return Mth.lerp(ease(real, BLACK, 37.3f), 1, 0.02f) * (real > 37.5f ? 0 : 1);
	}

	/** Axes of the world and the feet as the camera sees them, for deleting whole blocks. */
	public static void grid(float partial, Quaternionf toView, dev.fgf.render.Scene to) {
		locate(partial);
		Vec3 p = Minecraft.getInstance().player.getPosition(partial);
		Q.set(1, 0, 0).rotate(toView);
		to.sun.set(Q, 99);
		Q.set(0, 1, 0).rotate(toView);
		to.moon.set(Q, 0);
		Q.set(0, 0, 1).rotate(toView);
		to.a.set(Q, 0);
		Q.set(ORIGIN).rotate(toView);
		to.b.set(Q, erased());
		to.c.set((float) Mth.frac(p.x), (float) Mth.frac(p.y), (float) Mth.frac(p.z), blank());
	}

	/** Feet of the player as the camera sees them. */
	public static void centre(float partial, Quaternionf toView, org.joml.Vector4f to) {
		locate(partial);
		Q.set(ORIGIN).rotate(toView);
		to.set(to.x, Q.x, Q.y, Q.z);
	}

	public static boolean filming() {
		return active() && module.camera.v;
	}

	public static float fov(float before) {
		return filming() ? path(7, 5) + (real > BOOM ? 26 * (float) Math.exp(-(real - BOOM) * 2.2f) : 0) : before;
	}

	private static float tremble() {
		float k = 0.12f * ease(20, 25) * (1 - ease(25, 25.6f)) + 0.10f * ease(28, 29.2f);
		if (real > BOOM) k = 1.7f * (float) Math.exp(-(real - BOOM) * 0.8f);
		return k * module.shake.f() / 100;
	}

	private static final int REACH = 14;
	private static final float[] LAND = new float[(2 * REACH + 1) * (2 * REACH + 1)];
	private static double landX, landZ;

	/** Height of the ground around the player, read once. Looks only three blocks up, so roofs and trees do not count. */
	private static void survey() {
		var mc = Minecraft.getInstance();
		landX = mc.player.getX();
		landZ = mc.player.getZ();
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		for (int x = -REACH; x <= REACH; x++) for (int z = -REACH; z <= REACH; z++) {
			float high = -3;
			for (int y = 3; y >= -3; y--) {
				at.set(Mth.floor(landX) + x, Mth.floor(mc.player.getY()) + y, Mth.floor(landZ) + z);
				var shape = mc.level.getBlockState(at).getCollisionShape(mc.level, at);
				double top = shape.isEmpty() ? 0 : shape.max(net.minecraft.core.Direction.Axis.Y);
				if (mc.level.getBlockState(at).is(net.minecraft.world.level.block.Blocks.SNOW)) top = mc.level.getBlockState(at).getShape(mc.level, at).max(net.minecraft.core.Direction.Axis.Y);
				if (top <= 0) continue;
				high = (float) (at.getY() + top - mc.player.getY());
				break;
			}
			LAND[(x + REACH) * (2 * REACH + 1) + z + REACH] = high;
		}
	}

	/** Ground height above the feet, for a place given relative to the player. */
	private static float land(double x, double z) {
		int bx = Mth.clamp(Mth.floor(landX + x) - Mth.floor(landX), -REACH, REACH), bz = Mth.clamp(Mth.floor(landZ + z) - Mth.floor(landZ), -REACH, REACH);
		return LAND[(bx + REACH) * (2 * REACH + 1) + bz + REACH];
	}

	/** How far the camera has to rise at a time so that no hill stands between it and the figure. */
	private static float hill(float time, Vec3 f, Vec3 r) {
		float a = curve(CAMERA, 1, time) * Mth.DEG_TO_RAD, d = curve(CAMERA, 2, time), high = curve(CAMERA, 3, time), aim = Math.max(0.9f, curve(CAMERA, 5, time)), need = 0;
		for (int i = 2; i <= 10; i++) {
			float s = i / 10f;
			Vec3 p = f.scale(d * Mth.cos(a) * s).add(r.scale(d * Mth.sin(a) * s));
			need = Math.max(need, aim + (land(p.x, p.z) + 0.35f - aim) / s - high);
		}
		return Math.min(need, 4);
	}

	/** Writes {x, y, z, yaw, pitch, roll} of the camera. */
	public static float[] view(float partial) {
		var mc = Minecraft.getInstance();
		Vec3 feet = mc.player.getPosition(partial);
		float yawRad = Wear.own.yaw * Mth.DEG_TO_RAD, a = path(1, 1) * Mth.DEG_TO_RAD, d = path(2, 2);
		Vec3 f = new Vec3(-Mth.sin(yawRad), 0, Mth.cos(yawRad)), r = new Vec3(-Mth.cos(yawRad), 0, -Mth.sin(yawRad));
		float lift = 0; // looked up around this moment, so it rises softly before the edge comes
		for (int i = -4; i <= 4; i++) lift += (5 - Math.abs(i)) * hill(Mth.clamp(t + i * 0.18f, 0, LENGTH), f, r);
		Vec3 eye = feet.add(f.scale(d * Mth.cos(a))).add(r.scale(d * Mth.sin(a))).add(0, path(3, 3) + lift / 25 * (1 - flight()), 0);
		Vec3 aim = feet.add(r.scale(curve(CAMERA, 4, t))).add(f.scale(curve(CAMERA, 6, t))).add(0, path(5, 4), 0);
		float k = tremble() * 0.35f;
		eye = eye.add(k * Mth.sin(real * 47), k * Mth.sin(real * 59 + 1), k * Mth.sin(real * 53 + 2));
		var hit = mc.level.clip(new ClipContext(aim, eye, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
		if (hit.getType() != HitResult.Type.MISS) eye = hit.getLocation().add(aim.subtract(eye).normalize().scale(0.25));
		Vec3 look = aim.subtract(eye);
		float flat = (float) Math.sqrt(look.x * look.x + look.z * look.z);
		return new float[]{(float) (eye.x - feet.x), (float) (eye.y - feet.y), (float) (eye.z - feet.z), (float) Math.toDegrees(Math.atan2(-look.x, look.z)), (float) -Math.toDegrees(Math.atan2(look.y, flat)),
				curve(CAMERA, 8, t) + 6 * k * Mth.sin(real * 41)};
	}

	// ---- screen pass ----

	public static boolean screen() {
		return active() && module.screen.v;
	}

	public static boolean mirrors() {
		return active() && module.mirror.v && quality() > 0;
	}

	public static float dark() {
		return 0.94f * ease(1, 7) * (1 - ease(31, 33.8f)) * (1 - 0.6f * flash());
	}

	public static float flash() {
		return real < BOOM ? 0 : ease(real, BOOM, BOOM + 0.05f) * (float) Math.exp(-Math.max(0, real - BOOM - 0.7f) * 1.3f);
	}

	public static float warp() {
		return 0.25f * ease(3, 7) * (1 - ease(24.6f, 25.2f)) + ease(28, BLAST) * (1 - ease(BLAST, BLAST + 1.6f));
	}

	public static float bars() {
		return ease(0, 1.2f) * (1 - ease(32.8f, 34));
	}

	/** The long silence before the release: the whole picture is out except for one point of light. */
	public static float blackout() {
		return real >= BLACK && real < BOOM ? 1 : 0;
	}

	/** Strength of the light around the figure, 0 to 1. */
	public static float power() {
		if (t > BLAST) return (float) Math.exp(-(t - BLAST) * 0.8f) * (1 - ease(31.5f, 33.4f));
		return 0.35f * ease(14.6f, 15.2f) * (1 - 0.7f * ease(15.2f, 17)) + 0.25f * ease(20, 24) * (1 - ease(25, 25.6f)) + ease(27.6f, BLAST);
	}

	/** Gloss of the armour, comes with the first plate. */
	public static float shine() {
		return ease(8.4f, 9.4f) * (1 - ease(32.3f, 33.2f)) * (quality() == 0 ? 0 : 1);
	}

	private static void locate(float partial) {
		var mc = Minecraft.getInstance();
		Vec3 o = mc.player.getPosition(partial).subtract(mc.gameRenderer.getMainCamera().position());
		ORIGIN.set((float) o.x, (float) o.y, (float) o.z);
		yaw = Wear.own.yaw * Mth.DEG_TO_RAD;
	}

	/** Place of a moving light as the camera sees it (x right, y up, -z ahead), w = strength. */
	public static void lamp(int i, float partial, Quaternionf toView, org.joml.Vector4f to) {
		locate(partial);
		float mid = 1.05f + curve(BODY, 10, t), strength;
		if (i < 3) {
			float a = Math.min(t, 25.5f) * (2.4f + 0.5f * i), turn = Mth.TWO_PI * i / 3, x = Mth.cos(a) * 1.25f, z = Mth.sin(a) * 1.25f, zt = z * Mth.cos(1.08f);
			at(x * Mth.cos(turn) - zt * Mth.sin(turn), mid + z * Mth.sin(1.08f), x * Mth.sin(turn) + zt * Mth.cos(turn), Q);
			strength = ease(0.8f + i * 1.3f, 2.2f + i * 1.3f) * (0.5f + 0.5f * (1 - ease(25, 25.7f)) + power()) * (1 - ease(31, 33));
		} else {
			at(0.55f, mid + 0.4f + ease(28, BLAST), -0.75f, Q);
			strength = ease(17, 17.6f) * (0.5f + 1.5f * power()) * (1 - ease(32, 33));
		}
		Q.rotate(toView);
		to.set(Q.x, Q.y, Q.z, strength);
	}

	/** Colour is drained in the held breath before the release. */
	public static float drain() {
		return ease(24.8f, 25.6f) * (1 - ease(BLAST, BLAST + 0.5f));
	}

	// ---- body ----

	/** time, right arm x y z, left arm x y z, head pitch, head turn, legs apart, height above the ground. */
	private static final float[][] BODY = {
			{0, 0, 0, 0.06f, 0, 0, -0.06f, 0.55f, 0, 0.03f, 0}, {4, 0.05f, 0, 0.12f, 0.05f, 0, -0.12f, 0.45f, 0, 0.04f, 0}, {7, -0.15f, 0, 0.45f, -0.15f, 0, -0.45f, -0.15f, 0, 0.08f, 0.10f},
			{8.5f, -0.25f, 0, 1.15f, -0.25f, 0, -1.15f, -0.35f, 0, 0.10f, 0.32f}, {13.5f, -0.25f, 0, 1.25f, -0.25f, 0, -1.25f, -0.30f, 0, 0.10f, 0.38f}, {15, 0, 0, 0.18f, 0, 0, -0.18f, 0.12f, 0, 0.10f, 0.05f},
			{17, -1.15f, 0.55f, 0, 0.10f, 0, -0.22f, 0, 0.45f, 0.12f, 0}, {19.2f, -1.45f, 0.42f, 0, 0.10f, 0, -0.25f, -0.05f, 0.35f, 0.12f, 0}, {20.2f, -2.5f, 0.1f, 0.25f, 0.25f, 0, -0.35f, -0.1f, 0, 0.14f, 0},
			{21, -0.55f, 0, 0.42f, -0.3f, 0, -0.5f, 0.1f, 0, 0.16f, 0}, {24, -0.45f, 0, 0.55f, -0.7f, 0, -0.75f, -0.2f, 0, 0.16f, 0.30f}, {26, -0.30f, 0, 0.40f, -0.30f, 0, -0.40f, 0.20f, 0, 0.08f, 0.55f},
			{27.7f, -0.30f, 0, 0.45f, -0.30f, 0, -0.45f, 0, 0, 0.08f, 0.60f}, {28.45f, -0.30f, 0, 0.45f, -0.30f, 0, -0.45f, 0, 0, 0.08f, 0.64f}, {29.1f, -2.95f, 0, 0.10f, -2.95f, 0, -0.10f, -0.25f, 0, 0.10f, 0.80f}, {29.5f, -0.4f, 0, 1.55f, -0.4f, 0, -1.55f, -0.5f, 0, 0.18f, 1.05f},
			{31, -0.2f, 0, 1.25f, -0.2f, 0, -1.25f, -0.25f, 0, 0.14f, 0.7f}, {32.6f, -0.25f, 0, 0.55f, 0.05f, 0, -0.12f, 0.1f, -0.25f, 0.14f, 0}, {34, -0.1f, 0, 0.3f, 0, 0, -0.08f, 0, 0, 0.05f, 0}};

	static final class Act extends Emotes.Emote {
		Act() {
			super(ID, "Atomic", "Ultimate");
			camera = 1.6f;
		}

		@Override
		void pose(PlayerModel m, Emotes.Move v) {
			float t = v.t, power = 0.018f * ease(t, 20, 24) + 0.03f * ease(t, 28, BLAST);
			float tremor = t < BLAST ? power * Mth.sin(t * 71) : 0;
			m.rightArm.setRotation(curve(BODY, 1, t) + tremor, curve(BODY, 2, t), curve(BODY, 3, t));
			m.leftArm.setRotation(curve(BODY, 4, t) - tremor, curve(BODY, 5, t), curve(BODY, 6, t));
			m.head.setRotation(curve(BODY, 7, t), curve(BODY, 8, t), 0);
			float legs = curve(BODY, 9, t), hang = 0.35f * curve(BODY, 10, t);
			m.rightLeg.setRotation(hang, 0, legs);
			m.leftLeg.setRotation(hang * 0.4f, 0, -legs);
		}

		@Override
		void root(PoseStack p, Emotes.Move v, Outfit o) {
			p.translate(0, curve(BODY, 10, v.t) + 0.02f * Mth.sin(v.t * 1.7f) * ease(v.t, 7, 9), 0);
		}

		@Override
		void props(PoseStack p, SubmitNodeCollector out, int light, Emotes.Move v, Outfit o) {
			if (o == Wear.own) Blocks.submit(p, out, light);
		}
	}

	// ---- outfit ----

	/** Lock time of every piece, one after the other: shoulders, torso, sleeves, collar, tails, gloves, legs, lens. */
	private static float lock(String part, int side) {
		float s = side * 0.18f;
		if (part.startsWith("seg")) return 12.4f + (part.charAt(3) - '0') * 0.13f;
		return switch (part) {
			case "plate" -> 8.9f + s;
			case "shell_r" -> 9.8f;
			case "shell_l" -> 10.1f;
			case "sleeve" -> 10.9f + s;
			case "coil" -> 11.2f + s;
			case "cuff" -> 11.5f + s;
			case "spine" -> 10.5f;
			case "glove" -> 12.0f + s;
			case "belt" -> 13.4f;
			case "cloth" -> 13.6f + s;
			case "knee" -> 13.9f + s;
			case "boot" -> 14.1f + s;
			default -> 14.7f; // lens, closes the suit
		};
	}

	/** Flies in on a shrinking spiral and turns until it fits exactly. */
	private static Model3d.Rig assemble(float t, int side) {
		return (part, q) -> {
			float at = lock(part, side), k = Mth.clamp((t - at + 1.5f) / 1.5f, 0, 1) * (1 - ease(t, 32.3f + 0.06f * (at - 8.9f), 33.2f + 0.06f * (at - 8.9f))), left = (1 - k) * (1 - k) * (1 - k);
			if (k <= 0) {
				q.scale(0, 0, 0);
				return;
			}
			int seed = part.hashCode() * 31 + side;
			float a = hash(seed) * Mth.TWO_PI + left * 5.5f, r = 1.9f * left;
			q.translate(Mth.cos(a) * r, (hash(seed + 1) - 0.3f) * 1.4f * left, Mth.sin(a) * r);
			q.mulPose(new Quaternionf().rotationXYZ(left * 5 * hash(seed + 2), left * 7, left * 4 * hash(seed + 3)));
			float snap = t > at ? 0.10f * (float) Math.exp(-(t - at) * 9) : 0, s = Math.min(1, k * 2.2f) * (1 + snap);
			q.scale(s, s, s);
		};
	}

	/** Called by the player layer instead of hat, wings and cape. */
	static void wear(PlayerModel m, PoseStack pose, SubmitNodeCollector out, int light, Outfit.Worn w) {
		float t = w.move.t;
		if (t < 7) return;
		int lit = Math.max(light, LightTexture.pack(13, 9)); // the suit stays readable in the dark
		limb(m, m.body, pose, false, p -> {
			Model3d.get("warden_chest", false).submit(p, out, lit, 0, assemble(t, 0));
			Model3d.get("warden_collar", false).submit(p, out, lit, 0, assemble(t, 0));
			tails(p, out, lit, t);
			float ring = ease(t, 14.7f, 15.9f) * (1 - ease(t, 32.3f, 33.1f));
			if (ring > 0) {
				p.pushPose();
				p.translate(0, -0.05f + 0.02f * Mth.sin(t * 1.9f), 0.36f + 0.05f * power());
				float open = ring * (1 + 0.45f * ease(t, 28, BLAST) + (t > BLAST ? 0.5f * (float) Math.exp(-(t - BLAST)) : 0));
				p.scale(open, open, open);
				float spin = t * 40 + 260 * ease(t, 27.6f, BLAST) + (t > BLAST ? 200 * (1 - (float) Math.exp(-(t - BLAST))) : 0);
				Model3d.get("warden_halo", false).submit(p, out, lit, 0, (part, q) -> {
					if (part.startsWith("ring")) q.mulPose(Axis.ZP.rotationDegrees((part.charAt(4) == '1' ? -1.4f : part.charAt(4) == '2' ? 0.7f : 1) * spin));
					else if (part.startsWith("needle")) {
						float a = (90 + 120 * (part.charAt(6) - '0')) * Mth.DEG_TO_RAD, push = 0.05f * Mth.sin(t * 2.3f) + 0.25f * ease(t, 28, BLAST);
						q.translate(Mth.cos(a) * push, Mth.sin(a) * push, 0);
					}
				});
				p.popPose();
			}
		});
		limb(m, m.rightArm, pose, false, p -> Model3d.get("warden_arm", false).submit(p, out, lit, 0, assemble(t, 0)));
		limb(m, m.leftArm, pose, true, p -> Model3d.get("warden_arm", false).submit(p, out, lit, 0, assemble(t, 1)));
		limb(m, m.rightLeg, pose, false, p -> Model3d.get("warden_leg", false).submit(p, out, lit, 0, assemble(t, 0)));
		limb(m, m.leftLeg, pose, true, p -> Model3d.get("warden_leg", false).submit(p, out, lit, 0, assemble(t, 1)));
		if (t > 15 && t < 33.3f) splitter(m, pose, w.base, out, lit, t);
	}

	private interface Draw {
		void at(PoseStack p);
	}

	private static void limb(PlayerModel m, ModelPart part, PoseStack pose, boolean mirrored, Draw d) {
		pose.pushPose();
		m.root().translateAndRotate(pose);
		part.translateAndRotate(pose);
		pose.scale(mirrored ? 1 : -1, -1, 1);
		d.at(pose);
		pose.popPose();
	}

	/** Coat below the belt: one long tail left, a short one right. Every row follows the one above a little later. */
	private static void tails(PoseStack p, SubmitNodeCollector out, int light, float t) {
		float grow = ease(t, 12.6f, 14.4f) * (1 - ease(t, 32.3f, 33.2f));
		if (grow <= 0) return;
		float storm = 0.10f + 0.25f * ease(t, 20, 24) * (1 - ease(t, 25, 25.8f)) + 0.35f * ease(t, 28, BLAST) + (t > BLAST ? 0.95f * (float) Math.exp(-(t - BLAST) * 0.9f) : 0);
		out.submitCustomGeometry(p, RenderTypes.entityCutoutNoCull(Model3d.WHITE), (m, v) -> {
			for (float[] c : TAILS) cloth(m, v, light, weave(t, grow, storm, c), (int) c[3]);
		});
		out.order(1).submitCustomGeometry(p, RenderTypes.entityTranslucentEmissive(Model3d.WHITE), (m, v) -> {
			for (float[] c : TAILS) veins(m, v, t, weave(t, grow, storm, c), (int) c[3]);
		});
	}

	/** from, to (angle around the body, 0 = back), length, seed, height of the seam, half width, half depth. Under layer, coat, strip at the back, shoulder sashes. */
	private static final float[][] TAILS = {
			{0.45f, 1.55f, 0.66f, 5, -0.68f, 0.262f, 0.150f}, {-0.45f, -1.55f, 0.72f, 6, -0.68f, 0.262f, 0.150f}, {0.10f, 2.05f, 0.95f, 1, -0.67f, 0.282f, 0.172f}, {-0.10f, -2.05f, 0.52f, 2, -0.67f, 0.282f, 0.172f},
			{-0.42f, 0.42f, 1.02f, 3, -0.62f, 0.290f, 0.190f}, {0.55f, 1.05f, 0.95f, 7, -0.03f, 0.300f, 0.200f}, {-0.55f, -1.05f, 0.70f, 8, -0.03f, 0.300f, 0.200f}};
	private static final int COLS = 10, ROWS = 14;

	private static float[][][] weave(float t, float grow, float storm, float[] cut) {
		float from = cut[0], to = cut[1], length = cut[2], seed = cut[3];
		int cols = COLS, rows = ROWS;
		float[][][] g = new float[cols + 1][rows + 1][];
		for (int c = 0; c <= cols; c++) {
			float a = Mth.lerp(c / (float) cols, from, to), sx = Mth.sin(a), sz = Mth.cos(a), x = -sx * cut[5], y = cut[4], z = sz * cut[6];
			for (int r = 0; r <= rows; r++) {
				g[c][r] = new float[]{x, y, z, sx, sz};
				float down = r / (float) rows, late = t - r * 0.036f;
				float swing = 0.10f + storm * (0.55f + 0.45f * down) + (0.05f + 0.22f * storm) * Mth.sin(late * (3 + 4 * storm) + c * 0.6f + seed) * down;
				float step = length * grow / rows * (1 - 0.10f * Math.abs(c - cols / 2f) / cols);
				x -= sx * step * Mth.sin(swing);
				z += (sz * 0.8f + 0.35f * storm) * step * Mth.sin(swing);
				y -= step * Mth.cos(swing);
			}
		}
		return g;
	}

	private static void cloth(PoseStack.Pose m, com.mojang.blaze3d.vertex.VertexConsumer v, int light, float[][][] g, int seed) {
		for (int c = 0; c < COLS; c++) for (int r = 0; r < ROWS; r++) {
			// folds: every second strip catches the light, the hem is copper
			float fold = 0.5f + 0.5f * Mth.sin(c * 2.1f + r * 0.35f + seed);
			int color = r == ROWS - 1 || c == 0 && seed < 4 ? COPPER : dev.fgf.ui.Theme.mix(INK, seed > 4 ? 0xFF35256B : INK_LIGHT, fold);
			for (float[] q : new float[][]{g[c][r], g[c][r + 1], g[c + 1][r + 1], g[c + 1][r]})
				v.addVertex(m, q[0], q[1], q[2]).setColor(color).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(m, -q[3], 0.25f, q[4]);
		}
	}

	/** Light that runs down inside the cloth. */
	private static void veins(PoseStack.Pose m, com.mojang.blaze3d.vertex.VertexConsumer v, float t, float[][][] g, int seed) {
		float bright = 0.45f + 0.55f * power();
		for (int c = 2; c < COLS; c += 3) for (int r = 0; r < ROWS - 1; r++) {
			float run = Mth.sin(r * 0.75f - t * 5.5f + c + seed), a = bright * (0.30f + 0.70f * Math.max(0, run) * Math.max(0, run));
			int side = (r / 3 + c) % 2, next = ((r + 1) / 3 + c) % 2; // steps sideways every third row, like a conductor path
			float[] up = g[c - 1 + side][r], down = g[c - 1 + next][r + 1];
			int color = al(seed % 2 == 0 ? CYAN : ULTRA, a);
			for (float lift : new float[]{0.006f, -0.006f}) {
				float ox = -up[3] * lift, oz = up[4] * lift, wx = up[4] * 0.0065f, wz = up[3] * 0.0065f;
				v.addVertex(m, up[0] + ox - wx, up[1], up[2] + oz - wz).setColor(color).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(m, 0, 1, 0);
				v.addVertex(m, down[0] + ox - wx, down[1], down[2] + oz - wz).setColor(color).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(m, 0, 1, 0);
				v.addVertex(m, down[0] + ox + wx, down[1], down[2] + oz + wz).setColor(color).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(m, 0, 1, 0);
				v.addVertex(m, up[0] + ox + wx, up[1], up[2] + oz + wz).setColor(color).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(m, 0, 1, 0);
			}
		}
	}

	// ---- weapon ----

	/** Floats beside the player while it is built, then turns into the right hand. */
	private static void splitter(PlayerModel m, PoseStack pose, PoseStack base, SubmitNodeCollector out, int light, float t) {
		PoseStack free = new PoseStack(), hand = new PoseStack();
		free.last().set(base.last());
		free.translate(0.85f, 1.05f + 0.03f * Mth.sin(t * 2), -0.35f);
		free.mulPose(Axis.YP.rotationDegrees((t - 15) * 70));
		free.mulPose(Axis.ZP.rotationDegrees(-10));
		hand.last().set(pose.last());
		m.root().translateAndRotate(hand);
		m.rightArm.translateAndRotate(hand);
		hand.scale(-1, -1, 1);
		hand.translate(0.06f, -0.60f, 0);
		hand.mulPose(Axis.XP.rotationDegrees(-90)); // points forward out of the fist
		float k = ease(t, 18.4f, 19.6f);
		Matrix4f a = free.last().pose(), b = hand.last().pose();
		Vector3f pa = a.getTranslation(new Vector3f()), pb = b.getTranslation(new Vector3f());
		Quaternionf qa = a.getNormalizedRotation(new Quaternionf()), qb = b.getNormalizedRotation(new Quaternionf());
		PoseStack p = new PoseStack();
		pa.lerp(pb, k);
		p.translate(pa.x, pa.y, pa.z);
		p.mulPose(qa.slerp(qb, k));
		float left0 = 1 - ease(t, 32.5f, 33.3f);
		p.scale(left0, left0, left0);
		float spread = 0.5f + 0.5f * Mth.sin(t * 3), open = 0.035f * ease(t, 28, BLAST);
		Model3d.get("splitter", false).submit(p, out, light, 0, (part, q) -> {
			float at;
			if (part.equals("core")) {
				float s = ease(t, 17.0f, 17.5f) * (1 + 0.12f * spread + 1.1f * ease(t, 28, BLAST)) * (t > BLAST ? 0.45f + 0.55f * (1 - ease(t, 31, 33)) : 1);
				q.scale(s, s, s);
				return;
			}
			if (part.startsWith("orbit")) {
				float s = ease(t, 17.3f + 0.2f * (part.charAt(5) - '0'), 18);
				q.mulPose(Axis.YP.rotation(t * (1.6f + 0.5f * (part.charAt(5) - '0'))));
				q.scale(s, s, s);
				return;
			}
			if (part.equals("grip")) at = 17.9f;
			else if (part.equals("fork")) at = 17.6f;
			else {
				at = 15.9f + 0.28f * (part.charAt(1) - '0') + (part.charAt(0) == 'l' ? 0.12f : 0);
				q.translate(part.charAt(0) == 'l' ? -open : open, 0, 0);
			}
			float left = 1 - ease(t, at - 1.1f, at), turn = hash(part.hashCode()) * 6.28f + left * 6;
			q.translate(Mth.cos(turn) * left * 0.8f, (hash(part.hashCode() + 3) - 0.5f) * left, Mth.sin(turn) * left * 0.8f);
			q.mulPose(Axis.YP.rotation(left * 8));
			float s = Math.min(1, (1 - left) * 3);
			q.scale(s, s, s);
		});
	}

	// ---- blocks ----

	/** Copies of nearby surface blocks. Read once at the start, never written. */
	private static final class Blocks {
		static final int MAX = 54;
		static final BlockState[] STATE = new BlockState[MAX];
		static final float[][] HOME = new float[MAX][3], NOW = new float[MAX][3]; // right, up, back in blocks from the feet
		static int count;

		static void collect() {
			var mc = Minecraft.getInstance();
			count = 0;
			int want = new int[]{18, 34, MAX}[quality()];
			Random rnd = new Random(7);
			BlockPos feet = mc.player.blockPosition();
			float a = Wear.own.yaw * Mth.DEG_TO_RAD;
			for (int tries = 0; tries < 500 && count < want; tries++) {
				double w = rnd.nextDouble() * Math.PI * 2, d = 2.2 + rnd.nextDouble() * 5.5;
				BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(feet.getX() + Mth.floor(Math.cos(w) * d), feet.getY() + 2, feet.getZ() + Mth.floor(Math.sin(w) * d));
				while (at.getY() > feet.getY() - 5 && !mc.level.getBlockState(at).isSolidRender()) at.move(0, -1, 0);
				BlockState s = mc.level.getBlockState(at);
				if (!s.isSolidRender() || s.getRenderShape() != RenderShape.MODEL) continue;
				Vec3 o = Vec3.atCenterOf(at).subtract(mc.player.position());
				HOME[count][0] = (float) (-o.x * Mth.cos(a) - o.z * Mth.sin(a));
				HOME[count][1] = (float) o.y;
				HOME[count][2] = (float) (o.x * Mth.sin(a) - o.z * Mth.cos(a));
				STATE[count++] = s;
			}
		}

		/** Path: out of the ground, onto one of three orbits, hold, thrown out by the release, drift, gone. */
		static float place(int i) {
			float start = 20 + 3.2f * hash(i + 90), up = ease(start, start + 2.2f);
			if (up <= 0) return 0;
			int ring = i % 3;
			float spin = Math.min(t, 25) - 20 - 0.5f * Mth.square(Math.max(0, Math.min(t, 25) - 24)), a = i * 2.399f + spin * (0.75f - 0.16f * ring);
			float r = 3.1f + 1.45f * ring + 0.5f * hash(i), tilt = 0.42f, turn = Mth.TWO_PI * ring / 3;
			float x = Mth.cos(a) * r, z = Mth.sin(a) * r, y = 1.7f + z * Mth.sin(tilt) * 0.75f + 0.4f * hash(i + 5);
			float zt = z * Mth.cos(tilt), rx = x * Mth.cos(turn) - zt * Mth.sin(turn), rz = x * Mth.sin(turn) + zt * Mth.cos(turn);
			if (t > BLAST) {
				float push = 1 + 2.4f * (1 - (float) Math.exp(-(t - BLAST) * 1.5f)) * (0.7f + 0.6f * hash(i + 11));
				rx *= push;
				rz *= push;
				y = 2.3f + (y - 2.3f) * push + 1.6f * ease(BLAST, 31);
			} else {
				float shiver = 0.05f * ease(27.6f, BLAST);
				rx += shiver * Mth.sin(t * 60 + i);
				y += shiver * Mth.sin(t * 67 + i * 2);
			}
			NOW[i][0] = Mth.lerp(up, HOME[i][0], rx);
			NOW[i][1] = Mth.lerp(up, HOME[i][1], Math.max(0.5f, y));
			NOW[i][2] = Mth.lerp(up, HOME[i][2], rz);
			if (filming() && t < BLAST + 0.4f) {
				float c = curve(CAMERA, 1, t) * Mth.DEG_TO_RAD, side = NOW[i][0] * Mth.cos(c) + NOW[i][2] * Mth.sin(c), ahead = NOW[i][0] * Mth.sin(c) - NOW[i][2] * Mth.cos(c);
				float room = 1.9f * ease(ahead, -0.5f, 1.2f) * up, move = Math.abs(side) < room ? (side < 0 ? -room : room) - side : 0;
				NOW[i][0] += move * Mth.cos(c);
				NOW[i][2] += move * Mth.sin(c);
			}
			return ease(start, start + 0.25f) * (1 - ease(31.6f + hash(i), 33.4f));
		}

		static void submit(PoseStack p, SubmitNodeCollector out, int light) {
			if (t < 20) return;
			int lit = LightTexture.pack(Math.max(10, LightTexture.block(light)), Math.max(4, LightTexture.sky(light)));
			for (int i = 0; i < count; i++) {
				float s = place(i) * (0.34f + 0.42f * hash(i + 40)), turn = Math.min(t, 25) - 20 + (t > BLAST ? 2.5f * (1 - (float) Math.exp(-(t - BLAST))) : 0);
				if (s <= 0) continue;
				p.pushPose();
				p.translate(NOW[i][0], NOW[i][1], NOW[i][2]);
				p.mulPose(new Quaternionf().rotationXYZ(turn * (hash(i + 1) - 0.5f) * 1.6f, turn * 0.7f, turn * (hash(i + 2) - 0.5f) * 1.6f));
				int cut = i % 4; // whole block, slab, beam or broken in two halves
				p.scale(s * (cut == 2 ? 0.45f : 1), s * (cut == 1 ? 0.5f : 1), s * (cut == 2 ? 0.45f : 1));
				float gap = cut == 3 ? 0.12f + 0.25f * ease(22, 25) : 0;
				for (int half = 0; half < (cut == 3 ? 2 : 1); half++) {
					p.pushPose();
					if (cut == 3) {
						p.translate(half == 0 ? -0.25f - gap : 0.25f + gap, 0, 0);
						p.scale(0.5f, 1, 1);
					}
					p.translate(-0.5f, -0.5f, -0.5f);
					out.submitBlock(p, STATE[i], lit, OverlayTexture.NO_OVERLAY, 0);
					p.popPose();
				}
				p.popPose();
			}
		}
	}

	// ---- light effects ----

	/** right, up, back from the feet to camera space. */
	private static Vector3f at(float r, float u, float b, Vector3f to) {
		float c = Mth.cos(yaw), s = Mth.sin(yaw);
		return to.set(ORIGIN.x - r * c + b * s, ORIGIN.y + u, ORIGIN.z - r * s - b * c);
	}

	/** Glowing line that always shows its broad side. */
	/** Line on the ground that shines: wide soft light, coloured body, white core. */
	private static void neon(Air g, Vector3f a, Vector3f b, float width, int color, float alpha) {
		if (quality() > 0) flat(g, a, b, width * 6, al(color, alpha * 0.30f), 0);
		flat(g, a, b, width * 1.5f, al(color, alpha), 1);
		flat(g, a, b, width * 0.6f, al(HOT, alpha), 1);
	}

	/** Strip that lies on the ground, so no half of it sinks into the blocks. */
	private static void flat(Air g, Vector3f a, Vector3f b, float width, int color, float core) {
		float dx = b.x - a.x, dz = b.z - a.z, l = Mth.sqrt(dx * dx + dz * dz);
		if (l < 1e-5f) return;
		float ay = a.y + land(a.x - ORIGIN.x, a.z - ORIGIN.z), by = b.y + land(b.x - ORIGIN.x, b.z - ORIGIN.z);
		float sx = -dz / l * width, sz = dx / l * width, kind = Air.RIBBON + Math.min(core, 0.98f); // a full 1 would be the next shape
		g.vertex(a.x + sx, ay, a.z + sz, 0, 1, color, kind);
		g.vertex(a.x - sx, ay, a.z - sz, 0, -1, color, kind);
		g.vertex(b.x - sx, by, b.z - sz, 1, -1, color, kind);
		g.vertex(b.x + sx, by, b.z + sz, 1, 1, color, kind);
	}

	/** Shining circle on the ground. */
	private static void circle(Air g, float r, float width, int color, float alpha) {
		int n = quality() == 0 ? 40 : 88;
		for (int k = 0; k <= n; k++) {
			float a = Mth.TWO_PI * k / n;
			at(Mth.cos(a) * r, 0.05f, Mth.sin(a) * r, Q);
			if (k > 0) neon(g, P, Q, width, color, alpha);
			P.set(Q);
		}
	}

	private static void line(Air g, Vector3f a, Vector3f b, float width, int from, int to, float core) {
		S.set(b).sub(a).cross((a.x + b.x) / 2, (a.y + b.y) / 2, (a.z + b.z) / 2);
		float l = S.length();
		if (l < 1e-5f) return;
		S.mul(width / l);
		float kind = Air.RIBBON + core;
		g.vertex(a.x + S.x, a.y + S.y, a.z + S.z, 0, 1, from, kind);
		g.vertex(a.x - S.x, a.y - S.y, a.z - S.z, 0, -1, from, kind);
		g.vertex(b.x - S.x, b.y - S.y, b.z - S.z, 1, -1, to, kind);
		g.vertex(b.x + S.x, b.y + S.y, b.z + S.z, 1, 1, to, kind);
	}

	/** Electron with a tail on a tilted orbit. sweep in radians, TWO_PI closes the ring. */
	private static void orbit(Air g, float r, float up, float tilt, float turn, float head, float sweep, float width, int color, float alpha) {
		int n = quality() == 0 ? 20 : 44;
		for (int i = 0; i <= n; i++) {
			float a = head - sweep * i / n, x = Mth.cos(a) * r, z = Mth.sin(a) * r, y = z * Mth.sin(tilt), zt = z * Mth.cos(tilt);
			at(x * Mth.cos(turn) - zt * Mth.sin(turn), up + y, x * Mth.sin(turn) + zt * Mth.cos(turn), Q);
			if (i > 0) line(g, P, Q, width, al(color, alpha * (1 - (i - 1f) / n * 0.85f)), al(color, alpha * (1 - (float) i / n * 0.85f)), 0.6f);
			else g.billboard(Q.x, Q.y, Q.z, width * 5, 0, al(HOT, alpha), Air.DOT + 0.9f);
			P.set(Q);
		}
	}

	private static void bolt(Air g, Vector3f a, Vector3f b, int seed, float alpha) {
		Vector3f from = new Vector3f(a), to = new Vector3f();
		int n = 7, beat = (int) (t * 16);
		float wild = a.distance(b) * 0.09f;
		for (int i = 1; i <= n; i++) {
			to.set(a).lerp(b, i / (float) n);
			if (i < n) to.add((hash(seed + i * 3 + beat) - 0.5f) * wild * 2, (hash(seed + i * 5 + beat) - 0.5f) * wild * 2, (hash(seed + i * 7 + beat) - 0.5f) * wild * 2);
			line(g, from, to, 0.035f, al(CYAN, alpha), al(ULTRA, alpha), 0.9f);
			from.set(to);
		}
	}

	public static void effects(Air normal, Air glow, float partial) {
		var mc = Minecraft.getInstance();
		if (!active() || mc.player == null) return;
		locate(partial);
		float lift = curve(BODY, 10, t), mid = 1.05f + lift, after = t - BLAST, calm = 1 - ease(25, 25.7f), out = 1 - ease(31, 33.4f);
		int q = quality();

		// three orbits close around the player, one electron after the other
		for (int i = 0; i < 3; i++) {
			float in = ease(0.8f + i * 1.3f, 2.2f + i * 1.3f), sweep = Mth.lerp(ease(4 + i * 0.6f, 6.5f + i * 0.4f), 1.1f, Mth.TWO_PI), r = 1.25f + 0.35f * ease(20, 23) + (t > BLAST ? 9 * (1 - (float) Math.exp(-after * 2)) : 0);
			float speed = 2.4f + 0.5f * i, a = Math.min(t, 25.5f) * speed;
			orbit(glow, r, mid, 1.08f, Mth.TWO_PI * i / 3, a, sweep, 0.022f + 0.02f * ease(28, BLAST), i == 0 ? CYAN : ULTRA, in * (0.35f + 0.65f * calm + ease(28, BLAST)) * (t > BLAST ? (float) Math.exp(-after * 1.8f) : 1));
		}

		// light from above, the only one while the world is dark
		float beam = ease(4.5f, 7) * (1 - ease(19, 21)) * 0.30f;
		if (beam > 0) line(glow, at(0, 0, 0, P), at(0, 9, 0, Q), 1.1f, al(ULTRA, beam), al(ULTRA, 0), 0);

		// locking pulse of the finished suit
		float done = t - 14.7f;
		if (done > 0 && done < 1.4f) for (int i = 0; i < 2; i++) wave(glow, mid, 0.4f + (4 + 2 * i) * Anim(done / 1.4f), 0.35f * i, 0, i == 0 ? CYAN : ULTRA, 1 - done / 1.4f, 0.16f);

		// swirl in which the weapon is built
		float swirl = ease(15, 16) * (1 - ease(18, 18.8f));
		if (swirl > 0) for (int i = 0; i < 4; i++) {
			for (int k = 0; k <= 16; k++) {
				float f = k / 16f, a = -t * 5 + i * Mth.HALF_PI + f * 4, r = 0.75f * f;
				at(0.85f + Mth.cos(a) * r, 0.6f + 1.9f * f, -0.35f + Mth.sin(a) * r, Q);
				if (k > 0) line(glow, P, Q, 0.05f * f, al(ULTRA, swirl * 0.7f * (1 - f)), al(CYAN, swirl * 0.7f * (1 - f)), 0.3f);
				P.set(Q);
			}
		}

		// atom drawn into the ground, with cracks between the orbits
		float mark = ease(19.6f, 22) * out;
		if (mark > 0) {
			float size = 5.2f * ease(19.6f, 22.4f), heat = 0.88f + 0.12f * Mth.sin(t * 3.2f) * (1 - ease(27, 28));
			// pool of light on the ground under the emblem
			at(0, 0.03f, 0, P);
			float pool = size * 1.7f;
			g(glow, P, pool, al(ULTRA, mark * (0.38f + 0.35f * ease(28, BLAST))));
			g(glow, P, pool * 0.45f, al(CYAN, mark * 0.40f));
			circle(glow, size * 1.06f, 0.06f, CYAN, mark * heat);
			circle(glow, size * 0.30f, 0.05f, HOT, mark * heat);
			for (int i = 0; i < 3; i++) { // electrons run on the drawn orbits
				float turn = Mth.TWO_PI * i / 3 + Mth.HALF_PI, a = t * (1.5f + 0.2f * i) + i * 2, x = Mth.cos(a) * size, z = Mth.sin(a) * size * 0.40f;
				at(x * Mth.cos(turn) - z * Mth.sin(turn), 0.12f, x * Mth.sin(turn) + z * Mth.cos(turn), Q);
				glow.billboard(Q.x, Q.y, Q.z, 0.55f, 0, al(CYAN, mark), Air.DOT + 0.9f);
			}
			for (int i = 0; i < 3; i++) {
				float turn = Mth.TWO_PI * i / 3 + Mth.HALF_PI;
				for (int k = 0; k <= 48; k++) {
					float a = Mth.TWO_PI * k / 48, x = Mth.cos(a) * size, z = Mth.sin(a) * size * 0.40f;
					at(x * Mth.cos(turn) - z * Mth.sin(turn), 0.04f, x * Mth.sin(turn) + z * Mth.cos(turn), Q);
					if (k > 0) neon(glow, P, Q, 0.085f, ULTRA, mark * heat);
					P.set(Q);
				}
			}
			for (int i = 0; i < 9; i++) {
				float a = i * 0.698f + 0.2f;
				at(0, 0.03f, 0, P);
				for (int k = 1; k <= 6; k++) {
					float r = size * 1.25f * k / 6 * ease(20 + 0.2f * k, 21 + 0.2f * k), w = a + (hash(i * 9 + k) - 0.5f) * 0.5f;
					at(Mth.cos(w) * r, 0.03f, Mth.sin(w) * r, Q);
					neon(glow, P, Q, 0.06f * (1.2f - k / 6f), CYAN, mark * heat * (1.1f - k / 6f));
					P.set(Q);
				}
			}
		}

		// lightning jumps between neighbouring blocks
		if (q > 0 && t > 22 && t < BLAST) for (int i = 0; i + 3 < Blocks.count; i += 4) {
			int slot = (int) (t * 5) + i;
			if (hash(slot) < 0.62f + 0.38f * (1 - calm)) continue;
			float[] a = Blocks.NOW[i], b = Blocks.NOW[i + 3];
			bolt(glow, new Vector3f(at(a[0], a[1], a[2], P)), new Vector3f(at(b[0], b[1], b[2], Q)), i, 0.8f);
		}

		pressure(glow, q);
		cage(glow, mid, q);
		energy(glow, mid, q);
		motes(glow, mid, q);
		title(normal, glow);
		if (after > 0) release(normal, glow, mid, after, real - BOOM);
		if (flight() > 0) {
			cloud(normal, q);
			colossus(glow);
		}
		embers(glow);
		eyes(glow, lift);
		if (quality() > 0) {
			closeUp(normal, glow, mid);
			horizon(glow);
		}
	}

	/** One crack in the ground that runs outwards and forks. from and to in blocks, heat 0..1 = violet to white. */
	private static void crack(Air g, int seed, float a, float to, float heat, float alpha) {
		int hue = heat > 0.66f ? HOT : heat > 0.33f ? CYAN : ULTRA;
		float w = a, fork = 0;
		at(0.18f * Mth.cos(a), 0.025f, 0.18f * Mth.sin(a), P);
		for (int k = 1; k <= 9; k++) {
			float r = 0.18f + (to - 0.18f) * k / 9f, thin = 0.05f * (1.15f - k / 9f), on = alpha * (1.1f - k / 9f);
			w += (hash(seed * 31 + k) - 0.5f) * 0.42f;
			at(Mth.cos(w) * r, 0.025f, Mth.sin(w) * r, Q);
			neon(g, P, Q, thin, hue, on);
			if (k > 2 && hash(seed * 17 + k) > 0.6f) { // side arm
				fork = w + (hash(seed * 13 + k) > 0.5f ? 0.5f : -0.5f);
				at(Mth.cos(fork) * r * 1.22f, 0.025f, Mth.sin(fork) * r * 1.22f, S);
				neon(g, Q, S, thin * 0.6f, hue, on * 0.7f);
			}
			P.set(Q);
		}
	}

	/** Phase one: the ground gives way under the first steps of the power, in beats that come faster and faster. At the end the same cracks cool down. */
	private static void pressure(Air g, int q) {
		float in = ease(1.2f, 4) * (1 - ease(19, 20.5f)), cool = ease(post, 48.4f, 49.4f) * (1 - ease(post, 51, 53.9f));
		if (in <= 0 && cool <= 0) return;
		float beat = 0;
		if (in > 0) for (int i = 0; i < 13; i++) { // 1.4 seconds apart at first, half a second at the end
			float from = 1.2f + 14 * (1 - (float) Math.pow(1 - i / 13f, 1.6)), s = t - from;
			if (s < 0 || s > 1.6f) continue;
			beat = Math.max(beat, (float) Math.exp(-s * 5));
			wave(g, 0.05f, 0.3f + (2.2f + 0.3f * i) * Anim(s / 1.6f), 0, 0, i % 2 == 0 ? CYAN : ULTRA, 0.75f * in * (1 - s / 1.6f), 0.07f);
		}
		int n = q == 0 ? 7 : 13;
		float far = 0.6f + 3.2f * ease(1.5f, 14);
		for (int i = 0; i < n; i++) {
			float a = i * Mth.TWO_PI / n + 0.5f * hash(i + 1200);
			if (in > 0) crack(g, i + 40, a, far * (0.6f + 0.6f * hash(i + 1210)), 0.36f + 0.5f * beat, in * (0.30f + 0.70f * beat));
			if (cool > 0) crack(g, i + 40, a, 5.5f * (0.6f + 0.6f * hash(i + 1210)), 0.9f - ease(post, 48.6f, 52), cool * (0.6f + 0.4f * Mth.sin(post * 2 + i)));
		}
		at(0, 0.03f, 0, P);
		g(g, P, 1.2f + far, al(CYAN, in * (0.10f + 0.30f * beat)));
	}

	/** Phase two: a containment shell of light plates closes around the player from the ground up. It holds, flickers and is torn into the core. */
	private static void cage(Air g, float mid, int q) {
		if (t < 21.4f || t > BLAST) return;
		float load = ease(27.7f, BLAST), quiet = ease(25, 25.8f) * (1 - load), scan = Mth.frac(t * 0.42f) * 2.6f - 1.3f;
		int n = new int[]{44, 84, 140}[q];
		float big = 3.6f * (1 - 0.93f * load * load), h = big * 1.72f / Mth.sqrt(n);
		for (int i = 0; i < n; i++) {
			float y = 1 - 2 * (i + 0.5f) / n, r = Mth.sqrt(1 - y * y), a = i * 2.39996f + t * 0.06f + 5 * load * load;
			if (mid + y * big < 0.05f) continue; // below the ground
			float from = 21.4f + 2.6f * (y + 0.45f) / 1.45f, in = ease(t, from, from + 0.45f), hit = (float) Math.exp(-Math.abs(t - from - 0.35f) * 6);
			if (in <= 0) continue;
			float sweep = (float) Math.exp(-(y - scan) * (y - scan) * 26), spark = hash((int) (t * 12) * 3 + i * 7) > 0.955f - 0.12f * load ? 1 : 0;
			float on = in * (0.13f + 0.55f * sweep * (1 - quiet) + 0.8f * hit + 0.7f * spark * (1 - quiet) + 0.8f * load), size = h * (0.35f + 0.65f * in) * (1 - 0.25f * load);
			float cx = Mth.cos(a) * r, cz = Mth.sin(a) * r, ux = -Mth.sin(a), uz = Mth.cos(a), vy = r, vx = -cx * y / Math.max(0.05f, r), vz = -cz * y / Math.max(0.05f, r); // two directions in the plate
			int c = i % 5 == 0 ? ULTRA : CYAN;
			for (int k = 0; k <= 6; k++) {
				float w = k * Mth.PI / 3, e = Mth.cos(w) * size, f = Mth.sin(w) * size;
				at(cx * big + ux * e + vx * f, mid + y * big + vy * f, cz * big + uz * e + vz * f, Q);
				if (k > 0) line(g, P, Q, 0.010f + 0.012f * hit, al(c, on), al(c, on), 0.55f);
				P.set(Q);
			}
			if (on < 0.3f || q == 0) continue; // lit plates have a soft face
			at(cx * big, mid + y * big, cz * big, P);
			at(cx * big + ux * size, mid + y * big, cz * big + uz * size, Q).sub(P);
			float ax = Q.x, ay = Q.y, az = Q.z;
			at(cx * big + vx * size, mid + y * big + vy * size, cz * big + vz * size, Q).sub(P);
			g.sprite(P.x, P.y, P.z, ax, ay, az, Q.x, Q.y, Q.z, al(c, 0.30f * (on - 0.3f)), Air.DOT);
		}
	}

	private static final float[] PUFF = new float[640 * 5];
	private static final long[] ORDER = new long[640];

	/** Phase three seen from the sky: a cloud with a rolling cap grows out of the column. The puffs are lit from inside and drawn from back to front. */
	private static void cloud(Air normal, int q) {
		float w = flight() * (1 - ease(post, 43.2f, 45.4f)), s = post - 36.4f, grow = 1 - (float) Math.exp(-s * 0.34f), high = 18 + 40 * grow, wide = 6 + 22 * grow, thick = 5 + 10 * grow, hot = (float) Math.exp(-Math.max(0, s - 1) * 0.20f);
		int n = new int[]{130, 340, 640}[q], m = 0;
		for (int i = 0; i < n; i++) {
			float h0 = hash(i + 1300), h1 = hash(i + 1301), h2 = hash(i + 1302), a = i * 2.39996f, x, y, r, inner, size;
			if (i % 8 < 5) { // cap: rises in the middle, rolls over the edge and is drawn in below
				float b = h0 * Mth.TWO_PI - s * 0.9f, tube = thick * (0.45f + 0.55f * h1);
				r = wide + Mth.cos(b) * tube;
				y = high + Mth.sin(b) * tube * 0.72f;
				inner = (0.5f - 0.5f * Mth.cos(b)) * (0.75f - 0.35f * Mth.sin(b)) + 0.25f * (1 - h1);
				size = thick * (0.42f + 0.35f * h2);
			} else if (i % 8 < 7) { // stem
				float f = Mth.frac(h0 + s * 0.07f);
				y = f * high;
				r = (2.6f + 3.4f * h1) * (1 + 2.2f * (float) Math.pow(1 - f, 4)) * (0.7f + 0.5f * grow);
				a += s * 0.5f + f * 3;
				inner = 0.55f + 0.35f * f;
				size = 3 + 2.6f * h2;
			} else { // dust that runs out over the land
				r = 8 + (16 + 26 * h1) * (1 - (float) Math.exp(-s * 0.5f));
				y = 1.5f + 5 * h0 * grow;
				inner = 0.22f * hot;
				size = 9 + 6 * h2;
			}
			at(Mth.cos(a) * r, y, Mth.sin(a) * r, P);
			float light = Mth.clamp(inner * (0.35f + 1.1f * hot) + 0.10f * hash(i + (int) (post * 9) * 5) * hot, 0, 1);
			int o = m * 5;
			PUFF[o] = P.x;
			PUFF[o + 1] = P.y;
			PUFF[o + 2] = P.z;
			PUFF[o + 3] = size;
			PUFF[o + 4] = light;
			ORDER[m] = (long) (P.lengthSquared() * 16) << 12 | m++;
		}
		java.util.Arrays.sort(ORDER, 0, m);
		for (int k = m - 1; k >= 0; k--) {
			int o = (int) (ORDER[k] & 4095) * 5;
			float light = PUFF[o + 4];
			int c = light < 0.5f ? Theme.mix(0xFF0C0A1E, 0xFF5A3CE0, light * 2) : Theme.mix(0xFF5A3CE0, 0xFFE9DDFF, light * 2 - 1);
			normal.billboard(PUFF[o], PUFF[o + 1], PUFF[o + 2], PUFF[o + 3], o * 0.7f, Theme.alpha(c, 0.55f * w), Air.DOT);
		}
	}

	/** Small things for the near shots: dust hanging in the air, breath in the cold, sparks that crawl over the armour. */
	private static void closeUp(Air normal, Air glow, float mid) {
		float near = ease(real, 0.5f, 3) * (1 - ease(real, SWISH, BLACK)), still = ease(25, 26);
		if (near <= 0) return;
		int n = quality() == 1 ? 60 : 150;
		for (int i = 0; i < n; i++) { // dust turns slowly and stops with everything else
			float w = Math.min(t, 25.5f) * (0.05f + 0.08f * hash(i + 900)) + i * 2.399f, r = 0.55f + 1.9f * hash(i + 901), u = 0.2f + 2.4f * Mth.frac(hash(i + 902) + Math.min(t, 25.5f) * 0.012f);
			at(Mth.cos(w) * r, u, Mth.sin(w) * r, P);
			float glint = (float) Math.pow(0.5f + 0.5f * Mth.sin(real * (0.8f + hash(i + 903)) + i), 6);
			glow.billboard(P.x, P.y, P.z, 0.006f + 0.008f * hash(i + 904), 0, al(i % 4 == 0 ? CYAN : HOT, near * (0.10f + 0.75f * glint)), Air.DOT + 0.8f);
		}
		for (int k = 0; k < FROM.length; k++) { // one cloud of breath with every word
			float s = real - FROM[k] - 0.1f;
			if (s <= 0 || s > 1.9f) continue;
			for (int i = 0; i < 7; i++) {
				float far = (0.10f + 0.42f * (1 - (float) Math.exp(-s * 1.6f))) * (0.6f + 0.6f * hash(i + 910 + k * 9));
				at((hash(i + 911 + k * 9) - 0.5f) * 0.30f * s, mid + 0.42f + 0.05f * s + 0.05f * hash(i + 912), -0.27f - far, P);
				normal.billboard(P.x, P.y, P.z, 0.05f + 0.10f * s, 0, al(0xAEB6E8, 0.13f * still * Math.min(1, s * 5) * (1 - s / 1.9f)), Air.DOT);
			}
		}
		if (t > 15) for (int i = 0; i < 10; i++) { // hair-thin sparks run over chest and shoulders
			int slot = (int) (real * 7) + i * 17;
			if (hash(slot) < 0.72f) continue;
			float x = (hash(slot + 1) - 0.5f) * 0.9f, y = mid - 0.25f + 0.5f * hash(slot + 2), z = -0.20f;
			at(x, y, z, P);
			for (int k = 1; k <= 5; k++) {
				at(x + (hash(slot + k * 3) - 0.5f) * 0.035f * k, y + (hash(slot + k * 3 + 1) - 0.5f) * 0.035f * k, z - 0.02f * hash(slot + k), Q);
				line(glow, P, Q, 0.004f, al(HOT, near), al(CYAN, near), 0.9f);
				P.set(Q);
			}
		}
	}

	/** The edge of the map answers: far columns light up one after the other when the front reaches them. */
	private static void horizon(Air g) {
		float w = flight() * (1 - ease(post, 44.5f, 45.6f));
		if (w <= 0) return;
		for (int i = 0; i < 14; i++) {
			float a = i * Mth.TWO_PI / 14 + 0.3f * hash(i + 950), r = 50 + 75 * hash(i + 951), hit = post - 36.5f - (float) Math.pow((r - 2) / FRONT, 1 / 1.35);
			if (hit <= 0) continue;
			float up = Anim(Math.min(1, hit / 0.6f)), on = w * (0.55f + 0.45f * (float) Math.exp(-hit * 1.5f));
			at(Mth.cos(a) * r, -4, Mth.sin(a) * r, P);
			at(Mth.cos(a) * r, -4 + 130 * up, Mth.sin(a) * r, Q);
			line(g, P, Q, 2.6f, al(ULTRA, 0.40f * on), al(ULTRA, 0), 0);
			line(g, P, Q, 0.6f, al(HOT, on), al(CYAN, 0), 0.9f);
			g.billboard(P.x, P.y + 5, P.z, 9 * (float) Math.exp(-hit * 1.2f) + 2.5f, 0, al(i % 2 == 0 ? CYAN : ULTRA, on), Air.DOT + 0.3f);
			for (int k = 0; k < 6; k++) { // stones torn off the ground beside each column
				float f = Math.min(1, hit * (0.12f + 0.1f * hash(i * 6 + k + 960))), b = hash(i * 6 + k + 961) * Mth.TWO_PI + hit * 0.4f;
				at(Mth.cos(a) * r + Mth.cos(b) * 6, 34 * f, Mth.sin(a) * r + Mth.sin(b) * 6, P);
				g.billboard(P.x, P.y, P.z, 0.5f, b, al(ULTRA, on * (1 - f)), Air.CRYSTAL);
			}
		}
	}

	/** Seen from the sky: a column as high as the world, rings climbing it, lightning in the cloud it tears open. */
	private static void colossus(Air g) {
		float w = flight(), s = post - 36.4f, beat = 1 + 2.4f * (float) Math.exp(-s * 0.7f) + 0.12f * Mth.sin(post * 9) + 0.08f * Mth.sin(post * 23);
		at(0, -1, 0, P);
		at(0, 280, 0, Q);
		line(g, P, Q, 11 * w * beat, al(ULTRA, 0.42f * w), al(ULTRA, 0.42f * w), 0);
		line(g, P, Q, 4.2f * w * beat, al(CYAN, 0.55f * w), al(ULTRA, 0.7f * w), 0.3f);
		line(g, P, Q, 1.7f * w, al(HOT, w), al(HOT, w), 0.95f);
		for (int i = 0; i < 9; i++) {
			float f = Mth.frac(i / 9f + s * 0.09f), r = 7 + 26 * f * f;
			wave(g, 2 + 120 * f, r, 0.12f * Mth.sin(i * 2.1f), i + s * 0.4f, i % 3 == 0 ? HOT : i % 2 == 0 ? CYAN : ULTRA, w * 0.8f * (1 - f) * Math.min(1, f * 8), 0.05f);
		}
		int n = new int[]{60, 180, 420}[quality()];
		for (int i = 0; i < n; i++) { // splinters of light spiral up around it
			float f = Mth.frac(hash(i + 700) + s * (0.05f + 0.07f * hash(i + 701))), a = i * 2.399f + s * (0.5f + hash(i + 702)) + f * 5, r = 5 + 24 * hash(i + 703) * (1 - 0.5f * f);
			at(Mth.cos(a) * r, 95 * f, Mth.sin(a) * r, P);
			at(Mth.cos(a - 0.07f) * r, 95 * f - 1.6f, Mth.sin(a - 0.07f) * r, Q);
			line(g, P, Q, 0.14f + 0.16f * hash(i + 704), al(i % 3 == 0 ? CYAN : i % 7 == 0 ? HOT : ULTRA, w * (1 - f)), al(ULTRA, 0), 0.8f);
		}
		if (quality() > 0) for (int i = 0; i < 7; i++) { // lightning runs from the column into the land
			int slot = (int) (post * 6) + i * 31;
			if (hash(slot) < 0.55f) continue;
			float a = hash(slot + 1) * Mth.TWO_PI, r = 20 + 45 * hash(slot + 2);
			Vector3f from = new Vector3f(at(0, 25 + 60 * hash(slot + 3), 0, P)), to = new Vector3f(at(Mth.cos(a) * r, 0, Mth.sin(a) * r, Q)), last = new Vector3f(from);
			for (int k = 1; k <= 12; k++) {
				float f = k / 12f, loose = 5 * (1 - f) + 0.6f;
				Vector3f next = new Vector3f(from).lerp(to, f).add((hash(slot + k * 7) - 0.5f) * loose, (hash(slot + k * 7 + 1) - 0.5f) * loose, (hash(slot + k * 7 + 2) - 0.5f) * loose);
				line(g, last, next, 0.9f, al(ULTRA, 0.35f * w), al(ULTRA, 0.35f * w), 0);
				line(g, last, next, 0.22f, al(HOT, w), al(HOT, w), 0.95f);
				last = next;
			}
		}
	}

	/** What is left comes down as slow glowing snow. */
	private static void embers(Air g) {
		float a = ease(post, 48.2f, 49.2f) * (1 - ease(post, 52.6f, 53.8f));
		if (a <= 0) return;
		int n = new int[]{40, 110, 220}[quality()];
		for (int i = 0; i < n; i++) {
			float r = 1.2f + 11 * hash(i + 800), w = i * 2.399f + 0.15f * post, f = Mth.frac(hash(i + 801) - post * (0.07f + 0.05f * hash(i + 802)));
			at(Mth.cos(w) * r + 0.3f * Mth.sin(post + i), 7 * f, Mth.sin(w) * r, P);
			g.billboard(P.x, P.y, P.z, 0.05f + 0.07f * hash(i + 803), 0, al(i % 3 == 0 ? CYAN : i % 5 == 0 ? HOT : ULTRA, a * (0.55f + 0.45f * Mth.sin(post * 3 + i)) * Math.min(1, f * 6)), Air.DOT + 0.7f);
		}
	}

	/** The eyes catch fire right before the whisper. */
	private static net.minecraft.resources.Identifier seen;
	private static Eyes eyes = Eyes.USUAL;

	/** The eyes of the skin the player wears right now. */
	private static Eyes look() {
		Minecraft mc = Minecraft.getInstance();
		var id = mc.player.getSkin().body().texturePath();
		if (id.equals(seen)) return eyes;
		seen = id;
		eyes = Eyes.USUAL;
		if (mc.getTextureManager().getTexture(id) instanceof net.minecraft.client.renderer.texture.DynamicTexture d && d.getPixels() != null) read(d.getPixels()::getPixel);
		else try (var in = mc.getResourceManager().open(id); var img = com.mojang.blaze3d.platform.NativeImage.read(in)) {
			read(img::getPixel);
		} catch (java.io.IOException e) {
			// not loaded yet: usual place
		}
		return eyes;
	}

	private static void read(java.util.function.IntBinaryOperator pixel) {
		eyes = Eyes.find(pixel);
	}

	private static void eyes(Air g, float lift) {
		float a = ease(real, 31.4f, 32.2f) * (real < BLACK ? 1 : 0);
		if (a <= 0) return;
		Eyes e = look();
		float px = 0.9375f / 16, pitch = curve(BODY, 7, t), turn = curve(BODY, 8, t);
		float up = (7.72f - e.row() - e.tall() / 2f) * px, wide = (e.to() - e.from()) * px, high = e.tall() * px;
		for (int side = -1; side <= 1; side += 2) {
			face(side * e.from() * px, up, lift, pitch, turn, P);
			face(side * e.to() * px, up, lift, pitch, turn, Q);
			line(g, P, Q, high * 0.62f, al(ULTRA, a), al(ULTRA, a), 0.3f); // fills exactly the pixels of the eye
			line(g, P, Q, high * 0.48f, al(HOT, a), al(HOT, a), 0.95f);
			face(side * (e.from() + e.to()) / 2f * px, up, lift, pitch, turn, P);
			g.billboard(P.x, P.y, P.z, (0.6f + 0.35f * a) * (wide + high) / 2, 0, al(ULTRA, 0.7f * a), Air.DOT + 0.1f);
			face(side * (e.to() * px + 0.34f * a), up + 0.012f, lift, pitch, turn, Q);
			line(g, P, Q, 0.012f, al(CYAN, a), al(ULTRA, 0), 0.7f);
		}
	}

	/** Point on the front of the head, right and up from the neck, moved with the head. */
	private static void face(float x, float y, float lift, float pitch, float turn, Vector3f to) {
		to.set(x, y, -0.268f).rotateX(-pitch).rotateY(-turn);
		at(to.x, 1.406f + lift + to.y, to.z, to);
	}

	/** Threads out of the ground, reactor dial, light through the cracks, plasma in the core and the implosion. */
	private static void energy(Air g, float mid, int q) {
		float calm = 1 - ease(25, 25.6f), load = ease(27.7f, BLAST) * (t < BLAST ? 1 : 0), loop = (t * 0.11f) % 1 * 0.98f;
		int threads = new int[]{8, 20, 38}[q];
		float rise = ease(6.5f, 9) * (1 - ease(15.2f, 17)) + 0.8f * ease(20, 22) * calm + load;
		if (rise > 0.01f) for (int i = 0; i < threads; i++) {
			float a = i * 2.399f, r = 1.5f + 1.9f * hash(i + 3), life = (t * (0.35f + 0.35f * hash(i)) + hash(i + 8)) % 1, from = -0.6f + 3.6f * life;
			for (int k = 0; k <= 12; k++) {
				float f = k / 12f, u = from + 1.3f * f, w = a + u * 0.30f + 0.07f * Mth.floor(u * 2.5f + hash(i) * 3), rr = r * (1 - 0.6f * load) * (1 + 0.15f * Mth.sin(u * 3 + t));
				at(Mth.cos(w) * rr, Math.max(0.02f, u), Mth.sin(w) * rr, Q);
				if (k > 0 && u > 0 && Q.length() > 1.3f) line(g, P, Q, 0.012f + 0.010f * hash(i + 5), al(i % 3 == 0 ? CYAN : ULTRA, rise * Mth.sin(f * Mth.PI) * Mth.sin(life * Mth.PI)), al(i % 3 == 0 ? CYAN : ULTRA, rise * Mth.sin(Math.min(1, f + 0.08f) * Mth.PI) * Mth.sin(life * Mth.PI)), 0.75f);
				P.set(Q);
			}
		}
		float dial = ease(20.4f, 22) * (1 - ease(30.6f, 32.4f));
		if (dial > 0) { // scale of an instrument, fills up until the release
			int marks = q == 0 ? 48 : 96;
			float full = Math.max(ease(21, 25) * 0.7f, 0.7f * ease(21, 25) + 0.3f * ease(27.6f, BLAST - 0.2f));
			for (int i = 0; i < marks; i++) {
				float a = Mth.TWO_PI * i / marks + t * 0.05f, f = i / (float) marks, long1 = i % 8 == 0 ? 0.75f : 0.32f;
				boolean lit = f < full;
				at(Mth.cos(a) * 7.0f, 0.05f, Mth.sin(a) * 7.0f, P);
				at(Mth.cos(a) * (7.0f + long1), 0.05f, Mth.sin(a) * (7.0f + long1), Q);
				neon(g, P, Q, 0.055f, lit ? CYAN : ULTRA, dial * (lit ? 1 : 0.45f));
			}
			circle(g, 6.85f, 0.07f, ULTRA, dial);
			circle(g, 8.0f, 0.06f, ULTRA, dial * 0.9f);
		}
		float spears = 0.7f * ease(22.6f, 24.4f) * calm + load;
		if (spears > 0) for (int i = 0; i < new int[]{8, 16, 30}[q]; i++) { // light through the cracks
			float a = i * 2.399f, r = 1.6f + 4.2f * hash(i + 60), h = (2 + 5 * hash(i + 61)) * spears * (0.8f + 0.2f * Mth.sin(t * 9 + i));
			at(Mth.cos(a) * r, 0, Mth.sin(a) * r, P);
			at(Mth.cos(a) * r * 1.12f, h, Mth.sin(a) * r * 1.12f, Q);
			line(g, P, Q, 0.05f + 0.09f * hash(i + 62), al(i % 4 == 0 ? CYAN : ULTRA, 0.8f * spears), al(ULTRA, 0), 0.7f);
		}
		if (load > 0) { // everything is pulled into the core
			for (int i = 0; i < 5; i++) {
				float f = (t * 1.6f + i / 5f) % 1;
				wave(g, mid, 6.5f * (1 - f) * (1 - f) + 0.2f, 1.08f * (i % 3 == 0 ? 0 : 1), Mth.TWO_PI * i / 3, i % 2 == 0 ? CYAN : ULTRA, load * f * 0.9f, 0.05f);
			}
			for (int i = 0; i < Blocks.count; i += 3) {
				float[] b = Blocks.NOW[i];
				bolt(g, new Vector3f(at(b[0], b[1], b[2], P)), new Vector3f(at(0, mid, 0, Q)), i, 0.75f * load);
			}
		}
		float core = 0.35f * ease(14.6f, 15) * (1 - ease(15, 16.4f)) + 0.8f * load + (t > BLAST ? 1.1f * (float) Math.exp(-(t - BLAST) * 1.1f) : 0);
		if (core > 0.01f) {
			at(0, mid + 0.15f, -0.45f, P); // in front of the chest lens while it charges, around the body afterwards
			if (t > BLAST) at(0, mid, 0, P);
			g.billboard(P.x, P.y, P.z, 1.5f * core + 0.1f, t * 0.4f, al(ULTRA, Math.min(1, core * 1.4f)), Air.PLASMA + loop);
			g.billboard(P.x, P.y, P.z, 0.9f * core + 0.05f, -t * 0.7f, al(CYAN, Math.min(1, core)), Air.PLASMA + (loop + 0.37f) % 0.98f);
		}
		if (t > 14.7f && t < 33) { // breath of the reactor ring behind the shoulders
			at(0, mid + 0.35f, 0.42f, P);
			g.billboard(P.x, P.y, P.z, 1.1f + 0.9f * power(), 0, al(ULTRA, (0.16f + 0.35f * power()) * ease(14.7f, 16) * (1 - ease(32, 33))), Air.DOT);
		}
	}

	private static float Anim(float x) {
		return dev.fgf.ui.Anim.outCubic(x);
	}

	private static void wave(Air g, float up, float r, float tilt, float turn, int color, float alpha, float thin) {
		at(0, up, 0, P);
		at(r * Mth.cos(turn), up, r * Mth.sin(turn), Q).sub(P);
		float ax = Q.x, ay = Q.y, az = Q.z;
		at(-r * Mth.sin(turn) * Mth.cos(tilt), up + r * Mth.sin(tilt), r * Mth.cos(turn) * Mth.cos(tilt), Q).sub(P);
		g.sprite(P.x, P.y, P.z, ax, ay, az, Q.x, Q.y, Q.z, al(color, alpha), Air.RING + thin);
	}

	/** Soft light lying flat on the ground. */
	private static void g(Air g, Vector3f p, float r, int color) {
		g.sprite(p.x, p.y, p.z, r, 0, 0, 0, 0, r, color, Air.DOT);
	}

	private static void motes(Air glow, float mid, int q) {
		int n = (int) (new int[]{40, 120, 260}[q] * module.density.f() / 100);
		float in = ease(2, 6) * (1 - ease(32, 33.8f)), frozen = Math.min(t, 25.4f) + Math.max(0, t - BLAST), pull = ease(27.8f, BLAST) * (t < BLAST ? 1 : 0);
		for (int i = 0; i < n; i++) {
			float life = (frozen * (0.10f + 0.10f * hash(i)) + hash(i + 700)) % 1, a = hash(i + 300) * Mth.TWO_PI + frozen * 0.3f, r = (1 + 7 * hash(i + 500)) * (1 - 0.90f * pull);
			if (t > BLAST) r += 10 * (1 - (float) Math.exp(-(t - BLAST) * 1.6f)) * hash(i + 900);
			at(Mth.cos(a) * r, Mth.lerp(pull, 5 * life, mid + 0.9f * (hash(i + 77) - 0.5f)), Mth.sin(a) * r, P);
			glow.billboard(P.x, P.y, P.z, 0.03f + 0.05f * hash(i + 60), 0, al(i % 3 == 0 ? CYAN : ULTRA, in * Mth.sin(life * Mth.PI)), Air.DOT + 0.7f);
		}
	}

	/** One word of the spoken line in the world. right and up from the feet, back = behind the player. */
	private static void word(Air normal, Air glow, String text, float right, float up, float back, float size, float a, float depth) {
		if (a <= 0.01f) return;
		SdfFont f = SdfFont.WIDE;
		float all = 0, c = Mth.cos(yaw), s = Mth.sin(yaw);
		for (int i = 0; i < text.length(); i++) all += advance(f, text.charAt(i)) + 0.04f;
		float x = -all / 2;
		for (int i = 0; i < text.length(); i++) {
			float w = advance(f, text.charAt(i));
			at(right - (x + w / 2) * size, up + 0.03f * Mth.sin(t * 2 + i), back, P);
			Matrix4f m = new Matrix4f(c, 0, s, 0, 0, 1, 0, 0, -s, 0, c, 0, P.x, P.y, P.z, 1).scale(size);
			if (depth > 0) normal.letter3d(f, text.charAt(i), -w / 2, m, 0xB9A2FF | (int) (255 * a) << 24, depth, quality() == 0 ? 3 : 8);
			glow.letter(f, text.charAt(i), -w / 2, m, 0.01f, al(depth > 0 ? HOT : CYAN, a), 0.95f);
			x += w + 0.04f;
		}
	}

	/** Title card in the light after the release. */
	private static void title(Air normal, Air glow) {
		float w = flight();
		if (module.words.v) for (int i = 0; i < LINE.length; i++) { // the line stands large in the dark beside the head, left and right in turn
			float a = ease(real, FROM[i], FROM[i] + 0.2f) * (1 - ease(real, TO[i] + 0.1f, TO[i] + 0.7f));
			if (a <= 0.01f) continue;
			String big = LINE[i].replace(".", "").toUpperCase(java.util.Locale.ROOT);
			// always the free strip between the head and the edge of the picture, however near the camera is
			float deep = curve(CAMERA, 2, t) - 0.15f, half = deep * (float) Math.tan(Math.toRadians(fov(70)) / 2) * 1.6f, all = 0;
			for (int k = 0; k < big.length(); k++) all += advance(SdfFont.WIDE, big.charAt(k)) + 0.04f;
			float size = Math.min(0.40f * half / all, 0.22f * half) * (1 + 0.05f * (real - FROM[i]));
			word(normal, glow, big, (i % 2 == 0 ? 0.62f : -0.62f) * half, 1.72f + curve(BODY, 10, t), -0.15f, size, 0.8f * a, 0.12f);
		}
		if (post > 39.6f) word(normal, glow, TEXT, 17, 33, 6, 10.5f + 0.25f * (post - 39.6f), ease(post, 39.8f, 40.6f) * (1 - ease(post, 42.6f, 43.6f)) * w, 0.25f);
	}

	/** The spoken line, one word at a time on the clock of the soundtrack: from, to, word. */
	private static final float[] FROM = {26.4f, 29, 32.1f}, TO = {27.2f, 29.9f, 33};
	private static final String[] LINE = {"I", "am", "Atomic"};
	private static final dev.fgf.ui.Draw DRAW = new dev.fgf.ui.Draw();

	/** Subtitles of the held breath, small and low in the picture. */
	public static void captions(net.minecraft.client.gui.GuiGraphics g) {
		if (!active()) return;
		float card = ease(post, 47.0f, 47.4f) * (1 - ease(post, 48.2f, 48.7f)); // name in black on the empty white
		if (card > 0.01f && module.screen.v) {
			String line = "ATOMIC CLIENT"; // the one picture everybody pauses on
			float size = Math.min(g.guiHeight() * 0.070f, g.guiWidth() * 0.040f), w = SdfFont.WIDE.width(line, size, size * 0.30f), mark = size * 2.6f, top = (g.guiHeight() - mark - size * 1.5f) / 2;
			DRAW.begin(g);
			dev.fgf.ui.Icons.logo(DRAW, g.guiWidth() / 2f, top, mark, al(0x0A0A12, card), al(0x0A0A12, card));
			DRAW.text(SdfFont.WIDE, line, (g.guiWidth() - w) / 2, top + mark + size * 0.5f, size, al(0x0A0A12, card), size * 0.30f, 0, 0);
			DRAW.flush();
		}
		if (!module.words.v) return;
		// the whole line stands still, each word lights up when it is spoken
		float out = 1 - ease(real, TO[2] + 0.1f, SWISH), size = g.guiHeight() * 0.045f, gap = size * 0.9f, all = -gap;
		if (real < FROM[0] || out <= 0.01f) return;
		for (String s : LINE) all += SdfFont.TEXT.width(s, size, 0) + gap;
		float x = (g.guiWidth() - all) / 2;
		DRAW.begin(g);
		for (int i = 0; i < LINE.length; i++) {
			float in = ease(real, FROM[i], FROM[i] + 0.12f), past = ease(real, TO[i], TO[i] + 0.3f);
			if (in > 0.01f) DRAW.text(SdfFont.TEXT, LINE[i], x, g.guiHeight() * 0.80f, size, al(HOT, out * in * (1 - 0.45f * past)));
			x += SdfFont.TEXT.width(LINE[i], size, 0) + gap;
		}
		DRAW.flush();
	}

	private static float advance(SdfFont f, char ch) {
		if (ch == ' ') return 0.45f;
		var g = f.glyph(ch);
		return g == null ? 0.3f : g.advance();
	}

	/** One single blast: column, dome, ground wave, rays and fog all start in the same instant. real = seconds since then. */
	private static void release(Air normal, Air glow, float mid, float s, float real) {
		float hot = (float) Math.exp(-s * 0.95f), open = Anim(Math.min(1, s / 0.5f));
		at(0, -0.5f, 0, P);
		at(0, 60, 0, Q);
		line(glow, P, Q, 6.5f * open * hot, al(ULTRA, hot), al(ULTRA, hot), 0);
		line(glow, P, Q, 2.6f * open * hot, al(CYAN, hot), al(ULTRA, hot), 0.9f);
		float far = Math.min(1, real / 3.2f), wide = Anim(far), fade = 1 - far;
		if (fade > 0) {
			for (int i = 0; i < 3; i++) wave(glow, mid, 1 + 70 * wide, 1.08f, Mth.TWO_PI * i / 3, i == 0 ? CYAN : ULTRA, fade, 0.10f);
			wave(glow, 0.08f, 1 + 110 * wide, 0, 0, HOT, fade, 0.20f);
			for (int i = 0; i < 9; i++) wave(glow, 0, 0.5f + 62 * wide, Mth.HALF_PI, Mth.PI * i / 9, i % 2 == 0 ? CYAN : ULTRA, 0.6f * fade, 0.03f); // cage of light
		}
		int turns = quality() == 0 ? 40 : 90;
		for (int side = 0; side < 3; side++) { // three strands wind up around the column
			for (int k = 0; k <= turns; k++) {
				float f = k / (float) turns, u = f * 26 * open, w = u * 0.75f - s * 7 + side * Mth.TWO_PI / 3, rr = (1.1f + 0.05f * u) * (0.6f + s * 0.8f);
				at(Mth.cos(w) * rr, u, Mth.sin(w) * rr, Q);
				if (k > 0) line(glow, P, Q, 0.10f, al(side == 0 ? CYAN : ULTRA, hot * (1 - f)), al(side == 0 ? CYAN : ULTRA, hot * (1 - f)), 0.8f);
				P.set(Q);
			}
		}
		int sparks = (int) (new int[]{40, 140, 320}[quality()] * module.density.f() / 100);
		for (int i = 0; i < sparks; i++) { // glowing splinters on real throwing curves with a short tail
			float a = i * 2.399f, v0 = 7 + 20 * hash(i + 400), up = 4 + 13 * hash(i + 401), life = 1.6f + 2.2f * hash(i + 402), left = 1 - s / life;
			if (left <= 0) continue;
			for (int k = 0; k < 2; k++) {
				float w = Math.max(0, s - 0.06f * k), d = v0 * (1 - (float) Math.exp(-w * 1.3f)) / 1.3f * 1.6f;
				at(Mth.cos(a) * d, Math.max(0.05f, mid + up * w - 4.2f * w * w), Mth.sin(a) * d, k == 0 ? P : Q);
			}
			line(glow, P, Q, 0.03f + 0.03f * hash(i + 403), al(i % 5 == 0 ? HOT : i % 2 == 0 ? CYAN : ULTRA, left), al(ULTRA, 0), 0.8f);
		}
		int rays = new int[]{10, 22, 40}[quality()];
		for (int i = 0; i < rays; i++) {
			float a = hash(i + 20) * Mth.TWO_PI + s * 0.15f, u = (hash(i + 21) - 0.35f) * 1.5f, l = (6 + 16 * hash(i + 22)) * open;
			at(0, mid, 0, P);
			at(Mth.cos(a) * l, mid + u * l, Mth.sin(a) * l, Q);
			line(glow, P, Q, 0.35f * (0.4f + hash(i + 23)), al(i % 4 == 0 ? HOT : ULTRA, 0.75f * hot), al(ULTRA, 0), 0.4f);
		}
		int fog = new int[]{12, 30, 60}[quality()];
		for (int i = 0; i < fog; i++) {
			float a = i * 2.399f, r = (2 + 12 * Anim(Math.min(1, s / 2.5f))) * (0.6f + 0.6f * hash(i + 30));
			at(Mth.cos(a) * r, 0.5f + 0.9f * hash(i + 31), Mth.sin(a) * r, P);
			normal.billboard(P.x, P.y, P.z, 1.5f + 1.3f * hash(i + 32), 0, al(0x2A1C66, 0.5f * ease(BLAST, BLAST + 0.5f) * (1 - ease(30.6f, 33))), Air.DOT);
		}
		at(0, mid, 0, P);
		glow.billboard(P.x, P.y, P.z, 9 * open * hot + 0.01f, 0, al(HOT, hot), Air.DOT + 0.95f);
	}

	static {
		FinalePass.init();
	}
}
