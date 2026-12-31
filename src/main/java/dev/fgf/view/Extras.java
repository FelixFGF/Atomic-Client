package dev.fgf.view;

import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Modules;
import dev.fgf.core.Setting;
import dev.fgf.ui.Draw;
import dev.fgf.ui.Theme;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;

/** Small looks of the vanilla game. All of them change only what you see or hear yourself. */
public final class Extras {
	public static Time time;
	public static Less less;
	public static Particles particles;
	public static Totem totem;
	public static Outline outline;
	public static Buttons buttons;
	/** True while the real time of the world is needed. */
	public static boolean real;
	private static final Draw DRAW = new Draw();

	private Extras() {
	}

	public static void register() {
		time = Modules.add(new Time());
		less = Modules.add(new Less());
		particles = Modules.add(new Particles());
		totem = Modules.add(new Totem());
		Modules.add(new Names());
		Modules.add(new Calm());
		Modules.add(new Midnight());
		dev.fgf.render.Fireworks.init();
		Modules.add(new Borderless());
		Modules.add(new Arrival());
		Fires.register();
		outline = Modules.add(new Outline());
		buttons = Modules.add(new Buttons());
		Modules.add(new HitSound());
		Modules.add(new ClearWater());
		Modules.add(new CleanF3());
		Modules.add(new EffectParticles());
		Modules.add(new Builder());
	}

	/** Time of day only on this screen. */
	public static final class Time extends Module {
		final Setting.Choice kind = choice("kind", "Time", 6, "Morning", "Noon", "Evening", "Midnight", "Own", "Fast", "Like my clock");
		final Setting.Num own = num("own", "Own time", 13000, 0, 23900, 100, ""), days = num("days", "Seconds per day", 60, 10, 600, 10, " s");

		Time() {
			super("time_changer", "Time changer", Category.SKY, Cost.NONE, Risk.INFO, false, "Shows another time of day. Only the picture changes. The HUD keeps the real time of the world.");
			group("Picture");
		}

		public long shown(long world) {
			long t = switch (kind.v) {
				case 0 -> 0;
				case 1 -> 6000;
				case 2 -> 12600;
				case 3 -> 18000;
				case 4 -> own.i();
				case 6 -> DayClock.ticks(java.time.LocalTime.now()); // the time zone of this PC
				default -> (long) (System.nanoTime() / 1e9 / days.v * 24000) % 24000;
			};
			return world - Math.floorMod(world, 24000L) + t;
		}
	}

	public static long worldTime(ClientLevel level) {
		real = true;
		long t = level.getDayTime();
		real = false;
		return t;
	}

	/** Things that cover the view. */
	public static final class Less extends Module {
		public final Setting.Num fire = num("fire", "Fire on the screen", 40, 0, 100, 5, "%"), flames = num("flames", "Flames on players and mobs", 45, 20, 100, 5, "%"), blocks = num("blocks", "Flames on blocks", 45, 20, 100, 5, "%"), bossSize = num("boss_size", "Boss bar size", 100, 50, 150, 5, "%");
		public final Setting.Bool boss = bool("boss", "Show boss bars", true);
		public final Setting.Num shield = num("shield", "Lower the shield", 35, 0, 80, 5, "%");

		Less() {
			super("less", "Low fire and shield", Category.HUD, Cost.NONE, Risk.INFO, true, "Lowers the flames on your screen, on players and mobs and on burning blocks. Resizes or hides boss bars.");
			group("Clear view");
		}

		@Override
		public void tick() {
			Fires.height(blocks.f() / 100);
		}

		@Override
		protected void onToggle(boolean on) {
			if (!on) Fires.height(1);
		}
	}

	/** The totem that flies over the screen when it saves you. */
	public static final class Totem extends Module {
		public final Setting.Num size = num("size", "Size", 40, 0, 150, 5, "%"), x = num("x", "To the side", 0, -100, 100, 5, "%"), y = num("y", "Up and down", 0, -100, 100, 5, "%");

		Totem() {
			super("totem_pop", "Totem animation", Category.HANDS, Cost.NONE, Risk.SAFE, true, "Size and place of the totem that flies over your screen when it saves you. 0 % hides it.");
		}
	}

	/** Kinds of particles that are left out. */
	public static final class Particles extends Module {
		private final Setting.Bool fire = bool("fire", "Hide fire and lava sparks", true), smoke = bool("smoke", "Hide smoke", true), boom = bool("explosion", "Hide explosions and end crystals", true),
				totem = bool("totem", "Hide totem", true), blocks = bool("blocks", "Hide block breaking and footsteps", true), potion = bool("potion", "Hide potion swirls", false), crit = bool("crit", "Hide critical hits", false), dust = bool("dust", "Hide falling leaves and dust", false);

