package dev.fgf.look;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.fgf.FgfClient;
import dev.fgf.render.Instances;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Our own meshes (.fgm, written by tools/models). x right, y up, -z forward, one unit = one block.
 * Parts carry a pivot so wheels turn and wings flap. Glossy materials get a cheap painted reflection of the sky.
 */
public final class Model3d {
	public static final Identifier WHITE = FgfClient.id("textures/white.png");
	private static final Map<String, Model3d> CACHE = new HashMap<>();
	private static final Model3d EMPTY = new Model3d(new Part[0]);

	/** Moves one part around its pivot. */
	public interface Rig {
		void apply(String part, PoseStack pose);
	}

	private record Group(boolean paint, int rgb, int alpha, float gloss, float glow, float[] pos, float[] normal) {
		boolean light() {
			return glow > 0.4f || alpha < 250;
		}

		boolean clear() {
			return alpha < 250;
		}
	}

	private record Part(String name, float x, float y, float z, Group[] groups, boolean solid, boolean light, Instances.Mesh[] card) {
	}

	private final Part[] parts;

	private Model3d(Part[] parts) {
		this.parts = parts;
	}

	public static Model3d get(String name) {
		return style == null ? get(name, Emotes.pixel()) : get(name, style);
	}

	/** In one of the two looks, whatever the setting says. */
	public static Model3d get(String name, boolean pixel) {
		return pixel ? PIXEL.computeIfAbsent(name, n -> Model3d.class.getResource("/assets/atomic-client/models3d/" + n + "_px.fgm") != null ? load(n + "_px") : get(n, false)) : CACHE.computeIfAbsent(name, Model3d::load);
	}

	/** Set while the things of one player are drawn: the look this player chose, true = pixel. */
	static Boolean style;
	private static final java.util.Map<String, Model3d> PIXEL = new java.util.concurrent.ConcurrentHashMap<>();

	private static Model3d load(String name) {
		try (var raw = Model3d.class.getResourceAsStream("/assets/atomic-client/models3d/" + name + ".fgm")) {
			if (raw == null) throw new IOException("missing");
			return read(new DataInputStream(new BufferedInputStream(raw)));
		} catch (IOException e) {
			FgfClient.LOG.error("Model {} cannot be read", name, e);
			return EMPTY;
		}
	}

	private static String text(DataInputStream in) throws IOException {
		return new String(in.readNBytes(in.readUnsignedShort()), StandardCharsets.UTF_8);
	}

	private static Model3d read(DataInputStream in) throws IOException {
		if (in.readInt() != 0x46474D31) throw new IOException("not a model");
		Part[] parts = new Part[in.readUnsignedShort()];
		for (int p = 0; p < parts.length; p++) {
			String name = text(in);
			float x = in.readFloat(), y = in.readFloat(), z = in.readFloat();
			Group[] groups = new Group[in.readUnsignedShort()];
			boolean solid = false, light = false;
			for (int g = 0; g < groups.length; g++) {
				String mat = text(in);
				int a = in.readUnsignedByte(), rgb = in.readUnsignedByte() << 16 | in.readUnsignedByte() << 8 | in.readUnsignedByte();
				float gloss = in.readUnsignedByte() / 255f, glow = in.readUnsignedByte() / 255f;
				int n = in.readInt();
				if (n < 0 || n > 600000) throw new IOException("bad size");
				float[] pos = new float[n * 3], nor = new float[n * 3];
				for (int i = 0; i < n; i++) {
					for (int k = 0; k < 3; k++) pos[i * 3 + k] = in.readFloat();
					for (int k = 0; k < 3; k++) nor[i * 3 + k] = in.readByte() / 127f;
				}
				groups[g] = new Group(mat.startsWith("paint"), rgb, a, gloss, glow, pos, nor);
				if (groups[g].light()) light = true;
				else solid = true;
			}
			parts[p] = new Part(name, x, y, z, groups, solid, light, new Instances.Mesh[2]);
		}
		return new Model3d(parts);
	}

	/** paint: 0 keeps the colour of the model, otherwise the colour of its painted surfaces. */
	public void submit(PoseStack pose, SubmitNodeCollector out, int light, int paint, Rig rig) {
		submit(pose, out, light, paint, rig, null);
	}

	/** Like Rig, but it also gets the place of the joint, for bodies that bend. */
	interface Joints {
		void apply(String part, float x, float y, float z, PoseStack pose);
	}

	void bend(PoseStack pose, SubmitNodeCollector out, int light, int paint, Joints joints) {
		submit(pose, out, light, paint, null, joints, null);
	}

	/** only: draws just the parts whose name starts with it (the limbs of an outfit), null = all. */
	public void submit(PoseStack pose, SubmitNodeCollector out, int light, int paint, Rig rig, String only) {
		submit(pose, out, light, paint, rig, null, only);
	}

