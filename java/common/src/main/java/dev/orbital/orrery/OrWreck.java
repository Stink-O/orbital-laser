package dev.orbital.orrery;

import dev.orbital.Blocks;
import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.util.RustMath;
import java.util.ArrayList;
import java.util.List;

/**
 * What the Orrery leaves: the fallen star, worked out and laid with the islands at the swap, and what the strike's end does not end
 * (or_wreck.rs). Terrain on only. The star is half-buried in the middle island, split open on the side of one lodged great gear, white-hot
 * when it falls and cooling over a minute: yellow, orange, deep red, a dark crust with a few seams still alight. A causeway runs down into
 * the split, and in the star's heart is a chamber. Its blocks go in as the swap is laid ({@link #stages}); from the swap on it is a
 * {@link Wreck}, which a server keeps and ticks past the strike's end (the {@link Keeper} {@code stages} is given).
 *
 * <p>The star's fittings are the last fourteen blocks of {@link #stages}'s causeway edit;
 * what they do is {@link Wreck}'s run, the registry that keeps a wreck ticking past the strike's end is {@code OrWrecks}, the strike's
 * hand on the firer {@code OrHand}, and what goes to a client {@code OrNet}.
 *
 * <p><b>Owner: package B.</b> No state of its own: the Rust's thread-locals ({@code PENDING}, {@code LIVE}) are the {@link Wreck} a stage
 * makes and a {@link Keeper} holds. Changed from the stage 0 signature (reported to the lead): {@code stages} takes the water ({@link Wet})
 * and the keeper, which the Rust read from its own globals ({@code ground::water}, {@code LIVE}).
 */
public final class OrWreck {
	private OrWreck() {}

	// ---- the star's measures ------------------------------------------------------------------------------------------------
	/** The block the host looks for at the star's marked place. */
	static final String MARK_BLOCK = "minecraft:lever";
	/** How many ticks after it is armed the wreck waits for its marked block to be laid before it counts looking for it in vain (45 s: the land's last runs). */
	public static final int LAY_GRACE = 900;

	/** The star's radius, about. */
	static final float R = 13.0f;
	/** Half the width of the columns the star's own edit covers, and how many stages it takes. */
	static final int H = 18;
	static final int PARTS = 4;
	/** The chamber in its heart: its radius, its height over the floor. */
	static final float CHAMBER_R = 4.7f, CHAMBER_H = 5.6f;
	/** How far out from the middle the causeway runs, and where it has climbed to the crater's lip. */
	static final float PATH_TO = 48.0f, PATH_UP = 38.0f;

	// ---- the ending's run (seconds after it begins) ------------------------------------------------------------------------
	/** When the lodged gears' blocks come out and their boxes go in; how long the star's re-ignition lasts. */
	static final float REMOVE_AT = 0.15f, FLARE_FOR = 28.0f;
	/** A gear's own run: spinning up, fast, spinning down. */
	static final float T_UP = 3.0f, HOLD = 10.0f, T_DOWN = 4.0f, RUN = T_UP + HOLD + T_DOWN;
	/** What a run's speed adds up to, in seconds at full speed. */
	static final float AREA = T_UP / 2.0f + HOLD + T_DOWN / 2.0f;
	/** Gear k starts this long after the run begins (so they do not move as one) and goes this fast at most (radians a second, signed). */
	static final float[] START = {0.5f, 1.4f, 2.3f, 3.1f};
	static final float[] SPEED = {0.9f, -1.1f, 0.95f, -1.35f};
	/** The fittings' lamps blink from the run's start to this long after the last gear stops. */
	static final float LIVELY = 0.4f;
	/** Steam vents along the causeway. */
	static final int VENTS = 6;

	// ---- the star's blocks --------------------------------------------------------------------------------------------------
	static final String[] NAMES = {"minecraft:ochre_froglight", "minecraft:pearlescent_froglight", "minecraft:glowstone", "minecraft:shroomlight",
			"minecraft:magma_block", "minecraft:nether_wart_block", "minecraft:red_nether_bricks", "minecraft:blackstone", "minecraft:smooth_basalt",
			"minecraft:basalt", "minecraft:tuff", "minecraft:gilded_blackstone", "minecraft:cobbled_deepslate"};
	static final int FROG = 0, PALE = 1, GLOW = 2, SHROOM = 3, MAGMA = 4, WART = 5, REDBRICK = 6, BLACKSTONE = 7, SMOOTH = 8, BASALT = 9, TUFF = 10,
			GILDED = 11, DEEPSLATE = 12;

	/** The seconds a patch of the star leaves each heat (white, yellow, orange, red) behind, before its own lateness; a seam's. */
	static final float[] COOL = {7.0f, 17.0f, 30.0f, 46.0f};
	static final float[] SEAM_COOL = {18.0f, 36.0f, 56.0f};

	/** Heat 0 (white) to 4 (crust) of a patch {@code s} seconds after it fell. */
	static int heat(float s, boolean seam) {
		if (seam) {
			for (int i = 0; i < SEAM_COOL.length; i++) {
				if (s < SEAM_COOL[i]) {
					return i;
				}
			}
			return 3;
		}
		for (int i = 0; i < COOL.length; i++) {
			if (s < COOL[i]) {
				return i;
			}
		}
		return 4;
	}

	/** The block of a patch at a heat ({@code p}: its own pick, 0..100). */
	static int blockOf(int h, boolean seam, int p) {
		switch (h) {
			case 0:
				return p < 78 ? FROG : PALE;
			case 1:
				return p < 55 ? GLOW : FROG;
			case 2:
				return p < 55 ? SHROOM : p < 70 ? GLOW : MAGMA;
			case 3:
				if (seam) {
					return p < 14 ? SHROOM : MAGMA;
				}
				return p < 55 ? MAGMA : p < 80 ? WART : REDBRICK;
			default:
				return p < 40 ? BLACKSTONE : p < 60 ? SMOOTH : p < 76 ? BASALT : p < 87 ? DEEPSLATE : p < 94 ? TUFF : p < 97 ? GILDED : MAGMA;
		}
	}

	/** The heat a re-ignition gives a patch {@code f} seconds after it reaches it: white at once, then cooling again over about twenty seconds (4: not lit at all). */
	static int reignite(float f, boolean seam) {
		return f < 0.0f ? 4 : heat(f * 2.2f, seam);
	}

	/** 0 to 1, eased. */
	static float smooth(float u) {
		float c = Math.max(0.0f, Math.min(1.0f, u));
		return c * c * (3.0f - 2.0f * c);
	}

	/** A patch of the star's skin or of the chamber's walls. */
	static final class Patch {
		final int[] at;
		final float late;
		/** Blocks from the heart (the flare runs out from there). */
		final float out;
		final int pick;
		final boolean seam;
		int now;

		Patch(int[] at, float late, float out, int pick, boolean seam, int now) {
			this.at = at;
			this.late = late;
			this.out = out;
			this.pick = pick;
			this.seam = seam;
			this.now = now;
		}
	}

