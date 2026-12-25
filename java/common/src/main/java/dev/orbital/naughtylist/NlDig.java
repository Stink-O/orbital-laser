package dev.orbital.naughtylist;

import static dev.orbital.util.RustMath.mh;

import dev.orbital.Blocks;
import dev.orbital.land.Due;
import dev.orbital.land.Land;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Digging and heaping, the same for the cuts, the thrown presents' craters and the last blast: every column's new top worked out first,
 * then its edits: what stood there gone, its new face burnt down to the lowest floor beside it (so no water or lava in the ground is
 * ever bared), and the water beside a dig frozen where it stands, so nothing flows in. And the trees felled round them.
 */
final class NlDig {
	/** The columns to work on: their new top (NlGround.KEPT: left), asked before any of them is changed. */
	interface Top {
		int at(int x, int z);
	}

	/** A block of a dug face or of a heap: `depth` under the old surface (negative: over it, heaped). */
	interface Skin {
		String at(int x, int y, int z, int depth);
	}

	final NlGround g;
	final int seed;
	/** The trunks swept or dug away since the last `strip`: x, z, how tall. */
	private final List<int[]> gone = new ArrayList<>();
	/** Where crowns have been bitten into since then, four columns by four. */
	private final java.util.TreeSet<Long> bitten = new java.util.TreeSet<>();
	private int x0, z0, w;
	private int[] tops = new int[0];

	NlDig(NlGround g, int seed) {
		this.g = g;
		this.seed = seed;
	}

	private static final int ASK = Integer.MAX_VALUE;

	private int top(Top f, int x, int z) {
		int i = (z - z0) * w + x - x0;
		if (tops[i] == ASK) {
			Land.Column c = g.at(x, z);
			int t = c == null ? NlGround.KEPT : f.at(x, z);
			if (c != null && t == NlGround.KEPT) {
				t = NlGround.surface(c);
			}
			tops[i] = t;
		}
		return tops[i];
	}

	private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

	/** The columns `xz` made as `f` says, their edits put in `b`. */
	void dig(Blocks b, int[] xz, Top f, Skin skin) {
		int n = xz.length / 2;
		if (n == 0) {
			return;
		}
		int x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
		x0 = z0 = Integer.MAX_VALUE;
		for (int i = 0; i < n; i++) {
			x0 = Math.min(x0, xz[2 * i] - 1);
			x1 = Math.max(x1, xz[2 * i] + 1);
			z0 = Math.min(z0, xz[2 * i + 1] - 1);
			z1 = Math.max(z1, xz[2 * i + 1] + 1);
		}
		w = x1 - x0 + 1;
		int size = w * (z1 - z0 + 1);
		if (tops.length < size) {
			tops = new int[size];
		}
		Arrays.fill(tops, 0, size, ASK);
		for (int i = 0; i < n; i++) {
			top(f, xz[2 * i], xz[2 * i + 1]);
			for (int[] d : SIDES) {
				top(f, xz[2 * i] + d[0], xz[2 * i + 1] + d[1]);
			}
		}
		for (int i = 0; i < n; i++) {
			int x = xz[2 * i], z = xz[2 * i + 1];
			Land.Column c = g.at(x, z);
			if (c == null) {
				continue;
			}
			int now = NlGround.surface(c), t = top(f, x, z), was = g.before(x, z);
			// (the lowest floor beside it that the strike has dug)
			int lo = t;
			for (int[] d : SIDES) {
				int o = top(f, x + d[0], z + d[1]);
				if (o != NlGround.KEPT && o < g.before(x + d[0], z + d[1])) {
					lo = Math.min(lo, o);
				}
			}
			if (t < now) {
				b.run(x, z, t + 1, Math.max(c.top, now), "minecraft:air");
				trunk(x, z, c);
				face(b, x, z, Math.min(lo + 1, t - 1), t, was, skin);
				int under = Math.min(lo, t - 2);
				b.put(x, z, under - 2, under, "minecraft:blackstone", "minecraft:water", false);
				b.put(x, z, under - 2, under, "minecraft:blackstone", "minecraft:lava", false);
				g.dug(x, z, t);
			} else if (t > now) {
				if (c.top > t) {
					b.run(x, z, t + 1, c.top, "minecraft:air");
				}
				trunk(x, z, c);
				face(b, x, z, Math.min(lo, now) + 1, t, was, skin);
				g.dug(x, z, t);
			} else if (lo < now) {
				if (c.fluid) {
					// (a lake it cuts into stands frozen at the edge; lava, black)
					for (int y = lo + 1; y <= now; y++) {
						b.run(x, z, y, y, y <= c.g ? skin.at(x, y, z, was - y) : c.lava ? "minecraft:obsidian" : ice(x, y, z));
					}
					boolean lava = c.lava;
					// (a crown over the water stays)
					int leaves = c.leaves, over = c.top;
					long crown = now - c.g < 64 ? c.crown >>> now - c.g : 0;
					g.dug(x, z, now);
					c.leaves = leaves;
					c.crown = crown;
					c.top = leaves == Land.NO_LEAVES ? c.top : over;
					if (!lava) {
						g.mark(x, z, NlGround.USED);
					}
				} else {
					face(b, x, z, lo + 1, now - 1, was, skin);
				}
			}
		}
	}

