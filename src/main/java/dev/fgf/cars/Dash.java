package dev.fgf.cars;

import dev.fgf.render.Air;
import dev.fgf.ui.SdfFont;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Numbers on the instruments. The scales and needles come from the shader, see screen_ in car.fsh: same places here. */
final class Dash {
	private static final int WHITE = 0xFFE8EEF2, SOFT = 0xFF8FA0AA, RED = 0xFFFF4A3D, AMBER = 0xFFFFA726;
	private final Air air;
	private final Matrix4f at = new Matrix4f();

	private Dash(Air air) {
		this.air = air;
	}

	static void draw(Air air, Parked p) {
		CarModel m = CarModel.get(p.car.spec.id());
		if (m == null || p.root.m30() * p.root.m30() + p.root.m31() * p.root.m31() + p.root.m32() * p.root.m32() > 25) return;
		Dash d = new Dash(air);
		for (int n = 0; n < 10; n++) {
			if (!p.car.running && n != 9) continue;
			var up = m.part("s" + n);
			var right = m.part("s" + n + "r");
			if (up == null || right == null) continue;
			Vector3f out = new Vector3f(right.axis).cross(up.axis);
			d.at.set(CarRender.part(p, up.name)).mul(new Matrix4f(right.axis.x, right.axis.y, right.axis.z, 0, up.axis.x, up.axis.y, up.axis.z, 0, out.x, out.y, out.z, 0, out.x * 0.0015f, out.y * 0.0015f, out.z * 0.0015f, 1)).scale(up.far);
			d.screen(n, p.car, right.far / up.far, p.radio);
		}
	}

	/** One unit = the height of the screen, 0 0 = its middle. */
	private void screen(int n, Car c, float wide, boolean radio) {
		String speed = String.valueOf(Math.round(Cars.shown(c))), gear = c.gear < 0 ? "R" : c.gear == 0 ? "N" : String.valueOf(c.gear), unit = Cars.unit();
		int hot = c.rpm > c.spec.redline() * 0.92f ? RED : WHITE;
		switch (n) {
			case 0 -> {
				scale(0, 0, 0.46f, 10, 1, 0.075f);
				text(gear, 0, 0.02f, 0.21f, hot);
				text(speed, -1.03f, 0.05f, 0.24f, WHITE);
				text(unit, -1.03f, -0.16f, 0.085f, SOFT);
				text(clock(), 1.03f, 0.05f, 0.17f, WHITE);
				text(Math.round(c.rpm / 10) * 10 + " rpm", 1.03f, -0.16f, 0.075f, SOFT);
			}
			case 1 -> {
				var at = Minecraft.getInstance().player.blockPosition();
				text(clock(), -wide / 2 + 0.24f, 0.38f, 0.10f, WHITE);
				text("X " + at.getX() + "  Z " + at.getZ(), wide / 2 - 0.42f, 0.38f, 0.08f, SOFT);
			}
			case 3 -> {
				scale(-0.82f, 0, 0.45f, 11, 30, 0.052f);
				scale(0.82f, 0, 0.45f, 8, 1, 0.075f);
				text(speed, 0, 0.10f, 0.22f, WHITE);
				text(unit, 0, -0.06f, 0.07f, SOFT);
				text(gear, 0, -0.25f, 0.17f, hot);
			}
			case 4 -> {
				scale(0, 0, 0.48f, 9, 1, 0.070f);
				text(speed, 0, 0.06f, 0.20f, WHITE);
				text(unit, 0, -0.08f, 0.055f, SOFT);
				text(gear, 0, -0.23f, 0.13f, AMBER);
			}
			case 5 -> {
				scale(0, 0, 0.48f, 9, 40, 0.068f);
				text(unit, 0, -0.20f, 0.065f, SOFT);
			}
			case 6 -> {
				scale(0, 0, 0.48f, 8, 1, 0.080f);
				text("x1000", 0, -0.20f, 0.060f, SOFT);
			}
			case 8 -> {
				text(gear, 0, 0.16f, 0.40f, hot);
				text(speed, 0, -0.26f, 0.20f, WHITE);
			}
			case 9 -> {
				if (radio) {
					text("ATOMIC FM", -wide / 2 + 0.92f, 0.10f, 0.26f, AMBER);
					text("ROHR", -wide / 2 + 0.52f, -0.30f, 0.26f, SOFT);
					float t = dev.fgf.render.Scene.time();
					for (int i = 0; i < 9; i++) { // bars that dance
						float x = wide / 2 - 0.95f + i * 0.10f, h = 0.06f + 0.52f * Math.abs((float) (Math.sin(t * (5.1 + i * 0.7) + i * 1.9) * Math.cos(t * 2.3 + i)));
						Vector3f a = at.transformPosition(x, -0.30f, 0, new Vector3f()), b = at.transformPosition(x + 0.07f, -0.30f, 0, new Vector3f()), c1 = at.transformPosition(x + 0.07f, -0.30f + h, 0, new Vector3f()), d = at.transformPosition(x, -0.30f + h, 0, new Vector3f());
						for (Vector3f v : new Vector3f[]{a, b, c1, d}) air.vertex(v.x, v.y, v.z, 0, 0, AMBER, Air.SOLID);
					}
				} else text(clock(), 0, -0.17f, 0.42f, 0xFF7A4A12);
			}
			default -> {
			}
		}
	}

	/** The time of day in the world. */
	private static String clock() {
		long t = (Minecraft.getInstance().level.getDayTime() + 6000) % 24000;
		return "%02d:%02d".formatted(t / 1000, t % 1000 * 60 / 1000);
	}

	private void scale(float x, float y, float r, int marks, int step, float size) {
		for (int i = 0; i <= marks; i++) {
			double a = 4.72 * i / marks - 2.36;
			text(String.valueOf(i * step), x + (float) Math.sin(a) * r * 0.70f, y + (float) Math.cos(a) * r * 0.70f, size, WHITE);
		}
	}

	private void text(String s, float x, float y, float size, int argb) {
		SdfFont f = SdfFont.BOLD;
		float wide = 0;
		for (int i = 0; i < s.length(); i++) wide += Cars.advance(f, s.charAt(i));
		Matrix4f m = new Matrix4f(at).translate(x - wide * size / 2, y, 0).scale(size);
		float to = 0;
		for (int i = 0; i < s.length(); i++) to += air.letter(f, s.charAt(i), to, m, 0, argb, 0);
	}
}
