package dev.orbital.uplink;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Laser;
import dev.orbital.uplink.Geo.Map;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

/**
 * The measured target views (`footprints-measured.txt`, tools/uplink/footprint/README.md) held to what the wheel can draw
 * cleanly and cheaply: every outline one simple closed loop (never crossing or doubling back on itself, a region's loops
 * never crossing each other), every fill and region piece fanning from its middle without folding on the view's
 * square-root scale (cut every 8 blocks, as the wheel draws it), no shape past the Pen's points, and the wheel's frames
 * no costlier than the hand-modelled table's dearest. With FOOTPRINT_PICTURES=DIR in the environment it also draws each
 * laser's hub, old and measured, into DIR (`old-LASER.png`, `measured-LASER.png`), through the wheel's own code.
 */
class FootprintMeasuredTest {
	@AfterAll
	static void back() {
		Diagram.use(null);
	}

	private static boolean measuredThere() {
		return Diagram.class.getResource(Diagram.file(Diagram.MEASURED)) != null;
	}

	@Test
	void measuredShapesDrawCleanly() {
		if (!measuredThere()) {
			return;
		}
		Diagram.use(Diagram.MEASURED);
		List<String> bad = new ArrayList<>();
		for (Laser l : Laser.ALL) {
			String k = l.key();
			Diagram.Footprint f = Diagram.footprint(k);
			float e = Diagram.extent(k);
			boolean any = false, all = true;
			for (float r : f.rim()) {
				any |= r > 0f;
				all &= r > 0f;
			}
			if (any && !all) {
				bad.add(k + ": a rim with bearings of none (it would run through the target)");
			}
			for (Diagram.Extra x : f.extras()) {
				switch (x) {
					case Diagram.Extra.Fill v -> {
						check(bad, k + " fill", v.pts(), true);
						fans(bad, k + " fill", v.pts(), e);
						points(bad, k + " fill", v.pts(), e);
					}
					case Diagram.Extra.Region v -> {
						for (float[] lp : v.loops()) {
							check(bad, k + " region outline", lp, true);
							points(bad, k + " region outline", lp, e);
						}
						for (int a = 0; a < v.loops().size(); a++) {
							for (int b = a + 1; b < v.loops().size(); b++) {
								if (cross(v.loops().get(a), v.loops().get(b))) {
									bad.add(k + ": a region's outlines cross each other");
								}
							}
						}
						for (float[] pc : v.pieces()) {
							fans(bad, k + " region piece", pc, e);
							points(bad, k + " region piece", pc, e);
						}
						if (v.pieces().isEmpty() || v.loops().isEmpty()) {
							bad.add(k + ": an empty region");
						}
					}
					case Diagram.Extra.Line v -> {
						if (v.closed()) {
							check(bad, k + " closed line", v.pts(), true);
						}
						if (Proj.projectLine(v.pts(), v.closed(), e).length / 2 > Geo.MAX_POINTS) {
							bad.add(k + " line: past the Pen's " + Geo.MAX_POINTS + " points (it would not be drawn)");
						}
					}
					default -> {}
				}
			}
		}
		assertTrue(bad.isEmpty(), bad.size() + " problems:\n" + String.join("\n", bad.subList(0, Math.min(40, bad.size()))));
	}

	/** One simple closed loop: at least three points, none twice, no two edges crossing or touching but neighbours. */
	private static void check(List<String> bad, String what, float[] p, boolean closed) {
		int n = p.length / 2;
		if (n < 3) {
			bad.add(what + ": " + n + " points");
			return;
		}
		for (int i = 0; i < n; i++) {
			for (int j = i + 1; j < n; j++) {
				if (p[2 * i] == p[2 * j] && p[2 * i + 1] == p[2 * j + 1]) {
					bad.add(what + ": a point twice (" + p[2 * i] + ", " + p[2 * i + 1] + ")");
					return;
				}
			}
		}
		for (int a = 0; a < n; a++) {
			for (int b = a + 1; b < n; b++) {
				if (b == a + 1 || (a == 0 && b == n - 1)) {
					continue;
				}
				if (segs(p, a, p, b)) {
					bad.add(what + ": its outline crosses itself near (" + p[2 * a] + ", " + p[2 * a + 1] + ")");
					return;
				}
			}
		}
	}

	private static boolean cross(float[] p, float[] q) {
		for (int a = 0; a < p.length / 2; a++) {
			for (int b = 0; b < q.length / 2; b++) {
				if (segs(p, a, q, b)) {
					return true;
				}
			}
		}
		return false;
	}

