package dev.fgf.look;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.fgf.FgfClient;
import dev.fgf.audio.Beat;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.ui.Season;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Emotes only change how a player is drawn: no packet, no movement, no hitbox change. With music and a steady beat they
 * move exactly on it, otherwise at their own calm pace.
 */
public final class Emotes extends Module {
	public static final String[] ORBITS = {"Nothing", "Atomic icons", "Ornaments", "Presents", "Snowflakes", "Notes"};
	private static final String[][] ORBIT_FILES = {{}, {"atom"}, {"ornament"}, {"present_red", "present_green", "present_blue"}, {"snowflake"}, {"note"}};
	public static final List<Emote> ALL = new ArrayList<>();
	public static Emotes module;

	private final KeyMapping key = FgfClient.key("emotes", GLFW.GLFW_KEY_G);
	/** Joins the group emote of the player nearby; the hint on the screen names this key. */
	private final KeyMapping join = FgfClient.key("join_emote", GLFW.GLFW_KEY_J);
	private String joinable = "";
	private final Setting.Choice orbit = choice("orbit", "Circles around cars", 0, "By season", "Nothing", "Atomic icons", "Ornaments", "Presents", "Snowflakes", "Notes");
	private final Setting.Num bounce = num("bounce", "Bounce height", 0.55, 0, 1.4, 0.05, " blocks");
	/** Both looks of every 3D model are shipped. Everybody picks one for the own things, the others see them that way. */
	final Setting.Choice models = choice("models", "Style of my 3D models", 0, "Pixel", "Smooth 3D"), others = choice("models_others", "3D models of other players", 0, "As they chose", "Always pixel", "Always smooth");

	public static boolean pixel() {
		return module == null || models().v == 0;
	}

	/** How the things of another player are shown here, chosen = what this player set. */
	static boolean pixel(boolean chosen) {
		return module.others.v == 0 ? chosen : module.others.v == 1;
	}

	public static Setting.Choice models() {
		return module.models;
	}

	private final Setting.Choice tempo = choice("tempo", "Dances move on", 0, "Automatic", "Every beat", "Every second beat");
	private final Setting.Bool ownPaint = bool("own_paint", "Own car colour", false);
	private final Setting.Color paint = color("paint", "Car colour", 0xFF2F8FE0);
	private final Setting.Bool third = bool("third", "Show me from the front", true);
	private CameraType before;

	public Emotes() {
		super("emotes", "Emotes", Category.COSMETICS, Cost.LOW, Risk.SAFE, true, "Hold G for the wheel. Dances and bouncing cars follow the measured beat of Spotify. Walking ends an emote.");
		group("Emotes");
		module = this;
		net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(FgfClient.id("join_hint"), (g, t) -> {
			var mc = Minecraft.getInstance();
			if (joinable.isEmpty() || mc.options.hideGui || mc.screen != null) return;
			String text = dev.fgf.core.T.t("Press [%s] to join").formatted(join.getTranslatedKeyMessage().getString());
			int w = mc.font.width(text) + 14, x = (g.guiWidth() - w) / 2, y = g.guiHeight() * 2 / 3;
			g.fill(x, y, x + w, y + 16, 0xA0000000);
			g.drawCenteredString(mc.font, text, g.guiWidth() / 2, y + 4, 0xFFFFFFFF);
		});
	}

	int paint() {
		return ownPaint.v ? paint.v | 0xFF000000 : 0;
	}

	int orbit() {
		return orbit.v == 0 ? 1 : orbit.v - 1; // the atoms all year round, baubles only for who picks them
	}

	// ---- playing ----

	/** What can be chosen by hand. The New Year scene belongs to midnight alone. */
	public static List<Emote> choice() {
		if (CHOICE.isEmpty()) {
			for (Emote e : ALL) if (!e.id.equals(Crown.ID) || dev.fgf.social.Progress.owns("emote." + NEW_YEAR)) CHOICE.add(e);
			var order = dev.fgf.core.Config.list("emote_order").asList().stream().map(j -> j.getAsString()).toList();
			// the showpieces lead, then the dances, the vehicles come last; a stable sort keeps the rest as it was
			CHOICE.sort(java.util.Comparator.comparingInt(Emotes::rank));
			// the own order first, emotes that are newer than it stay behind in their usual order
			CHOICE.sort(java.util.Comparator.comparingInt(e -> order.contains(e.id) ? order.indexOf(e.id) : order.size()));
		}
		return CHOICE;
	}

	private static int rank(Emote e) {
		int at = GROUPS.indexOf(e.group);
		// inside a group the new ones stand in front
		return 3 * (at >= 0 ? at : e.group.equals("Rides") ? 100 : 50) + (e.id.equals(FIRST) ? 0 : e.rarity.isEmpty() ? 2 : 1);
	}

	private static final String FIRST = "scuba";

	/** Words the search also finds an emote by. */
	static String words(Emote e) {
		return e.id.equals("t_pose") ? "t pose tpose t-pose" : e.id.equals("squat_kicks") ? "russian dance russentanz hocke hocktanz squat kick" : e.id.equals("airplane") ? "plane flugzeug" : e.id.equals(FIRST) ? "scuba tauchen dive" : e.id.equals("twerk") ? "twerk booty butt shake po hintern wackeln arsch rear" : "";
	}

	private static final List<String> GROUPS = List.of("Ultimate", "Atomic", Showcase.GROUP, "Dances", "Together", "Gestures", "Victory", "Funny", "Dramatic", "Chill", "Troll", "Show", "New Year", "Christmas", "Moods");

	/** What is on the wheel: the first emotes from the start, the new ones when they get a star. The big Atomic emote always. */
	public static boolean starred(Emote e) {
		return e.group.equals("Ultimate") || (e.rarity.isEmpty() || e.id.equals(FIRST)) != flips().contains(new com.google.gson.JsonPrimitive(e.id));
	}

	/** The emotes whose star is not as it was at the start. */
	private static com.google.gson.JsonArray flips() {
		return dev.fgf.core.Config.list("emote_flip");
	}

	private static com.google.gson.JsonArray holes() {
		return dev.fgf.core.Config.list("emote_hole");
	}

	/** An emote the player took off the wheel: its place stays on the wheel, empty. */
	public static boolean hole(Emote e) {
		return !starred(e) && holes().contains(new com.google.gson.JsonPrimitive(e.id));
	}

	static void star(Emote e) {
		if (e.group.equals("Ultimate")) return;
		var id = new com.google.gson.JsonPrimitive(e.id);
		if (!flips().remove(id)) flips().add(id);
		// a place that was emptied by the player stays empty, it does not close up
		if (starred(e)) holes().remove(id);
		else holes().add(id);
		dev.fgf.core.Config.save();
		WHEEL.clear();
	}

	/** An emote was just claimed: it goes on the wheel, so it can be used at once. */
	public static void got(String name) {
		for (Emote e : ALL) if (e.name.equals(name) && !starred(e)) star(e);
		rebuild();
	}

