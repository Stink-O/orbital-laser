package dev.orbital.client.wheel;

import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.orbital.uplink.Geo;
import dev.orbital.uplink.Shape;
import dev.orbital.uplink.Shape.Stroke;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

/**
 * The Uplink's shapes drawn with the game's own GUI drawing: what Horizon's `ui.paint` does with the same list (anti-aliased
 * ring sectors, lines, fans and rounded boxes, text at whole screen pixels a font pixel, pictures). Every filled shape is
 * triangles in the game's GUI pipeline with a one-screen-pixel fringe fading out along its edges (the anti-aliasing); a run of
 * shapes goes to the game as one element, text and pictures as their own, in the list's order.
 */
public final class UplinkPaint {
	private UplinkPaint() {}

	private static final Matrix3x2fc IDENTITY = new Matrix3x2f();

	/** The game's text as the Uplink measures it: `size` GUI pixels a font pixel. */
	public static final Geo.Widths WIDTHS = (text, size) -> Minecraft.getInstance().font.width(text) * size;

	/** The GUI as the Uplink lays out on it: its size in GUI pixels and how many screen pixels one is. */
	public static Geo.Map map() {
		var w = Minecraft.getInstance().getWindow();
		return Geo.Map.of(w.getGuiScaledWidth(), w.getGuiScaledHeight(), w.getGuiScale());
	}

	/** A run of coloured quads (four corners each: x, y pairs and their colours), one element of the game's GUI. */
	private record Quads(float[] xy, int[] col, int n, ScreenRectangle bounds) implements GuiElementRenderState {
		@Override
		public void buildVertices(VertexConsumer vc) {
			for (int i = 0; i < n; i++) {
				vc.addVertexWith2DPose(IDENTITY, xy[2 * i], xy[2 * i + 1]).setColor(col[i]);
			}
		}

		@Override
		public RenderPipeline pipeline() {
			return RenderPipelines.GUI;
		}

		@Override
		public TextureSetup textureSetup() {
			return TextureSetup.noTexture();
		}

		@Override
		public ScreenRectangle scissorArea() {
			return null;
		}
	}

	/** A picture: textured quads (x, y, u, v a corner) in one tint. */
	private record Picture(float[] v, int[] col, int n, GpuTextureView view, GpuSampler sampler, ScreenRectangle bounds) implements GuiElementRenderState {
		@Override
		public void buildVertices(VertexConsumer vc) {
			for (int i = 0; i < n; i++) {
				vc.addVertexWith2DPose(IDENTITY, v[4 * i], v[4 * i + 1]).setUv(v[4 * i + 2], v[4 * i + 3]).setColor(col[i]);
			}
		}

		@Override
		public RenderPipeline pipeline() {
			return RenderPipelines.GUI_TEXTURED;
		}

		@Override
		public TextureSetup textureSetup() {
			return TextureSetup.singleTexture(view, sampler);
		}

		@Override
		public ScreenRectangle scissorArea() {
			return null;
		}
	}

	/** The quads being gathered. */
	private static final class Mesh {
		float[] xy = new float[1 << 14];
		int[] col = new int[1 << 13];
		int n;
		float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;

		private void vertex(float x, float y, int c) {
			if (n == col.length) {
				col = java.util.Arrays.copyOf(col, 2 * n);
				xy = java.util.Arrays.copyOf(xy, 4 * n);
			}
			xy[2 * n] = x;
			xy[2 * n + 1] = y;
			col[n++] = c;
			x0 = Math.min(x0, x);
			y0 = Math.min(y0, y);
			x1 = Math.max(x1, x);
			y1 = Math.max(y1, y);
		}

		/** A quad a, b, c, d in order round it, either way round: the game culls one way, so it is turned to the other if need be. */
		void quad(float ax, float ay, int ac, float bx, float by, int bc, float cx, float cy, int cc, float dx, float dy, int dc) {
			if (((ac | bc | cc | dc) >>> 24) == 0) {
				return;
			}
			float area = ax * by - bx * ay + bx * cy - cx * by + cx * dy - dx * cy + dx * ay - ax * dy;
			if (area <= 0f) {
				vertex(ax, ay, ac);
				vertex(bx, by, bc);
				vertex(cx, cy, cc);
				vertex(dx, dy, dc);
			} else {
				vertex(dx, dy, dc);
				vertex(cx, cy, cc);
				vertex(bx, by, bc);
				vertex(ax, ay, ac);
			}
		}

