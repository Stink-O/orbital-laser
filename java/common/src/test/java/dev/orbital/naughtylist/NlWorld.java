package dev.orbital.naughtylist;

import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.vnoise;

import dev.orbital.Blocks;
import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * A made-up land in blocks that a plan is played on: it answers the plan's reads and surveys from what stands there at that moment and
 * makes its edits in order, so what is left can be looked at (tools/nlview/land.sh) and checked block by block (NlLandTest).
 */
final class NlWorld {
	enum Land { FLAT, FOREST, HILLS, WATER }

	static final int BY = 72, Y0 = -8, H = 176;
	final int bx, bz, half, w;
	final short[] v;
	final List<String> names = new ArrayList<>();
	private final Map<String, Integer> ids = new HashMap<>();
	final Land kind;
	final double[] me;
	final List<String> problems = new ArrayList<>();
	/** What a stage cost at its dearest, and all of them (ms); the most blocks and chunks changed in one tick; commands. */
	double worst, total;
	float worstAt;
	final Map<Integer, Integer> blocksAt = new HashMap<>();
	final Map<Integer, java.util.Set<Long>> chunksAt = new HashMap<>();
	final Map<Integer, float[]> words = new HashMap<>();
	final List<Plan.Ev> commands = new ArrayList<>();
	private final PriorityQueue<Entry> queue = new PriorityQueue<>((a, b) -> a.tick != b.tick ? Integer.compare(a.tick, b.tick) : Long.compare(a.n, b.n));
	private long count;
	/** Looks at every edit as it is made. */
	java.util.function.BiConsumer<Float, Blocks> watch = (t, b) -> { };

	private record Entry(int tick, long n, Plan.Ev ev) {}

	NlWorld(Land kind, int bx, int bz, int half, double[] me) {
		this.kind = kind;
		this.bx = bx;
		this.bz = bz;
		this.half = half;
		this.me = me;
		w = 2 * half + 1;
		v = new short[w * w * H];
		id("minecraft:air");
		for (int z = -half; z <= half; z++) {
			for (int x = -half; x <= half; x++) {
				column(x, z);
			}
		}
		for (int z = -half; z <= half; z++) {
			for (int x = -half; x <= half; x++) {
				tree(x, z);
			}
		}
	}

	int id(String name) {
		return ids.computeIfAbsent(name, k -> {
			names.add(k);
			return names.size() - 1;
		});
	}

	int height(int x, int z) {
		double h = switch (kind) {
			case FLAT, FOREST -> 0;
			case HILLS -> 46 * (vnoise(x, z, 130, 11) - vnoise(0, 0, 130, 11)) + 16 * (vnoise(x, z, 41, 12) - vnoise(0, 0, 41, 12)) + 3 * (vnoise(x, z, 13, 13) - vnoise(0, 0, 13, 13));
			case WATER -> 34 * (vnoise(x, z, 100, 21) - vnoise(0, 0, 100, 21)) + 6 * (vnoise(x, z, 23, 22) - vnoise(0, 0, 23, 22));
		};
		return Math.max(Y0 + 24, Math.min(BY + 60, BY + (int) Math.round(h)));
	}

	private int sea() {
		return kind == Land.FLAT || kind == Land.FOREST ? Integer.MIN_VALUE : BY - 5;
	}

	private String natural(int x, int y, int z, int h) {
		if (y > h) {
			return y <= sea() ? "minecraft:water" : "minecraft:air";
		}
		// (pools of water and lava in the ground, for the digs to bare)
		if (y < h - 3 && vnoise(x + y * 1.3, z - y * 0.9, 9, 31) > 0.8) {
			return vnoise(x, z, 60, 32) > 0.55 ? "minecraft:lava" : "minecraft:water";
		}
		return y == h ? h < sea() + 1 ? "minecraft:sand" : "minecraft:grass_block" : y > h - 4 ? "minecraft:dirt" : "minecraft:stone";
	}

	private void column(int x, int z) {
		int h = height(x, z);
		for (int y = Y0; y <= Math.max(h, sea()); y++) {
			v[at(x, y, z)] = (short) id(natural(x, y, z, h));
		}
		if (h >= sea() + 1 && mh(x * 31 + z * 17, 5, 41) < 0.1) {
			v[at(x, h + 1, z)] = (short) id("minecraft:short_grass");
		}
	}

