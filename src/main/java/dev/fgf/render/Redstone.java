package dev.fgf.render;

import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ComparatorMode;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** Numbers on redstone dust and arrows on blocks with a direction. Everything comes from the visible state of the block and is drawn on its surface, walls cover it. */
public final class Redstone extends Module implements Air.Effect {
	private record Mark(BlockPos at, BlockState state) {
	}

	private final Setting.Bool dust = bool("dust", "Signal strength on dust", true), zero = bool("zero", "Also show 0", false), observer = bool("observer", "Observers: where they look", true),
			out = bool("out", "Dispensers, droppers, hoppers: where they push", true), piston = bool("piston", "Pistons: where they push", true), gates = bool("gates", "Repeaters and comparators: direction and delay", true);
	private final Setting.Num range = num("range", "Distance", 8, 3, 16, 1, " blocks"), size = num("size", "Size", 100, 50, 180, 5, "%");
	private final Setting.Color arrow = color("color", "Arrow colour", 0xFF7CE0A0), eye = color("eye", "Colour of observers", 0xFFFFC857);
	private List<Mark> marks = List.of();
	private int ticks;

	public Redstone() {
		super("redstone", "Redstone info", Category.HUD, Cost.LOW, Risk.INFO, true, "Writes the signal strength on redstone dust and draws arrows on observers, dispensers, hoppers, pistons, repeaters and comparators. Only on surfaces you can see, never through walls.");
		Air.add(this);
	}

	private boolean wanted(BlockState s) {
		Block b = s.getBlock();
		if (b instanceof RedStoneWireBlock) return dust.v && (zero.v || s.getValue(RedStoneWireBlock.POWER) > 0);
		if (b instanceof ObserverBlock) return observer.v;
		if (b instanceof DispenserBlock || b instanceof HopperBlock || b instanceof CrafterBlock) return out.v;
		if (b instanceof net.minecraft.world.level.block.piston.PistonBaseBlock) return piston.v;
		return b instanceof DiodeBlock && gates.v;
	}

