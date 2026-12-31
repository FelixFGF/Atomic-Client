package dev.fgf.render;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.fgf.FgfClient;
import dev.fgf.audio.Beat;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import dev.fgf.ui.Anim;
import dev.fgf.ui.Page;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Toasts;
import dev.fgf.ui.Ui;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.SkyRenderState;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Random;

/** The custom skies. One procedural shader per style, one draw per frame. */
public final class Skies {
	/** Order equals STYLE in sky.fsh. fog = colour the horizon melts into. */
	public record Style(String name, String desc, int fog) {
	}

	public static final Style[] STYLES = {
			new Style("Minimal", "Deep blue, clean stars", 0x1C1E3D),
			new Style("Christmas", "Light strings and warm stars", 0x26213A),
			new Style("Black hole", "Accretion disc with bent starlight", 0x150A18),
			new Style("Aurora", "Green and violet curtains", 0x08181E),
			new Style("Nebula", "Slow violet gas clouds", 0x120A28),
			new Style("Matrix", "Falling green code", 0x02140A),
			new Style("Synthwave", "Striped sun above a neon grid", 0x5A1650),
			new Style("Pulsar", "A star that sweeps the sky", 0x0A1022),
			new Style("Inferno", "Burning veins", 0x481004),
			new Style("Thunderstorm", "Heavy clouds with lightning", 0x20222C),
			new Style("Frost night", "Ice rings and northern haze", 0x305070),
			new Style("Prism rays", "Rainbow beams from the zenith", 0x120A26),
			new Style("Galaxy", "Milky band with dust lanes", 0x0C0A1C),
			new Style("Comets", "Long glowing tails", 0x10142E),
			new Style("Star rain", "Falling stars everywhere", 0x241638),
			new Style("Deep sea", "Light nets under water", 0x0A3E44),
			new Style("Blood moon", "Red moon and dark clouds", 0x5A0C0E),
			new Style("Golden hour", "Warm evening clouds", 0xD88A48),
			new Style("Cotton", "Pastel clouds for bright days", 0xB8B4D8),
			new Style("Cherry night", "Pink dusk with petals", 0xC87AA4),
			new Style("Plasma", "Soft moving waves", 0x2E1C4C),
			new Style("Glass cells", "Glowing cell pattern", 0x141430),
			new Style("Atomic", "Glacier blue galaxy with the atom as a star sign", 0x0E2A3E),
			new Style("Silent night", "Huge moon above snowy pines", 0x2B4468),
			new Style("Candy swirl", "Red and white swirl with gold dust", 0x4A1420),
			new Style("Santa's flight", "A sleigh crosses the moon", 0x1A2C50),
			new Style("Golden star", "One bright star with long rays", 0x3A2A3C),
			new Style("Sea of clouds", "Evening sun over real clouds you can fly through", 0xE0A470),
			new Style("Christmas Eve", "Snow falls from a deep winter sky with a village glow", 0x31456B),
			new Style("No sky", "One calm colour, nothing else", 0),
			new Style("Own colours", "Your three colours", 0),
			new Style("New Year's Eve", "Fireworks far away over a clear night", 0x232A4A),
			new Style("Summer day", "Bright blue with soft white clouds", 0xB4D4F6),
			new Style("Rose dawn", "Pink and gold morning with thin clouds", 0xF0B8A4),
			new Style("Ringed world", "A planet with rings, moons and blue star clouds", 0x5C7688),
			new Style("Ion storm", "Electric blue folds of light", 0x0C3A58),
			new Style("Crystal aurora", "Northern lights broken by huge facets", 0x0A2C3C),
			new Style("Glacier morning", "Clear blue with thin ice clouds", 0xCDEAF4),
	};
	private static final int CUSTOM = 30, NONE = 29; // fixed, saved profiles keep these numbers
	private static final RenderPipeline[] WORLD = new RenderPipeline[STYLES.length], FLAT = new RenderPipeline[STYLES.length], MAP = new RenderPipeline[STYLES.length];
	private static final Scene SCENE = new Scene(), CARD = new Scene();
	private static final Vector4f WHITE = new Vector4f(1);
	private static final Vector3f ZERO = new Vector3f();
	private static final Matrix4f IDENTITY = new Matrix4f();