	private void submit(PoseStack pose, SubmitNodeCollector out, int light, int paint, Rig rig, Joints joints, String only) {
		for (Part p : parts) {
			if (only != null && !p.name.startsWith(only)) continue;
			pose.pushPose();
			pose.translate(p.x, p.y, p.z);
			if (rig != null) rig.apply(p.name, pose);
			if (joints != null) joints.apply(p.name, p.x, p.y, p.z, pose);
			if (Instances.open()) {
				for (int k = 0; k < 2; k++) {
					var mesh = mesh(p, k == 1);
					if (!mesh.empty()) mesh.add(k == 1, pose.last().pose(), k == 1 ? LightTexture.FULL_BRIGHT : light, paint);
				}
				pose.popPose();
				continue;
			}
			if (p.solid) out.submitCustomGeometry(pose, RenderTypes.entityCutoutNoCull(WHITE), (m, v) -> write(p, m, v, light, paint, false));
			// order 1: the game draws groups of one order in random sequence, light must come after the solid parts
			if (p.light) out.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(WHITE), (m, v) -> write(p, m, v, LightTexture.FULL_BRIGHT, paint, true));
			pose.popPose();
		}
	}

	/** The triangles of a part for the graphics card, made on first use: the see-through ones or all others. */
	private static Instances.Mesh mesh(Part part, boolean clear) {
		int k = clear ? 1 : 0;
		if (part.card[k] != null) return part.card[k];
		int n = 0;
		for (Group g : part.groups) if (g.clear() == clear) n += g.pos.length / 3;
		ByteBuffer b = ByteBuffer.allocate(n * Instances.STRIDE).order(ByteOrder.nativeOrder());
		for (Group g : part.groups) {
			if (g.clear() != clear) continue;
			float kind = Math.min(0.99f, g.gloss) + (g.paint ? 2 : 0) + (g.glow > 0.4f ? 4 : 0);
			for (int i = 0; i < g.pos.length; i += 3) {
				b.putFloat(g.pos[i]).putFloat(g.pos[i + 1]).putFloat(g.pos[i + 2]).put((byte) (g.rgb >> 16)).put((byte) (g.rgb >> 8)).put((byte) g.rgb).put((byte) g.alpha);
				for (int c = 0; c < 3; c++) b.put((byte) Math.round(g.normal[i + c] * 127));
				b.put((byte) 0).putFloat(kind);
			}
		}
		return part.card[k] = new Instances.Mesh(b.flip());
	}

	private static void write(Part part, PoseStack.Pose m, VertexConsumer out, int light, int paint, boolean glowing) {
		int up = RenderSystem.getShaderLights() == null || RenderSystem.getShaderLights().offset() == 0 ? 1 : -1; // the first set of lights is the world's, in menus the light comes from the other side
		Vector3f p = new Vector3f(), n = new Vector3f();
		for (Group g : part.groups) {
			if (g.light() != glowing) continue;
			int rgb = g.paint && paint != 0 ? paint : g.rgb, r = rgb >> 16 & 255, gr = rgb >> 8 & 255, b = rgb & 255;
			int count = g.pos.length / 3;
			for (int i = 0; i < count; i++) {
				p.set(g.pos[i * 3], g.pos[i * 3 + 1], g.pos[i * 3 + 2]);
				m.pose().transformPosition(p);
				m.transformNormal(g.normal[i * 3], g.normal[i * 3 + 1], g.normal[i * 3 + 2], n);
				int color = g.alpha << 24 | r << 16 | gr << 8 | b;
				if (g.gloss > 0.25f) color = shine(color, g.gloss, p, n);
				if (g.glow > 0.4f) n.set(0, up, 0); // light sources have no shaded side
				out.addVertex(p.x, p.y, p.z, color, 0.5f, 0.5f, OverlayTexture.NO_OVERLAY, light, n.x, n.y, n.z);
				if (i % 3 == 2) out.addVertex(p.x, p.y, p.z, color, 0.5f, 0.5f, OverlayTexture.NO_OVERLAY, light, n.x, n.y, n.z); // the buffer wants quads
			}
		}
	}

	/** Reflection of a simple studio sky: bright band above the horizon, dark ground. */
	private static int shine(int c, float gloss, Vector3f p, Vector3f n) {
		float len = p.length();
		if (len < 1e-4f) return c;
		float vn = p.dot(n) / len, ry = p.y / len - 2 * vn * n.y;
		float env = ry < -0.05f ? 0.10f : ry < 0.25f ? 0.10f + (ry + 0.05f) * 3.0f : 1.0f - 0.55f * Math.min(1, (ry - 0.25f) / 0.6f);
		float edge = 1 - Math.min(1, Math.abs(vn)), f = gloss * (0.22f + 0.60f * edge * edge * edge), keep = 1 - 0.35f * gloss * edge;
		int r = (int) Math.min(255, (c >> 16 & 255) * keep + 235 * env * f), g = (int) Math.min(255, (c >> 8 & 255) * keep + 240 * env * f), b = (int) Math.min(255, (c & 255) * keep + 255 * env * f);
		return c & 0xFF000000 | r << 16 | g << 8 | b;
	}
}
