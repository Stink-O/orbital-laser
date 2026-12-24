package dev.orbital.plasma;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.payload.PlLand;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.List;

/**
 * The Plasma's land: read once round the target, then cut as the beam goes: a trench lined in glass with its edges charred, and at the
 * end a crater, the trees round it felled outward, the shaft and the crown. Offsets from the target block; heights are the world's.
 */
final class PsLand {
	static final int READ = 215, W = 2 * READ + 1, PARTS = 24;
	private static final String M = "minecraft:";
	private static final int NONE = Integer.MIN_VALUE;
	private final int bx, bz, seed;
	/** Each column's ground as read (NONE: not), its top, its trunk; its floor now, and whether what stood on it is gone. */
	private final int[] ground = new int[W * W], top = new int[W * W], floor = new int[W * W], wtop = new int[W * W];
	private final byte[] trunk = new byte[W * W], state = new byte[W * W];
	/** Water or lava stands on it (LAVA: lava, left alone); cleared, cut and lined; in the shaft. */
	private static final int WET = 1, BARE = 2, GLASS = 4, SHAFT = 8, LAVA = 16;
	private static final String FIRE = M + "fire";
	/**
	 * What the last burns boiled, for its steam (PsPlan.burn reads and clears it): how many water columns the trench cut into, the
	 * water's height there; how many round it it boiled down, and a few of them, x, z (from the target) and the water's height now.
	 */
	int hissed, hissY = Integer.MIN_VALUE, boiled, steamN;
	final int[] steam = new int[3 * 6];

	PsLand(int bx, int bz, int seed) {
		this.bx = bx;
		this.bz = bz;
		this.seed = seed;
		java.util.Arrays.fill(ground, NONE);
	}

	private static int at(int x, int z) {
		return x < -READ || z < -READ || x > READ || z > READ ? -1 : (z + READ) * W + x + READ;
	}

	private double h(int x, int z, int c) {
		return PsGeo.hash(x, z, c * 31 + seed);
	}

	private double n(double x, double z, double scale, int c) {
		return PsGeo.noise(x / scale + c * 7.3, c, z / scale);
	}

	/** Part `part` of PARTS of the columns it reads: bands across the disc. */
	int[] band(int part) {
		int z0 = -READ + part * W / PARTS, z1 = -READ + (part + 1) * W / PARTS;
		int[] out = new int[(z1 - z0) * W * 2];
		int c = 0;
		for (int z = z0; z < z1; z++) {
			for (int x = -READ; x <= READ; x++) {
				if (x * x + z * z <= READ * READ) {
					out[c++] = bx + x;
					out[c++] = bz + z;
				}
			}
		}
		return java.util.Arrays.copyOf(out, c);
	}

	/** An answer taken in; the columns not loaded yet, to ask for again. */
	int[] take(Columns.Answer a) {
		List<int[]> miss = new ArrayList<>();
		PlLand.takeInEach(a, new PlLand.Sink() {
			@Override
			public void put(int x, int z, PlLand.Column c) {
				int i = at(x - bx, z - bz);
				if (i >= 0 && state[i] == 0) {
					ground[i] = floor[i] = c.g;
					top[i] = wtop[i] = c.top;
					trunk[i] = (byte) c.trunk;
					state[i] = (byte) (c.fluid ? WET | (c.lava ? LAVA : 0) : 0);
				}
			}

			@Override
			public void missing(int x, int z) {
				miss.add(new int[] {x, z});
			}
		});
		int[] out = new int[miss.size() * 2];
		for (int i = 0; i < miss.size(); i++) {
			out[2 * i] = miss.get(i)[0];
			out[2 * i + 1] = miss.get(i)[1];
		}
		return out;
	}

	int groundAt(int x, int z, int or) {
		int i = at(x, z);
		return i < 0 || ground[i] == NONE ? or : ground[i];
	}

	private String lining(int x, int z, double hot) {
		double g = h(x, z, 3), v = n(x, z, 6, 2);
		return M + (Math.abs(n(x, z, 7, 11) - .5) < .022 + .03 * hot && g < .8 ? "magma_block" : g < .03 ? "crying_obsidian" : v + .3 * g > .62 ? "black_stained_glass" : v < .34 ? "smooth_basalt" : "obsidian");
	}

