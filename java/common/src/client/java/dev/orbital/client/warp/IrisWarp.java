package dev.orbital.client.warp;

import com.mojang.blaze3d.buffers.Std140Builder;
import dev.orbital.OrbitalMod;
import dev.orbital.client.ShaderWarmup;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.KHRParallelShaderCompile;
import org.lwjgl.system.MemoryUtil;

/**
 * The world warp under an Iris shader pack. The pack draws Sodium's terrain with programs of its own, which know nothing of a warp. So
 * for the warp that is wanted, Iris is asked for its terrain programs (solid, cutout, translucent, and the shadow map's three) once
 * more, by its own code, with the warp joined to their text as it patches them ({@link IrisWarpText}, {@link #joined}); and while the
 * warp is on and all of them are built, they are handed to Iris where it looks its own up ({@link #program}). Everything round them
 * (targets, samplers, uniforms, blending) is the pack's.
 *
 * <p>Found by reflection and hooked by name (mixin/warp/Iris*Mixin): Iris is not on the class path. Two generations are known: 1.11
 * (the programs are plain OpenGL ones: the warp's numbers go to them in a uniform buffer of our own) and 1.12 (Iris binds every block a
 * program has from the render pass's, where WarpRender.bind puts them). Anything not as expected is logged once and the warp stays
 * off under packs, the land still, as before.
 *
 * <p>{@code -Dorbital.warp.iris=off} leaves the land still under a pack.
 */
public final class IrisWarp {
	private IrisWarp() {}

	private static final boolean ON = !"off".equals(System.getProperty("orbital.warp.iris"));
	/**
	 * The warps drawn under a pack. The Orrery's too (2026-12-20): its islands of loaded land rise under the pack as without one, and its
	 * rider is carried with them (OrClient.rideView); only its saved copy of the land past the render distance (CopyClient, drawn with the
	 * game's own pipelines, for which Iris has no program) stays off under a pack. `-Dorbital.warp.iris.orrery=off`: its land still, as before.
	 */
	private static final java.util.Set<String> WARPS = "off".equals(System.getProperty("orbital.warp.iris.orrery"))
			? java.util.Set.of("fold", "worldeater", "earthquake") : java.util.Set.of("fold", "worldeater", "earthquake", "orrery");
	private static final String[] KEYS = {"SODIUM_TERRAIN_SOLID", "SODIUM_TERRAIN_CUTOUT", "SODIUM_TERRAIN_TRANSLUCENT", "SHADOW_SODIUM_TERRAIN_SOLID",
			"SHADOW_SODIUM_TERRAIN_CUTOUT", "SHADOW_SODIUM_TERRAIN_TRANSLUCENT"};

	private enum State { BUILDING, READY, FAILED }

	/** One warp's programs for one of Iris' pipelines (a pack in a dimension). */
	private static final class Programs {
		final String warp;
		final long since = System.nanoTime();
		final Map<Object, Object> byKey = new HashMap<>();
		final ArrayDeque<Object> left = new ArrayDeque<>();
		State state = State.BUILDING;
		/** The program the driver is building: its key, Iris' supplier or program, and the OpenGL programs waited for. */
		Object key, pending;
		List<Object> bindings;
		int[] ids;

		Programs(String warp) {
			this.warp = warp;
		}
	}

	/** By Iris' ShaderMap (one to a pipeline), which goes when its pipeline does: Iris closes our programs with its own. */
	private static final Map<Object, Map<String, Programs>> BUILT = new WeakHashMap<>();
	/** This frame's pipeline and its ShaderMap, null without a pack. */
	private static Object pipeline, shaderMap;
	/** The warp whose text is joined to what Iris patches now (this thread only, while {@link #start} asks). */
	private static final ThreadLocal<String> JOINING = new ThreadLocal<>();
	private static String joinFailed;
	private static boolean failed;

	// ---- what the rest of the warp asks ------------------------------------------------------------------------------------------------

	/** Whether warp `name` can be drawn under the pack in use now. */
	static boolean ready(String name) {
		Programs p = now(name);
		return p != null && p.state == State.READY;
	}

	/** Whether nothing more is to be waited for: warp `name`'s programs are built, or will not be. True with no pack. */
	public static boolean settled(String name) {
		if (!ON || failed || pipeline == null || !WARPS.contains(name)) {
			return true;
		}
		Programs p = now(name);
		return p != null && p.state != State.BUILDING;
	}

