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
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

/** Surface map of loaded chunks with your waypoints. On purpose without players, mobs or caves. */
public final class Minimap extends HudModule {
	private static final int SIZE = 128, HALF = SIZE / 2;
	private final Setting.Num zoom = num("zoom", "Zoom", 1.2, 0.8, 3, 0.1, "x");
	private final Setting.Bool round = bool("round", "Round", true);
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
		for (int x = 0; x < SIZE; x++) {
			int wx = ox + x, wz = oz + z;
			if (!level.hasChunk(wx >> 4, wz >> 4)) {
				image[0].setPixel(x, z, Theme.glass(0xFF));
				continue;
			}
			int h = level.getHeight(Heightmap.Types.WORLD_SURFACE, wx, wz) - 1;
			BlockState s = level.getBlockState(pos.set(wx, h, wz));
			MapColor c = s.getMapColor(level, pos);
			int north = level.getHeight(Heightmap.Types.WORLD_SURFACE, wx, wz - 1) - 1;
			MapColor.Brightness b = h > north ? MapColor.Brightness.HIGH : h < north ? MapColor.Brightness.LOW : MapColor.Brightness.NORMAL;
			image[0].setPixel(x, z, c == MapColor.NONE ? Theme.glass(0xFF) : c.calculateARGBColor(b) | 0xFF000000);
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
		d.glow(0, 1, 104, 104, r, 7, 0x66000010);
		d.rect(0, 0, 104, 104, r, Theme.glass(0xFF));
		var p = mc().player;
		if (ready && p != null) {
			float partial = mc().getDeltaTracker().getGameTimeDeltaPartialTick(true);
			float px = (float) (Mth.lerp(partial, p.xo, p.getX()) - drawnX) - HALF, pz = (float) (Mth.lerp(partial, p.zo, p.getZ()) - drawnZ) - HALF;
			float yaw = p.getViewYRot(partial), k = zoom.f();
			d.flush();
			// the map quad is larger than the window, so it is cut by the scissor; corners are covered by the frame ring
			float show = 104 / k;
			d.imagePart(target.view, 0, 0, 104, 104, r, 0xFFFFFFFF, (HALF + px - show / 2) / SIZE, (HALF + pz - show / 2) / SIZE, (HALF + px + show / 2) / SIZE, (HALF + pz + show / 2) / SIZE);
			if (Waypoints.onMap()) for (Waypoints.Point w : Waypoints.here()) {
				float dx = (float) (w.x() + 0.5 - p.getX()) * k, dz = (float) (w.z() + 0.5 - p.getZ()) * k, len = (float) Math.sqrt(dx * dx + dz * dz), max = 47;
				if (len > max) {
					dx *= max / len;
					dz *= max / len;
				}
				boolean edge = len > max;
				float s = edge ? 3.4f : 5; // far ones wait small at the rim
				d.circle(52 + dx, 52 + dz, s + 1, 0xFF101218);
				d.circle(52 + dx, 52 + dz, s, w.color());
				if (!edge) d.center(SdfFont.BOLD, Waypoints.letter(w), 52 + dx, 52 + dz - 4, 7, Theme.on(w.color()));
			}
			double a = Math.toRadians(yaw + 90);
			float cx = (float) Math.cos(a), sz = (float) Math.sin(a);
			// the view cone first, so the marker stays on top
			for (int i = -4; i <= 4; i++) {
				double b = a + Math.toRadians(i * 8);
				d.line(52, 52, 52 + (float) Math.cos(b) * 24, 52 + (float) Math.sin(b) * 24, 5, Theme.alpha(Theme.accent, 0.06f));
			}
			// an arrow: dark outline, light body, pointing where you look
			float tx = 52 + cx * 8, ty = 52 + sz * 8, lx = 52 - cx * 4.5f - sz * 4.2f, ly = 52 - sz * 4.5f + cx * 4.2f, rx = 52 - cx * 4.5f + sz * 4.2f, ry = 52 - sz * 4.5f - cx * 4.2f, nx = 52 - cx * 2, ny = 52 - sz * 2;
			d.line(tx, ty, lx, ly, 4.2f, 0xFF0B0D14);
			d.line(tx, ty, rx, ry, 4.2f, 0xFF0B0D14);
			d.line(lx, ly, nx, ny, 4.2f, 0xFF0B0D14);
			d.line(rx, ry, nx, ny, 4.2f, 0xFF0B0D14);
			d.line(tx, ty, lx, ly, 2, 0xFFFFFFFF);
			d.line(tx, ty, rx, ry, 2, 0xFFFFFFFF);
			d.line(lx, ly, nx, ny, 2, 0xFFFFFFFF);
			d.line(rx, ry, nx, ny, 2, 0xFFFFFFFF);
			d.circle(52, 52, 2.4f, Theme.accent);
		}
		d.ring(0, 0, 104, 104, r, 1.2f, Theme.alpha(Theme.accent, 0.8f));
		d.center(SdfFont.BOLD, "N", 52, 3, 8, Theme.TEXT);
		d.center(SdfFont.BOLD, "S", 52, 93, 7, Theme.MUTED);
		d.center(SdfFont.BOLD, "E", 98, 48, 7, Theme.MUTED);
		d.center(SdfFont.BOLD, "W", 6, 48, 7, Theme.MUTED);
	}
}
