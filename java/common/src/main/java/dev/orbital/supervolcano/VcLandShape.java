package dev.orbital.supervolcano;

import static dev.orbital.supervolcano.VcLand.CHAR;
import static dev.orbital.supervolcano.VcLand.TAU;
import static dev.orbital.supervolcano.VcLand.pick;
import static dev.orbital.supervolcano.VcLand.qnoise;
import static dev.orbital.util.RustMath.clamp;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.pcg;

import dev.orbital.Blocks;
import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The Supervolcano's land, the shape and the edits (vc_land.rs's `Shape`, `Grid`, `Ctx` and the functions that make a column's
 * blocks): the caldera's lake, its walls, the rim, the sheet of ash, the dust and the trees.
 */
final class VcLandShape {
	private VcLandShape() {}

	static final int VC_DROPS = 7, VC_HOTS = 15, VC_BANDS = 192;
	static final double VC_RING_F = 284.0;
	static final double VC_DEEP = 90.0;
	static final double VC_IGN = 440.0;
	static final double VC_FAR = 1050.0;
	static final long VC_UNIT = 300;
	static final double VC_FELLED = 482.0, VC_BARE = 526.0, VC_SCORCH = 562.0, VC_GREEN = 596.0;
	static final String VC_TWIG = "minecraft:mangrove_roots";
	static final String VC_LEAF_RED = "minecraft:red_poplar_leaves[persistent=true]";
	static final String VC_LEAF_ORANGE = "minecraft:orange_poplar_leaves[persistent=true]";
	static final String AIR = "minecraft:air";
	static final int GN = 6;

	static final int R_TUFF = 0, R_SLATE = 1, R_BASALT = 2, R_BLACK = 3, R_PALE = 4, R_BAKED = 5;
	static final int W_FLOOR = 0, W_ROCK = 1, W_TALUS = 2, W_CAP = 3, W_OUT = 4;

	// ---- Blocks as the Rust's put counts them (60 + 8 a palette entry of the meter) ----

	static void put(Blocks b, int x, int z, int y0, int y1, String block, String only, boolean surface) {
		VcUtil.Meter.spend(60 + 8L * b.palette.size());
		b.put(x, z, y0, y1, block, only, surface);
	}

	static void run(Blocks b, int x, int z, int y0, int y1, String block) {
		put(b, x, z, y0, y1, block, null, false);
	}

	/** One of the huge blocks of the land left standing in the lake. */
	static final class Drop {
		double x, z, ca, sa, ru, rv, h, tilt, ph;
	}

	/** A hot place in the lake (a vent's mouth towards the ring, or an open pool). */
	static final class Hot {
		double x, z, r, k;
	}

	/** A column's rough shape, for its neighbours. */
	record Rel(int top, int shift, int what) {}

	/** vc_land.rs's `cells` result. */
	record Cell(double gap, int id, double mx, double mz) {}

	static final class Shape {
		final double cx, cz;
		final int seed;
		final double[] ph = new double[5];
		final int gy;
		final int floor;
		final Drop[] drops = new Drop[VC_DROPS];
		final Hot[] hots = new Hot[VC_HOTS];
		final int[] beds = new int[VC_BANDS];

		Shape(double cx, double cz, int seed, int gy) {
			this.cx = cx;
			this.cz = cz;
			this.seed = seed;
			this.gy = gy;
			for (int k = 1; k <= 5; k++) {
				ph[k - 1] = TAU * mh(k, seed, 0xc7);
			}
			this.floor = gy - (int) VC_DEEP;
			for (int i = 0; i < VC_DROPS; i++) {
				drops[i] = new Drop();
			}
			for (int i = 0; i < VC_HOTS; i++) {
				hots[i] = new Hot();
			}
			// the beds, darker with depth, a pale ash bed now and then
			int d = 0;
			int k = 0;
			while (d < VC_BANDS) {
				double h = mh(k, seed, 0xd1);
				int n = 2 + (int) (h * h * 8.0);
				double deep = d / 120.0;
				double p = mh(k, seed, 0xd2);
				int rock;
				if (p < 0.08) {
					// (a thin ash bed, a thin baked soil)
					n = 1 + n / 4;
					rock = mh(k, seed, 0xd3) < 0.4 ? R_PALE : R_BAKED;
				} else {
					double q = Math.min(deep + 0.42 * mh(k, seed, 0xd4), 1.25);
					if (q < 0.34) {
						rock = R_TUFF;
					} else if (q < 0.6) {
						rock = R_SLATE;
					} else if (q < 0.85) {
						rock = R_BASALT;
					} else {
						rock = R_BLACK;
					}
				}
				for (int j = d; j < Math.min(d + n, VC_BANDS); j++) {
					beds[j] = rock;
				}
				d += n;
				k++;
			}
			// the hot places: vents along the wall's foot, a few pools by them, one or two out in the lake
			int i = 0;
			double a0 = TAU * mh(9, seed, 0xd5);
			for (int v = 0; v < 6; v++) {
				double a = a0 + TAU * (v + 0.55 * mh(v, seed, 0xd6)) / 6.0;
				double r = edge(a) - 84.0 - 26.0 * mh(v, seed, 0xd7);
				set(hots[i], cx + r * StrictMath.cos(a), cz + r * StrictMath.sin(a), 56.0 + 44.0 * mh(v, seed, 0xd8), 0.65 + 0.35 * mh(v, seed, 0xd9));
				i++;
				// (its pool, between the vent and the wall if it can)
				double ra = a + 0.16 * (mh(v, seed, 0xda) - 0.5), rr = r + 14.0 - 34.0 * mh(v, seed, 0xdb);
				double m = mh(v, seed, 0xdc);
				set(hots[i], cx + rr * StrictMath.cos(ra), cz + rr * StrictMath.sin(ra), 15.0 + 25.0 * (m * m), 0.0);
				i++;
			}
			for (int v = 0; v < 3; v++) {
				double a = TAU * mh(v, seed, 0xdd), r = 40.0 + 110.0 * mh(v, seed, 0xde);
				set(hots[i], cx + r * StrictMath.cos(a), cz + r * StrictMath.sin(a), 7.0 + 10.0 * mh(v, seed, 0xdf), 0.0);
				i++;
			}
			// the blocks standing in the lake: spread round it, none on another
			double b0 = TAU * mh(21, seed, 0xe0);
			for (int n = 0; n < VC_DROPS; n++) {
				Drop dr = drops[n];
				double a = b0 + TAU * (n + 0.6 * mh(n, seed, 0xe1)) / VC_DROPS;
				double edge = VC_RING_F + 9.0 * StrictMath.sin(3.0 * a + ph[0]);
				double r = (edge - 96.0) * (0.3 + 0.62 * Math.sqrt(mh(n, seed, 0xe2)));
				double turn = a + 0.9 * (mh(n, seed, 0xe3) - 0.5);
				dr.x = cx + r * StrictMath.cos(a);
				dr.z = cz + r * StrictMath.sin(a);
				dr.ca = StrictMath.cos(turn);
				dr.sa = StrictMath.sin(turn);
				dr.ru = 14.0 + 20.0 * mh(n, seed, 0xe4);
				dr.rv = 22.0 + 30.0 * mh(n, seed, 0xe5);
				dr.h = 15.0 + 32.0 * mh(n, seed, 0xe6);
				dr.tilt = 0.1 + 0.3 * mh(n, seed, 0xe7);
				dr.ph = TAU * mh(n, seed, 0xe8);
			}
		}

