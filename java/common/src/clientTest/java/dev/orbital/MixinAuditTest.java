package dev.orbital;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * MixinAudit's reading of an applied mixin: a real mixin of the mod's (its bytecode as built) against a real target of the game's,
 * merged as Mixin merges it (the handler copied in under Mixin's unique name, `@MixinMerged`), with and without the call Mixin puts
 * where the injection point matched.
 */
class MixinAuditTest {
	static ClassNode node(String internalName) throws Exception {
		try (InputStream in = MixinAuditTest.class.getClassLoader().getResourceAsStream(internalName + ".class")) {
			assertNotNull(in, internalName);
			ClassNode n = new ClassNode();
			new ClassReader(in.readAllBytes()).accept(n, ClassReader.SKIP_FRAMES);
			return n;
		}
	}

	/** `target` with each of `mixin`'s injector handlers merged in as Mixin names them; a call to each from a new method if `called`. */
	static ClassNode merge(ClassNode mixin, ClassNode target, String mixinClass, boolean called) {
		List<MethodNode> add = new ArrayList<>();
		int i = 0;
		for (MethodNode h : mixin.methods) {
			if (!MixinAudit.isInjector(h)) {
				continue;
			}
			String prefix = h.visibleAnnotations != null && h.visibleAnnotations.stream().anyMatch(a -> a.desc.endsWith("Redirect;")) ? "redirect" : "handler";
			MethodNode m = new MethodNode(h.access, prefix + "$zza00" + (i++) + "$orbitallaser$" + h.name, h.desc, null, null);
			m.instructions.add(new InsnNode(Opcodes.RETURN));
			AnnotationNode merged = new AnnotationNode("Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;");
			merged.values = new ArrayList<>(List.of("mixin", mixinClass.replace('/', '.'), "priority", 1000));
			m.visibleAnnotations = new ArrayList<>(List.of(merged));
			add.add(m);
		}
		target.methods.addAll(add);
		if (called) {
			MethodNode caller = new MethodNode(Opcodes.ACC_PUBLIC, "orbitalTestCaller", "()V", null, null);
			for (MethodNode m : add) {
				boolean isStatic = (m.access & Opcodes.ACC_STATIC) != 0;
				if (!isStatic) {
					caller.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
				}
				caller.instructions.add(new MethodInsnNode(isStatic ? Opcodes.INVOKESTATIC : Opcodes.INVOKEVIRTUAL, target.name, m.name, m.desc, false));
			}
			caller.instructions.add(new InsnNode(Opcodes.RETURN));
			target.methods.add(caller);
		}
		return target;
	}

	@Test
	void anInjectorMixinCallsIsAlive() throws Exception {
		String mixin = "dev/orbital/client/mixin/GameRendererMixin";
		ClassNode t = merge(node(mixin), node("net/minecraft/client/renderer/GameRenderer"), mixin, true);
		assertEquals(List.of(), MixinAudit.deadInjectors(node(mixin), t, mixin));
	}

	@Test
	void anInjectorNothingCallsHookedNothing() throws Exception {
		String mixin = "dev/orbital/client/mixin/GameRendererMixin";
		ClassNode t = merge(node(mixin), node("net/minecraft/client/renderer/GameRenderer"), mixin, false);
		List<String> dead = MixinAudit.deadInjectors(node(mixin), t, mixin);
		long injectors = node(mixin).methods.stream().filter(MixinAudit::isInjector).count();
		assertTrue(injectors >= 4, "GameRendererMixin's injectors: " + injectors);
		assertEquals(injectors, dead.size(), "every handler with no call is reported: " + dead);
	}

	@Test
	void aHandlerNotMergedDidNotApply() throws Exception {
		String mixin = "dev/orbital/mixin/EntityCollideMixin";
		List<String> dead = MixinAudit.deadInjectors(node(mixin), node("net/minecraft/world/entity/Entity"), mixin);
		assertEquals(1, dead.size(), "EntityCollideMixin's one @Redirect, never merged: " + dead);
	}

	@Test
	void anotherMixinsHandlerOfTheSameNameIsNotOurs() throws Exception {
		String mixin = "dev/orbital/mixin/EntityCollideMixin";
		ClassNode t = merge(node(mixin), node("net/minecraft/world/entity/Entity"), "some/other/ModMixin", true);
		assertEquals(1, MixinAudit.deadInjectors(node(mixin), t, mixin).size(), "a handler @MixinMerged from another mixin does not count");
	}

	@Test
	void accessorsHaveNoInjectors() throws Exception {
		String mixin = "dev/orbital/client/mixin/RenderSystemAccessor";
		assertEquals(List.of(), MixinAudit.deadInjectors(node(mixin), node("com/mojang/blaze3d/systems/RenderSystem"), mixin));
	}

	@Test
	void theWarningNamesEachFeatureOnce() {
		assertNull(MixinAudit.warning(List.of()));
		String w = MixinAudit.warning(List.of(new MixinAudit.Loss("the world warp on Sodium's terrain", "warp.SodiumViewportMixin", "isBoxVisible() hooked nothing in Viewport"),
				new MixinAudit.Loss("the world warp on Sodium's terrain", "warp.SodiumWorldRendererMixin", "did not apply to SodiumWorldRenderer"),
				new MixinAudit.Loss("the instanced debris", "DebrisSolidMixin", "executeSolid() hooked nothing in LevelRenderer")));
		assertTrue(w.startsWith("orbital: 2 features are off"), w);
		assertEquals(w.indexOf("the world warp on Sodium's terrain"), w.lastIndexOf("the world warp on Sodium's terrain"), w);
		assertTrue(w.contains("isBoxVisible()") && w.contains("SodiumWorldRenderer") && w.contains("executeSolid()"), w);
	}

	@Test
	void theConfigsAreReadWhole() throws Exception {
		String json = MixinTargetsTest.text("orbitallaser.client.mixins.json");
		List<String> all = MixinAudit.listed(json, true);
		assertTrue(all.contains("dev.orbital.client.mixin.GameRendererMixin") && all.contains("dev.orbital.client.mixin.warp.SodiumViewportMixin"), all.toString());
		assertEquals(List.of(), MixinAudit.listed(json, false), "the client config's mixins are client only");
		assertTrue(MixinAudit.listed(MixinTargetsTest.text("orbitallaser.mixins.json"), false).contains("dev.orbital.mixin.LightCheckMixin"));
	}

	@Test
	void auditWithNothingWatchedJudgesNothing() {
		// (no Mixin in this JVM: nothing was applied, so every mixin whose target exists is "not loaded yet", none lost)
		MixinAudit.Result r = MixinAudit.audit("orbitallaser.client.mixins.json", true, MixinAuditTest.class.getClassLoader(), id -> id.equals("sodium"));
		assertEquals(List.of(), r.lost(), "lost with nothing applied: " + r.lost());
		assertTrue(r.notYet().size() >= 30, r.notYet().toString());
	}

	/** MixinExtras puts its calls in after the plugins are told the target is finished: judged when asked, not then. */
	@Test
	void mixinExtrasHooksAreJudgedLater() throws Exception {
		String name = "dev/orbital/mixin/PlayerLoadingWidthMixin";
		ClassNode mixin = node(name);
		for (boolean takes : new boolean[] {true, false}) {
			ClassNode target = node("net/minecraft/server/level/ThrottlingChunkTaskDispatcher");
			target.name += takes ? "A" : "B"; // (a key of its own)
			merge(mixin, target, name, false);
			var info = (org.spongepowered.asm.mixin.extensibility.IMixinInfo) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] {org.spongepowered.asm.mixin.extensibility.IMixinInfo.class}, (p, m, a) -> m.getName().equals("getClassNode") ? mixin : null);
			new MixinAudit().postApply(target.name, target, name, info);
			if (takes) {
				MethodNode h = target.methods.getLast();
				MethodNode caller = new MethodNode(Opcodes.ACC_PUBLIC, "orbitalTestCaller", "()V", null, null);
				caller.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, target.name, h.name, h.desc, false));
				target.methods.add(caller);
			}
			assertEquals(takes ? List.of() : List.of("orbital$width()"), MixinAudit.dead(name, MixinAudit.key(name, target.name)));
		}
	}
}
