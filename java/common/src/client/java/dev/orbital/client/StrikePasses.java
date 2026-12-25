package dev.orbital.client;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import dev.orbital.OrbitalMod;
import dev.orbital.client.fx.Look;
import dev.orbital.client.fx.Looks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;

/**
 * The strike passes' pipelines and their life: each pass (client/fx/Looks: passes.txt) made into the game's RenderPipelines when first
 * wanted, its full-size pass or QUALITY FAST's half-size stage and join, asked of ShaderWarmup (built in the background, never on the
 * render thread), let go by LaserResidency and built again from the disk, and baked ahead by BakeAhead with the very same recipe
 * (`build`). The Rust builds every pass at build time (mod/build.rs, src/passbuild.rs); here only the chosen laser's at the start.
 *
 * <p>Callers: StrikeShader (its public API: wantChosen, chosenBuilt, ...), StrikeDraw (the pipelines a draw uses), StrikePrime,
 * BakeAhead, LaserResidency.
 */
final class StrikePasses {
	private StrikePasses() {}

	// the passes' inputs by the names the translated GLSL gives them: the world's picture (binding 0), its depth (1), the Frame
	// uniform block (4) and the table (5, an R32_UINT texture here where Horizon has a storage buffer)
	static final String SCENE = "_group_0_binding_0_fs";
	static final String DEPTH = "_group_0_binding_1_fs";
	static final String FRAME = "Frame_block_0Fragment";
	static final String DATA = "_group_0_binding_5_fs";
	// the half-size stage's two pictures, which fs_join reads (bindings 6 and 7 of the original's pass)
	static final String HALF_PICTURE = "_group_0_binding_6_fs";
	static final String HALF_EXTRA = "_group_0_binding_7_fs";

	/** Each pass by its name, its pipelines made when first wanted. */
	static final Map<String, Pass> PASSES = new HashMap<>();

	/** One pass (passes.txt's row) and the pipelines made of it so far. */
	static final class Pass {
		final String name;
		/** Whether it reads its strike's table (Looks.readsTable). */
		final boolean data;
		/** The full-size pipeline (QUALITY FULL, or FAST without a half-size stage), and whether it did not compile. */
		RenderPipeline pipeline;
		boolean failed;
		// QUALITY FAST: fs_half into two half-size pictures, then fs_join over the world
		RenderPipeline half;
		/** The half-size stage's other program where the translation splits it (tools/build_shader.py's 4f: NAME_halfin), else null. */
		RenderPipeline halfIn;
		RenderPipeline join;
		boolean fastFailed;
		/** Whether half, halfIn and join were made from the laser's [lite] files (`/orbital lite LASER on`: Looks.LITE_FILES). */
		boolean fastLite;

		Pass(String name, boolean data) {
			this.name = name;
			this.data = data;
		}
	}

	/** Pass `name`, made (no pipeline yet) if it was not. */
	static Pass pass(String name) {
		return PASSES.computeIfAbsent(name, n -> new Pass(n, Looks.readsTable(n)));
	}

	/** The pass laser `laser` (Net.StrikeFx.laser) draws with now. */
	static Pass ofLaser(int laser) {
		return pass(Looks.passOf(laser));
	}

	/** The pass's full-size pipeline, made (and asked of ShaderWarmup) the first time it is wanted. */
	static RenderPipeline full(Pass p) {
		if (p.pipeline == null) {
			p.pipeline = build(p, p.name, false, 1, ColorTargetState.DEFAULT.format());
		}
		return p.pipeline;
	}

	// ---- [lite] the look-similar QUALITY FAST files (`/orbital lite LASER on|off`; java/docs/round-2026-12-01-port/lite.md) ------

	/** The pass names a lite switch's word stands for: a laser's key (its pass), or `all` (every pass with lite files). */
	static List<String> litePasses(String key) {
		List<String> out = new ArrayList<>();
		if (key.equals("all")) {
			out.addAll(Looks.LITE_FILES.keySet());
			return out;
		}
		Look l = Looks.byKey(key);
		String n = l != null ? l.passNow() : key;
		if (Looks.LITE_FILES.containsKey(n)) {
			out.add(n);
		}
		return out;
	}

	/** The lite switches on at the start: `-Dorbital.lite=KEY,...` (off by default). */
	static List<String> liteDefaults() {
		List<String> out = new ArrayList<>();
		for (String k : System.getProperty("orbital.lite", "").split(",")) {
			if (!k.isBlank()) {
				out.addAll(litePasses(k.trim()));
			}
		}
		return out;
	}

