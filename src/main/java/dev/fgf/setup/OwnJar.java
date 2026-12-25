package dev.fgf.setup;

import dev.fgf.core.T;
import dev.fgf.ui.Toasts;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipFile;

/** A mod file from the own PC: picked with the file dialog and copied into the mods folder. */
final class OwnJar {
	private static volatile boolean asking;

	private OwnJar() {
	}

	/** The dialog waits for the player, so it gets its own thread. */
	static void pick() {
		if (asking) return;
		asking = true;
		Thread.ofPlatform().daemon().name("fgf pick jar").start(() -> {
			try (MemoryStack stack = MemoryStack.stackPush()) {
				PointerBuffer kinds = stack.mallocPointer(1).put(stack.UTF8("*.jar")).flip();
				String chosen = TinyFileDialogs.tinyfd_openFileDialog(T.t("Add a mod file"), null, kinds, "Fabric mod (.jar)", true);
				if (chosen == null) return;
				for (String one : chosen.split("\\|")) {
					String said = add(Path.of(one), FabricLoader.getInstance().getGameDir().resolve("mods"));
					Minecraft.getInstance().execute(() -> {
						if (said == null) Toasts.good(T.t("Added. It works after the next start."));
						else Toasts.bad(T.t(said));
					});
				}
				Have.scan();
			} finally {
				asking = false;
			}
		});
	}

	/** Copies the file. Null when done, else why not. */
	static String add(Path file, Path mods) {
		try (ZipFile zip = new ZipFile(file.toFile())) {
			if (zip.getEntry("fabric.mod.json") == null) return "This is not a Fabric mod";
		} catch (IOException e) {
			return "The file cannot be read";
		}
		try {
			Path to = mods.resolve(file.getFileName());
			if (Files.exists(to)) return "A file with this name is already there";
			Files.createDirectories(mods);
			Files.copy(file, to);
			Swap.added(to);
			return null;
		} catch (IOException e) {
			return "The file could not be copied";
		}
	}
}
