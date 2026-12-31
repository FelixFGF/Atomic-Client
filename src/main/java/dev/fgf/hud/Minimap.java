package dev.fgf.hud;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.fgf.core.Setting;
import dev.fgf.render.Scene;
import dev.fgf.ui.Draw;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

/** Surface map of loaded chunks with your waypoints. On purpose without players, mobs or caves. */
public final class Minimap extends HudModule {
	/** The client colour, not the theme accent: the map keeps it whatever theme is chosen. */
	private static final int CLIENT = 0xFF00C8FF;
	private static final int SIZE = 128, HALF = SIZE / 2;
	private final Setting.Num zoom = num("zoom", "Zoom", 1.2, 0.8, 3, 0.1, "x");
	private final Setting.Bool round = bool("round", "Round", true), labels = bool("labels", "Waypoint names", true), glide = bool("glide", "Zoom and arrow move softly", true);
	private final Setting.Choice frame = choice("frame", "Frame", 0, "Clean", "Thin", "Glow");
	private final Setting.Num shade = num("shade", "Terrain shading", 100, 0, 200, 10, "%");
	/** Rectangles of the labels already placed this frame: x, y, width, height. */
	private final float[] placed = new float[4 * 16];
	private float shownZoom = -1, shownYaw;
	private long clock;
	private final NativeImage[] image = new NativeImage[1];
	private Scene.Target target;
	private int row, ox, oz, drawnX, drawnZ;
	private boolean ready;
	private Object level;

	public Minimap() {
		super("hud_minimap", "Minimap", Cost.LOW, Risk.INFO, false, 0.996f, 0.14f, "Surface around you and your waypoints. Never shows players, mobs or caves.");
		back.v = 0;
	}