	/** Burnt ground, `near` 1 at the heat's edge to 0 at its reach. */
	private String char_(int x, int z, double near) {
		double g = h(x, z, 4), v = near + .55 * (n(x, z, 8, 3) - .5) + .12 * (g - .5), vein = Math.abs(n(x, z, 6, 12) - .5);
		return v > .6 && vein < .03 ? M + "magma_block" : v > .5 ? M + (n(x, z, 5, 13) < .56 ? "blackstone" : "smooth_basalt") : v > .24 ? M + (n(x, z, 5, 13) < .4 ? "blackstone" : "coarse_dirt")
				: v > .08 ? M + (g < .7 ? "coarse_dirt" : "podzol") : g < v + .12 ? M + "coarse_dirt" : null;
	}

	/** What stood on the column gone, but for `stump` blocks of a trunk, burnt. */
	private void bare(Blocks b, int i, int x, int z, int stump) {
		if ((state[i] & BARE) != 0) {
			return;
		}
		state[i] |= BARE;
		int from = floor[i] + 1;
		if (stump > 0 && trunk[i] > 0) {
			int s = Math.min(stump, trunk[i]);
			b.run(bx + x, bz + z, from, from + s - 1, M + "basalt[axis=y]");
			from += s;
		}
		if (top[i] >= from) {
			b.run(bx + x, bz + z, from, top[i], M + "air");
		}
		top[i] = from - 1; // (a stump goes with its ground, if that is cut later)
	}

	private void cut(Blocks b, int i, int x, int z, int to, double hot) {
		if (to >= floor[i] && (state[i] & GLASS) != 0) {
			return;
		}
		to = Math.min(to, floor[i]);
		int up = Math.max(top[i], floor[i]);
		if (up > to) {
			b.run(bx + x, bz + z, to + 1, up, M + "air");
		}
		b.run(bx + x, bz + z, to - 1, to - 1, M + "obsidian");
		b.run(bx + x, bz + z, to, to, lining(x, z, hot));
		floor[i] = top[i] = to;
		state[i] |= BARE | GLASS;
	}

	/**
	 * The beam's foot at (x, z) from the target's middle: the trench under it, the burning beside it with fires left on it, and the water
	 * round it boiled away, what is not done already.
	 */
	void burn(Blocks b, double x, double z) {
		int r = (int) Math.ceil(PsGeo.BOIL * 1.12 + 1);
		for (int k = (int) Math.floor(z) - r; k <= z + r; k++) {
			for (int j = (int) Math.floor(x) - r; j <= x + r; j++) {
				int i = at(j, k);
				if (i < 0 || ground[i] == NONE) {
					continue;
				}
				double d = Math.hypot(j - x, k - z);
				if (d > r || d >= PsGeo.SCORCH && (state[i] & (WET | LAVA)) != WET) {
					continue; // (past the scorch only water is touched)
				}
				double w = PsGeo.TRENCH_W * (.78 + .5 * n(j, k, 9, 0));
				if (d < w) {
					double u = d / w;
					int to = ground[i] - (int) Math.round(PsGeo.TRENCH_D * (1 - u * u) * (.8 + .4 * n(j, k, 5, 1)));
					if (to < floor[i] || (state[i] & GLASS) == 0) {
						if ((state[i] & (WET | LAVA | GLASS)) == WET && top[i] > floor[i]) {
							hissed++;
							hissY = Math.max(hissY, top[i]);
						}
						cut(b, i, j, k, to, 1);
					}
				} else if ((state[i] & (WET | LAVA)) == WET) {
					boil(b, i, j, k, d, w);
				} else if ((state[i] & (BARE | WET)) == 0 && d < PsGeo.SCORCH * (.6 + .4 * h(j, k, 5))) {
					double near = 1 - (d - w) / (PsGeo.SCORCH - w);
					bare(b, i, j, k, near > .75 ? 0 : 1 + (int) (h(j, k, 6) * 6));
					String c = char_(j, k, near);
					if (c != null) {
						b.run(bx + j, bz + k, ground[i], ground[i], c);
						// (fires left burning on it, thick by the trench, a few out to its edge)
						fire(b, i, j, k, .03 + .24 * near * near, 21);
					}
				}
			}
		}
	}

