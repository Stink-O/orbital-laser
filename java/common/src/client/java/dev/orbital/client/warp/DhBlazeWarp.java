package dev.orbital.client.warp;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.backend.opengl.GlBuffer;
import com.mojang.renderpearl.backend.opengl.GlSampler;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.renderpearl.backend.opengl.GlTexture;
import com.mojang.renderpearl.backend.opengl.GlTextureView;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiCullingFrustum;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiBlazeTextureWrapper;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderProxy;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeBufferRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderPassEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.DhApiResult;
import dev.orbital.OrbitalMod;
import dev.orbital.client.ShaderWarmup;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL33C;

/**
 * Distant Horizons' far land under the world warp when it draws with its BLAZE_3D renderer (fold2 round, `blaze`, 2026-12-05): the one it
 * picks on 26.3 whenever Iris is not installed (its `renderingEngine = AUTO`), so every player without Iris, on Fabric and on NeoForge
 * (where Iris can't run beside Sodium). Before this its far land stood still under a warp there, and FoldNative's grid never started.
 *
 * Its Blaze renderer draws its land with the game's own GPU API (renderpearl: a RenderPipeline, a RenderPass, uniform blocks), not with a
 * program its public API lets another mod override, so the warp goes in the way the game's and Sodium's terrain take it (WarpRender): a
 * copy of its terrain pipeline (its opaque and its transparent one) with its shaders joined to the warp's ({@link DhBlazeShaders}) and one
 * uniform block of the warp's numbers added ({@link DhBlazeShaders#BLOCK}), handed to its render pass in place of its own while a warp is
 * on (mixin.warp.DhBlazePassMixin, on its RenderPassWrapper.setPipeline). Its culling under the warp is DhWarpCull, bound through its API
 * as for its OpenGL renderer. Everything is chosen as DhWarp chooses it for that renderer (the warp's program, the Fold's ripple, far and
 * phase programs, its faces' backs, the seal), from the same generated GLSL, so the two renderers draw the same land.
 *
 * FoldNative's grid (Option B) works here too: its land is recorded as it draws (the game's GL buffers under its vertex and index
 * buffers: the same 16-byte vertices as its OpenGL renderer's), read into the field by FoldNative as ever, and the grid drawn with the same
 * OpenGL program into its colour and depth textures as its opaque pass begins (attached to a framebuffer of ours), with the game's GL state
 * set through GlStateManager so its own copy of that state stays true.
 *
 * Off (no warp), nothing of this draws or binds: one test in the setPipeline hook, and its per-buffer event returning at once. Its
 * pipelines are built in the background (ShaderWarmup.want) when a laser with a warp is chosen, and drawn once ahead into one pixel
 * (primed), as WarpRender's are. Under its OpenGL renderer (Iris installed) none of this runs: DhWarp's overrides draw as before.
 * `-Dorbital.dhwarp.blaze=off`: its far land stays still under Blaze, as before this round.
 */
public final class DhBlazeWarp {
	private DhBlazeWarp() {}

	/** The switch (`-Dorbital.dhwarp.blaze=off`: its far land stands still under its Blaze renderer, as before). */
	public static volatile boolean on = !"off".equals(System.getProperty("orbital.dhwarp.blaze"));

	private static final String NS = OrbitalMod.MOD_ID;
	/** The warp's Blaze shaders (`orbitallaser:dhwarp/WARP`): never `warp/`, which WarpRender's shader source answers. */
	private static final String PREFIX = "dhwarp/";
	private static final Identifier DH_VERT = Identifier.fromNamespaceAndPath("distanthorizons", "terrain/blaze/vert");
	private static final Identifier DH_FRAG = Identifier.fromNamespaceAndPath("distanthorizons", "terrain/blaze/frag");
	private static final Identifier DH_OPAQUE = Identifier.fromNamespaceAndPath("distanthorizons", "opaque_terrain");
	private static final Identifier DH_TRANSPARENT = Identifier.fromNamespaceAndPath("distanthorizons", "transparent_terrain");

	private static final BindGroupLayout LAYOUT = BindGroupLayout.builder().withUniform(DhBlazeShaders.BLOCK_NAME, UniformType.UNIFORM_BUFFER).build();

	/** A warp's pipeline for one of Distant Horizons' terrain pipelines: `cull` its faces turned away left out (the warp gentle). */
	private record Key(RenderPipeline base, String warp, boolean cull) {}

	private static final Map<Key, Optional<RenderPipeline>> DERIVED = new HashMap<>();
	private static final Map<String, String> SOURCES = new HashMap<>();
	/** Its two terrain pipelines, as it has set them (null till it has drawn). */
	private static RenderPipeline opaqueBase, transparentBase;
	/** The warps wanted (their lasers chosen or their strikes begun), the Fold's parts with it. */
	private static final Set<String> WANTED = new LinkedHashSet<>();
	/** FoldNative's grid programs (the same OpenGL programs as under its OpenGL renderer), by the warp they draw with. */
	private static final Map<String, DhWarpProgram> GRID = new HashMap<>();
	private static boolean gridPrimed;
	private static final Set<RenderPipeline> PRIMED = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

