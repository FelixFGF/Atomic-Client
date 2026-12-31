package dev.fgf.cars;

/** What makes one car drive differently from another. Lengths in blocks (= metres), torque in Nm, mass in kg. */
public record Spec(String id, String name, String engine, float mass, float torque, float idle, float redline, float[] gears, float last,
				   float front, float rear, float halfWidth, float nose, float tail, float height, float wheel, float grip, float allWheel, float drag, float steer, float horn) {
	/** Everything about the cars is this much bigger than in reality: next to a player of 1.8 blocks a true copy looks like a toy. */
	public static final float BIG = 1.15f;
	public static final Spec GT3 = new Spec("gt3", "Porsche 911 GT3", "gt3", 1435, 470, 900, 9000, new float[]{3.75f, 2.38f, 1.72f, 1.34f, 1.11f, 0.96f, 0.84f}, 4.19f,
			1.23f, 1.23f, 0.93f, 2.266f, 2.305f, 1.28f, 0.355f, 1.32f, 0, 0.51f, 34, 1);
	public static final Spec M5 = new Spec("m5", "BMW M5 Competition", "m5", 1940, 750, 720, 7200, new float[]{5.00f, 3.20f, 2.14f, 1.72f, 1.31f, 1.00f, 0.82f, 0.64f}, 3.15f,
			1.491f, 1.491f, 0.95f, 2.38f, 2.602f, 1.47f, 0.352f, 1.20f, 0.35f, 0.65f, 35, 0.88f);
	public static final Spec AGERA = new Spec("agera", "Koenigsegg Agera RS", "agera", 1470, 1280, 900, 8250, new float[]{3.37f, 2.66f, 2.11f, 1.67f, 1.32f, 1.045f, 0.827f}, 3.0f,
			1.331f, 1.331f, 1.02f, 2.29f, 2.18f, 1.12f, 0.357f, 1.36f, 0, 0.38f, 33, 1.12f);
	public static final Spec SLS = new Spec("sls", "Mercedes SLS AMG", "sls", 1695, 650, 750, 7200, new float[]{3.40f, 2.19f, 1.63f, 1.29f, 1.03f, 0.84f, 0.72f}, 3.67f,
			1.340f, 1.340f, 0.96f, 2.335f, 2.312f, 1.262f, 0.338f, 1.24f, 0, 0.54f, 34, 0.94f);
	/** Nobody expects it: a works van with a race engine and grip on all wheels. */
	public static final Spec VAN = new Spec("van", "Atomic Van", "gt3", 1880, 1650, 760, 8200, new float[]{3.60f, 2.36f, 1.74f, 1.36f, 1.08f, 0.85f, 0.67f}, 3.05f,
			1.290f, 1.290f, 0.975f, 2.44f, 2.485f, 2.08f, 0.335f, 1.46f, 0.80f, 0.31f, 34, 0.72f);
	public static final Spec[] ALL = {GT3, M5, AGERA, SLS, VAN};
	/** Finished cars, the only ones the Garage shows. */
	public static final Spec[] READY = {GT3, M5, AGERA, SLS, VAN};

	/** Written down in real metres. The last gear grows with the wheels, so that speed and pull stay those of the real car. */
	public Spec {
		front *= BIG;
		rear *= BIG;
		halfWidth *= BIG;
		nose *= BIG;
		tail *= BIG;
		height *= BIG;
		wheel *= BIG;
		last *= BIG;
	}

	/** The one car with a room to walk in. */
	public boolean van() {
		return id.equals("van");
	}

	public static Spec of(String id) {
		for (Spec s : ALL) if (s.id.equals(id)) return s;
		return null;
	}

	/** Full throttle torque: climbs to a plateau, falls a little before the limiter. */
	public float torque(float rpm) {
		float x = rpm / redline;
		return torque * Math.clamp(0.52f + 1.05f * x - 0.60f * x * x, 0.35f, 1);
	}

	public float ratio(int gear) {
		return (gear < 0 ? -3.4f : gear == 0 ? 0 : gears[gear - 1]) * last;
	}
}