		void tri(float ax, float ay, int ac, float bx, float by, int bc, float cx, float cy, int cc) {
			quad(ax, ay, ac, bx, by, bc, cx, cy, cc, cx, cy, cc);
		}

		ScreenRectangle bounds() {
			int bx = (int) Math.floor(x0) - 1, by = (int) Math.floor(y0) - 1;
			return new ScreenRectangle(bx, by, (int) Math.ceil(x1) + 1 - bx, (int) Math.ceil(y1) + 1 - by);
		}

		void clear() {
			n = 0;
			x0 = Float.MAX_VALUE;
			y0 = Float.MAX_VALUE;
			x1 = -Float.MAX_VALUE;
			y1 = -Float.MAX_VALUE;
		}
	}

	private static final Mesh MESH = new Mesh();
	/** The frame's middle of the screen (GUI pixels), screen pixels a GUI pixel, and a screen pixel in GUI pixels (the fringe's width). */
	private static float ox, oy, scale, aa;

	private static int clear(int c) {
		return c & 0xFFFFFF;
	}

	private static int alpha(int c, float k) {
		return ((int) ((c >>> 24) * k + 0.5f)) << 24 | (c & 0xFFFFFF);
	}

	/**
	 * Draws the shapes, in order, their coordinates GUI pixels from the middle of the screen. `fade` scales every opacity (1: as
	 * they are).
	 */
	public static void draw(GuiGraphicsExtractor g, List<Shape> shapes) {
		Minecraft mc = Minecraft.getInstance();
		ox = g.guiWidth() / 2f;
		oy = g.guiHeight() / 2f;
		scale = Math.max(1, mc.getWindow().getGuiScale());
		aa = 1f / scale;
		MESH.clear();
		for (Shape sh : shapes) {
			switch (sh) {
				case Shape.Sector s -> sector(s);
				case Shape.Line l -> stroke(l.pts(), l.closed(), l.stroke(), true);
				case Shape.Fan f -> fan(f);
				case Shape.Rounded r -> rounded(r);
				case Shape.Image i -> {
					flush(g);
					image(g, i);
				}
				case Shape.Label l -> {
					flush(g);
					label(g, l);
				}
			}
		}
		flush(g);
	}

	private static void flush(GuiGraphicsExtractor g) {
		if (MESH.n > 0) {
			g.guiRenderState.addGuiElement(new Quads(java.util.Arrays.copyOf(MESH.xy, 2 * MESH.n), java.util.Arrays.copyOf(MESH.col, MESH.n), MESH.n, MESH.bounds()));
		}
		MESH.clear();
	}

	/** A value in GUI pixels on the nearest whole screen pixel. */
	private static float snap(float v) {
		return Math.round(v * scale) / scale;
	}

	private static void label(GuiGraphicsExtractor g, Shape.Label l) {
		if (l.color() >>> 24 < 4) {
			return; // (the game's text takes an opacity under 4 for none given, and draws it whole)
		}
		Minecraft mc = Minecraft.getInstance();
		float w = mc.font.width(l.text()) * l.size();
		float x = l.align() == Shape.LEFT ? l.x() : l.align() == Shape.CENTER ? l.x() - w / 2f : l.x() - w;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(snap(ox + x), snap(oy + l.y()));
		pose.scale(l.size(), l.size());
		g.text(mc.font, l.text(), 0, 0, l.color(), false);
		pose.popMatrix();
	}

	private static final Map<String, Identifier> TEXTURES = new HashMap<>();
	private static final Identifier MISSING = Identifier.fromNamespaceAndPath(dev.orbital.OrbitalMod.MOD_ID, "missing");

	/** A picture's texture by the Uplink's name for it (`orbitallaser:item/KEY_icon`, `orbitallaser:item/uplink/KEY`), or null if the game has none. */
	private static Identifier texture(String name) {
		Identifier id = TEXTURES.computeIfAbsent(name, n -> {
			int at = n.indexOf(':');
			String ns = at < 0 ? "minecraft" : n.substring(0, at), path = n.substring(at + 1);
			// (the plate's pictures are GUI textures here: in the item folder the game would stitch them into its item atlas)
			path = path.startsWith("item/uplink/") ? "textures/gui/uplink/" + path.substring("item/uplink/".length()) + ".png" : "textures/" + path + ".png";
			Identifier found = Identifier.fromNamespaceAndPath(ns, path);
			return Minecraft.getInstance().getResourceManager().getResource(found).isPresent() ? found : MISSING;
		});
		return id == MISSING ? null : id;
	}