	private static boolean registered, saidOn, saidFail;
	private static int frame, passFrame = -1000;

	// ---- this frame ----
	/** The warp program its land draws with this frame (DhWarp's choice for its OpenGL renderer), or null: its own. */
	private static String chosen;
	private static boolean backs;
	/** This frame binds the ripples' program only to read FoldNative's field ahead (DhWarp.readAhead's, for this renderer). */
	private static boolean readAhead;
	private static MappableRingBuffer ring;
	private static boolean written;
	/** The pass of its terrain now (set at its setPipeline), the pipeline it asked for, and the warp drawn with now (null: its own). */
	private static RenderPass pass;
	private static RenderPipeline base;
	private static String drawn;
	private static boolean terrainPass;
	private static GpuBuffer lastVertex, lastIndex;

	// ---- for the test control channel ----
	private static int swapped, primedNow;

	private static final IDhApiCullingFrustum CULL = new DhWarpCull();
	private static boolean cullBound;

	/** The Fold's smaller programs (DhWarp's FOLD_PARTS): the ripples' two and its phases'. */
	private static List<String> foldParts() {
		List<String> l = new ArrayList<>(List.of(DhWarp.RIPPLE, DhWarp.FARP));
		l.addAll(List.of(FoldPhase.NAMES));
		return l;
	}

	// ---- wanted, built ------------------------------------------------------------------------------------------------------------

	/** DhWarp.want under its Blaze renderer: warp `name`'s pipelines (and the Fold's parts, and FoldNative's grid programs) built ahead. */
	static void want(String name) {
		try {
			if (!on || name == null || !java.util.Arrays.asList(WorldWarp.NAMES).contains(name)) {
				return;
			}
			if (WANTED.add(name)) {
				if ("fold".equals(name)) {
					WANTED.addAll(foldParts());
				}
				derive();
			}
			if ("fold".equals(name) && FoldNative.on) {
				List<String> parts = new ArrayList<>(foldParts());
				parts.remove(DhWarp.FARP);
				parts.add(name);
				for (String part : parts) {
					if (!GRID.containsKey(part)) {
						DhWarpProgram g = new DhWarpProgram(part, true);
						GRID.put(part, g);
						ShaderWarmup.extra(g);
					}
				}
			}
		} catch (Throwable t) {
			WorldWarp.failed("dhblaze:want", "Distant Horizons' far land (its Blaze renderer) could not be given the world warp: it stays still", t);
		}
	}

	/** Every wanted warp's pipelines for each of its terrain pipelines seen, both ways round (faces culled or not). */
	private static void derive() {
		for (RenderPipeline b : new RenderPipeline[] {opaqueBase, transparentBase}) {
			if (b == null) {
				continue;
			}
			for (String w : WANTED) {
				for (boolean cull : new boolean[] {false, true}) {
					DERIVED.computeIfAbsent(new Key(b, w, cull), k -> Optional.ofNullable(build(b, w, cull)));
				}
			}
		}
	}

	private static RenderPipeline build(RenderPipeline p, String warp, boolean cull) {
		try {
			Identifier shader = Identifier.fromNamespaceAndPath(NS, PREFIX + warp);
			Identifier at = p.getLocation();
			RenderPipeline.Builder b = RenderPipeline.builder()
					// (named `pipeline/warp_LASERWARP_...` as WarpRender's are, so ShaderWarmup counts it as that warp's: built when its laser is
					// chosen, and LOADING held until it is (ShaderWarmup.warpOf, warpReady))
					.withLocation(Identifier.fromNamespaceAndPath(NS, "pipeline/warp_" + (warp.startsWith("fold") ? "fold" : warp) + "_dh" + warp + (cull ? "" : "backs")
							+ "/" + at.getNamespace() + "/" + at.getPath()))
					.withVertexShader(shader)
					.withFragmentShader(shader)
					.withPrimitiveTopology(p.getPrimitiveTopology())
					.withPolygonMode(p.getPolygonMode())
					.withCull(cull && p.isCull())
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
			RenderPipeline d = b.build();
			ShaderWarmup.want(d);
			return d;
		} catch (Throwable t) {
			WorldWarp.failed("dhblaze:build:" + warp, "the " + warp + " world warp's pipeline for Distant Horizons' Blaze renderer could not be made: its far land stays still", t);
			return null;
		}
	}

	/** A built pipeline of warp `w` for `b`, or null (not built yet: asked for first; failed: logged once). */
	private static RenderPipeline ready(RenderPipeline b, String w, boolean cull) {
		if (b == null || w == null) {
			return null;
		}
		Optional<RenderPipeline> d = DERIVED.get(new Key(b, w, cull));
		RenderPipeline p = d == null ? null : d.orElse(null);
		if (p == null) {
			return null;
		}
		if (ShaderWarmup.failed(p)) {
			if (!saidFail) {
				saidFail = true;
				WorldWarp.failed("dhblaze:compile:" + w, "the " + w + " world warp's shader for Distant Horizons' Blaze renderer did not compile (the log says why above): its far "
						+ "land stays still under it", null);
			}
			return null;
		}
		if (!ShaderWarmup.ready(p)) {
			ShaderWarmup.urgent(p);
			return null;
		}
		return p;
	}

