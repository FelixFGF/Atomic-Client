package dev.fgf.look;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.fgf.FgfClient;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import dev.fgf.render.Air;
import dev.fgf.render.Fireworks;
import dev.fgf.render.Scene;
import dev.fgf.render.Skies;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.Random;

/**
 * The big New Year emote: a clock of light counts to midnight, the player calls the light down and a crown of fireworks opens over the world.
 * Picture, camera and sound exist only on this computer. Nothing is sent and no block changes.
 * Places are written as right, up, front of the player.
 */
public final class Crown extends Module {
	public static final String ID = "midnight_crown";
	public static final float ZERO = 22, END = 48, FAR = 58, HIGH = 32, ROUND = 27;
	private static final int GOLD = 0xFFFFCB73, WARM = 0xFFFFF0CF, ROSE = 0xFFFF6F8E, SKY = 0xFF79D8FF, VIOLET = 0xFF6FDDFF, MINT = 0xFF86F0B6;
	private static final RenderPipeline NIGHT = RenderPipeline.builder().withLocation(FgfClient.id("pipeline/crown")).withVertexShader(FgfClient.id("core/scene")).withFragmentShader(FgfClient.id("core/crown"))
			.withUniform("FgfScene", UniformType.UNIFORM_BUFFER).withSampler("Depth").withBlend(new BlendFunction(SourceFactor.DST_COLOR, DestFactor.ZERO)).withCull(false).withDepthWrite(false)
			.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES).build();
	private static final Scene SCENE = new Scene();
	/** time, camera right/up/front, look right/up/front */
	private static final float[][] CAMERA = {{0, 1.1f, 1.75f, 2.3f, 0, 1.55f, 0}, {4, 2.5f, 1.1f, 1.3f, 0, 1.75f, 0.2f}, {7.5f, 1.7f, 1.0f, -2.7f, 0, 7, 24}, {12, 0.8f, 1.7f, -4.2f, 0, 21, FAR}, {15, -5.5f, 0.7f, -5, 0, 20, FAR},
			{18, -2.3f, 0.6f, 2.6f, 0.1f, 1.9f, 0}, {20.6f, -0.7f, 2.1f, 1.7f, 0.25f, 2.3f, 0}, {21.9f, 0.1f, 1.5f, -2.4f, 0.1f, 5, 12}, {23.1f, 0, 5.5f, -17, 0, 25, 30}, {27, 15, 3, -24, 0, 27, 24}, {31, 26, 13, -20, 0, 27, 14},
			{35, 4, 25, -46, 0, 27, 18}, {39, -36, 11, -28, 0, 28, 16}, {42.5f, -7, 1.3f, -10, 0, 25, 40}, {45.5f, 0.9f, 1.8f, -3.4f, 0, 19, 50}, {END, 0, 1.62f, 0, 0, 1.62f, 10}};
	/** One spoken line: gone at, height in the picture, start of every word, words. Times are measured in the recording. */
	private record Line(float until, float high, float[] at, String... words) {
	}

	private static final Line[] LINES = {
			new Line(6.45f, 1.9f, new float[]{4.70f, 5.20f}, "Twelve", "lights"),
			new Line(8.90f, 1.9f, new float[]{6.72f, 7.14f, 7.38f, 7.68f}, "over", "a", "sleeping", "world"),
			new Line(11.45f, 3.7f, new float[]{9.50f, 9.86f, 10.20f, 10.52f}, "Every", "hour", "we", "carried"),
			new Line(14.00f, 3.7f, new float[]{11.70f, 11.84f, 12.02f, 12.36f, 12.58f, 12.78f}, "I", "give", "back", "to", "the", "sky"),
			new Line(21.70f, 0.9f, new float[]{21.03f, 21.23f}, "Look", "up"),
			new Line(26.20f, 3.0f, new float[]{25.34f}, "Tonight"),
			new Line(29.00f, 3.0f, new float[]{26.26f, 26.36f, 26.78f, 27.18f, 27.42f}, "the", "dark", "wears", "a", "crown"),
			new Line(44.25f, 4.3f, new float[]{43.08f, 43.36f, 43.50f, 43.78f}, "And", "the", "first", "morning"),
			new Line(46.60f, 4.3f, new float[]{44.26f, 44.96f, 45.34f}, "belongs", "to", "us")};
	private static Crown module;
	private static float before = -1, near = 1;
	private static double x, y, z, sin, cos;
	private static SimpleSoundInstance music, voice;
	private static final Random RANDOM = new Random();

	private final Setting.Num loud = num("music", "Music", 80, 0, 100, 5, "%"), speak = num("voice", "Voice", 90, 0, 100, 5, "%"), bang = num("bang", "Fireworks", 45, 0, 100, 5, "%"), amount = num("amount", "Amount of fireworks", 100, 30, 150, 10, "%");
	private final Setting.Bool lyrics = bool("lyrics", "Spoken words in the air", true);
	private final Setting.Bool film = bool("film", "Own camera", true), night = bool("night", "Turn day into night", true), flash = bool("flash", "Bright flash at midnight", true);

	private record Shot(float at, Runnable run) {
	}

	private static final List<Shot> SHOTS = new ArrayList<>();

	private Crown() {
		super(ID, "Crown of Midnight", Category.COSMETICS, Cost.HIGH, Risk.CAMERA, true, "The big New Year emote with its own camera, night and music. Only you see it. Any step ends it.");
		group("Emotes");
		module = this;
		fixed = true; // costs nothing until it plays, and the New Year event needs it
	}

	public static void register() {
		dev.fgf.core.Modules.add(new Crown());
		Emotes.ALL.add(new Act());
		Air.add((normal, glow, partial) -> {
			if (active()) module.draw(normal, glow);
		});
		plan();
	}

	public static int compile() {
		return RenderSystem.getDevice().precompilePipeline(NIGHT).isValid() ? 0 : 1;
	}

	public static boolean active() {
		return module != null && module.on() && Wear.own.emote.equals(ID) && Minecraft.getInstance().player != null;
	}

	/** Seconds since the start. */
	public static float time() {
		return (System.nanoTime() - Wear.own.since) / 1e9f;
	}

	/** Jumps to a second of the show, for tests and films. */
	public static void jump(float t) {
		Wear.own.since = System.nanoTime() - (long) (t * 1e9);
		before = t;
	}

	/** 0 = world as it is, 1 = full night of the show. */
	public static float dark() {
		if (!active() || !module.night.v) return 0;
		float t = time();
		return smooth(Math.min(t / 4, (END - t) / 3));
	}

	/** Far fireworks in the sky wait for midnight. */
	public static float sky() {
		return smooth((time() - ZERO - 1) / 2);
	}

	private static float smooth(float k) {
		k = Mth.clamp(k, 0, 1);
		return k * k * (3 - 2 * k);
	}

	// ---- places ----

	private static double wx(float r, float f) {
		return x - cos * r - sin * f;
	}

	private static double wz(float r, float f) {
		return z - sin * r + cos * f;
	}

	private static void shell(float at, float r, float u, float f, float size, int kind, int a, int b) {
		float rise = Math.min(0.9f, at - ZERO < 1 ? 0.05f : 0.9f);
		SHOTS.add(new Shot(at - rise, () -> {
			if (kind != Fireworks.YEAR && RANDOM.nextInt(100) >= module.amount.v) return;
			Fireworks.fire(wx(r, f), y + u, wz(r, f), rise, size, kind, a, b, kind == Fireworks.YEAR ? year() : null);
		}));
	}

	private static String year() {
		return Integer.toString(dev.fgf.view.Midnight.year(LocalDate.now()));
	}

	/** Everything opens on the beat: half a second is one beat after midnight. */
	private static void plan() {
		int[] tones = {GOLD, ROSE, SKY, VIOLET, MINT};
		shell(ZERO + 0.05f, 0, HIGH + 4, FAR, 40, Fireworks.YEAR, GOLD, WARM);
		for (int i = 0; i < 12; i++) { // the crown: golden willows close a circle around the player
			float a = i * Mth.TWO_PI / 12;
			shell(ZERO + 2 + i * 0.25f, Mth.sin(a) * 46, 30, Mth.cos(a) * 46, 17, Fireworks.WILLOW, GOLD, GOLD);
		}
		for (int i = 0; i < 8; i++) { // two walls run towards each other
			shell(ZERO + 6 + i * 0.25f, -56 + i * 16, 22 + 8 * Mth.sin(i * 0.8f), 50, 12, Fireworks.PEONY, tones[i % 5], WARM);
			shell(ZERO + 8 + i * 0.25f, 56 - i * 16, 34 - 8 * Mth.sin(i * 0.8f), 44, 12, Fireworks.DOUBLE, tones[(i + 2) % 5], WARM);
		}
		for (int i = 0; i < 6; i++) { // jewels of the crown
			float a = i * Mth.TWO_PI / 6 + 0.26f;
			shell(ZERO + 10 + i * 0.5f, Mth.sin(a) * 40, 40, Mth.cos(a) * 40, 14, i % 2 == 0 ? Fireworks.ATOM : Fireworks.RING, i % 2 == 0 ? VIOLET : SKY, WARM);
		}
		for (int i = 0; i < 8; i++) shell(ZERO + 13 + i * 0.25f, -42 + i * 12, 14 + (i % 2) * 22, 52, 13, i % 3 == 0 ? Fireworks.PALM : i % 3 == 1 ? Fireworks.CRACKLE : Fireworks.SPIRAL, tones[(i * 2) % 5], GOLD);
		for (int i = 0; i < 16; i++) { // the last wave, everything at once on second 40
			float a = i * Mth.TWO_PI / 16;
			shell(40 + (i % 4) * 0.06f, Mth.sin(a) * (30 + i % 3 * 12), 26 + i % 4 * 7, 18 + Mth.cos(a) * 40, 18, i % 4 == 0 ? Fireworks.WILLOW : i % 4 == 1 ? Fireworks.CRACKLE : Fireworks.PEONY, tones[i % 5], GOLD);
		}
		for (int i = 0; i < 6; i++) shell(41 + i * 0.4f, -30 + i * 12, 40, 50, 20, Fireworks.WILLOW, GOLD, GOLD);
		SHOTS.sort((a, b) -> Float.compare(a.at, b.at));
	}

	@Override
	public void tick() {
		var mc = Minecraft.getInstance();
		if (!active() || mc.level == null) {
			if (before >= 0) {
				before = -1;
				Fireworks.clear();
				if (music != null) mc.getSoundManager().stop(music);
				if (voice != null) mc.getSoundManager().stop(voice);
				music = voice = null;
			}
			return;
		}
		float t = time();
		var p = mc.player;
		if (before < 0) {
			double yaw = Math.toRadians(p.getYRot());
			sin = Math.sin(yaw);
			cos = Math.cos(yaw);
			near = 1;
			Fireworks.clear();
			if (speak.v > 0) mc.getSoundManager().play(voice = SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(FgfClient.id("firework.crown_voice")), 1, speak.f() / 100));
			if (loud.v > 0) mc.getSoundManager().play(music = SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(FgfClient.id("firework.crown")), 1, loud.f() / 100));
		}
		x = p.getX();
		y = p.getY();
		z = p.getZ();
		Fireworks.volume = bang.f() / 100;
		for (Shot s : SHOTS) if (s.at > before && s.at <= t) s.run.run();
		before = Math.max(t, 0);
		if (t > END) Emotes.stop();
	}

	// ---- camera ----

	private static float track(float t, int k) {
		int i = 0;
		while (i < CAMERA.length - 2 && CAMERA[i + 1][0] <= t) i++;
		float[] a = CAMERA[Math.max(0, i - 1)], b = CAMERA[i], c = CAMERA[i + 1], d = CAMERA[Math.min(CAMERA.length - 1, i + 2)];
		float w = c[0] - b[0], u = Mth.clamp((t - b[0]) / w, 0, 1), m0 = (c[k] - a[k]) / (c[0] - a[0]) * w, m1 = (d[k] - b[k]) / (d[0] - b[0]) * w, u2 = u * u, u3 = u2 * u;
		return (2 * u3 - 3 * u2 + 1) * b[k] + (u3 - 2 * u2 + u) * m0 + (3 * u2 - 2 * u3) * c[k] + (u3 - u2) * m1;
	}

	/** Offset from the eyes, yaw, pitch, 1 = the player is visible. Null while the normal camera stays. */
	public static float[] view(Entity e, float partial) {
		if (!active() || !module.film.v || e != Minecraft.getInstance().player || before < 0) return null;
		float t = Math.min(time(), END), r = track(t, 1), u = track(t, 2), f = track(t, 3), lr = track(t, 4), lu = track(t, 5), lf = track(t, 6);
		float shake = t > ZERO ? 0.5f * (float) Math.exp(-(t - ZERO) * 2.2f) + (t > 40 ? 0.35f * (float) Math.exp(-(t - 40) * 2) : 0) : t > 19 ? (t - 19) / 3 * 0.02f : 0;
		Vec3 feet = e.getPosition(partial), eye = e.getEyePosition(partial), want = new Vec3(feet.x - cos * r - sin * f, feet.y + Math.max(0.25f, u), feet.z - sin * r + cos * f);
		var hit = e.level().clip(new ClipContext(eye, want, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, e));
		float free = hit.getType() == HitResult.Type.MISS ? 1 : (float) Math.max(0.12, (hit.getLocation().distanceTo(eye) - 0.4) / Math.max(0.5, want.distanceTo(eye)));
		near = free < near ? free : Math.min(free, near + 0.01f); // walls pull the camera in at once and let it out slowly
		Vec3 at = eye.lerp(want, near), look = new Vec3(feet.x - cos * lr - sin * lf, feet.y + lu, feet.z - sin * lr + cos * lf).subtract(at);
		float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z)), pitch = (float) -Math.toDegrees(Math.atan2(look.y, Math.hypot(look.x, look.z)));
		yaw += shake * 5 * Mth.sin(t * 57);
		pitch += shake * 4 * Mth.sin(t * 71 + 1);
		float back = smooth((t - END + 1.3f) / 1.3f); // ends exactly in the view of the player
		yaw = Mth.rotLerp(back, yaw, e.getViewYRot(partial));
		pitch = Mth.lerp(back, pitch, e.getViewXRot(partial));
		return new float[]{(float) (at.x - eye.x), (float) (at.y - eye.y), (float) (at.z - eye.z), yaw, pitch, at.distanceTo(eye) > 0.7 ? 1 : 0};
	}

	// ---- light ----

	private float ox, oy, oz;

	private float px(float r, float f) {
		return ox - (float) cos * r - (float) sin * f;
	}

	private float pz(float r, float f) {
		return oz - (float) sin * r + (float) cos * f;
	}

	private void line(Air g, float r0, float u0, float f0, float r1, float u1, float f1, float w, int c) {
		Fireworks.streak(g, px(r0, f0), oy + u0, pz(r0, f0), px(r1, f1), oy + u1, pz(r1, f1), w, w, c, c);
	}

	private void draw(Air normal, Air glow) {
		var mc = Minecraft.getInstance();
		Vec3 cam = mc.gameRenderer.getMainCamera().position(), feet = mc.player.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
		ox = (float) (feet.x - cam.x);
		oy = (float) (feet.y - cam.y);
		oz = (float) (feet.z - cam.z);
		float t = time(), after = t - ZERO;
		night(t);
		clock(glow, t, after);
		if (t > 12 && t < ZERO) number(normal, glow, t);
		hand(glow, t, after);
		if (after > 0) release(glow, after);
		if (t > 5 && t < 47) dust(glow, t);
		if (after > 8) crown(glow, t);
		if (t > 41.2f) words(normal, glow, t);
		if (lyrics.v) for (Line l : LINES) spoken(normal, glow, l, t);
	}

	/** Darkens the world like at night and lets the fireworks light it. */
	private void night(float t) {
		float d = dark();
		if (d < 0.01f || Skies.shaderPack.getAsBoolean()) return;
		var mc = Minecraft.getInstance();
		float day = mc.level.dimensionType().hasSkyLight() ? 1 - Math.min(1, mc.level.getSkyDarken() / 11f) : 0.4f, charge = smooth((t - 16) / 5.5f) * (t < ZERO ? 1 : Math.max(0, 1 - (t - ZERO) * 0.5f));
		SCENE.clock.set(d, day, charge, flash.v ? 1 : 0.35f);
		SCENE.a.set(Fireworks.LIGHT[0], Fireworks.LIGHT[1], Fireworks.LIGHT[2], t > ZERO ? (float) Math.exp(-(t - ZERO) * 3) : 0);
		GpuBuffer ubo = SCENE.upload();
		var main = mc.getMainRenderTarget();
		try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "fgf crown", main.getColorTextureView(), OptionalInt.empty())) {
			p.setPipeline(NIGHT);
			p.setUniform("FgfScene", ubo);
			p.bindTexture("Depth", main.getDepthTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			p.draw(0, 3);
		}
	}

	private void clock(Air g, float t, float after) {
		if (t < 4.5f || after > 3) return;
		float drawn = smooth((t - 4.5f) / 5), beat = after < 0 && t > 12 ? (float) Math.exp(-(t - Mth.floor(t)) * 5) : 0;
		for (int ring = 0; ring < 3; ring++) {
			int n = ring == 1 ? 60 : 120;
			float r = ring == 0 ? ROUND : ring == 1 ? ROUND * 0.93f : ROUND * 0.56f;
			for (int i = 0; i < n; i++) {
				float u = i / (float) n;
				if (u > drawn || ring == 1 && i % 5 != 0 && i % 2 == 0) continue;
				float a = u * Mth.TWO_PI, b = (i + (ring == 1 ? 0 : 1)) / (float) n * Mth.TWO_PI, r1 = ring == 1 ? r - (i % 5 == 0 ? 3.6f : 1.2f) : r, w = ring == 0 ? 0.42f : ring == 1 && i % 5 == 0 ? 0.55f : 0.20f;
				float s0 = Mth.sin(a) * r, c0 = Mth.cos(a) * r, s1 = Mth.sin(b) * r1, c1 = Mth.cos(b) * r1, f = FAR, alpha = (0.55f + 0.45f * beat) * (u > drawn - 0.04f ? 1.4f : 1);
				if (after > 0) { // breaks and flies apart
					float k = 1 - (float) Math.exp(-after * 2.4f), sp = 1 + k * (1.1f + 0.9f * Mth.sin(i * 7.1f)), fall = after * after * 1.8f;
					s0 *= sp;
					s1 *= sp;
					c0 = c0 * sp - fall;
					c1 = c1 * sp - fall;
					f -= k * 46 * (0.5f + 0.5f * Mth.sin(i * 3.7f + ring));
					alpha *= Math.max(0, 1 - after / 3);
				}
				line(g, s0, HIGH + c0, f, s1, HIGH + c1, f, w * (1 + beat * 0.6f), Theme.alpha(ring == 2 ? VIOLET : GOLD, Math.min(1, alpha)));
			}
		}
		if (after > 0 || t < 7) return;
		float left = (ZERO - t) / (ZERO - 7), in = smooth((t - 7) / 1.5f), minute = -left * left * Mth.TWO_PI * 5, hour = -left * left * Mth.TWO_PI * 5 / 12, tick = Mth.floor(t) + smooth((t - Mth.floor(t)) * 6), second = (tick - ZERO) * Mth.TWO_PI / 12;
		pointer(g, hour, 12 * in, 1.0f, WARM);
		pointer(g, minute, 19.5f * in, 0.7f, WARM);
		pointer(g, second, 23 * in, 0.24f, ROSE);
		for (int k = 1; k < 9; k++) pointer(g, minute - k * 0.035f * left, 19.5f * in, 0.6f, Theme.alpha(GOLD, 0.25f * (1 - k / 9f) * Math.min(1, left * 3))); // it leaves a trail while it races
		g.billboard(px(0, FAR), oy + HIGH, pz(0, FAR), 2.2f + beat, 0, Theme.alpha(WARM, 0.9f * in), Air.DOT + 0.9f);
	}

	private void pointer(Air g, float a, float long_, float w, int c) {
		line(g, -Mth.sin(a) * 2, HIGH - Mth.cos(a) * 2, FAR - 0.5f, Mth.sin(a) * long_, HIGH + Mth.cos(a) * long_, FAR - 0.5f, w, c);
	}

	private Matrix4f sheet(float r, float u, float f, float size) {
		// right and up of the player, letters look back at them
		return new Matrix4f((float) -cos * size, 0, (float) -sin * size, 0, 0, size, 0, 0, (float) sin * size, 0, (float) -cos * size, 0, px(r, f), oy + u, pz(r, f), 1);
	}

	private void text(Air normal, Air glow, String s, float u, float f, float size, float shown, float depth, float glowing) {
		float w = 0;
		for (int i = 0; i < s.length(); i++) w += SdfFont.WIDE.glyph(s.charAt(i)) == null ? 0.3f : SdfFont.WIDE.glyph(s.charAt(i)).advance();
		Matrix4f m = sheet(0, u, f, size);
		float at = -w / 2;
		for (int i = 0; i < s.length(); i++) {
			float a = Mth.clamp(shown * 1.6f - 0.6f * i / s.length(), 0, 1);
			glow.letter(SdfFont.WIDE, s.charAt(i), at, m, 0.02f, Theme.alpha(GOLD, a * glowing), 0.99f);
			at += normal.letter3d(SdfFont.WIDE, s.charAt(i), at, m, Theme.alpha(WARM, a), depth, 7);
		}
	}

	private void number(Air normal, Air glow, float t) {
		int n = Mth.ceil(ZERO - t);
		float in = t - Mth.floor(t), pop = 1 + 0.55f * (float) Math.exp(-in * 9), a = Math.min(1, (1 - in) * 5);
		text(normal, glow, Integer.toString(n), HIGH, FAR - 3 - in * 2, 13 * pop, a, 0.14f, 0.55f);
		// every second a ring of light runs over the ground
		float r = 1 + in * 26;
		glow.ground(ox, oy + 0.06f, oz, r, Theme.alpha(n <= 3 ? ROSE : GOLD, 0.75f * (1 - in) * (1 - in)), Air.RING + 0.12f);
	}

	private void hand(Air g, float t, float after) {
		if (t < 15 || after > 0.4f) return;
		float k = smooth((t - 15) / 6.5f), hr = 0.34f, hu = 2.02f, flick = 1 + 0.12f * Mth.sin(t * 43);
		float hx = px(hr, 0), hy = oy + hu, hz = pz(hr, 0);
		g.billboard(hx, hy, hz, (0.25f + 0.9f * k) * flick, 0, Theme.alpha(GOLD, 0.5f * k), Air.DOT);
		g.billboard(hx, hy, hz, (0.06f + 0.16f * k) * flick, 0, Theme.alpha(0xFFFFFFFF, k), Air.DOT + 0.95f);
		g.billboard(hx, hy, hz, 0.12f + 0.3f * k, 0, Theme.alpha(VIOLET, k), Air.PLASMA + t * 0.4f % 0.98f);
		// threads of light leave the clock and gather in the hand
		int n = (int) (70 * k);
		for (int i = 0; i < n; i++) {
			float way = (t * (0.35f + 0.25f * Mth.sin(i * 5.3f) * 0.5f) + i * 0.618f) % 1, e = way * way * way, a = i * 2.4f, e2 = Math.min(1, e + 0.02f + way * way * 0.05f);
			float r0 = Mth.sin(a) * ROUND, u0 = HIGH + Mth.cos(a) * ROUND, swirl = Mth.sin(way * 9 + i) * 2.5f * (1 - way);
			line(g, Mth.lerp(e, r0, hr) + swirl, Mth.lerp(e, u0, hu), Mth.lerp(e, FAR, 0), Mth.lerp(e2, r0, hr) + swirl * 0.9f, Mth.lerp(e2, u0, hu), Mth.lerp(e2, FAR, 0), Mth.lerp(way, 0.12f, 0.008f), Theme.alpha(i % 4 == 0 ? ROSE : GOLD, 0.8f * k * Math.min(1, way * 4)));
		}
	}

	private void release(Air g, float s) {
		if (s < 2.2f) { // column of light
			float k = Math.max(0, 1 - s / 2.2f), w = 0.25f + 2.6f * (1 - (float) Math.exp(-s * 5));
			line(g, 0, 0, 0, 0, 160, 0, w * 2.4f * k, Theme.alpha(GOLD, 0.45f * k));
			line(g, 0, 0, 0, 0, 160, 0, w * k, Theme.alpha(WARM, k));
			line(g, 0, 0, 0, 0, 160, 0, w * 0.35f * k, Theme.alpha(0xFFFFFFFF, k));
			for (int i = 0; i < 9; i++) g.ground(ox, oy + 1 + i * i * 1.1f, oz, (2 + s * (16 + i * 3)) * (1 - i * 0.05f), Theme.alpha(i % 2 == 0 ? GOLD : VIOLET, 0.7f * k * k), Air.RING + 0.10f);
		}
		for (int i = 0; i < 3; i++) { // waves on the ground
			float a = s - i * 0.35f;
			if (a <= 0 || a > 2.6f) continue;
			float k = 1 - a / 2.6f;
			g.ground(ox, oy + 0.07f + i * 0.01f, oz, 1 + 70 * (1 - (float) Math.exp(-a * 1.3f)), Theme.alpha(i == 1 ? ROSE : GOLD, k), Air.RING + 0.14f);
		}
		if (s < 1.4f) for (int i = 0; i < 90; i++) { // sparks thrown out low over the ground
			float a = i * 2.39996f, v = 9 + 9 * Mth.sin(i * 4.7f) * 0.5f, go = v * (1 - (float) Math.exp(-s * 3)), from = go * 0.82f, h = 0.4f + (i % 7) * 0.5f * s - s * s * 1.2f;
			line(g, Mth.sin(a) * go, Math.max(0.05f, h), Mth.cos(a) * go, Mth.sin(a) * from, Math.max(0.05f, h + 0.1f), Mth.cos(a) * from, 0.04f, Theme.alpha(i % 3 == 0 ? VIOLET : WARM, 1 - s / 1.4f));
		}
	}

	/** Slow golden motes near the ground, after midnight they become falling embers. */
	private void dust(Air g, float t) {
		float in = Math.min(1, Math.min((t - 5) / 3, (47 - t) / 2));
		boolean fall = t > ZERO + 2;
		for (int i = 0; i < 150; i++) {
			float a = i * 2.39996f, r = 1.2f + 13 * Mth.sqrt((i + 0.5f) / 150), way = (t * (fall ? 0.10f : 0.05f) + i * 0.7548f) % 1, u = fall ? 9 * (1 - way) : 5 * way;
			g.billboard(px(Mth.sin(a + t * 0.05f) * r, Mth.cos(a + t * 0.05f) * r), oy + u, pz(Mth.sin(a + t * 0.05f) * r, Mth.cos(a + t * 0.05f) * r), 0.028f + 0.022f * Mth.sin(i * 3.1f), 0,
					Theme.alpha(i % 5 == 0 ? ROSE : GOLD, in * (0.45f + 0.45f * Mth.sin(t * 3 + i)) * Math.min(1, Math.min(way, 1 - way) * 8)), Air.DOT + 0.8f);
		}
	}

	/** Twelve small lights settle around the head. */
	private void crown(Air g, float t) {
		float s = t - ZERO - 8, in = smooth(s / 2.5f), out = Mth.clamp((46.5f - t) / 1.5f, 0, 1), lift = lift(t);
		for (int i = 0; i < 12; i++) {
			float a = i * Mth.TWO_PI / 12 + t * 0.7f, r = Mth.lerp(in, 5, 0.40f), u = Mth.lerp(in, 8, 2.02f) + lift, high = (i % 3 == 0 ? 0.24f : 0.13f) * in, b = a + Mth.TWO_PI / 12;
			line(g, Mth.sin(a) * r, u, Mth.cos(a) * r, Mth.sin(b) * r, u, Mth.cos(b) * r, 0.016f, Theme.alpha(GOLD, in * out));
			line(g, Mth.sin(a) * r, u, Mth.cos(a) * r, Mth.sin(a) * r * 1.08f, u + high, Mth.cos(a) * r * 1.08f, 0.018f, Theme.alpha(WARM, in * out));
			g.billboard(px(Mth.sin(a) * r * 1.08f, Mth.cos(a) * r * 1.08f), oy + u + high, pz(Mth.sin(a) * r * 1.08f, Mth.cos(a) * r * 1.08f), i % 3 == 0 ? 0.07f : 0.045f, 0, Theme.alpha(i % 3 == 0 ? ROSE : WARM, out), Air.DOT + 0.9f);
		}
	}

	private void words(Air normal, Air glow, float t) {
		float in = smooth((t - 41.2f) / 1.6f), out = Mth.clamp((47.4f - t) / 0.9f, 0, 1);
		String s = T.t("Happy New Year");
		text(normal, glow, s, 23, 50, Math.min(5, 62f / s.length()), in * out, 0.16f, 0.5f);
		text(normal, glow, year(), 16.5f, 50, 6, smooth((t - 42.2f) / 1.4f) * out, 0.16f, 0.5f);
	}

	/** Words stand in front of the camera behind the player. Each one lands when it is spoken and the line floats away afterwards. */
	private void spoken(Air normal, Air glow, Line l, float t) {
		if (t < l.at[0] - 0.05f || t > l.until + 0.7f) return;
		var cam = Minecraft.getInstance().gameRenderer.getMainCamera();
		var fw = cam.forwardVector();
		var up = cam.upVector();
		var lf = cam.leftVector();
		float[] wide = new float[l.words.length];
		float all = 0;
		for (int i = 0; i < wide.length; i++) {
			for (int k = 0; k < l.words[i].length(); k++) wide[i] += SdfFont.WIDE.glyph(l.words[i].charAt(k)).advance();
			all += wide[i] + (i > 0 ? 0.35f : 0);
		}
		float gone = smooth((t - l.until) / 0.7f), size = Math.min(1.25f, 13 / all), at = -all / 2;
		for (int i = 0; i < wide.length; i++) {
			float s = t - l.at[i] + 0.05f, in = 1 - (float) Math.exp(-Math.max(0, s) * 9), a = Math.min(1, Math.max(0, s) * 8) * (1 - gone), hot = (float) Math.exp(-Math.max(0, s - 0.1f) * 2.2f);
			float far = 10 + (1 - in) * 7 - gone * 1.5f, x = (at + wide[i] / 2) * size, y = l.high + gone * 0.8f + 0.05f * Mth.sin(t * 1.3f + i), z = size * (1 + 0.35f * (1 - in)), tilt = (1 - in) * (i % 2 == 0 ? 0.5f : -0.5f) + 0.02f * Mth.sin(t * 0.9f + i * 2);
			at += wide[i] + 0.35f;
			if (a < 0.01f) continue;
			float c = Mth.cos(tilt) * z, n = Mth.sin(tilt) * z;
			Matrix4f m = new Matrix4f(-lf.x() * c + up.x() * n, -lf.y() * c + up.y() * n, -lf.z() * c + up.z() * n, 0, lf.x() * n + up.x() * c, lf.y() * n + up.y() * c, lf.z() * n + up.z() * c, 0, -fw.x() * z, -fw.y() * z, -fw.z() * z, 0,
					fw.x() * far - lf.x() * x + up.x() * y, fw.y() * far - lf.y() * x + up.y() * y, fw.z() * far - lf.z() * x + up.z() * y, 1);
			float px = -wide[i] / 2;
			for (int k = 0; k < l.words[i].length(); k++) {
				int ch = l.words[i].charAt(k);
				glow.letter(SdfFont.WIDE, ch, px, m, 0.02f, Theme.alpha(GOLD, a * (0.25f + 0.75f * hot)), 0.99f);
				px += normal.letter3d(SdfFont.WIDE, ch, px, m, Theme.alpha(Theme.mix(WARM, 0xFFFFFFFF, hot), a), 0.12f, 6);
			}
		}
	}

	private static float lift(float t) {
		return 0.7f * smooth((t - ZERO - 0.6f) / 2.5f) * smooth((44.5f - t) / 2) * (1 + 0.12f * Mth.sin(t * 1.7f));
	}

	private static final class Act extends Emotes.Emote {
		Act() {
			super(ID, "Crown of Midnight", "New Year");
			camera = 1.4f;
		}

		@Override
		void pose(PlayerModel m, Emotes.Move v) {
			float t = v.t, beat = t > 12 && t < ZERO ? (float) Math.exp(-(t - Mth.floor(t)) * 6) : 0, up = smooth((t - 15) / 2.5f), open = smooth((t - ZERO) / 0.22f), rest = smooth((t - 29) / 4), fist = smooth((t - 39.2f) / 0.7f), end = smooth((t - 45.5f) / 2);
			float breath = 0.03f * Mth.sin(t * 1.6f), shake = up * (1 - open) * 0.03f * Mth.sin(t * 61);
			float rx = Mth.lerp(up, breath, -3.02f + shake), rz = Mth.lerp(up, 0.06f, 0.03f + shake), lx = -breath - 0.25f * beat, lz = -0.06f - 0.12f * up;
			rx = Mth.lerp(open, rx, -0.35f + breath);
			rz = Mth.lerp(open, rz, 1.75f + breath * 2);
			lx = Mth.lerp(open, lx, -0.35f + breath);
			lz = Mth.lerp(open, lz, -1.75f - breath * 2);
			rz = Mth.lerp(rest, rz, 0.55f + breath * 2);
			lz = Mth.lerp(rest, lz, -0.55f - breath * 2);
			rx = Mth.lerp(fist, rx, -2.95f + 0.05f * Mth.sin(t * 6));
			rz = Mth.lerp(fist, rz, 0.1f);
			m.rightArm.setRotation(Mth.lerp(end, rx, 0), 0, Mth.lerp(end, rz, 0.05f));
			m.leftArm.setRotation(Mth.lerp(end, lx, 0), 0, Mth.lerp(end, lz, -0.05f));
			float look = -0.55f * smooth((t - 4) / 3) * (1 - end) - 0.25f * open * (1 - rest);
			m.head.setRotation(look + 0.10f * beat, 0, 0);
			float hang = lift(t);
			m.rightLeg.setRotation(-0.22f * beat * (Mth.floor(t) % 2) + 0.35f * hang + 0.05f * Mth.sin(t * 1.7f) * hang, 0, 0.05f);
			m.leftLeg.setRotation(-0.22f * beat * (1 - Mth.floor(t) % 2) + 0.10f * hang, 0, -0.05f);
		}

		@Override
		void root(PoseStack p, Emotes.Move v, Outfit o) {
			p.translate(0, lift(v.t), 0);
		}
	}
}
