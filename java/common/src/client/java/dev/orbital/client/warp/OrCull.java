package dev.orbital.client.warp;

import dev.orbital.orrery.OrGeo;
import dev.orbital.orrery.OrReach;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;

/**
 * Where the Orrery's world warp can move land from, and where the islands are, for the culling (job D2a, 2026-12-10).
 *
 * <p>The warp (shaders/warp/orrery_*.glsl: {@code orr_island}) tears the land of one disc round the target's column into islands and
 * leaves every other vertex where it is. So the rest of the world is culled as with no warp, by where it is ({@link WarpCull}: the
 * frustum, the faces turned away). The disc's own sections are the zone: the island that takes a section's land can be anywhere (up
 * to a hundred blocks off the ground and a hundred and fifty out), so
 * <ul>
 * <li>{@code disc}: every section of the disc is drawn whatever the frustum says, all its faces;</li>
 * <li>{@code posed} (the default): a section of the disc is drawn when an island that takes land from it ({@link OrReach#maskOf}) has its
 * posed ball (its pivot where the warp's data puts it now, as far as the box's farthest corner was from the pivot) in the view, and
 * otherwise as the game's frustum says by where it lies (the land that stays: the crack walls, what lies under an island's base). The
 * frustum is the live one of whoever asks (the game's octree, Sodium's viewport), so there is no lag behind the camera.</li>
 * </ul>
 *
 * <p>Both cull by a frustum computed when the graph is built (the game's, Sodium's), and neither builds it again while the camera
 * stands still, though the islands fly. {@code frame} (each frame, at the clock the warp's data is for) works out how far each island's
 * posed place is from the view, in steps of {@link #Q} blocks, and has them cull again ({@code WorldWarp.recull}) when one changes step:
 * a ball is asked with {@link #SLACK} (more than a step) added, so land that was left out while an island was a step farther is
 * never one that the island's step now shows.
 *
 * <p>Occlusion (cave) culling stays off while any warp is on ({@code CameraMixin}, {@code SodiumWorldRendererMixin}): the islands'
 * undersides are sections deep under the ground that the game's graph, built from the land where it lay, cannot reach from the camera.
 *
 * <p>{@code -Dorbital.orrery.cull=off} leaves the zone out (nothing is culled while the Orrery's warp is on, as before this job),
 * {@code =disc} the posed rule: for comparing.
 */
public final class OrCull {
	private OrCull() {}

	/** The disc's radius, blocks: orr_island's {@code dot(rel.xz, rel.xz) > 9604.0} (98 squared), from the middle of the target's column. */
	public static final double DISC_R = OrReach.DISC_R;
	/** Room beyond it, blocks (a section's box is padded by {@link WarpCull} and Sodium already: this is for the half block). */
	static final double ROOM = 2.0;
	/** Added to the radius of every ball asked of a frustum: more than {@link #Q}, and room for the frustums' small differences. */
	public static final double SLACK = 6.0;
	/** The step the islands' distance to the view is told in, blocks. */
	static final double Q = 3.0;

	private static final int OFF = 0, DISC = 1, POSED = 2, NAIVE = 3;
	private static volatile int mode = modeOf(System.getProperty("orbital.orrery.cull"));
	/**
	 * TEST ONLY: whether a step of an island's distance to the view has the culling run again ({@code -Dorbital.orrery.cull.trigger=off}: not, a
	 * control for the sweep test: the eye still and the islands flying, the land of an island that comes into view is then left out).
	 */
	private static volatile boolean trigger = !"off".equals(System.getProperty("orbital.orrery.cull.trigger"));
	private static volatile int asked;

	/** How many times the culling has been asked to run again for an island's step (this session; for the sweep test's report). */
	public static int asks() {
		return asked;
	}

	private static int modeOf(String s) {
		return "off".equals(s) ? OFF : "disc".equals(s) ? DISC : POSED;
	}

	/** The disc's middle (the target column's block middle), or NaN when no Orrery is on. */
	private static volatile double mx = Double.NaN, mz = Double.NaN;
	/** The islands' columns, sampled once the strike is announced (async), then with the pivots (the land read); null until each. */
	private static volatile CompletableFuture<OrReach> masks;
	private static volatile OrReach reach;
	/** The posed pivots (world x, y, z three an island), from the warp's data each frame. */
	private static volatile double[] posed;
	private static int[] bins;
	private static OrGeo geoOf;

	/** An Orrery begins: its warp's zone given to {@link WarpCull} (after {@code WorldWarp.set}, which clears it). Render thread. */
	public static void begin(OrGeo geo) {
		mx = geo.origin[0] + 0.5;
		mz = geo.origin[2] + 0.5;
		reach = null;
		posed = null;
		bins = null;
		geoOf = geo;
		masks = mode == POSED ? CompletableFuture.supplyAsync(() -> OrReach.of(geo)) : null;
		apply();
	}

