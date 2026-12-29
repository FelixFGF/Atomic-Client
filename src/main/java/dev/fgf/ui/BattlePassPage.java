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
 * The Atomic Journey as a track you push left and right: a column per tier, the free reward above the line, the premium one below.
 * A reached reward has to be claimed. Pointing at a card dresses the figure with it. Nothing is bought here.
 */
public final class BattlePassPage implements Page {
	private static final int ACCENT = 0xFF00C8FF, GOLD = 0xFFFFC24A;
	private static final long EPOCH = java.time.LocalDate.of(2026, 12, 1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(), SEASON = 240L * 86_400_000;
	private static final float COL = 88, CARD = 76, LINE = 24;
	private final Figure figure = new Figure();
	private Progress.Reward chosen;
	private float off, want = -1, lastX, pressX;
	private boolean wasDown;
	private String last = "";

	@Override
	public String title() {
		return "Atomic Journey";
	}

	@Override
	public String words() {
		return "season tier level rewards xp pass premium claim wings cape hat back pet";
	}

	/** Pure: how far the tier bar is filled, 0 to 1, over 50 tiers. */
	static float fill(int tier, int seasonXp) {
		return tier >= 50 ? 1 : (tier + (seasonXp % Progress.TIER_XP) / (float) Progress.TIER_XP) / 50f;
	}

	private static String[] list(String type) {
		return switch (type) {
			case "hat" -> Wear.HATS;
			case "wings" -> Wear.WINGS;
			case "cape" -> Wear.CAPES;
			case "back" -> Wear.BACKS;
			case "pet" -> Wear.PETS;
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

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		var me = Progress.self();
		long now = System.currentTimeMillis(), season = Math.floorDiv(now - EPOCH, SEASON) + 1, left = Math.max(0, (long) Math.ceil((EPOCH + season * SEASON - now) / 86_400_000.0));
		List<Progress.Reward> all = Progress.rewards().stream().sorted(Comparator.comparingInt(Progress.Reward::tier)).toList();

		// header: season, level and how far the tier is
		u.text(SdfFont.BOLD, T.t("Season") + " " + season, x, y, 15, Theme.TEXT);
		u.text(SdfFont.TEXT, left + " " + T.t("days left"), x + u.width(SdfFont.BOLD, T.t("Season") + " " + season, 15) + 10, y + 5, 9.5f, Theme.MUTED);
		String lv = T.t("Level") + " " + Math.max(1, me.level()) + "  |  " + me.xp() + " XP";
		u.right(SdfFont.BOLD, lv, x + w, y + 2, 11, ACCENT);
		u.rect(x, y + 24, w, 14, 7, Theme.wash(0x24));
		u.rect(x, y + 24, Math.max(14, w * fill(me.tier(), me.seasonXp())), 14, 7, ACCENT);
		u.text(SdfFont.BOLD, T.t("Tier") + " " + me.tier() + " / 50", x + 8, y + 27, 8, 0xFF06141B);
		if (all.isEmpty()) {
			u.wrap(SdfFont.TEXT, T.t("No rewards are published for this track yet. Your XP counts anyway."), x, y + 52, 9.5f, w, 14, Theme.MUTED);
			return;
		}

		float trackH = CARD * 2 + LINE, trackY = y + h - trackH, top = y + 46, ph = trackY - top - 22;
		if (chosen == null || !all.contains(chosen)) chosen = all.stream().filter(Progress::claimable).findFirst().orElse(all.stream().filter(r -> r.tier() > me.tier()).findFirst().orElse(all.get(0)));
		if (want < 0) want = off = Math.max(0, (me.tier() - 3) * COL);

		// the track
		float max = Math.max(0, 50 * COL - w);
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
		u.rect(x, line - 2, Math.clamp(me.tier() * COL - COL / 2 - off, 0, w), 4, 2, ACCENT);
		for (int t = 1; t <= 50; t++) {
			float cx = x + (t - 1) * COL - off;
			if (cx + COL < x || cx > x + w) continue;
			boolean got = t <= me.tier();
			u.rect(cx + COL / 2 - 13, line - 9, 26, 18, 9, got ? ACCENT : 0xFF2A2B38);
			String n = String.valueOf(t);
			u.text(SdfFont.BOLD, n, cx + COL / 2 - u.width(SdfFont.BOLD, n, 9) / 2, line - 5, 9, got ? 0xFF06141B : Theme.MUTED);
			for (int row = 0; row < 2; row++) {
				boolean prem = row == 1;
				float cy = trackY + row * (CARD + LINE), cw = COL - 6;
				Progress.Reward r = null;
				for (var a : all) if (a.tier() == t && a.premium() == prem) r = a;
				if (r == null) {
					u.rect(cx + 3, cy + 22, cw, CARD - 44, 8, Theme.wash(0x06));
					continue;
				}
				boolean owned = Progress.owned(r), ready = Progress.claimable(r), hover = overTrack && u.over(cx + 3, cy, cw, CARD);
				if (hover) point = r;
				if (hover && tapped) chosen = r;
				int edge = ready ? (prem ? GOLD : ACCENT) : r == chosen ? Theme.TEXT : 0;
				if (edge != 0) u.rect(cx + 1.5f, cy - 1.5f, cw + 3, CARD + 3, 10, Theme.alpha(edge, ready ? 0.65f + 0.35f * (float) Math.sin(now / 220.0) : 0.5f));
				u.rect(cx + 3, cy, cw, CARD, 9, 0xFF1B1C26);
				picture(u, r, cx + 3 + (cw - 54) / 2, cy + 3, 54, owned || ready ? 0xFFFFFFFF : 0x77FFFFFF);
				String name = u.fit(SdfFont.TEXT, T.t(r.name()), 8, cw - 6);
				u.text(SdfFont.TEXT, name, cx + 3 + (cw - u.width(SdfFont.TEXT, name, 8)) / 2, cy + 61, 8, owned || ready ? Theme.TEXT : Theme.MUTED);
				if (owned) Icons.draw(u, "check", cx + cw - 12, cy + 4, 11, Theme.GOOD);
				else if (!ready) Icons.draw(u, "lock", cx + cw - 12, cy + 4, 10, prem ? GOLD : Theme.MUTED);
			}
		}
		u.endScissor();
		if (u.button("pass-left", "<", x, trackY - 20, 26, 17, false)) want -= COL * 5;
		if (u.button("pass-right", ">", x + w - 26, trackY - 20, 26, 17, false)) want += COL * 5;
		u.text(SdfFont.TEXT, T.t("Free above, Premium below. Scroll or drag to move."), x + 34, trackY - 16, 8.5f, Theme.MUTED);

		// the big preview of the reward that is chosen or pointed at
		Progress.Reward shown = point != null ? point : chosen;
		float fw = 190;
		u.rect(x, top, w, ph, 10, Theme.wash(0x0E));
		Outfit o = figure.wear = Outfit.decode(Wear.own.encode(), figure.wear);
		o.emote = shown.type().equals("emote") ? emoteId(shown.name()) : "";
		int i = index(shown);
		if (i >= 0) switch (shown.type()) {
			case "hat" -> o.hat = i;
			case "wings" -> o.wings = i;
			case "cape" -> o.cape = i;
			case "back" -> o.back = i;
			case "pet" -> o.pet = i;
			default -> { }
		}
		String key = shown.type() + shown.name();
		if (!key.equals(last)) {
			last = key;
			o.since = System.nanoTime();
			figure.turn = shown.type().equals("wings") || shown.type().equals("cape") || shown.type().equals("back") ? 150 : 20;
		}
		if (u.down && u.over(x, top, fw, ph)) figure.turn += u.mx - pressX > 0 ? 2 : -2;
		figure.draw(u.g, x, top + 4, fw, ph - 8, FgfScreen.unit, u.mx, u.my, u.dt);

		float tx = x + fw + 8;
		picture(u, shown, x + w - 100, top + (ph - 88) / 2, 88, 0xFFFFFFFF);
		u.text(SdfFont.TEXT, T.t(shown.type()) + "  |  " + T.t("Tier") + " " + shown.tier() + (shown.premium() ? "  |  " + T.t("Premium") : ""), tx, top + 14, 9.5f, shown.premium() ? GOLD : Theme.MUTED);
		u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, T.t(shown.name()), 18, w - fw - 130), tx, top + 30, 18, Theme.TEXT);
		boolean owned = Progress.owned(shown), ready = Progress.claimable(shown);
		String state = owned ? T.t("Yours. Put it on in the wardrobe.") : ready ? T.t("Reached. Claim it!")
				: shown.premium() && !me.premium() && me.tier() >= shown.tier() ? T.t("Needs Premium") : Math.max(0, shown.tier() * Progress.TIER_XP - me.seasonXp()) + " XP " + T.t("to go");
		u.text(SdfFont.TEXT, state, tx, top + 58, 10, owned ? Theme.GOOD : ready ? ACCENT : Theme.MUTED);
		if (ready && u.button("pass-claim", T.t("Claim"), tx, top + 78, 130, 28, true)) {
			if (Progress.claim(shown)) Toasts.good(T.t("Claimed") + ": " + T.t(shown.name()));
		}
		long open = all.stream().filter(Progress::claimable).count();
		if (open > 1 && u.button("pass-claim-all", T.t("Claim all") + " (" + open + ")", tx + (ready ? 138 : 0), top + 78, 120, 28, !ready)) {
			long n = all.stream().filter(Progress::claim).count();
			Toasts.good(T.t("Claimed") + ": " + n);
		}
		long mine = all.stream().filter(Progress::owned).count();
		u.text(SdfFont.TEXT, mine + " / " + all.size() + " " + T.t("unlocked"), tx, top + ph - 20, 9, Theme.MUTED);
	}
}
