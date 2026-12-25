import dev.orbital.naughtylist.*;
import java.awt.image.BufferedImage;
import java.util.*;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The Naughty List's cast drawn in software, no game and no card: tools/nlview/view.sh OUT.png W H "t:cam" ... (cams: see `eye`).
 * Each block is one flat colour; for poses and shapes, not for the look.
 */
public class NlCastView {
	static int col(String b) {
		b = b.replace("minecraft:", "");
		return switch (b) {
			case "brown_wool" -> 0x724829; case "black_wool" -> 0x17171b; case "gray_wool" -> 0x3f4447; case "light_gray_wool" -> 0x8e8e87; case "bone_block" -> 0xd0ccb0;
			case "polished_blackstone", "polished_blackstone_bricks" -> 0x353139; case "iron_block" -> 0xdcdcdc; case "dark_oak_planks" -> 0x432b14; case "netherite_block" -> 0x433d3f;
			case "raw_gold_block" -> 0xdda92e; case "gold_block" -> 0xf6d03d; case "red_wool" -> 0xa12823; case "crimson_planks" -> 0x653147; case "white_terracotta" -> 0xd1b2a1;
			case "black_terracotta" -> 0x251710; case "shroomlight" -> 0xf19347; case "raw_iron_block" -> 0xa6886b; case "redstone_block" -> 0xb01905; case "quartz_block" -> 0xece6df;
			case "magma_block" -> 0xe06020; case "cut_copper" -> 0xbf6b51; case "brown_terracotta" -> 0x4d3324; case "terracotta" -> 0x985e44; case "black_concrete" -> 0x080a0f;
			case "red_concrete" -> 0x8e2121; case "green_concrete" -> 0x495b24; case "white_concrete" -> 0xcfd5d6; case "blue_concrete" -> 0x2d2f8f; case "purple_concrete" -> 0x64209c;
			case "light_blue_concrete" -> 0x2489c7; case "spruce_leaves[persistent=true]" -> 0x3a5a3a; case "spruce_log" -> 0x3b2611; default -> 0xc8c8a0; };
	}

