package dev.orbital.test;

import dev.orbital.Laser;
import dev.orbital.Settings;
import dev.orbital.Strike;
import dev.orbital.world.BlockEdits;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/**
 * One laser's whole test, as a state machine stepped once a server tick: the land is generated, a baseline taken, the strike fired
 * (terrain on, from a mock player 150 blocks off), run to its end, left to settle, measured, and the land let go.
 */
final class StrikeRun {
	private enum Phase { GEN, LIGHT, PIT, BASE, RUN, SETTLE, ANALYSE, TEARDOWN, DONE }

	/**
	 * [rcfix] `-Porbital.test.pit=1`: each laser fired into a pit, as a player fires one down the shaft an earlier strike left. The
	 * Plasma is fired at the target first and let end; the laser is then fired at the bottom of its shaft (the first block under the
	 * target's column), and the check is that the world's floor (its lowest layer, bedrock) is whole after it. The report goes to
	 * report-pit.md; only the floor, the log and the strike's end are judged (the crater's shape is the pit's, not the laser's).
	 */
	static final boolean PIT = System.getProperty("orbital.test.pit") != null;

	private static final double SLOW_WALL_SECONDS = 1500;
	/** `-Porbital.test.tickprint=MS`: every strike tick at least this long printed with its wall-clock end (0: none). */
	private static final double TICK_PRINT_MS = Double.parseDouble(System.getProperty("orbital.test.tickprint", "0"));

	final Spec spec;
	final GameTestHelper helper;
	final ServerLevel level;
	final MinecraftServer server;
	final Report.Result res;
	private final TestLand.Region region;
	private final List<ChunkPos> chunks = new ArrayList<>();
	/** The test land's ticket: simulated (DRAGON) unless ORBITAL_TEST_LAND=loadonly (TestTickets.LAND: loaded only, never expiring). */
	private static final TicketType LAND_TICKET = "loadonly".equals(System.getenv("ORBITAL_TEST_LAND")) ? TestTickets.LAND : TicketType.DRAGON;
	private Phase phase = Phase.GEN;
	private long phaseStart = System.nanoTime();
	private final long t0 = System.nanoTime();
	private long idleSince = -1;
	private long genTicks;

	private Vol vol;
	private Analysis.Snap before;
	/** The land's columns before the strike (-Pfootprint=1 only). */
	private Footprint.Cols footBefore;
	/** The player's x and z as the strike fired. */
	private double[] firedAt;
	private Analysis.LightResult lightBefore;
	private Analysis.Floating floatBefore;
	private Analysis.Derived derivedBefore;
	private int[] hashesBefore;
	private ServerPlayer player;
	private Laser laser;
	/** [rcfix] PIT: the bottom of the Plasma's shaft (the block the laser is fired at), the Plasma's player, its ticks, the time it ended. */
	private int pitBottom = Integer.MIN_VALUE;
	private ServerPlayer pitPlayer;
	private long pitTicks, pitOverAt = -1;
	/** [rcfix] The world's floor (its lowest layer) not bedrock before the strike, in columns. */
	private Floor floorBefore;
	private int forcedBefore;
	private final LogCapture logs = LogCapture.install();
	private final List<Double> tickMs = new ArrayList<>();
	private long runTicks;
	private long settleTicks;
	private int cmdFailBefore;
	private int saveProbes;
	private double saveMs;
	private double worstSaveMs;
	/** A save probe ran in this tick's end tasks: the tick is not a strike tick (the sink, which runs after them, leaves it out). */
	private boolean savedThisTick;
	/** The server thread's CPU time over the strike's ticks (TickTimer.lastCpuMs), ms. */
	private double cpuMs;
	private int[] probeAt;
	private double runWall;
	private int teardownTicks;
	private int fallingLeft;
	/** Where the falling blocks left hang (a few), for the report. */
	private final List<String> fallingWhere = new ArrayList<>();
	private int itemsLeft;
	/** [debris] throws still in flight after the settle (`-Porbital.debris=instanced`), and whether the run threw them so. */
	private int throwsLeft;
	private int editsLeft;
	private int strikesLeft;
	private int forcedAfter;
	/** [forceload] The chunks the strikes still hold tickets on once it is over (none: its tickets are never vanilla's forced ones). */
	private int heldAfter;
	private List<LogCapture.Line> lines = List.of();
	private boolean failedHard;

	StrikeRun(Spec spec, GameTestHelper helper) {
		this.spec = spec;
		this.helper = helper;
		this.level = helper.getLevel();
		this.server = level.getServer();
		this.res = new Report.Result(spec.key());
		int cx = spec.cx(), cz = spec.cz();
		if (Footprint.ON) {
			// (the measured footprint: the player due south, the land grown to what the old footprint claims and more: Footprint)
			int[] f = Footprint.rect(spec);
			region = new TestLand.Region(cx, cz, cx + f[0], cz + f[1], cx + f[2], cz + f[3], spec.order() * 31 + 5);
		} else {
			region = new TestLand.Region(cx, cz, cx + spec.x0(), cz + spec.z0(), cx + spec.x1(), cz + spec.z1(), spec.order() * 31 + 5);
		}
	}

