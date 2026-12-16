package dev.orbital.uplink;

import dev.orbital.uplink.Diagram.Extra;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/**
 * A footprint projected onto the target view (uplink/mod.rs's `Proj`, with `project`, `project_line`, `clip`, `squared` and
 * `rect_pieces`): the rim in blocks (tweened point by point), the rest in shares of the view's radius, cut at its edge. Made once
 * a laser from its {@link Diagram} footprint and kept ({@link #get}); UplinkState eases the hub's view towards the laser shown's,
 * and Uplink's target view (TargetView) draws it. Pure geometry: no state but the cache.
 */
public final class Proj {
	float[] rim;
	boolean shaft;
	float flattens, reach, you;
	final List<float[]> fills = new ArrayList<>();
	/** The filled shapes drawn piece by piece (Extra.Region): each one's pieces, and its outlines. */
	final List<List<float[]>> regionPieces = new ArrayList<>();
	final List<List<float[]>> regionLoops = new ArrayList<>();
	final List<float[]> lines = new ArrayList<>();
	final List<Boolean> linesClosed = new ArrayList<>();
	final List<float[]> rings = new ArrayList<>();
	final List<Boolean> ringsDashed = new ArrayList<>();
	final List<float[]> bands = new ArrayList<>();
	final List<float[]> wordsAt = new ArrayList<>();
	final List<String> words = new ArrayList<>();
	/** The view's reach these are projected for: drawn in a view reaching `e`, every share is times sqrt(ext / e). */
	float ext;

	private static final HashMap<String, Proj> ALL = new HashMap<>();

	/** Forget every laser's (Diagram.use: the other table). */
	static synchronized void forget() {
		ALL.clear();
	}

	/** A laser's, made once and kept. */
	public static synchronized Proj get(String key) {
		return ALL.computeIfAbsent(key, Proj::of);
	}

	static Proj of(String key) {
		Diagram.Footprint f = Diagram.footprint(key);
		float ext = Diagram.extent(key);
		Proj p = new Proj();
		p.rim = f.rim();
		p.shaft = f.shaft();
		p.flattens = f.flattens();
		p.reach = f.reach();
		p.you = f.you();
		p.ext = ext;
		for (Extra e : f.extras()) {
			switch (e) {
				case Extra.Fill fill -> {
					float[] pr = projectLine(fill.pts(), true, ext);
					for (int k = 0; k < pr.length; k += 2) {
						float d = Geo.hypot(pr[k], pr[k + 1]);
						if (d > 1f) {
							pr[k] /= d;
							pr[k + 1] /= d;
						}
					}
					p.fills.add(pr);
				}
				case Extra.Region rg -> {
					// (outlines of square steps, the Unloading's chunks: each step squared on the view, and the fill the
					// rectangles they close there, Horizon 0.5.20's `squared` and `rect_pieces`; any other, its pieces projected)
					List<float[]> parts = new ArrayList<>(), loops = new ArrayList<>();
					boolean square = true;
					for (float[] q : rg.loops()) {
						float[] sq = inside(squared(q, ext));
						loops.add(sq);
						for (int k = 0; k < sq.length; k += 2) {
							int j = (k + 2) % sq.length;
							square &= sq[k] == sq[j] || sq[k + 1] == sq[j + 1];
						}
					}
					if (square && !loops.isEmpty()) {
						parts.addAll(rectPieces(loops));
					} else {
						loops.clear();
						for (float[] q : rg.loops()) {
							loops.add(inside(projectLine(q, true, ext)));
						}
						for (float[] q : rg.pieces()) {
							parts.add(inside(projectLine(q, true, ext)));
						}
					}
					p.regionPieces.add(parts);
					p.regionLoops.add(loops);
				}
				case Extra.Line line -> {
					for (float[] piece : clip(projectLine(line.pts(), line.closed(), ext), line.closed())) {
						p.lines.add(piece);
						p.linesClosed.add(line.closed() && piece.length > line.pts().length);
					}
				}
				case Extra.Ring ring -> {
					float[] circle = new float[96];
					for (int k = 0; k < 48; k++) {
						float a = k / 48f * Geo.TAU;
						circle[2 * k] = ring.cx() + ring.r() * Geo.cos(a);
						circle[2 * k + 1] = ring.cy() + ring.r() * Geo.sin(a);
					}
					for (float[] piece : clip(projectLine(circle, true, ext), true)) {
						p.rings.add(piece);
						p.ringsDashed.add(ring.dashed());
					}
				}
				case Extra.Band band -> p.bands.add(new float[] {Math.min(Diagram.scaleIn(band.a(), ext), 1f), Math.min(Diagram.scaleIn(band.b(), ext), 1f)});
				case Extra.Word word -> {
					p.wordsAt.add(project(word.x(), word.y(), ext));
					p.words.add(word.word());
				}
			}
		}
		// (a footprint drawn square step by square step, the Unloading's chunks, is itself what it flattens: no round ring for that
		// over it, peeping out between its steps; the plate still says how far. Horizon 0.5.20's, uplink/mod.rs's Proj::of)
		if (!p.regionPieces.isEmpty()) {
			p.flattens = 0f;
		}
		return p;
	}