	/** A fire on top of the column, by chance `p` (its own of hash `c`), where nothing is over it. */
	private void fire(Blocks b, int i, int j, int k, double p, int c) {
		if (h(j, k, c) < p) {
			b.put(bx + j, bz + k, top[i] + 1, top[i] + 1, FIRE, M + "air", false);
			top[i]++; // (taken with the column if it is cut later)
		}
	}

	/**
	 * Water by the trench boiled down, from the trench's edge (all but dry) out to a ragged reach (hardly touched): the deeper it stood,
	 * the more goes, so the water sinks in a soft basin round the cut rather than standing in a wall beside it. A column boiled dry is bare.
	 */
	private void boil(Blocks b, int i, int j, int k, double d, double w) {
		double reach = PsGeo.BOIL * (.62 + .5 * n(j, k, 10, 19)) + 2 * (h(j, k, 19) - .5);
		if (d >= reach) {
			return;
		}
		double u = PsGeo.clamp01((d - w) / Math.max(reach - w, 1)), gone = Math.pow(1 - u * u * (3 - 2 * u), 1.4) * (.9 + .2 * h(j, k, 20));
		int to = ground[i] + (int) Math.floor((wtop[i] - ground[i]) * (1 - gone) + .5 * h(j, k, 22));
		if (to >= top[i]) {
			return;
		}
		b.run(bx + j, bz + k, to + 1, top[i], M + "air");
		top[i] = to;
		boiled++;
		int s = boiled <= 6 ? boiled - 1 : (int) (h(j, k, boiled) * boiled);
		if (s < 6) {
			steam[3 * s] = j;
			steam[3 * s + 1] = k;
			steam[3 * s + 2] = to;
			steamN = Math.max(steamN, s + 1);
		}
		if (to <= floor[i]) {
			// (boiled dry: the bed baked where it was hottest)
			state[i] = (byte) (state[i] & ~WET | BARE);
			String c = u < .5 ? char_(j, k, .7 * (1 - 2 * u)) : null;
			if (c != null) {
				b.run(bx + j, bz + k, floor[i], floor[i], c);
			}
		}
	}

	/** Where a bolt struck at (x, z): a small divot blasted out and burnt black, glowing at its heart, the ground round it charred and
	 * what grew on it burnt off. `big` for one from the clouds. */
	void scar(Blocks b, double x, double z, boolean big) {
		int s = (int) Math.floor(x * 7 + z * 13);
		// (no two of a size, most of them small, and burnt out in tongues to some sides: from above even round ones all alike were a pattern)
		double q = h(s, 1, 14), of = .55 + .75 * q * q, R = ((big ? 5.0 : 3.4) + 1.4 * q) * of, D = ((big ? 3.6 : 2.4) + 1.0 * h(s, 2, 14)) * Math.min(of + .15, 1), C = R * (2.3 + .9 * h(s, 3, 14));
		double turn = 6.2832 * h(s, 4, 14), turn2 = 6.2832 * h(s, 5, 14);
		int r = (int) Math.ceil(C * 1.32) + 1;
		for (int k = (int) Math.floor(z) - r; k <= z + r; k++) {
			for (int j = (int) Math.floor(x) - r; j <= x + r; j++) {
				int i = at(j, k);
				if (i < 0 || ground[i] == NONE || (state[i] & (WET | GLASS)) != 0) {
					continue;
				}
				double d = Math.hypot(j - x, k - z), wob = .75 + .5 * n(j, k, 2.5, 15), u = d / (R * wob), way = Math.atan2(k - z, j - x);
				double tongue = .56 + .26 * Math.cos(way * 2 - turn) + .18 * Math.cos(way * 5 - turn2);
				if (u < 1) {
					int to = floor[i] - (int) Math.round(D * (1 - u * u) * (.75 + .5 * h(j, k, 16)));
					int up = Math.max(top[i], floor[i]);
					if (up > to) {
						b.run(bx + j, bz + k, to + 1, up, M + "air");
					}
					double hg = h(j, k, 17);
					b.run(bx + j, bz + k, to, to, M + (u < .35 && hg < .45 ? "magma_block" : hg < .55 ? "blackstone" : hg < .85 ? "smooth_basalt" : "coarse_dirt"));
					floor[i] = top[i] = to;
					state[i] |= BARE;
				} else if (d < C * (.35 + .75 * tongue) * (.6 + .6 * n(j, k, 3, 18))) {
					double near = 1 - (d - R * wob) / Math.max(C - R * wob, 1);
					if (top[i] - floor[i] <= 1 && (state[i] & BARE) == 0) {
						if (top[i] > floor[i]) {
							b.run(bx + j, bz + k, top[i], top[i], M + "air"); // (the grass and flowers burnt off)
						}
						top[i] = floor[i];
						String c = char_(j, k, .25 + .75 * near);
						if (c != null) {
							b.run(bx + j, bz + k, floor[i], floor[i], c);
						}
					}
				}
			}
		}
	}