	void begin() {
		TickTimer.install();
		TestLand.REGIONS.add(region);
		int cxa = Math.floorDiv(region.x0(), 16), cxb = Math.floorDiv(region.x1() - 1, 16);
		int cza = Math.floorDiv(region.z0(), 16), czb = Math.floorDiv(region.z1() - 1, 16);
		for (int i = cxa; i <= cxb; i++) {
			for (int j = cza; j <= czb; j++) {
				ChunkPos p = new ChunkPos(i, j);
				chunks.add(p);
				// a ticket that keeps the chunk loaded and ticking (entities, falling blocks) as a player's nearness would; or, with
				// ORBITAL_TEST_LAND=loadonly in the environment, loaded only, as land far from any player is: then only what the strike
				// itself simulates moves (Strike's SIM_TICKET round its blasts and along its falling blocks' flights), and the checks
				// (falling blocks left, pieces hanging) say whether that was enough
				level.getChunkSource().addTicketWithRadius(LAND_TICKET, p, 2);
			}
		}
		System.out.println("[orbital-test] " + spec.key() + ": generating the land, " + chunks.size() + " chunks");
		TickTimer.everyTick(this::tick);
	}

	private void to(Phase p) {
		if (TICK_PRINT_MS > 0 && (p == Phase.RUN || phase == Phase.RUN)) {
			// (the strike's wall-clock window, for a JFR recording's samples: -Porbital.test.tickprint=MS -Pjfr=NAME)
			System.out.println("[orbital-test] " + spec.key() + ": phase " + p + " from epoch ms " + System.currentTimeMillis());
		}
		phase = p;
		phaseStart = System.nanoTime();
		idleSince = -1;
	}

	private double secs(long since) {
		return (System.nanoTime() - since) / 1e9;
	}

	private void tick() {
		if (phase == Phase.DONE) {
			return;
		}
		try {
			step();
		} catch (Throwable t) {
			t.printStackTrace();
			failedHard = true;
			res.fail("the test itself threw: " + t);
			cleanup();
			finish();
		}
	}

	private void step() {
		switch (phase) {
			case GEN -> {
				if (++genTicks % 20 != 0) {
					return;
				}
				int loaded = 0;
				for (ChunkPos p : chunks) {
					if (level.getChunkSource().getChunkNow(p.x(), p.z()) != null) {
						loaded++;
					}
				}
				if (loaded == chunks.size()) {
					res.landSeconds = secs(t0);
					System.out.println("[orbital-test] " + spec.key() + ": land generated in " + String.format(Locale.ROOT, "%.1f", res.landSeconds) + " s");
					to(Phase.LIGHT);
				} else if (secs(phaseStart) > 900) {
					res.fail("the land did not generate: " + loaded + " of " + chunks.size() + " chunks after 900 s");
					failedHard = true;
					cleanup();
					finish();
				}
			}
			case LIGHT -> {
				if (waitIdle()) {
					to(Phase.BASE);
				}
			}
			case PIT -> pit();
			case BASE -> {
				if (PIT && pitBottom == Integer.MIN_VALUE) {
					firePit();
					return;
				}
				vol = new Vol(level, region.x0(), region.z0(), region.x1(), region.z1());
				floorBefore = Floor.of(vol);
				if (Footprint.ON) {
					footBefore = new Footprint.Cols(vol, Footprint.IDS, Footprint.NAMES);
					fire();
					return;
				}
				before = new Analysis.Snap(vol);
				lightBefore = Analysis.light(vol, spec.cx(), spec.cz(), spec.docFlatten() > 0 ? spec.docFlatten() : 60);
				floatBefore = Analysis.floating(before, spec.diagonal(), spec.rafts());
				derivedBefore = Analysis.derived(vol);
				hashesBefore = Analysis.columnHashes(vol);
				fire();
			}
			case RUN -> run();
			case SETTLE -> {
				settleTicks++;
				if (settleTicks >= 400 && waitIdle()) {
					to(Phase.ANALYSE);
				} else if (secs(phaseStart) > 300) {
					to(Phase.ANALYSE);
				}
			}
			case ANALYSE -> analyse();
			case TEARDOWN -> {
				teardownTicks++;
				if (teardownTicks >= 30) {
					finish();
				}
			}
			case DONE -> {}
		}
	}

	/** True once the light engine has had nothing to do for 1.5 s. */
	private boolean waitIdle() {
		boolean busy = level.getLightEngine().hasLightWork();
		long now = System.nanoTime();
		if (busy) {
			idleSince = -1;
			return false;
		}
		if (idleSince < 0) {
			idleSince = now;
		}
		return now - idleSince > 1_500_000_000L;
	}

	/** [rcfix] PIT: the Plasma fired at the target (terrain on, from where the laser's player will stand), to leave its shaft. */
	private void firePit() {
		int cx = spec.cx(), cz = spec.cz();
		int gy = TestLand.groundTop(region, cx, cz);
		pitPlayer = helper.makeMockServerPlayerInLevel();
		double px = cx + spec.playerDx() + 0.5, pz = cz + 0.5;
		pitPlayer.setPos(px, TestLand.groundTop(region, (int) Math.floor(px), (int) Math.floor(pz)) + 1.0, pz);
		Settings.Player st = Settings.of(pitPlayer.getUUID());
		st.laser = "plasma";
		st.terrain = true;
		if (System.getProperty("orbital.test.realtime") == null) {
			server.tickRateManager().requestGameToSprint(Integer.MAX_VALUE / 4);
		}
		if (!Strike.start(pitPlayer, new Vec3(cx + 0.5, gy, cz + 0.5), cx, gy - 1, cz, true)) {
			res.fail("the pit's Plasma did not start");
			failedHard = true;
			cleanup();
			finish();
			return;
		}
		System.out.println("[orbital-test] " + spec.key() + ": the pit's Plasma fired at (" + cx + ", " + (gy - 1) + ", " + cz + ")");
		to(Phase.PIT);
	}