	/** The game's resources were loaded again: pictures are looked for afresh. */
	public static void reload() {
		TEXTURES.clear();
	}

	private static void image(GuiGraphicsExtractor g, Shape.Image i) {
		Identifier id = texture(i.name());
		if (id == null) {
			return; // (a laser with no picture: the plate's own tint in its colour stands)
		}
		AbstractTexture tex = Minecraft.getInstance().getTextureManager().getTexture(id);
		Geo.Rect r = i.r();
		float x0 = ox + r.x(), y0 = oy + r.y(), w = r.w(), h = r.h();
		if (i.radius() < 0.01f) {
			// (a picture on whole screen pixels, as text is: an icon's texels then cover whole pixels, never some one more than the next)
			x0 = snap(x0);
			y0 = snap(y0);
			w = Math.max(snap(w), 1f / scale);
			h = Math.max(snap(h), 1f / scale);
		}
		float rad = Math.min(i.radius(), Math.min(w, h) / 2f);
		int c = i.tint();
		float[] v;
		int n;
		if (rad < 0.01f) {
			v = new float[] {x0, y0, 0f, 0f, x0, y0 + h, 0f, 1f, x0 + w, y0 + h, 1f, 1f, x0 + w, y0, 1f, 0f};
			n = 4;
		} else {
			// (rounded corners: a fan from its middle round its outline, each corner an arc)
			float[] out = roundedOutline(x0, y0, w, h, rad);
			int pts = out.length / 2;
			v = new float[pts * 16];
			n = 0;
			float mx = x0 + w / 2f, my = y0 + h / 2f;
			for (int k = 0; k < pts; k++) {
				int q = (k + 1) % pts;
				// (round the outline as the game's own quads go: the outline runs clockwise on screen)
				n = corner(v, n, mx, my, x0, y0, w, h);
				n = corner(v, n, out[2 * q], out[2 * q + 1], x0, y0, w, h);
				n = corner(v, n, out[2 * k], out[2 * k + 1], x0, y0, w, h);
				n = corner(v, n, out[2 * k], out[2 * k + 1], x0, y0, w, h);
			}
		}
		int[] col = new int[n];
		java.util.Arrays.fill(col, c);
		int bx = (int) Math.floor(x0) - 1, by = (int) Math.floor(y0) - 1;
		ScreenRectangle bounds = new ScreenRectangle(bx, by, (int) Math.ceil(x0 + w) + 1 - bx, (int) Math.ceil(y0 + h) + 1 - by);
		g.guiRenderState.addGuiElement(new Picture(v, col, n, tex.getTextureView(), tex.getSampler(), bounds));
	}

	private static int corner(float[] v, int n, float x, float y, float x0, float y0, float w, float h) {
		v[4 * n] = x;
		v[4 * n + 1] = y;
		v[4 * n + 2] = (x - x0) / w;
		v[4 * n + 3] = (y - y0) / h;
		return n + 1;
	}

	/** A rounded rectangle's outline, clockwise on screen from the top's left end. */
	private static float[] roundedOutline(float x, float y, float w, float h, float rad) {
		if (rad < 0.01f) {
			return new float[] {x, y, x + w, y, x + w, y + h, x, y + h};
		}
		int k = Math.max(2, Math.min(16, (int) Math.ceil(rad * scale * 1.5708f / 2.5f)));
		float[] out = new float[8 * (k + 1)];
		int n = 0;
		// the four corners' middles and the bearing each arc starts at: top right, bottom right, bottom left, top left
		float[][] corners = {{x + w - rad, y + rad, -90f}, {x + w - rad, y + h - rad, 0f}, {x + rad, y + h - rad, 90f}, {x + rad, y + rad, 180f}};
		for (float[] c : corners) {
			for (int s = 0; s <= k; s++) {
				double a = Math.toRadians(c[2] + 90.0 * s / k);
				out[n++] = c[0] + rad * (float) Math.cos(a);
				out[n++] = c[1] + rad * (float) Math.sin(a);
			}
		}
		return out;
	}

