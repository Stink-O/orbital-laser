package dev.orbital.supervolcano;

/**
 * The land's height round the vent as the world last gave it (from the vent's ground), for the land's work: volcano.rs's `Hf`.
 * Filled by VolcanoPlan's height stage, read by the sounds, the mount, the plates and the land (all on the server thread).
 */
public final class VcHf {
	private int n;
	private double reach;
	private float[] h = new float[0];

	/** The heights as the survey gave them (null: not loaded), the missing ones as the mean. */
	public void set(Double[] heights, double reach) {
		double sum = 0.0, cnt = 0.0;
		for (Double d : heights) {
			if (d != null) {
				sum += d;
				cnt += 1.0;
			}
		}
		double guess = cnt > 0.0 ? sum / cnt : 0.0;
		this.n = VolcanoPlan.VC_HN;
		this.reach = reach;
		this.h = new float[heights.length];
		for (int i = 0; i < heights.length; i++) {
			h[i] = (float) (heights[i] == null ? guess : heights[i]);
		}
	}

	/** The height at (x, z) from the vent, smoothly between the cells. */
	public double at(double x, double z) {
		if (n < 2) {
			return 0.0;
		}
		double step = 2.0 * reach / (n - 1);
		double fi = Math.min(Math.max((x + reach) / step, 0.0), (n - 1) - 0.001);
		double fk = Math.min(Math.max((z + reach) / step, 0.0), (n - 1) - 0.001);
		int i = (int) fi, k = (int) fk;
		double u = fi - i, v = fk - k;
		int c = k * n + i;
		return ((double) h[c] * (1.0 - u) + (double) h[c + 1] * u) * (1.0 - v)
				+ ((double) h[c + n] * (1.0 - u) + (double) h[c + n + 1] * u) * v;
	}

	/** The highest the land's cells stand round (x, z). */
	public double maxNear(double x, double z) {
		if (n < 2) {
			return 0.0;
		}
		double step = 2.0 * reach / (n - 1);
		int i = Math.min(Math.max((int) ((x + reach) / step), 1), n - 3);
		int k = Math.min(Math.max((int) ((z + reach) / step), 1), n - 3);
		double m = -Double.MAX_VALUE;
		for (int j = k - 1; j <= k + 2; j++) {
			for (int l = i - 1; l <= i + 2; l++) {
				m = Math.max(m, h[j * n + l]);
			}
		}
		return m;
	}
}
