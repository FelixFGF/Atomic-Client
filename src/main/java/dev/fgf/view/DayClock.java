package dev.fgf.view;

/** The real clock as Minecraft ticks: tick 0 is 6:00 in the morning. */
public final class DayClock {
	private DayClock() {
	}

	public static long ticks(java.time.LocalTime now) {
		return Math.floorMod(now.toSecondOfDay() * 24000L / 86400 - 6000, 24000L);
	}
}
