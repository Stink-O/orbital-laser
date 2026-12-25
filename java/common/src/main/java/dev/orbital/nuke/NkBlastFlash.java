package dev.orbital.nuke;

import static dev.orbital.util.RustMath.mh;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.land.Wave;
import dev.orbital.world.Columns;
import dev.orbital.land.Land;

/**
 * The flash: what faces the fireball past the blast's reach, scorched (nuke.rs's `Flash`, `nk_flash_sweep`, `nk_flash_part`). Past the
 * land the blast knocks over (READ) out to FLASH, what the flash sees is scorched: the leaves facing it burnt off, the wood and planks
 * charred dark, the grass burnt to bare earth, the plants gone, wool blackened, the odd fire lit; what the land, a tree or a wall
 * hides from it is left as it was. Read as it starts (PARTS queries, BELOW under each column's top), worked out in parts of its ring
 * after the blast's and put in as the wave reaches them, last of all.
 */
public final class NkBlastFlash {
	public static final int FLASH = NkWave.FLASH;
	public static final int READ = NkLand.READ;
	public static final int W = 2 * FLASH + 1;
	public static final int PARTS = 96;
	public static final int BELOW = 30;
	/** The line of sight worked out along RAYS rays out from the fireball, in SWEEPS parts; then the edits in parts of its ring. */
	public static final int RAYS = 3400;
	public static final int SWEEPS = 48;

	/**
	 * What a column holds that the flash changes, a bit each: the leaves of each wood (0-8), the logs of each (9-17), a grass block on
	 * top (18), the plants (19-24), wool and carpet (25-26), planks of three woods (27-29).
	 */
	static final String[] PLANTS = {"minecraft:short_grass", "minecraft:tall_grass", "minecraft:fern", "minecraft:large_fern", "minecraft:dandelion", "minecraft:poppy"};
	static final String[][] OTHER = {
		{"minecraft:white_wool", "minecraft:black_wool"},
		{"minecraft:white_carpet", "minecraft:black_carpet"},
		{"minecraft:oak_planks", "minecraft:dark_oak_planks"},
		{"minecraft:spruce_planks", "minecraft:dark_oak_planks"},
		{"minecraft:birch_planks", "minecraft:dark_oak_planks"}};

	static int bit(String name) {
		int br = name.indexOf('[');
		String n = br < 0 ? name : name.substring(0, br);
		for (int i = 0; i < 9; i++) {
			if (NkLand.LEAF_NAMES[i].equals(n)) {
				return 1 << i;
			}
		}
		for (int i = 0; i < 9; i++) {
			if (NkLand.LOG_Y[i].equals(n)) {
				return 1 << (9 + i);
			}
		}
		if (n.equals("minecraft:grass_block")) {
			return 1 << 18;
		}
		for (int i = 0; i < PLANTS.length; i++) {
			if (PLANTS[i].equals(n)) {
				return 1 << (19 + i);
			}
		}
		for (int i = 0; i < OTHER.length; i++) {
			if (OTHER[i][0].equals(n)) {
				return 1 << (25 + i);
			}
		}
		return 0;
	}

	/**
	 * Each column's top (Short.MIN_VALUE: not known), its ground, what it holds, and the lowest of it the fireball sees (Short.MAX_VALUE:
	 * not worked out); over the square out to FLASH. How many of the reads are in.
	 */
	public short[] top = new short[0], g = new short[0], seen = new short[0];
	public int[] mats = new int[0];
	public int parts;

	public static int idx(int bx, int bz, int x, int z) {
		int i = x - bx + FLASH, k = z - bz + FLASH;
		return i >= 0 && k >= 0 && i < W && k < W ? k * W + i : -1;
	}

	private static int half(int r, int dz) {
		int m = r * r - dz * dz;
		if (m < 0) {
			return -1;
		}
		int w = (int) Math.sqrt((double) m);
		while (w * w > m) {
			w--;
		}
		while ((w + 1) * (w + 1) <= m) {
			w++;
		}
		return w;
	}

	private static int count(int dz) {
		return Math.max(2 * half(FLASH, dz) + 1 - Math.max(2 * half(READ, dz) + 1, 0), 0);
	}

