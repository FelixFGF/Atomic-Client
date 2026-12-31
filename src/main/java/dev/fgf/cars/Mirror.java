package dev.fgf.cars;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import dev.fgf.render.Project;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

/** The world behind the driver, drawn small and seldom. The glass of all three mirrors looks up its reflection in it. */
public final class Mirror {
	/** The camera as this pass needs it, see CameraMixin. */
	public interface Turned {
		void fgf$turn(float yaw, float pitch, boolean detached);
	}

	public static final float FOV = 52;
	private static final int HEIGHT = 360;
	/** Camera relative world to the clip space of the picture. */
	static final Matrix4f MATRIX = new Matrix4f();
	private static TextureTarget target;
	private static boolean drawing, ready;
	private static long last, before;
	public static int count;

	private Mirror() {
	}

	/** True while the picture behind the car is drawn: effects that work on the whole screen wait. */
	public static boolean drawing() {
		return drawing;
	}

	public static RenderTarget target(RenderTarget main) {
		return drawing ? target : main;
	}

	/** Null when there is no picture of this ride yet. */
	static RenderTarget picture() {
		return ready ? target : null;
	}

	/** Just before the world is drawn. At most every fourth frame and 30 times a second, so a slow card loses little. */
	public static void frame(GameRenderer game, DeltaTracker delta) {
		long now = System.nanoTime(), took = now - before;
		before = now;
		if (!Cars.mirrors()) {
			ready = false;
			return;
		}
		if (ready && now - last < Math.max(33_000_000L, Math.min(took, 100_000_000L) * 4)) return;
		last = now;
		var main = Minecraft.getInstance().getMainRenderTarget();
		int w = Math.max(1, HEIGHT * main.width / Math.max(1, main.height));
		if (target == null) target = new TextureTarget("fgf mirror", w, HEIGHT, true);
		else if (target.width != w) target.resize(w, HEIGHT);
		var cam = game.getMainCamera();
		float yaw = cam.yRot(), pitch = cam.xRot();
		boolean detached = cam.isDetached();
		drawing = true;
		try {
			((Turned) cam).fgf$turn(Cars.behind(), 3, false);
			game.renderLevel(delta);
			Project.matrix(MATRIX);
			ready = true;
			count++;
		} finally {
			drawing = false;
			((Turned) cam).fgf$turn(yaw, pitch, detached);
		}
	}
}
