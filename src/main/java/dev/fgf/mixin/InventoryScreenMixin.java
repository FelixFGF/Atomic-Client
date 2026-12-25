package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The figure in the inventory keeps no name, also when the world shows the own one. */
@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin {
	@ModifyReturnValue(method = "extractRenderState", at = @At("RETURN"))
	private static EntityRenderState fgf$plain(EntityRenderState s) {
		s.nameTag = null;
		return s;
	}
}
