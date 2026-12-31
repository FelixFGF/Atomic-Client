package dev.fgf.look;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Modules;
import dev.fgf.core.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.ArrowRenderState;

/** Flying arrows as 3D models, a cosmetic: every Atomic player picks their own and the others see it. Hit box and damage stay the same. */
public final class Arrows extends Module {
	private static final String[] FILES = {"arrow_atom", "arrow_crystal", "arrow_rocket", "arrow_bolt", "arrow_sword", "arrow_candy"};
	public static Arrows module;
	private final Setting.Choice model = choice("model", "Model", 0, "Atom", "Crystal", "Rocket", "Lightning bolt", "Flying sword", "Candy cane");
	private final Setting.Num size = num("size", "Size", 100, 50, 300, 10, "%"), spin = num("spin", "Spins", 360, -1440, 1440, 60, "\u00b0/s");
	/** What the shooter of a render state wears, as {model, size %, turns}; the states are reused, so it is set anew for every frame. */
	private final java.util.Map<ArrowRenderState, Shot> looks = new java.util.WeakHashMap<>();

	private record Shot(int[] look, boolean pixel) {
	}

	private Arrows() {
		super("arrow_models", "Arrow models", Category.COSMETICS, Cost.LOW, Risk.SAFE, false,
				"Your arrows look like a model of your choice, and other Atomic players see it too. The arrow itself stays the same.");
		group("Outfit");
	}

	public static void register() {
		module = Modules.add(new Arrows());
	}

	/** Sent with the outfit. */
	String shared() {
		return on() ? model.v + "," + size.i() + "," + spin.i() : "";
	}

	static int[] read(String s) {
		String[] a = s.split(",");
		if (a.length != 3) return null;
		try {
			return new int[]{Math.clamp(Integer.parseInt(a[0]), 0, FILES.length - 1), Math.clamp(Integer.parseInt(a[1]), 50, 300), Math.clamp(Integer.parseInt(a[2]), -1440, 1440)};
		} catch (NumberFormatException e) {
			return null;
		}
	}

	public void seen(ArrowRenderState state, net.minecraft.world.entity.Entity owner) {
		int[] look = null;
		boolean pixel = Emotes.pixel();
		if (owner != null && owner == Minecraft.getInstance().player) {
			if (on()) look = new int[]{model.v, size.i(), spin.i()};
		} else if (owner != null) {
			Outfit o = Wear.of(owner);
			if (o != null) {
				look = o.arrow;
				pixel = Emotes.pixel(o.pixel);
			}
		}
		if (look == null) looks.remove(state);
		else looks.put(state, new Shot(look, pixel));
	}

	/** True if the model was drawn and the plain arrow is left out. */
	public boolean draw(ArrowRenderState s, PoseStack pose, SubmitNodeCollector out) {
		Shot shot = looks.get(s);
		if (shot == null) return false;
		int[] look = shot.look;
		pose.pushPose();
		// the same turns as the game's arrow, which then points along +x; the models point along -z
		pose.mulPose(Axis.YP.rotationDegrees(s.yRot - 90));
		pose.mulPose(Axis.ZP.rotationDegrees(s.xRot));
		pose.mulPose(Axis.YP.rotationDegrees(-90));
		float k = look[1] / 100f;
		pose.scale(k, k, k);
		float turn = (System.currentTimeMillis() % 3_600_000L) / 1000f * look[2];
		Model3d.get(FILES[look[0]], shot.pixel).submit(pose, out, s.lightCoords, 0, (part, p) -> {
			if (part.equals("spin")) p.mulPose(Axis.ZP.rotationDegrees(turn));
		});
		pose.popPose();
		return true;
	}
}
