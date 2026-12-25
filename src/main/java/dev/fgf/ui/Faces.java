package dev.fgf.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Face of a player by account id. The game loads and keeps the skin, until it is there the face of the default skin shows. */
public final class Faces {
	private static final Map<UUID, ResolvableProfile> KNOWN = new ConcurrentHashMap<>();
	private static final int PIXELS = 8;

	private Faces() {
	}

	public static void draw(Draw d, UUID id, float x, float y, float size) {
		var skin = Minecraft.getInstance().playerSkinRenderCache().getOrDefault(KNOWN.computeIfAbsent(id, ResolvableProfile::createUnresolved)).playerSkin();
		d.flush();
		var pose = d.g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(size / PIXELS);
		PlayerFaceRenderer.draw(d.g, skin, 0, 0, PIXELS, Math.round(Math.max(0.02f, d.alpha) * 255) << 24 | 0xFFFFFF);
		pose.popMatrix();
	}
}