	/** Three-dimensional value noise, 0 to 1 (the star's own). */
	static float vn3(int seed, float x, float y, float z, int k) {
		float fx = (float) Math.floor(x), fy = (float) Math.floor(y), fz = (float) Math.floor(z);
		float u = x - fx, v = y - fy, w = z - fz;
		u = u * u * (3.0f - 2.0f * u);
		v = v * v * (3.0f - 2.0f * v);
		w = w * w * (3.0f - 2.0f * w);
		int ix = (int) fx, iy = (int) fy, iz = (int) fz;
		return mixf(plane(seed, k, ix, iy, iz, u, w), plane(seed, k, ix, iy + 1, iz, u, w), v);
	}

	private static float mixf(float a, float b, float t) {
		return a + (b - a) * t;
	}

	private static float h3(int seed, int k, int a, int b, int c) {
		return OrGeo.h(seed, a + b * 157, c - b * 113, k);
	}

	private static float plane(int seed, int k, int ix, int b, int iz, float u, float w) {
		return mixf(mixf(h3(seed, k, ix, b, iz), h3(seed, k, ix + 1, b, iz), u), mixf(h3(seed, k, ix, b, iz + 1), h3(seed, k, ix + 1, b, iz + 1), u), w);
	}

	// ---- the star -----------------------------------------------------------------------------------------------------------
	/** What a block of the star is: outside it, the chamber's and the split's air, or rock (and whether it shows: its skin, a wall of the chamber or the split). */
	static final int OUT = 0, OPEN = 1, ROCK = 2, ROCK_SHOWS = 3;

	static final class Star {
		final int seed;
		/** Its middle (the block), in the world. */
		final int[] c;
		/** The chamber's floor: the first air. */
		final int fl;
		/** The way the split opens, and the nearest way of the four. */
		final float[] door;
		final int[] face;
		/** The middle island's surface at the middle (world y) and its up. */
		final float top;
		final float[] up;
		/** Where one stands on the crater's lip (world y). */
		final int lip;
		/** Everything over it is cleared to here (the middle island may have carried a hill). */
		final int roof;

		Star(OrGeo g, float az) {
			int ox = g.origin[0], oy = g.origin[1], oz = g.origin[2];
			float[] top = g.apply(0, OrGeo.OR_T_SWAP, new float[3]);
			float[] up = OrQuat.rot(g.pose(0, OrGeo.OR_T_SWAP).q(), new float[] {0.0f, 1.0f, 0.0f});
			int cx = (int) RustMath.roundF(top[0]), cz = (int) RustMath.roundF(top[2]);
			int cy = (int) RustMath.roundF(top[1]) + 1;
			float[] door = {OrMachineMath.cos(az), OrMachineMath.sin(az)};
			this.seed = g.seed;
			this.c = new int[] {ox + cx, oy + cy, oz + cz};
			this.fl = oy + cy - 3;
			this.door = door;
			this.face = Math.abs(door[0]) >= Math.abs(door[1]) ? new int[] {(int) Math.copySign(1.0f, door[0]), 0} : new int[] {0, (int) Math.copySign(1.0f, door[1])};
			this.top = (float) oy + top[1];
			this.up = up;
			this.lip = oy + (int) RustMath.roundF(g.base[0] - 8.0f) + 1;
			this.roof = oy + 100;
		}

		/** Along the split's way and across it, of a column from the middle. */
		float[] along(int dx, int dz) {
			float x = dx, z = dz;
			return new float[] {x * door[0] + z * door[1], z * door[0] - x * door[1]};
		}

		/** The island's surface over a column (world y). */
		float surface(int dx, int dz) {
			return top - (up[0] * dx + up[2] * dz) / Math.max(up[1], 0.5f);
		}

		/** The split's half width at height y over the floor. */
		float gape(int dx, int y, int dz) {
			float h = (float) (y - fl);
			return 1.7f + 0.11f * Math.max(h, 0.0f) + 1.3f * (vn3(seed, dx / 3.0f, h / 3.0f, dz / 3.0f, 71) - 0.5f);
		}

		int cell(int dx, int y, int dz) {
			int dy = y - c[1];
			float d = OrMachineMath.sqrt((float) (dx * dx + dy * dy + dz * dz));
			if (d > R + 2.2f) {
				return OUT;
			}
			float[] uv = along(dx, dz);
			float u = uv[0], v = uv[1];
			float over = (float) (y - fl);
			float oc = over / CHAMBER_H;
			float room = OrMachineMath.sqrt((float) (dx * dx + dz * dz) / (CHAMBER_R * CHAMBER_R) + oc * oc);
			float gape = gape(dx, y, dz);
			boolean split = u > -1.0f && Math.abs(v) < gape;
			if (over >= 0.0f && (room < 1.0f || split)) {
				return OPEN;
			}
			float r = R + 3.6f * (vn3(seed, dx / 5.0f, dy / 5.0f, dz / 5.0f, 70) - 0.5f);
			if (d > r) {
				return OUT;
			}
			boolean skin = d > r - 1.7f && (float) y > surface(dx, dz) - 3.0f;
			boolean wall = over >= -1.0f && (room < 1.0f + 1.6f / CHAMBER_R || (u > -2.0f && Math.abs(v) < gape + 1.6f));
			return skin || wall ? ROCK_SHOWS : ROCK;
		}

		/** The chamber's floor under a column (and the split's): copper and dark stone, nothing that burns; null where there is none. */
		String floored(int dx, int dz) {
			float[] uv = along(dx, dz);
			float u = uv[0], v = uv[1];
			float d = OrMachineMath.sqrt((float) (dx * dx + dz * dz));
			if (d > CHAMBER_R + 0.6f && !(u > -1.0f && u < R + 1.0f && Math.abs(v) < 3.2f)) {
				return null;
			}
			float h = OrGeo.h(seed, dx, dz, 72);
			return d < CHAMBER_R && h < 0.45f ? "minecraft:waxed_exposed_cut_copper" : h < 0.7f ? "minecraft:polished_blackstone" : "minecraft:smooth_basalt";
		}

		/** How high the rubble heaped round it stands over the island at a column (-1: not its rim). */
		int rim(int dx, int dz) {
			float d = OrMachineMath.sqrt((float) (dx * dx + dz * dz));
			float[] uv = along(dx, dz);
			if (!(d >= R - 2.0f && d <= R + 4.5f) || (uv[0] > 0.0f && Math.abs(uv[1]) < 3.6f)) {
				return -1;
			}
			float n = OrGeo.vn(seed, dx / 3.0f, dz / 3.0f, 79);
			return (int) ((1.0f - (d - (R - 2.0f)) / 6.5f) * 6.0f * Math.max(n - 0.15f, 0.0f));
		}

		/** Where one stands at {@code u} out along the causeway (world y). */
		int walk(float u) {
			return fl + (int) RustMath.roundF((float) (lip - fl) * RustMath.clampF((u - R) / (PATH_UP - R), 0.0f, 1.0f));
		}