	/** How many straight pieces an arc of `span` radians at radius `r` is drawn in. */
	private static int arcSteps(float span, float r) {
		return Math.max(3, Math.min(200, (int) Math.ceil(span * r * scale / 4f)));
	}

	private static void sector(Shape.Sector s) {
		float cx = ox + s.cx(), cy = oy + s.cy();
		float span = s.end() - s.start();
		boolean whole = span >= Geo.TAU - 1e-4f;
		float width = s.outer() - s.inner();
		boolean filled = ((s.innerC() | s.outerC()) >>> 24) != 0;
		if (filled && width < 1.5f * aa && s.innerC() == s.outerC()) {
			// (a hairline of a ring: a line along its middle)
			float r = (s.inner() + s.outer()) / 2f;
			stroke(arc(cx, cy, r, s.start(), s.end(), whole), whole, new Stroke(width, s.innerC(), 0f, 0f), false, 0f, 0f);
			filled = false;
		}
		int n = arcSteps(span, s.outer());
		if (filled) {
			float in = s.inner(), out = s.outer();
			int ci = s.innerC(), co = s.outerC();
			float h = aa / 2f;
			float px = 0f, py = 0f;
			for (int k = 0; k <= n; k++) {
				float a = s.start() + span * k / n;
				float c = (float) Math.cos(a), sn = (float) Math.sin(a);
				if (k > 0) {
					if (in > h) {
						band(cx, cy, px, py, c, sn, in - h, in + h, clear(ci), ci);
						band(cx, cy, px, py, c, sn, in + h, out - h, ci, co);
					} else {
						MESH.tri(cx, cy, ci, cx + px * (out - h), cy + py * (out - h), co, cx + c * (out - h), cy + sn * (out - h), co);
					}
					band(cx, cy, px, py, c, sn, out - h, out + h, co, clear(co));
				}
				px = c;
				py = sn;
			}
			if (!whole) {
				// (its two straight edges: a fringe a screen pixel out from each)
				for (int e = 0; e < 2; e++) {
					float a = e == 0 ? s.start() : s.end();
					float c = (float) Math.cos(a), sn = (float) Math.sin(a);
					float tx = (e == 0 ? sn : -sn) * aa, ty = (e == 0 ? -c : c) * aa;
					float r0 = Math.max(in, 0f), r1 = out;
					MESH.quad(cx + c * r0, cy + sn * r0, ci, cx + c * r1, cy + sn * r1, co, cx + c * r1 + tx, cy + sn * r1 + ty, clear(co), cx + c * r0 + tx,
							cy + sn * r0 + ty, clear(ci));
				}
			}
		}
		if (s.stroke() != null) {
			float[] pts;
			if (whole) {
				// (a whole ring's outline: its outer edge, and its inner one)
				stroke(arc(cx, cy, s.outer(), s.start(), s.end(), true), true, s.stroke(), false, 0f, 0f);
				if (s.inner() > 0.01f) {
					stroke(arc(cx, cy, s.inner(), s.start(), s.end(), true), true, s.stroke(), false, 0f, 0f);
				}
				return;
			}
			float[] outer = arc(cx, cy, s.outer(), s.start(), s.end(), false);
			if (s.inner() > 0.01f) {
				float[] inner = arc(cx, cy, s.inner(), s.start(), s.end(), false);
				pts = new float[outer.length + inner.length];
				System.arraycopy(outer, 0, pts, 0, outer.length);
				for (int k = 0; k < inner.length / 2; k++) {
					pts[outer.length + 2 * k] = inner[inner.length - 2 - 2 * k];
					pts[outer.length + 2 * k + 1] = inner[inner.length - 1 - 2 * k];
				}
			} else {
				pts = java.util.Arrays.copyOf(outer, outer.length + 2);
				pts[outer.length] = cx;
				pts[outer.length + 1] = cy;
			}
			stroke(pts, true, s.stroke(), false, 0f, 0f);
		}
	}

	/** Between two bearings (unit vectors p and c) the band from radius r0 to r1, its colour running from c0 to c1. */
	private static void band(float cx, float cy, float px, float py, float c, float s, float r0, float r1, int c0, int c1) {
		MESH.quad(cx + px * r0, cy + py * r0, c0, cx + px * r1, cy + py * r1, c1, cx + c * r1, cy + s * r1, c1, cx + c * r0, cy + s * r0, c0);
	}

