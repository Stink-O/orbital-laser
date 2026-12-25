package dev.orbital.naughtylist;

import dev.orbital.util.BlockTable;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;

/**
 * Pictures of the land the strike leaves, without the game: {@code land.sh OUT KIND TIME VIEW...} plays NlLand over NlWorld and casts
 * rays at the blocks. KIND flat, forest, hills or water; VIEW top, over, far, player, crater, tree, or x,y,z,lookx,looky,lookz (blocks from
 * the target).
 */
public final class NlLandView {
	private final NlWorld w;
	private final float[][] top, side;
	private final float[] glow;
	private final boolean[] small, clear;
	private final byte[] light;

	private NlLandView(NlWorld w) {
		this.w = w;
		int n = w.names.size();
		top = new float[n][];
		side = new float[n][];
		glow = new float[n];
		small = new boolean[n];
		clear = new boolean[n];
		for (int i = 0; i < n; i++) {
			String s = w.names.get(i);
			int b = BlockTable.index(s);
			int[][] c = b < 0 ? new int[][] {{255, 0, 255}, {255, 0, 255}, {0, 0, 0}} : BlockTable.rgb(b, 0x7CBD6B, 0x59AE30);
			top[i] = lin(c[0]);
			side[i] = lin(c[1]);
			if (s.contains("water")) {
				top[i] = side[i] = lin(new int[] {50, 90, 170});
			}
			if (s.contains("snowy=true")) {
				top[i] = side[i] = lin(new int[] {245, 250, 250});
			}
			glow[i] = s.endsWith("light") || s.contains("glowstone") || s.contains("lantern") || s.contains("glowstone") || s.contains("lamp") || s.contains("lava") ? 1 : s.contains("magma") ? 0.45f : s.contains("stained_glass") ? 0.75f : 0;
			small[i] = !NlWorld.solid(s) && !s.contains("water") && !s.contains("lava");
			clear[i] = s.contains("air") || s.contains("short_grass");
		}
		light = new byte[w.v.length];
		flood();
	}

	private static float[] lin(int[] c) {
		return new float[] {(float) Math.pow(c[0] / 255.0, 2.2), (float) Math.pow(c[1] / 255.0, 2.2), (float) Math.pow(c[2] / 255.0, 2.2)};
	}

	/** Lamps' light spread as the game spreads it, a level a block. */
	private void flood() {
		int[] q = new int[1 << 22], next = new int[1 << 22];
		int n = 0;
		for (int i = 0; i < w.v.length; i++) {
			if (glow[w.v[i]] > 0.5f && !w.names.get(w.v[i]).contains("glass") && n < q.length) {
				light[i] = 15;
				q[n++] = i;
			}
		}
		int[] d = {1, -1, NlWorld.H, -NlWorld.H, w.w * NlWorld.H, -w.w * NlWorld.H};
		for (int l = 14; l > 0; l--) {
			int m = 0;
			for (int k = 0; k < n; k++) {
				for (int s : d) {
					int j = q[k] + s;
					if (j < 0 || j >= light.length || light[j] >= l) {
						continue;
					}
					String b = w.names.get(w.v[j]);
					light[j] = (byte) l;
					if ((small[w.v[j]] || b.contains("glass") || b.contains("leaves") || b.contains("water")) && m < next.length) {
						next[m++] = j;
					}
				}
			}
			int[] o = q;
			q = next;
			next = o;
			n = m;
		}
	}

	private int block(int x, int y, int z) {
		return y < NlWorld.Y0 || y >= NlWorld.Y0 + NlWorld.H || !w.in(x, z) ? 0 : w.v[w.at(x, y, z)];
	}

	private final class Ray {
		int x, y, z, id, axis, step;
		double t;

		boolean go(double ox, double oy, double oz, double dx, double dy, double dz, double max) {
			x = (int) Math.floor(ox);
			y = (int) Math.floor(oy);
			z = (int) Math.floor(oz);
			int sx = dx > 0 ? 1 : -1, sy = dy > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
			double ix = Math.abs(1 / dx), iy = Math.abs(1 / dy), iz = Math.abs(1 / dz);
			double tx = ix * (dx > 0 ? x + 1 - ox : ox - x), ty = iy * (dy > 0 ? y + 1 - oy : oy - y), tz = iz * (dz > 0 ? z + 1 - oz : oz - z);
			t = 0;
			axis = 1;
			step = -1;
			while (t < max) {
				id = block(x, y, z);
				if (id != 0 && !clear[id]) {
					if (!small[id]) {
						return true;
					}
					// (a carpet or snow: its low slab)
					double h = w.names.get(id).contains("snow[layers=") ? (w.names.get(id).charAt(w.names.get(id).indexOf('=') + 1) - '0') / 8.0 : 1.0 / 16, in = oy + dy * t - y;
					double out = Math.min(tx, Math.min(ty, tz));
					if (in <= h + 1e-6) {
						return true;
					}
					if (dy < 0 && oy + dy * out - y < h) {
						t += (in - h) / -dy;
						axis = 1;
						step = -1;
						return true;
					}
				}
				if (tx < ty && tx < tz) {
					t = tx;
					tx += ix;
					x += sx;
					axis = 0;
					step = sx;
				} else if (ty < tz) {
					t = ty;
					ty += iy;
					y += sy;
					axis = 1;
					step = sy;
				} else {
					t = tz;
					tz += iz;
					z += sz;
					axis = 2;
					step = sz;
				}
				if (y < NlWorld.Y0 || y > NlWorld.Y0 + NlWorld.H && dy > 0) {
					return false;
				}
			}
			return false;
		}
	}

