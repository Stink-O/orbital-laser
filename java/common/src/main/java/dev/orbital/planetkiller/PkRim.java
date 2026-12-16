package dev.orbital.planetkiller;

import static dev.orbital.util.RustMath.remEuclid;
import static dev.orbital.planetkiller.PkGeo.*;
import static dev.orbital.util.RustMath.fmt;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.vnoise;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import dev.orbital.util.RustMath;
import dev.orbital.Tidy;

/**
 * The rim, the charred land, the rubble, the fissures and the ejecta (strike.rs's `pk_rim`, `pk_char`, `pk_rubble`, `pk_fissure`,
 * `pk_ejecta`, `pk_sector_box`).
 */
final class PkRim {
	private PkRim() {}

	private static final String[] LIP = {"minecraft:deepslate", "minecraft:cobbled_deepslate", "minecraft:tuff", "minecraft:blackstone", "minecraft:basalt", "minecraft:stone"};
	private static final String[] MID = {"minecraft:stone", "minecraft:cobblestone", "minecraft:tuff", "minecraft:andesite", "minecraft:coarse_dirt", "minecraft:cobbled_deepslate"};
	private static final String[] OUT = {"minecraft:coarse_dirt", "minecraft:dirt", "minecraft:cobblestone", "minecraft:tuff", "minecraft:coarse_dirt"};
	private static final String[] BOULDER = {"minecraft:blackstone", "minecraft:tuff", "minecraft:cobbled_deepslate", "minecraft:basalt", "minecraft:deepslate"};
	private static final String[] BURNT = {"minecraft:coarse_dirt", "minecraft:coarse_dirt", "minecraft:dirt", "minecraft:tuff", "minecraft:smooth_basalt", "minecraft:gravel"};
	private static final String[] NEAR = {"minecraft:blackstone", "minecraft:basalt", "minecraft:coarse_dirt", "minecraft:blackstone", "minecraft:magma_block"};
	private static final String[] RAY = {"minecraft:tuff", "minecraft:gravel", "minecraft:stone", "minecraft:cobblestone", "minecraft:andesite"};
	static final String[] EJECTA = {"minecraft:cobblestone", "minecraft:blackstone", "minecraft:obsidian", "minecraft:cobbled_deepslate", "minecraft:basalt",
			"minecraft:magma_block", "minecraft:tuff"};

	/** A chunk column's key in the order the Rust's BTreeMap<(i32, i32), _> keeps them. */
	private static long ck(int cx, int cz) {
		return ((long) cx << 32) + cz;
	}

	/** The cells (of `cell` blocks, from `base`) over the part of the ring r0..r1 round `point` between headings q0 and q1: their range of indices each way. */
	static int[] sectorBox(double[] point, int bx, int bz, int cell, double r0, double r1, double q0, double q1) {
		List<Double> pts = new ArrayList<>(List.of(q0, q1));
		for (int k = 0; k < 8; k++) {
			double a = (double) k * Math.PI / 2.0;
			if (a > q0 && a < q1) {
				pts.add(a);
			}
		}
		double x0 = Double.MAX_VALUE, z0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
		for (double a : pts) {
			for (double r : new double[] {r0, r1}) {
				double x = point[0] + StrictMath.cos(a) * r, z = point[2] + StrictMath.sin(a) * r;
				x0 = Math.min(x0, x);
				z0 = Math.min(z0, z);
				x1 = Math.max(x1, x);
				z1 = Math.max(z1, z);
			}
		}
		double c = (double) cell;
		return new int[] {idx(x0, bx, c) - 1, idx(z0, bz, c) - 1, idx(x1, bx, c) + 1, idx(z1, bz, c) + 1};
	}

	private static int idx(double v, int b, double c) {
		return (int) Math.floor((v - (double) b) / c);
	}

