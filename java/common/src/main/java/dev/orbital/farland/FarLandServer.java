package dev.orbital.farland;

import dev.orbital.OrbitalMod;
import dev.orbital.ServerRules;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;

/**
 * Makes the far land's field for a client that asks (FarLandNet.Ask), the port's own: for players without Distant Horizons, a coarse
 * land past their render distance while a strike is drawn (client/farland draws it).
 *
 * <p>Each sample (FarField's layout, round the player on a 64-block grid) is the land's top where the cell's middle is: from the chunk
 * there if the server has it loaded now (its MOTION_BLOCKING heightmap and top block: trees, buildings and a strike's crater as they
 * stand), else from the world generator's own surface (`ChunkGenerator.getBaseHeight`, OCEAN_FLOOR_WG, which generates nothing) and
 * biome, with trees guessed from the biome (FarPalette). Nothing is made inside the viewer's render distance less three chunks: the
 * client draws its own chunks there.
 *
 * <p>Where it runs: the loaded chunks are read on the server thread, at most {@link #TICK_NS} a tick; the generator's samples on
 * {@link #THREADS} background threads of their own (low priority), in tasks of {@link #TASK} samples; the packing and deflating on
 * one of those. A field made for one place is kept a few minutes for anyone else asking there (its generator part: the loaded part is
 * read again). `-Dorbital.farland.server=off` answers nobody.
 */
public final class FarLandServer {
	private FarLandServer() {}

