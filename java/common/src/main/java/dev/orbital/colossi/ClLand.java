package dev.orbital.colossi;

import static dev.orbital.colossi.ClGeo.CRATER_R;
import static dev.orbital.colossi.ClUtil.hash;
import static dev.orbital.colossi.ClUtil.hypotF;
import static dev.orbital.colossi.ClUtil.put;
import static dev.orbital.colossi.ClUtil.ss;
import static dev.orbital.colossi.ClUtil.vs;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.colossi.ClHeave.Frac;
import dev.orbital.colossi.ClHeave.Terms;
import dev.orbital.colossi.ClUtil.Meter;
import dev.orbital.sinkhole.ShMats;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The land each giant tears up as it comes up out of it (strike/colossi.rs's `hv_*`): every column round its feet, and along its
 * hammer where that came up out of the ground in front of it, read as the giant starts to rise and torn up a chunk at a time from
 * its feet out over the rise: whatever grows or stands on the land goes, the ground broken into plates of torn earth and stone split
 * by cracks radiating from its feet, and the earth it heaves up heaped on each column's own ground in up to HV_STEPS lifts.
 */
final class ClLand {
	private ClLand() {}

	static final int HV_BELOW = 36;
	static final int HV_READ = 24;
	static final long HV_STAGE = 11_000_000L;
	static final float HV_LEAD = 0.8f;
	static final float HV_LAST = 19.0f;
	static final float[] HV_TORN = {-6.0f, 14.0f};
	static final float HV_STRIP = 18.0f;
	static final float HV_LEAVES = 26.0f;
	static final float HV_RAGGED = 13.5f;
	static final boolean HV_AT_BLOW = true;
	/** Where the pass reads each giant's torn land's colours (words HV_COL + 2 g). */
	static final int HV_COL = 1008;
	static final int HV_STEPS = 3;
	static final int HV_LIFT = 7;
	static final float HV_GAP = 0.6f;
	static final String HV_AIR = "minecraft:air";
	static final String HV_INTO = "#minecraft:replaceable";
	static final String[][] HV_FAM = {
		{"minecraft:cobbled_deepslate", "minecraft:deepslate", "minecraft:tuff"},
		{"minecraft:stone", "minecraft:cobblestone", "minecraft:andesite"},
		{"minecraft:tuff", "minecraft:stone", "minecraft:cobbled_deepslate"},
		{"minecraft:coarse_dirt", "minecraft:dirt", "minecraft:gravel"},
		{"minecraft:rooted_dirt", "minecraft:coarse_dirt", "minecraft:dirt"},
		{"minecraft:packed_mud", "minecraft:coarse_dirt", "minecraft:rooted_dirt"},
		{"minecraft:gravel", "minecraft:coarse_dirt", "minecraft:cobblestone"},
		{"minecraft:dirt", "minecraft:coarse_dirt", "minecraft:rooted_dirt"},
	};

	private static final String[] KEEP = {"chest", "barrel", "shulker_box", "furnace", "smoker", "hopper", "dispenser", "dropper", "lectern",
		"brewing_stand", "crafter", "decorated_pot", "shelf", "jukebox"};
	private static final String[] GROUND = {"grass_block", "dirt", "podzol", "mycelium", "stone", "deepslate", "sand", "gravel", "clay",
		"terracotta", "ice", "snow_block", "mud", "moss_block", "granite", "diorite", "andesite", "tuff", "calcite", "basalt", "blackstone",
		"netherrack", "_ore", "bedrock", "sandstone", "rooted_dirt", "farmland", "dirt_path", "obsidian", "magma_block", "pale_moss_block",
		"soul_sand", "soul_soil", "cobblestone"};

	static String bare(String name) {
		String n = name.startsWith("minecraft:") ? name.substring(10) : name;
		int b = n.indexOf('[');
		return b < 0 ? n : n.substring(0, b);
	}

	/** What a block read is to a giant tearing up the land: 0 air, 1 fluid, 2 leaves, 3 what stands, 4 ground, 5 what holds things. */
	static int hvKind(String name) {
		String n = bare(name);
		if (n.endsWith("air")) {
			return 0;
		}
		for (String k : KEEP) {
			if (n.contains(k)) {
				return 5;
			}
		}
		switch (n) {
			case "water", "lava", "bubble_column", "seagrass", "tall_seagrass", "kelp", "kelp_plant" -> {
				return 1;
			}
			default -> {}
		}
		if (n.endsWith("_leaves")) {
			return 2;
		}
		boolean ground = false;
		for (String g : GROUND) {
			if (n.contains(g)) {
				ground = true;
				break;
			}
		}
		if (ground && !n.contains("_slab") && !n.contains("_stairs") && !n.contains("_wall") && !n.contains("button") && !n.contains("pressure")) {
			return 4;
		}
		return 3;
	}

	/** The top of the earth heaved up from ground `name` (null: the family's own), and what is under it (colossi.rs's `hv_surface`). */
	static Object[] hvSurface(String name, boolean snow) {
		String n = bare(name);
		if (snow || n.equals("snow_block") || n.equals("powder_snow")) {
			return new Object[] {"minecraft:snow_block", 0};
		}
		return switch (n) {
			case "grass_block" -> new Object[] {"minecraft:grass_block", 0};
			case "podzol" -> new Object[] {"minecraft:podzol", 0};
			case "mycelium" -> new Object[] {"minecraft:mycelium", 0};
			case "moss_block", "pale_moss_block" -> new Object[] {"minecraft:moss_block", 0};
			case "mud" -> new Object[] {"minecraft:mud", 0};
			case "dirt_path", "farmland" -> new Object[] {"minecraft:dirt", 0};
			case "clay" -> new Object[] {"minecraft:clay", 0};
			case "sand", "suspicious_sand" -> new Object[] {"minecraft:sand", 1};
			case "sandstone" -> new Object[] {"minecraft:sandstone", 1};
			case "red_sand" -> new Object[] {"minecraft:red_sand", 2};
			case "red_sandstone" -> new Object[] {"minecraft:red_sandstone", 2};
			case "gravel" -> new Object[] {"minecraft:gravel", 3};
			case "stone" -> new Object[] {"minecraft:stone", 3};
			case "andesite" -> new Object[] {"minecraft:andesite", 3};
			case "diorite" -> new Object[] {"minecraft:diorite", 3};
			case "granite" -> new Object[] {"minecraft:granite", 3};
			case "tuff" -> new Object[] {"minecraft:tuff", 3};
			case "calcite" -> new Object[] {"minecraft:calcite", 3};
			case "deepslate" -> new Object[] {"minecraft:deepslate", 3};
			case "ice", "packed_ice", "blue_ice" -> new Object[] {"minecraft:packed_ice", 3};
			default -> n.contains("terracotta") ? new Object[] {"minecraft:terracotta", 2} : new Object[] {null, 0};
		};
	}

	private static final String[] SAND = {"minecraft:sand", "minecraft:sandstone", "minecraft:sand"};
	private static final String[] RED = {"minecraft:red_sand", "minecraft:red_sandstone", "minecraft:terracotta"};

	static String hvUnder(int under, int fam, int k) {
		return switch (under) {
			case 1 -> SAND[k];
			case 2 -> RED[k];
			case 3 -> fam >= 3 ? HV_FAM[(fam + k) % 3][k] : HV_FAM[fam][k];
			default -> HV_FAM[fam][k];
		};
	}

	/** A block's average colour (sRGB, sh_land.rs's MATS), its top's tinted by the biome's grass tint. */
	static float[] hvRgb(String name, int grass) {
		float[] e = ShMats.MATS[ShMats.material(name).m()];
		int kind = (int) e[7];
		if ((kind & ShMats.TINT_GRASS) != 0 && grass != 0) {
			int[] t = {(grass >> 16) & 255, (grass >> 8) & 255, grass & 255};
			return new float[] {e[0] * (float) t[0] / 255.0f, e[1] * (float) t[1] / 255.0f, e[2] * (float) t[2] / 255.0f};
		}
		if ((kind & ShMats.TINT_GRASS) != 0) {
			return new float[] {99.0f, 148.0f, 66.0f};
		}
		return new float[] {e[0], e[1], e[2]};
	}

	/** Adds a torn column's surface and under-colour to the sums, every fourth one (colossi.rs's `d_count_colour`). */
	static void countColour(float[] sum, float[] top, String under, List<Object[]> cache) {
		sum[6] += 0.25f;
		if (ClUtil.fractF(sum[6]) != 0.0f) {
			return;
		}
		float[] b = null;
		for (Object[] e : cache) {
			if (e[0] == under) {
				b = (float[]) e[1];
				break;
			}
		}
		if (b == null) {
			Meter.spend(8_000);
			b = hvRgb(under, 0);
			cache.add(new Object[] {under, b});
		}
		for (int i = 0; i < 3; i++) {
			sum[i] += 4.0f * top[i];
			sum[3 + i] += 4.0f * b[i];
		}
	}

	/** What a read's block is to the heap's colours and top (colossi.rs's `HvPal`). */
	record HvPal(String top, int sub, boolean snow, boolean grassy, float[] rgb) {}

	static HvPal hvPal(String name) {
		Object[] s = hvSurface(name, false);
		String top = (String) s[0];
		int b = name.indexOf('[');
		String n = b < 0 ? name : name.substring(0, b);
		float[] rgb = hvRgb(top != null ? top : n, 0);
		return new HvPal(top, (Integer) s[1], n.equals("minecraft:snow"), "minecraft:grass_block".equals(top), rgb);
	}

	/** A chunk of a giant's land waiting to be torn up (colossi.rs's `HvJob`). */
	static final class HvJob {
		float t1, due;
		int tag, off, n;
		int[] left;
		/** Its columns while its land is not loaded (x0, z0, x1, z1, ...). */
		List<int[]> wait;
		int tries;

		HvJob copy() {
			HvJob j = new HvJob();
			j.t1 = t1;
			j.due = due;
			j.tag = tag;
			j.off = off;
			j.n = n;
			j.left = left;
			j.wait = wait;
			j.tries = tries;
			return j;
		}
	}

	static final class HvState {
		final List<HvJob> jobs;
		int kindsTag;
		int[] kinds = new int[0];
		HvPal[] pal = new HvPal[0];
		final List<Object[]> under = new ArrayList<>();

		HvState(List<HvJob> jobs) {
			this.jobs = jobs;
		}
	}

	static void hvQueue(List<HvJob> jobs, HvJob job) {
		int i = 0;
		while (i < jobs.size() && jobs.get(i).due <= job.due) {
			i++;
		}
		jobs.add(i, job);
	}

	private static int[] xz(List<int[]> cols) {
		int[] out = new int[cols.size() * 2];
		for (int i = 0; i < cols.size(); i++) {
			out[2 * i] = cols.get(i)[0];
			out[2 * i + 1] = cols.get(i)[1];
		}
		return out;
	}

	/** Giant g's land: the chunks round its feet and along its hammer, each due as the rise reaches it, read a few dozen at a time. */
	static void hvSetup(Plan q, ClHeave hv, float now) {
		int bx = hv.bx, bz = hv.bz;
		float reach = 17.0f * hv.sc + HV_LEAVES + HV_RAGGED;
		float r2 = hv.r2 + 1.5f * hv.sc + HV_LEAVES + HV_RAGGED;
		float x0 = Math.min(hv.o[0] - reach, hv.o2[0] - r2), x1 = Math.max(hv.o[0] + reach, hv.o2[0] + r2);
		float z0 = Math.min(hv.o[1] - reach, hv.o2[1] - r2), z1 = Math.max(hv.o[1] + reach, hv.o2[1] + r2);
		float crater = (float) CRATER_R + 2.0f;
		List<float[]> chunks = new ArrayList<>();
		for (int cz = (bz + (int) Math.floor(z0)) >> 4; cz <= (bz + (int) Math.ceil(z1)) >> 4; cz++) {
			for (int cx = (bx + (int) Math.floor(x0)) >> 4; cx <= (bx + (int) Math.ceil(x1)) >> 4; cx++) {
				Meter.spend(300);
				float mx = (float) (cx * 16 + 8 - bx), mz = (float) (cz * 16 + 8 - bz);
				if (hypotF(mx, mz) + 12.0f < crater || !hv.near(mx, mz, 12.0f)) {
					continue;
				}
				float d = hypotF(mx - hv.o[0], mz - hv.o[1]);
				chunks.add(new float[] {hv.tr + 0.4f + 4.4f * ClUtil.powF(RustMath.clampF(d / reach, 0.0f, 1.0f), 0.85f), cx, cz});
			}
		}
		chunks.sort((a, b) -> Float.compare(a[0], b[0]));
		List<HvJob> jobs = new ArrayList<>();
		for (int p0 = 0; p0 < chunks.size(); p0 += HV_READ) {
			List<float[]> part = chunks.subList(p0, Math.min(p0 + HV_READ, chunks.size()));
			int tag = Columns.newTag();
			List<int[]> columns = new ArrayList<>(part.size() * 256);
			int[] left = {part.size()};
			for (float[] c : part) {
				int cx = (int) c[1], cz = (int) c[2];
				int off = columns.size();
				for (int z = cz * 16; z < cz * 16 + 16; z++) {
					for (int x = cx * 16; x < cx * 16 + 16; x++) {
						if (hypotF((float) (x - bx), (float) (z - bz)) >= crater) {
							columns.add(new int[] {x, z});
						}
					}
				}
				Meter.spend(256 * 30);
				HvJob j = new HvJob();
				j.t1 = c[0];
				j.due = c[0] - HV_LEAD;
				j.tag = tag;
				j.off = off;
				j.n = columns.size() - off;
				j.left = left;
				jobs.add(j);
			}
			q.act(Math.max(now, part.get(0)[0] - HV_LEAD - 0.4f), new Plan.Read(tag, xz(columns), HV_BELOW, 0));
		}
		if (jobs.isEmpty()) {
			return;
		}
		float first = jobs.get(0).due;
		HvState st = new HvState(jobs);
		float at = Math.max(first, now + 0.1f);
		ClUtil.soon(q, at, p -> hvDrive(p, hv, st, at));
	}

	private static void done(HvJob job) {
		job.left[0] = Math.max(0, job.left[0] - 1);
		if (job.left[0] == 0) {
			Columns.take(job.tag);
		}
	}

	/** Works out the chunks due, up to HV_STAGE a stage (colossi.rs's `hv_drive`). */
	static void hvDrive(Plan q, ClHeave hv, HvState s, float now0) {
		float now = Math.max(now0, ClUtil.clock());
		long start = Meter.spent();
		List<int[]> probe = new ArrayList<>(), ask = new ArrayList<>();
		List<HvJob> probeJobs = new ArrayList<>(), askJobs = new ArrayList<>();
		while (Meter.spent() - start < HV_STAGE) {
			if (s.jobs.isEmpty()) {
				break;
			}
			HvJob job = s.jobs.remove(0);
			if (job.due > now) {
				s.jobs.add(0, job);
				break;
			}
			Meter.spend(2_000);
			if (job.wait != null) {
				List<int[]> cols = job.wait;
				if (now + 0.3f >= HV_LAST) {
					if (job.tag != 0) {
						done(job);
					}
					continue;
				}
				if (job.tag == 0) {
					job.off = probe.size();
					probe.add(cols.get(0));
					probeJobs.add(job);
					continue;
				}
				Columns.Answer a = Columns.get(job.tag);
				if (a == null) {
					HvJob j = job.copy();
					j.due = now + 0.1f;
					hvQueue(s.jobs, j);
					continue;
				}
				done(job);
				if (job.off < a.count() && a.known(job.off)) {
					List<int[]> w = job.wait;
					job.wait = null;
					job.off = ask.size();
					job.n = w.size();
					ask.addAll(w);
					askJobs.add(job);
				} else {
					float wait = 0.5f * (float) (1 << Math.min(job.tries, 2));
					float due = (float) Math.ceil((now + wait) / 0.25f) * 0.25f;
					HvJob j = job.copy();
					j.t1 = due;
					j.due = due;
					j.tag = 0;
					j.tries = job.tries + 1;
					hvQueue(s.jobs, j);
				}
				continue;
			}
			Columns.Answer a = Columns.get(job.tag);
			if (a == null) {
				if (now < HV_LAST) {
					HvJob j = job.copy();
					j.due = now + 0.1f;
					hvQueue(s.jobs, j);
				}
				continue;
			}
			if (s.kindsTag != job.tag) {
				int np = a.palette().size();
				Meter.spend(800L * np);
				s.kindsTag = job.tag;
				s.kinds = new int[np];
				for (int i = 0; i < np; i++) {
					s.kinds[i] = hvKind(a.palette().get(i));
				}
				Meter.spend(6_000L * np);
				s.pal = new HvPal[np];
				for (int i = 0; i < np; i++) {
					s.pal[i] = hvPal(a.palette().get(i));
				}
			}
			List<int[]> missing = new ArrayList<>();
			hvChunk(q, hv, a, s.kinds, s.pal, s.under, job.off, job.n, job.t1, now, missing);
			done(job);
			if (!missing.isEmpty() && now + 0.8f < HV_LAST) {
				float due = (float) Math.ceil((now + 0.5f) / 0.25f) * 0.25f;
				HvJob j = new HvJob();
				j.t1 = due;
				j.due = due;
				j.tag = 0;
				j.left = new int[] {0};
				j.wait = missing;
				hvQueue(s.jobs, j);
			}
		}
		for (int pass = 0; pass < 2; pass++) {
			List<int[]> cols = pass == 0 ? probe : ask;
			List<HvJob> js = pass == 0 ? probeJobs : askJobs;
			float ahead = pass == 0 ? 0.1f : 0.3f;
			if (js.isEmpty()) {
				continue;
			}
			int tag = Columns.newTag();
			int[] left = {js.size()};
			for (HvJob job : js) {
				HvJob j = job.copy();
				j.t1 = now + ahead;
				j.due = now + 0.1f;
				j.tag = tag;
				j.left = left;
				hvQueue(s.jobs, j);
			}
			q.act(now, new Plan.Read(tag, xz(cols), HV_BELOW, 0));
		}
		if (s.jobs.isEmpty()) {
			return;
		}
		float next = s.jobs.get(0).due;
		float at = Math.max(next, now + 0.05f);
		ClUtil.soon(q, at, p -> hvDrive(p, hv, s, at));
	}

	private static final int NONE = Integer.MIN_VALUE;

	/** A column as read (colossi.rs's `hv_chunk`'s `C`). */
	private record C(int x, int z, int g, int w, int s, boolean under, String top, int sub, float[] rgb) {}

	/** What each column becomes (`D`). */
	private record D(C c, int[] h, boolean torn, int strip, int crack, int fiss, int bump, String mat, String top, boolean slam) {}

	private static int kindOf(int[] kinds, int b) {
		return b < kinds.length ? kinds[b] : 3;
	}

	/** One chunk of a giant's land torn up (the columns off..off + n of read `a`): colossi.rs's `hv_chunk`. */
	static void hvChunk(Plan q, ClHeave hv, Columns.Answer a, int[] kinds, HvPal[] pal, List<Object[]> underRgb, int off, int n, float t1, float now,
			List<int[]> missing) {
		List<C> cols = new ArrayList<>(n);
		boolean[] wet = new boolean[256];
		int per = a.per();
		for (int i = off; i < Math.min(off + n, a.count()); i++) {
			int x = a.x(i), z = a.z(i);
			if (!a.known(i)) {
				missing.add(new int[] {x, z});
				continue;
			}
			int top = a.surface(i);
			int base = top - a.below();
			int w = NONE, s = NONE;
			int found = -1;
			boolean keep = false;
			for (int j = per - 1; j >= 0; j--) {
				int k = kindOf(kinds, a.block(i, j));
				if (k == 0) {
					continue;
				}
				if (k == 1) {
					if (w == NONE) {
						w = base + j;
					}
					continue;
				}
				if (k == 4) {
					found = j;
					break;
				}
				if (k == 5) {
					keep = true;
					break;
				}
				if (s == NONE) {
					s = base + j;
				}
			}
			Meter.spend(60L + 40L * (per - Math.max(found, 0)));
			if (found < 0) {
				continue;
			}
			int j = found;
			if (keep) {
				continue;
			}
			boolean kept = false;
			for (int jj = Math.max(j - 8, 0); jj < j; jj++) {
				if (kindOf(kinds, a.block(i, jj)) == 5) {
					kept = true;
					break;
				}
			}
			if (kept) {
				continue;
			}
			int g = base + j;
			if (w != NONE) {
				wet[(z & 15) * 16 + (x & 15)] = true;
			}
			int bj = a.block(i, j);
			HvPal p = bj < pal.length ? pal[bj] : new HvPal(null, 0, false, false, new float[] {122.0f, 112.0f, 100.0f});
			boolean snow = j + 1 < per && a.block(i, j + 1) < pal.length && pal[a.block(i, j + 1)].snow();
			String ctop = snow ? "minecraft:snow_block" : p.top();
			int sub = snow ? 0 : p.sub();
			float[] rgb = snow ? new float[] {249.0f, 254.0f, 254.0f} : p.rgb();
			int gt = a.tintsAt(i)[0];
			if (p.grassy() && !snow) {
				rgb = gt != 0 ? new float[] {(float) ((gt >> 16) & 255) * 147.0f / 255.0f, (float) ((gt >> 8) & 255) * 147.0f / 255.0f, (float) (gt & 255) * 147.0f / 255.0f}
						: new float[] {99.0f, 148.0f, 66.0f};
			}
			boolean under = j > 0 && kindOf(kinds, a.block(i, j - 1)) == 4;
			cols.add(new C(x, z, g, w, s, under, ctop, sub, rgb));
		}
		float[] sum = hv.surf.clone();
		int fx0 = cols.isEmpty() ? 0 : cols.get(0).x >> 4, fz0 = cols.isEmpty() ? 0 : cols.get(0).z >> 4;
		List<D> ds = new ArrayList<>(cols.size());
		int most = 0;
		float[] orderT = {hv.stomp[0], hv.slam, hv.stomp[1]};
		int[] orderW = {0, 2, 1};
		for (C c : cols) {
			Meter.spend(6_000);
			float[] sh = hv.shape(c.x, c.z);
			float q0 = sh[0], q1 = sh[1], rad = sh[2], da = sh[3], db = sh[4];
			float e = hv.edge(c.x, c.z, rad, da, db);
			Terms t = hv.terms(c.x, c.z, q0, q1, rad, da, db);
			float v = t.rise;
			int[] h = {hv.blocks(t, v), 0, 0, 0};
			for (int k = 0; k < 3; k++) {
				int which = orderW[k];
				v = Math.max(v, which == 2 ? t.lip : t.st[which]);
				h[k + 1] = hv.blocks(t, v);
			}
			boolean fluid = c.w != NONE && c.w > c.g;
			boolean dryRound = !fluid && !wetAt(wet, fx0, fz0, c.x + 1, c.z) && !wetAt(wet, fx0, fz0, c.x - 1, c.z) && !wetAt(wet, fx0, fz0, c.x, c.z + 1)
					&& !wetAt(wet, fx0, fz0, c.x, c.z - 1);
			Frac fr;
			if (e < 40.0f) {
				Meter.spend(2_500);
				fr = hv.frac(c.x, c.z);
			} else {
				fr = new Frac();
			}
			int crack = e < 26.0f && dryRound ? ClHeave.crack(fr) : 0;
			int fiss = crack == 0 && dryRound && e < -2.0f && fr.ring < 0.55f ? 1 + (fr.dj < 8.0f ? 1 : 0) : 0;
			if (crack > 0 || fiss > 0) {
				h = new int[4];
			}
			float rx = (float) (c.x - hv.bx), rz = (float) (c.z - hv.bz);
			float d0 = q0 / Math.max(rad, 1.0e-3f), d1 = q1 / Math.max(rad, 1.0e-3f);
			float streak = vs(hv.seed ^ 0x77, d0 * 4.5f + q0 * 0.03f, d1 * 4.5f + q1 * 0.03f);
			float patch = vs(hv.seed ^ 0x5A, rx * 0.07f, rz * 0.07f);
			float et = e - (fr.x < 3.0f ? 22.0f * (1.0f - fr.x / 3.0f) : 0.0f) - 14.0f * ss(0.55f, 0.85f, streak) - 24.0f * ss(0.72f, 0.9f, patch);
			float clump = 0.7f * vs(hv.seed ^ 0x33, rx * 0.18f, rz * 0.18f) + 0.3f * hash(c.x, c.z, 91);
			boolean torn = h[3] > 0 || crack > 0 || fiss > 0 || clump < 1.0f - ss(HV_TORN[0], HV_TORN[1], et);
			int strip = torn || e < HV_STRIP + 4.0f * (hash(c.x, c.z, 92) - 0.5f) ? 2 : e < HV_LEAVES ? 1 : 0;
			if (!torn && strip == 0) {
				continue;
			}
			float near = Math.max(0.22f + 0.73f * (1.0f - ss(4.0f, 12.0f, fr.dj)), 0.6f * (1.0f - ss(0.0f, 3.5f, da)));
			float p4 = ClUtil.fractF(fr.p * 31.7f + fr.p2 * 17.3f);
			int fam;
			if (fr.x < 1.8f) {
				fam = 0;
			} else if (fr.ring < 0.9f) {
				fam = near > 0.5f ? 0 : 2;
			} else if (p4 < near) {
				fam = Math.min((int) (fr.p2 * 3.0f), 2);
			} else {
				fam = 3 + Math.min((int) (ClUtil.fractF(p4 * 7.1f) * 5.0f), 4);
			}
			float mi = 0.8f * vs(hv.seed ^ 0x41, rx * 0.3f, rz * 0.3f) + 0.2f * hash(c.x, c.z, 77);
			int mk = mi < 0.5f ? 0 : mi < 0.75f ? 1 : 2;
			String mat = hvUnder(c.sub, fam, mk);
			String top = c.top != null && !(fam < 3 && c.sub == 0 && p4 < 0.5f * near) ? c.top : mat;
			boolean slam = t.rise <= 0.0f && t.st[0] <= 0.0f && t.st[1] <= 0.0f && db - 1.5f < Math.min(rad - 17.0f, da - 0.8f);
			countColour(sum, c.rgb, mat, underRgb);
			float tb = fr.ramp * (0.4f + fr.p) + 0.5f * (vs(hv.seed ^ 0x6B, rx * 0.25f, rz * 0.25f) - 0.5f);
			int bump = tb > 1.05f && et < -4.0f ? 1 : tb < 0.12f ? -1 : 0;
			most = Math.max(most, h[0]);
			ds.add(new D(c, h, torn, strip, crack, fiss, bump, mat, top, slam));
		}
		int steps = ClUtil.clampI((most + HV_LIFT - 1) / HV_LIFT, 1, HV_STEPS);
		Blocks[] lifts = new Blocks[steps];
		for (int k = 0; k < steps; k++) {
			lifts[k] = new Blocks();
		}
		Blocks[] later = {new Blocks(), new Blocks(), new Blocks()};
		for (D d : ds) {
			C c = d.c;
			boolean fluid = c.w != NONE && c.w > c.g;
			int base = fluid ? c.w : c.g;
			Blocks first = HV_AT_BLOW && d.slam ? later[1] : lifts[0];
			if (d.crack > 0) {
				put(first, c.x, c.z, c.g - d.crack + 1, Math.max(c.g, c.s), HV_AIR, null, false);
				continue;
			}
			if (d.fiss > 0) {
				if (c.under) {
					put(first, c.x, c.z, c.g - d.fiss, c.g - d.fiss, HV_FAM[0][0], null, false);
				}
				put(first, c.x, c.z, c.g - d.fiss + 1, Math.max(c.g, c.s), HV_AIR, null, false);
				continue;
			}
			if (d.strip == 2) {
				int from = fluid ? c.w + 1 : c.g + 1;
				if (c.s >= from) {
					put(first, c.x, c.z, from, c.s, HV_AIR, null, false);
				}
			} else if (d.strip == 1 && c.s > c.g) {
				put(first, c.x, c.z, c.g + 1, c.s, HV_AIR, "#minecraft:leaves", false);
			}
			if (d.h[3] == 0) {
				if (d.torn && !fluid) {
					if (d.bump < 0 && c.under) {
						put(first, c.x, c.z, c.g, c.g, HV_AIR, null, false);
					} else {
						put(first, c.x, c.z, c.g, c.g, d.mat, null, false);
						if (d.bump > 0) {
							put(first, c.x, c.z, c.g + 1, c.g + 1, d.mat, HV_INTO, false);
							first.clearOfPlayer = true;
						}
					}
				}
				continue;
			}
			for (int k = 1; k <= steps; k++) {
				int a0 = (d.h[0] * (k - 1) + steps / 2) / steps, a1 = (d.h[0] * k + steps / 2) / steps;
				if (a1 > a0) {
					lift(lifts[k - 1], c, base, a0, a1, d.mat, d.top);
				}
			}
			for (int k = 0; k < 3; k++) {
				if (d.h[k + 1] > d.h[k]) {
					lift(later[k], c, base, d.h[k], d.h[k + 1], d.mat, d.top);
				}
			}
		}
		float was = hv.surf[6];
		hv.surf = sum;
		for (float k : new float[] {16.0f, 128.0f, 1024.0f, 8192.0f}) {
			if (was < k && sum[6] >= k) {
				float kk = 1.0f / sum[6];
				q.act(now, new Plan.Words(HV_COL + 2 * hv.g, new int[] {pack(sum, 0, kk), pack(sum, 3, kk)}));
				break;
			}
		}
		float t0 = Math.max(t1, now + 0.05f);
		float last = t0 + HV_GAP * (float) (steps - 1);
		for (int k = 0; k < steps; k++) {
			if (!lifts[k].runs.isEmpty()) {
				q.act(t0 + HV_GAP * (float) k, new Plan.Edit(lifts[k]));
			}
		}
		for (int k = 0; k < 3; k++) {
			if (!later[k].runs.isEmpty()) {
				q.act(Math.max(orderT[k] + 0.12f, last + 0.05f), new Plan.Edit(later[k]));
			}
		}
	}

	private static int pack(float[] sum, int o, float k) {
		int w = 0xFF00_0000;
		for (int i = 0; i < 3; i++) {
			w |= ((int) RustMath.clampF(RustMath.roundF(sum[o + i] * k), 0.0f, 255.0f)) << (8 * i);
		}
		return w;
	}

	private static boolean wetAt(boolean[] wet, int fx0, int fz0, int x, int z) {
		return (x >> 4) == fx0 && (z >> 4) == fz0 && wet[((z & 15) * 16 + (x & 15))];
	}

	/** A lift of a column's heap from `from` blocks to `to` over its base (colossi.rs's `lift`, HV_GRASS_TOP off). */
	private static void lift(Blocks b, C c, int base, int from, int to, String m, String top) {
		if (from == 0 && base > c.g) {
			put(b, c.x, c.z, c.g + 1, base, m, null, false);
		}
		put(b, c.x, c.z, base + from + 1, base + to, top.equals("minecraft:grass_block") ? m : top, HV_INTO, false);
		b.clearOfPlayer = true;
	}
}