	/**
	 * A closed outline of square steps (every edge across or along, turning each corner) onto the view, each step one
	 * straight edge and still square there: each edge across at its two ends' projected heights' mean, each edge along at
	 * their mean across, each corner where its two edges meet (uplink/mod.rs's `squared`, Horizon 0.5.20). Any other
	 * outline: its corners projected.
	 */
	static float[] squared(float[] pts, float e) {
		int n = pts.length / 2;
		float[] p = new float[2 * n];
		for (int k = 0; k < n; k++) {
			float[] q = project(pts[2 * k], pts[2 * k + 1], e);
			p[2 * k] = q[0];
			p[2 * k + 1] = q[1];
		}
		boolean square = n >= 4 && n % 2 == 0;
		for (int k = 0; k < n && square; k++) {
			int j = (k + 1) % n, l = (k + 2) % n;
			boolean across = pts[2 * k + 1] == pts[2 * j + 1], next = pts[2 * j + 1] == pts[2 * l + 1];
			square = across != next && (across || pts[2 * k] == pts[2 * j]);
		}
		if (!square) {
			return p;
		}
		float[] level = new float[n];
		boolean[] across = new boolean[n];
		for (int k = 0; k < n; k++) {
			int j = (k + 1) % n;
			across[k] = pts[2 * k + 1] == pts[2 * j + 1];
			level[k] = across[k] ? (p[2 * k + 1] + p[2 * j + 1]) / 2f : (p[2 * k] + p[2 * j]) / 2f;
		}
		float[] out = new float[2 * n];
		for (int k = 0; k < n; k++) {
			int before = (k + n - 1) % n;
			out[2 * k] = across[k] ? level[before] : level[k];
			out[2 * k + 1] = across[k] ? level[k] : level[before];
		}
		return out;
	}

	/**
	 * The rectangles that fill closed outlines of square steps (even-odd), in slabs between each two heights a corner
	 * stands at, a span that runs on unchanged into the next slab kept in the same rectangle (`rect_pieces`).
	 */
	static List<float[]> rectPieces(List<float[]> loops) {
		List<float[]> along = new ArrayList<>();
		java.util.TreeSet<Float> ys = new java.util.TreeSet<>();
		for (float[] v : loops) {
			int n = v.length / 2;
			for (int k = 0; k < n; k++) {
				int j = (k + 1) % n;
				ys.add(v[2 * k + 1]);
				if (v[2 * k] == v[2 * j] && v[2 * k + 1] != v[2 * j + 1]) {
					along.add(new float[] {v[2 * k], Math.min(v[2 * k + 1], v[2 * j + 1]), Math.max(v[2 * k + 1], v[2 * j + 1])});
				}
			}
		}
		List<float[]> out = new ArrayList<>();
		List<float[]> open = new ArrayList<>(); // {x0, x1, from}
		Float[] y = ys.toArray(new Float[0]);
		for (int w = 0; w + 1 < y.length; w++) {
			float y0 = y[w], mid = (y[w] + y[w + 1]) / 2f;
			List<Float> xs = new ArrayList<>();
			for (float[] e : along) {
				if (e[1] < mid && e[2] > mid) {
					xs.add(e[0]);
				}
			}
			java.util.Collections.sort(xs);
			List<float[]> spans = new ArrayList<>();
			for (int k = 0; k + 1 < xs.size(); k += 2) {
				spans.add(new float[] {xs.get(k), xs.get(k + 1)});
			}
			List<float[]> still = new ArrayList<>();
			for (float[] o : open) {
				boolean on = spans.stream().anyMatch(sp -> sp[0] == o[0] && sp[1] == o[1]);
				if (on) {
					still.add(o);
				} else {
					out.add(new float[] {o[0], o[2], o[1], o[2], o[1], y0, o[0], y0});
				}
			}
			for (float[] sp : spans) {
				if (still.stream().noneMatch(o -> o[0] == sp[0] && o[1] == sp[1])) {
					still.add(new float[] {sp[0], sp[1], y0});
				}
			}
			open = still;
		}
		float top = y.length == 0 ? 0f : y[y.length - 1];
		for (float[] o : open) {
			out.add(new float[] {o[0], o[2], o[1], o[2], o[1], top, o[0], top});
		}
		return out;
	}