	private BufferedImage draw(double[] eye, double[] at, double fov, int wide, int high, boolean flat) {
		double dx = at[0] - eye[0], dy = at[1] - eye[1], dz = at[2] - eye[2], l = Math.sqrt(dx * dx + dy * dy + dz * dz);
		double[] f = {dx / l, dy / l, dz / l};
		double[] r = flat ? new double[] {1, 0, 0} : norm(-f[2], 0, f[0]);
		double[] u = flat ? new double[] {0, 0, -1} : new double[] {r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0]};
		double[] sun = norm(0.45, 0.62, 0.35);
		float[] im = new float[wide * high * 3], em = new float[wide * high * 3];
		IntStream.range(0, high).parallel().forEach(py -> {
			Ray ray = new Ray(), sh = new Ray();
			for (int px = 0; px < wide; px++) {
				double a = (px + 0.5 - wide / 2.0) / (high / 2.0) * fov, b = (high / 2.0 - py - 0.5) / (high / 2.0) * fov;
				double ox = eye[0], oy = eye[1], oz = eye[2], vx, vy, vz;
				if (flat) {
					ox += a;
					oz -= b;
					vx = 1e-9;
					vy = -1;
					vz = 1e-9;
				} else {
					double[] v = norm(f[0] + r[0] * a + u[0] * b, f[1] + r[1] * a + u[1] * b, f[2] + r[2] * a + u[2] * b);
					vx = v[0];
					vy = v[1];
					vz = v[2];
				}
				int i = (py * wide + px) * 3;
				float[] sky = {0.36f, 0.44f, 0.56f};
				if (!ray.go(ox, oy, oz, vx, vy, vz, 1600)) {
					System.arraycopy(sky, 0, im, i, 3);
					continue;
				}
				float[] c = ray.axis == 1 && ray.step < 0 ? top[ray.id] : side[ray.id];
				double hx = ox + vx * ray.t, hy = oy + vy * ray.t, hz = oz + vz * ray.t;
				double nx = ray.axis == 0 ? -ray.step : 0, ny = ray.axis == 1 ? -ray.step : 0, nz = ray.axis == 2 ? -ray.step : 0;
				double nl = nx * sun[0] + ny * sun[1] + nz * sun[2];
				double e = 0.02;
				double direct = nl > 0 && !sh.go(hx + nx * e, hy + ny * e, hz + nz * e, sun[0], sun[1], sun[2], 260) ? nl : 0;
				// (how open it is: the blocks round the face)
				double open = 0;
				int qx = (int) Math.floor(hx + nx * 0.5), qy = (int) Math.floor(hy + ny * 0.5), qz = (int) Math.floor(hz + nz * 0.5);
				for (int k = 0; k < 8; k++) {
					double g = k * Math.PI / 4;
					open += sh.go(hx + nx * e, hy + ny * e, hz + nz * e, nx * 0.3 + Math.cos(g) * 0.7, 0.55 + ny * 0.3, nz * 0.3 + Math.sin(g) * 0.7, 9) ? 0 : 0.125;
				}
				int li = w.in(qx, qz) && qy >= NlWorld.Y0 && qy < NlWorld.Y0 + NlWorld.H ? light[w.at(qx, qy, qz)] : 0;
				double lamp = Math.pow(li / 15.0, 2.2) * 0.9;
				double fade = 1 - Math.exp(-ray.t / 1100);
				double grain = 0.9 + 0.2 * dev.orbital.util.RustMath.mh(ray.x * 7919 + ray.z * 104729 + ray.y * 31, 3, 9);
				float gl = glow[ray.id];
				for (int k = 0; k < 3; k++) {
					double sh2 = c[k] * grain * (1.15 * direct * new double[] {1.05, 0.98, 0.86}[k] + 0.42 * (0.35 + 0.65 * open) * (ny > 0 ? 1.1 : 0.85) + lamp * new double[] {1.0, 0.78, 0.5}[k]);
					double g2 = gl * c[k] * 1.9;
					im[i + k] = (float) ((Math.max(sh2, g2)) * (1 - fade) + sky[k] * fade);
					em[i + k] = (float) (g2 * (1 - fade));
				}
			}
		});
		blur(em, wide, high, Math.max(2, high / 150));
		BufferedImage out = new BufferedImage(wide, high, BufferedImage.TYPE_INT_RGB);
		for (int i = 0; i < wide * high; i++) {
			int rgb = 0;
			for (int k = 0; k < 3; k++) {
				double v = im[i * 3 + k] + 0.7 * em[i * 3 + k];
				v = Math.pow(v / (1 + 0.25 * v), 1 / 2.2);
				rgb = rgb << 8 | (int) Math.max(0, Math.min(255, v * 255));
			}
			out.setRGB(i % wide, i / wide, rgb);
		}
		return out;
	}

	private static void blur(float[] a, int wide, int high, int r) {
		for (int pass = 0; pass < 2; pass++) {
			float[] b = a.clone();
			for (int y = 0; y < high; y++) {
				for (int k = 0; k < 3; k++) {
					float s = 0;
					for (int x = -r; x < wide; x++) {
						s += x + r < wide ? b[(y * wide + x + r) * 3 + k] : 0;
						s -= x - r - 1 >= 0 ? b[(y * wide + x - r - 1) * 3 + k] : 0;
						if (x >= 0) {
							a[(y * wide + x) * 3 + k] = s / (2 * r + 1);
						}
					}
				}
			}
			b = a.clone();
			for (int x = 0; x < wide; x++) {
				for (int k = 0; k < 3; k++) {
					float s = 0;
					for (int y = -r; y < high; y++) {
						s += y + r < high ? b[((y + r) * wide + x) * 3 + k] : 0;
						s -= y - r - 1 >= 0 ? b[((y - r - 1) * wide + x) * 3 + k] : 0;
						if (y >= 0) {
							a[(y * wide + x) * 3 + k] = s / (2 * r + 1);
						}
					}
				}
			}
		}
	}

	private static double[] norm(double x, double y, double z) {
		double l = Math.sqrt(x * x + y * y + z * z);
		return new double[] {x / l, y / l, z / l};
	}

	public static void main(String[] a) throws Exception {
		String out = a[0];
		String[] at = System.getProperty("me", "150,200").split(",");
		double mx = Double.parseDouble(at[0]), mz = Double.parseDouble(at[1]);
		NlWorld w = new NlWorld(NlWorld.Land.valueOf(a[1].toUpperCase()), 1000, -2000, Integer.getInteger("half", 340), new double[] {mx, 0, mz});
		w.start(Float.parseFloat(System.getProperty("seed", "37")));
		String[] times = a[2].split(",");
		for (String t : times) {
			long t0 = System.nanoTime();
			w.play(Float.parseFloat(t));
			System.out.printf("%s s: played in %.1f s; stages worst %.2f ms at %.2f, all %.0f ms; problems %s%n", t, (System.nanoTime() - t0) / 1e9, w.worst, w.worstAt, w.total, w.problems);
			NlLandView v = new NlLandView(w);
			for (int i = 3; i < a.length; i++) {
				int by = NlWorld.BY + 1, wide = Integer.getInteger("wide", 1100), high = Integer.getInteger("high", 760);
				double my = w.top((int) mx, (int) mz, true) + 1.6;
				BufferedImage im = switch (a[i]) {
					case "top" -> v.draw(new double[] {0, NlWorld.Y0 + NlWorld.H - 1, 0}, new double[] {0, 0, 0}, 310, 1000, 1000, true);
					case "over" -> v.draw(new double[] {mx * 1.5, by + 260, mz * 1.5}, new double[] {0, by - 20, 0}, 0.62, wide, high, false);
					case "player" -> v.draw(new double[] {mx, my, mz}, new double[] {0, by + 14, 0}, 0.7, wide, high, false);
					case "up" -> v.draw(new double[] {mx * 1.1, my + 45, mz * 1.1}, new double[] {0, by - 10, 0}, 0.55, wide, high, false);
					case "crater" -> v.draw(new double[] {mx * 0.44, by + 32, mz * 0.44}, new double[] {0, by - 8, 0}, 0.75, wide, high, false);
					case "tree" -> v.draw(new double[] {mx * 0.33, by - 10, mz * 0.33}, new double[] {0, by + 12, 0}, 0.75, high, high, false);
					case "foot" -> v.draw(new double[] {mx * 0.17, by - 26, mz * 0.17}, new double[] {0, by - 28, 0}, 0.8, wide, high, false);
					default -> {
						double[] c = Arrays.stream(a[i].split(",")).mapToDouble(Double::parseDouble).toArray();
						yield v.draw(new double[] {c[0], by + c[1], c[2]}, new double[] {c[3], by + c[4], c[5]}, c.length > 6 ? c[6] : 0.7, wide, high, false);
					}
				};
				ImageIO.write(im, "jpg", new File(out + "_" + a[1] + "_" + t + "_" + (a[i].contains(",") ? "v" + i : a[i]) + ".jpg"));
			}
		}
	}
}