	private String ice(int x, int y, int z) {
		double k = mh(x * 31 + z * 17 + y * 101, seed, 0x1ce);
		return k < 0.2 ? "minecraft:blue_ice" : "minecraft:packed_ice";
	}

	private void face(Blocks b, int x, int z, int y0, int y1, int was, Skin skin) {
		for (int y = y0; y <= y1; y++) {
			b.run(x, z, y, y, skin.at(x, y, z, was - y));
		}
	}

	/** Everything standing on column (x, z) swept off (the column known, and dry). */
	void sweep(Blocks b, int x, int z, Land.Column c, int stump) {
		int g0 = NlGround.surface(c);
		if (c.top > g0 + stump) {
			b.run(x, z, g0 + 1 + stump, c.top, "minecraft:air");
		}
		trunk(x, z, c);
		NlGround.bare(c);
		g.clear(x, z, NlGround.USED);
		if (stump > 0) {
			g.laid(x, z);
			c.top = Math.max(c.top, c.g + stump);
		}
	}

	/** The trunk on (x, z) goes, or stands on without its crown: the leaves round it are `strip`'s. */
	void trunk(int x, int z, Land.Column c) {
		if (c.trunk > 0) {
			gone.add(new int[] {x, z, c.trunk});
		} else if (c.leaves != Land.NO_LEAVES) {
			bitten.add(dev.orbital.util.RustMath.key(x >> 2, z >> 2));
		}
	}

	/** The crowns of every trunk swept or dug away since it was last asked, gone with them. */
	void strip(Blocks b) {
		for (int[] t : gone) {
			stripRound(b, t[0], t[1], t[2] > 6 ? 4 : 3);
		}
		for (int[] t : gone) {
			bitten.add(dev.orbital.util.RustMath.key(t[0] >> 2, t[1] >> 2));
		}
		for (long k : bitten) {
			orphans(b, NlGround.keyX(k) * 4 + 2, NlGround.keyZ(k) * 4 + 2);
		}
		gone.clear();
		bitten.clear();
	}

	/** Whether a tree that keeps its crown stands nearer (x, z) than the one `d2` (squared) off does: the leaves there are its own. */
	private boolean another(int x, int z, int d2) {
		for (int dz = -4; dz <= 4; dz++) {
			for (int dx = -4; dx <= 4; dx++) {
				if (dx * dx + dz * dz < d2) {
					Land.Column c = g.at(x + dx, z + dz);
					if (c != null && c.trunk > 0 && c.leaves != Land.NO_LEAVES) {
						return true;
					}
				}
			}
		}
		return false;
	}

