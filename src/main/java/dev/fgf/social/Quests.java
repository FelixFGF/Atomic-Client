package dev.fgf.social;

import dev.fgf.FgfClient;
import dev.fgf.core.T;
import dev.fgf.look.Wear;
import dev.fgf.ui.Toasts;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

/**
 * Small tasks for the Atomic Pass: a pool of 25, three of them daily and three weekly, chosen by the date so everybody has the same ones
 * (the relay picks them the same way and refuses any other). The game counts them on this PC. Fighting, walking and flying count only on a real
 * multiplayer server, for players without operator rights, not in creative or spectator mode. The relay limits XP per day whatever a game reports.
 */
public final class Quests {
	public record Quest(String name, int metric, int goal, String unit) {
	}

	static final int PLAY = 0, FRIENDS = 1, WALK = 2, ELYTRA = 3, KILLS = 4, JUMPS = 5, EMOTE = 6, TOGETHER = 7, MET = 8, METRICS = 9;
	private static final String[] NAMES = {"Play for %s minutes", "Play for %s minutes with Atomic friends near you", "Walk %s blocks on a server", "Fly %s blocks with the elytra on a server",
			"Defeat %s mobs or players on a server", "Jump %s times on a server", "Dance an emote for %s minutes", "Do an emote together with others for %s minutes", "Meet %s players who use the client"};
	private static final int[][] GOALS = {{600, 1200, 2400}, {300, 900}, {500, 1000, 2000, 4000}, {500, 1500, 3000}, {5, 10, 25}, {100, 300}, {60, 180, 300}, {60, 180}, {2, 4, 6}};
	public static final int SIZE = 25;
	private static final Quest[] POOL = new Quest[SIZE];

	static {
		int n = 0;
		for (int m = 0; m < METRICS; m++) for (int g : GOALS[m]) {
			boolean time = m == PLAY || m == FRIENDS || m == EMOTE || m == TOGETHER;
			POOL[n++] = new Quest(NAMES[m], m, g, time ? "s" : "");
		}
	}

	public static final int XP = 33, WEEK_XP = 100;

	private static long day = -1;
	private static final double[] daily = new double[METRICS], weekly = new double[METRICS];
	private static final Set<String> paid = new HashSet<>();
	private static final Set<java.util.UUID> met = new HashSet<>();
	private static double lastX, lastZ;
	private static boolean ground, there;
	private static int ticks;

	private Quests() {
	}

	/** The three of a day, the same formula as on the relay. */
	public static int[] of(long day) {
		return new int[]{(int) Math.floorMod(day * 3, SIZE), (int) Math.floorMod(day * 3 + 8, SIZE), (int) Math.floorMod(day * 3 + 16, SIZE)};
	}

	/** The three of a week (7 days from day 0), five times the amount. */
	public static int[] weekly(long day) {
		long w = Math.floorDiv(day, 7);
		return new int[]{(int) Math.floorMod(w * 3 + 5, SIZE), (int) Math.floorMod(w * 3 + 13, SIZE), (int) Math.floorMod(w * 3 + 21, SIZE)};
	}

	public static Quest quest(int i) {
		return POOL[i];
	}

	public static int goal(int i, boolean week) {
		return POOL[i].goal() * (week ? 5 : 1);
	}

	/** Text of a quest with its amount, as shown. */
	public static String text(int i, boolean week) {
		int g = goal(i, week);
		return T.t(POOL[i].name()).formatted(POOL[i].unit().equals("s") ? g / 60 : g);
	}

	public static long today() {
		long now = System.currentTimeMillis() / 86_400_000L;
		if (now != day) load(now);
		return now;
	}

	public static int progress(int i, boolean week) {
		return (int) Math.min((week ? weekly : daily)[POOL[i].metric()], goal(i, week));
	}

	public static boolean paid(int i, boolean week) {
		return paid.contains(id(i, week));
	}

	private static String id(int i, boolean week) {
		return (week ? "w" : "d") + i;
	}

	/** Real multiplayer server, no operator rights, not creative or spectator: what fighting, walking and flying need to count. */
	static boolean real() {
		var mc = Minecraft.getInstance();
		var p = mc.player;
		var srv = mc.getCurrentServer();
		return p != null && srv != null && !srv.isLan() && !mc.isLocalServer() && !p.isCreative() && !p.isSpectator() && !p.canUseGameMasterBlocks();
	}

