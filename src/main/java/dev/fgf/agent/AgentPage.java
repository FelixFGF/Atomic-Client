package dev.fgf.agent;

import dev.fgf.core.Config;
import dev.fgf.core.Permission;
import dev.fgf.core.T;
import dev.fgf.ui.Page;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Toasts;
import dev.fgf.ui.Ui;
import org.lwjgl.glfw.GLFW;

/** Chat with the helper, and its four settings. */
public final class AgentPage implements Page {
	private final StringBuilder input = new StringBuilder(), key = new StringBuilder();
	private final StringBuilder[] fields = {new StringBuilder(), new StringBuilder(), new StringBuilder()};
	private boolean setup, loaded;
	private float high;
	/** Address of the service. The two last ones are programs on this PC and need no key. */
	private static final String[][] SERVICES = {{"OpenAI", "https://api.openai.com/v1"}, {"Anthropic", "https://api.anthropic.com/v1"}, {"Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai"}, {"Groq", "https://api.groq.com/openai/v1"},
			{"OpenRouter", "https://openrouter.ai/api/v1"}, {"Ollama", "http://localhost:11434/v1"}, {"LM Studio", "http://localhost:1234/v1"}};
	private java.util.List<String> models = java.util.List.of();
	private String state = "";
	private boolean good, wait;

