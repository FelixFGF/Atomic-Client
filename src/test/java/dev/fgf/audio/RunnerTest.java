package dev.fgf.audio;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** The clock of the dances: on the beat, and never a jump. */
class RunnerTest {
	@Test
	void tempoCanBeForced() {
		for (int tempo : new int[]{1, 2}) {
			Beat.tempo = tempo;
			var run = new Beat.Runner();
			double dt = 1 / 144.0, period = 60 / 150.0;
			for (int i = 0; i < 144 * 20; i++) run.run(dt, i * dt / period % 1, period);
			double before = run.dance;
			for (int i = 0; i < 1440; i++) run.run(dt, (144 * 20 + i) * dt / period % 1, period);
			assertEquals(10 / period / tempo, run.dance - before, 0.1, "tempo " + tempo);
		}
		Beat.tempo = 0;
	}

	@Test
	void smoothAndOnTheBeat() {
		for (double bpm : new double[]{92, 128, 150, 174}) {
			var run = new Beat.Runner();
			var random = new Random(4);
			double last = 0, most = 0, worst = 0, dt = 1 / 144.0;
			for (int i = 0; i < 144 * 30; i++) {
				double now = i * dt, period = 60 / bpm * (1 + 0.002 * random.nextGaussian()); // the measured tempo is never quite the same
				boolean lost = now > 14 && now < 16; // the beat is lost for two seconds
				double phase = (now / (60 / bpm) + 0.01 * random.nextGaussian() + 1) % 1;
				run.run(dt, lost ? 0 : phase, lost ? 0 : period);
				double step = (run.dance - last) / dt;
				last = run.dance;
				if (i > 0) most = Math.max(most, step);
				assertTrue(step >= 0, "runs back");
				if (now > 8 && now < 14 || now > 22) {
					double beats = bpm > 138 ? run.dance * 2 : run.dance, off = beats - now / (60 / bpm);
					worst = Math.max(worst, Math.abs(off - Math.rint(off)) * 60 / bpm);
				}
			}
			System.out.printf("dance at %.0f: fastest %.2f per second, off by at most %.0f ms%n", bpm, most, worst * 1000);
			assertTrue(most < 1.6 * bpm / 60, "jumps, " + most);
			assertTrue(worst < 0.03, "beside the beat, " + worst);
		}
	}
}
