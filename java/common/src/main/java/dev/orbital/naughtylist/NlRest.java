package dev.orbital.naughtylist;

import static dev.orbital.util.RustMath.mh;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.land.Land;
import dev.orbital.util.RustMath;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The big debris come to rest: each piece's height worked out on the land as the blast will leave it and sent before the blast, so the
 * client flies it down to exactly there; and its blocks laid on the tick it lands, bedded in the ground, in the very pose it lands in.
 */
final class NlRest {
	final List<NlDebris.Piece> pieces;
	/** Where each piece's model's y = 0 comes to rest, from the target's ground (NaN: it may not land). */
	final float[] rest;
	private final NlGround g;
	private final int seed;

	NlRest(NlGround g, NlGeo geo) {
		this.g = g;
		seed = geo.seed;
		pieces = NlDebris.pieces(geo);
		rest = new float[pieces.size()];
		Arrays.fill(rest, Float.NaN);
	}

	/** The blocks a piece is made of as it lies: world x, z, blocks over its rest, and what. */
	private record Laid(int x, int z, int y, String block) {}

	private Laid[] laid(NlDebris.Piece p) {
		int ox = g.bx + (int) Math.floor(p.x1()), oz = g.bz + (int) Math.floor(p.z1());
		Laid[] out = new Laid[p.model().voxels.size()];
		for (int i = 0; i < out.length; i++) {
			NlModel.Vox v = p.model().voxels.get(i);
			int[] d = p.laid(v.x(), v.y(), v.z());
			out[i] = new Laid(ox + d[0], oz + d[2], d[1], v.block());
		}
		return out;
	}

	private static Map<Long, Integer> lowest(Laid[] l) {
		Map<Long, Integer> low = new HashMap<>();
		for (Laid v : l) {
			low.merge(RustMath.key(v.x, v.z), v.y, Math::min);
		}
		return low;
	}

	/** Every piece's rest worked out (a few at a time: `from` to `to`), its ground kept clear of what else is laid. */
	void settle(NlBlast blast, int from, int to) {
		for (int i = from; i < Math.min(to, rest.length); i++) {
			NlDebris.Piece p = pieces.get(i);
			Map<Long, Integer> low = lowest(laid(p));
			int[] h = new int[low.size()];
			int n = 0;
			boolean ok = true;
			for (Map.Entry<Long, Integer> e : low.entrySet()) {
				int x = NlGround.keyX(e.getKey()), z = NlGround.keyZ(e.getKey());
				Land.Column c = g.at(x, z);
				if (c == null || c.fluid || g.has(x, z, NlGround.STANDS) || g.fromPlayer(x, z) < 6
						|| c.trunk == 0 && c.leaves == Land.NO_LEAVES && c.top > c.g + 2 && Math.hypot(x - g.bx, z - g.bz) > NlClock.FLAT) {
					ok = false;
					break;
				}
				if (e.getValue() <= 1) {
					h[n++] = blast.after(x, z) + 1 - e.getValue();
				}
			}
			if (!ok || n == 0) {
				continue;
			}
			Arrays.sort(h, 0, n);
			if (h[n - 1] - h[0] > 9) {
				continue;
			}
			// (most of its foot on the ground, sunk in it a block; a cane driven in where it stands)
			int sink = p.kind() == NlDebris.Kind.CANE && !p.lies() ? 3 : 1;
			int y = Math.max(h[(int) ((n - 1) * 0.6)] - sink, h[n - 1] - 4 - sink);
			rest[i] = y - (g.by + 1);
			for (long k : low.keySet()) {
				g.mark(NlGround.keyX(k), NlGround.keyZ(k), NlGround.STANDS);
			}
		}
	}

	void send(Plan q, float now) {
		q.act(now, new Plan.Words(NlWords.REST, RustMath.bits(rest)));
		q.act(now + 0.05f, new Plan.Words(NlWords.RESTED, RustMath.bits(new float[] {1})));
	}

	/** Piece `i` laid down, on the tick it lands. */
	void lay(Plan q, NlDig dig, int i) {
		if (Float.isNaN(rest[i])) {
			return;
		}
		NlDebris.Piece p = pieces.get(i);
		Blocks b = new Blocks();
		b.landing = p.t1();
		b.urgent = true;
		b.clearOfPlayer = true;
		bed(b, g, dig, laid(p), g.by + 1 + (int) rest[i], seed);
		q.act(p.t1(), new Plan.Edit(b));
	}

