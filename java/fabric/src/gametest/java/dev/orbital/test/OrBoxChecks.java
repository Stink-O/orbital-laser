package dev.orbital.test;

import dev.orbital.client.ShaderWarmup;
import dev.orbital.client.render.OrFaces;
import dev.orbital.client.render.OrGpuRender;
import dev.orbital.orrery.OrDebris;
import dev.orbital.orrery.OrMachine;
import dev.orbital.orrery.OrRender;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

/**
 * TEST ONLY. The box renderer's behaviours, one controlled scene each, read off the pixels of a real frame (package E, job E2): what the
 * shader does with the boxes it is given, in geometry whose picture is known from where the eye is. A scene is a few boxes in a sky with no
 * ground in view, the player's eye 8 blocks from the anchor looking along +z, so a point of the scene is at a pixel the focal length of the
 * 70 degree field gives ({@link #px}); each check compares pixels of one scene with the same pixels of another that differs in the one thing
 * it asks about (a wall in the same group as the floor, or in another; a lamp that is in the group, or is not; a glow, or none).
 *
 * <p>What this says: the box is where the geometry puts it and moves where it is posed, its texture is tiled once a block across a side, the
 * ambient occlusion darkens a floor at a wall of its group and nothing of another group, block light from a lamp of the group lights a floor
 * at night, a glow brightens, the inside of a box of a block with holes is drawn, a group not posed is not drawn, a quaternion of any length
 * is its turn, depth is tested against the world's blocks, a 256-block palette reaches its last block. What it cannot: whether any of it
 * looks right to a player; the screenshots are for eyes.
 */
final class OrBoxChecks {
	/** The focal length, in pixels, of the 70 degree vertical field over 720 rows. */
	static final double F = 360.0 / Math.tan(Math.toRadians(35.0));
	static final int W = 1280, H = 720;

	private final ClientGameTestContext ctx;
	private final TestServerContext server;
	private final OrGpuRender r;
	private final Path out;
	private final double ax, ay, az;
	private final StringBuilder rep;
	private final List<String> fails;
	private BufferedImage dayBase;

	private OrBoxChecks(ClientGameTestContext ctx, TestServerContext server, OrGpuRender r, Path out, double ax, double ay, double az, StringBuilder rep, List<String> fails) {
		this.ctx = ctx;
		this.server = server;
		this.r = r;
		this.out = out;
		this.ax = ax;
		this.ay = ay;
		this.az = az;
		this.rep = rep;
		this.fails = fails;
	}

	static void run(ClientGameTestContext ctx, TestServerContext server, OrGpuRender r, Path out, double ax, double ay, double az, StringBuilder rep, List<String> fails) {
		new OrBoxChecks(ctx, server, r, out, ax, ay, az, rep, fails).all();
	}

	// ---- the scenes ----

	private static final float[] IDENT = {0, 0, 0, 0, 0, 0, 1, 0};

	private static OrRender.Palette pal(String... names) {
		return OrRender.Palette.plain(List.of(names));
	}

	private static float[] box(float cx, float cy, float cz, float hx, float hy, float hz, int block, int group) {
		return new float[] {cx, cy, cz, hx, hy, hz, block, group};
	}

	private static float[] cat(float[]... a) {
		int n = 0;
		for (float[] f : a) {
			n += f.length;
		}
		float[] o = new float[n];
		int at = 0;
		for (float[] f : a) {
			System.arraycopy(f, 0, o, at, f.length);
			at += f.length;
		}
		return o;
	}

	private static float[] yaw(float degrees, float x, float y, float z, float glow) {
		double h = Math.toRadians(degrees) / 2;
		return new float[] {x, y, z, 0, (float) Math.sin(h), 0, (float) Math.cos(h), glow};
	}

	private void all() {
		ctx.runOnClient(mc -> {
			mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
		});
		server.runCommand("tick freeze");
		server.runCommand("time set 6000");
		ctx.waitTicks(20);
		dayBase = image(shot("orbox-day-base"));

		resolved();
		tiling();
		ambientOcclusion();
		glow();
		holes();
		poses();
		depth();
		palette256();
		blockLight();
	}