	@Override
	public String title() {
		return "Helper";
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		y += ear(u, x, y, w);
		h -= 34;
		if (Agent.ask == null && !Permission.AI.granted()) {
			u.wrap(SdfFont.TEXT, T.t(Permission.AI.what) + " " + T.t(Permission.AI.where), x, y + 4, 10, w - 20, 15, Theme.MUTED);
			if (u.button("ai-allow", T.t("Allow"), x, y + 50, 110, 26, true)) Permission.AI.set(true);
			return;
		}
		boolean ready = Agent.ready();
		if (Agent.ask == null && (setup || !ready)) {
			settings(u, x, y, w, ready);
			return;
		}
		if (u.button("ai-setup", T.t("Connection"), x + w - 96, y - 3, 90, 20, false)) setup = true;
		if (!Agent.LINES.isEmpty() && u.button("ai-clear", T.t("New chat"), x + w - 186, y - 3, 84, 20, false)) Agent.clear();
		float top = y + 24, foot = Agent.ask == null ? 34 : 84, area = h - 24 - foot, tw = w - 30, off = u.scroll(Ui.id("ai", 0), x, top, w, area, high), ly = top - off;
		if (Agent.LINES.isEmpty()) u.wrap(SdfFont.TEXT, T.t("Write what you want, for example: make the crosshair green, join my server, why did my game crash. Every change waits for your click."), x, top + 4, 10, w - 60, 15, Theme.MUTED);
		u.scissor(x, top, w, area);
		for (var l : Agent.LINES) {
			boolean own = l.who().equals("user");
			if (l.who().equals("note")) {
				ly += u.wrap(SdfFont.TEXT, l.text(), x + 10, ly + 2, 8.8f, tw, 13, Theme.FAINT) + 10;
				continue;
			}
			if (own) u.rect(x, ly, 3, 15, 1.5f, Theme.accent);
			ly += u.wrap(own ? SdfFont.BOLD : SdfFont.TEXT, l.text(), x + 10, ly + 1, 10, tw, 15, Theme.TEXT) + 11;
		}
		if (Agent.busy) {
			for (int i = 0; i < 3; i++) u.circle(x + 14 + i * 9, ly + 8, 2.4f, Theme.alpha(Theme.accent, 0.35f + 0.65f * Math.max(0, (float) Math.sin(u.time * 5 - i * 0.8f))));
			ly += 20;
		}
		u.endScissor();
		float now = ly + off - top;
		if (now > high + 1) u.spring(Ui.id("ai", 0), 0, false).target = Math.max(0, now - area);
		high = now;
		float by = y + h - 28;
		if (Agent.ask != null) {
			var a = Agent.ask;
			u.rect(x, by - 50, w - 6, 44, Theme.R, Theme.alpha(Theme.accent, 0.2f));
			u.text(SdfFont.TEXT, T.t(a.steps > 1 ? "The helper wants to delete something. This needs two clicks." : "The helper wants to do this"), x + 12, by - 44, 8.6f, Theme.MUTED);
			u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, a.title, 10.5f, w - 210), x + 12, by - 28, 10.5f, Theme.TEXT);
			if (u.button("ai-no", T.t("Decline"), x + w - 184, by - 40, 76, 24, false)) Agent.decide(false);
			else if (u.button("ai-yes", T.t(a.steps > 1 ? "Delete" : "Confirm"), x + w - 102, by - 40, 86, 24, true)) Agent.decide(true);
		}
		boolean enter = u.pressed(GLFW.GLFW_KEY_ENTER) && u.focused(Ui.id("ai-input", 0));
		u.field(Ui.id("ai-input", 0), input, T.t("Message to the helper"), x, by, w - 86, 24, false);
		if ((u.button("ai-send", T.t("Send"), x + w - 80, by, 74, 24, true) || enter) && !Agent.busy && Agent.ask == null && !input.toString().isBlank()) {
			Agent.say(input.toString().strip());
			input.setLength(0);
		}
	}

	/** Line about the microphone, always on top. */
	private float ear(Ui u, float x, float y, float w) {
		boolean may = Permission.MIC.granted(), on = Ear.module.enabled();
		String s = !Ear.possible() ? "Hey Atomic works on Windows only." : !may ? "Hey Atomic: talk to the client. Needs your permission for the microphone, no sound leaves this PC." : !on ? "Hey Atomic is switched off."
				: Ear.problem != null ? Ear.problem : !Ear.listening() ? "Starting the microphone" : Ear.german ? "Say Hey Atomic, wait for the tone, then speak. Windows understands German here." : "Say Hey Atomic, wait for the tone, then speak. Windows understands English here.";
		u.rect(x, y, w - 6, 27, Theme.R, Theme.wash(0x14));
		u.circle(x + 13, y + 13.5f, 3.4f, may && on && Ear.listening() ? Theme.GOOD : Theme.FAINT);
		u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t(s), 9.4f, w - 140), x + 24, y + 9, 9.4f, Theme.TEXT);
		if (Ear.possible() && u.button("ear", T.t(may && on ? "Switch off" : "Allow"), x + w - 100, y + 3.5f, 88, 20, !(may && on))) {
			boolean want = !(may && on);
			Permission.MIC.set(want);
			if (want) Ear.module.setEnabled(true);
		}
		return 34;
	}

	private void ask() {
		wait = true;
		state = "";
		Agent.models(fields[0].toString(), l -> {
			wait = false;
			good = true;
			models = l;
			state = T.t("Connected. Choose a model.");
		}, bad -> {
			wait = good = false;
			models = java.util.List.of();
			state = bad;
		});
	}

	private boolean store() {
		if (Agent.address(fields[0].toString()) == null) {
			Toasts.bad(T.t("The address must start with https://"));
			return false;
		}
		String before = Config.string(Agent.store(), "endpoint", "");
		boolean moved = !before.isEmpty() && !before.equals(fields[0].toString().strip()) && key.isEmpty() && Secret.exists();
		if (moved) Secret.forget(); // a key belongs to one service
		String[] k = {"endpoint", "model", "prompt"};
		for (int i = 0; i < 3; i++) Agent.store().addProperty(k[i], fields[i].toString().strip());
		if (!key.isEmpty()) Secret.save(key.toString().strip());
		key.setLength(0);
		Config.save();
		if (moved) Toasts.info(T.t("New address, so please enter the key again."));
		return true;
	}

	private static void put(StringBuilder b, String s) {
		b.setLength(0);
		b.append(s);
	}

	private void settings(Ui u, float x, float y, float w, boolean ready) {
		if (!loaded) {
			loaded = true;
			String[] v = {Config.string(Agent.store(), "endpoint", ""), Config.string(Agent.store(), "model", ""), Config.string(Agent.store(), "prompt", Agent.PROMPT)};
			for (int i = 0; i < 3; i++) {
				fields[i].setLength(0);
				fields[i].append(v[i]);
			}
		}
		u.text(SdfFont.BOLD, T.t("1. Choose a service"), x, y + 2, 10, Theme.TEXT);
		float cx = x, ry = y + 18;
		for (int i = 0; i < SERVICES.length; i++) {
			float bw = u.width(SdfFont.BOLD, SERVICES[i][0], 9.5f) + 22;
			if (cx + bw > x + w - 6) {
				cx = x;
				ry += 27;
			}
			if (u.button("ai-service" + i, SERVICES[i][0], cx, ry, bw, 22, fields[0].toString().strip().equals(SERVICES[i][1]))) {
				put(fields[0], SERVICES[i][1]);
				put(fields[1], "");
				models = java.util.List.of();
				state = "";
			}
			cx += bw + 6;
		}
		ry += 29;
		u.text(SdfFont.TEXT, T.t("Address"), x, ry + 6, 9.6f, Theme.MUTED);
		u.field(Ui.id("ai-field", 0), fields[0], "https://.../v1", x + 110, ry, w - 120, 23, false);
		ry += 34;
		u.text(SdfFont.BOLD, T.t("2. Key and connection"), x, ry + 6, 10, Theme.TEXT);
		if (Secret.possible()) u.field(Ui.id("ai-key", 0), key, T.t(Secret.exists() ? "Saved. Type to replace it." : "Not needed for services on this PC"), x + 150, ry, w - 350, 23, true);
		else u.text(SdfFont.TEXT, T.t("Keys can only be kept safely on Windows."), x + 150, ry + 6, 9, Theme.MUTED);
		if (Secret.exists() && u.button("ai-forget", T.t("Forget key"), x + w - 192, ry, 82, 23, false)) Secret.forget();
		if (u.button("ai-connect", T.t(wait ? "Connecting" : "Connect"), x + w - 102, ry, 92, 23, true) && !wait && store()) ask();
		ry += 27;
		u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, state.isEmpty() ? T.t("You get the key on the website of the service. Windows encrypts it, it is never shown again.") : state, 9, w - 12), x, ry, 9, state.isEmpty() ? Theme.MUTED : good ? Theme.GOOD : Theme.BAD);
		ry += 20;
		u.text(SdfFont.BOLD, T.t("3. Model"), x, ry + 6, 10, Theme.TEXT);
		u.field(Ui.id("ai-field", 1), fields[1], T.t(models.isEmpty() ? "Model name" : "Type to search the list"), x + 110, ry, w - 120, 23, false);
		ry += 29;
		if (!models.isEmpty()) {
			String q = fields[1].toString().strip().toLowerCase(java.util.Locale.ROOT);
			boolean exact = models.contains(fields[1].toString().strip());
			var fit = models.stream().filter(m -> exact || m.toLowerCase(java.util.Locale.ROOT).contains(q)).toList();
			float lh = 92, off = u.scroll(Ui.id("ai-models", 0), x + 110, ry, w - 120, lh, fit.size() * 19);
			u.scissor(x + 110, ry, w - 120, lh);
			for (int i = 0; i < fit.size(); i++) {
				float my = ry + i * 19 - off;
				if (my < ry - 19 || my > ry + lh) continue;
				boolean sel = fit.get(i).contentEquals(fields[1]), over = u.over(x + 110, Math.max(ry, my), w - 130, 18);
				if (sel || over) u.rect(x + 110, my, w - 130, 18, 4, sel ? Theme.alpha(Theme.accent, 0.35f) : Theme.wash(0x18));
				u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, fit.get(i), 9.4f, w - 150), x + 118, my + 5, 9.4f, Theme.TEXT);
				if (my > ry - 10 && my < ry + lh - 8 && u.hot(Ui.id("ai-model", i), x + 110, my, w - 130, 18)) {
					put(fields[1], fit.get(i));
					u.click();
				}
			}
			u.endScissor();
			ry += lh + 6;
		}
		u.text(SdfFont.TEXT, T.t("System prompt"), x, ry + 6, 9.6f, Theme.MUTED);
		u.field(Ui.id("ai-field", 2), fields[2], "", x + 110, ry, w - 120, 23, false);
		ry += 32;
		if (u.button("ai-save", T.t("Save and start"), x + 110, ry, 130, 26, true) && store()) {
			if (Agent.ready()) setup = false;
			else Toasts.bad(T.t("Choose a model first"));
		}
		if (ready && u.button("ai-back", T.t("Back"), x + 248, ry, 80, 26, false)) setup = false;
	}
}