		Particles() {
			super("particles", "Particle changer", Category.HUD, Cost.NONE, Risk.SAFE, true, "Leaves out particles that cover the view. Fire, smoke, explosions, totems and broken blocks are off from the start. Saves FPS in big fights.");
			group("Clear view");
		}

		/** The game adds rubble and smoke of an explosion by itself. */
		public boolean rubble() {
			return on() && boom.v;
		}

		/** Pieces that fly off while a block is mined or breaks. */
		public boolean broken() {
			return on() && blocks.v;
		}

		/** What shows that a hit landed and whether it was a critical one. */
		public static boolean hit(ParticleType<?> t) {
			return t == ParticleTypes.CRIT || t == ParticleTypes.ENCHANTED_HIT || t == ParticleTypes.SWEEP_ATTACK || t == ParticleTypes.DAMAGE_INDICATOR;
		}

		public boolean hides(ParticleType<?> t) {
			if (!on()) return false;
			if (t == ParticleTypes.BLOCK || t == ParticleTypes.BLOCK_CRUMBLE) return blocks.v;
			if (t == ParticleTypes.FLAME || t == ParticleTypes.SMALL_FLAME || t == ParticleTypes.SOUL_FIRE_FLAME || t == ParticleTypes.LAVA) return fire.v;
			if (t == ParticleTypes.SMOKE || t == ParticleTypes.LARGE_SMOKE || t == ParticleTypes.WHITE_SMOKE) return smoke.v;
			if (t == ParticleTypes.EXPLOSION || t == ParticleTypes.EXPLOSION_EMITTER) return boom.v;
			if (t == ParticleTypes.TOTEM_OF_UNDYING) return totem.v;
			if (t == ParticleTypes.EFFECT || t == ParticleTypes.INSTANT_EFFECT || t == ParticleTypes.ENTITY_EFFECT) return potion.v;
			if (hit(t)) return crit.v;
			return dust.v && (t == ParticleTypes.CHERRY_LEAVES || t == ParticleTypes.PALE_OAK_LEAVES || t == ParticleTypes.TINTED_LEAVES || t == ParticleTypes.FALLING_DUST || t == ParticleTypes.WHITE_ASH || t == ParticleTypes.ASH);
		}
	}

	public static final class Outline extends Module {
		public final Setting.Color color = color("color", "Colour", 0xC8FFFFFF);
		public final Setting.Num width = num("width", "Line width", 2.5, 1, 8, 0.5, " px");
		public final Setting.Bool beat = bool("beat", "Wider on the beat", false);

		Outline() {
			super("outline", "Block overlay", Category.HUD, Cost.NONE, Risk.SAFE, true, "Colour and width of the frame around the block you look at.");
			group("Vanilla");
		}
	}

	/** Flat buttons and sliders on vanilla screens. */
	public static final class Buttons extends Module {
		Buttons() {
			super("flat_buttons", "Flat buttons", Category.GENERAL, Cost.NONE, Risk.SAFE, true, "Draws the buttons and sliders of vanilla screens in the Atomic look.");
			group("Interface");
		}

		/** One step of a hover that glides: from this value towards 0 or 1. */
		public static float ease(float now, boolean hot) {
			if (!dev.fgf.ui.Anim.enabled) return hot ? 1 : 0;
			float step = Minecraft.getInstance().getDeltaTracker().getRealtimeDeltaTicks() / 20f / 0.13f;
			return Math.clamp(now + (hot ? step : -step), 0, 1);
		}

		public void button(GuiGraphics g, int x, int y, int w, int h, boolean active, float hot, float alpha) {
			DRAW.begin(g);
			DRAW.alpha = alpha;
			DRAW.rect(x, y, w, h, 3, active ? Theme.mix(Theme.glass(0xD0), Theme.accent, hot) : Theme.glass(0x70));
			DRAW.ring(x, y, w, h, 3, 0.6f, Theme.mix(Theme.wash(0x2A), Theme.wash(0x60), hot));
			DRAW.alpha = 1;
			DRAW.flush();
		}

		public void slider(GuiGraphics g, int x, int y, int w, int h, double value, boolean active, float hot, float alpha) {
			DRAW.begin(g);
			DRAW.alpha = alpha;
			DRAW.rect(x, y, w, h, 3, Theme.glass(active ? 0xD0 : 0x70));
			float at = (float) (value * (w - 8));
			DRAW.rect(x, y, at + 8, h, 3, Theme.alpha(Theme.accent, 0.4f + 0.2f * hot));
			DRAW.rect(x + at + 2, y + 2, 4, h - 4, 2, Theme.mix(0xFFD3DEE6, 0xFFFFFFFF, hot));
			DRAW.ring(x, y, w, h, 3, 0.6f, Theme.mix(Theme.wash(0x2A), Theme.accent, hot));
			DRAW.alpha = 1;
			DRAW.flush();
		}
	}