		/** Part {@code part} of the star laid down: its rock, its chamber, the rim round it, what stood over it gone; its patches into {@code patches}. */
		Blocks part(int part, List<Patch> patches) {
			Blocks b = blocks();
			int cx = c[0], cy = c[1], cz = c[2];
			for (int dx = -H; dx <= H; dx++) {
				if ((dx + H) % PARTS != part) {
					continue;
				}
				for (int dz = -H; dz <= H; dz++) {
					float d = OrMachineMath.sqrt((float) (dx * dx + dz * dz));
					if (d > R + 4.5f) {
						continue;
					}
					int wx = cx + dx, wz = cz + dz;
					int surf = (int) RustMath.roundF(surface(dx, dz));
					int rim = rim(dx, dz);
					int heap = surf + Math.max(rim, 0);
					String floor = floored(dx, dz);
					int low = cy - (int) R - 3;
					int high = cy + (int) R + 3;
					// (over it, in one run to the roof: nothing left hanging)
					if (d <= R + 2.5f) {
						b.run(wx, wz, Math.max(heap, high + 1), roof, "minecraft:air");
					}
					for (int y = low; y <= high; y++) {
						if (y == fl - 1 && floor != null) {
							b.run(wx, wz, y, y, floor);
							continue;
						}
						int cell = cell(dx, y, dz);
						if (cell == OPEN) {
							b.run(wx, wz, y, y, "minecraft:air");
						} else if (cell == ROCK_SHOWS) {
							float fx = dx, fy = y - cy, fz = dz;
							float late = 26.0f * (vn3(seed, fx / 4.5f, fy / 4.5f, fz / 4.5f, 73) - 0.45f) + 0.25f * Math.max(-fy, 0.0f) + 3.0f * OrGeo.h(seed, dx + y * 31, dz, 74);
							boolean seam = Math.abs(vn3(seed, fx / 5.5f, fy / 5.5f, fz / 5.5f, 75) - 0.5f) < 0.034f;
							int pick = (int) (OrGeo.h(seed, dx, dz + y * 47, 76) * 100.0f);
							int now = blockOf(heat(-late, seam), seam, pick);
							float oy = (float) (y - fl - 1);
							float out = OrMachineMath.sqrt(fx * fx + fz * fz + oy * oy);
							patches.add(new Patch(new int[] {wx, y, wz}, late, out, pick, seam, now));
							b.run(wx, wz, y, y, NAMES[now]);
						} else if (cell == ROCK) {
							b.run(wx, wz, y, y, "minecraft:blackstone");
						} else if (rim >= 0 && y >= surf - 4 && y < heap) {
							float n = OrGeo.h(seed, dx + y * 13, dz, 77);
							int what = n < 0.07f ? MAGMA : n < 0.45f ? BLACKSTONE : n < 0.65f ? BASALT : n < 0.82f ? DEEPSLATE : TUFF;
							b.run(wx, wz, y, y, NAMES[what]);
						} else if (y >= heap && d <= R + 2.5f) {
							b.run(wx, wz, y, y, "minecraft:air");
						}
					}
				}
			}
			return b;
		}

		/**
		 * The causeway: down off the crater's lip into the split, whatever lay in its way cut through to the sky (a gouge widening upward:
		 * the way in is seen from outside, and nothing is left hanging over it).
		 */
		Blocks causeway() {
			Blocks b = blocks();
			int cx = c[0], cz = c[2];
			int reach = (int) PATH_TO;
			for (int dx = -reach; dx <= reach; dx++) {
				for (int dz = -reach; dz <= reach; dz++) {
					float[] uv = along(dx, dz);
					float u = uv[0], v = uv[1];
					float off = Math.abs(v) - 2.3f;
					if (!(u >= R - 4.0f && u <= PATH_TO) || off > 7.0f) {
						continue;
					}
					int walk = walk(u);
					int wx = cx + dx, wz = cz + dz;
					if (off > 0.0f) {
						// (its sides, leaning out and broken)
						if (u > R + 4.0f) {
							float broken = 10.0f * (OrGeo.vn(seed, dx / 3.0f, dz / 3.0f, 80) - 0.5f);
							b.run(wx, wz, walk + 1 + (int) Math.max(off * 3.0f + broken, 0.0f), roof, "minecraft:air");
						}
						continue;
					}
					if (u > R + 2.0f) {
						b.run(wx, wz, walk + 6, roof, "minecraft:air");
					}
					for (int y = walk - 13; y < walk + 6; y++) {
						if (cell(dx, y, dz) != OUT) {
							continue;
						}
						float n = OrGeo.h(seed, dx + y * 29, dz, 78);
						String what;
						if (y >= walk) {
							what = "minecraft:air";
						} else if (y == walk - 1) {
							what = n < 0.4f ? "minecraft:polished_blackstone" : n < 0.7f ? "minecraft:smooth_basalt" : n < 0.9f ? "minecraft:blackstone" : "minecraft:tuff";
						} else if (n < 0.5f) {
							what = "minecraft:blackstone";
						} else {
							what = "minecraft:cobbled_deepslate";
						}
						b.run(wx, wz, y, y, what);
					}
				}
			}
			return b;
		}

		/** The marked block, off or on. */
		String marked(boolean on) {
			String facing = face[0] == 1 ? "east" : face[0] == -1 ? "west" : face[1] == 1 ? "south" : "north";
			return MARK_BLOCK + "[face=floor,facing=" + facing + ",powered=" + on + "]";
		}

		/** The star's fittings, fourteen blocks: (place, block). The marked one last. */
		List<Place> furniture() {
			int fx = face[0], fz = face[1];
			int sx = -fz, sz = fx;
			int cx = c[0], cz = c[2];
			String corner, pad;
			if (fx == 1) {
				corner = "minecraft:waxed_cut_copper_stairs[facing=west]";
				pad = "minecraft:polished_blackstone_button[face=floor,facing=east]";
			} else if (fx == -1) {
				corner = "minecraft:waxed_cut_copper_stairs[facing=east]";
				pad = "minecraft:polished_blackstone_button[face=floor,facing=west]";
			} else if (fz == 1) {
				corner = "minecraft:waxed_cut_copper_stairs[facing=north]";
				pad = "minecraft:polished_blackstone_button[face=floor,facing=south]";
			} else {
				corner = "minecraft:waxed_cut_copper_stairs[facing=south]";
				pad = "minecraft:polished_blackstone_button[face=floor,facing=north]";
			}
			List<Place> out = new ArrayList<>();
			out.add(place(cx, cz, fx, fz, sx, sz, -3, 0, 0, corner));
			out.add(place(cx, cz, fx, fz, sx, sz, -3, -1, 0, "minecraft:waxed_cut_copper_slab"));
			out.add(place(cx, cz, fx, fz, sx, sz, -3, 1, 0, "minecraft:waxed_cut_copper_slab"));
			out.add(place(cx, cz, fx, fz, sx, sz, -4, 0, 0, "minecraft:waxed_chiseled_copper"));
			out.add(place(cx, cz, fx, fz, sx, sz, -4, 0, 1, "minecraft:waxed_copper_grate"));
			out.add(place(cx, cz, fx, fz, sx, sz, -4, 0, 2, "minecraft:lightning_rod"));
			out.add(place(cx, cz, fx, fz, sx, sz, -1, -1, 0, "minecraft:waxed_exposed_chiseled_copper"));
			out.add(place(cx, cz, fx, fz, sx, sz, -1, -1, 1, pad));
			out.add(place(cx, cz, fx, fz, sx, sz, -1, 1, 0, "minecraft:waxed_weathered_copper_grate"));
			out.add(place(cx, cz, fx, fz, sx, sz, -1, 1, 1, "minecraft:lightning_rod"));
			out.add(place(cx, cz, fx, fz, sx, sz, -1, -2, 0, "minecraft:waxed_oxidized_copper_bulb[lit=false]"));
			out.add(place(cx, cz, fx, fz, sx, sz, -1, 2, 0, "minecraft:waxed_weathered_copper_bulb[lit=true]"));
			// (the lamp under the marked one: its power lights it)
			out.add(place(cx, cz, fx, fz, sx, sz, -1, 0, 0, "minecraft:waxed_copper_bulb[lit=false,powered=false]"));
			out.add(place(cx, cz, fx, fz, sx, sz, -1, 0, 1, marked(false)));
			return out;
		}

