package dev.fgf.menu;

import dev.fgf.FgfClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Buttons that other mods hang into the title screen and the Escape menu of the game. Those menus are not shown any more, so the original is
 * set up unseen, everything that is not from the game itself is picked out and drawn as an own button. A click presses the original one.
 */
final class ModButtons {
	record Extra(String name, Runnable press) {
	}

	private ModButtons() {
	}

	/** Words of the game's own buttons start like this. */
	private static boolean vanilla(String key) {
		return key.matches("(menu|options|gui|title|narrator|narration|accessibility|language|advancements|stats|commandBlock|selectWorld|multiplayer|realms|mco|spectatorMenu|text|key|chat|credits_and_attribution)\\..*");
	}

	/** Essential names its picture buttons "<essential_wardrobe>": shown as "Essential Wardrobe". */
	static String readable(String name) {
		if (!name.startsWith("<") || !name.endsWith(">")) return name;
		var out = new StringBuilder();
		for (String word : name.substring(1, name.length() - 1).split("[_:. -]+"))
			if (!word.isEmpty()) out.append(out.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
		return out.toString();
	}

	static List<Extra> of(Supplier<Screen> original, int width, int height) {
		List<Extra> out = new ArrayList<>();
		Minecraft mc = Minecraft.getInstance();
		if (FabricLoader.getInstance().getAllMods().stream().noneMatch(m -> menu(m.getMetadata().getId()))) return out;
		try {
			Screen s = original.get();
			s.init(width, height);
			for (var c : s.children()) {
				if (!(c instanceof AbstractButton b) || !b.active || !b.visible) continue;
				String name = readable(b.getMessage().getString().strip());
				if (name.isEmpty() || b.getMessage().getContents() instanceof TranslatableContents t && vanilla(t.getKey()) || name.startsWith("Copyright")) continue;
				if (out.stream().anyMatch(e -> e.name.equals(name))) continue;
				out.add(new Extra(name, () -> b.onPress(new KeyEvent(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, 0, 0))));
				if (out.size() == 10) break;
			}
		} catch (RuntimeException | LinkageError e) { // the menu of another mod must not take ours down
			FgfClient.LOG.warn("Buttons of other mods could not be read: {}", e.toString());
		}
		settings(out, "essential", "Essential Settings", mc);
		if (FabricLoader.getInstance().isModLoaded("modmenu") && out.stream().noneMatch(e -> e.name.toLowerCase(java.util.Locale.ROOT).contains("mod"))) out.addFirst(new Extra("Mod Menu", () -> {
			try { // it can hide its button, its public entry point stays
				mc.setScreen((Screen) Class.forName("com.terraformersmc.modmenu.api.ModMenuApi").getMethod("createModsScreen", Screen.class).invoke(null, mc.screen));
			} catch (ReflectiveOperationException | LinkageError e) {
				dev.fgf.ui.Toasts.bad("Mod Menu: " + e.getClass().getSimpleName());
			}
		}));
		return out;
	}

	/**
	 * Essential draws its settings icon with its own widgets, which cannot be pressed from here. Its Mod Menu entry point opens the same
	 * settings screen, so the button goes there. Needs no Mod Menu: the entry point is read from the loader.
	 */
	private static void settings(List<Extra> out, String modId, String label, Minecraft mc) {
		if (!FabricLoader.getInstance().isModLoaded(modId) || out.stream().anyMatch(e -> e.name.toLowerCase(java.util.Locale.ROOT).contains("setting"))) return;
		out.add(new Extra(label, () -> {
			try {
				for (var c : FabricLoader.getInstance().getEntrypointContainers("modmenu", Object.class)) {
					if (!c.getProvider().getMetadata().getId().equals(modId)) continue;
					Object api = c.getEntrypoint();
					Object factory = api.getClass().getMethod("getModConfigScreenFactory").invoke(api);
					mc.setScreen((Screen) factory.getClass().getMethod("create", Screen.class).invoke(factory, mc.screen));
					return;
				}
				dev.fgf.ui.Toasts.bad(label + ": not available in this version");
			} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
				FgfClient.LOG.warn("{} could not be opened: {}", label, e.toString());
				dev.fgf.ui.Toasts.bad(label + ": " + e.getClass().getSimpleName());
			}
		}));
	}

	/** Parts of the game, the loader and this client bring no buttons. */
	private static boolean menu(String id) {
		return !id.equals("minecraft") && !id.equals("java") && !id.equals("fabricloader") && !id.equals("mixinextras") && !id.equals(FgfClient.ID) && !id.startsWith("fabric-") && !id.equals("fabric");
	}
}