	/** Edge a of p (to the next point, round) and edge b of q cross or touch. */
	private static boolean segs(float[] p, int a, float[] q, int b) {
		int n = p.length / 2, m = q.length / 2;
		double ax = p[2 * a], ay = p[2 * a + 1], bx = p[2 * ((a + 1) % n)], by = p[2 * ((a + 1) % n) + 1];
		double cx = q[2 * b], cy = q[2 * b + 1], dx = q[2 * ((b + 1) % m)], dy = q[2 * ((b + 1) % m) + 1];
		double d1 = cr(cx, cy, dx, dy, ax, ay), d2 = cr(cx, cy, dx, dy, bx, by), d3 = cr(ax, ay, bx, by, cx, cy), d4 = cr(ax, ay, bx, by, dx, dy);
		if (((d1 > 1e-9 && d2 < -1e-9) || (d1 < -1e-9 && d2 > 1e-9)) && ((d3 > 1e-9 && d4 < -1e-9) || (d3 < -1e-9 && d4 > 1e-9))) {
			return true;
		}
		return (Math.abs(d1) <= 1e-9 && on(cx, cy, dx, dy, ax, ay)) || (Math.abs(d2) <= 1e-9 && on(cx, cy, dx, dy, bx, by))
				|| (Math.abs(d3) <= 1e-9 && on(ax, ay, bx, by, cx, cy)) || (Math.abs(d4) <= 1e-9 && on(ax, ay, bx, by, dx, dy));
	}

	private static double cr(double ox, double oy, double px, double py, double qx, double qy) {
		return (px - ox) * (qy - oy) - (py - oy) * (qx - ox);
	}

	private static boolean on(double ox, double oy, double px, double py, double qx, double qy) {
		return Math.min(ox, px) - 1e-9 <= qx && qx <= Math.max(ox, px) + 1e-9 && Math.min(oy, py) - 1e-9 <= qy && qy <= Math.max(oy, py) + 1e-9;
	}

	/** As the wheel fans it (Proj.projectLine, kept inside the view, from the mean of the points): no triangle turned back. */
	private static void fans(List<String> bad, String what, float[] pts, float e) {
		float[] pr = Proj.projectLine(pts, true, e);
		for (int k = 0; k < pr.length; k += 2) {
			float d = Geo.hypot(pr[k], pr[k + 1]);
			if (d > 1f) {
				pr[k] /= d;
				pr[k + 1] /= d;
			}
		}
		int n = pr.length / 2;
		double cx = 0, cy = 0;
		for (int k = 0; k < n; k++) {
			cx += pr[2 * k];
			cy += pr[2 * k + 1];
		}
		cx /= n;
		cy /= n;
		int sgn = 0;
		for (int k = 0; k < n; k++) {
			int j = (k + 1) % n;
			double c = (pr[2 * k] - cx) * (pr[2 * j + 1] - cy) - (pr[2 * k + 1] - cy) * (pr[2 * j] - cx);
			if (Math.abs(c) < 1e-9) {
				continue;
			}
			int s = c > 0 ? 1 : -1;
			if (sgn == 0) {
				sgn = s;
			} else if (s != sgn) {
				bad.add(what + " at (" + pts[0] + ", " + pts[1] + ") folds when fanned from its middle");
				return;
			}
		}
	}

	/** Past the Pen's points a shape is not drawn at all (Pen.fan, Pen.dashed). */
	private static void points(List<String> bad, String what, float[] pts, float e) {
		int n = Proj.projectLine(pts, true, e).length / 2;
		if (n > Geo.MAX_POINTS) {
			bad.add(what + ": " + n + " points, past the Pen's " + Geo.MAX_POINTS);
		}
	}

	// ---- the frames' cost ---------------------------------------------------------------------------------------------

	private record Cost(int shapes, int points) {}

	/** The wheel open on a laser, settled: its frame's shapes and points (every shape's points; a sector or label one). */
	private static Cost frame(String key, Map m) {
		Ctx c = Kit.ctx(Kit.key(key));
		Uplink u = Uplink.open(c, m, Kit.FONT);
		List<Shape> s = Kit.settle(u, c, m, Kit.background(m));
		int pts = 0;
		for (Shape x : s) {
			pts += switch (x) {
				case Shape.Line l -> l.pts().length / 2;
				case Shape.Fan f -> f.rim().length / 2 + 1;
				default -> 1;
			};
		}
		return new Cost(s.size(), pts);
	}

