package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.fgf.hud.Vanilla;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Glass panels instead of black boxes. Content and order stay what the server sends. */
@Mixin(PlayerTabOverlay.class)
public abstract class PlayerTabOverlayMixin {
	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V"))
	private void fgf$panel(GuiGraphics g, int x0, int y0, int x1, int y1, int color, Operation<Void> original) {
		if (!Vanilla.playerList.on() || Vanilla.playerList.style.v == 0) original.call(g, x0, y0, x1, y1, color);
		else if (color == Integer.MIN_VALUE) Vanilla.panel(Vanilla.playerList, g, x0 - 3, y0 - 1, x1 + 3, y1 + 1);
	}

	@Inject(method = "renderPingIcon", at = @At("HEAD"), cancellable = true)
	private void fgf$ping(GuiGraphics g, int width, int x, int y, PlayerInfo info, CallbackInfo ci) {
		if (!Vanilla.playerList.on() || !Vanilla.playerList.option.v) return;
		Vanilla.ping(g, x + width - 1, y, info.getLatency());
		ci.cancel();
	}

	@com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "getNameForDisplay", at = @At("RETURN"))
	private Component fgf$badge(Component name, PlayerInfo info) {
		return dev.fgf.social.Badge.mark(info.getProfile().id(), name, false);
	}

	@Shadow
	private Component header;
	@Shadow
	private Component footer;

	@WrapMethod(method = "render")
	private void fgf$list(GuiGraphics g, int width, net.minecraft.world.scores.Scoreboard board, net.minecraft.world.scores.Objective o, Operation<Void> original) {
		var m = Vanilla.playerList;
		if (!m.on()) {
			original.call(g, width, board, o);
			return;
		}
		if (m.style.v == 3) return;
		Vanilla.listDrawn = System.nanoTime();
		Component top = header, bottom = footer;
		if (!m.header.v) header = footer = null;
		m.reveal.begin(g, !m.open && m.close.v == 1 ? 5 : m.way.v, width * (0.5f + m.moveX.f() / 100), 10 + g.guiHeight() * m.moveY.f() / 100, m.size.f());
		g.pose().translate(-width / 2f, -10);
		original.call(g, width, board, o);
		m.reveal.end(g);
		header = top;
		footer = bottom;
	}

	@com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "getPlayerInfos", at = @At("RETURN"))
	private java.util.List<PlayerInfo> fgf$order(java.util.List<PlayerInfo> all) {
		var me = net.minecraft.client.Minecraft.getInstance().player;
		if (me == null) return all;
		// a server that sorts (own order or teams) keeps its order; without that the Atomic ranks lead
		boolean free = all.stream().allMatch(i -> i.getTabListOrder() == 0 && i.getTeam() == null);
		boolean first = Vanilla.playerList.on() && Vanilla.playerList.first.v;
		if (!free && !first) return all;
		var out = new java.util.ArrayList<>(all);
		java.util.Comparator<PlayerInfo> order = java.util.Comparator.comparing(i -> !first || !i.getProfile().id().equals(me.getUUID()));
		if (free) order = java.util.Comparator.<PlayerInfo>comparingInt(i -> -dev.fgf.social.Badge.rank(i.getProfile().id()))
				.thenComparing(order).thenComparing(i -> !i.getProfile().id().equals(me.getUUID()) && !dev.fgf.social.Relay.USERS.containsKey(i.getProfile().id()));
		out.sort(order);
		return out;
	}

	@ModifyConstant(method = "render", constant = @Constant(intValue = 20))
	private int fgf$rows(int vanilla) {
		return Vanilla.playerList.on() ? Vanilla.playerList.rows.i() : vanilla;
	}
}
