package dev.fgf.audio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class BeatTrackerTest {
	/** Kick on every beat, snare on 2 and 4, hats between, chords and noise. offset = time of the first kick. */
	static float song(double t, double bpm, double offset, Random r, float volume) {
		double beat = (t - offset) * bpm / 60;
		if (beat < 0) return 0;
		int n = (int) beat;
		double s = (beat - n) * 60 / bpm, half = (beat * 2 - Math.floor(beat * 2)) * 30 / bpm;
		double v = 0.7 * Math.exp(-s * 16) * Math.sin(2 * Math.PI * (50 * s + 4 * (1 - Math.exp(-s * 30))));
		if (n % 2 == 1) v += 0.35 * Math.exp(-s * 22) * r.nextGaussian();
		v += 0.10 * Math.exp(-half * 60) * r.nextGaussian();
		v += 0.12 * Math.sin(2 * Math.PI * 220 * t) + 0.08 * Math.sin(2 * Math.PI * 277.2 * t) + 0.01 * r.nextGaussian();
		return (float) (v * volume);
	}

	@ParameterizedTest
	@CsvSource({"128,0.8", "92,0.8", "174,0.8", "75,0.8", "140,0.03", "103.7,0.5"})
	void findsTempoAndExactPosition(double bpm, float volume) {
		BeatTracker t = new BeatTracker();
		Random r = new Random(5);
		double offset = 0.137, worst = 0;
		int total = 20 * BeatTracker.RATE;
		for (int i = 0; i < total; i++) {
			t.add(song((double) i / BeatTracker.RATE, bpm, offset, r, volume));
			if (i > 10 * BeatTracker.RATE && i % 4410 == 0) {
				double at = (double) i / BeatTracker.RATE + t.lastBeat(), p = 60 / bpm, off = (at - offset) / p;
				worst = Math.max(worst, Math.abs(off - Math.rint(off)) * p);
			}
		}
		// very fast songs may be felt at half speed, then every second beat is hit exactly
		double felt = bpm > 150 && t.bpm() < 100 ? bpm / 2 : bpm;
		assertEquals(felt, t.bpm(), felt * 0.01);
		assertTrue(worst < 0.025, "beat off by " + worst * 1000 + " ms");
		assertTrue(t.confidence > 0.3, "confidence " + t.confidence);
	}

	/** Hard techno: 12 s drums, 9 s break with pad and hats only, then drums again. */
	@ParameterizedTest
	@CsvSource({"150", "158", "145"})
	void staysSilentInABreak(double bpm) {
		BeatTracker t = new BeatTracker();
		Random r = new Random(9);
		int quiet = 0, hits = 0, breakSteps = 0, drumSteps = 0;
		for (int i = 0; i < 33 * BeatTracker.RATE; i++) {
			double at = (double) i / BeatTracker.RATE, beat = at * bpm / 60, s = (beat - Math.floor(beat)) * 60 / bpm, half = (beat * 2 - Math.floor(beat * 2)) * 30 / bpm;
			boolean drums = at < 12 || at > 21;
			double v = 0.10 * Math.sin(2 * Math.PI * 110 * at) + 0.05 * Math.exp(-half * 60) * r.nextGaussian() + 0.005 * r.nextGaussian();
			if (drums) v += 0.8 * Math.exp(-s * 14) * Math.sin(2 * Math.PI * (48 * s + 5 * (1 - Math.exp(-s * 35))));
			if (!t.add((float) v)) continue;
			if (at > 13 && at < 21) {
				breakSteps++;
				if (t.punch == 0) quiet++;
			}
			if (at > 9 && at < 12 || at > 21.6) {
				drumSteps++;
				if (t.punch > 0) hits++;
			}
		}
		assertTrue(quiet > 0.95 * breakSteps, "break: quiet in " + quiet + " of " + breakSteps);
		assertTrue(hits > 0.95 * drumSteps, "drums: hits in " + hits + " of " + drumSteps);
		assertEquals(bpm, t.bpm() < 100 ? t.bpm() * 2 : t.bpm(), bpm * 0.01);
	}

	/** What fools a beat finder: bass louder than the kick between the beats, rumble, clap and hats on every 16th. */
	private static double techno(double at, double bpm, double offset, int kind, Random r) {
		double beat = (at - offset) * bpm / 60;
		if (beat < 0) return 0;
		int n = (int) beat;
		double sec = 60 / bpm, s = (beat - n) * sec, off = (beat + 0.5 - Math.floor(beat + 0.5)) * sec, six = (beat * 4 - Math.floor(beat * 4)) * sec / 4;
		double v = 0.75 * Math.exp(-s * 15) * Math.sin(2 * Math.PI * (47 * s + 6 * (1 - Math.exp(-s * 40)))) + 0.15 * Math.exp(-s * 200) * r.nextGaussian();
		v += 0.05 * Math.exp(-six * 70) * r.nextGaussian() + 0.01 * r.nextGaussian();
		if (kind == 0) v += 0.5 * Math.exp(-off * 9) * Math.signum(Math.sin(2 * Math.PI * 55 * off)) * 0.8 + 0.16 * Math.exp(-off * 25) * r.nextGaussian();
		if (kind == 1) v += 0.35 * (1 - Math.exp(-s * 25)) * Math.sin(2 * Math.PI * 43 * at) * (0.6 + 0.4 * Math.sin(2 * Math.PI * beat * 4));
		if (kind == 2) v += (n % 2 == 1 ? 0.45 : 0) * Math.exp(-s * 18) * r.nextGaussian() + 0.25 * Math.sin(2 * Math.PI * 220 * at) * (((int) (beat * 4)) % 3 == 0 ? Math.exp(-six * 12) : 0);
		return Math.tanh(2.2 * v) * 0.6; // hard techno is loud and distorted
	}

	@ParameterizedTest
	@CsvSource({"150,0", "155,0", "165,0", "140,0", "150,1", "160,1", "145,1", "150,2", "170,2", "138,2", "132,0"})
	void findsTheKickInHardTechno(double bpm, int kind) {
		BeatTracker t = new BeatTracker();
		Random r = new Random(11);
		double worst = 0, first = -1;
		for (int i = 0; i < 24 * BeatTracker.RATE; i++) {
			double now = (double) i / BeatTracker.RATE;
			if (!t.add((float) techno(now, bpm, 0.21, kind, r)) || t.bpm() == 0) continue;
			if (first < 0) first = now;
			double p = 60 / bpm, off = (now + t.lastBeat() - 0.21) / p, bad = Math.abs(off - Math.rint(off)) * p;
			if (now > 12) worst = Math.max(worst, bad);
		}
		assertEquals(bpm, t.bpm(), bpm * 0.01, "tempo");
		assertTrue(worst < 0.03, "beat off by " + Math.round(worst * 1000) + " ms");
		assertTrue(first < 7, "found after " + first + " s");
	}

	@Test
	void followsNewSong() {
		BeatTracker t = new BeatTracker();
		Random r = new Random(1);
		for (int i = 0; i < 12 * BeatTracker.RATE; i++) t.add(song((double) i / BeatTracker.RATE, 128, 0, r, 0.6f));
		for (int i = 0; i < 12 * BeatTracker.RATE; i++) t.add(song((double) i / BeatTracker.RATE, 96, 0.2, r, 0.6f));
		assertEquals(96, t.bpm(), 1);
	}

	@Test
	void inventsNoBeat() {
		BeatTracker t = new BeatTracker();
		for (int i = 0; i < 10 * BeatTracker.RATE; i++) t.add(0);
		assertEquals(0, t.bpm());
		Random r = new Random(3);
		for (int i = 0; i < 15 * BeatTracker.RATE; i++) t.add((float) r.nextGaussian() * 0.1f);
		assertTrue(t.confidence < 0.12, "noise gives confidence " + t.confidence);
	}
}