	@Test
	void measuredFramesCostNoMoreThanTheOldDearest() throws IOException {
		if (!measuredThere()) {
			return;
		}
		Map m = Kit.gui(new float[] {960f, 540f, 2f});
		StringBuilder t = new StringBuilder("laser | old shapes | old points | measured shapes | measured points\n---|---|---|---|---\n");
		List<String> keys = new ArrayList<>();
		for (Laser l : Laser.ALL) {
			keys.add(l.key());
		}
		List<Cost> old = new ArrayList<>(), meas = new ArrayList<>();
		Diagram.use(Diagram.OLD);
		for (String k : keys) {
			old.add(frame(k, m));
		}
		Diagram.use(Diagram.MEASURED);
		for (String k : keys) {
			meas.add(frame(k, m));
		}
		int oldMax = 0, measMax = 0;
		for (int i = 0; i < keys.size(); i++) {
			oldMax = Math.max(oldMax, old.get(i).points());
			measMax = Math.max(measMax, meas.get(i).points());
			t.append(String.format(Locale.ROOT, "%s | %d | %d | %d | %d%n", keys.get(i), old.get(i).shapes(), old.get(i).points(), meas.get(i).shapes(), meas.get(i).points()));
			assertTrue(meas.get(i).shapes() <= Kit.MAX_SHAPES, keys.get(i) + ": " + meas.get(i).shapes() + " shapes");
		}
		t.append(String.format(Locale.ROOT, "dearest | | %d | | %d%n", oldMax, measMax));
		Path out = Path.of("build", "footprint-cost.md");
		Files.createDirectories(out.getParent());
		Files.writeString(out, t);
		assertTrue(measMax <= oldMax, "the dearest measured frame draws " + measMax + " points, the old table's dearest " + oldMax + " (build/footprint-cost.md)");
	}

	// ---- pictures ---------------------------------------------------------------------------------------------------

	@Test
	void pictures() throws IOException {
		String dir = System.getenv("FOOTPRINT_PICTURES");
		if (dir == null || dir.isEmpty() || !measuredThere()) {
			return;
		}
		System.setProperty("java.awt.headless", "true");
		Path out = Path.of(dir);
		Files.createDirectories(out);
		float[] gui = {960f, 540f, 2f};
		for (String which : new String[] {Diagram.OLD, Diagram.MEASURED}) {
			Diagram.use(which);
			for (Laser l : Laser.ALL) {
				Map m = Kit.gui(gui);
				Ctx c = Kit.ctx(Kit.key(l.key()));
				Uplink u = Uplink.open(c, m, Kit.FONT);
				List<Shape> s = Kit.settle(u, c, m, Kit.background(m));
				BufferedImage img = draw(s, m, gui[2]);
				javax.imageio.ImageIO.write(img, "png", out.resolve((which.equals(Diagram.OLD) ? "old-" : "measured-") + l.key() + ".png").toFile());
			}
		}
	}

	private static Color col(int argb) {
		return new Color(argb >>> 16 & 255, argb >>> 8 & 255, argb & 255, argb >>> 24);
	}