	public static List<Emote> wheel() {
		if (WHEEL.isEmpty()) {
			for (Emote e : choice()) if (starred(e) || hole(e)) WHEEL.add(e);
			// the most asked for dance stands on the first page, right after the big one, until the player sorts the list
			if (!sorted()) for (int i = WHEEL.size() - 1; i > 1; i--) if (WHEEL.get(i).id.equals(FIRST)) WHEEL.add(1, WHEEL.remove(i));
		}
		return WHEEL;
	}

	private static final List<Emote> WHEEL = new ArrayList<>();

	/** The list is made again the next time it is asked for. */
	public static void rebuild() {
		CHOICE.clear();
		WHEEL.clear();
	}

	/** Two emotes change places, in the list and on the wheel. All other places stay. One without a star takes over the star too. */
	static void swap(Emote a, Emote b) {
		if (hole(a)) { // an empty place takes the emote; the place it came from is empty then, if it was on the wheel
			boolean was = starred(b);
			if (!was) star(b);
			if (!was) holes().remove(new com.google.gson.JsonPrimitive(a.id));
			a = swapIn(a, b);
			return;
		}
		if (starred(a) != starred(b)) {
			star(a);
			star(b);
		}
		var list = new ArrayList<>(choice());
		java.util.Collections.swap(list, list.indexOf(a), list.indexOf(b));
		var order = dev.fgf.core.Config.list("emote_order");
		while (!order.isEmpty()) order.remove(0);
		list.forEach(e -> order.add(e.id));
		dev.fgf.core.Config.save();
		rebuild();
	}

	/** Changes the places of two emotes in the list and keeps the order. */
	private static Emote swapIn(Emote a, Emote b) {
		var list = new ArrayList<>(choice());
		java.util.Collections.swap(list, list.indexOf(a), list.indexOf(b));
		var order = dev.fgf.core.Config.list("emote_order");
		while (!order.isEmpty()) order.remove(0);
		list.forEach(e -> order.add(e.id));
		dev.fgf.core.Config.save();
		rebuild();
		return a;
	}

	static boolean sorted() {
		return !dev.fgf.core.Config.list("emote_order").isEmpty();
	}

	/** Back to the order by groups. */
	static void unsort() {
		var order = dev.fgf.core.Config.list("emote_order");
		while (!order.isEmpty()) order.remove(0);
		dev.fgf.core.Config.save();
		rebuild();
	}

	private static final List<Emote> CHOICE = new ArrayList<>();
	private static boolean midnight;

	public static void play(String id) {
		if (id.equals(Crown.ID) && !(midnight && dev.fgf.view.Midnight.allowed() || dev.fgf.social.Progress.owns("emote." + NEW_YEAR))) return;
		var mc = Minecraft.getInstance();
		Emote e = get(id);
		if (e == null || mc.player == null || !module.on()) return;
		var reward = dev.fgf.social.Progress.emoteFor(e.name);
		if (locked(e)) { // a dance of the Atomic Pass, not claimed yet
			dev.fgf.ui.Toasts.info(dev.fgf.core.T.t("Atomic Pass tier") + " " + reward.tier() + ": " + dev.fgf.core.T.t(e.name));
			return;
		}
		begin(e, System.nanoTime());
		Group.meet(id);
	}

	/** Can others come into this emote? Not into one that moves on, a vehicle or the big scenes. */
	public static boolean shared(String id) {
		Emote e = get(id);
		return links(id) && !e.group.equals("Ultimate") && !id.equals(Crown.ID);
	}

	/** Into the emote of another player, at the time it is at. Also one that is still locked here: that player has it. */
	public static void join(java.util.UUID lead, int seat, String id, long since) {
		if (!module.on() || Minecraft.getInstance().player == null || !shared(id)) return;
		begin(get(id), since);
		Wear.own.lead = lead;
		Wear.own.seat = seat;
		Group.faceLead(lead);
	}

	private static void begin(Emote e, long since) {
		var mc = Minecraft.getInstance();
		String id = e.id;
		Wear.own.emote = id;
		Wear.own.lead = null;
		Wear.own.since = since;
		Wear.own.yaw = mc.player.getYRot();
		if (module.before == null) module.before = mc.options.getCameraType();
		if (id.equals(Finale.ID)) Finale.begin();
		else Finale.end();
		if (!e.mobile) mc.options.setCameraType(module.third.v ? CameraType.THIRD_PERSON_FRONT : CameraType.THIRD_PERSON_BACK);
		else if (mc.options.getCameraType().isFirstPerson()) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
	}

	private static final String NEW_YEAR = "Crown of Midnight";

	static boolean locked(Emote e) {
		var reward = dev.fgf.social.Progress.emoteFor(e.name);
		return reward != null && !dev.fgf.social.Progress.owned(reward);
	}

	/** The New Year event plays for everybody, also with the emotes switched off. Being there unlocks it for good. */
	public static void live() {
		dev.fgf.social.Progress.earn("emote." + NEW_YEAR);
		rebuild();
		boolean on = module.on();
		if (!on) module.setEnabled(true);
		midnight = true;
		play(Crown.ID);
		midnight = false;
		module.offAfter = !on;
	}

	private boolean offAfter;

	public static void stop() {
		Finale.end();
		Wear.own.emote = "";
		Wear.own.lead = null;
		if (module.before != null) Minecraft.getInstance().options.setCameraType(module.before);
		module.before = null;
		if (module.offAfter) {
			module.offAfter = false;
			module.setEnabled(false);
		}
	}

	@Override
	protected void onToggle(boolean on) {
		if (!on && Minecraft.getInstance().options != null) stop();
	}

	@Override
	public void tick() {
		Beat.tempo = tempo.v;
		var mc = Minecraft.getInstance();
		if (mc.player == null) {
			if (!Wear.own.emote.isEmpty()) stop();
			return;
		}
		if (mc.screen == null && key.isDown()) mc.setScreen(new EmoteWheel(key));
		joinable = "";
		if (Wear.own.emote.isEmpty() && mc.level != null) for (var other : mc.level.players()) {
			Outfit o = other == mc.player ? null : Wear.of(other);
			if (o != null && other.distanceToSqr(mc.player) < 10 * 10 && (o.emote.startsWith("circle_") || Group.pair(o.emote))) joinable = o.emote;
		}
		while (join.consumeClick()) if (!joinable.isEmpty() && mc.screen == null) play(joinable); // meet() takes their clock and turns to them
		Emote e = get(Wear.own.emote);
		if (e == null) return;
		if (Wear.own.lead != null) { // the circle ends with the one who invited
			Outfit lead = Wear.OTHERS.get(Wear.own.lead);
			if (lead == null || !lead.emote.equals(e.id)) {
				stop();
				return;
			}
		}
		var p = mc.player;
		boolean moved = p.input.keyPresses.forward() || p.input.keyPresses.backward() || p.input.keyPresses.left() || p.input.keyPresses.right() || p.input.keyPresses.jump();
		if (p.hurtTime > 0 || !p.isAlive() || p.isPassenger() || p.isInWater() || p.isSleeping() || p.input.keyPresses.shift() || p.swinging || moved && !e.mobile
				|| e.length > 0 && (System.nanoTime() - Wear.own.since) / 1e9 > e.length) stop();
	}

