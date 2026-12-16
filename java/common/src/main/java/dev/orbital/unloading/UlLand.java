package dev.orbital.unloading;

import static dev.orbital.util.BlockTable.tint565;
import static dev.orbital.unloading.UlGeo.UL_LAND;

import dev.orbital.OrbitalMod;
import dev.orbital.Plan;
import dev.orbital.sinkhole.ShMats;
import dev.orbital.world.Columns;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * The Unloading's falling land (strike/ul_land.rs): what the pass (unloading.fsh, from shaders/unloading_fall.wgsl) needs to draw
 * the land falling once it has let go. Three things, all in the pass's words from `UL_LAND`:
 *
 * <ul>
 * <li><b>When every tile goes and is back</b> (`dirs`): the schedule (`UlGeo.ulWhen`) written out once as the strike fires, a
 * directory a level of tiles, so the pass reads a word where it would work the schedule out for every tile its ray passes. A real
 * chunk's `back` is never when the terrain is on (it is deleted and stays gone).
 * <li><b>The materials</b> (`mats`): the Sinkhole's colours (`ShMats`), and each one's own textures in the game's block atlas, which
 * the pass draws a falling chunk's faces with close to. The server has no textures: it leaves those two words a material 0, and the
 * client fills them as the words arrive (`client/BlockAtlas`, from `TEX`), as the Rust's `atlas.block-sprites` does.
 * <li><b>The single chunks' own columns</b> (`col`): the real chunks' and those of the far land's single chunks round them
 * (`read`), read from the world as the strike starts (`Plan.Read`, 32 blocks under each column's top), `GROUP` chunks a query in the
 * order they go, two queries out at a time, each worked out in a stage of its own. A chunk is given to the pass whole (`ULF_CHUNK`
 * words) and its directory entry pointed at it; until then, and if its columns never come (not loaded: asked again every half
 * second until `LAND_BY`), the pass drops a real chunk as a plain prism in the land's middling colour and draws a far one from the
 * game's picture, as it does the far squares.
 * </ul>
 *
 * The layout is the pass's (`ULF_*` there): keep the two in step (`UlPassInStepTest`).
 */
public final class UlLand {
	private UlLand() {}

	public static final int ULF_MAGIC = 0x554C_4631;
	public static final int ULF_MAT = 32;
	public static final int ULF_D0 = 288;
	public static final int ULF_R0 = 16;
	public static final int ULF_DN = 3568;
	public static final int ULF_QN = 16;
	public static final int ULF_COLS = 9728;
	public static final int ULF_CHUNK = 258;
	/** How deep under each column's top it is read, the chunks asked about in a query, and the queries out at once. */
	static final int READ_BELOW = 32;
	private static final int GROUP = 48;
	private static final int IN_FLIGHT = 2;
	/** A chunk is asked about only this long before it goes or earlier (with the terrain on a later answer would read the hole it left), and one not loaded is asked again this often. */
	private static final float ASK_BY = 0.35f;
	private static final float AGAIN = 0.5f;
	/** The land is given up on at this second: from then the stages are the real chunks' going, a tick each. */
	private static final float LAND_BY = UlGeo.UL_T0 - 1.0f;

	/**
	 * The directories: when each chunk within `ULF_R0` of the last and each tile of levels 1 to 3 goes and is back, the pass's words
	 * from `ULF_D0` to `ULF_COLS`. A cell that is no tile of its level (or the last chunk, which never goes) says 0xFFFFFFFF. A
	 * chunk's third word: 0 a real chunk, 1 a far one (until its columns are in: then where they are).
	 */
	static int[] dirs(int seed, boolean terrain) {
		int[] w = new int[ULF_COLS - ULF_D0];
		int o = 0;
		for (int j = -ULF_R0; j <= ULF_R0; j++) {
			for (int i = -ULF_R0; i <= ULF_R0; i++) {
				UlGeo.When when = UlGeo.ulWhen(i, j, seed);
				w[o] = -1;
				if (UlGeo.ulTile(i, j, 0).l() == 0 && !(i == 0 && j == 0)) {
					w[o] = Float.floatToRawIntBits(when.out());
					w[o + 1] = Float.floatToRawIntBits(when.real() && terrain ? 1.0e9f : when.back());
					w[o + 2] = when.real() ? 0 : 1;
				}
				o += 3;
			}
		}
		for (int l = 1; l <= 3; l++) {
			o = ULF_DN - ULF_D0 + (l - 1) * (8 * ULF_QN * ULF_QN);
			for (int qj = -ULF_QN; qj < ULF_QN; qj++) {
				for (int qi = -ULF_QN; qi < ULF_QN; qi++) {
					w[o] = -1;
					if (UlGeo.ulTile(qi << l, qj << l, 0).l() == l) {
						UlGeo.When when = UlGeo.ulWhen(qi << l, qj << l, seed);
						w[o] = Float.floatToRawIntBits(when.out());
						w[o + 1] = Float.floatToRawIntBits(when.back());
					}
					o += 2;
				}
			}
		}
		return w;
	}

	/** Where chunk (i, j)'s third word is (where its columns are), or -1 if it is not in the directory. */
	static int slot(int i, int j) {
		return Math.max(Math.abs(i), Math.abs(j)) <= ULF_R0 ? ULF_D0 + ((j + ULF_R0) * (2 * ULF_R0 + 1) + i + ULF_R0) * 3 + 2 : -1;
	}

	/**
	 * A block of each material (`ShMats.MATS`, in their order) whose textures stand for it: its top's and its side's. None for water
	 * and lava (the game moves theirs). `client/BlockAtlas` looks these up in the game's baked models.
	 */
	public static final String[] TEX = {
		"", "grass_block", "dirt", "coarse_dirt", "podzol", "rooted_dirt", "mud", "dirt_path", "farmland", "mycelium", "snow_block", "ice", "stone",
		"cobblestone", "andesite", "diorite", "granite", "tuff", "deepslate", "calcite", "gravel", "sand", "red_sand", "clay", "terracotta", "", "",
		"moss_block", "oak_log", "spruce_log", "birch_log", "dark_oak_log", "jungle_log", "oak_leaves", "spruce_leaves", "birch_leaves", "jungle_leaves",
		"cherry_leaves", "oak_planks", "spruce_planks", "stone_bricks", "bricks", "glass", "hay_block", "bedrock", "blackstone", "basalt", "netherrack",
		"obsidian", "sandstone", "red_sandstone", "packed_mud", "smooth_stone", "mossy_cobblestone", "white_wool", "azalea_leaves",
		"orange_poplar_leaves", "red_poplar_leaves", "yellow_poplar_leaves", "pale_oak_leaves", "poplar_log", "pale_oak_log", "cherry_log",
	};

	/**
	 * The materials as the pass reads them, four words each: their colours (`ShMats.matWords`), then the top's and the side's texture
	 * in the game's block sprites (0 none: its colour; else 1, cut out << 1, the sprite << 2). Here both are 0, as the Rust's are
	 * where the game has no sprites (its tests): the client writes them.
	 */
	static int[] mats() {
		int[] colours = ShMats.matWords();
		int[] w = new int[4 * TEX.length];
		for (int m = 0; m < TEX.length; m++) {
			w[4 * m] = colours[2 * m];
			w[4 * m + 1] = colours[2 * m + 1];
		}
		return w;
	}

	/** Which wood a trunk is, for the pass: 0 oak's brown, 1 dark (spruce, dark oak), 2 birch, 3 the others'. */
	private static int woodOf(int m) {
		return switch (m) {
			case 28 -> 0;
			case 29, 31 -> 1;
			case 30 -> 2;
			default -> 3;
		};
	}

	private static final int START = 0, CROWN = 1, UNDER = 2, COVER = 3;

	/**
	 * A column as the pass draws it falling, from its blocks (palette indices `a.block(c, 0..below)`, bottom first, the highest at
	 * `base` - 1): its top (+64) in 9 bits, how far under it its ground is in 5 (0: bare ground), the top's material and the ground's
	 * in 6 each, a crown's thickness in 3 (0: what stands on the ground is solid: water, snow, a bare log), a trunk under the crown
	 * in 1, the trunk's wood in 2.
	 */
	static int col(int[] stack, int base, int below, ShMats.Mat[] mats) {
		int y0 = base - below;
		int yt = base, mt = 0, crown = 0, wood = 0;
		boolean trunk = false;
		int yg = Integer.MIN_VALUE, mg = 12;
		int st = START;
		int i = stack.length;
		loop:
		while (i > 0) {
			i--;
			ShMats.Mat at = mat(mats, stack[i]);
			int m = at.m();
			ShMats.Class cls = at.c();
			int y = y0 + i;
			switch (st) {
				case START -> {
					switch (cls) {
						case AIR -> {}
						case GROUND -> {
							yt = y + 1;
							mt = m;
							yg = y + 1;
							mg = m;
							break loop;
						}
						case LEAVES -> {
							yt = y + 1;
							mt = m;
							crown = 1;
							st = CROWN;
						}
						case SNOW, WATER, LOG -> {
							// (snow lying on leaves is left to them)
							if (cls == ShMats.Class.SNOW && i > 0 && mat(mats, stack[i - 1]).c() != ShMats.Class.GROUND) {
								break;
							}
							yt = y + 1;
							mt = m;
							st = COVER;
						}
					}
				}
				case CROWN, UNDER -> {
					if (cls == ShMats.Class.LEAVES && st == CROWN) {
						crown = Math.min(crown + 1, 7);
					} else if (cls == ShMats.Class.GROUND || cls == ShMats.Class.WATER) {
						yg = y + 1;
						mg = m;
						break loop;
					} else if (cls == ShMats.Class.LOG) {
						if (!trunk) {
							trunk = true;
							wood = woodOf(m);
						}
						st = UNDER;
					} else {
						st = UNDER;
					}
				}
				default -> {
					if (cls == ShMats.Class.GROUND) {
						yg = y + 1;
						mg = m;
						break loop;
					}
				}
			}
		}
		if (st == START && yg == Integer.MIN_VALUE) {
			// (nothing but air read: the world's bottom)
			return Math.max(1, Math.min(511, base + 64));
		}
		// (ground deeper than was read, or than the word holds: taken as that far down)
		int d = Math.max(0, Math.min(31, yt - (yg == Integer.MIN_VALUE ? y0 : yg)));
		crown = Math.min(crown, d);
		return Math.max(1, Math.min(511, yt + 64)) | d << 9 | mt << 14 | mg << 20 | crown << 26 | (trunk ? 1 : 0) << 29 | wood << 30;
	}

	private static final ShMats.Mat NOTHING = new ShMats.Mat(0, ShMats.Class.GROUND);

	private static ShMats.Mat mat(ShMats.Mat[] mats, int k) {
		return k >= 0 && k < mats.length ? mats[k] : NOTHING;
	}

	/** A material's colour on a block's top as the game shows it (its tint in), for the land's middling colour. */
	private static int[] topRgb(int m, int grass, int foliage) {
		float[] mm = ShMats.MATS[Math.min(m, ShMats.MATS.length - 1)];
		int kind = (int) mm[7];
		int tint;
		if ((kind & ShMats.TINT_GRASS) != 0) {
			tint = grass == 0 ? 0x91BD59 : grass;
		} else if ((kind & ShMats.TINT_FOLIAGE) != 0) {
			tint = foliage == 0 ? 0x77AB2F : foliage;
		} else {
			tint = 0xFF_FFFF;
		}
		int[] out = new int[3];
		for (int k = 0; k < 3; k++) {
			out[k] = (int) mm[k] * ((tint >>> (16 - 8 * k)) & 255) / 255;
		}
		return out;
	}

	/** The land as it comes in. */
	private static final class Land {
		final int ccx, ccz;
		/** The chunks read (`read`), in the order they go. */
		final List<UlGeo.Chunk> real;
		/** Those not asked about yet, the queries out (tag, chunks), and those not loaded when asked (asked again from `againAt`). */
		final ArrayDeque<Integer> queue = new ArrayDeque<>();
		final ArrayDeque<Object[]> flight = new ArrayDeque<>();
		List<Integer> again = new ArrayList<>();
		float againAt;
		/** How many chunks' columns the pass has, and their tops' colours summed (r, g, b, columns). */
		int held;
		final long[] sum = new long[4];
		int never;

		Land(int ccx, int ccz, List<UlGeo.Chunk> real) {
			this.ccx = ccx;
			this.ccz = ccz;
			this.real = real;
			for (int i = 0; i < real.size(); i++) {
				queue.add(i);
			}
		}

		/** An answer worked out: each chunk's columns handed to the pass (the stage's events, at `now`), or the chunk kept to ask again where it was not loaded. */
		void takeIn(Plan q, Columns.Answer a, int[] chunks, float now) {
			ShMats.Mat[] mats = new ShMats.Mat[a.palette().size()];
			for (int k = 0; k < mats.length; k++) {
				mats[k] = ShMats.material(a.palette().get(k));
			}
			int per = a.per();
			int[] stack = new int[per];
			for (int k = 0; k < chunks.length; k++) {
				UlGeo.Chunk c = real.get(chunks[k]);
				// (gone already: it is falling as a plain prism, and stays one)
				if (c.t() <= now) {
					never++;
					continue;
				}
				boolean all = true;
				for (int col = k * 256; col < (k + 1) * 256; col++) {
					if (!a.known(col)) {
						all = false;
						break;
					}
				}
				if (!all) {
					again.add(chunks[k]);
					continue;
				}
				int[] tints = a.tintsAt(k * 256 + 136);
				int grass = tints[0], foliage = tints[1];
				int[] w = new int[ULF_CHUNK];
				w[1] = tint565(grass) | tint565(foliage) << 16;
				int top = 0;
				for (int col = k * 256, n = 2; col < (k + 1) * 256; col++, n++) {
					for (int j = 0; j < per; j++) {
						stack[j] = a.block(col, j);
					}
					int word = col(stack, a.surface(col), a.below(), mats);
					top = Math.max(top, word & 511);
					int[] rgb = topRgb((word >>> 14) & 63, grass, foliage);
					for (int x = 0; x < 3; x++) {
						sum[x] += rgb[x];
					}
					sum[3]++;
					w[n] = word;
				}
				w[0] = top;
				int at = ULF_COLS + held * ULF_CHUNK;
				held++;
				q.act(now, new Plan.Words(at, w));
				int s = slot(c.i(), c.j());
				if (s >= 0) {
					q.act(now, new Plan.Words(s, new int[] {at}));
				}
			}
			if (sum[3] > 0) {
				int r = (int) (sum[0] / sum[3]), g = (int) (sum[1] / sum[3]), b = (int) (sum[2] / sum[3]);
				q.act(now, new Plan.Words(UL_LAND + 1, new int[] {r | g << 8 | b << 16 | 0xFF << 24, held}));
			}
		}

		/** The columns of `chunks`, a chunk after another, x then z. */
		int[] columns(List<Integer> chunks) {
			int[] xz = new int[chunks.size() * 512];
			int o = 0;
			for (int ci : chunks) {
				int x0 = (ccx + real.get(ci).i()) * 16, z0 = (ccz + real.get(ci).j()) * 16;
				for (int k = 0; k < 256; k++) {
					xz[o++] = x0 + k % 16;
					xz[o++] = z0 + k / 16;
				}
			}
			return xz;
		}
	}

	/** A stage a tick while there is land to read: the oldest answer in is worked out, and the next chunks asked about. */
	private static void step(Plan q, Land l, float at) {
		float now = Math.max(at, Plan.clock);
		Object[] front = l.flight.peekFirst();
		if (front != null) {
			Columns.Answer a = Columns.take((Integer) front[0]);
			if (a != null) {
				l.flight.pollFirst();
				l.takeIn(q, a, (int[]) front[1], now);
			}
		}
		if (now >= LAND_BY) {
			// (what has not come by now is left: those chunks fall as plain prisms)
			int left = l.queue.size() + l.again.size();
			for (Object[] f : l.flight) {
				left += ((int[]) f[1]).length;
				Columns.forget((Integer) f[0]);
			}
			l.flight.clear();
			l.queue.clear();
			l.again.clear();
			l.never += left;
		} else if (l.flight.size() < IN_FLIGHT) {
			if (l.queue.isEmpty() && !l.again.isEmpty() && now >= l.againAt) {
				l.queue.addAll(l.again);
				l.again = new ArrayList<>();
				l.againAt = now + AGAIN;
			}
			List<Integer> chunks = new ArrayList<>();
			while (chunks.size() < GROUP && !l.queue.isEmpty()) {
				int ci = l.queue.pollFirst();
				if (l.real.get(ci).t() > now + ASK_BY) {
					chunks.add(ci);
				} else {
					l.never++;
				}
			}
			if (!chunks.isEmpty()) {
				int tag = Columns.newTag();
				q.act(now, new Plan.Read(tag, l.columns(chunks), READ_BELOW, 0));
				l.flight.addLast(new Object[] {tag, chunks.stream().mapToInt(Integer::intValue).toArray()});
			}
		}
		if (l.queue.isEmpty() && l.flight.isEmpty() && l.again.isEmpty()) {
			if (l.never > 0) {
				dev.orbital.Log.detail(OrbitalMod.LOGGER, "unloading: {} chunks' columns never loaded; they fall as plain prisms", l.never);
			}
			return;
		}
		// (the next: a tick on while an answer is awaited or more is to ask, else when the chunks not loaded are asked again)
		float next = l.flight.isEmpty() && l.queue.isEmpty() ? Math.min(Math.max(l.againAt, now + 0.05f), LAND_BY) : now + 0.05f;
		q.later(next, p -> step(p, l, next));
	}

	/**
	 * The chunks whose columns are read, in the order they go: the real ones (`real`) and the far land's single chunks round them
	 * (every chunk that goes by itself and is no real one: out to where the far land goes in squares, some 14 chunks from the last).
	 * Those are never taken out of the world, but they fall in the picture a chunk at a time right beside the real ones, and are
	 * drawn as they are: by their own columns. One whose columns never come is still drawn from the picture.
	 */
	static List<UlGeo.Chunk> read(int seed, List<UlGeo.Chunk> real) {
		List<UlGeo.Chunk> out = new ArrayList<>(real);
		for (int j = -ULF_R0; j <= ULF_R0; j++) {
			for (int i = -ULF_R0; i <= ULF_R0; i++) {
				if (!(i == 0 && j == 0) && UlGeo.ulTile(i, j, 0).l() == 0) {
					UlGeo.When w = UlGeo.ulWhen(i, j, seed);
					if (!w.real()) {
						out.add(new UlGeo.Chunk(i, j, w.out()));
					}
				}
			}
		}
		out.sort((a, b) -> Float.compare(a.t(), b.t()));
		return out;
	}

	/**
	 * Its part of the plan: (`ccx`, `ccz`) the last chunk's index, `real` the real chunks in the order they go. With the terrain off
	 * the chunks are not deleted, but the pass still draws them falling, so the land is read either way.
	 */
	static void plan(Plan p, int ccx, int ccz, int seed, List<UlGeo.Chunk> real, boolean terrain) {
		List<UlGeo.Chunk> all = read(seed, real);
		// (on the tick after it fires, with the pass's own table: the directories; then the land, a stage a tick)
		p.later(0.05f, q -> {
			int[] d = dirs(seed, terrain);
			int[] w = new int[ULF_D0 - UL_LAND + d.length + 1];
			w[0] = ULF_MAGIC;
			int[] mats = mats();
			System.arraycopy(mats, 0, w, ULF_MAT - UL_LAND, mats.length);
			// (then the directories, and a word past them, so the pass sees a table that long)
			System.arraycopy(d, 0, w, ULF_D0 - UL_LAND, d.length);
			q.act(0.05f, new Plan.Words(UL_LAND, w));
			Land land = new Land(ccx, ccz, all);
			q.later(0.1f, s -> step(s, land, 0.1f));
		});
	}
}