	public static final class HitSound extends Module {
		private static HitSound self;

		private static SoundEvent own(String name) {
			return SoundEvent.createVariableRangeEvent(dev.fgf.FgfClient.id("hit." + name));
		}

		private static final SoundEvent[] SOUNDS = {SoundEvents.NOTE_BLOCK_BELL.value(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundEvents.SNOW_HIT, SoundEvents.EXPERIENCE_ORB_PICKUP,
				own("pop"), own("bubble"), own("drop"), own("tok")};
		/** Null: the crit sounds like the hit. */
		private static final SoundEvent[] CRITS = {null, own("crit_spark"), own("crit_punch"), own("crit_shatter"), SoundEvents.ANVIL_LAND, SoundEvents.FIREWORK_ROCKET_BLAST};
		private final Setting.Choice sound = choice("sound", "Sound", 0, "Bell", "Chime", "Pling", "Snow", "Experience", "Pop", "Bubble", "Drop", "Wood tap");
		private final Setting.Choice crit = choice("crit", "Critical hit", 1, "Like a hit", "Bright spark", "Heavy punch", "Breaking glass", "Anvil", "Firework");
		private final Setting.Num volume = num("volume", "Volume", 50, 5, 100, 5, "%"), pitch = num("pitch", "Pitch", 1.2, 0.5, 2, 0.1, "x");
		private final Setting.Choice on = choice("plays", "Plays for", 0, "Weapon and bow hits", "Only bow hits", "Only weapon hits", "Also the bare hand");
		private final Setting.Bool alone = bool("replace", "Silence the game's own hit sound", true);
		private long hit = -1;
		private int heard = -1, heardCrit = -1;

		HitSound() {
			super("hit_sound", "Hit sound", Category.COSMETICS, Cost.NONE, Risk.SAFE, false, "Plays your own sound when you hit something, instead of the game's.");
			group("Effects");
			self = this;
			AttackEntityCallback.EVENT.register((player, level, hand, entity, result) -> {
				if (player == Minecraft.getInstance().player && on.v != 1 && (on.v == 3 || player.getItemInHand(hand).has(net.minecraft.core.component.DataComponents.WEAPON))) play(critical(player, entity));
				return InteractionResult.PASS;
			});
		}

		/** The rules of the game for a critical hit, the same ones it checks itself. */
		private static boolean critical(net.minecraft.world.entity.player.Player p, net.minecraft.world.entity.Entity target) {
			return target instanceof net.minecraft.world.entity.LivingEntity && p.getAttackStrengthScale(0.5f) > 0.9f && p.fallDistance > 0 && !p.onGround() && !p.onClimbable() && !p.isInWater()
					&& !p.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS) && !p.isPassenger() && !p.isSprinting();
		}

		/** An arrow, bolt or thrown trident of the player hit something, as the server reports it. */
		public static void arrow() {
			if (self != null && self.on.v != 2) self.play(false);
		}

		/** True for a hit sound of the game that ours stands in for: the own one, just after the own hit. */
		public static boolean replaces(net.minecraft.resources.Identifier sound, double x, double y, double z) {
			var p = Minecraft.getInstance().player;
			if (self == null || p == null || !self.on() || !self.alone.v || self.hit < 0 || System.nanoTime() - self.hit > 800_000_000L) return false;
			String path = sound.getPath();
			return (path.startsWith("entity.player.attack.") || path.equals("entity.arrow.hit_player")) && p.distanceToSqr(x, y, z) < 36;
		}

		private void play(boolean critical) {
			if (!on()) return;
			hit = System.nanoTime();
			hear(critical && CRITS[crit.v] != null ? CRITS[crit.v] : SOUNDS[sound.v]);
		}

		private void hear(SoundEvent s) {
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch.f(), volume.f() / 100));
		}

		/** A picked sound is heard at once, while the settings are open. */
		@Override
		public void tick() {
			var screen = Minecraft.getInstance().screen;
			boolean choosing = screen instanceof dev.fgf.ui.FgfScreen;
			if (choosing && heard >= 0 && sound.v != heard) hear(SOUNDS[sound.v]);
			if (choosing && heardCrit >= 0 && crit.v != heardCrit) hear(CRITS[crit.v] != null ? CRITS[crit.v] : SOUNDS[sound.v]);
			heard = sound.v;
			heardCrit = crit.v;
		}
	}

}