	/** Cars need a camera that stands further away. */
	public static float camera() {
		Emote e = get(Wear.own.emote);
		return e == null ? 1 : e.camera;
	}

	/** Emotes during which a neighbour can be taken by the hand: not from a car or a board. */
	static boolean links(String id) {
		Emote e = get(id);
		return e != null && !e.mobile && !(e instanceof Ride);
	}

	public static Emote get(String id) {
		for (int i = 0; i < ALL.size(); i++) if (ALL.get(i).id.equals(id)) return ALL.get(i);
		return null;
	}

	// ---- time ----

	/** Where a movement stands. pos counts beats (or calm steps without music). */
	public static final class Move {
		public final float t, frac, hop, sway, hit;
		public final double pos;
		/** 1 = full, falling to 0 while an emote that was just stopped fades out. */
		public float out = 1;
		public final boolean music;
		/** Trick on the skateboard: 0..1, 0 = none, and which one. Set by the jump of the player. */
		public float flip;
		/** The real walk of the player this frame, for emotes you can walk with. */
		public float walkPos, walkSpeed;
		public int trick;

		Move(float t) {
			this(t, Double.NaN);
		}

		/** at = a fixed place in the beats, for pictures and tests; NaN = the real music. */
		Move(float t, double at) {
			this.t = Math.max(0, t); // a group emote may be started a moment before its common time
			music = Beat.steady();
			double p = Double.isNaN(at) ? Beat.dance() : at; // runs on without jumps when the beat gets lost or the song changes
			pos = p;
			frac = (float) (p - Math.floor(p));
			float up = (float) Math.sin(Math.PI * frac);
			hop = up * up; // on the ground exactly on the beat, leaving and landing softly
			sway = (float) Math.cos(Math.PI * p); // left, right, one side per beat
			float ease = Math.min(1, frac / 0.14f);
			hit = (float) Math.exp(-6 * frac) * ease * ease * (3 - 2 * ease); // rises over a moment instead of jumping
		}

		/** 0..1 smooth start. */
		float in(float seconds) {
			float x = Math.min(1, t / seconds);
			return x * x * (3 - 2 * x);
		}
	}

	// ---- one emote ----

	public abstract static class Emote {
		public final String id, name, group;
		/** Common, Rare, Epic or Legendary for the new emotes, empty for the first ones. */
		public String rarity = "";
		/** Free to use, not part of the Atomic Pass. */
		public boolean free;
		float camera = 1, length;
		boolean mobile;

		Emote(String id, String name, String group) {
			this.id = id;
			this.name = name;
			this.group = group;
		}

		/** Limbs. All rotations start at zero. */
		abstract void pose(PlayerModel m, Move v);

		/** Whole body, 0 = feet on the ground, -z = forward. */
		void root(PoseStack p, Move v, Outfit o) {
		}

		void props(PoseStack p, SubmitNodeCollector out, int light, Move v, Outfit o) {
		}
	}

	interface Walk {
		void set(PlayerModel m, Move v, float phase, float speed);
	}

	/** An emote you can walk with: mobile, the legs get the real walk phase and speed (0 = standing still). */
	private static void walker(String id, String name, String group, boolean free, Walk w, Body body) {
		Emote e = make(id, name, group, 0, (m, v) -> w.set(m, v, v.walkPos * 0.6662f, Math.min(1, v.walkSpeed * 3)), body, null);
		e.mobile = true;
		e.free = free;
	}

	static float smoothstep(float x) {
		x = Mth.clamp(x, 0, 1);
		return x * x * (3 - 2 * x);
	}

	static void arm(ModelPart a, float x, float y, float z) {
		a.setRotation(x, y, z);
	}

	static void sit(PlayerModel m, float spread) {
		m.rightLeg.setRotation(-1.45f, spread, 0);
		m.leftLeg.setRotation(-1.45f, -spread, 0);
	}

	private static float deg(float d) {
		return d * Mth.DEG_TO_RAD;
	}

	/** Bouncing body of a car: free fall between two beats, soft squash on landing. */
	private static void ride(PoseStack p, Move v) {
		float h = module.bounce.f() * Mth.lerp(Beat.with, 0.45f, 0.55f + 0.45f * Beat.energy) * v.in(0.6f);
		p.translate(0, h * v.hop, 0);
		p.mulPose(Axis.ZP.rotationDegrees(5.5f * v.sway * v.hop * Math.min(1, h * 3)));
		p.mulPose(Axis.XP.rotationDegrees((6 * v.hop - 2.5f * v.hit) * Math.min(1, h * 3)));
		p.scale(1 + 0.025f * v.hit, 1 - 0.05f * v.hit, 1 + 0.015f * v.hit);
	}

	private static void orbiting(PoseStack p, SubmitNodeCollector out, int light, Move v, Outfit o, float radius, float mid) {
		String[] files = ORBIT_FILES[o.orbit];
		if (files.length == 0) return;
		int n = 12;
		for (int i = 0; i < n; i++) {
			float a = Mth.TWO_PI * i / n + v.t * 0.55f, y = mid + 0.55f * Mth.sin(a * 2 + i) + 0.22f * v.hit * (i % 2 == 0 ? 1 : -1);
			p.pushPose();
			p.translate(Mth.cos(a) * radius, y, Mth.sin(a) * radius);
			if (o.orbit == 1) { // faces outwards and turns around itself against the way it flies
				p.mulPose(Axis.YP.rotation(Mth.HALF_PI - a));
				p.mulPose(Axis.ZP.rotation(-v.t * 3 - i));
			} else p.mulPose(Axis.YP.rotation(v.t * 2.4f + i));
			float s = (o.orbit == 3 ? 0.75f : 1) * v.in(0.8f) * (1 + 0.16f * v.hit);
			p.scale(s, s, s);
			Model3d.get(files[i % files.length]).submit(p, out, light, 0, null);
			p.popPose();
		}
	}

	/** Car or sleigh with a seat outside. */
	private static final class Ride extends Emote {
		final String file;
		final float seatY, seatZ, turn, radius;
		final int style;
		private float seatX;

		/** The seat is beside the middle. */
		Ride at(float x) {
			seatX = x;
			return this;
		}

		Ride(String id, String name, String file, float seatY, float seatZ, int style, float radius) {
			super(id, name, "Rides");
			this.file = file;
			this.seatY = seatY;
			this.seatZ = seatZ;
			this.style = style;
			this.radius = radius;
			this.turn = 0;
			camera = 1.85f;
		}

		/** Never touches the ground and sways a little. */
		private static void hover(PoseStack p, Move v) {
			p.translate(0, 0.28f + 0.05f * Mth.sin(v.t * 1.8f), 0);
			p.mulPose(Axis.ZP.rotationDegrees(4 * Mth.sin(v.t * 0.8f)));
		}

