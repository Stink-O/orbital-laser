package dev.orbital.skybreak;

import static dev.orbital.skybreak.SbArm.SB_DEEP;
import static dev.orbital.skybreak.SbArm.SB_SC;
import static dev.orbital.skybreak.SbMesh.SB_CRACK;
import static dev.orbital.skybreak.SbShard.qnoise;
import static dev.orbital.skybreak.SbUtil.TAU;
import static dev.orbital.util.RustMath.fmt;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.smooth;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.payload.PayloadPlan;
import dev.orbital.skybreak.SbCol.Col;
import dev.orbital.land.Land.KindOf;
import dev.orbital.world.Columns;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import dev.orbital.util.RustMath;

/**
 * The Sky Breaks' hand (sb_hand.rs; skybreak.fsh's `[hand]` draws it): the one behind the sky punches through it as it cracks, and
 * at the end throws its fist straight back down through the hole and slams it into the land on the target. This lays its crater:
 * the land caved in round where the fist went in, a bowl falling away in broken steps to the fist's own print at its bottom (the four
 * knuckles' dents), the dark of what is behind the sky pressed into that, the earth it pushed out heaped round it, cracks running out
 * from it, and past that, everything that stood swept off and the trees laid flat pointing away. A chunk at a time on what a read
 * says stands there, worked out as the hand comes down and let in from the slam, the middle first.
 */
final class SbHand {
	private SbHand() {}

	/** The first shard the arm drags up falls off it (skybreak.wgsl's HD_LET_GO). */
	static final float SB_LET_GO = 10.0f;
	/** The eye flares; the hand comes down through the hole; it slams the land. */
	static final float SB_FLARE = 35.1f;
	static final float SB_DOWN = 36.0f;
	static final float SB_PRESS = 37.5f;
	/** When the hand's slam knocks the middle's outer ring loose. */
	static final float SB_KNOCK = SB_PRESS + 0.22f;
	/** Its words in the pass's table (skybreak.wgsl's HD). */
	static final int SB_HD = 24_576;
	static final int SB_HDW = 16;
	static final int SB_HP = SB_HD + SB_HDW;
	/** Where the sculpted hand's grids are in the pass's words (skybreak.wgsl's HB). */
	static final int SB_HB = 65_536;
	private static final double[] SB_BOWL = {24.0, 25.5};
	private static final double SB_BOWL_DEEP = 20.0;
	private static final double[][] SB_STEPS = {{0.92, 2.0}, {0.77, 2.6}, {0.6, 2.2}};
	private static final double SB_RIM = 1.4;
	private static final double SB_BAND = 24.0;
	private static final int SB_KILL = 125;
	private static final int SB_BELOW = 40;
	private static final int SB_LOT = 12;
	private static final int SB_FLIGHT = 3;
	private static final long SB_TICK = 6_000_000;
	private static final int SB_RUNS = 9_000;
	private static final float SB_GIVE_UP = SbMesh.SB_LEN - 3.0f;

	/** The fist's knuckles as they go into the land: each one's place (u, v), how much less deep it goes than the middle one, its radius. */
	static final double[][] HD_KNUCKLES = {{6.9, 10.9, 0.5, 4.0}, {7.6, 3.5, 0.0, 4.2}, {6.4, -3.9, 1.4, 3.8}, {4.0, -11.0, 3.0, 3.3}};
	/** The fist's face: its middle (u, v), half its size, the radius of its corners (its bones' units). */
	private static final double[] HD_FACE_C = {0.0, 0.2}, HD_FACE_H = {11.8, 14.6};
	private static final double HD_FACE_R = 4.0;

	/** The sculpted hand's grids, as the pass's words (from SB_HB). */
	static int[] grids() {
		try (InputStream in = SbHand.class.getResourceAsStream("/assets/orbitallaser/data/sb_hand.bin")) {
			byte[] b = in.readAllBytes();
			int[] w = new int[b.length / 4];
			ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(w);
			SbUtil.Meter.spend(12L * w.length);
			return w;
		} catch (IOException e) {
			throw new IllegalStateException("could not read sb_hand.bin", e);
		}
	}

	enum Part {
		PRINT, BOWL, STEP, RIM, BAND, OUT
	}

	/** Distance from p to the segment a-b (2D), and how far along it. */
	private static double[] seg(double[] p, double[] a, double[] b) {
		double ex = b[0] - a[0], ez = b[1] - a[1];
		double h = RustMath.maxMin(((p[0] - a[0]) * ex + (p[1] - a[1]) * ez) / Math.max(ex * ex + ez * ez, 1e-9), 0.0, 1.0);
		double dx = p[0] - a[0] - ex * h, dz = p[1] - a[1] - ez * h;
		return new double[] {Math.sqrt(dx * dx + dz * dz), h};
	}

