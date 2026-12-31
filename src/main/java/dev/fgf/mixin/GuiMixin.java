package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.fgf.hud.Vanilla;
import dev.fgf.view.HudScale;
import dev.fgf.view.View;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Scoreboard panel, and the HUD keeps its own scale while a screen uses another one. */
@Mixin(Gui.class)
public abstract class GuiMixin {
	@WrapOperation(method = "displayScoreboardSidebar", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V", ordinal = 0))
	private void fgf$title(GuiGraphics g, int x0, int y0, int x1, int y1, int color, Operation<Void> original) {
		if (!Vanilla.scoreboard.on() || Vanilla.scoreboard.style.v == 0) original.call(g, x0, y0, x1, y1, color);
	}

	@WrapOperation(method = "displayScoreboardSidebar", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V", ordinal = 1))
	private void fgf$body(GuiGraphics g, int x0, int y0, int x1, int y1, int color, Operation<Void> original) {
		if (!Vanilla.scoreboard.on() || Vanilla.scoreboard.style.v == 0) original.call(g, x0, y0, x1, y1, color);
		else Vanilla.panel(Vanilla.scoreboard, g, x0 - 2, y0 - 11, x1, y1 + 2);
	}

	@WrapOperation(method = "displayScoreboardSidebar", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V", ordinal = 2))
	private void fgf$score(GuiGraphics g, Font font, Component text, int x, int y, int color, boolean shadow, Operation<Void> original) {
		if (!Vanilla.scoreboard.on() || !Vanilla.scoreboard.option.v) original.call(g, font, text, x, y, color, shadow);
	}

	@Inject(method = "setTitle", at = @At("HEAD"), require = 1)
	private void fgf$title(Component title, CallbackInfo ci) {
		if (title != null) dev.fgf.media.ClipEvents.text(title.getString());
	}

	@Inject(method = "setSubtitle", at = @At("HEAD"), require = 1)
	private void fgf$subtitle(Component title, CallbackInfo ci) {
		if (title != null) dev.fgf.media.ClipEvents.text(title.getString());
	}

	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void fgf$scale(GuiGraphics g, DeltaTracker delta, CallbackInfo ci) {
		if (dev.fgf.look.Crown.active()) {
			dev.fgf.media.Clips.mark(g);
			ci.cancel();
			return;
		}
		if (dev.fgf.look.Finale.active()) {
			dev.fgf.look.Finale.captions(g);
			dev.fgf.media.Clips.mark(g);
			ci.cancel(); // no interface over the cutscene
			return;
		}
		float f = View.hudFactor();
		if (f == 1) return;
		g.pose().pushMatrix();
		g.pose().scale(f, f);
		HudScale.factor = f;
	}

	@Inject(method = "render", at = @At("RETURN"))
	private void fgf$unscale(GuiGraphics g, DeltaTracker delta, CallbackInfo ci) {
		boolean scaled = HudScale.factor != 1;
		if (!scaled) dev.fgf.media.Clips.mark(g);
		if (!scaled) return;
		HudScale.factor = 1;
		g.pose().popMatrix();
		dev.fgf.media.Clips.mark(g);
	}

	/** Size, side and hiding of the sidebar. */
	@WrapMethod(method = "displayScoreboardSidebar")
	private void fgf$sidebar(GuiGraphics g, net.minecraft.world.scores.Objective o, Operation<Void> original) {
		var m = Vanilla.scoreboard;
		if (!m.on()) {
			original.call(g, o);
			return;
		}
		if (m.style.v == 3) return;
		float k = m.size.f(), w = g.guiWidth();
		m.reveal.step(true, m.way.v == 7 ? 0 : m.time.i());
		m.reveal.begin(g, m.way.v == 0 ? m.side.v == 1 ? 3 : 4 : m.way.v, w * m.moveX.f() / 100, g.guiHeight() * m.moveY.f() / 100, 1);
		if (m.side.v == 1) {
			// vanilla always draws at the right edge, so the panel moves over by its own width
			g.pose().translate(-w + 6 + fgf$width(o), 0);
		}
		float ax = m.side.v == 1 ? w - fgf$width(o) - 3 : w;
		g.pose().translate(ax * (1 - k), g.guiHeight() / 2f * (1 - k));
		g.pose().scale(k, k);
		original.call(g, o);
		m.reveal.end(g);
	}

	@com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "renderTabList", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;isDown()Z"))
	private boolean fgf$tab(boolean down) {
		return Vanilla.tab(down);
	}

	@Unique
	private static float fgf$width(net.minecraft.world.scores.Objective o) {
		var font = net.minecraft.client.Minecraft.getInstance().font;
		int w = font.width(o.getDisplayName());
		for (var e : o.getScoreboard().listPlayerScores(o)) {
			var team = o.getScoreboard().getPlayersTeam(e.owner());
			w = Math.max(w, font.width(net.minecraft.world.scores.PlayerTeam.formatNameForTeam(team, e.ownerName())) + font.width(": ") + font.width(Integer.toString(e.value())));
		}
		return w;
	}
}
