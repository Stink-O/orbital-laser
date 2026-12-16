package dev.orbital.colossi;

import static dev.orbital.colossi.ClGeo.CL_HIT;
import static dev.orbital.colossi.ClGeo.CRATER_D;
import static dev.orbital.colossi.ClGeo.CRATER_R;
import static dev.orbital.colossi.ClGeo.TREE_R;
import static dev.orbital.colossi.ClUtil.hash;
import static dev.orbital.colossi.ClUtil.n2;
import static dev.orbital.colossi.ClUtil.put;
import static dev.orbital.colossi.ClUtil.run;
import static dev.orbital.colossi.ClUtil.ss;
import static dev.orbital.colossi.ClUtil.unit;
import static dev.orbital.colossi.ClUtil.vs;
import static dev.orbital.colossi.ClUtil.wrap;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.colossi.ClData.Statue;
import dev.orbital.colossi.ClUtil.Meter;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import dev.orbital.util.RustMath;
import dev.orbital.Tidy;

/**
 * The blast's land (strike/colossi.rs's `Crater`, `cr_*` and `bd_*`): the crater ~317 across and ~62 deep, its terraces, lobes,
 * fissures and rim, and the blast field past it out to BD_R (trees felled, snapped and thinned, the ground scorched in tongues,
 * boulders and rubble strewn in rays), read and dug a chunk an edit from the middle out.
 */
final class ClCrater {
	static final double CR_READ = CRATER_R + 70.0;
	static final double CR_RIM = 6.0 * ClGeo.CL_K;
	static final double CR_RIM_H = 11.0;
	static final double CR_STEP = 6.0;
	static final float CR_SLAB = 22.0f;
	static final int CR_BELOW = 34;
	static final float CR_SETUP = 12.0f;
	static final float CR_GAP = 0.1f;
	static final float CR_ASK = 18.2f;
	static final double CR_FRONT = 140.0;
	static final float CR_LAG = 0.15f;
	static final int CR_PART = 6;
	static final long CR_STAGE = 9_000_000L;
	static final long CR_COL_READ = 4_000;
	static final long CR_COL_FAR = 2_000;
	static final double CR_INNER = CRATER_R * 0.93 - 2.0;
	static final String CR_AIR = "minecraft:air";
	static final double CR_LOBE = 0.16;
	static final double CR_LOBE_W = 0.17;
	static final double BD_R = 384.0;
	static final double BD_FELL = 82.0;
	static final double BD_SNAP = 150.0;
	static final double BD_WAVE = 110.0;
	static final long BD_STAGE = 11_000_000L;
	static final long BD_COL = 350;
	static final long BD_COL_FAR = 8_000;
	static final float BD_SETUP = 8.0f;
	static final float BD_GAP = 0.1f;
	static final int BD_RAYS = 21;
	static final int BD_AHEAD = 4;
	static final int CR_AHEAD = 3;
	static final int CR_BINS = 1024;
	static final int CR_TAB = 2048;
	static final int HM_R = 64;
	static final int HM_W = 2 * HM_R + 1;
	static final double TAU = 2.0 * Math.PI;

	/** When the blast's edit of land `r` blocks from the middle goes in. */
	static float crWhen(double r) {
		double near = RustMath.clamp(r, 0.0, CR_READ);
		return CL_HIT + CR_LAG + (float) (near / CR_FRONT) + (float) (Math.max(r - near, 0.0) / BD_WAVE);
	}

	final int bx, bz, refY, seed;
	/** Each fissure: its direction (ux, uz), from, to, how wide. */
	final List<double[]> fis = new ArrayList<>();
	final double[] main = new double[5], lobe = new double[5];
	/** The ejecta's rays: bearing, half width, how far out. */
	final double[][] rays = new double[BD_RAYS][];
	final int[][] boxes = new int[5][];
	final ClHeave[] heaves = new ClHeave[5];
	final int[][] slams = new int[5][];
	final short[] floors = new short[5 * HM_W * HM_W];
	final float[] hgrid = new float[25];
	/** The boulders that may reach the chunk being worked out: ox, oz, r, s, c, sq, and their rocks. */
	List<double[]> rocks = new ArrayList<>();
	List<String> rockKinds = new ArrayList<>();
	boolean free;
	final float[][] tab = new float[CR_TAB][];
	final float[][][] fisTab;
	final byte[][] fisBin = new byte[CR_BINS][];
	final byte[] rayBin = new byte[CR_BINS];
	final byte[] fisAll;