	/**
	 * The rim: the ground thrown up and out over the land round the crater, heaped highest at its edge and falling away to the
	 * edge of the blast. One part of 96 round the crater, in heaps three blocks across, each on the ground where it is (only
	 * into the air), every block of a heap its own, a chunk column an edit.
	 */
	static void rim(Plan p, double[] point, int seed, int part, float t) {
		int bottom = 10_000;
		double q0 = (double) part * 2.0 * Math.PI / (double) PARTS, q1 = (double) (part + 1) * 2.0 * Math.PI / (double) PARTS;
		Map<Long, Blocks> byChunk = new TreeMap<>();
		int bx = (int) Math.floor(point[0]), bz = (int) Math.floor(point[2]);
		int[] box = sectorBox(point, bx, bz, 3, BOWL * 0.9, BLAST, q0, q1);
		for (int j = box[1]; j <= box[3]; j++) {
			for (int i = box[0]; i <= box[2]; i++) {
				int cx = bx + i * 3, cz = bz + j * 3;
				double dx = (double) cx + 1.5 - point[0], dz = (double) cz + 1.5 - point[2];
				double rr = Math.hypot(dx, dz);
				if (rr < BOWL * 0.9 || rr > BLAST) {
					continue;
				}
				double a = remEuclid(StrictMath.atan2(dz, dx), 2.0 * Math.PI);
				if (a < q0 || a >= q1) {
					continue;
				}
				if (PkGeo.depth(dx, dz, seed, bottom) > 0 || PkStone.onCrack(dx, dz, seed, 3.0)) {
					continue;
				}
				double e = BOWL / rr;
				double fall = e * (e * e) * Math.min(Math.max((BLAST - rr) / 70.0, 0.0), 1.0);
				double lump = 0.45 + 1.1 * vnoise(dx, dz, 13.0, seed ^ 0x91);
				double ray = PkStone.ray(dx, dz, seed);
				int h = (int) RustMath.round(RIM_H * fall * lump * (1.0 + 0.9 * ray) + 2.4 * (mh(cx * 13 ^ cz, seed, 92) - 0.5));
				if (h < 1) {
					continue;
				}
				double n2 = vnoise(dx, dz, 17.0, seed ^ 0x93);
				String[] set = rr < BOWL + 22.0 + 12.0 * n2 ? LIP : rr < 300.0 + 20.0 * n2 ? MID : OUT;
				boolean boulder = rr < BOWL + 90.0 && vnoise(dx, dz, 6.0, seed ^ 0x94) > 0.83;
				for (int z = cz; z < cz + 3; z++) {
					for (int x = cx; x < cx + 3; x++) {
						Blocks b = byChunk.computeIfAbsent(ck(x >> 4, z >> 4), k -> new Blocks());
						int hh = h - (Math.abs(x - cx - 1) + Math.abs(z - cz - 1) == 2 && h > 1 ? 1 : 0);
						double fx = (double) x, fz = (double) z;
						double colk = n2 * 0.6 + vnoise(fx, fz, 4.0, seed ^ 0x96) * 0.4;
						boolean hot = rr < BOWL + 30.0 && vnoise(fx, fz, 5.0, seed ^ 0x92) > 0.8;
						String boulderBlk = BOULDER[((int) (colk * 7.0)) % 5];
						for (int y = -3; y < hh + (boulder ? 2 : 0); y++) {
							double f = mh(x * 31 ^ z * 7 ^ y * 131, seed, 97);
							String blk;
							if (y >= hh) {
								blk = boulderBlk;
							} else if (hot && f > 0.7) {
								blk = "minecraft:magma_block";
							} else {
								double k = colk + (double) y * 0.05 + 0.12 * (f - 0.5);
								blk = set[Math.min((int) (Math.min(Math.max(k, 0.0), 0.999) * (double) set.length), set.length - 1)];
							}
							b.put(x, z, y, y, blk, "minecraft:air", true);
						}
					}
				}
			}
		}
		for (Blocks b : byChunk.values()) {
			p.act(t, new Plan.Edit(b));
		}
	}

