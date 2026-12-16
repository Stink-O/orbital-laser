package dev.orbital.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.OrbitalMod;
import java.io.IOException;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * ShaderWarmup's INLINE_ALL names reach the pipelines they are meant for. On 2026-12-03 the mod id's rename (orbital to orbitallaser)
 * left ShaderWarmup cutting pipeline names at 17 characters: no pass matched INLINE_ALL, the World Eater's half stage, the Convergence
 * and the Downfall were outlined by NVIDIA's compiler again, and the World Eater drew 13x slower, with no test failing
 * (docs/round-2026-12-03-bare/bare.md, item 2). This asks ShaderWarmup's own `inlining` of the names StrikeShader gives its pipelines.
 */
class InlineAllTest {
	/** A pass's pipeline's name as StrikePasses.build gives it: `orbitallaser:pipeline/NAME_post`. */
	static String pipeline(String shader) {
		return OrbitalMod.id("pipeline/" + shader + "_post").toString();
	}

	static String inlining(String pipelineName) {
		return (String) Reflect.call(ShaderWarmup.class, "inlining", new Class<?>[] {String.class}, pipelineName);
	}

	@Test
	void everyInlineAllNameIsAProgramAndIsInlined() throws IOException {
		assertNull(System.getProperty("orbital.warmup.inlineall"), "run without -Dorbital.warmup.inlineall: this checks the default");
		@SuppressWarnings("unchecked")
		Set<String> inlineAll = (Set<String>) Reflect.field(ShaderWarmup.class, "INLINE_ALL");
		Set<String> files = PassListsTest.files();
		assertTrue(!inlineAll.isEmpty());
		for (String n : inlineAll) {
			assertTrue(files.contains(n), "INLINE_ALL names " + n + ", which is no program in the jar");
			assertEquals("all", inlining(pipeline(n)), "INLINE_ALL names " + n + " but its pipeline " + pipeline(n) + " is not compiled inlined");
		}
	}

	@Test
	void onlyThoseAreInlined() throws IOException {
		@SuppressWarnings("unchecked")
		Set<String> inlineAll = (Set<String>) Reflect.field(ShaderWarmup.class, "INLINE_ALL");
		Set<String> inlined = new TreeSet<>();
		for (String f : PassListsTest.files()) {
			String how = inlining(pipeline(f));
			if ("all".equals(how)) {
				inlined.add(f);
			}
			// (NO_INLINE is "none" by default: nothing is built with inlining off)
			assertTrue(how == null || how.equals("all"), f + " is built with inlining " + how);
		}
		assertEquals(new TreeSet<>(inlineAll), inlined, "the programs compiled inlined against INLINE_ALL");
		// (and not the game's own pipelines, nor the warp's)
		assertNull(inlining("minecraft:pipeline/solid"));
		assertNull(inlining(OrbitalMod.id("pipeline/warp_fold/solid").toString()));
	}

	@Test
	void passPrefixIsTheModsOwn() {
		String prefix = (String) Reflect.field(ShaderWarmup.class, "PASS_PREFIX");
		assertTrue(pipeline("downfall").startsWith(prefix), "ShaderWarmup.PASS_PREFIX " + prefix + " is not how StrikeShader names a pass's pipeline: " + pipeline("downfall"));
		assertEquals(OrbitalMod.MOD_ID + ":pipeline/", prefix);
	}

	@Test
	void theNvPragmaListReachesEveryStageOfAPass() {
		// (until 2026-12-04 -Dorbital.warmup.nvpragmaPasses=worldeater missed worldeater_halfin: its own list cut `_half` and `_join` only)
		Set<String> list = Set.of("worldeater");
		String glsl = "#version 330\nvoid main() {}\n";
		for (String stage : new String[] {"worldeater", "worldeater_half", "worldeater_halfin", "worldeater_join"}) {
			String out = ShaderWarmup.withPragma(pipeline(stage), glsl, "unroll none", list);
			assertEquals("#version 330\n#pragma optionNV(unroll none)\nvoid main() {}\n", out, stage + " is not given the pragma");
			assertTrue(ShaderWarmup.names(list, stage), stage + " is not named by the list `worldeater`");
		}
		assertEquals(glsl, ShaderWarmup.withPragma(pipeline("nuke_half"), glsl, "unroll none", list), "nuke_half is given worldeater's pragma");
		assertEquals(glsl, ShaderWarmup.withPragma(pipeline("worldeater_half"), glsl, "", list), "no pragma asked, but one was put in");
		assertEquals(glsl, ShaderWarmup.withPragma("minecraft:pipeline/solid", glsl, "unroll none", Set.of("all")), "the game's own pipeline given the pragma");
	}
}