	/** Points kept inside the view (a share of its radius at most 1), as a fill's are. */
	private static float[] inside(float[] pr) {
		for (int k = 0; k < pr.length; k += 2) {
			float d = Geo.hypot(pr[k], pr[k + 1]);
			if (d > 1f) {
				pr[k] /= d;
				pr[k + 1] /= d;
			}
		}
		return pr;
	}

	/** What a share of a view reaching `from` is in a view reaching `to`. */
	public static float atExtent(float from, float to) {
		return (float) Math.sqrt(from / Math.max(to, 1f));
	}

	/** A point in blocks onto the view, as a share of its radius. */
	public static float[] project(float x, float y, float e) {
		float d = Geo.hypot(x, y);
		if (d < 1e-4f) {
			return new float[] {0f, 0f};
		}
		float k = Diagram.scaleIn(d, e) / d;
		return new float[] {x * k, y * k};
	}

	/** A line in blocks onto the view: cut into steps of 8 blocks so it bends as the scale does. */
	static float[] projectLine(float[] pts, boolean closed, float e) {
		int n = pts.length / 2;
		List<float[]> out = new ArrayList<>();
		int segs = closed ? n : Math.max(n - 1, 0);
		for (int i = 0; i < segs; i++) {
			float ax = pts[2 * i], ay = pts[2 * i + 1], bx = pts[2 * ((i + 1) % n)], by = pts[2 * ((i + 1) % n) + 1];
			int k = (int) Geo.clamp((float) Math.ceil(Geo.hypot(bx - ax, by - ay) / 8f), 1f, 64f);
			for (int s = 0; s < k; s++) {
				float t = (float) s / (float) k;
				out.add(project(ax + (bx - ax) * t, ay + (by - ay) * t, e));
			}
		}
		if (!closed && n > 0) {
			out.add(project(pts[2 * (n - 1)], pts[2 * (n - 1) + 1], e));
		}
		float[] v = new float[2 * out.size()];
		for (int i = 0; i < out.size(); i++) {
			v[2 * i] = out.get(i)[0];
			v[2 * i + 1] = out.get(i)[1];
		}
		return v;
	}

	private static boolean in1(float x, float y) {
		return x * x + y * y <= 1f;
	}

	/** Where a-b meets the unit circle. */
	private static float[] cross(float ax, float ay, float bx, float by) {
		float dx = bx - ax, dy = by - ay;
		float qa = dx * dx + dy * dy, qb = 2f * (ax * dx + ay * dy), qc = ax * ax + ay * ay - 1f;
		float disc = (float) Math.sqrt(Math.max(qb * qb - 4f * qa * qc, 0f));
		float t1 = Geo.clamp((-qb - disc) / (2f * qa), 0f, 1f), t2 = Geo.clamp((-qb + disc) / (2f * qa), 0f, 1f);
		float t = in1(ax, ay) ? t2 : t1;
		return new float[] {ax + dx * t, ay + dy * t};
	}

	/** A line cut at the unit circle into the pieces inside it. */
	static List<float[]> clip(float[] pts, boolean closed) {
		int n = pts.length / 2;
		boolean all = true;
		for (int i = 0; i < n; i++) {
			all &= in1(pts[2 * i], pts[2 * i + 1]);
		}
		List<float[]> out = new ArrayList<>();
		if (all) {
			out.add(pts.clone());
			return out;
		}
		List<float[]> cur = new ArrayList<>();
		int segs = closed ? n : Math.max(n - 1, 0);
		if (n > 0 && in1(pts[0], pts[1])) {
			cur.add(new float[] {pts[0], pts[1]});
		}
		for (int i = 0; i < segs; i++) {
			float ax = pts[2 * i], ay = pts[2 * i + 1], bx = pts[2 * ((i + 1) % n)], by = pts[2 * ((i + 1) % n) + 1];
			boolean ia = in1(ax, ay), ib = in1(bx, by);
			if (ia && ib) {
				cur.add(new float[] {bx, by});
			} else if (ia) {
				cur.add(cross(ax, ay, bx, by));
				out.add(flat(cur));
				cur = new ArrayList<>();
			} else if (ib) {
				cur.add(cross(ax, ay, bx, by));
				cur.add(new float[] {bx, by});
			}
		}
		if (!cur.isEmpty()) {
			out.add(flat(cur));
		}
		out.removeIf(p -> p.length < 4);
		return out;
	}

	private static float[] flat(List<float[]> pts) {
		float[] v = new float[2 * pts.size()];
		for (int i = 0; i < pts.size(); i++) {
			v[2 * i] = pts.get(i)[0];
			v[2 * i + 1] = pts.get(i)[1];
		}
		return v;
	}
}
