package dev.orbital.client.warp;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * The warp's drawing: the terrain's pipelines with the warp's shaders in place of theirs, their uniforms, and the shaders' text.
 *
 * A warp pipeline is a copy of one the game (or Sodium) built for its terrain, with the warp's shaders, the bind group {@link #LAYOUT} added
 * and no culling of faces, except for a warp that never turns a face over and so keeps the terrain's own ({@link WarpShaders#culls}: the
 * game's meshes draw each plane of a crossed plant as two quads back to back, which only the culling keeps from fighting for the pixel). It is built the first time the warp draws with that pipeline, and compiled when first
 * asked for; a pipeline that does not compile is left out for good (logged once) and the warp then draws as the game does.
 * Off, none of this runs: {@link #swap} is one test.
 */
public final class WarpRender {
	private WarpRender() {}

	/** What the warp's pipelines add to the terrain's: its numbers and the sprite table (see WarpSprites). */
	public static final BindGroupLayout LAYOUT = BindGroupLayout.builder()
			.withUniform("OrbitalWarp", UniformType.UNIFORM_BUFFER)
			.withUniform("OrbitalSprites", UniformType.COMBINED_IMAGE_SAMPLER)
			// (Fold round 2, `blend`: Distant Horizons' picture, the band's real land crossfaded into it: FoldBlend)
			.withUniform("OrbitalSeamColor", UniformType.COMBINED_IMAGE_SAMPLER)
			.withUniform("OrbitalFieldHas", UniformType.COMBINED_IMAGE_SAMPLER)
			.build();

	private static final Identifier VANILLA_SHADER = Identifier.withDefaultNamespace("core/terrain");
	private static final Identifier SODIUM_SHADER = Identifier.fromNamespaceAndPath("sodium", "blocks/block_layer_opaque");
	private static final String NAMESPACE = dev.orbital.OrbitalMod.MOD_ID;
	private static final String PREFIX = "warp/";

	/**
	 * A pipeline of the game's or Sodium's terrain, a warp and a variant: its warp pipeline, or none (null: it did not build or compile).
	 * Variant 0 the warp as it is; 1 to 3 the Fold's while its land only ripples, with its program for then (`foldripple`): 3 for any of
	 * Sodium's layers, 1 and 2 for its solid layer, without the warp's discard and (2) with faces turned away left out: see {@link #lean}.
	 */
	private record Key(RenderPipeline pipeline, String warp, int variant) {}

	private static final Map<Key, Optional<RenderPipeline>> DERIVED = new HashMap<>();
	private static final Map<String, String> SOURCES = new HashMap<>();
	/** The terrain pipelines drawn so far (the game's and Sodium's): each one's warps are built ahead of need. */
	private static final java.util.Set<RenderPipeline> SEEN = new java.util.HashSet<>();

	/** Builds `p`'s warps (every warp there is) in the background, if `p` is one of the terrain's. */
	private static void prewarm(RenderPipeline p) {
		try {
			WarpShaders.Kind kind = kindOf(p);
			if (kind == null || WorldWarp.refused()) {
				return;
			}
			for (String warp : WorldWarp.names()) {
				DERIVED.computeIfAbsent(new Key(p, warp, 0), k -> Optional.ofNullable(build(p, kind, warp, 0)));
				if (leanFor(p, kind, warp)) {
					for (int v = SOLID.contains(p) ? 1 : 3; v <= 3; v++) {
						int variant = v;
						DERIVED.computeIfAbsent(new Key(p, warp, v), k -> Optional.ofNullable(build(p, kind, warp, variant)));
					}
					// (and its later phases' programs, FoldPhase)
					for (int i = 0; i < FoldPhase.NAMES.length; i++) {
						int variant = FoldPhase.VARIANT0 + i;
						DERIVED.computeIfAbsent(new Key(p, warp, variant), k -> Optional.ofNullable(build(p, kind, warp, variant)));
					}
					if (SOLID.contains(p)) {
						DERIVED.computeIfAbsent(new Key(p, warp, FoldPhase.AFTER_SOLID), k -> Optional.ofNullable(build(p, kind, warp, FoldPhase.AFTER_SOLID)));
					}
				}
			}
		} catch (Throwable t) {
			WorldWarp.failed("prewarm", "a world warp's pipeline could not be made ahead of need", t);
		}
	}

	// ---- the pipelines ---------------------------------------------------------------------------------------------------------

	/**
	 * Builds `p`'s pipeline for warp `warp` alone, in the background, if `p` is one of the terrain's (the game's or Sodium's): for a drawer that draws
	 * the game's own pipelines itself, whatever else draws (the Orrery's saved copy of the land, beside Sodium, whose own never use them): `swap` then
	 * finds it ready. Nothing else is built (a pipeline `swap` sees is prewarmed for every warp there is, and the Fold's phases too). Render thread.
	 */
	public static void prewarmOnly(RenderPipeline p, String warp) {
		try {
			WarpShaders.Kind kind = kindOf(p);
			if (kind == null || WorldWarp.refused()) {
				return;
			}
			DERIVED.computeIfAbsent(new Key(p, warp, 0), k -> Optional.ofNullable(build(p, kind, warp, 0)));
		} catch (Throwable t) {
			WorldWarp.failed("prewarmOnly", "a world warp's pipeline could not be made ahead of need", t);
		}
	}

	private static WarpShaders.Kind kindOf(RenderPipeline p) {
		Identifier v = p.getShaders().get(ShaderType.VERTEX);
		if (VANILLA_SHADER.equals(v)) {
			return WarpShaders.Kind.VANILLA;
		}
		return SODIUM_SHADER.equals(v) ? WarpShaders.Kind.SODIUM : null;
	}

	/**
	 * The pipeline to draw with: the warp's version of `p` if it is one of the terrain's (the game's or Sodium's) and the warp is
	 * on and its pipeline works; else `p`. Render thread.
	 */
	public static RenderPipeline swap(RenderPipeline p) {
		if (WorldWarp.inShaderPack()) {
			return p; // (Iris finds the pack's program by the game's pipeline, and the warp's in it: IrisWarp.program)
		}
		if (priming != null) {
			// (drawing a warp's pipeline once ahead: primeAfter)
			for (int v = 0; v <= FoldPhase.AFTER_SOLID; v++) {
				Optional<RenderPipeline> d = v > 3 && v < FoldPhase.VARIANT0 ? null : DERIVED.get(new Key(p, primingWarp, v));
				if (d != null && d.orElse(null) == priming) {
					return priming;
				}
			}
			return p;
		}
		if (!WorldWarp.active()) {
			lastBase = p;
			if (SINCE_BIND.size() < 8 && !SINCE_BIND.contains(p)) {
				SINCE_BIND.add(p);
			}
			SEEN_AT.put(p, frameNo);
			if (solidLayer && SOLID.size() < 16 && SOLID.add(p)) {
				SEEN.remove(p); // (its lean variants too: prewarm again)
			}
			// (a terrain pipeline seen for the first time: its warps are built in the background now, so none is compiled when a
			// warp comes on: dev.orbital.client.ShaderWarmup)
			if (SEEN.size() < 64 && !SEEN.contains(p)) {
				SEEN.add(p);
				prewarm(p);
			}
			return p;
		}
		try {
			WarpShaders.Kind kind = kindOf(p);
			if (kind == null) {
				return p;
			}
			String warp = WorldWarp.source();
			// (the Fold's lean variant of Sodium's solid layer while its warp can't drop a pixel there: the same picture, see lean)
			int variant = copyNow == 0 && leanFor(p, kind, warp) ? lean() : 0;
			if (variant > 0 && !(solidLayer && SOLID.contains(p))) {
				variant = 3;
			}
			if (variant == 0 && copyNow == 0 && leanFor(p, kind, warp)) {
				// (the Fold's later phases: the program for the phase it is in, FoldPhase)
				int ph = FoldPhase.now();
				variant = ph < 0 ? 0 : FoldPhase.VARIANT0 + ph;
				// (after the last slam Sodium's solid layer without the warp's discard, as in the ripples: FoldPhase.AFTER_SOLID)
				if (ph == FoldPhase.AFTER && (leanMode == 1 || leanMode == 2) && solidLayer && SOLID.contains(p)
						&& net.minecraft.client.Minecraft.getInstance().options.getEffectiveRenderDistance() <= FoldPhase.NO_DISCARD_RD) {
					variant = FoldPhase.AFTER_SOLID;
				}
			}
			if (variant > 0) {
				Optional<RenderPipeline> v = DERIVED.get(new Key(p, warp, variant));
				RenderPipeline lw = v == null ? null : v.orElse(null);
				if (lw != null && bound && dev.orbital.client.ShaderWarmup.ready(lw) && !dev.orbital.client.ShaderWarmup.failed(lw)) {
					leanDrawn++;
					return lw;
				}
				if (lw != null) {
					dev.orbital.client.ShaderWarmup.urgent(lw);
				}
				leanMissed++;
			}
			Key key = new Key(p, warp, 0);
			Optional<RenderPipeline> d = DERIVED.get(key);
			if (d == null) {
				d = Optional.ofNullable(build(p, kind, warp, 0));
				DERIVED.put(key, d);
			}
			if (d.isEmpty()) {
				return p;
			}
			RenderPipeline w = d.get();
			if (dev.orbital.client.ShaderWarmup.failed(w)) {
				WorldWarp.failed("compile:" + warp + ":" + kind, "the " + warp + " world warp's " + kind.name().toLowerCase()
						+ " terrain shader did not compile (the log says why above): the warp is left off", null);
				WorldWarp.refuse();
				return p;
			}
			if (!bound) {
				return p; // (its numbers not bound this frame: drawn unwarped rather than with a warp reading nothing)
			}
			if (!dev.orbital.client.ShaderWarmup.ready(w)) {
				// (still being built in the background: the land is drawn unwarped until it is, never a pause to compile it)
				dev.orbital.client.ShaderWarmup.urgent(w);
				return p;
			}
			return w;
		} catch (Throwable t) {
			WorldWarp.failed("swap", "a world warp's pipeline could not be made: the game draws as normal", t);
			WorldWarp.refuse();
			return p;
		}
	}

	private static RenderPipeline build(RenderPipeline p, WarpShaders.Kind kind, String warp, int variant) {
		String phase = FoldPhase.name(variant);
		Identifier shader = Identifier.fromNamespaceAndPath(NAMESPACE, PREFIX + kind.name().toLowerCase() + "_"
				+ (phase != null ? phase : variant > 0 ? "foldripple" : warp));
		Identifier at = p.getLocation();
		RenderPipeline.Builder b = RenderPipeline.builder()
				.withLocation(Identifier.fromNamespaceAndPath(NAMESPACE, "pipeline/warp_" + warp
						+ (variant == FoldPhase.AFTER_SOLID ? "_" + phase + "nd" : phase != null ? "_" + phase : variant > 0 ? "_lean" + variant : "") + "/"
						+ at.getNamespace() + "/" + at.getPath()))
				.withVertexShader(shader)
				.withFragmentShader(shader)
				.withPrimitiveTopology(p.getPrimitiveTopology())
				.withPolygonMode(p.getPolygonMode())
				.withCull(p.isCull() && (variant == 2 || WarpShaders.culls(warp)))
				.withDepthStencilState(Optional.ofNullable(p.getDepthStencilState()))
				.withPushConstantSize(p.pushConstantSize());
		for (BindGroupLayout l : p.getBindGroupLayouts()) {
			b.withBindGroupLayout(l);
		}
		b.withBindGroupLayout(LAYOUT);
		ShaderDefines defines = p.getShaderDefines();
		for (Map.Entry<String, String> e : defines.values().entrySet()) {
			String v = e.getValue();
			try {
				b.withShaderDefine(e.getKey(), Integer.parseInt(v));
			} catch (NumberFormatException notInt) {
				b.withShaderDefine(e.getKey(), Float.parseFloat(v));
			}
		}
		for (String flag : defines.flags()) {
			b.withShaderDefine(flag);
		}
		if (variant == 1 || variant == 2 || variant == FoldPhase.AFTER_SOLID) {
			b.withShaderDefine("ORB_NO_DISCARD");
		}
		if (WarpShaders.dropsBacks(warp)) {
			b.withShaderDefine("ORB_DROP_BACKS");
		}
		List<ColorTargetState> targets = p.getColorTargetStates();
		for (int i = 0; i < targets.size(); i++) {
			if (targets.get(i) == null) {
				b.withUnusedColorTargetState(i);
			} else {
				b.withColorTargetState(i, targets.get(i));
			}
		}
		List<VertexFormat> formats = p.getVertexFormatBindings();
		for (int i = 0; i < formats.size(); i++) {
			if (formats.get(i) != null) {
				b.withVertexBinding(i, formats.get(i));
			}
		}
		RenderPipeline derived = b.build();
		// (built in the background, never compiled on the render thread: a warp's terrain shader takes the driver many seconds)
		dev.orbital.client.ShaderWarmup.want(derived);
		return derived;
	}

	// ---- the Fold's lean variants of Sodium's layers ---------------------------------------------------------------------------------

	/**
	 * While the Fold's warp only ripples (its clock 5.5 to 18.45 s) every layer draws with `foldripple` (tools/build_warp.py's
	 * FOLD_RIPPLE_*): the Fold's warp with every test its clock decides then written as its answer, so the driver leaves the rest of the
	 * program out (the chain, the roll, the slams, the damage, the fire). The same land and pixels; a program a fraction of the size,
	 * which is what the warp cost the card most of all (with all of its work skipped, its whole program still cost Distant Horizons' far
	 * land ~24 ms a frame, against 1.5 without it). Variant 3 for every layer; for the solid layer 1 and 2, as follows.
	 *
	 * While the Fold's warp only ripples, its `world_fragment` never drops a pixel of the land itself (copy 0): its drops are the
	 * copies' (none till 34.45 s), the far land's end (tau over FW_FOLD) and the sheet's undersides (from FW_FOLD - 0.5, 18.5 s), and its
	 * colour's alpha is never under 0 otherwise. Sodium's solid layer has no discard of its own (its pass does not support one), so
	 * there the warp's `discard` is the only one in the program, and with it the card can't test depth before it shades a pixel: every
	 * hidden pixel of the land costs the whole of world_fragment. Variant 1 is the same program built without that `discard`
	 * (ORB_NO_DISCARD): the same pixels, with early depth testing. From 10.35 s (variant 2) it also lets the card leave out faces turned
	 * away, as the layer does with no warp: by then the warp only moves the land up or down, by an amount that depends on where it is
	 * across and (pressed) grows with its height, so no face turns over and the land's surface stays one closed sheet with nothing
	 * over anything, which shows only faces turned to the eye; before then the drop draws the land in sideways (fw_pull), which can
	 * fold it near the drop. `-Dorbital.fold.lean=off` (or `mcctl foldcull lean 0`) draws the whole warp as before; `ripple` (3) only
	 * the smaller program; on (1, the default) and the solid layer without its discard; `backs` (2) and from 10.35 s the faces turned away
	 * left out too. That last is not on by default: held frame for frame it changed ~15-150 single pixels of 3.5 million (the backs of
	 * faces seen through the hairline cracks between them, which the warp's pictures have always shown) and bought nothing measurable.
	 */
	public static volatile int leanMode = switch (System.getProperty("orbital.fold.lean", "on")) {
		case "off" -> 0;
		case "ripple" -> 3;
		case "backs" -> 2;
		default -> 1;
	};
	/** Until this (the warp's clock) the lean variants are drawn; variant 2 from {@link #LEAN_CULL}. */
	static final float LEAN_TO = 18.45f, LEAN_CULL = 10.35f, LEAN_FROM = 5.5f;
	/** Sodium's solid layer's pipelines (seen with the warp off): only they have lean variants. */
	private static final java.util.Set<RenderPipeline> SOLID = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
	/** Whether the layer Sodium draws now is its solid one (no discard of its own, not translucent): set at each layer's draw. */
	private static boolean solidLayer;
	/** For measuring: draws with a lean variant, and draws that wanted one not ready. */
	public static int leanDrawn, leanMissed;

	/** The terrain layer Sodium is about to draw (render thread). */
	public static void layer(boolean solid) {
		solidLayer = solid;
	}

	/** `-Dorbital.fold.gamelean=off`: the game's own terrain (no Sodium) draws the Fold with its whole warp throughout, as before 2026-12-03. */
	static final boolean gameLean = !"off".equals(System.getProperty("orbital.fold.gamelean"));

	private static boolean leanFor(RenderPipeline p, WarpShaders.Kind kind, String warp) {
		// (the game's own terrain too, from 2026-12-03: the same programs, the same picture; only Sodium's solid layer has the variants
		// without the discard, 1 and 2, so the game's every layer takes `foldripple` (3) and the phases' programs)
		return (kind == WarpShaders.Kind.SODIUM || (kind == WarpShaders.Kind.VANILLA && gameLean)) && "fold".equals(warp);
	}

	/** The lean variant for this frame's solid terrain: 0 none (the warp as it is), 1 or 2 (or 3 for its other layers, swap). */
	private static int lean() {
		if (leanMode == 0 || !leanNow()) {
			return 0;
		}
		return leanMode == 3 ? 3 : WorldWarp.params()[3] >= LEAN_CULL ? Math.min(2, leanMode) : 1;
	}

	/** Whether the Fold's warp now only ripples, so that its `foldripple` program draws what its whole one does (and DhWarp's far land too). */
	static boolean leanNow() {
		if (leanMode == 0 || !"fold".equals(WorldWarp.source())) {
			return false;
		}
		float t = WorldWarp.params()[3];
		return t >= LEAN_FROM && t < LEAN_TO;
	}

	public static String describeLean() {
		return "lean " + leanMode + " drawn " + leanDrawn + " missed " + leanMissed + " solid " + SOLID.size();
	}

	// ---- the shaders' text -------------------------------------------------------------------------------------------------------

	/** Whether `id` names one of the warp's shaders (the game's shader source asks this for every shader it is given). */
	public static boolean isWarpShader(Identifier id) {
		return NAMESPACE.equals(id.getNamespace()) && id.getPath().startsWith(PREFIX);
	}

	/**
	 * The text of a warp shader: the game's or Sodium's terrain shader, from the same source the game compiles from, with the
	 * warp's translated GLSL joined to it. Null (the game then fails the compile, and the warp is left off) if the shader or
	 * the warp is not there or the shader's text was not what the patch expects.
	 */
	public static String shaderSource(Identifier id, ShaderType type, ShaderSource configs) {
		try {
			String name = id.getPath().substring(PREFIX.length());
			int us = name.indexOf('_');
			WarpShaders.Kind kind = WarpShaders.Kind.valueOf(name.substring(0, us).toUpperCase());
			String warp = name.substring(us + 1);
			String cacheKey = name + "/" + type;
			synchronized (SOURCES) {
				String done = SOURCES.get(cacheKey);
				if (done != null) {
					return done;
				}
			}
			String base = configs.getShader(kind == WarpShaders.Kind.VANILLA ? VANILLA_SHADER : SODIUM_SHADER, type);
			if (base == null) {
				WorldWarp.failed("base:" + name, "the terrain shader the " + warp + " world warp joins was not found", null);
				return null;
			}
			boolean fragment = type == ShaderType.FRAGMENT;
			String patched = WarpShaders.patch(kind, fragment, base, glsl(warp, fragment));
			synchronized (SOURCES) {
				SOURCES.put(cacheKey, patched);
			}
			return patched;
		} catch (Throwable t) {
			WorldWarp.failed("source:" + id, "a world warp's shader could not be put together (a game or Sodium of another version?): the warp is left off", t);
			WorldWarp.refuse();
			return null;
		}
	}

	static String glsl(String warp, boolean fragment) throws java.io.IOException {
		if (STUB) {
			// (measuring only, and it looks wrong: a warp that does nothing, with none of the warp's code in the program, so that what the
			// program's size costs the card shows apart from what its work does)
			return fragment ? "struct Warped { vec3 pos; vec3 tint; };\n"
					+ "struct Fragment { vec3 home; vec3 at; vec2 uv; uint layer; vec4 color; vec2 light; float cut; uint copy; bool front; };\n"
					+ "struct Painted { vec4 color; float fog; };\n"
					+ "vec3 orbDdy(vec3 v) { return -dFdy(v); }\n"
					+ "Painted world_fragment(Fragment f_1) { vec3 n = cross(dFdx(f_1.home), orbDdy(f_1.home)); return Painted(sprite(f_1.uv, f_1.layer) * f_1.color + vec4(n * 0.0, 0.0), 1.0); }\n"
					: "struct Warped { vec3 pos; vec3 tint; };\n"
					+ "vec3 warp_section = vec3(0.0);\n"
					+ "Warped world_warp(vec3 pos, uint copy) { return Warped(pos, vec3(1.0)); }\n";
		}
		String path = "/assets/orbitallaser/shaders/warp/" + warp + (fragment ? "_fragment.glsl" : "_vertex.glsl");
		try (InputStream in = WarpRender.class.getResourceAsStream(path)) {
			if (in == null) {
				throw new java.io.FileNotFoundException(path);
			}
			String s = new String(in.readAllBytes(), StandardCharsets.UTF_8);
			if (RINGS_STUB && !fragment && warp.equals("fold")) {
				// (for measuring only, and it looks wrong: the Fold's per-vertex cp_rings, which depends on the clock and the player's
				// distance alone, left out; the frame time with and without it says what working it out once a frame would save)
				String call = "CpR _e598 = cp_rings(_e222, t_25, kappa_1);";
				if (!s.contains(call)) {
					throw new IllegalStateException("orbital.fold.ringsStub: the call to cp_rings was not found");
				}
				s = s.replace(call, "CpR _e598 = CpR(vec2[5](vec2(1.0, 0.0), vec2(1.0, 0.0), vec2(1.0, 0.0), vec2(1.0, 0.0), vec2(1.0, 0.0)),"
						+ " float[5](1.0, 1.0, 1.0, 1.0, 1.0), float[5](0.0, 0.0, 0.0, 0.0, 0.0), float[5](1.0, 1.0, 1.0, 1.0, 1.0),"
						+ " float[6](0.0, 0.0, 0.0, 0.0, 0.0, 0.0), vec2(480.0, 0.0));");
			}
			return s;
		}
	}

	/** `-Dorbital.warp.stub=true`: measuring only (see glsl). */
	private static final boolean STUB = Boolean.getBoolean("orbital.warp.stub");
	/** `-Dorbital.fold.ringsStub=true`: measuring only (see glsl). */
	private static final boolean RINGS_STUB = Boolean.getBoolean("orbital.fold.ringsStub");

	// ---- the numbers ---------------------------------------------------------------------------------------------------------------

	/** As many as a frame binds at most: under a shader pack its shadow map draws every layer once more. */
	private static final int RING_COUNT = 8, PACK_RINGS = 24;
	private static final int SIZE = 128 + 64 + 64 * 16 + 16 + 48;
	private static final MappableRingBuffer[] RINGS = new MappableRingBuffer[PACK_RINGS];
	private static int next;
	/** The rings bound since the last {@link #done} (the land's, and the copy's when one is drawn). */
	private static final java.util.List<MappableRingBuffer> IN_USE = new java.util.ArrayList<>();
	/** The copy's number the next {@link #bind} hands the warp (0: the land itself). */
	private static int copyNow;

	/**
	 * Hands the pass the warp's numbers and sprite table, for the pipelines {@link #swap} gave it (the pass keeps them by name and
	 * gives them to whichever pipeline is set after, the others ignoring them). Called before the terrain's layers are drawn;
	 * {@link #done} after. Does nothing while the warp is off.
	 */
	public static void bind(RenderPass pass) {
		bound = false;
		SINCE_BIND.clear();
		boolean pack = WorldWarp.inShaderPack();
		if ((!WorldWarp.active() && priming == null) || (WarpSprites.view() == null && !pack)) {
			return; // (off, or its sprite table not built yet: frameEnd builds it, and the land is drawn unwarped till then)
		}
		try {
			MappableRingBuffer ring = RINGS[next];
			if (ring == null) {
				ring = new MappableRingBuffer(() -> "orbital world warp", GpuBuffer.USAGE_MAP_WRITE | GpuBuffer.USAGE_UNIFORM, SIZE);
				RINGS[next] = ring;
			}
			GpuBuffer buffer = ring.currentBuffer();
			try (GpuBufferSlice.MappedView view = buffer.map(false, true)) {
				write(Std140Builder.intoBuffer(view.data()), copyNow);
			}
			pass.setUniform("OrbitalWarp", buffer);
			if (pack) {
				IrisWarp.numbers(b -> write(b, copyNow), SIZE);
			} else {
				pass.setUniform("OrbitalSprites", WarpSprites.view(), dev.orbital.client.ExactSampler.get());
				pass.setUniform("OrbitalSeamColor", FoldBlend.view(), dev.orbital.client.ExactSampler.get());
				pass.setUniform("OrbitalFieldHas", FoldNative.fieldHasView(), dev.orbital.client.ExactSampler.get());
			}
			if (!IN_USE.contains(ring)) {
				IN_USE.add(ring);
			}
			bound = true;
			next = (next + 1) % (pack ? PACK_RINGS : RING_COUNT);
		} catch (Throwable t) {
			WorldWarp.failed("bind", "the world warp's numbers could not be handed to the terrain shader: the warp is left off", t);
			WorldWarp.refuse();
		}
	}

	/** After the layers of one {@link #bind}: lets the ring move on (the buffer is not rewritten till the GPU is done with it). */
	public static void done() {
		// (rotated at the frame's end, not here: rotating sets a fence, which Minecraft refuses inside the render pass Sodium is
		// still in (that crashed the game))
		for (MappableRingBuffer ring : IN_USE) {
			if (!ROTATE.contains(ring)) {
				ROTATE.add(ring);
			}
		}
		IN_USE.clear();
	}

	/**
	 * Whether the layers just drawn (`translucent` or not) are to be drawn again as the copy (render.warp-on's copies): the warp on
	 * and bound, copies asked for, the opaque layers only, and not already the copy. The caller then draws them again inside
	 * {@link #copyPass}, whose {@link #bind} hands the warp copy 1: the Earthquake's falling trees and the slabs of its lip, turned and
	 * dropped by its warp's `eq_tree_vertex` (every other vertex of the copy is sent to the eye, so nothing else of it shows).
	 *
	 * With Sodium, only its regions the copy's circle touches are drawn again (WarpCull.copyTouches; SodiumDefaultChunkRendererMixin),
	 * as the fork draws only the sections within its radius; with the game's own renderer the whole layer (its indirect draws can't be
	 * cut down here). The copy's vertices away from the trees leave the shader at once.
	 */
	public static boolean wantsCopy(boolean translucent) {
		return !translucent && copyNow == 0 && bound && WorldWarp.active() && WorldWarp.copies() > 0;
	}

	/** Whether the layers being drawn now are the copy (for measuring: GpuSpans' c0-c1). */
	public static boolean inCopy() {
		return copyNow != 0;
	}

	/** Whether a warp pipeline is being drawn once ahead now (primeAfter). */
	public static boolean priming() {
		return priming != null;
	}

	/** Runs `draw` (the layers drawn again) with the copy's number 1 handed to the warp by its {@link #bind}. */
	public static void copyPass(Runnable draw) {
		copyNow = 1;
		try {
			draw.run();
		} catch (Throwable t) {
			WorldWarp.failed("copy", "the world warp's copy could not be drawn: it is left out", t);
			WorldWarp.noCopies();
		} finally {
			copyNow = 0;
		}
	}

	private static final java.util.List<MappableRingBuffer> ROTATE = new java.util.ArrayList<>();
	// ---- priming: each warp pipeline drawn once before its strike ---------------------------------------------------------------

	/**
	 * A warp's terrain pipeline comes from the builder process as a binary (dev.orbital.client.GlPrograms), and NVIDIA's driver finishes
	 * it for the draw state at its first draw: with its shader cache cold, most of a second for the Earthquake's (the frame the warp came
	 * on, 1.5 s into the strike), the render thread waiting at its next call. So, once built, each is drawn once ahead, while the warp is
	 * off: the terrain layer it belongs to drawn a second time with it, into the corner pixel only (a scissor), by the terrain renderer
	 * itself (primeAfter, from Sodium's draw: the same vertex format, pictures and state the warp draws with). The firer's client says its
	 * effects are built only once they are (warpPrimed, StrikePasses.chosenBuilt), so the wait comes while LOADING shows.
	 * `-Dorbital.prime=off` leaves it out. The game's own terrain renderer (no Sodium) primes its warp pipelines the same way, a group of
	 * layers at a time (primeAfterLayers, from ChunkSectionsToRenderMixin): its solid and cutout layers are drawn between one bind and the
	 * next, so each of them is a candidate there.
	 */
	private static final boolean PRIME = dev.orbital.client.StrikeShader.PRIME;
	private static final java.util.Set<RenderPipeline> PRIMED = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
	/** The last frame each terrain pipeline was drawn with (the warp off). */
	private static final Map<RenderPipeline, Integer> SEEN_AT = new java.util.IdentityHashMap<>();
	private static int frameNo;
	/** The terrain pipeline the draw now ending was given (the warp off). */
	private static RenderPipeline lastBase;
	/** The terrain pipelines given since the last {@link #bind} (the warp off): the game's own renderer draws a group's layers there. */
	private static final java.util.List<RenderPipeline> SINCE_BIND = new java.util.ArrayList<>(4);
	/** The warp pipeline being drawn ahead, and its warp's name (null: none). */
	private static RenderPipeline priming;
	private static String primingWarp;
	/** A prime waits for the sprite table, which frameEnd builds. */
	private static boolean spritesForPrime;
	private static boolean primeSaid;

	/**
	 * After the terrain renderer has drawn a layer with the warp off: if a warp pipeline of that layer is built and has never been drawn,
	 * `redraw` draws the layer again with it, into one pixel. Render thread, inside the terrain's render pass.
	 */
	public static void primeAfter(RenderPass pass, Runnable redraw) {
		RenderPipeline base = lastBase;
		lastBase = null;
		if (base == null) {
			return;
		}
		prime(pass, redraw, List.of(base));
	}

	/**
	 * The game's own terrain renderer (no Sodium), after a group of layers (its solid and cutout, or its translucent) has been drawn with
	 * the warp off: as {@link #primeAfter}, for a warp pipeline of any layer of the group. `redraw` draws the whole group again (its
	 * renderLayers, whose bind hands the warp its numbers); only the layer whose pipeline is being primed takes it (swap), the others are
	 * drawn as they were, into the same one pixel. Render thread, inside the terrain's render pass.
	 */
	public static void primeAfterLayers(RenderPass pass, Runnable redraw) {
		lastBase = null;
		if (SINCE_BIND.isEmpty()) {
			return; // (also inside the redraw itself: its bind emptied it, and swap adds nothing while priming)
		}
		List<RenderPipeline> bases = List.copyOf(SINCE_BIND);
		SINCE_BIND.clear();
		prime(pass, redraw, bases);
	}

	private static void prime(RenderPass pass, Runnable redraw, List<RenderPipeline> bases) {
		// (not under a shader pack: its warp is never drawn there, and Iris, which has no program for a derived pipeline, logs an ERROR with a
		// stack trace for each one drawn ahead)
		if (!PRIME || priming != null || WorldWarp.active() || WorldWarp.refused() || WorldWarp.inShaderPack()) {
			return;
		}
		RenderPipeline w = null;
		String warp = null;
		find:
		for (Map.Entry<Key, Optional<RenderPipeline>> e : DERIVED.entrySet()) {
			RenderPipeline d = e.getValue().orElse(null);
			for (RenderPipeline base : bases) {
				if (e.getKey().pipeline() == base && d != null && !PRIMED.contains(d) && dev.orbital.client.ShaderWarmup.ready(d)) {
					w = d;
					warp = e.getKey().warp();
					break find;
				}
			}
		}
		if (w == null) {
			return;
		}
		if (WarpSprites.view() == null) {
			spritesForPrime = true;
			return;
		}
		if (!dev.orbital.client.LoadBudget.takeForDraw("first draw warp_" + warp)) {
			return; // (one hand-over a frame: the next)
		}
		priming = w;
		primingWarp = warp;
		Object sp = dev.orbital.client.Prof.begin("prime:warp_" + warp);
		long t0 = System.nanoTime();
		try {
			pass.enableScissor(0, 0, 1, 1);
			redraw.run();
		} catch (Throwable t) {
			if (!primeSaid) {
				primeSaid = true;
				dev.orbital.OrbitalMod.LOGGER.warn("orbital: drawing a world warp's terrain ahead of its strike failed ({}): it is drawn first at the strike", t.toString());
			}
		} finally {
			pass.disableScissor();
			priming = null;
			primingWarp = null;
			PRIMED.add(w);
			dev.orbital.client.Prof.end(sp);
		}
		dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, "orbital: the {} warp's terrain shader {} drawn once ahead of its strikes ({} ms on the render thread)", warp,
				w.getLocation().getPath(), (System.nanoTime() - t0) / 1_000_000L);
	}

	/** What warp `name`'s terrain pipelines keep built, bytes (their programs' binaries); 0 for a pass with no warp. */
	public static long residentBytes(String name) {
		long b = 0L;
		for (Map.Entry<Key, Optional<RenderPipeline>> e : DERIVED.entrySet()) {
			if (name.equals(e.getKey().warp()) && e.getValue().isPresent()) {
				b += dev.orbital.client.ShaderWarmup.bytes(e.getValue().get());
			}
		}
		return b;
	}

	/**
	 * Lets warp `name`'s built terrain pipelines go (dev.orbital.client.LaserResidency), never while it is the warp on: they wait,
	 * held, for its laser to be chosen again, and are drawn once ahead again when built. Returns how many went. Render thread.
	 */
	public static int release(String name) {
		if (name.equals(WorldWarp.source()) && WorldWarp.active()) {
			return 0;
		}
		int k = 0;
		for (Map.Entry<Key, Optional<RenderPipeline>> e : DERIVED.entrySet()) {
			RenderPipeline d = e.getValue().orElse(null);
			if (d != null && name.equals(e.getKey().warp()) && dev.orbital.client.ShaderWarmup.release(d)) {
				PRIMED.remove(d);
				k++;
			}
		}
		if (k > 0) {
			dev.orbital.client.ShaderWarmup.holdWarp(name);
		}
		return k;
	}

	/** The resources were reloaded: the warp pipelines' new programs are drawn once ahead again. */
	public static void forgetPrimed() {
		PRIMED.clear();
	}

	/**
	 * Whether warp `name`'s built pipelines have all been drawn once ahead, or can't be now (their terrain layer not drawn in the last
	 * half second: nothing of it in view), or need not be (priming off).
	 */
	public static boolean warpPrimed(String name) {
		if (!PRIME || WorldWarp.refused() || WorldWarp.inShaderPack()) {
			return true;
		}
		for (Map.Entry<Key, Optional<RenderPipeline>> e : DERIVED.entrySet()) {
			RenderPipeline d = e.getValue().orElse(null);
			if (d == null || !name.equals(e.getKey().warp()) || PRIMED.contains(d) || !dev.orbital.client.ShaderWarmup.ready(d)) {
				continue;
			}
			Integer seen = SEEN_AT.get(e.getKey().pipeline());
			if (seen != null && frameNo - seen < 30) {
				return false;
			}
		}
		return true;
	}

	/** Whether this frame's terrain has the warp's numbers bound: its warp pipelines are used only then (swap). */
	private static boolean bound;

	static boolean isBound() {
		return bound;
	}

	/**
	 * After the level is drawn, outside any render pass (StrikeShader.render): the rings used this frame move on, and the sprite
	 * table is built while a warp is set, so the next frame's terrain finds it ready.
	 */
	public static void frameEnd() {
		try {
			for (MappableRingBuffer r : ROTATE) {
				r.rotate();
			}
			ROTATE.clear();
			frameNo++;
			if ((WorldWarp.source() != null || spritesForPrime) && !WorldWarp.refused()) {
				WarpSprites.prepare();
				spritesForPrime = false;
			}
		} catch (Throwable t) {
			WorldWarp.failed("frameEnd", "the world warp could not finish its frame: it is left off", t);
			WorldWarp.refuse();
		}
	}

	/**
	 * The block as the shaders read it (OrbitalWarp): the fork's `globals.warp` (sixteen parameters, the camera in the world
	 * as f32 with the partial tick, what the f32 leaves out of it with a 1), then the sky colour and the sun the warp reads.
	 * The sun and sky are the post pass's own (StrikeDraw.draw, StrikeFrame.write), so the warp and the picture agree.
	 */
	private static void write(Std140Builder b, int copy) {
		float[] p = WorldWarp.params();
		for (int i = 0; i < 4; i++) {
			b.putVec4(p[i * 4], p[i * 4 + 1], p[i * 4 + 2], p[i * 4 + 3]);
		}
		Minecraft mc = Minecraft.getInstance();
		Vec3 cam = mc.gameRenderer.mainCamera().position();
		float cx = (float) cam.x, cy = (float) cam.y, cz = (float) cam.z;
		b.putVec4(cx, cy, cz, 0f);
		b.putVec4((float) (cam.x - cx), (float) (cam.y - cy), (float) (cam.z - cz), 1f);
		float sunA = sunAngle();
		b.putVec4(0.47f, 0.65f, 1.0f, 1f);
		b.putVec4((float) Math.cos(sunA), (float) Math.sin(sunA), 0f, sunA);
		// (the fork's view_proj, which only the Earthquake's copies read (`eq_eye`: where its rows x, y and w vanish, to send a vertex
		// left out of the copy to). The terrain's positions are from the camera, so any matrix whose x, y and w rows vanish at the origin
		// puts the eye where it is: rows (1 0 0 0), (0 1 0 0), (0 0 1 0) for w. The identity's w row (0 0 0 1) has no such point; then
		// render.set-warp-data's 64 vec4s)
		b.putMat4f(new org.joml.Matrix4f().m23(1f).m33(0f));
		float[] d = WorldWarp.dataAt(cam.x, cam.z);
		for (int i = 0; i < 64; i++) {
			int k = 4 * i;
			b.putVec4(k < d.length ? d[k] : 0f, k + 1 < d.length ? d[k + 1] : 0f, k + 2 < d.length ? d[k + 2] : 0f, k + 3 < d.length ? d[k + 3] : 0f);
		}
		// (the copy's number: 0 the land, 1 render.warp-on's copy; then how far the land reaches while far land past the render
		// distance takes the warp too (Distant Horizons': DhWarp), 0 when none does: WarpShaders.fogOf)
		// (under a shader pack the game's fog, where the warp reads the land's end otherwise, is not to be had: the render distance)
		float reach = WorldWarp.inShaderPack() ? mc.options.getEffectiveRenderDistance() * 16f : WorldWarp.farReach();
		b.putVec4((float) copy, reach, 0f, 0f);
		// (Fold round 2, `after`: FoldNative's band and the zone Sodium keeps round the target; zeros: none)
		float[] sm = FoldNative.seamNow();
		b.putVec4(sm[0], sm[1], sm[2], sm[3]);
		b.putVec4(sm[4], sm[5], sm[6], sm[7]);
		// (Fold round 2, `blend`: where FoldNative's field holds land, for the band: its corner from the camera, 1 / its size, and on)
		float[] fh = FoldNative.fieldHasNow();
		b.putVec4(fh[0], fh[1], fh[2], fh[3]);
	}

	/** The sun's angle the warp is told (the post pass's own). */
	public static float sunAngle() {
		Minecraft mc = Minecraft.getInstance();
		float day = 0.25f;
		if (mc.level != null) {
			day = (mc.level.getDefaultClockTime() % 24000L) / 24000f;
		}
		return (float) (day * Math.PI * 2.0);
	}
}