	/** Whether warp `w` can draw both of its terrain pipelines this frame. */
	private static boolean readyBoth(String w, boolean cull) {
		return ready(opaqueBase, w, cull) != null && (transparentBase == null || ready(transparentBase, w, cull) != null);
	}

	// ---- the shaders' text ----------------------------------------------------------------------------------------------------------

	/** The text of one of these shaders (`orbitallaser:dhwarp/WARP`: mixin.warp.DhBlazeShaderMixin, which tells them by name): Distant Horizons' Blaze terrain shader, as the game reads it, with the warp joined (DhBlazeShaders). Null: failed. */
	public static String shaderSource(Identifier id, ShaderType type, ShaderSource configs) {
		String warp = id.getPath().substring(PREFIX.length());
		boolean fragment = type == ShaderType.FRAGMENT;
		String key = warp + "/" + type;
		try {
			synchronized (SOURCES) {
				String done = SOURCES.get(key);
				if (done != null) {
					return done;
				}
			}
			String src = configs.getShader(fragment ? DH_FRAG : DH_VERT, type);
			if (src == null) {
				src = DhWarp.read("assets/distanthorizons/shaders/terrain/blaze/" + (fragment ? "frag.fsh" : "vert.vsh"));
			}
			String out = fragment ? DhBlazeShaders.fragment(src, WarpRender.glsl(warp, true), DhWarp.clipFirst(warp))
					: DhBlazeShaders.vertex(src, WarpRender.glsl(warp, false));
			synchronized (SOURCES) {
				SOURCES.put(key, out);
			}
			return out;
		} catch (Throwable t) {
			WorldWarp.failed("dhblaze:source:" + warp, "the " + warp + " world warp could not be joined to Distant Horizons' Blaze terrain shader (a Distant Horizons of "
					+ "another version?): its far land stays still", t);
			return null;
		}
	}

	// ---- each frame -----------------------------------------------------------------------------------------------------------------

	private static void register() {
		registered = true;
		try {
			DhApi.events.bind(DhApiBeforeRenderPassEvent.class, new DhApiBeforeRenderPassEvent() {
				@Override
				public void beforeRender(DhApiEventParam<DhApiRenderParam> e) {
					beforePass(e.value);
				}
			});
			DhApi.events.bind(DhApiBeforeBufferRenderEvent.class, new DhApiBeforeBufferRenderEvent() {
				@Override
				public void beforeRender(DhApiEventParam<DhApiBeforeBufferRenderEvent.EventParam> e) {
					beforeBuffer(e.value);
				}
			});
		} catch (Throwable t) {
			on = false;
			WorldWarp.failed("dhblaze:register", "Distant Horizons' API could not be bound: its far land (Blaze renderer) stays still under a world warp", t);
		}
	}

	/** DhWarp.frame under its Blaze renderer: each frame it draws, before it (render thread). */
	static void frame() {
		try {
			frame++;
			if (!registered) {
				register();
			}
			String src = WorldWarp.source();
			String p = null;
			boolean fold = "fold".equals(src);
			if (on && !"off".equals(DhWarp.mode) && src != null) {
				want(src);
				if (WorldWarp.activeFar()) {
					backs = "auto".equals(DhWarp.backsMode) ? DhWarp.moved() > 0f : "on".equals(DhWarp.backsMode);
					p = readyBoth(src, !backs) ? src : null;
					if (p != null && fold && WarpRender.leanNow() && readyBoth(DhWarp.RIPPLE, !backs)) {
						p = DhWarp.RIPPLE;
					} else if (p != null && fold) {
						int ph = FoldPhase.now();
						if (ph >= 0 && readyBoth(FoldPhase.NAMES[ph], !backs)) {
							p = FoldPhase.NAMES[ph];
						}
					}
				}
			}
			// (FoldNative's field read ahead in the drop's quiet second, as DhWarp.frame does for its OpenGL renderer: the ripples' program for one
			// frame, every bit of the warp's work off (orbPlain 1, 1))
			readAhead = false;
			if (p == null && on && !"off".equals(DhWarp.mode) && fold && !FoldFar.overDh() && FoldNative.readAhead() && readyBoth(DhWarp.RIPPLE, !backs)) {
				p = DhWarp.RIPPLE;
				readAhead = true;
			}
			DhWarp.readAhead = readAhead;
			setCull(p != null || FoldFar.standsIn());
			chosen = p;
			DhWarpProgram g = p != null ? GRID.get(p) : null;
			if (!(fold && FoldFar.overDh())) { // (the grid's field is the far land's then: FoldFar.frame has set the cut and the seam)
				FoldNative.frame(p != null, fold, g != null && g.state == DhWarpProgram.State.READY);
			}
			FoldLite.frame(p != null && !readAhead ? DhWarp.reach() : 0f);
			written = false;
			if (p != null && readAhead) {
				written = write(p);
			} else if (p != null) {
				if (Float.isNaN(dev.orbital.client.StrikeShader.heldClock)) {
					DhWarp.jitter = (DhWarp.jitter + 1) % 8;
				}
				WorldWarp.farLand(DhWarp.reach());
				settings();
				written = write(p);
				if (!saidOn) {
					saidOn = true;
					OrbitalMod.LOGGER.info("[warp] Distant Horizons' far land takes the world warp through its Blaze renderer (its reach {} blocks)", (int) DhWarp.reach());
				}
			}
		} catch (Throwable t) {
			WorldWarp.failed("dhblaze:frame", "Distant Horizons' far land (its Blaze renderer) could not be given the world warp: it stays still", t);
			chosen = null;
			try {
				setCull(false);
			} catch (Throwable ignored) {
				// (already said)
			}
		}
	}

