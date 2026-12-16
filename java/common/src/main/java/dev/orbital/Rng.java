package dev.orbital;

import java.util.List;

/**
 * strike.rs's `Rng`: xorshift64* seeded through a Weyl multiply, so a strike at the same spot throws the same rubble and digs
 * the same craters as on Horizon, draw for draw. Every plan's numbers come from here: each method below makes exactly one draw,
 * as the Rust's does, so the draws stay in step with it.
 */
public final class Rng {
	private static final long SEED_MUL = 0x9E3779B97F4A7C15L;
	private static final long OUT_MUL = 0x2545F4914F6CDD1DL;
	/** 2^-53: a draw's top 53 bits as a number in [0, 1). */
	private static final double UNIT = 0x1.0p-53;

	private long state;

	public Rng(long seed) {
		// (odd, so never zero: xorshift stays at zero for ever)
		state = seed * SEED_MUL | 1L;
	}

	/** A number in [0, 1). */
	public double next() {
		long x = state;
		x ^= x >>> 12;
		x ^= x << 25;
		x ^= x >>> 27;
		state = x;
		return ((x * OUT_MUL) >>> 11) * UNIT;
	}

	/** A number in [a, b). */
	public double uniform(double a, double b) {
		return a + (b - a) * next();
	}

	/** A whole number from a to b, both included (the Rust's `int`). */
	public int integer(int a, int b) {
		return a + (int) Math.floor(next() * (b - a + 1));
	}

	public <T> T pick(List<T> items) {
		return items.get(index(items.size()));
	}

	@SafeVarargs
	public final <T> T pick(T... items) {
		return items[index(items.length)];
	}

	private int index(int n) {
		return Math.min((int) (next() * n), n - 1);
	}

	/**
	 * One of the blocks of `items[from..]`, as likely as its share (the Rust's `weighted`, which the plans give `lining[1..]`:
	 * the patches mottled over a fused wall). The sum and the walk down it are in f32 as the Rust's are, so a draw on a boundary
	 * picks the same block.
	 */
	public String weighted(Laser.Lining[] items, int from) {
		float total = 0f;
		for (int i = from; i < items.length; i++) {
			total += items[i].share();
		}
		float r = (float) next() * total;
		for (int i = from; i < items.length; i++) {
			float w = items[i].share();
			if (r < w) {
				return items[i].block();
			}
			r -= w;
		}
		return items[items.length - 1].block();
	}
}