	/** [rcfix] PIT: the Plasma played to its end and settled; then the bottom of its shaft found and the laser fired at it. */
	private void pit() {
		pitTicks++;
		if (pitTicks > 20_000) {
			res.fail("the pit's Plasma did not finish");
			failedHard = true;
			cleanup();
			finish();
			return;
		}
		if (pitTicks < 3 || Strike.count() > 0 || BlockEdits.waiting() > 0) {
			return;
		}
		if (pitOverAt < 0) {
			pitOverAt = pitTicks;
		}
		if (pitTicks - pitOverAt < 100 || !waitIdle()) {
			return;
		}
		server.tickRateManager().stopSprinting();
		server.getPlayerList().remove(pitPlayer);
		pitPlayer = null;
		int cx = spec.cx(), cz = spec.cz();
		int y = TestLand.groundTop(region, cx, cz) + 40;
		while (y > level.getMinY() && level.getBlockState(new net.minecraft.core.BlockPos(cx, y, cz)).isAir()) {
			y--;
		}
		pitBottom = y;
		System.out.println("[orbital-test] " + spec.key() + ": the pit's shaft bottom at y " + y + " (ground " + (TestLand.groundTop(region, cx, cz) - 1)
				+ "); firing " + spec.key() + " at it");
		res.line("Pit: the Plasma fired at the target first; its shaft's bottom at y " + y + " (the land's ground there " + (TestLand.groundTop(region, cx, cz) - 1)
				+ "), and the strike fired at it.\n");
		to(Phase.BASE);
	}

	private void fire() {
		int cx = spec.cx(), cz = spec.cz();
		int gy = PIT ? pitBottom + 1 : TestLand.groundTop(region, cx, cz);
		laser = Laser.byKey(spec.key());
		player = helper.makeMockServerPlayerInLevel();
		double px = cx + spec.playerDx() + 0.5, pz = cz + 0.5;
		if (Footprint.ON) {
			// (due south of the target, as far off as the wheel's YOU, facing it (north))
			px = cx + 0.5;
			pz = cz + Footprint.you(spec.key()) + 0.5;
		}
		int pg = TestLand.groundTop(region, (int) Math.floor(px), (int) Math.floor(pz));
		player.setPos(px, pg + 1.0, pz);
		if (Footprint.ON) {
			player.setYRot(180f);
			player.setYHeadRot(180f);
		}
		// (where the player stood as it fired: a strike that knocks or carries them moves them before the land is measured)
		firedAt = new double[] {player.getX(), player.getZ()};
		Settings.Player st = Settings.of(player.getUUID());
		if (Footprint.ON) {
			st.seedLock = Footprint.SEED;
		}
		st.laser = spec.key();
		st.terrain = true;
		forcedBefore = level.getForceLoadedChunks().size();
		cmdFailBefore = Strike.failedCommands();
		dev.orbital.world.Leftovers.resetStats();
		logs.begin();
		tickMs.clear();
		cpuMs = 0;
		// (the tick the strike fires in is left out: it also carries this test's own setup, the mock player moved 150 blocks
		// and sent its whole view, which a real player standing there never costs; the mod logs its own planning past 50 ms)
		final boolean[] first = {true};
		TickTimer.sink = ms -> {
			if (phase == Phase.RUN) {
				if (System.getProperty("orbital.test.realtime") != null && ms < 50) {
					// (the headless server ticks as fast as it can: pad each tick to 50 ms so the light thread gets a real tick's wall time)
					try {
						Thread.sleep((long) (50 - ms));
					} catch (InterruptedException e) {
						Thread.currentThread().interrupt();
					}
				}
				if (first[0]) {
					first[0] = false;
					return;
				}
				if (savedThisTick) {
					savedThisTick = false;
					return;
				}
				tickMs.add(ms);
				cpuMs += TickTimer.lastCpuMs;
				if (TICK_PRINT_MS > 0 && ms >= TICK_PRINT_MS) {
					// (each long tick with the wall clock it ended at, to find it in a JFR recording: -Pjfr=NAME)
					System.out.println("[orbital-test] long tick " + String.format(java.util.Locale.ROOT, "%.1f", ms) + " ms at strike "
							+ String.format(java.util.Locale.ROOT, "%.2f", tickMs.size() / 20.0) + " s, ended at epoch ms " + System.currentTimeMillis());
				}
			}
		};
		if (System.getProperty("orbital.test.realtime") == null) {
			server.tickRateManager().requestGameToSprint(Integer.MAX_VALUE / 4);
		}
		if (System.getProperty("orbital.debugcmd") != null) {
			var src = player.createCommandSourceStack().withPermission(net.minecraft.server.permissions.LevelBasedPermissionSet.OWNER)
					.withCallback((ok, result) -> System.out.println("[orbital-test] debug command: ok=" + ok + " result=" + result));
			server.getCommands().performPrefixedCommand(src, "fill " + cx + " 60 " + cz + " " + (cx + 4) + " 70 " + (cz + 4) + " minecraft:glass");
		}
		// (the Earthquake: small built things put up on the plates before it fires, looked for where they come to rest after: EqBuilt)
		if (spec.key().equals("earthquake") && !Footprint.ON) {
			EqBuilt.place(level, cx, gy - 1, cz, new double[] {player.getX(), player.getY(), player.getZ()});
		}
		Vec3 point = new Vec3(cx + 0.5, gy, cz + 0.5);
		boolean ok = Strike.start(player, point, cx, gy - 1, cz, true);
		if (!ok) {
			res.fail("Strike.start returned false");
			failedHard = true;
			logs.end();
			cleanup();
			finish();
			return;
		}
		int total = (int) (laser.length() * 20);
		probeAt = new int[] {total / 4, total / 2, total * 3 / 4};
		System.out.println("[orbital-test] " + spec.key() + ": fired (length " + laser.length() + " s)");
		to(Phase.RUN);
		runWall = 0;
	}

