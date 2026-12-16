package dev.orbital.orrery;

/**
 * Which islands take land from which part of the world, and the rule that says whether the world warp can show the land of a box of
 * the world in view (job D2a, the culling): the islands' <em>posed</em> bounds against the frustum, so land whose home lies off the screen
 * is still drawn while the island it flew to is on it, and land whose islands are all off the screen is left to the game's own culling
 * (by where it lies, as with no warp). Pure arithmetic: the client's frustum comes in as a {@link View}.
 *
 * <p>An island's land is the vertices of its Voronoi cell ({@code orr_island} in the warp's shader, {@link OrGeo#cell}): turned by the
 * island's pose about the island's pivot, so a vertex at {@code x} is at {@code c + R (x - p)} and never farther from the pivot's posed
 * place {@code c} than it was from the pivot {@code p}. A box of the world whose corners are at most {@code r} from {@code p} (the
 * farthest corner: the box is convex) therefore has all the land that any island takes from it inside the sphere of radius {@code r}
 * about {@code c}.
 *
 * <p>Which islands can take land from a box is a bit per island, kept for each chunk column of the disc ({@link #maskOf}), found by
 * sampling every vertex position of the column (every integer x and z of its closed 16 by 16 box, where the warp's vertices lie)
 * through {@link OrGeo#cell}, whatever the cell's edge (the warp leaves the vertices near an edge where they were: they stay in the
 * box's own culling by where they are, and the bit costs only a section drawn).
 *
 * <p><b>Owner: package D</b> (job D2a). Used by {@code client/warp/OrCull}.
 */
public final class OrReach {
	/** The frustum's answer, in world coordinates: whether a ball (x, y, z, r) may be in view (true: any doubt). Any thread. */
	@FunctionalInterface
	public interface View {
		boolean sees(double x, double y, double z, double r);
	}

	/** Room added to every ball, blocks: a block's own half, the vertices a block's model sets off its corner, and the view's rounding. */
	public static final double PAD = 2.5;
	/** The warp's disc, blocks from the target column's middle: {@code orr_island}'s 98 (its cells' coordinates are within about 6 of the world's). */
	public static final double DISC_R = 98.0;

	private final int cx0, cz0, n;
	private final int[] mask;
	/** The world's place of the middle of the origin's column, and one over the target block ({@code OrGeo.origin}). */
	public final double ox, oy, oz;
	/** Where each island's pivot lay, world x, y, z (three a island). */
	private final double[] pivot = new double[OrGeo.OR_N * 3];
	/** The lowest world y any land of island i lies at (its base less the deepest it hangs, and a block): nothing below it is taken. */
	private final double[] lowest = new double[OrGeo.OR_N];
	/** A box wider than this (blocks, any way) is a node of the culling's trees, not a section: the rule says only whether an island takes land from it. */
	public static final double BIG = 40.0;

	private OrReach(int cx0, int cz0, int n, int[] mask, double ox, double oy, double oz) {
		this.cx0 = cx0;
		this.cz0 = cz0;
		this.n = n;
		this.mask = mask;
		this.ox = ox;
		this.oy = oy;
		this.oz = oz;
	}

	/**
	 * Which islands take land from which chunk column: from the cells alone, so as soon as the geo exists and on any thread (some tens of
	 * thousands of {@link OrGeo#cell} calls). The pivots' heights are not known yet (they come with the land read: {@link #withPivots}).
	 */
	public static OrReach of(OrGeo geo) {
		double ox = geo.origin[0] + 0.5, oy = geo.origin[1], oz = geo.origin[2] + 0.5;
		int cx0 = (int) Math.floor((ox - DISC_R) / 16.0), cx1 = (int) Math.floor((ox + DISC_R) / 16.0);
		int cz0 = (int) Math.floor((oz - DISC_R) / 16.0), cz1 = (int) Math.floor((oz + DISC_R) / 16.0);
		int n = Math.max(cx1 - cx0, cz1 - cz0) + 1;
		int[] mask = new int[n * n];
		for (int cz = cz0; cz < cz0 + n; cz++) {
			for (int cx = cx0; cx < cx0 + n; cx++) {
				int m = 0;
				for (int z = cz * 16; z <= cz * 16 + 16; z++) {
					for (int x = cx * 16; x <= cx * 16 + 16; x++) {
						OrGeo.Cell c = geo.cell((float) (x - ox), (float) (z - oz));
						if (c != null) {
							m |= 1 << c.island();
						}
					}
				}
				mask[(cz - cz0) * n + (cx - cx0)] = m;
			}
		}
		return new OrReach(cx0, cz0, n, mask, ox, oy, oz);
	}

