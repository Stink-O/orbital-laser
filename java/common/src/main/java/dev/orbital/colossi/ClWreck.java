package dev.orbital.colossi;

import static dev.orbital.colossi.ClCrater.CR_GLOW;
import static dev.orbital.colossi.ClCrater.pick;
import static dev.orbital.colossi.ClUtil.hash;
import static dev.orbital.colossi.ClUtil.n2;
import static dev.orbital.colossi.ClUtil.unit;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.colossi.ClData.Rig;
import dev.orbital.colossi.ClData.Statue;
import dev.orbital.colossi.ClUtil.Meter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The hammers' wrecks (strike/colossi.rs's `hm_*`): what is left of each giant's hammer where it struck once it has burst, as real
 * blocks on the ground the crater's stages left: the stump of its head buried across the blow, the stub of its shaft leaning back
 * towards the giant, and 11-15 broken lumps lying round.
 */
final class ClWreck {
	private ClWreck() {}

	/** When the statues go in (colossi.rs's STATUE_AT), and so the wrecks after them. */
	static final float STATUE_AT = 24.45f;
	static final float HM_AT = STATUE_AT + 0.5f;
	static final float HM_STEP = 0.25f;
	static final double HM_FAR = 46.0;
	static final String[] HM_HEAD = {"minecraft:polished_deepslate", "minecraft:deepslate_tiles", "minecraft:deepslate_bricks", "minecraft:polished_deepslate",
		"minecraft:chiseled_deepslate"};
	static final String[] HM_SHAFT = {"minecraft:tuff_bricks", "minecraft:polished_tuff", "minecraft:deepslate_bricks", "minecraft:stone_bricks"};
	static final String[] HM_VEIN = {"minecraft:dark_prismarine", "minecraft:prismarine", "minecraft:dark_prismarine"};

	/** One fragment of a hammer (colossi.rs's `HmPiece`). */
	record HmPiece(double dx, double dz, double a, double b, double h, double yaw, int bury, float land, boolean head) {}

