import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.nuke.NukePlan;
import dev.orbital.nuke.NkTable;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Compares the Nuke's Java plan and tables with the Rust mod's, from files the Rust tests write. From java/, after
 * `./gradlew classes`:
 *
 *   java -cp build/classes/java/main tools/NkCheck.java DIR
 *
 * DIR holds `plan.txt` (the Rust test `nk_dump`, tools/NkDump.rs.txt: `JP_OUT=DIR/plan.txt cargo test --release nk_dump
 * -- --ignored` after appending it to nuke.rs) and `table_SEED_X_Y_Z.txt` (the Rust `nk_write_table`
 * ignored test: `PL_HILLS=30 CB_SEED=37 CB_OUT=... PL_ME=0,70,300 cargo test --release nk_write_table -- --ignored`). Prints
 * the differences and exits 1 if there are any.
 */
public class NkCheck {
	static int bad = 0;

	public static void main(String[] a) throws Exception {
		Path dir = Path.of(a[0]);
		tables(dir);
		plans(dir.resolve("plan.txt"));
		System.out.println(bad == 0 ? "ALL MATCH" : bad + " DIFFERENCES");
		System.exit(bad == 0 ? 0 : 1);
	}

	// ---- the tables ----

	static void tables(Path dir) throws Exception {
		try (var s = Files.list(dir)) {
			for (Path f : s.sorted().toList()) {
				String n = f.getFileName().toString();
				if (!n.startsWith("table_")) {
					continue;
				}
				// (seed_x_y_z, with minus signs on the numbers)
				String[] parts = n.substring(6, n.length() - 4).replaceAll("_-", "_~").split("_");
				float seed = Float.parseFloat(parts[0]);
				double mx = d(parts[1]), my = d(parts[2]), mz = d(parts[3]);
				double[] rel = {mx - 0.5, my - 65.0, mz - 0.5};
				int[] w = new int[NkTable.NK_DB + NkTable.NK_DEBRIS * NkTable.NK_DW];
				int[] t = NkTable.table(seed, rel);
				System.arraycopy(t, 0, w, 0, t.length);
				double hills = 30.0;
				double reach = NkTable.hfReach(Math.hypot(rel[0], rel[2]));
				int[] xz = dev.orbital.payload.PlTable.hfColumns(0, 0, reach);
				Double[] hs = new Double[xz.length / 2];
				for (int i = 0; i < hs.length; i++) {
					double x = xz[2 * i] + 0.5, z = xz[2 * i + 1] + 0.5;
					hs[i] = hills * (0.5 * StrictMath.sin(x * 0.045 + 0.7) * StrictMath.cos(z * 0.038) + 0.5 * StrictMath.sin(x * 0.013 - z * 0.017));
				}
				int[] hf = dev.orbital.payload.PlTable.hfWords(hs, reach);
				System.arraycopy(hf, 0, w, NkTable.NK_HF, hf.length);
				int[] db = NkTable.debrisWords((int) seed);
				System.arraycopy(db, 0, w, NkTable.NK_DB, db.length);
				List<String> lines = Files.readAllLines(f);
				int diff = 0, firstBad = -1;
				int off1 = 0;
				for (String line : lines) {
					String[] p = line.split(" ");
					int i = Integer.parseInt(p[0]);
					long v = Long.parseLong(p[1].substring(0, p[1].length() - 1));
					if (i >= w.length || (w[i] & 0xFFFFFFFFL) != v) {
						// (a word one ulp off: a float's last bit)
						if (i < w.length && Math.abs((w[i] & 0xFFFFFFFFL) - v) == 1) {
							off1++;
						}
						diff++;
						if (firstBad < 0) {
							firstBad = i;
						}
					}
				}
				System.out.println(n + ": " + lines.size() + " words, " + diff + " differ (" + off1 + " by one bit)" + (diff > 0 ? ", first at " + firstBad : ""));
				bad += diff;
			}
		}
	}

	static double d(String s) {
		return Double.parseDouble(s.replace('~', '-'));
	}

	// ---- the plans ----

	static final double[] NAN = null;

	static int[] groundAt(int[] xz) {
		int[] out = new int[xz.length / 2];
		for (int i = 0; i < out.length; i++) {
			int x = xz[2 * i], z = xz[2 * i + 1];
			out[i] = Math.floorMod(x * 3 + z, 97) == 0 ? Integer.MIN_VALUE : 60 + Math.floorMod(x * 7 + z * 13, 11);
		}
		return out;
	}

