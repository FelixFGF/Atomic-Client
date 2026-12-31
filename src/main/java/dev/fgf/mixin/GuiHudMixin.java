package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.fgf.hud.Places;
import dev.fgf.hud.Vanilla;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Heart and hunger styles, the soft move of hearts, and the offhand slot of the classic hotbar on its own. */
@Mixin(Gui.class)
public abstract class GuiHudMixin {
	private static final String BLIT = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V";

	@Inject(method = "renderHearts", at = @At("HEAD"), require = 1)
	private void fgf$hearts(GuiGraphics g, Player p, int x, int y, int lineHeight, int regen, float max, int health, int shown, int absorption, boolean blinking, CallbackInfo ci) {
		Places.heartsBegin(p, x, y, lineHeight);
	}

	@WrapOperation(method = "renderHeart", at = @At(value = "INVOKE", target = BLIT), require = 1)
	private void fgf$heart(GuiGraphics g, RenderPipeline pipe, Identifier sprite, int x, int y, int w, int h, Operation<Void> original) {
		if (!Places.heart(g, pipe, sprite, x, y)) original.call(g, pipe, sprite, x, y, w, h);
	}

	@WrapOperation(method = "renderFood", at = @At(value = "INVOKE", target = BLIT), require = 1)
	private void fgf$food(GuiGraphics g, RenderPipeline pipe, Identifier sprite, int x, int y, int w, int h, Operation<Void> original) {
		if (!Places.food(g, sprite, x, y)) original.call(g, pipe, sprite, x, y, w, h);
	}

	/** The slot of the other hand, its frame: moved and sized on its own. */
	@WrapOperation(method = "renderItemHotbar", at = @At(value = "INVOKE", target = BLIT), require = 1)
	private void fgf$offhandFrame(GuiGraphics g, RenderPipeline pipe, Identifier sprite, int x, int y, int w, int h, Operation<Void> original) {
		String s = sprite.getPath();
		boolean off = s.startsWith("hud/hotbar_offhand");
		if (off) Vanilla.offhandBegin(g);
		original.call(g, pipe, sprite, x, y, w, h);
		if (off) g.pose().popMatrix();
	}

	@WrapOperation(method = "renderItemHotbar", at = {@At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;renderSlot(Lnet/minecraft/client/gui/GuiGraphics;IILnet/minecraft/client/DeltaTracker;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;I)V", ordinal = 1),
			@At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;renderSlot(Lnet/minecraft/client/gui/GuiGraphics;IILnet/minecraft/client/DeltaTracker;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;I)V", ordinal = 2)}, require = 1)
	private void fgf$offhandItem(Gui self, GuiGraphics g, int x, int y, DeltaTracker delta, Player p, ItemStack s, int seed, Operation<Void> original) {
		Vanilla.offhandBegin(g);
		original.call(self, g, x, y, delta, p, s, seed);
		g.pose().popMatrix();
	}
}