	private static void setCull(boolean want) {
		if (want == cullBound) {
			return;
		}
		if (want) {
			Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
			DhWarp.onX = cam.x;
			DhWarp.onZ = cam.z;
			DhApi.overrides.bind(IDhApiCullingFrustum.class, CULL);
		} else {
			DhApi.overrides.unbind(IDhApiCullingFrustum.class, CULL);
		}
		cullBound = want;
	}

	/**
	 * Its settings the grid's program draws with (DhWarp's, which under its OpenGL renderer are read back from its own program): here
	 * from its config, as its Blaze renderer fills its own blocks. Every 40 frames.
	 */
	private static void settings() {
		if (frame % 40 != 1 && frame > 1) {
			return;
		}
		try {
			var g = DhApi.Delayed.configs.graphics();
			var n = g.noiseTexture();
			DhWarp.noiseOn = Boolean.TRUE.equals(n.noiseEnabled().getValue()) ? 1 : 0;
			DhWarp.noiseSteps = n.noiseSteps().getValue();
			DhWarp.noiseIntensity = n.noiseIntensity().getValue();
			DhWarp.noiseDropoff = n.noiseDropoff().getValue();
			DhWarp.micro = 0.01f;
			// (what its public API leaves out, from its config as its Blaze renderer reads it: another Distant Horizons, the defaults)
			DhWarp.dither = com.seibel.distanthorizons.core.config.Config.Client.Advanced.Graphics.Quality.ditherDhFade.get() ? 1 : 0;
			float ratio = com.seibel.distanthorizons.core.config.Config.Client.Advanced.Graphics.Experimental.earthCurveRatio.get();
			DhWarp.earthRadius = ratio >= -1f && ratio <= 1f ? 0f : 6371000f / ratio;
			DhWarp.frameMod8 = com.seibel.distanthorizons.core.config.Config.Client.Advanced.Graphics.enableAntiAliasing.get() ? 0f : -1f;
			DhWarp.whiteWorld = com.seibel.distanthorizons.core.config.Config.Client.Advanced.Debugging.enableWhiteWorld.get() ? 1 : 0;
		} catch (Throwable t) {
			// (another Distant Horizons: the grid draws with DhWarp's defaults)
		}
	}

	/** The warp's numbers for this frame into the next buffer of the ring (DhBlazeShaders.BLOCK): DhWarpProgram.fillUniformData's. */
	private static boolean write(String warp) {
		if (ring == null) {
			ring = new MappableRingBuffer(() -> "orbital world warp (Distant Horizons)", GpuBuffer.USAGE_MAP_WRITE | GpuBuffer.USAGE_UNIFORM, DhBlazeShaders.BLOCK_BYTES);
		}
		try (GpuBufferSlice.MappedView view = ring.currentBuffer().map(false, true)) {
			Std140Builder b = Std140Builder.intoBuffer(view.data());
			float[] w = WorldWarp.params();
			for (int i = 0; i < 4; i++) {
				b.putVec4(w[i * 4], w[i * 4 + 1], w[i * 4 + 2], w[i * 4 + 3]);
			}
			Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
			float cx = (float) cam.x, cy = (float) cam.y, cz = (float) cam.z;
			b.putVec4(cx, cy, cz, 0f);
			b.putVec4((float) (cam.x - cx), (float) (cam.y - cy), (float) (cam.z - cz), 1f);
			float sunA = WarpRender.sunAngle();
			b.putVec4(0.47f, 0.65f, 1.0f, 1f);
			b.putVec4((float) Math.cos(sunA), (float) Math.sin(sunA), 0f, sunA);
			b.putMat4f(new org.joml.Matrix4f().m23(1f).m33(0f));
			float[] d = WorldWarp.dataAt(cam.x, cam.z);
			for (int i = 0; i < 64; i++) {
				int k = 4 * i;
				b.putVec4(k < d.length ? d[k] : 0f, k + 1 < d.length ? d[k + 1] : 0f, k + 2 < d.length ? d[k + 2] : 0f, k + 3 < d.length ? d[k + 3] : 0f);
			}
			float reach = DhWarp.reach();
			b.putVec4(0f, reach, 0f, 0f);
			b.putVec4(0f, reach, 0f, reach);
			boolean ripple = DhWarp.clipFirst(warp);
			boolean hide = FoldNative.hidingDh(); // (w: FoldNative's later reads after the reveal, as DhWarpProgram's)
			b.putVec4(readAhead || hide ? 1f : DhWarp.plainV, readAhead ? 1f : DhWarp.plainF, DhWarp.earlyClip && ripple ? 0f : 1f, hide ? 1f : 0f);
			// (the seal from the swell, as DhWarpProgram ramps it: the ripples bend the land too little to open its seams)
			float k = Math.min(Math.max((w[3] - 18.45f) / 1.0f, 0f), 1f);
			float seal = "fold".equals(WorldWarp.source()) ? k : 1f;
			if (DhWarp.sealWater <= 0f && DhWarp.sealLand <= 0f) {
				seal = 0f;
			}
			b.putVec4(DhWarp.sealWater * seal, DhWarp.sealLand * seal, Math.max(DhWarp.sealCells, 0f), 0f);
			b.putVec4("all".equals(DhWarp.mode) ? 1f : 0f, 0f, 0f, 0f);
			// (FoldNative's zone round the target, as DhWarpProgram hands its OpenGL ripple programs orbKeep: radius 0 when off)
			float[] keep = FoldNative.keepNow();
			b.putVec4(keep[0], keep[1], keep[2], keep[3]);
			// (the Orrery's saved copy of the land: the chunks it draws, which this far land leaves out: CopyClient.clipMask)
			int[] corner = new int[2];
			int[] bits = dev.orbital.client.copy.CopyClient.clipMask(corner);
			b.putVec4(bits == null ? 0f : (float) (corner[0] * 16.0 - cam.x), bits == null ? 0f : (float) (corner[1] * 16.0 - cam.z), bits == null ? 0f : 1f, 0f);
			for (int w4 = 0; w4 < 16; w4 += 4) {
				b.putIVec4(bits == null ? 0 : bits[w4], bits == null ? 0 : bits[w4 + 1], bits == null ? 0 : bits[w4 + 2], bits == null ? 0 : bits[w4 + 3]);
			}
		}
		return true;
	}

