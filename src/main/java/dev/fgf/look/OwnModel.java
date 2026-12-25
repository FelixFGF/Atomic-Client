package dev.fgf.look;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.fgf.FgfClient;
import dev.fgf.core.Category;
import dev.fgf.core.Config;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import dev.fgf.ui.Toasts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.stream.Stream;

/** Wears a Blockbench model (.bbmodel, cubes with embedded textures) from config/atomic-client/models. Only you see it. */
public final class OwnModel extends Module {
	public static OwnModel module;
	private final Setting.Text file = text("file", "File name", "");
	private final Setting.Choice place = choice("place", "Place", 0, "Head", "Back", "Beside you");
	private final Setting.Num size = num("size", "Size", 1, 0.1, 4, 0.05, "x"), up = num("up", "Height", 0, -2, 2, 0.05, ""), front = num("front", "Forward", 0, -2, 2, 0.05, ""), turn = num("turn", "Turn", 0, -180, 180, 5, "\u00b0");
	private String loaded = "";
	private List<Quads> quads = List.of();

	/** 4 corners each: x y z u v, and one normal per corner set. */
	record Quads(Identifier texture, float[] v, float[] n) {
	}

	public OwnModel() {
		super("own_model", "Own 3D model", Category.COSMETICS, Cost.LOW, Risk.SAFE, false, "Wear a Blockbench model. Put the .bbmodel file into config/atomic-client/models. An empty name takes the first file. Only you see it.");
		group("Outfit");
		module = this;
	}

	@Override
	public void tick() {
		if (file.v.equals(loaded) && !quads.isEmpty() || Minecraft.getInstance().player == null) return;
		if (loaded.equals(file.v + "!")) return; // failed before with this name
		Path dir = Config.dir().resolve("models");
		loaded = file.v;
		try {
			Files.createDirectories(dir);
			Path p;
			if (file.v.isBlank()) try (Stream<Path> s = Files.list(dir)) {
				p = s.filter(f -> f.toString().endsWith(".bbmodel")).sorted().findFirst().orElse(null);
			}
			else p = dir.resolve(Path.of(file.v.endsWith(".bbmodel") ? file.v : file.v + ".bbmodel").getFileName());
			if (p == null || !Files.isRegularFile(p) || Files.size(p) > 16 << 20) throw new IOException("no file");
			quads = read(JsonParser.parseString(Files.readString(p)).getAsJsonObject());
			if (quads.isEmpty()) throw new IOException("no cubes");
		} catch (IOException | RuntimeException e) {
			quads = List.of();
			loaded = file.v + "!";
			Toasts.bad(T.t("The 3D model cannot be used") + ": " + (file.v.isBlank() ? "config/atomic-client/models" : file.v));
		}
	}

	@Override
	protected void onToggle(boolean on) {
		if (!on) loaded = "";
	}

	private static Vector3f vec(JsonObject o, String k) {
		if (!o.has(k)) return new Vector3f();
		JsonArray a = o.getAsJsonArray(k);
		return new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
	}

