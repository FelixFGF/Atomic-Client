package dev.fgf.social;

import dev.fgf.core.Permission;
import dev.fgf.core.T;
import dev.fgf.ui.Page;
import dev.fgf.ui.SdfFont;
import dev.fgf.ui.Theme;
import dev.fgf.ui.Toasts;
import dev.fgf.ui.Ui;

/** Open the own world and invite friends with one click. */
public final class HostPage implements Page {
	@Override
	public String title() {
		return "My world";
	}

	/** How many, which mode, how hard, commands and who: the same before and after opening. */
	private static void settings(Ui u, float x, float y, float w) {
		Host host = Host.module;
		boolean changed = false;
		for (var s : new dev.fgf.core.Setting.Choice[]{host.slots, host.mode, host.difficulty, host.who()}) {
			u.text(SdfFont.TEXT, T.t(s.name), x, y + 4, 9.5f, Theme.TEXT);
			int to = u.choice(Ui.id("host-" + s.id, 0), s.options, s.v, x + 150, y, Math.min(190, w - 150));
			if (to >= 0 && to != s.v) {
				s.v = to;
				changed = true;
			}
			y += 25;
		}
		u.text(SdfFont.TEXT, T.t(host.commands().name), x, y + 4, 9.5f, Theme.TEXT);
		if (u.toggle(Ui.id("host-commands", 0), host.commands().v, x + 150, y + 3)) {
			host.commands().v = !host.commands().v;
			changed = true;
		}
		y += 22;
		u.text(SdfFont.TEXT, T.t(host.voice.name), x, y + 4, 9.5f, Theme.TEXT);
		if (!Host.voiceMod()) u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, T.t("Needs the mod Simple Voice Chat on both sides"), 8.6f, w - 150), x + 150, y + 4, 8.6f, Theme.FAINT);
		else if (u.toggle(Ui.id("host-voice", 0), host.voice.v, x + 150, y + 3)) {
			host.voice.v = !host.voice.v;
			changed = true;
		}
		if (changed) {
			dev.fgf.core.Config.save();
			Host.apply();
		}
	}

	@Override
	public void draw(Ui u, float x, float y, float w, float h) {
		if (!Permission.HOST.granted()) {
			u.wrap(SdfFont.TEXT, T.t(Permission.HOST.what) + " " + T.t(Permission.HOST.where), x, y, 10, w - 20, 15, Theme.MUTED);
			if (u.button("host-allow", T.t("Allow"), x, y + 62, 110, 26, true)) Permission.HOST.set(true);
			return;
		}
		if (!Host.possible()) {
			u.wrap(SdfFont.TEXT, T.t("Open one of your single player worlds first. Then you can invite friends here."), x, y, 10, w - 20, 15, Theme.MUTED);
			return;
		}
		u.circle(x + 4, y + 11, 3.2f, Host.active() ? Theme.GOOD : Theme.FAINT);
		u.text(SdfFont.TEXT, T.t(Host.active() ? "Your world is open for friends" : "Only you are in this world"), x + 13, y + 5.5f, 10, Theme.TEXT);
		if (!Host.active()) {
			if (u.button("host-start", T.t("Open for friends"), x + w - 150, y, 144, 24, true)) Host.start();
			u.wrap(SdfFont.TEXT, T.t("The world runs on this PC and is open only while you play it. Nobody gets in without your invitation or your yes."), x, y + 34, 9.5f, w - 20, 14, Theme.MUTED);
			settings(u, x, y + 72, w);
			var server = net.minecraft.client.Minecraft.getInstance().getSingleplayerServer();
			if (!server.isPublished() && u.button("host-lan", T.t("Only for the home network"), x, y + 250, 190, 24, false))
				net.minecraft.client.Minecraft.getInstance().setScreen(new net.minecraft.client.gui.screens.ShareToLanScreen(net.minecraft.client.Minecraft.getInstance().screen));
			return;
		}
		if (u.button("host-stop", T.t("Close the world"), x + w - 150, y, 144, 24, false)) Host.stop();
		float pw = 250, fw = w - pw - 20, ry = y + 38;
		settings(u, x, y + h - 160, fw);
		u.text(SdfFont.BOLD, T.t("Invite friends"), x, ry, 11, Theme.TEXT);
		ry += 20;
		var online = Relay.FRIENDS.values().stream().filter(Relay.Friend::online).toList();
		if (online.isEmpty()) u.wrap(SdfFont.TEXT, T.t(Relay.connected() ? "No friend is online right now." : Relay.state), x, ry, 9.5f, fw, 14, Theme.MUTED);
		for (var f : online) {
			u.rect(x, ry, fw, 30, Theme.R, Theme.wash(0x12));
			u.text(SdfFont.BOLD, f.name(), x + 12, ry + 9, 10.5f, Theme.TEXT);
			if (u.button("host-inv" + f.id(), T.t("Invite"), x + fw - 80, ry + 5, 72, 20, true)) {
				Host.invite(f.id());
				Toasts.info(T.t("Invitation sent"));
			}
			ry += 34;
		}
		float px = x + w - pw, py = y + 38;
		u.rect(px, py, pw - 6, h - 38, Theme.R, Theme.wash(0x0E));
		u.text(SdfFont.BOLD, T.t("Your address stays hidden"), px + 12, py + 10, 11, Theme.TEXT);
		u.wrap(SdfFont.TEXT, T.t("Guests never see your IP address and you never see theirs. Everything is encrypted from your game to the game of your friend, the relay cannot read it. Your router stays closed."), px + 12, py + 30, 9.2f, pw - 30, 14, Theme.MUTED);
		var server = net.minecraft.client.Minecraft.getInstance().getSingleplayerServer();
		float gy = py + 130;
		u.text(SdfFont.BOLD, T.t("In your world"), px + 12, gy, 11, Theme.TEXT);
		gy += 18;
		var guests = java.util.List.copyOf(server.getPlayerList().getPlayers()).stream().filter(p -> !server.isSingleplayerOwner(p.nameAndId())).toList();
		if (guests.isEmpty()) u.wrap(SdfFont.TEXT, T.t("No guest yet. Give OP with these buttons or with /op name."), px + 12, gy, 9.2f, pw - 30, 14, Theme.MUTED);
		for (var p : guests) {
			boolean op = server.getPlayerList().getOps().get(p.nameAndId()) != null; // isOp is true for all while commands are on
			u.text(SdfFont.TEXT, u.fit(SdfFont.TEXT, p.nameAndId().name(), 9.5f, pw - 140), px + 12, gy + 5, 9.5f, Theme.TEXT);
			if (u.button("host-op" + p.getUUID(), T.t(op ? "Take OP" : "Give OP"), px + pw - 122, gy, 64, 20, !op)) Host.op(p.nameAndId(), !op);
			if (u.button("host-kick" + p.getUUID(), T.t("Kick"), px + pw - 54, gy, 40, 20, false)) Host.kick(p);
			gy += 24;
		}
	}
}
