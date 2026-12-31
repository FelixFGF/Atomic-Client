package dev.fgf.cars;

import java.util.Locale;

/**
 * A player who is in or on a car without driving it, for the pictures of the others. Travels between the texts of the cars and looks like one of them, of the kind "rider",
 * so nothing on the way has to know it, and a client that does not know it leaves it out.
 * seat: 1 beside the driver, 0 walks in the car or stands on it, at right, up and ahead in blocks from its middle, yaw from its direction.
 * wish: goes up by 1 with every press for a door (0 to 3), the radio (4) or the window (5) in a car of somebody else. That player's client does it.
 */
record Rider(String owner, int number, int seat, double right, double up, double ahead, float yaw, int wish, int what, String name) {
	static final int RADIO = 4, WINDOW = 5;

	String text() {
		return String.format(Locale.ROOT, "c2;%d;rider;%.2f;%.2f;%.2f;%.1f;0;0;0;0;0;0;0;0;%d;0;0;%d;%d;;%s;%s", number, right, up, ahead, net.minecraft.util.Mth.wrapDegrees(yaw), seat, what, wish, name, owner);
	}

	/** Null when the text is no rider. It comes from other players. */
	static Rider read(String text) {
		if (text == null || text.length() > 320) return null;
		String[] p = text.split(";", -1);
		if (p.length != CarState.FIELDS + 1 || !p[0].equals("c2") || !p[2].equals("rider")) return null;
		try {
			return new Rider(CarState.name(p[22]), (int) CarState.in(p[1], 0, 999), (int) CarState.in(p[15], 0, 1), CarState.in(p[3], -4, 4), CarState.in(p[4], -4, 8), CarState.in(p[5], -4, 4), (float) CarState.in(p[6], -180, 180),
					(int) CarState.in(p[19], 0, 999), (int) CarState.in(p[18], 0, WINDOW), CarState.name(p[21]));
		} catch (NumberFormatException e) {
			return null;
		}
	}
}