	/** Whether pass `n`'s lite switch is on (and it has lite files). */
	static boolean liteOn(String n) {
		return Looks.LITE_FILES.containsKey(n) && ClientState.lite.contains(n);
	}

	/**
	 * Whether pass `p` draws QUALITY FAST's half-size stage and join now (a pass with one, or one whose lite switch gives it one, at
	 * FAST); if its lite switch changed since its stages were made, they are made again from the other files when next wanted.
	 */
	static boolean fastWanted(Pass p) {
		boolean lite = liteOn(p.name);
		if (p.fastLite != lite) {
			p.half = null;
			p.halfIn = null;
			p.join = null;
			p.fastFailed = false;
			p.fastLite = lite;
		}
		// (a pass played safe after the last session ended in it, SafeMode, draws at FAST whatever QUALITY says)
		return (Looks.hasHalf(p.name) || lite) && (!ClientState.qualityFull || SafeMode.avoid(p.name));
	}

	/** The pass's QUALITY FAST pipelines, made when first wanted; false (and FULL from then on) if they do not compile. */
	static boolean fastReady(Pass p) {
		if (p.fastFailed) {
			return false;
		}
		if (p.half == null) {
			for (Recipe r : fastRecipes(p.name, p.fastLite)) {
				RenderPipeline made = build(p, r.shader(), r.halfPictures(), r.targets(), r.format());
				switch (r.stage()) {
					case HALF -> p.half = made;
					case HALF_IN -> p.halfIn = made;
					default -> p.join = made;
				}
			}
		}
		if (ShaderWarmup.failed(p.half) || ShaderWarmup.failed(p.join) || (p.halfIn != null && ShaderWarmup.failed(p.halfIn))) {
			p.fastFailed = true;
			OrbitalMod.LOGGER.error("The {} shader's half-size stage did not compile: QUALITY FAST draws at full size until the game restarts", p.name);
			SafeMode.event("the " + p.name + " pass's half-size stage did not compile");
			return false;
		}
		return ShaderWarmup.ready(p.half) && ShaderWarmup.ready(p.join) && (p.halfIn == null || ShaderWarmup.ready(p.halfIn));
	}

	/**
	 * Whether the pass's half-size stage is two programs (tools/build_shader.py's step 4f: NAME_halfin.fsh beside NAME_half.fsh), each
	 * one side of a branch that is the same over the whole picture, the other side's pixels discarded: both are drawn, one after the
	 * other, into the same pictures, and every pixel is written once, as by the whole stage. Each fits NVIDIA's OpenGL compiler whole
	 * (inlined: ShaderWarmup.INLINE_ALL) where the whole stage did not (java/docs/round-2026-12-01-port/passes.md).
	 */
	static boolean splitHalf(String name) {
		return StrikePasses.class.getResource("/assets/orbitallaser/shaders/post/" + name + "_halfin.fsh") != null;
	}

	// ---- the recipe: what `build` is handed for each program of a pass (BakeAhead bakes with the same) -------------------------

	/** Which of a pass's programs a recipe is. */
	enum Stage { FULL, HALF, HALF_IN, JOIN }

	/** One program of a pass as `build` makes it: its shader, whether it reads the half pictures, its targets and their format. */
	record Recipe(String pass, Stage stage, String shader, boolean halfPictures, int targets, GpuFormat format) {}

	/** The full-size pass's recipe. */
	static Recipe fullRecipe(String pass) {
		return new Recipe(pass, Stage.FULL, pass, false, 1, ColorTargetState.DEFAULT.format());
	}

	/**
	 * QUALITY FAST's recipes, in the order they are built and drawn: the half stage, its other side where split (4f), the join; from
	 * the laser's [lite] files instead when `lite` (Looks.LITE_FILES).
	 */
	static List<Recipe> fastRecipes(String pass, boolean lite) {
		String[] files = lite ? Looks.LITE_FILES.get(pass) : null;
		List<Recipe> out = new ArrayList<>();
		out.add(new Recipe(pass, Stage.HALF, files != null ? files[0] : pass + "_half", false, 2, GpuFormat.RGBA16_FLOAT));
		if (files != null ? files[1] != null : splitHalf(pass)) {
			out.add(new Recipe(pass, Stage.HALF_IN, files != null ? files[1] : pass + "_halfin", false, 2, GpuFormat.RGBA16_FLOAT));
		}
		out.add(new Recipe(pass, Stage.JOIN, files != null ? files[2] : pass + "_join", true, 1, ColorTargetState.DEFAULT.format()));
		return out;
	}

