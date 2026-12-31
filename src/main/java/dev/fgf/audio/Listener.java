package dev.fgf.audio;

import com.sun.jna.Callback;
import com.sun.jna.CallbackReference;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** Hears one single program through the Windows process loopback (Windows 10 2004 and newer). Other programs, the game and the microphone are not part of the stream. */
public final class Listener {
	public static final int RATE = BeatTracker.RATE;

	/** Gets the sound as 16 bit stereo at RATE, with the time its first frame was heard. */
	public interface Sink {
		void packet(short[] stereo, int frames, long startNanos);

		/** Nothing played for a while. */
		default void quiet() {
		}
	}

	/** What the beat tracker needs: one channel, sample by sample. */
	static Sink beat(BeatTracker tracker) {
		return new Sink() {
			private long next;

			@Override
			public void packet(short[] pcm, int frames, long start) {
				if (Beat.anew) {
					Beat.anew = false;
					tracker.reset();
				}
				// the player sends nothing while it is paused or loads: count the missing time too, else all later beats are off by it
				long hole = next == 0 ? 0 : start - next;
				if (hole > 8_000_000L && hole < 3_000_000_000L) for (long i = hole * RATE / 1_000_000_000L; i > 0; i--) tracker.add(0);
				next = start + frames * 1_000_000_000L / RATE;
				for (int i = 0; i < frames; i++)
					if (tracker.add((pcm[2 * i] + pcm[2 * i + 1]) / 65536f)) Beat.publish(tracker, start + i * 1_000_000_000L / RATE);
			}

			@Override
			public void quiet() {
				next = 0;
				tracker.reset();
				Beat.silence();
			}
		};
	}

	interface Mmdev extends StdCallLibrary {
		int ActivateAudioInterfaceAsync(WString device, Pointer iid, Pointer params, Pointer handler, PointerByReference op);
	}

	/** Clock that also stamps the sound packets. */
	interface Counter extends StdCallLibrary {
		boolean QueryPerformanceFrequency(com.sun.jna.ptr.LongByReference out);

		boolean QueryPerformanceCounter(com.sun.jna.ptr.LongByReference out);
	}

	interface Query extends StdCallLibrary.StdCallCallback {
		int invoke(Pointer self, Pointer iid, Pointer out);
	}

	interface Count extends StdCallLibrary.StdCallCallback {
		int invoke(Pointer self);
	}

	interface Done extends StdCallLibrary.StdCallCallback {
		int invoke(Pointer self, Pointer op);
	}

	private Listener() {
	}

	/** Runs until keep is false or the stream ends. Must be called on its own thread. */
	public static void run(long pid, Sink sink, BooleanSupplier keep) throws InterruptedException {
		Com.init();
		Pointer client = activate((int) pid), capture = null;
		WinNT.HANDLE event = Kernel32.INSTANCE.CreateEvent(null, false, false, null);
		try {
			Memory format = new Memory(18); // 16 bit stereo, Windows converts
			format.setShort(0, (short) 1);
			format.setShort(2, (short) 2);
			format.setInt(4, BeatTracker.RATE);
			format.setInt(8, BeatTracker.RATE * 4);
			format.setShort(12, (short) 4);
			format.setShort(14, (short) 16);
			format.setShort(16, (short) 0);
			Com.call(client, 3, 0, 0x00020000 | 0x00040000 | 0x80000000, 200_000L, 0L, format, Pointer.NULL);
			Com.call(client, 13, event);
			capture = Com.get(client, 14, Com.guid("C8ADBD64-E71E-48a0-A4DE-185C395CD317"));
			Counter counter = Native.load("kernel32", Counter.class);
			var freq = new com.sun.jna.ptr.LongByReference();
			var now = new com.sun.jna.ptr.LongByReference();
			counter.QueryPerformanceFrequency(freq);
			counter.QueryPerformanceCounter(now);
			long shift = System.nanoTime() - (long) (now.getValue() * (1e9 / freq.getValue()));
			PointerByReference data = new PointerByReference();
			IntByReference frames = new IntByReference(), flags = new IntByReference();
			Memory pos = new Memory(8), time = new Memory(8);
			short[] pcm = new short[8192];
			Com.call(client, 10);
			int idle = 0;
			while (keep.getAsBoolean()) {
				if (Kernel32.INSTANCE.WaitForSingleObject(event, 100) != 0) {
					if (++idle == 15) sink.quiet();
					continue;
				}
				idle = 0;
				while (true) {
					Com.call(capture, 5, frames);
					if (frames.getValue() == 0) break;
					Com.call(capture, 3, data, frames, flags, pos, time);
					int n = frames.getValue();
					boolean silent = (flags.getValue() & 2) != 0;
					if (pcm.length < 2 * n) pcm = new short[2 * n];
					if (!silent) data.getValue().read(0, pcm, 0, 2 * n);
					else java.util.Arrays.fill(pcm, 0, 2 * n, (short) 0);
					long start = time.getLong(0) * 100 + shift;
					sink.packet(pcm, n, start);
					Com.call(capture, 4, n);
				}
			}
			Com.raw(client, 11);
		} finally {
			sink.quiet();
			Com.release(capture, client);
			Kernel32.INSTANCE.CloseHandle(event);
		}
	}

	private static Pointer activate(int pid) throws InterruptedException {
		CountDownLatch done = new CountDownLatch(1);
		Memory unknown = Com.guid("00000000-0000-0000-C000-000000000046"), agile = Com.guid("94ea2b94-e9cc-49e0-c0ff-ee64ca8f5b90"), handler = Com.guid("41D949AB-9862-444A-80F6-C261334DA5EB");
		Query query = (self, iid, out) -> {
			byte[] want = iid.getByteArray(0, 16);
			for (Memory m : new Memory[]{unknown, agile, handler}) if (java.util.Arrays.equals(want, m.getByteArray(0, 16))) {
				out.setPointer(0, self);
				return 0;
			}
			out.setPointer(0, Pointer.NULL);
			return 0x80004002;
		};
		Count count = self -> 1; // lives as long as this method, no counting needed
		Done completed = (self, op) -> {
			done.countDown();
			return 0;
		};
		Callback[] methods = {query, count, count, completed};
		Memory table = new Memory(4L * Native.POINTER_SIZE), object = new Memory(Native.POINTER_SIZE);
		for (int i = 0; i < 4; i++) table.setPointer((long) i * Native.POINTER_SIZE, CallbackReference.getFunctionPointer(methods[i]));
		object.setPointer(0, table);
		Memory params = new Memory(12), variant = new Memory(24);
		params.setInt(0, 1); // process loopback
		params.setInt(4, pid);
		params.setInt(8, 0); // with its child processes
		variant.clear();
		variant.setShort(0, (short) 65); // VT_BLOB
		variant.setInt(8, 12);
		variant.setPointer(16, params);
		PointerByReference op = new PointerByReference();
		Com.check(Native.load("Mmdevapi", Mmdev.class).ActivateAudioInterfaceAsync(new WString("VAD\\Process_Loopback"), Com.guid("1CB9AD4C-DBFA-4c32-B178-C2F568A703B2"), variant, object, op));
		if (!done.await(4, TimeUnit.SECONDS)) throw new IllegalStateException("Windows did not open the sound of the program");
		IntByReference result = new IntByReference();
		PointerByReference client = new PointerByReference();
		Com.call(op.getValue(), 3, result, client);
		Com.check(result.getValue());
		Com.release(op.getValue());
		java.lang.ref.Reference.reachabilityFence(methods);
		return client.getValue();
	}
}
