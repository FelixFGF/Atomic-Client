package dev.fgf.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.fgf.view.Extras;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ExplosionParticleInfo;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The clock of the world counts on with its real time. */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
	@WrapMethod(method = "tickTime")
	private void fgf$real(Operation<Void> original) {
		Extras.real = true;
		original.call();
		Extras.real = false;
	}

	/** Hits stay readable, also with the particles of the game on "Minimal". */
	@org.spongepowered.asm.mixin.injection.ModifyVariable(method = "doAddParticle", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private boolean fgf$hits(boolean always, net.minecraft.core.particles.ParticleOptions kind) {
		return always || Extras.Particles.hit(kind.getType());
	}

	/** Rubble and smoke around an explosion, only if the player wants to see it. */
	@WrapMethod(method = "trackExplosionEffects")
	private void fgf$rubble(Vec3 at, float radius, int blocks, WeightedList<ExplosionParticleInfo> kinds, Operation<Void> original) {
		if (!Extras.particles.rubble()) original.call(at, radius, blocks, kinds);
	}

	@org.spongepowered.asm.mixin.injection.Inject(method = {"addDestroyBlockEffect", "addBreakingBlockEffect"}, at = @At("HEAD"), cancellable = true)
	private void fgf$pieces(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		if (Extras.particles.broken()) ci.cancel();
	}
}