	/** How far (x, y) is outside a box with rounded corners round the origin (half-size h, corner radius r). */
	private static double rbox(double x, double y, double[] h, double r) {
		double qx = Math.abs(x) - h[0] + r, qy = Math.abs(y) - h[1] + r;
		return Math.hypot(Math.max(qx, 0.0), Math.max(qy, 0.0)) + Math.min(Math.max(qx, qy), 0.0) - r;
	}

	/** The crater at (u, v): how far down the land is, how high earth is heaped on it, what part of it this is. */
	record Dig(double down, double up, Part part) {}

	/** Where the fist comes down, and its crater. */
	static final class Print {
		/** The middle of its face (x, z from the target's column), the way the back of its hand faces, which hand. */
		final double[] site = {0.0, 0.0};
		final double[] dir;
		final double side;
		/** The land's height at it, from the target's ground (once asked). */
		double g0;
		private final List<double[]> cracks = new ArrayList<>();
		final int seed;
		private final List<double[]> panes = new ArrayList<>();

		Print(double[] me, List<SbShard> shards, int seed) {
			double bme = Math.hypot(me[0], me[2]) > 1.0 ? Math.atan2(me[2], me[0]) : TAU * mh(3, seed, 0x1a1);
			double first = mh(1, seed, 0x1a2) < 0.5 ? 1.0 : -1.0;
			double a = bme + first * 0.5 * Math.PI;
			dir = new double[] {Math.cos(a), Math.sin(a)};
			double cross = me[0] * dir[1] - me[2] * dir[0];
			side = Math.hypot(me[0], me[2]) > 1.0 ? (cross >= 0.0 ? 1.0 : -1.0) : first;
			for (SbShard s : shards) {
				panes.add(new double[] {s.site[0], s.site[1], 0.5 * s.size() + 8.0});
			}
			this.seed = seed;
			makeCracks();
		}

		private boolean onPane(double x, double z) {
			for (double[] c : panes) {
				if (Math.hypot(x - c[0], z - c[1]) < c[2]) {
					return true;
				}
			}
			return false;
		}

		/** The pass's words. */
		int[] words(boolean laid) {
			double[] w = new double[SB_HDW];
			w[0] = site[0];
			w[1] = site[1];
			w[2] = dir[0];
			w[3] = dir[1];
			w[4] = side;
			w[5] = g0;
			w[6] = SB_PRESS;
			w[7] = laid ? 1.0 : 0.0;
			int[] o = new int[SB_HDW];
			for (int i = 0; i < o.length; i++) {
				o[i] = Float.floatToRawIntBits((float) w[i]);
			}
			return o;
		}

		/** (u along the back of its hand, v across to its thumb) of (x, z) from the target's column. */
		private double[] local(double x, double z) {
			double ox = x - site[0], oz = z - site[1];
			return new double[] {ox * dir[0] + oz * dir[1], side * (ox * dir[1] - oz * dir[0])};
		}

		/** (x, z) from the target's column of (u, v). */
		private double[] world(double u, double v) {
			return new double[] {site[0] + u * dir[0] + side * v * dir[1], site[1] + u * dir[1] - side * v * dir[0]};
		}

		/** (u, v)'s share of the bowl's radius there (its edge a little ragged). */
		private double bowlR(double u, double v) {
			double fu = u / SB_SC, fv = v / SB_SC;
			double a = Math.atan2(fv, fu);
			double rag = 1.0 + 0.18 * (qnoise(3.0 * Math.cos(a) + 7.0, 3.0 * Math.sin(a), 1.0, seed ^ 0x51) - 0.5);
			return Math.hypot(fu / SB_BOWL[0], fv / SB_BOWL[1]) / rag;
		}

