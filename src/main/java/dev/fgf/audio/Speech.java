package dev.fgf.audio;

import com.sun.jna.Memory;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntFunction;

/**
 * Speech recognition and speech output that Windows brings along. Both work without internet: sound never leaves this PC and is never saved.
 * Method numbers are the positions in sapi.h.
 */
public final class Speech {
	/** Ways to say the name. The German recognizer spells an English "atomic" differently. */
	private static final String[] CALLS = {"hey", "hi", "okay", "hallo"}, NAMES = {"atomic", "atomik", "etomik", "ätomik"};
	private static final int RECOGNITION = 38, END = 34, WAKE = 1, PHRASE = 2, FREE = 3, ALTERNATES = 6;

	/** name: "Hey Atomic" itself, words is empty then. known: one of the given phrases, not free dictation. sure: 0 to 1. others: what it could have been too. */
	public record Heard(boolean name, boolean known, String words, float sure, List<String> others) {
	}

	private Speech() {
	}

	private static Pointer create(String type, String iid) {
		PointerByReference out = new PointerByReference();
		Com.check(Com.OLE.CoCreateInstance(Com.guid(type), null, 1, Com.guid(iid), out));
		return out.getValue();
	}

	private static Pointer file(String path, int mode, Pointer format, Pointer wave) {
		Pointer s = create("715D9C59-4442-11D2-9605-00C04F8EE628", "12E3CCA9-7518-44C5-A5E7-BA5A79CB929E");
		Com.call(s, 17, new WString(path), mode, format, wave, 0L);
		return s;
	}

	/**
	 * Waits for "Hey Atomic" until keep is false. Must run on its own thread.
	 *
	 * @param wav  a sound file instead of the microphone, for tests
	 * @param phrases sentences that are understood better than free speech, asked for once the language of the recognizer is known (0x407 is German)
	 * The caller throws away everything that does not follow the name. Dictation has to run all the time, because it cannot be switched on fast enough.
	 */
	public static void listen(String wav, IntFunction<List<String>> phrases, BooleanSupplier keep, Consumer<Heard> heard) {
		Com.init();
		Pointer engine = null, input = null, context = null, names = null, free = null, list = null;
		try {
			engine = create("41B89B6B-9399-11D2-9623-00C04F8EE628", "C2B5F241-DAA0-4507-9E16-5A1EAA2B7A5C");
			input = wav == null ? create("CF3D2E50-53F2-11D2-960C-00C04F8EE628", "00000000-0000-0000-C000-000000000046") : file(wav, 0, null, null);
			Com.call(engine, 9, input, 1);
			context = Com.get(engine, 12);
			Com.call(context, 7); // an event to wait for
			long want = 1L << RECOGNITION | 1L << END | 1L << 30 | 1L << 33;
			Com.call(context, 10, want, want);
			Com.raw(context, 17, ALTERNATES);
			Memory status = new Memory(256);
			Com.call(engine, 18, status);
			int language = status.getShort(76) & 0xFFFF;
			names = Com.get(context, 14, (long) WAKE);
			Com.call(names, 3, language);
			called(names);
			Com.call(names, 10, 0);
			free = Com.get(context, 14, (long) FREE);
			Com.call(free, 20, Pointer.NULL, 0);
			Com.call(names, 19, WAKE, 1);
			Com.call(free, 22, 1);
			list = Com.get(context, 14, (long) PHRASE);
			Com.call(list, 3, language);
			Pointer start = Com.get(list, 4, new WString("list"), 1, 1, 1);
			for (String s : phrases.apply(language)) Com.call(list, 7, start, Pointer.NULL, new WString(s), new WString(" "), 1, 1f, Pointer.NULL);
			Com.call(list, 10, 0);
			Com.call(list, 19, 1, 1);
			Memory event = new Memory(32);
			IntByReference n = new IntByReference();
			while (keep.getAsBoolean()) {
				Com.raw(context, 8, 60);
				while (Com.raw(context, 11, 1, event, n) >= 0 && n.getValue() == 1) {
					int kind = event.getShort(0);
					if (kind == END && wav != null) return;
					if (kind != RECOGNITION) continue;
					Pointer result = event.getPointer(24);
					try {
						Heard h = read(result);
						if (h != null) heard.accept(h);
					} finally {
						Com.release(result);
					}
				}
			}
		} finally {
			Com.release(list, free, names, context, engine, input);
		}
	}