	/** An arc's points, absolute (a whole circle without its last point repeated). */
	private static float[] arc(float cx, float cy, float r, float a0, float a1, boolean whole) {
		int n = arcSteps(a1 - a0, r);
		int pts = whole ? n : n + 1;
		float[] out = new float[2 * pts];
		for (int k = 0; k < pts; k++) {
			double a = a0 + (double) (a1 - a0) * k / n;
			out[2 * k] = cx + r * (float) Math.cos(a);
			out[2 * k + 1] = cy + r * (float) Math.sin(a);
		}
		return out;
	}

	private static void fan(Shape.Fan f) {
		float cx = ox + f.cx(), cy = oy + f.cy();
		float[] rim = f.rim();
		int n = rim.length / 2;
		float[] abs = new float[rim.length];
		for (int k = 0; k < n; k++) {
			abs[2 * k] = ox + rim[2 * k];
			abs[2 * k + 1] = oy + rim[2 * k + 1];
		}
		for (int k = 0; k < n; k++) {
			int q = (k + 1) % n;
			MESH.tri(cx, cy, f.cc(), abs[2 * k], abs[2 * k + 1], f.rc(), abs[2 * q], abs[2 * q + 1], f.rc());
		}
		fringe(abs, f.rc());
	}

	private static void rounded(Shape.Rounded r) {
		Geo.Rect b = r.r();
		float[] out = roundedOutline(ox + b.x(), oy + b.y(), b.w(), b.h(), Math.min(r.radius(), Math.min(b.w(), b.h()) / 2f));
		if (r.fill() >>> 24 != 0) {
			float mx = ox + b.x() + b.w() / 2f, my = oy + b.y() + b.h() / 2f;
			int n = out.length / 2;
			for (int k = 0; k < n; k++) {
				int q = (k + 1) % n;
				MESH.tri(mx, my, r.fill(), out[2 * k], out[2 * k + 1], r.fill(), out[2 * q], out[2 * q + 1], r.fill());
			}
			fringe(out, r.fill());
		}
		if (r.stroke() != null) {
			stroke(out, true, r.stroke(), false, 0f, 0f);
		}
	}

	/** A filled outline's soft edge: a screen pixel out from it all round, fading to nothing. */
	private static void fringe(float[] p, int c) {
		int n = p.length / 2;
		if (n < 3 || c >>> 24 == 0) {
			return;
		}
		float area = 0f;
		for (int k = 0; k < n; k++) {
			int q = (k + 1) % n;
			area += p[2 * k] * p[2 * q + 1] - p[2 * q] * p[2 * k + 1];
		}
		// (out from the shape: to the right of the way round it when it runs clockwise on screen, positive area with y down)
		float side = area >= 0f ? 1f : -1f;
		float[] off = offsets(p, true);
		for (int k = 0; k < n; k++) {
			int q = (k + 1) % n;
			float ax = p[2 * k], ay = p[2 * k + 1], bx = p[2 * q], by = p[2 * q + 1];
			MESH.quad(ax, ay, c, bx, by, c, bx + off[2 * q] * side * aa, by + off[2 * q + 1] * side * aa, clear(c), ax + off[2 * k] * side * aa,
					ay + off[2 * k + 1] * side * aa, clear(c));
		}
	}