	/** The frame's shapes in screen pixels (GUI pixels times the scale), cropped to the hub. */
	private static BufferedImage draw(List<Shape> shapes, Map m, float scale) {
		int w = Math.round(m.w() * scale), h = Math.round(m.h() * scale);
		BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		g.setColor(new Color(0x1A1D22));
		g.fillRect(0, 0, w, h);
		// (GUI pixels from the middle of the screen)
		g.translate(w / 2.0, h / 2.0);
		g.scale(scale, scale);
		float hubX = 0, hubY = 0, hubR = 0;
		for (Shape x : shapes) {
			switch (x) {
				case Shape.Sector sc -> {
					java.awt.Shape outer = full(sc) ? new Ellipse2D.Float(sc.cx() - sc.outer(), sc.cy() - sc.outer(), 2 * sc.outer(), 2 * sc.outer())
							: new Arc2D.Float(sc.cx() - sc.outer(), sc.cy() - sc.outer(), 2 * sc.outer(), 2 * sc.outer(), deg(-sc.start()), deg(-(sc.end() - sc.start())), Arc2D.PIE);
					Area a = new Area(outer);
					if (sc.inner() > 0f) {
						a.subtract(new Area(new Ellipse2D.Float(sc.cx() - sc.inner(), sc.cy() - sc.inner(), 2 * sc.inner(), 2 * sc.inner())));
					}
					if (sc.innerC() >>> 24 != 0 || sc.outerC() >>> 24 != 0) {
						if (sc.innerC() == sc.outerC() || sc.outer() - sc.inner() < 0.5f) {
							g.setPaint(col(sc.innerC()));
						} else {
							g.setPaint(new java.awt.RadialGradientPaint(sc.cx(), sc.cy(), sc.outer(), new float[] {Math.max(0f, Math.min(0.999f, sc.inner() / sc.outer())), 1f},
									new Color[] {col(sc.innerC()), col(sc.outerC())}));
						}
						g.fill(a);
					}
					if (sc.stroke() != null) {
						g.setStroke(stroke(sc.stroke()));
						g.setPaint(col(sc.stroke().color()));
						g.draw(a);
					}
					if (sc.inner() == 0f && full(sc) && sc.outer() > hubR && (sc.innerC() & 0xFFFFFF) != 0 && Math.abs(sc.cx()) < 40 && sc.outer() > 40) {
						hubX = sc.cx();
						hubY = sc.cy();
						hubR = sc.outer();
					}
				}
				case Shape.Line l -> {
					g.setStroke(stroke(l.stroke()));
					g.setPaint(col(l.stroke().color()));
					g.draw(path(l.pts(), l.closed()));
				}
				case Shape.Fan f -> {
					g.setPaint(col(f.cc()));
					// (triangle by triangle from the centre, as the game draws it: a fan that folds shows it)
					int n = f.rim().length / 2;
					for (int k = 0; k < n; k++) {
						int j = (k + 1) % n;
						Path2D.Float p = new Path2D.Float();
						p.moveTo(f.cx(), f.cy());
						p.lineTo(f.rim()[2 * k], f.rim()[2 * k + 1]);
						p.lineTo(f.rim()[2 * j], f.rim()[2 * j + 1]);
						p.closePath();
						g.fill(p);
					}
				}
				case Shape.Rounded r -> {
					RoundRectangle2D.Float rr = new RoundRectangle2D.Float(r.r().x(), r.r().y(), r.r().w(), r.r().h(), 2 * r.radius(), 2 * r.radius());
					if (r.fill() >>> 24 != 0) {
						g.setPaint(col(r.fill()));
						g.fill(rr);
					}
					if (r.stroke() != null) {
						g.setStroke(stroke(r.stroke()));
						g.setPaint(col(r.stroke().color()));
						g.draw(rr);
					}
				}
				case Shape.Label lb -> {
					// (the stand-in font: six font pixels a character, eight high)
					g.setPaint(col(lb.color()));
					g.setFont(new Font(Font.MONOSPACED, Font.BOLD, Math.max(1, Math.round(8f * lb.size()))));
					float tw = 6f * lb.size() * lb.text().length();
					float lx = lb.align() == Shape.LEFT ? lb.x() : lb.align() == Shape.CENTER ? lb.x() - tw / 2f : lb.x() - tw;
					java.awt.geom.AffineTransform t = g.getTransform();
					g.translate(lx, lb.y() + 7f * lb.size());
					float natural = g.getFontMetrics().stringWidth(lb.text());
					if (natural > 0f) {
						g.scale(tw / natural, 1f);
					}
					g.drawString(lb.text(), 0, 0);
					g.setTransform(t);
				}
				case Shape.Image im -> {}
			}
		}
		g.dispose();
		if (hubR <= 0f) {
			return img;
		}
		int r = Math.round(hubR * 1.12f * scale);
		int cx = Math.round(w / 2f + hubX * scale), cy = Math.round(h / 2f + hubY * scale);
		int x0 = Math.max(0, cx - r), y0 = Math.max(0, cy - r);
		return img.getSubimage(x0, y0, Math.min(2 * r, w - x0), Math.min(2 * r, h - y0));
	}

	private static boolean full(Shape.Sector s) {
		return s.end() - s.start() >= Geo.TAU - 1e-4f;
	}

	private static float deg(float rad) {
		return (float) Math.toDegrees(rad);
	}

	private static BasicStroke stroke(Shape.Stroke s) {
		if (s.on() > 0f && s.off() > 0f) {
			return new BasicStroke(s.width(), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, new float[] {s.on(), s.off()}, 0f);
		}
		return new BasicStroke(s.width(), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
	}

	private static Path2D.Float path(float[] p, boolean closed) {
		Path2D.Float path = new Path2D.Float();
		path.moveTo(p[0], p[1]);
		for (int k = 2; k < p.length; k += 2) {
			path.lineTo(p[k], p[k + 1]);
		}
		if (closed) {
			path.closePath();
		}
		return path;
	}
}
