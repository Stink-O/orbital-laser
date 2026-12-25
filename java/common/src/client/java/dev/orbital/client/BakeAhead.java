package dev.orbital.client;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.backend.api.BackendRenderPipeline;
import dev.orbital.OrbitalMod;
import dev.orbital.client.mixin.PipelineCacheAccessor;
import dev.orbital.client.fx.Looks;
import dev.orbital.early.DriverCache;
import dev.orbital.client.mixin.RenderSystemAccessor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

/**
 * Every laser's programs baked to disk ahead of its first pick. After an install or a driver update a laser's first pick waited on
 * the driver's compiler: the World Eater 51.8 s of LOADING, the Downfall 19 s, the Sky Breaks 17 s (java/docs/round-2026-12-01-port/
 * resweep.md, `rcold`); with its binaries in the program cache (GlPrograms) the same pick takes about a second. So once a world is
 * joined and the game has been idle a while, each laser's passes are translated as the game translates them (its own pipeline
 * builder, on a background thread) and handed to the shader builder (GlBuilder, a process of its own) to write their binaries to
 * the cache, one at a time, and nothing more: no program comes into the game, so the game pays neither the driver's memory nor a
 * pause for it (the old build-ahead, `-Dorbital.warmup.ahead`, loaded every program into the game: +0.8 GB). When the laser is picked,
 * its programs are loaded from the cache in a few hundred ms.
 *
 * Where the driver's cache of finished programs can be handed to the next start (DriverCache: NVIDIA on Linux), each program on disk is
 * also primed: drawn once in the primer (GlBuilder.Primer), so that the next start's first draw of it is quick. The programs the game
 * itself built or loaded this session (`used`) come first, a world warp's and the depth merges' too: the game's own finished copies go
 * when the primed cache is taken over. The primer writes only as it ends normally, so it is ended after a few programs, whenever a
 * compile comes next, and as soon as the game has work of its own; only then do its programs count (PrimeQueue).
 *
 * Order: the laser chosen, its page of the wheel, the rest of the wheel, all at the QUALITY chosen, then their other QUALITY's stages. It
 * waits while the game builds anything of its own (a pick: LOADING), while a strike is on, for 20 s of quiet after either and after
 * joining, and while the machine has less than 6 GB free; a pick that needs the builder while a bake is with it takes it (the bake of
 * that very program is waited for; another is ended and done again later). It resumes in the next session where it left off: what is
 * already in the cache is found there (its key is the text's hash), and a session that finds everything there bakes nothing.
 *
 * Only the strike passes (the full pass and QUALITY FAST's stages) are baked: the world warps' terrain pipelines are made from the
 * terrain renderer's own (the game's or Sodium's) as it draws, and the depth merges are built as a world opens; both are small. Where
 * the driver hands out no binaries (a Mac) there is nothing to keep, and this does nothing.
 *
 * `-Dorbital.bake=off` leaves it off; `-Dorbital.bake.roomMb=N` (default 6144) the memory free it waits for, `-Dorbital.bake.quiet=S`
 * (default 20) the quiet; `-Dorbital.bake.prime=off` primes nothing.
 */
public final class BakeAhead {
	private BakeAhead() {}

	static final boolean ON = !"off".equals(System.getProperty("orbital.bake"));
	/** The machine's memory free (ShaderWarmup.available) before a program goes to the builder: the biggest takes ~3.5 GB of it. */
	private static final long ROOM = Long.getLong("orbital.bake.roomMb", 6144L) << 20;
	private static final long QUIET_NS = Long.getLong("orbital.bake.quiet", 20L) * 1_000_000_000L;

	/** One program of a pass, as the game makes it (StrikePasses.Recipe), and its pipeline's name. */
	private record Recipe(StrikePasses.Recipe of) {
		String name() {
			return ShaderWarmup.PASS_PREFIX + of.shader() + "_post";
		}
	}

