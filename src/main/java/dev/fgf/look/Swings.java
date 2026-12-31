package dev.fgf.look;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import static dev.fgf.look.Keys.*;

/** The hits of {@link Gaits} for the own hand in first person, and the light behind a blade in both views. Pictures only. */
public final class Swings {
	/** Pictures of the light, and how far back in time it reaches. */
	private static final int STEPS = 16;
	static final int POINTS = STEPS * 6;
	private static final float TAIL = 0.085f;
	private static final int COLOR = 0xE4F3FF;
	/** Tests: this moment of the hit instead of the real one, below 0 = real. */
	public static float freeze = -1;

	/** Hand of the first person at a time: moved in blocks times ten, then turned to the left, tilted up, rolled to the left, in degrees. */
	private record First(Keys keys, float time) {
	}

	private static Keys k() {
		return Keys.secs(3).breath(0).lag(0, 0);
	}

	private static final First[] FIRST = {
			new First(k().rh(0, 0.5f, 1, 0.5f, 0.05f, 1.2f, 2.4f, 0.8f, 0.11f, -2.5f, 0, -3, 0.17f, -5, -2.2f, -2.8f, 0.27f, -5.4f, -2.7f, -2.2f, 0.36f, -5, -2.4f, -2.2f, 0.56f, 0, 0, 0)
					.chest(0, 15, 0, -12, 0.05f, 32, 0, -25, 0.11f, -55, 10, 35, 0.17f, -92, 20, 66, 0.27f, -100, 22, 76, 0.36f, -92, 20, 70, 0.56f, 0, 0, 0).done(), 0.56f),
			new First(k().rh(0, 0.8f, -1.5f, 0.5f, 0.045f, 1.2f, -2.2f, 0.8f, 0.10f, -1, 0.2f, -3.2f, 0.17f, -3.5f, 2.6f, -2.5f, 0.27f, -3.8f, 3.0f, -2, 0.36f, -3.5f, 2.8f, -2, 0.54f, 0, 0, 0)
					.chest(0, -60, 0, -55, 0.045f, -70, 0, -75, 0.10f, -72, 0, 0, 0.17f, -22, 0, 52, 0.27f, -10, 0, 64, 0.36f, -14, 0, 58, 0.54f, 0, 0, 0).done(), 0.54f),
			new First(k().rh(0, 1.5f, 0.2f, 0, 0.045f, 2, 0.3f, 0.3f, 0.10f, 0, 0.5f, -3, 0.155f, -5, 0.5f, -3, 0.23f, -7.2f, 0.3f, -1.5f, 0.32f, -7.4f, 0.2f, -1, 0.42f, -6, 0.2f, -1, 0.60f, 0, 0, 0)
					.chest(0, -50, -45, 0, 0.045f, -60, -60, 0, 0.10f, -82, 0, 0, 0.155f, -85, 55, 0, 0.23f, -80, 80, 0, 0.32f, -78, 84, 0, 0.42f, -70, 70, 0, 0.60f, 0, 0, 0).done(), 0.60f),
			new First(k().rh(0, -3.5f, 0.2f, -1, 0.045f, -4.2f, 0.3f, -0.8f, 0.10f, -2, 0.5f, -3.5f, 0.16f, 1.5f, 0.5f, -3, 0.25f, 2.6f, 0.2f, -1, 0.35f, 2.3f, 0.1f, -1, 0.56f, 0, 0, 0)
					.chest(0, -70, 58, 0, 0.045f, -76, 74, 0, 0.10f, -82, 5, 0, 0.16f, -80, -46, 0, 0.25f, -74, -62, 0, 0.35f, -64, -54, 0, 0.56f, 0, 0, 0).done(), 0.56f),
			new First(k().rh(0, 0.2f, -0.3f, 1, 0.045f, 0.4f, -0.5f, 1.8f, 0.11f, -2, 0.8f, -5.5f, 0.17f, -2.2f, 0.8f, -6.2f, 0.25f, -2, 0.7f, -5.6f, 0.56f, 0, 0, 0)
					.chest(0, -60, 0, 3, 0.045f, -72, 0, 5, 0.11f, -88, 0, 8, 0.25f, -86, 0, 8, 0.56f, 0, 0, 0).done(), 0.56f),
			new First(k().rh(0, -1.6f, 3, 0.6f, 0.05f, -2, 3.6f, 1, 0.12f, -2.8f, 0.5f, -3, 0.185f, -3, -2.5f, -3.5f, 0.27f, -3, -1.9f, -3.3f, 0.36f, -3, -2.3f, -3.4f, 0.66f, 0, 0, 0)
					.chest(0, 35, 0, 8, 0.05f, 50, 0, 10, 0.12f, -50, 0, 8, 0.185f, -105, 0, 6, 0.27f, -97, 0, 6, 0.36f, -102, 0, 6, 0.66f, 0, 0, 0).done(), 0.66f),
			// out of the picture on the left, back in from the right
			new First(k().rh(0, 1, 0, 0, 0.05f, 1.4f, 0.2f, 0, 0.12f, -6, 0.5f, -2, 0.20f, -3, 0, 7, 0.28f, 5, 0.3f, 1, 0.40f, -1.5f, 0.3f, -3, 0.62f, 0, 0, 0)
					.chest(0, -50, -30, 0, 0.05f, -65, -44, 0, 0.12f, -82, 75, 0, 0.20f, -82, 190, 0, 0.28f, -82, 295, 0, 0.40f, -70, 378, 0, 0.50f, -30, 362, 0, 0.62f, 0, 360, 0, 2.9f, 0, 360, 0).done(), 0.62f),
			new First(k().rh(0, 0.3f, -0.2f, 0.8f, 0.03f, 0.5f, -0.3f, 1.2f, 0.08f, -2, 1, -5, 0.12f, -2.1f, 1, -5.3f, 0.2f, -0.8f, 0.4f, -2, 0.42f, 0, 0, 0)
					.chest(0, -15, 0, 0, 0.03f, -20, 0, 0, 0.08f, -34, 0, 10, 0.12f, -34, 0, 10, 0.42f, 0, 0, 0).done(), 0.42f),
			new First(k().rh(0, 1.8f, 0, 0.6f, 0.045f, 2.2f, 0, 1, 0.10f, 1, 1, -2.5f, 0.155f, -4, 1.2f, -4, 0.24f, -6, 0.6f, -2.5f, 0.34f, -5.4f, 0.4f, -2, 0.60f, 0, 0, 0)
					.chest(0, 0, -22, -8, 0.045f, 0, -30, -10, 0.10f, -30, 0, 0, 0.155f, -45, 45, 20, 0.24f, -45, 68, 25, 0.34f, -40, 60, 22, 0.60f, 0, 0, 0).done(), 0.60f),
			new First(k().rh(0, 0.6f, 2.6f, 0.6f, 0.05f, 0.8f, 3.2f, 1, 0.11f, -0.5f, 2, -3, 0.16f, -2, -0.5f, -4.5f, 0.25f, -3.2f, -2.8f, -3, 0.34f, -3.1f, -2.5f, -2.8f, 0.62f, 0, 0, 0)
					.chest(0, 32, 0, -8, 0.05f, 45, 0, -12, 0.11f, -20, 0, 0, 0.16f, -80, 0, 15, 0.25f, -110, 5, 25, 0.34f, -102, 5, 22, 0.62f, 0, 0, 0).done(), 0.62f)};

