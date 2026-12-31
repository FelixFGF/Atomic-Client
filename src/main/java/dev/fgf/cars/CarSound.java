package dev.fgf.cars;

import dev.fgf.FgfClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Everything one car makes audible. The recordings and their speeds stand in docs/car-sounds.json. */
final class CarSound {
	private static final Map<Parked, CarSound> ALL = new IdentityHashMap<>();
	private static final Map<String, float[]> LOOPS = Map.of("gt3", new float[]{912, 2976, 5808, 8496}, "m5", new float[]{720, 2400, 4608, 6816}, "agera", new float[]{912, 2784, 5520, 7776}, "sls", new float[]{768, 2592, 4992, 7488});
	private static final String[] STAGE = {"idle", "low", "mid", "high"};
	private static final float FAR = 72;
	/** Length of the radio song in ticks. */
	static final double SONG = 25.9396 * 20;
	/** The car the ear is in, null outside. */
	private static Parked ear;
	private static double lx, lz; // how fast the listener moves
	private static final java.util.Set<SoundInstance> INSIDE = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

	private static final class Loop extends AbstractTickableSoundInstance {
		private final Car car;
		private float want;
		private int quiet, age;
		private float bright = 1, set = 1;
		private double right, up = 0.6, ahead; // where in the car it sounds
		private volatile boolean placed;

		Loop(String name, Car car) {
			super(SoundEvent.createVariableRangeEvent(FgfClient.id("cars." + name)), SoundSource.PLAYERS, RandomSource.create());
			this.car = car;
			looping = true;
			delay = 0;
			volume = 0;
			x = car.x;
			y = car.y + 0.6;
			z = car.z;
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}

		@Override
		public void tick() {
			age++;
			volume += (want - volume) * 0.45f;
			x = car.px(right, ahead);
			y = car.y + up;
			z = car.pz(right, ahead);
			if (Math.abs(bright - set) > 0.01f && Muffle.set(this, 1, bright)) set = bright;
			quiet = want < 0.004f ? quiet + 1 : 0;
			if (quiet > 30) stop();
		}

		void tune(float to) {
			pitch = Math.clamp(to, 0.5f, 2);
		}

		void end() {
			stop();
		}
	}

	private final Parked p;
	private final Map<String, Loop> loops = new HashMap<>();
	private final boolean[] wide = new boolean[4], open = new boolean[4];
	private boolean ran, shifted, ticked;
	private float gas, level, out;
	private int since = 100, horn, swing;

	private CarSound(Parked p) {
		this.p = p;
		ran = p.car.running;
		System.arraycopy(p.wide, 0, wide, 0, 4);
	}

	/** Where in the song a radio is that was switched on at this tick, in seconds. Everybody in the world counts the same ticks. */
	static double second(long now, int since) {
		return ((now % SONG - since) % SONG + SONG) % SONG / 20;
	}

	/** After every step of the cars. */
	static void tick(List<Parked> all, Road road) {
		var mc = Minecraft.getInstance();
		var eye = mc.gameRenderer.getMainCamera().position();
		Parked aboard = Cars.aboard();
		ear = aboard != null && (Cars.seated(aboard) || Cars.within(aboard, eye)) ? aboard : null;
		lx = aboard != null ? aboard.car.vx : mc.player == null ? 0 : mc.player.getDeltaMovement().x * 20;
		lz = aboard != null ? aboard.car.vz : mc.player == null ? 0 : mc.player.getDeltaMovement().z * 20;
		ALL.entrySet().removeIf(e -> {
			Car c = e.getKey().car;
			boolean gone = !all.contains(e.getKey()) || eye.distanceToSqr(c.x, c.y, c.z) > FAR * FAR;
			if (gone) e.getValue().loops.values().forEach(Loop::end);
			return gone;
		});
		for (Parked p : all) if (eye.distanceToSqr(p.car.x, p.car.y, p.car.z) < FAR * FAR) ALL.computeIfAbsent(p, CarSound::new).step(road);
		Muffle.world(ear == null ? 1 : ear.airy(), s -> s instanceof Loop || INSIDE.contains(s));
	}

	/** Names of the loops that sound now, for the test. */
	static java.util.Set<String> heard() {
		var s = new java.util.TreeSet<String>();
		for (CarSound c : ALL.values()) c.loops.forEach((k, v) -> {
			if (v.want > 0.01f) s.add(k.startsWith("radio") ? k + String.format(java.util.Locale.ROOT, " %.2f", v.want) : k);
		});
		return s;
	}

