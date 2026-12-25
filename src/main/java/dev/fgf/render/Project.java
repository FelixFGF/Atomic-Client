package dev.fgf.render;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** World to screen, with the matrices the level was drawn with this frame. */
public final class Project {
	private static final Matrix4f MATRIX = new Matrix4f();
	private static final Vector4f V = new Vector4f();
	private static Vec3 cam = Vec3.ZERO;

	private Project() {
	}

	/** Called by LevelRendererMixin. */
	public static void set(Camera camera, Matrix4f view, Matrix4f projection) {
		cam = camera.position();
		MATRIX.set(projection).mul(view);
	}

	/** Copies the matrix from camera relative world to clip space. */
	public static void matrix(Matrix4f to) {
		to.set(MATRIX);
	}

	public static Vec3 camera() {
		return cam;
	}

	/** x, y in units of the given area, z = distance. Null behind the camera. */
	public static Vector3f screen(double x, double y, double z, float width, float height) {
		V.set((float) (x - cam.x), (float) (y - cam.y), (float) (z - cam.z), 1);
		float dist = (float) Math.sqrt(V.x * V.x + V.y * V.y + V.z * V.z);
		MATRIX.transform(V);
		if (V.w <= 0.05f) return null;
		return new Vector3f((V.x / V.w * 0.5f + 0.5f) * width, (0.5f - V.y / V.w * 0.5f) * height, dist);
	}
}