	public static SkyModule module;
	/** Kept by SkyRendererMixin, the vanilla state for this frame. */
	public static SkyRenderState state;
	private static boolean pending;
	private static int shown = -1, previous = -1;
	private static float fade = 1;
	private static float lastTime;
	/** Checks for an active shader pack, those bring their own sky. Set when Iris is installed. */
	public static java.util.function.BooleanSupplier shaderPack = () -> false;

	private Skies() {
	}

	public static final class SkyModule extends Module {
		final Setting.Choice style = choice("style", "Sky", dev.fgf.ui.Season.sky(dev.fgf.ui.Season.at(java.time.LocalDate.now())), names());
		final Setting.Num strength = num("strength", "Sky strength", 100, 10, 100, 5, "%");
		final Setting.Num pattern = num("pattern", "Pattern strength", 1, 0, 1.6, 0.1, "x");
		final Setting.Num life = num("liveliness", "Liveliness", 0.6, 0, 1, 0.1, "");
		final Setting.Num speed = num("speed", "Animation speed", 1, 0, 3, 0.1, "x");
		final Setting.Choice day = choice("day", "During the day", 1, "Off", "Fainter", "Full", "Bright by day, dark by night");
		final Setting.Num turn = num("turn", "Direction of the sky", 0, 0, 345, 15, "°");
		final Setting.Bool stars = bool("stars", "Stars", true);
		final Setting.Bool constellations = bool("constellations", "Constellations", true);
		final Setting.Bool shooting = bool("shooting", "Shooting stars", true);
		final Setting.Bool bodies = bool("bodies", "Sun and moon", true);
		final Setting.Bool weather = bool("weather_sky", "Darker sky in rain and thunder", true);
		final Setting.Bool clouds = bool("hide_clouds", "Hide vanilla clouds", true);
		final Setting.Bool music = bool("music", "React to music", true);
		final Setting.Num beat = num("beat", "How strongly the sky reacts to the beat", 20, 0, 100, 5, "%");
		final Setting.Choice auto = choice("auto", "Change sky", 0, "Never", "Every song", "Every world");
		final Setting.Color a = color("top", "Own colour: top", 0xFF0A2233);
		final Setting.Color b = color("horizon", "Own colour: horizon", 0xFF7CC4E6);
		final Setting.Color c = color("glow", "Own colour: glow", 0xFFF3B04B);
		final Setting.Color plain = color("plain", "Colour without a sky", 0xFF10131C);
		private int song;
		private Object world;

		public SkyModule() {
			super("sky", "Custom sky", Category.SKY, Cost.LOW, Risk.SAFE, true, "Replaces the sky with an animated one. Off while a shader pack is active.");
		}

		private static String[] names() {
			String[] n = new String[STYLES.length];
			for (int i = 0; i < n.length; i++) n[i] = STYLES[i].name;
			return n;
		}

		public void pick(int i) {
			style.v = i;
			Toasts.show("sky", T.t(STYLES[i].name), Theme.accent);
		}

		public int style() {
			return style.v;
		}

		@Override
		public void tick() {
			Object level = Minecraft.getInstance().level;
			boolean change = auto.v == 1 && song != Beat.song && Beat.song != 0 || auto.v == 2 && level != null && world != null && level != world;
			song = Beat.song;
			if (level != null) world = level;
			if (change) pick(new Random().nextInt(NONE));
		}
	}

	public static void init(SkyModule m) {
		module = m;
		WorldRenderEvents.BEFORE_ENTITIES.register(ctx -> dev.fgf.core.Safe.run("sky", Skies::draw));
	}