		private Dig dig(double u, double v, double n) {
			SbUtil.Meter.spend(1_600);
			double r = bowlR(u, v);
			double out = (r - SB_RIM) * 0.5 * (SB_BOWL[0] + SB_BOWL[1]) * SB_SC;
			if (out > SB_BAND) {
				return new Dig(0.0, 0.0, Part.OUT);
			}
			double down = 0.0;
			Part part = Part.BAND;
			if (r < 1.0) {
				double rj = r + 0.025 * (n - 0.5);
				down = SB_BOWL_DEEP * Math.pow(1.0 - r * r, 1.4);
				part = Part.BOWL;
				for (double[] st : SB_STEPS) {
					if (rj < st[0]) {
						down += st[1];
						if (st[0] - rj < 0.022) {
							part = Part.STEP;
						}
					}
				}
			}
			double fu = u / SB_SC, fv = v / SB_SC;
			double fd = rbox(fu - HD_FACE_C[0], fv - HD_FACE_C[1], new double[] {HD_FACE_H[0] - 2.5, HD_FACE_H[1] - 3.0}, HD_FACE_R);
			if (fd < 8.0) {
				SbUtil.Meter.spend(1_200);
				double face = SB_DEEP - 4.4 - 1.2 * smooth(-2.0, -11.0, fu) - 0.13 * Math.max(-fv, 0.0);
				for (double[] kn : HD_KNUCKLES) {
					double ku = kn[0], kv = kn[1], less = kn[2], kr = kn[3];
					double[] dh = seg(new double[] {fu, fv}, new double[] {ku, kv}, new double[] {-9.5, kv * 0.92});
					double d = dh[0], h = dh[1];
					double w = kr * 1.05;
					fd = Math.min(fd, d - w);
					if (d < w) {
						face = Math.max(face, SB_DEEP - less - 1.0 - 1.6 * h - 1.6 * sq(d / w));
					}
					double dk = Math.hypot(fu - ku, fv - kv);
					if (dk < kr) {
						face = Math.max(face, SB_DEEP - less - 1.5 * sq(dk / kr));
					}
					double dj = Math.hypot(fu + 9.5, fv - kv * 0.92);
					if (dj < 3.0) {
						face = Math.max(face, SB_DEEP - less - 2.4 - 1.2 * sq(dj / 3.0));
					}
				}
				double w = smooth(3.5, -1.0, fd);
				double pressed = face * SB_SC * w;
				if (pressed > down) {
					down = pressed;
					if (fd < 0.3) {
						part = Part.PRINT;
					}
				}
			}
			double up = 0.0;
			if (r > 0.94 && r < SB_RIM) {
				up = (4.5 + 4.5 * n) * Math.exp(-sq((r - 1.07) / 0.11)) + 2.2 * Math.exp(-Math.max(r - 1.0, 0.0) / 0.22) * (0.4 + n);
				if (down < 0.5) {
					part = Part.RIM;
				}
			}
			return new Dig(down, up, part);
		}

		private static double sq(double x) {
			return x * x;
		}

		/** The cracks running out from it: segments (x0, z0, x1, z1, half-width) from the target's column. */
		private void makeCracks() {
			int s = seed ^ 0x6a1d;
			for (int k = 0; k < 13; k++) {
				double a = TAU * (k + 0.7 * mh(k, s, 0x10)) / 13.0;
				double r0 = 0.55 + 0.3 * mh(k, s, 0x15);
				double[] p = world(SB_BOWL[0] * r0 * Math.cos(a) * SB_SC, SB_BOWL[1] * r0 * Math.sin(a) * SB_SC);
				double b = Math.atan2(p[1] - site[1], p[0] - site[0]);
				double left = 40.0 + 60.0 * sq(mh(k, s, 0x11));
				double wd = 1.6 + 1.2 * mh(k, s, 0x12);
				int j = 0;
				while (left > 0.0) {
					double st = 4.0 + 5.0 * mh(k * 7 + j, s, 0x13);
					b += 1.0 * (mh(k * 7 + j, s, 0x14) - 0.5);
					double[] q = {p[0] + st * Math.cos(b), p[1] + st * Math.sin(b)};
					cracks.add(new double[] {p[0], p[1], q[0], q[1], wd});
					p = q;
					left -= st;
					wd = Math.max(wd * 0.88, 0.6);
					j++;
				}
			}
		}

		private double cracked(double x, double z, List<Integer> near) {
			double best = Double.MAX_VALUE;
			for (int i : near) {
				double[] c = cracks.get(i);
				double d = seg(new double[] {x, z}, new double[] {c[0], c[1]}, new double[] {c[2], c[3]})[0];
				best = Math.min(best, d / c[4]);
			}
			SbUtil.Meter.spend(40L * near.size());
			return best;
		}

		/** The chunks it changes (corners), its middle's first, then out from it. */
		List<int[]> chunks(int bx, int bz) {
			SbFx set = new SbFx();
			double reach = SB_RIM * SB_BOWL[1] * SB_SC * 1.12 + SB_BAND + 6.0;
			double u = -reach;
			while (u <= reach) {
				double v = -reach;
				while (v <= reach) {
					if (dig(u, v, 0.5).part() != Part.OUT || bowlR(u, v) < SB_RIM) {
						double[] w = world(u, v);
						set.insert((int) Math.floor(w[0]) + bx >> 4, (int) Math.floor(w[1]) + bz >> 4);
					}
					v += 6.0;
				}
				u += 6.0;
			}
			for (double[] c : cracks) {
				set.insert((int) Math.floor(c[2]) + bx >> 4, (int) Math.floor(c[3]) + bz >> 4);
			}
			List<int[]> out = new ArrayList<>();
			for (int[] c : set.keys()) {
				out.add(new int[] {c[0] * 16, c[1] * 16});
			}
			double fx = site[0] + bx, fz = site[1] + bz;
			out.sort((a, b) -> Long.compare((long) (SbShardPow(a[0] + 8.0 - fx) + SbShardPow(a[1] + 8.0 - fz)),
					(long) (SbShardPow(b[0] + 8.0 - fx) + SbShardPow(b[1] + 8.0 - fz))));
			SbUtil.Meter.spend(200L * out.size() + 400_000);
			return out;
		}

