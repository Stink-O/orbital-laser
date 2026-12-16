package dev.orbital.uplink;

import dev.orbital.uplink.Geo.Map;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;

/**
 * The wheel drawn offscreen as the game draws it (client/wheel/UplinkPaint), for looking at its layout without the game: the
 * game's own font (its ascii.png and glyph table, handed in from a folder: `ascii.png` and `ascii.txt`, the code points of each
 * row of the font's grid), labels on whole screen pixels as UplinkPaint puts them, and the icons sampled nearest as the GPU
 * does (no mcmeta: the game's item textures are not blurred). Shapes are anti-aliased by Java2D, which stands in for the
 * painter's one-pixel fringe.
 */
final class Shots {
	private Shots() {}

	/** The game's default font for ASCII (its bitmap provider: 8 x 8 cells, a glyph as wide as its last column with ink, plus one; space 4). */
	static final class McFont implements Geo.Widths {
		final BufferedImage tex;
		final java.util.Map<Integer, int[]> cells = new HashMap<>();

		McFont(Path dir) throws IOException {
			tex = javax.imageio.ImageIO.read(dir.resolve("ascii.png").toFile());
			List<String> rows = Files.readAllLines(dir.resolve("ascii.txt"));
			int cw = tex.getWidth() / 16, ch = tex.getHeight() / rows.size();
			for (int r = 0; r < rows.size(); r++) {
				String[] cps = rows.get(r).trim().split(" ");
				for (int c = 0; c < cps.length; c++) {
					int cp = Integer.parseInt(cps[c]);
					if (cp == 0) {
						continue;
					}
					int w = 0;
					for (int x = cw - 1; x >= 0 && w == 0; x--) {
						for (int y = 0; y < ch; y++) {
							if ((tex.getRGB(c * cw + x, r * ch + y) >>> 24) != 0) {
								w = x + 1;
								break;
							}
						}
					}
					cells.putIfAbsent(cp, new int[] {c * cw, r * ch, w});
				}
			}
		}

		int advance(int cp) {
			if (cp == ' ') {
				return 4;
			}
			int[] c = cells.get(cp);
			return c == null ? 6 : c[2] + 1;
		}

		int width(String s) {
			int w = 0;
			for (int i = 0; i < s.length(); i = s.offsetByCodePoints(i, 1)) {
				w += advance(s.codePointAt(i));
			}
			return w;
		}

		@Override
		public float width(String text, float size) {
			return width(text) * size;
		}
	}

	static McFont font() {
		String dir = System.getenv("UPLINK_FONT");
		if (dir == null) {
			return null;
		}
		try {
			return new McFont(Path.of(dir));
		} catch (IOException e) {
			throw new AssertionError(e);
		}
	}

	private static final java.util.Map<String, BufferedImage> PICTURES = new HashMap<>();

	static BufferedImage picture(String name) {
		return PICTURES.computeIfAbsent(name, n -> {
			String path = n.substring(n.indexOf(':') + 1);
			String res = path.startsWith("item/uplink/") ? "/assets/orbitallaser/textures/gui/uplink/" + path.substring("item/uplink/".length()) + ".png"
					: "/assets/orbitallaser/textures/" + path + ".png";
			try (InputStream in = Shots.class.getResourceAsStream(res)) {
				return in == null ? null : javax.imageio.ImageIO.read(in);
			} catch (IOException e) {
				return null;
			}
		});
	}

	private static Color col(int argb) {
		return new Color(argb >>> 16 & 255, argb >>> 8 & 255, argb & 255, argb >>> 24);
	}