		private static void set(Hot h, double x, double z, double r, double k) {
			h.x = x;
			h.z = z;
			h.r = r;
			h.k = k;
		}

		/** The caldera's edge at bearing a: wandering, bitten into in scallops where its walls slumped. */
		double edge(double a) {
			double[] p = ph;
			return VC_RING_F + 9.0 * StrictMath.sin(3.0 * a + p[0]) + 7.0 * StrictMath.sin(5.0 * a + p[1])
					+ 4.5 * StrictMath.sin(11.0 * a + p[2]) + 2.5 * StrictMath.sin(23.0 * a + p[3])
					- 12.0 * Math.abs(StrictMath.sin(7.0 * a + p[4]));
		}
	}

	// ---- noise ----

	static double ringNoise(double a, int n, double v, int seed) {
		VcUtil.Meter.spend(110);
		double fa = a / TAU * n;
		double ia = Math.floor(fa), iv = Math.floor(v);
		double ta = fa - ia, tv = v - iv;
		double sa = ta * ta * (3.0 - 2.0 * ta), sv = tv * tv * (3.0 - 2.0 * tv);
		int i0 = Math.floorMod((int) ia, n), i1 = Math.floorMod((int) ia + 1, n);
		int j = (int) iv;
		double p = h2(i0, j, seed), q = h2(i1, j, seed), r = h2(i0, j + 1, seed), t = h2(i1, j + 1, seed);
		return p + (q - p) * sa + (r - p) * sv + (p - q - r + t) * sa * sv;
	}

	private static double h2(int i, int j, int seed) {
		return (pcg(i * 73_856_093 ^ j * 19_349_663 ^ seed) >>> 16) / 65536.0;
	}

	/** The nearest of a jittered lattice of cells round (x, z), `size` apart. */
	static Cell cells(double x, double z, double size, int seed) {
		VcUtil.Meter.spend(450);
		double fx = x / size, fz = z / size;
		int ix = (int) Math.floor(fx), iz = (int) Math.floor(fz);
		double d1 = 1e9, d2 = 1e9, mx = 0.0, mz = 0.0;
		int id = 0;
		for (int dz = -1; dz <= 1; dz++) {
			for (int dx = -1; dx <= 1; dx++) {
				int cx = ix + dx, cz = iz + dz;
				int h = pcg(cx * (int) 0x9E37_79B1L ^ cz * (int) 0x85EB_CA6BL ^ seed);
				double px = cx + (h & 1023) / 1023.0, pz = cz + ((h >>> 10) & 1023) / 1023.0;
				double ex = px - fx, ez = pz - fz;
				double d = ex * ex + ez * ez;
				if (d < d1) {
					d2 = d1;
					d1 = d;
					id = h;
					mx = px;
					mz = pz;
				} else if (d < d2) {
					d2 = d;
				}
			}
		}
		return new Cell((Math.sqrt(d2) - Math.sqrt(d1)) * size, id, mx * size, mz * size);
	}

	// ---- the rocks and the blocks ----

	static String rock(int kind, double h) {
		switch (kind) {
			case R_TUFF:
				return h < 0.62 ? "minecraft:tuff" : h < 0.85 ? "minecraft:cobbled_deepslate" : "minecraft:deepslate";
			case R_SLATE:
				return h < 0.5 ? "minecraft:deepslate" : h < 0.85 ? "minecraft:cobbled_deepslate" : "minecraft:smooth_basalt";
			case R_BASALT:
				return h < 0.6 ? "minecraft:smooth_basalt" : h < 0.85 ? "minecraft:basalt" : "minecraft:blackstone";
			case R_BLACK:
				return h < 0.74 ? "minecraft:blackstone" : h < 0.95 ? "minecraft:smooth_basalt" : "minecraft:black_terracotta";
			case R_PALE:
				return h < 0.5 ? "minecraft:tuff" : "minecraft:andesite";
			default:
				return h < 0.7 ? "minecraft:black_terracotta" : "minecraft:gray_terracotta";
		}
	}

	/** A column's face in beds from y0 up to y1 (see the Rust). */
	static void bedsEdit(Blocks b, Shape s, int x, int z, int y0, int y1, int shift, double lean) {
		double hc = pick(x * 13 + z * 7, s.seed ^ 0xc9);
		int d0 = s.gy + 30 - shift + (int) (lean + 2.4 * hc);
		int y = y1;
		VcUtil.Meter.spend(160);
		while (y >= y0) {
			int k = Math.floorMod(d0 - y, VC_BANDS);
			int bed = s.beds[k];
			int n = 1;
			while (y - n >= y0 && n < 12 && s.beds[(k + n) % VC_BANDS] == bed) {
				n++;
			}
			double h = pick(x * 3 + (y - n / 2) / 3 * 17 + z * 29, s.seed ^ 0xce);
			String m = y < s.floor + 14 && bed == R_BLACK && h > 0.965 ? "minecraft:magma_block" : rock(bed, h);
			run(b, x, z, y - n + 1, y, m);
			y -= n;
		}
	}

