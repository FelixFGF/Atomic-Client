package dev.fgf.cars;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.fgf.FgfClient;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Safe;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import dev.fgf.render.Air;
import dev.fgf.render.Project;
import dev.fgf.ui.Draw;
import dev.fgf.ui.SdfFont;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** The cars of the client: they stand in worlds you play yourself, you walk up, get in and drive. */
public final class Cars extends Module {
	public static Cars module;
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("atomic-client/cars.json");
	private static final Draw DRAW = new Draw();
	private static final float SMALL = 0.80f; // size of the driver
	private static final Vector3f EYE = new Vector3f(-0.36f, 1.045f, 0.36f);
	private static final int CHASE = 0, COCKPIT = 1, BONNET = 2, ACCENT = 0xFF00C8FF;

	private final Setting.Choice view = choice("view", "Camera when you get in", 0, "Behind the car", "Driver's seat", "Bonnet");
	private final Setting.Bool automatic = bool("automatic", "Automatic gears", true), miles = bool("miles", "Miles per hour", false), climb = bool("climb", "Drive up full blocks", true),
			keys = bool("keys", "Show the keys while driving", true), gauge = bool("gauge", "Speedometer", true), marks = bool("marks", "Tyre marks", true), smoke = bool("smoke", "Tyre smoke", true),
			mirrors = bool("mirrors", "Real mirrors in the driver's seat", true), ribbon = bool("ribbon", "Light trails behind the rear wheels", true);
	private final Setting.Bool healthBar = bool("health_bar", "Show the health of the car after damage", true);
	private final Setting.Num blast = num("blast", "Strength of the blast of a car", 100, 25, 300, 25, " %");
	private final Setting.Num drift = num("drift_help", "Drift help", 60, 0, 100, 5, " %");
	private final Setting.Key[] binds = {bind("in", "Get in and out", GLFW.GLFW_KEY_E), bind("door", "Doors and hood, shift down", GLFW.GLFW_KEY_F), bind("repair", "Repair, shift up", GLFW.GLFW_KEY_R),
			bind("lights", "Lights", GLFW.GLFW_KEY_L), bind("wipers", "Wipers", GLFW.GLFW_KEY_N), bind("windows", "Windows", GLFW.GLFW_KEY_B), bind("radio", "Radio", GLFW.GLFW_KEY_G), bind("camera", "Camera", GLFW.GLFW_KEY_C),
			bind("engine", "Engine", GLFW.GLFW_KEY_X), bind("left", "Left indicator", GLFW.GLFW_KEY_LEFT), bind("right", "Right indicator", GLFW.GLFW_KEY_RIGHT), bind("hazard", "Hazard lights", GLFW.GLFW_KEY_UP),
			bind("gears", "Automatic on and off", GLFW.GLFW_KEY_M), bind("horn", "Horn", GLFW.GLFW_KEY_H), bind("remove", "Put the car away", GLFW.GLFW_KEY_DELETE), bind("back", "Look back (hold)", GLFW.GLFW_KEY_V)};
	private final Setting.Bool rough = bool("rough", "Cars break weak blocks and hit mobs in my world", true);
	private final Setting.Num loud = num("loud", "Volume of my car", 80, 0, 100, 5, " %"), loudOthers = num("loud_others", "Volume of other players' cars", 80, 0, 100, 5, " %"),
			song = num("song", "Volume of the radio song in every car", 80, 0, 100, 5, " %");
	private final Setting.Bool friends = bool("friends", "Friends in my world may drive cars", true);
	private final Setting.Num far = num("distance", "Camera distance", 5.6, 3.5, 10, 0.1, " blocks");
	private final Setting.Color trail = color("trail", "Colour of the light trails", ACCENT);

	private final List<Parked> cars = new ArrayList<>();
	private final java.util.Map<java.util.UUID, java.util.Map<Integer, Parked>> others = new java.util.HashMap<>(); // cars of players in the same world
	private final List<Parked> all = new ArrayList<>(); // own and others, for drawing
	private final List<Parked> going = new ArrayList<>(); // put away already, only their light still shows
	private boolean invited;
	private final Road road = new Road();
	/** Players who ride along in or on a car, own or not. */
	private final java.util.Map<java.util.UUID, Guest> riders = new java.util.HashMap<>();
	private Parked driving, guest, target, entering; // guest: the own player sits beside the driver there
	private boolean beside; // which of the two front seats is meant
	private int enterIn, camera, zone, leaving, turnKey, wishes, wished; // turnKey: ticks until the engine starts or stops
	private float look, chase, oChase, card, lastYaw;
	private boolean mouse, clicked;
	private boolean rained, dusky; // what the sensors of the driven car saw last
	private long asked; // when the key to remove a car was pressed first
	private String world = "";
	private CameraType before;

	private record Mark(float ax, float ay, float az, float bx, float by, float bz, float wx, float wz, long born, float dark) {
	}

	private static final class Puff {
		float x, y, z, vx, vy, vz, size;
		long born;
		int color;
	}

	private final ArrayDeque<Mark> lines = new ArrayDeque<>();
	/** One atomic blast: all of it is worked out from its age, only the dice are kept. */
	private static final class Boom {
		float x, y, z, k;
		int step = 1; // 2: half the sparks, cloud and debris, for a weak PC
		long born;
		final float[] r = new float[400];
	}

	private final java.util.ArrayList<Boom> booms = new java.util.ArrayList<>();
	private float shake, offX, offY; // camera shake in degrees, decays every tick
	private final ArrayDeque<Puff> puffs = new ArrayDeque<>();
	private final ArrayDeque<float[]> trails = new ArrayDeque<>(); // xl yl zl xr yr zr strength
	private final float[] last = new float[12]; // last place of the rear and front tyres on the ground
	private boolean marking;

	public Cars() {
		super("cars", "Cars", Category.MODULES, Cost.MEDIUM, Risk.INFO, true, "Real sports cars for worlds you play yourself. Put one down in the garage, walk up and press E. Not on servers.");
		module = this;
		road.hammer = (at, speed) -> rough.v && Rough.block(at, speed);
		ClientTickEvents.END_CLIENT_TICK.register(mc -> Safe.run("cars", this::step));
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(Solid::mobs);
		WorldRenderEvents.BEFORE_TRANSLUCENT.register(ctx -> Safe.run("cars picture", () -> CarRender.solid(on() ? drawn() : List.of(), partial())));
		WorldRenderEvents.END_MAIN.register(ctx -> Safe.run("car glass", CarRender::glass));
		HudElementRegistry.addLast(FgfClient.id("cars"), (g, t) -> Safe.run("car display", () -> hud(g)));
		Air.add(this::effects);
	}

	private List<Parked> drawn() {
		if (going.isEmpty() && !Mirror.drawing()) return all;
		return java.util.stream.Stream.concat(all.stream().filter(p -> !Mirror.drawing() || p != driving), going.stream()).toList();
	}

	private static float frame;

	/** How far this frame is between two ticks, the same number the camera uses. */
	static float partial() {
		return frame;
	}

	public static int compile() {
		return CarRender.compile();
	}

	/** Only where this PC is the server, or where the player who invited you lets cars in: nobody gets an advantage from it. */
	public static boolean allowed() {
		return Minecraft.getInstance().getSingleplayerServer() != null || module != null && module.invited;
	}

	/** For the online part: the host of the world this player was invited to allows cars. Falls back to false in every new world. */
	public void invited(boolean yes) {
		invited = yes;
	}

	/** For the online part: the switch of the host. */
	public boolean friendsMayDrive() {
		return on() && friends.v;
	}

	/** For the online part: one text for every own car in this world, the driven one first. */
	public List<String> states() {
		var me = Minecraft.getInstance().getUser().getName();
		List<String> out = new ArrayList<>();
		for (Parked p : cars) {
			String s = CarState.of(p.number, p, p == driving ? me : "", me, where()).text();
			if (p == driving) out.addFirst(s);
			else out.add(s);
		}
		Rider r = riding();
		if (r != null) out.addFirst(r.text());
		return out;
	}

	/** Where the own player rides along, null at the wheel and on the ground. */
	private Rider riding() {
		var me = Minecraft.getInstance().player;
		Parked p = guest != null ? guest : driving == null && Solid.ride instanceof Parked on ? on : null;
		if (p == null || me == null) return null;
		Car c = p.car;
		double r = guest != null ? 0 : right(c, me.getX(), me.getZ()), a = guest != null ? 0 : ahead(c, me.getX(), me.getZ()), y = guest != null ? 0 : me.getY() - c.y - rise(c.pitch, c.roll, r, a);
		return new Rider(p.owner, p.number, guest != null ? 1 : 0, r, y, a, guest != null ? 0 : me.getYRot() - c.yaw, wishes, wished, Minecraft.getInstance().getUser().getName());
	}

	/** How much higher than its middle a leaning car is there. */
	private static double rise(float pitch, float roll, double right, double ahead) {
		return Math.tan(Math.toRadians(Math.clamp(pitch, -50, 50))) * ahead - Math.tan(Math.toRadians(Math.clamp(roll, -50, 50))) * right;
	}

	/** The car with this number of that player. */
	private Parked find(String owner, int number) {
		if (owner.equals(Minecraft.getInstance().getUser().getName())) {
			for (Parked p : cars) if (p.number == number) return p;
		} else for (var of : others.values()) for (Parked p : of.values()) if (p.number == number && p.owner.equals(owner)) return p;
		return null;
	}

	private static String where() {
		var l = Minecraft.getInstance().level;
		return l == null ? "" : l.dimension().identifier().getPath().replaceAll("[^a-z0-9_]", "");
	}

	/** For the online part: these are all cars of that player now. Texts that are no cars are left out. Call it on the game thread. */
	public void show(java.util.UUID who, List<String> texts) {
		boolean known = others.containsKey(who);
		var had = others.computeIfAbsent(who, k -> new java.util.HashMap<>());
		var seen = new java.util.HashSet<Integer>();
		Rider rides = null;
		for (String t : texts.subList(0, Math.min(texts.size(), 8))) {
			Rider r = Rider.read(t);
			if (r != null) rides = r;
			CarState s = CarState.read(t);
			if (s == null || !s.where().equals(where())) continue; // drives in another dimension
			seen.add(s.number());
			Parked p = had.get(s.number());
			if (p == null || p.car.spec != Spec.of(s.kind())) {
				had.put(s.number(), p = new Parked(new Car(Spec.of(s.kind()), s.x(), s.y(), s.z(), s.yaw())));
				if (known) p.pit = new Pit(Pit.Job.COME, p);
			}
			p.hear(s);
		}
		had.entrySet().removeIf(e -> {
			boolean gone = !seen.contains(e.getKey());
			if (gone) fade(e.getValue());
			return gone;
		});
		if (rides == null) riders.remove(who);
		else riders.computeIfAbsent(who, k -> new Guest()).hear(rides);
	}

	/** For the online part: that player left, or switched the cars off. */
	public void forget(java.util.UUID who) {
		var had = others.remove(who);
		if (had != null) had.values().forEach(this::fade);
		riders.remove(who);
	}