	ClCrater(int tbx, int tby, int tbz) {
		bx = tbx;
		bz = tbz;
		refY = tby;
		seed = (tbx * 0x9E37_79B9) ^ (tbz * 0x85EB_CA6B) ^ 0xC4A7_0001;
		List<Statue> sts = ClData.statues();
		for (int g = 0; g < 5; g++) {
			Statue st = sts.get(g);
			double[] p = ClGeo.slamPoint(tbx, tbz, g, st);
			main[g] = Math.atan2(p[1], p[0]);
			lobe[g] = CR_LOBE * (0.6 + 0.4 * (double) hash(g, 61, seed));
			int[] o = ClGeo.corner(tbx, tbz, g, st);
			int ox = o[0] + st.pshift[0], oz = o[1] + st.pshift[2];
			boxes[g] = new int[] {ox, oz, ox + st.pgrid[0] - 1, oz + st.pgrid[2] - 1};
			slams[g] = ClGeo.slamColumn(tbx, tbz, g, st);
		}
		for (int k = 0; k < 5; k++) {
			double a = main[k];
			fis.add(new double[] {Math.cos(a), Math.sin(a), 8.0, CRATER_R + 100.0, 1.0});
			if (hash(k, 3, seed) < 0.8f) {
				double b = a + TAU / 10.0 + ((double) hash(k, 4, seed) - 0.5) * 0.35;
				fis.add(new double[] {Math.cos(b), Math.sin(b), 0.3 * CRATER_R, CRATER_R + 125.0, 0.6});
			}
			double c = a - TAU / 10.0 + ((double) hash(k, 8, seed) - 0.5) * 0.4;
			fis.add(new double[] {Math.cos(c), Math.sin(c), CRATER_R * 0.85, CRATER_R + 95.0 + 40.0 * (double) hash(k, 9, seed), 0.45});
		}
		for (int k = 0; k < BD_RAYS; k++) {
			double u1 = unit(seed ^ 0x5A75, k, 1, 0), u2 = unit(seed ^ 0x5A75, k, 2, 0), u3 = unit(seed ^ 0x5A75, k, 3, 0);
			rays[k] = new double[] {(k + 0.5 + 0.7 * (u1 - 0.5)) / BD_RAYS * TAU, 5.0 + 11.0 * u2, CRATER_R + 110.0 + 150.0 * Math.pow(u3, 0.7)};
		}
		for (int g = 0; g < 5; g++) {
			heaves[g] = new ClHeave(tbx, tbz, g);
		}
		for (int i = 0; i < CR_TAB; i++) {
			double ang = (double) i / CR_TAB * TAU;
			float c = (float) Math.cos(ang), s = (float) Math.sin(ang);
			double l = 0.0;
			for (int k = 0; k < 5; k++) {
				double da = wrap(ang - main[k]) / CR_LOBE_W;
				double db = (wrap(ang - main[k]) - 0.28 * (k % 2 == 0 ? 1.0 : -1.0)) / (0.6 * CR_LOBE_W);
				l += lobe[k] * (Math.exp(-da * da) + 0.45 * Math.exp(-db * db));
			}
			float t1 = n2(seed ^ 81, 4.0f + 3.0f * c, 4.0f + 3.0f * s);
			float t2 = n2(seed ^ 82, 11.0f + 9.0f * c, 11.0f + 9.0f * s);
			float wob = n2(seed, 2.5f + 2.5f * c, 2.5f + 2.5f * s) + 0.5f * n2(seed ^ 7, 7.0f + 6.0f * c, 7.0f + 6.0f * s) - 0.75f;
			tab[i] = new float[] {(float) l, n2(seed ^ 71, 3.0f + 2.2f * c, 3.0f + 2.2f * s), n2(seed ^ 72, 9.0f + 5.5f * c, 9.0f + 5.5f * s),
				55.0f + 190.0f * t1 * t1 + 110.0f * t2 * t2 * t2, wob};
		}
		int nr = (int) BD_R;
		fisTab = new float[fis.size()][][];
		for (int k = 0; k < fis.size(); k++) {
			int ks = seed ^ (31 + k);
			fisTab[k] = new float[nr + 1][];
			for (int r = 0; r <= nr; r++) {
				float rc = (float) r + 0.5f;
				fisTab[k][r] = new float[] {9.0f * (n2(ks, rc * 0.035f, 3.0f) - 0.5f) + 3.0f * (n2(ks, rc * 0.13f, 9.0f) - 0.5f), n2(ks ^ 5, rc * 0.05f, 1.0f)};
			}
		}
		double[] fang = new double[fis.size()];
		for (int k = 0; k < fis.size(); k++) {
			fang[k] = Math.atan2(fis.get(k)[1], fis.get(k)[0]);
		}
		for (int i = 0; i < CR_BINS; i++) {
			double ang = (i + 0.5) / CR_BINS * TAU;
			List<Integer> l = new ArrayList<>();
			for (int k = 0; k < fis.size(); k++) {
				if (Math.abs(wrap(ang - fang[k])) < 0.45 + Math.PI / CR_BINS) {
					l.add(k);
				}
			}
			fisBin[i] = new byte[l.size()];
			for (int j = 0; j < l.size(); j++) {
				fisBin[i][j] = (byte) (int) l.get(j);
			}
			int best = 0;
			double bd = Double.MAX_VALUE;
			for (int a = 0; a < BD_RAYS; a++) {
				double d = Math.abs(wrap(ang - rays[a][0]));
				if (d < bd) {
					bd = d;
					best = a;
				}
			}
			rayBin[i] = (byte) best;
		}
		fisAll = new byte[fis.size()];
		for (int k = 0; k < fis.size(); k++) {
			fisAll[k] = (byte) k;
		}
		java.util.Arrays.fill(floors, Short.MIN_VALUE);
		java.util.Arrays.fill(hgrid, Float.MAX_VALUE);
		Meter.spend(1_000_000L + 4_000L * CR_TAB + 1_000L * 400 * fis.size() + 3_000L * CR_BINS);
	}

	float[] tab(double ang) {
		double u = ang / TAU * CR_TAB;
		return tab[Math.min(ClUtil.usize(u), CR_TAB - 1)];
	}

	/** What the crater is at a column (colossi.rs's `CrAt`). */
	static final class CrAt {
		double rc, rw, d, fc, step, ang;
		int fd;
		boolean lip;
		float[] tb;
	}

	private static final float[] ZERO5 = new float[5];

	CrAt at(int x, int z) {
		double dx = x - bx, dz = z - bz;
		double rc = Math.sqrt(dx * dx + dz * dz);
		CrAt a = new CrAt();
		a.rc = rc;
		if (rc > BD_R) {
			a.rw = CRATER_R;
			a.tb = ZERO5;
			return a;
		}
		double ang = Math.atan2(dz, dx);
		ang = ang < 0.0 ? ang + TAU : ang;
		float[] tb = tab(ang);
		double rw = CRATER_R * (1.0 + 0.09 * (double) tb[4] + (double) tb[0]);
		float fx = x, fz = z;
		double u = rc / rw;
		double d = 0.0, step = 0.0;
		if (u < 1.0) {
			double v = 1.0 - u * u;
			double base = CRATER_D * Math.sqrt(v) * Math.sqrt(Math.sqrt(v));
			float na = n2(seed ^ 41, fx * 0.04f, fz * 0.04f) - 0.5f;
			float wx = fx + 10.0f * na, wz = fz - 10.0f * na;
			int px = (int) Math.floor(wx / CR_SLAB), pz = (int) Math.floor(wz / CR_SLAB);
			double sh = CR_STEP * (double) (0.65f + 0.8f * hash(px, pz, seed ^ 43));
			double off = hash(px, pz, seed ^ 44);
			double st = base / sh + off + 0.6 * (double) na;
			double fl = Math.floor(st);
			step = st - fl;
			d = sh * (fl - off + (double) ss(0.62f, 1.0f, (float) step)) + 1.2 * (double) (hash(x >> 1, z >> 1, seed ^ 45) - 0.5f);
			if (rc < 16.0) {
				d += 8.0 * (1.0 - rc / 16.0);
			}
			d = Math.max(d, 1.0);
		}
		int fd = 0;
		double fc = 0.0;
		boolean lip = false;
		double out = ss(0.0f, 110.0f, (float) (rc - rw));
		int bin = Math.min(ClUtil.usize(ang / TAU * CR_BINS), CR_BINS - 1);
		byte[] near = rc < 60.0 ? fisAll : fisBin[bin];
		for (byte kb : near) {
			int k = kb;
			double[] f = fis.get(k);
			double ux = f[0], uz = f[1], r0 = f[2], r1 = f[3], wk = f[4];
			if (rc < r0 || rc > r1) {
				continue;
			}
			double along = dx * ux + dz * uz;
			double side = dz * ux - dx * uz;
			if (along <= 0.0 || Math.abs(side) > 24.0) {
				continue;
			}
			float[] ft = fisTab[k][Math.min(ClUtil.usize(rc), (int) BD_R)];
			double offs = ft[0];
			double lat = Math.abs(side - offs);
			double taper = ss((float) r0, (float) r0 + 16.0f, (float) rc) * (1.0f - ss((float) r1 - 40.0f, (float) r1, (float) rc));
			double w = wk * (3.4 + 4.2 * (double) ft[1]) * (0.35 + 0.65 * taper) * (1.0 - 0.6 * out);
			if (taper <= 0.0) {
				continue;
			}
			if (lat < w) {
				double cc = 1.0 - lat / w;
				if (cc > fc) {
					fc = cc;
					fd = (int) RustMath.round((4.0 + 16.0 * Math.sqrt(cc) * taper * wk) * (1.0 - 0.55 * out));
				}
			} else if (lat < w + 1.5 + 1.5 * (double) hash(x, z, 29)) {
				lip = true;
			}
		}
		Meter.spend(250);
		a.rw = rw;
		a.d = d;
		a.fd = fd;
		a.fc = fc;
		a.lip = lip;
		a.step = step;
		a.ang = ang;
		a.tb = tb;
		return a;
	}