	/** What is left of a neighbour's crown round (x, z) that hangs on to no trunk any more, gone too. */
	private void orphans(Blocks b, int x, int z) {
		int r = 11, w = 2 * r + 1;
		Land.Column[] cs = new Land.Column[w * w];
		// (which blocks of each column's leaves are held, as `crown`; under a trunk, the trunk too)
		long[] held = new long[w * w];
		boolean[] queued = new boolean[w * w];
		java.util.ArrayDeque<Integer> next = new java.util.ArrayDeque<>();
		List<Integer> root = new ArrayList<>();
		for (int i = 0; i < w * w; i++) {
			Land.Column c = cs[i] = g.at(x + i % w - r, z + i / w - r);
			// (past what is known, anything may hold it)
			if (c == null || c.trunk > 0 && c.leaves != Land.NO_LEAVES) {
				held[i] = c == null ? -1L : c.crown | (1L << c.trunk) - 1;
				queued[i] = true;
				next.add(i);
				root.add(i);
			}
		}
		while (!next.isEmpty()) {
			int i = next.poll();
			queued[i] = false;
			for (int k = 0; k < 9; k++) {
				int u = i % w + k % 3 - 1, v = i / w + k / 3 - 1, j = v * w + u;
				if (k == 4 || u < 0 || v < 0 || u >= w || v >= w || cs[j] == null || cs[j].crown == 0 || (cs[j].crown & ~held[j]) == 0 || !near(root, w, u, v)) {
					continue;
				}
				// (through faces and edges)
				int up = cs[i] == null ? 0 : cs[i].g - cs[j].g;
				long a = Math.abs(up) > 63 ? 0 : up >= 0 ? held[i] << up : held[i] >>> -up;
				if (k % 2 == 1) {
					a |= a << 1 | a >>> 1;
				}
				long was = held[j];
				a = was | a & cs[j].crown;
				for (long o = 0; o != a;) {
					o = a;
					a |= (a << 1 | a >>> 1) & cs[j].crown;
				}
				if (a != was) {
					held[j] = a;
					if (!queued[j]) {
						queued[j] = true;
						next.add(j);
					}
				}
			}
		}
		for (int i = 0; i < w * w; i++) {
			Land.Column c = cs[i];
			if (c == null || c.leaves == Land.NO_LEAVES || c.trunk > 0 || Math.max(Math.abs(i % w - r), Math.abs(i / w - r)) > 6) {
				continue;
			}
			long loose = c.crown & ~held[i];
			if (loose == 0) {
				continue;
			}
			int px = x + i % w - r, pz = z + i / w - r;
			if (loose == c.crown) {
				strip(b, px, pz, c);
				continue;
			}
			for (int n = 0; n < 64; n++) {
				if ((loose >>> n & 1) != 0) {
					b.put(px, pz, c.g + 1 + n, c.g + 1 + n, "minecraft:air", "#minecraft:leaves", false);
				}
			}
			c.crown &= held[i];
			c.top = c.g + 64 - Long.numberOfLeadingZeros(c.crown);
		}
	}

	/** Whether one of `root` is as near as a crown reaches (another tree's beside it may touch what this one held). */
	private static boolean near(List<Integer> root, int w, int u, int v) {
		for (int i : root) {
			int dx = i % w - u, dz = i / w - v;
			if (dx * dx + dz * dz <= 18) {
				return true;
			}
		}
		return false;
	}

	private void strip(Blocks b, int x, int z, Land.Column c) {
		b.put(x, z, surfaceOver(c), c.top, "minecraft:air", "#minecraft:leaves", false);
		c.crown = 0;
		c.leaves = Land.NO_LEAVES;
		c.top = Math.min(c.top, NlGround.surface(c) + 1);
	}

	/** The leaves over (x, z) and within `r` of it, of the tree that stood there, gone (another trunk's own column kept). */
	void stripRound(Blocks b, int x, int z, int r) {
		for (int dz = -r; dz <= r; dz++) {
			for (int dx = -r; dx <= r; dx++) {
				if (dx * dx + dz * dz > r * r + 2) {
					continue;
				}
				Land.Column c = g.at(x + dx, z + dz);
				if (c == null || c.leaves == Land.NO_LEAVES || c.trunk > 0 || another(x + dx, z + dz, dx * dx + dz * dz)) {
					continue;
				}
				strip(b, x + dx, z + dz, c);
			}
		}
	}

	private static int surfaceOver(Land.Column c) {
		return NlGround.surface(c) + 1;
	}