	/** A scene given to the renderer, built and on the card, the frame settled: its screenshot. */
	private Path scene(String name, OrRender.Palette palette, float[] boxes, float[] poses) {
		ctx.runOnClient(mc -> r.clear());
		ctx.waitTicks(2);
		ctx.runOnClient(mc -> {
			r.setBoxes(palette, boxes);
			r.setBoxPoses(ax, ay, az, poses);
		});
		long until = System.currentTimeMillis() + 120_000;
		boolean ok = false;
		while (System.currentTimeMillis() < until) {
			ctx.waitTicks(3);
			ok = ctx.computeOnClient(mc -> r.onCard()[0] >= 1 && ShaderWarmup.ready(OrGpuRender.BOX_PIPELINE));
			if (ok) {
				break;
			}
		}
		if (!ok) {
			fails.add(name + ": the boxes were not on the card (and the pipeline built) in 120 s");
		}
		ctx.waitTicks(6);
		int[] left = ctx.computeOnClient(mc -> r.leftOut());
		if (left[0] != 0) {
			fails.add(name + ": " + left[0] + " boxes were left out");
		}
		return shot(name);
	}

	private Path shot(String name) {
		Path f = ctx.takeScreenshot(TestScreenshotOptions.of(name).withDestinationDir(out).disableCounterPrefix());
		System.out.println("[orbital-orrender] screenshot " + f);
		return f;
	}