		private static double SbShardPow(double x) {
			return x * x;
		}

		/** The columns asked for the land's height where it comes down (x, z, x, z, ...). */
		int[] asked(int bx, int bz) {
			int[] out = new int[2 * 49];
			int n = 0;
			for (int k = -3; k <= 3; k++) {
				for (int i = -3; i <= 3; i++) {
					double[] w = world(i * 4.5 * SB_SC, k * 4.5 * SB_SC);
					out[n++] = (int) Math.floor(w[0]) + bx;
					out[n++] = (int) Math.floor(w[1]) + bz;
				}
			}
			return out;
		}

		/**
		 * The edits of the chunk with corner (x0, z0) (`read`: what stands on each of its columns, x then z; `lava`: where lava is in
		 * each, {lowest y, a bit a block up from it}), the target's column (bx, bz) and its ground's Y `gy`. The bowl is pressed down
		 * from the land where the fist came down at its middle, from the land as it lies towards its rim; water is dug like any block;
		 * lava the crater bares is sealed (magma); where a pane lies, only the bowl touches it.
		 */
		Blocks chunk(int x0, int z0, int bx, int bz, int gy, Col[] read, long[][] lava) {
			Blocks b = new Blocks();
			int s = seed;
			double plane = gy + g0;
			double mx = (x0 - bx) + 8.0, mz = (z0 - bz) + 8.0;
			List<Integer> near = new ArrayList<>();
			for (int i = 0; i < cracks.size(); i++) {
				double[] c = cracks.get(i);
				if (Math.abs((c[0] + c[2]) * 0.5 - mx) < 16.0 + Math.abs(c[0] - c[2]) && Math.abs((c[1] + c[3]) * 0.5 - mz) < 16.0 + Math.abs(c[1] - c[3])) {
					near.add(i);
				}
			}
			String air = "minecraft:air";
			final int NONE = Integer.MIN_VALUE;
			int[] gs = new int[256];
			Arrays.fill(gs, NONE);
			boolean[] band = new boolean[256];
			for (int z = z0; z < z0 + 16; z++) {
				for (int x = x0; x < x0 + 16; x++) {
					int j = (z - z0) * 16 + x - x0;
					double wx = (x - bx) + 0.5, wz = (z - bz) + 0.5;
					double[] uv = local(wx, wz);
					double u = uv[0], v = uv[1];
					double n = qnoise(wx, wz, 5.0, s ^ 0x71);
					double n2 = qnoise(wx, wz, 2.2, s ^ 0x72);
					Dig dg = dig(u, v, n);
					double down = dg.down(), up = dg.up();
					Part part = dg.part();
					SbUtil.Meter.spend(1_500);
					if ((part == Part.BAND || part == Part.RIM) && onPane(wx, wz)) {
						part = Part.OUT;
					}
					Col col = read == null ? null : read[j];
					if (part == Part.OUT) {
						gs[j] = col != null ? col.g() : NONE;
						continue;
					}
					double fd = rbox(u / SB_SC - HD_FACE_C[0], v / SB_SC - HD_FACE_C[1], HD_FACE_H, HD_FACE_R);
					double r = bowlR(u, v);
					if (col == null) {
						int dg2 = (int) RustMath.round(down);
						if (dg2 > 0) {
							SbUtil.put(b, x, z, -dg2, -1, air, null, true);
							SbUtil.put(b, x, z, -dg2 - 2, -dg2 - 1, floorBlock(part, n, n2, fd, r), null, true);
						}
						continue;
					}
					int surf = col.fluid() ? col.top() : col.g();
					int top = Math.max(col.top(), surf);
					double cr = cracked(wx, wz, near);
					if (lava != null && j < lava.length && lava[j][1] != 0 && r < 1.15) {
						long lb = lava[j][0], mask = lava[j][1];
						int from = (int) Math.floor(plane - SB_DEEP * SB_SC) - 4;
						for (int k = 0; k < 64; k++) {
							long y = lb + k;
							if ((mask >> k & 1) == 1 && y >= from) {
								SbUtil.run(b, x, z, (int) y, (int) y, "minecraft:magma_block");
							}
						}
						SbUtil.Meter.spend(4_000);
					}
					if (down > 0.5) {
						double reff = plane + (surf - plane) * smooth(0.3, 1.0, r);
						int f = (int) RustMath.round(reff - down);
						if (cr < 0.5 && part != Part.PRINT) {
							f -= 3;
						}
						if (f < top) {
							SbUtil.run(b, x, z, f + 1, top, air);
						}
						SbUtil.run(b, x, z, Math.min(f - 1, col.g() + 1), f, floorBlock(part, n, n2, fd, r));
						gs[j] = f;
						continue;
					}
					int g = surf;
					int h = (int) RustMath.round(up);
					int gt = g;
					if (top > g) {
						SbUtil.run(b, x, z, g + 1, top, air);
					}
					if (h > 0 && !col.fluid()) {
						gt = g + h;
						SbUtil.run(b, x, z, g + 1, gt - 1, n2 < 0.5 ? "minecraft:dirt" : "minecraft:coarse_dirt");
						SbUtil.run(b, x, z, gt, gt, n > 0.62 && h < 3 ? "minecraft:grass_block" : SbShard.heapBlock(n, n2));
					}
					if (cr < 1.0 && !col.fluid()) {
						if (cr < 0.45) {
							SbUtil.run(b, x, z, gt - 5, gt - 4, "minecraft:tuff");
							SbUtil.run(b, x, z, gt - 3, gt, air);
							gt -= 4;
						} else {
							SbUtil.run(b, x, z, gt - 2, gt, "minecraft:tuff");
						}
					}
					gs[j] = gt;
					band[j] = part == Part.BAND && !col.fluid();
				}
			}
			if (read != null) {
				for (int z = z0; z < z0 + 16; z++) {
					for (int x = x0; x < x0 + 16; x++) {
						int j = (z - z0) * 16 + x - x0;
						Col c = read[j];
						if (c == null || gs[j] == NONE) {
							continue;
						}
						if (c.trunk() < 3 || !band[j]) {
							continue;
						}
						double ox = (x - bx) - site[0], oz = (z - bz) - site[1];
						int sx, sz;
						if (Math.abs(ox) >= Math.abs(oz)) {
							sx = ox > 0.0 ? 1 : -1;
							sz = 0;
						} else {
							sx = 0;
							sz = oz > 0.0 ? 1 : -1;
						}
						int full = Math.min(c.trunk(), 10);
						int len = -1;
						for (int l = full; l >= 3; l--) {
							boolean fits = true;
							for (int k = 1; k <= l + 1; k++) {
								int lx = x + sx * k, lz = z + sz * k;
								if (!(lx >= x0 && lz >= z0 && lx < x0 + 16 && lz < z0 + 16 && band[(lz - z0) * 16 + lx - x0])) {
									fits = false;
									break;
								}
							}
							if (fits) {
								len = l;
								break;
							}
						}
						if (len < 0) {
							continue;
						}
						String log = sx != 0 ? SbCol.LOG_X[c.wood() % 9] : SbCol.LOG_Z[c.wood() % 9];
						String leaves = SbCol.LEAVES[c.wood() % 9];
						for (int k = 1; k <= len; k++) {
							int lx = x + sx * k, lz = z + sz * k;
							int g = gs[(lz - z0) * 16 + lx - x0];
							if (g != NONE) {
								SbUtil.run(b, lx, lz, g + 1, g + 1, log);
							}
						}
						int ex = x + sx * (len + 1), ez = z + sz * (len + 1);
						int[][] crown = {{0, 0}, {sz, sx}, {-sz, -sx}};
						for (int[] d : crown) {
							int cx2 = ex + d[0], cz2 = ez + d[1];
							if (cx2 >= x0 && cz2 >= z0 && cx2 < x0 + 16 && cz2 < z0 + 16 && band[(cz2 - z0) * 16 + cx2 - x0]) {
								int g = gs[(cz2 - z0) * 16 + cx2 - x0];
								if (g != NONE) {
									SbUtil.run(b, cx2, cz2, g + 1, g + 1 + (d[0] == 0 && d[1] == 0 ? 1 : 0), leaves);
								}
							}
						}
						SbUtil.Meter.spend(3_000);
					}
				}
			}
			SbUtil.Meter.spend(30_000);
			return b;
		}
	}

