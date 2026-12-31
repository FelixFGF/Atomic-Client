package dev.fgf.view;

import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import dev.fgf.render.Fireworks;
import dev.fgf.ui.Anim;
import dev.fgf.ui.Draw;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import net.minecraft.client.Minecraft;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** At midnight between 31 December and 1 January fireworks rise at the horizon, in every world and on every server. Only on this screen. */
public final class Midnight extends Module {
	private static Midnight self;
	private final Setting.Num volume = num("volume", "Volume", 60, 0, 100, 5, "%"), minutes = num("minutes", "Length", 5, 1, 30, 1, " min"), far = num("far", "Distance", 110, 40, 220, 10, " blocks"), amount = num("amount", "Amount", 100, 20, 200, 10, "%"), size = num("size", "Size of the fireworks", 100, 50, 200, 10, "%");
	private final Setting.Choice where = choice("where", "Where", 0, "Where I look", "All around");
	private final Setting.Bool count = bool("count", "Countdown", true), year = bool("year", "The new year as a firework", true);
	/** Start of a try-out, in nanoseconds. */
	private long preview;
	private int struck = -1;
	private boolean played;
	private FireShow show;
	/** The scene runs in an own world: nobody in it can be hurt meanwhile. Read by the server thread. */
	private static volatile boolean safe;

	public Midnight() {
		super("midnight", "New Year fireworks", Category.SKY, Cost.LOW, Risk.SAFE, true, "The live event at New Year: shortly before midnight the scene Crown of Midnight starts by itself, afterwards fireworks rise at the horizon. In your own world nobody can be hurt meanwhile. On servers a step ends the scene.");
		group("Seasons");
		self = this;
		fixed = true; // an event for everybody, not a matter of settings
		net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, source, amount) -> !safe || !(e instanceof net.minecraft.server.level.ServerPlayer) || source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY));
	}

	/** Seconds since midnight of 1 January, negative before it. Large when it is another day. */
	public static double since(LocalDateTime now) {
		LocalDate first = LocalDate.of(now.getMonthValue() == 12 ? now.getYear() + 1 : now.getYear(), 1, 1);
		return -Duration.between(now, first.atStartOfDay()).toMillis() / 1000.0;
	}

	/** The only moment in which the big scene may start. */
	public static boolean time(LocalDateTime now) {
		double t = since(now);
		return t > -dev.fgf.look.Crown.ZERO - 1 && t < 60;
	}

	/** Last guard in front of the scene. */
	public static boolean allowed() {
		return TEST || time(LocalDateTime.now());
	}

	/** Only the automatic tests may run the event on another day. */
	private static final boolean TEST = System.getProperty("fgftest.parts") != null;

	private double clock() {
		if (TEST && preview != 0) {
			double t = (System.nanoTime() - preview) / 1e9 - 10;
			if (t < 45) return t;
			preview = 0;
		}
		return since(LocalDateTime.now());
	}

	private int newYear() {
		return year(LocalDate.now());
	}

	/** The year that is celebrated: in December the coming one, afterwards the running one. */
	public static int year(LocalDate d) {
		return d.getMonthValue() == 12 ? d.getYear() + 1 : d.getYear();
	}

	/** Runs the whole event now, as it will be at New Year. */
	public static void event() {
		show();
		self.preview = System.nanoTime() + (long) ((dev.fgf.look.Crown.ZERO - 10) * 1e9);
	}

	/** Runs the show now, with ten seconds of countdown. */
	public static void show() {
		self.preview = System.nanoTime();
		self.struck = -1;
		self.played = false;
		self.show = null;
	}

	@Override
	public void tick() {
		var mc = Minecraft.getInstance();
		safe = mc.player != null && mc.hasSingleplayerServer() && dev.fgf.look.Crown.active();
		if (mc.player == null || mc.level == null) return;
		double t = clock(), early = t + dev.fgf.look.Crown.ZERO; // the scene needs its time until its own midnight
		if (early < 0 || early > 120) played = false;
		else if (!played && early < 1) {
			played = true;
			if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen) mc.player.closeContainer();
			mc.setScreen(null);
			dev.fgf.look.Emotes.live();
		}
		if (dev.fgf.look.Crown.active()) return; // it has its own countdown and fireworks
		if (t < -11 || t > (preview != 0 ? 45 : minutes.v * 60)) {
			struck = -1;
			show = null;
			return;
		}
		Fireworks.volume = volume.f() / 100;
		var p = mc.player;
		int second = (int) Math.ceil(-t);
		if (t < 0) {
			if (second <= 10 && second != struck) {
				struck = second;
				Fireworks.sound("bell", p.getX(), p.getEyeY(), p.getZ(), second <= 3 ? 0.8f : 0.45f, second <= 3 ? 1.12f : 1);
			}
			return;
		}
		if (show == null) show = new FireShow(p, preview != 0 ? 45 : minutes.v * 60, far.f(), size.f() / 100, amount.f() / 100, where.v == 1, year.v ? newYear() : 0);
		show.run(t, p);
	}

	/** Countdown on the HUD. */
	public static void draw(Draw d, float vw, float vh) {
		Midnight m = self;
		if (m == null || !m.on() || !m.count.v) return;
		double t = m.clock();
		if (t < -600 || t > 6) return;
		if (t < -10) {
			int s = (int) Math.ceil(-t);
			String text = T.t("New Year in") + " " + s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
			float w = d.width(SdfFont.BOLD, text, 10) + 20;
			d.rect((vw - w) / 2, 34, w, 19, 5, Theme.glass(0x9C));
			d.center(SdfFont.BOLD, text, vw / 2, 38.5f, 10, 0xFFFFD27A);
			return;
		}
		float in = (float) (t < 0 ? 1 - (-t - Math.floor(-t)) : t / 6), pop = Anim.enabled ? Anim.outBack(Math.min(1, in * 3.5f)) : 1, before = d.alpha;
		if (t < 0) {
			d.alpha = before * Math.min(1, (1 - in) * 2.5f);
			float size = 62 * (0.6f + 0.4f * pop);
			d.center(SdfFont.WIDE, Integer.toString((int) Math.ceil(-t)), vw / 2, vh * 0.27f - size / 2, size, 0xFFFFE9BE);
		} else {
			d.alpha = before * Math.min(1, (1 - in) * 4);
			float size = 34 * (0.7f + 0.3f * pop);
			d.center(SdfFont.WIDE, T.t("Happy New Year"), vw / 2, vh * (m.year.v ? 0.13f : 0.24f) - size / 2, size, 0xFFFFE9BE);
			if (!m.year.v) d.center(SdfFont.BOLD, Integer.toString(m.newYear()), vw / 2, vh * 0.24f + 26, 18, 0xFFFFFFFF); // else the fireworks write it
		}
		d.alpha = before;
	}
}