	static final boolean ON = !"off".equals(System.getProperty("orbital.farland.server"));
	static final long TICK_NS = 3_000_000L;
	static final int THREADS = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 4));
	static final int TASK = 2048;
	private static final long KEEP_NS = 300_000_000_000L, ASK_GAP_NS = 2_000_000_000L;
	/** The most fields at once (every kind). */
	private static final int MAX_JOBS = 8;

	private static ExecutorService pool;
	private static final int[][] ORDER = FarField.order();
	private static final Map<String, Job> JOBS = new LinkedHashMap<>();
	private static final Map<String, Gen> KEPT = new LinkedHashMap<>();
	private static final Map<UUID, Long> LAST_ASK = new HashMap<>();
	/** [follow] What keeps FAR LAND: ALWAYS from swamping the server (FarLimit): one field in flight a player, a gap between asks, a cap at once. */
	private static final FarLimit LIMIT = new FarLimit(FarLimit.GAP_NS);

	/** A field's generator part (and what was read from the loaded chunks), kept for the next asker at the same place, and, as the cells line up, near it. */
	private record Gen(byte[] raw, long madeNs, String dim, int cx, int cz) {}

	private record Who(ServerPlayer player, int strike) {}

	/** An ask for the land as a strike leaves it, held until that strike's land is done (holdLand), by the strike's id. */
	private record Wait(ServerPlayer player, int rd, boolean follow) {}

	private static final Map<Integer, List<Wait>> WAITING = new HashMap<>();
	/** The longest a strike's land is held for its far land to be read (a job's loaded chunks are read in a few ticks). */
	private static final long HOLD_MOST_NS = 10_000_000_000L;

	/** One field being made. */
	private static final class Job {
		final String key, dim;
		final ServerLevel level;
		final int cx, cz, rd, sea;
		/** A field to be followed (FarFollow.hole: a smaller hole), and the hole's radius (blocks). */
		final boolean follow;
		final int hole;
		/** The field kept nearby whose samples at the same places (FarField.map) are taken, not made again (null: none), and how many were. */
		Gen near;
		final AtomicInteger reusedCount = new AtomicInteger();
		final List<Who> who = new ArrayList<>();
		final byte[] gen = new byte[FarField.samples() * FarField.BYTES];
		final byte[] real = new byte[FarField.samples() * FarField.BYTES];
		final boolean[] isReal = new boolean[FarField.samples()];
		final boolean[] skip = new boolean[FarField.samples()];
		final AtomicInteger tasksLeft = new AtomicInteger();
		final AtomicLong genNs = new AtomicLong();
		/** The generator's surface at the lattice points the fine levels' samples are laid between (LATTICE), made once a point. */
		final java.util.concurrent.ConcurrentHashMap<Long, Integer> lattice = new java.util.concurrent.ConcurrentHashMap<>();
		final AtomicInteger exact = new AtomicInteger();
		volatile boolean genDone;
		boolean genStarted;
		int genCount;
		volatile byte[] packed;
		volatile byte[] merged;
		volatile boolean failed;
		int realAt;
		int realCount;
		/** The strike whose land waits for this job's loaded chunks to be read (holdLand; 0 none), and since when. */
		int holds;
		long holdNs;
		long realNs;
		int realTicks;
		boolean packing;
		long startNs = System.nanoTime();
		long packNs;
		int rawBytes;

		Job(String key, ServerLevel level, int cx, int cz, int rd, boolean follow) {
			this.key = key;
			this.dim = level.dimension().identifier().toString();
			this.level = level;
			this.cx = cx;
			this.cz = cz;
			this.rd = rd;
			this.follow = follow;
			this.sea = level.getChunkSource().getGenerator().getSeaLevel();
			float in = FarFollow.hole(rd, follow);
			this.hole = (int) in;
			for (int n = 0; n < ORDER.length; n++) {
				double x = FarField.centre(cx, ORDER[n][0], ORDER[n][1]) - cx, z = FarField.centre(cz, ORDER[n][0], ORDER[n][2]) - cz;
				skip[n] = x * x + z * z < in * in;
			}
		}
	}

	/** A client asks for a field (the server thread). */
	static void ask(FarLandNet.Ask a, ServerPlayer p) {
		if (!ON || p == null || p.isRemoved()) {
			return;
		}
		long now = System.nanoTime();
		boolean followAsk = a.laser() == FarFollow.FOLLOW;
		// (the land as a strike leaves it is asked once a strike, right after the strike's own ask: not held to the gap)
		boolean leaves = a.laser() >= FarLandNet.REFRESH && a.laser() < FarLandNet.REFRESH_NOW;
		if (!followAsk && !leaves) {
			Long last = LAST_ASK.get(p.getUUID());
			if (last != null && now - last < ASK_GAP_NS) {
				return; // (one ask every 2 s a player at most)
			}
			LAST_ASK.put(p.getUUID(), now);
		}
		ServerLevel level = p.level();
		boolean sky = level.dimensionType().hasSkyLight() && !level.dimensionType().hasCeiling();
		if (!followAsk && !sky) {
			return; // (no far land to see under a ceiling)
		}
		// (the land as a strike leaves it: held until that strike's land is done, then made while it is still loaded (holdLand); a strike
		// already past that, or gone, has it made now, as before)
		if (leaves && dev.orbital.Strike.farLandOpen(a.strike())) {
			WAITING.computeIfAbsent(a.strike(), k -> new ArrayList<>()).add(new Wait(p, a.rd(), a.follow()));
			dev.orbital.Log.detail(OrbitalMod.LOGGER, "farland: {} asked for the land as strike {} leaves it (laser {}): made once its land is done",
					p.getName().getString(), a.strike(), a.laser() - FarLandNet.REFRESH);
			return;
		}
		int rd = Math.max(2, Math.min(64, a.rd()));
		int cx = FarField.middle(p.getX()), cz = FarField.middle(p.getZ());
		boolean follow = a.follow();
		String key = level.dimension().identifier() + " " + cx + " " + cz + " " + rd + (follow ? " f" : "");
		Job j = JOBS.get(key);
		if (followAsk) {
			// [follow] FAR LAND: ALWAYS: one field in flight a player, a gap between asks, a cap on the server (FarLimit); what it
			// won't make it answers with an empty field, so the client leaves it a while
			FarLimit.Verdict v = LIMIT.check(p.getUUID(), now, hasFollowJob(p), j != null, followJobs(), ServerRules.farLandMaxFields());
			if (v == FarLimit.Verdict.TOO_SOON || v == FarLimit.Verdict.BUSY) {
				return;
			}
			LIMIT.took(p.getUUID(), now);
			if (v == FarLimit.Verdict.CAPPED || !ServerRules.farLandAlways() || !sky || j == null && JOBS.size() >= MAX_JOBS) {
				dev.orbital.Log.detail(OrbitalMod.LOGGER, "farland: {}'s ask to follow was refused ({})", p.getName().getString(),
						!ServerRules.farLandAlways() ? "farland.always is off" : !sky ? "this dimension has no sky" : v == FarLimit.Verdict.CAPPED ? "at the cap of "
								+ ServerRules.farLandMaxFields() + " fields at once" : "enough fields at once");
				refuse(p, a, rd, v == FarLimit.Verdict.CAPPED || ServerRules.farLandAlways() && sky ? FarLandNet.Field.REFUSED_BUSY : FarLandNet.Field.REFUSED_NO);
				return;
			}
		}
		if (j == null) {
			if (JOBS.size() >= MAX_JOBS) {
				return; // (enough at once: the asker goes without)
			}
			j = new Job(key, level, cx, cz, rd, follow);
			JOBS.put(key, j);
			start(j);
		}
		j.who.add(new Who(p, a.strike()));
		dev.orbital.Log.detail(OrbitalMod.LOGGER, "farland: {} asked for far land round {} {} (render distance {}, {}{})", p.getName().getString(), cx, cz, rd,
				a.laser() == FarFollow.FOLLOW ? "to follow them" : a.laser() < 0 ? "ahead of a strike" : a.laser() >= FarLandNet.REFRESH_NOW ? "again during strike "
						+ a.strike() + " (laser " + (a.laser() - FarLandNet.REFRESH_NOW) + ")" : leaves ? "as strike " + a.strike() + " left it (laser "
						+ (a.laser() - FarLandNet.REFRESH) + ")" : "strike " + a.strike() + " (laser " + a.laser() + ")", follow ? ", hole " + j.hole : "");
	}

	/**
	 * Strike `strike`'s land is done and about to be let go (`Strike.farLandHolds`: its early release, its plan's last removes or its
	 * end): the fields asked for as it would leave the land are begun now, round each asker where they stand, and its land is held (true)
	 * until their loaded chunks are read, a few ticks, {@link #HOLD_MOST_NS} at most. Until 2026-12-13 the client asked 3 s before the
	 * strike's clock ended, by its own clock: after the land was let go early (the Colossi's at ~26 s of 34: its statues were read from
	 * the generator, not there), or before the land was done on a server running behind. The server thread.
	 */
	public static boolean holdLand(int strike) {
		long now = System.nanoTime();
		List<Wait> ws = WAITING.remove(strike);
		if (ws != null && ON) {
			for (Wait w : ws) {
				ServerPlayer p = w.player();
				if (p.isRemoved() || p.connection == null) {
					continue;
				}
				ServerLevel level = p.level();
				int rd = Math.max(2, Math.min(64, w.rd()));
				int cx = FarField.middle(p.getX()), cz = FarField.middle(p.getZ());
				String key = level.dimension().identifier() + " " + cx + " " + cz + " " + rd + (w.follow() ? " f" : "") + " s" + strike;
				Job j = JOBS.get(key);
				if (j == null) {
					j = new Job(key, level, cx, cz, rd, w.follow());
					j.holds = strike;
					j.holdNs = now;
					JOBS.put(key, j);
					start(j);
				}
				j.who.add(new Who(p, strike));
				dev.orbital.Log.detail(OrbitalMod.LOGGER, "farland: strike {}'s land is done: the land as it left it made for {} round {} {} (render distance {})", strike,
						p.getName().getString(), cx, cz, rd);
			}
		}
		for (Job j : JOBS.values()) {
			if (j.holds == strike && j.realAt < ORDER.length && !j.failed && now - j.holdNs < HOLD_MOST_NS) {
				return true;
			}
		}
		return false;
	}

	/** An empty field: the server will make no far land for this ask (the client leaves it a while). */
	private static void refuse(ServerPlayer p, FarLandNet.Ask a, int rd, int why) {
		if (p.connection != null && dev.orbital.platform.Services.PLATFORM.canSend(p, FarLandNet.Field.TYPE)) {
			dev.orbital.platform.Services.PLATFORM.send(p, new FarLandNet.Field(a.strike(), 0, 0, 0, rd, why, new byte[0]));
		}
	}

	/** Whether a field being made for `p` is one to follow. */
	private static boolean hasFollowJob(ServerPlayer p) {
		for (Job j : JOBS.values()) {
			if (j.follow) {
				for (Who w : j.who) {
					if (w.player == p) {
						return true;
					}
				}
			}
		}
		return false;
	}

	/** How many fields being made are ones to follow. */
	private static int followJobs() {
		int n = 0;
		for (Job j : JOBS.values()) {
			n += j.follow ? 1 : 0;
		}
		return n;
	}

	/**
	 * The generator's part of a job: from the field kept for that place, or, failing that, as much as the same places in a field kept
	 * nearby (the same dimension, the middles on the same grid: FarField.map) have, or begun once the loaded chunks are read (tick).
	 * What a player walking on needs of a new field is mostly a strip at its edge.
	 */
	private static void start(Job j) {
		Gen kept = KEPT.get(j.key);
		long now = System.nanoTime();
		if (kept != null && now - kept.madeNs < KEEP_NS) {
			System.arraycopy(kept.raw, 0, j.gen, 0, j.gen.length);
			j.genDone = true;
			j.genStarted = true;
			return;
		}
		Gen near = null;
		long best = Long.MAX_VALUE;
		for (Gen g : KEPT.values()) {
			long dx = g.cx - j.cx, dz = g.cz - j.cz, d = dx * dx + dz * dz;
			if (now - g.madeNs < KEEP_NS && g.dim.equals(j.dim) && d < best) {
				near = g;
				best = d;
			}
		}
		// (its samples taken as the generator's tasks come to them, on their threads: not here, on the server's)
		j.near = near == null || best > 4L * FarField.reach() * FarField.reach() ? null : near;
	}

	private static void startGenerator(Job j) {
		j.genStarted = true;
		if (pool == null) {
			pool = Executors.newFixedThreadPool(THREADS, r -> {
				Thread t = new Thread(r, "orbital-farland");
				t.setDaemon(true);
				t.setPriority(Thread.MIN_PRIORITY);
				return t;
			});
		}
		ChunkGenerator gen = j.level.getChunkSource().getGenerator();
		RandomState rs = j.level.getChunkSource().randomState();
		int tasks = (ORDER.length + TASK - 1) / TASK;
		j.tasksLeft.set(tasks);
		for (int t = 0; t < tasks; t++) {
			int from = t * TASK, to = Math.min(ORDER.length, from + TASK);
			pool.execute(() -> {
				long t0 = System.nanoTime();
				try {
					BiomeResolver biomes = gen.getBiomeSource().createUncachedResolver(rs);
					Gen near = j.near;
					int[] same = near == null ? null : FarField.map(near.cx, near.cz, j.cx, j.cz, from, to);
					int took = 0;
					for (int n = from; n < to && !j.failed; n++) {
						if (j.skip[n] || j.isReal[n]) {
							FarField.none(j.gen, n); // (inside the render distance, or read from a loaded chunk)
							continue;
						}
						int o = same == null ? -1 : same[n - from];
						if (o >= 0 && FarField.height(near.raw, o) != FarField.NONE) {
							System.arraycopy(near.raw, o * FarField.BYTES, j.gen, n * FarField.BYTES, FarField.BYTES); // (made for a field nearby: the same place)
							took++;
							continue;
						}
						generated(j, gen, rs, biomes, n);
					}
					j.reusedCount.addAndGet(took);
				} catch (Throwable e) {
					if (!j.failed) {
						j.failed = true;
						OrbitalMod.LOGGER.warn("orbital: the far land could not be read from the world generator: none sent", e);
					}
				} finally {
					j.genNs.addAndGet(System.nanoTime() - t0);
					if (j.tasksLeft.decrementAndGet() == 0) {
						j.genDone = true;
					}
				}
			});
		}
	}

	/** A sample from the world generator (a background thread): its surface, its biome, and trees by the biome. */
	private static void generated(Job j, ChunkGenerator gen, RandomState rs, BiomeResolver biomes, int n) {
		int k = ORDER[n][0];
		int x = (int) Math.floor(FarField.centre(j.cx, k, ORDER[n][1])), z = (int) Math.floor(FarField.centre(j.cz, k, ORDER[n][2]));
		int floor = LATTICE && k < LATTICE_LEVELS ? latticeHeight(j, gen, rs, k, x, z) : baseHeight(j, gen, rs, k, x, z); // (the first air above the ground)
		int sea = j.sea;
		boolean water = floor < sea;
		int surface = water ? sea : floor;
		Holder<Biome> bh = biomes.getNoiseBiome(x >> 2, surface >> 2, z >> 2);
		Biome b = bh.value();
		String name = bh.unwrapKey().map(r -> r.identifier().getPath()).orElse("plains");
		if (water) {
			if (name.contains("frozen") && b.coldEnoughToSnow(new BlockPos(x, sea, z), sea)) {
				FarField.put(j.gen, n, sea - 1, FarPalette.top(FarPalette.Top.ICE), FarField.SNOW);
			} else {
				FarField.put(j.gen, n, sea - 1, FarPalette.water(b.getWaterColor(), sea - floor), FarField.WATER);
			}
			return;
		}
		int h = floor - 1;
		FarPalette.Top top = FarPalette.topOf(name);
		boolean snow = top == FarPalette.Top.SNOW || top != FarPalette.Top.SAND && top != FarPalette.Top.TERRACOTTA && b.coldEnoughToSnow(new BlockPos(x, floor, z), sea);
		int ground = snow ? FarPalette.top(FarPalette.Top.SNOW)
				: top == FarPalette.Top.GRASS ? FarPalette.tint(FarPalette.top(FarPalette.Top.GRASS), b.getGrassColor(x, z), 1f) : FarPalette.top(top);
		float cover = FarPalette.cover(name);
		int flags = snow ? FarField.SNOW : 0;
		if (cover > 0f) {
			int lc = FarPalette.leavesOf(name);
			int leaves = FarPalette.leaves(lc >= 0 ? lc : b.getFoliageColor());
			if (snow) {
				leaves = FarPalette.mix(leaves, FarPalette.top(FarPalette.Top.SNOW), 0.45f);
			}
			int canopy = FarPalette.canopy(name);
			if (FarField.cell(k) <= 8) {
				// (fine cells: a crown or none, by a hash of the cell, as many as the wood is dense)
				if (FarPalette.hash(x, z) < cover) {
					h += canopy - (int) (FarPalette.hash(z, x) * 3f);
					ground = leaves;
					flags |= FarField.TREES;
				}
			} else {
				// (coarse cells: the wood's colour and height averaged over the cell)
				ground = FarPalette.mix(ground, leaves, cover);
				h += Math.round(canopy * cover * 0.8f);
				if (cover > 0.5f) {
					flags |= FarField.TREES;
				}
			}
		}
		FarField.put(j.gen, n, h, ground, flags);
	}

	/**
	 * How the generator's heights are taken (`-Dorbital.farland.height=`): `exact` (default) the generator's own surface
	 * (getBaseHeight, a whole noise column each: ~0.25 ms a sample here); `probe` the same, and the first job also logs how far the
	 * noise router's cheap surface estimate (`chunkSurfaceLevel`) is from it, and what each costs.
	 */
	static final String HEIGHT = System.getProperty("orbital.farland.height", "exact");
	private static final AtomicInteger PROBES = new AtomicInteger();
	private static final AtomicLong PROBE_ERR = new AtomicLong(), PROBE_ABS = new AtomicLong(), PROBE_EXACT_NS = new AtomicLong(), PROBE_EST_NS = new AtomicLong();
	private static final AtomicInteger PROBE_OVER8 = new AtomicInteger();

	/**
	 * The generator's surface for the finest levels' samples (levels under {@link #LATTICE_LEVELS}: 4- and 8-block cells), laid between
	 * its surface on a lattice twice the cell's width (8 and 16 blocks), not made at every cell: the generator's land is smooth at that
	 * scale (it has no trees or builds: those come from the biome, cell by cell), and a field of 192 cells a level would otherwise take
	 * 2.5 times the generator's time of one of 128 (2026-12-13). `-Dorbital.farland.lattice=off`: every cell made.
	 */
	static final boolean LATTICE = !"off".equals(System.getProperty("orbital.farland.lattice"));
	static final int LATTICE_LEVELS = 2;

	private static int latticeHeight(Job j, ChunkGenerator gen, RandomState rs, int k, int x, int z) {
		int step = FarField.cell(k) * 2;
		int x0 = Math.floorDiv(x, step) * step, z0 = Math.floorDiv(z, step) * step;
		float fx = (x - x0) / (float) step, fz = (z - z0) / (float) step;
		float a = latticeAt(j, gen, rs, k, x0, z0), b = latticeAt(j, gen, rs, k, x0 + step, z0);
		float c = latticeAt(j, gen, rs, k, x0, z0 + step), d = latticeAt(j, gen, rs, k, x0 + step, z0 + step);
		return Math.round((a * (1 - fx) + b * fx) * (1 - fz) + (c * (1 - fx) + d * fx) * fz);
	}

	private static int latticeAt(Job j, ChunkGenerator gen, RandomState rs, int k, int x, int z) {
		long key = (long) x << 32 | (z & 0xFFFFFFFFL);
		Integer h = j.lattice.get(key);
		if (h == null) {
			h = baseHeight(j, gen, rs, k, x, z);
			j.lattice.put(key, h);
		}
		return h;
	}

	private static int baseHeight(Job j, ChunkGenerator gen, RandomState rs, int k, int x, int z) {
		j.exact.incrementAndGet();
		long a = System.nanoTime();
		int exact = gen.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, j.level, rs);
		if ("probe".equals(HEIGHT) && gen instanceof net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator ng && PROBES.get() < 2000
				&& FarPalette.hash(x, z) < 0.1f) {
			long b = System.nanoTime();
			float est = rs.sampleBlockValueUncached(ng.generatorSettings().value().noiseRouter().chunkSurfaceLevel(), x, 0, z);
			long c = System.nanoTime();
			int d = Math.round(est) - exact;
			PROBE_EXACT_NS.addAndGet(b - a);
			PROBE_EST_NS.addAndGet(c - b);
			PROBE_ERR.addAndGet(d);
			PROBE_ABS.addAndGet(Math.abs(d));
			if (Math.abs(d) > 8) {
				PROBE_OVER8.incrementAndGet();
			}
			if (PROBES.incrementAndGet() == 2000) {
				dev.orbital.Log.detail(OrbitalMod.LOGGER, "farland probe: 2000 samples: chunkSurfaceLevel - getBaseHeight mean {} blocks, mean |d| {}, {} over 8; "
						+ "getBaseHeight {} us a sample, the estimate {} us", PROBE_ERR.get() / 2000.0, PROBE_ABS.get() / 2000.0, PROBE_OVER8.get(),
						PROBE_EXACT_NS.get() / 2000 / 1000, PROBE_EST_NS.get() / 2000 / 1000.0);
			}
		}
		return exact;
	}

	/**
	 * Where in a cell its columns are read: a 4 by 4 grid over it (every column of a 4-block cell, every other of an 8-block one, every
	 * fourth or eighth of the coarser ones), and which of them stands for it: the third highest (FarField.standsFor). A wall or spire thinner than
	 * a fifth of the cell (a strike's leftovers, a lone post) doesn't stand for the whole cell (one column read per cell drew the Planet
	 * Killer's crater, refreshed, as a field of wide grey pillars, 2026-12-05), but what covers more of it does: a statue, a big build, a
	 * wood's crowns, a mountain's peak (the median of five columns before, 2026-12-13, sank the Colossi and most builds into the land).
	 */
	static final int GRID = FarField.READ_GRID;

	/** The top of column (x, z) in chunk c as it stands: its height, or Integer.MIN_VALUE when nothing is there. */
	private static int top(Job j, LevelChunk c, int x, int z, BlockPos.MutableBlockPos m) {
		int h = c.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15);
		if (h < j.level.getMinY()) {
			return Integer.MIN_VALUE; // (nothing there: a strike's shaft to the void)
		}
		m.set(x, h, z);
		BlockState s = c.getBlockState(m);
		// (a heightmap a strike's edits left high (its chunk not finished yet: FinishBatch) names air: walked down to the real top, as
		// far as 192 blocks; the first refresh under the Planet Killer drew its crater as tall pillars from those)
		for (int steps = 0; s.isAir() && h > j.level.getMinY() && steps < 192; steps++) {
			m.setY(--h);
			s = c.getBlockState(m);
		}
		return s.isAir() ? Integer.MIN_VALUE : h;
	}

	/** A sample from the chunks the server has loaded (the server thread): the cell's top as it stands, by its grid of columns (GRID, FarField.standsFor). */
	private static void real(Job j, LevelChunk c, int n) {
		int k = ORDER[n][0];
		int cell = FarField.cell(k), q = cell / GRID;
		int lx = (int) Math.floor(FarField.centre(j.cx, k, ORDER[n][1])) - cell / 2, lz = (int) Math.floor(FarField.centre(j.cz, k, ORDER[n][2])) - cell / 2;
		int[] hs = new int[GRID * GRID];
		int[] xs = new int[GRID * GRID], zs = new int[GRID * GRID];
		LevelChunk[] cs = new LevelChunk[GRID * GRID];
		int got = 0;
		BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
		var chunks = j.level.getChunkSource();
		LevelChunk last = c;
		for (int a = 0; a < GRID; a++) {
			for (int b = 0; b < GRID; b++) {
				int x = lx + a * q + q / 2, z = lz + b * q + q / 2;
				LevelChunk cc = x >> 4 == last.getPos().x() && z >> 4 == last.getPos().z() ? last : chunks.getChunkNow(x >> 4, z >> 4);
				if (cc == null) {
					continue; // (a neighbouring chunk not loaded: the cell's other columns decide)
				}
				last = cc;
				hs[got] = top(j, cc, x, z, m);
				xs[got] = x;
				zs[got] = z;
				cs[got++] = cc;
			}
		}
		if (got == 0) {
			return;
		}
		// (ordered by height, a column with nothing in it lowest)
		Integer[] idx = new Integer[got];
		for (int i = 0; i < got; i++) {
			idx[i] = i;
		}
		java.util.Arrays.sort(idx, (a, b) -> Integer.compare(hs[a], hs[b]));
		int pick = idx[FarField.standsFor(got)];
		int h = hs[pick], x = xs[pick], z = zs[pick];
		c = cs[pick];
		if (h == Integer.MIN_VALUE) {
			FarField.none(j.real, n);
			j.isReal[n] = true;
			return;
		}
		m.set(x, h, z);
		BlockState s = c.getBlockState(m);
		BlockPos at = m.immutable();
		Biome b = j.level.getBiome(at).value();
		int rgb;
		int flags = FarField.REAL;
		if (s.getFluidState().is(FluidTags.WATER)) {
			int floor = c.getHeight(Heightmap.Types.OCEAN_FLOOR, x & 15, z & 15);
			rgb = FarPalette.water(b.getWaterColor(), h - floor);
			flags |= FarField.WATER;
		} else if (s.is(Blocks.GRASS_BLOCK)) {
			rgb = FarPalette.tint(FarPalette.top(FarPalette.Top.GRASS), b.getGrassColor(x, z), 1f);
		} else if (s.is(BlockTags.LEAVES)) {
			int lc = s.is(Blocks.SPRUCE_LEAVES) ? 0x619961 : s.is(Blocks.BIRCH_LEAVES) ? 0x80A755
					: s.is(Blocks.OAK_LEAVES) || s.is(Blocks.JUNGLE_LEAVES) || s.is(Blocks.ACACIA_LEAVES) || s.is(Blocks.DARK_OAK_LEAVES)
							|| s.is(Blocks.MANGROVE_LEAVES) ? b.getFoliageColor() : -1;
			rgb = lc >= 0 ? FarPalette.leaves(lc) : FarPalette.tint(s.getMapColor(c, at).col, 0xFFFFFF, 0.86f);
			flags |= FarField.TREES;
		} else if (s.is(Blocks.SNOW) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.POWDER_SNOW)) {
			rgb = FarPalette.top(FarPalette.Top.SNOW);
			flags |= FarField.SNOW;
		} else if (s.is(Blocks.SAND)) {
			rgb = FarPalette.top(FarPalette.Top.SAND);
		} else {
			rgb = FarPalette.tint(s.getMapColor(c, at).col, 0xFFFFFF, 0.86f);
		}
		FarField.put(j.real, n, h, rgb, flags);
		j.isReal[n] = true;
		j.realCount++;
	}

	/** Each server tick: the loaded chunks read for each job (up to TICK_NS), finished jobs packed and sent. */
	static void tick(MinecraftServer server) {
		if (!WAITING.isEmpty()) {
			// (asks held for a strike stopped or gone: its land went with it)
			WAITING.keySet().removeIf(id -> !dev.orbital.Strike.farLandOpen(id));
		}
		if (JOBS.isEmpty()) {
			return;
		}
		long t0 = System.nanoTime(), end = t0 + TICK_NS;
		for (Iterator<Job> it = JOBS.values().iterator(); it.hasNext();) {
			Job j = it.next();
			if (j.failed) {
				it.remove();
				continue;
			}
			if (j.realAt < ORDER.length && System.nanoTime() < end) {
				long a = System.nanoTime();
				j.realTicks++;
				var chunks = j.level.getChunkSource();
				while (j.realAt < ORDER.length) {
					int n = j.realAt++;
					if (!j.skip[n]) {
						int k = ORDER[n][0];
						int x = (int) Math.floor(FarField.centre(j.cx, k, ORDER[n][1])), z = (int) Math.floor(FarField.centre(j.cz, k, ORDER[n][2]));
						LevelChunk c = chunks.getChunkNow(x >> 4, z >> 4);
						if (c != null) {
							real(j, c, n);
						}
					}
					if ((n & 255) == 0 && System.nanoTime() >= end) {
						break;
					}
				}
				j.realNs += System.nanoTime() - a;
			}
			if (j.realAt >= ORDER.length && !j.genStarted) {
				startGenerator(j);
			}
			if (j.realAt >= ORDER.length && j.genDone && !j.packing) {
				j.packing = true;
				Job jj = j;
				Runnable pack = () -> {
					long a = System.nanoTime();
					byte[] raw = jj.gen.clone();
					for (int n = 0; n < raw.length / FarField.BYTES; n++) {
						if (jj.isReal[n]) {
							System.arraycopy(jj.real, n * FarField.BYTES, raw, n * FarField.BYTES, FarField.BYTES);
						}
					}
					jj.rawBytes = raw.length;
					jj.merged = raw;
					jj.packed = FarField.deflate(raw);
					jj.packNs = System.nanoTime() - a;
				};
				if (pool != null) {
					pool.execute(pack);
				} else {
					pack.run();
				}
			}
			if (j.packed != null) {
				it.remove();
				send(j);
			}
		}
	}

	private static void send(Job j) {
		KEPT.put(j.key, new Gen(j.merged, System.nanoTime(), j.dim, j.cx, j.cz)); // (the whole field: the next asker's loaded chunks are read over it)
		while (KEPT.size() > 4) {
			KEPT.remove(KEPT.keySet().iterator().next());
		}
		int sent = 0;
		for (Who w : j.who) {
			if (w.player.isRemoved() || w.player.connection == null || j.packed.length > FarLandNet.MAX_BYTES
					|| !dev.orbital.platform.Services.PLATFORM.canSend(w.player, FarLandNet.Field.TYPE)) {
				continue;
			}
			dev.orbital.platform.Services.PLATFORM.send(w.player, new FarLandNet.Field(w.strike, j.cx, j.cz, j.sea, j.rd, j.hole, j.packed));
			sent++;
		}
		dev.orbital.Log.detail(OrbitalMod.LOGGER,
				"farland: field round {} {} made in {} ms ({} samples, {} from loaded chunks read on the server thread in {} ms over {} ticks, "
						+ "{} taken from a field kept nearby, the generator's {} surfaces in {} ms of thread time on {} threads, packed in {} ms: {} bytes of {}), {}sent to {}",
				j.cx, j.cz, (System.nanoTime() - j.startNs) / 1_000_000, ORDER.length, j.realCount, String.format("%.1f", j.realNs / 1e6),
				j.realTicks, j.reusedCount.get(), j.exact.get(), j.genNs.get() / 1_000_000, THREADS, String.format("%.1f", j.packNs / 1e6), j.packed.length, j.rawBytes,
				j.follow ? "to follow (hole " + j.hole + "), " : "", sent);
	}

	/**
	 * The server stopped (a single-player world closed): nothing made for it is kept for the next world, in this game, at the same
	 * places (a field kept 5 minutes would have been taken for the next world's land, as would the samples a nearby one is made from).
	 */
	static void stopped(MinecraftServer server) {
		JOBS.clear();
		KEPT.clear();
		WAITING.clear();
		LAST_ASK.clear();
		LIMIT.clear();
	}

	static void left(ServerPlayer p) {
		LAST_ASK.remove(p.getUUID());
		LIMIT.forget(p.getUUID());
		for (List<Wait> ws : WAITING.values()) {
			ws.removeIf(w -> w.player() == p);
		}
		for (Job j : JOBS.values()) {
			j.who.removeIf(w -> w.player == p);
		}
	}
}