	/** Whether the land stands still under the pack in use: the warp switched off, Iris not as expected, or a warp this pack would not take. */
	public static boolean landStill() {
		if (!ON || failed || WorldWarp.refused()) {
			return true;
		}
		Map<String, Programs> all = shaderMap == null ? null : BUILT.get(shaderMap);
		return all != null && all.values().stream().anyMatch(p -> p.state == State.FAILED);
	}

	private static Programs now(String name) {
		Object m = shaderMap;
		Map<String, Programs> all = m == null || name == null ? null : BUILT.get(m);
		return all == null ? null : all.get(name);
	}

	/**
	 * Each frame under a pack, outside every render pass: finds Iris' pipeline and moves the building on, one program with the driver at a
	 * time, of the chosen laser's warp and the one that is set. Render thread.
	 */
	public static void frame(boolean pack, String chosen) {
		if (!pack || !ON || failed || WorldWarp.refused()) {
			pipeline = shaderMap = null;
			return;
		}
		try {
			Object p = Iris.pipeline();
			if (p == null) {
				pipeline = shaderMap = null;
				return;
			}
			if (p != pipeline) {
				pipeline = p;
				shaderMap = Iris.shaderMap.invoke(p);
			}
			for (String w : new String[] {WorldWarp.source(), chosen}) {
				if (w == null || !WARPS.contains(w)) {
					continue;
				}
				Programs s = BUILT.computeIfAbsent(shaderMap, k -> new HashMap<>()).computeIfAbsent(w, IrisWarp::begin);
				if (s.state == State.BUILDING) {
					// (Iris binds a program as it looks through it; the game remembers which it left bound)
					int was = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM);
					try {
						step(s);
					} finally {
						com.mojang.renderpearl.backend.opengl.GlStateManager._glUseProgram(was);
					}
					return;
				}
			}
		} catch (Throwable t) {
			give("iris", "Iris is not as expected (another version?): the world warp stays off under shader packs", t);
		}
	}

	private static void give(String key, String what, Throwable t) {
		failed = true;
		pipeline = shaderMap = null;
		WorldWarp.failed(key, what, t);
	}

	private static Programs begin(String warp) {
		Programs s = new Programs(warp);
		for (String k : KEYS) {
			Object key = Iris.key(k);
			try {
				if (Iris.getShader.invoke(shaderMap, key) != null) {
					s.left.add(key); // (a pack without a shadow map has no program for it)
				}
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException(e);
			}
		}
		return s;
	}

	private static void step(Programs s) {
		try {
			if (s.pending != null) {
				if (!linked(s)) {
					return;
				}
				finish(s);
			}
			if (!s.left.isEmpty()) {
				start(s, s.left.poll());
				return;
			}
			s.state = State.READY;
			OrbitalMod.LOGGER.info("[warp] the {} world warp is ready under the shader pack: {} programs in {} s", s.warp, s.byKey.size(),
					String.format(java.util.Locale.ROOT, "%.1f", (System.nanoTime() - s.since) / 1e9));
		} catch (Throwable t) {
			s.state = State.FAILED;
			s.pending = null;
			Throwable why = t instanceof java.lang.reflect.InvocationTargetException && t.getCause() != null ? t.getCause() : t;
			WorldWarp.failed("iris:" + s.warp, "the " + s.warp + " world warp could not be joined to this shader pack's terrain: the land stands still under it", why);
		}
	}

	/** Asks Iris for the program of `key` with the warp in it, as it made its own; the driver then has it. */
	private static void start(Programs s, Object key) throws Exception {
		s.key = key;
		joinFailed = null;
		JOINING.set(s.warp);
		Object supplier;
		try {
			Object source = Iris.resolve.invoke(Iris.resolver.get(pipeline), Iris.keyProgram.invoke(key));
			supplier = (Boolean.TRUE.equals(Iris.keyShadow.invoke(key)) ? Iris.createShadow : Iris.create).invoke(pipeline, Iris.keyName.invoke(key), source, key,
					Iris.keyPatch.get(key));
			if (joinFailed != null) {
				throw new IllegalStateException(joinFailed);
			}
			if (Iris.partial != null) {
				s.pending = supplier;
				s.ids = new int[] {(Integer) Iris.partialProgram.invoke(Iris.partial.invoke(supplier))};
			} else {
				// (1.12: made whole, then given to the driver by `prepare`)
				Object program = ((java.util.function.Supplier<?>) Iris.supplied.invoke(supplier)).get();
				own(program);
				Iris.prepare.invoke(program);
				s.pending = program;
				s.bindings = Iris.bindings(program);
				s.ids = new int[s.bindings.size()];
				for (int i = 0; i < s.ids.length; i++) {
					s.ids[i] = s.bindings.get(i).getClass().getField("program").getInt(s.bindings.get(i));
				}
			}
		} finally {
			JOINING.remove();
		}
	}

	private static boolean linked(Programs s) {
		if (ShaderWarmup.parallel()) {
			for (int id : s.ids) {
				if (GL20C.glGetProgrami(id, KHRParallelShaderCompile.GL_COMPLETION_STATUS_KHR) == 0) {
					return false;
				}
			}
		}
		return true;
	}

	private static void finish(Programs s) throws Exception {
		Object program = s.pending;
		if (Iris.partial != null) {
			int id = s.ids[0];
			if (GL20C.glGetProgrami(id, GL20C.GL_LINK_STATUS) == 0) {
				throw new IllegalStateException("not linked: " + GL20C.glGetProgramInfoLog(id));
			}
			program = ((java.util.function.Supplier<?>) Iris.supplied.invoke(s.pending)).get();
			own(program);
			int block = GL31C.glGetUniformBlockIndex(id, "OrbitalWarp");
			if (block >= 0) {
				GL31C.glUniformBlockBinding(id, block, binding());
			}
		} else {
			for (Object b : s.bindings) {
				b.getClass().getMethod("finishCompilation").invoke(b);
			}
		}
		s.byKey.put(s.key, program);
		s.pending = null;
	}

	/** Iris closes it with its own when the pipeline goes. */
	@SuppressWarnings("unchecked")
	private static void own(Object program) throws ReflectiveOperationException {
		((Collection<Object>) Iris.loaded.get(pipeline)).add(program);
	}

	// ---- what the mixins ask -----------------------------------------------------------------------------------------------------------

	/** What Iris patched Sodium's terrain program to (TransformPatcher.patchSodium), with the warp joined while {@link #start} asks; else as it is. */
	public static Map<?, String> joined(Map<?, String> patched) {
		String warp = JOINING.get();
		if (warp == null || patched == null) {
			return patched;
		}
		try {
			Object vertex = null, fragment = null;
			boolean between = false;
			for (Map.Entry<?, String> e : patched.entrySet()) {
				String stage = String.valueOf(((Enum<?>) e.getKey()).name());
				if (e.getValue() == null) {
					continue;
				}
				switch (stage) {
					case "VERTEX" -> vertex = e.getKey();
					case "FRAGMENT" -> fragment = e.getKey();
					default -> between = true;
				}
			}
			// (a copy: Iris keeps what it patched for the next time it is asked)
			Map<Object, String> out = new HashMap<>(patched);
			out.put(vertex, IrisWarpText.vertex(patched.get(vertex), WarpRender.glsl(warp, false), !between));
			if (!between) {
				out.put(fragment, IrisWarpText.fragment(patched.get(fragment), WarpRender.glsl(warp, true)));
			}
			return out;
		} catch (Throwable t) {
			joinFailed = t.toString();
			return patched;
		}
	}

	/** Whether a program of ours is being made, under the name of Iris' own: it takes that one's place among the targets (1.12). */
	public static boolean making() {
		return JOINING.get() != null;
	}

	/** The program Iris draws `key` with: ours while the warp is on and its numbers are bound; else its own. */
	public static Object program(Object map, Object key, Object own) {
		if (map != shaderMap || own == null || !WarpRender.isBound() || !WorldWarp.active()) {
			return own;
		}
		Programs s = now(WorldWarp.source());
		Object p = s == null || s.state != State.READY ? null : s.byKey.get(key);
		return p == null ? own : p;
	}

	// ---- the warp's numbers, for programs Iris binds no block of ours to (1.11) ---------------------------------------------------------

	private static int ubo, binding = -1;
	private static ByteBuffer numbers;

	private static int binding() {
		if (binding < 0) {
			binding = GL11C.glGetInteger(GL31C.GL_MAX_UNIFORM_BUFFER_BINDINGS) - 1; // (the game and Iris count up from 0)
		}
		return binding;
	}

	/** Hands the warp's numbers to the programs of 1.11 (nothing to do for 1.12's: WarpRender.bind). */
	static void numbers(java.util.function.Consumer<Std140Builder> write, int size) {
		if (Iris.partial == null) {
			return;
		}
		if (numbers == null) {
			numbers = MemoryUtil.memAlloc(size);
			ubo = GL15C.glGenBuffers();
		}
		numbers.clear();
		write.accept(Std140Builder.intoBuffer(numbers));
		numbers.position(0).limit(size);
		int was = GL11C.glGetInteger(GL31C.GL_UNIFORM_BUFFER_BINDING);
		GL15C.glBindBuffer(GL31C.GL_UNIFORM_BUFFER, ubo);
		GL15C.glBufferData(GL31C.GL_UNIFORM_BUFFER, numbers, GL15C.GL_STREAM_DRAW);
		GL30C.glBindBufferBase(GL31C.GL_UNIFORM_BUFFER, binding(), ubo);
		GL15C.glBindBuffer(GL31C.GL_UNIFORM_BUFFER, was);
	}

	// ---- Iris, by reflection -----------------------------------------------------------------------------------------------------------

	private static final class Iris {
		static final Class<?> PIPELINE;
		static final Method manager, current, shaderMap, getShader, resolve, create, createShadow, keyProgram, keyName, keyShadow, supplied;
		/** 1.11's only: the program before it is linked. */
		static final Method partial, partialProgram;
		/** 1.12's only. */
		static final Method prepare;
		static final Field resolver, loaded, keyPatch;
		@SuppressWarnings("rawtypes")
		static final Class KEY;

		static {
			try {
				String p = "net.irisshaders.iris.pipeline.";
				Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
				PIPELINE = Class.forName(p + "IrisRenderingPipeline");
				KEY = Class.forName(p + "programs.ShaderKey");
				Class<?> supplier = Class.forName(p + "programs.ShaderSupplier");
				manager = iris.getMethod("getPipelineManager");
				current = manager.getReturnType().getMethod("getPipelineNullable");
				shaderMap = PIPELINE.getMethod("getShaderMap");
				getShader = shaderMap.getReturnType().getMethod("getShader", KEY);
				resolver = open(PIPELINE.getDeclaredField("resolver"));
				loaded = open(PIPELINE.getDeclaredField("loadedShaders"));
				keyProgram = KEY.getMethod("getProgram");
				keyName = KEY.getMethod("getName");
				keyShadow = KEY.getMethod("isShadow");
				keyPatch = open(KEY.getDeclaredField("patch"));
				resolve = resolver.getType().getMethod("resolve", keyProgram.getReturnType());
				create = open(PIPELINE.getDeclaredMethod("createShader", String.class, java.util.Optional.class, KEY, keyPatch.getType()));
				createShadow = open(PIPELINE.getDeclaredMethod("createShadowShader", String.class, java.util.Optional.class, KEY, keyPatch.getType()));
				supplied = supplier.getMethod("shader");
				Method id = null;
				for (Method m : supplier.getMethods()) {
					if (m.getName().equals("id") && m.getParameterCount() == 0) {
						id = m;
					}
				}
				partial = id;
				partialProgram = id == null ? null : id.getReturnType().getMethod("program");
				prepare = id != null ? null : getShader.getReturnType().getMethod("prepare");
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException(e);
			}
		}

		private static <T extends java.lang.reflect.AccessibleObject> T open(T m) {
			m.setAccessible(true);
			return m;
		}

		/** The pack's pipeline now, null when the game draws as itself. */
		static Object pipeline() throws ReflectiveOperationException {
			Object p = current.invoke(manager.invoke(null));
			return PIPELINE.isInstance(p) ? p : null;
		}

		@SuppressWarnings("unchecked")
		static Object key(String name) {
			return Enum.valueOf(KEY, name);
		}

		/** The OpenGL programs (GlShaderBindings) behind a program of 1.12, one to a phase it is drawn in. */
		static List<Object> bindings(Object program) throws ReflectiveOperationException {
			List<Object> out = new ArrayList<>();
			for (Object variant : ((Map<?, ?>) open(program.getClass().getDeclaredField("variants")).get(program)).values()) {
				for (Object prepared : ((Map<?, ?>) open(variant.getClass().getDeclaredField("shaders")).get(variant)).values()) {
					Object shader = open(prepared.getClass().getDeclaredMethod("shader")).invoke(prepared);
					Object b = open(shader.getClass().getDeclaredField("shader")).get(shader); // (not with Iris' Vulkan backend: refused here)
					if (!out.contains(b)) {
						out.add(b);
					}
				}
			}
			if (out.isEmpty()) {
				throw new IllegalStateException("Iris built nothing for it");
			}
			return out;
		}
	}
}
