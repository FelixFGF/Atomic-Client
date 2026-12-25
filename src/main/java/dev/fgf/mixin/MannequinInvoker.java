package dev.fgf.mixin;

import net.minecraft.world.entity.decoration.Mannequin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The test puppet has no "NPC" line under its name. */
@Mixin(Mannequin.class)
public interface MannequinInvoker {
	@Invoker("setHideDescription")
	void fgf$hideDescription(boolean hide);
}
