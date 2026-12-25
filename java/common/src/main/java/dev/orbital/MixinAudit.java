package dev.orbital;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Which of the mod's mixins took, and which of their injectors hooked nothing. The mod's two own mixin configs are
 * `"required": false` and the client's has `"defaultRequire": 0`, so the game starts whatever a new game, Sodium or Iris build has
 * renamed: and a renamed target silently drops the world warp, the terrain hold or the strike passes under Iris, with no line a
 * player would see. This class is those configs' plugin (`"plugin": "dev.orbital.MixinAudit"` in each): Mixin hands it every
 * mixin as it applies it, before and after, with the target class as it then stands. A mixin begun and never finished failed to
 * apply; an injector whose handler nothing in the finished target calls matched nothing. `client/MixinReport` says which
 * features that leaves off once a world is joined (one WARN); on a dedicated server, {@link #registerServer()} does so at the
 * first tick.
 *
 * Mixin loads this class as the game starts, before the game's classes may be: nothing here names a game class, the mod's other
 * classes (OrbitalMod would load the game's) or the loader's, except in the methods run once the game is up (marked).
 */
public final class MixinAudit implements IMixinConfigPlugin {
	private static final Logger LOG = LoggerFactory.getLogger("orbitallaser");

	/** The configs this plugin is in, by their mixin package (onLoad). */
	private static final Set<String> PACKAGES = ConcurrentHashMap.newKeySet();
	/** Mixin and target (dotted names, "MIXIN|TARGET") begun (preApply). */
	private static final Set<String> STARTED = ConcurrentHashMap.newKeySet();
	/** Mixin and target finished (postApply), with the injectors that hooked nothing there ("handler()" names). */
	private static final Map<String, List<String>> DONE = new ConcurrentHashMap<>();
	/**
	 * Mixins with one of MixinExtras' injectors, by the same key: it puts its calls in after every plugin has been told the target is
	 * finished, so these are judged at the report, from the target's tree as it then stands (let go once judged).
	 */
	private static final Map<String, ClassNode[]> LATER = new ConcurrentHashMap<>();

	/** The mod's own mixin configs this audit reads (its NeoForge-only one is `required` and `defaultRequire: 1`: Mixin fails loudly there). */
	public static final List<String> CONFIGS = List.of("orbitallaser.mixins.json", "orbitallaser.client.mixins.json");

	// ---- the plugin (Mixin calls these; each keeps to plain Java and ASM) ----

	@Override
	public void onLoad(String mixinPackage) {
		PACKAGES.add(mixinPackage);
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		// It only watches, with one exception: a mixin that clashes with another mod's on the same call stands down for it.
		String shortName = mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1);
		// (a mixin into another mod's own classes, Sodium's or Distant Horizons': left out when its target isn't there, so a game
		// without that mod logs no "Error loading class" for it; the class file is looked for, not loaded)
		if (!ownerMod(targetClassName).equals("minecraft")
				&& MixinAudit.class.getClassLoader().getResource(targetClassName.replace('.', '/') + ".class") == null) {
			return false;
		}
		String[] rule = STAND_DOWN.get(shortName);
		if (rule != null) {
			ClassLoader loader = MixinAudit.class.getClassLoader();
			for (int i = 0; i < rule.length; i += 2) {
				if (loader.getResource(rule[i]) != null) {
					STOOD_DOWN.put(shortName, rule[i + 1]);
					return false;
				}
			}
		}
		return true;
	}

	/**
	 * Mixins that stand down when another mod is there, by short name: pairs of (a resource only that mod's jar has, its name).
	 * EntityCollideMixin redirects `Level.getEntityCollisions` in `Entity.collide`; Lithium (entity.collisions.movement) redirects
	 * the same call with a hard requirement, so with both the server failed to start (compat run 2026-12-04), and Moonrise
	 * rewrites `collide` whole. Both already make that lookup fast, so ours is not missed. A resource is looked for, not a class:
	 * nothing may be loaded this early.
	 */
	private static final Map<String, String[]> STAND_DOWN = Map.of(
			"EntityCollideMixin", new String[] {"lithium.mixins.json", "Lithium", "moonrise.mixins.json", "Moonrise"},
			// (LightStorageGuardMixin hooks the game's own light engine; these replace it, and never ask its storage: Starlight and Phosphor by
			// their config's name, ScalableLux's own, Moonrise's, which carries Starlight. A resource only that mod's jar has)
			"LightStorageGuardMixin", new String[] {"scalablelux.mixins.json", "ScalableLux", "moonrise.mixins.json", "Moonrise", "starlight.mixins.json", "Starlight",
				"phosphor.mixins.json", "Phosphor", "ca/spottedleaf/starlight/mixin/common/lightengine/LevelLightEngineMixin.class", "Starlight"});

	/** Mixins whose injectors are for different builds of another mod, one of them enough: DhBlazeUniformMixin's, Distant Horizons 3.3's and 3.4's. */
	static final Set<String> ONE_IS_ENOUGH = Set.of("DhBlazeUniformMixin");

	/** Mixins into a class only some versions of its mod have, which the others do without (IrisWorldTargetsMixin: Iris 1.12 and later). */
	private static final Set<String> SOME_VERSIONS = Set.of("warp.IrisWorldTargetsMixin");

	/** Mixins that stood down (short name to the mod they gave way to): reported in the detail line, never as lost. */
	private static final Map<String, String> STOOD_DOWN = new ConcurrentHashMap<>();

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
		STARTED.add(key(mixinClassName, targetClassName));
	}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
		List<String> dead;
		try {
			ClassNode mixin = mixinInfo.getClassNode(0);
			dead = deadInjectors(mixin, targetClass, mixinClassName);
			if (!dead.isEmpty() && hasMixinExtras(mixin)) {
				LATER.put(key(mixinClassName, targetClassName), new ClassNode[] {mixin, targetClass});
			}
		} catch (Throwable t) {
			// (never let the audit stop a mixin: it is only a report)
			dead = List.of();
			LOG.debug("orbital: mixin audit could not read {}: {}", mixinClassName, t.toString());
		}
		DONE.put(key(mixinClassName, targetClassName), dead);
	}

	private static boolean hasMixinExtras(ClassNode mixin) {
		return mixin.methods.stream().flatMap(m -> annotations(m).stream()).anyMatch(a -> a.desc.startsWith(MIXINEXTRAS_INJECT));
	}

	/** The injectors that hooked nothing, of a mixin and target finished; null if they are not. */
	static List<String> dead(String mixin, String key) {
		ClassNode[] later = LATER.remove(key);
		if (later != null) {
			DONE.put(key, deadInjectors(later[0], later[1], mixin));
		}
		return DONE.get(key);
	}

	static String key(String mixin, String target) {
		return mixin.replace('/', '.') + "|" + target.replace('/', '.');
	}

	// ---- what an applied mixin hooked (pure: tools and tests call it on ClassNodes of their own) ----

	private static final String MIXIN_INJECT = "Lorg/spongepowered/asm/mixin/injection/";
	private static final Set<String> MIXIN_INJECTORS = Set.of("Inject;", "Redirect;", "ModifyArg;", "ModifyArgs;", "ModifyVariable;", "ModifyConstant;");
	private static final String MIXINEXTRAS_INJECT = "Lcom/llamalad7/mixinextras/injector/";
	private static final String MERGED = "Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;";

	/** Whether method `m` of a mixin is an injector's handler (Mixin's own injectors, and MixinExtras'). */
	static boolean isInjector(MethodNode m) {
		for (AnnotationNode a : annotations(m)) {
			if (a.desc.startsWith(MIXIN_INJECT) && MIXIN_INJECTORS.contains(a.desc.substring(MIXIN_INJECT.length()))) {
				return true;
			}
			if (a.desc.startsWith(MIXINEXTRAS_INJECT)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * The injectors of `mixin` that hooked nothing in `target` as it stands after the mixin applied: each handler is merged into the
	 * target (renamed by Mixin: `handler$zza000$orbitallaser$NAME`, `NAME$...` and so on, the original name one of its `$` parts,
	 * its descriptor unchanged, marked `@MixinMerged(mixin = MIXIN)`), and Mixin calls it from every place its injection point
	 * matched. A handler nothing calls matched nothing ("require = 0" let that pass); a handler not merged at all did not apply.
	 * Names as `handlerName()`.
	 */
	public static List<String> deadInjectors(ClassNode mixin, ClassNode target, String mixinClassName) {
		String mixinDotted = mixinClassName.replace('/', '.');
		List<String> dead = new ArrayList<>();
		int injectors = 0;
		for (MethodNode h : mixin.methods) {
			if (!isInjector(h)) {
				continue;
			}
			injectors++;
			List<MethodNode> merged = new ArrayList<>();
			for (MethodNode m : target.methods) {
				if (m.desc.equals(h.desc) && mergedName(m.name, h.name) && mergedFrom(m, mixinDotted)) {
					merged.add(m);
				}
			}
			if (merged.isEmpty() || !calledFrom(target, merged)) {
				dead.add(h.name + "()");
			}
		}
		if (dead.size() < injectors && ONE_IS_ENOUGH.contains(mixinDotted.substring(mixinDotted.lastIndexOf('.') + 1))) {
			return List.of();
		}
		return dead;
	}

	/** Whether `merged` is handler `name` as Mixin renames it: itself, or with `$`-joined parts before or after (the name may hold `$` too). */
	static boolean mergedName(String merged, String name) {
		return merged.equals(name) || merged.endsWith("$" + name) || merged.startsWith(name + "$") || merged.contains("$" + name + "$");
	}

	/** Whether merged method `m` came from `mixin` (its @MixinMerged; a method without one is taken as it, by name and descriptor). */
	private static boolean mergedFrom(MethodNode m, String mixin) {
		for (AnnotationNode a : annotations(m)) {
			if (a.desc.equals(MERGED) && a.values != null) {
				for (int i = 0; i + 1 < a.values.size(); i += 2) {
					if ("mixin".equals(a.values.get(i))) {
						return mixin.equals(a.values.get(i + 1));
					}
				}
			}
		}
		return true;
	}

	/** Whether anything in `target` other than the handlers themselves calls one of them (a call, or a method handle to it). */
	private static boolean calledFrom(ClassNode target, List<MethodNode> handlers) {
		for (MethodNode m : target.methods) {
			if (handlers.contains(m) || m.instructions == null) {
				continue;
			}
			for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
				if (insn instanceof MethodInsnNode call && call.owner.equals(target.name)) {
					for (MethodNode h : handlers) {
						if (call.name.equals(h.name) && call.desc.equals(h.desc)) {
							return true;
						}
					}
				} else if (insn instanceof InvokeDynamicInsnNode indy) {
					List<Object> args = new ArrayList<>(Arrays.asList(indy.bsmArgs));
					args.add(indy.bsm);
					for (Object o : args) {
						if (o instanceof Handle hd && hd.getOwner().equals(target.name)) {
							for (MethodNode h : handlers) {
								if (hd.getName().equals(h.name) && hd.getDesc().equals(h.desc)) {
									return true;
								}
							}
						}
					}
				}
			}
		}
		return false;
	}

	private static List<AnnotationNode> annotations(MethodNode m) {
		List<AnnotationNode> all = new ArrayList<>();
		if (m.visibleAnnotations != null) {
			all.addAll(m.visibleAnnotations);
		}
		if (m.invisibleAnnotations != null) {
			all.addAll(m.invisibleAnnotations);
		}
		return all;
	}

	// ---- the report (run once the game is up) ----

	/** A feature of the mod one of its mixins carries, left off or in part. `why` names the mixin and what went wrong. */
	public record Loss(String feature, String mixin, String why) {}

	/** What a config's audit found: the features lost, the mixins that took whole, those whose target has not loaded yet. */
	public record Result(List<Loss> lost, int whole, List<String> notYet) {}

	/**
	 * The features each mixin carries, by the mixin's name in its config. A mixin not listed is named by itself. Kept with the
	 * configs: a mixin added there without a line here still reports, under its own name.
	 */
	static final Map<String, String> FEATURES = features();

	private static Map<String, String> features() {
		Map<String, String> f = new LinkedHashMap<>();
		String warp = "the world warp (Fold, World Eater, Earthquake) on the game's terrain";
		for (String m : List.of("warp.ShaderConfigsMixin", "warp.ChunkSectionsToRenderMixin", "warp.ChunkSectionsDrawMixin", "warp.OcclusionGraphMixin",
				"warp.OctreeBranchMixin", "warp.OctreeLeafMixin", "warp.TextureAtlasAccessor")) {
			f.put(m, warp);
		}
		f.put("warp.CameraMixin", "the Earthquake's walk and the cave culling under the world warp");
		f.put("warp.SectionHoldMixin", "the terrain hold on the game's terrain");
		f.put("warp.SectionRenderDispatcherAccessor", "the terrain hold on the game's terrain");
		String sodiumWarp = "the world warp on Sodium's terrain";
		for (String m : List.of("warp.SodiumDefaultChunkRendererMixin", "warp.SodiumViewportMixin", "warp.SodiumWorldRendererMixin")) {
			f.put(m, sodiumWarp);
		}
		f.put("warp.SodiumRenderSectionManagerMixin", "the terrain hold on Sodium's terrain");
		String dhBlaze = "the world warp on Distant Horizons' far land under its Blaze renderer (without Iris)";
		for (String m : List.of("warp.DhBlazePassMixin", "warp.DhBlazeUniformMixin", "warp.DhBlazeShaderMixin")) {
			f.put(m, dhBlaze);
		}
		for (String m : List.of("warp.IrisTransformPatcherMixin", "warp.IrisShaderMapMixin", "warp.IrisWorldTargetsMixin")) {
			f.put(m, "the world warp under an Iris shader pack");
		}
		f.put("warp.DhFadeMixin", "Distant Horizons' fade of the game's picture into its far land left out while an Orrery or the Naughty List is up");
		f.put("warp.DhCloudShaderMixin", "Distant Horizons' clouds thinned while a laser strikes");
		f.put("warp.DhCloudGroupMixin", "Distant Horizons' clouds thinned while a laser strikes");
		f.put("SkyMoonMixin", "the game's own moon hidden while the Naughty List's is up");
		String orEntities = "the Orrery's entities and block entities carried with their islands";
		for (String m : List.of("warp.OrEntityDispatcherMixin", "warp.OrBlockEntityDispatcherMixin", "warp.OrEntityStateMixin", "warp.OrBlockEntityStateMixin",
				"warp.OrRendererInvoker", "warp.OrNameTagMixin")) {
			f.put(m, orEntities);
		}
		f.put("GameRendererMixin", "the camera shake, the strike passes under an Iris shader pack, and the level's projection they are drawn with");
		f.put("LevelLoadTrackerMixin", "the chosen laser loaded behind a world's loading screen");
		String warmup = "the strike passes built off the render thread (ShaderWarmup)";
		for (String m : List.of("GlPipelineRecompilerMixin", "GlProgramInvoker", "RenderSystemAccessor", "PipelineCacheAccessor")) {
			f.put(m, warmup);
		}
		f.put("GlTextureInvoker", "Distant Horizons' far terrain in the strike passes' depth (DhDepth)");
		f.put("GlTextureViewInvoker", "Distant Horizons' far terrain in the strike passes' depth (DhDepth)");
		f.put("GlReadBufferMixin", "the picture read back after Distant Horizons reads its depth (the world black under a strike without it)");
		f.put("DebrisSolidMixin", "the instanced debris");
		f.put("OrRenderSolidMixin", "the Orrery's boxes and rubble");
		f.put("GlReadBufferMixin", "the picture kept from going black under a strike beside Distant Horizons 3.4");
		f.put("FarFogMixin", "the far land's fog (without Distant Horizons or Voxy by default)");
		f.put("FarFoldEarlyMixin", "the Fold's seam blended into its grid over the far land (without Distant Horizons)");
		String item = "the Orbital Override's look and motion in the hand";
		for (String m : List.of("ItemTintSourcesAccessor", "OverrideHandMixin", "ItemModelsAccessor", "ItemStackRenderStateAccessor", "OverrideUseDipMixin")) {
			f.put(m, item);
		}
		f.put("OverrideArmMixin", "the Orbital Override's arm pose as others see it");
		f.put("OverrideBeamMixin", "the Orbital Override's bolt into the sky");
		f.put("OverrideCullMixin", "the Orbital Override's bolt into the sky");
		f.put("PlayerTravelMixin", "the carries (the Tsunami's, the Earthquake's walk)");
		for (String m : List.of("SoundManagerAccessor", "SoundEngineAccessor", "ChannelAccessor")) {
			f.put(m, "the Plasma's sounds kept in step with its picture");
		}
		f.put("EntityCollideMixin", "quick entity collisions among a strike's falling blocks");
		f.put("StopPayloadMixin", "STOP STRIKE taken at once");
		f.put("TicketStorageAccess", "old builds' leftover force-loads cleared from a world");
		f.put("LightCheckMixin", "a strike's light checks sent to the light engine a chunk at a time");
		f.put("FloorKeptMixin", "the world's bedrock floor kept under a strike's commands");
		f.put("LightStorageGuardMixin", "the light thread kept from stopping on light handed to a section it keeps none for");
		f.put("PlayerLoadingWidthMixin", "a player's land kept loading through a strike (the game's throttle on it widened)");
		return f;
	}

	/** The mods a mixin's target belongs to, by the target's package; a target of a mod that is not loaded is not looked for. */
	static String ownerMod(String target) {
		if (target.startsWith("net.caffeinemc.")) {
			return "sodium";
		}
		if (target.startsWith("net.irisshaders.")) {
			return "iris";
		}
		if (target.startsWith("com.seibel.distanthorizons.")) {
			return "distanthorizons";
		}
		return "minecraft";
	}

	/** Every mixin a config lists (`mixins`, and `client` when `client`), with its package. */
	static List<String> listed(String json, boolean client) {
		List<String> out = new ArrayList<>();
		Matcher pkg = Pattern.compile("\"package\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
		String p = pkg.find() ? pkg.group(1) + "." : "";
		for (String list : client ? List.of("mixins", "client") : List.of("mixins", "server")) {
			Matcher m = Pattern.compile("\"" + list + "\"\\s*:\\s*\\[(.*?)\\]", Pattern.DOTALL).matcher(json);
			if (m.find()) {
				Matcher name = Pattern.compile("\"([^\"]+)\"").matcher(m.group(1));
				while (name.find()) {
					out.add(p + name.group(1));
				}
			}
		}
		return out;
	}

	/** The classes a mixin's @Mixin names (value and targets), dotted, from its bytecode; empty if it can't be read. */
	static List<String> targets(byte[] mixinClass) {
		ClassNode n = new ClassNode();
		new ClassReader(mixinClass).accept(n, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
		List<String> out = new ArrayList<>();
		List<AnnotationNode> all = new ArrayList<>();
		if (n.visibleAnnotations != null) {
			all.addAll(n.visibleAnnotations);
		}
		if (n.invisibleAnnotations != null) {
			all.addAll(n.invisibleAnnotations);
		}
		for (AnnotationNode a : all) {
			if (!a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;") || a.values == null) {
				continue;
			}
			for (int i = 0; i + 1 < a.values.size(); i += 2) {
				Object v = a.values.get(i + 1);
				if (v instanceof List<?> l) {
					for (Object o : l) {
						if (o instanceof Type t) {
							out.add(t.getClassName());
						} else if (o instanceof String s) {
							out.add(s.replace('/', '.'));
						}
					}
				}
			}
		}
		return out;
	}

	/**
	 * The audit of one config (a resource on `loader`), once the game is up. `modLoaded` says whether a mod id is loaded (a target
	 * of Sodium's is looked for only with Sodium there). Only mixins this plugin saw configured are judged: with the config's
	 * `plugin` line missing, nothing was watched, and the result says so (`notYet` holds every mixin).
	 */
	public static Result audit(String config, boolean client, ClassLoader loader, Predicate<String> modLoaded) {
		List<Loss> lost = new ArrayList<>();
		List<String> notYet = new ArrayList<>();
		int whole = 0;
		String json = read(loader, config);
		if (json == null) {
			return new Result(List.of(), 0, List.of(config + " not found"));
		}
		for (String mixin : listed(json, client)) {
			String shortName = mixin.substring(mixin.indexOf(".mixin.") + ".mixin.".length());
			String feature = FEATURES.getOrDefault(shortName, shortName);
			if (STOOD_DOWN.containsKey(shortName.substring(shortName.lastIndexOf('.') + 1))) {
				whole++; // (gave way to another mod on purpose: see STAND_DOWN)
				continue;
			}
			byte[] bytes = bytes(loader, mixin.replace('.', '/') + ".class");
			if (bytes == null) {
				lost.add(new Loss(feature, shortName, "the mixin's class is not in the jar"));
				continue;
			}
			List<String> targets;
			try {
				targets = targets(bytes);
			} catch (RuntimeException e) {
				notYet.add(shortName + " (unreadable: " + e + ")");
				continue;
			}
			boolean ok = true, pending = false;
			for (String t : targets) {
				String owner = ownerMod(t);
				if (!owner.equals("minecraft") && !modLoaded.test(owner)) {
					continue; // (Sodium's, with no Sodium: not wanted)
				}
				String k = mixin + "|" + t;
				List<String> dead = dead(mixin, k);
				if (dead != null) {
					if (!dead.isEmpty()) {
						ok = false;
						lost.add(new Loss(feature, shortName, String.join(", ", dead) + " hooked nothing in " + simple(t)));
					}
				} else if (STARTED.contains(k)) {
					ok = false;
					lost.add(new Loss(feature, shortName, "did not apply to " + simple(t) + " (Mixin's error is in the log above)"));
				} else if (SOME_VERSIONS.contains(shortName) && loader.getResource(t.replace('.', '/') + ".class") == null) {
					continue; // (not wanted by this version of that mod)
				} else if (canLook(loader) && loader.getResource(t.replace('.', '/') + ".class") == null) {
					ok = false;
					lost.add(new Loss(feature, shortName, simple(t) + " is not in this " + (owner.equals("minecraft") ? "game" : owner) + " build"));
				} else {
					pending = true;
				}
			}
			if (!ok) {
				continue;
			}
			if (pending) {
				notYet.add(shortName);
			} else {
				whole++;
			}
		}
		return new Result(lost, whole, notYet);
	}

	/**
	 * Whether the game's classes can be looked up as resources here (a class the game always has is found): only then is a target
	 * not found taken as gone from the game. Where they can't be (a loader that hides them), such a mixin counts as not loaded yet.
	 */
	private static boolean canLook(ClassLoader loader) {
		return loader.getResource("net/minecraft/server/MinecraftServer.class") != null;
	}

	/** Whether this plugin was loaded by Mixin at all (each config's `plugin` line). */
	public static boolean watching() {
		return !PACKAGES.isEmpty();
	}

	private static String simple(String cls) {
		return cls.substring(cls.lastIndexOf('.') + 1);
	}

	private static String read(ClassLoader loader, String name) {
		byte[] b = bytes(loader, name);
		return b == null ? null : new String(b, StandardCharsets.UTF_8);
	}

	private static byte[] bytes(ClassLoader loader, String name) {
		try (InputStream in = loader.getResourceAsStream(name)) {
			return in == null ? null : in.readAllBytes();
		} catch (IOException e) {
			return null;
		}
	}

	/** One WARN naming each feature lost (by feature: its mixins and what went wrong), or null with none lost. */
	public static String warning(List<Loss> lost) {
		if (lost.isEmpty()) {
			return null;
		}
		Map<String, List<String>> byFeature = new LinkedHashMap<>();
		for (Loss l : lost) {
			byFeature.computeIfAbsent(l.feature(), k -> new ArrayList<>()).add(l.mixin() + ": " + l.why());
		}
		StringBuilder sb = new StringBuilder("orbital: ").append(byFeature.size()).append(byFeature.size() == 1 ? " feature is" : " features are")
				.append(" off or in part, their hooks did not take in this game (a newer game, Sodium or Iris than this build knows?): ");
		boolean first = true;
		for (Map.Entry<String, List<String>> e : byFeature.entrySet()) {
			sb.append(first ? "" : "; ").append(e.getKey()).append(" [").append(String.join("; ", e.getValue())).append(']');
			first = false;
		}
		return sb.toString();
	}

	private static volatile boolean serverSaid;

	/**
	 * A server's report (the server's config only) at its first tick: a dedicated server's, or the game tests'. A single player
	 * world's integrated server leaves it to client/MixinReport, which reports both configs when the world is joined. Call once
	 * from OrbitalMod.init. (Runs once the game is up.)
	 */
	public static void registerServer() {
		dev.orbital.platform.Events.SERVER_TICK_END.register(server -> {
			if (serverSaid || server.isSingleplayer()) {
				return;
			}
			serverSaid = true;
			report(false, dev.orbital.platform.Services.PLATFORM::isModLoaded);
		});
	}

	/** Audits the configs and logs the result: one WARN if anything is lost, else one detail line. (Runs once the game is up.) */
	public static Result report(boolean client, Predicate<String> modLoaded) {
		ClassLoader loader = MixinAudit.class.getClassLoader();
		List<Loss> lost = new ArrayList<>();
		List<String> notYet = new ArrayList<>();
		int whole = 0;
		for (String config : client ? CONFIGS : List.of(CONFIGS.get(0))) {
			Result r = audit(config, client, loader, modLoaded);
			lost.addAll(r.lost());
			notYet.addAll(r.notYet());
			whole += r.whole();
		}
		if (!watching()) {
			Log.detail(LOG, "orbital: mixin audit off (no config names dev.orbital.MixinAudit as its plugin)");
			return new Result(lost, whole, notYet);
		}
		String w = warning(lost);
		if (w != null) {
			LOG.warn(w);
		}
		Log.detail(LOG, "orbital: mixins: {} took whole, {} lost, {} whose targets have not loaded yet {}, gave way {}", whole, lost.size(), notYet.size(), notYet,
				STOOD_DOWN);
		return new Result(lost, whole, notYet);
	}
}