	/** The crater round (cx, cz), its ground's height gc, and the land round it swept: columns with z in [k0, k1), each with the rest of its chunk. */
	void crater(Blocks b, Blocks logs, int cx, int cz, int gc, int k0, int k1) {
		for (int k = k0; k < k1; k++) {
			for (int j = cx - (int) PsGeo.SWEEP; j <= cx + PsGeo.SWEEP; j++) {
				int i = at(j, k);
				if (i < 0 || ground[i] == NONE) {
					continue;
				}
				double dx = j - cx, dz = k - cz, r = Math.hypot(dx, dz), R = PsGeo.CRATER_R + 3 * (n(j, k, 11, 4) - .5);
				double edge = PsGeo.SWEEP * (.82 + .18 * n(j, k, 8, 6));
				if (r < shaftR(j - cx, k - cz)) {
					continue; // (the shaft's: its mouth left open; the crater goes right up to its edge, or what is between stands in it)
				}
				if (r < R + 9) {
					int base = Math.min(ground[i], gc + 2), to;
					if (r < R) {
						to = base - (int) Math.round(PsGeo.CRATER_D * (1 - Math.pow(r / R, 2.2)) + 2.4 * (n(j, k, 6, 5) - .5));
					} else {
						to = Math.min(ground[i], gc + 1 + (int) (r - R));
					}
					if (r < R + 5 * h(j, k, 7) || to < ground[i]) {
						cut(b, i, j, k, to, .7);
					} else {
						bare(b, i, j, k, 0);
						b.run(bx + j, bz + k, floor[i], floor[i], M + "blackstone");
						fire(b, i, j, k, .07, 23);
					}
				} else if (r < edge && (state[i] & (BARE | WET)) == 0) {
					double near = 1 - (r - R - 9) / (edge - R - 9); // (0 at its edge: it breaks up into patches there)
					int tall = trunk[i];
					bare(b, i, j, k, tall >= 3 ? 1 : 0);
					if (tall >= 3) {
						felled(logs, j, k, dx / r, dz / r, tall + 2);
					}
					String c = char_(j, k, near * .85);
					if (c != null) {
						b.run(bx + j, bz + k, ground[i], ground[i], c);
						fire(b, i, j, k, .015 + .07 * near, 24);
					}
				}
			}
		}
	}

	/** A trunk lying pointing away, on the ground it fell on. */
	private void felled(Blocks b, int x, int z, double ux, double uz, int n) {
		String log = M + (h(x, z, 8) < .5 ? "basalt" : "stripped_dark_oak_log") + (Math.abs(ux) > Math.abs(uz) ? "[axis=x]" : "[axis=z]");
		boolean burning = h(x, z, 25) < .35;
		int y = groundAt(x, z, 0) + 1;
		for (int s = 1; s <= n; s++) {
			int j = (int) Math.round(x + ux * s), k = (int) Math.round(z + uz * s), i = at(j, k);
			if (i < 0 || ground[i] == NONE || Math.abs(floor[i] + 1 - y) > 1 || top[i] > floor[i] && (state[i] & BARE) != 0 || (state[i] & (WET | GLASS)) != 0) {
				return;
			}
			y = floor[i] + 1; // (it settles on the slope)
			b.put(bx + j, bz + k, y, y, log, M + "air", false);
			if (burning && h(j, k, 26) < .45) {
				b.put(bx + j, bz + k, y + 1, y + 1, FIRE, M + "air", false); // (a third of them still burning along their length)
			}
		}
	}