	/** ORBITAL_TEST_EQSTOP=TICK: the Earthquake's run stopped (`/orbital stop`) at that strike tick, halfway through its land's edits. */
	private static final int EQ_STOP_TICK = Integer.getInteger("orbital.test.eqstop", System.getenv("ORBITAL_TEST_EQSTOP") == null ? -1 : Integer.parseInt(System.getenv("ORBITAL_TEST_EQSTOP")));

	private void run() {
		runTicks++;
		if (runTicks == EQ_STOP_TICK && spec.key().equals("earthquake")) {
			System.out.println("[orbital-test] earthquake: /orbital stop at strike tick " + runTicks + " (" + BlockEdits.waiting() + " edits waiting)");
			Strike.stopAll(server);
		}
		for (int p : probeAt) {
			if (runTicks == p) {
				// a save while the strike is on: its falling blocks and block changes go through the chunk and entity writers
				long a = System.nanoTime();
				level.save(null, false, false);
				double ms = (System.nanoTime() - a) / 1e6;
				saveMs += ms;
				worstSaveMs = Math.max(worstSaveMs, ms);
				saveProbes++;
				// (the tick the save was in is not a strike tick: TickTimer runs this before its sink, so the sink leaves it out.
				// Until 2026-12-05 this removed the tick before it and kept the save's: the Fold's "151 ms tick at 14.8 s", the
				// Convergence's at 14.9 s were the probe's save, docs/round-2026-12-05-prerelease/ticks.md)
				savedThisTick = true;
			}
		}
		boolean over = runTicks > 2 && Strike.count() == 0 && BlockEdits.waiting() == 0;
		double limitTicks = laser.length() * 20 * 3 + 6000;
		if (over) {
			runWall = secs(phaseStart);
			lines = logs.lines();
			to(Phase.SETTLE);
		} else if (runTicks > limitTicks || secs(phaseStart) > SLOW_WALL_SECONDS) {
			runWall = secs(phaseStart);
			res.fail("the strike did not finish: after " + runTicks + " ticks (" + String.format(Locale.ROOT, "%.0f", runWall)
					+ " s) " + Strike.count() + " strike(s) on and " + BlockEdits.waiting() + " edits waiting");
			lines = logs.lines();
			to(Phase.SETTLE);
		}
	}

	private void analyse() {
		server.tickRateManager().stopSprinting();
		lines = logs.end();
		strikesLeft = Strike.count();
		editsLeft = BlockEdits.waiting();
		forcedAfter = level.getForceLoadedChunks().size();
		heldAfter = Strike.heldChunks(); // [forceload]
		throwsLeft = dev.orbital.debris.Debris.alive();
		for (Entity e : level.getAllEntities()) {
			if (e.getType() == net.minecraft.world.entity.EntityTypes.FALLING_BLOCK) {
				fallingLeft++;
				if (fallingWhere.size() < 8) {
					// (where it hangs, how long it has flown and whether its chunk ticks entities: why it never landed)
					net.minecraft.core.BlockPos bp = e.blockPosition();
					fallingWhere.add("(" + bp.getX() + ", " + bp.getY() + ", " + bp.getZ() + ") " + ((net.minecraft.world.entity.item.FallingBlockEntity) e).getBlockState().getBlock()
							.builtInRegistryHolder().key().identifier().getPath() + ", " + e.tickCount + " ticks old, its chunk " + (level.isPositionEntityTicking(bp) ? "ticking" : "not ticking")
							+ (region.has(bp.getX(), bp.getZ()) ? "" : ", outside the land"));
				}
			} else if (e.getType() == net.minecraft.world.entity.EntityTypes.ITEM) {
				itemsLeft++;
			}
		}
		Vol after = new Vol(level, region.x0(), region.z0(), region.x1(), region.z1());
		if (Footprint.ON) {
			footprint(after);
			to(Phase.TEARDOWN);
			cleanup();
			return;
		}
		Analysis.Snap snap = new Analysis.Snap(after);
		int docFlat = spec.docFlatten();
		Analysis.LightResult light = Analysis.light(after, spec.cx(), spec.cz(), docFlat > 0 ? docFlat : 60);
		Analysis.Floating fl = Analysis.floating(snap, spec.diagonal(), spec.rafts());
		int maxR = Math.min(Math.min(spec.x1(), -spec.x0()), Math.min(spec.z1(), -spec.z0()));
		Analysis.Shape shape = Analysis.shape(before, snap, spec.cx(), spec.cz(), spec.docR(), maxR);
		derived = Analysis.derived(after);
		if (!PIT) {
			writeLand(Analysis.columnHashes(after));
		}
		floorAfter = Floor.of(after);
		report(light, fl, shape, snap);
		to(Phase.TEARDOWN);
		cleanup();
	}

