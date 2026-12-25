package dev.fgf.setup;

import dev.fgf.FgfClient;
import dev.fgf.render.Skies;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** Talks to Iris without needing it to build. */
public final class Shaders {
	private static Object api;

	private Shaders() {
	}

	public static void init() {
		if (!FabricLoader.getInstance().isModLoaded("iris")) return;
		try {
			Class<?> c = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			api = c.getMethod("getInstance").invoke(null);
			var used = c.getMethod("isShaderPackInUse");
			Skies.shaderPack = () -> {
				try {
					return (boolean) used.invoke(api);
				} catch (ReflectiveOperationException e) {
					return false;
				}
			};
		} catch (ReflectiveOperationException e) {
			FgfClient.LOG.warn("Iris is there but its API did not answer", e);
		}
	}

	public static boolean available() {
		return api != null;
	}

	public static List<String> packs() {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("shaderpacks");
		if (!Files.isDirectory(dir)) return List.of();
		try (Stream<Path> s = Files.list(dir)) {
			return s.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".zip") || Files.isDirectory(dir.resolve(n))).sorted().toList();
		} catch (IOException e) {
			return List.of();
		}
	}

	public static String current() {
		if (api == null || !Skies.shaderPack.getAsBoolean()) return "";
		try {
			return ((Optional<?>) config().getClass().getMethod("getShaderPackName").invoke(config())).map(Object::toString).orElse("");
		} catch (ReflectiveOperationException e) {
			return "";
		}
	}

	private static Object config() throws ReflectiveOperationException {
		return Class.forName("net.irisshaders.iris.Iris").getMethod("getIrisConfig").invoke(null);
	}

	/** Empty name turns shaders off. Returns null or the problem. */
	public static String use(String name) {
		if (api == null) return "Iris is not installed";
		try {
			if (!name.isEmpty()) config().getClass().getMethod("setShaderPackName", String.class).invoke(config(), name);
			Object v0 = api.getClass().getMethod("getConfig").invoke(api);
			Class.forName("net.irisshaders.iris.api.v0.IrisApiConfig").getMethod("setShadersEnabledAndApply", boolean.class).invoke(v0, !name.isEmpty());
			return null;
		} catch (ReflectiveOperationException e) {
			FgfClient.LOG.warn("Could not switch the shader pack", e);
			return "Iris refused the change, see the log";
		}
	}
}
