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

/**
 * Three small tasks a day for the Atomic Journey. The game counts them on this PC; the XP goes to the relay, which never gives more than
 * 100 quest XP a day whatever a game reports.
 */
public final class Quests {
	public record Quest(String name, int goal, String unit) {
	}

	private static final Quest[] POOL = {new Quest("Play for 20 minutes", 1200, "s"), new Quest("Walk 1000 blocks", 1000, ""),
			new Quest("Jump 100 times", 100, ""), new Quest("Defeat 5 mobs or players", 5, ""), new Quest("Dance an emote for 1 minute", 60, "s")};
	public static final int XP = 33;

	private static long day = -1;
	private static final double[] done = new double[POOL.length];
	private static final boolean[] paid = new boolean[POOL.length];
	private static double lastX, lastZ;
	private static boolean ground, there;
	private static int ticks;

	private Quests() {
	}

	/** The three of a day: a window of the pool that moves on by two every day. */
	public static int[] of(long day) {
		int first = (int) Math.floorMod(day * 2, POOL.length);
		return new int[]{first, (first + 1) % POOL.length, (first + 2) % POOL.length};
	}

	public static Quest quest(int i) {
		return POOL[i];
	}

	public static long today() {
		long now = System.currentTimeMillis() / 86_400_000L;
		if (now != day) load(now);
		return now;
	}

	public static int progress(int i) {
		return (int) Math.min(done[i], POOL[i].goal());
	}

	public static boolean paid(int i) {
		return paid[i];
	}

	static void kill() {
		today();
		done[3]++;
	}

	public static void tick() {
		var player = Minecraft.getInstance().player;
		if (player == null) {
			there = false;
			return;
		}
		today();
		double x = player.getX(), z = player.getZ();
		if (there) {
			double step = Math.hypot(x - lastX, z - lastZ);
			if (step < 2 && player.onGround()) done[1] += step; // teleports and flying do not count
			if (ground && !player.onGround() && player.getDeltaMovement().y > 0.2) done[2]++;
		}
		lastX = x;
		lastZ = z;
		ground = player.onGround();
		there = true;
		if (++ticks % 20 != 0) return;
		done[0]++;
		if (!Wear.own.emote.isEmpty()) done[4]++;
		for (int i : of(day)) if (!paid[i] && done[i] >= POOL[i].goal() && Relay.connected()) {
			paid[i] = true;
			Relay.module.send("XP", "task", XP);
			Progress.refreshSoon();
			Toasts.good(T.t("Quest done") + ": " + T.t(POOL[i].name()) + "  +" + XP + " XP");
			save();
		}
		if (ticks % 600 == 0) save();
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("atomic-client").resolve("quests.txt");
	}

	/** One line: day, then progress and "paid" for every quest. */
	private static void load(long now) {
		day = now;
		java.util.Arrays.fill(done, 0);
		java.util.Arrays.fill(paid, false);
		try {
			if (!Files.exists(file())) return;
			String[] p = Files.readString(file()).trim().split(" ");
			if (p.length != 1 + 2 * POOL.length || Long.parseLong(p[0]) != now) return;
			for (int i = 0; i < POOL.length; i++) {
				done[i] = Double.parseDouble(p[1 + 2 * i]);
				paid[i] = p[2 + 2 * i].equals("1");
			}
		} catch (IOException | NumberFormatException e) {
			FgfClient.LOG.warn("Quests not read: {}", e.toString());
		}
	}

	private static void save() {
		var line = new StringBuilder(Long.toString(day));
		for (int i = 0; i < POOL.length; i++) line.append(' ').append((int) done[i]).append(' ').append(paid[i] ? 1 : 0);
		try {
			Files.createDirectories(file().getParent());
			Files.writeString(file(), line);
		} catch (IOException e) {
			FgfClient.LOG.warn("Quests not saved: {}", e.toString());
		}
	}
}