	private static boolean off;
	private static List<Recipe> plan;
	private static int next;
	private static PipelineCache planCache;
	private static long quietSince;
	private static long sessionT0;
	private static int baked, there, skipped, failedN;
	private static long bakedMs;
	private static boolean saidStart, saidDone, saidRoom;
	/** When the machine's free memory was last found short (asked again 2 s later). */
	private static long roomAsked;

	// ---- the one program under way (render thread, but for the translation's hand-over) ----
	private static Recipe cur;
	private static CompletableFuture<?> translation;
	/** The pipeline whose translation is BakeAhead's now (ShaderWarmup.translated and step ask). */
	private static volatile String translatingName;
	private static volatile BackendRenderPipeline.CreateInfo gotInfo;
	private static volatile Map<BackendRenderPipeline.CreateInfo.Shader, String> gotSrc;
	private static BackendRenderPipeline.CreateInfo info;
	private static Map<BackendRenderPipeline.CreateInfo.Shader, String> src;
	private static String inline;
	private static String curKey;
	private static CompletableFuture<GlBuilder.Result> build;
	private static long buildT0;

	// ---- the primer (one program at a time, never while a compile of this one's is under way) ----
	private static final PrimeQueue PRIMES = new PrimeQueue();
	private static CompletableFuture<GlBuilder.Primed> priming;
	private static long primeT0;
	/** The primer is up, to be ended normally by `save`. */
	private static boolean primerUp;
	/** The primer ending normally, the driver writing what it finished. */
	private static CompletableFuture<GlBuilder.Primed> saving;
	/** When the machine's memory was last looked at for the prime under way (primeGivesWay). */
	private static long primeRoomAsked;
	private static int primedN;
	private static long primedMs;
	/** The game has taken the program under way as its own (GlPrograms.build of the same key): it is never ended for another. */
	private static boolean attached;
	/** The program under way was ended for the game's: it is done again later. */
	private static boolean preempted;
	/** The keys worked out for each pipeline this session (GlPrograms checks the game's against them: see check). */
	private static final Map<String, Set<String>> KEYS = new HashMap<>();
	private static final Set<String> WARNED = new HashSet<>();

	// ---- the pipeline StrikePasses makes for a recipe, caught on its way to ShaderWarmup (capture) ----
	private static boolean capturing;
	private static RenderPipeline captured;

	/** Each client tick, from ShaderWarmup.tick (render thread). */
	static void tick() {
		if (!ON || off) {
			return;
		}
		try {
			step();
		} catch (Throwable t) {
			off = true;
			OrbitalMod.LOGGER.warn("orbital: baking the programs ahead stopped (each laser builds when first picked, as before)", t);
			clear();
		}
	}

