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
		return draw(u, path, x, y, size, size, tint);
	}

	public static boolean draw(Draw u, String path, float x, float y, float w, float h, int tint) {
		return draw(u, path, x, y, w, h, 8, tint);
	}

	/** With the radius of the corners: 0 for a picture that fills its whole box, like a badge. */
	public static boolean draw(Draw u, String path, float x, float y, float w, float h, float radius, int tint) {
		Identifier id = Identifier.fromNamespaceAndPath("atomic-client", "textures/" + path + ".png");
		var mc = Minecraft.getInstance();
		if (!THERE.computeIfAbsent(path, p -> mc.getResourceManager().getResource(id).isPresent())) return false;
		u.image(mc.getTextureManager().getTexture(id).getTextureView(), x, y, w, h, radius, tint);
		return true;
	}
}