	boolean clearBox(int x, int z) {
		for (int[] b : boxes) {
			if (x >= b[0] - 3 && x <= b[2] + 3 && z >= b[1] - 3 && z <= b[3] + 3) {
				return false;
			}
		}
		return true;
	}

	boolean chunkFree(int cx, int cz) {
		int x0 = cx * 16, z0 = cz * 16;
		Meter.spend(5 * 6_000);
		for (int[] b : boxes) {
			if (x0 + 15 >= b[0] - 3 && x0 <= b[2] + 3 && z0 + 15 >= b[1] - 3 && z0 <= b[3] + 3) {
				return false;
			}
		}
		for (ClHeave hv : heaves) {
			float[] s = hv.shape(x0 + 8, z0 + 8);
			if (!(Math.min(Math.min(s[2] - 17.0f, s[3] - 0.8f), s[4] - 1.5f) * hv.sc > 6.0f + 13.5f + 2.0f * 0.7f * hv.sc + 12.0f)) {
				return false;
			}
		}
		return true;
	}

	boolean clear(int x, int z) {
		if (free) {
			return true;
		}
		for (int[] b : boxes) {
			if (x >= b[0] - 3 && x <= b[2] + 3 && z >= b[1] - 3 && z <= b[3] + 3) {
				return false;
			}
		}
		float u = (float) (x & 15) / 4.0f, v = (float) (z & 15) / 4.0f;
		int i = Math.min((int) u, 3), k = Math.min((int) v, 3);
		float fu = u - (float) i, fv = v - (float) k;
		float e = (hgrid[k * 5 + i] * (1.0f - fu) + hgrid[k * 5 + i + 1] * fu) * (1.0f - fv) + (hgrid[(k + 1) * 5 + i] * (1.0f - fu) + hgrid[(k + 1) * 5 + i + 1] * fu) * fv;
		return e >= 6.0f + 4.0f;
	}

	void heaveGrid(int cx, int cz) {
		float[] g = new float[25];
		java.util.Arrays.fill(g, Float.MAX_VALUE);
		for (int n = 0; n < 25; n++) {
			int x = cx * 16 + 4 * (n % 5), z = cz * 16 + 4 * (n / 5);
			for (ClHeave hv : heaves) {
				float px = (float) (x - bx) - hv.o[0], pz = (float) (z - bz) - hv.o[1];
				if (px * px + pz * pz > 260.0f * 260.0f) {
					continue;
				}
				float[] s = hv.shape(x, z);
				g[n] = Math.min(g[n], hv.edge(x, z, s[2], s[3], s[4]));
			}
		}
		Meter.spend(25L * 5 * 6_000);
		System.arraycopy(g, 0, hgrid, 0, 25);
	}

	/** The field's bounds and strengths at a column: fell, snap, strip, scorch, ray (colossi.rs's `BdZone`). */
	double[] zone(int x, int z, CrAt a) {
		double rc = a.rc, e = a.rc - a.rw, ang = a.ang;
		float[] tb = a.tb;
		float fx = x, fz = z;
		double n1 = tb[1], n2b = tb[2];
		double nf = (double) n2(seed ^ 73, fx * 0.05f, fz * 0.05f) - 0.5;
		double rw = rc - e;
		double fell = BD_FELL * (0.7 + 0.6 * n1) + 24.0 * nf;
		double snap = BD_SNAP * (0.78 + 0.45 * n2b) + 34.0 * nf;
		double strip = BD_R - 12.0 - 40.0 * n1 - rw + 20.0 * nf;
		double tl = tb[3];
		double scorch = 1.0 - e / tl + 0.5 * nf;
		if (Math.abs(scorch) < 0.12) {
			scorch += 0.12 * ((double) n2(seed ^ 84, fx * 0.23f, fz * 0.23f) - 0.5);
		}
		int bin = Math.min(ClUtil.usize(ang / TAU * CR_BINS), CR_BINS - 1);
		double ray = 0.0;
		double[] r = rays[rayBin[bin]];
		double v = rc * Math.abs(wrap(ang - r[0])) / (r[1] * (0.7 + 0.6 * rc / BD_R));
		if (v < 1.6) {
			double m = 1.0 - v * v / 2.56;
			double end = rc > r[2] - 70.0 ? 1.0 - (double) ss((float) (r[2] - 70.0), (float) r[2], (float) rc) : 1.0;
			ray = m * m * end;
		}
		Meter.spend(300);
		return new double[] {fell, snap, strip, scorch, ray};
	}

	boolean nearSlam(int x, int z) {
		return floorAt(x, z) >= 0;
	}

	int floorAt(int x, int z) {
		for (int g = 0; g < 5; g++) {
			int i = x - slams[g][0] + HM_R, k = z - slams[g][1] + HM_R;
			if (i >= 0 && i < HM_W && k >= 0 && k < HM_W) {
				return (g * HM_W + k) * HM_W + i;
			}
		}
		return -1;
	}

	// ---- what the blocks read are ----

	/** What a read's blocks are (colossi.rs's `CrPal`): kind, tree, and the stone a ground block stands for. */
	record CrPal(int[] kind, int[] wood, String[] own) {}

	static final CrPal EMPTY_PAL = new CrPal(new int[0], new int[0], new String[0]);

	static final String[] BD_OWN = {"minecraft:stone", "minecraft:andesite", "minecraft:diorite", "minecraft:granite", "minecraft:tuff", "minecraft:calcite",
		"minecraft:deepslate", "minecraft:gravel", "minecraft:sandstone", "minecraft:terracotta", "minecraft:red_sandstone"};
	static final String[] BD_WOODS = {"oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak"};
	static final String[] BD_LOG_X = new String[9], BD_LOG_Z = new String[9], BD_LEAVES = new String[9];

	static {
		for (int i = 0; i < 9; i++) {
			BD_LOG_X[i] = "minecraft:" + BD_WOODS[i] + "_log[axis=x]";
			BD_LOG_Z[i] = "minecraft:" + BD_WOODS[i] + "_log[axis=z]";
			BD_LEAVES[i] = "minecraft:" + BD_WOODS[i] + "_leaves[persistent=true]";
		}
	}