	/** For each hand, right then left: since when the hit runs, the swing of the game in the last frame, and the place of the hand without it. */
	private static final long[] SINCE = new long[2];
	private static final float[] LAST = new float[2];
	private static final Matrix4f[] BASE = {new Matrix4f(), new Matrix4f()};
	/** Drawn later in the frame, so each hand has its own. */
	private static final float[][] LIGHT = new float[2][POINTS];
	private static final PoseStack NONE = new PoseStack();
	private static final float[] C = new float[N];
	private static final Matrix4f M = new Matrix4f(), NOW = new Matrix4f();
	private static final Rig RIG = new Rig();
	private static final Vector3f U = new Vector3f(), V = new Vector3f();
	/** Point and guard of a sword picture, as the game puts it into the first and the third person's hand. */
	private static final Vector3f[] EYE = blade(new PoseStack(), 1.13f, 3.2f, 1.13f, 25, 0.68f), ARM = arm();

	private Swings() {
	}

	/** apply counts from the corner of the picture. */
	private static Vector3f[] blade(PoseStack p, float x, float y, float z, float roll, float size) {
		new ItemTransform(new Vector3f(0, -90, roll), new Vector3f(x / 16, y / 16, z / 16), new Vector3f(size)).apply(false, p.last());
		return new Vector3f[]{p.last().pose().transformPosition(0.97f, 0.97f, 0.5f, new Vector3f()), p.last().pose().transformPosition(0.38f, 0.38f, 0.5f, new Vector3f())};
	}

	/** In pixels from the shoulder, in the space of the rig. */
	private static Vector3f[] arm() {
		PoseStack p = new PoseStack();
		p.mulPose(Axis.XP.rotationDegrees(-90)); // these three lines are ItemInHandLayer
		p.mulPose(Axis.YP.rotationDegrees(180));
		p.translate(1 / 16f, 0.125f, -0.625f);
		Vector3f[] b = blade(p, 0, 4, 0.5f, 55, 0.85f);
		for (Vector3f v : b) v.mul(-16, -16, 16);
		return b;
	}

	private static float time(int hand) {
		return freeze >= 0 ? freeze : (System.nanoTime() - SINCE[hand]) / 1e9f;
	}

	private static Matrix4f at(First f, float t, int side, boolean calm, Matrix4f to) {
		f.keys.sample(Math.min(t, f.time), C);
		// the last part sinks softly into the hand at rest, whatever the game does meanwhile
		float tilt = calm ? 0.35f : 1, down = calm && C[RH + 1] < 0 ? 0.25f : 1;
		return to.translation(side * C[RH] / 10, down * C[RH + 1] / 10, C[RH + 2] / 10).rotateY(side * C[CYAW] * Mth.DEG_TO_RAD).rotateX(tilt * C[CP] * Mth.DEG_TO_RAD).rotateZ(tilt * side * C[CR] * Mth.DEG_TO_RAD);
	}

