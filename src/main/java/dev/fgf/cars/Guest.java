package dev.fgf.cars;

/** What this PC knows of another player who rides along: the last news and the way there. */
final class Guest {
	Rider told;
	Parked car;
	double r, y, a, or, oy, oa;
	float yaw, oYaw;
	int done = -1; // the last wish that was carried out
	boolean sat;
	private boolean fresh = true;

	void hear(Rider now) {
		if (told == null || !told.owner().equals(now.owner()) || told.number() != now.number() || told.seat() != now.seat()) fresh = true;
		told = now;
	}

	void tick() {
		or = r;
		oy = y;
		oa = a;
		oYaw = yaw;
		float k = fresh ? 1 : 0.4f;
		r += (told.right() - r) * k;
		y += (told.up() - y) * k;
		a += (told.ahead() - a) * k;
		yaw += net.minecraft.util.Mth.wrapDegrees(told.yaw() - yaw) * k;
		if (!fresh) return;
		fresh = false;
		or = r;
		oy = y;
		oa = a;
		oYaw = yaw;
	}
}