	/**
	 * The ring's columns read in part `part` (a run of rows of it, past READ and within FLASH, about as many columns in each part:
	 * some 15,000, half a query's worth at BELOW deep), x, z, x, z, ...
	 */
	public static int[] columns(int bx, int bz, int part) {
		long total = 0;
		for (int dz = -FLASH; dz <= FLASH; dz++) {
			total += count(dz);
		}
		long per = (total + PARTS - 1) / PARTS;
		Land.IntList out = new Land.IntList();
		long seen = 0;
		for (int dz = -FLASH; dz <= FLASH; dz++) {
			int n = count(dz);
			long k = (seen + n / 2) / per;
			seen += n;
			if (k == part || (part == PARTS - 1 && k > part)) {
				int wo = half(FLASH, dz), wi = half(READ, dz);
				for (int dx = -wo; dx <= wo; dx++) {
					if (Math.abs(dx) > wi) {
						out.add(bx + dx);
						out.add(bz + dz);
					}
				}
			}
		}
		return out.toArray();
	}

	/** One answer of the flash's read taken in. */
	public void takeIn(Columns.Answer a, int bx, int bz) {
		int pn = a.palette().size();
		Land.KindOf[] kinds = new Land.KindOf[pn];
		int[] bits = new int[pn];
		for (int i = 0; i < pn; i++) {
			kinds[i] = Land.kind(a.palette().get(i));
			bits[i] = bit(a.palette().get(i));
		}
		int per = a.per();
		Land.KindOf loose = new Land.KindOf(Land.Kind.LOOSE, 0);
		for (int i = 0; i < a.count(); i++) {
			if (!a.known(i)) {
				continue;
			}
			int ix = idx(bx, bz, a.x(i), a.z(i));
			if (ix < 0) {
				continue;
			}
			int base = a.surface(i) - a.below();
			boolean haveTop = false;
			int tp = 0;
			int m = 0;
			for (int j = per - 1; j >= 0; j--) {
				int b = a.block(i, j) & 0xFFFF;
				Land.Kind k = (b < pn ? kinds[b] : loose).kind();
				if (k == Land.Kind.AIR) {
					continue;
				}
				if (!haveTop) {
					haveTop = true;
					tp = base + j;
				}
				m |= b < pn ? bits[b] : 0;
				if (k == Land.Kind.GROUND || k == Land.Kind.FLUID) {
					g[ix] = (short) (base + j);
					if (k == Land.Kind.FLUID) {
						m = 0;
					}
					break;
				}
			}
			if (haveTop) {
				top[ix] = (short) tp;
				mats[ix] = m;
			}
		}
	}

	/**
	 * The flash's line of sight along rays j0..j1 out from the fireball: going out along each, the steepest the land and what stands on it
	 * rise towards the fireball so far, and so for each column past the blast's reach the lowest of it the fireball sees over them (the
	 * land, the trees and the walls between). Waits for the land to be in.
	 */
	public void sweep(NkLand land, NkLandShape s, int bx, int bz, int gy, int j0, int j1) {
		double hb = (double) gy + NkLandShape.BURST;
		if (top.length == 0) {
			return;
		}
		for (int j = j0; j < j1; j++) {
			double th = NkLandShape.TAU * (double) j / (double) RAYS;
			double ux = Math.cos(th), uz = Math.sin(th);
			// (the steepest slope from the fireball to anything passed so far)
			double m = Double.NEGATIVE_INFINITY;
			int lastX = Integer.MIN_VALUE, lastZ = Integer.MIN_VALUE;
			double d = 2.0;
			while (d <= (double) FLASH) {
				int x = (int) Math.floor(s.cx + ux * d), z = (int) Math.floor(s.cz + uz * d);
				if (x != lastX || z != lastZ) {
					lastX = x;
					lastZ = z;
					boolean has = false;
					double h = 0.0;
					Land.Column c = land.at(bx, bz, x, z);
					if (c != null) {
						has = true;
						h = (double) c.top;
					} else {
						int fi = idx(bx, bz, x, z);
						if (fi >= 0 && top[fi] != Short.MIN_VALUE) {
							has = true;
							h = (double) top[fi];
						}
					}
					if (d > (double) READ) {
						int i = idx(bx, bz, x, z);
						if (i >= 0) {
							// (seen from its own top down to where the slope so far passes over it)
							double lo = Math.ceil(hb + m * d);
							short lw = Double.isFinite(lo) ? (short) (int) Math.min(Math.max(lo, -32000.0), 32000.0) : Short.MIN_VALUE;
							seen[i] = (short) Math.min(seen[i], lw);
						}
					}
					if (has) {
						m = Math.max(m, (h + 1.0 - hb) / d);
					}
				}
				d += 0.7;
			}
		}
	}

