package dev.fgf.audio;

import com.sun.jna.Memory;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.PointerByReference;

/** Title, position, cover and buttons of the running player from the Windows media overlay. Works with free and premium accounts, no login. */
final class Media {
	/** startNanos = nanoTime at which second 0 of the song was or would have been. */
	record Now(String title, String artist, String album, double length, double position, long at, boolean playing) {
	}

	private final Pointer manager;
	private final String app;
	private Pointer session;

	/** app = part of the program name to look for. Thread must keep using this object alone. */
	Media(String app) {
		Com.init();
		this.app = app;
		Pointer statics = Com.factory("Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager", "2050c4ee-11a0-57de-aed7-c97c70338245");
		manager = Com.await(Com.get(statics, 6));
		Com.release(statics);
	}

	/** Null when the player is not running or shows nothing. */
	Now read() {
		Com.release(session);
		session = null;
		Pointer list = Com.get(manager, 7);
		int n = Com.getInt(list, 7);
		for (int i = 0; i < n && session == null; i++) {
			Pointer s = Com.get(list, 6, i);
			if (Com.string(s, 6).toLowerCase(java.util.Locale.ROOT).contains(app)) session = s;
			else Com.release(s);
		}
		Com.release(list);
		if (session == null) return null;
		Pointer p = Com.await(Com.get(session, 7)), t = Com.get(session, 8), b = Com.get(session, 9);
		try {
			boolean playing = Com.getInt(b, 7) == 4;
			double pos = Com.getLong(t, 10) / 1e7, len = Com.getLong(t, 7) / 1e7;
			long updated = Com.getLong(t, 11); // 100 ns since 1601
			double age = (System.currentTimeMillis() + 11644473600000L) / 1e3 - updated / 1e7;
			if (playing && updated > 0 && age > 0 && age < 3600) pos += age;
			return new Now(Com.string(p, 6), Com.string(p, 9), Com.string(p, 10), len, len > 0 ? Math.min(pos, len) : pos, System.nanoTime(), playing);
		} finally {
			Com.release(p, t, b);
		}
	}

	/** Image file bytes or null. */
	byte[] cover() {
		if (session == null) return null;
		Pointer p = Com.await(Com.get(session, 7)), ref = null, stream = null, access = null, in = null, factory = null, reader = null;
		try {
			ref = Com.get(p, 15);
			if (ref == null) return null;
			stream = Com.await(Com.get(ref, 6));
			access = Com.query(stream, "905a0fe1-bc53-11df-8c49-001e4fc686da");
			int size = (int) Math.min(Com.getLong(access, 6), 8 << 20);
			if (size <= 0) return null;
			in = Com.get(access, 8, 0L);
			factory = Com.factory("Windows.Storage.Streams.DataReader", "d7527847-57da-4e15-914c-06806699a098");
			reader = Com.get(factory, 6, in);
			Pointer load = Com.get(reader, 29, size);
			Com.waitFor(load);
			Com.release(load);
			size = Math.min(size, Com.getInt(reader, 6));
			if (size <= 0) return null;
			Memory m = new Memory(size);
			Com.call(reader, 14, size, m);
			return m.getByteArray(0, size);
		} finally {
			Com.release(reader, factory, in, access, stream, ref, p);
		}
	}

	void playPause() {
		press(20);
	}

	void next() {
		press(16);
	}

	void previous() {
		press(17);
	}

	void seek(double seconds) {
		if (session != null) Com.release(Com.get(session, 24, (long) (seconds * 1e7)));
	}

	private void press(int method) {
		if (session != null) Com.release(Com.get(session, method));
	}

	void close() {
		Com.release(session, manager);
		session = null;
	}

	/** Volume of one program in the Windows mixer, set < 0 only reads. Returns -1 if it has no sound open. */
	static float volume(java.util.Set<Long> pids, float set) {
		PointerByReference out = new PointerByReference();
		Com.check(Com.OLE.CoCreateInstance(Com.guid("BCDE0395-E52F-467C-8E3D-C4579291692E"), null, 23, Com.guid("A95664D2-9614-4F35-A746-DE8DB63617E6"), out));
		Pointer enumerator = out.getValue(), device = Com.get(enumerator, 4, 0, 1);
		Pointer sessions = Com.get(device, 3, Com.guid("77AA99A0-1BD6-484F-8BC7-2C654C9A9B6F"), 23, Pointer.NULL), list = Com.get(sessions, 5);
		float found = -1;
		int n = Com.getInt(list, 3);
		for (int i = 0; i < n; i++) {
			Pointer control = Com.get(list, 4, i), c2 = Com.query(control, "bfb7ff88-7239-4fc9-8fa2-07c950be9c6d");
			com.sun.jna.ptr.IntByReference pid = new com.sun.jna.ptr.IntByReference();
			if (Com.raw(c2, 14, pid) >= 0 && pids.contains((long) pid.getValue())) {
				Pointer v = Com.query(control, "87CE5498-68D6-44E5-9215-6DA47EF883D8");
				if (set >= 0) Com.call(v, 3, set, Pointer.NULL);
				com.sun.jna.ptr.FloatByReference f = new com.sun.jna.ptr.FloatByReference();
				Com.call(v, 4, f);
				found = f.getValue();
				Com.release(v);
			}
			Com.release(c2, control);
		}
		Com.release(list, sessions, device, enumerator);
		return found;
	}
}
