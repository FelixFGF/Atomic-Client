package dev.fgf.social;

import dev.fgf.FgfClient;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import dev.fgf.look.Wear;
import dev.fgf.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.Entity;

import java.util.UUID;

/** Atom in front of the names of Atomic users. FelixFGF has an own badge and name colour. */
public final class Badge extends Module {
	public static final int DEVELOPER = 9;
	public static final String[] RANKS = {"", "Supporter", "VIP", "Nucleus", "Co-Creator", "Creator"};
	/** What each rank gives, same length as RANKS; the developer page reads it, and a test keeps the three lists together. */
	public static final String[] INFO = {"", "Own cape, spark over the head and teal name", "Everything of Supporter, plus gold cape, crown and golden name", "Everything of VIP, plus the cape of the inner circle and orbiting lights", "Has a say in what comes next: own sign, cape and idea bulb", "Creator of the programme: own cape and orange name"};
	/** The sign of the beta testers is a pill of the client: blue, with the atom and BETA, no text prefix that could be taken for a rank of the server. */
	public static final String BETA_TIP = "Atomic Client beta tester";
	public static final float PILL_W = 25, PILL_H = 9;
	public static final int[] COLORS = {0xFFFFFFFF, 0xFF5AD1B0, 0xFFF2BB4A, 0xFFFF7A9C, 0xFF6FB8FF, 0xFFFF9F4A};
	private static final FontDescription FONT = new FontDescription.Resource(FgfClient.id("badge"));
	public static Badge module;
	private final Setting.Bool friends = bool("friends", "Mark friends", true), own = bool("own_name", "My own name in third person", true);
	private static final int COLOR = 0x8FE3FF;

	public Badge() {
		super("badge", "Atomic badge", Category.SOCIAL, Cost.NONE, Risk.SAFE, true, "A small atom in front of the name shows who uses Atomic Client. Only you and other Atomic users see it. It always stays on, so everybody can trust it.");
		module = this;
		fixed = true;
	}

	/** Name checked by the relay, for yourself the name of your account. */
	private static String user(UUID id) {
		var u = Minecraft.getInstance().getUser();
		return id.equals(u.getProfileId()) ? u.getName() : Relay.USERS.get(id);
	}

	/** 0 nobody special, 1 Supporter, 2 VIP, 3 Nucleus, 4 Co-Creator (brings ideas and has a say in the client), 9 the maker of the client. The relay decides. */
	public static int rank(UUID id) {
		var u = Minecraft.getInstance().getUser();
		if (id.equals(u.getProfileId())) return Relay.rank; // only what the relay said: a name alone gives nothing
		return Relay.RANK.getOrDefault(id, 0);
	}

	public static boolean owner(UUID id) {
		return rank(id) == DEVELOPER;
	}

	/** Vanilla hides the own name. During an emote it stays hidden, nothing may cover the scene. */
	public static boolean showOwn(Entity e) {
		var mc = Minecraft.getInstance();
		return module != null && module.on() && module.own.v && e == mc.player && !mc.options.getCameraType().isFirstPerson() && Minecraft.renderNames() && !e.isInvisible() && !e.isSpectator()
				&& !e.isVehicle() && !hiddenByServer(e) // servers with own name plates hang them on the player or hide the name with a team, a second one would double it
				&& Wear.own.emote.isEmpty() && !dev.fgf.look.Finale.active() && !dev.fgf.look.Crown.active();
	}

	private static boolean hiddenByServer(Entity e) {
		var team = e.getTeam();
		return team != null && (team.getNameTagVisibility() == net.minecraft.world.scores.Team.Visibility.NEVER || team.getNameTagVisibility() == net.minecraft.world.scores.Team.Visibility.HIDE_FOR_OWN_TEAM);
	}

	public static Component mark(UUID id, Component c, boolean overHead) {
		c = Tiers.mark(id, c, overHead);
		if (module == null) return c;
		boolean friend = module.friends.v && Relay.FRIENDS.containsKey(id), known = user(id) != null;
		if (!friend && !known) return c;
		var out = Component.empty();
		if (known) out.append(Component.literal("\uE0F1 ").withStyle(Style.EMPTY.withFont(FONT).withColor(owner(id) ? Theme.logo & 0xFFFFFF : COLOR)));
		if (owner(id)) out.append(Component.literal("\uE0F2 ").withStyle(Style.EMPTY.withFont(FONT).withColor(0xFFC447)));
		int r = ranks(id);
		if (r > 0) out.append(Component.literal((char) (0xE0F2 + Math.min(r, 4)) + " ").withStyle(Style.EMPTY.withFont(FONT).withColor(COLORS[r] & 0xFFFFFF)));
		if (known && Progress.betaOf(user(id))) out.append(Component.literal("\uE0F7 ").withStyle(Style.EMPTY.withFont(FONT).withColor(0xFFFFFF).withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(Component.literal(T.t(BETA_TIP))))));
		if (friend) out.append(Component.literal("★ ").withStyle(Style.EMPTY.withColor(0xE9C46A)));
		if (owner(id)) out.append(Component.literal(c.getString()).withStyle(Style.EMPTY.withColor(0x8FE3FF)));
		else if (r > 0) out.append(Component.literal(c.getString()).withStyle(Style.EMPTY.withColor(COLORS[r] & 0xFFFFFF)));
		else out.append(c);
		return out;
	}

	/** The pill in a menu, h high. Returns its width. */
	public static float pill(dev.fgf.ui.Draw u, float x, float y, float h) {
		float w = h * PILL_W / PILL_H;
		dev.fgf.ui.Art.draw(u, "font/badge_beta", x, y, w, h, 0, 0xFFFFFFFF);
		return w;
	}

	private static int ranks(UUID id) {
		int r = rank(id);
		return r > 0 && r < COLORS.length ? r : 0;
	}
}