	static long fnv(int[] w) {
		long h = 0xcbf29ce484222325L;
		for (int x : w) {
			h = (h ^ (x & 0xFFFFFFFFL)) * 0x100000001b3L;
		}
		return h;
	}

	static void dump(List<Plan.Ev> evs, StringBuilder out, int[][] asked) {
		for (Plan.Ev e : evs) {
			String t = String.format(java.util.Locale.ROOT, "%.3f", e.t());
			if (e.cmd() != null) {
				String c = e.cmd();
				if (c.startsWith("playsound ")) {
					String[] p = c.split(" ");
					out.append(t + " sound " + p[1] + " None " + String.format(java.util.Locale.ROOT, "%.3f %.3f", Double.parseDouble(p[7]), Double.parseDouble(p[8])) + "\n");
				} else if (c.startsWith("@shake ")) {
					String[] p = c.split(" ");
					out.append(t + " shake " + p[1] + " " + p[2] + "\n");
				} else {
					out.append(t + " cmd " + c + "\n");
				}
			} else if (e.job() != null) {
				out.append(t + " stage\n");
				dump(e.job().get(), out, asked);
			} else if (e.act() instanceof Plan.Shove a) {
				out.append(String.format(java.util.Locale.ROOT, "%s shove %.3f %.3f %.3f %.3f %.3f %.3f\n", t, a.fx(), a.fy(), a.fz(), a.out(), a.up(), a.reach()));
			} else if (e.act() instanceof Plan.Table a) {
				out.append(t + " table " + a.words().length + " " + Long.toHexString(fnv(a.words())) + "\n");
			} else if (e.act() instanceof Plan.Words a) {
				out.append(t + " words " + a.index() + " " + a.words().length + " " + Long.toHexString(fnv(a.words())) + "\n");
			} else if (e.act() instanceof Plan.Survey a) {
				asked[0] = a.xz();
				out.append(t + " survey " + a.xz().length / 2 + " " + Long.toHexString(fnv(a.xz())) + "\n");
			}
		}
	}

	static void plans(Path f) throws Exception {
		String[] rust = Files.readString(f).split("== case ");
		double[][] mes = {{10.5, 66.0, 450.0}, {10.5, 66.0, 450.0}, {12.0, 70.0, 20.0}, {-600.0, 90.0, 300.0}, {10.5, 66.0, 1200.0}, {10.5, 66.0, 2500.0}};
		boolean[] alt = {false, true, false, false, true, false};
		float[] seeds = {37f, 37f, 411f, 5f, 777f, 123f};
		for (int c = 0; c < mes.length; c++) {
			final int[][] asked = new int[1][];
			int[] tag = {1};
			var evs = NukePlan.plan(Laser.NUKE, 10, 64, -3, false, seeds[c], mes[c], alt[c], () -> tag[0]++, q -> asked[0] == null ? null : groundAt(asked[0]));
			StringBuilder sb = new StringBuilder();
			dump(evs, sb, asked);
			String[] mine = sb.toString().split("\n");
			String[] theirs = rust[c + 1].substring(rust[c + 1].indexOf('\n') + 1).split("\n");
			int diffs = 0;
			for (int i = 0; i < Math.max(mine.length, theirs.length); i++) {
				String m = i < mine.length ? mine[i] : "<none>", r = i < theirs.length ? theirs[i] : "<none>";
				if (!same(m, r)) {
					if (diffs++ < 6) {
						System.out.println("case " + c + " line " + i + "\n  java: " + m + "\n  rust: " + r);
					}
				}
			}
			System.out.println("case " + c + ": " + theirs.length + " lines, " + diffs + " differ");
			bad += diffs;
		}
	}

	/** Lines equal, numbers within what the Java side's printing keeps (shakes two decimals, sounds' pitch two). */
	static boolean same(String a, String b) {
		if (a.equals(b)) {
			return true;
		}
		String[] x = a.split(" "), y = b.split(" ");
		if (x.length != y.length || !x[1].equals(y[1]) || !(x[1].equals("shake") || x[1].equals("sound") || x[1].equals("shove"))) {
			return false;
		}
		for (int i = 0; i < x.length; i++) {
			if (!x[i].equals(y[i])) {
				try {
					double u = Double.parseDouble(x[i]), v = Double.parseDouble(y[i]);
					double tol = i == 0 ? 0.0011 : x[1].equals("shake") ? 0.0051 : 0.0011;
					if (Math.abs(u - v) > tol) {
						return false;
					}
				} catch (NumberFormatException e) {
					return false;
				}
			}
		}
		return true;
	}
}