	/**
	 * At each point of a line, the way across it (to the right of its direction, y down), mitred where two pieces meet so a
	 * line offset by it keeps its width; never longer than 2.5 at a sharp corner.
	 */
	private static float[] offsets(float[] p, boolean closed) {
		int n = p.length / 2;
		float[] out = new float[p.length];
		for (int k = 0; k < n; k++) {
			int a = k > 0 ? k - 1 : closed ? n - 1 : -1, b = k < n - 1 ? k + 1 : closed ? 0 : -1;
			float nx = 0f, ny = 0f, mx = 0f, my = 0f;
			boolean hasA = false, hasB = false;
			if (a >= 0) {
				float dx = p[2 * k] - p[2 * a], dy = p[2 * k + 1] - p[2 * a + 1];
				float len = (float) Math.sqrt(dx * dx + dy * dy);
				if (len > 1e-6f) {
					nx = dy / len;
					ny = -dx / len;
					hasA = true;
				}
			}
			if (b >= 0) {
				float dx = p[2 * b] - p[2 * k], dy = p[2 * b + 1] - p[2 * k + 1];
				float len = (float) Math.sqrt(dx * dx + dy * dy);
				if (len > 1e-6f) {
					mx = dy / len;
					my = -dx / len;
					hasB = true;
				}
			}
			if (hasA && hasB) {
				float d = 1f + nx * mx + ny * my;
				float k2 = d < 0.4f ? 2.5f : 1f / d;
				float sx = (nx + mx), sy = (ny + my);
				if (d < 0.4f) {
					float len = (float) Math.sqrt(sx * sx + sy * sy);
					if (len < 1e-4f) {
						sx = nx;
						sy = ny;
						len = 1f;
					}
					sx /= len;
					sy /= len;
				} else {
					sx *= k2;
					sy *= k2;
					k2 = 1f;
				}
				out[2 * k] = sx * k2;
				out[2 * k + 1] = sy * k2;
			} else if (hasA) {
				out[2 * k] = nx;
				out[2 * k + 1] = ny;
			} else if (hasB) {
				out[2 * k] = mx;
				out[2 * k + 1] = my;
			}
		}
		return out;
	}

	/** A line through the points (GUI pixels from the middle of the screen when `relative`), solid or dashed. */
	private static void stroke(float[] pts, boolean closed, Stroke st, boolean relative) {
		if (st == null) {
			return;
		}
		float[] p = pts;
		if (relative) {
			p = new float[pts.length];
			for (int k = 0; k < pts.length; k += 2) {
				p[k] = ox + pts[k];
				p[k + 1] = oy + pts[k + 1];
			}
		}
		stroke(p, closed, st, true, st.on(), st.off());
	}

	private static void stroke(float[] p, boolean closed, Stroke st, boolean caps, float on, float off) {
		if (st == null || st.color() >>> 24 == 0 || p.length < 4) {
			return;
		}
		if (on > 0f && off > 0f) {
			dashes(p, closed, st, on, off);
			return;
		}
		p = distinct(p, closed);
		int n = p.length / 2;
		if (n < 2) {
			return;
		}
		float w = st.width(), hw = w / 2f;
		if (caps && !closed) {
			// (its ends reach half its width past its end points, as a round end does)
			p = p.clone();
			extend(p, 0, 1, hw);
			extend(p, n - 1, n - 2, hw);
		}
		float[] off2 = offsets(p, closed);
		// the rails across it and the opacity at each: a core with a soft edge either side, or for a hairline a ridge
		float[] rail;
		float[] al;
		if (w >= aa) {
			rail = new float[] {-(hw + aa / 2f), -(hw - aa / 2f), hw - aa / 2f, hw + aa / 2f};
			al = new float[] {0f, 1f, 1f, 0f};
		} else {
			rail = new float[] {-aa, 0f, aa};
			al = new float[] {0f, w / aa, 0f};
		}
		int segs = closed ? n : n - 1;
		for (int k = 0; k < segs; k++) {
			int q = (k + 1) % n;
			for (int r = 0; r + 1 < rail.length; r++) {
				int c0 = alpha(st.color(), al[r]), c1 = alpha(st.color(), al[r + 1]);
				MESH.quad(p[2 * k] + off2[2 * k] * rail[r], p[2 * k + 1] + off2[2 * k + 1] * rail[r], c0, p[2 * k] + off2[2 * k] * rail[r + 1],
						p[2 * k + 1] + off2[2 * k + 1] * rail[r + 1], c1, p[2 * q] + off2[2 * q] * rail[r + 1], p[2 * q + 1] + off2[2 * q + 1] * rail[r + 1], c1,
						p[2 * q] + off2[2 * q] * rail[r], p[2 * q + 1] + off2[2 * q + 1] * rail[r], c0);
			}
		}
	}

	/** Point `i` moved `by` further from point `from`. */
	private static void extend(float[] p, int i, int from, float by) {
		float dx = p[2 * i] - p[2 * from], dy = p[2 * i + 1] - p[2 * from + 1];
		float len = (float) Math.sqrt(dx * dx + dy * dy);
		if (len > 1e-6f) {
			p[2 * i] += dx / len * by;
			p[2 * i + 1] += dy / len * by;
		}
	}