	@Override
	public void tick() {
		var mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null || ++ticks % 4 != 0) return;
		int r = range.i();
		List<Mark> found = new ArrayList<>();
		for (BlockPos p : BlockPos.betweenClosed(mc.player.blockPosition().offset(-r, -r, -r), mc.player.blockPosition().offset(r, r, r))) {
			BlockState s = mc.level.getBlockState(p);
			if (!s.isAir() && wanted(s) && found.size() < 400) found.add(new Mark(p.immutable(), s));
		}
		marks = found;
	}

	@Override
	protected void onToggle(boolean on) {
		marks = List.of();
	}

	@Override
	public void draw(Air normal, Air glow, float partial) {
		var mc = Minecraft.getInstance();
		if (!on() || mc.level == null || marks.isEmpty() || mc.options.hideGui) return;
		Vec3 cam = mc.gameRenderer.getMainCamera().position();
		int turn = Mth.floor(mc.gameRenderer.getMainCamera().yRot() / 90 + 0.5) & 3;
		for (Mark m : marks) {
			float x = (float) (m.at.getX() + 0.5 - cam.x), y = (float) (m.at.getY() - cam.y), z = (float) (m.at.getZ() + 0.5 - cam.z), d = Mth.sqrt(x * x + y * y + z * z), fade = Mth.clamp((range.f() + 3 - d) / 3, 0, 1);
			if (fade <= 0) continue;
			BlockState s = m.state;
			Block b = s.getBlock();
			if (b instanceof RedStoneWireBlock) {
				int p = s.getValue(RedStoneWireBlock.POWER);
				text(normal, Integer.toString(p), x, y + 0.035f, z, turn, 0.5f, Theme.alpha(Theme.mix(0xFFFF7A6B, 0xFFFFFFFF, p / 15f), fade));
			} else if (b instanceof DiodeBlock) {
				Direction to = s.getValue(HorizontalDirectionalBlock.FACING).getOpposite(); // the state names the side of the input
				arrow(normal, x, y + 0.135f, z, Direction.UP, to, 0.8f, Theme.alpha(arrow.v, fade));
				String t = b instanceof RepeaterBlock ? Integer.toString(s.getValue(RepeaterBlock.DELAY)) : s.getValue(ComparatorBlock.MODE) == ComparatorMode.SUBTRACT ? "-" : "=";
				Direction side = to.getClockWise();
				text(normal, t, x + side.getStepX() * 0.32f, y + 0.14f, z + side.getStepZ() * 0.32f, turn, 0.26f, Theme.alpha(0xFFFFFFFF, fade));
			} else {
				Direction to = s.hasProperty(BlockStateProperties.ORIENTATION) ? s.getValue(BlockStateProperties.ORIENTATION).front() : b instanceof HopperBlock ? s.getValue(HopperBlock.FACING) : s.getValue(DirectionalBlock.FACING);
				int c = Theme.alpha(b instanceof ObserverBlock ? eye.v : arrow.v, fade);
				for (Direction face : Direction.values()) { // on every side the direction runs along
					if (face.getAxis() == to.getAxis()) continue;
					if (x * face.getStepX() + (y + 0.5f) * face.getStepY() + z * face.getStepZ() > -0.5f) continue; // turned away
					arrow(normal, x + face.getStepX() * 0.508f, y + 0.5f + face.getStepY() * 0.508f, z + face.getStepZ() * 0.508f, face, to, 1, c);
				}
			}
		}
	}

	/** Shaft and head in the plane of a face. */
	private void arrow(Air a, float x, float y, float z, Direction face, Direction to, float k, int c) {
		k *= 0.30f * size.f() / 100;
		float fx = to.getStepX() * k, fy = to.getStepY() * k, fz = to.getStepZ() * k;
		float sx = (face.getStepY() * to.getStepZ() - face.getStepZ() * to.getStepY()) * k, sy = (face.getStepZ() * to.getStepX() - face.getStepX() * to.getStepZ()) * k, sz = (face.getStepX() * to.getStepY() - face.getStepY() * to.getStepX()) * k;
		for (int i = 0; i < 2; i++) { // dark edge, then the colour a hair above
			float w = i == 0 ? 0.09f : 0, up = i * 0.003f;
			int col = i == 0 ? Theme.alpha(0xFF101218, (c >>> 24) / 255f * 0.75f) : c;
			float ox = x + face.getStepX() * up, oy = y + face.getStepY() * up, oz = z + face.getStepZ() * up;
			quad(a, ox, oy, oz, fx, fy, fz, sx, sy, sz, -1 - w, -0.16f - w, 0.12f, -0.16f - w, 0.12f, 0.16f + w, -1 - w, 0.16f + w, col);
			quad(a, ox, oy, oz, fx, fy, fz, sx, sy, sz, 0.08f - w, -0.62f - 1.6f * w, 1 + 1.5f * w, 0, 1 + 1.5f * w, 0, 0.08f - w, 0.62f + 1.6f * w, col);
		}
	}

	private static void quad(Air a, float x, float y, float z, float fx, float fy, float fz, float sx, float sy, float sz, float f0, float s0, float f1, float s1, float f2, float s2, float f3, float s3, int c) {
		a.vertex(x + fx * f0 + sx * s0, y + fy * f0 + sy * s0, z + fz * f0 + sz * s0, 0, 0, c, Air.SOLID);
		a.vertex(x + fx * f1 + sx * s1, y + fy * f1 + sy * s1, z + fz * f1 + sz * s1, 0, 0, c, Air.SOLID);
		a.vertex(x + fx * f2 + sx * s2, y + fy * f2 + sy * s2, z + fz * f2 + sz * s2, 0, 0, c, Air.SOLID);
		a.vertex(x + fx * f3 + sx * s3, y + fy * f3 + sy * s3, z + fz * f3 + sz * s3, 0, 0, c, Air.SOLID);
	}

	/** Flat on the ground, turned so it can be read from where you stand. */
	private void text(Air a, String s, float x, float y, float z, int turn, float k, int c) {
		k *= size.f() / 100;
		float w = SdfFont.BOLD.width(s, 1, 0);
		for (int i = 0; i < 2; i++) {
			Matrix4f m = new Matrix4f().translation(x, y + i * 0.004f, z).rotateY((float) Math.PI - turn * Mth.HALF_PI).rotateX(-Mth.HALF_PI).scale(k);
			float at = -w / 2;
			for (int j = 0; j < s.length(); j++) at += a.letter(SdfFont.BOLD, s.charAt(j), at + (i == 0 ? 0.05f : 0), m, 0, i == 0 ? Theme.alpha(0xFF101218, (c >>> 24) / 255f) : c, i == 0 ? 0.6f : 0);
		}
	}
}
