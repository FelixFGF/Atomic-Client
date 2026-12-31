package dev.fgf.media;

import dev.fgf.FgfClient;
import dev.fgf.audio.Listener;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.TargetDataLine;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;

/**
 * Records the chosen sound sources into one ring while the clip recorder runs. Every source is chosen by the user, one by one,
 * and can be added or removed without losing what is already heard. With "separate" each source also has a ring of its own.
 */
final class Sound {
	/** The mix of everything. */
	final AudioRing ring;
	final int seconds;
	final boolean separate;
	private final Map<String, AudioRing> own = new ConcurrentHashMap<>();
	private final Map<String, Source> sources = new ConcurrentHashMap<>();
	private final long zero = System.nanoTime();
	private volatile boolean dead;

	private static final class Source {
		final Thread thread;
		volatile boolean dead;

		Source(Thread t) {
			thread = t;
		}
	}

	Sound(int seconds, boolean separate) {
		this.seconds = seconds;
		this.separate = separate;
		ring = new AudioRing(Listener.RATE, seconds, zero);
	}

	/** The ring of one source, or null when the sources are not kept apart. */
	AudioRing of(String name) {
		return own.get(name);
	}

	List<String> names() {
		return new ArrayList<>(own.keySet());
	}

	private void add(String name, long start, short[] pcm, int frames) {
		ring.add(start, pcm, frames);
		AudioRing r = own.get(name);
		if (r != null) r.add(start, pcm, frames);
	}

	/** names: "game", "music", "discord", "mic". Starts what is new and stops what is no longer wanted. */
	synchronized void set(Set<String> names) {
		for (var e : new ArrayList<>(sources.entrySet())) if (!names.contains(e.getKey())) {
			e.getValue().dead = true;
			e.getValue().thread.interrupt();
			sources.remove(e.getKey());
		}
		for (String name : names) {
			if (sources.containsKey(name)) continue;
			if (separate) own.computeIfAbsent(name, n -> new AudioRing(Listener.RATE, seconds, zero));
			Source[] me = new Source[1];
			Thread t = new Thread(() -> {
				try {
					while (me[0] == null) Thread.onSpinWait();
					switch (name) {
						case "mic" -> microphone(() -> !dead && !me[0].dead);
						case "game" -> program(ProcessHandle.current().pid(), me[0], name);
						case "music" -> program(find("spotify.exe"), me[0], name);
						default -> program(find("discord.exe"), me[0], name);
					}
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				} catch (RuntimeException | LinkageError | LineUnavailableException e) {
					FgfClient.LOG.warn("Clip sound {} cannot be recorded: {}", name, e.toString());
				}
			}, "Atomic clip sound " + name);
			t.setDaemon(true);
			me[0] = new Source(t);
			sources.put(name, me[0]);
			t.start();
		}
	}

	/** The main process of a program, -1 if it does not run. */
	private static long find(String exe) {
		java.util.function.Predicate<ProcessHandle> is = p -> p.info().command().map(c -> c.toLowerCase(Locale.ROOT).endsWith("\\" + exe)).orElse(false);
		return ProcessHandle.allProcesses().filter(is).filter(p -> p.parent().map(q -> !is.test(q)).orElse(true)).mapToLong(ProcessHandle::pid).findFirst().orElse(-1);
	}

	private void program(long pid, Source me, String n) throws InterruptedException {
		if (pid < 0 || !System.getProperty("os.name").startsWith("Windows")) return;
		Listener.run(pid, (pcm, frames, start) -> add(n, start, pcm, frames), () -> !dead && !me.dead && ProcessHandle.of(pid).isPresent());
	}

	private void microphone(BooleanSupplier keep) throws LineUnavailableException {
		var format = new AudioFormat(Listener.RATE, 16, 1, true, false);
		try (TargetDataLine line = AudioSystem.getTargetDataLine(format)) {
			line.open(format, Listener.RATE / 5 * 2);
			line.start();
			byte[] in = new byte[Listener.RATE / 50 * 2];
			short[] out = new short[in.length];
			while (keep.getAsBoolean()) {
				int n = line.read(in, 0, in.length) / 2;
				for (int i = 0; i < n; i++) out[2 * i] = out[2 * i + 1] = (short) (in[2 * i] & 0xFF | in[2 * i + 1] << 8);
				add("mic", System.nanoTime() - n * 1_000_000_000L / Listener.RATE, out, n);
			}
		}
	}

	void close() {
		dead = true;
		sources.values().forEach(s -> s.thread.interrupt());
	}
}
