package dev.fgf.audio;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** By hand: gradlew liveSpeech. Windows reads sentences into a file and has to understand its own file. No microphone, no speakers. */
public final class SpeechCheck {
	public static void main(String[] a) throws Exception {
		System.setOut(new java.io.PrintStream(System.out, true, "UTF-8"));
		String[] said = {"Minimap aus", "nächstes Lied", "öffne die Einstellungen", "wie spät ist es", "mach Minimap an", "was ist das beste Schwert", "Heute ist schönes Wetter"};
		List<String> list = List.of("Minimap an", "Minimap aus", "mach Minimap an", "mach Minimap aus", "nächstes Lied", "öffne die Einstellungen", "wie spät ist es", "Himmel an", "Himmel aus");
		for (String t : said) for (String s : new String[]{"Hey Atomic, " + t, t}) {
			Path f = Files.createTempFile("speech", ".wav");
			List<Speech.Heard> got = new ArrayList<>();
			long start = System.nanoTime();
			try {
				Speech.say(s + ".", true, 100, 0, f.toString(), () -> true);
				Speech.listen(f.toString(), l -> list, () -> System.nanoTime() - start < 8e9, got::add);
			} finally {
				Files.deleteIfExists(f);
			}
			System.out.println(s + "  ->  " + got);
		}
	}
}