		/** A place {@code u} toward the split, {@code v} across and {@code h} over the floor, from the middle. */
		private Place place(int cx, int cz, int fx, int fz, int sx, int sz, int u, int v, int h, String what) {
			return new Place(new int[] {cx + fx * u + sx * v, fl + h, cz + fz * u + sz * v}, what);
		}

		/** Where the marked one stands (world). */
		int[] markAt() {
			List<Place> f = furniture();
			return f.get(f.size() - 1).at();
		}

		/** The first air over what the star's edit puts in a column (for moving the rider onto it); null: nothing of the star's there. */
		Integer clearOver(int wx, int wz) {
			int dx = wx - c[0], dz = wz - c[2];
			if (OrMachineMath.sqrt((float) (dx * dx + dz * dz)) > R + 4.5f) {
				return null;
			}
			Integer best = null;
			for (int y = c[1] + (int) R + 3; y >= c[1] - (int) R; y--) {
				int cell = cell(dx, y, dz);
				if (cell == ROCK || cell == ROCK_SHOWS) {
					best = y + 1;
					break;
				}
			}
			int rim = rim(dx, dz);
			if (rim >= 0) {
				int heap = (int) RustMath.roundF(surface(dx, dz)) + rim;
				best = best == null ? heap : Math.max(best, heap);
			}
			for (Place p : furniture()) {
				if (p.at()[0] == wx && p.at()[2] == wz) {
					best = best == null ? p.at()[1] + 1 : Math.max(best, p.at()[1] + 1);
				}
			}
			return best;
		}

		/** The fittings that come alive while the gears run; {@code markOn}: the marked one is on. */
		List<Alive> alive(boolean markOn) {
			int fx = face[0], fz = face[1];
			int sx = -fz, sz = fx;
			int cx = c[0], cz = c[2];
			String facing = fx == 1 ? "east" : fx == -1 ? "west" : fz == 1 ? "south" : "north";
			String pad = "minecraft:polished_blackstone_button[face=floor,facing=" + facing + ",powered=false]";
			String pressed = "minecraft:polished_blackstone_button[face=floor,facing=" + facing + ",powered=true]";
			List<Alive> out = new ArrayList<>();
			out.add(new Alive(place(cx, cz, fx, fz, sx, sz, -1, -2, 0, "").at(), "minecraft:waxed_oxidized_copper_bulb", "minecraft:waxed_oxidized_copper_bulb[lit=false]",
					"minecraft:waxed_oxidized_copper_bulb[lit=true]", 1.1f));
			out.add(new Alive(place(cx, cz, fx, fz, sx, sz, -1, 2, 0, "").at(), "minecraft:waxed_weathered_copper_bulb", "minecraft:waxed_weathered_copper_bulb[lit=true]",
					"minecraft:waxed_weathered_copper_bulb[lit=false]", 0.8f));
			// (the marked one's own lamp, pulsing)
			out.add(new Alive(place(cx, cz, fx, fz, sx, sz, -1, 0, 0, "").at(), "minecraft:waxed_copper_bulb",
					markOn ? "minecraft:waxed_copper_bulb[lit=true,powered=true]" : "minecraft:waxed_copper_bulb[lit=false,powered=false]",
					markOn ? "minecraft:waxed_copper_bulb[lit=false,powered=true]" : "minecraft:waxed_copper_bulb[lit=true,powered=false]", 1.6f));
			out.add(new Alive(place(cx, cz, fx, fz, sx, sz, -1, -1, 1, "").at(), "minecraft:polished_blackstone_button", pad, pressed, 2.3f));
			out.add(new Alive(place(cx, cz, fx, fz, sx, sz, -1, 1, 1, "").at(), "minecraft:lightning_rod", "minecraft:lightning_rod[facing=up,powered=false]",
					"minecraft:lightning_rod[facing=up,powered=true]", 0.7f));
			out.add(new Alive(place(cx, cz, fx, fz, sx, sz, -4, 0, 2, "").at(), "minecraft:lightning_rod", "minecraft:lightning_rod[facing=up,powered=false]",
					"minecraft:lightning_rod[facing=up,powered=true]", 1.3f));
			return out;
		}

		/** Where steam is let out along the causeway (world), staggered from side to side. */
		List<double[]> vents() {
			float[] side = {-door[1], door[0]};
			List<double[]> out = new ArrayList<>();
			for (int n = 0; n < VENTS; n++) {
				float u = 17.0f + 6.2f * (float) n;
				float v = n % 2 == 0 ? 2.3f : -2.3f;
				out.add(new double[] {(double) c[0] + 0.5 + (double) (door[0] * u + side[0] * v), (double) walk(u) + 0.4, (double) c[2] + 0.5 + (double) (door[1] * u + side[1] * v)});
			}
			return out;
		}
	}

	/** A block placed at a world place. */
	record Place(int[] at, String what) {}

	/** A block that comes alive: where, what it is (for the edit's filter), at rest and alight (or pressed, or charged), and how often it blinks a second. */
	record Alive(int[] at, String only, String rest, String alt, float rate) {}

	/** Blocks that never go in where the player is (air there instead): the star's edits ({@code clear_of_player} and {@code clear_to_air}). */
	static Blocks blocks() {
		Blocks b = new Blocks();
		b.clearOfPlayer = true;
		b.clearToAir = true;
		return b;
	}

	// ---- which gear the split faces -----------------------------------------------------------------------------------------
	/** Whether there is water over the land at world column (x, z) (the Rust's {@code ground::water(x, z).is_some()}: what the gears' survey found). */
	@FunctionalInterface
	public interface Wet {
		boolean at(int x, int z);
	}

	/** Whether gear {@code l} lies in water. */
	static boolean wet(OrGeo g, OrMachine.Lodged l, Wet wet) {
		return wet.at(g.origin[0] + (int) RustMath.roundF(l.contact[0]), g.origin[2] + (int) RustMath.roundF(l.contact[2]));
	}

	/**
	 * Which of the great gears the split faces: the one nearest the way the player came from, dry before wet, standing clear before
	 * swallowed by a hill, big before small.
	 */
	static int choose(OrGeo g, double[] me, Wet wet) {
		float[] ear = g.rel(me);
		float came = OrMachineMath.atan2(ear[2], ear[0]);
		int best = 0;
		float bestScore = Float.NaN;
		for (int k = 0; k < OrMachine.GEAR_COUNT; k++) {
			OrMachine.Lodged l = OrMachine.lodged(g, k);
			float off = Math.abs(OrMachineMath.atan2(OrMachineMath.sin(l.az - came), OrMachineMath.cos(l.az - came)));
			float hidden = g.gearGround[k] == null ? 0.0f : g.gearGround[k][1];
			float score = off + (wet(g, l, wet) ? 10.0f : 0.0f) + 4.0f * hidden + (k == 3 ? 0.6f : 0.0f);
			if (k == 0 || Float.compare(score, bestScore) < 0) {
				best = k;
				bestScore = score;
			}
		}
		return best;
	}

