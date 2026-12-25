package dev.fgf.mixin;

import net.minecraft.client.particle.SingleQuadParticle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(SingleQuadParticle.class)
public interface ParticleAlphaInvoker {
	@Invoker("setAlpha")
	void fgf$alpha(float alpha);
}