	static CrPal crKinds(List<String> palette) {
		int n = palette.size();
		int[] kind = new int[n], wood = new int[n];
		String[] own = new String[n];
		for (int i = 0; i < n; i++) {
			String name = palette.get(i);
			String nn = ClLand.bare(name);
			int k;
			if (nn.equals("grass_block")) {
				k = 6;
			} else if (nn.endsWith("_log") || nn.endsWith("_wood") || nn.endsWith("_stem") || nn.endsWith("_hyphae")) {
				k = 7;
			} else if (nn.equals("snow")) {
				k = 8;
			} else {
				k = ClLand.hvKind(name);
				if (k == 4) {
					switch (nn) {
						case "dirt", "coarse_dirt", "podzol", "mycelium", "rooted_dirt", "mud", "moss_block", "pale_moss_block", "snow_block", "farmland", "dirt_path" -> k = 9;
						default -> {}
					}
				}
			}
			boolean tree = nn.endsWith("_log") || nn.endsWith("_leaves") || nn.endsWith("_wood");
			int w = 255;
			if (tree) {
				for (int j = 0; j < BD_WOODS.length; j++) {
					String wd = BD_WOODS[j];
					if (nn.startsWith(wd) && nn.substring(wd.length()).startsWith("_")) {
						w = j;
						break;
					}
				}
			}
			String o = switch (nn) {
				case "stone", "andesite", "diorite", "granite", "tuff", "calcite", "deepslate", "gravel", "sandstone", "terracotta", "red_sandstone" -> {
					String f = "minecraft:stone";
					for (String b : BD_OWN) {
						if (b.equals("minecraft:" + nn)) {
							f = b;
							break;
						}
					}
					yield f;
				}
				case "sand" -> "minecraft:sandstone";
				case "red_sand" -> "minecraft:red_sandstone";
				default -> nn.endsWith("terracotta") ? "minecraft:terracotta" : null;
			};
			kind[i] = k;
			wood[i] = w;
			own[i] = o;
		}
		return new CrPal(kind, wood, own);
	}

	static String pick(String[] list, float h) {
		return list[Math.min(ClUtil.usize(h * (float) list.length), list.length - 1)];
	}

	static final String[] CR_DEEP = {"minecraft:deepslate", "minecraft:deepslate", "minecraft:deepslate", "minecraft:cobbled_deepslate",
		"minecraft:cobbled_deepslate", "minecraft:blackstone", "minecraft:basalt", "minecraft:tuff"};
	static final String[] CR_MID = {"minecraft:tuff", "minecraft:tuff", "minecraft:deepslate", "minecraft:cobbled_deepslate", "minecraft:stone", "minecraft:basalt",
		"minecraft:andesite"};
	static final String[] CR_HIGH = {"minecraft:stone", "minecraft:cobblestone", "minecraft:tuff", "minecraft:stone", "minecraft:gravel", "minecraft:coarse_dirt",
		"minecraft:andesite"};
	static final String[] CR_RUBBLE = {"minecraft:coarse_dirt", "minecraft:gravel", "minecraft:tuff", "minecraft:cobblestone", "minecraft:cobbled_deepslate",
		"minecraft:stone", "minecraft:dirt"};
	static final String[] CR_HEAP = {"minecraft:dirt", "minecraft:stone", "minecraft:cobblestone", "minecraft:tuff", "minecraft:dirt"};
	static final String CR_GLOW = "minecraft:verdant_froglight";
	static final String CR_VEIN = "minecraft:dark_prismarine";
	static final String[] CR_LIP = {"minecraft:blackstone", "minecraft:basalt", "minecraft:blackstone", "minecraft:cobbled_deepslate", "minecraft:polished_blackstone"};
	static final String[] CR_BURNT = {"minecraft:blackstone", "minecraft:basalt", "minecraft:smooth_basalt", "minecraft:cobbled_deepslate", "minecraft:blackstone",
		"minecraft:deepslate"};
	static final String[] CR_EJECTA = {"minecraft:coarse_dirt", "minecraft:dirt", "minecraft:rooted_dirt", "minecraft:coarse_dirt", "minecraft:gravel",
		"minecraft:cobblestone", "minecraft:tuff"};
	static final String[] BD_ROCK = {"minecraft:cobbled_deepslate", "minecraft:deepslate", "minecraft:tuff", "minecraft:blackstone", "minecraft:stone",
		"minecraft:cobblestone", "minecraft:andesite", "minecraft:stone"};
	static final String[] BD_CHAR = {"minecraft:blackstone", "minecraft:basalt", "minecraft:coal_block", "minecraft:smooth_basalt"};
	static final String[] BD_SCORCH = {"minecraft:coarse_dirt", "minecraft:podzol", "minecraft:coarse_dirt", "minecraft:gravel"};
	static final String[] BD_SINGE = {"minecraft:coarse_dirt", "minecraft:rooted_dirt", "minecraft:dirt"};
	static final double CR_SLOPE = 1.1;

	static String crFissureBed(double fc, float h2) {
		if (fc > 0.45 && h2 < 0.9f) {
			return CR_GLOW;
		} else if (fc > 0.2 && h2 < 0.75f) {
			return CR_VEIN;
		} else if (h2 < 0.35f) {
			return "minecraft:sculk";
		}
		return "minecraft:blackstone";
	}

	static String bdFissureBed(double fc, float h2) {
		if (fc > 0.7 && h2 < 0.35f) {
			return CR_GLOW;
		} else if (fc > 0.4 && h2 < 0.6f) {
			return "minecraft:sculk";
		} else if (fc > 0.2 && h2 < 0.5f) {
			return CR_VEIN;
		}
		return "minecraft:blackstone";
	}

	static String crStone(int seed, int x, int y, int z, float q, String own) {
		float fx = x, fy = y, fz = z;
		float m = n2(seed ^ 52, fx * 0.08f + fy * 0.23f, fz * 0.08f - fy * 0.07f);
		q = q + 0.2f * (m - 0.5f) + (hash(x, z, 52) < 0.12f ? 0.12f : 0.0f);
		m = ClUtil.fractF(m * 3.7f);
		if (q < 0.1f) {
			return own != null ? own : pick(CR_HIGH, m);
		} else if (q < 0.3f) {
			return pick(CR_HIGH, m);
		} else if (q < 0.58f) {
			return pick(CR_MID, m);
		}
		return pick(CR_DEEP, m);
	}

	/** What `crColumn` leaves at a column (colossi.rs's `CrOut`). */
	static final class CrOut {
		int top = Integer.MIN_VALUE;
		boolean hasTop;
		boolean open;
		int fell;
		int wood = 255, leaves = 255;
	}

	/** Column (x, z) of the blast's land into `b`: read (`a`, column `i`, or null) or by the heightmap (colossi.rs's `cr_column`). */
	CrOut crColumn(Blocks b, int x, int z, Columns.Answer a, int i, CrPal pal) {
		CrOut out = crColumnIn(b, x, z, a, i, pal);
		if (out.hasTop && nearSlam(x, z)) {
			int fi = floorAt(x, z);
			if (fi >= 0) {
				floors[fi] = (short) ClUtil.clampI(out.top - refY, -30_000, 30_000);
			}
		}
		return out;
	}

	private static void top(CrOut o, int y) {
		o.top = y;
		o.hasTop = true;
	}

