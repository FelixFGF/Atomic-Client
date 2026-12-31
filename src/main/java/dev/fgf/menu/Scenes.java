package dev.fgf.menu;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.fgf.FgfClient;
import dev.fgf.audio.Beat;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import dev.fgf.render.Scene;
import dev.fgf.ui.Anim;
import dev.fgf.ui.OverlayScreen;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Season;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;
import net.minecraft.client.Minecraft;

import java.util.OptionalInt;

/** Animated backgrounds of the menu. Drawn once per frame into the empty frame, before the interface and its glass. */
public final class Scenes extends Module implements OverlayScreen.Custom {
	public record Info(String name, String desc) {
	}

	public static final Info[] ALL = {
			new Info("Atomic galaxy", "The atom floats through a star cloud"),
			new Info("Red storm", "Lightning over black mountains"),
			new Info("Sakura", "Blossoms, a red gate and a quiet lake"),
			new Info("Black hole", "Starlight bends around the dark"),
			new Info("Northern lights", "Curtains of light above the ice"),
			new Info("Neon city", "Night drive towards the sun"),
			new Info("Christmas village", "Snow, warm windows and a big tree"),
			new Info("New Year by the river", "Fireworks over a city and its mirror in the water"),
			new Info("Ice cave", "Deep blue ice, lit from below"),
			new Info("Night harbour", "Cyan lamps on wet ground"),
	};
	public static Scenes module;
	private static final RenderPipeline[] PIPES = new RenderPipeline[ALL.length];
	private static final RenderPipeline QUIT = pipe("quit", 0);
	private static final RenderPipeline CHANGE = RenderPipeline.builder().withLocation(FgfClient.id("pipeline/change")).withVertexShader(FgfClient.id("core/scene")).withFragmentShader(FgfClient.id("core/change"))
			.withUniform("FgfScene", UniformType.UNIFORM_BUFFER).withSampler("Frame").withBlend(com.mojang.blaze3d.pipeline.BlendFunction.TRANSLUCENT).withCull(false).withDepthWrite(false)
			.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES).build();
	private static final Scene SCENE = new Scene();

	public final Setting.Choice scene = choice("scene", "Scene", Season.scene(Season.at(java.time.LocalDate.now())), java.util.Arrays.stream(ALL).map(Info::name).toArray(String[]::new));
	private final Setting.Bool closing = bool("closing", "Animation when closing the game", true);
	private final Setting.Choice ending = choice("closing_look", "How the picture closes", 0, "Classic", "Atom");
	private final Setting.Choice farewell = choice("farewell", "Sound when closing", 0, "Power down", "Glitch", "Implosion", "Silent");
	private final Setting.Num farewellVolume = num("farewell_volume", "Volume when closing", 70, 0, 100, 5, "%");
	public final Setting.Num fps = num("fps", "Frame limit in the menu", 120, 30, 240, 10, " FPS");
	public final Setting.Bool title = bool("title", "Own title screen", true);
	public final Setting.Bool loading = bool("loading", "Own loading screens", true);
	public final Setting.Choice motion = choice("motion", "Motion", 2, "Off", "Calm", "Full");
	private final Setting.Bool own = bool("own_picture", "Own picture instead (config/atomic-client/menu.png)", false);
	/** For PCs on which the moving scenes look wrong or crawl. */
	final Setting.Bool still = bool("still", "Still picture instead of the moving scene (for PCs without a graphics card)", false);
	public final Setting.Bool floats = bool("floats", "Figure floats", true);
	private final Setting.Num quality = num("quality", "Resolution of the scene", 100, 40, 100, 10, "%");
	private final Setting.Bool mouse = bool("mouse", "Scene follows the mouse", true);
	private static boolean wanted, grab, trial;
	private static float zoom = 1, mx, my, clock, pan;
	/** Where the camera of the scene looks: -1 left, 1 right. It glides there. */
	static float side;
	private static long last;
	private static Scene.Target frame, low;
	/** Start of the closing effect, 0 = not closing. */
	private static long quitting;
	/** Length of the closing effect in seconds. */
	public static float length = 2;

	public Scenes() {
		super("menu", "Menu backgrounds", Category.GENERAL, Cost.LOW, Risk.SAFE, true, "Animated background and own title screen. Here you also choose how the game closes and whether the title screen and the Escape menu are ours or the ones of Minecraft.");
		group("Interface");
		module = this;
		ModButtons.register();
	}

	/** Ours or the ones of the game, and a look at the closing. */
	@Override
	public float inspect(Ui u, float x, float y, float w) {
		String[] from = {"Atomic", "Minecraft"};
		for (int i = 0; i < 2; i++) {
			boolean first = i == 0;
			u.text(SdfFont.TEXT, T.t(first ? "Title screen" : "Escape menu"), x, y + 4 + i * 24, 9.5f, Theme.TEXT);
			int pick = u.choice(Ui.id("menu-from", i * 8), from, (first ? on() && title.v : PauseMenu.style.on()) ? 0 : 1, x, y + i * 24, w);
			if (pick >= 0) ModButtons.use(first, pick == 0);
		}
		if (u.button(Ui.id("menu-closing", 0), T.t("Show the closing animation"), "play", x, y + 52, w, 24, true)) preview();
		return 86;
	}

	@Override
	public boolean both() {
		return true;
	}

	private static RenderPipeline pipe(String shader, int n) {
		return RenderPipeline.builder().withLocation(FgfClient.id("pipeline/" + shader + n)).withVertexShader(FgfClient.id("core/scene")).withFragmentShader(FgfClient.id("core/" + shader))
				.withShaderDefine("SCENE", n).withUniform("FgfScene", UniformType.UNIFORM_BUFFER).withSampler("Frame").withCull(false).withDepthWrite(false)
				.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES).build();
	}

	private static RenderPipeline scene(int n) {
		return PIPES[n] == null ? PIPES[n] = pipe("menu", n) : PIPES[n];
	}

	public static int compileAll() {
		int bad = (RenderSystem.getDevice().precompilePipeline(QUIT).isValid() ? 0 : 1) + (RenderSystem.getDevice().precompilePipeline(CHANGE).isValid() ? 0 : 1);
		for (int i = 0; i < ALL.length; i++) if (!RenderSystem.getDevice().precompilePipeline(scene(i)).isValid()) bad++;
		return bad;
	}

	/** Asks for the scene in this frame. */
	public static void show(float want) {
		wanted = module.on();
		long now = Anim.now();
		float dt = Math.min(0.1f, (now - lastShow) / 1e9f);
		lastShow = now;
		zoom += (want - zoom) * (Anim.enabled ? 1 - (float) Math.exp(-dt * 4.5f) : 1);
	}

	private static long lastShow;
	/** The flight of the camera: kind of passage (1 worlds, 2 servers, 3 friends, 4 wardrobe, 5 mods, 6 options), how far it is, where it is going, the shock ring. */
	private static int passKind;
	private static float pass, passTo, shock, shockX, shockY;
	private static final float PASS = 0.4f;

	/** A page asks for the camera to fly to its place (1) or home (0). */
	public static void aim(int kind, float to) {
		if (to > 0) passKind = kind;
		passTo = to;
	}

	/** Short push through the whole scene from this place, in screen shares 0..1. */
	public static void push(float x, float y) {
		if (!Anim.show()) return;
		shock = 1;
		shockX = x * 2 - 1;
		shockY = 1 - y * 2;
	}

	/** A click while the camera flies: it arrives at once. */
	public static void skip() {
		pass = passTo;
	}

	public static boolean moving() {
		return pass != passTo;
	}

	/** Takes the setting into the clock of the interface. */
	public static void motion() {
		if (module != null) Anim.motion = module.motion.v;
	}

	/** True while the flight of the camera is on its way out of the home picture. */
	public static float away() {
		return pass;
	}

	private static float holdA;
	private static Scene.Target held;

	/** After arriving in a world: the scene of the loading screen stays a moment longer and fades out over the world. */
	public static void hold(float alpha) {
		holdA = alpha;
		wanted = module.on();
	}

	public static void quit() {
		if (module == null || !module.closing.v) {
			Minecraft.getInstance().stop();
			return;
		}
		grab = true; // also with animations off, only its own switch stops it
	}

	/** Plays the closing once and stays in the game. */
	public static void preview() {
		trial = grab = true;
	}

	private record Check(boolean ok, long at, int tries) {
	}

	private static final java.util.Map<RenderPipeline, Check> WORKS = new java.util.IdentityHashMap<>();
	private static Object manager;
	private static boolean autoTried;
	/** 0 = nothing, above 1 = part of the closing effect that is drawn without shaders. */
	private static float plain;

	/** False if the graphics driver refuses this shader. The reason is in the log once. */
	public static boolean works(RenderPipeline p) {
		var rm = Minecraft.getInstance().getResourceManager();
		if (rm != manager) { // after a reload of the resources a shader that failed in the middle of it may run
			manager = rm;
			WORKS.clear();
		}
		Check c = WORKS.get(p);
		long now = System.nanoTime();
		if (c != null && (c.ok || c.tries >= 3 || now - c.at < 5_000_000_000L)) return c.ok;
		boolean ok = !broken && RenderSystem.getDevice().precompilePipeline(p).isValid();
		if (!ok && c == null) FgfClient.LOG.warn("Shader {} does not run on this graphics driver, a plain picture is used", p.getLocation());
		WORKS.put(p, new Check(ok, now, c == null ? 1 : c.tries + 1));
		return ok;
	}

	/** No driver of a graphics card: Windows draws on the processor. */
	static boolean weak() {
		var d = RenderSystem.getDevice();
		String card = (d.getRenderer() + " " + d.getVendor()).toLowerCase(java.util.Locale.ROOT);
		for (String s : new String[]{"gdi generic", "llvmpipe", "microsoft basic", "swiftshader", "software rasterizer", "d3d12 (microsoft"}) if (card.contains(s)) return true;
		return false;
	}

	/** True while a still picture of the scene is shown. */
	public static boolean still() {
		return module != null && module.on() && !module.own.v && (module.still.v || weak());
	}

	/** True while the chosen background shows only a plain picture because a shader does not run here. */
	public static boolean failing() {
		return module != null && module.on() && !module.own.v && !still() && (!works(scene(module.scene.v)) || !works(QUIT));
	}

	/**
	 * Tries again, and if the scene still does not run, takes the first one that does.
	 * Returns what to tell the user.
	 */
	public static String repair() {
		autoTried = true;
		WORKS.clear();
		if (!failing()) return T.t("The animated background runs.");
		if (works(QUIT)) for (int i = 0; i < ALL.length; i++) if (works(scene(i))) {
			module.scene.v = i;
			return T.t("This scene does not run on your graphics card. Switched to") + " " + T.t(ALL[i].name()) + ".";
		}
		var d = RenderSystem.getDevice();
		Minecraft.getInstance().keyboardHandler.setClipboard("Atomic Client menu shader report\nGPU: " + d.getRenderer() + "\nVendor: " + d.getVendor() + "\nDriver: " + d.getVersion() + "\nBackend: " + d.getBackendName()
				+ "\nScenes that run: none\nSee latest.log for 'Shader ... does not run'.");
		return T.t("No moving background runs on this graphics card, a still picture is shown. The details are copied for the Discord.");
	}

	/** Once per start, with the first look at the menu: no click needed in the usual case. */
	public static void autoRepair() {
		if (autoTried || !failing()) return;
		String say = repair();
		if (!failing()) dev.fgf.ui.Toasts.info(say);
	}

	/** Only for the tests: behaves as if no shader worked. */
	public static void breakShaders(boolean on) {
		broken = on;
		WORKS.clear();
	}

	private static boolean broken;

	/** Colours for a background without a shader: sky, horizon, ground. */
	private static final int[][] PLAIN = {{0xFF05050F, 0xFF2A2A66, 0xFF0A0A1C}, {0xFF12040A, 0xFF5A1416, 0xFF0A0304}, {0xFF5C4E90, 0xFFF0A8A8, 0xFF5A4868}, {0xFF020206, 0xFF3A1A10, 0xFF050308}, {0xFF04070F, 0xFF125A50, 0xFF1C3444}, {0xFF08041A, 0xFFB0286A, 0xFF120622}, {0xFF050A1E, 0xFF34466E, 0xFF8FA6CC}, {0xFF05060F, 0xFF3A2E50, 0xFF0A0C1A}, {0xFF020A1C, 0xFF0A4A6E, 0xFF03101E}, {0xFF031018, 0xFF0A4A5A, 0xFF020A12}};

	/** Picture for graphics drivers that refuse a scene shader. Called by the screens before they draw. */
	public static void fallback(dev.fgf.ui.Draw d, float w, float h) {
		if (!still() && !failing()) return;
		int n0 = module.scene.v;
		String key = "menu/still" + n0;
		var picture = Pictures.get(key, () -> {
			try (var in = Minecraft.getInstance().getResourceManager().open(FgfClient.id("textures/menu/still" + n0 + ".jpg"))) {
				return in.readAllBytes();
			} catch (java.io.IOException e) {
				return null;
			}
		});
		if (picture != null) { // cover, never stretch
			float a = Pictures.aspect(key), screen = w / h, u = Math.min(1, screen / a), v = Math.min(1, a / screen);
			d.imagePart(picture, 0, 0, w, h, 0, 0xFFFFFFFF, (1 - u) / 2, (1 - v) / 2, (1 + u) / 2, (1 + v) / 2);
			return;
		}
		int[] c = PLAIN[module.scene.v];
		float line = h * 0.68f, time = System.nanoTime() / 1e9f % 3600;
		int n = 48;
		for (int i = 0; i < n; i++) d.rect(0, line * i / n, w, line / n + 0.6f, 0, Theme.mix(c[0], c[1], (float) Math.pow((i + 0.5f) / n, 1.6)));
		for (int i = 0; i < 16; i++) d.rect(0, line + (h - line) * i / 16, w, (h - line) / 16 + 0.6f, 0, Theme.mix(Theme.mix(c[1], c[2], 0.55f), c[2], i / 15f));
		for (int i = 0; i < 110; i++) {
			float x = (i * 0.618034f % 1) * w, y = (i * 0.754877f % 1) * line * 0.9f, s = 0.6f + i % 5 * 0.25f;
			d.rect(x, y, s, s, s / 2, Theme.alpha(0xFFFFFFFF, 0.25f + 0.45f * (float) Math.abs(Math.sin(time * 0.6f + i))));
		}
	}

	/** The closing effect without shaders: the picture folds into a line and goes out. */
	public static void curtain(net.minecraft.client.gui.GuiGraphics g) {
		if (plain < 1) return;
		float t = plain - 1, w = g.guiWidth(), h = g.guiHeight();
		int cover = Math.round(h / 2 * Math.min(1, t / 0.7f));
		g.fill(0, 0, (int) w, cover, 0xFF000000);
		g.fill(0, (int) h - cover, (int) w, (int) h, 0xFF000000);
		int half = Math.round(w / 2 * (1 - Math.clamp((t - 0.7f) / 0.25f, 0, 1)));
		if (t > 0.6f) g.fill((int) w / 2 - half, (int) h / 2 - 1, (int) w / 2 + half, (int) h / 2 + 1, 0xFFD0F0FF);
	}

	public static void stay() {
		quitting = 0;
		plain = 0;
		trial = false;
	}

	public static boolean closing() {
		return quitting != 0;
	}

	/** Called before the interface is drawn. */
	public static void draw() {
		var mc = Minecraft.getInstance();
		var main = mc.getMainRenderTarget();
		if (quitting != 0) return; // drawn over everything at the end of the frame
		if (!wanted) return;
		wanted = false;
		if (still()) return; // the screen paints the picture
		if (!module.own.v && !works(scene(module.scene.v)) || !works(QUIT)) return; // the screen paints a plain picture
		long now = Anim.now();
		float dt = Math.min(0.1f, (now - last) / 1e9f);
		last = now;
		clock += Anim.enabled ? dt : 0;
		var shownScreen = mc.screen;
		if (mc.level != null || shownScreen == null || !Anim.show()) pass = passTo = 0;
		else pass += Math.clamp(passTo - pass, -dt / PASS, dt / PASS);
		shock = Math.max(0, shock - dt / 0.55f);
		float amount = Anim.full() ? 1 : 0.5f;
		SCENE.moon.set(passKind, Anim.inOut(pass) * amount, shock * amount, 0);
		SCENE.b.set(shockX, shockY, 0, 0);
		var win = mc.getWindow();
		boolean over = holdA > 0 && mc.level != null;
		float tx = module.mouse.v ? (float) (mc.mouseHandler.xpos() / Math.max(1, win.getScreenWidth())) * 2 - 1 : 0, ty = module.mouse.v ? (float) (mc.mouseHandler.ypos() / Math.max(1, win.getScreenHeight())) * 2 - 1 : 0;
		mx += (Math.clamp(tx, -1, 1) - mx) * Math.min(1, dt * 3);
		my += (Math.clamp(ty, -1, 1) - my) * Math.min(1, dt * 3);
		SCENE.clock.set(clock % 3600, 1, 1, 1);
		SCENE.music.set(Beat.beat, Beat.loud, Beat.bass, Beat.treble);
		SCENE.view.set((float) main.width / main.height, 1 / zoom, 0, 1);
		pan += (side - pan) * (Anim.enabled ? 1 - (float) Math.exp(-dt * 3.2f) : 1);
		SCENE.sun.set(mx + pan * 2.6f, my, 0, 0);
		Scene.argb(SCENE.a, Theme.logo);
		if (over && !module.own.v && works(CHANGE)) {
			held = target(held, main.width, main.height);
			pass(scene(module.scene.v), held.view, art(module.scene.v));
			SCENE.clock.set(0, holdA, 1, 1);
			SCENE.view.set((float) main.width / main.height, 1, 0, 1);
			SCENE.sun.set(0, 5, 0, 0);
			pass(CHANGE, main.getColorTextureView(), held.view);
			holdA = 0;
			return;
		}
		holdA = 0;
		if (module.own.v) {
			var view = Pictures.get("menu/own", () -> {
				try {
					return java.nio.file.Files.readAllBytes(dev.fgf.core.Config.dir().resolve("menu.png"));
				} catch (java.io.IOException e) {
					return null;
				}
			});
			if (view != null) {
				SCENE.clock.set(-1, 1, 1, 1);
				float a = Pictures.aspect("menu/own"), screen = SCENE.view.x;
				SCENE.sun.set(Math.min(1, screen / a), Math.min(1, a / screen), 1, 0); // cover, never stretch
				pass(QUIT, main.getColorTextureView(), view);
				return;
			}
		}
		if (module.quality.v >= 100) {
			pass(scene(module.scene.v), main.getColorTextureView(), art(module.scene.v));
			return;
		}
		int w = Math.max(1, (int) (main.width * module.quality.f() / 100)), h = Math.max(1, (int) (main.height * module.quality.f() / 100));
		low = target(low, w, h);
		pass(scene(module.scene.v), low.view, art(module.scene.v));
		SCENE.clock.set(-1, 1, 1, 1); // plain copy
		SCENE.sun.set(1, 1, 0, 0);
		pass(QUIT, main.getColorTextureView(), low.view);
	}

	/** The rendered picture of the two scenes that were made in Blender, null for the drawn ones and while it loads. */
	private static com.mojang.blaze3d.textures.GpuTextureView art(int scene) {
		String name = scene == 2 ? "cherry" : scene == 6 ? "christmas" : null;
		if (name == null) return null;
		return Pictures.get("menu/art/" + name, () -> {
			try (var in = Scenes.class.getResourceAsStream("/assets/atomic-client/textures/menu/" + name + ".png")) {
				return in == null ? null : in.readAllBytes();
			} catch (java.io.IOException e) {
				return null;
			}
		});
	}

	private static Scene.Target target(Scene.Target t, int w, int h) {
		if (t != null && t.width == w && t.height == h) return t;
		if (t != null) t.close();
		return new Scene.Target("fgf menu", w, h);
	}

	private static Scene.Target shown, old;
	private static boolean filled;

	/** Takes the last finished menu picture as the old one. False if there is none. */
	static boolean keep() {
		if (!filled) return false;
		var t = old;
		old = shown;
		shown = t;
		filled = false;
		return true;
	}

	static void fade(float t, float way, int kind, float x, float y) {
		if (!works(CHANGE)) return;
		var main = Minecraft.getInstance().getMainRenderTarget();
		SCENE.clock.set(t, 1, 1, 1);
		SCENE.view.set((float) main.width / main.height, 1, 0, 1);
		SCENE.sun.set(way, kind, x, y);
		pass(CHANGE, main.getColorTextureView(), old.view);
	}

	private static void close() {
		var mc = Minecraft.getInstance();
		var main = mc.getMainRenderTarget();
		float t = (Anim.now() - quitting) / 1e9f / length;
		if (works(QUIT) && frame != null) {
			SCENE.clock.set(t, 1, 1, 1);
			SCENE.view.set((float) main.width / main.height, 1, 0, 1);
			SCENE.moon.set(module.ending.v, 0, 0, 0);
			pass(QUIT, main.getColorTextureView(), frame.view);
		} else {
			plain = 1 + t; // own screens draw it with rectangles
			if (!(mc.screen instanceof dev.fgf.ui.FgfScreen) || t > 0.9f) RenderSystem.getDevice().createCommandEncoder().clearColorTexture(main.getColorTexture(), 0xFF000000);
		}
		if (t < 1) return;
		if (trial) stay();
		else mc.stop();
	}

	/** Alt+F4 or the cross of the window. True: the effect plays first. A second time closes at once. */
	public static boolean delay() {
		if (module == null || !module.closing.v || closing() || grab) return false;
		quit();
		return true;
	}

	/** Called after the interface was drawn: keeps the last picture for changes and for the closing effect. */
	public static void grab() {
		var mc = Minecraft.getInstance();
		if (quitting != 0) {
			close();
			return;
		}
		filled = mc.level == null && mc.screen != null && quitting == 0 && Anim.show() && module != null;
		if (filled) {
			var m = mc.getMainRenderTarget();
			shown = target(shown, m.width, m.height);
			RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(m.getColorTexture(), shown.texture, 0, 0, 0, 0, 0, m.width, m.height);
		}
		if (!grab) return;
		grab = false;
		var main = Minecraft.getInstance().getMainRenderTarget();
		frame = target(frame, main.width, main.height);
		RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(main.getColorTexture(), frame.texture, 0, 0, 0, 0, 0, main.width, main.height);
		quitting = Anim.now();
		if (module.farewell.v < 3) mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
				net.minecraft.sounds.SoundEvent.createVariableRangeEvent(FgfClient.id("quit." + new String[]{"power", "glitch", "implode"}[module.farewell.v])), 1, module.farewellVolume.f() / 100));
	}

	private static com.mojang.blaze3d.textures.GpuTextureView blank;

	private static void pass(RenderPipeline pipe, com.mojang.blaze3d.textures.GpuTextureView to, com.mojang.blaze3d.textures.GpuTextureView from) {
		if (from == null) {
			if (blank == null) blank = new Scene.Target("fgf blank", 1, 1).view;
			from = blank;
		}
		var ubo = SCENE.upload();
		try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "fgf menu", to, OptionalInt.empty())) {
			p.setPipeline(pipe);
			p.setUniform("FgfScene", ubo);
			p.bindTexture("Frame", from, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			p.draw(0, 3);
		}
	}
}