	/** The strike's land is known (the pivots' heights): the finer rule can be given once the columns are sampled. Render thread. */
	public static void land(OrGeo geo) {
		CompletableFuture<OrReach> m = masks;
		if (m == null || geo != geoOf) {
			return;
		}
		if (m.isDone() && !m.isCompletedExceptionally()) {
			OrReach r = m.join().withPivots(geo);
			reach = r;
			apply();
		}
	}

	/** The strike's land, as it comes in (again), and the columns not yet sampled: asked again at each frame until they are. */
	public static void ready(OrGeo geo) {
		if (reach == null && mode == POSED) {
			land(geo);
		}
	}

	/** The Orrery's strike is over, stopped or replaced. */
	public static void end() {
		mx = mz = Double.NaN;
		reach = null;
		posed = null;
		bins = null;
		geoOf = null;
		masks = null;
	}

	/** TEST ONLY: the zone on or off (0 off, 1 disc, 2 posed, 3 a control that leaves the disc out of the zone) while a strike is on: the picture with the culling and without it. */
	public static void setMode(int m) {
		mode = m;
		if (m == POSED && masks == null && geoOf != null) {
			OrGeo g = geoOf;
			masks = CompletableFuture.supplyAsync(() -> OrReach.of(g));
		}
		apply();
	}

	public static int mode() {
		return mode;
	}

	private static void apply() {
		if (Double.isNaN(mx)) {
			return;
		}
		if (mode == OFF) {
			WarpCull.clear();
			return;
		}
		if (mode == NAIVE) {
			// (TEST ONLY, a control: a zone of nothing, so the land is culled by where it lies as with no warp, and the islands lose what their home is out of view for)
			WarpCull.zone(new double[] {mx, mz, 0.0}, null, null);
			return;
		}
		WarpCull.zone(new double[] {mx, mz, DISC_R + ROOM}, null, null);
		OrReach r = reach;
		WarpCull.finer(mode == POSED && r != null ? FINER : null);
	}

	private static final WarpCull.Finer FINER = OrCull::mayShow;

	/** The finer rule: an island that takes land from the box may be in view (before the first frame's poses: yes). */
	private static boolean mayShow(double x0, double y0, double z0, double x1, double y1, double z1, OrReach.View view) {
		OrReach r = reach;
		double[] p = posed;
		return r == null || p == null || r.mayShow(x0, y0, z0, x1, y1, z1, p, view);
	}

	/**
	 * Each frame the warp is on, with the warp's data of the frame it is given for (the posed pivots in it) and the game's frustum
	 * ({@code view}: a ball in the world against it, grown by {@link #SLACK} by the caller): the islands' places published, and the culling
	 * asked to run again when one changed its step. Render thread.
	 */
	public static void frame(float[] warpData, OrReach.View view, double minY, double maxY) {
		OrReach r = reach;
		if (mode != POSED || r == null || warpData == null) {
			return;
		}
		try {
			double[] p = r.posedFrom(warpData);
			posed = p;
			if (view == null) {
				return;
			}
			int[] b = new int[OrGeo.OR_N];
			for (int i = 0; i < b.length; i++) {
				b[i] = bin(view, p[3 * i], p[3 * i + 1], p[3 * i + 2], r.widest(i, minY, maxY));
			}
			int[] was = bins;
			bins = b;
			if (was == null || !Arrays.equals(was, b)) {
				asked++;
				if (trigger) {
					WorldWarp.recull();
				}
			}
		} catch (Throwable t) {
			// (the frustum could not be asked: the whole disc is drawn from here, as the first rule has it)
			WorldWarp.failed("orcull", "the Orrery's culling could not ask the camera's frustum: its whole disc is drawn", t);
			mode = DISC;
			apply();
		}
	}

	/** How many steps of {@link #Q} from the centre to the view: the least k with a ball of k steps in it (0: the centre is), or past {@code widest}. */
	static int bin(OrReach.View view, double x, double y, double z, double widest) {
		int hi = (int) Math.ceil(widest / Q) + 1;
		if (!view.sees(x, y, z, (hi - 1) * Q)) {
			return hi;
		}
		int lo = 0;
		hi = hi - 1;
		while (lo < hi) {
			int mid = (lo + hi) >>> 1;
			if (view.sees(x, y, z, mid * Q)) {
				hi = mid;
			} else {
				lo = mid + 1;
			}
		}
		return lo;
	}
}