	static String rubble(int x, int y, int z, int seed) {
		double h = pick(x * 7 + y * 23 + z * 41, seed ^ 0xcb);
		if (h < 0.36) {
			return "minecraft:cobbled_deepslate";
		} else if (h < 0.5) {
			return "minecraft:tuff";
		} else if (h < 0.72) {
			return "minecraft:blackstone";
		} else if (h < 0.9) {
			return "minecraft:basalt";
		}
		return "minecraft:deepslate";
	}

	static String ashBlock(int x, int y, int z, int seed, double dark) {
		double h = pick(x * 5 + y * 19 + z * 3, seed ^ 0xca);
		double d = dark + 0.3 * (h - 0.5);
		if (d > 0.8) {
			return h < 0.6 ? "minecraft:mud" : "minecraft:gray_concrete_powder";
		} else if (d > 0.58) {
			return h < 0.4 ? "minecraft:gray_concrete_powder" : h < 0.7 ? "minecraft:cyan_terracotta" : "minecraft:tuff";
		} else if (d > 0.3) {
			return h < 0.4 ? "minecraft:dead_brain_coral_block" : h < 0.72 ? "minecraft:tuff" : "minecraft:cyan_terracotta";
		} else if (h < 0.42) {
			return "minecraft:dead_brain_coral_block";
		} else if (h < 0.72) {
			return "minecraft:dead_tube_coral_block";
		} else if (h < 0.9) {
			return "minecraft:gravel";
		}
		return "minecraft:tuff";
	}

	static String dustBlock(int x, int z, int seed) {
		double h = pick(x * 11 + z * 37, seed ^ 0xcf);
		if (h < 0.34) {
			return "minecraft:dead_horn_coral_block";
		} else if (h < 0.62) {
			return "minecraft:gravel";
		} else if (h < 0.86) {
			return "minecraft:andesite";
		}
		return "minecraft:light_gray_concrete_powder";
	}

	/** What the ring itself piled up round the rim, `u` inside the caldera's edge. */
	static double apron(double u) {
		double k = Math.min(Math.max(1.0 + Math.min(u, 0.0) / 130.0, 0.0), 1.0);
		return 22.0 * k * k * k;
	}

	/** A block flung out of the crater lying here: how high it stands (0: none). */
	static int lump(int x, int z, double r, int seed) {
		final int S = 11;
		int ix = Math.floorDiv(x, S), iz = Math.floorDiv(z, S);
		int k = ix * 7919 + iz * 104_729;
		double chance = 0.3 * (1.0 - (r - 320.0) / 90.0);
		if (pick(k, seed ^ 0xeb) > chance) {
			return 0;
		}
		double px = pick(k, seed ^ 0xec) * 7.0 + 2.0, pz = pick(k, seed ^ 0xed) * 7.0 + 2.0;
		double ex = Math.floorMod(x, S) - px, ez = Math.floorMod(z, S) - pz;
		double size = 1.4 + 2.6 * pick(k, seed ^ 0xee);
		double d = size - StrictMath.hypot(ex, ez);
		return d <= 0.0 ? 0 : (int) Math.ceil(d * 1.1);
	}

	/** How much of the land the dust covers `rho` out. */
	static double dustCover(double rho) {
		double q = Math.min(Math.max((rho - VC_IGN + 20.0) / 180.0, 0.0), 1.0);
		return Math.max((1.0 - q) * Math.sqrt(1.0 - q), 0.1 * (1.0 - (rho - 600.0) / (VC_FAR - 600.0))) * 1.04;
	}

	// ---- the grid ----

	static final class Grid {
		int x, z;
		final double[][] a = new double[GN][GN], e = new double[GN][GN], w = new double[GN][GN], rw = new double[GN][GN],
				lobe = new double[GN][GN], wx = new double[GN][GN], wz = new double[GN][GN], lean = new double[GN][GN],
				patch = new double[GN][GN], crown = new double[GN][GN], hot = new double[GN][GN], pool = new double[GN][GN];

