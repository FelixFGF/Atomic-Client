package dev.fgf.audio;

import java.util.List;
import java.util.stream.Stream;

/** By hand only: listens to one process that plays a known click track. Arguments: pid, bpm, app name. */
public final class LiveCheck {
	public static void main(String[] a) throws Exception {
		long pid = Long.parseLong(a[0]);
		Media m = new Media(a[2]);
		Media.Now n = m.read();
		System.out.println("media " + n);
		byte[] c = n == null ? null : m.cover();
		System.out.println("cover " + (c == null ? "none" : c.length + " bytes"));
		System.out.println("mixer " + Media.volume(java.util.Set.of(pid), -1));
		long end = System.nanoTime() + 14_000_000_000L;
		Thread t = new Thread(() -> {
			try {
				Listener.run(pid, Listener.beat(new BeatTracker()), () -> System.nanoTime() < end);
			} catch (Throwable e) {
				e.printStackTrace();
			}
		});
		t.start();
		while (System.nanoTime() < end - 500_000_000L) {
			Thread.sleep(1000);
			Beat.frame();
			// song position of the last beat; stays constant modulo the period if Windows clock and beat clock agree
			Media.Now x = m.read();
			double pos = x == null ? 0 : x.position() - (System.nanoTime() - x.at()) * 0 - Beat.phase() * Beat.period();
			System.out.printf("bpm %.2f steady %b loud %.2f bass %.2f beat at song second %.3f%n", Beat.bpm(), Beat.steady(), Beat.loud, Beat.bass, pos);
		}
		t.join();
		m.close();
	}
}