	private boolean trunk(int x, int z) {
		double much = switch (kind) {
			case FLAT -> 0;
			case FOREST -> 0.55;
			default -> 0.75 * Math.max(0, vnoise(x, z, 90, 51) - 0.35);
		};
		int cx = Math.floorDiv(x, 6), cz = Math.floorDiv(z, 6);
		return mh(cx * 131 + cz * 71, 6, 52) < much && x == cx * 6 + 1 + (int) (4 * mh(cx * 131 + cz * 71, 6, 53)) && z == cz * 6 + 1 + (int) (4 * mh(cx * 131 + cz * 71, 6, 54)) && height(x, z) > sea();
	}

	private void tree(int x, int z) {
		if (!trunk(x, z)) {
			return;
		}
		int h = height(x, z), wood = vnoise(x, z, 60, 55) > 0.5 ? 1 : 0, tall = (wood == 1 ? 8 : 5) + (int) (4 * mh(x * 31 + z * 17, 6, 56));
		String log = wood == 1 ? "minecraft:spruce_log" : "minecraft:oak_log", leaf = wood == 1 ? "minecraft:spruce_leaves" : "minecraft:oak_leaves";
		for (int y = 1; y <= tall + 1; y++) {
			double r = wood == 1 ? y < 3 ? 0 : (tall + 2 - y) * 0.32 + (y % 2) * 0.9 : y < tall - 2 ? 0 : y > tall ? 1.2 : 2.4;
			for (int dx = -3; dx <= 3; dx++) {
				for (int dz = -3; dz <= 3; dz++) {
					if (Math.hypot(dx, dz) <= r && in(x + dx, z + dz) && v[at(x + dx, h + y, z + dz)] == 0) {
						v[at(x + dx, h + y, z + dz)] = (short) id(leaf);
					}
				}
			}
			if (y <= tall) {
				v[at(x, h + y, z)] = (short) id(log);
			}
		}
	}

	/** The index of the block at (x, z) from the target's block and world height y. */
	int at(int x, int y, int z) {
		return ((z + half) * w + x + half) * H + y - Y0;
	}

	boolean in(int x, int z) {
		return Math.abs(x) <= half && Math.abs(z) <= half;
	}

	String get(int x, int y, int z) {
		return y < Y0 ? "minecraft:stone" : y >= Y0 + H || !in(x, z) ? "minecraft:air" : names.get(v[at(x, y, z)]);
	}

	/** First free block over the highest one at (x, z) that isn't nothing (or leaves, when `past` leaves are looked through). */
	int top(int x, int z, boolean past) {
		if (!in(x, z)) {
			return Math.max(height(x, z), sea()) + 1;
		}
		for (int y = Y0 + H - 1; y >= Y0; y--) {
			String n = names.get(v[at(x, y, z)]);
			if (!n.equals("minecraft:air") && !(past && (n.contains("_leaves") || !solid(n) && !n.contains("water") && !n.contains("lava")))) {
				return y + 1;
			}
		}
		return Y0;
	}

	/** Blocks that take up their whole place (what a thing can rest on; the sort the game counts as blocking). */
	static boolean solid(String n) {
		return !n.equals("minecraft:air") && !n.contains("water") && !n.contains("lava") && !n.contains("short_grass") && !n.contains("carpet") && !n.contains("snow[") && !n.contains(":fire");
	}

	private static boolean matches(String is, String only) {
		String a = is.contains("[") ? is.substring(0, is.indexOf('[')) : is;
		return only.contains("[") ? is.equals(only) : only.equals("#minecraft:leaves") ? a.endsWith("_leaves") : a.equals(only);
	}