	/**
	 * RenderPassWrapper.setPipeline (DhBlazePassMixin), before it: the pipeline its pass is to draw with. One of its terrain pipelines,
	 * with a warp on and its pipeline built: the warp's, and its numbers handed to the pass. Else `p` as it is. Render thread.
	 */
	public static RenderPipeline pipeline(RenderPipeline p, RenderPass rp) {
		terrainPass = false;
		if (!on || p == null) {
			return p;
		}
		try {
			Identifier at = p.getLocation();
			boolean opaque = DH_OPAQUE.equals(at);
			if (!opaque && !DH_TRANSPARENT.equals(at)) {
				return p;
			}
			if ((opaque ? opaqueBase : transparentBase) != p) {
				if (opaque) {
					opaqueBase = p;
				} else {
					transparentBase = p;
				}
				derive();
			}
			terrainPass = true;
			// (each pass sets its own buffers: from 3.5 its land has no vertex buffer, and one left from another draw is not its land)
			lastVertex = null;
			lastIndex = null;
			pass = rp;
			base = p;
			drawn = null;
			passFrame = frame;
			if (chosen == null || !written) {
				return p;
			}
			RenderPipeline d = ready(p, chosen, !backs);
			if (d == null) {
				return p;
			}
			rp.setUniform(DhBlazeShaders.BLOCK_NAME, ring.currentBuffer());
			drawn = chosen;
			swapped++;
			return d;
		} catch (Throwable t) {
			WorldWarp.failed("dhblaze:swap", "the world warp's pipeline could not be handed to Distant Horizons' Blaze renderer: its far land stays still", t);
			on = false;
			return p;
		}
	}

	/** Before each buffer of its land is drawn: where it lies (relative to the camera). */
	private static void beforeBuffer(DhApiBeforeBufferRenderEvent.EventParam e) {
		if (!terrainPass || drawn == null || e == null || e.modelPos == null) {
			return;
		}
		try {
			if (FoldNative.recording()) {
				FoldNative.offset(e.modelPos.x, e.modelPos.y, e.modelPos.z);
			}
			if ((DhWarp.RIPPLE.equals(drawn) || DhWarp.FARP.equals(drawn)) && DhWarp.farOn) {
				// (a buffer lying wholly far from the target drawn with `foldfar`, the same land with the drop's and the creases' code left out:
				// as DhWarpProgram.setModelOffsetPos does under its OpenGL renderer)
				Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
				boolean far = DhWarp.far(e.modelPos.x + cam.x, e.modelPos.z + cam.z);
				String want = far ? DhWarp.FARP : DhWarp.RIPPLE;
				RenderPipeline d = want.equals(drawn) ? null : ready(base, want, !backs);
				if (d != null) {
					pass.setPipeline(RenderSystem.getCompiledPipeline(d));
					drawn = want;
				}
				if (DhWarp.FARP.equals(drawn)) {
					DhWarp.farBuffers++;
				} else {
					DhWarp.nearBuffers++;
				}
			}
		} catch (Throwable t) {
			WorldWarp.failed("dhblaze:buffer", "the Fold's far program could not be handed to Distant Horizons' Blaze renderer: its ripple program draws all of its land", t);
			DhWarp.farOn = false;
		}
	}

	/** RenderPassWrapper.setVertexBuffer, setIndexBuffer: the buffers its next draw takes. */
	public static void vertexBuffer(GpuBuffer b) {
		if (terrainPass) {
			lastVertex = b;
		}
	}

