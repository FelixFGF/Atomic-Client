package dev.fgf.menu;

import dev.fgf.core.Permission;
import dev.fgf.core.T;
import dev.fgf.social.Progress;
import dev.fgf.ui.FgfScreen;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Toasts;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Links the Discord account to the game name. The code comes from /link in Discord, it is checked by the relay and never kept or logged here.
 * Only the relay address is called, with the name of the account that is logged in.
 */
public final class LinkScreen extends FgfScreen {
	private enum State { IDLE, BUSY, DONE, WRONG, TAKEN, OFFLINE }

	private final StringBuilder code = new StringBuilder();
	private volatile State state = State.IDLE;
	private volatile String tag = "";
	private long doneAt;

	public LinkScreen(Screen parent) {
		super("Link your Discord", parent);
	}

	/** Capital letters and digits only, six at most. */
	static String clean(CharSequence in) {
		var out = new StringBuilder();
		for (int i = 0; i < in.length() && out.length() < 6; i++) {
			char c = Character.toUpperCase(in.charAt(i));
			if (c >= 'A' && c <= 'Z' || c >= '0' && c <= '9') out.append(c);
		}
		return out.toString();
	}

	private void send() {
		if (!Permission.RELAY.granted()) {
			Toasts.bad(T.t("Allow Atomic friends first"));
			return;
		}
		state = State.BUSY;
		String name = Minecraft.getInstance().getUser().getName(), typed = code.toString();
		JsonObject body = new JsonObject();
		body.addProperty("name", name);
		body.addProperty("code", typed);
		Thread t = new Thread(() -> {
			try {
				var req = HttpRequest.newBuilder(URI.create("https://atomic-relay.felixfgf-live.workers.dev/api/link/confirm")).timeout(Duration.ofSeconds(8)).header("content-type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
				var res = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build().send(req, HttpResponse.BodyHandlers.ofString());
				JsonObject o = res.body().isBlank() ? new JsonObject() : JsonParser.parseString(res.body()).getAsJsonObject();
				if (res.statusCode() == 200 && o.has("ok") && o.get("ok").getAsBoolean()) {
					tag = o.has("discord") ? o.get("discord").getAsString() : "";
					Progress.linked(tag);
					doneAt = System.currentTimeMillis();
					state = State.DONE;
				} else state = res.statusCode() == 400 || res.statusCode() == 429 ? o.has("reason") && o.get("reason").getAsString().equals("linked") ? State.TAKEN : State.WRONG : State.OFFLINE;
			} catch (Exception e) {
				state = State.OFFLINE;
			}
		}, "atomic-link");
		t.setDaemon(true);
		t.start();
	}

	@Override
	protected void draw(float in) {
		float w = 420, h = 236, x = (vw - w) / 2, y = (vh - h) / 2;
		ui.rect(x, y, w, h, 14, 0xF2101119);
		ui.text(SdfFont.BOLD, T.t("Link your Discord"), x + 20, y + 18, 14, Theme.TEXT);
		String have = Progress.self().discord();
		if (have != null) {
			ui.text(SdfFont.BOLD, T.t("Linked") + ": @" + have, x + 20, y + 62, 12, Theme.GOOD);
			ui.wrap(SdfFont.TEXT, T.t("Your Discord level and your game level are the same. To change the account, ask in the Discord server."), x + 20, y + 90, 9.5f, w - 40, 13, Theme.MUTED);
		} else {
			ui.wrap(SdfFont.TEXT, T.t("Get your code in Discord: /link"), x + 20, y + 46, 9.5f, w - 40, 13, Theme.MUTED);
			if (state != State.BUSY && state != State.DONE) {
				ui.field(dev.fgf.ui.Ui.id("link-code", 0), code, "ABC123", x + 20, y + 74, w - 40, 32, false);
				String fixed = clean(code);
				if (!fixed.contentEquals(code)) code.replace(0, code.length(), fixed);
			} else ui.text(SdfFont.BOLD, code.toString(), x + 28, y + 82, 12, Theme.TEXT);
			String say = switch (state) {
				case DONE -> T.t("Linked to Discord");
				case WRONG -> T.t("Code wrong or expired. Run /link again in Discord.");
				case TAKEN -> T.t("This account is already linked to Discord.");
				case OFFLINE -> T.t("Relay not reachable. Try later.");
				case BUSY -> T.t("Checking") + "...";
				default -> "";
			};
			ui.text(SdfFont.TEXT, say, x + 20, y + 120, 10, state == State.DONE ? Theme.GOOD : state == State.BUSY ? Theme.MUTED : Theme.BAD);
			if (ui.button("link-go", T.t("Link"), x + 20, y + 150, w - 40, 26, code.length() == 6 && state != State.BUSY && state != State.DONE) && code.length() == 6 && state != State.BUSY && state != State.DONE) send();
			if (state == State.DONE && System.currentTimeMillis() - doneAt > 2000) onClose();
		}
		if (ui.button("link-back", T.t("Back"), x + 20, y + 190, w - 40, 24, false)) onClose();
	}
}