	/**
	 * The pipeline recipe `r` makes, as a strike's would be made, for BakeAhead: of a pass of its own (not one of PASSES, which the game
	 * draws with), and asked of ShaderWarmup, where BakeAhead.capture takes it instead.
	 */
	static RenderPipeline make(Recipe r) {
		return build(new Pass(r.pass(), Looks.readsTable(r.pass())), r.shader(), r.halfPictures(), r.targets(), r.format());
	}

	/**
	 * A pipeline of pass `p` from shader `shader` (shaders/post/SHADER.fsh): the bindings it reads (the scene, the depth, the Frame
	 * block; the table if the pass reads one; the half pictures for a join; the block atlas if its GLSL samples it), `targets` colour
	 * targets of `format`. Its name is `orbitallaser:pipeline/SHADER_post` (ShaderWarmup.PASS_PREFIX: INLINE_ALL and the program cache
	 * go by it). Asked of ShaderWarmup and handed to the shader builder's prime (GlBuilder.primeWith).
	 */
	private static RenderPipeline build(Pass p, String shader, boolean halfPictures, int targets, GpuFormat format) {
		BindGroupLayout.Builder layout = BindGroupLayout.builder()
				.withUniform(SCENE, UniformType.COMBINED_IMAGE_SAMPLER)
				.withUniform(DEPTH, UniformType.COMBINED_IMAGE_SAMPLER)
				.withUniform(FRAME, UniformType.UNIFORM_BUFFER);
		if (p.data) {
			layout.withUniform(DATA, UniformType.COMBINED_IMAGE_SAMPLER);
		}
		if (halfPictures) {
			layout.withUniform(HALF_PICTURE, UniformType.COMBINED_IMAGE_SAMPLER).withUniform(HALF_EXTRA, UniformType.COMBINED_IMAGE_SAMPLER);
		}
		boolean atlas = drawsBlocks(shader);
		if (atlas) {
			layout.withUniform(BlockAtlas.ATLAS, UniformType.COMBINED_IMAGE_SAMPLER).withUniform(BlockAtlas.RECTS, UniformType.COMBINED_IMAGE_SAMPLER);
		}
		RenderPipeline.Builder b = RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
				.withVertexShader(OrbitalMod.id("post/strike"))
				.withFragmentShader(OrbitalMod.id("post/" + shader))
				.withLocation(OrbitalMod.id("pipeline/" + shader + "_post"))
				.withBindGroupLayout(layout.build());
		for (int i = 0; i < targets; i++) {
			b.withColorTargetState(i, new ColorTargetState(Optional.empty(), format, ColorTargetState.WRITE_ALL));
		}
		RenderPipeline pipe = b.build();
		if (atlas) {
			ATLAS_PIPES.put(pipe, Boolean.TRUE);
		}
		// (drawn once in the shader primer, with what `bind` binds here, so the driver keeps it finished for the next start: GlBuilder.Primer)
		GlBuilder.primeWith(pipe.getLocation().toString(), GlBuilder.Prime.spec(pipe, primeSamplers(p, halfPictures, atlas), PRIME_LINEAR));
		// (built in the background, never compiled on the render thread: ShaderWarmup)
		ShaderWarmup.want(pipe);
		return pipe;
	}

	/** The pipelines whose pass samples the block atlas (bindings 8 and 10). */
	static final Map<RenderPipeline, Boolean> ATLAS_PIPES = new java.util.IdentityHashMap<>();