	public static boolean active() {
		return module != null && module.sitting() != null;
	}

	/** Speed in the unit the player reads. */
	static float shown(Car c) {
		return c.speed() * (module != null && module.miles.v ? 2.237f : 3.6f);
	}

	static String unit() {
		return module != null && module.miles.v ? "mph" : "km/h";
	}

	/** Whether somebody looks into the mirrors of the own car now. */
	static boolean mirrors() {
		return active() && module.mirrors.v && module.camera == COCKPIT;
	}

	static float behind() {
		Car c = module.sitting().car;
		return c.oYaw + (c.yaw - c.oYaw) * partial() + 180;
	}

	/** 0 to 1: how loud the player wants this car. */
	float loud(Parked p) {
		return (p.told == null ? loud : loudOthers).f() / 100;
	}

	float song() {
		return song.f() / 100;
	}

	/** The car that takes the player along: driven, or stood on or in. */
	static Parked aboard() {
		return module == null ? null : module.sitting() != null ? module.sitting() : Solid.ride instanceof Parked p ? p : null;
	}

	/** The car the own player sits in, at the wheel or beside it. */
	private Parked sitting() {
		return driving != null ? driving : guest;
	}

	/** Whether the camera sits in this car. */
	static boolean seated(Parked p) {
		return module != null && p != null && module.sitting() == p && module.camera == COCKPIT;
	}

	/** The own player is moved by a car or a climb now, so cars do not stop him. */
	static boolean busy() {
		return module != null && module.sitting() != null || Climb.now != null;
	}

	static boolean driven(Parked p) {
		return module != null && module.driving == p;
	}

	public List<Parked> list() {
		return cars;
	}

	/** Tier of the pass that brings this car, 0 when the player may use it. Cars that stand somewhere already stay. */
	static int locked(String id) {
		var me = Minecraft.getInstance().player;
		if (dev.fgf.social.Progress.owns("car." + id) || me != null && dev.fgf.social.Badge.owner(me.getUUID())) return 0;
		for (var r : dev.fgf.social.Progress.rewards()) if (r.type().equals("car") && r.name().equals(id)) return r.tier();
		return 0;
	}

	/** Puts a car in front of the player. */
	public Parked spawn(String id) {
		var p = Minecraft.getInstance().player;
		Spec s = Spec.of(id);
		if (p == null || s == null || !allowed() || locked(id) > 0) return null;
		Parked car = place(s, p);
		car.pit = new Pit(Pit.Job.COME, car);
		cars.add(car);
		save();
		return car;
	}

	private Parked place(Spec s, net.minecraft.client.player.LocalPlayer p) {
		double r = Math.toRadians(p.getYRot());
		double x = p.getX() - Math.sin(r) * 4.5, z = p.getZ() + Math.cos(r) * 4.5;
		road.level = p.level() instanceof net.minecraft.client.multiplayer.ClientLevel l ? l : null;
		return mine(new Car(s, x, Math.max(road.top(x, p.getY(), z, 2), p.getY() - 3), z, p.getYRot() + 90));
	}

	private Parked mine(Car c) {
		Parked p = new Parked(c);
		p.owner = Minecraft.getInstance().getUser().getName();
		p.number = 1 + cars.stream().mapToInt(o -> o.number).max().orElse(0);
		return p;
	}

	/** Moves a car in front of the player. */
	public void bring(Parked p) {
		var me = Minecraft.getInstance().player;
		if (p == driving || me == null || !allowed()) return;
		if (p == guest) leave();
		Parked car = place(p.car.spec, me);
		car.car.dented(p.car.dented());
		car.pit = new Pit(Pit.Job.COME, car);
		cars.remove(p);
		fade(p);
		cars.add(car);
		save();
	}

	public void remove(Parked p) {
		if (sitting() == p) leave();
		if (!cars.remove(p)) return;
		fade(p);
		save();
	}

	/** It is gone for everything but the eye: that sees it go up in light. */
	private void fade(Parked p) {
		Car c = p.car;
		c.ox = c.x;
		c.oy = c.y;
		c.oz = c.z;
		c.oYaw = c.yaw;
		c.oPitch = c.pitch;
		c.oRoll = c.roll;
		c.running = p.hazard = p.horn = false;
		p.blink = 0;
		p.pit = new Pit(Pit.Job.AWAY, p);
		if (entering == p) entering = null;
		going.add(p);
	}

	/** Whether the player can have this car repaired now: his own, dented, and nobody is in it. */
	public boolean broken(Parked p) {
		return p.told == null && p.pit == null && p.car.dented() > 0 && p.car.speed() < 0.5f && !p.taken[0] && !p.taken[1];
	}

	/** Lifts the car and takes out one dent after the other. */
	public boolean repair(Parked p) {
		if (!broken(p) || entering == p) return false;
		java.util.Arrays.fill(p.wide, false);
		p.pit = new Pit(Pit.Job.REPAIR, p);
		return true;
	}

	/** Puts one car in front of the other, face to face, a little to the side, with its lamps on. For pictures. */
	public void opposite(Parked from, Parked to, double ahead, double right) {
		Car a = from.car;
		to.car.put(a.px(right, ahead), a.y, a.pz(right, ahead), a.yaw + 180);
		to.lamps = to.car.running = true;
	}

	/** Loops that sound now. */
	public static java.util.Set<String> heard() {
		return CarSound.heard();
	}

	public void enter(Parked p) {
		var mc = Minecraft.getInstance();
		if (sitting() != null || mc.player == null) return;
		driving = p;
		p.pit = null;
		if (!p.car.running) turnKey = Cabin.START;
		p.car.automatic = automatic.v;
		p.wide[Parked.LEFT] = false;
		sit(mc, p);
		p.wipers = rained = mc.level.getRainLevel(1) > 0.3f;
		p.lamps = dusky = rained || dev.fgf.render.Skies.day() < 0.6f;
	}

	/** Takes the seat beside the driver. */
	public void board(Parked p) {
		var mc = Minecraft.getInstance();
		if (sitting() != null || mc.player == null) return;
		guest = p;
		if (p.told == null) p.wide[Parked.RIGHT] = false;
		sit(mc, p);
	}

	private void sit(Minecraft mc, Parked p) {
		camera = view.v;
		before = mc.options.getCameraType();
		look = 0;
		chase = oChase = lastYaw = p.car.yaw;
		mc.player.setYRot(p.car.yaw);
		mc.player.setXRot(camera == CHASE ? 10 : 4);
	}

	public void leave() {
		var mc = Minecraft.getInstance();
		Parked p = sitting();
		if (p == null) return;
		Car c = p.car;
		boolean wheel = driving != null;
		if (wheel) {
			c.gas = c.stop = c.wheel = 0;
			c.handbrake = true; // it stays where it is left
			c.running = false;
			p.blink = 0;
			p.horn = p.lamps = p.wipers = false;
		}
		if (before != null) mc.options.setCameraType(before);
		if (mc.player != null && mc.level != null) {
			double x = c.x, z = c.z, y = c.y + c.spec.height() + 0.1;
			for (int side : wheel ? new int[]{-1, 1} : new int[]{1, -1}) { // the own door, else the other one, else the roof
				double ahead = c.spec.van() ? 1.1 : 0, sx = c.px(side * (c.spec.halfWidth() + 0.65), ahead), sz = c.pz(side * (c.spec.halfWidth() + 0.65), ahead), sy = road.top(sx, c.y, sz, 1.1);
				if (sy < c.y - 2 || !mc.level.noCollision(mc.player, mc.player.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(sx, sy + 0.01, sz))) continue;
				x = sx;
				y = sy + 0.01;
				z = sz;
				break;
			}
			put(x, y, z);
			mc.player.xo = mc.player.xOld = x;
			mc.player.yo = mc.player.yOld = y;
			mc.player.zo = mc.player.zOld = z;
		}
		if (p.told == null) p.wide[wheel ? Parked.LEFT : Parked.RIGHT] = false;
		driving = guest = null;
		leaving = turnKey = p.loosen = 0;
		save();
	}

	/** The player on this side and on the own server, so that nothing is corrected back. */
	private static void put(double x, double y, double z) {
		var mc = Minecraft.getInstance();
		var p = mc.player;
		p.setPos(x, y, z);
		p.setDeltaMovement(Vec3.ZERO);
		p.resetFallDistance();
		var server = mc.getSingleplayerServer();
		if (server == null) return;
		var id = p.getUUID();
		server.execute(() -> {
			var sp = server.getPlayerList().getPlayer(id);
			if (sp == null) return;
			sp.setPos(x, y, z);
			sp.setDeltaMovement(Vec3.ZERO);
			sp.resetFallDistance();
			sp.connection.resetPosition();
			sp.level().getChunkSource().move(sp);
		});
	}

