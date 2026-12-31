package dev.fgf.social;

import dev.fgf.core.T;
import dev.fgf.ui.Page;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Admin page of the maker of the client: pick a person on the left, change rank, level, XP, Pass tier, premium, beta and cosmetics on the right.
 * Only the maker gets this page, and it would be useless to anybody else: the relay checks the account that Mojang signed and ignores
 * these messages from all others, and checks every value again.
 */
public final class DevPage implements Page {
	private static final Pattern NAME = Pattern.compile("\\w{2,16}"), COSMETIC = Pattern.compile("[A-Za-z0-9 ._'-]{1,24}");
	private final StringBuilder search = new StringBuilder(), level = new StringBuilder(), xp = new StringBuilder(), tier = new StringBuilder(), cosmetic = new StringBuilder();
	private String asked = "", chosen;
	private long askedAt;

	/** Picks a person, for the tests. */
	public void select(String name) {
		chosen = name;
	}

	@Override
	public String title() {
		return "Developer";
	}

	@Override
	public String words() {
		return "rang vip supporter nucleus co-creator creator beta ideen rank level xp tier premium admin";
	}

	@Override
	public void opened() {
		asked = "";
		Relay.askPeople("");
	}

	/** Name colour of a rank, the same as in the game. */
	static int color(int rank) {
		return rank >= 1 && rank < Badge.COLORS.length ? Badge.COLORS[rank] : rank == Badge.DEVELOPER ? 0xFF8FE3FF : Theme.TEXT;
	}

