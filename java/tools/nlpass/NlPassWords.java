import dev.orbital.naughtylist.*;
import dev.orbital.payload.PlTable;
import java.io.PrintWriter;
import java.util.Locale;

/** The Naughty List's words for tools/preview.py: DIR SEED DIST HILLS T... writes DIR/data.txt and, a moment each, DIR/t/T.txt (what NlClient.live gives). */
public class NlPassWords {
	static void words(String file, int[] w, int from, int to) throws Exception {
		try (PrintWriter o = new PrintWriter(file)) {
			for (int i = from; i < to; i++) {
				if (w[i] != 0) {
					o.println(i + " " + Integer.toUnsignedString(w[i]) + "u");
				}
			}
		}
	}

	static void put(int[] w, int i, double... v) {
		for (int k = 0; k < v.length; k++) {
			w[i + k] = Float.floatToRawIntBits((float) v[k]);
		}
	}

	static double lin(int c) {
		double v = c / 255.0;
		return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
	}

	public static void main(String[] a) throws Exception {
		float seed = Float.parseFloat(a[1]);
		double dist = Double.parseDouble(a[2]), hills = Double.parseDouble(a[3]);
		NlGeo.Height land = (x, z) -> hills * (0.5 * Math.sin(x * 0.045 + 0.7) * Math.cos(z * 0.038) + 0.5 * Math.sin(x * 0.013 - z * 0.017));
		double[] me = {0, land.at(0, dist), dist};
		NlGeo g = new NlGeo(seed, me, null);
		int[] w = NlTable.table(g, seed);
		double reach = NlTable.hfReach(dist);
		int[] xz = PlTable.hfColumns(0, 0, reach);
		Double[] h = new Double[xz.length / 2];
		for (int i = 0; i < h.length; i++) {
			h[i] = land.at(xz[2 * i], xz[2 * i + 1]);
		}
		int[] hf = dev.orbital.payload.PlTable.hfWords(h, reach);
		System.arraycopy(hf, 0, w, NlTable.HF, hf.length);
		float[] throwY = new float[NlClock.THROWS.length];
		for (int i = 0; i < throwY.length; i++) {
			double[] p = g.lands(i);
			throwY[i] = (float) land.at(p[0], p[1]);
			put(w, NlWords.THROW_Y + i, throwY[i]);
		}
		words(a[0] + "/data.txt", w, 0, w.length);
		NlCast c = new NlCast(new NlMotion(g));
		for (int n = 4; n < a.length; n++) {
			float t = Float.parseFloat(a[n]);
			int[] v = new int[NlWords.THROW_Y];
			c.pose(Math.min(t, NlClock.LEN), throwY);
			put(v, NlWords.SLEIGH, c.furnace[0], c.furnace[1], c.furnace[2], t < NlClock.GONE + 0.3 ? (0.5 + 0.8 * NlMotion.effort(t)) * NlClock.away(t) : 0);
			put(v, NlWords.REAL, 1);
			put(v, NlWords.LAST, c.lastAt[0], c.lastAt[1], c.lastAt[2], t < NlClock.HIT ? 15 : 0);
			float[] sl = c.motion.sleigh(Math.min(t, NlClock.GLINT));
			put(v, NlWords.STARW, sl[0], sl[1], sl[2], NlClock.glint(t));
			for (int i = 0; i < NlBeams.DEER; i++) {
				int o = NlWords.BEAM + i * NlWords.BEAM_W, run = 0;
				double[] to = NlBeams.at(g, i, t);
				for (int k = 1; k < 3; k++) {
					run = t > (NlClock.RUNS[k - 1][1] + NlClock.RUNS[k][0]) / 2 + 0.6f ? k : run;
				}
				NlBeams.Cut cut = NlBeams.cut(g, run, i);
				int rgb = NlBeams.COLOUR[run][i];
				double[] f = c.from[i];
				if (to == null) {
					put(v, o, f[0], f[1], f[2], 0, f[0], 0, f[2], cut.width());
				} else {
					put(v, o, f[0], f[1], f[2], to[2], to[0], land.at(to[0], to[1]), to[1], cut.width());
				}
				put(v, o + 8, lin(rgb >> 16 & 255), lin(rgb >> 8 & 255), lin(rgb & 255), c.charge[i]);
			}
			for (int i = 0; i < NlClock.THROWS.length; i++) {
				double[] p = c.thrownAt(i);
				boolean there = p != null && t >= NlClock.THROWS[i][0] && t < NlClock.THROWS[i][1];
				put(v, NlWords.THROWN + i * NlWords.THROWN_W, there ? p[0] : 0, there ? p[1] : 0, there ? p[2] : 0, there ? 1 : 0);
			}
			words(a[0] + "/t/" + a[n] + ".txt", v, NlWords.SLEIGH, NlWords.THROW_Y);
		}
	}
}
