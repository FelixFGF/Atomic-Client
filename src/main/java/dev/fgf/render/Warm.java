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

	private static void check(String what, int bad) {
		if (bad > 0) FgfClient.LOG.warn("This graphics driver refuses {} shader(s) of: {}", bad, what);
	}

	public static void register() {
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(() -> {
			long start = System.nanoTime();
			// what a report from another PC has to say: which card and driver, and which effect its driver refuses
			var device = com.mojang.blaze3d.systems.RenderSystem.getDevice();
			FgfClient.LOG.info("Graphics: {} / {} / {}", device.getVendor(), device.getRenderer(), device.getVersion());
			try {
				Skies.warm(); // only the chosen sky: all of them would stop the game for seconds
				check("clouds", Clouds.compile());
				check("weather", Weather.compileAll());
				check("reflections", Wet.compile());
				check("block edges", Edges.compile());
				check("colors", Grade.compile());
				check("glass hand and ripples", Lens.compile());
				check("cosmetics", Instances.compile());
				check("mist", Mist.compile());
				check("cars", dev.fgf.cars.Cars.compile());
				check("air", Air.compileAll());
			} catch (RuntimeException e) {
				FgfClient.LOG.warn("Shaders are built at first use instead", e);
			}
			FgfClient.LOG.info("Shaders ready in {} ms", (System.nanoTime() - start) / 1_000_000);
		}));
	}
}