	private static BufferedImage image(Path f) {
		try {
			return ImageIO.read(f.toFile());
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	/** Where a point of the scene (from the anchor; the eye is at (0, 0, -8)) is on the picture. */
	static double[] px(double x, double y, double z) {
		double d = z + 8.0;
		return new double[] {W / 2.0 - F * x / d, H / 2.0 - F * y / d};
	}

	/** The mean colour of the (2r+1) squared patch at a point of the scene: {r, g, b, luma}. */
	private static double[] at(BufferedImage img, double[] p, int r) {
		double R = 0, G = 0, B = 0;
		int n = 0;
		for (int j = -r; j <= r; j++) {
			for (int i = -r; i <= r; i++) {
				int u = (int) Math.round(p[0]) + i, v = (int) Math.round(p[1]) + j;
				if (u < 0 || v < 0 || u >= img.getWidth() || v >= img.getHeight()) {
					continue;
				}
				int c = img.getRGB(u, v);
				R += (c >> 16) & 255;
				G += (c >> 8) & 255;
				B += c & 255;
				n++;
			}
		}
		R /= n;
		G /= n;
		B /= n;
		return new double[] {R, G, B, 0.2126 * R + 0.7152 * G + 0.0722 * B};
	}

	private static double luma(int c) {
		return 0.2126 * ((c >> 16) & 255) + 0.7152 * ((c >> 8) & 255) + 0.0722 * (c & 255);
	}

	/** How many pixels differ from the base picture by over 30 (the channels' differences summed), and their bounding box. */
	private record Diff(int count, int minX, int minY, int maxX, int maxY) {
		double cx() {
			return (minX + maxX) / 2.0;
		}

		double width() {
			return count == 0 ? 0 : maxX - minX + 1;
		}
	}

	private static Diff diff(BufferedImage base, BufferedImage img) {
		int n = 0, minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = -1, maxY = -1;
		for (int j = 0; j < img.getHeight(); j++) {
			for (int i = 0; i < img.getWidth(); i++) {
				if (differs(base.getRGB(i, j), img.getRGB(i, j))) {
					n++;
					minX = Math.min(minX, i);
					minY = Math.min(minY, j);
					maxX = Math.max(maxX, i);
					maxY = Math.max(maxY, j);
				}
			}
		}
		return new Diff(n, minX, minY, maxX, maxY);
	}

	private static boolean differs(int p, int q) {
		return Math.abs(((p >> 16) & 255) - ((q >> 16) & 255)) + Math.abs(((p >> 8) & 255) - ((q >> 8) & 255)) + Math.abs((p & 255) - (q & 255)) > 30;
	}

	private void line(String s) {
		rep.append("- ").append(s).append('\n');
		System.out.println("[orbital-orrender] " + s);
	}

	private void expect(boolean ok, String what) {
		if (!ok) {
			fails.add(what);
		}
	}

	// ---- the checks ----

	/** What the machine's and the rubble's palettes' blocks come to in the game's models and atlas: no block left out, holes and light where they belong. */
	private void resolved() {
		rep.append("\n## The palettes' blocks as the game's models make them\n\n| block | holes | solid | light | faces |\n|---|---|---|---|---|\n");
		List<String> names = new ArrayList<>(OrMachine.PALETTE);
		names.addAll(OrDebris.BLOCKS);
		names.addAll(List.of("minecraft:glowstone", "minecraft:copper_grate"));
		OrRender.Palette pal = OrRender.Palette.plain(names);
		List<OrFaces.Block> blocks = ctx.computeOnClient(mc -> OrFaces.resolve(pal, "test"));
		for (int i = 0; i < names.size(); i++) {
			OrFaces.Block b = blocks.get(i);
			if (b == null) {
				fails.add(names.get(i) + " did not resolve");
				rep.append("| ").append(names.get(i)).append(" | not resolved | | | |\n");
				continue;
			}
			int faces = 0;
			for (OrFaces.Face f : b.faces()) {
				faces += f == null ? 0 : 1;
			}
			rep.append(String.format(Locale.ROOT, "| %s | %s | %s | %d | %d |\n", names.get(i), b.holes(), b.solid(), b.light(), faces));
		}
		// (what the game says, against what Horizon's palette flags assume: OrShadingGoldenTest's SOLID and LIGHT)
		for (int i = 0; i < OrMachine.PALETTE.size(); i++) {
			OrFaces.Block b = blocks.get(i);
			if (b == null) {
				continue;
			}
			expect(b.solid() == (i != 6), OrMachine.PALETTE.get(i) + ": solid " + b.solid() + ", the shading golden assumes " + (i != 6));
			expect(b.light() == (i == 7 ? 15 : 0), OrMachine.PALETTE.get(i) + ": light " + b.light() + ", the shading golden assumes " + (i == 7 ? 15 : 0));
		}
		expect(blocks.get(6) != null && blocks.get(6).holes(), "copper_grate has holes");
		int leaves = OrMachine.PALETTE.size() + OrDebris.BLOCKS.indexOf("minecraft:oak_leaves");
		expect(blocks.get(leaves) != null && blocks.get(leaves).holes() && !blocks.get(leaves).solid(), "oak_leaves has holes");
		int water = OrMachine.PALETTE.size() + OrDebris.WATER;
		expect(blocks.get(water) != null && !blocks.get(water).holes() && !blocks.get(water).solid(), "water is translucent: not solid, no holes");
		int grass = OrMachine.PALETTE.size() + OrDebris.BLOCKS.indexOf("minecraft:grass_block");
		expect(blocks.get(grass) != null && blocks.get(grass).faces()[2].tint() == 0x91BD59, "grass_block's top takes the palette's tint");
		int spruce = OrMachine.PALETTE.size() + OrDebris.BLOCKS.indexOf("minecraft:spruce_leaves");
		expect(blocks.get(spruce) != null && blocks.get(spruce).faces()[2].tint() == 0x619961, "spruce_leaves takes its tint");
		int glowstone = OrMachine.PALETTE.size() + OrDebris.BLOCKS.size();
		expect(blocks.get(glowstone) != null && blocks.get(glowstone).light() == 15, "glowstone gives light 15");
		rep.append('\n');
	}

	/** One box 4 by 2 by 2 face-on to the eye: its texture repeats once a block (the picture one block along matches, half a block along does not). */
	private void tiling() {
		Path f = scene("orbox-tiling", pal("minecraft:copper_block"), box(0, 0, 0, 2, 1, 1, 0, 0), IDENT);
		BufferedImage img = image(f);
		// the face at z = -1, 7 blocks from the eye: x from -2 to 2, y from -1 to 1
		double u0 = px(2, 0, -1)[0], u1 = px(-2, 0, -1)[0], v0 = px(0, 1, -1)[1], v1 = px(0, -1, -1)[1];
		double tile = (u1 - u0) / 4.0;
		Diff d = diff(dayBase, img);
		line(String.format(Locale.ROOT, "tiling: the box changed %d pixels, x %d-%d, expected the face at x %.0f-%.0f (tiles %.1f px)", d.count, d.minX, d.maxX, u0, u1, tile));
		expect(Math.abs(d.minX - u0) < 4 && Math.abs(d.maxX - u1) < 4, "tiling: the face is not where the geometry puts it: x " + d.minX + "-" + d.maxX + " against " + u0 + "-" + u1);
		double match = shiftScore(img, u0 + 4, u1 - 4, v0 + 4, v1 - 4, (int) Math.round(tile), 0);
		double match2 = shiftScore(img, u0 + 4, u1 - 4, v0 + 4, v1 - 4, (int) Math.round(2 * tile), 0);
		double half = shiftScore(img, u0 + 4, u1 - 4, v0 + 4, v1 - 4, (int) Math.round(tile / 2), 0);
		double down = shiftScore(img, u0 + 4, u1 - 4, v0 + 4, v1 - 4, 0, (int) Math.round(tile));
		double halfDown = shiftScore(img, u0 + 4, u1 - 4, v0 + 4, v1 - 4, 0, (int) Math.round(tile / 2));
		line(String.format(Locale.ROOT, "tiling: mean luma difference a block along %.2f, two blocks %.2f, half a block %.2f; a block down %.2f, half a block down %.2f", match, match2, half, down, halfDown));
		expect(match < 0.5 * half && match2 < 0.5 * half, "tiling: the texture does not repeat once a block across (a block along " + match + ", half a block " + half + ")");
		expect(down < 0.5 * halfDown, "tiling: the texture does not repeat once a block up (a block " + down + ", half a block " + halfDown + ")");
		// (and not a flat colour: the half block shift sees the texture)
		expect(half > 1.0, "tiling: the face has no texture to speak of (half a block shift " + half + ")");
	}

	/** The mean absolute difference in luma between the picture and itself shifted by (du, dv) pixels, over the rectangle. */
	private static double shiftScore(BufferedImage img, double u0, double u1, double v0, double v1, int du, int dv) {
		double sum = 0;
		long n = 0;
		for (int j = (int) v0; j < (int) v1 - dv; j++) {
			for (int i = (int) u0; i < (int) u1 - du; i++) {
				sum += Math.abs(luma(img.getRGB(i, j)) - luma(img.getRGB(i + du, j + dv)));
				n++;
			}
		}
		return sum / n;
	}

	/** A floor with a wall standing on one side: in the same group the floor beside the wall's foot is darker, in another group it is not. */
	private void ambientOcclusion() {
		OrRender.Palette p = pal("minecraft:polished_deepslate", "minecraft:copper_block");
		float[] floor = box(0, -3, 1, 3, 0.5f, 3, 0, 0);
		float[] groupPoses = cat(IDENT, IDENT);
		BufferedImage same = image(scene("orbox-ao-same-group", p, cat(floor, box(2.5f, -1.5f, 1, 0.5f, 1, 3, 1, 0)), groupPoses));
		BufferedImage apart = image(scene("orbox-ao-other-group", p, cat(floor, box(2.5f, -1.5f, 1, 0.5f, 1, 3, 1, 1)), groupPoses));
		// the floor's top at y = -2.5; the wall's inner side at x = 2: 0.3 block from the foot, and far from it
		double[] near = px(1.7, -2.5, 1.0), far = px(-1.5, -2.5, 1.0);
		double[] a = at(same, near, 2), b = at(apart, near, 2), c = at(same, far, 2), d = at(apart, far, 2);
		double ratioNear = a[3] / b[3], ratioFar = c[3] / d[3];
		line(String.format(Locale.ROOT, "ambient occlusion: the floor 0.3 block from the wall's foot has luma %.1f in the same group against %.1f in another (%.2f of it; the world's smooth occlusion"
				+ " there is 0.72); far from the wall %.1f against %.1f (%.2f)", a[3], b[3], ratioNear, c[3], d[3], ratioFar));
		expect(ratioNear < 0.85 && ratioNear > 0.5, "ambient occlusion: the floor at the wall's foot should be about 0.72 of what it is with the wall in another group, not " + ratioNear);
		expect(Math.abs(ratioFar - 1.0) < 0.04, "ambient occlusion: the floor far from the wall should be the same in both, not " + ratioFar);
	}

	/** A group's glow: the same box brighter. */
	private void glow() {
		OrRender.Palette p = pal("minecraft:copper_block");
		float[] b = box(0, 0, 0, 2, 1, 1, 0, 0);
		BufferedImage plain = image(scene("orbox-glow-0", p, b, IDENT));
		BufferedImage lit = image(scene("orbox-glow-1", p, b, new float[] {0, 0, 0, 0, 0, 0, 1, 1}));
		double[] c = at(plain, px(1, 0.5, -1), 12), g = at(lit, px(1, 0.5, -1), 12);
		line(String.format(Locale.ROOT, "glow: the box's face has luma %.1f with no glow and %.1f with a glow of 1 (%.2f times)", c[3], g[3], g[3] / c[3]));
		expect(g[3] > 1.3 * c[3], "glow: a glow of 1 should brighten the face, not " + c[3] + " -> " + g[3]);
	}

	/** A block with holes shows the inside of its box through them; a solid block's back is not drawn. */
	private void holes() {
		float[] turn = yaw(35f, 0, 0, 0, 0);
		double h = Math.toRadians(35);
		for (String block : new String[] {"minecraft:copper_grate", "minecraft:copper_block"}) {
			BufferedImage img = image(scene("orbox-holes-" + block.substring(10), pal(block), box(0, 0, 0, 1, 1, 1, 0, 0), turn));
			// the silhouette: the eight corners of the box turned 35 degrees about the vertical, as a convex hull on the picture
			List<double[]> pts = new ArrayList<>();
			for (int sx = -1; sx <= 1; sx += 2) {
				for (int sy = -1; sy <= 1; sy += 2) {
					for (int sz = -1; sz <= 1; sz += 2) {
						double x = sx * Math.cos(h) + sz * Math.sin(h), z = -sx * Math.sin(h) + sz * Math.cos(h);
						pts.add(px(x, sy, z));
					}
				}
			}
			List<double[]> hull = hull(pts);
			int inside = 0, same = 0;
			for (int j = 0; j < H; j++) {
				for (int i = 0; i < W; i++) {
					if (in(hull, i + 0.5, j + 0.5) && shrunk(hull, i + 0.5, j + 0.5, 3.0)) {
						inside++;
						if (!differs(dayBase.getRGB(i, j), img.getRGB(i, j))) {
							same++;
						}
					}
				}
			}
			double share = (double) same / Math.max(1, inside);
			line(String.format(Locale.ROOT, "holes: %s turned 35 degrees: %d of %d pixels inside its silhouette show the sky (%.1f%%)", block, same, inside, 100 * share));
			if (block.endsWith("copper_block")) {
				expect(share < 0.02, "holes: a solid box should cover its silhouette, " + 100 * share + "% shows the sky");
			} else {
				expect(share < 0.25, "holes: a box with holes should show its inside through them, " + 100 * share + "% shows the sky");
			}
		}
	}

	private static List<double[]> hull(List<double[]> pts) {
		List<double[]> p = new ArrayList<>(pts);
		p.sort((a, b) -> a[0] != b[0] ? Double.compare(a[0], b[0]) : Double.compare(a[1], b[1]));
		List<double[]> h = new ArrayList<>();
		for (int pass = 0; pass < 2; pass++) {
			int start = h.size();
			for (double[] q : p) {
				while (h.size() >= start + 2 && cross(h.get(h.size() - 2), h.get(h.size() - 1), q) <= 0) {
					h.remove(h.size() - 1);
				}
				h.add(q);
			}
			h.remove(h.size() - 1);
			java.util.Collections.reverse(p);
		}
		return h;
	}

	private static double cross(double[] o, double[] a, double[] b) {
		return (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0]);
	}

	private static boolean in(List<double[]> hull, double x, double y) {
		for (int i = 0; i < hull.size(); i++) {
			double[] a = hull.get(i), b = hull.get((i + 1) % hull.size());
			if (cross(a, b, new double[] {x, y}) < 0) {
				return false;
			}
		}
		return true;
	}

	/** Whether the point is at least `m` pixels inside every edge of the hull (so edge pixels' antialiasing and rounding do not count). */
	private static boolean shrunk(List<double[]> hull, double x, double y, double m) {
		for (int i = 0; i < hull.size(); i++) {
			double[] a = hull.get(i), b = hull.get((i + 1) % hull.size());
			double len = Math.hypot(b[0] - a[0], b[1] - a[1]);
			if (cross(a, b, new double[] {x, y}) / len < m) {
				return false;
			}
		}
		return true;
	}

	/** A group not posed is not drawn; one moved is where the move puts it; a quaternion of any length is its turn; a quarter turn narrows the box. */
	private void poses() {
		OrRender.Palette p = pal("minecraft:copper_block");
		float[] b = box(0, 0, 0, 2, 1, 1, 0, 0);
		Diff hidden = diff(dayBase, image(scene("orbox-pose-hidden", p, b, new float[] {0, 0, 0, 0, 0, 0, 0, 0})));
		line("poses: a group with a zero quaternion changed " + hidden.count + " pixels");
		expect(hidden.count < 30, "poses: a group with a zero quaternion must not be drawn (" + hidden.count + " pixels)");
		Diff past = diff(dayBase, image(scene("orbox-pose-none", p, b, new float[0])));
		line("poses: a group past the end of the poses changed " + past.count + " pixels");
		expect(past.count < 30, "poses: a group past the end of the poses must not be drawn (" + past.count + " pixels)");
		Diff home = diff(dayBase, image(scene("orbox-pose-home", p, b, IDENT)));
		Diff moved = diff(dayBase, image(scene("orbox-pose-moved", p, b, new float[] {2, 0, 0, 0, 0, 0, 1, 0})));
		// 2 blocks to +x is to the left of the picture: 2 blocks at 7 blocks (the face's distance) is f * 2 / 7 pixels
		double shift = home.cx() - moved.cx();
		double want = F * 2.0 / 7.0;
		line(String.format(Locale.ROOT, "poses: moved 2 blocks along +x the box's face moved %.1f px to the left (the geometry says %.1f)", shift, want));
		expect(Math.abs(shift - want) < 4, "poses: moving the group 2 blocks should move its face " + want + " px, not " + shift);
		Diff stretched = diff(dayBase, image(scene("orbox-pose-long-quaternion", p, b, new float[] {0, 0, 0, 0, 0, 0, 5, 0})));
		line("poses: a quaternion (0, 0, 0, 5) changed " + stretched.count + " pixels against " + home.count + " for (0, 0, 0, 1)");
		expect(stretched.count == home.count && stretched.minX == home.minX && stretched.maxX == home.maxX, "poses: a quaternion of length 5 must be the same turn as a unit one");
		Diff quarter = diff(dayBase, image(scene("orbox-pose-quarter-turn", p, b, yaw(90f, 0, 0, 0, 0))));
		line(String.format(Locale.ROOT, "poses: a quarter turn about the vertical: the box %.0f px wide against %.0f", quarter.width(), home.width()));
		expect(quarter.width() < 0.7 * home.width() && quarter.count > 500, "poses: a quarter turn should show the 2 block side of a 4 block box: " + quarter.width() + " against " + home.width());
	}

	/** A block of the world in front of a box hides it: the boxes are depth tested against the world and the world's depth stays. */
	private void depth() {
		OrRender.Palette p = pal("minecraft:copper_block");
		float[] b = box(0, 0, 0, 1, 1, 1, 0, 0);
		BufferedImage open = image(scene("orbox-depth-open", p, b, IDENT));
		// a stone block of the world 4 blocks from the eye, in front of the middle of the picture
		server.runCommand("setblock 0 121 4 minecraft:stone");
		ctx.waitTicks(10);
		BufferedImage behind = image(shot("orbox-depth-behind-stone"));
		server.runCommand("setblock 0 121 4 minecraft:air");
		ctx.waitTicks(10);
		double[] c0 = at(open, new double[] {640, 380}, 6), c1 = at(behind, new double[] {640, 380}, 6);
		line(String.format(Locale.ROOT, "depth: the middle of the box is rgb %.0f %.0f %.0f; with a stone block of the world in front, %.0f %.0f %.0f", c0[0], c0[1], c0[2], c1[0], c1[1], c1[2]));
		expect(c0[0] > c0[2] + 25, "depth: the box should be copper-coloured at the middle of the picture: " + c0[0] + " " + c0[1] + " " + c0[2]);
		expect(Math.abs(c1[0] - c1[1]) < 14 && Math.abs(c1[1] - c1[2]) < 14, "depth: the stone in front of the box should hide it: " + c1[0] + " " + c1[1] + " " + c1[2]);
	}

	/** A palette of 256 blocks reaches its last: the box of block 255 is copper, the box of block 0 stone. */
	private void palette256() {
		String[] names = new String[256];
		java.util.Arrays.fill(names, "minecraft:stone");
		names[255] = "minecraft:copper_block";
		BufferedImage img = image(scene("orbox-palette-256", OrRender.Palette.plain(List.of(names)), cat(box(-1.5f, 0, 0, 1, 1, 1, 0, 0), box(1.5f, 0, 0, 1, 1, 1, 255, 0)), IDENT));
		// +x is the left of the picture: the box of block 255 is at x = +1.5, its face 7 blocks off
		double[] copper = at(img, px(1.5, 0, -1), 10), stone = at(img, px(-1.5, 0, -1), 10);
		line(String.format(Locale.ROOT, "a 256 block palette: block 255's box is rgb %.0f %.0f %.0f, block 0's %.0f %.0f %.0f", copper[0], copper[1], copper[2], stone[0], stone[1], stone[2]));
		expect(copper[0] > copper[2] + 25, "a 256 block palette: block 255 should be copper");
		expect(Math.abs(stone[0] - stone[2]) < 14, "a 256 block palette: block 0 should be stone (grey)");
	}

	/** At night a lamp of the group lights the floor beside it; a lamp of another group does not. */
	private void blockLight() {
		server.runCommand("time set 18000");
		ctx.waitTicks(40);
		shot("orbox-night-base");
		OrRender.Palette p = pal("minecraft:polished_deepslate", "minecraft:waxed_copper_bulb[lit=true]");
		float[] floor = box(0, -3, 1, 3, 0.5f, 3, 0, 0);
		float[] lamp0 = box(0, -2, 1, 0.5f, 0.5f, 0.5f, 1, 0), lamp1 = box(0, -2, 1, 0.5f, 0.5f, 0.5f, 1, 1);
		BufferedImage same = image(scene("orbox-light-same-group", p, cat(floor, lamp0), cat(IDENT, IDENT)));
		BufferedImage apart = image(scene("orbox-light-other-group", p, cat(floor, lamp1), cat(IDENT, IDENT)));
		double[] near = px(1.5, -2.5, 1.0), far = px(-2.5, -2.5, 1.0);
		double[] a = at(same, near, 2), b = at(apart, near, 2), c = at(same, far, 2), d = at(apart, far, 2);
		line(String.format(Locale.ROOT, "block light at night: the floor 1 block from the lamp has luma %.1f with the lamp in its group against %.1f with it in another; 3 blocks away %.1f against %.1f", a[3], b[3], c[3], d[3]));
		expect(a[3] > 1.5 * b[3] + 2, "block light: a lamp of the floor's group should light the floor at night: " + a[3] + " against " + b[3]);
		expect(c[3] > 1.3 * d[3] + 2, "block light: the light should reach 3 blocks: " + c[3] + " against " + d[3]);
		expect(a[3] > c[3], "block light: the floor nearer the lamp should be the brighter: " + a[3] + " against " + c[3]);
		server.runCommand("time set 6000");
		ctx.waitTicks(20);
	}
}