	private Analysis.Derived derived;
	private Floor floorAfter;

	/**
	 * [rcfix] The columns of the land whose lowest block (the world's floor, bedrock) is not bedrock: how many, their box, a few of
	 * them. No strike may take it away (a Nuke fired down a shaft dug through it and the player fell out of the world, rc-check 1).
	 */
	record Floor(int holes, int x0, int z0, int x1, int z1, List<String> samples) {
		static Floor of(Vol v) {
			int n = 0, ax = Integer.MAX_VALUE, az = Integer.MAX_VALUE, bx = Integer.MIN_VALUE, bz = Integer.MIN_VALUE;
			List<String> s = new ArrayList<>();
			for (int x = v.x0; x < v.x1; x++) {
				for (int z = v.z0; z < v.z1; z++) {
					if (!v.loaded(x, z)) {
						continue;
					}
					var b = v.get(x, v.minY, z);
					if (!b.is(net.minecraft.world.level.block.Blocks.BEDROCK)) {
						n++;
						ax = Math.min(ax, x);
						az = Math.min(az, z);
						bx = Math.max(bx, x);
						bz = Math.max(bz, z);
						if (s.size() < 6) {
							s.add("(" + x + ", " + v.minY + ", " + z + ") " + b.getBlock().builtInRegistryHolder().key().identifier().getPath());
						}
					}
				}
			}
			return new Floor(n, ax, az, bx, bz, s);
		}
	}

	/** -Pfootprint=1: the columns after the strike written beside the report, and a short report (no other checks). */
	private void footprint(Vol after) {
		int gy = TestLand.groundTop(region, spec.cx(), spec.cz()) - 1;
		Footprint.Cols cols = new Footprint.Cols(after, Footprint.IDS, Footprint.NAMES);
		java.nio.file.Path p;
		try {
			p = Footprint.write(spec, after, gy, firedAt[0] - (spec.cx() + 0.5), firedAt[1] - (spec.cz() + 0.5), footBefore, cols);
		} catch (java.io.IOException e) {
			res.fail("could not write the footprint: " + e);
			return;
		}
		res.wallSeconds = (long) secs(t0);
		res.ticks = (int) runTicks;
		res.line("Footprint: " + spec.key() + " at (" + spec.cx() + ", " + gy + ", " + spec.cz() + "), the player firing from (" + f(firedAt[0] - spec.cx() - 0.5) + ", "
				+ f(firedAt[1] - spec.cz() - 0.5) + ") from it, seed " + Footprint.SEED + ". Land " + (vol.x1 - vol.x0) + " x " + (vol.z1 - vol.z0) + " from (" + (vol.x0 - spec.cx()) + ", "
				+ (vol.z0 - spec.cz()) + "), " + chunks.size() + " chunks, " + after.unloaded + " not loaded. The strike ran " + runTicks + " ticks (" + f(runTicks / 20.0)
				+ " game s) in " + f(runWall) + " s; " + strikesLeft + " strike(s) and " + editsLeft + " edits left, " + fallingLeft + " falling blocks. Written to " + p + ".\n");
		if (strikesLeft > 0 || editsLeft > 0) {
			res.fail("the strike is not gone: " + strikesLeft + " on, " + editsLeft + " edits waiting");
		}
		res.summary = f(runTicks / 20.0) + " | " + res.wallSeconds + " | - | - | " + lines.size() + " | - | -";
	}

	/**
	 * The land's column hashes before and after (Analysis.columnHashes) and every strike tick's time, beside the report:
	 * land-LASER.bin (int width, depth, x0, z0, the target's x and z, then the hashes before and after, little-endian), ticks-LASER.csv. Two
	 * runs' lands are compared with tools/land-diff.py.
	 */
	private void writeLand(int[] after) {
		try {
			java.nio.file.Files.createDirectories(Report.dir());
			int w = vol.x1 - vol.x0, d = vol.z1 - vol.z0;
			java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(24 + 8 * w * d).order(java.nio.ByteOrder.LITTLE_ENDIAN);
			b.putInt(w).putInt(d).putInt(vol.x0).putInt(vol.z0).putInt(spec.cx()).putInt(spec.cz());
			for (int h : hashesBefore) {
				b.putInt(h);
			}
			for (int h : after) {
				b.putInt(h);
			}
			java.nio.file.Files.write(Report.dir().resolve("land-" + spec.key() + ".bin"), b.array());
			StringBuilder t = new StringBuilder("tick,second,ms\n");
			for (int i = 0; i < tickMs.size(); i++) {
				t.append(i).append(',').append(String.format(Locale.ROOT, "%.2f", i / 20.0)).append(',').append(String.format(Locale.ROOT, "%.3f", tickMs.get(i))).append('\n');
			}
			java.nio.file.Files.writeString(Report.dir().resolve("ticks-" + spec.key() + ".csv"), t);
		} catch (java.io.IOException e) {
			System.err.println("could not write the land and ticks: " + e);
		}
	}

	private static String f(double d) {
		return String.format(Locale.ROOT, "%.1f", d);
	}

