package dev.orbital.skybreak;

import dev.orbital.Plan;
import java.util.function.Consumer;
import dev.orbital.util.RustMath;

/**
 * The Sky Breaks' own helpers: `vnoise` counted on its fuel meter, Rust's `clamp` as this port wrote it
 * ({@code RustMath.maxMin}), `Blocks::run`/`put`, `Plan::at` and `Plan::later` with what they cost on the meter, and the meter
 * (meter.rs). strike.rs's other helpers and Rust's number handling are {@code dev.orbital.util.RustMath}'s.
 */
final class SbUtil {
	private SbUtil() {}

	static final double TAU = 2.0 * Math.PI;

	/** strike.rs's `vnoise` ({@link RustMath#vnoise}), counted on this laser's meter as the Rust counts it. */
	static double vnoise(double x, double z, double scale, int seed) {
		Meter.spend(250);
		return RustMath.vnoise(x, z, scale, seed);
	}

	/** `Blocks::run` as the Rust counts it (`meter`: each call, before it merges or drops the run). */
	static void run(dev.orbital.Blocks b, int x, int z, int y0, int y1, String block) {
		Meter.spend(60 + 8L * b.palette.size());
		b.run(x, z, y0, y1, block);
	}

	static void put(dev.orbital.Blocks b, int x, int z, int y0, int y1, String block, String only, boolean surface) {
		Meter.spend(60 + 8L * b.palette.size());
		b.put(x, z, y0, y1, block, only, surface);
	}

	/** A command written out (the Rust's `Plan::at` counts it: `meter`). */
	static void at(Plan p, float t, String cmd) {
		Meter.spend(2_500);
		p.at(t, cmd);
	}

	/** `Plan::later`, as the Rust's tests have it: each stage as if on a tick of its own (the meter reset as it begins). */
	static void later(Plan p, float at, Consumer<Plan> f) {
		p.later(at, q -> {
			Meter.reset();
			f.accept(q);
		});
	}

	/**
	 * The Rust mod's fuel meter (meter.rs): the work a stage does, counted so a stage stops after about as much as a tick may
	 * spend. The port counts what the Rust counts so the stages take the same share of the land each.
	 */
	static final class Meter {
		private static long spent;

		static void reset() {
			spent = 0;
		}

		static void spend(long n) {
			spent += n;
		}

		static long spent() {
			return spent;
		}
	}
}