	public static void indexBuffer(GpuBuffer b) {
		if (terrainPass) {
			lastIndex = b;
		}
	}

	/**
	 * RenderPassWrapper.drawIndexed, before it: a buffer of its land drawn. Recorded for FoldNative's field in the frame it reads it;
	 * with no warp on, a built warp pipeline not yet drawn is drawn once with this buffer into one pixel (primed), so the driver finishes
	 * it now and not at the strike.
	 */
	public static void drawIndexed(int count) {
		if (!terrainPass) {
			return;
		}
		try {
			DhWarp.buffers++;
			if (base == opaqueBase) {
				opaqueDrawn = frame;
			} else {
				transparentDrawn = frame;
			}
			if (FoldNative.recording() && lastVertex instanceof GlBuffer v && lastIndex instanceof GlBuffer i) {
				FoldNative.recordBuffer(v.handle(), i.handle(), count, DhFormat.stride(base));
			}
			if (chosen == null && !WorldWarp.active() && dev.orbital.client.StrikeShader.PRIME) {
				prime(count);
			}
		} catch (Throwable t) {
			WorldWarp.failed("dhblaze:draw", "Distant Horizons' Blaze renderer's land could not be recorded or primed for the world warp", t);
		}
	}

	private static int primeScratch, primeScratchT;
	/** The frame each of its terrain pipelines last drew a buffer: one that draws none (no water in view) is not waited on to be primed. */
	private static int opaqueDrawn = -1000, transparentDrawn = -1000;