	private static void called(Pointer grammar) {
		Pointer start = Com.get(grammar, 4, new WString("name"), WAKE, 1, 1), next = Com.get(grammar, 6, start);
		for (String c : CALLS) word(grammar, start, next, c);
		for (String s : NAMES) word(grammar, next, Pointer.NULL, s);
	}

	private static void word(Pointer grammar, Pointer from, Pointer to, String s) {
		Com.call(grammar, 7, from, to, new WString(s), new WString(" "), 1, 1f, Pointer.NULL);
	}

	private static Heard read(Pointer result) {
		PointerByReference text = new PointerByReference(), phrase = new PointerByReference();
		Com.call(result, 3, phrase);
		Pointer p = phrase.getValue();
		long grammar = p.getLong(8);
		float sure = p.getFloat(88);
		Com.OLE.CoTaskMemFree(p);
		Com.call(result, 5, -1, -1, 1, text, Pointer.NULL);
		if (text.getValue() == null) return null;
		String s = text.getValue().getWideString(0).strip();
		Com.OLE.CoTaskMemFree(text.getValue());
		return grammar == WAKE ? new Heard(true, true, "", sure, List.of()) : new Heard(false, grammar == PHRASE, s, sure, others(result, s));
	}

	/** Other readings of the same sound, best first. */
	private static List<String> others(Pointer result, String first) {
		List<String> out = new java.util.ArrayList<>();
		Memory list = new Memory(8L * ALTERNATES);
		list.clear();
		IntByReference n = new IntByReference();
		if (Com.raw(result, 8, 0, -1, ALTERNATES, list, n) < 0) return out;
		for (int i = 0; i < Math.min(n.getValue(), ALTERNATES); i++) {
			Pointer p = list.getPointer(8L * i);
			if (p == null) continue;
			PointerByReference text = new PointerByReference();
			if (Com.raw(p, 5, -1, -1, 1, text, Pointer.NULL) >= 0 && text.getValue() != null) {
				String s = text.getValue().getWideString(0).strip();
				Com.OLE.CoTaskMemFree(text.getValue());
				if (!s.isEmpty() && !s.equalsIgnoreCase(first) && out.stream().noneMatch(s::equalsIgnoreCase)) out.add(s);
			}
			Com.release(p);
		}
		return out;
	}

	/** Reads text aloud and returns when it is finished or keep is false. wav: write a file instead of using the speakers, for tests. */
	public static void say(String text, boolean german, int volume, int speed, String wav, BooleanSupplier keep) {
		Com.init();
		Pointer voice = create("96749377-3391-11D2-9EE3-00C04F797396", "6C44DF74-72B9-4992-A1EC-EF996E0422D4"), out = null;
		try {
			if (wav != null) {
				Memory wave = new Memory(18); // 16 kHz, 16 bit, one channel
				wave.setShort(0, (short) 1);
				wave.setShort(2, (short) 1);
				wave.setInt(4, 16000);
				wave.setInt(8, 32000);
				wave.setShort(12, (short) 2);
				wave.setShort(14, (short) 16);
				wave.setShort(16, (short) 0);
				out = file(wav, 3, Com.guid("C31ADBAE-527F-4ff5-A230-F62BB61FF70C"), wave);
				Com.call(voice, 13, out, 1);
			}
			Com.call(voice, 30, (short) volume);
			Com.call(voice, 28, speed);
			String safe = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
			Com.call(voice, 20, new WString("<lang langid=\"" + (german ? "407" : "409") + "\">" + safe + "</lang>"), 1 | 8, Pointer.NULL); // in the background, with tags
			while (Com.raw(voice, 32, 60) == 1) if (!keep.getAsBoolean()) {
				Com.raw(voice, 20, Pointer.NULL, 2, Pointer.NULL);
				break;
			}
			if (out != null) Com.call(out, 18);
		} finally {
			Com.release(voice, out);
		}
	}
}
