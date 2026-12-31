package dev.fgf.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.fgf.FgfClient;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.ui.Theme;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;

import java.util.OptionalInt;

/** Two effects that bend the finished picture: the glass hand and waves that run out from a hit. */
public final class Lens {
	private static RenderPipeline pipe(String name, String... samplers) {
		return builder(name, samplers).build();
	}

	private static RenderPipeline.Builder builder(String name, String... samplers) {
		var b = RenderPipeline.builder().withLocation(FgfClient.id("pipeline/" + name)).withVertexShader(FgfClient.id("core/scene")).withFragmentShader(FgfClient.id("core/" + name))
				.withUniform("FgfScene", UniformType.UNIFORM_BUFFER).withCull(false).withDepthWrite(false).withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
				.withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES);
		for (String s : samplers) b.withSampler(s);
		return b;
	}

	/** One for every level of Card. */
	private static final RenderPipeline[] HANDS = new RenderPipeline[3];

	static {
		for (int i = 0; i < 3; i++) {
			var b = builder("hand", "Behind", "Hand", "Depth").withLocation(FgfClient.id("pipeline/hand_" + i)).withShaderDefine("DETAIL", i);
			HANDS[i] = (i == 0 ? b : b.withSampler("Near")).build();
		}
	}

	/** The best form that this card and its driver can do. */
	private static RenderPipeline hands() {
		int i = Card.level();
		while (i > 0 && !dev.fgf.menu.Scenes.works(HANDS[i])) i--;
		return HANDS[i];
	}

	private static final RenderPipeline NEAR = pipe("hand_near", "Depth"), RIPPLE = pipe("ripple", "Picture"), STUFF = pipe("stuff");
	private static final Scene SCENE = new Scene();
	private static Scene.Target behind, front, near;
	public static GlassHand hand;
	public static Ripples ripples;

	private Lens() {
	}

	public static void register(java.util.function.Consumer<Module> add) {
		add.accept(hand = new GlassHand());
		add.accept(ripples = new Ripples());
	}

	public static int compile() {
		var d = RenderSystem.getDevice();
		return (hands() == HANDS[Card.level()] ? 0 : 1) + (d.precompilePipeline(NEAR).isValid() ? 0 : 1) + (d.precompilePipeline(RIPPLE).isValid() ? 0 : 1) + (d.precompilePipeline(STUFF).isValid() ? 0 : 1);
	}

	private static Scene.Target copy(Scene.Target old) {
		var main = Minecraft.getInstance().getMainRenderTarget();
		if (old == null || old.width != main.width || old.height != main.height) {
			if (old != null) old.close();
			old = new Scene.Target("fgf lens", main.width, main.height);
		}
		RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(main.getColorTexture(), old.texture, 0, 0, 0, 0, 0, main.width, main.height);
		return old;
	}

	private static Scene.Target stuff;
	private static long made;

	/** A material of the glass hand as a picture of 512 x 128, painted anew at most 60 times a second. */
	public static com.mojang.blaze3d.textures.GpuTextureView stuff(int kind, int first, int second, float rainbow, float speed, float size) {
		if (stuff == null) stuff = new Scene.Target("fgf stuff", 512, 128);
		long now = System.nanoTime();
		if (now - made < 16_000_000) return stuff.view;
		made = now;
		SCENE.clock.set(Scene.time(), 0, 1, 1);
		SCENE.sun.set(kind, 1, speed, 1);
		SCENE.show.set(0, rainbow, 0, 0);
		SCENE.music.set(size, 0, 0, 0);
		Scene.argb(SCENE.a, first);
		Scene.argb(SCENE.b, second);
		SCENE.view.set(4, 1, 0, 1);
		var ubo = SCENE.upload();
		try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "fgf stuff", stuff.view, OptionalInt.empty())) {
			p.setPipeline(STUFF);
			p.setUniform("FgfScene", ubo);
			p.draw(0, 3);
		}
		return stuff.view;
	}

	public static final class GlassHand extends Module {
		public final Setting.Choice kind = choice("kind", "Material", 12, "Clear glass", "Fog", "Star cloud", "Energy", "Frosted glass",
				"Galaxy", "Liquid chrome", "Deep water", "Cut crystal", "Lightning", "Hologram", "Aurora", "Plasma crystal", "Lava", "Circuit", "Black hole");
		private final Setting.Num solid = num("solid", "How solid", 5, 0, 90, 5, "%"), bend = num("bend", "Bending", 100, 0, 200, 10, "%"), light = num("light", "Brightness", 100, 40, 180, 5, "%"),
				fog = num("fog", "Effect inside", 95, 0, 100, 5, "%"), speed = num("speed", "Speed", 1, 0, 4, 0.1, "x"), rim = num("rim", "Edge width", 1, 0.3, 3, 0.1, "x"), glow = num("glow", "Glow around it", 55, 0, 100, 5, "%");
		private final Setting.Color a = color("a", "Colour below", 0xFF1F6BFF), b = color("b", "Colour above", 0xFF62E0FF);
		private final Setting.Num pattern = num("pattern", "Pattern size", 100, 40, 250, 10, "%"), line = num("line", "Outline", 70, 0, 100, 5, "%"), thick = num("thick", "Outline width", 1, 0.5, 6, 0.5, "x"),
				flames = num("flames", "Flames", 0, 0, 100, 5, "%"), sparks = num("sparks", "Sparks", 35, 0, 100, 5, "%"), sweep = num("sweep", "Light sweep", 50, 0, 100, 5, "%"),
				scan = num("scan", "Scan lines", 0, 0, 100, 5, "%"), rainbow = num("rainbow", "Rainbow colours", 0, 0, 100, 5, "%"), folds = num("folds", "Lines on the edges of the faces", 90, 0, 100, 5, "%");
		private final Setting.Color edge = color("edge", "Outline colour", 0xFFFFFFFF);
		private boolean taken;

		GlassHand() {
			super("glass_hand", "Glass hands", Category.COSMETICS, Cost.MEDIUM, Risk.SAFE, false, "Your hand and the item in it become glass, fog, a star cloud or energy. First person only, other players see nothing of it.");
			group("Effects");
		}

		/** The world without the hand. */
		public void before() {
			var mc = Minecraft.getInstance();
			taken = on() && mc.options.getCameraType().isFirstPerson() && !mc.options.hideGui && !Skies.shaderPack.getAsBoolean() && !dev.fgf.look.Finale.filming();
			if (taken) behind = copy(behind);
		}

		/** True when the hand has to be on the picture now. */
		public boolean wants() {
			return taken;
		}

		public void after() {
			if (!taken) return;
			taken = false;
			front = copy(front);
			var main = Minecraft.getInstance().getMainRenderTarget();
			SCENE.clock.set(Scene.time(), solid.f() / 100, bend.f() / 100, light.f() / 100);
			SCENE.sun.set(kind.v, fog.f() / 100, speed.f(), rim.f());
			SCENE.moon.set(glow.f() / 100, line.f() / 100, thick.f(), flames.f() / 100);
			SCENE.show.set(sparks.f() / 100, rainbow.f() / 100, scan.f() / 100, sweep.f() / 100);
			SCENE.music.set(100 / pattern.f(), folds.f() / 100, 0, 0);
			Scene.argb(SCENE.c, edge.v);
			Scene.argb(SCENE.a, a.v);
			Scene.argb(SCENE.b, b.v);
			SCENE.view.set((float) main.width / main.height, 1, 0, 1);
			var ubo = SCENE.upload();
			var smooth = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
			var sharp = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
			var hands = hands();
			if (hands != HANDS[0]) {
				int w = (main.width + 15) / 16, h = (main.height + 15) / 16;
				if (near == null || near.width != w || near.height != h) {
					if (near != null) near.close();
					near = new Scene.Target("fgf hand near", w, h);
				}
				try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "fgf hand near", near.view, OptionalInt.empty())) {
					p.setPipeline(NEAR);
					p.setUniform("FgfScene", ubo);
					p.bindTexture("Depth", main.getDepthTextureView(), sharp);
					p.draw(0, 3);
				}
			}
			try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "fgf hand", main.getColorTextureView(), OptionalInt.empty())) {
				p.setPipeline(hands);
				if (hands != HANDS[0]) p.bindTexture("Near", near.view, sharp);
				p.setUniform("FgfScene", ubo);
				p.bindTexture("Behind", behind.view, smooth);
				p.bindTexture("Hand", front.view, smooth);
				p.bindTexture("Depth", main.getDepthTextureView(), sharp);
				p.draw(0, 3);
			}
		}
	}

	public static final class Ripples extends Module {
		private final Setting.Num power = num("power", "Strength", 70, 10, 200, 10, "%"), size = num("size", "Size", 70, 20, 200, 10, "%"), time = num("time", "Length", 0.55, 0.2, 2, 0.05, " s"),
				wide = num("wide", "Ring width", 100, 30, 250, 10, "%"), split = num("split", "Colour split", 30, 0, 100, 5, "%"), shine = num("shine", "Light on the ring", 18, 0, 80, 2, "%");
		private final Setting.Color color = color("color", "Colour", 0xFFE6E0FF);
		private final Setting.Bool hit = bool("hit", "On your hits", true), land = bool("land", "On landing", true), crystal = bool("crystal", "On exploding crystals", true), totem = bool("totem", "On a totem", true);
		/** x, y, z, start, strength, 1 = at the crosshair. */
		private final double[][] waves = new double[5][6];
		private final Vector4f[] slots = {SCENE.a, SCENE.b, SCENE.c, SCENE.moon, SCENE.show};
		private int next;
		private boolean ground = true;
		private double fall;

		Ripples() {
			super("ripples", "Hit ripples", Category.COSMETICS, Cost.LOW, Risk.SAFE, false, "A wave like in water runs out from the crosshair when you hit, and from landings, crystals and totems. Only the picture bends.");
			group("Effects");
			for (double[] w : waves) w[3] = -100;
			AttackEntityCallback.EVENT.register((player, level, h, entity, r) -> {
				if (hit.v && level.isClientSide() && player == Minecraft.getInstance().player) add(null, 1);
				return InteractionResult.PASS;
			});
			ClientEntityEvents.ENTITY_UNLOAD.register((e, level) -> {
				var p = Minecraft.getInstance().player;
				if (crystal.v && e instanceof EndCrystal && p != null && level == Minecraft.getInstance().level && e.distanceToSqr(p) < 20 * 20) add(e.position().add(0, 1, 0), 1.3f);
			});
		}

		/** at null: from the crosshair. */
		public void add(Vec3 at, float strength) {
			if (!on()) return;
			double[] w = waves[next = (next + 1) % waves.length];
			w[5] = at == null ? 1 : 0;
			if (at != null) {
				w[0] = at.x;
				w[1] = at.y;
				w[2] = at.z;
			}
			w[3] = Scene.time();
			w[4] = strength;
		}

		public void totem(Vec3 at) {
			if (totem.v) add(at, 1.6f);
		}

		@Override
		public void tick() {
			var mc = Minecraft.getInstance();
			var p = mc.player;
			if (p == null) return;
			boolean g = p.onGround();
			if (g && !ground && land.v && fall < -0.55 && !mc.options.getCameraType().isFirstPerson()) add(p.position(), (float) Math.min(1.5, -fall));
			ground = g;
			fall = p.getDeltaMovement().y;
		}

		/** Before the interface is drawn, so texts and numbers stay sharp. */
		public void draw() {
			var mc = Minecraft.getInstance();
			if (!on() || mc.level == null || dev.fgf.look.Finale.filming()) return;
			boolean any = false;
			for (int i = 0; i < waves.length; i++) {
				double[] w = waves[i];
				float age = (Scene.time() - (float) w[3]) / time.f();
				slots[i].set(0, 0, 0, 0);
				if (age < 0 || age >= 1) continue;
				float x = 0, y = 0, near = 1;
				if (w[5] == 0) {
					var s = Project.screen(w[0], w[1], w[2], 2, 2);
					if (s == null) continue;
					x = s.x - 1;
					y = 1 - s.y;
					near = Mth.clamp(6 / Math.max(3, s.z), 0.2f, 1.4f);
				}
				slots[i].set(x, y, age, (float) w[4] * power.f() / 100 * near);
				any = true;
			}
			if (!any) return;
			front = copy(front);
			var main = mc.getMainRenderTarget();
			SCENE.clock.set(0.11f * wide.f() / 100, split.f() / 100, shine.f() / 100, 0);
			SCENE.sun.set(0, 0, 0, 0.9f * size.f() / 100);
			Scene.argb(SCENE.music, color.v);
			SCENE.view.set((float) main.width / main.height, 1, 0, 1);
			var ubo = SCENE.upload();
			try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "fgf ripple", main.getColorTextureView(), OptionalInt.empty())) {
				p.setPipeline(RIPPLE);
				p.setUniform("FgfScene", ubo);
				p.bindTexture("Picture", front.view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
				p.draw(0, 3);
			}
		}
	}
}
