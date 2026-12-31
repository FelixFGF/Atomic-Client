package dev.fgf.core;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.fgf.hud.HudEditor;
import dev.fgf.hud.Waypoints;
import dev.fgf.look.Emotes;
import dev.fgf.setup.Presets;
import dev.fgf.social.Relay;
import dev.fgf.ui.OverlayScreen;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

/** /atomic: shortcuts in the chat. They run on this PC only, the server never sees them. */
public final class AtomicCommand {
	private static final String[] PRESETS = {"pvp", "fps", "pretty", "minimal", "undo"};
	/** Screens open one tick later, the chat closes itself after the command. */
	private static Supplier<Screen> next;

	private AtomicCommand() {
	}

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(build()));
	}

	public static void tick() {
		var mc = Minecraft.getInstance();
		if (next == null || mc.screen != null) return;
		Screen s = next.get();
		next = null;
		mc.setScreen(s);
	}

	private static int open(Supplier<Screen> s) {
		next = s;
		return 1;
	}

	private static int say(FabricClientCommandSource to, String s) {
		to.sendFeedback(Component.literal(s));
		return 1;
	}

	private static SuggestionProvider<FabricClientCommandSource> list(Supplier<Stream<String>> all) {
		return (c, b) -> {
			all.get().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(b.getRemainingLowerCase())).forEach(b::suggest);
			return b.buildFuture();
		};
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> page(String name, Category c, String title) {
		return literal(name).executes(x -> open(() -> OverlayScreen.at(null, c, title)));
	}

	private static int puppet(FabricClientCommandSource to, boolean on) {
		Module m = Modules.get("puppet");
		m.setEnabled(false); // a new one stands in front of you again
		m.setEnabled(on);
		return say(to, T.t(on ? "The dummy stands in front of you. /atomic dummy off removes it." : "The dummy is gone."));
	}

	private static int toggle(FabricClientCommandSource to, String id, Boolean on) {
		Module m = Modules.get(id);
		if (m == null) {
			to.sendError(Component.literal(T.t("There is no setting with this name") + ": " + id));
			return 0;
		}
		m.setEnabled(on == null ? !m.enabled() : on);
		Config.save();
		return say(to, T.t(m.name) + " " + T.t(m.enabled() ? "on" : "off"));
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> build() {
		SuggestionProvider<FabricClientCommandSource> modules = list(() -> Modules.all().stream().map(m -> m.id));
		return literal("atomic")
				.executes(c -> open(() -> new OverlayScreen(null)))
				.then(literal("help").executes(c -> say(c.getSource(), "/atomic " + String.join(", ", "settings", "hud", "dummy", "wardrobe", "friends", "add <name>", "presets", "preset <name>", "toggle <id>", "on <id>", "off <id>", "emote <id>", "waypoint <name>", "waypoints", "profile <name>", "keys", "mods"))))
				.then(literal("settings").executes(c -> open(() -> new OverlayScreen(null))))
				.then(literal("hud").executes(c -> open(() -> new HudEditor(null))))
				.then(page("wardrobe", Category.COSMETICS, "Wardrobe")).then(page("friends", Category.SOCIAL, "Friends")).then(page("waypoints", Category.HUD, "Waypoints"))
				.then(page("presets", Category.PROFILES, "Presets and profiles")).then(page("keys", Category.KEYS, "Keys")).then(page("mods", Category.MODS, "Mods"))
				.then(literal("dummy").executes(c -> puppet(c.getSource(), !Modules.get("puppet").enabled()))
						.then(literal("on").executes(c -> puppet(c.getSource(), true)))
						.then(literal("off").executes(c -> puppet(c.getSource(), false))))
				.then(literal("add").then(argument("name", StringArgumentType.word()).suggests(list(() -> Minecraft.getInstance().getConnection() == null ? Stream.empty() : Minecraft.getInstance().getConnection().getOnlinePlayers().stream().map(p -> p.getProfile().name())))
						.executes(c -> {
							if (!Relay.connected()) return say(c.getSource(), T.t(Relay.state));
							Relay.request(StringArgumentType.getString(c, "name"));
							return 1;
						})))
				.then(literal("preset").then(argument("name", StringArgumentType.word()).suggests(list(() -> Stream.of(PRESETS))).executes(c -> {
					int i = java.util.List.of(PRESETS).indexOf(StringArgumentType.getString(c, "name").toLowerCase(Locale.ROOT));
					if (i < 0) {
						c.getSource().sendError(Component.literal(String.join(", ", PRESETS)));
						return 0;
					}
					if (i == 4) {
						Presets.back();
						Config.save();
						return say(c.getSource(), T.t("Everything is back to how it was before."));
					}
					Presets.undo();
					Presets.apply(i);
					Config.save();
					return say(c.getSource(), T.t("Preset") + ": " + T.t(Presets.ALL[i].name()));
				})))
				.then(literal("toggle").then(argument("id", StringArgumentType.word()).suggests(modules).executes(c -> toggle(c.getSource(), StringArgumentType.getString(c, "id"), null))))
				.then(literal("on").then(argument("id", StringArgumentType.word()).suggests(modules).executes(c -> toggle(c.getSource(), StringArgumentType.getString(c, "id"), true))))
				.then(literal("off").then(argument("id", StringArgumentType.word()).suggests(modules).executes(c -> toggle(c.getSource(), StringArgumentType.getString(c, "id"), false))))
				.then(literal("emote").then(argument("id", StringArgumentType.word()).suggests(list(() -> Emotes.ALL.stream().map(e -> e.id))).executes(c -> {
					String id = StringArgumentType.getString(c, "id");
					if (Emotes.ALL.stream().noneMatch(e -> e.id.equals(id))) return say(c.getSource(), T.t("There is no emote with this name") + ": " + id);
					Emotes.play(id);
					return 1;
				})))
				.then(literal("waypoint").then(argument("name", StringArgumentType.greedyString()).executes(c -> {
					Waypoints.add(StringArgumentType.getString(c, "name"), c.getSource().getPlayer().blockPosition());
					return 1;
				})))
				.then(literal("profile").then(argument("name", StringArgumentType.greedyString()).suggests(list(() -> Config.profiles().stream())).executes(c -> {
					String n = StringArgumentType.getString(c, "name");
					if (!Config.profiles().contains(n)) return say(c.getSource(), T.t("There is no profile with this name") + ": " + n);
					Config.useProfile(n);
					return say(c.getSource(), T.t("Profile") + ": " + Config.profile());
				})));
	}
}
