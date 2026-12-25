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

/** Flying arrows as own 3D models. Only the picture on this PC: hit box, damage and what others see stay the same. */
public final class Arrows extends Module {
	private static final String[] FILES = {"arrow_atom", "arrow_crystal", "arrow_rocket", "arrow_bolt", "arrow_sword", "arrow_candy"};
	public static Arrows module;
	private final Setting.Choice model = choice("model", "Model", 0, "Atom", "Crystal", "Rocket", "Lightning bolt", "Flying sword", "Candy cane");
	private final Setting.Num size = num("size", "Size", 100, 50, 300, 10, "%"), spin = num("spin", "Spins", 360, -1440, 1440, 60, "\u00b0/s");
	private final Setting.Bool mine = bool("mine", "Only my own arrows", false);
	/** The render states of arrows this player shot; the states are reused, so it is set anew for every frame. */
	private final java.util.Map<ArrowRenderState, Boolean> own = new java.util.WeakHashMap<>();

	private Arrows() {
		super("arrow_models", "Arrow models", Category.COSMETICS, Cost.LOW, Risk.SAFE, false,
				"Flying arrows look like a model of your choice. Only you see it, the arrow itself stays the same.");
		group("Outfit");
	}

	public static void register() {
		module = Modules.add(new Arrows());
	}

	public void seen(ArrowRenderState state, net.minecraft.world.entity.Entity owner) {
		if (on()) own.put(state, owner == Minecraft.getInstance().player);
	}

	/** True if the model was drawn and the plain arrow is left out. */
	public boolean draw(ArrowRenderState s, PoseStack pose, SubmitNodeCollector out) {
		if (!on() || mine.v && !own.getOrDefault(s, false)) return false;
		pose.pushPose();
		// the same turns as the game's arrow, which then points along +x; the models point along -z
		pose.mulPose(Axis.YP.rotationDegrees(s.yRot - 90));
		pose.mulPose(Axis.ZP.rotationDegrees(s.xRot));
		pose.mulPose(Axis.YP.rotationDegrees(-90));
		float k = size.f() / 100;
		pose.scale(k, k, k);
		float turn = (System.currentTimeMillis() % 3_600_000L) / 1000f * spin.f();
		Model3d.get(FILES[model.v]).submit(pose, out, s.lightCoords, 0, (part, p) -> {
			if (part.equals("spin")) p.mulPose(Axis.ZP.rotationDegrees(turn));
		});
		pose.popPose();
		return true;
	}
}
