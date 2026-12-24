package dev.orbital.plasma;

import static dev.orbital.plasma.PsGeo.CROWN_BASE;
import static dev.orbital.plasma.PsGeo.CROWN_H;
import static dev.orbital.plasma.PsGeo.CROWN_N;

/**
 * The crown: the molten land's splash round the crater as it froze. Tongues thrown up and outward off the rim, each a bundle of strands
 * that leave it together, webbed low down, then tear apart, thin to points and droop over; the tallest away from the firer, low on
 * their side so they see into it. Worked out once into a box of bytes: 0 nothing, 1 web, 2 the thick of a strand or the foot, 3 thin
 * ends. Blocks from the crater's middle; layer 0 is CROWN_BASE under its ground. Not cheap (tens of ms): clients make it off the render
 * thread.
 */
public final class PsCrown {
	private static final int TONGUES = 13;
	private final int seed;
	private final byte[] box = new byte[CROWN_N * CROWN_N * CROWN_H];

	/** One strand's way: off the rim at (x, z), thrown outward and up, `turn` sideways, `high` its top, `far` how far out it gets. */
	private record Strand(double x, double z, double ox, double oz, double high, double far, double turn, double thick, double end) {
		double[] at(double s) {
			double out = far * (.35 * s + .65 * s * s), side = turn * s * s;
			return new double[] {x + ox * out - oz * side, -5 + (high + 5) * (2 * s - s * s), z + oz * out + ox * side};
		}

		double wide(double s) {
			double u = Math.min(1, s / end);
			return thick * Math.pow(1 - u, .9) + .5;
		}
	}

	public PsCrown(float seed, float gap) {
		this.seed = (int) seed * 7919 + 17;
		foot(gap);
		for (int k = 0; k < TONGUES; k++) {
			double a = (k + .9 * (h(k, 1) - .5)) * 2 * Math.PI / TONGUES, off = Math.abs(Math.IEEEremainder(a - gap, 2 * Math.PI));
			double away = PsGeo.smooth(.3, 2.2, off), big = Math.pow(h(k, 2), 1.4);
			double high = (10 + 26 * big) * (.45 + .6 * away), far = high * (.16 + .42 * h(k, 3)), turn = (h(k, 4) - .5) * high * .45;
			int n = 3 + (int) (h(k, 5) * 2.5 + big * 2);
			double span = (3.2 + 2.2 * h(k, 6) + 2 * big) * n / PsGeo.CRATER_R * .62;
			Strand last = null;
			for (int i = 0; i < n; i++) {
				double q = n == 1 ? 0 : 2.0 * i / (n - 1) - 1, b = a + q * span / 2, r = PsGeo.CRATER_R - 2 + 3 * (h(k * 16 + i, 7) - .5);
				// (the middle ones go highest; each its own way)
				double hi = high * (1 - .5 * q * q) * (.72 + .5 * h(k * 16 + i, 8));
				Strand s = new Strand(Math.cos(b) * r, Math.sin(b) * r, Math.cos(b), Math.sin(b), Math.min(hi, CROWN_H - CROWN_BASE - 3),
						far * (.7 + .6 * h(k * 16 + i, 9)), turn + q * high * .16 + (h(k * 16 + i, 10) - .5) * 5, 1.6 + 1.4 * h(k * 16 + i, 11) + 1.0 * big, .86 + .3 * h(k * 16 + i, 12));
				strand(s);
				if (last != null) {
					web(last, s, .34 + .3 * h(k * 16 + i, 13));
				}
				last = s;
			}
		}
		drop();
	}

	/** Crumbs joined to nothing taken away (a strand's end thinner than a block skips some): what is kept is joined to the foot face to face. */
	private void drop() {
		int n = CROWN_N, top = 0;
		boolean[] kept = new boolean[box.length];
		int[] stack = new int[box.length];
		for (int i = 0; i < n * n * CROWN_BASE; i++) {
			if (box[i] != 0) {
				kept[i] = true;
				stack[top++] = i;
			}
		}
		while (top > 0) {
			int at = stack[--top], x = at % n, z = at / n % n, l = at / (n * n);
			for (int c = 0; c < 27; c++) {
				if (Math.abs(c % 3 - 1) + Math.abs(c / 3 % 3 - 1) + Math.abs(c / 9 - 1) != 1) {
					continue;
				}
				int i = x + c % 3 - 1, k = z + c / 3 % 3 - 1, y = l + c / 9 - 1;
				if (i < 0 || k < 0 || y < 0 || i >= n || k >= n || y >= CROWN_H) {
					continue;
				}
				int to = (y * n + k) * n + i;
				if (box[to] != 0 && !kept[to]) {
					kept[to] = true;
					stack[top++] = to;
				}
			}
		}
		for (int i = 0; i < box.length; i++) {
			if (!kept[i]) {
				box[i] = 0;
			}
		}
	}

	private double h(int k, int c) {
		return PsGeo.hash(k, c, seed);
	}

	private void put(int x, int y, int z, int kind) {
		int i = x + CROWN_N / 2, k = z + CROWN_N / 2, l = y + CROWN_BASE;
		if (i >= 0 && k >= 0 && l >= 0 && i < CROWN_N && k < CROWN_N && l < CROWN_H) {
			int at = (l * CROWN_N + k) * CROWN_N + i;
			if (box[at] == 0 || kind == 2) {
				box[at] = (byte) kind;
			}
		}
	}

