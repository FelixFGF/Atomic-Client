package dev.fgf.agent;

import dev.fgf.audio.Speech;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Permission;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import dev.fgf.ui.Anim;
import dev.fgf.ui.Draw;
import dev.fgf.ui.Icons;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/** "Hey Atomic": waits for the name, takes the next sentence, does it or asks the AI service, and answers aloud. Everything heard without the name is dropped at once. */
public final class Ear extends Module {
	public static Ear module;
	private static final long SECOND = 1_000_000_000L;
	private final Setting.Bool aloud = bool("aloud", "Answer aloud", true), talk = bool("talk", "Keep listening after an answer", true);
	private final Setting.Num window = num("window", "Time for your sentence", 7, 3, 15, 1, " s"), sure = num("sure", "How clearly the name must be said", 35, 10, 80, 5, "%"), volume = num("volume", "Voice volume", 80, 0, 100, 5, "%"), speed = num("speed", "Voice speed", 1, -5, 8, 1, "");
	private volatile boolean running, speaking;
	private volatile int turn;
	private long openUntil, textUntil;
	private boolean waits;
	private String text = "";
	private float shown;
	/** Why the microphone does not work, null when it does. */
	static volatile String problem;
	/** Language Windows understands here. */
	static volatile boolean german;

	public Ear() {
		super("hey_atomic", "Hey Atomic", Category.AI, Cost.LOW, Risk.SAFE, true, "Say Hey Atomic, wait for the tone, then say what you want. Windows understands the words on this PC, no sound leaves it. Needs the permission for the microphone.");
		module = this;
	}

	static boolean possible() {
		return com.sun.jna.Platform.isWindows();
	}

	static boolean listening() {
		return module.running;
	}

	@Override
	public void tick() {
		boolean want = on() && Permission.MIC.granted() && possible();
		if (want && !running && problem == null) start();
		if (!want) {
			problem = null; // switching off and on tries again
			if (running) turn++;
			running = false;
		}
	}

	private void start() {
		running = true;
		int mine = ++turn;
		Thread t = new Thread(() -> {
			try {
				Speech.listen(null, language -> {
					german = (language & 0x3FF) == 7;
					return Commands.phrases(german);
				}, () -> mine == turn && running, h -> Minecraft.getInstance().execute(() -> heard(h)));
			} catch (Throwable e) {
				dev.fgf.FgfClient.LOG.warn("Microphone or speech recognition not available", e);
				problem = "Windows did not give access to a microphone or has no speech recognition for your language.";
			}
			if (mine == turn) running = false;
		}, "Atomic ear");
		t.setDaemon(true);
		t.start();
	}

	/** Same as saying the name, for a key. */
	public void open() {
		if (!running) {
			show(T.t(problem != null ? problem : "Allow the microphone first: settings, AI, Helper."));
			return;
		}
		openUntil = System.nanoTime() + (long) window.v * SECOND;
		show("");
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME, 1.4f));
	}

	void heard(Speech.Heard h) {
		if (speaking) return; // that was our own voice
		if (h.name()) {
			if (h.sure() * 100 >= sure.v) open();
			return;
		}
		if (System.nanoTime() > openUntil || h.words().isBlank() || !h.known() && h.sure() < 0.2f) return;
		openUntil = 0;
		take(h.words(), h.others());
	}

	void take(String words, java.util.List<String> others) {
		show(words);
		String s = Commands.plain(words);
		if (s.equals("stopp") || s.equals("stop") || s.equals("abbrechen") || s.equals("cancel") || s.equals("danke") || s.equals("thank you")) {
			waits = false;
			show("");
			return;
		}
		String done = Commands.run(words);
		if (done == null) { // misheard: does another reading sound like something we know?
			var all = new java.util.ArrayList<>(others);
			all.addFirst(words);
			String better = Commands.guess(all, Commands.phrases(german));
			if (better != null && (done = Commands.run(better)) != null) show(better);
		}
		if (done != null) answer(done);
		else if (Agent.ready()) {
			if (Agent.busy || Agent.ask != null) answer(T.t("I am still working on the last question"));
			else {
				waits = true;
				Agent.say(words, others.isEmpty() ? words : words + "\n(Spoken. The speech recognizer was not sure, it could also be: " + String.join(" / ", others) + ")");
			}
		} else answer(T.t("I did not understand that. For free questions connect an AI service under AI, Helper."));
	}

	/** The running question was spoken. */
	static boolean asked() {
		return module != null && module.waits;
	}

	/** A finished answer or a question that needs a click. */
	static void reply(String s) {
		if (module == null || !module.waits) return;
		module.waits = false;
		module.answer(s);
	}

	private void answer(String s) {
		if (s.isBlank()) return;
		show(s);
		if (!aloud.v || !possible()) {
			follow();
			return;
		}
		speaking = true;
		int mine = turn;
		boolean de = T.german();
		String said = s.length() > 600 ? s.substring(0, 600) : s;
		Thread t = new Thread(() -> {
			try {
				Speech.say(said.replaceAll("[*_`#]", ""), de, (int) volume.v, (int) speed.v, null, () -> mine == turn && on());
			} catch (Throwable e) {
				dev.fgf.FgfClient.LOG.warn("Windows voice not available", e);
			}
			Minecraft.getInstance().execute(() -> {
				speaking = false;
				follow();
			});
		}, "Atomic voice");
		t.setDaemon(true);
		t.start();
	}

	private void follow() {
		textUntil = System.nanoTime() + 5 * SECOND;
		if (talk.v && running) openUntil = System.nanoTime() + (long) window.v * SECOND;
	}

	private void show(String s) {
		text = s;
		textUntil = System.nanoTime() + 9 * SECOND;
	}

	/** Pill at the lower edge while it listens to a sentence or answers. */
	public static void draw(Draw d, float vw, float vh, float dt) {
		Ear e = module;
		if (e == null || !e.on()) return;
		long now = System.nanoTime();
		boolean open = now < e.openUntil && e.running, busy = e.waits, want = open || busy || e.speaking || now < e.textUntil && !e.text.isEmpty();
		e.shown = Anim.enabled ? e.shown + ((want ? 1 : 0) - e.shown) * Math.min(1, dt * 12) : want ? 1 : 0;
		if (e.shown < 0.02f) return;
		String s = e.text.isEmpty() ? T.t("I am listening") : e.text;
		s = d.fit(SdfFont.TEXT, s, 10.5f, vw * 0.5f);
		float w = d.width(SdfFont.TEXT, s, 10.5f) + 52, x = (vw - w) / 2, y = vh - 96 + 14 * (1 - e.shown), all = d.alpha, time = (now / 1_000_000 % 1_000_000) / 1000f;
		d.alpha = all * e.shown;
		d.glass(x, y, w, 28, 14, Theme.glass(0xC8));
		for (int i = 0; i < 4; i++) {
			float h = 4 + (open || busy || e.speaking ? 10 * Math.abs(Mth.sin(time * (busy ? 3 : 6) + i * 0.9f)) : 0);
			d.rect(x + 14 + i * 5, y + 14 - h / 2, 2.6f, h, 1.3f, Theme.accent);
		}
		d.text(SdfFont.TEXT, s, x + 40, y + 9, 10.5f, Theme.TEXT);
		d.alpha = all;
	}
}
