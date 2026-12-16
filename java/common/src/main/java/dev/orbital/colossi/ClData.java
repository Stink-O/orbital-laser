package dev.orbital.colossi;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The Colossi's packed data, read once from the mod's resources (strike/colossi.rs's `VIEW` and `STATUES`, made by the Rust
 * repo's tools/colossi_assets.py): the meshes the pass draws (`colossi_view.bin`, the start of its table) and the five broken
 * statues as blocks (`colossi_statues.bin`).
 */
final class ClData {
	private ClData() {}

	private static volatile int[] view;
	private static volatile List<Statue> statues;

	private static byte[] read(String name) {
		try (InputStream in = ClData.class.getResourceAsStream("/assets/orbitallaser/data/" + name)) {
			if (in == null) {
				throw new IllegalStateException("missing " + name);
			}
			return in.readAllBytes();
		} catch (IOException e) {
			throw new IllegalStateException("could not read " + name, e);
		}
	}

	/** view.bin as words (little-endian). */
	static int[] view() {
		int[] v = view;
		if (v == null) {
			synchronized (ClData.class) {
				if (view == null) {
					byte[] b = read("colossi_view.bin");
					int[] w = new int[b.length / 4];
					ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(w);
					view = w;
				}
				v = view;
			}
		}
		return v;
	}

	/** Word i of view.bin as a float (as f64, the Rust's `pose::word`). */
	static double word(int i) {
		return Float.intBitsToFloat(view()[i]);
	}

	/** One of the five giants as the assets tool packed it (colossi.rs's `Statue`). */
	static final class Statue {
		int design;
		boolean mirror;
		int height;
		int seed;
		/** The converter's yaw in radians. */
		float yaw;
		int[] grid = new int[3];
		int cuts;
		float[] spec = new float[4];
		float[] b = new float[3];
		int[] pgrid = new int[3];
		int[] pshift = new int[3];
		float[] pose = new float[15];
		String[] palette;
		/** Runs of (palette index u8, length u32), five bytes each, in x + z X + y X Z order. */
		byte[] file;
		int runs0;
		int nruns;

		int runId(int i) {
			return file[runs0 + 5 * i] & 0xFF;
		}

		int runLen(int i) {
			int o = runs0 + 5 * i + 1;
			return (file[o] & 0xFF) | (file[o + 1] & 0xFF) << 8 | (file[o + 2] & 0xFF) << 16 | (file[o + 3] & 0xFF) << 24;
		}

		/**
		 * The blocks as cells, packed (column x + z X, y, palette index) in the order the runs give them (y rising): colossi.rs's
		 * `cells`.
		 */
		Cells cells() {
			int xs = pgrid[0], zs = pgrid[2];
			int layer = xs * zs;
			int n = 0;
			for (int k = 0; k < nruns; k++) {
				if (runId(k) != 0) {
					n += runLen(k);
				}
			}
			int[] col = new int[n];
			short[] y = new short[n];
			byte[] id = new byte[n];
			int at = 0;
			long pos = 0;
			for (int k = 0; k < nruns; k++) {
				int i = runId(k);
				long len = runLen(k) & 0xFFFFFFFFL;
				if (i != 0) {
					for (long p = pos; p < pos + len; p++) {
						col[at] = (int) (p % layer);
						y[at] = (short) (p / layer);
						id[at] = (byte) i;
						at++;
					}
				}
				pos += len;
			}
			ClUtil.Meter.spend(30L * n + 40L * nruns);
			return new Cells(col, y, id);
		}
	}

	/** A statue's blocks: column, y, palette index (colossi.rs's `Cells`). */
	record Cells(int[] col, short[] y, byte[] id) {
		int size() {
			return col.length;
		}

		/**
		 * The blocks by chunk column, for a statue whose grid's corner is at (ox, oz) and `xs` wide, `zs` deep: a stable counting
		 * sort, then each chunk's cells, the chunk with the highest block first (colossi.rs's `by_chunk`).
		 */
		Cols byChunk(int ox, int oz, int xs, int zs) {
			int cx0 = ox >> 4, cz0 = oz >> 4;
			int ncx = ((ox + xs - 1) >> 4) - cx0 + 1;
			int ncz = ((oz + zs - 1) >> 4) - cz0 + 1;
			int nk = ncx * ncz * 256;
			int n = col.length;
			int[] keys = new int[n];
			int[] start = new int[nk + 1];
			for (int i = 0; i < n; i++) {
				int c = col[i];
				int x = ox + c % xs, z = oz + c / xs;
				int k = (((x >> 4) - cx0) + ((z >> 4) - cz0) * ncx) * 256 + (x & 15) + (z & 15) * 16;
				keys[i] = k;
				start[k + 1]++;
			}
			for (int k = 0; k < nk; k++) {
				start[k + 1] += start[k];
			}
			int[] at = start.clone();
			int[] vc = new int[n];
			short[] vy = new short[n];
			byte[] vi = new byte[n];
			for (int i = 0; i < n; i++) {
				int p = at[keys[i]]++;
				vc[p] = col[i];
				vy[p] = y[i];
				vi[p] = id[i];
			}
			List<int[]> groups = new ArrayList<>();
			for (int ci = 0; ci < ncx * ncz; ci++) {
				int a = start[ci * 256], z = start[ci * 256 + 256];
				if (z > a) {
					int top = 0;
					for (int i = a; i < z; i++) {
						top = Math.max(top, vy[i] & 0xFFFF);
					}
					groups.add(new int[] {top, a, z});
				}
			}
			// (stable: chunks with the same highest block keep their order)
			groups.sort((p, q) -> Integer.compare(q[0], p[0]));
			ClUtil.Meter.spend(180L * n + 8L * nk);
			int[][] g = new int[groups.size()][];
			for (int i = 0; i < g.length; i++) {
				g[i] = new int[] {groups.get(i)[1], groups.get(i)[2]};
			}
			return new Cols(vc, vy, vi, g);
		}
	}

	/** A statue's blocks sorted for the world (colossi.rs's `Cols`): each group a chunk column's cells, a..z. */
	record Cols(int[] col, short[] y, byte[] id, int[][] groups) {}

	private static final class Reader {
		final byte[] b;
		int at;

		Reader(byte[] b) {
			this.b = b;
		}

		int u8() {
			return b[at++] & 0xFF;
		}

		int u16() {
			int v = (b[at] & 0xFF) | (b[at + 1] & 0xFF) << 8;
			at += 2;
			return v;
		}

		int u32() {
			int v = (b[at] & 0xFF) | (b[at + 1] & 0xFF) << 8 | (b[at + 2] & 0xFF) << 16 | (b[at + 3] & 0xFF) << 24;
			at += 4;
			return v;
		}

		float f32() {
			return Float.intBitsToFloat(u32());
		}
	}

	/** The five statues, read once. */
	static List<Statue> statues() {
		List<Statue> s = statues;
		if (s == null) {
			synchronized (ClData.class) {
				if (statues == null) {
					statues = load(read("colossi_statues.bin"));
				}
				s = statues;
			}
		}
		return s;
	}

	private static List<Statue> load(byte[] file) {
		Reader r = new Reader(file);
		if (!Arrays.equals(Arrays.copyOfRange(file, 0, 4), "CLST".getBytes(StandardCharsets.US_ASCII))) {
			throw new IllegalStateException("colossi_statues.bin: not a statues file");
		}
		r.at = 4;
		int n = r.u32();
		List<Statue> out = new ArrayList<>();
		for (int k = 0; k < n; k++) {
			Statue st = new Statue();
			st.design = r.u8();
			st.mirror = r.u8() != 0;
			st.height = r.u16();
			st.seed = r.u32();
			float yaw = r.f32();
			int npal = r.u16();
			st.grid = new int[] {r.u16(), r.u16(), r.u16()};
			st.cuts = r.u16();
			st.spec = new float[] {r.f32(), r.f32(), r.f32(), r.f32()};
			r.f32();
			st.b = new float[] {r.f32(), r.f32(), r.f32()};
			st.pgrid = new int[] {r.u16(), r.u16(), r.u16()};
			st.pshift = new int[] {(short) r.u16(), (short) r.u16(), (short) r.u16()};
			for (int i = 0; i < 15; i++) {
				st.pose[i] = r.f32();
			}
			st.palette = new String[npal];
			for (int i = 0; i < npal; i++) {
				int l = r.u8();
				st.palette[i] = new String(file, r.at, l, StandardCharsets.UTF_8).intern();
				r.at += l;
			}
			int m = r.u32();
			st.file = file;
			st.runs0 = r.at;
			st.nruns = m;
			r.at += 5 * m;
			// (Rust's f32::to_radians)
			st.yaw = yaw * ((float) Math.PI / 180.0f);
			out.add(st);
		}
		return out;
	}

	/** A design's rig, read from the packed meshes (colossi.rs's `pose::Rig`): its 15 joints, and the hammer's extent. */
	record Rig(double[][] j, double[] hammerExt) {
		static final Rig[] CACHE = new Rig[2];

		static Rig read(int design) {
			Rig r = CACHE[design];
			if (r == null) {
				int base = ClGeo.RIG0 + ClGeo.RIGS * design;
				double[][] j = new double[15][];
				for (int n = 0; n < 15; n++) {
					j[n] = new double[] {word(base + 3 * n), word(base + 3 * n + 1), word(base + 3 * n + 2)};
				}
				int hb = ClGeo.MESH0 + 16 * 26;
				r = new Rig(j, new double[] {word(hb + 7), word(hb + 8), word(hb + 9)});
				CACHE[design] = r;
			}
			return r;
		}
	}
}
