package dev.fgf.view;

import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.mixin.ParticleAlphaInvoker;
import dev.fgf.ui.Draw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;

/** The swirls of potion effects: hidden, fewer, smaller, fainter or in an own colour. */
public final class EffectParticles extends Module {
	public static EffectParticles module;
	private final Setting.Choice show = choice("show", "Show", 0, "All", "Not around me", "None");
	private final Setting.Num size = num("size", "Size", 100, 20, 200, 5, "%"), opacity = num("opacity", "Opacity", 100, 10, 100, 5, "%"), amount = num("amount", "Amount", 100, 10, 100, 5, "%");
	private final Setting.Choice colour = choice("colour_mode", "Colour from", 0, "The effect", "My choice");
	private final Setting.Color own = color("own_colour", "Own colour", 0xFF6FDDFF);

	EffectParticles() {
		super("effect_particles", "Effect particles", Category.HUD, Cost.NONE, Risk.SAFE, false, "Changes the swirls of potion effects: hide them, or set amount, size, opacity and colour.");
		module = this;
		group("Clear view");
	}

	private static boolean effect(ParticleType<?> t) {
		return t == ParticleTypes.EFFECT || t == ParticleTypes.INSTANT_EFFECT || t == ParticleTypes.ENTITY_EFFECT;
	}

	/** True when this particle is not to be made at all. */
	public boolean hides(ParticleType<?> t, double x, double y, double z) {
		if (!effect(t)) return false;
		var p = Minecraft.getInstance().player;
		if (p != null && dev.fgf.cars.Cars.active() && p.getEyePosition().distanceToSqr(x, y, z) < 9) return true; // nothing swirls inside the car
		if (!on()) return false;
		// around the own head they fill the view in first person
		if (show.v == 2 || show.v == 1 && p != null && p.getEyePosition().distanceToSqr(x, y, z) < 4) return true;
		return Math.random() * 100 >= amount.v;
	}

	public void style(ParticleType<?> t, Particle particle) {
		if (!on() || !effect(t) || !(particle instanceof SingleQuadParticle q)) return;
		q.scale(size.f() / 100);
		if (colour.v == 1) q.setColor((own.v >> 16 & 255) / 255f, (own.v >> 8 & 255) / 255f, (own.v & 255) / 255f);
		if (opacity.v < 100) ((ParticleAlphaInvoker) q).fgf$alpha(opacity.f() / 100);
	}

	/** A few swirls in the chosen look, for the settings page. */
	public void preview(Draw d, float x, float y, float w, float h) {
		if (show.v == 2) return;
		int rgb = colour.v == 1 ? own.v & 0xFFFFFF : 0x7CAFC6;
		int argb = (int) (opacity.f() * 2.55f) << 24 | rgb;
		float s = 9 * size.f() / 100;
		for (int i = 0; i < (int) (amount.f() / 100 * 14) + 1; i++) {
			float px = x + 16 + (i * 73 % 100) / 100f * (w - 32 - s), py = y + 16 + (i * 41 % 100) / 100f * (h - 32 - s);
			d.rect(px, py, s, s, s / 2, argb);
		}
	}
}