	/** The frame's shapes on a screen `sw` x `sh` at `scale` screen pixels a GUI pixel, over `under` (a background picture, or null). */
	static BufferedImage draw(List<Shape> shapes, Map m, int sw, int sh, McFont font, BufferedImage under) {
		float scale = m.scale();
		BufferedImage img = new BufferedImage(sw, sh, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		if (under != null) {
			g.drawImage(under, 0, 0, sw, sh, null);
		} else {
			g.setPaint(new java.awt.GradientPaint(0, 0, new Color(0x3C5A3A), 0, sh, new Color(0x5A4A3A)));
			g.fillRect(0, 0, sw, sh);
		}
		g.setColor(new Color(0, 0, 0, 0x60));
		g.fillRect(0, 0, sw, sh);
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		float ox = m.w() / 2f, oy = m.h() / 2f;
		java.awt.geom.AffineTransform base = new java.awt.geom.AffineTransform();
		base.scale(scale, scale);
		base.translate(ox, oy);
		for (Shape x : shapes) {
			g.setTransform(base);
			switch (x) {
				case Shape.Sector sc -> {
					boolean full = sc.end() - sc.start() >= Geo.TAU - 1e-4f;
					java.awt.Shape outer = full ? new Ellipse2D.Float(sc.cx() - sc.outer(), sc.cy() - sc.outer(), 2 * sc.outer(), 2 * sc.outer())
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
				}
				case Shape.Line l -> {
					g.setStroke(stroke(l.stroke()));
					g.setPaint(col(l.stroke().color()));
					g.draw(path(l.pts(), l.closed()));
				}
				case Shape.Fan f -> {
					g.setPaint(col(f.cc()));
					Path2D.Float p = new Path2D.Float();
					p.moveTo(f.rim()[0], f.rim()[1]);
					for (int k = 2; k < f.rim().length; k += 2) {
						p.lineTo(f.rim()[k], f.rim()[k + 1]);
					}
					p.closePath();
					g.fill(p);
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
				case Shape.Label lb -> label(img, lb, ox, oy, scale, font);
				case Shape.Image im -> image(img, g, im, ox, oy, scale, base);
			}
		}
		g.dispose();
		return img;
	}

	/** Text as UplinkPaint draws it: its corner on the nearest whole screen pixel, a font pixel `size * scale` screen pixels. */
	private static void label(BufferedImage img, Shape.Label l, float ox, float oy, float scale, McFont font) {
		if (l.color() >>> 24 < 4) {
			return;
		}
		float w = font.width(l.text()) * l.size();
		float x = l.align() == Shape.LEFT ? l.x() : l.align() == Shape.CENTER ? l.x() - w / 2f : l.x() - w;
		// (UplinkPaint: the pose translated to snap(ox + x), then scaled by size: one font pixel size * scale screen pixels)
		float sx = Math.round((ox + x) * scale), sy = Math.round((oy + l.y()) * scale);
		float fp = l.size() * scale;
		int a = l.color() >>> 24;
		int rgb = l.color() & 0xFFFFFF;
		float pen = sx;
		for (int i = 0; i < l.text().length(); i = l.text().offsetByCodePoints(i, 1)) {
			int cp = l.text().codePointAt(i);
			int[] c = font.cells.get(cp);
			if (c != null && cp != ' ') {
				for (int gy = 0; gy < 8; gy++) {
					for (int gx = 0; gx < 8; gx++) {
						int t = font.tex.getRGB(c[0] + gx, c[1] + gy) >>> 24;
						if (t == 0) {
							continue;
						}
						// (each texel covers the screen pixels whose centres fall in it, as the GPU's nearest sampling gives)
						int x0 = (int) Math.ceil(pen + gx * fp - 0.5f), x1 = (int) Math.ceil(pen + (gx + 1) * fp - 0.5f);
						int y0 = (int) Math.ceil(sy + gy * fp - 0.5f), y1 = (int) Math.ceil(sy + (gy + 1) * fp - 0.5f);
						for (int py = y0; py < y1; py++) {
							for (int px = x0; px < x1; px++) {
								blend(img, px, py, rgb, a * t / 255);
							}
						}
					}
				}
			}
			pen += font.advance(cp) * fp;
		}
	}

	private static void image(BufferedImage img, Graphics2D g, Shape.Image im, float ox, float oy, float scale, java.awt.geom.AffineTransform base) {
		BufferedImage pic = picture(im.name());
		if (pic == null) {
			return;
		}
		float x0 = (ox + im.r().x()) * scale, y0 = (oy + im.r().y()) * scale, w = im.r().w() * scale, h = im.r().h() * scale;
		int a = im.tint() >>> 24;
		if (im.name().contains("/uplink/")) {
			// (the plate's pictures are blurred: drawn smooth, clipped to their rounded corners)
			g.setTransform(new java.awt.geom.AffineTransform());
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			java.awt.Shape clip = g.getClip();
			g.clip(new RoundRectangle2D.Float(x0, y0, w, h, 2 * im.radius() * scale, 2 * im.radius() * scale));
			g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, a / 255f));
			g.drawImage(pic, Math.round(x0), Math.round(y0), Math.round(w), Math.round(h), null);
			g.setComposite(java.awt.AlphaComposite.SrcOver);
			g.setClip(clip);
			g.setTransform(base);
			return;
		}
		// (an icon: nearest sampling at each covered pixel's centre)
		int px0 = (int) Math.ceil(x0 - 0.5f), px1 = (int) Math.ceil(x0 + w - 0.5f), py0 = (int) Math.ceil(y0 - 0.5f), py1 = (int) Math.ceil(y0 + h - 0.5f);
		for (int py = py0; py < py1; py++) {
			for (int px = px0; px < px1; px++) {
				int tx = Math.min(pic.getWidth() - 1, (int) Math.floor((px + 0.5f - x0) / w * pic.getWidth()));
				int ty = Math.min(pic.getHeight() - 1, (int) Math.floor((py + 0.5f - y0) / h * pic.getHeight()));
				int c = pic.getRGB(tx, ty);
				int ta = c >>> 24;
				if (ta == 0) {
					continue;
				}
				int tint = im.tint();
				int r = (c >> 16 & 255) * (tint >> 16 & 255) / 255, gg = (c >> 8 & 255) * (tint >> 8 & 255) / 255, b = (c & 255) * (tint & 255) / 255;
				blend(img, px, py, r << 16 | gg << 8 | b, ta * a / 255);
			}
		}
	}

	private static void blend(BufferedImage img, int x, int y, int rgb, int a) {
		if (x < 0 || y < 0 || x >= img.getWidth() || y >= img.getHeight() || a <= 0) {
			return;
		}
		int d = img.getRGB(x, y);
		int r = ((rgb >> 16 & 255) * a + (d >> 16 & 255) * (255 - a)) / 255;
		int gg = ((rgb >> 8 & 255) * a + (d >> 8 & 255) * (255 - a)) / 255;
		int b = ((rgb & 255) * a + (d & 255) * (255 - a)) / 255;
		img.setRGB(x, y, 0xFF000000 | r << 16 | gg << 8 | b);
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