	/** Whether a log may lie on a column (its ground near the last one's). */
	interface Lie {
		boolean ok(int x, int z, Land.Column c);
	}

	/**
	 * The tree whose trunk stood on (x, z) (`trunk` tall, of `wood`) laid along the land the way (dx, dz) points, its crown crushed at
	 * its end; `when` it goes in from how far its furthest log is. Its trunk's own column is the caller's to sweep. `from`: when
	 * the work that fells it is worked out for (nothing is laid where something else strikes before it is down).
	 */
	void fell(Due due, float from, int x, int z, int trunk, int wood, int leaves, double dx, double dz, boolean burnt, Lie lie, Blocks.When when) {
		int sx = 0, sz = 0;
		if (Math.abs(dx) > Math.abs(dz)) {
			sx = dx < 0 ? -1 : 1;
		} else {
			sz = dz < 0 ? -1 : 1;
		}
		String log = burnt && mh(x * 31 + z * 17, seed, 0x2f) < 0.6 ? (sx != 0 ? "minecraft:dark_oak_log[axis=x]" : "minecraft:dark_oak_log[axis=z]")
				: sx != 0 ? Land.LOG_X[wood] : Land.LOG_Z[wood];
		int hk = x * 73_856_093 ^ z * 19_349_663;
		int want = Math.min(Math.max(trunk - 1, 2), 5 + (int) (mh(hk, seed, 1) * 7.0));
		List<int[]> put = new ArrayList<>();
		int gy = Integer.MIN_VALUE, skip = (int) (mh(hk, seed, 2) * 2);
		for (int n = 1 + skip; n <= want + skip; n++) {
			int lx = x + sx * n, lz = z + sz * n;
			Land.Column c = g.at(lx, lz);
			if (c == null || c.fluid || c.trunk > 0 || g.has(lx, lz, NlGround.USED | NlGround.STANDS | NlGround.CUT) || gy != Integer.MIN_VALUE && Math.abs(c.g - gy) > 1 || !lie.ok(lx, lz, c) || g.soon(lx, lz, from, when.at(lx, lz))) {
				break;
			}
			gy = c.g;
			put.add(new int[] {lx, lz, c.g + 1, 0});
		}
		if (put.size() < 2) {
			return;
		}
		int logs = put.size();
		if (leaves != Land.NO_LEAVES) {
			int[] end = put.get(logs - 1);
			for (int k = 0; k < 9; k++) {
				int fx = end[0] - sx * (k / 3) + (k % 3 == 1 ? sz : k % 3 == 2 ? -sz : k == 0 ? sx : 0), fz = end[1] - sz * (k / 3) + (k % 3 == 1 ? sx : k % 3 == 2 ? -sx : k == 0 ? sz : 0);
				if (k % 3 == 0 && k > 0 || mh(hk + k, seed, 3) < 0.3) {
					continue;
				}
				Land.Column c = g.at(fx, fz);
				if (c != null && !c.fluid && c.trunk == 0 && Math.abs(c.g - gy) <= 1 && !g.has(fx, fz, NlGround.USED | NlGround.STANDS | NlGround.CUT) && lie.ok(fx, fz, c) && !g.soon(fx, fz, from, when.at(fx, fz))) {
					put.add(new int[] {fx, fz, c.g + 1, 1});
				}
			}
		}
		float t = 0;
		for (int[] p : put) {
			t = Math.max(t, g.due(p[0], p[1], when.at(p[0], p[1])));
		}
		for (int[] p : put) {
			g.due(p[0], p[1], t + 0.05f);
		}
		Blocks b = due.get(t + 0.05f);
		for (int[] p : put) {
			Land.Column c = g.at(p[0], p[1]);
			// (another tree's crown over it stays)
			if (c.top > c.g + 1 && c.leaves == Land.NO_LEAVES) {
				b.run(p[0], p[1], c.g + 2, c.top, "minecraft:air");
				NlGround.bare(c);
			}
			b.run(p[0], p[1], p[2], p[2], p[3] == 0 ? log : Land.LEAVES[leaves]);
			g.laid(p[0], p[1]);
		}
	}
}