	private static void prime(int count) {
		boolean opaque = base == opaqueBase;
		if ((opaque ? primeScratch : primeScratchT) == frame || base == null || DERIVED.isEmpty()) {
			return;
		}
		// (looked for once a frame at most for each of its two pipelines' passes, and one drawn at most there)
		if (opaque) {
			primeScratch = frame;
		} else {
			primeScratchT = frame;
		}
		RenderPipeline w = null;
		for (Map.Entry<Key, Optional<RenderPipeline>> e : DERIVED.entrySet()) {
			RenderPipeline d = e.getValue().orElse(null);
			if (e.getKey().base() == base && d != null && !PRIMED.contains(d) && ShaderWarmup.ready(d) && !ShaderWarmup.failed(d)) {
				w = d;
				break;
			}
		}
		if (w == null || !dev.orbital.client.LoadBudget.takeForDraw("first draw dh warp")) {
			return; // (one hand-over a frame: the next)
		}
		if (ring == null) {
			ring = new MappableRingBuffer(() -> "orbital world warp (Distant Horizons)", GpuBuffer.USAGE_MAP_WRITE | GpuBuffer.USAGE_UNIFORM, DhBlazeShaders.BLOCK_BYTES);
		}
		long t0 = System.nanoTime();
		try {
			pass.enableScissor(0, 0, 1, 1);
			pass.setUniform(DhBlazeShaders.BLOCK_NAME, ring.currentBuffer());
			pass.setPipeline(RenderSystem.getCompiledPipeline(w));
			pass.drawIndexed(count, 1, 0, 0, 0);
		} finally {
			pass.setPipeline(RenderSystem.getCompiledPipeline(base));
			pass.disableScissor();
			PRIMED.add(w);
			primedNow++;
		}
		dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: the far land's warp pipeline {} drawn once ahead of its strikes ({} ms on the render thread)", w.getLocation().getPath(),
				(System.nanoTime() - t0) / 1_000_000L);
	}

	/** DhWarp.primed under its Blaze renderer: warp `name`'s pipelines all drawn once ahead, or can't be now, or need not be. */
	static boolean primed(String name) {
		if (!on || !dev.orbital.client.StrikeShader.PRIME || "off".equals(DhWarp.mode) || frame - passFrame > 30) {
			return true;
		}
		for (Map.Entry<Key, Optional<RenderPipeline>> e : DERIVED.entrySet()) {
			RenderPipeline d = e.getValue().orElse(null);
			String w = e.getKey().warp();
			boolean ofIt = name.equals(w) || ("fold".equals(name) && (w.startsWith("fold")));
			int drew = e.getKey().base() == opaqueBase ? opaqueDrawn : transparentDrawn;
			if (ofIt && frame - drew <= 30 && d != null && !PRIMED.contains(d) && ShaderWarmup.ready(d) && !ShaderWarmup.failed(d)) {
				return false;
			}
		}
		if ("fold".equals(name)) {
			for (DhWarpProgram g : GRID.values()) {
				if (g.state == DhWarpProgram.State.READY && !g.primed) {
					return false;
				}
			}
		}
		return true;
	}

	// ---- FoldNative's grid ------------------------------------------------------------------------------------------------------------

	private static int gridFbo, fboColor, fboDepth, gridPrimeFrame = -1;

	/** As a pass of its terrain begins (its event, before its render pass is opened): FoldNative's pass, and its grid drawn in the first. */
	private static void beforePass(DhApiRenderParam e) {
		if (on && chosen == null && !WorldWarp.active() && dev.orbital.client.StrikeShader.PRIME && gridPrimeFrame != frame) {
			// (FoldNative's grid programs drawn once ahead, one a frame, with the warp off: as DhWarp.primeGrid does for its OpenGL renderer;
			// they were first drawn all at once at the switch to the grid)
			gridPrimeFrame = frame;
			for (DhWarpProgram q : GRID.values()) {
				if (q.state == DhWarpProgram.State.READY && !q.primed) {
					if (!dev.orbital.client.LoadBudget.takeForDraw("first draw grid " + q.warp)) {
						break;
					}
					long t0 = System.nanoTime();
					try {
						drawGrid(q, e, true);
					} catch (Throwable t) {
						WorldWarp.failed("dhblaze:gridprime", "the Fold's grid could not be drawn ahead under Distant Horizons' Blaze renderer: drawn first as it stands in", t);
					} finally {
						q.primed = true;
					}
					dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: the Fold's grid shader for {} drawn once ahead under Distant Horizons' Blaze renderer ({} ms)", q.warp,
							(System.nanoTime() - t0) / 1_000_000L);
					break;
				}
			}
		}
		if (!on || chosen == null) {
			return;
		}
		try {
			int pi;
			if (FoldNative.recording()) {
				// (FoldNative reads its block atlas off texture unit 1 as its first pass begins, where its OpenGL renderer has it)
				int atlas = glId(blaze(DhApi.Delayed.renderProxy.getDhBlockRatioAtlasTextureBlazeWrapper()));
				int act = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
				GL13C.glActiveTexture(GL13C.GL_TEXTURE1);
				int was = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
				GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, atlas);
				GL13C.glActiveTexture(act);
				pi = FoldNative.pass();
				GL13C.glActiveTexture(GL13C.GL_TEXTURE1);
				GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, was);
				GL13C.glActiveTexture(act);
			} else {
				pi = FoldNative.pass();
			}
			DhWarpProgram g = GRID.get(chosen);
			if (FoldNative.drawNow(pi) && g != null && g.state == DhWarpProgram.State.READY && e != null) {
				drawGrid(g, e);
			}
		} catch (Throwable t) {
			WorldWarp.failed("dhblaze:grid", "the Fold's native far land could not be drawn into Distant Horizons' Blaze picture: drawn as ever", t);
			FoldNative.on = false;
		}
	}

	private static Object[] blaze(DhApiResult<IDhApiBlazeTextureWrapper> r) {
		if (r == null || !r.success || r.payload == null || !(r.payload.getWrappedMcObject() instanceof Object[] a)) {
			throw new IllegalStateException("Distant Horizons' Blaze texture is not there");
		}
		return a;
	}

	private static int glId(Object[] wrapped) {
		for (Object o : wrapped) {
			if (o instanceof GlTexture t) {
				return t.glId();
			}
			if (o instanceof GlTextureView v) {
				return v.texture().glId();
			}
		}
		throw new IllegalStateException("Distant Horizons' Blaze texture is not an OpenGL one (the game's Vulkan backend?)");
	}

	private static int samplerOf(Object[] wrapped) {
		for (Object o : wrapped) {
			if (o instanceof GlSampler s) {
				return s.getId();
			}
		}
		return 0;
	}

	/**
	 * The grid drawn into its colour and depth textures (a framebuffer of ours on them), with its opaque pipeline's depth test, before its
	 * opaque pass is opened: what DhWarp.sample does inside its OpenGL renderer's pass. The game's cached GL state (framebuffer, depth,
	 * blend, colour mask, scissor, the textures of units 0 and 1) is set through GlStateManager, so its next pass sets back what it needs;
	 * the rest (viewport, program, the field's units) is put back as it was.
	 */
	private static void drawGrid(DhWarpProgram g, DhApiRenderParam e) {
		drawGrid(g, e, false);
	}

	/** As above; `primeOnly`: `g` drawn once into the corner pixel, in the grid's state, with its tiny vertex buffer (primed ahead). */
	private static void drawGrid(DhWarpProgram g, DhApiRenderParam e, boolean primeOnly) {
		IDhApiRenderProxy proxy = DhApi.Delayed.renderProxy;
		Object[] col = blaze(proxy.getDhColorTextureBlazeWrapper()), dep = blaze(proxy.getDhDepthTextureBlazeWrapper());
		Object[] atl = blaze(proxy.getDhBlockRatioAtlasTextureBlazeWrapper());
		int c = glId(col), d = glId(dep);
		GlTexture ct = col[0] instanceof GlTexture t ? t : ((GlTextureView) col[1]).texture();
		int w = ct.getWidth(0), h = ct.getHeight(0);
		if (gridFbo == 0 || c != fboColor || d != fboDepth) {
			if (gridFbo == 0) {
				gridFbo = GlStateManager.glGenFramebuffers();
			}
			GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, gridFbo);
			GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, c, 0);
			GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_DEPTH_ATTACHMENT, GL11C.GL_TEXTURE_2D, d, 0);
			GL20C.glDrawBuffers(new int[] {GL30C.GL_COLOR_ATTACHMENT0});
			int status = GL30C.glCheckFramebufferStatus(GL30C.GL_FRAMEBUFFER);
			if (status != GL30C.GL_FRAMEBUFFER_COMPLETE) {
				throw new IllegalStateException("the grid's framebuffer on Distant Horizons' textures is not complete: " + status);
			}
			fboColor = c;
			fboDepth = d;
		}
		int[] vp = new int[4];
		GL11C.glGetIntegerv(GL11C.GL_VIEWPORT, vp);
		int prog = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM);
		GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, gridFbo);
		GL11C.glViewport(0, 0, w, h);
		CompareOp op = opaqueBase != null && opaqueBase.getDepthStencilState() != null ? opaqueBase.getDepthStencilState().depthTest() : CompareOp.GREATER_THAN;
		GlStateManager._enableDepthTest();
		GlStateManager._depthFunc(op == CompareOp.LESS_THAN ? GL11C.GL_LESS : op == CompareOp.LESS_THAN_OR_EQUAL ? GL11C.GL_LEQUAL
				: op == CompareOp.GREATER_THAN_OR_EQUAL ? GL11C.GL_GEQUAL : GL11C.GL_GREATER);
		GlStateManager._depthMask(true);
		GlStateManager._disableBlend(0);
		GlStateManager._colorMask(0, 15);
		GlStateManager._disableScissorTest();
		// (its light map on unit 0 and its block atlas on unit 1, where the grid's program reads them (DhWarpProgram.fillUniformData))
		GpuTextureView light = Minecraft.getInstance().gameRenderer.levelLightmap();
		GpuSampler ls = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
		GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
		GlStateManager._bindTexture(((GlTextureView) light).texture().glId());
		GL33C.glBindSampler(0, ls instanceof GlSampler s ? s.getId() : 0);
		GlStateManager._activeTexture(GL13C.GL_TEXTURE1);
		GlStateManager._bindTexture(glId(atl));
		GL33C.glBindSampler(1, samplerOf(atl));
		// (the field's units sampled by the field's own settings, not a sampler the game left on them)
		for (int u = FoldNative.UNIT0; u < FoldNative.UNIT0 + FoldNative.SAMPLERS.length; u++) {
			GL33C.glBindSampler(u, 0);
		}
		try {
			if (primeOnly) {
				GlStateManager._enableScissorTest();
				GlStateManager._scissorBox(0, 0, 1, 1);
				FoldNative.primeAhead(g.id);
				GlStateManager._disableScissorTest();
				return;
			}
			if (!gridPrimed) {
				// (every phase's grid program drawn once now, into one pixel, as the land is read: not as the strike reaches it)
				gridPrimed = true;
				GlStateManager._enableScissorTest();
				GlStateManager._scissorBox(0, 0, 1, 1);
				for (DhWarpProgram q : GRID.values()) {
					if (q != g && q.state == DhWarpProgram.State.READY) {
						FoldNative.prime(q.id);
					}
				}
				GlStateManager._disableScissorTest();
			}
			g.fillUniformData(e);
			if (FoldNative.ownsClip() && g.uClipDistance >= 0) {
				GL20C.glUniform1f(g.uClipDistance, 0f);
				if (g.uDitherDhRendering >= 0) {
					GL20C.glUniform1i(g.uDitherDhRendering, 0);
				}
			}
			FoldNative.draw(g.id, g.samplers, g.orbFieldA, g.orbFieldB);
		} finally {
			GL20C.glUseProgram(prog);
			GL11C.glViewport(vp[0], vp[1], vp[2], vp[3]);
		}
	}

	/** DhWarp.counted under its Blaze renderer: after it has drawn the frame. FoldNative reads its recorded land; the ring moves on. */
	static void afterFrame() {
		// (FoldNative's capture makes its textures on the active unit and leaves 0 bound there, and samples units 7 and 8: the binding put
		// back, as the game's own copy of it has it, and no sampler of the game's over its textures)
		int act = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
		int was = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
		boolean capture = FoldNative.recording();
		if (capture) {
			GL33C.glBindSampler(7, 0);
			GL33C.glBindSampler(8, 0);
		}
		try {
			FoldNative.afterFrame();
		} finally {
			if (capture) {
				GL13C.glActiveTexture(act);
				GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, was);
			}
			terrainPass = false;
			pass = null;
			lastVertex = null;
			lastIndex = null;
			if (written && ring != null) {
				try {
					ring.rotate();
				} catch (Throwable t) {
					WorldWarp.failed("dhblaze:rotate", "the world warp's numbers for Distant Horizons' Blaze renderer could not move on: its far land stays still", t);
					on = false;
				}
			}
			written = false;
		}
	}

	/** For the test control channel (`mcctl dhwarp`). */
	static String describe() {
		return "blaze " + (on ? "on" : "off") + " chosen " + chosen + " backs " + backs + " bases " + (opaqueBase != null ? "o" : "-") + (transparentBase != null ? "t" : "-")
				+ " pipelines " + DERIVED.size() + " ready " + DERIVED.values().stream().filter(o -> o.isPresent() && ShaderWarmup.ready(o.get())).count()
				+ " primed " + PRIMED.size() + " swapped " + swapped + " grid " + GRID.size();
	}
}