	@Override
	public void tick() {
		var mc = mc();
		if (mc.level == null || mc.player == null || mc.level.dimensionType().hasCeiling()) {
			ready = false;
			return;
		}
		if (image[0] == null) {
			image[0] = new NativeImage(SIZE, SIZE, true);
			target = new Scene.Target("fgf minimap", SIZE, SIZE);
		}
		if (level != mc.level) {
			level = mc.level;
			ready = false;
			row = 0;
			for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) image[0].setPixel(x, y, 0);
		}
		if (row == 0) {
			ox = mc.player.getBlockX() - HALF;
			oz = mc.player.getBlockZ() - HALF;
		}
		// 32 rows per tick: the whole map is new five times per second and one tick stays far below 1 ms
		for (int i = 0; i < 32; i++) scan(mc.level, row++);
		if (row >= SIZE) {
			row = 0;
			drawnX = ox;
			drawnZ = oz;
			ready = true;
			RenderSystem.getDevice().createCommandEncoder().writeToTexture(target.texture, image[0]);
		}
	}

	private void scan(ClientLevel level, int z) {
		var pos = new BlockPos.MutableBlockPos();
		float strength = shade.f() / 100;
		for (int x = 0; x < SIZE; x++) {
			int wx = ox + x, wz = oz + z;
			if (!level.hasChunk(wx >> 4, wz >> 4)) continue; // keeps what was there: a gap does not blink
			int h = level.getHeight(Heightmap.Types.WORLD_SURFACE, wx, wz) - 1;
			BlockState s = level.getBlockState(pos.set(wx, h, wz));
			MapColor c = s.getMapColor(level, pos);
			if (c == MapColor.NONE) {
				image[0].setPixel(x, z, Theme.glass(0xFF));
				continue;
			}
			float f;
			if (s.getFluidState().is(FluidTags.WATER)) {
				int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR, wx, wz) - 1;
				f = 1.0f - Math.min(0.5f, (h - floor) * 0.04f * strength); // deeper water is darker
			} else {
				int north = level.getHeight(Heightmap.Types.WORLD_SURFACE, wx, wz - 1) - 1, west = level.getHeight(Heightmap.Types.WORLD_SURFACE, wx - 1, wz) - 1;
				// light comes from the north west: a slope facing it is bright, the other side dark; high ground is a little lighter
				f = 0.86f + strength * (0.06f * Mth.clamp(h - north, -3, 3) + 0.04f * Mth.clamp(h - west, -3, 3) + 0.0012f * Mth.clamp(h - 62, -40, 80));
			}
			f = Mth.clamp(f, 0.5f, 1.22f);
			int rgb = c.col, r = Math.min(255, (int) ((rgb >> 16 & 255) * f)), g = Math.min(255, (int) ((rgb >> 8 & 255) * f)), b = Math.min(255, (int) ((rgb & 255) * f));
			image[0].setPixel(x, z, 0xFF000000 | b << 16 | g << 8 | r);
		}
	}

	@Override
	protected boolean layout(Draw d, boolean demo) {
		back.v = 0; // draws its own frame
		w = h = 104;
		return ready || demo;
	}

	@Override
	protected void paint(Draw d, boolean demo) {
		float r = round.v ? 52 : 10;
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - clock) / 1e9f);
		clock = now;
		int fr = frame.v;
		if (fr == 2) d.glow(0, 1, 104, 104, r, 9, Theme.alpha(CLIENT, 0.35f));
		else d.glow(0, 1, 104, 104, r, 7, 0x66000010);
		d.rect(0, 0, 104, 104, r, Theme.glass(0xFF));
		var p = mc().player;
		int count = 0;
		if (ready && p != null) {
			float partial = mc().getDeltaTracker().getGameTimeDeltaPartialTick(true);
			float px = (float) (Mth.lerp(partial, p.xo, p.getX()) - drawnX) - HALF, pz = (float) (Mth.lerp(partial, p.zo, p.getZ()) - drawnZ) - HALF;
			float yaw = p.getViewYRot(partial);
			if (shownZoom < 0 || !glide.v) shownZoom = zoom.f();
			else shownZoom += (zoom.f() - shownZoom) * (1 - (float) Math.exp(-dt * 9));
			if (!glide.v) shownYaw = yaw;
			else shownYaw += Mth.wrapDegrees(yaw - shownYaw) * (1 - (float) Math.exp(-dt * 22)); // takes the short way round
			float k = shownZoom;
			d.flush();
			// the map quad is larger than the window, so it is cut by the scissor; corners are covered by the frame ring
			float show = 104 / k;
			d.imagePart(target.view, 0, 0, 104, 104, r, 0xFFFFFFFF, (HALF + px - show / 2) / SIZE, (HALF + pz - show / 2) / SIZE, (HALF + px + show / 2) / SIZE, (HALF + pz + show / 2) / SIZE);
			// soft edge: the map fades into the frame
			for (int i = 0; i < 7; i++) d.ring(i * 0.8f, i * 0.8f, 104 - i * 1.6f, 104 - i * 1.6f, Math.max(0, r - i * 0.8f), 1f, Theme.alpha(0xFF0B0D14, 0.42f * (1 - i / 7f) * (1 - i / 7f)));
			if (Waypoints.onMap()) for (Waypoints.Point w : Waypoints.here()) {
				float dx = (float) (w.x() + 0.5 - p.getX()) * k, dz = (float) (w.z() + 0.5 - p.getZ()) * k, len = (float) Math.sqrt(dx * dx + dz * dz), max = 46;
				if (len > max) {
					dx *= max / len;
					dz *= max / len;
				}
				boolean edge = len > max;
				float s = edge ? 3.4f : 5; // far ones wait small at the rim
				d.circle(52 + dx, 52 + dz, s + 1, 0xFF101218);
				d.circle(52 + dx, 52 + dz, s, w.color());
				if (!edge) d.center(SdfFont.BOLD, Waypoints.letter(w), 52 + dx, 52 + dz - 4, 7, Theme.on(w.color()));
				if (!edge && labels.v && w.name() != null && !w.name().isEmpty() && count < 16) count = label(d, w.name(), 52 + dx, 52 + dz, s, count);
			}
			double a = Math.toRadians(shownYaw + 90);
			float cx = (float) Math.cos(a), sz = (float) Math.sin(a);
			// the view cone first, so the marker stays on top
			for (int i = -4; i <= 4; i++) {
				double b = a + Math.toRadians(i * 8);
				d.line(52, 52, 52 + (float) Math.cos(b) * 24, 52 + (float) Math.sin(b) * 24, 5, Theme.alpha(CLIENT, 0.06f));
			}
			// an arrow with a notch: dark outline, light body, pointing where you look
			float tx = 52 + cx * 8.5f, ty = 52 + sz * 8.5f, lx = 52 - cx * 5f - sz * 4.6f, ly = 52 - sz * 5f + cx * 4.6f, rx = 52 - cx * 5f + sz * 4.6f, ry = 52 - sz * 5f - cx * 4.6f, nx = 52 - cx * 2, ny = 52 - sz * 2;
			d.line(tx, ty, lx, ly, 4.4f, 0xFF0B0D14);
			d.line(tx, ty, rx, ry, 4.4f, 0xFF0B0D14);
			d.line(lx, ly, nx, ny, 4.4f, 0xFF0B0D14);
			d.line(rx, ry, nx, ny, 4.4f, 0xFF0B0D14);
			d.line(tx, ty, lx, ly, 2.2f, 0xFFFFFFFF);
			d.line(tx, ty, rx, ry, 2.2f, 0xFFFFFFFF);
			d.line(lx, ly, nx, ny, 2.2f, Theme.alpha(0xFFFFFFFF, 0.8f));
			d.line(rx, ry, nx, ny, 2.2f, Theme.alpha(0xFFFFFFFF, 0.8f));
			d.circle(52, 52, 2.2f, CLIENT);
		}
		// frame: dark outside, a fine light line inside
		if (fr != 1) d.ring(-1, -1, 106, 106, r + 1, 2, 0xFF0B0D14);
		d.ring(0, 0, 104, 104, r, fr == 1 ? 1.0f : 1.4f, Theme.alpha(CLIENT, fr == 1 ? 0.6f : 0.85f));
		if (fr != 1) d.ring(2.4f, 2.4f, 99.2f, 99.2f, Math.max(0, r - 2.4f), 0.6f, Theme.wash(0x22));
		compass(d, "N", 52, 7.5f, true);
		compass(d, "S", 52, 96.5f, false);
		compass(d, "E", 96.5f, 52, false);
		compass(d, "W", 7.5f, 52, false);
	}

	/** A letter on the rim, on a small dark disc so it reads on every terrain. */
	private static void compass(Draw d, String letter, float cx, float cy, boolean north) {
		d.circle(cx, cy, 5.2f, 0xD0101218);
		d.center(SdfFont.BOLD, letter, cx, cy - 3.6f, north ? 8 : 7, north ? Theme.BAD : Theme.MUTED);
	}

	/** Name of a waypoint, set below, above or beside the point, never over a label that is already there. Returns the new count. */
	private int label(Draw d, String name, float cx, float cy, float s, int count) {
		String text = d.fit(SdfFont.TEXT, name, 6, 40);
		float tw = d.width(SdfFont.TEXT, text, 6) + 4, th = 8;
		for (int o = 0; o < 4; o++) {
			float x = Mth.clamp(cx + (o < 2 ? -tw / 2 : o == 2 ? s + 2 : -s - 2 - tw), 3, 101 - tw), y = Mth.clamp(cy + (o == 0 ? s + 2 : o == 1 ? -s - th - 2 : -th / 2), 3, 101 - th);
			boolean free = true;
			for (int i = 0; i < count && free; i++) free = x + tw + 1 <= placed[i * 4] || placed[i * 4] + placed[i * 4 + 2] + 1 <= x || y + th + 1 <= placed[i * 4 + 1] || placed[i * 4 + 1] + placed[i * 4 + 3] + 1 <= y;
			if (!free) continue;
			d.rect(x, y, tw, th, 3, 0xB0101218);
			d.text(SdfFont.TEXT, text, x + 2, y + 1, 6, Theme.TEXT);
			placed[count * 4] = x;
			placed[count * 4 + 1] = y;
			placed[count * 4 + 2] = tw;
			placed[count * 4 + 3] = th;
			return count + 1;
		}
		return count;
	}
}