	/** This reach with the pivots as the land read gave the islands' depths ({@code geo.base}): a new one, the columns shared. */
	public OrReach withPivots(OrGeo geo) {
		OrReach r = new OrReach(cx0, cz0, n, mask, ox, oy, oz);
		for (int i = 0; i < OrGeo.OR_N; i++) {
			float[] p = geo.pivot(i);
			r.pivot[3 * i] = ox + p[0];
			r.pivot[3 * i + 1] = oy + p[1];
			r.pivot[3 * i + 2] = oz + p[2];
			// (OrGeo.bottom: base less OR_BULGE (12) and 3 of noise, and one for the shader's `bottom - 1`)
			r.lowest[i] = oy + geo.base[i] - OrGeo.OR_BULGE - 3.0f - 1.0f - 0.5f;
		}
		return r;
	}

	/** The islands that can take land from the box (x0..x1, z0..z1, any height), a bit each: 0 outside the disc. */
	public int maskOf(double x0, double z0, double x1, double z1) {
		int ax = Math.max((int) Math.floor(x0 / 16.0), cx0), bx = Math.min((int) Math.floor(x1 / 16.0), cx0 + n - 1);
		int az = Math.max((int) Math.floor(z0 / 16.0), cz0), bz = Math.min((int) Math.floor(z1 / 16.0), cz0 + n - 1);
		int m = 0;
		for (int cz = az; cz <= bz; cz++) {
			for (int cx = ax; cx <= bx; cx++) {
				m |= mask[(cz - cz0) * n + (cx - cx0)];
			}
		}
		return m;
	}

	/** Where island i's pivot lay: world x (0), y (1) or z (2). */
	public double pivot(int i, int axis) {
		return pivot[3 * i + axis];
	}

	/**
	 * The farthest any point of the box is from island i's pivot as it lay (the box cut off below the lowest land the island has, a box
	 * wholly below it having none: -1), plus {@link #PAD}: the radius of the ball about its posed pivot that holds the box's land.
	 */
	public double radius(int i, double x0, double y0, double z0, double x1, double y1, double z1) {
		if (y1 < lowest[i]) {
			return -1.0;
		}
		y0 = Math.max(y0, lowest[i]);
		double dx = Math.max(Math.abs(x0 - pivot[3 * i]), Math.abs(x1 - pivot[3 * i]));
		double dy = Math.max(Math.abs(y0 - pivot[3 * i + 1]), Math.abs(y1 - pivot[3 * i + 1]));
		double dz = Math.max(Math.abs(z0 - pivot[3 * i + 2]), Math.abs(z1 - pivot[3 * i + 2]));
		return Math.sqrt(dx * dx + dy * dy + dz * dz) + PAD;
	}

	/**
	 * Whether the warp may show land of the box in view: some island that can take land from it has its posed ball (the pivot at
	 * {@code posed}, world x, y, z three an island, the radius of {@link #radius}) in {@code view}. False for a box outside the disc. A box
	 * wider than {@link #BIG} (a node of the culling's trees): true when any island takes land from it, whatever the view says.
	 */
	public boolean mayShow(double x0, double y0, double z0, double x1, double y1, double z1, double[] posed, View view) {
		boolean big = x1 - x0 > BIG || y1 - y0 > BIG || z1 - z0 > BIG;
		int m = maskOf(x0, z0, x1, z1);
		while (m != 0) {
			int i = Integer.numberOfTrailingZeros(m);
			m &= m - 1;
			double rad = radius(i, x0, y0, z0, x1, y1, z1);
			if (rad < 0.0) {
				continue;
			}
			if (big || view.sees(posed[3 * i], posed[3 * i + 1], posed[3 * i + 2], rad)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Where each island's pivot is now, in the world: from {@link OrGeo#warpData} (twelve floats an island, its pivot's place from the
	 * origin at 4, 5 and 6): world x, y, z three an island, the posed pivots {@link #mayShow} takes.
	 */
	public double[] posedFrom(float[] warpData) {
		double[] out = new double[OrGeo.OR_N * 3];
		for (int i = 0; i < OrGeo.OR_N; i++) {
			out[3 * i] = ox + warpData[12 * i + 4];
			out[3 * i + 1] = oy + warpData[12 * i + 5];
			out[3 * i + 2] = oz + warpData[12 * i + 6];
		}
		return out;
	}

	/** The largest ball radius {@link #mayShow} asks of a view for island i (a box of at most {@link #BIG} at the world's lowest and highest {@code lo}, {@code hi}). */
	public double widest(int i, double lo, double hi) {
		double reach = DISC_R + BIG, bottom = Math.max(lo, lowest[i]);
		double dy = Math.max(Math.abs(bottom - pivot[3 * i + 1]), Math.abs(hi + BIG - pivot[3 * i + 1]));
		return Math.sqrt(2.0 * reach * reach + dy * dy) + PAD;
	}
}