	// ---- the great gears' last run ------------------------------------------------------------------------------------------
	/** How far a run has turned (in seconds at full speed) and how fast it is going (0 to 1), {@code t} seconds into it: {@code {area, speed}}. */
	static float[] course(float t) {
		if (t <= 0.0f) {
			return new float[] {0.0f, 0.0f};
		} else if (t < T_UP) {
			float u = t / T_UP;
			return new float[] {T_UP * (u * u * u - u * u * u * u / 2.0f), smooth(u)};
		} else if (t < T_UP + HOLD) {
			return new float[] {T_UP / 2.0f + t - T_UP, 1.0f};
		} else if (t < RUN) {
			float w = (t - T_UP - HOLD) / T_DOWN;
			return new float[] {T_UP / 2.0f + HOLD + T_DOWN * (w - (w * w * w - w * w * w * w / 2.0f)), 1.0f - smooth(w)};
		}
		return new float[] {AREA, 0.0f};
	}

	/**
	 * A lodged gear's run, all a client needs to pose it each frame (with {@link #poses}): which gear, where its hub is and how it lies
	 * ({@code hub}, {@code q}: from the anchor), how many whole teeth it goes round (signed), and when it starts (seconds after the run began).
	 */
	public record GearRun(int k, float[] hub, float[] q, float teeth, float start) {
		/** The teeth it is round and its speed (0 to 1) {@code s} seconds after the run began: {@code {teeth, speed}}. */
		public float[] at(float s) {
			float t = s - start;
			float[] c = course(t);
			// (wound back a little first, then let go)
			float strain = -0.14f * Math.signum(teeth) * (t < 0.0f ? smooth((t + 0.5f) / 0.5f) : 1.0f - smooth(t / 0.3f));
			return new float[] {teeth * c[0] / AREA + strain, c[1]};
		}

		/** When it has come to rest (seconds after the run began). */
		public float end() {
			return start + RUN;
		}

		@Override
		public boolean equals(Object o) {
			return o instanceof GearRun r && r.k == k && java.util.Arrays.equals(r.hub, hub) && java.util.Arrays.equals(r.q, q)
					&& Float.floatToIntBits(r.teeth) == Float.floatToIntBits(teeth) && Float.floatToIntBits(r.start) == Float.floatToIntBits(start);
		}

		@Override
		public int hashCode() {
			return java.util.Objects.hash(k, java.util.Arrays.hashCode(hub), java.util.Arrays.hashCode(q), teeth, start);
		}
	}

	/**
	 * Where the groups of the gears still out are {@code s} seconds into the run: {@link OrMachine#GROUPS} poses of eight floats (what
	 * {@code OrRender.setBoxPoses} takes, from the boxes' anchor), the gears shaken as they work and glowing.
	 */
	public static float[] poses(List<GearRun> runs, float s) {
		float[] out = new float[OrMachine.GROUPS * 8];
		for (GearRun r : runs) {
			float[] a = r.at(s);
			float speed = a[1];
			float jar = speed * 0.2f * OrMachineMath.sin(s * 43.0f + (float) r.k() * 1.7f);
			new OrMachine.Lodged(r.k(), 0.0f, 0.0f, r.hub(), null, r.q(), null, null).poseInto(out, a[0], jar, 0.05f + 0.4f * speed);
		}
		return out;
	}

	/** A lodged gear, taken out of the land and spun for a run, then laid down again on a whole tooth. */
	static final class Spin {
		final int k;
		final OrMachine.Lodged gear;
		/** Its blocks above its bed taken out, and laid down again where it stops. */
		final Blocks cut, laid;
		final float start;
		/** The teeth it goes round in all (a whole number, signed). */
		final float teeth;
		/** When (seconds after the run began) its teeth pass slowly enough to be heard one by one. */
		final List<Float> ticks = new ArrayList<>();
		/** 0 turning, 1 laid down again, 2 its boxes put away. */
		int state;

		Spin(OrGeo g, OrMachine.Lodged gear) {
			this.k = gear.k;
			this.gear = gear;
			float total = RustMath.roundF(Math.abs(SPEED[k]) * AREA / gear.pitch());
			total = Math.max(total, 1.0f) * Math.signum(SPEED[k]);
			this.teeth = total;
			this.cut = gear.blocks(g.origin, 0.0f, true);
			this.laid = gear.blocks(g.origin, total, false);
			this.start = START[k];
			float last = 0.0f, t = 0.0f;
			while (t < RUN && ticks.size() < 16) {
				t += 0.01f;
				float[] c = course(t);
				float at = (float) Math.floor(Math.abs(total * c[0] / AREA));
				if (at > last) {
					last = at;
					if (Math.abs(total) * c[1] / AREA < 2.6f) {
						ticks.add(START[k] + t);
					}
				}
			}
		}

		GearRun run() {
			return new GearRun(k, gear.hub, gear.q, teeth, start);
		}

		float end() {
			return start + RUN;
		}
	}

	/** The same blocks again (an edit kept to be made later). */
	static Blocks again(Blocks b) {
		Blocks c = new Blocks();
		c.clearOfPlayer = b.clearOfPlayer;
		c.palette.addAll(b.palette);
		c.filters.addAll(b.filters);
		c.runs.addAll(b.runs);
		return c;
	}

	// ---- what a tick of the wreck asks of the game --------------------------------------------------------------------------
	/** A sound at a place: the event, where, the volume and the pitch. */
	public record Snd(String event, double[] at, float volume, float pitch) {}

	/** The ground shaking: how hard, for how many seconds, and where from (the camera's shake fades with the distance). */
	public record Shake(float strength, float seconds, double[] at) {}

	/**
	 * The gears' boxes as the game is to draw them: {@code boxes} (eight floats each, with {@link OrMachine#PALETTE}; none: they are put
	 * away) of every gear still out, their {@code runs} (to pose them: {@link #poses}) and the {@code anchor} they are posed from.
	 */
	public record Gears(float[] boxes, List<GearRun> runs, double[] anchor) {
		public boolean taken() {
			return boxes.length == 0;
		}
	}

	/** What a tick of the wreck asks of the game (the server does it: the edits as the strike's, the commands run, the sounds placed). */
	public static final class Out {
		public final List<Blocks> edits = new ArrayList<>();
		public final List<String> cmds = new ArrayList<>();
		public final List<Snd> sounds = new ArrayList<>();
		/** The ground's shake this tick, or null. */
		public Shake shake;
		/** The gears' boxes given or taken back this tick, or null: no change. */
		public Gears gears;
	}

	/** What the host saw of the marked block when the wreck asked ({@link Wreck#wantsRead}). */
	public enum Sense {
		/** No such block there (broken, or never laid). */
		ABSENT,
		OFF,
		ON
	}

