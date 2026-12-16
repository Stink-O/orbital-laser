package dev.orbital.crystalbloom;

import static dev.orbital.crystalbloom.CbGeo.CRACKS;
import static dev.orbital.crystalbloom.CbGeo.LAND_SCALE;
import static dev.orbital.crystalbloom.CbGeo.N;
import static dev.orbital.crystalbloom.CbGeo.WEDGE;
import static dev.orbital.crystalbloom.CbGeo.WEDGE_K;
import static dev.orbital.crystalbloom.CbUtil.h3;
import static dev.orbital.util.RustMath.mh;

import dev.orbital.crystalbloom.CbChunk.Plane;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * What the pass reads of the spires and their pieces (crystalbloom.wgsl's CB_TAB on; crystal.rs's `cb_table`): everything about
 * them that is the same for every pixel and every frame of a strike (where they stand, their shapes, their breaks, the pieces'
 * cuts, throws and spins), worked out once and given as the table the strike starts with (`Plan.Table`), so the pass reads it
 * rather than hashing it all again for every pixel. The words under CB_TAB are the pieces' landings (`Plan.Words`, one a
 * piece: the pass's cb_drop). Keep the layout in step with the pass's CB_* offsets.
 *
 * Offsets (words): CB_TAB 1024 the count of pieces, then the fissures (heading and length, from +1), CB_ORB (+32) the 32
 * orbiting shards, CB_SPB (+128) the spires, CB_SPW (96) words each, CB_PCB after them the pieces, CB_PCW (32) words each.
 */
public final class CbTable {
	private CbTable() {}

	public static final int CB_TAB = 1024;
	public static final int CB_ORB = CB_TAB + 32;
	public static final int CB_SPB = CB_TAB + 128;
	public static final int CB_SPW = 96;
	public static final int CB_PCB = CB_SPB + N * CB_SPW;
	public static final int CB_PCW = 32;

	private static void put(int[] w, int at, double... v) {
		for (int j = 0; j < v.length; j++) {
			w[at + j] = Float.floatToRawIntBits((float) v[j]);
		}
	}

	/** The table for shader seed `seed` (all of it, from word 0: the words under CB_TAB are zero until the pieces' landings are set). */
	public static int[] table(float seed) {
		List<CbChunk> chunks = CbChunk.chunks(seed);
		int[] w = new int[CB_PCB + chunks.size() * CB_PCW];
		w[CB_TAB] = chunks.size();
		// (the fissures: heading and length)
		for (int i = 0; i < CRACKS; i++) {
			double[] c = CbGeo.crack(i, seed);
			put(w, CB_TAB + 1 + i * 2, c[0], c[1]);
		}
		int s = RustMath.u32(seed);
		// (the shards orbiting them as they resonate: strike.wgsl's pcg3d(j, 911, seed))
		for (int j = 0; j < 32; j++) {
			put(w, CB_ORB + j * 3, h3(j, 911, s));
		}
		for (int i = 0; i < N; i++) {
			int b = CB_SPB + i * CB_SPW;
			double[] p = CbGeo.place(i, seed);
			double[] f = CbGeo.form(i, seed, p);
			double[] br = CbGeo.brk(i, seed, p[3]);
			double hue = CbGeo.hue(i, seed, p);
			double[] a = {StrictMath.sin(f[1]) * StrictMath.cos(f[2]), StrictMath.cos(f[1]), StrictMath.sin(f[1]) * StrictMath.sin(f[2])};
			double[][] fr = CbGeo.frame(a, f[3]);
			put(w, b, p);
			put(w, b + 4, f);
			put(w, b + 8, br[0], 0.0, br[1], br[2]);
			put(w, b + 12, hue, mh(i, s, 24), (mh(i, s, 21) - 0.5) * 0.7, (mh(i, s, 22) - 0.5) * 0.7);
			put(w, b + 22, a);
			put(w, b + 25, fr[0]);
			put(w, b + 28, fr[1]);
			int first = 0, count = 0;
			boolean found = false;
			for (int k = 0; k < chunks.size(); k++) {
				if (chunks.get(k).id / 16 == i) {
					if (!found) {
						first = k;
						found = true;
					}
					count++;
				}
			}
			w[b + 31] = first;
			w[b + 32] = count;
			// (its two beams of prism light: strike.wgsl's cb_h3(i * 2 + b, 601))
			for (int k = 0; k < 2; k++) {
				put(w, b + 33 + k * 3, h3(i * 2 + k, 601, s));
			}
			// (its faces as it stands when they burst, for its pieces)
			Plane[] faces = CbChunk.facesOf(i, seed, p, f);
			for (int k = 0; k < faces.length; k++) {
				double[] n = faces[k].n();
				put(w, b + 40 + k * 4, n[0], n[1], n[2], faces[k].w());
			}
		}
		for (int n = 0; n < chunks.size(); n++) {
			CbChunk c = chunks.get(n);
			int b = CB_PCB + n * CB_PCW;
			put(w, b, c.c0);
			w[b + 3] = c.id;
			put(w, b + 4, c.v[0], c.v[1], c.v[2], c.tl);
			put(w, b + 8, c.spinAxis[0], c.spinAxis[1], c.spinAxis[2], c.spinRate);
			for (int k = 0; k < c.cuts.length; k++) {
				double[] nn = c.cuts[k].n();
				put(w, b + 12 + k * 4, nn[0], nn[1], nn[2], c.cuts[k].w());
			}
			// (how far it may be driven in when it comes down, CbChunk.restAt's hv and wedge)
			double ay = CbChunk.rotAxis(c.a, c.spinAxis, c.spinRate * c.tl)[1];
			double hv = 0.5 * LAND_SCALE * (c.len * Math.abs(ay) + 2.0 * c.wid * Math.sqrt(Math.max(1.0 - ay * ay, 0.0)));
			double lw = c.len + c.wid;
			put(w, b + 24, c.tp, c.len, c.wid, 0.62 * c.len + 1.1 * c.wid + 2.0, hv, WEDGE + WEDGE_K * (lw * lw));
			w[b + 31] = c.id / 16;
		}
		return w;
	}
}
