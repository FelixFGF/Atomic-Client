package dev.fgf.ui;

import dev.fgf.core.T;
import dev.fgf.look.Outfit;
import dev.fgf.look.Wear;
import dev.fgf.menu.Figure;
import dev.fgf.social.Progress;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * The Atomic Pass as a track you push left and right: a column per tier, the free rewards above the line, the premium ones below.
 * It never starts again: after the last tier there are stars.
 * A reached reward has to be claimed. Pointing at a card dresses the figure with it. Nothing is bought here.
 */
public final class BattlePassPage implements Page {
	private static final int ACCENT = 0xFF00C8FF, GOLD = 0xFFFFC24A;
	private static final float COL = 88, CARD = 76, LINE = 24;
	private final Figure figure = new Figure();
	private Progress.Reward chosen;
	private float off, want = -1, lastX, pressX;
	private boolean wasDown;
	/** The rewards this version can show, by tier, and where the column of each tier starts. A tier with several rewards is wider. */
	private List<Progress.Reward> from, all = List.of();
	private final float[] at = new float[Progress.TIERS + 2];
	private String last = "";

	@Override
	public String title() {
		return "Atomic Pass";
	}

	@Override
	public String words() {
		return "tier level stars car rewards xp pass premium claim wings cape hat back pet";
	}

	/** Pure: how far the bar is filled, 0 to 1: over all tiers, after the last one the way to the next star. */
	static float fill(int seasonXp) {
		int whole = Progress.TIERS * Progress.TIER_XP;
		return seasonXp < whole ? Math.max(0, seasonXp) / (float) whole : (seasonXp - whole) % Progress.STAR_XP / (float) Progress.STAR_XP;
	}

	/** Pure: where the columns start, index = tier. The last entry is the end of the track. */
	static void columns(List<Progress.Reward> all, float[] at) {
		int[] wide = new int[at.length];
		for (boolean premium : new boolean[]{false, true}) {
			int[] n = new int[at.length];
			for (var r : all) if (r.premium() == premium) wide[r.tier()] = Math.max(wide[r.tier()], ++n[r.tier()]);
		}
		at[0] = at[1] = 0;
		for (int t = 1; t < at.length - 1; t++) at[t + 1] = at[t] + COL * Math.max(1, wide[t]);
	}

	/** Can this version show it? A newer list may hold things of a newer version, nobody shall claim those unseen. */
	static boolean known(Progress.Reward r) {
		return switch (r.type()) {
			case "emote" -> !emoteId(r.name()).isEmpty();
			case "car" -> dev.fgf.cars.Spec.of(r.name()) != null; // every car of Spec.ALL is on the pass
			case "title" -> true;
			default -> index(r) > 0;
		};
	}

	public static String name(Progress.Reward r) {
		if (!r.type().equals("car")) return T.t(r.name());
		var s = dev.fgf.cars.Spec.of(r.name());
		return s != null ? s.name() : switch (r.name()) {
			case "m5" -> "BMW M5";
			case "van" -> "Atomic Van";
			case "agera" -> "Koenigsegg Agera R";
			case "sls" -> "Mercedes SLS AMG";
			default -> "Porsche 911 GT3";
		};
	}

	private static String[] list(String type) {
		return switch (type) {
			case "hat" -> Wear.HATS;
			case "wings" -> Wear.WINGS;
			case "cape" -> Wear.CAPES;
			case "back" -> Wear.BACKS;
			case "pet" -> Wear.PETS;
			case "outfit" -> Wear.OUTFITS;
			default -> null;
		};
	}

	/** Place in the wardrobe list of the thing, or -1 for a title or an emote. */
	static int index(Progress.Reward r) {
		String[] all = list(r.type());
		if (all != null) for (int i = 1; i < all.length; i++) if (all[i].equals(r.name())) return i;
		return -1;
	}