	static String rankName(int rank) {
		return rank >= 1 && rank < Badge.RANKS.length ? Badge.RANKS[rank] : rank == Badge.DEVELOPER ? "Developer" : "No rank";
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		float lw = Math.clamp(w * 0.36f, 170, 260), rx = x + lw + 12, rw = w - lw - 12;
		// ---- left: search and list ----
		u.line(Ui.id("dev-search", 0), search, T.t("Search by name"), x, y, lw, 22);
		String q = search.toString().strip();
		long now = System.nanoTime();
		if (!q.equals(asked) && now - askedAt > 250_000_000L) {
			asked = q;
			askedAt = now;
			Relay.askPeople(q);
		}
		List<Relay.Person> list = new ArrayList<>(Relay.people);
		if (NAME.matcher(q).matches() && list.stream().noneMatch(p -> p.name().equalsIgnoreCase(q))) list.add(0, new Relay.Person(q, false, 0, 0, 0, 0, false, false, "")); // somebody the relay has not seen yet
		float top = y + 30, area = h - 30, rowH = 30;
		float off = u.scroll(Ui.id("dev-people", 0), x, top, lw, area, list.size() * rowH);
		u.scissor(x, top, lw, area);
		for (int i = 0; i < list.size(); i++) {
			var p = list.get(i);
			float ry = top + i * rowH - off;
			if (ry > top + area || ry < top - rowH) continue;
			boolean sel = p.name().equalsIgnoreCase(chosen);
			u.rect(x, ry, lw - 7, rowH - 3, Theme.R, Theme.wash(sel ? 0x26 : 0x0E));
			if (sel) u.ring(x, ry, lw - 7, rowH - 3, Theme.R, 1.1f, color(p.rank()));
			u.rect(x + 9, ry + 10, 6, 6, 3, p.online() ? Theme.GOOD : Theme.FAINT);
			String right = p.level() > 0 ? T.t("Lv") + " " + p.level() : "";
			float rwid = u.width(SdfFont.TEXT, right, 8) + (p.beta() ? 28 : 0);
			u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, p.name(), 10, lw - 7 - 24 - rwid - 12), x + 22, ry + 5, 10, color(p.rank()));
			u.text(SdfFont.TEXT, p.rank() == 0 ? "" : T.t(rankName(p.rank())), x + 22, ry + 17, 7.5f, Theme.FAINT);
			if (!right.isEmpty()) u.text(SdfFont.TEXT, right, x + lw - 7 - 8 - u.width(SdfFont.TEXT, right, 8), ry + 6, 8, Theme.MUTED);
			if (p.beta()) Badge.pill(u, x + lw - 7 - 8 - Badge.PILL_W, ry + 14, Badge.PILL_H);
			if (u.hot(Ui.id("dev-pick" + p.name(), 0), x, ry, lw - 7, rowH - 3)) chosen = p.name();
		}
		u.endScissor();
		if (list.isEmpty()) u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t("Nobody found. The player does not have to be online."), 9, lw), x, top + 6, 9, Theme.FAINT);
		// ---- right: the chosen person ----
		u.rect(rx - 6, y, 1, h, 0, Theme.wash(0x18));
		if (chosen == null) {
			u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t("Pick a person on the left. Ranks change looks only, never the game."), 9.5f, rw - 8), rx + 4, y + 6, 9.5f, Theme.MUTED);
			return;
		}
		var found = Relay.people.stream().filter(p -> p.name().equalsIgnoreCase(chosen)).findFirst();
		var p = found.orElse(new Relay.Person(chosen, false, 0, 0, 0, 0, false, false, ""));
		boolean known = found.isPresent();
		u.rect(rx + 2, y + 5, 8, 8, 4, p.online() ? Theme.GOOD : Theme.FAINT);
		u.text(SdfFont.BOLD, u.fit(SdfFont.BOLD, p.name(), 14, rw - 140), rx + 18, y + 2, 14, color(p.rank()));
		u.right(SdfFont.TEXT, T.t(p.online() ? "Online" : "Offline") + "  -  " + T.t(rankName(p.rank())) + (p.beta() ? "  -  BETA" : ""), rx + rw - 4, y + 6, 8.5f, Theme.MUTED);
		float cy = y + 24;
		String stats = known ? T.t("Level") + " " + p.level() + "   XP " + p.xp() + "   " + T.t("Tier") + " " + p.tier() + "   " + T.t("Premium") + " " + T.t(p.premium() || !p.discord().isEmpty() ? "on" : "off") : T.t("Not in the relay yet. A change creates the entry.");
		u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, stats, 9, rw - 8), rx + 4, cy, 9, Theme.TEXT);
		u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, "Discord: " + (p.discord().isEmpty() ? T.t("not linked") : "@" + p.discord()), 9, rw - 8), rx + 4, cy + 13, 9, Theme.MUTED);
		cy += 34;
		// rank
		u.text(SdfFont.BOLD, T.t("Rank"), rx + 4, cy, 9.5f, Theme.TEXT);
		cy += 14;
		if (p.rank() == Badge.DEVELOPER) {
			u.text(SdfFont.TEXT, T.t("The maker of the client cannot be changed."), rx + 4, cy + 5, 9, Theme.FAINT);
		} else {
			int n = Badge.RANKS.length; // None plus every rank
			float bw = (rw - (n - 1) * 4) / n;
			for (int k = 0; k < n; k++) {
				String label = k == 0 ? T.t("None") : Badge.RANKS[k];
				if (u.button("dev-rank" + k, u.fit(SdfFont.BOLD, label, 9, bw - 8), rx + k * (bw + 4), cy, bw, 22, p.rank() == k) && p.rank() != k) Relay.setRank(p.name(), k);
			}
		}
		cy += 26;
		String info = Badge.INFO[Math.clamp(p.rank(), 0, Badge.INFO.length - 1)];
		if (!info.isEmpty()) u.wrap(SdfFont.TEXT, T.t(info), rx + 4, cy, 8, rw - 8, 10, Theme.FAINT);
		cy += 24;
		// numbers
		boolean okLevel = level.toString().matches("\\d{1,3}") && Integer.parseInt(level.toString()) >= 1 && Integer.parseInt(level.toString()) <= 500;
		boolean okXp = xp.toString().matches("\\d{1,6}") && Integer.parseInt(xp.toString()) > 0 && Integer.parseInt(xp.toString()) <= 100000;
		boolean okTier = tier.toString().matches("\\d{1,3}") && Integer.parseInt(tier.toString()) <= Progress.TIERS;
		float fw = Math.min(110, rw - 190);
		if (row(u, "dev-level", T.t("Level"), level, "1 - 500", rx, rw, cy, fw, okLevel, T.t("Set"), null)) Relay.admin(p.name(), "level", level.toString());
		cy += 28;
		if (row(u, "dev-xp", "XP", xp, "1 - 100000", rx, rw, cy, fw, okXp, T.t("Add"), T.t("Remove"))) Relay.admin(p.name(), "xp", xp.toString());
		else if (okXp && lastB) Relay.admin(p.name(), "xp", "-" + xp);
		cy += 28;
		if (row(u, "dev-tier", T.t("Pass tier"), tier, "0 - " + Progress.TIERS, rx, rw, cy, fw, okTier, T.t("Set"), null)) Relay.admin(p.name(), "tier", tier.toString());
		cy += 30;
		// switches
		u.text(SdfFont.TEXT, T.t("Premium track"), rx + 4, cy + 1, 9.5f, Theme.TEXT);
		u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, p.discord().isEmpty() ? "" : T.t("also on through the linked Discord"), 8, rw - 150), rx + 130, cy + 2, 8, Theme.FAINT);
		if (u.toggle(Ui.id("dev-premium", 0), p.premium(), rx + rw - 34, cy)) Relay.admin(p.name(), "premium", p.premium() ? "0" : "1");
		cy += 24;
		u.text(SdfFont.TEXT, T.t("Beta tester"), rx + 4, cy + 1, 9.5f, Theme.TEXT);
		if (u.toggle(Ui.id("dev-beta", 0), p.beta(), rx + rw - 34, cy)) Relay.admin(p.name(), "beta", p.beta() ? "0" : "1");
		cy += 28;
		// cosmetic
		boolean okCos = COSMETIC.matcher(cosmetic.toString().strip()).matches();
		u.text(SdfFont.TEXT, T.t("Unlock a cosmetic by name"), rx + 4, cy, 9, Theme.MUTED);
		cy += 13;
		boolean enter = u.line(Ui.id("dev-cosmetic", 0), cosmetic, T.t("Name, for example Nebula"), rx, cy, rw - 96, 22);
		if ((u.button("dev-unlock", T.t("Unlock"), rx + rw - 90, cy, 90, 22, okCos) || enter) && okCos) {
			Relay.admin(p.name(), "unlock", cosmetic.toString().strip());
			cosmetic.setLength(0);
		}
		// search list of the real rewards: a click puts the shown name into the field
		String qq = cosmetic.toString().strip().toLowerCase(java.util.Locale.ROOT);
		int shown = 0;
		cy += 26;
		for (var r : Progress.rewards()) {
			String shownName = dev.fgf.ui.BattlePassPage.name(r);
			if (!qq.isEmpty() && !shownName.toLowerCase(java.util.Locale.ROOT).contains(qq) && !r.name().toLowerCase(java.util.Locale.ROOT).contains(qq)) continue;
			if (shown >= 4 || qq.isEmpty() && shown >= 4) break;
			if (u.button("dev-pick-" + shown, shownName + "  (" + r.type() + ")", rx, cy, rw, 18, false) && shownName.length() <= 24) {
				cosmetic.setLength(0);
				cosmetic.append(shownName);
			}
			cy += 20;
			shown++;
		}
	}

	/** Label, number field and one or two buttons. Returns true when the first button (or Enter) fired. The second button is read with last(). */
	private boolean row(Ui u, String key, String label, StringBuilder value, String hint, float rx, float rw, float cy, float fw, boolean ok, String first, String second) {
		u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, label, 9.5f, 90), rx + 4, cy + 5, 9.5f, Theme.TEXT);
		boolean enter = u.line(Ui.id(key, 0), value, hint, rx + 96, cy, fw, 22);
		float bx = rx + 96 + fw + 8, bw = Math.min(80, (rx + rw - bx - 4) / (second == null ? 1 : 2));
		boolean hit = u.button(key + "-a", first, bx, cy, bw, 22, ok);
		if (second != null) lastB = u.button(key + "-b", second, bx + bw + 4, cy, bw, 22, false);
		else lastB = false;
		return (hit || enter) && ok;
	}

	private boolean lastB;
}
