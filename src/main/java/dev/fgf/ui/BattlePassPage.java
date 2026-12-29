package dev.fgf.ui;

import dev.fgf.core.T;
import dev.fgf.social.Progress;

import java.util.List;

/** Season tier, level and the rewards of the pass. Everything shown comes from the relay and the catalog, nothing is bought here. */
public final class BattlePassPage implements Page {
	private static final int ACCENT = 0xFF00C8FF, CREATOR = 0xFFFF9F4A;
	private static final long EPOCH = java.time.LocalDate.of(2026, 12, 1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(), SEASON = 60L * 86_400_000;
	private boolean premium;

	@Override
	public String title() {
		return "Battle Pass";
	}

	@Override
	public String words() {
		return "season tier level rewards xp pass premium";
	}

	/** Pure: how far the tier bar is filled, 0 to 1, over 50 tiers. */
	static float fill(int tier, int seasonXp) {
		return tier >= 50 ? 1 : (tier + (seasonXp % 100) / 100f) / 50f;
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		var me = Progress.self();
		long now = System.currentTimeMillis(), left = Math.max(0, (long) Math.ceil((EPOCH + (Math.floorDiv(now - EPOCH, SEASON) + 1) * SEASON - now) / 86_400_000.0));
		u.text(SdfFont.BOLD, T.t("Season") + " " + (Math.floorDiv(now - EPOCH, SEASON) + 1), x, y, 15, Theme.TEXT);
		u.text(SdfFont.TEXT, left + " " + T.t("days left"), x, y + 20, 9.5f, Theme.MUTED);
		String lv = T.t("Level") + " " + Math.max(1, me.level());
		u.text(SdfFont.BOLD, lv, x + w - u.width(SdfFont.BOLD, lv, 15), y, 15, ACCENT);
		float next = 25f * Math.max(1, me.level()) * Math.max(1, me.level()), here = 25f * (Math.max(1, me.level()) - 1) * (Math.max(1, me.level()) - 1);
		String xp = me.xp() + " XP";
		u.text(SdfFont.TEXT, xp, x + w - u.width(SdfFont.TEXT, xp, 9.5f), y + 20, 9.5f, Theme.MUTED);
		float by = y + 42;
		u.rect(x, by, w, 14, 7, Theme.wash(0x24));
		u.rect(x, by, Math.max(14, w * fill(me.tier(), me.seasonXp())), 14, 7, ACCENT);
		String tier = T.t("Tier") + " " + me.tier() + " / 50";
		u.text(SdfFont.BOLD, tier, x + 8, by + 3, 8, 0xFF06141B);
		u.rect(x, by + 20, w * Math.clamp((me.xp() - here) / Math.max(1, next - here), 0, 1), 3, 1.5f, Theme.alpha(ACCENT, 0.6f));
		String flag = T.t("Premium") + ": " + T.t(me.premium() ? "On" : "Off");
		float ty = by + 34;
		if (u.button("pass-free", T.t("Free"), x, ty, 90, 22, !premium)) premium = false;
		if (u.button("pass-premium", T.t("Premium"), x + 96, ty, 90, 22, premium)) premium = true;
		u.text(SdfFont.TEXT, flag, x + w - u.width(SdfFont.TEXT, flag, 9), ty + 6, 9, Theme.MUTED);
		List<Progress.Reward> shown = Progress.rewards().stream().filter(r -> r.premium() == premium).sorted(java.util.Comparator.comparingInt(Progress.Reward::tier)).toList();
		float top = ty + 32, area = h - (top - y);
		if (shown.isEmpty()) {
			u.wrap(SdfFont.TEXT, T.t("No rewards are published for this track yet. Your XP counts anyway."), x, top, 9.5f, w, 14, Theme.MUTED);
			return;
		}
		float row = 38, off = u.scroll(Ui.id("pass-list", premium ? 1 : 0), x, top, w, area, shown.size() * row);
		u.scissor(x, top, w, area);
		for (int i = 0; i < shown.size(); i++) {
			var r = shown.get(i);
			float cy = top + i * row - off;
			boolean open = Progress.reached(r, me.tier(), me.premium());
			u.rect(x, cy, w - 8, row - 4, 5, Theme.wash(open ? 0x1A : 0x0E));
			u.text(SdfFont.BOLD, String.valueOf(r.tier()), x + 12, cy + 9, 13, open ? ACCENT : Theme.MUTED);
			u.text(SdfFont.BOLD, T.t(r.name()), x + 50, cy + 6, 10.5f, open ? Theme.TEXT : Theme.MUTED);
			u.text(SdfFont.TEXT, T.t(r.type()), x + 50, cy + 20, 8.5f, Theme.MUTED);
			if (open) Icons.draw(u, "check", x + w - 34, cy + 9, 13, Theme.GOOD);
			else {
				Icons.draw(u, "lock", x + w - 34, cy + 9, 13, Theme.MUTED);
				String need = T.t("Tier") + " " + r.tier() + (r.premium() ? " + " + T.t("Premium") : "");
				u.text(SdfFont.TEXT, need, x + w - 44 - u.width(SdfFont.TEXT, need, 8.5f), cy + 11, 8.5f, Theme.MUTED);
			}
		}
		u.endScissor();
	}
}
