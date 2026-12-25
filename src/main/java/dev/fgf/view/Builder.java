package dev.fgf.view;

import com.mojang.blaze3d.platform.InputConstants;
import dev.fgf.core.Category;
import dev.fgf.core.Module;
import dev.fgf.core.Setting;
import dev.fgf.core.T;
import dev.fgf.ui.Toasts;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;

import java.util.UUID;

/** Building like with Axiom: fly through blocks and pick the flight speed. Only in creative and only in a world on this PC. */
public final class Builder extends Module {
	private static volatile UUID through;
	private final Setting.Bool noclip = bool("noclip", "Fly through blocks", true);
	private final Setting.Num speed = num("speed", "Flight speed", 2, 1, 10, 0.5, "x");
	private final Setting.Key faster = key("faster", "Key: faster", -1), slower = key("slower", "Key: slower", -1);
	private boolean wasFaster, wasSlower, applied;

	Builder() {
		super("builder", "Creative flight", Category.GENERAL, Cost.NONE, Risk.SAFE, false, "In creative in your own world: fly through blocks and set the flight speed with keys. Does nothing on servers.");
	}

	/** Asked by the game on both sides, the client and its own server. */
	public static boolean through(Player p) {
		return through != null && through.equals(p.getUUID());
	}

	@Override
	public void tick() {
		var mc = Minecraft.getInstance();
		var player = mc.player;
		boolean can = player != null && mc.hasSingleplayerServer() && mc.gameMode != null && mc.gameMode.getPlayerMode() == GameType.CREATIVE;
		through = can && noclip.v ? player.getUUID() : null;
		if (!can) {
			restore();
			return;
		}
		if (mc.screen == null) {
			boolean up = down(faster), dn = down(slower);
			if (up && !wasFaster) step(0.5);
			if (dn && !wasSlower) step(-0.5);
			wasFaster = up;
			wasSlower = dn;
		}
		player.getAbilities().setFlyingSpeed(0.05f * speed.f());
		applied = true;
		if (noclip.v && !player.getAbilities().flying) { // without flight the player would drop through the world
			player.getAbilities().flying = true;
			player.onUpdateAbilities();
		}
	}

	private boolean down(Setting.Key k) {
		return k.v >= 0 && InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), k.v);
	}

	private void step(double by) {
		speed.v = Math.clamp(speed.v + by, 1, 10);
		Toasts.show("builder", T.t("Flight speed") + " " + speed.v + "x", dev.fgf.ui.Theme.accent);
	}

	private void restore() {
		var player = Minecraft.getInstance().player;
		if (applied && player != null) player.getAbilities().setFlyingSpeed(0.05f);
		applied = false;
	}

	@Override
	protected void onToggle(boolean on) {
		if (!on) {
			through = null;
			restore();
		}
	}
}