	/** The crater's floor (its top two blocks). */
	private static String floorBlock(Part part, double n, double n2, double fd, double r) {
		switch (part) {
			case PRINT:
				if (n2 > 0.9) {
					return "minecraft:crying_obsidian";
				} else if (n < 0.42) {
					return "minecraft:obsidian";
				} else if (n < 0.85) {
					return "minecraft:blackstone";
				}
				return "minecraft:basalt";
			case STEP:
				if (n < 0.45) {
					return "minecraft:stone";
				}
				return n2 < 0.5 ? "minecraft:tuff" : "minecraft:andesite";
			default:
				break;
		}
		if (fd < 5.0 || r < 0.42) {
			if (n2 > 0.7) {
				return "minecraft:blackstone";
			}
			return n < 0.5 ? "minecraft:cobbled_deepslate" : "minecraft:tuff";
		}
		if (r > 0.78 && n2 > 0.35) {
			return n > 0.55 ? "minecraft:grass_block" : "minecraft:coarse_dirt";
		}
		if (n2 > 0.72) {
			return "minecraft:gravel";
		} else if (n < 0.35) {
			return "minecraft:cobblestone";
		}
		return n < 0.7 ? "minecraft:coarse_dirt" : "minecraft:tuff";
	}

	// ---- the hand as the strike goes on ----