	/** The same sky as in the world, on the square map of the reflections. */
	private static RenderPipeline mapped(int style) {
		if (MAP[style] != null) return MAP[style];
		return MAP[style] = RenderPipeline.builder().withLocation(FgfClient.id("pipeline/sky_" + style + "_map")).withVertexShader(FgfClient.id("core/skymap")).withFragmentShader(FgfClient.id("core/sky"))
				.withShaderDefine("STYLE", style).withShaderDefine("WORLD").withShaderDefine("MAP").withUniform("FgfScene", UniformType.UNIFORM_BUFFER).withCull(false).withBlend(BlendFunction.TRANSLUCENT)
				.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withDepthWrite(false).withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES).build();
	}

	/** Paints the sky of this frame over the map. Call it after the sky itself. */
	static void map(com.mojang.blaze3d.textures.GpuTextureView to, int from, int width, int rows) {
		if (strength() < 0.01f || shown < 0) return;
		SCENE.clock.y = strength();
		var ubo = SCENE.upload();
		try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "fgf sky on map", to, OptionalInt.empty())) {
			p.setPipeline(mapped(shown));
			p.setUniform("FgfScene", ubo);
			p.enableScissor(0, from, width, rows);
			p.draw(0, 3);
		}
	}

	/** Radians the own sky is turned by, 0 for the sky of the game. */
	static float turned() {
		return strength() < 0.01f ? 0 : (float) Math.toRadians(module.turn.f());
	}

	private static RenderPipeline pipeline(int style, boolean world) {
		RenderPipeline[] cache = world ? WORLD : FLAT;
		if (cache[style] != null) return cache[style];
		var b = world ? RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET).withVertexShader(FgfClient.id("core/sky"))
				.withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST).withBlend(BlendFunction.TRANSLUCENT).withShaderDefine("WORLD")
				: RenderPipeline.builder().withVertexShader(FgfClient.id("core/scene")).withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST);
		return cache[style] = b.withLocation(FgfClient.id("pipeline/sky_" + style + (world ? "" : "_flat"))).withFragmentShader(FgfClient.id("core/sky"))
				.withShaderDefine("STYLE", style).withUniform("FgfScene", UniformType.UNIFORM_BUFFER).withCull(false)
				.withDepthWrite(false).withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES).build();
	}

	/** Compiles every style once, used by the start test so no shader error can hide. */
	/** The sky in use is built while the world loads, not at the first look up. */
	public static void warm() {
		if (module != null && module.on() && style() != NONE) {
			RenderSystem.getDevice().precompilePipeline(pipeline(style(), true));
			if (Wet.module != null && Wet.module.on()) RenderSystem.getDevice().precompilePipeline(mapped(style()));
		}
	}

	public static int compileAll() {
		int bad = 0;
		for (int i = 0; i < STYLES.length; i++) for (boolean w : new boolean[]{true, false}) if (!RenderSystem.getDevice().precompilePipeline(pipeline(i, w)).isValid()) bad++;
		for (int i = 0; i < STYLES.length; i++) if (!RenderSystem.getDevice().precompilePipeline(mapped(i)).isValid()) bad++;
		return bad;
	}

	public static boolean active() {
		return module != null && module.on() && !shaderPack.getAsBoolean();
	}

	/** 0 at night, 1 by day. */
	public static float day() {
		return daylight();
	}

	/** Radians, 0 = noon. */
	public static float sunAngle() {
		return state == null ? 0.7f : state.sunAngle;
	}

	private static float daylight() {
		return state == null ? 0 : Anim.clamp01((float) Math.cos(state.sunAngle) * 2.2f + 0.35f);
	}

	/** 0 = vanilla sky only, 1 = custom sky only. */
	public static float strength() {
		if (dev.fgf.look.Crown.active() && !shaderPack.getAsBoolean() && dev.fgf.look.Crown.dark() > 0.01f) return Math.max(dev.fgf.look.Crown.dark(), own());
		return own();
	}

	/** The New Year emote brings its own sky. */
	private static int style() {
		return dev.fgf.look.Crown.dark() > 0.01f ? 31 : module.style.v;
	}

	private static float own() {
		if (!active()) return 0;
		float d = daylight();
		return module.strength.f() / 100f * switch (module.day.v) {
			case 0 -> 1 - d;
			case 1 -> 1 - 0.45f * d;
			default -> 1;
		};
	}

	/** Called where vanilla starts its sky. Returns true if vanilla must not draw it. */
	public static boolean begin() {
		float s = strength();
		pending = s > 0.01f;
		return s > 0.99f;
	}

	/** True when sun, moon and stars of vanilla would show through. */
	public static boolean replacesBodies() {
		return pending;
	}

	public static boolean hidesClouds() {
		return Clouds.shown() || active() && module.clouds.v && strength() > 0.01f;
	}

	/** How much of the sky is painted as a bright day. */
	private static float brightness() {
		return module.day.v == 3 ? daylight() : 0;
	}

	/** 0..1 of rain or thunder that the sky follows. */
	private static float storm(boolean thunder) {
		var level = net.minecraft.client.Minecraft.getInstance().level;
		if (level == null || !module.weather.v) return 0;
		float pt = net.minecraft.client.Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
		return thunder ? level.getThunderLevel(pt) : level.getRainLevel(pt);
	}

	/** Blends the fog towards the horizon colour of the sky, otherwise the world edge stays vanilla blue. */
	public static void tintFog(Vector4f fog) {
		float s = strength() * 0.92f;
		if (s <= 0.01f) return;
		int c = style() == CUSTOM ? module.b.v : style() == NONE ? module.plain.v : STYLES[style()].fog;
		c = Theme.mix(c | 0xFF000000, 0xFFB8D4F6, brightness());
		float rain = storm(false);
		c = Theme.mix(c, Theme.mix(0xFF50565F, 0xFF202329, storm(true)), rain * 0.8f * (style() == NONE ? 0 : 1));
		fog.x += ((c >> 16 & 255) / 255f - fog.x) * s;
		fog.y += ((c >> 8 & 255) / 255f - fog.y) * s;
		fog.z += ((c & 255) / 255f - fog.z) * s;
	}

	private static void draw() {
		if (!pending) return;
		pending = false;
		float t = Scene.time(), dt = Math.clamp(t - lastTime, 0, 0.1f);
		lastTime = t;
		SkyModule m = module;
		if (shown != style()) {
			previous = shown;
			shown = style();
			fade = previous < 0 || !Anim.enabled ? 1 : 0;
		}
		fade = Math.min(1, fade + dt / 1.2f);
		Scene s = SCENE;
		clock += dt * m.speed.f();
		s.clock.set(clock, strength(), dev.fgf.look.Crown.dark() > 0.01f ? dev.fgf.look.Crown.sky() : m.pattern.f(), m.life.f());
		if (m.music.v) s.music.set(Beat.beat, Beat.loud, Beat.bass, Beat.treble).mul(m.beat.f() / 100);
		else s.music.set(0);
		var level = net.minecraft.client.Minecraft.getInstance().level;
		s.view.set(brightness(), storm(false), storm(true), module.weather.v && level != null && ((dev.fgf.mixin.SkyFlashInvoker) level).fgf$flash() > 0 ? 1 : 0);
		if (state != null) {
			// the sky is turned as a whole, sun and moon are turned back so they stay where the game has them
			float back = (float) -Math.toRadians(m.turn.f()), cos = (float) Math.cos(back), sin = (float) Math.sin(back);
			float sx = (float) -Math.sin(state.sunAngle), mx = (float) -Math.sin(state.moonAngle);
			s.sun.set(sx * cos, (float) Math.cos(state.sunAngle), -sx * sin, daylight());
			s.moon.set(mx * cos, (float) Math.cos(state.moonAngle), -mx * sin, state.moonPhase.index() / 8f);
		}
		s.show.set(m.stars.v ? 1 : 0, m.constellations.v ? 1 : 0, m.shooting.v ? 1 : 0, m.bodies.v ? 1 : 0);
		Scene.argb(s.a, shown == NONE ? m.plain.v : m.a.v);
		Scene.argb(s.b, m.b.v);
		Scene.argb(s.c, m.c.v);
		if (fade < 1 && previous >= 0) {
			pass(previous, s);
			s.clock.y *= Anim.inOut(fade);
		}
		pass(shown, s);
	}

	private static float clock = 20;

	private static void pass(int style, Scene s) {
		var target = Minecraft.getInstance().getMainRenderTarget();
		var ubo = s.upload();
		GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(RenderSystem.getModelViewMatrix()).rotateY((float) Math.toRadians(module.turn.f())), WHITE, ZERO, IDENTITY);
		try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "fgf sky", target.getColorTextureView(), OptionalInt.empty(),
				target.getDepthTextureView(), OptionalDouble.empty())) {
			p.setPipeline(pipeline(style, true));
			RenderSystem.bindDefaultUniforms(p);
			p.setUniform("DynamicTransforms", transforms);
			p.setUniform("FgfScene", ubo);
			p.draw(0, 3);
		}
	}

	// ---- preview cards ----

	private static final Scene.Target[] CARDS = new Scene.Target[STYLES.length];

	/** A calm picture for graphics drivers that refuse the shader of a sky. */
	private static void plainCard(Ui u, int style, float x, float y, float w, float h) {
		int low = style == CUSTOM ? module.b.v | 0xFF000000 : style == NONE ? module.plain.v | 0xFF000000 : STYLES[style].fog | 0xFF000000, high = style == CUSTOM ? module.a.v | 0xFF000000 : style == NONE ? low : Theme.mix(low, 0xFF04040C, 0.72f);
		for (int i = 0; i < 16; i++) u.rect(x, y + h * i / 16, w, h / 16 + 0.5f, 0, Theme.mix(high, low, i / 15f));
		for (int i = 0; i < 14 && style != NONE; i++) u.rect(x + (i * 0.618f % 1) * w, y + (i * 0.755f % 1) * h * 0.7f, 1, 1, 0.5f, 0xB0FFFFFF);
	}

	private static void card(int style, float time) {
		if (CARDS[style] == null) CARDS[style] = new Scene.Target("fgf sky card " + style, 256, 144);
		CARD.clock.set(time, 1, module.pattern.f(), 0.6f);
		CARD.show.set(1, style == 0 || style == 12 ? 1 : 0, 0, style == 16 ? 1 : 0);
		CARD.moon.set(0.25f, 0.5f, -0.83f, 0);
		Scene.argb(CARD.a, style == NONE ? module.plain.v : module.a.v);
		Scene.argb(CARD.b, module.b.v);
		Scene.argb(CARD.c, module.c.v);
		CARD.view.set(16 / 9f, 0.62f, style == 6 ? 0.22f : 0.60f, -1);
		var ubo = CARD.upload();
		try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "fgf sky card", CARDS[style].view, OptionalInt.empty())) {
			p.setPipeline(pipeline(style, false));
			p.setUniform("FgfScene", ubo);
			p.draw(0, 3);
		}
	}

	/** The chosen sky as a moving picture, for the settings. */
	public static void preview(Ui u, float x, float y, float w, float h) {
		int i = module.style.v;
		if (!dev.fgf.menu.Scenes.works(pipeline(i, false))) {
			plainCard(u, i, x, y, w, h);
			return;
		}
		card(i, 24 + u.time * module.speed.f());
		float high = w * 9 / 16;
		u.image(CARDS[i].view, x, y - Math.max(0, high - h) * 0.5f, w, high, 0, 0xFFFFFFFF);
	}

	public static final class Gallery implements Page {
		/** First card: the sky of the game, which means this module is off. */
		private static void vanilla(Ui u, float x, float y, float w, float h) {
			boolean over = u.over(x, y, w, h), sel = !module.enabled();
			float ph = w * 9 / 16 - 2;
			u.rect(x, y, w, h, Theme.R, Theme.glass(0xE0));
			for (int i = 0; i < 12; i++) u.rect(x + 2, y + 2 + ph * i / 12, w - 4, ph / 12 + 0.4f, 0, Theme.mix(0xFF6E9FF5, 0xFFC4DAFF, i / 11f));
			u.rect(x + w * 0.70f, y + ph * 0.18f, w * 0.12f, w * 0.12f, 0, 0xFFFFFBE0);
			for (float[] c : new float[][]{{0.10f, 0.28f, 0.34f}, {0.18f, 0.22f, 0.16f}, {0.48f, 0.52f, 0.40f}, {0.56f, 0.46f, 0.18f}}) u.rect(x + w * c[0], y + ph * c[1], w * c[2], ph * 0.10f, 0, 0xE8FFFFFF);
			u.rect(x + 2, y + 2 + ph * 0.86f, w - 4, ph * 0.14f, 0, 0xFF6A9B45);
			u.ring(x, y, w, h, Theme.R, sel ? 1.3f : 0.7f, sel || over ? Theme.accent : Theme.LINE);
			u.text(SdfFont.BOLD, T.t("Minecraft sky"), x + 9, y + h - 17, 9, Theme.TEXT);
			if (over) u.tip(x, y, w, h, T.t("The normal sky of the game with its own clouds"));
			if (u.hot(Ui.id("sky-vanilla", 0), x, y, w, h)) {
				module.setEnabled(false);
				Toasts.show("sky", T.t("Minecraft sky"), Theme.accent);
				u.click();
			}
		}

		@Override
		public String title() {
			return "Gallery";
		}

		@Override
		public void draw(Ui u, float x, float y, float w, float h) {
			int cols = Math.max(2, (int) (w / 172));
			float gap = 9, cw = (w - 8 - (cols - 1) * gap) / cols, ch = cw * 9 / 16 + 23;
			int rows = (STYLES.length + cols) / cols, made = 0;
			float off = u.scroll(Ui.id("skies", 0), x, y, w, h, rows * (ch + gap));
			u.scissor(x - 6, y - 4, w + 6, h + 4);
			vanilla(u, x, y - off, cw, ch);
			for (int i = 0; i < STYLES.length; i++) {
				float cx = x + ((i + 1) % cols) * (cw + gap), cy = y + ((i + 1) / cols) * (ch + gap) - off;
				if (cy > y + h || cy + ch < y) continue;
				int id = Ui.id("sky", i);
				boolean over = u.over(cx, cy, cw, ch), sel = module.style.v == i && module.enabled();
				boolean works = dev.fgf.menu.Scenes.works(pipeline(i, false));
				if (works && CARDS[i] == null && made++ < 3) card(i, 24);
				else if (works && CARDS[i] != null && (over || i == NONE || i == CUSTOM)) card(i, 24 + u.time);
				if (u.hot(id, cx, cy, cw, ch)) {
					module.setEnabled(true);
					module.pick(i);
					u.click();
				}
				float hov = Anim.clamp01(u.follow(id, over || u.focused(id) ? 1 : 0, false)), lift = 2 * hov;
				if (hov > 0.01f || sel) u.glow(cx, cy - lift + 2, cw, ch, Theme.R, 12, Theme.alpha(sel ? Theme.accent : Theme.accent, sel ? 0.45f : 0.35f * hov));
				u.rect(cx, cy - lift, cw, ch, Theme.R, Theme.glass(0xE0));
				if (!works) plainCard(u, i, cx + 2, cy - lift + 2, cw - 4, cw * 9 / 16 - 2);
				else if (CARDS[i] != null) u.image(CARDS[i].view, cx + 2, cy - lift + 2, cw - 4, cw * 9 / 16 - 2, Theme.R - 2, 0xFFFFFFFF);
				u.ring(cx, cy - lift, cw, ch, Theme.R, sel ? 1.3f : 0.7f, sel ? Theme.accent : Theme.LINE);
				u.text(SdfFont.BOLD, T.t(STYLES[i].name), cx + 9, cy - lift + ch - 17, 9, Theme.TEXT);
				if (over) u.tip(cx, cy, cw, ch, T.t(STYLES[i].desc));
			}
			u.endScissor();
		}
	}
}