	/** The shaft's radius at (j, k) from its middle: ragged round its rim, a little at each column. */
	private double shaftR(int j, int k) {
		double a = Math.atan2(k, j);
		return PsGeo.SHAFT_R + 2.4 * (PsGeo.noise(Math.cos(a) * 1.9 + 11, Math.sin(a) * 1.9, seed & 255) - .5) + .9 * (h(j, k, 9) - .5);
	}

	/**
	 * The shaft under (cx, cz) from height hi down to lo (`first`: the top piece, which takes all that stands over its mouth too), its
	 * walls fused to obsidian and dark glass, veined with magma, where it goes through stone, up to the crater's floor round it.
	 */
	void shaft(Blocks b, int cx, int cz, int lo, int hi, boolean first) {
		int r = (int) Math.ceil(PsGeo.SHAFT_R + 3.2);
		for (int k = -r; k <= r; k++) {
			for (int j = -r; j <= r; j++) {
				double d = Math.hypot(j, k), R = shaftR(j, k);
				int i = at(cx + j, cz + k);
				boolean known = i >= 0 && ground[i] != NONE;
				if (d < R) {
					int up = first && known ? Math.max(hi, Math.max(top[i], floor[i])) : hi;
					b.run(bx + cx + j, bz + cz + k, lo, up, M + "air");
					if (known) {
						floor[i] = top[i] = Math.min(floor[i], lo - 1);
						state[i] |= BARE | GLASS | SHAFT;
					}
				} else if (d < R + 1.6) {
					// (no higher than under the crater's lining round it: nothing stands up out of the hole)
					int wall = known ? Math.min(hi, floor[i] - 2) : hi;
					boolean skin = d < R + .7;
					for (int y = lo; y <= wall;) {
						int y1 = Math.min(wall, y + 2 + (int) (PsGeo.hash(j * 7 + y, k, seed ^ 0x51) * 6));
						b.put(bx + cx + j, bz + cz + k, y, y1, wall(j, y, k, skin), "#minecraft:base_stone_overworld", false);
						y = y1 + 1;
					}
				}
			}
		}
	}

	/** The shaft's wall, a piece at (j, y, k): its inner skin mostly glass, behind it obsidian veined with magma. */
	private String wall(int j, int y, int k, boolean skin) {
		double g = PsGeo.hash(j, y, k ^ seed), v = PsGeo.noise(j * .35 + 3, y * .09, k * .35);
		if (skin) {
			return M + (g < .06 ? "crying_obsidian" : v > .5 ? "black_stained_glass" : g < .3 ? "tinted_glass" : g < .42 ? "magma_block" : "obsidian");
		}
		return M + (g < .22 ? "magma_block" : g < .27 ? "crying_obsidian" : v > .68 ? "black_stained_glass" : "obsidian");
	}

	/** The crown's blocks over the crater's middle, its foot carried down to the land under it. */
	Blocks crown(PsCrown crown, int cx, int cz, int gc) {
		Blocks b = new Blocks();
		int H = PsGeo.CROWN_N / 2;
		for (int z = -H; z < H; z++) {
			for (int x = -H; x < H; x++) {
				for (int y = -PsGeo.CROWN_BASE; y < PsGeo.CROWN_H - PsGeo.CROWN_BASE; y++) {
					int k = crown.at(x, y, z);
					if (k == 0) {
						continue;
					}
					if (y == -PsGeo.CROWN_BASE) {
						int under = groundAt(cx + x, cz + z, NONE), i = at(cx + x, cz + z);
						if (under != NONE && (state[i] & SHAFT) == 0 && floor[i] < gc + y - 1 && floor[i] > gc - 50) {
							b.run(bx + cx + x, bz + cz + z, floor[i] + 1, gc + y - 1, M + "obsidian");
						}
					}
					b.run(bx + cx + x, bz + cz + z, gc + y, gc + y, crown.block(k, x, y, z));
				}
			}
		}
		return b;
	}
}