	private void step() {
		var mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null || !allowed() || !on()) {
			if (sitting() != null) {
				if (before != null) mc.options.setCameraType(before);
				driving = guest = null;
				leaving = turnKey = 0;
			}
			target = null;
			all.clear();
			going.clear();
			Pit.clear();
			Solid.now = new Solid[0];
			Solid.ride = null;
			Climb.now = null;
			CarSound.tick(all, road);
			if (mc.level == null) {
				cars.clear();
				others.clear();
				riders.clear();
				invited = false;
				world = "";
				lines.clear();
				puffs.clear();
				booms.clear();
				shake = offX = offY = 0;
				trails.clear();
			}
			return;
		}
		load();
		if (mc.isPaused()) return;
		shake(mc);
		Rough.tick();
		road.level = mc.level;
		road.climb = climb.v ? 1.05f : 0.6f;
		CarRender.wet += ((mc.level.isRainingAt(BlockPos.containing(mc.gameRenderer.getMainCamera().position().add(0, 2, 0))) || sitting() != null && mc.level.getRainLevel(1) > 0.2f ? mc.level.getRainLevel(1) : 0) - CarRender.wet) * 0.03f;
		if (driving != null) controls(mc);
		if (sitting() != null) head(mc);
		seats();
		for (Parked p : cars) {
			p.tick();
			p.car.climb = road.climb;
			p.car.help = drift.f() / 100;
			if (mc.level.hasChunkAt(BlockPos.containing(p.car.x, p.car.y, p.car.z))) p.car.tick(road);
			if (rough.v) mobs(p.car, mc.player.getUUID());
			if (p == sitting()) ride(mc, p);
			if (health(mc, p)) {
				blow(mc, p);
				break;
			}
		}
		for (int i = 0; i < cars.size(); i++) {
			for (int k = i + 1; k < cars.size(); k++) Car.meet(cars.get(i).car, cars.get(k).car, false);
			for (var of : others.values()) for (Parked p : of.values()) Car.meet(cars.get(i).car, p.car, true);
		}
		all.clear();
		all.addAll(cars);
		for (var of : others.entrySet()) for (Parked p : of.getValue().values()) {
			p.tick();
			p.follow(road);
			if (rough.v) Rough.mobs(p.car, of.getKey());
			if (p == guest) ride(mc, p);
			all.add(p);
		}
		for (Parked p : going) p.tick();
		going.removeIf(p -> p.pit == null);
		if (guest != null && !all.contains(guest) || leaving > 0 && --leaving == 0) leave();
		Solid[] solid = all.stream().map(p -> Solid.of(p, mc.level.dimension())).filter(java.util.Objects::nonNull).toArray(Solid[]::new);
		Climb.tick(mc, solid);
		Solid.player(solid);
		if (entering != null && --enterIn <= 0) {
			if (beside) board(entering);
			else enter(entering);
			entering = null;
		}
		aim(mc);
		CarSound.tick(all, road);
	}

	/** Who sits where, and what those who ride along in the own cars ask for. */
	private void seats() {
		for (Parked p : cars) {
			p.taken[0] = p == driving;
			p.taken[1] = p == guest;
		}
		for (var of : others.values()) for (Parked p : of.values()) {
			p.taken[0] = !p.driver.isEmpty();
			p.taken[1] = p == guest;
		}
		for (Guest g : riders.values()) {
			g.tick();
			Parked was = g.car;
			g.car = find(g.told.owner(), g.told.number());
			boolean sits = g.told.seat() == 1;
			if (g.car != null && sits) g.car.taken[1] = true;
			if (g.car != null && g.car.told == null && g.car != guest && sits != g.car.sat[1] > 0 && (sits || was == g.car && g.sat)) { // gets in or out: the door opens for a moment
				g.car.wide[Parked.RIGHT] = true;
				g.car.knock = 12;
			}
			g.sat = sits;
			if (g.done >= 0 && g.done != g.told.wish() && g.car != null && g.car.told == null) act(g.car, g.told.what());
			g.done = g.told.wish();
		}
	}

	/** A switch of an own car: a door (0 to 3), the radio or the window beside the driver. */
	private static void act(Parked p, int what) {
		if (what == Rider.RADIO) radio(p);
		else if (what == Rider.WINDOW) p.down[1] = !p.down[1];
		else p.wide[what] = !p.wide[what];
	}

	/** The same in any car. In that of another player his client does it. */
	private void ask(Parked p, int what) {
		if (what == Rider.RADIO && p.car.spec.van()) p.knob[p == driving ? 0 : 1] = Cabin.PRESS;
		if (p.told == null) act(p, what);
		else {
			wishes = (wishes + 1) % 1000;
			wished = what;
		}
	}

	private final java.util.Map<Integer, double[]> armed = new java.util.HashMap<>();

	/** Damage of an own car: crashes, TNT and creepers that go off near it, smoke and fire when low. True when it is dead. */
	private final java.util.Set<Integer> struck = new java.util.HashSet<>();

	/** Swings of players and mobs right at the car, and arrows that fly into it. */
	private float struck(Minecraft mc, Parked p) {
		Car c = p.car;
		float much = 0;
		for (var e : mc.level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new net.minecraft.world.phys.AABB(c.x - 7, c.y - 2, c.z - 7, c.x + 7, c.y + 4, c.z + 7))) {
			if (e instanceof net.minecraft.world.entity.LivingEntity l) {
				if (!l.swinging || l.swingTime != 1 || l == mc.player && (sitting() != null || p.mending > 0 || p.pit != null)) continue; // who repairs does no damage
				var look = l.getViewVector(1);
				boolean at = false;
				for (double d = 0.3; d <= 3 && !at; d += 0.3) at = in(c, l.getX() + look.x * d, l.getEyeY() + look.y * d, l.getZ() + look.z * d, 0);
				if (at) much += l instanceof net.minecraft.world.entity.player.Player ? 4 : 5;
			} else if (e instanceof net.minecraft.world.entity.projectile.arrow.AbstractArrow && !struck.contains(e.getId())) {
				for (int i = 0; i <= 4; i++) {
					double k = i / 4.0;
					if (e.position().distanceToSqr(e.xo, e.yo, e.zo) < 0.25 || !in(c, e.xo + (e.getX() - e.xo) * k, e.yo + (e.getY() - e.yo) * k, e.zo + (e.getZ() - e.zo) * k, 0.2)) continue;
					struck.add(e.getId());
					much += 6;
					break;
				}
			}
		}
		if (struck.size() > 200) struck.clear();
		return much;
	}

	private static boolean in(Car c, double x, double y, double z, double more) {
		double a = ahead(c, x, z);
		return y > c.y && y < c.y + c.spec.height() + more && Math.abs(right(c, x, z)) < c.spec.halfWidth() + more && a < c.spec.nose() + more && a > -c.spec.tail() - more;
	}

	private float barIn, barHp = Health.FULL; // the bar slides in and out, its value glides
	private long barAt;

	/** Shown the whole time a damaged car is around: sat in, or stood next to. */
	private void barStep() {
		Parked of = sitting() != null ? sitting() : target;
		long t = System.currentTimeMillis();
		float dt = Math.min(0.1f, (t - barAt) / 1000f);
		barAt = t;
		boolean want = healthBar.v && of != null && of.car.hp < Health.FULL;
		barIn = Math.clamp(barIn + (want ? dt : -dt) / 0.3f, 0, 1);
		if (of != null) barHp = barIn <= 0.05f ? of.car.hp : barHp + (of.car.hp - barHp) * Math.min(1, dt * 8);
	}

	private void bar(Draw d, float hp, float cx, float y) {
		float part = hp / Health.FULL;
		d.rect(cx - 50, y, 100, 6, 3, 0xC00A1218);
		d.rect(cx - 50, y, Math.max(2, 100 * part), 6, 3, part < 0.3f ? 0xFFFF5A3C : 0xFF00C8FF);
		d.center(SdfFont.BOLD, Math.round(hp) + " %", cx, y - 10, 8, 0xFFFFFFFF);
	}

	private boolean health(Minecraft mc, Parked p) {
		Car c = p.car;
		float hurt = Health.crashed(c, c.crash);
		if (p == cars.get(0)) { // once a tick: what armed blasters were last tick and are gone now
			java.util.Map<Integer, double[]> now = new java.util.HashMap<>();
			for (var e : mc.level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, mc.player.getBoundingBox().inflate(48), e -> e instanceof net.minecraft.world.entity.item.PrimedTnt || e instanceof net.minecraft.world.entity.monster.Creeper cr && cr.getSwelling(1) > 0.3f))
				now.put(e.getId(), new double[]{e.getX(), e.getY(), e.getZ()});
			for (var was : armed.entrySet()) if (!now.containsKey(was.getKey())) for (Parked q : cars) q.pending += Health.blast(Math.sqrt(Math.pow(q.car.x - was.getValue()[0], 2) + Math.pow(q.car.y - was.getValue()[1], 2) + Math.pow(q.car.z - was.getValue()[2], 2)));
			armed.clear();
			armed.putAll(now);
		}
		hurt += p.pending + struck(mc, p);
		p.pending = 0;
		boolean dead = false;
		if (hurt > 0 && c.hp > 0) { // creative too: it hurts the car, not the player
			dead = Health.take(c, hurt);
			p.hurt = 120; // 6 s
			p.calm = 0;
			mc.level.playLocalSound(c.x, c.y, c.z, net.minecraft.sounds.SoundEvents.ANVIL_LAND, net.minecraft.sounds.SoundSource.BLOCKS, Math.min(1, 0.3f + hurt / 40), 1.4f - Math.min(0.6f, hurt / 60), false); // metal hit
			if (c.hp < Health.SMOKE) mc.level.playLocalSound(c.x, c.y, c.z, net.minecraft.sounds.SoundEvents.FIRE_EXTINGUISH, net.minecraft.sounds.SoundSource.BLOCKS, 0.6f, 1.2f, false);
		}
		if (p.hurt > 0) p.hurt--;
		if (p.mending > 0) p.mending--;
		// it mends by itself: from 20 s after the last damage, 1 % every 6 s
		if (!dead && ++p.calm > 400 && p.calm % 120 == 0 && c.hp > 0) c.hp = Math.min(Health.FULL, c.hp + 1);
		if (dead) return true;
		if (c.hp < Health.FIRE && mc.level.getGameTime() % 12 == 0) mc.level.playLocalSound(c.x, c.y, c.z, net.minecraft.sounds.SoundEvents.FIRE_AMBIENT, net.minecraft.sounds.SoundSource.BLOCKS, 1.2f, 0.9f, false);
		if (c.hp < Health.SMOKE && mc.level.getGameTime() % 2 == 0) {
			Puff f = new Puff();
			f.x = (float) c.px(0, c.spec.front() * 0.8);
			f.y = (float) c.y + c.spec.height() * 0.5f;
			f.z = (float) c.pz(0, c.spec.front() * 0.8);
			f.vy = 1.2f;
			f.vx = (float) (Math.random() - 0.5) * 0.4f;
			f.vz = (float) (Math.random() - 0.5) * 0.4f;
			boolean fire = c.hp < Health.FIRE;
			f.size = fire ? 0.3f : 0.4f;
			f.born = System.currentTimeMillis();
			f.color = fire ? 0xFF8A2A : 0x4A4F55;
			puffs.add(f);
		}
		return false;
	}

	/** An atomic blast in the blue of the client. Nothing is broken and nobody is hurt; the riders are put out and the car is gone. */
	private void blow(Minecraft mc, Parked p) {
		bang(mc, p.car.x, p.car.y, p.car.z);
		remove(p);
	}

	private void bang(Minecraft mc, double x, double y, double z) {
		float k = blast.f() / 100;
		Boom b = new Boom();
		b.step = mc.getFps() < 100 ? 2 : 1;
		b.x = (float) x;
		b.y = (float) y;
		b.z = (float) z;
		b.k = k;
		b.born = System.currentTimeMillis();
		for (int i = 0; i < b.r.length; i++) b.r[i] = (float) Math.random();
		booms.add(b);
		while (booms.size() > 3) booms.remove(0);
		var lv = mc.level;
		lv.playLocalSound(x, y, z, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(), net.minecraft.sounds.SoundSource.BLOCKS, 6 * k, 0.4f, false);
		lv.playLocalSound(x, y, z, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(), net.minecraft.sounds.SoundSource.BLOCKS, 4 * k, 0.7f, false);
		lv.playLocalSound(x, y, z, net.minecraft.sounds.SoundEvents.LIGHTNING_BOLT_THUNDER, net.minecraft.sounds.SoundSource.WEATHER, 5 * k, 0.5f, false);
		lv.playLocalSound(x, y, z, net.minecraft.sounds.SoundEvents.WARDEN_SONIC_BOOM, net.minecraft.sounds.SoundSource.BLOCKS, 3 * k, 0.6f, false);
		double d2 = mc.player.distanceToSqr(x, y, z);
		if (d2 < 3600) shake = Math.max(shake, 3.5f * Math.min(k, 2) * (float) (1 - Math.sqrt(d2) / 60));
	}

	/** The shake is an offset on the look that is taken off again before the next one is put on. */
	private void shake(Minecraft mc) {
		if (offX == 0 && offY == 0 && shake < 0.02f) return;
		var pl = mc.player;
		float nx = shake < 0.02f ? 0 : (float) (Math.random() - 0.5) * 2 * shake, ny = shake < 0.02f ? 0 : (float) (Math.random() - 0.5) * 2 * shake;
		pl.setXRot(pl.getXRot() - offX + nx);
		pl.setYRot(pl.getYRot() - offY + ny);
		offX = nx;
		offY = ny;
		shake *= 0.9f;
	}

	private static int argb(float a, int rgb) {
		return (int) (255 * Math.clamp(a, 0, 1)) << 24 | rgb & 0xFFFFFF;
	}

	private static float ease(float x) {
		x = Math.clamp(x, 0, 1);
		return 1 - (1 - x) * (1 - x) * (1 - x);
	}

	/** Flash, shock rings, rising mushroom of light, sparks and dark debris. About 330 billboards at the peak. */
	private static void boom(Air normal, Air glow, Boom b, float s, float cx, float cy, float cz) {
		float k = b.k, bx = b.x - cx, by = b.y - cy, bz = b.z - cz;
		final int BLUE = 0x00C8FF, PALE = 0x7FE6FF, WHITE = 0xFFFFFF;
		float f = Math.max(0, 1 - s / 0.7f);
		glow.billboard(bx, by + 1, bz, (10 + 60 * s) * k, 0, argb(f * f, WHITE), Air.DOT);
		float g = Math.max(0, 1 - s / 1.8f);
		glow.billboard(bx, by + 1.2f, bz, (7 + 20 * ease(s / 1.5f)) * k, 0, argb(0.8f * g, PALE), Air.DOT);
		glow.billboard(bx, by + 2, bz, (5 + 6 * s) * k, 0, argb(0.7f * Math.max(0, 1 - s / 2.6f), BLUE), Air.DOT);
		glow.ground(bx, by + 0.08f, bz, (4 + 14 * ease(s / 1.3f)) * k, argb(0.8f * Math.max(0, 1 - s / 1.6f), PALE), Air.DOT);
		for (int i = 0; i < 4; i++) {
			float a = s - 0.12f * i;
			if (a < 0 || a > 1.9f) continue;
			float r = (30 - 4 * i) * k * ease(a / 1.9f), fade = (float) Math.pow(1 - a / 1.9f, 1.5);
			glow.ground(bx, by + 0.1f + 0.01f * i, bz, r, argb(0.9f * fade, i % 2 == 0 ? BLUE : PALE), Air.RING + (i == 0 ? 0.3f : 0.16f));
			glow.ground(bx, by + 0.12f + 0.01f * i, bz, r * 0.86f, argb(0.35f * fade, WHITE), Air.RING + 0.3f);
		}
		float p = Math.min(1, s / 3), h = 16 * k * ease(p), m = s < 2.4f ? 1 : Math.max(0, 1 - (s - 2.4f) / 1.6f), in = Math.min(1, s * 6);
		if (m > 0) {
			for (int i = 0; i < 18; i += b.step) {
				float u = i / 17f, wob = (float) Math.sin(b.r[i] * 6.28 + s * 2 + u * 6) * 0.4f * k;
				glow.billboard(bx + wob, by + 0.5f + u * h, bz + (float) Math.cos(b.r[i] * 6.28 + s * 2 + u * 6) * 0.4f * k, (1.0f + 0.9f * (1 - u)) * k, 0, argb(0.34f * m * in * (0.6f + 0.4f * u), u < 0.4f ? BLUE : PALE), Air.DOT);
			}
			float grow = ease(s / 1.6f), R = 4.2f * k * grow, rr = 2.0f * k * grow, top = by + 0.5f + h;
			if (s > 0.2f) {
				for (int j = 0; j < 44; j += b.step) {
					float az = b.r[40 + j] * 6.2832f, u = b.r[100 + j] * 6.2832f + s * 2.2f, hz = R * 0.8f + rr * (float) Math.cos(u);
					float sn = (float) Math.sin(u);
					glow.billboard(bx + (float) Math.cos(az) * hz, top + rr * 0.8f * sn, bz + (float) Math.sin(az) * hz, (1.3f + 0.4f * b.r[150 + j]) * k, 0, argb(0.3f * m * grow, sn > 0.3f ? WHITE : sn > -0.4f ? PALE : BLUE), Air.DOT);
				}
				glow.billboard(bx, top, bz, 9 * k * grow, 0, argb(0.45f * m * grow, PALE), Air.DOT);
				glow.billboard(bx, top + rr * 0.5f, bz, 4 * k * grow, 0, argb(0.6f * m * grow, WHITE), Air.DOT);
			}
		}
		for (int i = 0; i < 64; i += b.step) {
			float life = 1.2f + 1.6f * b.r[200 + i];
			if (s > life) continue;
			float az = b.r[i] * 6.2832f, el = 0.15f + 1.2f * b.r[64 + i] * b.r[64 + i], v = (8 + 16 * b.r[128 + i]) * k, vh = v * (float) Math.cos(el), vy = v * (float) Math.sin(el);
			float fade = 1 - s / life;
			for (int q = 0; q < 3; q++) {
				float tq = Math.max(0, s - 0.035f * q), y = Math.max(0, vy * tq - 4.5f * tq * tq), hh = vh * Math.min(tq, 1.4f * vy / 9);
				glow.billboard(bx + (float) Math.cos(az) * hh, by + 0.4f + y, bz + (float) Math.sin(az) * hh, (0.26f - 0.07f * q) * Math.min(k, 1.5f), 0, argb(fade * (1 - 0.25f * q), q == 0 ? WHITE : q == 1 ? PALE : BLUE), Air.DOT);
			}
		}
		for (int i = 0; i < 26; i += b.step) {
			float az = b.r[260 + i] * 6.2832f, vh = (3 + 9 * b.r[290 + i]) * k, vy = (6 + 9 * b.r[320 + i]) * k, g2 = 14, land = 2 * vy / g2, tq = Math.min(s, land);
			float y = Math.max(0, vy * tq - 0.5f * g2 * tq * tq), size = (0.12f + 0.2f * b.r[350 + i]) * Math.min(k, 1.5f), fade = s < 3.5f ? 1 : Math.max(0, 1 - (s - 3.5f) / 0.8f);
			float x = bx + (float) Math.cos(az) * vh * tq, z = bz + (float) Math.sin(az) * vh * tq;
			normal.billboard(x, by + 0.15f + y, z, size, 0, argb(0.95f * fade, 0x15191E), Air.DOT);
			if (s < 0.8f) glow.billboard(x, by + 0.15f + y, z, size * 1.8f, 0, argb(0.7f * (1 - s / 0.8f), BLUE), Air.DOT);
		}
	}

	private static void mobs(Car c, java.util.UUID driver) {
		float kg = Rough.mobs(c, driver);
		if (kg == 0) return;
		c.crash = Math.max(c.crash, Math.min(1, kg / 120) * (3 + c.speed() * 0.1f));
		if (kg > 60) c.bump(0, c.forward() > 0 ? c.spec.nose() : -c.spec.tail(), Math.min(12, c.speed() * 0.5f));
		float left = 1 - 0.5f * kg / (kg + c.spec.mass());
		c.vx *= left;
		c.vz *= left;
	}

	private void controls(Minecraft mc) {
		var o = mc.options;
		boolean free = mc.screen == null;
		Car c = driving.car;
		c.gas = free && o.keyUp.isDown() ? 1 : 0;
		c.stop = free && o.keyDown.isDown() ? 1 : 0;
		float to = free ? (o.keyRight.isDown() ? 1 : 0) - (o.keyLeft.isDown() ? 1 : 0) : 0;
		c.wheel += Math.clamp(to - c.wheel, -0.45f, 0.45f);
		c.handbrake = free && o.keyJump.isDown();
		c.automatic = automatic.v;
		// the car notices rain and dusk itself, the keys change it afterwards
		boolean rain = mc.level.getRainLevel(1) > 0.3f, dusk = rain || dev.fgf.render.Skies.day() < 0.6f;
		if (rain != rained) driving.wipers = rain;
		if (dusk != dusky) driving.lamps = dusk;
		rained = rain;
		dusky = dusk;
		driving.horn = free && held(GLFW.GLFW_KEY_H);
		driving.oBack = driving.back;
		boolean looks = free && !driving.car.spec.id().equals("agera") && held(GLFW.GLFW_KEY_V);
		driving.back = Math.clamp(driving.back + (looks ? 1 : -1) / 7f, 0, 1); // 0.35 s there and back
		if (turnKey == Cabin.PRESS / 2) driving.press = Cabin.PRESS;
		if (turnKey > 0 && (--turnKey == 0 || !c.running && c.gas + c.stop > 0)) { // who is in a hurry drives off at once
			c.running = !c.running;
			turnKey = 0;
		}
	}

	/** What everybody who sits in a car can do: another camera, and a look at the radio. */
	private void head(Minecraft mc) {
		boolean free = mc.screen == null, side = free && GLFW.glfwGetMouseButton(mc.getWindow().handle(), GLFW.GLFW_MOUSE_BUTTON_5) == 1;
		if (side && !mouse) camera();
		mouse = side;
		boolean click = free && mc.options.keyUse.isDown();
		if (click && !clicked && pointed()) ask(sitting(), Rider.RADIO);
		clicked = click;
		mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); // the arms of the first person view stay away
	}

	private void ride(Minecraft mc, Parked p) {
		Car c = p.car;
		var me = mc.player;
		double ox = me.getX(), oy = me.getY(), oz = me.getZ();
		int side = p == driving ? -1 : 1;
		double[] was = seatAt(c, side, c.ox, c.oy, c.oz, c.oYaw), now = seatAt(c, side, c.x, c.y, c.z, c.yaw);
		put(now[0], now[1], now[2]);
		me.xo = me.xOld = was[0];
		me.yo = me.yOld = was[1];
		me.zo = me.zOld = was[2];
		look = net.minecraft.util.Mth.wrapDegrees(me.getYRot() - lastYaw);
		me.setYRot(c.yaw + look);
		me.yRotO = c.oYaw + look;
		me.yBodyRot = me.yBodyRotO = c.yaw;
		lastYaw = c.yaw;
		oChase = chase;
		float aimAt = c.yaw - Math.clamp(c.drift(), -50, 50) * -0.35f;
		chase += net.minecraft.util.Mth.wrapDegrees(aimAt - chase) * 0.24f;
		if (c.crash > 6 && !me.isCreative()) hurt(mc, (c.crash - 6) * 0.5f);
		if (p == driving) skid(p);
	}

	/** The eyes of the driver in the car, or of who sits beside: side -1 or 1. */
	static Vector3f eye(Car c, int side) {
		return side < 0 ? eye(c) : eye(c).mul(-1, 1, 1);
	}

	private static Vector3f eye(Car c) {
		var m = CarModel.get(c.spec.id());
		var at = m == null ? null : m.part("eye");
		return new Vector3f(at == null ? EYE : at.pivot).mul(Spec.BIG);
	}

	/** How much higher than in a sports car the seat is. */
	static float lift(Car c) {
		var m = CarModel.get(c.spec.id());
		var at = m == null ? null : m.part("seat");
		return at == null || at.pivot.y < 0.6f ? 0 : (at.pivot.y - 0.345f) * Spec.BIG;
	}

	private static double[] seatAt(Car c, int side, double x, double y, double z, float yaw) {
		Vector3f eye = eye(c, side);
		double r = Math.toRadians(yaw), right = eye.x, ahead = -eye.z;
		return new double[]{x - Math.cos(r) * right - Math.sin(r) * ahead, y + 0.02 + lift(c), z - Math.sin(r) * right + Math.cos(r) * ahead};
	}

	private static void hurt(Minecraft mc, float much) {
		var server = mc.getSingleplayerServer();
		var id = mc.player.getUUID();
		if (server != null) server.execute(() -> {
			var sp = server.getPlayerList().getPlayer(id);
			if (sp != null) sp.hurtServer(sp.level(), sp.damageSources().flyIntoWall(), Math.min(much, 12));
		});
	}

	private void skid(Parked p) {
		Car c = p.car;
		float w = c.spec.halfWidth() * 0.84f;
		float strong = Math.max(c.slide, c.wheelspin);
		boolean now = c.grounded && strong > 0.34f;
		long t = System.currentTimeMillis();
		float[] at = new float[12];
		for (int i = 0; i < 4; i++) {
			double right = i % 2 == 0 ? -w : w, ahead = i < 2 ? -c.spec.rear() : c.spec.front();
			at[i * 3] = (float) c.px(right, ahead);
			at[i * 3 + 1] = (float) c.y + 0.02f;
			at[i * 3 + 2] = (float) c.pz(right, ahead);
		}
		double r = Math.toRadians(c.yaw);
		if (now && marking && marks.v && Math.abs(c.pitch) + Math.abs(c.roll) < 12) for (int i = 0; i < 2; i++) {
			lines.add(new Mark(last[i * 3], last[i * 3 + 1], last[i * 3 + 2], at[i * 3], at[i * 3 + 1], at[i * 3 + 2], (float) -Math.cos(r) * 0.14f, (float) -Math.sin(r) * 0.14f, t, Math.min(1, strong * 1.4f)));
			while (lines.size() > 900) lines.poll();
		}
		if (now && smoke.v) for (int i = 0; i < 2; i++) {
			Puff f = new Puff();
			f.x = at[i * 3];
			f.y = at[i * 3 + 1] + 0.12f;
			f.z = at[i * 3 + 2];
			f.vx = c.vx * 0.12f + (float) (Math.random() - 0.5) * 0.8f;
			f.vy = 0.5f + (float) Math.random() * 0.5f;
			f.vz = c.vz * 0.12f + (float) (Math.random() - 0.5) * 0.8f;
			f.size = 0.28f + strong * 0.4f;
			f.born = t;
			f.color = switch (road.kind) {
				case SAND -> 0xD8C48C;
				case EARTH, GRASS, GRAVEL -> 0x8A7358;
				case SNOW, ICE -> 0xF2F8FF;
				case WATER -> 0xBFE2F2;
				default -> 0xD9DEE4;
			};
			puffs.add(f);
			while (puffs.size() > 700) puffs.poll();
		}
		System.arraycopy(at, 0, last, 0, 12);
		marking = now;
		trails.add(new float[]{at[0], at[1] + 0.06f, at[2], at[3], at[4] + 0.06f, at[5], Math.clamp((c.speed() - 6) / 22, 0, 1)});
		while (trails.size() > 34) trails.poll();
	}

	private static void strip(Air a, float ax, float ay, float az, float bx, float by, float bz, float wx, float wz, int from, int to, float kind) {
		a.vertex(ax - wx, ay, az - wz, -1, 0, from, kind);
		a.vertex(ax + wx, ay, az + wz, 1, 0, from, kind);
		a.vertex(bx + wx, by, bz + wz, 1, 0, to, kind);
		a.vertex(bx - wx, by, bz - wz, -1, 0, to, kind);
	}

	private void effects(Air normal, Air glow, float partial) {
		if (!on()) return;
		var cam = Project.camera();
		float cx = (float) cam.x, cy = (float) cam.y, cz = (float) cam.z;
		long t = System.currentTimeMillis();
		while (!lines.isEmpty() && t - lines.peek().born > 25_000) lines.poll();
		for (Mark m : lines) {
			int a = (int) (150 * m.dark * Math.clamp((25_000 - (t - m.born)) / 6000f, 0, 1)) << 24 | 0x08090A;
			strip(normal, m.ax - cx, m.ay - cy, m.az - cz, m.bx - cx, m.by - cy, m.bz - cz, m.wx, m.wz, a, a, Air.SOLID);
		}
		booms.removeIf(b -> t - b.born > 4600);
		for (Boom b : booms) boom(normal, glow, b, (t - b.born) / 1000f, cx, cy, cz);
		while (!puffs.isEmpty() && t - puffs.peek().born > 1600) puffs.poll();
		for (Puff f : puffs) {
			float s = (t - f.born) / 1000f, k = s / 1.6f;
			int dim = dev.fgf.ui.Theme.mix(0xFF000000 | f.color, 0xFF000000, 0.62f * (1 - dev.fgf.render.Skies.day())) & 0xFFFFFF;
			normal.billboard(f.x + f.vx * s - cx, f.y + f.vy * s - cy, f.z + f.vz * s - cz, f.size * (1 + k * 3.2f), 0, (int) (70 * (1 - k) * Math.min(1, s * 8)) << 24 | dim, Air.DOT);
		}
		if (ribbon.v && driving != null && trails.size() > 1) {
			float[] old = null;
			int n = 0;
			for (float[] q : trails) {
				if (old != null) for (int i = 0; i < 2; i++) {
					float k = (float) n / trails.size(), o = (n - 1f) / trails.size();
					int to = dev.fgf.ui.Theme.alpha(trail.v, k * k * 0.85f * q[6]), from = dev.fgf.ui.Theme.alpha(trail.v, Math.max(0, o * o) * 0.85f * old[6]);
					float ax = old[i * 3] - cx, ay = old[i * 3 + 1] - cy, az = old[i * 3 + 2] - cz, bx = q[i * 3] - cx, by = q[i * 3 + 1] - cy, bz = q[i * 3 + 2] - cz;
					glow.vertex(ax, ay, az, 0, 0, from, Air.SOLID);
					glow.vertex(ax, ay + 0.055f, az, 0, 0, from, Air.SOLID);
					glow.vertex(bx, by + 0.055f, bz, 0, 0, to, Air.SOLID);
					glow.vertex(bx, by, bz, 0, 0, to, Air.SOLID);
				}
				old = q;
				n++;
			}
		}
		Pit.bits(normal, glow, cx, cy, cz);
		for (Parked p : CarRender.seen()) {
			if (p.pit != null) p.pit.draw(glow, p, partial());
			if (p.pit != null && p.pit.there(partial()) < 0.6f) continue; // half a car carries no plate
			halo(glow, p);
			plate(normal, p);
			Dash.draw(normal, p);
			Cabin.belts(normal, p, partial());
		}
	}

	/** Lamps that shine towards the camera blind a little, most at night. */
	private static void halo(Air glow, Parked p) {
		if (!p.lamps || seated(p)) return;
		Vector3f mid = p.root.transformPosition(CarRender.place(p, "lamp").mul(0, 1, 1, new Vector3f())), ahead = p.root.transformDirection(0, 0, -1, new Vector3f()).normalize(), side = p.root.transformDirection(1, 0, 0, new Vector3f()).normalize();
		float dark = 1 - 0.75f * dev.fgf.render.Skies.day(), w = CarRender.place(p, "lamp").x * Spec.BIG, len = p.car.spec.nose() + p.car.spec.tail();
		for (int i = -1; i <= 1; i += 2) {
			for (int end = 0; end < 2; end++) {
				Vector3f at = new Vector3f(side).mul(w * i).add(mid);
				if (end == 1) at.add(new Vector3f(ahead).mul(-len));
				float d = at.length(), face = -at.dot(ahead) / Math.max(d, 0.1f) * (end == 0 ? 1 : -1);
				if (face < 0.1f || d < 1) continue;
				at.mul(1 - 0.35f / d); // in front of the glass
				float k = end == 0 ? face * face * face : face * (p.car.brake > 0.05f || p.car.handbrake && p.car.running ? 0.8f : 0.4f), size = (end == 0 ? 0.5f + 0.022f * d : 0.35f) * (0.6f + 0.6f * k);
				int color = end == 0 ? 0xE8F1FF : 0xFF1810;
				glow.billboard(at.x, at.y, at.z, size, 0, (int) (150 * k * dark) << 24 | color, Air.DOT);
				if (end == 0) glow.billboard(at.x, at.y, at.z, size * 0.32f, 0, (int) (230 * k * dark) << 24 | color, Air.DOT);
			}
		}
	}

	/** Where cars are: middle and direction, 4 numbers each, for passes that must leave them out. */
	public static Vector4f[] places(int most) {
		var v = new Vector4f[most];
		var seen = CarRender.seen();
		for (int i = 0; i < most; i++) v[i] = i < seen.size() ? new Vector4f(seen.get(i).root.m30(), seen.get(i).root.m31(), seen.get(i).root.m32(), (float) Math.toRadians(seen.get(i).car.yaw)) : new Vector4f(0, -9999, 0, 0);
		return v;
	}

	/** The name of the player on the number plate. */
	private void plate(Air a, Parked p) {
		Matrix4f m = CarRender.part(p, "plate");
		if (m == null || m.m30() * m.m30() + m.m32() * m.m32() > 1600) return;
		String name = p.owner;
		SdfFont f = SdfFont.BOLD;
		float wide = 0;
		for (int i = 0; i < name.length(); i++) wide += advance(f, name.charAt(i));
		float size = Math.min(0.095f, 0.40f / wide);
		Matrix4f at = new Matrix4f(m).translate(-wide * size / 2, 0, 0.012f).scale(size);
		float x = 0;
		for (int i = 0; i < name.length(); i++) x += a.letter(f, name.charAt(i), x, at, 0, 0xFF101418, 0);
	}

	static float advance(SdfFont f, int c) {
		var q = f.glyph(c);
		return q == null ? 0.3f : q.advance();
	}

	/** Which car, and which part of it, the player looks at. */
	private void aim(Minecraft mc) {
		target = null;
		if (sitting() != null || mc.screen != null) return;
		Vec3 eye = mc.player.getEyePosition(), dir = mc.player.getViewVector(1);
		for (Parked p : all) if (within(p, eye)) { // from the cargo room: the door behind which the view leaves it
			target = p;
			zone = -1;
			Car c = p.car;
			for (double d = 0.1; d < 4.6; d += 0.1) {
				double r = right(c, eye.x + dir.x * d, eye.z + dir.z * d) / Spec.BIG, a = ahead(c, eye.x + dir.x * d, eye.z + dir.z * d) / Spec.BIG;
				if (a > VanBody.FRONT || r < -VanBody.WALL) return;
				if (a < VanBody.BACK || r > VanBody.WALL && a < 0.72 && a > -0.50) zone = a < VanBody.BACK ? Parked.BACK : Parked.HOOD;
				if (zone >= 0 || r > VanBody.WALL) return;
			}
			return;
		}
		for (double d = 0.3; d < 4.6 && target == null; d += 0.15) {
			double x = eye.x + dir.x * d, y = eye.y + dir.y * d, z = eye.z + dir.z * d;
			for (Parked p : all) {
				Car c = p.car;
				double ahead = ahead(c, x, z), right = right(c, x, z);
				if (y < c.y || y > c.y + c.spec.height() + 0.4 || Math.abs(right) > c.spec.halfWidth() + 0.1 || ahead > c.spec.nose() + 0.1 || ahead < -c.spec.tail() - 0.1) continue;
				if (c.spec.van()) zone = ahead < -2.55 ? Parked.BACK : right < 0 ? Parked.LEFT : ahead > 0.83 ? Parked.RIGHT : Parked.HOOD;
				else zone = ahead > c.spec.front() * 0.72 ? Parked.HOOD : ahead < -c.spec.rear() * 0.55 ? Parked.BACK : right < 0 ? Parked.LEFT : Parked.RIGHT;
				if (p.told != null && (zone != Parked.RIGHT || p.taken[1])) return; // the car of another player: only the seat beside him is free
				target = p;
				break;
			}
		}
	}

	private static double ahead(Car c, double x, double z) {
		double r = Math.toRadians(c.yaw);
		return -Math.sin(r) * (x - c.x) + Math.cos(r) * (z - c.z);
	}

	private static double right(Car c, double x, double z) {
		double r = Math.toRadians(c.yaw);
		return -Math.cos(r) * (x - c.x) - Math.sin(r) * (z - c.z);
	}

	/** Whether this place is in the cargo room of a van. */
	static boolean within(Parked p, Vec3 at) {
		Car c = p.car;
		double r = right(c, at.x, at.z) / Spec.BIG, a = ahead(c, at.x, at.z) / Spec.BIG, y = at.y - c.y - Math.tan(Math.toRadians(c.pitch)) * a * Spec.BIG;
		return c.spec.van() && Math.abs(r) < VanBody.WALL + 0.02 && a < VanBody.FRONT && a > VanBody.BACK - 0.05 && y > 0.3 && y < VanBody.ROOF * Spec.BIG + 0.1;
	}

	private void camera() {
		camera = (camera + 1) % 3;
		var p = Minecraft.getInstance().player;
		p.setXRot(camera == CHASE ? 10 : 4);
		p.setYRot(sitting().car.yaw);
		lastYaw = sitting().car.yaw;
	}

	/** A key of the keyboard. True: the car took it. */
	public static boolean key(int key, int action) {
		var mc = Minecraft.getInstance();
		if (module == null || !module.on() || action != 1 || mc.screen != null || mc.player == null) return false;
		key = module.mapped(key);
		if (key < 0) return false;
		return module.driving != null ? module.drive(key) : module.guest != null ? module.along(key) : module.outside(key);
	}

	private Setting.Key bind(String id, String name, int def) {
		return key("key_" + id, name, def);
	}

	/** The key as the switches below know it, which is the default one. -1: a default that was given away. */
	private int mapped(int pressed) {
		for (Setting.Key k : binds) if (k.v == pressed) return k.def;
		for (Setting.Key k : binds) if (k.def == pressed) return -1;
		return pressed;
	}

	/** The name on a key cap, for the key that is bound now. */
	private String label(String cap) {
		for (Setting.Key k : binds) {
			if (!name(k.def).equals(cap) && !(k.def == GLFW.GLFW_KEY_DELETE && cap.equals("DEL"))) continue;
			return k.v == k.def ? cap : k.v < 0 ? "-" : name(k.v);
		}
		return cap;
	}

	private static String name(int code) {
		return com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(code).getDisplayName().getString().toUpperCase(java.util.Locale.ROOT);
	}

	private boolean held(int def) {
		for (Setting.Key k : binds) if (k.def == def) return k.v >= 0 && GLFW.glfwGetKey(Minecraft.getInstance().getWindow().handle(), k.v) == 1;
		return false;
	}

	private boolean outside(int key) {
		var mc = Minecraft.getInstance();
		if (target == null || entering != null) return false;
		if (target.pit != null && target.pit.busy()) return key == GLFW.GLFW_KEY_E || key == GLFW.GLFW_KEY_F || key == GLFW.GLFW_KEY_R || key == GLFW.GLFW_KEY_DELETE;
		if (key == GLFW.GLFW_KEY_E) {
			entering = target;
			beside = seat() > 0;
			boolean in = within(target, mc.player.getEyePosition()); // climbs over from the cargo room
			enterIn = in ? 1 : 7;
			if (!in && target.told == null) target.wide[beside ? Parked.RIGHT : Parked.LEFT] = true;
		} else if (key == GLFW.GLFW_KEY_F) {
			if (zone >= 0 && door()) ask(target, zone);
		}
		else if (key == GLFW.GLFW_KEY_G) {
			if (!within(target, mc.player.getEyePosition())) return false;
			ask(target, Rider.RADIO);
		}
		else if (key == GLFW.GLFW_KEY_R && (broken(target) || target.told == null && target.car.hp < Health.FULL)) {
			target.mending = 30; // 1.5 s
			target.car.hp = Health.FULL;
			if (broken(target)) repair(target);
		}
		else if (key == GLFW.GLFW_KEY_DELETE && target.told == null) { // twice, so that no car goes by mistake
			if (System.currentTimeMillis() - asked < 2500) remove(target);
			asked = System.currentTimeMillis() - (System.currentTimeMillis() - asked < 2500 ? 5000 : 0);
		}
		else return false;
		return true;
	}

	/** The seat the key takes: -1 at the wheel, 1 beside it. */
	private int seat() {
		return target.told != null || zone == Parked.RIGHT ? 1 : -1;
	}

	/** Doors of others open only from inside. */
	private boolean door() {
		return target.told == null || within(target, Minecraft.getInstance().player.getEyePosition());
	}

	/** The keys of the seat beside the driver. */
	private boolean along(int key) {
		switch (key) {
			case GLFW.GLFW_KEY_E -> out();
			case GLFW.GLFW_KEY_C -> camera();
			case GLFW.GLFW_KEY_B -> ask(guest, Rider.WINDOW);
			case GLFW.GLFW_KEY_G -> ask(guest, Rider.RADIO);
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Belt off, door open, then out. */
	private void out() {
		if (leaving > 0) return;
		Parked p = sitting();
		leaving = p.loosen = Parked.LOOSE;
		p.loosening = p == driving ? -1 : 1;
		if (p.told == null) p.wide[p == driving ? Parked.LEFT : Parked.RIGHT] = true;
	}

	/** Only the van has one. */
	private static boolean radio(Parked p) {
		if (!p.car.spec.van()) return false;
		p.radio(!p.radio, Minecraft.getInstance().level.getGameTime());
		return true;
	}

	/** Whether the driver looks at the radio. */
	private boolean pointed() {
		Parked in = sitting();
		var m = in == null || camera != COCKPIT ? null : CarModel.get(in.car.spec.id());
		var at = m == null ? null : m.part("radio");
		var me = Minecraft.getInstance().player;
		if (at == null || me == null) return false;
		double yaw = Math.toRadians(me.getYRot() - in.car.yaw), pitch = Math.toRadians(me.getXRot());
		Vector3f to = new Vector3f(at.pivot).mul(Spec.BIG).sub(eye(in.car, in == driving ? -1 : 1)).normalize();
		return to.dot((float) (Math.sin(yaw) * Math.cos(pitch)), (float) -Math.sin(pitch), (float) (-Math.cos(yaw) * Math.cos(pitch))) > 0.985f;
	}

	private boolean drive(int key) {
		Parked p = driving;
		switch (key) {
			case GLFW.GLFW_KEY_E -> out();
			case GLFW.GLFW_KEY_L -> p.lamps = !p.lamps;
			case GLFW.GLFW_KEY_N -> p.wipers = !p.wipers;
			case GLFW.GLFW_KEY_B -> p.down[0] = p.down[1] = !p.down[0];
			case GLFW.GLFW_KEY_G -> {
				if (!p.car.spec.van()) return false;
				ask(p, Rider.RADIO);
			}
			case GLFW.GLFW_KEY_C -> camera();
			case GLFW.GLFW_KEY_X -> turnKey = turnKey > 0 ? turnKey : Cabin.PRESS / 2 + 1;
			case GLFW.GLFW_KEY_LEFT -> p.blink = p.blink == -1 ? 0 : -1;
			case GLFW.GLFW_KEY_RIGHT -> p.blink = p.blink == 1 ? 0 : 1;
			case GLFW.GLFW_KEY_UP -> p.hazard = !p.hazard;
			case GLFW.GLFW_KEY_M -> automatic.v = !automatic.v;
			case GLFW.GLFW_KEY_R -> p.car.shift(1);
			case GLFW.GLFW_KEY_F -> p.car.shift(-1);
			case GLFW.GLFW_KEY_H -> {
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Offset from the eyes, yaw, pitch, 1 = the player is drawn. */
	public static float[] view(Entity e, float partial) {
		frame = partial;
		var mc = Minecraft.getInstance();
		if (module == null || e != mc.player) return null;
		if (module.sitting() != null) return module.film(e, partial);
		if (!(Solid.ride instanceof Parked p) || !mc.options.getCameraType().isFirstPerson()) return null;
		return new float[]{0, 0, 0, e.getYRot() + (p.car.oYaw - p.car.yaw) * (1 - partial), e.getXRot(), 0}; // the head turns with the car, not in steps
	}

	private float backYaw, backPitch; // where the head looked when the look back began

	private float[] film(Entity e, float partial) {
		Car c = sitting().car;
		Vec3 eye = e.getEyePosition(partial);
		float now = e.getYRot() - c.yaw, yaw = c.oYaw + (c.yaw - c.oYaw) * partial + now, pitch = e.getXRot();
		double x = c.ox + (c.x - c.ox) * partial, y = c.oy + (c.y - c.oy) * partial, z = c.oz + (c.z - c.oz) * partial;
		float turned = 0, rear = 0;
		if (camera == COCKPIT && driving != null) {
			float k = driving.oBack + (driving.back - driving.oBack) * partial;
			turned = k * k * (3 - 2 * k);
			if (k == 0) {
				backYaw = now;
				backPitch = pitch;
			} else { // firmly to the rear window, the mouse only moves the head a little from there
				float from = net.minecraft.util.Mth.wrapDegrees(backYaw), side = Math.clamp(net.minecraft.util.Mth.wrapDegrees(now - backYaw) * 0.5f, -20, 20);
				rear = from + (180 + side - from) * turned;
				pitch = backPitch + (Math.clamp((pitch - backPitch) * 0.5f, -10, 10) - backPitch) * turned;
			}
		}
		if (camera != CHASE) {
			Vector3f v = new Matrix4f().rotateY((float) Math.toRadians(180 - (yaw - now))).rotateX((float) Math.toRadians(c.oPitch + (c.pitch - c.oPitch) * partial)).rotateZ((float) -Math.toRadians(c.oRoll + (c.roll - c.oRoll) * partial))
					.transformPosition(camera == COCKPIT ? eye(c, driving != null ? -1 : 1).mul(1 - turned, 1, 1) : c.spec.van() ? new Vector3f(0, 1.55f, -2.80f) : new Vector3f(0, 1.13f, -c.spec.nose() * 0.55f));
			return new float[]{(float) (x + v.x - eye.x), (float) (y + v.y - eye.y), (float) (z + v.z - eye.z), turned > 0 ? yaw - now + rear : yaw, pitch - c.pitch * (1 - 2 * turned), 1};
		}
		yaw = oChase + net.minecraft.util.Mth.wrapDegrees(chase - oChase) * partial + now;
		double tall = Math.max(0, c.spec.height() - 1.7), dist = far.v + Math.min(c.speed() * 0.022, 1.2) + tall * 2, a = Math.toRadians(yaw), b = Math.toRadians(pitch);
		Vec3 from = new Vec3(x, y + 1.32 + tall, z), to = from.add(Math.sin(a) * Math.cos(b) * dist, Math.sin(b) * dist + 0.25, -Math.cos(a) * Math.cos(b) * dist);
		var hit = e.level().clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, e));
		if (hit.getType() != HitResult.Type.MISS) to = from.lerp(hit.getLocation(), 0.92);
		return new float[]{(float) (to.x - eye.x), (float) (to.y - eye.y), (float) (to.z - eye.z), yaw, pitch, 1};
	}

	/** Below 1 in a car with a low roof: the driver is smaller there and sits deeper. */
	static float fit(Car c) {
		return Math.clamp((c.spec.height() - eye(c).y) / (0.236f * Spec.BIG), 0.7f, 1);
	}

	/** True inside a car near by: no drop of rain falls to the ground there. */
	public static boolean dry(double x, double y, double z) {
		if (module == null) return false;
		for (Parked p : CarRender.seen()) {
			Car c = p.car;
			double r = Math.toRadians(c.yaw), dx = x - c.x, dz = z - c.z, ahead = -Math.sin(r) * dx + Math.cos(r) * dz;
			if (Math.abs(Math.cos(r) * dx + Math.sin(r) * dz) < c.spec.halfWidth() + 0.1 && ahead < c.spec.nose() + 0.1 && ahead > -c.spec.tail() - 0.1 && y < c.y + c.spec.height() && y > c.y - 1) return true;
		}
		return false;
	}

	/** The driver is a little smaller than a standing player, or the head would stick out of the roof. */
	public static void seat(Avatar who, AvatarRenderState s, float partial) {
		Parked in = module == null ? null : module.seatOf(who);
		if (in == null) {
			Guest g = module == null || module.riders.isEmpty() ? null : module.riders.get(who.getUUID());
			if (g != null && g.car != null) along(g, s, partial);
			return;
		}
		Car c = in.car;
		if (who != Minecraft.getInstance().player) { // the car of another player is smoother than the player in it
			double[] at = seatAt(c, module.side(who), c.ox + (c.x - c.ox) * partial, c.oy + (c.y - c.oy) * partial, c.oz + (c.z - c.oz) * partial, c.oYaw + (c.yaw - c.oYaw) * partial);
			s.x = at[0];
			s.y = at[1];
			s.z = at[2];
		}
		s.scale *= size(c);
		s.nameTag = null;
		s.isCrouching = s.showCape = false;
		s.rightHandItemState.clear();
		s.leftHandItemState.clear();
		if (s.chestEquipment.is(net.minecraft.world.item.Items.ELYTRA)) s.chestEquipment = net.minecraft.world.item.ItemStack.EMPTY;
		var worn = s.getData(dev.fgf.look.Outfit.KEY);
		if (worn != null) s.setData(dev.fgf.look.Outfit.KEY, null); // wings and hats would stick out of the roof
		s.bodyRot = c.oYaw + (c.yaw - c.oYaw) * partial;
		s.yRot = Math.clamp(net.minecraft.util.Mth.wrapDegrees(who.getYRot() - c.yaw), -70, 70);
	}

	static float size(Car c) {
		return SMALL * Spec.BIG * fit(c);
	}

	/** A colour in the light of the world, for things that are drawn without it. */
	static int dim(int argb) {
		return dev.fgf.ui.Theme.mix(argb, 0xFF000000, 0.12f + 0.66f * (1 - dev.fgf.render.Skies.day()));
	}

	/** Somebody who walks in the car of another player or stands on it goes exactly with the car on this screen. */
	private static void along(Guest g, AvatarRenderState s, float partial) {
		Car c = g.car.car;
		double r = g.or + (g.r - g.or) * partial, a = g.oa + (g.a - g.oa) * partial, yaw = Math.toRadians(c.oYaw + (c.yaw - c.oYaw) * partial), sin = Math.sin(yaw), cos = Math.cos(yaw);
		s.x = c.ox + (c.x - c.ox) * partial - cos * r - sin * a;
		s.y = c.oy + (c.y - c.oy) * partial + g.oy + (g.y - g.oy) * partial + rise(c.oPitch + (c.pitch - c.oPitch) * partial, c.oRoll + (c.roll - c.oRoll) * partial, r, a);
		s.z = c.oz + (c.z - c.oz) * partial - sin * r + cos * a;
		s.bodyRot = (float) Math.toDegrees(yaw) + g.oYaw + net.minecraft.util.Mth.wrapDegrees(g.yaw - g.oYaw) * partial;
		s.yRot = 0;
		s.walkAnimationSpeed = Math.min(1, (float) Math.hypot(g.r - g.or, g.a - g.oa) * 4); // the legs do not run as fast as the car drives
	}

	/** -1 at the wheel, 1 beside it. */
	private int side(Entity who) {
		if (who == Minecraft.getInstance().player) return driving != null ? -1 : 1;
		Guest g = riders.get(who.getUUID());
		return g != null && g.car != null && g.told.seat() == 1 ? 1 : -1;
	}

	/** The car this player sits in, null when on foot. */
	private Parked seatOf(Entity who) {
		if (who == Minecraft.getInstance().player) return sitting();
		Guest g = who == null || riders.isEmpty() ? null : riders.get(who.getUUID());
		if (g != null && g.car != null && g.told.seat() == 1) return g.car;
		if (others.isEmpty() || !(who instanceof net.minecraft.world.entity.player.Player p)) return null;
		var of = others.get(p.getUUID());
		if (of != null) for (Parked c : of.values()) if (!c.driver.isEmpty()) return c;
		return null;
	}

	/** Whoever sits in a car leans with it. */
	public static void root(AvatarRenderState s, com.mojang.blaze3d.vertex.PoseStack pose) {
		var mc = Minecraft.getInstance();
		if (module == null || mc.level == null || module.sitting() == null && module.others.isEmpty() && module.riders.isEmpty()) return;
		Entity who = mc.level.getEntity(s.id);
		Parked in = module.seatOf(who);
		if (in == null) return;
		Car c = in.car;
		float partial = partial();
		Vector3f feet = eye(c, module.side(who)).setComponent(1, 0.02f + lift(c));
		var lean = new org.joml.Quaternionf().rotateX((float) Math.toRadians(c.oPitch + (c.pitch - c.oPitch) * partial)).rotateZ((float) -Math.toRadians(c.oRoll + (c.roll - c.oRoll) * partial));
		Vector3f to = lean.transform(new Vector3f(feet)).sub(feet).div(s.scale);
		pose.translate(to.x, to.y, to.z);
		pose.mulPose(lean);
	}

	/** Sitting, hands on the wheel. True: nothing else poses the player. */
	public static boolean pose(PlayerModel m, AvatarRenderState s) {
		var mc = Minecraft.getInstance();
		if (module == null || mc.level == null) return false;
		boolean me = mc.player != null && s.id == mc.player.getId();
		if (me && Climb.now != null) {
			Climb.now.pose(m, partial());
			return true;
		}
		if (!me && module.others.isEmpty() && module.riders.isEmpty()) return false;
		Entity who = me ? mc.player : mc.level.getEntity(s.id);
		Parked in = module.seatOf(who);
		if (me) m.head.visible = in == null || module.camera != COCKPIT;
		if (in == null) return false;
		Sit sit = Sit.in(in.car);
		m.head.y = sit.neckY();
		m.head.z = sit.neckZ() - Sit.AHEAD;
		m.head.xScale = m.head.yScale = m.head.zScale = Sit.HEAD;
		m.body.y = sit.neckY();
		m.body.z = sit.neckZ();
		m.body.xRot = -sit.lean();
		m.body.xScale = Sit.WIDE;
		m.body.yScale = sit.length() / 12;
		m.rightArm.x = -4.2f;
		m.leftArm.x = 4.2f;
		m.rightArm.y = m.leftArm.y = sit.y(1.8f);
		m.rightArm.z = m.leftArm.z = sit.z(1.8f);
		if (me && module.camera == COCKPIT) { // elbows out and down: the driver wants to see the instruments
			m.rightArm.x -= 3;
			m.leftArm.x += 3;
			m.rightArm.y += 2;
			m.leftArm.y += 2;
		}
		m.rightLeg.x = -1.75f;
		m.leftLeg.x = 1.75f;
		m.rightLeg.y = m.leftLeg.y = sit.y(sit.length() - Sit.HIP);
		m.rightLeg.z = m.leftLeg.z = sit.z(sit.length() - Sit.HIP);
		float partial = partial();
		int side = module.side(who);
		hold(m.rightArm, in, side, true, s, partial);
		hold(m.leftArm, in, side, false, s, partial);
		step(m.rightLeg, in, side, true, s, partial);
		step(m.leftLeg, in, side, false, s, partial);
		return true;
	}

	/** Points an arm at its place on the wheel and gives it the length it needs, so that the hand stays there while the wheel turns. */
	private static void hold(net.minecraft.client.model.geom.ModelPart arm, Parked in, int side, boolean right, AvatarRenderState s, float partial) {
		Vector3f to = Cabin.hand(in, side, right, partial);
		if (to == null) {
			arm.setRotation(-1.30f, 0, 0);
			return;
		}
		arm.xScale = arm.zScale = 0.62f;
		reach(arm, in.car, side, to, 9.6f, arm.x < 0 ? -1 : 1, s, partial); // the middle of the arm lies one pixel beside its joint
	}

	/** Puts a foot on its pedal and keeps it there while the pedal goes down. */
	private static void step(net.minecraft.client.model.geom.ModelPart leg, Parked in, int side, boolean right, AvatarRenderState s, float partial) {
		Vector3f to = side < 0 ? in.sole(right, partial) : in.rest(right);
		if (to == null) {
			leg.setRotation(-1.38f, right ? 0.10f : -0.10f, 0);
			return;
		}
		leg.xScale = 0.8f;
		leg.zScale = Sit.THIN;
		reach(leg, in.car, side, to, 12, 0, s, partial);
	}

	/** Turns and stretches an arm or a leg of this length until it ends at a point of the car. */
	private static void reach(net.minecraft.client.model.geom.ModelPart arm, Car c, int seat, Vector3f to, float length, float side, AvatarRenderState s, float partial) {
		to.mul(Spec.BIG);
		// from the car to the pixels of the player model, which leans with the car and has its axes turned over
		Vector3f eye = eye(c, seat);
		float k = 16 / (s.scale * 0.9375f), x = -(to.x - eye.x) * k, y = 1.501f * 16 - (to.y - 0.02f - lift(c)) * k, z = (to.z - eye.z) * k;
		float dx = x - arm.x, dy = y - arm.y, dz = z - arm.z;
		for (int i = 0; i < 3; i++) {
			float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
			arm.setRotation((float) -Math.acos(Math.clamp(dy / len, -1, 1)), (float) Math.atan2(-dx, -dz), 0);
			arm.yScale = Math.clamp(len / length, 0.7f, 1.7f);
			dx = x - arm.x - (float) Math.cos(arm.yRot) * side * arm.xScale;
			dz = z - arm.z + (float) Math.sin(arm.yRot) * side * arm.xScale;
		}
	}

	private void hud(GuiGraphics g) {
		var mc = Minecraft.getInstance();
		if (!on() || mc.options.hideGui || mc.player == null) return;
		barStep();
		card += ((target != null && entering == null ? 1 : 0) - card) * 0.2f;
		if (sitting() == null && card < 0.02f && barIn <= 0) return;
		Draw d = DRAW.begin(g);
		float w = g.guiWidth(), h = g.guiHeight();
		if (barIn > 0) {
			float k = barIn * barIn * (3 - 2 * barIn);
			d.alpha = k;
			bar(d, barHp, w / 2, h - 98 + (1 - k) * 14); // above the keys, the hotbar and the bars
			d.alpha = 1;
		}
		if (sitting() == null) {
			if (target != null) {
				card(d, w / 2, h - 88 + (1 - card) * 10);
			}
		} else {
			if (gauge.v && driving != null) gauge(d, w - 66, h - 76);
			Parked sp = sitting();
			if (keys.v) keys(d, w / 2, h - 60);
			if (pointed()) {
				String s = T.t(sitting().radio ? "Radio off" : "Radio on");
				float at = w / 2 - (d.width(SdfFont.BOLD, label("G"), 6.5f) + d.width(SdfFont.TEXT, s, 7) + 14) / 2;
				at += cap(d, label("G"), at, h / 2 + 12) + 4;
				d.text(SdfFont.TEXT, s, at, h / 2 + 15, 7, 0xFFD6E6EC);
			}
		}
		d.alpha = 1;
		d.flush();
	}

	private float cap(Draw d, String key, float x, float y) {
		float w = Math.max(13, d.width(SdfFont.BOLD, key, 6.5f) + 8);
		d.rect(x, y, w, 13, 3, 0xE6101A20);
		d.ring(x, y, w, 13, 3, 0.7f, 0x8800C8FF);
		d.center(SdfFont.BOLD, key, x + w / 2, y + 3.2f, 6.5f, 0xFFF0F8FB);
		return w;
	}

	private void card(Draw d, float cx, float y) {
		d.alpha = card;
		String name = target.car.spec.name();
		boolean busy = target.pit != null && target.pit.busy();
		var keys = new ArrayList<String[]>();
		if (!busy) {
			keys.add(new String[]{"E", T.t(seat() > 0 ? "Sit beside the driver" : "Get in")});
			String part = zone < 0 || !door() ? "" : T.t(new String[]{"Driver's door", "Passenger door", target.car.spec.van() ? "Sliding door" : "Front lid", target.car.spec.van() ? "Rear doors" : "Rear lid"}[zone]);
			if (!part.isEmpty()) keys.add(new String[]{"F", part});
			if (broken(target)) keys.add(new String[]{"R", T.t("Repair")});
			if (target.told == null) keys.add(new String[]{"DEL", T.t(System.currentTimeMillis() - asked < 2500 ? "Once more" : "Remove")});
			for (String[] k : keys) k[0] = label(k[0]);
		}
		float row = -12;
		for (String[] k : keys) row += Math.max(13, d.width(SdfFont.BOLD, k[0], 6.5f) + 8) + 4 + d.width(SdfFont.TEXT, k[1], 7) + 12;
		float w = Math.max(212, Math.max(d.width(SdfFont.WIDE, name, 9), row) + 28);
		d.glow(cx - w / 2, y, w, 48, 6, 14, 0x3000C8FF);
		d.glass(cx - w / 2, y, w, 48, 6, 0xC00A1218);
		d.rect(cx - w / 2 + 6, y + 47, w - 12, 1, 0.5f, ACCENT);
		d.center(SdfFont.WIDE, name, cx, y + 8, 9, 0xFFFFFFFF);
		if (busy) {
			d.center(SdfFont.TEXT, T.t(target.pit.mends() ? "Being repaired" : "On its way"), cx, y + 23, 7, 0xFFD6E6EC);
			d.rect(cx - 80, y + 36, 160, 3, 1.5f, 0x30FFFFFF);
			d.rect(cx - 80, y + 36, 160 * target.pit.part(partial()), 3, 1.5f, ACCENT);
			return;
		}
		float x = cx - row / 2;
		for (String[] k : keys) {
			x += cap(d, k[0], x, y + 26) + 4;
			d.text(SdfFont.TEXT, k[1], x, y + 29, 7, 0xFFD6E6EC);
			x += d.width(SdfFont.TEXT, k[1], 7) + 12;
		}
	}

	private void keys(Draw d, float cx, float y) {
		String[][] all = {{"W", "Gas"}, {"S", "Brake"}, {"SPACE", "Drift"}, {"L", "Lights"}, {"N", "Wipers"}, {"B", "Windows"}, {"C", "Camera"}, {"G", "Radio"}, {"E", "Get out"}};
		boolean van = sitting().car.spec.van();
		all = java.util.Arrays.stream(all).filter(k -> (van || !k[0].equals("G")) && (driving != null || "BCGE".contains(k[0]))).toArray(String[][]::new);
		for (String[] k : all) k[0] = label(k[0]);
		float w = 0;
		for (String[] k : all) w += Math.max(13, d.width(SdfFont.BOLD, k[0], 6.5f) + 8) + 4 + d.width(SdfFont.TEXT, T.t(k[1]), 6.5f) + 10;
		float x = cx - (w - 10) / 2;
		d.glass(x - 7, y - 4, w + 4, 21, 5, 0x900A1218);
		for (String[] k : all) {
			x += cap(d, k[0], x, y) + 4;
			d.text(SdfFont.TEXT, T.t(k[1]), x, y + 3.2f, 6.5f, 0xFFD6E6EC);
			x += d.width(SdfFont.TEXT, T.t(k[1]), 6.5f) + 10;
		}
	}

	private void gauge(Draw d, float cx, float cy) {
		Car c = driving.car;
		float r = 44, from = 140, all = 260, part = Math.clamp(c.rpm / c.spec.redline(), 0, 1);
		d.glow(cx - r, cy - r, r * 2, r * 2, r, 16, 0x5000141E);
		d.circle(cx, cy, r + 5, 0xB00A1218);
		int n = 52;
		for (int i = 0; i < n; i++) {
			float k = (i + 0.5f) / n, a = (float) Math.toRadians(from + all * k), cos = (float) Math.cos(a), sin = (float) Math.sin(a);
			boolean lit = k <= part, red = k > 0.9f;
			d.line(cx + cos * (r - (lit ? 7 : 5)), cy + sin * (r - (lit ? 7 : 5)), cx + cos * r, cy + sin * r, 1.7f, lit ? red ? 0xFFFF4A3D : ACCENT : red ? 0x60FF4A3D : 0x38BFE8F5);
		}
		float v = shown(c);
		d.center(SdfFont.WIDE, String.valueOf(Math.round(v)), cx, cy - 13, 20, 0xFFFFFFFF);
		d.center(SdfFont.TEXT, unit(), cx, cy + 9, 6.5f, 0xFF9FC4D2);
		String gear = c.gear < 0 ? "R" : c.gear == 0 ? "N" : String.valueOf(c.gear);
		d.center(SdfFont.WIDE, gear, cx, cy + 22, 13, c.rpm > c.spec.redline() * 0.92f ? 0xFFFF4A3D : ACCENT);
		int lean = Math.round(Math.abs(c.drift()));
		if (lean > 11 && c.speed() > 5) {
			String s = "DRIFT " + lean + "\u00B0";
			d.center(SdfFont.WIDE, s, cx, cy - r - 20, 9, 0xFFFFFFFF);
		}
		boolean blink = System.currentTimeMillis() % 690 < 345;
		if (blink && (driving.hazard || driving.blink < 0)) d.center(SdfFont.BOLD, "\u2039", cx - 26, cy + 18, 14, 0xFF5CE08A);
		if (blink && (driving.hazard || driving.blink > 0)) d.center(SdfFont.BOLD, "\u203A", cx + 26, cy + 18, 14, 0xFF5CE08A);
	}

	private String name() {
		var s = Minecraft.getInstance().getSingleplayerServer();
		return (s == null ? "guest" : s.getWorldPath(LevelResource.ROOT).normalize().getFileName()) + "|" + Minecraft.getInstance().level.dimension().identifier();
	}

	private static JsonObject file() {
		try {
			if (Files.exists(FILE)) return JsonParser.parseString(Files.readString(FILE)).getAsJsonObject();
		} catch (IOException | RuntimeException e) {
			FgfClient.LOG.warn("The list of cars cannot be read", e);
		}
		return new JsonObject();
	}

	private void load() {
		String now = name();
		if (now.equals(world)) return;
		if (driving != null) leave();
		world = now;
		cars.clear();
		var all = file().getAsJsonArray(now);
		if (all != null) for (var e : all) {
			var o = e.getAsJsonObject();
			Spec s = Spec.of(o.get("car").getAsString());
			if (s == null) continue;
			Parked p = mine(new Car(s, o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble(), o.get("yaw").getAsFloat()));
			if (o.has("dents")) p.car.dented(o.get("dents").getAsInt());
			cars.add(p);
		}
	}

	void save() {
		if (world.isEmpty() || world.startsWith("guest|")) return; // cars in the world of a friend are gone when you leave
		JsonObject f = file();
		JsonArray all = new JsonArray();
		for (Parked p : cars) {
			JsonObject o = new JsonObject();
			o.addProperty("car", p.car.spec.id());
			o.addProperty("x", p.car.x);
			o.addProperty("y", p.car.y);
			o.addProperty("z", p.car.z);
			o.addProperty("yaw", p.car.yaw);
			if (p.car.dented() > 0) o.addProperty("dents", p.car.dented());
			all.add(o);
		}
		f.add(world, all);
		try {
			Files.createDirectories(FILE.getParent());
			Path next = FILE.resolveSibling("cars.json.new");
			Files.writeString(next, f.toString());
			Files.move(next, FILE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			FgfClient.LOG.warn("The list of cars cannot be saved", e);
		}
	}
}