		Grid(Shape s, int x0, int z0) {
			x = x0 - 4;
			z = z0 - 4;
			double a0 = StrictMath.atan2(z0 + 8.0 - s.cz, x0 + 8.0 - s.cx);
			double mid = StrictMath.hypot(x0 + 8.0 - s.cx, z0 + 8.0 - s.cz);
			boolean inner = mid < 300.0;
			for (int j = 0; j < GN; j++) {
				for (int i = 0; i < GN; i++) {
					double px = x + 4.0 * i + 0.5, pz = z + 4.0 * j + 0.5;
					double dx = px - s.cx, dz = pz - s.cz;
					double an = StrictMath.atan2(dz, dx);
					while (an - a0 > Math.PI) {
						an -= TAU;
					}
					while (an - a0 < -Math.PI) {
						an += TAU;
					}
					a[j][i] = an;
					e[j][i] = s.edge(an);
					w[j][i] = 40.0 + 30.0 * ringNoise(an, 13, 0.5, s.seed ^ 0xd2) + 12.0 * ringNoise(an, 47, 0.5, s.seed ^ 0xd3);
					rw[j][i] = 40.0 + 40.0 * ringNoise(an, 9, 0.5, s.seed ^ 0xd4);
					crown[j][i] = clamp((0.7 * ringNoise(an, 8, 0.5, s.seed ^ 0xde) + 0.3 * ringNoise(an, 31, 0.5, s.seed ^ 0xdf) - 0.3) * 3.0, 0.05, 1.0);
					lobe[j][i] = 56.0 * (ringNoise(an, 17, 0.5, s.seed ^ 0xd5) - 0.5) + 40.0 * (qnoise(px, pz, 61.0, s.seed ^ 0xd6) - 0.5)
							+ 18.0 * (qnoise(px, pz, 23.0, s.seed ^ 0xd7) - 0.5);
					wx[j][i] = 30.0 * (qnoise(px, pz, 57.0, s.seed ^ 0xd8) - 0.5);
					wz[j][i] = 30.0 * (qnoise(px, pz, 57.0, s.seed ^ 0xd9) - 0.5);
					lean[j][i] = 14.0 * qnoise(px, pz, 110.0, s.seed ^ 0xda);
					patch[j][i] = 0.62 * qnoise(px, pz, 52.0, s.seed ^ 0xdb) + 0.38 * qnoise(px, pz, 21.0, s.seed ^ 0xdc);
					if (inner) {
						double h = 0.0, pl = -1.0;
						for (Hot v : s.hots) {
							double ex = px + wx[j][i] - v.x, ez = pz + wz[j][i] - v.z;
							double q = (ex * ex + ez * ez) / (v.r * v.r);
							if (v.k > 0.0) {
								h = Math.max(h, v.k * StrictMath.exp(-q * 1.6));
							} else {
								pl = Math.max(pl, 1.0 - Math.sqrt(q));
							}
						}
						// (the blocks standing in it glow at their feet a little)
						for (Drop d : s.drops) {
							double ex = (px - d.x) / (d.ru + d.rv), ez = (pz - d.z) / (d.ru + d.rv);
							h = Math.max(h, 0.42 * StrictMath.exp(-(ex * ex + ez * ez) * 2.5));
						}
						VcUtil.Meter.spend(100L * (VC_HOTS + VC_DROPS));
						double c = clamp((pl + 1.0) / 1.6, 0.0, 1.0);
						double round = 0.62 * (c * c * c);
						hot[j][i] = Math.max(h, round) + 0.42 * Math.max(qnoise(px, pz, 44.0, s.seed ^ 0xdd) - 0.62, 0.0);
						pool[j][i] = pl;
					}
				}
			}
			VcUtil.Meter.spend((long) GN * GN * 900);
		}

		double at(double[][] f, int px, int pz) {
			double fx = (px - x) * 0.25, fz = (pz - z) * 0.25;
			int i = Math.min((int) Math.max(fx, 0.0), GN - 2), j = Math.min((int) Math.max(fz, 0.0), GN - 2);
			double u = fx - i, v = fz - j;
			return (f[j][i] * (1.0 - u) + f[j][i + 1] * u) * (1.0 - v) + (f[j + 1][i] * (1.0 - u) + f[j + 1][i + 1] * u) * v;
		}
	}

	// ---- the context ----

	static final class Ctx {
		final Shape s;
		final VcHf hf;
		final int[] cols;
		final int bx, bz;
		final Grid g;
		final int y1;
		final List<Drop> drops;
		Rel[][] rel;
		final int x0, z0;

		Ctx(Shape s, VcHf hf, int[] cols, int bx, int bz, Grid g, int y1, List<Drop> drops, int x0, int z0) {
			this.s = s;
			this.hf = hf;
			this.cols = cols;
			this.bx = bx;
			this.bz = bz;
			this.g = g;
			this.y1 = y1;
			this.drops = drops;
			this.x0 = x0;
			this.z0 = z0;
		}

		VcLand.Col col(int x, int z) {
			int i = x - bx + VcLand.VC_READ, k = z - bz + VcLand.VC_READ;
			if (i < 0 || k < 0 || i >= VcLand.VC_GW || k >= VcLand.VC_GW) {
				return null;
			}
			int idx = k * VcLand.VC_GW + i;
			return idx < cols.length ? VcLand.Col.unpack(cols[idx]) : null;
		}

		double land(int x, int z) {
			return s.gy + hf.at(x + 0.5 - s.cx, z + 0.5 - s.cz);
		}

		/** How high the rim stands over the land here: {up, smooth}. */
		double[] rim(int x, int z, double p, double rw) {
			if (p > rw * 1.3) {
				return new double[] {0.0, 0.0};
			}
			double wx = g.at(g.wx, x, z), wz = g.at(g.wz, x, z);
			double fx = x + wx, fz = z + wz;
			Cell ce = cells(fx, fz, 21.0, s.seed ^ 0xe1);
			double gap = ce.gap();
			int id = ce.id();
			double ox = ce.mx() - wx - s.cx, oz = ce.mz() - wz - s.cz;
			double rc = Math.sqrt(ox * ox + oz * oz);
			double px = x + 0.5 - s.cx, pz = z + 0.5 - s.cz;
			double pc = p + (rc - Math.sqrt(px * px + pz * pz));
			double q = clamp(pc / rw, 0.0, 1.3);
			double m1 = 1.0 - Math.min(q / 1.15, 1.0);
			double a = 26.0 * (m1 * m1) + 7.0 * m1;
			double up = a * (0.3 + 0.7 * hh(id, 0x51));
			double nx = ox / rc, nz = oz / rc;
			double dip = (0.32 + 0.6 * hh(id, 0x54)) * (a / 33.0 + 0.25);
			double rx = px - ox, rz = pz - oz;
			double along = rx * nx + rz * nz;
			double side = -rx * nz + rz * nx;
			// the crown: where the ring burst hardest, slabs thrust up on end, wedges of rock; little between
			double gate = g.at(g.crown, x, z);
			if (q < 0.4 && hh(id, 0x52) < 0.6 * gate) {
				double t = hh(id, 0x53);
				double tall = 5.0 + 34.0 * (t * t * t) * gate;
				up += tall * clamp(gap / 3.0, 0.0, 1.0);
				dip = 0.5 + 1.2 * hh(id, 0x57);
			}
			up += -dip * along + (hh(id, 0x55) - 0.5) * dip * side;
			double smooth = up;
			// (the broken top of it)
			up += 3.0 * (pick(Math.floorDiv(x, 2) * 67 + Math.floorDiv(z, 2) * 131, s.seed ^ 0xe2) - 0.5) * (1.0 - Math.min(q, 1.0));
			// (the cracks between the slabs)
			if (gap < 2.4) {
				up -= (2.4 - gap) * (1.0 + 2.0 * hh(id, 0x56)) * (1.0 - Math.min(q, 1.0));
			}
			return new double[] {Math.max(up, -3.0), smooth};
		}