	/**
	 * The land charred round it (one of 96 parts), out to CHAR, and the rubble strewn over it: the earth of its top few blocks
	 * burnt to coarse dirt, ash and cinders, blackstone and basalt in towards the crater, the rays streaking pale rock out over
	 * it. Only where it is earth, so the rock thrown up stays. A chunk column an edit.
	 */
	static void charLand(Plan p, double[] point, int seed, int part, float t) {
		int by = p.by;
		int bx = (int) Math.floor(point[0]) & ~1, bz = (int) Math.floor(point[2]) & ~1;
		double q0 = (double) part * 2.0 * Math.PI / (double) PARTS, q1 = (double) (part + 1) * 2.0 * Math.PI / (double) PARTS;
		int[] box = sectorBox(point, bx, bz, 2, BOWL * 0.9, CHAR * 1.05, q0, q1);
		Map<Long, Blocks> byChunk = new TreeMap<>();
		for (int j = box[1]; j <= box[3]; j++) {
			for (int i = box[0]; i <= box[2]; i++) {
				int cx = bx + i * 2, cz = bz + j * 2;
				double dx = (double) cx + 1.0 - point[0], dz = (double) cz + 1.0 - point[2];
				double r = Math.hypot(dx, dz);
				if (r < BOWL * 0.92 || r > CHAR * 1.05) {
					continue;
				}
				double a = remEuclid(StrictMath.atan2(dz, dx), 2.0 * Math.PI);
				if (a < (double) part * 2.0 * Math.PI / (double) PARTS || a >= (double) (part + 1) * 2.0 * Math.PI / (double) PARTS) {
					continue;
				}
				double n = vnoise(dx, dz, 30.0, seed ^ 0xa1);
				double ray = r < THROW ? PkStone.ray(dx, dz, seed) : 0.0;
				double reach = CHAR * (0.82 + 0.18 * n);
				if (r > reach && ray < 0.4) {
					continue;
				}
				double near = 1.0 - Math.min(Math.max((r - BOWL) / (CHAR - BOWL), 0.0), 1.0);
				Blocks b = byChunk.computeIfAbsent(ck(cx >> 4, cz >> 4), k -> new Blocks());
				for (int z = cz; z < cz + 2; z++) {
					for (int x = cx; x < cx + 2; x++) {
						double m = vnoise((double) x, (double) z, 7.0, seed ^ 0xa2);
						double f = mh(x * 31 ^ z * 7, seed, 0xa3);
						m = m * 0.85 + f * 0.15;
						String blk;
						if (ray > 0.45 && m > 0.3) {
							blk = RAY[(int) Math.min((m * 0.6 + n * 0.4) * (double) RAY.length, (double) RAY.length - 1.0)];
						} else if (m < near * near * 0.7) {
							blk = NEAR[(int) Math.min((n * 0.6 + m * 0.4) * (double) NEAR.length, (double) NEAR.length - 1.0)];
						} else {
							blk = BURNT[(int) Math.min((n * 0.5 + m * 0.5) * (double) BURNT.length, (double) BURNT.length - 1.0)];
						}
						b.put(x, z, by - 3, by + 1, blk, "#minecraft:substrate_overworld", false);
					}
				}
			}
		}
		// the rubble, landing in the chunk it falls in
		for (Rubble r : rubble(p, point, seed, part)) {
			Blocks b = byChunk.computeIfAbsent(ck(r.x >> 4, r.z >> 4), k -> new Blocks());
			int[][] offs = {{0, 0}, {1, 0}, {0, 1}, {1, 1}};
			for (int k = 0; k < (r.two ? 4 : 1); k++) {
				b.put(r.x + offs[k][0], r.z + offs[k][1], 0, 0, r.block, "minecraft:air", true);
			}
		}
		for (Blocks b : byChunk.values()) {
			p.act(t, new Plan.Edit(b));
		}
	}

	record Rubble(int x, int z, String block, boolean two) {}

	/** Out past the rim (one of 96 parts round): boulders and rubble come down across the land, thicker near the crater and along the rays. */
	static List<Rubble> rubble(Plan p, double[] point, int seed, int part) {
		List<Rubble> out = new ArrayList<>();
		int k = 0;
		while (out.size() < 20 && k < 200) {
			k++;
			double a = p.rng.uniform((double) part * 2.0 * Math.PI / (double) PARTS, (double) (part + 1) * 2.0 * Math.PI / (double) PARTS);
			double rr = BOWL + 10.0 + (THROW - BOWL - 10.0) * StrictMath.pow(p.rng.next(), 1.2);
			double dx = StrictMath.cos(a) * rr, dz = StrictMath.sin(a) * rr;
			double e = BOWL / rr;
			double keep = e * e * (0.35 + 0.65 * PkStone.ray(dx, dz, seed));
			if (p.rng.next() > keep || PkStone.onCrack(dx, dz, seed, 1.0)) {
				continue;
			}
			int x = (int) Math.floor(point[0] + dx), z = (int) Math.floor(point[2] + dz);
			String blk = p.rng.pick(EJECTA);
			boolean two = p.rng.next() < 0.4;
			out.add(new Rubble(x, z, blk, two));
		}
		return out;
	}