	// ---- the wreck, once it is in the world ---------------------------------------------------------------------------------
	/**
	 * The fallen star as it runs from the swap on (the Rust's {@code Wreck}): a tick at a time past the strike's end it cools, patch by patch,
	 * its blocks repainted as each passes from heat to heat, and breathes a little smoke and steam while it is hot; and the ending's run
	 * once the host has seen it begin. Not thread safe: the server thread's.
	 */
	public static final class Wreck {
		final Star star;
		final String dimension;
		final List<Patch> patches;
		/** Where the marked block stands (world). */
		final int[] mark;
		/** The dry gears, each to be spun in the run. */
		final List<Spin> spins;
		List<Alive> lamps;
		/** Which of the lamps show their other state now. */
		final boolean[] blinking;
		final List<double[]> vents;
		/** The latest a patch is late to cool, and the farthest out one is (for when it has settled). */
		final float maxLate, maxOut;
		int ticks;
		/** Ticks of cooling done: held while the star is not loaded. */
		int cooled;
		/**
		 * Whether the star is loaded. The host sets it each tick before {@link #tick}, from what it can read of the star's chunks; the cooling is
		 * held while it is false. (It starts true: the star was just laid.)
		 */
		public boolean loaded = true;
		/** What the host saw of the marked block since the last tick (set by {@link #see}); null: nothing. */
		private Sense seen;
		/** How many reads found nothing there. */
		int gone;
		/** The marked block as last seen. */
		boolean on;
		/** The tick the run began at; -1: it has not. */
		int begun = -1;
		/** The gears' blocks are out and their boxes in the game's hands. */
		boolean boxed;
		/** The boxes must be given (again): one is put away, or the game forgot them. */
		boolean lost;
		/** When (ticks into the run) the ground's next rumble sounds. */
		int rumble;

		Wreck(Star star, String dimension, List<Patch> patches) {
			this(star, dimension, patches, new ArrayList<>());
		}

		Wreck(Star star, String dimension, List<Patch> patches, List<Spin> spins) {
			this.star = star;
			this.dimension = dimension;
			this.patches = patches;
			this.mark = star.markAt();
			this.spins = spins;
			this.lamps = star.alive(false);
			this.blinking = new boolean[lamps.size()];
			this.vents = star.vents();
			float late = 0.0f, out = 0.0f;
			for (Patch p : patches) {
				late = Math.max(late, p.late);
				out = Math.max(out, p.out);
			}
			this.maxLate = late;
			this.maxOut = out;
		}

		/** Where the star's heart is, in the world. */
		double[] heart() {
			return new double[] {(double) star.c[0] + 0.5, (double) star.fl + 1.5, (double) star.c[2] + 0.5};
		}

		/** Seconds of cooling done. */
		float coolSeconds() {
			return cooled * 0.05f;
		}

		/** The dimension it is in (the registry's tick passes it back). */
		public String dimension() {
			return dimension;
		}

		/** The marked block's place, and the column the host reads it in (world). */
		public int[] markAt() {
			return mark.clone();
		}

		/** The first air over what the star's edit puts in a column (null: none of the star is there): where a player standing there is lifted to. */
		public Integer clearOver(int wx, int wz) {
			return star.clearOver(wx, wz);
		}

		/** Feet at {@code at} lifted onto the wreck if it would be round them. */
		public double safeY(double[] at) {
			double y = at[1];
			for (double dx : new double[] {-0.3, 0.3}) {
				for (double dz : new double[] {-0.3, 0.3}) {
					Integer top = star.clearOver((int) Math.floor(at[0] + dx), (int) Math.floor(at[2] + dz));
					if (top != null) {
						y = Math.max(y, (double) top);
					}
				}
			}
			return y;
		}

		/**
		 * Whether the host is to read the marked block this tick and pass what it saw to {@link #see} (it reads every fifth tick while
		 * the run has not begun and the fitting has not been given up on).
		 */
		public boolean wantsRead() {
			return begun < 0 && gone < 8 && (ticks + 1) % 5 == 0;
		}

		/** What the host saw of the marked block this tick, passed before {@link #tick}. */
		public void see(Sense what) {
			seen = what;
		}

		/** Seconds since the run began; NaN: it has not. */
		public float since() {
			return begun < 0 ? Float.NaN : (float) (ticks - begun) * 0.05f;
		}

		/** Whether the gears' boxes are out. */
		public boolean boxed() {
			return boxed;
		}

		/** The game has cleared the boxes it was given: they are given again if a gear is turning. */
		public void boxesLost() {
			lost = true;
		}

		/** The boxes of the gears still out, as given now (for a player who has just come into the world); null when none are out. */
		public Gears gears() {
			if (!boxed) {
				return null;
			}
			Gears g = gearsNow();
			return g.taken() ? null : g;
		}

		private Gears gearsNow() {
			OrFloats boxes = new OrFloats();
			List<GearRun> runs = new ArrayList<>();
			for (Spin sp : spins) {
				if (sp.state < 2) {
					for (float f : sp.gear.boxes) {
						boxes.add(f);
					}
					runs.add(sp.run());
				}
			}
			return new Gears(boxes.toArray(), runs, gearsAnchor());
		}

		/** The anchor the gears' boxes are posed from (world). */
		public double[] gearsAnchor() {
			return spins.isEmpty() ? new double[3] : spins.get(0).gear.anchor.clone();
		}

		/** The poses of the gears out, {@code partial} seconds into the tick; null when none are. */
		public float[] poses(float partial) {
			if (!boxed || begun < 0) {
				return null;
			}
			float s = (float) (ticks - begun) * 0.05f + partial;
			List<GearRun> runs = new ArrayList<>();
			for (Spin sp : spins) {
				if (sp.state < 2) {
					runs.add(sp.run());
				}
			}
			return OrWreck.poses(runs, s);
		}

		/** What lays the gears down again if the wreck is ended mid-run (their blocks, as they would stand where each stops); empty when none are out. */
		public List<Blocks> relays() {
			List<Blocks> out = new ArrayList<>();
			if (boxed) {
				for (Spin sp : spins) {
					if (sp.state == 0) {
						out.add(again(sp.laid));
					}
				}
			}
			return out;
		}

		/** Whether the wreck has nothing left to do: cooled right through and its run, if it had one, over; the host lets it go. */
		public boolean done() {
			boolean cool = coolSeconds() >= maxLate + 58.0f;
			if (begun >= 0) {
				return cool && !boxed && spins.stream().allMatch(sp -> sp.state == 2) && since() >= settledSince();
			}
			return cool && gone >= 8;
		}

		/** Seconds into the run after which no patch changes any more. */
		private float settledSince() {
			return 26.0f + 0.045f * maxOut + 0.12f * maxLate + 1.0f;
		}

		/** Whether a repaint could still change anything. */
		private boolean needsRepaint() {
			if (begun >= 0) {
				return !(since() >= settledSince() && coolSeconds() >= maxLate + 58.0f);
			}
			return coolSeconds() < maxLate + 58.0f;
		}

		/** A tick of the wreck, the player in {@code dimension}: nothing in another one. */
		public Out tick(String dimension) {
			Out out = new Out();
			if (!this.dimension.equals(dimension)) {
				lost = true;
				return out;
			}
			ticks++;
			watch();
			if (loaded) {
				cooled++;
			}
			float since = begun < 0 ? Float.NaN : (float) (ticks - begun) * 0.05f;
			if (begun >= 0) {
				turning(ticks - begun, since, out);
			}
			boolean flaring = begun >= 0 && since < FLARE_FOR;
			if (loaded && ticks % (flaring ? 5 : 10) == 0 && needsRepaint()) {
				repaint(since, out);
			}
			breathe(out);
			return out;
		}

