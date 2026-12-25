package dev.orbital.naughtylist;

import dev.orbital.land.Land;
import dev.orbital.nuke.NkBlastFlash;
import dev.orbital.nuke.NkLand;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The land as the strike leaves it so far: every column read, changed here as each stage works out its edits, so what comes after (a
 * crater over a cut, the last blast over both, a present coming down on what is left) works on what will really be there. The columns
 * within 300 of the target (the Nuke's own read), those round the player when they stand further off, and what the flash's read knows
 * of the ring past that.
 */
final class NlGround {
	/** The land round the player, when they stand outside the target's. */
	static final class Patch extends Land {
		static final int READ = 96;

		Patch() {
			super(READ, 10, NkLand.BELOW, NkLand.ABOVE, false);
		}
	}

	static final int READ = NkLand.READ, GW = NkLand.GW;
	/** A column left as it is (a new top's answer). */
	static final int KEPT = Integer.MIN_VALUE;
	private static final short UNSET = Short.MIN_VALUE;
	/** What is known of a column: cut or dug; a glowing vein in its top; something small lying on it; a big thing standing on it. */
	static final int CUT = 1, VEIN = 2, USED = 4, STANDS = 8;

	/** The target block, and the player's as the strike starts. */
	final int bx, by, bz, px, pz;
	final NkLand land = new NkLand();
	/** Null when the target's land holds all that happens round the player. */
	final Patch patch;
	final NkBlastFlash flash = new NkBlastFlash();
	/** Each column's surface as it was before the strike (its ground, or the water on it): what every depth is counted from. */
	private final short[] ref;
	private final byte[] flags;
	/** How far a column is from the nearest cut's edge, a quarter of a block a step (127: far). */
	private final byte[] near;
	/** The tick each column was last changed at: what is worked out later goes in no sooner. */
	private final short[] last;
	private final Map<Long, Land.Column> far = new HashMap<>();
	private final Set<Long> farUsed = new HashSet<>();

	NlGround(int bx, int by, int bz, double[] me) {
		this.bx = bx;
		this.by = by;
		this.bz = bz;
		px = bx + (int) Math.floor(me[0] + 0.5);
		pz = bz + (int) Math.floor(me[2] + 0.5);
		patch = Math.hypot(me[0], me[2]) + Patch.READ > READ ? new Patch() : null;
		int n = GW * GW + (patch == null ? 0 : patch.gw * patch.gw);
		ref = new short[n];
		Arrays.fill(ref, UNSET);
		flags = new byte[n];
		near = new byte[n];
		last = new short[n];
		Arrays.fill(near, (byte) 127);
	}

	/** The x and the z of a column's key (RustMath.key). */
	static int keyX(long k) {
		return (int) (k >> 32);
	}

	static int keyZ(long k) {
		return (int) k;
	}

	/** A column's place in the arrays (-1: neither land's). */
	int index(int x, int z) {
		long dx = x - bx, dz = z - bz;
		if (dx * dx + dz * dz <= (long) READ * READ) {
			return (int) ((dz + READ) * GW + dx + READ);
		}
		if (patch != null) {
			int i = x - px + Patch.READ, k = z - pz + Patch.READ;
			if (i >= 0 && k >= 0 && i < patch.gw && k < patch.gw) {
				return GW * GW + k * patch.gw + i;
			}
		}
		return -1;
	}

	/** Column (x, z) as it is now (null: not known). */
	Land.Column at(int x, int z) {
		int i = index(x, z);
		if (i >= GW * GW) {
			return patch.cols[i - GW * GW];
		}
		if (i >= 0) {
			return land.cols[i];
		}
		int f = NkBlastFlash.idx(bx, bz, x, z);
		if (f < 0 || flash.mats.length == 0 || flash.top.length == 0 || flash.g.length == 0 || flash.top[f] == Short.MIN_VALUE) {
			return null;
		}
		return far.computeIfAbsent(dev.orbital.util.RustMath.key(x, z), k -> {
			Land.Column c = new Land.Column();
			c.g = flash.g[f];
			c.top = flash.top[f];
			c.leaves = Land.NO_LEAVES;
			int m = flash.mats[f];
			for (int w = 0; w < 9; w++) {
				if ((m & 1 << w) != 0) {
					c.leaves = w;
					// (not told how low they hang)
					c.crown = -1L >>> 63 - Math.max(0, Math.min(63, c.top - c.g - 1));
				}
				if ((m & 1 << 9 + w) != 0 && c.top > c.g + 2) {
					c.trunk = 4;
					c.wood = w;
				}
			}
			c.ground = (m & 1 << 18) != 0 ? 1 : 0;
			// (its read says nothing of water but that it holds nothing: a column of land that holds nothing is as well left alone)
			c.fluid = m == 0 && c.top == c.g && c.g <= seaTop();
			return c;
		});
	}

	private int sea = Integer.MAX_VALUE;

	/** The height of the water nearest under the land's own level, for the flash's columns (which don't say). */
	private int seaTop() {
		if (sea == Integer.MAX_VALUE) {
			int top = Integer.MIN_VALUE;
			for (int i = 0; i < land.cols.length; i += 7) {
				Land.Column c = land.cols[i];
				if (c != null && c.fluid && !c.lava) {
					top = Math.max(top, c.wtop);
				}
			}
			sea = top;
		}
		return sea;
	}

	/** What will still be cut or dug, and when: a line's ends (from the target), how far each side of it is worked, from and to when. */
	private record Strike(double ax, double az, double bx, double bz, double reach, float t0, float t1) {}

	private final java.util.List<Strike> strikes = new java.util.ArrayList<>();

	void strike(double ax, double az, double bx, double bz, double reach, float t0, float t1) {
		strikes.add(new Strike(ax, az, bx, bz, reach, t0, t1));
	}

	/** Whether (x, z) is cut, dug or swept again between `from` and just past `to`: nothing is laid there in the meantime. */
	boolean soon(int x, int z, float from, float to) {
		double px = x + 0.5 - bx, pz = z + 0.5 - bz;
		for (Strike s : strikes) {
			if (s.t1 <= from || s.t0 > to + 0.3f) {
				continue;
			}
			double dx = s.bx - s.ax, dz = s.bz - s.az, q = dx * dx + dz * dz, u = q == 0 ? 0 : Math.max(0, Math.min(1, ((px - s.ax) * dx + (pz - s.az) * dz) / q));
			if (Math.hypot(px - s.ax - dx * u, pz - s.az - dz * u) < s.reach) {
				return true;
			}
		}
		return false;
	}

	/** The surface now: the ground's top block, or the water's. */
	static int surface(Land.Column c) {
		return c.fluid ? c.wtop : c.g;
	}

	/** The surface before the strike (KEPT: not known). */
	int before(int x, int z) {
		int i = index(x, z);
		Land.Column c = at(x, z);
		if (c == null) {
			return KEPT;
		}
		if (i < 0) {
			return surface(c);
		}
		if (ref[i] == UNSET) {
			ref[i] = (short) surface(c);
		}
		return ref[i];
	}

	boolean has(int x, int z, int flag) {
		int i = index(x, z);
		return i < 0 ? farUsed.contains(dev.orbital.util.RustMath.key(x, z)) : (flags[i] & flag) != 0;
	}

	void mark(int x, int z, int flag) {
		int i = index(x, z);
		if (i < 0) {
			farUsed.add(dev.orbital.util.RustMath.key(x, z));
		} else {
			flags[i] |= (byte) flag;
		}
	}

	void clear(int x, int z, int flag) {
		int i = index(x, z);
		if (i >= 0) {
			flags[i] &= (byte) ~flag;
		}
	}

	/** How far (blocks) column (x, z) is from the nearest cut's edge (0 in it; 31 and more: far). */
	double fromCut(int x, int z) {
		int i = index(x, z);
		return i < 0 ? 31.75 : near[i] / 4.0;
	}

	/** When a change to column (x, z) due at `t` goes in: after every one worked out for it before. */
	float due(int x, int z, float t) {
		int i = index(x, z);
		if (i < 0) {
			return t;
		}
		int k = Math.max(last[i], (int) Math.ceil(t / 0.05f));
		last[i] = (short) k;
		return k * 0.05f - 0.001f;
	}

	void nearCut(int x, int z, double d) {
		int i = index(x, z);
		if (i >= 0) {
			near[i] = (byte) Math.min(near[i], (int) Math.max(0, Math.min(127, d * 4)));
		}
	}

	/** Column (x, z)'s ground is now `top`, with nothing on it. */
	void dug(int x, int z, int top) {
		before(x, z);
		Land.Column c = at(x, z);
		c.fluid = false;
		c.lava = false;
		c.g = top;
		c.ground = 0;
		bare(c);
		clear(x, z, USED | VEIN);
	}

	/** Nothing stands on it any more. */
	static void bare(Land.Column c) {
		c.top = surface(c);
		c.trunk = 0;
		c.crown = 0;
		c.leaves = Land.NO_LEAVES;
	}

	/** Something a block high laid on it. */
	void laid(int x, int z) {
		Land.Column c = at(x, z);
		c.top = Math.max(c.top, c.g + 1);
		mark(x, z, USED);
	}

	/** Water or lava in the column or within two of it. */
	boolean wetNear(int x, int z) {
		for (int dz = -2; dz <= 2; dz++) {
			for (int dx = -2; dx <= 2; dx++) {
				if (dx * dx + dz * dz > 4) {
					continue;
				}
				Land.Column c = at(x + dx, z + dz);
				if (c != null && c.fluid) {
					return true;
				}
			}
		}
		return false;
	}

	/** How far (x, z)'s middle is from where the player stood. */
	double fromPlayer(int x, int z) {
		return Math.hypot(x - px, z - pz);
	}
}