	private CrOut crColumnIn(Blocks b, int x, int z, Columns.Answer ans, int ai, CrPal pal) {
		CrAt a = at(x, z);
		CrOut out = new CrOut();
		if (a.rc >= BD_R) {
			return out;
		}
		int[] kinds = pal.kind();
		double e = a.rc - a.rw;
		float h = hash(x, z, 5);
		float h2 = hash(x, z, 6);
		float fx = x, fz = z;
		int gi = -1;
		int per = ans == null ? 0 : ans.per();
		if (ans != null) {
			for (int j = per - 1; j >= 0; j--) {
				int k = kinds[ans.block(ai, j)];
				if (k == 4 || k == 6 || k == 9) {
					gi = j;
					break;
				}
			}
		}
		if (gi < 0) {
			if (a.rc < a.rw) {
				int d = Math.max((int) RustMath.round(a.d), 1) + a.fd;
				put(b, x, z, -d, 60, CR_AIR, null, true);
				put(b, x, z, -d - 1, -d - 1, pick(CR_DEEP, h), null, true);
				return out;
			}
			if (a.rc >= TREE_R) {
				return out;
			}
			double[] zn = zone(x, z, a);
			if (e < zn[0]) {
				put(b, x, z, -34, -1, CR_AIR, "#minecraft:logs", true);
			}
			if (e < zn[1]) {
				put(b, x, z, -34, 30, CR_AIR, "#minecraft:leaves", true);
				put(b, x, z, -34, 30, CR_AIR, "minecraft:snow", true);
			}
			if (zn[3] > 0.3 && e < zn[0] && clear(x, z)) {
				put(b, x, z, -1, -1, zn[3] > 0.55 ? pick(BD_CHAR, h) : pick(BD_SCORCH, h), "minecraft:grass_block", true);
			}
			return out;
		}
		int base = ans.surface(ai);
		int y0 = base - CR_BELOW;
		int g = y0 + gi;
		int top = base - 1;
		String own = null;
		for (int j = 0; j <= gi; j++) {
			String o = pal.own()[ans.block(ai, j)];
			if (o != null) {
				own = o;
				break;
			}
		}
		if (a.rc < a.rw) {
			int d = (int) RustMath.round(a.d);
			int floor = Math.min(refY - d, g - (int) Math.max((double) d * 0.25, 1.0)) - a.fd;
			int over = a.rc > a.rw - 10.0 ? 24 : 0;
			run(b, x, z, floor + 1, Math.max(top, g) + over, CR_AIR);
			float q = (float) ((double) (refY - floor) / CRATER_D);
			boolean pool = a.rc < 0.4 * CRATER_R && n2(seed ^ 5, fx * 0.12f, fz * 0.12f) > 0.84f;
			boolean riser = a.fd == 0 && a.step > 0.6;
			boolean burnt = n2(seed ^ 55, fx * 0.09f, fz * 0.09f) + (a.rc < 0.35 * CRATER_R ? 0.25f : 0.0f) > 0.55f;
			String face;
			if (a.fc > 0.0) {
				face = crFissureBed(a.fc, h2);
			} else if (a.lip) {
				face = pick(CR_LIP, h);
			} else if (pool && h2 < 0.7f) {
				face = CR_GLOW;
			} else if (burnt && (riser || h2 < 0.3f)) {
				face = pick(CR_BURNT, n2(seed ^ 56, fx * 0.2f, fz * 0.2f));
			} else {
				face = crStone(seed, x, floor, z, q, own);
			}
			run(b, x, z, floor, floor, face);
			if (a.fc > 0.0) {
				run(b, x, z, floor - 4, floor - 1, "minecraft:blackstone");
			} else if (riser) {
				int split = floor - 2 - (int) (h2 * 3.0f);
				String upper = burnt && h < 0.6f ? pick(CR_BURNT, hash(x, z, 58)) : face;
				run(b, x, z, split + 1, floor - 1, upper);
				run(b, x, z, floor - 7, split, crStone(seed, x, split - 2, z, q + 0.08f, own));
			} else {
				run(b, x, z, floor - 4, floor - 1, q > 0.4f ? "minecraft:deepslate" : "minecraft:tuff");
			}
			int topy = floor;
			if (a.fd == 0 && !a.lip && a.step < 0.2 && a.rc > 18.0) {
				float n = n2(seed ^ 53, fx * 0.13f, fz * 0.13f);
				if (n > 0.5f) {
					int hh = 1 + (int) ((n - 0.5f) * 6.0f * (1.0f - (float) a.step * 4.0f));
					run(b, x, z, floor + 1, floor + hh, pick(CR_RUBBLE, hash(x, z, 59)));
					topy = floor + hh;
				}
			}
			top(out, topy);
			return out;
		}
		boolean rimw = e < CR_RIM;
		double[] zn = zone(x, z, a);
		double zFell = zn[0], zSnap = zn[1], zStrip = zn[2], zScorch = zn[3], zRay = zn[4];
		boolean clear = clear(x, z);
		boolean wet = false, kept = false;
		for (int j = 0; j < per; j++) {
			int k = kinds[ans.block(ai, j)];
			if (k == 5) {
				kept = true;
			}
			if (j > gi && k == 1) {
				wet = true;
			}
		}
		int trunk = 0;
		while (gi + 1 + trunk < per && kinds[ans.block(ai, gi + 1 + trunk)] == 7) {
			trunk++;
		}
		int wood = trunk > 0 ? pal.wood()[ans.block(ai, gi + 1)] : 255;
		int leaves = 255;
		for (int j = gi + 1; j < per; j++) {
			int p = ans.block(ai, j);
			if (kinds[p] == 2) {
				leaves = pal.wood()[p];
				break;
			}
		}
		boolean knock = false;
		if (e < zSnap) {
			double v = Math.max(1.0 - (e - zFell) / Math.max(zSnap - zFell, 1.0), 0.0);
			knock = (double) unit(seed ^ 0x91, x, 1, z) < 0.5 * v * Math.sqrt(v);
		}
		boolean fell = rimw || e < zFell || knock;
		boolean snapped = !fell && e < zSnap;
		double pstrip = RustMath.clamp(1.0 - (e - zSnap) / Math.max(zStrip - zSnap, 1.0), 0.0, 1.0);
		boolean stripped = fell || snapped || (e < zStrip && (double) vs(seed ^ 0x93, fx * 0.16f, fz * 0.16f) < 0.2 + 0.7 * pstrip);
		int stump = fell && !rimw && trunk > 0 ? 1 + (h > 0.55f ? 1 : 0) : 0;
		int snapAt = 3 + (int) ((double) h * 6.0);
		int keepH = fell || snapped ? 0 : (int) Math.floor((double) (top - g) * (1.0 - Math.min(0.3 + 0.7 * pstrip, 1.0)));
		boolean standing = false;
		int[] lo = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};
		int[] hi = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
		for (int j = gi + 1; j < per; j++) {
			int y = y0 + j;
			int k = kinds[ans.block(ai, j)];
			int slot;
			boolean go;
			switch (k) {
				case 7 -> {
					slot = 0;
					go = fell ? y >= g + 1 + stump : snapped && y > g + snapAt;
				}
				case 2 -> {
					slot = 1;
					go = stripped && y >= g + 1 + keepH;
				}
				case 8 -> {
					slot = 2;
					go = y <= g + 1 ? fell || snapped || zScorch > 0.0 : stripped;
				}
				case 3 -> {
					slot = 3;
					go = fell && y <= g + 3;
				}
				default -> {
					continue;
				}
			}
			if (go) {
				lo[slot] = Math.min(lo[slot], y);
				hi[slot] = Math.max(hi[slot], y);
			} else if (k != 3 || !fell) {
				standing |= k != 8 || y > g + 1;
			}
		}
		String[] onlys = {"#minecraft:logs", "#minecraft:leaves", "minecraft:snow", Tidy.LOOSE};
		for (int slot = 0; slot < 4; slot++) {
			if (lo[slot] <= hi[slot]) {
				put(b, x, z, lo[slot], hi[slot], CR_AIR, onlys[slot], false);
			}
		}
		if (fell && !rimw && trunk >= 3 && !wet && clear && !kept) {
			out.fell = Math.min(trunk, 40);
			out.wood = wood;
			out.leaves = leaves;
		}
		if (kept) {
			top(out, g);
			return out;
		}
		if (!clear) {
			top(out, g);
			if (!wet && kinds[ans.block(ai, gi)] == 6) {
				String grass = "minecraft:grass_block";
				if (zScorch > 0.22) {
					put(b, x, z, g, g, zScorch > 0.55 ? pick(BD_CHAR, h) : pick(BD_SCORCH, n2(seed ^ 86, fx * 0.2f, fz * 0.2f)), grass, false);
				} else if (e < zSnap && n2(seed ^ 87, fx * 0.11f, fz * 0.11f) > 0.58f - 0.2f * (1.0f - (float) (e / zSnap))) {
					put(b, x, z, g, g, pick(BD_SINGE, h), grass, false);
				}
			}
			return out;
		}
		double rim = e / CR_RIM;
		boolean cut = false;
		{
			double up = e * CR_SLOPE + 2.0 + 5.0 * (double) (n2(seed ^ 13, fx * 0.07f, fz * 0.07f) - 0.5f);
			up = CR_STEP * Math.floor(up / CR_STEP) + (double) ss(0.55f, 1.0f, (float) ClUtil.fract(up / CR_STEP)) * CR_STEP;
			int allow = refY + (int) RustMath.round(up);
			if (g > allow && a.rc < CR_READ) {
				run(b, x, z, allow + 1, Math.max(top, g) + (e < 10.0 ? 24 : 0), CR_AIR);
				float depth = (float) ClUtil.clampI(refY + 60 - allow, 0, 60) / 60.0f;
				String face;
				if (a.lip || a.fd > 0) {
					face = pick(CR_LIP, h);
				} else if (n2(seed ^ 55, fx * 0.09f, fz * 0.09f) > 0.62f) {
					face = pick(CR_BURNT, h);
				} else {
					face = crStone(seed, x, allow, z, 0.15f + 0.5f * depth * ((g - allow) > 12 ? 1.0f : 0.0f), own);
				}
				run(b, x, z, allow, allow, face);
				g = allow;
				cut = true;
			}
		}
		top(out, g);
		if (a.fd > 0) {
			int fd = (int) Math.max(RustMath.round((double) a.fd * (1.0 - 0.5 * RustMath.clamp(rim, 0.0, 1.0))), 3.0);
			run(b, x, z, g - fd + 1, Math.max(top, g) + 24, CR_AIR);
			run(b, x, z, g - fd, g - fd, e < CR_RIM ? crFissureBed(a.fc, h2) : bdFissureBed(a.fc, h2));
			run(b, x, z, g - fd - 3, g - fd - 1, "minecraft:blackstone");
			top(out, g - fd);
			return out;
		}
		if (a.lip && !cut) {
			run(b, x, z, g, g, pick(CR_LIP, h));
		}
		if (wet) {
			return out;
		}
		int heap = 0;
		String cover = null;
		if (rim < 1.0) {
			float lump = 0.3f + 0.9f * n2(seed ^ 3, fx * 0.09f, fz * 0.09f) + 0.5f * (n2(seed ^ 61, fx * 0.24f, fz * 0.24f) - 0.5f);
			double v = Math.max(1.0 - rim, 0.0);
			double hh = CR_RIM_H * v * Math.sqrt(Math.sqrt(v)) * (double) lump * (0.75 + 0.5 * Math.max(a.rw / CRATER_R - 0.95, 0.0) / CR_LOBE);
			if (vs(seed ^ 62, fx * 0.06f, fz * 0.06f) < 0.18f) {
				hh *= 0.3;
			}
			heap = (int) RustMath.round(hh + (double) h2 * 1.2);
			cover = n2(seed ^ 63, fx * 0.18f, fz * 0.18f) > 0.68f ? pick(BD_ROCK, h) : pick(CR_EJECTA, h);
		} else if (!standing) {
			Object[] r = bdRock(x, z, e, zRay);
			if (r != null) {
				heap = (Integer) r[0];
				cover = (String) r[1];
			}
		}
		if (heap > 0) {
			if (heap > 1) {
				run(b, x, z, g + 1, g + heap - 1, rim < 1.0 ? pick(CR_HEAP, hash(x, z, 7)) : cover != null ? cover : "minecraft:stone");
			}
			run(b, x, z, g + heap, g + heap, cover != null ? cover : "minecraft:stone");
			top(out, g + heap);
			return out;
		}
		int gk = kinds[ans.block(ai, gi)];
		if (zScorch > 0.0 && !cut && (gk == 6 || gk == 9 || e < 40.0)) {
			String blk;
			if (zScorch > 0.55) {
				blk = pick(BD_CHAR, n2(seed ^ 85, fx * 0.3f, fz * 0.3f) * 0.75f + 0.25f * h);
			} else if (zScorch > 0.22) {
				blk = pick(BD_SCORCH, n2(seed ^ 86, fx * 0.2f, fz * 0.2f));
			} else {
				blk = pick(BD_SINGE, h);
			}
			if (zScorch > 0.22 || h2 < 0.6f) {
				run(b, x, z, g, g, blk);
			}
		} else if (e < zSnap && !cut && (gk == 6 || gk == 9) && n2(seed ^ 87, fx * 0.11f, fz * 0.11f) > 0.58f - 0.2f * (1.0f - (float) (e / zSnap))) {
			run(b, x, z, g, g, pick(BD_SINGE, h));
		}
		out.open = !standing;
		return out;
	}

	// ---- the field's boulders and felled trees ----

	static final int BD_CELL = 9;

	/** The boulders that may reach chunk (cx, cz) (colossi.rs's `bd_rocks`). */
	void bdRocks(int cx, int cz) {
		List<double[]> out = new ArrayList<>();
		List<String> kinds = new ArrayList<>();
		int x0 = Math.floorDiv(cx * 16 - 5, BD_CELL), z0 = Math.floorDiv(cz * 16 - 5, BD_CELL);
		int x1 = Math.floorDiv(cx * 16 + 20, BD_CELL), z1 = Math.floorDiv(cz * 16 + 20, BD_CELL);
		for (int gz = z0; gz <= z1; gz++) {
			for (int gx = x0; gx <= x1; gx++) {
				int s = seed ^ 0xB0D;
				double ox = (double) (gx * BD_CELL) + (double) unit(s, gx, 2, gz) * BD_CELL;
				double oz = (double) (gz * BD_CELL) + (double) unit(s, gx, 3, gz) * BD_CELL;
				CrAt a = at((int) ox, (int) oz);
				double e = a.rc - a.rw;
				if (e < CR_RIM || a.rc >= BD_R) {
					continue;
				}
				double ray = zone((int) ox, (int) oz, a)[4];
				double near = ClUtil.ex(e / 70.0);
				if ((double) unit(s, gx, 1, gz) >= 0.8 * ray * ClUtil.ex(e / 230.0) + 0.35 * near) {
					continue;
				}
				double u4 = unit(s, gx, 4, gz);
				double r = 1.0 + 3.2 * (u4 * u4) * (0.55 + 0.6 * near + 0.3 * ray);
				double ang = (double) unit(s, gx, 5, gz) * Math.PI;
				out.add(new double[] {ox, oz, r, Math.sin(ang), Math.cos(ang), 0.55 + 0.4 * (double) unit(s, gx, 6, gz)});
				kinds.add(pick(BD_ROCK, (float) (((double) unit(s, gx, 7, gz) + 0.35 * Math.min(near, 1.0)) % 1.0)));
			}
		}
		rocks = out;
		rockKinds = kinds;
	}

	/** A boulder or a lump of rubble on column (x, z): {blocks high, what}, or null (colossi.rs's `bd_rock`). */
	Object[] bdRock(int x, int z, double e, double ray) {
		double near = ClUtil.ex(e / 70.0);
		Meter.spend(300);
		for (int i = 0; i < rocks.size(); i++) {
			double[] k = rocks.get(i);
			double ox = k[0], oz = k[1], r = k[2], s = k[3], c = k[4], sq = k[5];
			double px = x + 0.5 - ox, pz = z + 0.5 - oz;
			if (Math.abs(px) > r + 1.0 || Math.abs(pz) > r + 1.0) {
				continue;
			}
			double a = (px * c + pz * s) / r, b = (pz * c - px * s) / (r * sq);
			double d = Math.max(Math.abs(a), Math.abs(b)) * 0.6 + Math.sqrt(a * a + b * b) * 0.4 + 0.25 * (double) hash(x, z, 71);
			if (d < 1.0) {
				int hh = (int) RustMath.round((r * 0.95 + 0.4) * Math.sqrt(1.0 - d * d) + 0.3 * (double) hash(x, z, 72));
				if (hh > 0) {
					return new Object[] {hh, rockKinds.get(i)};
				}
			}
		}
		double p = (0.32 * ray * ClUtil.ex(e / 200.0) + 0.12 * near) * (double) ss(0.4f, 0.7f, n2(seed ^ 74, (float) x * 0.2f, (float) z * 0.2f));
		return (double) hash(x, z, 73) < p ? new Object[] {1, pick(CR_RUBBLE, hash(x, z, 75))} : null;
	}

	/** The trees felled in chunk (cx, cz), lying pointing away from the middle (colossi.rs's `bd_fell`). */
	void bdFell(Blocks b, int cx, int cz, CrOut[] outs) {
		Meter.spend(256 * 100);
		for (int i = 0; i < 256; i++) {
			CrOut o = outs[i];
			if (o.fell < 3 || o.wood == 255 || !o.hasTop) {
				continue;
			}
			int x = cx * 16 + (i & 15), z = cz * 16 + (i >> 4);
			double dx = x - bx, dz = z - bz;
			int sx, sz;
			String log;
			if (Math.abs(dx) > Math.abs(dz)) {
				sx = ClUtil.signum(dx);
				sz = 0;
				log = BD_LOG_X[o.wood];
			} else {
				sx = 0;
				sz = ClUtil.signum(dz);
				log = BD_LOG_Z[o.wood];
			}
			int want = ClUtil.clampI(o.fell - 1, 2, 4 + (int) (unit(seed, x, 81, z) * 5.0f));
			Meter.spend(800L * want);
			int lastX = 0, lastZ = 0;
			boolean last = false;
			int gy = o.top;
			for (int n = 1; n <= want; n++) {
				int lx = x + sx * n, lz = z + sz * n;
				if (lx >> 4 != cx || lz >> 4 != cz) {
					break;
				}
				CrOut t = outs[(lx & 15) + (lz & 15) * 16];
				if (!t.hasTop) {
					break;
				}
				int g2 = t.top;
				if (!t.open || Math.abs(g2 - gy) > 1) {
					break;
				}
				run(b, lx, lz, g2 + 1, g2 + 1, log);
				t.open = false;
				gy = g2;
				last = true;
				lastX = lx;
				lastZ = lz;
			}
			if (last && o.leaves != 255 && Math.hypot(dx, dz) > CRATER_R + 50.0) {
				int[][] offs = {{sx, sz}, {sz, sx}, {-sz, -sx}, {sx + sz, sz + sx}, {sx - sz, sz - sx}};
				for (int[] of : offs) {
					int fx = lastX + of[0], fz = lastZ + of[1];
					if (fx >> 4 != cx || fz >> 4 != cz || hash(fx, fz, 83) < 0.3f) {
						continue;
					}
					CrOut t = outs[(fx & 15) + (fz & 15) * 16];
					if (t.open && t.hasTop && Math.abs(t.top - gy) <= 1) {
						run(b, fx, fz, t.top + 1, t.top + 1, BD_LEAVES[o.leaves]);
						t.open = false;
					}
				}
			}
		}
	}

	// ---- the stages ----

	/** The chunks the blast reaches, nearest the middle first: {d, cx, cz}. */
	static List<double[]> crChunks(int bx, int bz) {
		int r = (int) Math.ceil(BD_R);
		List<double[]> out = new ArrayList<>();
		for (int cz = (bz - r) >> 4; cz <= (bz + r) >> 4; cz++) {
			for (int cx = (bx - r) >> 4; cx <= (bx + r) >> 4; cx++) {
				int nx = ClUtil.clampI(bx, cx * 16, cx * 16 + 15) - bx;
				int nz = ClUtil.clampI(bz, cz * 16, cz * 16 + 15) - bz;
				double d = Math.hypot(nx, nz);
				if (d < BD_R) {
					out.add(new double[] {d, cx, cz});
				}
			}
		}
		out.sort((a, b) -> Double.compare(a[0], b[0]));
		return out;
	}

	/** A run of the blast's land worked out in turn: chunks, and the read that holds their columns. */
	record CrPart(List<double[]> chunks, int tag) {}

	static List<CrPart> crParts(List<double[]> chunks) {
		List<CrPart> out = new ArrayList<>();
		for (int i = 0; i < chunks.size(); i += CR_PART) {
			out.add(new CrPart(new ArrayList<>(chunks.subList(i, Math.min(i + CR_PART, chunks.size()))), Columns.newTag()));
		}
		return out;
	}

	static void crAsk(Plan q, CrPart part, float now) {
		int[] xz = new int[part.chunks().size() * 512];
		int n = 0;
		for (double[] c : part.chunks()) {
			int cx = (int) c[1], cz = (int) c[2];
			for (int i = 0; i < 256; i++) {
				xz[n++] = cx * 16 + (i & 15);
				xz[n++] = cz * 16 + (i >> 4);
			}
		}
		q.act(now, new Plan.Read(part.tag(), xz, CR_BELOW, 0));
	}

	static void crSetup(Plan q, int tbx, int tby, int tbz, float now) {
		ClCrater cr = new ClCrater(tbx, tby, tbz);
		ClUtil.soon(q, now + 0.05f, p -> crList(p, cr, now + 0.05f));
	}

	static void crList(Plan q, ClCrater cr, float now) {
		List<double[]> all = crChunks(cr.bx, cr.bz);
		Meter.spend(400L * all.size());
		int bx = cr.bx, bz = cr.bz;
		List<double[]> inner = new ArrayList<>(), edge = new ArrayList<>(), far = new ArrayList<>();
		for (double[] c : all) {
			int cx = (int) c[1], cz = (int) c[2];
			int fx = Math.max(Math.abs(bx - cx * 16), Math.abs(cx * 16 + 15 - bx));
			int fz = Math.max(Math.abs(bz - cz * 16), Math.abs(cz * 16 + 15 - bz));
			if (Math.hypot(fx, fz) < CR_INNER) {
				inner.add(c);
			}
		}
		for (double[] c : all) {
			int cx = (int) c[1], cz = (int) c[2];
			int fx = Math.max(Math.abs(bx - cx * 16), Math.abs(cx * 16 + 15 - bx));
			int fz = Math.max(Math.abs(bz - cz * 16), Math.abs(cz * 16 + 15 - bz));
			if (Math.hypot(fx, fz) >= CR_INNER && c[0] < CR_READ) {
				if (!cr.chunkFree(cx, cz)) {
					edge.add(c);
				} else {
					far.add(c);
				}
			}
		}
		for (double[] c : all) {
			if (c[0] >= CR_READ) {
				far.add(c);
			}
		}
		Meter.spend(6_000L * all.size());
		List<CrPart> first = crParts(inner);
		float ct = Math.max(CR_SETUP, now);
		for (int i = 0; i < Math.min(CR_AHEAD, first.size()); i++) {
			crAsk(q, first.get(i), ct);
		}
		ClUtil.soon(q, ct + 0.1f, p -> crRun(p, cr, first, 0, 0, ct + 0.1f, CR_GAP, CR_STAGE));
		List<CrPart> farParts = crParts(far);
		float bt = Math.max(BD_SETUP, now);
		for (int i = 0; i < Math.min(BD_AHEAD, farParts.size()); i++) {
			crAsk(q, farParts.get(i), bt);
		}
		ClUtil.soon(q, bt + 0.1f, p -> crRun(p, cr, farParts, 0, 0, bt + 0.1f, BD_GAP, BD_STAGE));
		List<CrPart> edgeParts = crParts(edge);
		float at = Math.max(CR_ASK, now);
		for (int i = 0; i < Math.min(CR_AHEAD, edgeParts.size()); i++) {
			crAsk(q, edgeParts.get(i), at);
		}
		ClUtil.soon(q, at + 0.1f, p -> crRun(p, cr, edgeParts, 0, 0, at + 0.1f, 0.05f, CR_STAGE));
		for (int g = 0; g < 5; g++) {
			int gg = g;
			float tb = ClWreck.HM_AT + ClWreck.HM_STEP * (float) g;
			Blocks stump = ClUtil.clearBlocks();
			ClUtil.later(q, Math.max(tb - 0.45f, now), p -> ClWreck.hmWreck(p, cr, gg, tb, 0, stump));
		}
	}

	/** Part `p` of a run of the blast's land, from its chunk `k`, as much as a stage's work (`cap`) allows (colossi.rs's `cr_run`). */
	static void crRun(Plan q, ClCrater cr, List<CrPart> parts, int p0, int k0, float now, float gap, long cap) {
		long start = Meter.spent();
		int p = p0, k = k0;
		Map<Integer, Blocks> edits = new TreeMap<>();
		boolean wait = false;
		while (p < parts.size()) {
			CrPart part = parts.get(p);
			Columns.Answer answer = Columns.get(part.tag());
			if (answer == null && k == 0 && now + 0.05f < crWhen(part.chunks().get(0)[0]) - 0.3f) {
				wait = true;
				break;
			}
			if (k == 0) {
				int nx = p + (cap == BD_STAGE ? BD_AHEAD : CR_AHEAD);
				if (nx < parts.size()) {
					crAsk(q, parts.get(nx), now);
				}
			}
			CrPal pal = answer != null ? crKinds(answer.palette()) : EMPTY_PAL;
			while (k < part.chunks().size() && Meter.spent() - start < cap) {
				double[] ch = part.chunks().get(k);
				double d = ch[0];
				int cx = (int) ch[1], cz = (int) ch[2];
				Blocks b = edits.computeIfAbsent((int) Math.ceil(crWhen(d) / 0.05f), kk -> ClUtil.clearBlocks());
				CrOut[] outs = new CrOut[256];
				boolean field = d + 23.0 > CRATER_R * 0.93;
				cr.free = field && cr.chunkFree(cx, cz);
				if (field && !cr.free) {
					cr.heaveGrid(cx, cz);
				}
				if (field) {
					cr.bdRocks(cx, cz);
				} else {
					cr.rocks = new ArrayList<>();
					cr.rockKinds = new ArrayList<>();
				}
				Meter.spend(30_000L + (field ? 80_000L : 0L));
				for (int i = 0; i < 256; i++) {
					int x = cx * 16 + (i & 15), z = cz * 16 + (i >> 4);
					int ai = k * 256 + i;
					boolean read = answer != null && ai < answer.count() && answer.known(ai);
					long cost;
					if (!read) {
						cost = d >= TREE_R ? CR_COL_FAR / 2 : d + 23.0 > CRATER_R * 0.93 ? BD_COL_FAR : CR_COL_FAR;
					} else {
						cost = d < CR_READ ? CR_COL_READ : BD_COL;
					}
					Meter.spend(cost);
					outs[i] = cr.crColumn(b, x, z, read ? answer : null, ai, pal);
				}
				if (d + 23.0 > CRATER_R * 0.93) {
					cr.bdFell(b, cx, cz, outs);
				}
				cr.free = false;
				k++;
			}
			if (k < part.chunks().size()) {
				break;
			}
			Columns.take(part.tag());
			p++;
			k = 0;
			if (Meter.spent() - start >= cap) {
				break;
			}
		}
		for (Map.Entry<Integer, Blocks> en : edits.entrySet()) {
			if (!en.getValue().runs.isEmpty()) {
				q.act(Math.max((float) en.getKey() * 0.05f, now), new Plan.Edit(en.getValue()));
			}
		}
		if (p < parts.size()) {
			float next = wait ? now + 0.05f : now + gap;
			int pp = p, kk = k;
			ClUtil.soon(q, next, z -> crRun(z, cr, parts, pp, kk, next, gap, cap));
		}
	}
}
