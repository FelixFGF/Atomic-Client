package dev.fgf.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/** The bundled preview pictures of rewards and emotes. */
public final class Art {
	private static final Map<String, Boolean> THERE = new HashMap<>();

	private Art() {
	}

	/** path below textures/ without ".png". False when there is no such picture, so the caller can draw something else. */
	public static boolean draw(Draw u, String path, float x, float y, float size, int tint) {
		Identifier id = Identifier.fromNamespaceAndPath("atomic-client", "textures/" + path + ".png");
		var mc = Minecraft.getInstance();
		if (!THERE.computeIfAbsent(path, p -> mc.getResourceManager().getResource(id).isPresent())) return false;
		u.image(mc.getTextureManager().getTexture(id).getTextureView(), x, y, size, size, 8, tint);
		return true;
	}
}
