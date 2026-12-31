package dev.fgf;

import dev.fgf.audio.Music;
import dev.fgf.core.Category;
import dev.fgf.core.Config;
import dev.fgf.core.GeneralModules;
import dev.fgf.core.Modules;
import dev.fgf.core.T;
import dev.fgf.hud.Awards;
import dev.fgf.hud.Chat;
import dev.fgf.hud.Hud;
import dev.fgf.hud.HudPage;
import dev.fgf.hud.Minimap;
import dev.fgf.hud.MusicPages;
import dev.fgf.hud.MusicParts;
import dev.fgf.hud.Parts;
import dev.fgf.hud.Vanilla;
import dev.fgf.hud.Waypoints;
import dev.fgf.look.EmotePage;
import dev.fgf.look.Emotes;
import dev.fgf.look.PlayerLook;
import dev.fgf.look.Wear;
import dev.fgf.render.Air;
import dev.fgf.render.BeatFx;
import dev.fgf.render.Fx;
import dev.fgf.render.Skies;
import dev.fgf.render.SkyLyrics;
import dev.fgf.render.Weather;
import dev.fgf.render.Wet;
import dev.fgf.ui.OverlayScreen;
import dev.fgf.ui.SwitchPage;
import dev.fgf.setup.Pages;
import dev.fgf.view.Items;
import dev.fgf.view.View;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class FgfClient implements ClientModInitializer {
	public static final String ID = "atomic-client";
	public static final Logger LOG = LoggerFactory.getLogger("Atomic Client");
	public static final KeyMapping.Category KEYS = KeyMapping.Category.register(id("fgf"));
	private static GeneralModules.Interface look;
	public static KeyMapping notification;
	private static KeyMapping overlay, waypoint, waypoints, helper, effects, talk;

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(ID, path);
	}

	public static KeyMapping key(String name, int glfw) {
		return KeyBindingHelper.registerKeyBinding(new KeyMapping("key.atomic-client." + name, glfw, KEYS));
	}

	@Override
	public void onInitializeClient() {
		System.setProperty("jdk.lang.processReaperUseDefaultStackSize", "true"); // the helper thread for ffmpeg ran out of its tiny stack
		look = Modules.add(new GeneralModules.Interface());
		Modules.add(new dev.fgf.menu.Scenes());
		Modules.add(new dev.fgf.perf.Adaptive());
		Parts.register();
		dev.fgf.hud.Small.register();
		dev.fgf.hud.Extra.register();
		dev.fgf.hud.More.register();
		Modules.add(new dev.fgf.hud.HudStyle());
		Modules.add(new Minimap());
		Modules.add(new Waypoints());
		Modules.add(new Chat());
		Modules.add(new dev.fgf.hud.Voice());
		Vanilla.register();
		dev.fgf.hud.Bars.register();
		dev.fgf.hud.Places.register();
		Modules.add(new dev.fgf.cars.Cars());
		Modules.add(new dev.fgf.render.Mist()); // first of the world effects: everything that glows lies above it
		Modules.add(new dev.fgf.render.Redstone());
		dev.fgf.core.AtomicCommand.register();
		Modules.add(new dev.fgf.audio.KeySounds());
		Modules.add(new Awards());
		Modules.add(new Items());
		dev.fgf.hud.ItemLock.register();
		View.register();
		dev.fgf.view.Bow.register();
		dev.fgf.look.Arrows.register();
		dev.fgf.view.ShieldBar.register();
		dev.fgf.perf.FakeFps.register();
		dev.fgf.view.HitRange.register();
		Modules.add(new dev.fgf.menu.PauseMenu.Style());
		dev.fgf.view.Extras.register();
		Modules.add(new dev.fgf.view.Puppet());
		Skies.init(Modules.add(new Skies.SkyModule()));
		dev.fgf.render.Instances.init();
		Modules.add(new dev.fgf.render.Clouds()); // before the ground, so it mirrors them
		Modules.add(new dev.fgf.agent.Ear());
		Modules.add(new Wet());
		Modules.add(new dev.fgf.render.ShaderLook());
		Modules.add(new dev.fgf.render.Edges());
		dev.fgf.render.Lens.register(Modules::add);
		Modules.add(new dev.fgf.render.Grade.Look());
		Modules.add(new dev.fgf.render.Grade.Blur());
		Weather.register();
		Modules.add(new Music());
		MusicParts.register();
		Modules.add(new BeatFx());
		Modules.add(new SkyLyrics());
		Wear.register();
		Modules.add(new Emotes());
		Modules.add(new dev.fgf.look.Finale());
		PlayerLook.register();
		dev.fgf.look.NewYear.register();
		dev.fgf.look.Crown.register();
		Fx.register();
		Modules.add(new dev.fgf.social.Relay());
		Modules.add(new dev.fgf.social.Host());
		Modules.add(new dev.fgf.social.Badge());
		Modules.add(new dev.fgf.social.Tiers());
		Modules.add(new dev.fgf.social.Discord());
		Modules.add(new dev.fgf.media.Clips());
		Modules.add(new dev.fgf.media.Gallery.Upload());
		Air.init();
		Hud.init();
		dev.fgf.core.Sorting.apply();
		OverlayScreen.page(Category.START, new dev.fgf.ui.HomePage());
		OverlayScreen.page(Category.START, new dev.fgf.setup.Consent());
		OverlayScreen.page(Category.PROFILES, new Pages.Profiles());
		OverlayScreen.page(Category.HUD, new HudPage());
		OverlayScreen.page(Category.HUD, new Waypoints.Editor());
		OverlayScreen.page(Category.MODULES, new Items.Editor());
		dev.fgf.social.Gameplay.register();
		dev.fgf.media.ClipEvents.register();
		OverlayScreen.page(Category.COSMETICS, new dev.fgf.look.Wardrobe());
		OverlayScreen.page(Category.COSMETICS, new dev.fgf.ui.BattlePassPage());
		OverlayScreen.page(Category.COSMETICS, new dev.fgf.ui.QuestPage());
		OverlayScreen.page(Category.COSMETICS, new dev.fgf.look.Skins());
		OverlayScreen.page(Category.COSMETICS, new dev.fgf.look.Looks());
		OverlayScreen.page(Category.COSMETICS, new EmotePage());
		OverlayScreen.page(Category.COSMETICS, new dev.fgf.cars.Garage());
		OverlayScreen.page(Category.SKY, new Skies.Gallery());
		OverlayScreen.page(Category.SKY, new dev.fgf.render.EffectsPage());
		OverlayScreen.page(Category.MUSIC, new MusicPages.Player());
		OverlayScreen.page(Category.MUSIC, new MusicPages.Text());
		OverlayScreen.page(Category.MUSIC, new MusicPages.Saved());
		OverlayScreen.page(Category.SOCIAL, new dev.fgf.social.SocialPages());
		dev.fgf.render.Warm.register();
		dev.fgf.social.Shots.register();
		OverlayScreen.page(Category.SOCIAL, new dev.fgf.social.HostPage());
		OverlayScreen.page(Category.SOCIAL, new dev.fgf.social.SharePage());
		OverlayScreen.page(Category.AI, new dev.fgf.agent.AgentPage());
		OverlayScreen.page(Category.START, new Pages.Messages());
		OverlayScreen.page(Category.START, new dev.fgf.setup.Logs());
		OverlayScreen.page(Category.MODS, new dev.fgf.setup.ModsPage());
		OverlayScreen.page(Category.MODS, new Pages.Packs());
		OverlayScreen.page(Category.MEDIA, new dev.fgf.media.Gallery());
		OverlayScreen.page(Category.MEDIA, new dev.fgf.media.ClipPage());
		OverlayScreen.page(Category.KEYS, new Pages.Keys());
		OverlayScreen.page(Category.PERFORMANCE, new Pages.Performance());
		OverlayScreen.page(Category.SERVER, new Pages.Rules());
		overlay = key("overlay", GLFW.GLFW_KEY_RIGHT_SHIFT);
		waypoint = key("waypoint", GLFW.GLFW_KEY_B);
		waypoints = key("waypoints", GLFW.GLFW_KEY_N);
		effects = key("effects", GLFW.GLFW_KEY_UNKNOWN);
		dev.fgf.media.Clips.registerKeys(FgfClient::key);
		helper = key("helper", GLFW.GLFW_KEY_UNKNOWN);
		talk = key("talk", GLFW.GLFW_KEY_J);
		notification = key("notification", GLFW.GLFW_KEY_U);
		// a message that asks for something can be clicked wherever the mouse is free
		net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (screen instanceof dev.fgf.ui.FgfScreen) return;
			net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> {
				float k = client.getWindow().getGuiScaledHeight() / 540f;
				return e.button() != 0 || !dev.fgf.ui.Toasts.click((float) e.x() / k, (float) e.y() / k);
			});
		});
		Config.init(FabricLoader.getInstance().getConfigDir().resolve(ID));
		look.push();
		dev.fgf.social.Relay.loadFriends();
		dev.fgf.setup.Shaders.init();
		ClientLifecycleEvents.CLIENT_STARTED.register(mc -> {
			T.load();
			dev.fgf.social.UpdateCheck.newer(); // asks while the game still loads, the title screen shows the answer
		});
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
			dev.fgf.social.Host.stop();
			dev.fgf.setup.Swap.close();
			Config.save();
		});
		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> Config.enterServer(mc.getCurrentServer() == null ? null : mc.getCurrentServer().ip));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(() -> Config.enterServer(null)));
		ClientTickEvents.END_CLIENT_TICK.register(FgfClient::tick);
		LOG.info("Atomic Client ready, {} modules", Modules.all().size());
	}

	private static void tick(Minecraft mc) {
		look.push();
		dev.fgf.setup.Again.tick(mc);
		while (waypoint.consumeClick()) if (mc.player != null) Waypoints.add("", mc.player.blockPosition());
		while (waypoints.consumeClick()) if (mc.screen == null) mc.setScreen(OverlayScreen.at(null, Category.HUD, "Waypoints"));
		while (effects.consumeClick()) {
			boolean any = dev.fgf.render.EffectsPage.any();
			dev.fgf.render.EffectsPage.all(!any);
			dev.fgf.ui.Toasts.info(T.t(any ? "All effects off" : "Effects back on"));
		}
		while (notification.consumeClick()) dev.fgf.ui.Toasts.answerNewest();
		dev.fgf.media.Clips.tick(mc);
		while (talk.consumeClick()) dev.fgf.agent.Ear.module.open();
		while (helper.consumeClick()) if (mc.screen == null) mc.setScreen(OverlayScreen.at(null, Category.AI, "Helper"));
		while (overlay.consumeClick()) if (mc.screen == null) mc.setScreen(new dev.fgf.hud.HudEditor(null));
		if (mc.screen == null && mc.player != null) for (var m : Modules.keys(code -> com.mojang.blaze3d.platform.InputConstants.isKeyDown(mc.getWindow(), code))) {
			dev.fgf.ui.Toasts.info(T.t(m.name) + ": " + T.t(m.enabled() ? "On" : "Off"));
			dev.fgf.core.Config.save();
		}
		dev.fgf.core.AtomicCommand.tick();
		Modules.tick();
		dev.fgf.social.Progress.tick();
		dev.fgf.social.Gameplay.tick();
		dev.fgf.social.Quests.tick();
		Wear.tick();
	}
}
