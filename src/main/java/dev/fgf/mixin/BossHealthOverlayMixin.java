package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.fgf.view.Extras;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.BossHealthOverlay;
import org.spongepowered.asm.mixin.Mixin;

/** Size and visibility of boss bars. */
@Mixin(BossHealthOverlay.class)
public abstract class BossHealthOverlayMixin {
	@WrapMethod(method = "render")
	private void fgf$bars(GuiGraphics g, Operation<Void> original) {
		var m = Extras.less;
		if (!m.on()) {
			original.call(g);
			return;
		}
		if (!m.boss.v) return;
		float s = m.bossSize.f() / 100;
		g.pose().pushMatrix();
		g.pose().translate(g.guiWidth() / 2f * (1 - s), 0);
		g.pose().scale(s, s);
		original.call(g);
		g.pose().popMatrix();
	}
}
