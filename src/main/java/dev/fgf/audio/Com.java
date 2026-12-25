package dev.fgf.audio;

import com.sun.jna.Function;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary;

import java.util.UUID;

/** The few lines needed to call Windows COM and WinRT objects through JNA, which Minecraft ships. */
final class Com {
	interface Combase extends StdCallLibrary {
		int RoInitialize(int type);

		int RoGetActivationFactory(Pointer name, Pointer iid, PointerByReference out);

		int WindowsCreateString(WString s, int length, PointerByReference out);

		int WindowsDeleteString(Pointer s);

		Pointer WindowsGetStringRawBuffer(Pointer s, IntByReference length);

		int CoCreateInstance(Pointer clsid, Pointer outer, int context, Pointer iid, PointerByReference out);

		void CoTaskMemFree(Pointer p);
	}

	static final Combase OLE = Native.load("combase", Combase.class);

	private Com() {
	}

	/** Every thread that uses COM calls this first. */
	static void init() {
		OLE.RoInitialize(1);
	}

	static Memory guid(String s) {
		UUID u = UUID.fromString(s);
		Memory m = new Memory(16);
		long a = u.getMostSignificantBits(), b = u.getLeastSignificantBits();
		m.setInt(0, (int) (a >>> 32));
		m.setShort(4, (short) (a >>> 16));
		m.setShort(6, (short) a);
		for (int i = 0; i < 8; i++) m.setByte(8 + i, (byte) (b >>> 56 - 8 * i));
		return m;
	}

	/** Calls method number index of the object and returns the HRESULT. */
	static int raw(Pointer obj, int index, Object... args) {
		Object[] all = new Object[args.length + 1];
		all[0] = obj;
		System.arraycopy(args, 0, all, 1, args.length);
		return Function.getFunction(obj.getPointer(0).getPointer((long) index * Native.POINTER_SIZE), Function.ALT_CONVENTION).invokeInt(all);
	}

	static void call(Pointer obj, int index, Object... args) {
		check(raw(obj, index, args));
	}

	static void check(int hr) {
		if (hr < 0) throw new IllegalStateException("Windows error 0x" + Integer.toHexString(hr));
	}

	/** Method whose last argument returns an object or handle. Null if it returned none. */
	static Pointer get(Pointer obj, int index, Object... args) {
		PointerByReference out = new PointerByReference();
		Object[] all = java.util.Arrays.copyOf(args, args.length + 1);
		all[args.length] = out;
		call(obj, index, all);
		return out.getValue();
	}

	static int getInt(Pointer obj, int index) {
		IntByReference out = new IntByReference();
		call(obj, index, out);
		return out.getValue();
	}

	static long getLong(Pointer obj, int index) {
		Memory out = new Memory(8);
		out.setLong(0, 0);
		call(obj, index, out);
		return out.getLong(0);
	}

	static Pointer query(Pointer obj, String iid) {
		return get(obj, 0, guid(iid));
	}

	static void release(Pointer... objects) {
		for (Pointer p : objects) if (p != null) raw(p, 2);
	}

	static String string(Pointer obj, int index) {
		Pointer h = get(obj, index);
		if (h == null) return "";
		IntByReference len = new IntByReference();
		Pointer chars = OLE.WindowsGetStringRawBuffer(h, len);
		String s = new String(chars.getCharArray(0, len.getValue()));
		OLE.WindowsDeleteString(h);
		return s;
	}

	static Pointer factory(String className, String iid) {
		PointerByReference name = new PointerByReference(), out = new PointerByReference();
		check(OLE.WindowsCreateString(new WString(className), className.length(), name));
		int hr = OLE.RoGetActivationFactory(name.getValue(), guid(iid), out);
		OLE.WindowsDeleteString(name.getValue());
		check(hr);
		return out.getValue();
	}

	/** Waits for a WinRT operation and releases it. Object results only. */
	static Pointer await(Pointer op) {
		waitFor(op);
		try {
			return get(op, 8);
		} finally {
			release(op);
		}
	}

	static void waitFor(Pointer op) {
		Pointer info = query(op, "00000036-0000-0000-C000-000000000046");
		try {
			for (int i = 0; i < 300; i++) {
				int status = getInt(info, 7);
				if (status == 1) return;
				if (status > 1) break;
				Thread.sleep(10);
			}
			throw new IllegalStateException("Windows did not answer");
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		} finally {
			release(info);
		}
	}
}