	private void loop(String name, float volume, float pitch) {
		// from inside duller the more is shut, from another car as well
		float air = p == ear ? 0.35f + 0.65f * p.airy() : ear == null ? 1 : 0.15f + 0.85f * ear.airy();
		loop(name, volume * level, pitch, air);
	}

	private void loop(String name, float volume, float pitch, float bright) {
		volume = Math.clamp(volume, 0, 1);
		Loop l = loops.get(name);
		var manager = Minecraft.getInstance().getSoundManager();
		if (l != null && (l.isStopped() || l.age == 0 && l.quiet == 0 && !manager.isActive(l))) loops.remove(name, l);
		l = loops.get(name);
		if (l == null) {
			if (volume < 0.01f) return;
			loops.put(name, l = new Loop(name, p.car));
			l.want = volume;
			l.bright = bright;
			l.tune(pitch);
			if (name.startsWith("radio")) {
				l.right = 0.13;
				l.up = 1.45;
				l.ahead = 1.95;
			}
			manager.play(l);
			return;
		}
		l.want = volume;
		l.bright = bright;
		l.tune(pitch);
	}

	/** The song: clear in the car, a dull bass outside, and every open window or door lets more of it out. */
	private void radio(float shift) {
		float song = p.radio ? Cars.module.song() : 0, air = p.airy(), far = ear == null ? 1 : 0.15f + 0.85f * ear.airy();
		if (song == 0 && !loops.containsKey("radio") && !loops.containsKey("radio_low")) return;
		boolean in = p == ear;
		loop("radio", song * (in ? 0.85f : (0.05f + 0.75f * (float) Math.pow(air, 0.7)) * (0.5f + 0.5f * far)), shift, in ? 1 : (0.02f + 0.98f * air * (float) Math.sqrt(air)) * far);
		loop("radio_low", song * (in ? 0 : 0.60f - 0.35f * air), shift, 1);
		for (String k : new String[]{"radio", "radio_low"}) {
			Loop l = loops.get(k);
			if (l != null && !l.placed) Muffle.seek(l, (float) second(Minecraft.getInstance().level.getGameTime(), p.since), () -> l.placed = true);
		}
	}

	private void once(String name, float volume, float pitch) {
		play(p, name, volume, pitch);
	}

	/** One sound at this car. */
	static void play(Parked p, String name, float volume, float pitch) {
		Car c = p.car;
		float level = Cars.module.loud(p);
		if (level <= 0) return;
		var s = new SimpleSoundInstance(SoundEvent.createVariableRangeEvent(FgfClient.id("cars." + name)), SoundSource.PLAYERS, Math.clamp(volume, 0, 1) * level, pitch, RandomSource.create(), c.x, c.y + 0.6, c.z);
		if (p == ear) INSIDE.add(s);
		Minecraft.getInstance().getSoundManager().play(s);
	}