		/** The marked block as the host saw it: whether it is on. */
		private void watch() {
			Sense l = seen;
			seen = null;
			if (l == null || begun >= 0 || gone >= 8) {
				return;
			}
			if (l == Sense.ABSENT) {
				// (broken, or never laid: let be after a while. Not laid yet is what it is for the first LAY_GRACE ticks: the star's fittings
				// are in the last runs of the strike's land, which goes in some seconds after the swap when the game is busy, so a fitting
				// asked for in the first seconds was given up on before it was laid, and the run could never begin)
				if (ticks >= LAY_GRACE) {
					gone++;
				}
			} else {
				gone = 0;
				on = l == Sense.ON;
				if (on) {
					begun = ticks;
				}
			}
		}

		/**
		 * The patches whose heat has changed, painted anew (only where the block is still the one it was: a player's digging is left as it is),
		 * and the fittings' lamps that blink. {@code since}: seconds into the run (NaN: none).
		 */
		void repaint(float since, Out out) {
			float s = coolSeconds();
			Blocks b = blocks();
			boolean run = !Float.isNaN(since);
			for (Patch p : patches) {
				int h = heat(s - p.late, p.seam);
				if (run) {
					// (lit again from the heart outward, white, and cooling back through the same colours)
					h = Math.min(h, reignite(since - 0.045f * p.out - 0.12f * Math.max(p.late, 0.0f), p.seam));
				}
				int want = blockOf(h, p.seam, p.pick);
				if (want != p.now) {
					b.put(p.at[0], p.at[2], p.at[1], p.at[1], NAMES[want], NAMES[p.now], false);
					p.now = want;
				}
			}
			// (the fittings' lamps blink while any gear is turning, and are put back as the last stops)
			if (run) {
				float fast = 0.0f;
				boolean any = false;
				for (Spin sp : spins) {
					fast = Math.max(fast, sp.run().at(since)[1]);
					any |= since < sp.end() + LIVELY;
				}
				boolean running = since > 0.3f && any && fast > 0.12f;
				List<Alive> now = star.alive(on);
				for (int i = 0; i < now.size(); i++) {
					Alive a = now.get(i);
					float x = since * a.rate() * (0.5f + 0.5f * fast);
					boolean alt = running && (x - (float) Math.floor(x)) < 0.5f;
					if (alt != blinking[i] || !lamps.get(i).rest().equals(a.rest())) {
						blinking[i] = alt;
						b.put(a.at()[0], a.at()[2], a.at()[1], a.at()[1], alt ? a.alt() : a.rest(), a.only(), false);
					}
				}
				lamps = now;
			}
			if (!b.runs.isEmpty()) {
				out.edits.add(b);
			}
		}

		/** Smoke off it while it is hot, and now and then a low breath of steam. */
		void breathe(Out out) {
			float s = coolSeconds();
			if (!loaded || s > 75.0f || ticks % 8 != 0) {
				return;
			}
			float hot = 1.0f - s / 75.0f;
			double[] heart = heart();
			double x = heart[0], z = heart[2];
			double y = (double) star.c[1] + (double) R;
			out.cmds.add("particle minecraft:campfire_signal_smoke " + Plan.f1(x) + " " + Plan.f1(y + 1.0) + " " + Plan.f1(z) + " 5 1 5 0.012 " + (1 + (int) (2.0f * hot)) + " force");
			if (s < 30.0f) {
				out.cmds.add("particle minecraft:lava " + Plan.f1(x) + " " + Plan.f1(y) + " " + Plan.f1(z) + " 5 1 5 0 " + (1 + (int) (7.0f * (1.0f - s / 30.0f))) + " force");
			}
			if (ticks % 176 == 0) {
				out.sounds.add(new Snd(Laser.ORRERY.sound("chuff1"), heart, 0.5f * hot + 0.15f, 0.7f));
			}
		}

		private static String xyz(double[] p) {
			return Plan.f1(p[0]) + " " + Plan.f1(p[1]) + " " + Plan.f1(p[2]);
		}