		@Override
		void pose(PlayerModel m, Move v) {
			sit(m, 0.16f);
			m.rightLeg.xRot += 0.10f * v.hop;
			m.leftLeg.xRot += 0.14f * v.hop * (1 + v.sway) / 2;
			m.head.zRot = 0.10f * v.sway;
			if (style == 2) { // at the wheel, one arm on the door from time to time
				float turn = 0.10f * Mth.sin(v.t * 0.9f);
				arm(m.rightArm, -1.12f + turn - 0.12f * v.hop, -0.22f, 0);
				arm(m.leftArm, -1.12f - turn - 0.12f * v.hop, 0.22f, 0);
				m.head.yRot += 0.18f * Mth.sin(v.t * 0.5f);
			} else if (style == 3) { // astride, leaning into the handlebar
				m.rightLeg.setRotation(-0.75f, 0.10f, 0.34f);
				m.leftLeg.setRotation(-0.75f, -0.10f, -0.34f);
				arm(m.rightArm, -1.18f, 0.10f, 0.10f);
				arm(m.leftArm, -1.18f, -0.10f, -0.10f);
				m.head.xRot -= 0.15f;
			} else if (style == 1) { // both hands on the reins
				arm(m.rightArm, -1.05f - 0.25f * v.hop, -0.25f, 0);
				arm(m.leftArm, -1.05f - 0.25f * v.hop, 0.25f, 0);
			} else {
				arm(m.leftArm, 0.45f, 0, -0.42f); // leans back on one hand
				arm(m.rightArm, -2.75f + 0.12f * v.hop, 0, 0.35f + 0.42f * v.sway); // waves on the beat
			}
		}

		@Override
		void root(PoseStack p, Move v, Outfit o) {
			ride(p, v);
			if (style == 3) hover(p, v);
			p.translate(seatX, seatY - 0.70f, seatZ);
			if (style == 3) p.mulPose(Axis.XP.rotationDegrees(-9));
		}

		@Override
		void props(PoseStack p, SubmitNodeCollector out, int light, Move v, Outfit o) {
			float h = module.bounce.f() * v.hop;
			PlayerLook.shadow(p, out, 2.5f, 0.62f - 0.25f * Math.min(1, h));
			p.pushPose();
			ride(p, v);
			if (style == 3) hover(p, v);
			float s = v.in(0.35f);
			p.scale(s, s, s);
			Model3d.get(file).submit(p, out, light, o.paint, (part, q) -> {
				if (part.startsWith("wheel")) q.mulPose(Axis.XP.rotationDegrees(-v.t * 90));
				else if (part.startsWith("ring")) q.mulPose(Axis.XP.rotationDegrees(-v.t * 260));
				else if (part.equals("dish")) q.mulPose(Axis.YP.rotationDegrees(v.t * 50));
			});
			p.popPose();
			orbiting(p, out, light, v, o, radius, 1.35f);
		}
	}

	interface Limbs {
		void set(PlayerModel m, Move v);
	}

	interface Body {
		void set(PoseStack p, Move v);
	}

	interface Props {
		void draw(PoseStack p, SubmitNodeCollector out, int light, Move v, Outfit o);
	}

	static Emote make(String id, String name, String group, float length, Limbs limbs, Body body, Props props) {
		Emote e = new Emote(id, name, group) {
			@Override
			void pose(PlayerModel m, Move v) {
				limbs.set(m, v);
			}

			@Override
			void root(PoseStack p, Move v, Outfit o) {
				if (body != null) body.set(p, v);
			}

			@Override
			void props(PoseStack p, SubmitNodeCollector out, int light, Move v, Outfit o) {
				if (props != null) props.draw(p, out, light, v, o);
			}
		};
		e.length = length;
		ALL.add(e);
		return e;
	}

	static void at(PoseStack p, SubmitNodeCollector out, int light, Move v, String file, float x, float y, float z, float yaw, float scale, Model3d.Rig rig) {
		p.pushPose();
		p.translate(x, y, z);
		p.mulPose(Axis.YP.rotationDegrees(yaw));
		float s = scale * v.in(0.3f);
		p.scale(s, s, s);
		Model3d.get(file).submit(p, out, light, 0, rig);
		p.popPose();
	}

