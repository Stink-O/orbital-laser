package dev.orbital;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Every hook of the mod's mixins finds what it hooks in the game and the Sodium this build is compiled against (gradle.properties'
 * minecraft_version, sodium_version): each injector's target method and, for an INVOKE or FIELD point, the call or field in it; each
 * @Accessor's field, @Invoker's method or constructor, @Shadow's member, @Overwrite's method. The configs are `required: false` with
 * `defaultRequire: 0`, so the game itself never fails on these: a bump of either version that renames one drops a feature in silence
 * (MixinAudit says so in the game; this says so at the build). Approximate where Mixin is subtle (ordinals, slices, shifts): it checks
 * that the point exists, not which of several it picks.
 */
class MixinTargetsTest {
	static final ClassLoader CL = MixinTargetsTest.class.getClassLoader();

	static ClassNode node(String internalName) {
		try (InputStream in = CL.getResourceAsStream(internalName + ".class")) {
			if (in == null) {
				return null;
			}
			ClassNode n = new ClassNode();
			new ClassReader(in.readAllBytes()).accept(n, ClassReader.SKIP_FRAMES);
			return n;
		} catch (IOException e) {
			throw new AssertionError(e);
		}
	}

	static String text(String resource) throws IOException {
		try (InputStream in = CL.getResourceAsStream(resource)) {
			assertNotNull(in, resource + " is not on the test's class path");
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	/** Every mixin of the mod's two configs, by its class's internal name. */
	static List<String> mixins() throws IOException {
		List<String> out = new ArrayList<>();
		for (String c : MixinAudit.CONFIGS) {
			for (String m : MixinAudit.listed(text(c), true)) {
				out.add(m.replace('.', '/'));
			}
		}
		return out;
	}

	@Test
	void everyMixinHasAFeatureNameAndATarget() throws IOException {
		List<String> bad = new ArrayList<>();
		for (String m : mixins()) {
			String shortName = m.substring(m.indexOf("/mixin/") + "/mixin/".length()).replace('/', '.');
			if (!MixinAudit.FEATURES.containsKey(shortName)) {
				bad.add(shortName + ": no feature name in MixinAudit.FEATURES (the in-game warning would name the mixin alone)");
			}
			ClassNode n = node(m);
			if (n == null) {
				bad.add(shortName + ": listed in its config but not built");
				continue;
			}
			try (InputStream in = CL.getResourceAsStream(m + ".class")) {
				if (MixinAudit.targets(in.readAllBytes()).isEmpty()) {
					bad.add(shortName + ": its @Mixin names no target");
				}
			}
		}
		assertTrue(bad.isEmpty(), String.join("\n", bad));
	}

	@Test
	void everyHookFindsItsTarget() throws IOException {
		List<String> bad = new ArrayList<>();
		int checked = 0;
		for (String m : mixins()) {
			ClassNode mixin = node(m);
			String shortName = m.substring(m.lastIndexOf('/') + 1);
			byte[] bytes;
			try (InputStream in = CL.getResourceAsStream(m + ".class")) {
				bytes = in.readAllBytes();
			}
			for (String t : MixinAudit.targets(bytes)) {
				String internal = t.replace('.', '/');
				ClassNode target = node(internal);
				if (target == null && MixinAudit.ownerMod(t).equals("iris")) {
					continue; // (Iris is not on the class path: MixinAudit looks in the game)
				}
				if (target == null) {
					bad.add(shortName + ": target " + t + " is not in this game or Sodium build");
					continue;
				}
				List<String> missed = new ArrayList<>();
				int hooks = 0;
				for (MethodNode h : mixin.methods) {
					for (AnnotationNode a : annotations(h.visibleAnnotations, h.invisibleAnnotations)) {
						String why = check(a, h, target);
						hooks += MixinAudit.isInjector(withOnly(h, a)) ? 1 : 0;
						if (why != null) {
							missed.add(shortName + "." + h.name + " -> " + simple(t) + ": " + why);
						}
						checked++;
					}
				}
				// (a mixin with a hook for each of two builds of another mod needs one of them)
				if (!MixinAudit.ONE_IS_ENOUGH.contains(shortName) || missed.size() >= hooks) {
					bad.addAll(missed);
				}
				for (FieldNode f : mixin.fields) {
					for (AnnotationNode a : annotations(f.visibleAnnotations, f.invisibleAnnotations)) {
						if (a.desc.equals("Lorg/spongepowered/asm/mixin/Shadow;") && !hasField(target, unshadow(f.name, a), f.desc)) {
							bad.add(shortName + "." + f.name + " -> " + simple(t) + ": @Shadow field " + unshadow(f.name, a) + " " + f.desc + " is not there");
						}
					}
				}
			}
		}
		assertTrue(checked > 50, "only " + checked + " annotations looked at: is the class path right?");
		assertTrue(bad.isEmpty(), "hooks that would hook nothing in this game or Sodium build:\n" + String.join("\n", bad));
	}

	/** Null if annotation `a` on handler `h` finds its target in `target`, else why not. Annotations that hook nothing: null. */
	static String check(AnnotationNode a, MethodNode h, ClassNode target) {
		String d = a.desc;
		if (d.equals("Lorg/spongepowered/asm/mixin/gen/Accessor;")) {
			String name = (String) value(a, "value");
			if (name == null) {
				return null; // (named by the method: none of the mod's are)
			}
			return hasField(target, name, null) ? null : "@Accessor field " + name + " is not there";
		}
		if (d.equals("Lorg/spongepowered/asm/mixin/gen/Invoker;")) {
			String name = (String) value(a, "value");
			if (name == null) {
				return null;
			}
			if (name.equals("<init>")) {
				String want = Type.getMethodDescriptor(Type.VOID_TYPE, Type.getArgumentTypes(h.desc));
				return find(target, "<init>", want).isEmpty() ? "@Invoker constructor " + want + " is not there" : null;
			}
			return find(target, name, null).isEmpty() ? "@Invoker method " + name + " is not there" : null;
		}
		if (d.equals("Lorg/spongepowered/asm/mixin/Overwrite;")) {
			return find(target, h.name, h.desc).isEmpty() ? "@Overwrite of " + h.name + h.desc + " finds no such method" : null;
		}
		if (d.equals("Lorg/spongepowered/asm/mixin/Shadow;")) {
			String name = unshadow(h.name, a);
			return hasMethodInHierarchy(target, name, h.desc) ? null : "@Shadow method " + name + h.desc + " is not there";
		}
		if (!MixinAudit.isInjector(withOnly(h, a))) {
			return null;
		}
		List<String> selectors = strings(value(a, "method"));
		if (selectors.isEmpty()) {
			return "no method named";
		}
		List<MethodNode> methods = new ArrayList<>();
		for (String s : selectors) {
			String sel = s.contains(";") && s.startsWith("L") && s.indexOf(';') < (s.indexOf('(') < 0 ? s.length() : s.indexOf('(')) ? s.substring(s.indexOf(';') + 1) : s;
			int p = sel.indexOf('(');
			methods.addAll(find(target, p < 0 ? sel : sel.substring(0, p), p < 0 ? null : sel.substring(p)));
		}
		if (methods.isEmpty()) {
			return "method " + selectors + " is not there";
		}
		for (AnnotationNode at : ats(value(a, "at"))) {
			String point = (String) value(at, "value");
			String tgt = (String) value(at, "target");
			if (tgt == null || point == null) {
				continue;
			}
			boolean found = false;
			if (point.startsWith("INVOKE")) {
				int semi = tgt.indexOf(';'), paren = tgt.indexOf('(');
				String name = tgt.substring(semi + 1, paren), desc = tgt.substring(paren);
				found = methods.stream().anyMatch(m -> contains(m, i -> i instanceof MethodInsnNode c && c.name.equals(name) && c.desc.equals(desc)));
			} else if (point.equals("FIELD")) {
				int semi = tgt.indexOf(';'), colon = tgt.indexOf(':');
				String name = tgt.substring(semi + 1, colon), desc = tgt.substring(colon + 1);
				found = methods.stream().anyMatch(m -> contains(m, i -> i instanceof FieldInsnNode f && f.name.equals(name) && f.desc.equals(desc)));
			} else {
				found = true; // (NEW, CONSTANT and the like: the method's being there is what is checked)
			}
			if (!found) {
				return "@At(" + point + ") " + tgt + " is not in " + selectors;
			}
		}
		return null;
	}

	interface InsnTest {
		boolean test(AbstractInsnNode i);
	}

	static boolean contains(MethodNode m, InsnTest t) {
		for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
			if (t.test(i)) {
				return true;
			}
		}
		return false;
	}

	static MethodNode withOnly(MethodNode h, AnnotationNode a) {
		MethodNode copy = new MethodNode();
		copy.visibleAnnotations = List.of(a);
		return copy;
	}

	static List<MethodNode> find(ClassNode c, String name, String desc) {
		List<MethodNode> out = new ArrayList<>();
		for (MethodNode m : c.methods) {
			if ((m.name.equals(name) || name.equals("*")) && (desc == null || m.desc.equals(desc) || m.desc.startsWith(desc))) {
				out.add(m);
			}
		}
		return out;
	}

	static boolean hasField(ClassNode c, String name, String desc) {
		for (ClassNode n = c; n != null; n = n.superName == null ? null : node(n.superName)) {
			for (FieldNode f : n.fields) {
				if (f.name.equals(name) && (desc == null || f.desc.equals(desc))) {
					return true;
				}
			}
		}
		return false;
	}

	static boolean hasMethodInHierarchy(ClassNode c, String name, String desc) {
		for (ClassNode n = c; n != null; n = n.superName == null ? null : node(n.superName)) {
			if (!find(n, name, desc).isEmpty()) {
				return true;
			}
			if (n.interfaces != null) {
				for (String i : n.interfaces) {
					ClassNode in = node(i);
					if (in != null && !find(in, name, desc).isEmpty()) {
						return true;
					}
				}
			}
		}
		return false;
	}

	static String unshadow(String name, AnnotationNode shadow) {
		Object p = value(shadow, "prefix");
		String prefix = p instanceof String s ? s : "shadow$";
		return name.startsWith(prefix) ? name.substring(prefix.length()) : name;
	}

	static Object value(AnnotationNode a, String key) {
		if (a.values == null) {
			return null;
		}
		for (int i = 0; i + 1 < a.values.size(); i += 2) {
			if (key.equals(a.values.get(i))) {
				return a.values.get(i + 1);
			}
		}
		return null;
	}

	static List<String> strings(Object v) {
		List<String> out = new ArrayList<>();
		if (v instanceof String s) {
			out.add(s);
		} else if (v instanceof List<?> l) {
			for (Object o : l) {
				out.add((String) o);
			}
		}
		return out;
	}

	static List<AnnotationNode> ats(Object v) {
		List<AnnotationNode> out = new ArrayList<>();
		if (v instanceof AnnotationNode a) {
			out.add(a);
		} else if (v instanceof List<?> l) {
			for (Object o : l) {
				out.add((AnnotationNode) o);
			}
		}
		return out;
	}

	@SafeVarargs
	static List<AnnotationNode> annotations(List<AnnotationNode>... lists) {
		List<AnnotationNode> out = new ArrayList<>();
		for (List<AnnotationNode> l : lists) {
			if (l != null) {
				out.addAll(l);
			}
		}
		return out;
	}

	static String simple(String cls) {
		return cls.substring(cls.lastIndexOf('.') + 1);
	}

	/** (the configs' names the audit reads are the ones the loaders load) */
	@Test
	void auditReadsTheConfigsTheLoadersLoad() throws IOException {
		Map<String, String> loaders = Map.of("fabric", "fabric/src/main/resources/fabric.mod.json", "neoforge", "neoforge/src/main/resources/META-INF/neoforge.mods.toml");
		for (Map.Entry<String, String> e : loaders.entrySet()) {
			String text = java.nio.file.Files.readString(java.nio.file.Path.of(e.getValue()));
			for (String c : MixinAudit.CONFIGS) {
				assertTrue(text.contains("\"" + c + "\""), e.getKey() + " does not load " + c + " (MixinAudit reads it)");
			}
		}
	}
}
