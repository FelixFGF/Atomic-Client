package dev.fgf.render;

import dev.fgf.FgfClient;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;

/**
 * Shaders are built by the graphics card at their first use, and that stops the picture for a moment: on some PCs
 * exactly when the player first looks up. All of them are built once when a world is joined.
 */
public final class Warm {
	private Warm() {
	}

	public static void register() {
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(() -> {
			long start = System.nanoTime();
			try {
				Skies.warm();
				Clouds.compile();
				Weather.compileAll();
				Wet.compile();
				Edges.compile();
				Grade.compile();
				Lens.compile();
				Mist.compile();
				Air.compileAll();
			} catch (RuntimeException e) {
				FgfClient.LOG.warn("Shaders are built at first use instead", e);
			}
			FgfClient.LOG.info("Shaders ready in {} ms", (System.nanoTime() - start) / 1_000_000);
		}));
	}
}