	private void ball(double x, double y, double z, double r, int kind) {
		int R = (int) Math.ceil(r);
		int bx = (int) Math.floor(x), by = (int) Math.floor(y), bz = (int) Math.floor(z);
		put(bx, by, bz, kind);
		for (int dy = -R; dy <= R; dy++) {
			for (int dz = -R; dz <= R; dz++) {
				for (int dx = -R; dx <= R; dx++) {
					double ex = bx + dx + .5 - x, ey = by + dy + .5 - y, ez = bz + dz + .5 - z;
					if (ex * ex + ey * ey + ez * ez < r * r) {
						put(bx + dx, by + dy, bz + dz, kind);
					}
				}
			}
		}
	}

	private void strand(Strand s) {
		int n = (int) (3 * (s.high + s.far) * s.end) + 8;
		for (int i = 0; i <= n; i++) {
			double u = s.end * i / n, w = s.wide(u);
			double[] p = s.at(u);
			w *= .8 + .4 * PsGeo.noise(p[0] * .4, p[1] * .22, p[2] * .4);
			ball(p[0], p[1], p[2], w, w > 1.25 ? 2 : 3);
		}
	}

	/** The sheet between two strands, up to a ragged edge at about `to` of their way, torn. */
	private void web(Strand a, Strand b, double to) {
		int n = (int) (2.2 * (a.high + a.far)) + 8;
		for (int i = 0; i <= n; i++) {
			double s = (double) i / n;
			if (s > to + .16) {
				break;
			}
			double[] p = a.at(s), q = b.at(s);
			int m = (int) (2.2 * Math.hypot(Math.hypot(p[0] - q[0], p[2] - q[2]), p[1] - q[1])) + 1;
			for (int j = 0; j <= m; j++) {
				double v = (double) j / m, sag = 4 * v * (1 - v);
				double x = p[0] + (q[0] - p[0]) * v, y = p[1] + (q[1] - p[1]) * v, z = p[2] + (q[2] - p[2]) * v;
				if (s > to * (1 - .35 * sag) + .14 * (PsGeo.noise(x * .5, y * .2, z * .5) - .5) || y > 6 && PsGeo.noise(x * .33 + 7, y * .16, z * .33) > .66) {
					continue;
				}
				ball(x, y, z, .55 + 1.3 * Math.max(0, 1 - s / to), s < .12 ? 2 : 1);
			}
		}
	}

	/** The rim the tongues stand on: an uneven lip of slumped glass, its edge ragged, broken down low in places. */
	private void foot(double gap) {
		for (int z = -CROWN_N / 2; z < CROWN_N / 2; z++) {
			for (int x = -CROWN_N / 2; x < CROWN_N / 2; x++) {
				double px = x + .5, pz = z + .5, r = Math.hypot(px, pz);
				if (r < PsGeo.CRATER_R - 9 || r > PsGeo.CRATER_R + 12) {
					continue;
				}
				double a = Math.atan2(pz, px), c = Math.cos(a), s = Math.sin(a);
				double mid = PsGeo.CRATER_R - 2 + 5 * (PsGeo.noise(c * 3 + 20, s * 3, seed & 255) - .5);
				double tall = -1 + 10 * Math.pow(PsGeo.noise(c * 6 + 50, s * 6, seed & 255), 1.5) + 2.5 * (PsGeo.noise(px * .4, 3, pz * .4) - .5);
				double d = r - mid, top = tall - (d > 0 ? d * d * .12 + d * .5 : d * d * .3);
				for (int y = -CROWN_BASE; y < top; y++) {
					if (d > -3.5 - .5 * -Math.min(0, y) * .6 && (y < 0 || top - y < 6)) {
						put(x, y, z, 2);
					}
				}
			}
		}
	}

	/** 0 nothing, 1 web, 2 the thick of a strand or the foot, 3 a thin end: the block at (x, y, z), y from the crater's ground. */
	public int at(int x, int y, int z) {
		int i = x + CROWN_N / 2, k = z + CROWN_N / 2, l = y + CROWN_BASE;
		return i < 0 || k < 0 || l < 0 || i >= CROWN_N || k >= CROWN_N || l >= CROWN_H ? 0 : box[(l * CROWN_N + k) * CROWN_N + i];
	}

	/** Its bits and the coarse ones, as the table holds them from CROWN on. */
	public int[] bits() {
		int[] w = new int[PsGeo.WORDS - PsGeo.CROWN];
		int n = CROWN_N, coarse = PsGeo.COARSE - PsGeo.CROWN;
		for (int at = 0; at < box.length; at++) {
			if (box[at] != 0) {
				int i = at % n, k = at / n % n, l = at / (n * n);
				w[at >> 5] |= 1 << (at & 31);
				int c = ((l >> 2) * (n / 4) + (k >> 2)) * (n / 4) + (i >> 2);
				w[coarse + (c >> 5)] |= 1 << (c & 31);
			}
		}
		return w;
	}

	/** What a block of it is, once frozen. */
	public String block(int kind, int x, int y, int z) {
		double n = PsGeo.noise(x * .17 + 5, y * .11, z * .17) + .18 * PsGeo.hash(x, y, z ^ seed), g = PsGeo.hash(x, z, y ^ seed);
		return switch (kind) {
			case 2 -> y < 3 && Math.abs(PsGeo.noise(x * .16, y * .16, z * .16) - .5) < .035 ? "minecraft:magma_block" : g < .035 ? "minecraft:crying_obsidian" : y > 16 && n > .62 ? "minecraft:black_stained_glass" : "minecraft:obsidian";
			case 3 -> n > .62 ? "minecraft:purple_stained_glass" : "minecraft:black_stained_glass";
			default -> n > .74 ? "minecraft:purple_stained_glass" : n > .62 ? "minecraft:tinted_glass" : "minecraft:black_stained_glass";
		};
	}
}