		private static double hh(int id, int k) {
			return (pcg(id ^ k) >>> 16) / 65536.0;
		}

		/** The height of the land before the rim: the ground, and water counts as ground (it's filled). */
		double base(VcLand.Col c, int x, int z) {
			return c == null ? land(x, z) : c.base();
		}

		/** A column of the caldera or the rim, how it will stand. */
		Rel relief(int x, int z) {
			VcUtil.Meter.spend(VC_UNIT);
			double dx = x + 0.5 - s.cx, dz = z + 0.5 - s.cz;
			double r = Math.sqrt(dx * dx + dz * dz);
			double e = g.at(g.e, x, z);
			double u = e - r;
			double w = g.at(g.w, x, z);
			int f = s.floor;
			if (u > w * 1.08) {
				for (Drop d : drops) {
					double ex = x + 0.5 - d.x, ez = z + 0.5 - d.z;
					double a = ex * d.ca + ez * d.sa, b = -ex * d.sa + ez * d.ca;
					if (Math.abs(a) > d.ru * 2.2 || Math.abs(b) > d.rv * 2.2) {
						continue;
					}
					double th = StrictMath.atan2(b, a);
					double k = d.ph;
					double m = StrictMath.hypot(a / d.ru, b / d.rv)
							* (1.0 + 0.2 * StrictMath.sin(2.0 * th + k) + 0.13 * StrictMath.sin(3.0 * th + 2.0 * k)
									+ 0.09 * StrictMath.sin(5.0 * th + 3.0 * k) + 0.08 * StrictMath.sin(9.0 * th + k))
							+ 0.5 * (g.at(g.patch, x, z) - 0.5);
					if (m < 1.0) {
						// (broken along faults as it dropped)
						Cell ce = cells(x, z, 13.0, s.seed ^ (int) Double.doubleToRawLongBits(d.ph));
						double step = (pcg(ce.id()) >>> 16) / 65536.0;
						double t2 = 1.0 - clamp((1.0 - m) / 0.22, 0.0, 1.0);
						double edge = 9.0 * (t2 * t2);
						double top = f + d.h + d.tilt * a + 11.0 * (step - 0.5) - edge - (ce.gap() < 1.2 ? 3.0 : 0.0);
						int drop = (int) (s.gy - (double) f - d.h);
						return new Rel((int) Math.max(top, f + 2.0), drop, W_CAP);
					}
					if (m < 1.5) {
						// (the rubble round its foot)
						double k2 = (1.5 - m) / 0.5;
						double n = pick(Math.floorDiv(x, 2) * 7 + Math.floorDiv(z, 2) * 13, s.seed ^ 0xeb);
						return new Rel(f + (int) (d.h * 0.42 * k2 * k2 + 2.5 * n), 0, W_TALUS);
					}
				}
				return new Rel(f, 0, W_FLOOR);
			}
			if (u > 0.0) {
				// the wall: a scarp, the slumped blocks below it, each dropped and turned back on its own, then the rubble
				VcLand.Col c = col(x, z);
				double lip = base(c, x, z) + apron(0.0) + rim(x, z, 0.0, g.at(g.rw, x, z))[0];
				double depth = Math.max(lip - f, 12.0);
				double sw = u / w;
				double a = g.at(g.a, x, z);
				final double ACROSS = 15.0;
				final int ROUND = 37;
				double at = a / TAU * ROUND;
				int ia = (int) Math.floor(at), iu = (int) Math.floor(u / ACROSS);
				double d1 = 1e9, d2 = 1e9, uc = 0.0;
				int id = 0;
				for (int dv = -1; dv <= 1; dv++) {
					for (int da = -1; da <= 1; da++) {
						int h = pcg(Math.floorMod(ia + da, ROUND) * (int) 0x9E37_79B1L ^ (iu + dv) * (int) 0x85EB_CA6BL ^ s.seed);
						double pa = (ia + da) + (h & 1023) / 1023.0, pv = (iu + dv) + ((h >>> 10) & 1023) / 1023.0;
						double ea = (pa - at) * 0.52, ev = pv - u / ACROSS;
						double d = ea * ea + ev * ev;
						if (d < d1) {
							d2 = d1;
							d1 = d;
							id = h;
							uc = pv * ACROSS;
						} else if (d < d2) {
							d2 = d;
						}
					}
				}
				VcUtil.Meter.spend(450);
				double sc = Math.max(uc / w, 0.0);
				double q = clamp(0.2 + 0.86 * sc + 0.14 * (hh(id, 0x61) - 0.5), 0.14, 1.1);
				double back = (0.12 + 0.3 * hh(id, 0x62)) * (u - uc) / w;
				double rock = lip - depth * (q - back);
				double fan = ringNoise(a, 29, 0.5, s.seed ^ 0xe5);
				double n = pick(x * 19 + z * 7, s.seed ^ 0xe6);
				double rough = 1.6 * n + 1.6 * pick(x / 3 * 5 + z / 3 * 11, s.seed ^ 0xe7);
				double kk = clamp((1.08 - sw) / 0.62, 0.0, 1.0);
				double talus = f + (10.0 + 30.0 * fan) * (kk * Math.sqrt(kk)) + rough;
				double edge = Math.sqrt(d2) - Math.sqrt(d1);
				double crack = edge < 0.09 ? 2.0 + 2.0 * hh(id, 0x63) : 0.0;
				if (talus >= rock - crack) {
					return new Rel((int) talus, 0, W_TALUS);
				}
				double top = Math.max(rock - crack, f + 1.0);
				return new Rel((int) top, (int) ((lip - top) * 0.82) + (int) (hh(id, 0x64) * 6.0), W_ROCK);
			}
			double rw = g.at(g.rw, x, z);
			double p = -u;
			if (p > rw * 1.3) {
				return new Rel(Integer.MIN_VALUE, 0, W_OUT);
			}
			VcLand.Col c = col(x, z);
			double[] ups = rim(x, z, p, rw);
			double base = base(c, x, z);
			return new Rel((int) (base + apron(-p) + ups[0]), -(int) (ups[1] * 0.85), W_ROCK);
		}