	private void report(Analysis.LightResult light, Analysis.Floating fl, Analysis.Shape shape, Analysis.Snap snap) {
		Report.Result r = res;
		r.wallSeconds = (long) (secs(t0));
		r.ticks = (int) runTicks;
		// ---- the log
		Map<String, Integer> counts = new LinkedHashMap<>();
		Map<String, LogCapture.Line> first = new LinkedHashMap<>();
		int errors = 0;
		for (LogCapture.Line l : lines) {
			String key = l.level() + " " + l.logger() + ": " + trim(l.message(), 140);
			counts.merge(key, 1, Integer::sum);
			first.putIfAbsent(key, l);
			if (l.level().equals("ERROR") || l.level().equals("FATAL")) {
				errors++;
			}
		}
		int bad = 0;
		for (LogCapture.Line l : lines) {
			String m = l.message();
			if (l.level().equals("ERROR") || l.level().equals("FATAL") || m.contains("strike command failed") || m.contains("Serialization errors")
					|| m.contains("Can't keep up") || m.contains("took too long") || m.contains("Exception") || !l.thrown().isEmpty()) {
				bad++;
			}
		}
		int cmdFails = Strike.failedCommands() - cmdFailBefore;
		// ---- ticks
		double worst = 0, sum = 0;
		int over50 = 0, over1000 = 0, over200 = 0, over20 = 0;
		for (double ms : tickMs) {
			worst = Math.max(worst, ms);
			sum += ms;
			if (ms > 20) {
				over20++;
			}
			if (ms > 50) {
				over50++;
			}
			if (ms > 200) {
				over200++;
			}
			if (ms > 1000) {
				over1000++;
			}
		}
		double mean = tickMs.isEmpty() ? 0 : sum / tickMs.size();
		double[] sorted = tickMs.stream().mapToDouble(Double::doubleValue).sorted().toArray();
		double p99 = sorted.length == 0 ? 0 : sorted[(int) Math.min(sorted.length - 1, sorted.length * 0.99)];

		r.line("Strike: " + spec.key() + " at (" + spec.cx() + ", " + (TestLand.groundTop(region, spec.cx(), spec.cz()) - 1) + ", " + spec.cz() + "), the player "
				+ -spec.playerDx() + " blocks off. Land " + (spec.x1() - spec.x0()) + " x " + (spec.z1() - spec.z0()) + " blocks ("
				+ chunks.size() + " chunks, built in " + f(r.landSeconds) + " s). The strike ran " + runTicks + " ticks (" + f(runTicks / 20.0)
				+ " game s, laser length " + f(laser.length()) + " s) in " + f(runWall) + " s of wall time.\n");
		r.line("### Log\n");
		if (counts.isEmpty()) {
			r.line("No WARN or ERROR lines during the strike.\n");
		} else {
			r.line(lines.size() + " WARN/ERROR lines (" + errors + " ERROR), " + counts.size() + " distinct; failing kinds among them: " + bad + ".\n");
			r.line("| count | line |\n|---|---|");
			int shown = 0;
			for (var e : counts.entrySet()) {
				if (shown++ >= 25) {
					r.line("| | ... " + (counts.size() - 25) + " more kinds |");
					break;
				}
				String th = first.get(e.getKey()).thrown();
				r.line("| " + e.getValue() + " | `" + e.getKey().replace("|", "/") + "`" + (th.isEmpty() ? "" : " (" + trim(th, 100).replace("|", "/") + ")") + " |");
			}
			r.line("");
		}
		r.line("Strike commands that threw: " + cmdFails + ".\n");
		r.line("### Ticks\n");
		r.line("During the strike (" + tickMs.size() + " ticks): worst " + f(worst) + " ms, mean " + f(mean) + " ms, 99th percentile " + f(p99) + " ms; "
				+ over20 + " ticks over 20 ms, " + over50 + " over 50 ms, " + over200 + " over 200 ms, " + over1000 + " over 1 s; the first strike tick "
				+ (tickMs.isEmpty() ? "-" : f(tickMs.get(0))) + " ms, the first five " + f(firstTicks(5)) + " ms together. "
				+ "Saves of the level mid-strike: " + saveProbes + " (worst " + f(worstSaveMs) + " ms, not counted above). The server thread's CPU time over those ticks: "
				+ f(cpuMs) + " ms (their wall time: " + f(tickMs.stream().mapToDouble(Double::doubleValue).sum()) + " ms).\n");
		List<double[]> worstList = new ArrayList<>();
		for (int i = 0; i < tickMs.size(); i++) {
			worstList.add(new double[] {i, tickMs.get(i)});
		}
		worstList.sort((a, b) -> Double.compare(b[1], a[1]));
		StringBuilder wl = new StringBuilder("Slowest ticks (strike second: ms): ");
		for (int i = 0; i < Math.min(6, worstList.size()); i++) {
			wl.append(i > 0 ? ", " : "").append(f(worstList.get(i)[0] / 20.0)).append(" s: ").append(f(worstList.get(i)[1]));
		}
		r.line(wl + ".\n");
		r.line("### Cleanup\n");
		r.line("- strikes still on: " + strikesLeft + "; block edits still waiting: " + editsLeft);
		r.line("- force-loaded chunks before / after: " + forcedBefore + " / " + forcedAfter + "; chunks the strikes still hold: " + heldAfter);
		r.line("- falling block entities left: " + fallingLeft + "; item entities left: " + itemsLeft + "; instanced throws in flight: " + throwsLeft
				+ " (debris " + (Settings.of(player.getUUID()).debrisInstanced ? "instanced" : "entities") + ")");
		for (String w : fallingWhere) {
			r.line("  - falling block at " + w);
		}
		r.line("");
		r.line("### Leftovers\n");
		r.line("Pieces connected to nothing" + (spec.diagonal() ? " (through faces, edges or corners)" : "") + ", standing over the ground's solid mass: **"
				+ fl.components() + "** (" + fl.blocks() + " blocks: " + fl.logs() + " logs, " + fl.leaves() + " leaves, " + fl.other() + " other)"
				+ (fl.capped() ? " [scan capped]" : "") + "; before the strike: " + floatBefore.components() + ". Not counted: " + fl.leafPieces()
				+ " of leaves only (" + fl.leafBlocks() + " blocks, left as they are)" + (spec.rafts() ? ", " + fl.rafts() + " lying on lava (" + fl.raftBlocks()
				+ " blocks, by design)" : "") + ". Leaves with no log near (they would decay): " + fl.orphanLeaves() + ".\n");
		for (String s : fl.samples()) {
			r.line("- " + s);
		}
		r.line("");
		// [leftovers] what the strike's own last sweep took away before this was measured (world/Leftovers)
		r.line("Taken away by the strike's sweep for what it left hanging (world/Leftovers, " + (dev.orbital.world.Leftovers.ON ? dev.orbital.world.Leftovers.policyOf(spec.key()) : "off")
				+ "): " + dev.orbital.world.Leftovers.sweptPieces + " pieces (" + dev.orbital.world.Leftovers.sweptBlocks + " blocks, " + dev.orbital.world.Leftovers.sweptLeafPieces
				+ " of leaves only) in " + dev.orbital.world.Leftovers.sweeps + " sweeps; " + dev.orbital.world.Leftovers.keptTooBig + " left as too big.\n");
		synchronized (dev.orbital.world.Leftovers.class) {
			for (String s : dev.orbital.world.Leftovers.SAMPLES) {
				r.line("- swept: " + s);
			}
		}
		r.line("");
		r.line("### Light\n");
		r.line("Sky light one above the highest block, which must be 15: **" + light.bad() + "** of " + light.columns() + " columns wrong ("
				+ light.badNear() + " within " + (spec.docFlatten() > 0 ? spec.docFlatten() : 60) + " of the target); before the strike: "
				+ lightBefore.bad() + " of " + lightBefore.columns() + ".\n");
		for (String s : light.samples()) {
			r.line("- " + s);
		}
		r.line("");
		r.line("### Heightmaps and sky-light sources\n");
		r.line("Kept against the blocks, every column of the land (4 heightmaps and the sky-light source height each): **" + derived.badHeights() + "** heightmap and **"
				+ derived.badSky() + "** sky-source values wrong of " + derived.columns() + " columns; before the strike: " + derivedBefore.badHeights() + " and "
				+ derivedBefore.badSky() + ".\n");
		for (String s : derived.samples()) {
			r.line("- " + s);
		}
		r.line("");
		if (spec.key().equals("earthquake")) {
			EqBuilt.check(level);
			if (!EqBuilt.report.isEmpty()) {
				r.line("### Built things\n");
				r.line(EqBuilt.report);
			}
		}
		r.line("### The world's floor\n");
		r.line("Columns of the land whose lowest block (y " + level.getMinY() + ") is not bedrock: **" + floorAfter.holes() + "**; before the strike: "
				+ floorBefore.holes() + (floorAfter.holes() > 0 ? " (from (" + (floorAfter.x0() - spec.cx()) + ", " + (floorAfter.z0() - spec.cz()) + ") to ("
				+ (floorAfter.x1() - spec.cx()) + ", " + (floorAfter.z1() - spec.cz()) + ") from the target)" : "") + ".\n");
		for (String s : floorAfter.samples()) {
			r.line("- " + s);
		}
		r.line("");
		r.line("### Shape\n");
		r.line("Documented: " + spec.docNote() + ".\n");
		r.line("Measured: crater radius " + shape.craterR() + " (rings where the ground is lowered 3 or more on average), median drop in the 0.25 to 0.6 radius band " + f(shape.bowlMedian())
				+ ", deepest column " + shape.maxDrop() + " down, highest " + shape.maxRise() + " up, trees gone out to " + shape.flattenR() + ".\n");
		r.line("| ring (blocks out) | mean ground drop | columns changed | trees | trees gone |\n|---|---|---|---|---|");
		int step = Math.max(1, shape.rings() / 24);
		for (int b = 0; b < shape.rings(); b += step) {
			double ms = 0;
			int ch = 0, cols = 0, tr = 0, tg = 0;
			for (int k = b; k < Math.min(shape.rings(), b + step); k++) {
				ms += shape.meanDrop()[k] * shape.cols()[k];
				cols += shape.cols()[k];
				ch += shape.changed()[k];
				tr += shape.trees()[k];
				tg += shape.treesGone()[k];
			}
			r.line("| " + b * 10 + " to " + Math.min(shape.rings(), b + step) * 10 + " | " + f(cols == 0 ? 0 : ms / cols) + " | " + ch + " of " + cols + " | " + tr + " | " + tg + " |");
		}
		r.line("");

		// ---- verdicts
		if (bad > 0) {
			r.fail(bad + " WARN/ERROR line(s) of a failing kind during the strike (first: " + firstBad() + ")");
		}
		if (cmdFails > 0) {
			r.fail(cmdFails + " strike command(s) threw");
		}
		if (over1000 > 0) {
			r.fail(over1000 + " tick(s) over 1 s (worst " + f(worst) + " ms)");
		}
		if (forcedAfter != forcedBefore) {
			r.fail("force-loaded chunks not released: " + forcedBefore + " before, " + forcedAfter + " after");
		}
		if (heldAfter != 0) {
			r.fail("the strike's chunk tickets not released: " + heldAfter + " chunks still held");
		}
		if (strikesLeft > 0 || editsLeft > 0) {
			r.fail("the strike is not gone: " + strikesLeft + " on, " + editsLeft + " edits waiting");
		}
		if (throwsLeft > 0) {
			r.fail(throwsLeft + " instanced throws still in flight after the strike and 20 s");
		}
		if (fallingLeft > 0) {
			r.fail(fallingLeft + " falling block entities still alive after the strike and 20 s");
		}
		if (floorAfter.holes() > floorBefore.holes()) {
			r.fail("the world's floor taken away: " + (floorAfter.holes() - floorBefore.holes()) + " columns with no bedrock at y " + level.getMinY());
		}
		if (PIT) {
			// (the pit's run judges the floor, the log and the strike's end only: the land is the pit's)
			r.summary = f(runTicks / 20.0) + " | " + (long) secs(t0) + " | " + f(worst) + " | " + over50 + " | " + lines.size() + " | " + fl.components() + " | " + light.bad();
			return;
		}
		if (fl.components() > floatBefore.components()) {
			r.fail(fl.components() + " floating pieces (" + fl.blocks() + " blocks, " + fl.logs() + " logs, " + fl.leaves() + " leaves)");
		}
		if (derived.badHeights() > derivedBefore.badHeights() || derived.badSky() > derivedBefore.badSky()) {
			r.fail(derived.badHeights() + " heightmap and " + derived.badSky() + " sky-light source values not as the blocks say");
		}
		if (light.bad() > lightBefore.bad()) {
			r.fail(light.bad() - lightBefore.bad() + " columns with the sky light not 15 on top (" + light.badNear() + " near the target)");
		}
		if (spec.docR() > 0 && shape.craterR() < spec.docR() * 0.5) {
			r.fail("crater too small: radius " + shape.craterR() + ", documented " + spec.docR());
		}
		if (spec.docDepth() > 0 && shape.bowlMedian() < spec.docDepth() * 0.4) {
			r.fail("crater too shallow: median drop " + f(shape.bowlMedian()) + ", documented depth " + spec.docDepth());
		}
		if (spec.docFlatten() > 0 && shape.flattenR() < spec.docFlatten() * 0.5) {
			r.fail("trees left standing: cleared out to " + shape.flattenR() + ", documented " + spec.docFlatten());
		}
		String ts = f(runTicks / 20.0);
		r.summary = ts + " | " + r.wallSeconds + " | " + f(worst) + " | " + over50 + " | " + lines.size() + " | " + fl.components() + " | " + light.bad();
	}