	static {
		ALL.add(new Finale.Act());
		Showcase.register();
		ALL.add(new Ride("royale", "Royale limousine", "royale", 1.04f, -1.62f, 0, 3.7f));
		ALL.add(new Ride("comet", "Comet sports car", "comet", 1.17f, 0.18f, 0, 3.4f));
		ALL.add(new Ride("titan", "Titan off-roader", "titan", 1.33f, -1.25f, 0, 3.5f));
		ALL.add(new Ride("vega", "Vega roadster", "vega", 0.54f, 0.50f, 2, 3.3f).at(-0.32f));
		ALL.add(new Ride("pebble", "Pebble city car", "pebble", 1.76f, 0.10f, 0, 2.6f));
		ALL.add(new Ride("rover", "Moon rover", "rover", 0.83f, 0.28f, 2, 3.0f).at(-0.28f));
		ALL.add(new Ride("drift", "Drift hover bike", "drift", 0.92f, 0.34f, 3, 2.9f));
		ALL.add(new Ride("sleigh", "Santa's sleigh", "sleigh", 0.78f, 0.50f, 1, 2.7f));

		String dance = "Dances", show = "Show", mood = "Moods", xmas = "Christmas";
		make("bounce", "Bounce", dance, 0, (m, v) -> {
			arm(m.rightArm, -1.1f - 0.9f * v.hop, -0.3f, 0.15f);
			arm(m.leftArm, -1.1f - 0.9f * v.hop, 0.3f, -0.15f);
			m.rightLeg.xRot = -0.35f * v.hop * (v.sway > 0 ? 1 : 0.2f);
			m.leftLeg.xRot = -0.35f * v.hop * (v.sway > 0 ? 0.2f : 1);
			m.head.xRot = 0.35f * v.hit;
		}, (p, v) -> p.translate(0, 0.22f * v.hop, 0), null);
		make("sidestep", "Side step", dance, 0, (m, v) -> {
			arm(m.rightArm, -0.5f, 0, 0.5f + 0.6f * v.sway);
			arm(m.leftArm, -0.5f, 0, -0.5f + 0.6f * v.sway);
			m.rightLeg.zRot = 0.12f + 0.22f * Math.max(0, v.sway);
			m.leftLeg.zRot = -0.12f - 0.22f * Math.max(0, -v.sway);
			m.head.zRot = 0.18f * v.sway;
		}, (p, v) -> {
			p.translate(-0.32f * v.sway, 0.08f * v.hop, 0);
			p.mulPose(Axis.ZP.rotationDegrees(5 * v.sway));
		}, null);
		make("windmill", "Swing arms", dance, 0, (m, v) -> {
			float s = v.sway;
			arm(m.rightArm, 0.25f * s, 0, 0.18f + 0.75f * s);
			arm(m.leftArm, 0.25f * s, 0, -0.18f + 0.75f * s);
			m.body.zRot = -0.10f * s;
			m.rightLeg.zRot = -0.12f * s;
			m.leftLeg.zRot = -0.12f * s;
		}, (p, v) -> p.translate(0.12f * v.sway, 0, 0), null);
		make("twist", "Twist", dance, 0, (m, v) -> {
			arm(m.rightArm, -1.2f, -0.5f * v.sway, 0);
			arm(m.leftArm, -1.2f, -0.5f * v.sway, 0);
			m.rightLeg.setRotation(-0.25f, 0.35f * v.sway, 0.08f);
			m.leftLeg.setRotation(-0.25f, 0.35f * v.sway, -0.08f);
			m.head.yRot = 0.4f * v.sway;
		}, (p, v) -> {
			p.translate(0, -0.05f * v.hit, 0);
			p.mulPose(Axis.YP.rotationDegrees(24 * v.sway));
		}, null);
		make("robot", "Robot", dance, 0, (m, v) -> {
			int step = (int) Math.floorMod((long) Math.floor(v.pos), 4L);
			float snap = 1 - v.hit;
			arm(m.rightArm, step < 2 ? -1.57f : -0.1f, 0, step == 1 ? 0.9f * snap : 0);
			arm(m.leftArm, step >= 2 ? -1.57f : -0.1f, 0, step == 3 ? -0.9f * snap : 0);
			m.head.yRot = (step % 2 == 0 ? 0.7f : -0.7f) * snap;
		}, (p, v) -> p.mulPose(Axis.YP.rotationDegrees((Math.floorMod((long) Math.floor(v.pos), 4L) < 2 ? 1 : -1) * 16 * (1 - v.hit))), null);
		make("spin", "Spin", dance, 0, (m, v) -> {
			arm(m.rightArm, 0, 0, 1.45f);
			arm(m.leftArm, 0, 0, -1.45f);
			m.leftLeg.xRot = -0.6f;
		}, (p, v) -> {
			float e = v.frac * v.frac * (3 - 2 * v.frac);
			p.mulPose(Axis.YP.rotationDegrees((float) (Math.floorMod((long) Math.floor(v.pos), 2L) + e) * 180));
			p.translate(0, 0.12f * v.hop, 0);
		}, null);
		// free-running dances: smooth curves over time, no steps, so nothing stutters whether music plays or not
		make("orbit_step", "Orbit step", dance, 0, (m, v) -> {
			float a = v.t * 3.2f;
			arm(m.rightArm, -1.35f + 0.55f * Mth.sin(a), 0, 0.55f + 0.45f * Mth.cos(a));
			arm(m.leftArm, -1.35f + 0.55f * Mth.sin(a + Mth.PI), 0, -0.55f - 0.45f * Mth.cos(a + Mth.PI));
			m.rightLeg.setRotation(0.28f * Mth.sin(a), 0, 0.10f);
			m.leftLeg.setRotation(-0.28f * Mth.sin(a), 0, -0.10f);
			m.head.zRot = 0.14f * Mth.sin(a * 0.5f);
		}, (p, v) -> {
			p.translate(0.10f * Mth.sin(v.t * 1.6f), 0.05f * (0.5f - 0.5f * Mth.cos(v.t * 6.4f)), 0);
			p.mulPose(Axis.YP.rotationDegrees(28 * Mth.sin(v.t * 1.6f)));
		}, null);
		make("liquid_wave", "Liquid wave", dance, 0, (m, v) -> {
			float a = v.t * 4;
			arm(m.rightArm, -0.15f * Mth.sin(a + 1), 0, 1.45f + 0.45f * Mth.sin(a));
			arm(m.leftArm, -0.15f * Mth.sin(a - 1), 0, -1.45f + 0.45f * Mth.sin(a - 1.9f));
			m.head.zRot = 0.18f * Mth.sin(a - 0.9f);
			m.body.zRot = 0.05f * Mth.sin(a - 1);
		}, (p, v) -> p.translate(0, -0.04f * (0.5f - 0.5f * Mth.cos(v.t * 8)), 0), null);
		make("night_glide", "Night glide", dance, 0, (m, v) -> {
			float a = v.t * 3.6f, s = Mth.sin(a);
			m.rightLeg.setRotation(0.55f * s, 0, 0);
			m.leftLeg.setRotation(-0.55f * s, 0, 0);
			arm(m.rightArm, -0.5f * s, 0, 0.18f);
			arm(m.leftArm, 0.5f * s, 0, -0.18f);
			m.head.xRot = 0.12f + 0.08f * Mth.sin(a * 2);
			m.body.xRot = 0.06f;
		}, (p, v) -> p.translate(0, 0, 0.30f * Mth.sin(v.t * 0.9f)), null);
		make("quick_shuffle", "Quick shuffle", dance, 0, (m, v) -> {
			float a = v.t * 7.5f, s = Mth.sin(a), c = Mth.cos(a);
			m.rightLeg.setRotation(0.6f * Math.max(0, s), 0, 0.12f + 0.2f * c);
			m.leftLeg.setRotation(0.6f * Math.max(0, -s), 0, -0.12f + 0.2f * c);
			arm(m.rightArm, -0.9f - 0.5f * s, -0.3f, 0.2f);
			arm(m.leftArm, -0.9f + 0.5f * s, 0.3f, -0.2f);
		}, (p, v) -> {
			p.translate(0, 0.09f * Math.abs(Mth.sin(v.t * 7.5f)), 0);
			p.mulPose(Axis.YP.rotationDegrees(14 * Mth.sin(v.t * 3.75f)));
		}, null);
		make("victory_lap", "Victory lap", dance, 0, (m, v) -> {
			float a = v.t * 2.6f;
			arm(m.rightArm, -2.95f, 0, -0.35f - 0.25f * Mth.sin(a * 3));
			arm(m.leftArm, -2.95f, 0, 0.35f + 0.25f * Mth.sin(a * 3));
			m.head.xRot = -0.25f;
			m.rightLeg.xRot = 0.2f * Mth.sin(a * 2);
			m.leftLeg.xRot = -0.2f * Mth.sin(a * 2);
		}, (p, v) -> {
			float jump = Mth.sin(v.t * 2.6f);
			p.translate(0, 0.35f * jump * jump, 0);
			p.mulPose(Axis.YP.rotationDegrees(v.t * 150));
		}, null);
		make("lazy_sway", "Lazy sway", dance, 0, (m, v) -> {
			float a = v.t * 2.1f;
			arm(m.rightArm, -0.35f * Mth.sin(a), 0, 0.16f + 0.10f * Mth.sin(a * 2));
			arm(m.leftArm, 0.35f * Mth.sin(a), 0, -0.16f - 0.10f * Mth.sin(a * 2));
			m.head.zRot = 0.20f * Mth.sin(a);
			m.head.yRot = 0.20f * Mth.sin(a * 0.5f);
		}, (p, v) -> {
			p.translate(0.09f * Mth.sin(v.t * 2.1f), 0, 0);
			p.mulPose(Axis.ZP.rotationDegrees(4 * Mth.sin(v.t * 2.1f)));
		}, null);
		make("headbang", "Headbang", dance, 0, (m, v) -> {
			m.head.xRot = 0.75f * v.hit - 0.25f;
			m.body.xRot = 0.10f * v.hit;
			arm(m.rightArm, -2.7f + 0.3f * v.hit, 0, 0.25f);
			arm(m.leftArm, -0.4f, 0.2f, -0.05f);
		}, null, null);

		make("guitar", "Guitar solo", show, 0, (m, v) -> {
			arm(m.rightArm, -0.75f + 0.22f * Mth.sin((float) v.pos * Mth.TWO_PI * 2), -0.55f, 0);
			arm(m.leftArm, -1.15f, 0.55f + 0.12f * v.sway, 0);
			m.head.xRot = 0.45f * v.hit;
			m.rightLeg.setRotation(-0.2f, 0.2f, 0.18f);
			m.leftLeg.setRotation(0.15f, -0.2f, -0.18f);
		}, (p, v) -> p.mulPose(Axis.XP.rotationDegrees(7 * v.hop)), (p, out, light, v, o) -> {
			p.pushPose();
			p.mulPose(Axis.XP.rotationDegrees(7 * v.hop));
			p.translate(0.08f, 0.88f, -0.24f);
			p.mulPose(Axis.YP.rotationDegrees(180));
			p.mulPose(Axis.ZP.rotationDegrees(-62));
			p.scale(0.95f, 0.95f, 0.95f);
			Model3d.get("guitar").submit(p, out, light, 0, null);
			p.popPose();
		});
		Emote dj = make("dj", "DJ desk", show, 0, (m, v) -> {
			arm(m.rightArm, -1.15f + 0.1f * v.hit, -0.25f + 0.3f * v.sway, 0);
			arm(m.leftArm, v.sway > 0 ? -2.8f : -1.15f, 0.2f, 0);
			m.head.xRot = 0.35f * v.hit;
		}, (p, v) -> p.translate(0, 0.05f * v.hop, 0), (p, out, light, v, o) -> {
			at(p, out, light, v, "dj_desk", 0, 0, -0.78f, 0, 1, (part, q) -> {
				if (part.startsWith("disc")) q.mulPose(Axis.YP.rotationDegrees(-v.t * 200));
				else if (part.startsWith("bar")) q.scale(1, Mth.lerp(Beat.with, 0.2f, 0.12f + 1.05f * Beat.BANDS[Integer.parseInt(part.substring(3)) * 4]), 1);
				else if (part.startsWith("speaker")) q.scale(1 + 0.05f * v.hit, 1 + 0.035f * v.hit, 1 + 0.07f * v.hit);
			});
			at(p, out, light, v, "disco", 0, 3.0f, 0, v.t * 40, 1, null);
		});
		dj.camera = 1.4f;
		Emote throne = make("throne", "Throne", show, 0, (m, v) -> {
			sit(m, 0.12f);
			arm(m.rightArm, -1.0f, 0, 0.18f);
			arm(m.leftArm, -1.25f, 0.9f, 0);
			m.head.zRot = -0.12f;
		}, (p, v) -> p.translate(0, 0.02f, 0.02f), (p, out, light, v, o) -> {
			at(p, out, light, v, "throne", 0, 0, 0, 0, 1, null);
			orbiting(p, out, light, v, o, 1.9f, 1.2f);
		});
		throne.camera = 1.3f;
		Emote board = make("skateboard", "Skateboard", show, 0, (m, v) -> {
			float up = Mth.sin(v.flip * Mth.PI); // legs pulled up and arms out while the board turns below
			m.rightLeg.setRotation(-0.55f * up, 0, 0.32f + 0.30f * up);
			m.leftLeg.setRotation(-0.55f * up, 0, -0.32f - 0.30f * up);
			arm(m.rightArm, 0, 0, 1.0f + 0.12f * v.sway + 0.75f * up);
			arm(m.leftArm, 0, 0, -1.0f + 0.12f * v.sway - 0.75f * up);
			m.head.yRot += 1.1f;
		}, (p, v) -> {
			p.translate(0, 0.26f + 0.16f * Mth.sin(v.flip * Mth.PI), 0);
			p.mulPose(Axis.YP.rotationDegrees(70));
		}, (p, out, light, v, o) -> {
			p.pushPose();
			if (v.flip > 0) {
				float k = v.flip * v.flip * (3 - 2 * v.flip) * 360, s = Mth.sin(v.flip * Mth.PI);
				p.translate(0, 0.13f - 0.30f * s, 0);
				if (v.trick != 2) p.mulPose(Axis.ZP.rotationDegrees(v.trick == 1 ? -k : k)); // kickflip, heelflip
				if (v.trick >= 2) p.mulPose(Axis.YP.rotationDegrees(k)); // turns flat, or both at once
				p.mulPose(Axis.XP.rotationDegrees(-22 * Mth.sin(Math.min(1, v.flip * 3) * Mth.PI))); // the tail is pushed down first
				p.translate(0, -0.13f, 0);
			}
			at(p, out, light, v, "skateboard", 0, 0, 0, 0, 1.15f, (part, q) -> {
				if (part.startsWith("wheel")) q.mulPose(Axis.XP.rotationDegrees(-v.t * 500));
			});
			p.popPose();
		});
		board.mobile = true;

		// walk with it: arms stretched forward, one leg drags, the legs follow the real speed
		Emote zombie = make("zombie_walk", "Zombie walk", mood, 0, (m, v) -> {
			float p = v.walkPos * 0.6662f, k = Math.min(1, v.walkSpeed * 3), bob = 0.05f * Mth.sin(v.t * 2.2f);
			arm(m.rightArm, -1.5f + bob, -0.08f, 0.06f);
			arm(m.leftArm, -1.42f - bob, 0.08f, -0.06f);
			m.rightLeg.xRot = Mth.cos(p) * 0.9f * k;
			m.leftLeg.xRot = (0.3f - 0.25f * Mth.cos(p)) * k; // short, stiff, dragged behind
			m.leftLeg.yRot = 0.12f * k;
			m.head.zRot = 0.22f;
			m.head.xRot = 0.18f;
		}, (p, v) -> p.mulPose(Axis.XP.rotationDegrees(6 * Math.min(1, v.walkSpeed * 3))), null);
		zombie.mobile = true;
		// stiff, arms straight out, hovering a little and turning slowly
		Emote tpose = make("t_pose", "T pose", mood, 0, (m, v) -> {
			arm(m.rightArm, 0, 0, Mth.HALF_PI);
			arm(m.leftArm, 0, 0, -Mth.HALF_PI);
			m.rightLeg.setRotation(0, 0, 0.03f);
			m.leftLeg.setRotation(0, 0, -0.03f);
		}, (p, v) -> {
			p.translate(0, 0.14f + 0.04f * Mth.sin(v.t * 1.6f), 0);
			p.mulPose(Axis.YP.rotationDegrees(v.t * 25));
		}, null);
		tpose.mobile = true;
		tpose.free = true;

		// more emotes to walk with: the legs follow the real walk, standing still they have an own idle
		walker("squat_kicks", "Squat kicks", mood, true, (m, v, p, k) -> {
			float ph = k > 0.1f ? p : v.t * 5.5f, kick = Math.max(0, Mth.sin(ph)), other = Math.max(0, -Mth.sin(ph));
			m.rightLeg.setRotation(-1.2f - 0.45f * kick, 0.25f * kick, 0.1f);
			m.leftLeg.setRotation(-1.2f - 0.45f * other, -0.25f * other, -0.1f);
			arm(m.rightArm, -0.85f, -0.75f, 0);
			arm(m.leftArm, -0.85f, 0.75f, 0);
			m.head.xRot = 0.1f;
		}, (pose, v) -> pose.translate(0, -0.34f - 0.03f * Mth.sin(v.t * 11), 0));
		walker("robot", "Robot", mood, false, (m, v, p, k) -> {
			float s = Math.round(Mth.sin(k > 0.1f ? p : v.t * 2.2f) * 2) / 2f;
			m.rightLeg.xRot = s * 0.7f * Math.max(0.3f, k);
			m.leftLeg.xRot = -s * 0.7f * Math.max(0.3f, k);
			arm(m.rightArm, -1.57f, 0, 0.1f + 0.1f * s);
			arm(m.leftArm, -1.57f + 0.5f * Math.round(Mth.sin(v.t * 1.4f)), 0, -0.1f);
			m.head.yRot = 0.5f * Math.round(Mth.sin(v.t * 0.9f));
		}, null);
		walker("moonwalk", "Moonwalk", mood, false, (m, v, p, k) -> {
			float g = 0.4f * Mth.cos(k > 0.1f ? p : v.t * 3);
			m.rightLeg.setRotation(g, 0, 0);
			m.leftLeg.setRotation(-g, 0, 0);
			arm(m.rightArm, -0.35f, 0, 0.15f);
			arm(m.leftArm, -2.2f, 0.2f, -0.2f);
			m.head.xRot = -0.1f;
		}, (pose, v) -> pose.mulPose(Axis.XP.rotationDegrees(-9)));
		walker("sneaky_thief", "Sneaky thief", mood, false, (m, v, p, k) -> {
			float g = 0.5f * Mth.cos(k > 0.1f ? p : v.t * 1.2f) * Math.max(0.4f, k);
			m.rightLeg.setRotation(-0.5f + g, 0, 0);
			m.leftLeg.setRotation(-0.5f - g, 0, 0);
			arm(m.rightArm, -1.2f, -0.3f, 0);
			arm(m.leftArm, -1.2f, 0.3f, 0);
			m.head.yRot = 0.7f * Mth.sin(v.t * 1.5f);
		}, (pose, v) -> {
			pose.translate(0, -0.2f, 0);
			pose.mulPose(Axis.XP.rotationDegrees(24));
		});
		walker("crab_walk", "Crab walk", mood, false, (m, v, p, k) -> {
			float g = 0.3f + 0.25f * Mth.cos(k > 0.1f ? p : v.t * 3) * Math.max(0.5f, k);
			m.rightLeg.setRotation(0, 0, g);
			m.leftLeg.setRotation(0, 0, -g);
			float claw = 0.25f * Mth.sin(v.t * 6);
			arm(m.rightArm, -1.3f, -0.4f, 0.5f + claw);
			arm(m.leftArm, -1.3f, 0.4f, -0.5f - claw);
		}, (pose, v) -> pose.translate(0, -0.25f, 0));
		walker("chicken", "Chicken", mood, false, (m, v, p, k) -> {
			float g = 0.8f * Mth.cos(k > 0.1f ? p * 1.5f : v.t * 6);
			m.rightLeg.xRot = g * Math.max(0.5f, k);
			m.leftLeg.xRot = -g * Math.max(0.5f, k);
			float flap = 0.5f * Mth.sin(v.t * 11);
			arm(m.rightArm, 0, 0, 0.9f + flap);
			arm(m.leftArm, 0, 0, -0.9f - flap);
			m.head.z = -1.5f * Mth.sin(v.t * 6);
		}, null);
		walker("airplane", "Airplane arms", mood, true, (m, v, p, k) -> {
			float g = 0.9f * Mth.cos(p) * k;
			m.rightLeg.xRot = g;
			m.leftLeg.xRot = -g;
			arm(m.rightArm, 0, 0, 1.35f);
			arm(m.leftArm, 0, 0, -1.35f);
		}, (pose, v) -> pose.mulPose(Axis.ZP.rotationDegrees(9 * Mth.sin(v.t * 0.9f))));
		walker("drunk", "Drunk", mood, false, (m, v, p, k) -> {
			float g = 0.7f * Mth.cos(p) * k + 0.15f * Mth.sin(v.t * 2.1f);
			m.rightLeg.xRot = g;
			m.leftLeg.xRot = -g;
			arm(m.rightArm, 0.3f * Mth.sin(v.t * 1.7f), 0, 0.25f + 0.2f * Mth.sin(v.t * 1.3f));
			arm(m.leftArm, -0.3f * Mth.sin(v.t * 1.9f), 0, -0.25f - 0.2f * Mth.sin(v.t * 1.1f));
			m.head.zRot = 0.3f * Mth.sin(v.t * 1.3f);
			m.head.xRot = 0.15f;
		}, (pose, v) -> pose.mulPose(Axis.ZP.rotationDegrees(6 * Mth.sin(v.t * 1.3f))));
		walker("marching", "Marching", mood, false, (m, v, p, k) -> {
			float g = 1.0f * Mth.cos(k > 0.1f ? p : v.t * 4.5f);
			m.rightLeg.xRot = g;
			m.leftLeg.xRot = -g;
			arm(m.rightArm, -g * 0.9f, 0, 0.05f);
			arm(m.leftArm, g * 0.9f, 0, -0.05f);
		}, null);

		// takes the own head off, holds it under the arm for a while and puts it back (the head part itself moves, no extra model)
		make("head_off", "Head off", mood, 11, (m, v) -> {
			float c = v.t % 11, reach = smoothstep(c / 1.1f) * (1 - smoothstep((c - 9.8f) / 1.1f)), lift = smoothstep((c - 1.1f) / 0.9f) * (1 - smoothstep((c - 9f) / 0.9f)), hold = smoothstep((c - 2f) / 1.3f) * (1 - smoothstep((c - 7.7f) / 1.3f));
			m.head.x = -7.5f * hold;
			m.head.y = Mth.lerp(hold, -5 * lift, 10.5f);
			m.head.z = -1.2f * hold;
			m.head.yRot = 0.5f * hold * Mth.sin(v.t * 1.3f);
			m.head.zRot = 0.25f * hold;
			arm(m.rightArm, -2.7f * reach * (1 - hold) - 0.25f * hold, 0, 0.3f * reach * (1 - hold) + 0.35f * hold);
			arm(m.leftArm, -2.7f * reach * (1 - hold) + hold * (-0.4f + 0.3f * Mth.sin(v.t * 1.7f)), 0, -0.3f * reach * (1 - hold));
		}, null, null);

		make("wave", "Wave", mood, 4, (m, v) -> {
			arm(m.rightArm, -2.9f, 0, 0.25f + 0.45f * Mth.sin(v.t * 9));
			m.head.zRot = 0.08f;
		}, null, null);
		make("cheer", "Cheer", mood, 5, (m, v) -> {
			arm(m.rightArm, -2.9f, 0, 0.3f + 0.2f * v.sway);
			arm(m.leftArm, -2.9f, 0, -0.3f + 0.2f * v.sway);
		}, (p, v) -> p.translate(0, 0.3f * v.hop, 0), null);
		make("clap", "Clap", mood, 6, (m, v) -> {
			float open = 0.55f * (1 - v.hit);
			arm(m.rightArm, -1.35f, -0.45f + open, 0);
			arm(m.leftArm, -1.35f, 0.45f - open, 0);
		}, null, null);
		make("sit", "Sit down", mood, 0, (m, v) -> {
			sit(m, 0.2f + 0.03f * Mth.sin(v.t * 1.1f));
			float on = v.in(0.8f), breath = 0.03f * Mth.sin(v.t * 1.6f);
			arm(m.rightArm, 0.5f + breath, 0, 0.3f + breath);
			arm(m.leftArm, 0.5f + breath, 0, -0.3f - breath);
			// looks around and tilts the head, with music it sways on the beat
			m.head.zRot += on * Mth.lerp(Beat.with, 0.10f * Mth.sin(v.t * 1.3f), 0.17f * v.sway);
			m.head.yRot += on * (0.22f * Mth.sin(v.t * 0.55f) + 0.08f * Mth.sin(v.t * 1.7f + 1));
			m.head.xRot += on * (0.05f * Mth.sin(v.t * 0.9f) + 0.24f * Beat.with * v.hit);
		}, (p, v) -> p.translate(0, -0.60f, 0), null);
		make("float", "Meditate", mood, 0, (m, v) -> {
			m.rightLeg.setRotation(-1.35f, 0.85f, 0);
			m.leftLeg.setRotation(-1.35f, -0.85f, 0);
			arm(m.rightArm, -0.75f, 0.25f, 0.25f);
			arm(m.leftArm, -0.75f, -0.25f, -0.25f);
			m.head.xRot = 0.2f;
		}, (p, v) -> p.translate(0, -0.1f + 0.35f * v.in(1.2f) + 0.07f * Mth.sin(v.t * 1.6f), 0), null);
		make("salute", "Salute", mood, 3, (m, v) -> arm(m.rightArm, -2.15f, -0.55f, 0.1f), null, null);

		make("gift", "Hand over a present", xmas, 8, (m, v) -> {
			arm(m.rightArm, -1.25f, -0.18f, 0);
			arm(m.leftArm, -1.25f, 0.18f, 0);
			m.head.xRot = 0.25f;
		}, null, (p, out, light, v, o) -> {
			float open = Mth.clamp((v.t - 2.2f) * 2.2f, 0, 1);
			at(p, out, light, v, "present_red", 0, 1.02f, -0.62f, 0, 0.72f, (part, q) -> {
				if (part.equals("lid")) {
					q.translate(0, 0.9f * open, 0.35f * open);
					q.mulPose(Axis.XP.rotationDegrees(55 * open));
				}
			});
			if (open > 0) for (int i = 0; i < 9; i++) {
				float q = (v.t * 0.45f + i / 9f) % 1, a = i * 2.4f + v.t;
				at(p, out, light, v, i % 2 == 0 ? "snowflake" : "atom", Mth.cos(a) * 0.55f * q, 1.35f + 1.6f * q, -0.62f + Mth.sin(a) * 0.55f * q, v.t * 120 + i * 40, 0.42f * open * (1 - q * q), null);
			}
		});
		Emote tree = make("tree", "Round the tree", xmas, 0, (m, v) -> {
			arm(m.rightArm, -2.6f, 0, 0.4f + 0.3f * v.sway);
			arm(m.leftArm, -2.6f, 0, -0.4f + 0.3f * v.sway);
			m.rightLeg.xRot = 0.6f * v.sway;
			m.leftLeg.xRot = -0.6f * v.sway;
		}, (p, v) -> {
			p.translate(0, 0, -1.9f);
			p.mulPose(Axis.YP.rotationDegrees((float) (v.t * 45 % 360)));
			p.translate(1.7f, 0.16f * v.hop, 0);
		}, (p, out, light, v, o) -> {
			at(p, out, light, v, "xmas_tree", 0, 0, -1.9f, 0, 1.05f, (part, q) -> {
				if (part.equals("star")) {
					q.mulPose(Axis.YP.rotationDegrees(v.t * 60));
					float s = 1 + 0.35f * v.hit;
					q.scale(s, s, s);
				} else if (part.startsWith("lights")) q.mulPose(Axis.YP.rotationDegrees(v.t * 12));
			});
			for (int i = 0; i < 5; i++) at(p, out, light, v, "present_" + new String[]{"red", "green", "blue"}[i % 3], Mth.cos(i * 1.3f) * 1.0f, 0, -1.9f + Mth.sin(i * 1.3f) * 1.0f, i * 50, 0.8f, null);
		});
		tree.camera = 1.7f;
		Emote snowman = make("snowman", "Build a snowman", xmas, 0, (m, v) -> {
			boolean done = v.t > 5;
			arm(m.rightArm, done ? -2.7f : -1.1f + 0.35f * Mth.sin(v.t * 6), -0.2f, done ? 0.3f + 0.3f * v.sway : 0);
			arm(m.leftArm, done ? -0.3f : -1.1f - 0.35f * Mth.sin(v.t * 6), 0.2f, 0);
			m.head.xRot = done ? 0 : 0.35f;
		}, null, (p, out, light, v, o) -> {
			float grow = Mth.clamp(v.t / 5, 0.05f, 1);
			at(p, out, light, v, "snowman", 0, 0, -1.35f, 160, grow, (part, q) -> {
				if (grow < 1) return;
				if (part.equals("head")) q.mulPose(Axis.ZP.rotationDegrees(9 * v.sway));
				else if (part.startsWith("arm")) q.mulPose(Axis.ZP.rotationDegrees((part.endsWith("r") ? 1 : -1) * 22 * v.hop));
			});
		});
		snowman.camera = 1.3f;
		make("snowangel", "Snow angel", xmas, 0, (m, v) -> {
			float s = 0.5f + 0.5f * Mth.sin(v.t * 4);
			arm(m.rightArm, 0, 0, 0.4f + 1.9f * s);
			arm(m.leftArm, 0, 0, -0.4f - 1.9f * s);
			m.rightLeg.zRot = 0.45f * s;
			m.leftLeg.zRot = -0.45f * s;
		}, (p, v) -> {
			p.translate(0, 0.14f, 0.9f);
			p.mulPose(Axis.XP.rotationDegrees(90 * v.in(0.5f)));
		}, null);
		More.add();
		Fresh.add();
		Group.add();
	}
}