		Rel near(int x, int z) {
			if (rel != null) {
				return rel[z - z0 + 1][x - x0 + 1];
			}
			return relief(x, z);
		}
	}

	// ---- the edits ----

	/** The caldera's lake at (x, z). */
	static void lakeEdit(Blocks b, Ctx ctx, int x, int z) {
		Shape s = ctx.s;
		Grid g = ctx.g;
		int f = s.floor;
		double wx = g.at(g.wx, x, z), wz = g.at(g.wz, x, z);
		double fx = x + wx, fz = z + wz;
		double hot = g.at(g.hot, x, z);
		Cell c2 = cells(fx + 311.0, fz - 97.0, 15.0, s.seed ^ 0xe9);
		double gap2 = c2.gap();
		int id2 = c2.id();
		double wob = qnoise(x, z, 7.0, s.seed ^ 0xea) - 0.5;
		double pool = g.at(g.pool, x, z) + 0.42 * wob + 0.3 * (g.at(g.patch, x, z) - 0.5);
		if (pool > 0.0 && !(gap2 > 2.6 && (id2 & 7) < 2 && pool < 0.3)) {
			run(b, x, z, f - 3, f - 2, "minecraft:magma_block");
			run(b, x, z, f - 1, f - 1, "minecraft:lava");
			run(b, x, z, f, ctx.y1, AIR);
			return;
		}
		Cell c1 = cells(fx, fz, 47.0, s.seed);
		double gap1 = c1.gap();
		int id1 = c1.id();
		double heat = hot + 0.5 * wob;
		double hm = Math.max(heat, 0.0);
		double w1 = 0.5 + 2.1 * (hm * hm);
		double w2 = heat > 0.34 ? 2.1 * (heat - 0.34) : 0.0;
		double seam = 0.9 * Math.max(qnoise(x, z, 31.0, s.seed ^ 0xec) - 0.36, 0.0) * 2.4;
		boolean crack;
		double how;
		if (gap1 < w1) {
			crack = true;
			how = heat + 0.14;
		} else if (gap2 < Math.max(w2, seam)) {
			crack = true;
			how = heat - 0.08;
		} else {
			crack = false;
			how = 0.0;
		}
		if (crack) {
			if (how > 0.44) {
				run(b, x, z, f - 3, f - 2, "minecraft:magma_block");
				run(b, x, z, f - 1, f - 1, "minecraft:lava");
				run(b, x, z, f, ctx.y1, AIR);
			} else if (how > 0.2) {
				run(b, x, z, f - 3, f - 1, "minecraft:magma_block");
				run(b, x, z, f, ctx.y1, AIR);
			} else {
				run(b, x, z, f - 3, f - 2, "minecraft:blackstone");
				run(b, x, z, f - 1, ctx.y1, AIR);
			}
			return;
		}
		// a plate
		int big = pcg(id1 ^ 0x11);
		int small = pcg(id2 ^ 0x12);
		int smallK = heat > 0.2 ? Integer.remainderUnsigned(small, 3) - 1
				: (Integer.remainderUnsigned(small, 4) == 0 ? 1 : 0) - (Integer.remainderUnsigned(small, 5) == 0 ? 1 : 0);
		int off = Integer.remainderUnsigned(big, 5) / 2 - 1 + smallK;
		int top = f + off;
		double h = pick(x * 31 + z * 57, id1);
		int tone = (big >>> 8) % 8;
		String m;
		if (heat > 0.36 && Math.min(gap1, gap2) < 2.4 && h < 0.8 * (heat - 0.3)) {
			m = "minecraft:magma_block";
		} else if (h < 0.5 + 0.06 * tone) {
			m = "minecraft:blackstone";
		} else if (h < 0.8 + 0.02 * tone) {
			m = "minecraft:polished_blackstone";
		} else if (tone > 5) {
			m = "minecraft:basalt";
		} else {
			m = "minecraft:polished_blackstone";
		}
		run(b, x, z, top - 2, top, m);
		run(b, x, z, top + 1, ctx.y1, AIR);
	}

	/** A column of rock (the walls, the rim, the blocks in the lake). */
	static void rockEdit(Blocks b, Ctx ctx, int x, int z, Rel r, int ground) {
		Shape s = ctx.s;
		double lean = ctx.g.at(ctx.g.lean, x, z);
		int low = r.top() - 2;
		int[][] d4 = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
		for (int[] d : d4) {
			low = Math.min(low, ctx.near(x + d[0], z + d[1]).top() - 1);
		}
		low = Math.max(low, r.top() - 30);
		if (low > ground + 1) {
			run(b, x, z, ground + 1, low - 1, "minecraft:tuff");
		}
		boolean flat = r.top() - low <= 2 && pick(x * 3 + z * 19, s.seed ^ 0xef) < 0.75;
		bedsEdit(b, s, x, z, low, r.top() - (flat ? 1 : 0), r.shift(), lean);
		if (flat) {
			run(b, x, z, r.top(), r.top(), ashBlock(x, r.top(), z, s.seed, 0.25));
		}
	}