	private static List<Quads> read(JsonObject m) throws IOException {
		List<Identifier> tex = new ArrayList<>();
		if (m.has("textures")) for (JsonElement e : m.getAsJsonArray("textures")) {
			String src = Config.string(e.getAsJsonObject(), "source", "");
			Identifier id = Model3d.WHITE;
			if (src.startsWith("data:image/png;base64,")) {
				NativeImage img = NativeImage.read(new ByteArrayInputStream(Base64.getDecoder().decode(src.substring(22))));
				id = FgfClient.id("own_model/" + tex.size());
				Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "fgf own model", img));
			}
			tex.add(id);
		}
		JsonObject res = m.has("resolution") ? m.getAsJsonObject("resolution") : new JsonObject();
		float rw = res.has("width") ? res.get("width").getAsFloat() : 16, rh = res.has("height") ? res.get("height").getAsFloat() : 16;
		return cubes(m.getAsJsonArray("elements"), tex, rw, rh);
	}

	static List<Quads> cubes(JsonArray elements, List<Identifier> tex, float rw, float rh) {
		List<Quads> out = new ArrayList<>();
		int count = 0;
		for (JsonElement el : elements) {
			JsonObject o = el.getAsJsonObject();
			if (!o.has("from") || !o.has("faces") || ++count > 2000) continue;
			Vector3f a = vec(o, "from"), b = vec(o, "to"), pivot = vec(o, "origin"), rot = vec(o, "rotation");
			float inf = o.has("inflate") ? o.get("inflate").getAsFloat() : 0;
			a.sub(inf, inf, inf);
			b.add(inf, inf, inf);
			Matrix4f t = new Matrix4f().scale(1 / 16f).translate(pivot).rotateZ((float) Math.toRadians(rot.z)).rotateY((float) Math.toRadians(rot.y)).rotateX((float) Math.toRadians(rot.x)).translate(-pivot.x, -pivot.y, -pivot.z);
			for (var f : o.getAsJsonObject("faces").entrySet()) {
				JsonObject face = f.getValue().getAsJsonObject();
				if (!face.has("texture") || face.get("texture").isJsonNull() || !face.has("uv")) continue;
				float[][] c = switch (f.getKey()) { // top left, bottom left, bottom right, top right as seen from outside
					case "north" -> new float[][]{{b.x, b.y, a.z}, {b.x, a.y, a.z}, {a.x, a.y, a.z}, {a.x, b.y, a.z}, {0, 0, -1}};
					case "south" -> new float[][]{{a.x, b.y, b.z}, {a.x, a.y, b.z}, {b.x, a.y, b.z}, {b.x, b.y, b.z}, {0, 0, 1}};
					case "west" -> new float[][]{{a.x, b.y, a.z}, {a.x, a.y, a.z}, {a.x, a.y, b.z}, {a.x, b.y, b.z}, {-1, 0, 0}};
					case "east" -> new float[][]{{b.x, b.y, b.z}, {b.x, a.y, b.z}, {b.x, a.y, a.z}, {b.x, b.y, a.z}, {1, 0, 0}};
					case "up" -> new float[][]{{a.x, b.y, a.z}, {a.x, b.y, b.z}, {b.x, b.y, b.z}, {b.x, b.y, a.z}, {0, 1, 0}};
					case "down" -> new float[][]{{a.x, a.y, b.z}, {a.x, a.y, a.z}, {b.x, a.y, a.z}, {b.x, a.y, b.z}, {0, -1, 0}};
					default -> null;
				};
				if (c == null) continue;
				JsonArray uv = face.getAsJsonArray("uv");
				float u0 = uv.get(0).getAsFloat() / rw, v0 = uv.get(1).getAsFloat() / rh, u1 = uv.get(2).getAsFloat() / rw, v1 = uv.get(3).getAsFloat() / rh;
				float[][] map = {{u0, v0}, {u0, v1}, {u1, v1}, {u1, v0}};
				int spin = face.has("rotation") ? face.get("rotation").getAsInt() / 90 : 0;
				float[] v = new float[20];
				for (int i = 0; i < 4; i++) {
					Vector3f p = t.transformPosition(new Vector3f(c[i]));
					float[] q = map[Math.floorMod(i + spin, 4)];
					v[i * 5] = p.x;
					v[i * 5 + 1] = p.y;
					v[i * 5 + 2] = p.z;
					v[i * 5 + 3] = q[0];
					v[i * 5 + 4] = q[1];
				}
				Vector3f n = t.transformDirection(new Vector3f(c[4])).normalize();
				int id = face.get("texture").getAsInt();
				out.add(new Quads(id >= 0 && id < tex.size() ? tex.get(id) : Model3d.WHITE, v, new float[]{n.x, n.y, n.z}));
			}
		}
		out.sort(java.util.Comparator.comparing(q -> q.texture.toString()));
		return out;
	}

	int place() {
		return on() && !quads.isEmpty() ? place.v : -1;
	}

	/** Pose: x right, y up, -z forward, like our own models. */
	void submit(PoseStack pose, SubmitNodeCollector out, int light) {
		pose.pushPose();
		pose.translate(0, up.f(), -front.f());
		pose.scale(size.f(), size.f(), size.f());
		pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(turn.f()));
		for (int i = 0; i < quads.size(); ) {
			int from = i;
			Identifier t = quads.get(i).texture;
			while (i < quads.size() && quads.get(i).texture.equals(t)) i++;
			List<Quads> part = quads.subList(from, i);
			out.submitCustomGeometry(pose, RenderTypes.entityCutoutNoCull(t), (m, v) -> {
				Vector3f p = new Vector3f(), n = new Vector3f();
				for (Quads q : part) {
					m.transformNormal(q.n[0], q.n[1], q.n[2], n);
					for (int c = 0; c < 4; c++) {
						m.pose().transformPosition(q.v[c * 5], q.v[c * 5 + 1], q.v[c * 5 + 2], p);
						v.addVertex(p.x, p.y, p.z, 0xFFFFFFFF, q.v[c * 5 + 3], q.v[c * 5 + 4], OverlayTexture.NO_OVERLAY, light, n.x, n.y, n.z);
					}
				}
			});
		}
		pose.popPose();
	}
}
