package dev.fgf.ui;

import dev.fgf.core.T;
import dev.fgf.social.Quests;
import dev.fgf.social.Relay;

/** Today's quests and how the rewards of the Atomic Journey are earned. */
public final class QuestPage implements Page {
	@Override
	public String title() {
		return "Quests";
	}

	@Override
	public String words() {
		return "quest task daily xp journey reward how aufgabe belohnung";
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		u.text(SdfFont.BOLD, T.t("Today's quests"), x, y, 14, Theme.TEXT);
		float cy = y + 24;
		for (int i : Quests.of(Quests.today())) {
			var q = Quests.quest(i);
			int got = Quests.progress(i);
			boolean done = Quests.paid(i);
			u.rect(x, cy, w, 40, 8, Theme.wash(0x14));
			u.text(SdfFont.BOLD, T.t(q.name()), x + 12, cy + 8, 10, Theme.TEXT);
			u.right(SdfFont.BOLD, done ? T.t("Done") : "+" + Quests.XP + " XP", x + w - 12, cy + 8, 10, done ? Theme.GOOD : Theme.accent);
			u.rect(x + 12, cy + 26, w - 100, 6, 3, Theme.wash(0x24));
			u.rect(x + 12, cy + 26, Math.max(6, (w - 100) * got / q.goal()), 6, 3, done ? Theme.GOOD : Theme.accent);
			u.right(SdfFont.TEXT, got + " / " + q.goal() + q.unit(), x + w - 12, cy + 23, 8, Theme.MUTED);
			cy += 46;
		}
		u.text(SdfFont.BOLD, T.t("How you get rewards"), x, cy + 8, 11, Theme.TEXT);
		u.wrap(SdfFont.TEXT, T.t("Earn XP by playing, finishing quests, defeating mobs and writing on the Discord server. Every 500 XP is one tier of the Atomic Journey. Open the Journey tab and claim what you reached."), x, cy + 26, 9.5f, w, 14, Theme.MUTED);
		if (!Relay.connected()) u.text(SdfFont.TEXT, T.t("XP counts while you are connected to Atomic friends."), x, cy + 72, 9, Theme.BAD);
	}
}
