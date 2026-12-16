package dev.orbital.uplink;

import dev.orbital.uplink.Geo.Back;
import dev.orbital.uplink.Geo.Lab;
import dev.orbital.uplink.Geo.Map;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * Pictures of the wheel drawn offscreen with the game's own font and icons (`Shots`), every class at the window sizes and GUI
 * scales players use, nothing pointed at and each blade pointed at, and a table of where every blade's icon and name sit
 * (`blades.txt`). Run by hand: `UPLINK_SHOTS=DIR UPLINK_FONT=FONTDIR ./gradlew :common:test --tests '*UplinkShotTest*'`
 * (FONTDIR holds the game's `ascii.png` and `ascii.txt`, its glyph grid as code points; `Shots` says how).
 */
@EnabledIfEnvironmentVariable(named = "UPLINK_SHOTS", matches = ".+")
class UplinkShotTest {
	static final int[][] WINDOWS = {{1280, 720}, {1920, 1080}, {2560, 1440}, {3840, 2160}};

	static Ctx ctx() {
		Ctx c = Kit.ctx(Kit.key("plasma"));
		c.flyOnWheel = true;
		c.clouds = 1;
		int n = Catalog.lasers().size();
		c.fired = new int[n];
		// (some fired, some not: both kinds of blade on every class)
		for (int i = 0; i < n; i++) {
			c.fired[i] = i % 3 == 0 ? 2 : 0;
		}
		return c;
	}

	@Test
	void shots() throws Exception {
		Path out = Path.of(System.getenv("UPLINK_SHOTS"));
		Files.createDirectories(out);
		Shots.McFont font = Shots.font();
		Kit.everyLaser();
		StringBuilder table = new StringBuilder();
		table.append("# window scale class laser hovered | dCentroid(screen px, along/across) minEdge(screen px) iconScale(screen px per texel) iconFrac labelFrac lines\n");
		String only = System.getenv("UPLINK_ONLY");
		for (int[] win : WINDOWS) {
			int most = Math.max(1, Math.min(win[0] / 320, win[1] / 240));
			for (int scale = 1; scale <= Math.min(4, most); scale++) {
				String tag = win[0] + "x" + win[1] + "@" + scale;
				if (only != null && !tag.matches(only)) {
					continue;
				}
				float gw = (float) Math.ceil(win[0] / (double) scale), gh = (float) Math.ceil(win[1] / (double) scale);
				Map m = Map.of(gw, gh, scale);
				Ctx c = ctx();
				Uplink u = Uplink.open(c, m, font);
				float[] bg = Kit.background(m);
				for (int g = 0; g < Catalog.CLASSES.length; g++) {
					u.setGroup(g, 1f);
					List<Shape> shapes = Kit.settle(u, c, m, bg);
					measure(u, shapes, tag, Catalog.CLASSES[g], "-", table);
					javax.imageio.ImageIO.write(Shots.draw(shapes, m, win[0], win[1], font, null), "png", out.resolve(tag + "-" + Catalog.CLASSES[g] + ".png").toFile());
					for (int i : Catalog.members(g)) {
						String key = Catalog.lasers().get(i).key();
						shapes = Kit.settle(u, c, m, Kit.atBlade(u, i));
						measure(u, shapes, tag, Catalog.CLASSES[g], key, table);
						if (System.getenv("UPLINK_HOVER") != null) {
							javax.imageio.ImageIO.write(Shots.draw(shapes, m, win[0], win[1], font, null), "png",
									out.resolve(tag + "-" + Catalog.CLASSES[g] + "-" + key + ".png").toFile());
						}
					}
					Kit.settle(u, c, m, bg);
				}
				// the settings page
				Ctx s = ctx();
				Uplink su = Uplink.open(s, m, font);
				Kit.settle(su, s, m, Kit.NONE);
				Kit.clickOn(su, s, UplinkState.H_SETTINGS);
				List<Shape> page = Kit.settle(su, s, m, Kit.NONE);
				javax.imageio.ImageIO.write(Shots.draw(page, m, win[0], win[1], font, null), "png", out.resolve(tag + "-settings.png").toFile());
			}
		}
		Files.writeString(out.resolve("blades.txt"), table.toString());
	}

	/** Each blade's icon and labels: how far the group's middle is from the blade's centroid, how near its edges, and whether on whole pixels. */
	static void measure(Uplink u, List<Shape> shapes, String tag, String cls, String hovered, StringBuilder table) {
		Map m = u.map;
		float sc = m.scale();
		for (Back.Wedge w : u.wedges) {
			float mid = (w.a0() + w.a1()) / 2f, half = (w.a1() - w.a0()) / 2f;
			float rc = centroidR(w.r0(), w.r1(), half);
			float gx = w.cx() + Geo.cos(mid) * rc, gy = w.cy() + Geo.sin(mid) * rc;
			float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
			String name = "";
			List<float[]> pts = new ArrayList<>();
			List<String> lines = new ArrayList<>();
			float labelFrac = 0f;
			for (Lab l : u.labs) {
				if (l.back() != w) {
					continue;
				}
				Geo.Rect r = l.rect();
				x0 = Math.min(x0, r.x());
				y0 = Math.min(y0, r.y());
				x1 = Math.max(x1, r.x() + r.w());
				y1 = Math.max(y1, r.y() + r.h());
				pts.add(new float[] {r.x(), r.y(), r.x() + r.w(), r.y() + r.h()});
				lines.add(l.text() + "@" + fmt((r.y() - w.cy()) * sc));
				labelFrac = Math.max(labelFrac, frac((r.x() + m.w() / 2f) * sc));
			}
			float iconScale = Float.NaN, iconFrac = 0f;
			for (Shape s : shapes) {
				if (s instanceof Shape.Image im && im.name().endsWith("_icon")) {
					float cx = im.r().x() + im.r().w() / 2f, cy = im.r().y() + im.r().h() / 2f;
					if (inWedge(w, cx, cy)) {
						Geo.Rect r = im.r();
						x0 = Math.min(x0, r.x());
						y0 = Math.min(y0, r.y());
						x1 = Math.max(x1, r.x() + r.w());
						y1 = Math.max(y1, r.y() + r.h());
						pts.add(new float[] {r.x(), r.y(), r.x() + r.w(), r.y() + r.h()});
						name = im.name().substring(im.name().lastIndexOf('/') + 1).replace("_icon", "");
						BufferedImage pic = Shots.picture(im.name());
						iconScale = r.w() * sc / (pic == null ? 16 : pic.getWidth());
						iconFrac = Math.max(Math.max(frac((r.x() + m.w() / 2f) * sc), frac((r.y() + m.h() / 2f) * sc)), frac(r.w() * sc));
					}
				}
			}
			if (pts.isEmpty()) {
				continue;
			}
			float bx = (x0 + x1) / 2f - gx, by = (y0 + y1) / 2f - gy;
			float along = (bx * Geo.cos(mid) + by * Geo.sin(mid)) * sc, across = (-bx * Geo.sin(mid) + by * Geo.cos(mid)) * sc;
			float edge = Float.MAX_VALUE;
			for (float[] p : pts) {
				for (float[] q : new float[][] {{p[0], p[1]}, {p[2], p[1]}, {p[0], p[3]}, {p[2], p[3]}}) {
					edge = Math.min(edge, edgeDist(w, q[0], q[1]) * sc);
				}
			}
			table.append(String.format(Locale.ROOT, "%s %s %s %s | %6.1f %6.1f  edge %5.1f  icon x%.2f frac %.2f  label frac %.2f  %s%n", tag, cls, name,
					hovered.equals(name) ? "HOVER" : "-", along, across, edge, iconScale, iconFrac, labelFrac, String.join(" / ", lines)));
		}
	}

	static float centroidR(float r0, float r1, float half) {
		double c = 2.0 / 3.0 * (Math.pow(r1, 3) - Math.pow(r0, 3)) / (r1 * r1 - r0 * r0);
		return (float) (c * Math.sin(half) / half);
	}

	static boolean inWedge(Back.Wedge w, float x, float y) {
		return edgeDist(w, x, y) > 0f;
	}

	/** How far a point is inside a blade (negative: outside): the least of its distances to the two arcs and two edges. */
	static float edgeDist(Back.Wedge w, float x, float y) {
		float dx = x - w.cx(), dy = y - w.cy();
		float d = Geo.hypot(dx, dy);
		float e0x = Geo.cos(w.a0()), e0y = Geo.sin(w.a0()), e1x = Geo.cos(w.a1()), e1y = Geo.sin(w.a1());
		// (signed distance to each straight edge's line: inside is towards the other edge)
		float s0 = -(dx * e0y - dy * e0x), s1 = dx * e1y - dy * e1x;
		return Math.min(Math.min(d - w.r0(), w.r1() - d), Math.min(s0, s1));
	}

	static float frac(float v) {
		float f = Math.abs(v - Math.round(v));
		return f;
	}

	static String fmt(float v) {
		return String.format(Locale.ROOT, "%.1f", v);
	}
}
