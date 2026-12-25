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
import java.util.function.BooleanSupplier;

/** Records the chosen sound sources into one ring while the clip recorder runs. Every source is chosen by the user, one by one. */
final class Sound {
	final AudioRing ring;
	private final List<Thread> threads = new ArrayList<>();
	private volatile boolean dead;

	/** names: "game", "music", "discord", "mic". */
	Sound(java.util.Set<String> names, int seconds) {
		ring = new AudioRing(Listener.RATE, seconds, System.nanoTime());
		for (String name : names) {
			Thread t = new Thread(() -> {
				try {
					switch (name) {
						case "mic" -> microphone(() -> !dead);
						case "game" -> program(ProcessHandle.current().pid());
						case "music" -> program(find("spotify.exe"));
						default -> program(find("discord.exe"));
					}
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				} catch (RuntimeException | LinkageError | LineUnavailableException e) {
					FgfClient.LOG.warn("Clip sound {} cannot be recorded: {}", name, e.toString());
				}
			}, "Atomic clip sound " + name);
			t.setDaemon(true);
			t.start();
			threads.add(t);
		}
	}

	/** The main process of a program, -1 if it does not run. */
	private static long find(String exe) {
		java.util.function.Predicate<ProcessHandle> is = p -> p.info().command().map(c -> c.toLowerCase(Locale.ROOT).endsWith("\\" + exe)).orElse(false);
		return ProcessHandle.allProcesses().filter(is).filter(p -> p.parent().map(q -> !is.test(q)).orElse(true)).mapToLong(ProcessHandle::pid).findFirst().orElse(-1);
	}

	private void program(long pid) throws InterruptedException {
		if (pid < 0 || !System.getProperty("os.name").startsWith("Windows")) return;
		Listener.run(pid, (pcm, frames, start) -> ring.add(start, pcm, frames), () -> !dead && ProcessHandle.of(pid).isPresent());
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
				ring.add(System.nanoTime() - n * 1_000_000_000L / Listener.RATE, out, n);
			}
		}
	}

	void close() {
		dead = true;
		threads.forEach(Thread::interrupt);
	}
}
