package dev.fgf.view;

import dev.fgf.FgfClient;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Modules;
import dev.fgf.core.Setting;
import dev.fgf.ui.Draw;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Items;

/** Says at a glance whether the shield in the hand can be used: green, or red while an axe broke it, filling up until it is back. */
public final class ShieldBar extends Module {
	private static ShieldBar module;
	private static final Draw DRAW = new Draw();
	private final Setting.Color ready = color("ready", "Ready colour", 0xFF4CD964), broken = color("broken", "Broken colour", 0xFFFF453A);
	private final Setting.Num width = num("width", "Width", 24, 10, 80, 2, ""), below = num("below", "Distance below the crosshair", 16, 4, 80, 2, "");

	private ShieldBar() {
		super("shield_state", "Shield status", Category.HUD, Cost.NONE, Risk.INFO, true, "Under the crosshair: green while you hold your shield up, red with the time left while it is broken.");
	}

	public static void register() {
		module = Modules.add(new ShieldBar());
		HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, FgfClient.id("shield"), (g, t) -> {
			var p = Minecraft.getInstance().player;
			if (!module.on() || p == null) return;
			var stack = p.getOffhandItem().is(Items.SHIELD) ? p.getOffhandItem() : p.getMainHandItem();
			if (!stack.is(Items.SHIELD)) return;
			float left = p.getCooldowns().getCooldownPercent(stack, t.getGameTimeDeltaPartialTick(false));
			if (left <= 0 && !p.isBlocking()) return; // ready and down: nothing to say, the bar would stand there for ever
			float w = module.width.f(), x = g.guiWidth() / 2f - w / 2, y = g.guiHeight() / 2f + module.below.f();
			Draw d = DRAW;
			d.begin(g);
			d.rect(x - 1, y - 1, w + 2, 5, 2, 0x90000000);
			d.rect(x, y, w * (left > 0 ? 1 - left : 1), 3, 1, left > 0 ? module.broken.v : module.ready.v);
			d.flush();
		});
	}
}