		/**
		 * The run, {@code n} ticks ({@code s} seconds) after it began: every dry gear spun up, run fast and spun down in turn, the ground
		 * shaking and rumbling with their speed, dust and sparks shaken off them, steam along the causeway.
		 */
		void turning(int n, float s, Out out) {
			double[] heart = heart();
			double[] top = {(double) star.c[0] + 0.5, (double) star.c[1] + (double) R, (double) star.c[2] + 0.5};
			if (n == 0) {
				out.sounds.add(new Snd(Laser.ORRERY.sound("tick_slip"), heart, 1.0f, 0.8f));
				out.sounds.add(new Snd(Laser.ORRERY.sound("wake"), heart, 0.9f, 0.85f));
				out.shake = new Shake(0.25f, 1.0f, heart);
			}
			if (at(n, 0.4f)) {
				// (the star lit again from within)
				out.sounds.add(new Snd(Laser.ORRERY.sound("core_sub"), heart, 0.7f, 0.9f));
				out.sounds.add(new Snd(Laser.ORRERY.sound("chuff2"), heart, 0.9f, 0.6f));
				out.cmds.add("particle minecraft:lava " + xyz(top) + " 6 1 6 0 60 force");
				out.cmds.add("particle minecraft:large_smoke " + xyz(top) + " 6 1 6 0.08 60 force");
			}
			// (the gears: out of the land and into boxes, then each in its time)
			if (at(n, REMOVE_AT) && !spins.isEmpty()) {
				for (Spin sp : spins) {
					out.edits.add(again(sp.cut));
				}
				boxed = true;
				lost = true;
			}
			float quickest = 0.0f;
			for (Spin sp : spins) {
				int k = sp.k;
				float start = sp.start, end = sp.end();
				float speed = sp.run().at(s)[1];
				quickest = Math.max(quickest, speed);
				OrMachine.Lodged gear = sp.gear;
				double[] hub = gear.world(gear.hub);
				double[] foot = gear.world(gear.contact);
				double[] ahead = {(double) OrMachineMath.cos(gear.az), (double) OrMachineMath.sin(gear.az)};
				double reach = (double) gear.r * 0.9;
				// (where its rim goes into the ground, either side)
				double[][] bites = new double[2][];
				for (int side = 0; side < 2; side++) {
					double sd = side == 0 ? -1.0 : 1.0;
					bites[side] = new double[] {foot[0] + sd * ahead[0] * reach, foot[1] + 1.0, foot[2] + sd * ahead[1] * reach};
				}
				if (at(n, start)) {
					out.sounds.add(new Snd(Laser.ORRERY.sound("gears"), hub, 0.55f, 0.8f + 0.04f * (float) k));
					out.shake = new Shake(0.3f, 0.9f, foot);
				}
				if (at(n, start + 3.4f)) {
					out.sounds.add(new Snd(Laser.ORRERY.sound("gears_spin"), hub, 0.5f, 0.9f + 0.03f * (float) k));
				}
				// (its teeth, one by one, while it is slow)
				for (int m = 0; m < sp.ticks.size(); m++) {
					if (at(n, sp.ticks.get(m))) {
						String name = new String[] {"tick1", "tock1", "tick2", "tock2", "tick3", "tock3"}[(m + k) % 6];
						out.sounds.add(new Snd(Laser.ORRERY.sound(name), hub, 0.5f, 0.75f + 0.05f * (float) k));
					}
				}
				if (speed > 0.12f && n % 4 == k % 4) {
					for (double[] b : bites) {
						out.cmds.add("particle minecraft:electric_spark " + xyz(b) + " 1.5 1 1.5 " + Plan.f2(0.5f + 0.9f * speed) + " " + (4 + (int) (14.0f * speed)) + " force");
						out.cmds.add("particle minecraft:large_smoke " + xyz(b) + " 2 1 2 0.05 " + (2 + (int) (7.0f * speed)) + " force");
					}
				}
				if (speed > 0.4f && n % 12 == (3 * k) % 12) {
					double[] b = bites[(n / 12) % 2];
					out.cmds.add("particle minecraft:campfire_cosy_smoke " + xyz(b) + " 2.5 0.5 2.5 0.02 3 force");
				}
				// (it comes down onto a tooth: laid as blocks again a moment after, its box put away once they are in)
				if (at(n, end)) {
					out.sounds.add(new Snd(Laser.ORRERY.sound("geartopple"), hub, 0.85f, 0.8f + 0.04f * (float) k));
					out.shake = new Shake(0.5f, 1.2f, foot);
					for (double[] b : bites) {
						out.cmds.add("particle minecraft:campfire_cosy_smoke " + xyz(b) + " 3.5 1 3.5 0.02 24 force");
						out.cmds.add("particle minecraft:large_smoke " + xyz(b) + " 3 1 3 0.05 40 force");
					}
				}
				if (sp.state == 0 && s >= end + 0.2f) {
					// (made even if the wreck is ended before it goes in: the gear's old blocks are out of the land already)
					Blocks laid = again(sp.laid);
					laid.cleanup = true;
					out.edits.add(laid);
					sp.state = 1;
				}
				if (sp.state == 1 && s >= end + 0.7f) {
					sp.state = 2;
					lost = true;
				}
			}
			// (the boxes of the gears still out, given again whenever one is put away or the game has forgotten them)
			if (boxed && lost) {
				lost = false;
				out.gears = gearsNow();
				if (spins.stream().allMatch(sp -> sp.state == 2)) {
					boxed = false;
				}
			}
			// (the ground: shaking and rumbling as fast as they go, deeper when slow)
			if (quickest > 0.04f) {
				if (n % 10 == 0) {
					out.shake = out.shake != null && out.shake.strength() > 0.3f ? out.shake : new Shake(0.05f + 0.2f * quickest, 0.7f, heart);
				}
				if (n >= rumble) {
					out.sounds.add(new Snd(Laser.ORRERY.sound("core_ground"), heart, 0.3f + 0.55f * quickest, 0.55f + 0.5f * quickest));
					rumble = n + 30 - (int) (16.0f * quickest);
				}
				// (steam let out along the causeway, a vent at a time)
				if (quickest > 0.25f && n % 6 == 0) {
					double[] p = vents.get((n / 6) % VENTS);
					out.cmds.add("particle minecraft:cloud " + xyz(p) + " 0.5 0.2 0.5 " + Plan.f2(0.1f + 0.1f * quickest) + " " + (6 + (int) (10.0f * quickest)) + " force");
					out.cmds.add("particle minecraft:campfire_cosy_smoke " + xyz(p) + " 0.4 0.2 0.4 0.03 2 force");
				}
			}
			// (the last one down: the settling, a long low breath)
			float last = 0.0f;
			for (Spin sp : spins) {
				last = Math.max(last, sp.end());
			}
			if (!spins.isEmpty() && at(n, last + 0.3f)) {
				out.sounds.add(new Snd(Laser.ORRERY.sound("tock_last"), heart, 0.9f, 0.85f));
				out.sounds.add(new Snd(Laser.ORRERY.sound("settle"), heart, 0.5f, 0.9f));
			}
		}

		/** Whether tick {@code n} of the run is the one at second {@code t}. */
		private static boolean at(int n, float t) {
			return n == Math.max((int) RustMath.roundF(t * 20.0f), 1);
		}
	}

	/**
	 * Who keeps the wreck once it is in the world: told when the wreck is worked out ({@link #pending}: the star and its fittings are laid; a
	 * player the swap puts onto the island is lifted out of them by {@link Wreck#safeY}) and at the swap itself, a moment after the star's
	 * blocks are laid ({@link #arm}).
	 */
	@FunctionalInterface
	public interface Keeper {
		void arm(Wreck wreck);

		/** The wreck is worked out and about to be armed. */
		default void pending(Wreck wreck) {}
	}

	// ---- the plan -----------------------------------------------------------------------------------------------------------
	/**
	 * The wreck worked out and laid with the swap (strike/orrery.rs, terrain on): {@code t0} its first stage's time; {@code geo} the
	 * strike's islands as the server has them (it reads the machine's gear, the landings, the land under them); {@code me} where the player
	 * fired from (the split faces the way they came); {@code wet} whether the land is under water at a place (a gear lying in water is not
	 * the one the split faces, nor spun); {@code keeper} is told, as the swap goes in, of the wreck that runs from then (null: none is kept,
	 * the star is laid and left as the world has it). Called by {@code OrPlan} (A).
	 */
	public static void stages(Plan p, float t0, OrGeo geo, double[] me, String dimension, Wet wet, Keeper keeper) {
		Object[] made = new Object[2];
		List<Spin> spins = new ArrayList<>();
		for (int part = 0; part < PARTS; part++) {
			final int pt = part;
			p.later(t0 + 0.05f * part, q -> {
				if (made[0] == null) {
					made[0] = new Star(geo, OrMachine.lodged(geo, choose(geo, me, wet)).az);
					made[1] = new ArrayList<Patch>();
				}
				@SuppressWarnings("unchecked")
				Blocks b = ((Star) made[0]).part(pt, (List<Patch>) made[1]);
				q.act(t0 + 0.25f, new Plan.Edit(b));
			});
		}
		p.later(t0 + 0.22f, q -> {
			if (made[0] == null) {
				return;
			}
			Star star = (Star) made[0];
			Blocks b = star.causeway();
			for (Place pl : star.furniture()) {
				b.run(pl.at()[0], pl.at()[2], pl.at()[1], pl.at()[1], pl.what());
			}
			q.act(t0 + 0.28f, new Plan.Edit(b));
		});
		// (each dry gear's blocks, a gear a stage)
		for (int k = 0; k < OrMachine.GEAR_COUNT; k++) {
			final int gk = k;
			p.later(t0 + 0.3f + 0.03f * k, q -> {
				OrMachine.Lodged l = OrMachine.lodged(geo, gk);
				if (!wet(geo, l, wet)) {
					spins.add(new Spin(geo, l));
				}
			});
		}
		Wreck[] pending = new Wreck[1];
		p.later(t0 + 0.5f, q -> {
			if (made[0] == null) {
				return;
			}
			@SuppressWarnings("unchecked")
			List<Patch> patches = (List<Patch>) made[1];
			pending[0] = new Wreck((Star) made[0], dimension, patches, new ArrayList<>(spins));
			spins.clear();
			made[0] = null;
			if (keeper != null) {
				keeper.pending(pending[0]);
			}
		});
		p.later(OrGeo.OR_T_SWAP + 0.05f, q -> {
			if (pending[0] != null && keeper != null) {
				keeper.arm(pending[0]);
			}
		});
	}
}