	/** Chunks of it asked of the world together. */
	private static final class Lot {
		int tag;
		float asked;
		List<int[]> chunks;
		int next;
		Columns.Answer read;
		KindOf[] kinds;
		boolean[] lava;
		boolean answered;
	}

	private record Made(double d, Blocks b) {}

	static final class Hand {
		final Print print;
		/** Where the player was as it fired (from the target's ground). */
		final double[] me;
		final boolean terrain;
		List<int[]> todo = new ArrayList<>();
		int next;
		final ArrayDeque<Lot> lots = new ArrayDeque<>();
		final List<Made> made = new ArrayList<>();
		int sent, lost;
		boolean done;

		Hand(Print print, boolean terrain, double[] me, Supplier<double[]> player) {
			this.print = print;
			this.me = me;
			this.terrain = terrain;
		}
	}

	/** The hand's part of the plan: its words, the land where it comes down asked, its crater's chunks read, made into blocks and let in from the slam; the mobs under it killed; the jolts. */
	static void plan(Plan p, Hand h, double[] me) {
		double cx = p.bx + 0.5, cz = p.bz + 0.5;
		double gy = p.by + 1.0;
		double[] site = h.print.site;
		boolean terrain = h.terrain;
		int[] words = h.print.words(terrain);
		SbUtil.later(p, 0.05f, q -> q.act(0.05f, new Plan.Words(SB_HD, words)));
		SbUtil.later(p, 0.07f, q -> q.act(0.07f, new Plan.Words(SB_HB, grids())));
		SbUtil.later(p, 0.06f, q -> q.act(0.06f, new Plan.Words(SbArm.tableIndex(0), new SbArm(h.print, me).table(0))));
		{
			int tag = Columns.newTag();
			int[] cols = h.print.asked(p.bx, p.bz);
			SbUtil.later(p, 0.12f, q -> q.act(0.12f, new Plan.Survey(tag, cols)));
			SbUtil.later(p, 0.5f, q -> groundStep(q, h, tag, cols, 0.5f));
		}
		p.shake(SB_CRACK + 0.02f, 0.62f, 0.3f);
		p.shake(SB_FLARE + 0.03f, 0.34f, 0.9f);
		double[] mw = {me[0] + cx, me[1] + gy, me[2] + cz};
		double[] at = {cx + site[0], gy, cz + site[1]};
		double dist = Math.hypot(mw[0] - at[0], mw[2] - at[2]);
		float late = (float) (dist / 1715.0);
		float fo = (float) RustMath.maxMin(2.2 / (1.0 + dist / 300.0), 0.35, 1.0);
		float t0 = SB_PRESS + late;
		float t1 = SB_PRESS + (float) (Math.max(dist - 30.0, 0.0) / 343.0);
		p.shake(t0, 0.55f * fo, 0.3f);
		p.shake(t0 + 0.15f, 0.5f * fo, 3.2f);
		PayloadPlan.jolt(p, t1, fo);
		float[][] tail = {{2.7f, 0.1f, 0.5f}, {3.5f, 0.07f, 0.45f}, {4.6f, 0.08f, 0.55f}, {5.5f, 0.05f, 0.4f}};
		for (float[] e : tail) {
			p.shake(t1 + e[0], e[1] * fo, e[2]);
		}
		if (dist < 500.0) {
			float a = (float) (-2.6 * Math.log(1.0 - Math.max(dist - 70.0, 0.0) / 450.0));
			p.shake(SB_PRESS + a, 0.5f * fo, 1.6f);
		}
		double x = at[0], y = at[1], z = at[2];
		SbUtil.at(p, SB_PRESS + 0.05f, "particle minecraft:explosion_emitter " + fmt(x, 1) + " " + fmt(y + 3.0, 1) + " " + fmt(z, 1) + " 30 4 30 0 14 force");
		SbUtil.at(p, SB_PRESS + 0.1f, "particle minecraft:block{block_state:\"minecraft:dirt\"} " + fmt(x, 1) + " " + fmt(y + 4.0, 1) + " " + fmt(z, 1) + " 45 8 45 1.0 700 force");
		SbUtil.at(p, SB_PRESS + 0.15f, "particle minecraft:block{block_state:\"minecraft:obsidian\"} " + fmt(x, 1) + " " + fmt(y + 3.0, 1) + " " + fmt(z, 1) + " 26 5 26 0.8 320 force");
		if (!terrain) {
			return;
		}
		Rng rng = new Rng((h.print.seed & 0xFFFFFFFFL) ^ 0x4a7dL);
		for (int n = 0; n < 44; n++) {
			double a = rng.uniform(0.0, TAU);
			double r = rng.uniform(25.0, 80.0);
			double bx2 = x + Math.cos(a) * r, bz2 = z + Math.sin(a) * r;
			double d = rng.next();
			String blk = d < 0.35 ? "minecraft:dirt" : d < 0.55 ? "minecraft:coarse_dirt" : d < 0.7 ? "minecraft:blackstone" : d < 0.82 ? "minecraft:obsidian"
					: d < 0.92 ? "minecraft:cobblestone" : "minecraft:gravel";
			double hsp = 0.6 + 1.8 * Math.pow(rng.next(), 1.3);
			double vy = 0.9 + 1.4 * rng.next();
			double vx = Math.cos(a) * hsp, vz = Math.sin(a) * hsp;
			double yy = y + 3.0 + 4.0 * rng.next();
			float t = SB_PRESS + 0.05f + 0.6f * (float) Math.pow(rng.next(), 1.5);
			String keep = n % 2 == 0 ? "" : ",CancelDrop:1b";
			p.at(t, "summon minecraft:falling_block " + fmt(bx2, 2) + " " + fmt(yy, 2) + " " + fmt(bz2, 2) + " {BlockState:" + Plan.fallingState(blk)
					+ ",Time:1,DropItem:0b" + keep + ",Motion:[" + fmt(vx, 3) + "d," + fmt(vy, 3) + "d," + fmt(vz, 3) + "d]}");
		}
		for (float t : new float[] {SB_PRESS + 0.05f, SB_PRESS + 1.5f}) {
			SbUtil.at(p, t, "execute positioned " + fmt(x, 1) + " " + fmt(y, 1) + " " + fmt(z, 1)
					+ " run kill @e[type=!minecraft:player,type=!minecraft:falling_block,distance=.." + SB_KILL + "]");
		}
		float tk = SB_PRESS - 4.7f;
		SbUtil.later(p, tk, q -> tick(q, h, tk));
	}