	private double firstTicks(int n) {
		double s = 0;
		for (int i = 0; i < Math.min(n, tickMs.size()); i++) {
			s += tickMs.get(i);
		}
		return s;
	}

	private String firstBad() {
		for (LogCapture.Line l : lines) {
			String m = l.message();
			if (l.level().equals("ERROR") || m.contains("strike command failed") || m.contains("Serialization errors") || m.contains("Can't keep up") || !l.thrown().isEmpty()) {
				return trim(m, 100);
			}
		}
		return "";
	}

	private static String trim(String s, int n) {
		s = s.replace('\n', ' ').replace('\r', ' ');
		return s.length() <= n ? s : s.substring(0, n) + "...";
	}

	/** Let the land and the player go. */
	private void cleanup() {
		try {
			TickTimer.sink = null;
			server.tickRateManager().stopSprinting();
			if (player != null) {
				server.getPlayerList().remove(player);
			}
			if (pitPlayer != null) {
				server.getPlayerList().remove(pitPlayer);
			}
			for (ChunkPos p : chunks) {
				level.getChunkSource().removeTicketWithRadius(LAND_TICKET, p, 2);
			}
			TestLand.REGIONS.remove(region);
		} catch (RuntimeException e) {
			e.printStackTrace();
		}
		if (phase != Phase.TEARDOWN) {
			phase = Phase.TEARDOWN;
		}
	}

	private void finish() {
		if (phase == Phase.DONE) {
			return;
		}
		phase = Phase.DONE;
		Report.add(res);
		OrbitalGameTests.done(spec.key());
		System.out.println("[orbital-test] " + spec.key() + ": " + (res.failed ? "FAILED" : "passed") + " " + res.failures);
		// (fail() throws, and succeed() ends the test: both run from the test's own tick, where the framework catches them)
		String why = String.join("; ", res.failures);
		helper.runAfterDelay(1, () -> {
			if (res.failed) {
				helper.fail(why.length() > 400 ? why.substring(0, 400) + "..." : why);
			} else {
				helper.succeed();
			}
		});
	}
}