	/** The points less any that repeats the one before it. */
	private static float[] distinct(float[] p, boolean closed) {
		int n = p.length / 2, m = 0;
		float[] out = new float[p.length];
		for (int k = 0; k < n; k++) {
			if (m > 0 && Math.abs(p[2 * k] - out[2 * m - 2]) < 1e-5f && Math.abs(p[2 * k + 1] - out[2 * m - 1]) < 1e-5f) {
				continue;
			}
			out[2 * m] = p[2 * k];
			out[2 * m + 1] = p[2 * k + 1];
			m++;
		}
		if (closed && m > 1 && Math.abs(out[0] - out[2 * m - 2]) < 1e-5f && Math.abs(out[1] - out[2 * m - 1]) < 1e-5f) {
			m--;
		}
		return m == n ? out : java.util.Arrays.copyOf(out, 2 * m);
	}

	/**
	 * A dashed line: `on` drawn, `off` left out, along its length. The dash's phase is kept within one period (in doubles), and a
	 * step that reaches a dash's end snaps to it: with a running float sum the steps fell under its precision once it had grown,
	 * and the loop never ended (seen at 2560 x 1366, GUI scale 3, the game frozen on opening the wheel).
	 */
	/** The most dashes one line is cut into (a screen holds a few hundred). */
	private static final int MAX_DASHES = 4000;
	private static boolean longSaid;

	private static void dashes(float[] p, boolean closed, Stroke st, float on, float off) {
		int n = p.length / 2;
		int segs = closed ? n : n - 1;
		Stroke solid = new Stroke(st.width(), st.color(), 0f, 0f);
		if (!(on > 0f) || !(off >= 0f) || !Float.isFinite(on + off)) {
			stroke(p, closed, solid, false, 0f, 0f);
			return;
		}
		double period = (double) on + off, phase = 0.0;
		final double EPS = 1e-6;
		float[] cur = new float[2 * (n + 2)];
		int m = 0, count = 0;
		for (int k = 0; k < segs; k++) {
			int q = (k + 1) % n;
			float ax = p[2 * k], ay = p[2 * k + 1], dx = p[2 * q] - ax, dy = p[2 * q + 1] - ay;
			double len = Math.sqrt((double) dx * dx + (double) dy * dy);
			if (!(len >= 1e-6) || !Double.isFinite(len)) {
				continue;
			}
			if (len / period > MAX_DASHES) {
				// (a line far longer than any screen: drawn only as far as MAX_DASHES dashes reach, and told once)
				if (!longSaid) {
					longSaid = true;
					dev.orbital.OrbitalMod.LOGGER.warn("orbital: the wheel drew a dashed line {} GUI pixels long ({} {} to {} {}); cut short", len, ax, ay, p[2 * q], p[2 * q + 1]);
				}
				len = MAX_DASHES * period;
			}
			double done = 0.0;
			while (len - done > EPS && count++ < 4 * MAX_DASHES) {
				boolean drawing = phase < on;
				double left = (drawing ? on : period) - phase;
				double step = Math.min(left, len - done);
				boolean ends = step >= left - EPS;
				if (drawing) {
					if (m == 0) {
						cur[0] = (float) (ax + dx * done / len);
						cur[1] = (float) (ay + dy * done / len);
						m = 1;
					}
					if (2 * m + 2 > cur.length) {
						cur = java.util.Arrays.copyOf(cur, cur.length * 2);
					}
					cur[2 * m] = (float) (ax + dx * (done + step) / len);
					cur[2 * m + 1] = (float) (ay + dy * (done + step) / len);
					m++;
					if (ends) {
						stroke(java.util.Arrays.copyOf(cur, 2 * m), false, solid, false, 0f, 0f);
						m = 0;
					}
				}
				done += step;
				// (a step to the end of a dash or a gap lands on it exactly, so the next always moves on)
				phase = ends ? (drawing ? on : 0.0) : phase + step;
				if (phase >= period - EPS) {
					phase = 0.0;
				}
			}
		}
		if (m > 1) {
			stroke(java.util.Arrays.copyOf(cur, 2 * m), false, solid, false, 0f, 0f);
		}
	}
}