	public static void main(String[] a) throws Exception {
		int W = Integer.parseInt(a[1]), H = Integer.parseInt(a[2]), n = a.length - 3, across = Math.min(n, n <= 4 ? 2 : 3), S = 2;
		NlGeo g = new NlGeo(0.37f, new double[] {0, 0, 260}, null);
		long t0 = System.nanoTime();
		NlMotion m = new NlMotion(g);
		long t1 = System.nanoTime();
		NlCast c = new NlCast(m);
		float[] boxes = c.rig().boxes();
		List<String> pal = c.rig().palette();
		System.out.printf("motion %.0f ms; %s; faces in one plane: %d%n", (t1 - t0) / 1e6, c.describe(), c.rig().fights());
		BufferedImage out = new BufferedImage(W * across, H * ((n + across - 1) / across), BufferedImage.TYPE_INT_RGB);
		for (int f = 0; f < n; f++) {
			String[] s = a[3 + f].split(":");
			double t = Double.parseDouble(s[0]);
			float[] poses = c.pose(t, new float[10]);
			float[] sl = m.sleigh(t), ld = m.deer(0, t), md = m.deer(3, t);
			Vector3f fwd = new Quaternionf(sl[3], sl[4], sl[5], sl[6]).transform(new Vector3f(0, 0, 1)), at = new Vector3f(sl[0], sl[1] + 9, sl[2]), eye;
			fwd.y = 0;
			fwd.normalize();
			Vector3f left = new Vector3f(0, 1, 0).cross(fwd);
			float fov = 50;
			switch (s[1]) {
				case "side" -> { at.fma(38, fwd); eye = new Vector3f(at).fma(-105, left).add(0, 8, 0); }
				case "santa" -> { at.add(0, 8, 0); eye = new Vector3f(at).fma(-30, left).fma(20, fwd).add(0, 6, 0); }
				case "sit", "sitb", "sitl" -> { Quaternionf q = new Quaternionf(sl[3], sl[4], sl[5], sl[6]); at.set(q.transform(new Vector3f(0, 14, -1))).add(sl[0], sl[1], sl[2]);
					eye = q.transform(s[1].equals("sit") ? new Vector3f(-24, 5, 22) : s[1].equals("sitb") ? new Vector3f(-26, 8, -16) : new Vector3f(-32, 1, 2)).add(at); }
				case "back" -> { at.add(0, 6, 0); eye = new Vector3f(at).fma(-30, fwd).fma(-20, left).add(0, 12, 0); }
				case "front" -> { at.set(ld[0], ld[1], ld[2]); Vector3f lf = new Quaternionf(ld[3], ld[4], ld[5], ld[6]).transform(new Vector3f(0, 0, 1)); eye = new Vector3f(at).fma(22, lf).fma(-13, left).add(0, 3, 0); }
				case "deer" -> { at.set(md[0], md[1], md[2]); eye = new Vector3f(at).fma(-27, left).fma(5, fwd).add(0, 3, 0); }
				case "head" -> { double[] fr = c.from[0]; at.set((float) fr[0], (float) fr[1], (float) fr[2]); eye = new Vector3f(at).fma(-9, left).fma(7, fwd).add(0, 1, 0); }
				case "bomb" -> { at.set((float) c.lastAt[0], (float) c.lastAt[1] + 8, (float) c.lastAt[2]); eye = new Vector3f(at).fma(-62, left).fma(10, fwd).add(0, -6, 0); }
				default -> { eye = new Vector3f(0, 1.6f, 260); at.fma(30, fwd); fov = 60; }
			}
			int w = W * S, h = H * S;
			float[] zb = new float[w * h];
			int[] px = new int[w * h];
			Arrays.fill(zb, 1e9f);
			for (int y = 0; y < h; y++) {
				int v = 70 + 70 * y / h;
				Arrays.fill(px, y * w, y * w + w, v << 16 | (v + 8) << 8 | (v + 22));
			}
			Matrix4f V = new Matrix4f().lookAt(eye, at, s[1].startsWith("sit") ? new Quaternionf(sl[3], sl[4], sl[5], sl[6]).transform(new Vector3f(0, 1, 0)) : new Vector3f(0, 1, 0));
			float foc = (float) (h / 2 / Math.tan(Math.toRadians(fov / 2)));
			Vector3f sun = new Vector3f(-0.45f, 0.75f, 0.4f).normalize();
			for (int i = 0; i < boxes.length; i += 8) {
				int gr = (int) boxes[i + 7] * 8;
				Quaternionf q = new Quaternionf(poses[gr + 3], poses[gr + 4], poses[gr + 5], poses[gr + 6]);
				if (q.lengthSquared() < 0.5) continue;
				float[][] p = new float[8][];
				boolean in = true;
				for (int k = 0; k < 8; k++) {
					Vector3f v = q.transform(new Vector3f(boxes[i] + ((k & 1) == 0 ? -1 : 1) * boxes[i + 3], boxes[i + 1] + ((k & 2) == 0 ? -1 : 1) * boxes[i + 4], boxes[i + 2] + ((k & 4) == 0 ? -1 : 1) * boxes[i + 5]));
					v.add(poses[gr], poses[gr + 1], poses[gr + 2]);
					V.transformPosition(v);
					if (v.z > -0.5f) { in = false; break; }
					p[k] = new float[] {w / 2f + v.x / -v.z * foc, h / 2f - v.y / -v.z * foc, -1 / v.z};
				}
				if (!in) continue;
				int cc = col(pal.get((int) boxes[i + 6]));
				float glow = poses[gr + 7];
				int[][] F = {{0, 4, 6, 2}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 6, 7, 3}, {0, 2, 3, 1}, {4, 5, 7, 6}};
				for (int k = 0; k < 6; k++) {
					Vector3f nn = q.transform(new Vector3f(k == 0 ? -1 : k == 1 ? 1 : 0, k == 2 ? -1 : k == 3 ? 1 : 0, k == 4 ? -1 : k == 5 ? 1 : 0));
					float l = 0.42f + 0.2f * nn.y + 0.55f * Math.max(0, nn.dot(sun)) + glow;
					int r = Math.min(255, (int) ((cc >> 16 & 255) * l)), gg = Math.min(255, (int) ((cc >> 8 & 255) * l)), b = Math.min(255, (int) ((cc & 255) * l)), rgb = r << 16 | gg << 8 | b;
					tri(px, zb, w, h, p[F[k][0]], p[F[k][1]], p[F[k][2]], rgb);
					tri(px, zb, w, h, p[F[k][0]], p[F[k][2]], p[F[k][3]], rgb);
				}
			}
			for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
				int r = 0, gg = 0, b = 0;
				for (int k = 0; k < S * S; k++) { int v = px[(y * S + k / S) * w + x * S + k % S]; r += v >> 16 & 255; gg += v >> 8 & 255; b += v & 255; }
				out.setRGB(f % across * W + x, f / across * H + y, r / 4 << 16 | gg / 4 << 8 | b / 4);
			}
			var gfx = out.createGraphics();
			gfx.drawString(a[3 + f], f % across * W + 6, f / across * H + 14);
		}
		javax.imageio.ImageIO.write(out, "png", new java.io.File(a[0]));
	}

	static void tri(int[] px, float[] zb, int w, int h, float[] a, float[] b, float[] c, int rgb) {
		float d = (b[0] - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (b[1] - a[1]);
		if (Math.abs(d) < 1e-6) return;
		int x0 = (int) Math.max(0, Math.min(a[0], Math.min(b[0], c[0]))), x1 = (int) Math.min(w - 1, Math.max(a[0], Math.max(b[0], c[0])) + 1);
		int y0 = (int) Math.max(0, Math.min(a[1], Math.min(b[1], c[1]))), y1 = (int) Math.min(h - 1, Math.max(a[1], Math.max(b[1], c[1])) + 1);
		for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) {
			float u = ((b[0] - x) * (c[1] - y) - (c[0] - x) * (b[1] - y)) / d, v = ((c[0] - x) * (a[1] - y) - (a[0] - x) * (c[1] - y)) / d, s = 1 - u - v;
			if (u < 0 || v < 0 || s < 0) continue;
			float z = 1 / (u * a[2] + v * b[2] + s * c[2]);
			if (z < zb[y * w + x]) { zb[y * w + x] = z; px[y * w + x] = rgb; }
		}
	}
}
