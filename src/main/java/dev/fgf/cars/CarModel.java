package dev.fgf.cars;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import dev.fgf.FgfClient;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Reads the .fgc files of tools/cars: parts with pivots, solid and see-through triangles. */
final class CarModel {
	static final VertexFormat FORMAT = VertexFormat.builder().add("Position", VertexFormatElement.POSITION).add("Color", VertexFormatElement.COLOR)
			.add("Normal", VertexFormatElement.NORMAL).padding(1).add("LineWidth", VertexFormatElement.LINE_WIDTH).build();
	private static final int STRIDE = 24;
	private static final Map<String, CompletableFuture<CarModel>> ALL = new HashMap<>();

	static final class Part {
		String name;
		int parent, vertices, solid, clear;
		boolean wide;
		final Vector3f pivot = new Vector3f(), axis = new Vector3f();
		float far; // how far it turns (radians) or slides (blocks) when it is fully open
		private ByteBuffer v, i;
		GpuBuffer vertexBuffer, indexBuffer;
	}

	Part[] parts;
	/** What players and mobs walk against and stand on, see Solid. */
	double[][] solid = {};
	private boolean sent;

	/** Null until the file is read. The first call starts reading beside the game. */
	static CarModel get(String id) {
		var f = ALL.computeIfAbsent(id, k -> CompletableFuture.supplyAsync(() -> read(k)));
		if (!f.isDone() || f.isCompletedExceptionally()) return null;
		CarModel m = f.join();
		if (!m.sent) m.send();
		return m;
	}

	/** A part or a marked place, null when this car has none of that name. */
	Part part(String name) {
		for (Part p : parts) if (p.name.equals(name)) return p;
		return null;
	}

	private static CarModel read(String id) {
		try (var in = CarModel.class.getResourceAsStream("/assets/atomic-client/cars/" + id + ".fgc")) {
			if (in == null) throw new IOException("no such car");
			CarModel m = parse(ByteBuffer.wrap(in.readAllBytes()));
			m.solid = m.columns(Spec.of(id));
			return m;
		} catch (IOException | RuntimeException e) {
			FgfClient.LOG.error("The car {} cannot be read", id, e);
			throw new IllegalStateException(e);
		}
	}

	private static CarModel parse(ByteBuffer b) throws IOException {
		if (b.getInt() != 0x46474331) throw new IOException("not a car file");
		CarModel m = new CarModel();
		m.parts = new Part[b.getShort()];
		for (int k = 0; k < m.parts.length; k++) {
			Part p = m.parts[k] = new Part();
			byte[] name = new byte[b.get()];
			b.get(name);
			p.name = new String(name, java.nio.charset.StandardCharsets.US_ASCII);
			p.parent = b.getShort();
			p.pivot.set(b.getFloat(), b.getFloat(), b.getFloat());
			p.axis.set(b.getFloat(), b.getFloat(), b.getFloat());
			p.far = p.axis.length();
			if (p.far > 1e-6f) p.axis.div(p.far);
			float x = b.getFloat(), y = b.getFloat(), z = b.getFloat(), size = b.getFloat() / 65535;
			p.vertices = b.getInt();
			p.solid = b.getInt();
			p.clear = b.getInt();
			p.wide = p.vertices > 65535;
			p.v = MemoryUtil.memAlloc(p.vertices * STRIDE);
			for (int n = 0; n < p.vertices; n++) {
				p.v.putFloat(x + (b.getShort() & 65535) * size).putFloat(y + (b.getShort() & 65535) * size).putFloat(z - (b.getShort() & 65535) * size);
				byte nx = b.get(), ny = b.get(), nz = b.get(), red = b.get(), green = b.get(), blue = b.get(), kind = b.get(), shade = b.get();
				p.v.put(red).put(green).put(blue).put(shade).put(nx).put(ny).put(nz).put((byte) 0).putFloat(kind);
			}
			p.v.flip();
			int indices = p.solid + p.clear;
			p.i = MemoryUtil.memAlloc(indices * (p.wide ? 4 : 2));
			for (int n = 0; n < indices; n++) {
				if (p.wide) p.i.putInt(b.getInt());
				else p.i.putShort(b.getShort());
			}
			p.i.flip();
		}
		return m;
	}

	private double[][] columns(Spec s) {
		var all = new Solid.Columns(s);
		for (Part p : parts) {
			if (p.vertices == 0 || !p.name.equals("body") && !p.name.startsWith("lid") && !p.name.startsWith("door") && !p.name.startsWith("window")) continue;
			float[] v = new float[9];
			for (int n = 0, all3 = p.solid + p.clear; n + 2 < all3; n += 3) {
				for (int k = 0; k < 3; k++) {
					int at = (p.wide ? p.i.getInt((n + k) * 4) : p.i.getShort((n + k) * 2) & 65535) * STRIDE;
					v[k * 3] = p.v.getFloat(at) + p.pivot.x;
					v[k * 3 + 1] = p.v.getFloat(at + 4) + p.pivot.y;
					v[k * 3 + 2] = p.v.getFloat(at + 8) + p.pivot.z;
				}
				all.add(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8]);
			}
		}
		return all.boxes();
	}

	private void send() {
		sent = true;
		var device = RenderSystem.getDevice();
		for (Part p : parts) {
			if (p.vertices == 0) continue; // only marks a place
			p.vertexBuffer = device.createBuffer(() -> "fgf car " + p.name, GpuBuffer.USAGE_VERTEX, p.v);
			p.indexBuffer = device.createBuffer(() -> "fgf car index " + p.name, GpuBuffer.USAGE_INDEX, p.i);
			MemoryUtil.memFree(p.v);
			MemoryUtil.memFree(p.i);
			p.v = p.i = null;
		}
	}
}