	/** Past the rim: the sheet, the dust and the trees. */
	static void outEdit(Blocks b, Ctx ctx, VcLand.Col c, int x, int z, double r, Rel rel) {
		Shape s = ctx.s;
		Grid g = ctx.g;
		double lobe = g.at(g.lobe, x, z);
		double rho = r + lobe;
		int base = c.base();
		double hl = ctx.land(x, z);
		double low = hl - base;
		rho = rho - 2.2 * clamp(low, -4.0, 18.0);
		double a = g.at(g.a, x, z);
		double bend = 0.00045 * lobe;
		double n1 = ringNoise(a + bend, 401, r / 170.0, s.seed ^ 0xa1);
		double n2 = ringNoise(a + bend, 977, r / 96.0, s.seed ^ 0xa2);
		double gather = g.at(g.patch, x, z);
		double wet = clamp((0.6 * n1 + 0.4 * n2 - 0.57) * (0.3 + 1.2 * gather) * 6.0, 0.0, 0.8);
		if (rho < VC_IGN) {
			double fall0 = clamp((rho - 330.0) / (VC_IGN - 330.0), 0.0, 1.0);
			double fall = 1.0 - fall0 * fall0;
			double pond = clamp(hl + 3.0 - base, 0.0, 18.0) * fall;
			double ridge = clamp(-low / 7.0, 0.0, 1.0);
			double t = pond + (1.3 - 1.3 * ridge) * (0.45 + fall) + apron(-(r - g.at(g.e, x, z)));
			double cut = wet > 0.62 ? 1.0 : 0.0;
			double rough = t > 0.6 ? 2.0 * (qnoise(x, z, 5.5, s.seed ^ 0xa7) - 0.5) + pick(x * 37 + z * 59, s.seed ^ 0xa8) - 0.5 : 0.0;
			int top = base + (int) Math.max(RustMath.round(t - cut * 0.9 + rough), 0.0);
			int stands = Math.max(c.top, base);
			int lump = lump(x, z, r, s.seed);
			if (rel.what() != W_OUT && rel.top() >= top) {
				if (stands > rel.top()) {
					run(b, x, z, rel.top() + 1, stands, AIR);
				}
				rockEdit(b, ctx, x, z, rel, base);
				return;
			}
			if (lump > 0) {
				top += lump;
			}
			if (stands > top) {
				run(b, x, z, top + 1, stands, AIR);
			}
			boolean wasWater = c.fluid;
			double dark = wasWater ? Math.min(wet + 0.62, 0.92) : pond > 7.0 ? wet * 0.6 : wet;
			String m = lump > 0 ? rubble(x, top, z, s.seed) : ashBlock(x, top, z, s.seed, dark);
			run(b, x, z, c.deep ? base - 1 : Math.min(c.g + 1, top), top, m);
			if (c.trunk > 0 && !c.fluid && lump == 0 && rho > 384.0) {
				run(b, x, z, top + 1, top + 1 + (pick(x * 3 + z * 5, s.seed) > 0.5 ? 1 : 0), CHAR);
			}
			return;
		}
		double q = clamp((rho - VC_IGN + 20.0) / 180.0, 0.0, 1.0);
		double cover = dustCover(rho);
		double fine = qnoise(x, z, 6.5, s.seed ^ 0xa4);
		double n = (0.6 * g.at(g.patch, x, z) + 0.24 * fine + 0.16 * pick(x * 17 + z * 23, s.seed ^ 0xa5) - 0.5 - 0.1 * wet) * 2.7 + 0.5;
		boolean ash = n < cover;
		double rt = r + 0.45 * lobe;
		if (c.fluid) {
			if (ash || (c.top - c.g <= 1 && n < cover * 1.5)) {
				run(b, x, z, c.top, c.top, q < 0.4 ? ashBlock(x, c.top, z, s.seed, 0.3) : dustBlock(x, z, s.seed));
			}
			return;
		}
		standEdit(b, ctx, c, x, z, rt);
		if (ash) {
			String m = q < 0.3 ? ashBlock(x, c.g, z, s.seed, wet * (1.0 - 2.0 * q)) : dustBlock(x, z, s.seed);
			run(b, x, z, c.g, c.g, m);
			if (c.top > c.g && c.trunk == 0 && !c.leaves) {
				run(b, x, z, c.g + 1, c.top, AIR);
			}
		} else if (c.ground == 1 && rho < 540.0 && pick(x * 29 + z * 3, s.seed ^ 0xa6) < 1.0 - (rho - 430.0) / 110.0) {
			run(b, x, z, c.g, c.g, fine < 0.5 ? "minecraft:coarse_dirt" : "minecraft:dirt");
		}
	}

	enum Fate {
		FELLED, BARE, SCORCHED, STANDING
	}

	static Fate fate(int x, int z, double rt, int seed) {
		int k = x * 41 + z * 67;
		double j = rt + 30.0 * (pick(k, seed ^ 0x85) - 0.5);
		if (j < VC_FELLED) {
			return Fate.FELLED;
		} else if (j < VC_BARE) {
			return pick(k, seed ^ 0x86) < (VC_BARE - j) / (VC_BARE - VC_FELLED) * 0.7 ? Fate.FELLED : Fate.BARE;
		} else if (j < VC_SCORCH) {
			return Fate.SCORCHED;
		}
		return Fate.STANDING;
	}

	private static String browns(double v, double burn) {
		if (v < 0.3 + 0.5 * burn) {
			return VC_TWIG;
		} else if (v < 0.5 + 0.4 * burn) {
			return VC_LEAF_RED;
		}
		return VC_LEAF_ORANGE;
	}

	/** What the heat did to what stands past the sheet, by `rt`, how far out. */
	static void standEdit(Blocks b, Ctx ctx, VcLand.Col c, int x, int z, double rt) {
		Shape s = ctx.s;
		int k = x * 31 + z * 17;
		double h = pick(k, s.seed ^ 0x81);
		if (c.trunk > 0) {
			int top = c.g + c.trunk;
			switch (fate(x, z, rt, s.seed)) {
				case FELLED -> {
					int stump = 1 + (int) (h * 1.6);
					run(b, x, z, c.g + 1, c.g + stump, CHAR);
					if (c.top > c.g + stump) {
						run(b, x, z, c.g + 1 + stump, c.top, AIR);
					}
				}
				case BARE -> {
					int keep = 2 + (int) ((c.trunk - 1.0) * (0.45 + 0.55 * h));
					keep = Math.min(keep, c.trunk);
					run(b, x, z, c.g + 1, c.g + keep, h < 0.55 ? CHAR : "minecraft:dark_oak_log");
					if (c.top > c.g + keep) {
						run(b, x, z, c.g + 1 + keep, c.top, AIR);
					}
				}
				case SCORCHED -> run(b, x, z, c.g + 1, top, "minecraft:dark_oak_log");
				case STANDING -> {
				}
			}
		}
		if (c.trunk == 0 && c.top > c.g && (c.leaves || c.top > c.g + 1)) {
			if (rt < VC_BARE + 15.0) {
				run(b, x, z, c.g + 1, c.top, AIR);
				return;
			}
			double p = qnoise(x, z, 8.0, s.seed ^ 0x84);
			double burn = 1.0 - (rt - VC_BARE) / (VC_GREEN - VC_BARE);
			if (burn <= 0.0) {
				return;
			}
			if (h < burn * burn * 0.9) {
				run(b, x, z, c.g + 1, c.top, AIR);
			} else if (p + 0.5 * h - 0.25 < burn * 1.1) {
				double v = h * 7.3;
				v = v - (v < 0 ? Math.ceil(v) : Math.floor(v));
				String m = browns(h, burn), mid = browns(v, burn);
				int cut = c.g + 1 + ((c.top - c.g) * 2) / 3;
				put(b, x, z, c.g + 1, cut, m, "#minecraft:leaves", false);
				put(b, x, z, cut + 1, c.top, mid, "#minecraft:leaves", false);
			}
		}
	}