	static List<HmPiece> hmPieces(int seed, int g) {
		int n = 11 + (int) (unit(seed ^ 0x4A11, g, 0, 0) * 5.0f);
		List<HmPiece> out = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			double[] u = new double[10];
			for (int k = 1; k <= 9; k++) {
				u[k] = unit(seed ^ 0x4A11, g, i + 1, k);
			}
			double dist = 9.0 + (HM_FAR - 9.0) * Math.pow(u[1], 0.85);
			double ang = u[2] * 2.0 * Math.PI;
			double a = (2.0 + 7.5 * Math.pow(u[3], 1.5)) * (1.1 - 0.5 * dist / HM_FAR);
			double b = a * (0.45 + 0.4 * u[4]);
			double h = Math.min(1.5 + a * (0.4 + 0.5 * u[5]), 9.0);
			out.add(new HmPiece(dist * Math.cos(ang), dist * Math.sin(ang), a, b, h, u[6] * Math.PI, (int) (u[7] * 0.55 * h),
					HM_AT + HM_STEP * (float) g + 0.25f + (float) (0.022 * dist + 0.3 * u[8]), u[9] < 0.6));
		}
		return out;
	}

	/** The ground under a column for a wreck: as the crater's stages left it, or the crater's own depth there. */
	static int hmFloor(ClCrater cr, int x, int z) {
		int i = cr.floorAt(x, z);
		if (i >= 0) {
			short y = cr.floors[i];
			if (y != Short.MIN_VALUE) {
				return cr.refY + y;
			}
		}
		ClCrater.CrAt a = cr.at(x, z);
		return a.rc < a.rw ? cr.refY - Math.max((int) RustMath.round(a.d), 1) - a.fd : cr.refY;
	}

	/** Giant g's wreck, in four stages (`part`): the stump a half at a time, the shaft's stub, the fragments (colossi.rs's `hm_wreck`). */
	static void hmWreck(Plan q, ClCrater cr, int g, float tb, int part, Blocks stump) {
		if (part < 3) {
			ClUtil.later(q, tb - 0.45f + 0.05f * (float) (part + 1), p -> hmWreck(p, cr, g, tb, part + 1, stump));
		}
		Statue st = ClData.statues().get(g);
		ClHeave hv = cr.heaves[g];
		Rig rig = Rig.read(st.design);
		double sc = hv.sc;
		double hsr = hv.hsr;
		int sx = cr.slams[g][0], sz = cr.slams[g][1];
		int us = cr.seed ^ 0x57A9;
		double ax = hv.ax[0], az = hv.ax[1];
		double an = Math.max(Math.hypot(ax, az), 1e-6);
		ax /= an;
		az /= an;
		double ox = sx - cr.bx, oz = sz - cr.bz;
		double on = Math.max(Math.hypot(ox, oz), 1.0);
		double rx = ox / on, rz = oz / on;
		double len = rig.hammerExt()[0] * hsr * sc;
		double thick = rig.hammerExt()[2] * hsr * sc;
		double keep = 0.55 + 0.25 * (double) unit(us, g, 1, 0);
		double side = unit(us, g, 2, 0) < 0.5f ? -1.0 : 1.0;
		double rise = 6.0 + 8.0 * (double) unit(us, g, 3, 0);
		double roll = 0.22 * ((double) unit(us, g, 4, 0) - 0.5), tilt = 0.14 * ((double) unit(us, g, 5, 0) - 0.5);
		int[] ring = new int[8];
		for (int k = 0; k < 8; k++) {
			double a = (double) k * 2.0 * Math.PI / 8.0;
			ring[k] = hmFloor(cr, sx + (int) RustMath.round(16.0 * Math.cos(a)), sz + (int) RustMath.round(16.0 * Math.sin(a)));
		}
		Arrays.sort(ring);
		int gy = ring[5];
		double pLo = -len * 0.5;
		double pHi = -len * 0.5 + len * keep;
		double pc = 0.5 * (pLo + pHi) * side;
		double hx = sx + 0.5 + ax * pc, hz = sz + 0.5 + az * pc;
		double rmax = Math.hypot(len * keep * 0.5, thick * 0.5) + 2.0;
		int z0 = (int) Math.floor(hz - rmax), z1 = (int) Math.ceil(hz + rmax);
		int zm = (z0 + z1) / 2;
		int ra, rb;
		if (part == 0) {
			ra = z0;
			rb = zm;
		} else if (part == 1) {
			ra = zm + 1;
			rb = z1;
		} else {
			ra = 1;
			rb = 0;
		}
		for (int z = ra; z <= rb; z++) {
			for (int x = (int) Math.floor(hx - rmax); x <= (int) Math.ceil(hx + rmax); x++) {
				Meter.spend(600);
				double px = x + 0.5 - hx, pz = z + 0.5 - hz;
				double p = px * ax + pz * az;
				double qq = pz * ax - px * az;
				double half = len * keep * 0.5;
				if (Math.abs(p) > half + 0.5 || Math.abs(qq) > thick * 0.5) {
					continue;
				}
				Meter.spend(6_000);
				double jag = 3.0 * (double) n2(cr.seed ^ 0x57, (float) qq * 0.4f, (float) g * 7.0f) + (double) hash(x, z, 91);
				double broke = p * side > 0.0 ? half - jag : half - 0.6 * (double) hash(x, z, 92);
				double chip = (Math.max(Math.abs(p) - half + 4.0, 0.0) + Math.max(Math.abs(qq) - thick * 0.5 + 4.0, 0.0)) * 0.6;
				if (Math.abs(p) > broke || Math.abs(qq) > thick * 0.5 - Math.min(chip, 3.0) * (double) hash(x, z, 93)) {
					continue;
				}
				if (!cr.clearBox(x, z)) {
					continue;
				}
				int fl = hmFloor(cr, x, z);
				double ty = (double) gy + rise + roll * qq + tilt * p + 1.2 * (double) n2(cr.seed ^ 0x58, (float) x * 0.3f, (float) z * 0.3f) - chip;
				double tob = broke - Math.abs(p);
				if (p * side > 0.0 && tob < 6.0) {
					ty -= (6.0 - tob) * 0.8;
				}
				int ity = Math.min((int) RustMath.round(ty), fl + (int) rise + 10);
				if (ity <= fl) {
					continue;
				}
				String body = pick(HM_HEAD, n2(cr.seed ^ 0x59, (float) x * 0.15f + (float) ity * 0.1f, (float) z * 0.15f));
				ClUtil.run(stump, x, z, fl - 4, ity - 1, body);
				boolean crack = Math.abs((double) n2(cr.seed ^ 0x5A, (float) p * 0.12f, (float) qq * 0.5f) - 0.5) < 0.035;
				String top = (p * side > 0.0 && tob < 2.5) || crack ? (hash(x, z, 94) < 0.35f ? CR_GLOW : pick(HM_VEIN, hash(x, z, 95))) : body;
				ClUtil.run(stump, x, z, ity, ity, top);
			}
		}
		double lean = 0.45 + 0.4 * (double) unit(us, g, 6, 0);
		double dxz = Math.sin(lean), dy = Math.cos(lean);
		double dxs = rx * dxz / dy, dzs = rz * dxz / dy;
		double rs = Math.max(rig.hammerExt()[2] * 0.14 * hsr * sc, 3.5);
		double ls = 18.0 + 26.0 * (double) unit(us, g, 7, 0);
		double y0 = (double) gy + rise + roll * 0.0 + tilt * (0.0 - pc * side) - 4.0;
		double bx0 = sx + 0.5, bz0 = sz + 0.5;
		double ex = -rz, ez = rx;
		double btilt = 0.5 * ((double) unit(us, g, 8, 0) - 0.5);
		double ext = part == 2 ? ls * dxz + rs + 2.0 : -1.0;
		for (int z = (int) Math.floor(bz0 - ext); z <= (int) Math.ceil(bz0 + ext); z++) {
			for (int x = (int) Math.floor(bx0 - ext); x <= (int) Math.ceil(bx0 + ext); x++) {
				Meter.spend(800);
				if (!cr.clearBox(x, z)) {
					continue;
				}
				double wx = x + 0.5 - bx0, wz = z + 0.5 - bz0;
				double aa = dxs * dxs + dzs * dzs, bb = -2.0 * (wx * dxs + wz * dzs), cc = wx * wx + wz * wz - rs * rs;
				double disc = bb * bb - 4.0 * aa * cc;
				if (disc < 0.0) {
					continue;
				}
				double s1, s2;
				if (aa < 1e-9) {
					if (cc > 0.0) {
						continue;
					}
					s1 = -1e9;
					s2 = 1e9;
				} else {
					s1 = (-bb - Math.sqrt(disc)) / (2.0 * aa);
					s2 = (-bb + Math.sqrt(disc)) / (2.0 * aa);
				}
				double lat = wx * ex + wz * ez;
				double sTop = ls * dy + btilt * lat + 1.5 * (double) hash(x, z, 96) - 1.0;
				double lo = Math.max(s1, 0.0), hi = Math.min(s2, sTop);
				if (hi < lo) {
					continue;
				}
				Meter.spend(6_000);
				int fl = hmFloor(cr, x, z);
				double slant = Math.sqrt(dxs * dxs + dzs * dzs);
				int ya = (int) Math.floor(y0 + lo - slant - 1.0), yb = (int) RustMath.round(y0 + hi);
				if (lo <= 0.5) {
					ya = Math.min(ya, fl - 2);
				}
				if (yb < ya) {
					continue;
				}
				String body = pick(HM_SHAFT, n2(cr.seed ^ 0x5B, (float) x * 0.2f, (float) z * 0.2f + (float) ya * 0.05f));
				ClUtil.run(stump, x, z, ya, yb, body);
				if (hi >= sTop - 0.5 && s2 > sTop) {
					ClUtil.run(stump, x, z, yb, yb, hash(x, z, 97) < 0.4f ? CR_GLOW : pick(HM_VEIN, hash(x, z, 98)));
				}
			}
		}
		if (part == 2 && !stump.runs.isEmpty()) {
			Meter.spend(600L * stump.runs.size() + 200_000L);
			Blocks b = ClUtil.clearBlocks();
			b.palette.addAll(stump.palette);
			b.filters.addAll(stump.filters);
			b.runs.addAll(stump.runs);
			stump.palette.clear();
			stump.filters.clear();
			stump.runs.clear();
			stump.clearOfPlayer = false;
			q.act(tb + 0.05f, new Plan.Edit(b));
		}
		if (part != 3) {
			return;
		}
		List<HmPiece> pieces = hmPieces(cr.seed, g);
		float mid = HM_AT + HM_STEP * (float) g + 0.7f;
		Blocks[] waves = {ClUtil.clearBlocks(), ClUtil.clearBlocks()};
		float[] tWave = {0.0f, 0.0f};
		for (int n = 0; n < pieces.size(); n++) {
			HmPiece pc2 = pieces.get(n);
			int w = pc2.land() > mid ? 1 : 0;
			tWave[w] = Math.max(tWave[w], pc2.land());
			double cx = sx + 0.5 + pc2.dx(), cz = sz + 0.5 + pc2.dz();
			double s = Math.sin(pc2.yaw()), c = Math.cos(pc2.yaw());
			double rr = Math.max(pc2.a(), pc2.b()) + 1.0;
			int gc = hmFloor(cr, (int) Math.floor(cx), (int) Math.floor(cz));
			for (int z = (int) Math.floor(cz - rr); z <= (int) Math.ceil(cz + rr); z++) {
				for (int x = (int) Math.floor(cx - rr); x <= (int) Math.ceil(cx + rr); x++) {
					double px = x + 0.5 - cx, pz = z + 0.5 - cz;
					double pa = (px * c + pz * s) / pc2.a(), pb = (pz * c - px * s) / pc2.b();
					Meter.spend(4_000);
					double d = Math.max(Math.max(Math.abs(pa), Math.abs(pb)), (Math.abs(pa) + Math.abs(pb)) * 0.72) + 0.22 * (double) hash(x, z, 101 + n);
					if (d >= 1.0 || !cr.clearBox(x, z)) {
						continue;
					}
					int fl = hmFloor(cr, x, z);
					int ty = (int) RustMath.round((double) Math.max(gc, fl) + pc2.h() * (1.0 - 0.35 * pa * pa) - (double) pc2.bury() + 0.6 * (double) hash(x, z, 102));
					if (ty <= fl) {
						continue;
					}
					String body = pc2.head() ? pick(HM_HEAD, hash(n, g, 103)) : pick(HM_SHAFT, hash(n, g, 104));
					ClUtil.run(waves[w], x, z, fl - 1, ty - 1, body);
					String top = pa > 0.65 && hash(x, z, 105) < 0.55f ? (hash(x, z, 106) < 0.3f ? CR_GLOW : pick(HM_VEIN, hash(x, z, 107))) : body;
					ClUtil.run(waves[w], x, z, ty, ty, top);
				}
			}
		}
		Meter.spend(1_500L * (waves[0].runs.size() + waves[1].runs.size()) + 300_000L);
		for (int w = 0; w < 2; w++) {
			if (!waves[w].runs.isEmpty()) {
				q.act(Math.max(tWave[w], tb + 0.1f), new Plan.Edit(waves[w]));
			}
		}
	}
}