	void edit(float t, Blocks b) {
		watch.accept(t, b);
		int tick = (int) Math.ceil(t / 0.05f - 1e-3);
		int n = 0;
		java.util.Set<Long> chunks = chunksAt.computeIfAbsent(tick, k -> new java.util.HashSet<>());
		Map<Long, Integer> base = new HashMap<>();
		for (Blocks.Run r : b.runs) {
			if (r.surface()) {
				base.putIfAbsent(dev.orbital.util.RustMath.key(r.x() - bx, r.z() - bz), top(r.x() - bx, r.z() - bz, true));
			}
		}
		for (Blocks.Run r : b.runs) {
			int x = r.x() - bx, z = r.z() - bz;
			String name = b.palette.get(r.block());
			short k = (short) id(name);
			int y0 = r.surface() ? base.get(dev.orbital.util.RustMath.key(x, z)) + r.y() : r.y();
			n += r.height();
			chunks.add(dev.orbital.util.RustMath.key(r.x() >> 4, r.z() >> 4));
			if (!in(x, z)) {
				continue;
			}
			for (int y = y0; y < y0 + r.height(); y++) {
				if (y < Y0 || y >= Y0 + H) {
					if (problems.size() < 20) {
						problems.add(t + " s: a block at y " + y + ": " + name);
					}
					continue;
				}
				if (b.clearOfPlayer && Math.abs(x - Math.floor(me[0] + 0.5)) < 1 && Math.abs(z - Math.floor(me[2] + 0.5)) < 1 && y > BY + me[1] && y <= BY + me[1] + 3) {
					continue;
				}
				int i = at(x, y, z);
				if (r.only() < 0 || matches(names.get(v[i]), b.filters.get(r.only()))) {
					v[i] = k;
				}
			}
		}
		blocksAt.merge(tick, n, Integer::sum);
		if (b.made != null) {
			made.add(b.made);
			if (!stuck) {
				made.forEach(Runnable::run);
				made.clear();
			}
		}
	}

	/** Whether the edits' word that they are in is held back (the world far behind), and what waits. */
	boolean stuck;
	private final List<Runnable> made = new ArrayList<>();

	private Columns.Answer read(Plan.Read r) {
		int n = r.xz().length / 2, per = r.below() + r.above();
		short[] out = new short[n * per];
		int[] bases = new int[n];
		for (int i = 0; i < n; i++) {
			int x = r.xz()[2 * i] - bx, z = r.xz()[2 * i + 1] - bz;
			bases[i] = top(x, z, false);
			int h = in(x, z) ? 0 : height(x, z);
			for (int j = 0; j < per; j++) {
				int y = bases[i] - r.below() + j;
				out[i * per + j] = y < Y0 || y >= Y0 + H ? (short) id(y < Y0 ? "minecraft:stone" : "minecraft:air") : in(x, z) ? v[at(x, y, z)] : (short) id(natural(x, y, z, h));
			}
		}
		return new Columns.Answer(r.xz(), new ArrayList<>(names), bases, out, per, r.below());
	}

	NlGeo geo;

	/** The strike's land work started from `seed`; `play` runs it. */
	NlWorld start(float seed) {
		Columns.clear();
		geo = new NlGeo(seed, me, null);
		Plan p = new Plan(Laser.NAUGHTY_LIST, new Rng(5), bx, BY, bz);
		NlLand.schedule(p, Laser.NAUGHTY_LIST, geo);
		add(p.ev);
		return this;
	}

	private void add(List<Plan.Ev> ev) {
		for (Plan.Ev e : ev) {
			queue.add(new Entry((int) Math.ceil(e.t() / 0.05f - 1e-3), count++, e));
		}
	}

	/** Every event up to strike second `until`. */
	NlWorld play(float until) {
		while (!queue.isEmpty() && queue.peek().tick <= until / 0.05f + 1e-3) {
			Entry e = queue.poll();
			Plan.Ev ev = e.ev;
			if (ev.job() != null) {
				long t0 = System.nanoTime();
				List<Plan.Ev> more = ev.job().get();
				double ms = (System.nanoTime() - t0) / 1e6;
				total += ms;
				if (ms > worst && ev.t() > 3) {
					worst = ms;
					worstAt = ev.t();
				}
				for (Plan.Ev m : more) {
					if (m.t() < ev.t() - 0.051f && problems.size() < 20) {
						problems.add("at " + ev.t() + " s something is due at " + m.t());
					}
				}
				add(more);
			} else if (ev.cmd() != null) {
				commands.add(ev);
			} else if (ev.act() instanceof Plan.Edit x) {
				edit(ev.t(), x.blocks());
			} else if (ev.act() instanceof Plan.Read x) {
				Columns.testAnswer(x.tag(), read(x));
			} else if (ev.act() instanceof Plan.Survey x) {
				int[] y = new int[x.xz().length / 2];
				for (int i = 0; i < y.length; i++) {
					y[i] = top(x.xz()[2 * i] - bx, x.xz()[2 * i + 1] - bz, true);
				}
				Columns.testGround(x.tag(), y);
			} else if (ev.act() instanceof Plan.Words x) {
				float[] f = new float[x.words().length];
				for (int i = 0; i < f.length; i++) {
					f[i] = Float.intBitsToFloat(x.words()[i]);
				}
				words.put(x.index(), f);
			}
		}
		return this;
	}
}