	private static void add(int metric, double by) {
		daily[metric] += by;
		weekly[metric] += by;
	}

	static void kill() {
		today();
		if (real()) add(KILLS, 1);
	}

	public static void tick() {
		var mc = Minecraft.getInstance();
		var player = mc.player;
		if (player == null) {
			there = false;
			return;
		}
		today();
		double x = player.getX(), z = player.getZ(), step = 0;
		boolean real = real();
		if (there) {
			step = Math.hypot(x - lastX, z - lastZ);
			if (step < 2 && real) {
				if (player.isFallFlying()) add(ELYTRA, step);
				else if (player.onGround()) add(WALK, step); // teleports and flying do not count
			}
			if (real && ground && !player.onGround() && player.getDeltaMovement().y > 0.2) add(JUMPS, 1);
		}
		moved += step;
		lastX = x;
		lastZ = z;
		ground = player.onGround();
		there = true;
		if (++ticks % 20 != 0) return;
		boolean movingNow = moved > 0.5;
		moved = 0;
		if (real || movingNow && !player.isCreative() && !player.isSpectator()) add(PLAY, 1); // alone in single player only while really moving
		boolean near = false;
		for (var e : Wear.OTHERS.entrySet()) {
			var other = mc.level == null ? null : mc.level.getPlayerByUUID(e.getKey());
			if (other == null || other == player || other.distanceToSqr(player) > 30 * 30) continue;
			near = true;
			if (real && met.add(e.getKey())) add(MET, 1);
			if (real && !Wear.own.emote.isEmpty() && e.getValue().emote.equals(Wear.own.emote)) {
				add(TOGETHER, 1);
				break;
			}
		}
		if (near && real) add(FRIENDS, 1);
		if (!Wear.own.emote.isEmpty()) add(EMOTE, 1);
		for (boolean week : new boolean[]{false, true}) for (int i : week ? weekly(day) : of(day)) {
			if (paid.contains(id(i, week)) || (week ? weekly : daily)[POOL[i].metric()] < goal(i, week) || !Relay.connected()) continue;
			paid.add(id(i, week));
			int xp = week ? WEEK_XP : XP;
			Relay.module.send("XP", "quest", id(i, week), xp);
			Progress.refreshSoon();
			Toasts.good(T.t("Quest done") + ": " + text(i, week) + "  +" + xp + " XP");
			save();
		}
		if (ticks % 600 == 0) save();
	}

	private static double moved;

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("atomic-client").resolve("quests2.txt");
	}

	/** Lines: "day", the daily progress, "week", the weekly progress, the paid ids. */
	private static void load(long now) {
		boolean newWeek = day < 0 || Math.floorDiv(now, 7) != Math.floorDiv(day, 7);
		day = now;
		java.util.Arrays.fill(daily, 0);
		if (newWeek) java.util.Arrays.fill(weekly, 0);
		paid.clear();
		met.clear();
		try {
			if (!Files.exists(file())) return;
			var lines = Files.readAllLines(file());
			if (lines.size() < 5) return;
			boolean sameDay = Long.parseLong(lines.get(0).trim()) == now, sameWeek = Math.floorDiv(Long.parseLong(lines.get(0).trim()), 7) == Math.floorDiv(now, 7);
			if (sameDay) read(lines.get(1), daily);
			if (sameWeek) read(lines.get(3), weekly);
			for (String s : lines.get(4).trim().split(" ")) if (!s.isEmpty() && (s.startsWith("d") && sameDay || s.startsWith("w") && sameWeek)) paid.add(s);
		} catch (IOException | RuntimeException e) {
			FgfClient.LOG.warn("Quests not read: {}", e.toString());
		}
	}

	private static void read(String line, double[] to) {
		String[] p = line.trim().split(" ");
		for (int i = 0; i < Math.min(p.length, to.length); i++) to[i] = Double.parseDouble(p[i]);
	}

	private static String line(double[] a) {
		var s = new StringBuilder();
		for (double d : a) s.append((int) d).append(' ');
		return s.toString().trim();
	}

	private static void save() {
		try {
			Files.createDirectories(file().getParent());
			Files.writeString(file(), day + "\n" + line(daily) + "\n" + Math.floorDiv(day, 7) + "\n" + line(weekly) + "\n" + String.join(" ", paid) + "\n");
		} catch (IOException e) {
			FgfClient.LOG.warn("Quests not saved: {}", e.toString());
		}
	}
}