	/**
	 * The flash's scorching over a part of its ring: what lies over the lowest of each column the fireball sees changed, more surely the
	 * nearer it is, as the wave reaches it.
	 */
	public void part(Plan q, NkLandShape s, NkWave wave, Wave.Sector sec) {
		int bx = q.bx, bz = q.bz;
		Blocks b = new Blocks();
		if (top.length == 0) {
			return;
		}
		Wave.Cells cs = sec.cells(s.cx, s.cz);
		int[] xz = cs.xz();
		for (int ci = 0; ci < cs.count(); ci++) {
			int x = xz[2 * ci], z = xz[2 * ci + 1];
			int ix = idx(bx, bz, x, z);
			if (ix < 0) {
				continue;
			}
			int m = mats[ix];
			if (m == 0 || top[ix] == Short.MIN_VALUE || seen[ix] == Short.MAX_VALUE) {
				continue;
			}
			double r = Math.hypot(s.cx - ((double) x + 0.5), s.cz - ((double) z + 0.5));
			if (r <= (double) READ || r > (double) FLASH) {
				continue;
			}
			int tp = top[ix];
			int gg = g[ix];
			int lo = Math.max((int) seen[ix], gg);
			if (lo > tp) {
				continue;
			}
			// (all of it near the blast's reach, still more than half at the flash's)
			double p = 1.0 - 0.45 * Math.pow((r - (double) READ) / (double) (FLASH - READ), 1.5);
			int h0 = x * 73_856_093 ^ z * 19_349_663;
			for (int w = 0; w < 9; w++) {
				if ((m & (1 << w)) != 0 && mh(h0, s.seed, 0xf1) < p) {
					b.put(x, z, lo, tp, "minecraft:air", NkLand.LEAF_NAMES[w], false);
				}
				if ((m & (1 << (9 + w))) != 0 && w != 5 && mh(h0, s.seed, 0xf2) < p) {
					b.put(x, z, lo, tp, "minecraft:dark_oak_log", NkLand.LOG_Y[w], false);
				}
			}
			int plants = (m >>> 19) & 0x3f;
			if (gg + 1 >= lo) {
				for (int n = 0; n < PLANTS.length; n++) {
					if ((plants & (1 << n)) != 0 && mh(h0, s.seed, 0xf3) < 0.95 * p) {
						String to = mh(h0, s.seed, 0xf4) < 0.08 ? "minecraft:dead_bush" : "minecraft:air";
						b.put(x, z, gg + 1, gg + 2, to, PLANTS[n], false);
					}
				}
			}
			if ((m & (1 << 18)) != 0 && gg >= lo && mh(h0, s.seed, 0xf5) < p) {
				String to = mh(h0, s.seed, 0xf6) < 0.3 ? "minecraft:podzol" : "minecraft:coarse_dirt";
				b.put(x, z, gg, gg, to, "minecraft:grass_block", false);
				// (now and then a fire on the bare ground, where nothing over it would carry it up)
				if ((m & 0x1ff) == 0 && plants == 0 && mh(h0, s.seed, 0xf7) < 1.0 / 5000.0) {
					b.put(x, z, gg + 1, gg + 1, "minecraft:fire", "minecraft:air", false);
				}
			}
			for (int n = 0; n < OTHER.length; n++) {
				if ((m & (1 << (25 + n))) != 0 && mh(h0, s.seed, 0xf8) < p) {
					b.put(x, z, lo, tp, OTHER[n][1], OTHER[n][0], false);
				}
			}
		}
		if (!b.runs.isEmpty()) {
			float t = sec.when(wave);
			for (Blocks.Timed e : b.splitBy((x, z) -> Math.max(wave.chunk(s.cx, s.cz, x, z), t))) {
				q.act(e.t(), new Plan.Edit(e.blocks()));
			}
		}
	}
}
