package dev.fgf.ui;

import dev.fgf.core.Module;
import dev.fgf.core.Modules;
import dev.fgf.core.T;

/** Switches in plain words. Each line leads to all settings of its module. */
public final class SwitchPage implements Page {
	private final String title, words;
	private final String[][] list;

	/** list: module id, name in plain words, what it does. */
	public SwitchPage(String title, String words, String[]... list) {
		this.title = title;
		this.words = words;
		this.list = list;
	}

	@Override
	public String title() {
		return title;
	}

	@Override
	public String words() {
		return words;
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		rows(u, list, x, y, w, h);
	}

	public static void rows(Ui u, String[][] list, float x, float y, float w, float h) {
		int n = 0;
		for (String[] l : list) if (Modules.get(l[0]) != null) n++;
		float off = u.scroll(Ui.id("switches" + list[0][0], 0), x, y, w, h, n * 36), ry = y - off;
		u.scissor(x, y, w, h);
		for (String[] l : list) {
			Module m = Modules.get(l[0]);
			if (m == null) continue;
			boolean over = u.over(x, ry, w - 6, 34) && u.over(x, y, w, h);
			if (over) u.rect(x, ry, w - 6, 34, Theme.R, Theme.wash(0x16));
			u.rect(x + 8, ry + 35, w - 22, 0.8f, 0, Theme.wash(0x18));
			u.text(SdfFont.BOLD, T.t(l[1]), x + 10, ry + 5, 10.3f, m.enabled() ? Theme.TEXT : Theme.MUTED);
			u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t(l[2]), 8.3f, w - 260), x + 10, ry + 19, 8.3f, Theme.FAINT);
			if (m.cost == Module.Cost.HIGH || m.cost == Module.Cost.MEDIUM) u.right(SdfFont.TEXT, T.t(m.cost == Module.Cost.HIGH ? "Costs many FPS" : "Costs some FPS"), x + w - 134, ry + 12, 8, Theme.WARN);
			if (u.toggle(Ui.id("effect" + l[0], 0), m.enabled(), x + w - 46, ry + 10)) m.setEnabled(!m.enabled());
			else if (u.button("effect-more" + l[0], T.t("Adjust"), x + w - 124, ry + 7, 66, 20, false)) {
				OverlayScreen.show(m);
				break;
			}
			ry += 36;
		}
		u.endScissor();
	}
}