	/** Moves the hand. style counts from 1, f = 0..1 through the swing of the game, which is shorter than ours. fist = the hand is empty. */
	public static void first(PoseStack pose, int side, int style, float f, boolean fist) {
		int hand = side > 0 ? 0 : 1;
		if (f > 0 && (LAST[hand] <= 0 || f < LAST[hand] - 0.03f)) SINCE[hand] = System.nanoTime();
		LAST[hand] = f;
		BASE[hand].set(pose.last().pose());
		if (style < 1 || style > FIRST.length) return;
		First c = FIRST[style - 1];
		float t = time(hand);
		if (t >= c.time) return;
		// an arm turns around the fist, and turns and sinks less than a blade would, or it leaves the picture
		if (fist) pose.translate(side * 0.64f, -0.6f, -0.72f);
		pose.mulPose(at(c, t, side, fist && style != 8 && style != 9, M));
		if (fist) pose.translate(side * -0.64f, 0.6f, 0.72f);
	}

	private static boolean cuts(ItemStack s) {
		return s.is(ItemTags.SWORDS) || s.is(ItemTags.AXES);
	}

	/** The stack is where the item is drawn. Where the blade was a moment ago follows from the clip, so it looks the same at every frame rate. */
	public static void trail(PoseStack pose, SubmitNodeCollector out, int side, int style, ItemStack item) {
		if (style < 1 || style > FIRST.length || !cuts(item)) return;
		First c = FIRST[style - 1];
		int hand = side > 0 ? 0 : 1;
		float t = time(hand);
		if (t > 0.36f) return;
		// item = BASE * swing(now) * rest
		at(c, t, side, false, NOW).invert().mul(BASE[hand].invert(M)).mul(pose.last().pose());
		float[] p = LIGHT[hand];
		for (int i = 0; i < STEPS; i++) {
			at(c, Math.max(0.03f, t - TAIL * i / (STEPS - 1)), side, false, M).mulLocal(BASE[hand]).mul(NOW);
			for (int e = 0; e < 2; e++) {
				M.transformPosition(U.set(side * EYE[e].x, EYE[e].y, EYE[e].z));
				put(p, i, e, U);
			}
		}
		draw(NONE, out, p, 1);
	}

	/** Behind the blade of a player seen from outside. The stack stands on the ground. */
	static void trail(PoseStack base, SubmitNodeCollector out, Body b, AvatarRenderState s) {
		if (b.hit < 1 || b.hit > Gaits.HITS.length || b.hitT > 0.36f || b.hitT < 0.03f || b.arms < 0.9f || !cuts(s.getMainHandItemStack())) return;
		Gaits.Clip clip = Gaits.HITS[b.hit - 1];
		float[] p = b.light;
		float dx = 0, dy = 0, dz = 0, size = 0.9375f / 16, side = s.mainArm == HumanoidArm.LEFT ? -1 : 1;
		point(b.out, 0, V);
		for (int i = 0; i < STEPS; i++) {
			RIG.pose(clip.keys(), Math.max(0.03f, b.hitT - TAIL * i / (STEPS - 1)));
			for (int e = 0; e < 2; e++) {
				point(RIG, e, U);
				if (i == 0 && e == 0) { // ends where the blade really is, also on the run
					dx = V.x - U.x;
					dy = V.y - U.y;
					dz = V.z - U.z;
				}
				put(p, i, e, U.add(dx, dy, dz).mul(size * side, size, size));
			}
		}
		draw(base, out, p, b.shown());
	}

	/** End e of the blade on the stage, in pixels. */
	private static void point(Rig r, int e, Vector3f to) {
		r.turn.transform(r.rot[Rig.RARM].transform(to.set(ARM[e])).add(r.pos[Rig.RARM]).sub(0, 12, 0)).add(r.hips);
	}

	private static void put(float[] p, int i, int e, Vector3f v) {
		int o = (i * 2 + e) * 3;
		p[o] = v.x;
		p[o + 1] = v.y;
		p[o + 2] = v.z;
	}

	private static void draw(PoseStack pose, SubmitNodeCollector out, float[] p, float strength) {
		out.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(Model3d.WHITE), (m, v) -> {
			float up = m.pose().determinant3x3() < 0 ? -1 : 1; // menus draw a mirrored picture, there the light comes from below
			for (int i = 0; i < STEPS - 1; i++) for (int q = 0; q < 4; q++) {
				int step = q == 0 || q == 1 ? i : i + 1, end = q == 0 || q == 3 ? 0 : 1, o = (step * 2 + end) * 3;
				float old = 1 - step / (STEPS - 1f);
				int alpha = Math.round(255 * strength * old * old * (end == 0 ? 0.62f : 0.04f));
				v.addVertex(m, p[o], p[o + 1], p[o + 2]).setColor(alpha << 24 | COLOR).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, up, 0);
			}
		});
	}
}
