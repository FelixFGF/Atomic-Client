package dev.fgf.social;

import dev.fgf.core.Config;
import dev.fgf.core.T;
import dev.fgf.ui.Page;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Pick a friend, pick a pack, send. */
public final class SharePage implements Page {
	private record Row(String kind, String name, Path file, long size) {
	}

	private UUID friend;
	private List<Row> rows = List.of();
	private long read;

	@Override
	public String title() {
		return "Share";
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		var online = Relay.FRIENDS.values().stream().filter(Relay.Friend::online).toList();
		if (online.isEmpty()) {
			u.wrap(SdfFont.TEXT, T.t(Relay.connected() ? "No friend is online right now." : Relay.state) + " " + T.t("Here you send resource packs, shader packs and your profile to a friend."), x, y, 10, w - 20, 15, Theme.MUTED);
			return;
		}
		if (online.stream().noneMatch(f -> f.id().equals(friend))) friend = online.getFirst().id();
		if (System.nanoTime() - read > 3_000_000_000L) {
			read = System.nanoTime();
			List<Row> r = new ArrayList<>();
			r.add(new Row("profile", Config.profile(), null, 0));
			for (String k : new String[]{"pack", "shader"}) for (Path p : Share.files(k)) try {
				r.add(new Row(k, p.getFileName().toString(), p, Files.size(p)));
			} catch (java.io.IOException e) {
				// gone in the meantime
			}
			rows = r;
		}
		u.text(SdfFont.BOLD, T.t("To"), x, y, 11, Theme.TEXT);
		float fy = y + 20;
		for (var f : online) {
			if (u.button("share-to" + f.id(), f.name(), x, fy, 150, 24, f.id().equals(friend))) friend = f.id();
			fy += 28;
		}
		float lx = x + 170, lw = w - 170;
		u.text(SdfFont.BOLD, T.t("What"), lx, y, 11, Theme.TEXT);
		if (!Share.status.isEmpty()) {
			u.right(SdfFont.TEXT, Share.status + "  " + Math.round(Share.progress * 100) + " %", lx + lw - 8, y + 1, 9.5f, Theme.accent);
			u.rect(lx, y + 15, (lw - 8) * Math.min(1, Share.progress), 2, 1, Theme.accent);
		}
		float ry = y + 20, area = h - 20, off = u.scroll(Ui.id("share", 0), lx, ry, lw, area, rows.size() * 34);
		u.scissor(lx, ry, lw, area);
		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			float yy = ry + i * 34 - off;
			u.rect(lx, yy, lw - 8, 30, Theme.R, Theme.wash(0x12));
			u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, r.name, 10, lw - 260), lx + 12, yy + 9, 10, Theme.TEXT);
			String kind = T.t(r.kind.equals("pack") ? "Resource pack" : r.kind.equals("shader") ? "Shader pack" : "Profile");
			u.right(SdfFont.TEXT, r.size > 0 ? kind + ", " + Math.max(1, r.size >> 20) + " MB" : kind, lx + lw - 100, yy + 10, 9, Theme.MUTED);
			if (u.button("share-send" + i, T.t("Send"), lx + lw - 88, yy + 5, 72, 20, true)) Share.offer(friend, r.kind, r.file);
		}
		u.endScissor();
	}
}