	/** Whether the generated pass `shader` samples the block atlas (its GLSL names binding 8: a stage may leave it out). */
	static boolean drawsBlocks(String shader) {
		try (java.io.InputStream in = StrikePasses.class.getResourceAsStream("/assets/orbitallaser/shaders/post/" + shader + ".fsh")) {
			return in != null && new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).contains(BlockAtlas.ATLAS);
		} catch (java.io.IOException e) {
			return false;
		}
	}

	/** The samplers `bind` filters linearly (the scene's picture); every other one is NEAREST. */
	private static final java.util.Set<String> PRIME_LINEAR = java.util.Set.of(SCENE);

	/**
	 * What `bind` hands a pass's samplers, by uniform name, as formats (GlBuilder.Prime): the scene's copy, the depth (the merged
	 * one with Distant Horizons or the far ground, else the game's own), the table, FAST's two half-size pictures, the block atlas
	 * and its sprites' rectangles.
	 */
	private static Map<String, GpuFormat> primeSamplers(Pass p, boolean halfPictures, boolean atlas) {
		Map<String, GpuFormat> m = new java.util.LinkedHashMap<>();
		m.put(SCENE, GpuFormat.RGBA8_UNORM);
		GpuFormat depth = GpuFormat.R32_FLOAT;
		if (!((StrikeShader.DH_LOADED && ClientState.dhDepth) || StrikeShader.farGround)) {
			try {
				depth = Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTexture().getFormat();
			} catch (Throwable t) {
				// (the merged depth's, as the default)
			}
		}
		m.put(DEPTH, depth);
		if (p.data) {
			m.put(DATA, GpuFormat.R32_UINT);
		}
		if (halfPictures) {
			m.put(HALF_PICTURE, GpuFormat.RGBA16_FLOAT);
			m.put(HALF_EXTRA, GpuFormat.RGBA16_FLOAT);
		}
		if (atlas) {
			m.put(BlockAtlas.ATLAS, GpuFormat.RGBA8_UNORM);
			m.put(BlockAtlas.RECTS, GpuFormat.RGBA32_FLOAT);
		}
		return m;
	}

	/** The pass's pipeline if it can draw now: null while it is still being built (the strike then waits a frame). */
	static RenderPipeline readyOrWait(RenderPipeline pipe) {
		if (ShaderWarmup.failed(pipe)) {
			throw new IllegalStateException("the shader did not compile (see the log above for why)");
		}
		if (!ShaderWarmup.ready(pipe)) {
			ShaderWarmup.urgent(pipe);
			return null;
		}
		return pipe;
	}

	// ---- what is asked of ShaderWarmup, and when ---------------------------------------------------------------------------------

	/**
	 * `-Dorbital.warmup.ahead=page`: once the chosen laser's passes are built, those of the other lasers of its wheel class (BEAMS,
	 * ORBIT, BOMBS, STORMS, EARTH: uplink/Catalog) are built too, behind whatever is picked meanwhile, so the next pick in that class
	 * finds them ready; `all`: every laser's after them. Off by default (only the chosen laser's): it costs a first start the driver's
	 * time and memory for passes that may never be drawn (java/docs/round-2026-11-29-catchup/speed.md has the numbers).
	 */
	static final String AHEAD = System.getProperty("orbital.warmup.ahead", "off");

	/**
	 * The chosen laser's passes (ClientState.laser: the wheel's pick, kept between sessions), asked of ShaderWarmup: at QUALITY FAST
	 * its half-size stage and join where it has them, else its full-size pass; its world warp's terrain pipelines, if it has one; the
	 * depth merge with Distant Horizons. `now`: ahead of everything else waiting (the wheel has just picked it).
	 */
	static void wantChosen(boolean now) {
		if (StrikeShader.DH_LOADED) {
			StrikeDepth.mergePipeline();
		}
		StrikeDepth.groundPipeline();
		if (dev.orbital.client.farland.FarLand.wants()) {
			StrikeDepth.farPipeline(); // [farland] (built ahead with the rest, when the far land is on)
		}
		dev.orbital.Laser picked = dev.orbital.Laser.now(ClientState.laser);
		if (picked == null) {
			return;
		}
		String n = Looks.passOf(picked.index());
		if (drawsBoxes(picked)) {
			// (the Orrery's boxes and rubble have pipelines of their own, drawn in the game's solid pass: built with its passes, or its
			// machine would wait for them for the first seconds of the strike. Small, and kept built: not let go with the laser's passes)
			dev.orbital.client.render.OrGpuRender.want(now);
		}
		// (the world warp's pipelines, named for the laser's pass: the Fold's, the World Eater's)
		ShaderWarmup.allowWarp(n);
		if (StrikeShader.DH_LOADED) {
			dev.orbital.client.warp.DhWarp.want(n); // (and its version for Distant Horizons' far land)
		}
		if (dev.orbital.client.farland.FarLand.wants()) {
			dev.orbital.client.warp.FoldFar.want(n); // [nodh] (the Fold's grid over the far land, without Distant Horizons or under a shader pack)
		}
		List<RenderPipeline> want = passesOf(n);
		if (now) {
			// (urgent puts each at the front: the last first, so in reverse they keep their order)
			for (int i = want.size() - 1; i >= 0; i--) {
				ShaderWarmup.urgent(want.get(i));
			}
		}
		if (!"off".equals(AHEAD)) {
			// (and, behind them, the lasers a player is likeliest to pick next: those of the same wheel class, or every laser)
			List<dev.orbital.Laser> wheel = dev.orbital.uplink.Catalog.lasers();
			int cls = dev.orbital.uplink.Catalog.entry(picked.key()).cls();
			for (int turn = 0; turn < 2; turn++) {
				for (dev.orbital.Laser l : wheel) {
					boolean same = dev.orbital.uplink.Catalog.entry(l.key()).cls() == cls;
					if (l == picked || dev.orbital.uplink.Catalog.isHidden(l.key()) || (turn == 0) != same || (turn == 1 && !"all".equals(AHEAD))) {
						continue;
					}
					String m = Looks.passOf(l.index());
					ShaderWarmup.allowWarp(m);
					if (StrikeShader.DH_LOADED) {
						dev.orbital.client.warp.DhWarp.want(m);
					}
					passesOf(m);
				}
			}
		}
	}

	/**
	 * The pipelines the pass called `n` draws a strike with at the QUALITY chosen, made (and asked of ShaderWarmup) if they were
	 * not yet: its half-size stage and join at FAST where it has them, else its full-size pass (also at FAST once the half-size
	 * stage has failed to compile, as StrikeDraw then does).
	 */
	static List<RenderPipeline> passesOf(String n) {
		Pass p = pass(n);
		List<RenderPipeline> want = new ArrayList<>();
		boolean fast = fastWanted(p) && !p.fastFailed;
		if (fast) {
			fastReady(p); // (makes them; says so, and sets fastFailed, if one did not compile)
		}
		if (fast && !p.fastFailed) {
			want.add(p.half);
			if (p.halfIn != null) {
				want.add(p.halfIn);
			}
			want.add(p.join);
		} else {
			want.add(full(p));
		}
		return want;
	}

	/**
	 * Whether everything a strike of the chosen laser draws with is built (or given up on: a pass that does not compile is left
	 * out for good, and nothing more is waited for): its passes at the QUALITY chosen, its world warp's terrain pipelines for the
	 * renderer in use (the game's or Sodium's, as the terrain has been drawn with so far), the far ground's merge and Distant
	 * Horizons'. The firer's client tells the server this (ShaderWarmup.report, dev.orbital.FireHold): a strike waits for it.
	 */
	static boolean chosenBuilt() {
		dev.orbital.Laser picked = dev.orbital.Laser.now(ClientState.laser);
		if (picked == null) {
			return true;
		}
		if ((StrikeShader.DH_LOADED && !(ShaderWarmup.ready(StrikeDepth.mergePipeline()) && StrikePrime.primed(StrikeDepth.mergePipe)))
				|| !(ShaderWarmup.ready(StrikeDepth.groundPipeline()) && StrikePrime.primed(StrikeDepth.groundPipe))) {
			return false;
		}
		String n = Looks.passOf(picked.index());
		for (RenderPipeline pipe : passesOf(n)) {
			if (!ShaderWarmup.ready(pipe) || !StrikePrime.primed(pipe)) {
				return false;
			}
		}
		if (drawsBoxes(picked) && !dev.orbital.client.render.OrGpuRender.pipelinesReady()) {
			return false; // (the machine's and the rubble's pipelines: the strike is held until they are built)
		}
		return dev.orbital.client.warp.IrisWarp.settled(n) && ShaderWarmup.warpReady(n) && dev.orbital.client.warp.WarpRender.warpPrimed(n) && (!StrikeShader.DH_LOADED || dev.orbital.client.warp.DhWarp.primed(n))
				&& dev.orbital.client.warp.FoldFar.primed(n); // [nodh]
	}

	/**
	 * Whether the chosen laser's own passes and the ground's merge are built and drawn once (or given up on): what LoadScreen keeps the loading
	 * screen up for. Not the world warps' and Distant Horizons': small, and they wait for land that may not be in view.
	 */
	static boolean chosenDrawn() {
		String n = chosenPass();
		if (n == null) {
			return true;
		}
		for (RenderPipeline pipe : passesOf(n)) {
			if (!ShaderWarmup.ready(pipe) || !StrikePrime.primed(pipe)) {
				return false;
			}
		}
		return StrikeDepth.groundPipe == null || (ShaderWarmup.ready(StrikeDepth.groundPipe) && StrikePrime.primed(StrikeDepth.groundPipe));
	}

	/**
	 * Another player loaded `key` (the server's "prepare"): its passes are asked of ShaderWarmup too, behind this player's own, so
	 * a strike this client did not fire is nearer drawn from its first frame.
	 */
	static void wantLaser(String key) {
		dev.orbital.Laser l = dev.orbital.Laser.now(key);
		if (l == null) {
			return;
		}
		String n = Looks.passOf(l.index());
		ShaderWarmup.allowWarp(n);
		passesOf(n);
	}

	/**
	 * Every pass there is (each laser's, its half-size stage, the depth merge), asked of ShaderWarmup at the start, so all are
	 * built before they are wanted: the laser picked first, QUALITY's choice of each before the other. Only with
	 * `-Dorbital.warmup.all=true` (the most memory a first start can take: every pass compiled in turn).
	 */
	static void wantAll() {
		List<String> names = new ArrayList<>();
		dev.orbital.Laser picked = dev.orbital.Laser.now(ClientState.laser);
		if (picked != null) {
			names.add(Looks.passOf(picked.index()));
		}
		for (dev.orbital.Laser l : dev.orbital.Laser.ALL) {
			String n = Looks.passOf(l.index());
			if (!names.contains(n)) {
				names.add(n);
			}
		}
		if (StrikeShader.DH_LOADED) {
			StrikeDepth.mergePipeline();
		}
		StrikeDepth.groundPipeline();
		for (String n : names) {
			Pass p = pass(n);
			boolean fastFirst = fastWanted(p);
			if (fastFirst) {
				fastReady(p);
			}
			full(p);
			if (Looks.hasHalf(n) && !fastFirst) {
				fastReady(p);
			}
		}
	}

	// ---- what stays built (LaserResidency) ---------------------------------------------------------------------------------------

	/** The chosen laser's pass name, or null. */
	static String chosenPass() {
		dev.orbital.Laser picked = dev.orbital.Laser.now(ClientState.laser);
		return picked == null ? null : Looks.passOf(picked.index());
	}

	/** The pass names made so far (each may hold built programs). */
	static java.util.Set<String> passNames() {
		return java.util.Set.copyOf(PASSES.keySet());
	}

	/** The pipelines pass `n` has made (its full pass and its FAST stages; none it hasn't made). */
	private static List<RenderPipeline> pipelinesOf(String n) {
		Pass p = PASSES.get(n);
		List<RenderPipeline> out = new ArrayList<>();
		if (p != null) {
			for (RenderPipeline r : new RenderPipeline[] {p.pipeline, p.half, p.halfIn, p.join}) {
				if (r != null) {
					out.add(r);
				}
			}
		}
		return out;
	}

	/** What pass `n` keeps built now, bytes (its programs' binaries, and its world warp's): LaserResidency's estimate of its size. */
	static long residentBytes(String n) {
		long b = 0L;
		for (RenderPipeline r : pipelinesOf(n)) {
			b += ShaderWarmup.bytes(r);
		}
		return b + dev.orbital.client.warp.WarpRender.residentBytes(n);
	}

	/**
	 * Lets pass `n`'s built programs go (its passes, its world warp's terrain pipelines, Distant Horizons' version): built again
	 * from the disk when its laser is next chosen. Never while a strike of it is on screen (the caller checks). Render thread.
	 * Returns how many went.
	 */
	static int release(String n) {
		int k = 0;
		for (RenderPipeline r : pipelinesOf(n)) {
			if (ShaderWarmup.release(r)) {
				StrikePrime.forget(r);
				k++;
			}
		}
		k += dev.orbital.client.warp.WarpRender.release(n);
		if (StrikeShader.DH_LOADED) {
			k += dev.orbital.client.warp.DhWarp.release(n);
		}
		k += dev.orbital.client.warp.FoldFar.release(n); // [nodh]
		return k;
	}

	/** Lasers whose machines or characters are boxes drawn in the game's solid pass (OrGpuRender), with pipelines of their own. */
	private static boolean drawsBoxes(dev.orbital.Laser l) {
		return "orrery".equals(l.key()) || "naughtylist".equals(l.key());
	}
}
