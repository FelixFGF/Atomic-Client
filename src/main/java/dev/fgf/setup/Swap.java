package dev.fgf.setup;

import dev.fgf.FgfClient;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Windows does not let go of a mod file while the game runs. Files that are replaced, switched off or taken out are therefore moved
 * right after the game closed. Nothing is deleted: old files end in the folder ".atomic-old" next to the others. Only used for files
 * the player changed with a click.
 */
public final class Swap {
	static final String OFF = ".disabled";
	/** Old place and new place. */
	private static final Map<Path, Path> WAITING = new LinkedHashMap<>();
	/** Mod files that came in since the start. */
	private static final Set<Path> ADDED = new LinkedHashSet<>();
	/** Changes that are done on the disk but not in the running game. */
	private static final Set<Path> DONE = new LinkedHashSet<>();
	static boolean handed;
	/** After an update the helpers must run from the new jar, the old one has to be free to move. */
	private static Path next;

	private Swap() {
	}

	private static Path old(Path file) {
		return file.resolveSibling(".atomic-old").resolve(file.getFileName());
	}

	/** Moves the file away now or, if the game still uses it, after closing. */
	static synchronized void away(Path file) {
		ADDED.remove(file);
		plan(file, old(file));
	}

	/** Switches a mod off or on for the next start. */
	static synchronized void toggle(Path file) {
		String n = file.getFileName().toString();
		if (WAITING.remove(file) != null) return; // changed their mind
		plan(file, file.resolveSibling(n.endsWith(OFF) ? n.substring(0, n.length() - OFF.length()) : n + OFF));
	}

	static synchronized void replaceSelf(Path own, Path fresh) {
		next = fresh;
		WAITING.put(own, old(own)); // never while the game runs: it still loads classes from this jar
	}

	static synchronized void added(Path file) {
		ADDED.add(file);
	}

	private static void plan(Path from, Path to) {
		try {
			move(from, to);
			if (!DONE.remove(to)) DONE.add(from);
		} catch (IOException e) {
			WAITING.put(from, to);
		}
	}

	static synchronized boolean waiting(Path file) {
		return WAITING.containsKey(file);
	}

	/** How many changes the running game does not know yet. */
	static synchronized int changes() {
		return WAITING.size() + ADDED.size() + DONE.size();
	}

	static synchronized Map<Path, Path> moves() {
		return new LinkedHashMap<>(WAITING);
	}

	static synchronized List<Path> fresh() {
		return List.copyOf(ADDED);
	}

	static void move(Path from, Path to) throws IOException {
		Files.createDirectories(to.getParent());
		if (Files.exists(to) && !to.getParent().endsWith(".atomic-old")) throw new java.nio.file.FileAlreadyExistsException(to.toString());
		Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
	}

	/** Called while the game closes. */
	public static void close() {
		if (handed || WAITING.isEmpty()) return;
		try {
			List<String> cmd = new ArrayList<>(List.of(java(), "-cp", home(), Swap.class.getName(), Long.toString(ProcessHandle.current().pid())));
			WAITING.forEach((a, b) -> {
				cmd.add(a.toString());
				cmd.add(b.toString());
			});
			new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
		} catch (IOException | RuntimeException e) {
			FgfClient.LOG.warn("Old mod files stay: {}", e.toString());
		}
	}

	static String java() {
		return ProcessHandle.current().info().command().orElse("java");
	}

	/** Where the classes of this client are, for a helper process. */
	static String home() {
		if (next != null) return next.toString();
		return String.join(java.io.File.pathSeparator, FabricLoader.getInstance().getModContainer(FgfClient.ID).orElseThrow().getOrigin().getPaths().stream().map(Path::toString).toList());
	}

	/** Moves with patience, the game may need a moment to let go. */
	static void patient(Path from, Path to) throws InterruptedException {
		for (int t = 0; t < 20; t++) try {
			move(from, to);
			return;
		} catch (java.nio.file.NoSuchFileException | java.nio.file.FileAlreadyExistsException e) {
			return;
		} catch (IOException e) {
			Thread.sleep(500);
		}
	}

	/** pid of the game, then pairs of old and new place. */
	public static void main(String[] args) throws Exception {
		var game = ProcessHandle.of(Long.parseLong(args[0]));
		if (game.isPresent()) game.get().onExit().get(2, TimeUnit.MINUTES);
		for (int i = 1; i + 1 < args.length; i += 2) patient(Path.of(args[i]), Path.of(args[i + 1]));
	}
}