	/**
	 * Fissure `i`'s stretch u0..u1 blocks past RIM split open as the split runs out to it: a chasm deepest and widest by the
	 * crater (40 blocks down), its floor magma. Cut a few blocks at a time along its line, each piece from the ground at its
	 * own middle.
	 */
	static void fissure(Plan p, double[] point, int i, int seed, double u0, double u1) {
		double len = PkGeo.crack(i, seed)[1];
		double u = u0;
		while (u < u1) {
			double a = PkGeo.crackAt(i, u, seed);
			double r = RIM + u;
			double share = 1.0 - u / len;
			int h = (int) RustMath.round(1.0 + 4.5 * share);
			int w = 2 * h + 1;
			int depth = (int) RustMath.round(4.0 + 36.0 * share);
			float t = BURST + PkGeo.crackTime(u);
			int x = (int) Math.floor(point[0] + StrictMath.cos(a) * r), z = (int) Math.floor(point[2] + StrictMath.sin(a) * r);
			int e = depth + 1;
			p.at(t, Plan.surf(x, z, "fill ~-" + h + " ~-" + e + " ~-" + h + " ~" + h + " ~-" + e + " ~" + h + " minecraft:magma_block strict"));
			p.at(t, Plan.surf(x, z, "fill ~-" + h + " ~-" + depth + " ~-" + h + " ~" + h + " ~-1 ~" + h + " minecraft:air strict"));
			int top = depth + 14, b = h + Tidy.BORDER;
			for (String only : new String[] {"#minecraft:replaceable_by_mushrooms", "#minecraft:flowers", "#minecraft:logs"}) {
				p.at(t, Plan.surf(x, z, "fill ~-" + h + " ~" + depth + " ~-" + h + " ~" + h + " ~" + top + " ~" + h + " minecraft:air replace " + only + " strict"));
			}
			p.at(t, Plan.surf(x, z, "fill ~-" + b + " ~" + (depth + 2) + " ~-" + b + " ~" + b + " ~" + top + " ~" + b + " minecraft:air replace #minecraft:leaves strict"));
			if (p.rng.next() < 0.25) {
				double pitch = p.rng.uniform(0.5, 0.75);
				p.at(t, Plan.surf(x, z, "playsound minecraft:block.basalt.break block @a ~ ~ ~ 4 " + fmt(pitch, 2)));
				p.at(t, Plan.surf(x, z, "particle minecraft:lava ~ ~ ~ 2 1 2 0 6 force"));
			}
			u += Math.max((double) w * 0.75, 2.0);
		}
	}

	/** Rock thrown out of the crater as the land bursts: real blocks flying out over the land, few enough that the game carries them easily. */
	static void ejecta(Plan p, double[] point) {
		int by = p.by;
		for (int n = 0; n < 70; n++) {
			double a = p.rng.uniform(0.0, 2.0 * Math.PI);
			double rr = p.rng.uniform(90.0, 200.0);
			double x = point[0] + StrictMath.cos(a) * rr, z = point[2] + StrictMath.sin(a) * rr;
			double elev = 0.5 + 0.6 * p.rng.next();
			double speed = p.rng.uniform(1.6, 3.2);
			double vx = StrictMath.cos(a) * StrictMath.cos(elev) * speed, vy = StrictMath.sin(elev) * speed, vz = StrictMath.sin(a) * StrictMath.cos(elev) * speed;
			String blk = p.rng.pick(EJECTA);
			float tl = BURST + (float) p.rng.uniform(0.15, 1.6);
			p.at(tl, "summon minecraft:falling_block " + fmt(x, 1) + " " + (by + 3) + " " + fmt(z, 1) + " {BlockState:" + Plan.fallingState(blk)
					+ ",Time:1,DropItem:0b,Motion:[" + fmt(vx, 3) + "d," + fmt(vy, 3) + "d," + fmt(vz, 3) + "d]}");
		}
	}
}