	/** The bundled picture of a reward, or an icon for a thing without one (a cape added later, a title). */
	private static void picture(Ui u, Progress.Reward r, float x, float y, float size, int tint) {
		if (r.type().equals("car") && Art.draw(u, "cars/" + r.name(), x, y + size * 0.21875f, size, size * 0.5625f, tint)) return; // the picture of the garage, 16:9
		String path = r.type().equals("emote") ? "emote/" + emoteId(r.name()) : "pass/" + r.name().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
		if (Art.draw(u, path, x, y, size, tint)) return;
		String icon = switch (r.type()) {
			case "cape" -> "flag";
			case "wings" -> "send";
			case "emote" -> "play";
			case "title" -> "user";
			default -> "star";
		};
		u.rect(x, y, size, size, 8, Theme.wash(0x14));
		Icons.draw(u, icon, x + size * 0.25f, y + size * 0.25f, size * 0.5f, tint);
	}

	private static String emoteId(String name) {
		for (var e : dev.fgf.look.Emotes.ALL) if (e.name.equals(name)) return e.id;
		return "";
	}

	/** The Discord card: what linking brings, the three steps and the button; once linked, one line with the name. Returns its height. */
	private static float linkCard(Ui u, Progress.Info me, float x, float y, float w) {
		if (me.discord() != null) {
			u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, T.t("Linked") + ": @" + me.discord() + "  -  " + T.t("premium track active, messages give XP"), 9.5f, w), x, y + 3, 9.5f, Theme.GOOD);
			return 18;
		}
		float bw = 130;
		u.rect(x, y, w, 36, 9, Theme.alpha(0xFF5865F2, 0.20f));
		u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, T.t("Link Discord: premium track free, up to 50 XP a day for messages"), 9.5f, w - bw - 24), x + 10, y + 6, 9.5f, Theme.TEXT);
		u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t("1. Join the server  2. Type /link there  3. Enter the code here"), 8.5f, w - bw - 24), x + 10, y + 21, 8.5f, Theme.MUTED);
		if (u.button("pass-link", T.t("Link Discord"), x + w - bw - 6, y + 6, bw, 24, true)) {
			var mc = net.minecraft.client.Minecraft.getInstance();
			mc.setScreen(new dev.fgf.menu.LinkScreen(mc.screen));
		}
		return 42;
	}

	/** Where XP comes from: what each way gives and how much of today's limit is used. */
	private static void sources(Ui u, float x, float y, float w, float h) {
		// a low window squeezes the rows: first the explanation goes, then the note below
		float row = Math.clamp((h - 26) / Progress.Source.values().length, 17, 31);
		boolean long_ = row >= 29;
		float bar = long_ ? 22 : 11;
		y += Math.max(5, (h - 16 - row * Progress.Source.values().length - 8) / 2);
		int all = 0;
		for (var s : Progress.Source.values()) all += Progress.today(s);
		u.text(SdfFont.BOLD, T.t("XP today") + ": " + all, x, y, 11, ACCENT);
		y += 16;
		for (var s : Progress.Source.values()) {
			int got = Progress.today(s);
			String of = got + " / " + s.daily;
			String what = u.fit(SdfFont.BOLD, T.t(s.what), 9, w - 60);
			u.text(SdfFont.BOLD, what, x, y, 9, Theme.TEXT);
			float after = u.width(SdfFont.BOLD, what, 9) + 6;
			if (!long_) u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t(s.how), 7.5f, w - after - 44), x + after, y + 1, 7.5f, Theme.MUTED);
			u.right(SdfFont.BOLD, of, x + w, y, 9, got >= s.daily ? Theme.GOOD : Theme.TEXT);
			if (long_) u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t(s.how), 8, w), x, y + 11, 8, Theme.MUTED);
			u.rect(x, y + bar, w, 3, 1.5f, Theme.wash(0x24));
			if (got > 0) u.rect(x, y + bar, Math.max(3, w * got / s.daily), 3, 1.5f, got >= s.daily ? Theme.GOOD : ACCENT);
			y += row;
		}
		if (long_) u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t("Daily limits start again at midnight UTC."), 8, w), x, y, 8, Theme.MUTED);
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		var me = Progress.self();
		long now = System.currentTimeMillis();
		if (from != Progress.rewards()) {
			from = Progress.rewards();
			all = from.stream().filter(BattlePassPage::known).sorted(Comparator.comparingInt(Progress.Reward::tier)).toList();
			columns(all, at);
		}

		// header: stars, level and how far the tier is
		boolean through = me.seasonXp() >= Progress.TIERS * Progress.TIER_XP;
		String head = T.t("Tier") + " " + me.tier() + " / " + Progress.TIERS;
		u.text(SdfFont.BOLD, head, x, y, 15, Theme.TEXT);
		float hx = x + u.width(SdfFont.BOLD, head, 15) + 10;
		if (me.stars() > 0) {
			for (int i = 0; i < Math.min(5, me.stars()); i++, hx += 16) Icons.draw(u, "star", hx, y + 2, 14, GOLD);
			if (me.stars() > 5) u.text(SdfFont.BOLD, "x" + me.stars(), hx + 2, y + 3, 11, GOLD);
		} else u.text(SdfFont.TEXT, T.t("Never starts again, nothing is lost"), hx, y + 5, 9.5f, Theme.MUTED);
		String lv = T.t("Level") + " " + Math.max(1, me.level()) + "  |  " + me.xp() + " XP";
		u.right(SdfFont.BOLD, lv, x + w, y + 2, 11, ACCENT);
		Progress.Reward next = all.stream().filter(r -> r.tier() > me.tier() && (!r.premium() || me.premium())).findFirst().orElse(null);
		float nw = next == null ? 0 : 150, bar = w - nw;
		int have = through ? (me.seasonXp() - Progress.TIERS * Progress.TIER_XP) % Progress.STAR_XP : me.seasonXp() % Progress.TIER_XP, goal = through ? Progress.STAR_XP : Progress.TIER_XP;
		String way = have + " / " + goal + " XP", left = (goal - have) + " " + (through ? T.t("XP to the next star") : T.t("XP to tier") + " " + (me.tier() + 1));
		u.rect(x, y + 22, bar, 20, 10, Theme.wash(0x24));
		float full = Math.max(20, bar * have / goal);
		u.rect(x, y + 22, have == 0 ? 0 : full, 20, 10, ACCENT);
		float need = u.width(SdfFont.BOLD, way, 10) + 20;
		u.text(SdfFont.BOLD, way, full < need ? x + (have == 0 ? 8 : full + 8) : x + 10, y + 27, 10, full < need ? Theme.TEXT : 0xFF06141B);
		u.right(SdfFont.BOLD, left, x + bar - 10, y + 27, 10, full > bar - u.width(SdfFont.BOLD, left, 10) - 20 ? 0xFF06141B : Theme.TEXT);
		if (next != null) {
			picture(u, next, x + bar + 8, y + 17, 30, 0xFFFFFFFF);
			u.text(SdfFont.TEXT, T.t("Next") + " - " + T.t("Tier") + " " + next.tier(), x + bar + 42, y + 21, 8, Theme.MUTED);
			u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, name(next), 9, nw - 44), x + bar + 42, y + 33, 9, Theme.TEXT);
		}
		float low = y + 48 + linkCard(u, me, x, y + 48, w);
		if (all.isEmpty()) {
			u.wrap(SdfFont.TEXT, T.t("No rewards are published for this track yet. Your XP counts anyway."), x, low + 4, 9.5f, w, 14, Theme.MUTED);
			return;
		}

		float trackH = CARD * 2 + LINE, trackY = y + h - trackH, top = low + 2, ph = trackY - top - 22;
		if (chosen == null || !all.contains(chosen)) chosen = all.stream().filter(Progress::claimable).findFirst().orElse(all.stream().filter(r -> r.tier() > me.tier()).findFirst().orElse(all.get(0)));
		if (want < 0) want = off = at[Math.clamp(me.tier() - 1, 1, Progress.TIERS)];

		// the track
		float max = Math.max(0, at[Progress.TIERS + 1] - w);
		boolean overTrack = u.over(x, trackY, w, trackH);
		if (overTrack && u.scroll != 0) want -= u.scroll * COL;
		if (u.down && !wasDown) pressX = u.mx;
		if (u.down && overTrack && wasDown) want -= u.mx - lastX;
		boolean tapped = !u.down && wasDown && Math.abs(u.mx - pressX) < 4;
		wasDown = u.down;
		lastX = u.mx;
		want = Math.clamp(want, 0, max);
		off += (want - off) * Math.min(1, u.dt * 12);

		Progress.Reward point = null;
		u.scissor(x, trackY - 2, w, trackH + 4);
		float line = trackY + CARD + LINE / 2;
		u.rect(x, line - 2, w, 4, 2, Theme.wash(0x24));
		u.rect(x, line - 2, Math.clamp(me.tier() < 1 ? 0 : (at[me.tier()] + at[me.tier() + 1]) / 2 - off, 0, w), 4, 2, ACCENT);
		for (int t = 1; t <= Progress.TIERS; t++) {
			float cx = x + at[t] - off, wide = at[t + 1] - at[t];
			if (cx + wide < x || cx > x + w) continue;
			boolean got = t <= me.tier();
			u.rect(cx + wide / 2 - 13, line - 9, 26, 18, 9, got ? ACCENT : 0xFF2A2B38);
			String n = String.valueOf(t);
			u.text(SdfFont.BOLD, n, cx + wide / 2 - u.width(SdfFont.BOLD, n, 9) / 2, line - 5, 9, got ? 0xFF06141B : Theme.MUTED);
			for (int row = 0; row < 2; row++) {
				boolean prem = row == 1;
				float cy = trackY + row * (CARD + LINE), cw = COL - 6;
				int many = 0, k = 0;
				for (var a : all) if (a.tier() == t && a.premium() == prem) many++;
				if (many == 0) u.rect(cx + 3, cy + 22, wide - 6, CARD - 44, 8, Theme.wash(0x06));
				for (var r : all) if (r.tier() == t && r.premium() == prem) {
					float bx = cx + (wide - many * COL) / 2 + k++ * COL + 3;
					boolean owned = Progress.owned(r), ready = Progress.claimable(r), hover = overTrack && u.over(bx, cy, cw, CARD);
					if (hover) point = r;
					if (hover && tapped) chosen = r;
					int edge = ready ? (prem ? GOLD : ACCENT) : r == chosen ? Theme.TEXT : 0;
					if (edge != 0) u.rect(bx - 1.5f, cy - 1.5f, cw + 3, CARD + 3, 10, Theme.alpha(edge, ready ? 0.65f + 0.35f * (float) Math.sin(now / 220.0) : 0.5f));
					u.rect(bx, cy, cw, CARD, 9, 0xFF1B1C26);
					picture(u, r, bx + (cw - 54) / 2, cy + 3, 54, owned || ready ? 0xFFFFFFFF : 0x77FFFFFF);
					String name = u.fit(SdfFont.TEXT, name(r), 8, cw - 6);
					u.text(SdfFont.TEXT, name, bx + (cw - u.width(SdfFont.TEXT, name, 8)) / 2, cy + 61, 8, owned || ready ? Theme.TEXT : Theme.MUTED);
					if (owned) Icons.draw(u, "check", bx + cw - 15, cy + 4, 11, Theme.GOOD);
					else if (!ready) Icons.draw(u, "lock", bx + cw - 15, cy + 4, 10, prem ? GOLD : Theme.MUTED);
				}
			}
		}
		u.endScissor();
		if (u.button("pass-left", "<", x, trackY - 20, 26, 17, false)) want -= w * 0.8f;
		if (u.button("pass-right", ">", x + w - 26, trackY - 20, 26, 17, false)) want += w * 0.8f;
		u.text(SdfFont.TEXT, T.t("Free above, Premium below. Scroll or drag to move."), x + 34, trackY - 16, 8.5f, Theme.MUTED);

		// the big preview of the reward that is chosen or pointed at
		Progress.Reward shown = point != null ? point : chosen;
		float fw = 140, sw = Math.clamp(w * 0.32f, 170, 230), col = w - fw - sw - 34;
		u.rect(x, top, w, ph, 10, Theme.wash(0x0E));
		// decode restarts the clock when the emote differs from the own one, every frame: the clock and the facing of the preview are kept here
		long since = figure.wear != null ? figure.wear.since : System.nanoTime();
		float yaw = figure.wear != null ? figure.wear.yaw : Float.NaN;
		Outfit o = figure.wear = Outfit.decode(Wear.own.encode(), figure.wear);
		o.since = since;
		o.yaw = yaw;
		o.emote = shown.type().equals("emote") ? emoteId(shown.name()) : "";
		int i = index(shown);
		if (i >= 0) switch (shown.type()) {
			case "hat" -> o.hat = i;
			case "wings" -> o.wings = i;
			case "cape" -> o.cape = i;
			case "back" -> o.back = i;
			case "pet" -> o.pet = i;
			case "outfit" -> o.outfit = i;
			default -> { }
		}
		String key = shown.type() + shown.name();
		if (!key.equals(last)) {
			last = key;
			o.since = System.nanoTime();
			figure.turn = shown.type().equals("wings") || shown.type().equals("cape") || shown.type().equals("back") ? 150 : 20;
		}
		if (u.down && u.over(x, top, fw, ph)) figure.turn += u.mx - pressX > 0 ? 2 : -2;
		boolean car = shown.type().equals("car");
		if (car) picture(u, shown, x + 6, top + (ph - fw) / 2, fw - 12, 0xFFFFFFFF); // a car cannot be worn
		else figure.draw(u.g, x, top + 4, fw, ph - 8, FgfScreen.unit, u.mx, u.my, u.dt);

		float tx = x + fw + 8;
		sources(u, x + w - sw - 10, top, sw, ph);
		u.text(SdfFont.TEXT, T.t(shown.type()) + "  |  " + T.t("Tier") + " " + shown.tier() + (shown.premium() ? "  |  " + T.t("Premium") : ""), tx, top + 14, 9.5f, shown.premium() ? GOLD : Theme.MUTED);
		u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, name(shown), 18, col), tx, top + 30, 18, Theme.TEXT);
		boolean owned = Progress.owned(shown), ready = Progress.claimable(shown);
		String state = owned ? T.t(car ? "Yours. Get it from the garage." : shown.type().equals("emote") ? "Yours. It is on the emote wheel." : "Yours. Put it on in the wardrobe.") : ready ? T.t("Reached. Claim it!")
				: shown.premium() && !me.premium() && me.tier() >= shown.tier() ? T.t("Needs Premium") : Math.max(0, shown.tier() * Progress.TIER_XP - me.seasonXp()) + " XP " + T.t("to go");
		u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, state, 10, col), tx, top + 58, 10, owned ? Theme.GOOD : ready ? ACCENT : Theme.MUTED);
		if (ready && u.button("pass-claim", T.t("Claim"), tx, top + 72, (col - 8) / 2, 28, true)) {
			if (Progress.claim(shown)) Toasts.good(T.t("Claimed") + ": " + name(shown));
		}
		long open = all.stream().filter(Progress::claimable).count();
		if (open > 1 && u.button("pass-claim-all", T.t("Claim all") + " (" + open + ")", tx + (ready ? (col - 8) / 2 + 8 : 0), top + 72, (col - 8) / 2, 28, !ready)) {
			long n = all.stream().filter(Progress::claim).count();
			Toasts.good(T.t("Claimed") + ": " + n);
		}
		long mine = all.stream().filter(Progress::owned).count();
		u.right(SdfFont.TEXT, mine + " / " + all.size() + " " + T.t("unlocked"), tx + col, top + 14, 9, Theme.MUTED);
	}
}