	/** The trees on this chunk felled: lying on the land pointing away from the vent. Returns {due time, blocks}-less: the blocks and the farthest reach. */
	static double fell(Blocks b, Ctx ctx, int x0, int z0) {
		Shape s = ctx.s;
		double far = 0.0;
		for (int z = z0; z < z0 + 16; z++) {
			for (int x = x0; x < x0 + 16; x++) {
				VcUtil.Meter.spend(40);
				VcLand.Col c = ctx.col(x, z);
				if (c == null) {
					continue;
				}
				if (c.trunk < 3 || c.fluid) {
					continue;
				}
				double dx = x + 0.5 - s.cx, dz = z + 0.5 - s.cz;
				double r = Math.sqrt(dx * dx + dz * dz);
				double lobe = ctx.g.at(ctx.g.lobe, x, z);
				if (r + lobe - 2.2 * clamp(ctx.land(x, z) - c.g, -4.0, 18.0) < VC_IGN + 2.0 || fate(x, z, r + 0.45 * lobe, s.seed) != Fate.FELLED) {
					continue;
				}
				int k = x * 13 + z * 53;
				double turn = StrictMath.atan2(dz, dx) + 0.5 * (pick(k, s.seed ^ 0x87) - 0.5);
				double ux = StrictMath.cos(turn), uz = StrictMath.sin(turn);
				boolean alongX = Math.abs(ux) > Math.abs(uz);
				String lx = alongX ? "minecraft:dark_oak_log[axis=x]" : "minecraft:dark_oak_log[axis=z]";
				boolean black = pick(k, s.seed ^ 0x88) < 0.6;
				String log = black ? (alongX ? "minecraft:basalt[axis=x]" : "minecraft:basalt[axis=z]") : lx;
				int want = (int) ((c.trunk - 1.0) * (0.6 + 0.4 * pick(k, s.seed ^ 0x89)));
				want = Math.min(Math.max(want, 2), 8);
				int brk = 2 + (int) (pick(k, s.seed ^ 0x8a) * 6.0);
				int y = c.g + 1;
				for (int n = 2; n < 2 + want; n++) {
					if (n == brk) {
						continue;
					}
					int lxx = (int) Math.floor(x + 0.5 + ux * n), lzz = (int) Math.floor(z + 0.5 + uz * n);
					VcLand.Col l = ctx.col(lxx, lzz);
					if (l == null) {
						break;
					}
					if (l.fluid || Math.abs(l.g + 1 - y) > 1) {
						break;
					}
					y = l.g + 1;
					run(b, lxx, lzz, y, y, log);
				}
				far = Math.max(far, r + want);
			}
		}
		return far;
	}

	static List<Drop> dropsNear(Shape s, double ox, double oz) {
		List<Drop> out = new ArrayList<>();
		for (Drop d : s.drops) {
			if (Math.max(Math.abs(d.x - s.cx - ox), Math.abs(d.z - s.cz - oz)) < 2.3 * Math.max(d.ru, d.rv) + 12.0) {
				out.add(d);
			}
		}
		return out;
	}

	/** The edits to column (x, z). */
	static void colEdit(Blocks b, Ctx ctx, int x, int z, boolean inner) {
		VcUtil.Meter.spend(VC_UNIT);
		Shape s = ctx.s;
		double dx = x + 0.5 - s.cx, dz = z + 0.5 - s.cz;
		double r = Math.sqrt(dx * dx + dz * dz);
		double u = ctx.g.at(ctx.g.e, x, z) - r;
		Rel rel = inner ? ctx.near(x, z) : new Rel(Integer.MIN_VALUE, 0, W_OUT);
		if (u > 0.0) {
			int top = rel.top();
			switch (rel.what()) {
				case W_FLOOR -> {
					lakeEdit(b, ctx, x, z);
					return;
				}
				case W_TALUS -> {
					int low = top - 2;
					int[][] d4 = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
					for (int[] d : d4) {
						low = Math.min(low, ctx.near(x + d[0], z + d[1]).top() - 1);
					}
					low = Math.max(low, top - 9);
					int m = top - (top - low) / 2;
					run(b, x, z, low, m - 1, rubble(x, m, z, s.seed ^ 3));
					run(b, x, z, m, top, rubble(x, top, z, s.seed));
				}
				default -> rockEdit(b, ctx, x, z, rel, (int) ctx.land(x, z) - 2);
			}
			run(b, x, z, top + 1, ctx.y1, AIR);
			put(b, x, z, s.floor - 4, top - 3, "minecraft:tuff", "minecraft:water", false);
			put(b, x, z, s.floor - 4, top - 3, "minecraft:magma_block", "minecraft:lava", false);
			return;
		}
		VcLand.Col c = ctx.col(x, z);
		if (c == null) {
			return;
		}
		if (u > -4.0) {
			put(b, x, z, s.floor - 4, c.g, "minecraft:tuff", "minecraft:water", false);
			put(b, x, z, s.floor - 4, c.g, "minecraft:magma_block", "minecraft:lava", false);
		}
		outEdit(b, ctx, c, x, z, r, rel);
	}
}