	private void step(Road road) {
		level = Cars.module.loud(p);
		Car c = p.car;
		String id = c.spec.engine();
		boolean inside = p == ear, mine = Cars.driven(p);
		// a car that comes sounds higher than one that goes
		var eye = Minecraft.getInstance().gameRenderer.getMainCamera().position();
		double dx = c.x - eye.x, dz = c.z - eye.z, d = Math.max(1, Math.sqrt(dx * dx + dz * dz));
		float shift = 343 / (343 + (float) Math.clamp((dx * (c.vx - lx) + dz * (c.vz - lz)) / d, -90, 90));
		radio(shift);

		// engine: neighbouring recordings fade into each other
		if (c.running && !ran) {
			once(id + "_start", 0.9f, 1);
			since = 0;
		}
		since++;
		float[] at = LOOPS.getOrDefault(id, LOOPS.get("gt3"));
		float on = c.running ? Math.clamp((since - 14) / 14f, 0, 1) : 0, rpm = Math.max(c.rpm, at[0]), loud = (0.34f + 0.66f * c.throttle) * (inside ? 0.70f + 0.30f * p.airy() : 1) * on;
		for (int i = 0; i < 4; i++) {
			float w = 1;
			if (i > 0 && rpm < at[i]) w = (float) (Math.log(rpm / at[i - 1]) / Math.log(at[i] / at[i - 1]));
			else if (i < 3 && rpm > at[i]) w = 1 - (float) (Math.log(rpm / at[i]) / Math.log(at[i + 1] / at[i]));
			w = (float) Math.sin(Math.clamp(w, 0, 1) * Math.PI / 2);
			loop(id + "_" + STAGE[i], w * loud * (i == 0 ? 0.75f : 1), rpm / at[i] * shift);
		}
		if (c.shifting() && !shifted) once("gear", inside ? 0.5f : 0.3f, 1);
		shifted = c.shifting();
		boolean turbo = id.equals("m5") || id.equals("agera");
		if (c.running && gas > 0.6f && c.throttle < 0.45f && c.gas == 0 && c.rpm > c.spec.redline() * 0.45f) {
			if (turbo) once("blowoff", 0.55f, 0.95f + (float) Math.random() * 0.1f);
			gas = 0;
		}
		gas = Math.max(c.throttle, gas - (c.gas > 0 ? 0 : 0.1f));
		if (c.running && c.throttle < 0.12f && c.rpm > c.spec.redline() * 0.5f && Math.random() < 0.16) once("crackle" + (1 + (int) (Math.random() * 4)), 0.35f + (float) Math.random() * 0.3f, 0.9f + (float) Math.random() * 0.2f);
		ran = c.running;

		// tyres and wind
		float v = c.speed();
		out = inside ? 0.6f + 0.4f * p.airy() : 1;
		road.grip(c.x, c.y, c.z);
		String ground = switch (road.kind) {
			case STONE -> "asphalt";
			default -> road.kind.name().toLowerCase(java.util.Locale.ROOT);
		};
		for (String k : new String[]{"asphalt", "earth", "grass", "sand", "gravel", "snow", "ice", "wood", "glass", "metal", "water"})
			if (k.equals(ground) || loops.containsKey("roll_" + k)) loop("roll_" + k, k.equals(ground) && c.grounded ? Math.min(0.75f, v / 38) * out : 0, 0.7f + Math.min(v, 70) / 70);
		float slip = c.grounded ? Math.clamp((Math.max(c.slide, Math.max(c.wheelspin * 1.1f, c.brake > 0.9f && v > 9 ? 0.5f : 0)) - 0.30f) * 1.6f, 0, 0.9f) * Math.min(1, v / 3 + c.wheelspin) : 0;
		String kind = road.kind == Road.Kind.ICE ? "ice" : road.kind.hard ? "hard" : "loose";
		for (String k : new String[]{"hard", "loose", "ice"}) if (k.equals(kind) || loops.containsKey("slip_" + k)) loop("slip_" + k, k.equals(kind) ? slip * out : 0, 0.88f + Math.min(v, 40) / 160);
		if (mine || loops.containsKey("wind")) loop("wind", mine ? (v / 75) * (v / 75) * (p.window[0] > 0.3f ? 1.3f : inside ? 0.7f : 0.9f) : 0, 0.8f + v / 180);

		// doors, lids, windows
		for (int i = 0; i < 4; i++) {
			boolean door = i < 2 || c.spec.van();
			if (p.wide[i] && !wide[i]) once(door ? "door_open" : "lid_open", 0.7f, i < 2 ? 1 : 0.8f);
			if (p.open[i] > 0.3f) open[i] = true;
			if (open[i] && !p.wide[i] && p.open[i] < 0.07f) {
				once(door ? "door_close" : "lid_close", 0.8f, i < 2 ? 1 : 0.8f);
				open[i] = false;
			}
			wide[i] = p.wide[i];
		}
		boolean moves = p.window[0] != p.oWindow[0] || p.window[1] != p.oWindow[1];
		if (moves || loops.containsKey("window_loop")) loop("window_loop", moves ? 0.4f : 0, 1);

		// switches
		horn = p.horn ? horn + 1 : 0;
		if (horn % 17 == 1) once("horn", 1, c.spec.horn());
		boolean tick = CarRender.blinks() && (p.hazard || p.blink != 0);
		if (mine && tick != ticked && c.running) once(tick ? "indicator_tick" : "indicator_tock", 0.5f, 1);
		ticked = tick;
		int now = (int) (p.wiper * 2);
		if (now != swing && (p.wipers || p.wiper > 0)) once("wiper", inside ? 0.4f : 0.2f, 1);
		swing = now;
		if (c.crash > 2.5f) once(c.crash > 11 ? "crash_large" : "crash_small", 0.25f + c.crash / 16, 0.92f + (float) Math.random() * 0.16f);
	}
}
