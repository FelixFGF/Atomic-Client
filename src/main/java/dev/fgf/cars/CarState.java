package dev.fgf.cars;

import java.util.Locale;

/**
 * Everything another player needs to draw a car, as one short text of about 130 letters.
 * Own cars: Cars.states() several times a second. Cars of others: Cars.show(who, text), Cars.forget(who) when that player leaves.
 * Lengths in blocks, angles in degrees, speeds in blocks per second. number tells the cars of one owner apart.
 * flags: the switches, and from bit SINCE on the tick at which the radio began, see Parked.since.
 * dents: four digits for front, rear, left and right. where: the dimension.
 */
public record CarState(int number, String kind, double x, double y, double z, float yaw, float pitch, float roll, float vx, float vy, float vz,
					   float steer, float wheels, float rpm, int gear, float gas, float brake, int dents, int flags, String driver, String owner, String where, int health) {
	static final int RUNNING = 1, LAMPS = 2, WIPERS = 4, HAZARD = 8, HORN = 16, HANDBRAKE = 32, DOOR = 64, WINDOW = 1024, LEFT = 4096, RIGHT = 8192, RADIO = 16384, SINCE = 15, FIELDS = 22;
	private static final String VERSION = "c2";

	public boolean has(int flag) {
		return (flags & flag) != 0;
	}

	static CarState of(int number, Parked p, String driver, String owner, String where) {
		Car c = p.car;
		int f = (c.running ? RUNNING : 0) | (p.lamps ? LAMPS : 0) | (p.wipers ? WIPERS : 0) | (p.hazard ? HAZARD : 0) | (p.horn ? HORN : 0) | (c.handbrake ? HANDBRAKE : 0) | (p.blink < 0 ? LEFT : p.blink > 0 ? RIGHT : 0);
		if (p.radio) f |= RADIO | p.since << SINCE;
		for (int i = 0; i < 4; i++) if (p.wide[i]) f |= DOOR << i;
		for (int i = 0; i < 2; i++) if (p.down[i]) f |= WINDOW << i;
		return new CarState(number, c.spec.id(), c.x, c.y, c.z, c.yaw, c.pitch, c.roll, c.vx, c.vy, c.vz, c.steer, c.wheelspin, c.rpm, c.gear, c.throttle, c.brake, c.dented(), f, driver, owner, where, Math.round(c.hp));
	}

	/** Safe to send as it is: only letters, digits, signs, points and semicolons. */
	public String text() {
		return String.format(Locale.ROOT, "%s;%d;%s;%.2f;%.2f;%.2f;%.1f;%.1f;%.1f;%.1f;%.1f;%.1f;%.3f;%.2f;%.0f;%d;%.2f;%.2f;%d;%d;%s;%s;%s;%d",
				VERSION, number, kind, x, y, z, net.minecraft.util.Mth.wrapDegrees(yaw), pitch, roll, vx, vy, vz, steer, wheels, rpm, gear, gas, brake, dents, flags, name(driver), name(owner), name(where), health);
	}

	/** Null when the text is not a car. It comes from other players, so every number is brought into its range. */
	public static CarState read(String text) {
		if (text == null || text.length() > 320) return null;
		String[] p = text.split(";", -1);
		if (p.length != FIELDS + 1 && p.length != FIELDS + 2 || !p[0].equals(VERSION) || Spec.of(p[2]) == null) return null;
		try {
			double far = 3.2e7;
			return new CarState((int) in(p[1], 0, 999), p[2], in(p[3], -far, far), in(p[4], -4096, 4096), in(p[5], -far, far), (float) in(p[6], -360, 360), (float) in(p[7], -90, 90), (float) in(p[8], -180, 180),
					(float) in(p[9], -150, 150), (float) in(p[10], -80, 80), (float) in(p[11], -150, 150), (float) in(p[12], -0.8, 0.8), (float) in(p[13], 0, 1), (float) in(p[14], 0, 12000), (int) in(p[15], -1, 9),
					(float) in(p[16], 0, 1), (float) in(p[17], 0, 1), (int) in(p[18], 0, 9999), (int) in(p[19], 0, (1 << SINCE + 10) - 1), name(p[20]), name(p[21]), name(p[22]), p.length > FIELDS + 1 ? (int) in(p[23], 0, 100) : 100);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	static double in(String s, double lo, double hi) {
		double v = Double.parseDouble(s);
		if (!Double.isFinite(v)) throw new NumberFormatException(s);
		return Math.clamp(v, lo, hi);
	}

	static String name(String s) {
		String t = s == null ? "" : s.replaceAll("[^A-Za-z0-9_]", "");
		return t.length() > 16 ? t.substring(0, 16) : t;
	}
}