	private static void step() {
		long now = System.nanoTime();
		if (build != null) {
			pollBuild();
		}
		if (translation != null) {
			pollTranslation();
		}
		if (priming != null) {
			pollPrime();
		}
		if (saving != null) {
			pollSave();
		}
		boolean idle = idle();
		if (!idle) {
			quietSince = now;
			if (priming != null) {
				primeGivesWay(now);
			}
		}
		if (build != null || translation != null || priming != null || saving != null) {
			return;
		}
		if (!idle) {
			save();
			return;
		}
		if (quietSince == 0L) {
			quietSince = now;
		}
		if (now - quietSince < QUIET_NS) {
			return;
		}
		PipelineCache cache = RenderSystemAccessor.orbital$currentCache();
		if (cache == null) {
			return;
		}
		if (!GlPrograms.bakeable()) {
			off = true;
			clear();
			OrbitalMod.LOGGER.info("orbital: no programs baked ahead ({}): each laser's are built when it is first picked",
					GlBuilder.usable() ? "this driver's binaries are not kept" : "this driver hands out no program binaries, or the shader builder is off");
			return;
		}
		if (cache != planCache) {
			// (the first time, and after a resource reload: the plan again; what is already in the cache is found there)
			plan = plan();
			planCache = cache;
			next = 0;
		}
		if (PRIMES.full()) {
			save();
			return;
		}
		if (next >= plan.size() && !PRIMES.waits()) {
			if (primerUp) {
				save();
				return;
			}
			if (!saidDone) {
				saidDone = true;
				if (baked > 0) {
					OrbitalMod.LOGGER.info("orbital: every laser's programs are on disk ({} baked now in {} s of the builder's time, {} were there already, {} left to the game; {} primed for the next start in {} s; {} s since baking began)",
							baked, String.format("%.0f", bakedMs / 1000.0), there, skipped + failedN, primedN, String.format("%.0f", primedMs / 1000.0),
							String.format("%.0f", (now - sessionT0) / 1e9));
				} else {
					dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: every laser's programs are on disk ({} there already, {} left to the game; {} primed now for the next start in {} s)",
							there, skipped + failedN, primedN, String.format("%.0f", primedMs / 1000.0));
				}
			}
			return;
		}
		if (now - roomAsked < 2_000_000_000L) {
			return;
		}
		long free = ShaderWarmup.available();
		// (and package 1's memory guard: on Windows the commit headroom, which runs out before the free memory does; the most one
		// program's compile is taken to need, with what compiles already under way claim. Room's own figures only: SafeMode.room's
		// WARN and the plate's WAITING FOR MEMORY are for a laser the player picked, and its give-up after 60 s is not for a bake)
		if (free < ROOM || !dev.orbital.safe.Room.fitsNow(dev.orbital.safe.Room.MOST)) {
			roomAsked = now;
			save();
			if (!saidRoom) {
				saidRoom = true;
				dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: baking ahead waits for {} MB free ({} MB now)", ROOM >> 20, free >> 20);
			}
			return;
		}
		saidRoom = false;
		if (primeNext(now)) {
			return;
		}
		if (next >= plan.size()) {
			return; // (what was queued was not to be primed after all)
		}
		if (!saidStart) {
			saidStart = true;
			sessionT0 = now;
			dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: baking every laser's programs to disk ahead of their first pick ({} programs; in the shader builder's process, one at a time, while the game is idle; nothing is loaded into the game)",
					plan.size());
		}
		startNext(cache);
	}

	/** Whether the game is idle enough to bake: in a world, nothing of its own being built, no LOADING, no strike on. */
	private static boolean idle() {
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null && mc.level != null && ShaderWarmup.idle() && ShaderWarmup.builtNow() && StrikeShader.lastTick() == Integer.MIN_VALUE
				&& !GlPrograms.gameBuilding();
	}

	/**
	 * The programs to bake, in order: the laser chosen, then the others in the wheel's order, its class (page) first, each pass once;
	 * every laser's at the QUALITY chosen, then the other QUALITY's.
	 */
	private static List<Recipe> plan() {
		List<dev.orbital.Laser> wheel = dev.orbital.uplink.Catalog.lasers();
		dev.orbital.Laser picked = dev.orbital.Laser.now(ClientState.laser);
		int cls = picked == null ? -1 : dev.orbital.uplink.Catalog.entry(picked.key()).cls();
		List<String> passes = new ArrayList<>();
		LinkedHashSet<String> seen = new LinkedHashSet<>();
		if (picked != null && seen.add(Looks.passOf(picked.index()))) {
			passes.add(Looks.passOf(picked.index()));
		}
		for (int turn = 0; turn < 2; turn++) {
			for (dev.orbital.Laser l : wheel) {
				boolean same = dev.orbital.uplink.Catalog.entry(l.key()).cls() == cls;
				if ((turn == 0) != same || dev.orbital.uplink.Catalog.isHidden(l.key())) {
					continue;
				}
				String n = Looks.passOf(l.index());
				if (seen.add(n)) {
					passes.add(n);
				}
			}
		}
		List<Recipe> now = new ArrayList<>(), later = new ArrayList<>();
		for (String n : passes) {
			List<Recipe> full = List.of(new Recipe(StrikePasses.fullRecipe(n)));
			List<Recipe> fast = new ArrayList<>();
			boolean lite = StrikePasses.liteOn(n);
			if (Looks.hasHalf(n) || lite) {
				// (as StrikePasses.fastReady makes them)
				for (StrikePasses.Recipe r : StrikePasses.fastRecipes(n, lite)) {
					fast.add(new Recipe(r));
				}
			}
			if (ClientState.qualityFull || fast.isEmpty()) {
				now.addAll(full);
				later.addAll(fast);
			} else {
				now.addAll(fast);
				later.addAll(full);
			}
		}
		now.addAll(later);
		return now;
	}

	/** Translates the next program not left to the game (the game's own pipeline builder, on a background thread). */
	private static void startNext(PipelineCache cache) {
		while (next < plan.size()) {
			Recipe r = plan.get(next);
			String name = r.name();
			if (ShaderWarmup.wanted(name) || GlPrograms.avoid(name)) {
				// (the game has it: built, or being built, by the game, whose build keeps its binary too, primed as `used`; or played safe
				// this session)
				skipped++;
				next++;
				continue;
			}
			RenderPipeline pipe = make(r);
			if (pipe == null) {
				skipped++;
				next++;
				continue;
			}
			ShaderSource source = ((PipelineCacheAccessor) cache).orbital$shaderSource();
			cur = r;
			gotInfo = null;
			gotSrc = null;
			translatingName = name;
			translation = RenderSystem.getDevice().compilePipeline(pipe, source, Util.backgroundExecutor());
			return;
		}
	}

	/** The game's own pipeline for `r` (StrikePasses.make, the recipe a strike's is made with), never asked of ShaderWarmup: `capture` takes it. */
	private static RenderPipeline make(Recipe r) {
		capturing = true;
		captured = null;
		try {
			RenderPipeline made = StrikePasses.make(r.of());
			return captured == made ? made : null;
		} finally {
			capturing = false;
			captured = null;
		}
	}

	private static void pollTranslation() {
		if (!translation.isDone()) {
			return;
		}
		String name = cur.name();
		boolean bad = translation.isCompletedExceptionally();
		translation = null;
		translatingName = null;
		info = gotInfo;
		src = gotSrc;
		gotInfo = null;
		gotSrc = null;
		if (bad || info == null || src == null) {
			dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: {} not baked: its shaders could not be translated", name);
			skipped++;
			finish();
			return;
		}
		if (!idle()) {
			// (the game has work of its own now: this one is translated again once it is idle, which is quick)
			closeModules();
			clearCurrent();
			return;
		}
		inline = ShaderWarmup.inlining(name);
		bakeOrNext();
	}

	/** The program under way at its `inline`: already on disk, baked now, or (it does not build so) the same as the driver builds it. */
	private static void bakeOrNext() {
		String name = cur.name();
		String[] vf = ShaderWarmup.texts(src, info, inline);
		curKey = GlPrograms.key(vf[0], vf[1], null);
		KEYS.computeIfAbsent(name, k -> new HashSet<>()).add(curKey);
		switch (GlPrograms.onDisk(curKey)) {
			case GlPrograms.BINARY -> {
				there++;
				toPrime(name, curKey);
				finish();
			}
			case GlPrograms.FAILS -> {
				if (inline != null) {
					inline = null; // (as the game does after it: ShaderWarmup's retry)
					bakeOrNext();
				} else {
					failedN++;
					finish();
				}
			}
			default -> {
				attached = false;
				preempted = false;
				save(); // (what the primer has drawn is not left at risk for as long as a compile takes)
				buildT0 = System.nanoTime();
				build = GlPrograms.bake(name, vf[0], vf[1], curKey);
			}
		}
	}

	private static void pollBuild() {
		if (!build.isDone()) {
			return;
		}
		GlBuilder.Result r = build.getNow(null);
		build = null;
		long ms = (System.nanoTime() - buildT0) / 1_000_000L;
		String name = cur.name();
		GlBuilder.Kind kind = r == null ? GlBuilder.Kind.NONE : r.kind();
		switch (kind) {
			case OK -> {
				baked++;
				bakedMs += ms;
				dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: baked {} in {} s{}", name, String.format("%.1f", ms / 1000.0), attached ? " (the game took it)" : "");
				toPrime(name, curKey);
				finish();
			}
			case FAILED -> {
				GlPrograms.markFailed(curKey);
				if (inline != null) {
					inline = null;
					bakeOrNext();
				} else {
					failedN++;
					OrbitalMod.LOGGER.info("orbital: {} not baked: the driver did not build it (the game says why when it is picked)", name);
					finish();
				}
			}
			case NONE -> {
				if (preempted) {
					// (ended for a program the game needed: again, from its translation, once the game is idle again)
					dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: baking {} gave way to the game's own build; it is done again later", name);
					closeModules();
					clearCurrent();
				} else {
					skipped++;
					finish();
					if (!GlBuilder.usable()) {
						off = true;
						OrbitalMod.LOGGER.info("orbital: baking the programs ahead stopped: the shader builder is off");
					}
				}
			}
		}
	}

	// ---- priming for the next start (PrimeQueue) -------------------------------------------------------------------------------

	/** Program `key` of pipeline `name` is on disk: primed for the next start, unless it is already. */
	private static void toPrime(String name, String key) {
		if (GlBuilder.primes() && !GlPrograms.avoid(name) && !DriverCache.primed(key)) {
			PRIMES.add(new PrimeQueue.Program(name, key, GlPrograms.passOf(name)));
		}
	}

	/** Hands the primer the next program waiting, if there is one. */
	private static boolean primeNext(long now) {
		dev.orbital.Laser picked = dev.orbital.Laser.now(ClientState.laser);
		String chosen = picked == null ? "" : Looks.passOf(picked.index());
		PrimeQueue.Program p;
		while ((p = PRIMES.next(chosen)) != null) {
			if (GlPrograms.onDisk(p.key()) != GlPrograms.BINARY) {
				PRIMES.skipped();
				continue;
			}
			primeT0 = now;
			primeRoomAsked = 0L;
			priming = GlPrograms.prime(p.name(), p.key());
			return true;
		}
		return false;
	}

	private static void pollPrime() {
		if (!priming.isDone()) {
			return;
		}
		GlBuilder.Primed r = priming.getNow(GlBuilder.Primed.DIED);
		priming = null;
		primerUp = r == GlBuilder.Primed.OK || r == GlBuilder.Primed.SKIPPED;
		switch (r) {
			case OK -> {
				long ms = (System.nanoTime() - primeT0) / 1_000_000L;
				primedMs += ms;
				PRIMES.drawn(ms);
			}
			case SKIPPED -> PRIMES.skipped();
			case ENDED -> PRIMES.lost(false);
			case DIED -> PRIMES.lost(true);
			case OFF -> PRIMES.stop();
		}
	}

	/** Has the primer end normally, if one is up. */
	private static void save() {
		if (primerUp && priming == null && saving == null) {
			primerUp = false;
			saving = GlBuilder.primerSave();
		}
	}

	private static void pollSave() {
		if (!saving.isDone()) {
			return;
		}
		GlBuilder.Primed r = saving.getNow(GlBuilder.Primed.DIED);
		saving = null;
		if (r != GlBuilder.Primed.OK) {
			PRIMES.lost(r == GlBuilder.Primed.DIED);
			return;
		}
		for (PrimeQueue.Program p : PRIMES.saved()) {
			DriverCache.markPrimed(p.key());
			primedN++;
		}
	}

	/**
	 * The game has work of its own (a pick, a strike) with a prime under way. The primer holds neither the card nor the game's frames, and
	 * runs at the lowest priority, so the program under way is finished and no other started; but its memory is the game's if the machine
	 * is short of it.
	 */
	private static void primeGivesWay(long now) {
		if (now - primeRoomAsked > 2_000_000_000L) {
			primeRoomAsked = now;
			if (ShaderWarmup.available() < ROOM) {
				GlBuilder.primerEnd();
			}
		}
	}

	/** The program under way is done with (baked, there already, or left): the next. */
	private static void finish() {
		closeModules();
		clearCurrent();
		next++;
	}

	private static void clearCurrent() {
		cur = null;
		info = null;
		src = null;
		inline = null;
		curKey = null;
		attached = false;
		preempted = false;
	}

	private static void clear() {
		if (build != null && !attached) {
			GlBuilder.giveWay(build);
		}
		build = null;
		GlBuilder.primerEnd();
		PRIMES.stop();
		priming = null;
		saving = null;
		translation = null;
		translatingName = null;
		closeModules();
		clearCurrent();
	}

	/** The translation's SPIR-V modules (native memory), which the game frees as it finishes a pipeline: this never finishes one. */
	private static void closeModules() {
		if (info == null) {
			return;
		}
		for (BackendRenderPipeline.CreateInfo.Shader s : info.shaders()) {
			try {
				s.module().close();
			} catch (Throwable ignored) {
				// (freed already)
			}
		}
	}

	// ---- for ShaderWarmup and GlPrograms ---------------------------------------------------------------------------------------

	/** ShaderWarmup.want: true if `pipe` is the one this is having StrikePasses make (render thread): it is not the game's. */
	static boolean capture(RenderPipeline pipe) {
		if (!capturing) {
			return false;
		}
		captured = pipe;
		return true;
	}

	/** Whether pipeline `name`'s translation is this one's now (the game's of the same waits for it: ShaderWarmup.step). */
	static boolean translating(String name) {
		return name.equals(translatingName);
	}

	/** The game's pipeline builder has translated a pipeline (its thread): kept, and true, if it is the one this asked for. */
	static boolean translated(BackendRenderPipeline.CreateInfo info, Map<BackendRenderPipeline.CreateInfo.Shader, String> src) {
		if (!info.name().equals(translatingName)) {
			return false;
		}
		gotSrc = src;
		gotInfo = info;
		return true;
	}

	/**
	 * The game needs the builder for program `key` (GlPrograms.build; render thread): if this is baking that very program, the game
	 * takes the bake's build as its own (returned); otherwise a bake under way gives way (it is ended, and done again later) unless the
	 * game has nothing else with the builder and the machine has room for two compiles at once (ShaderWarmup.ROOM_FOR_TWO).
	 */
	static CompletableFuture<GlBuilder.Result> giveWay(String key, boolean gameBusy) {
		if (priming != null && !ShaderWarmup.roomForTwo()) {
			GlBuilder.primerEnd(); // (drawn again later)
		}
		if (build == null || build.isDone()) {
			return null;
		}
		if (key.equals(curKey)) {
			attached = true;
			return build;
		}
		if (attached || preempted || (!gameBusy && ShaderWarmup.roomForTwo())) {
			return null;
		}
		preempted = true;
		GlBuilder.giveWay(build);
		return null;
	}

	/**
	 * The game's key for pipeline `name` (GlPrograms, as it starts one): if this baked the same pipeline under other keys this session,
	 * the game's recipe and this one's have parted (a bake that the game never finds): said once.
	 */
	static void check(String name, String key) {
		Set<String> mine = KEYS.get(name);
		if (mine != null && !mine.contains(key) && WARNED.add(name)) {
			OrbitalMod.LOGGER.warn("orbital: {}'s program baked ahead is not the one the game builds (its text differs): it is built when picked", name);
		}
	}

	/** The game has loaded program `key` for pipeline `name` (GlPrograms; render thread): it is primed for the next start before any it has not. */
	static void used(String name, String key) {
		if (ON && !off) {
			toPrime(name, key);
		}
	}

	/** For the control channel and tests: baked, already there, left to the game, of the plan's size; or null before a plan. */
	static int[] counts() {
		return plan == null ? null : new int[] {baked, there, skipped + failedN, plan.size(), next};
	}
}