	/** The land's height where it comes down, for where the pass drives the fist in. */
	private static void groundStep(Plan q, Hand h, int tag, int[] cols, float at) {
		int gy = q.by + 1;
		int[] ground = Columns.ground(tag);
		if (ground != null || at > SB_PRESS - 4.5f) {
			int[] water = Columns.water(tag);
			List<Integer> hs = new ArrayList<>();
			if (ground != null) {
				for (int i = 0; i < ground.length; i++) {
					if (ground[i] != Integer.MIN_VALUE) {
						hs.add(ground[i] + (water != null ? water[i] : 0) - gy);
					}
				}
			}
			SbUtil.Meter.spend(200L * hs.size());
			hs.sort(null);
			int g0 = hs.isEmpty() ? 0 : hs.get(hs.size() / 2);
			h.print.g0 = g0;
			q.act(at, new Plan.Words(SB_HD + 5, new int[] {Float.floatToRawIntBits((float) g0)}));
			q.act(at, new Plan.Words(SbArm.tableIndex(1), new SbArm(h.print, h.me).table(1)));
		} else {
			float t = at + 0.25f;
			SbUtil.later(q, t, qq -> groundStep(qq, h, tag, cols, t));
		}
	}

	/** A stage a tick from as the hand starts down: its chunks read, made into blocks, let in from the slam. */
	private static void tick(Plan q, Hand w, float now) {
		int bx = q.bx, bz = q.bz, gy = q.by + 1;
		if (w.todo.isEmpty() && w.next == 0 && w.made.isEmpty() && w.sent == 0) {
			w.todo = new ArrayList<>(w.print.chunks(bx, bz));
			SbPlan.log("skybreak: the hand comes down at " + fmt(bx + 0.5 + w.print.site[0], 0) + " " + fmt(gy + w.print.g0, 0) + " "
					+ fmt(bz + 0.5 + w.print.site[1], 0) + ", " + w.todo.size() + " chunks");
		}
		if (w.lots.size() < SB_FLIGHT && w.next < w.todo.size()) {
			int end = Math.min(w.next + SB_LOT, w.todo.size());
			List<int[]> chunks = new ArrayList<>(w.todo.subList(w.next, end));
			w.next = end;
			int[] columns = new int[chunks.size() * 512];
			int k = 0;
			for (int[] c : chunks) {
				for (int j = 0; j < 256; j++) {
					columns[k++] = c[0] + (j & 15);
					columns[k++] = c[1] + (j >> 4);
				}
			}
			int tag = Columns.newTag();
			SbUtil.Meter.spend(40L * (columns.length / 2));
			q.act(now, new Plan.Read(tag, columns, SB_BELOW, 1));
			Lot lot = new Lot();
			lot.tag = tag;
			lot.asked = now;
			lot.chunks = chunks;
			w.lots.addLast(lot);
		}
		double sx = w.print.site[0] + bx, sz = w.print.site[1] + bz;
		while (SbUtil.Meter.spent() < SB_TICK) {
			Lot lot = w.lots.peekFirst();
			if (lot == null) {
				break;
			}
			if (!lot.answered) {
				Columns.Answer a = Columns.take(lot.tag);
				if (a != null) {
					lot.kinds = SbCol.kinds(a.palette());
					lot.lava = new boolean[a.palette().size()];
					for (int i = 0; i < lot.lava.length; i++) {
						lot.lava[i] = a.palette().get(i).contains("lava");
					}
					SbUtil.Meter.spend(2_000 + 4_000L * a.palette().size());
					lot.read = a;
					lot.answered = true;
				} else if (now > lot.asked + 3.5f) {
					lot.answered = true;
				} else {
					break;
				}
			}
			int[] ch = lot.chunks.get(lot.next);
			int x0 = ch[0], z0 = ch[1];
			int base = lot.next * 256;
			Col[] read = null;
			if (lot.read != null) {
				SbUtil.Meter.spend(4_000);
				read = new Col[256];
				for (int j = 0; j < 256; j++) {
					read[j] = SbCol.columnOf(lot.read, base + j, lot.kinds);
				}
			}
			long[][] lavas = null;
			boolean anyLava = false;
			if (lot.read != null) {
				for (boolean l : lot.lava) {
					anyLava |= l;
				}
			}
			if (lot.read != null && anyLava) {
				lavas = new long[256][2];
				for (int j = 0; j < 256; j++) {
					if (lot.read.known(base + j)) {
						int per = lot.read.per();
						SbUtil.Meter.spend(20L * per);
						long m = 0;
						for (int kk = 0; kk < Math.min(per, 64); kk++) {
							int bk = lot.read.block(base + j, kk);
							if (bk < lot.lava.length && lot.lava[bk]) {
								m |= 1L << kk;
							}
						}
						lavas[j] = new long[] {lot.read.surface(base + j) - lot.read.below(), m};
					}
				}
			}
			boolean unloaded = true;
			if (lot.read != null) {
				int unknown = 0;
				for (int j = 0; j < 256; j++) {
					if (!lot.read.known(base + j)) {
						unknown++;
					}
				}
				unloaded = unknown > 128;
			}
			lot.next++;
			if (lot.next >= lot.chunks.size()) {
				w.lots.pollFirst();
			}
			if (unloaded) {
				SbUtil.Meter.spend(30_000);
				if (now < SB_GIVE_UP) {
					w.todo.add(new int[] {x0, z0});
				} else {
					w.lost++;
				}
				continue;
			}
			Blocks b = w.print.chunk(x0, z0, bx, bz, gy, read, lavas);
			b.cleanup = true;
			b.clearOfPlayer = true;
			double d = Math.hypot(x0 + 8.0 - sx, z0 + 8.0 - sz);
			w.made.add(new Made(d, b));
		}
		if (now >= SB_PRESS && !w.made.isEmpty()) {
			w.made.sort((a, b) -> Double.compare(b.d(), a.d()));
			int runs = 0;
			while (!w.made.isEmpty()) {
				Made m = w.made.remove(w.made.size() - 1);
				if (runs > 0 && runs + m.b().runs.size() > SB_RUNS) {
					w.made.add(m);
					break;
				}
				runs += m.b().runs.size();
				q.act(Math.max(now, SB_PRESS + 0.05f + (float) (m.d() / 900.0)), new Plan.Edit(m.b()));
				w.sent++;
			}
		}
		boolean busy = w.next < w.todo.size() || !w.lots.isEmpty() || !w.made.isEmpty();
		if (!busy && !w.done && now >= SB_PRESS) {
			w.done = true;
			SbPlan.log("skybreak: the hand's print laid, " + w.sent + " chunks" + (w.lost > 0 ? ", " + w.lost + " never loaded" : ""));
		}
		float more = busy ? now + 0.05f : now < SB_PRESS ? SB_PRESS : Float.NaN;
		if (!Float.isNaN(more)) {
			SbUtil.later(q, more, qq -> tick(qq, w, more));
		}
	}
}