	/** The ground under what comes down at `y0` made to fit: what stood there crushed, the hollows under it packed, a little earth pushed up round it. */
	private static void bed(Blocks b, NlGround g, NlDig dig, Laid[] l, int y0, int seed) {
		Map<Long, Integer> low = lowest(l);
		Map<Long, Integer> pack = new HashMap<>();
		for (Map.Entry<Long, Integer> e : low.entrySet()) {
			int x = NlGround.keyX(e.getKey()), z = NlGround.keyZ(e.getKey());
			Land.Column c = g.at(x, z);
			if (c.trunk > 0) {
				dig.sweep(b, x, z, c, 0);
			}
			if (c.top > c.g) {
				b.run(x, z, c.g + 1, c.top, "minecraft:air");
				NlGround.bare(c);
			}
			if (e.getValue() <= 1 && c.g + 1 < y0 + e.getValue()) {
				pack.put(e.getKey(), y0 + e.getValue() - 1);
			}
		}
		for (Map.Entry<Long, Integer> e : pack.entrySet()) {
			int x = NlGround.keyX(e.getKey()), z = NlGround.keyZ(e.getKey());
			earth(b, g, x, z, e.getValue(), seed);
			for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
				Land.Column c = g.at(x + d[0], z + d[1]);
				if (c == null || c.fluid || low.containsKey(RustMath.key(x + d[0], z + d[1])) || g.has(x + d[0], z + d[1], NlGround.STANDS | NlGround.CUT)) {
					continue;
				}
				int to = e.getValue() - 1 - (int) (mh(x * 31 + z * 17 + d[0], seed, 0x471) * 1.6);
				if (to > c.g) {
					if (c.top > c.g) {
						b.run(x + d[0], z + d[1], c.g + 1, c.top, "minecraft:air");
						NlGround.bare(c);
					}
					earth(b, g, x + d[0], z + d[1], to, seed);
				}
			}
		}
		dig.strip(b);
		for (Laid v : l) {
			b.run(v.x, v.z, y0 + v.y, y0 + v.y, v.block);
			Land.Column c = g.at(v.x, v.z);
			c.top = Math.max(c.top, y0 + v.y);
			g.mark(v.x, v.z, NlGround.STANDS);
		}
	}

	private static void earth(Blocks b, NlGround g, int x, int z, int to, int seed) {
		Land.Column c = g.at(x, z);
		g.before(x, z);
		for (int y = c.g + 1; y <= to; y++) {
			b.run(x, z, y, y, NlCraters.thrown(x, y, z, seed));
		}
		c.g = Math.max(c.g, to);
		c.top = c.g;
		c.ground = 0;
	}

	/** The one that did not go off: laid whole on the land as it lands, where the client flew it to. */
	static void dud(Plan q, NlGround g, NlDig dig, NlGeo geo) {
		double[] at = geo.lands(NlClock.DUD);
		int ox = g.bx + (int) Math.floor(at[0] + 0.5), oz = g.bz + (int) Math.floor(at[1] + 0.5);
		Land.Column c = g.at(ox, oz);
		if (c == null || c.fluid) {
			return;
		}
		NlModel m = NlCast.dud();
		Laid[] l = new Laid[m.voxels.size()];
		for (int i = 0; i < l.length; i++) {
			NlModel.Vox v = m.voxels.get(i);
			// (coal inside)
			boolean in = Math.abs(v.x()) <= 1 && Math.abs(v.z()) <= 1 && v.y() >= 1 && v.y() <= 2;
			l[i] = new Laid(ox + v.x(), oz + v.z(), v.y(), in ? "minecraft:coal_block" : v.block());
		}
		for (long k : lowest(l).keySet()) {
			Land.Column u = g.at(NlGround.keyX(k), NlGround.keyZ(k));
			if (u == null || u.fluid) {
				return;
			}
		}
		// (as high as the plan told the client it stands: the ground there as it was)
		int y = g.before(ox, oz) + 1;
		float t = NlClock.THROWS[NlClock.DUD][1];
		Blocks b = new Blocks();
		b.landing = t;
		b.urgent = true;
		b.clearOfPlayer = true;
		bed(b, g, dig, l, y, geo.seed);
		q.act(t, new Plan.Edit(b));
	}
}
