package dev.fgf;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The game only warns nobody when an injection finds nothing (defaultRequire 0, so that other mods never make the client crash).
 * This test looks every target up in the Minecraft the client is built against: after an update a lost target fails the build.
 */
class MixinTargetsTest {
	private static ClassNode read(String name) throws IOException {
		try (InputStream in = MixinTargetsTest.class.getClassLoader().getResourceAsStream(name.replace('.', '/') + ".class")) {
			if (in == null) return null;
			ClassNode n = new ClassNode();
			new ClassReader(in).accept(n, ClassReader.SKIP_FRAMES);
			return n;
		}
	}

	private static Object value(AnnotationNode a, String key) {
		if (a.values != null) for (int i = 0; i < a.values.size(); i += 2) if (a.values.get(i).equals(key)) return a.values.get(i + 1);
		return null;
	}

	private static List<Object> many(Object o) {
		return o == null ? List.of() : o instanceof List<?> l ? List.copyOf(l) : List.of(o);
	}

	private static List<AnnotationNode> annotations(List<AnnotationNode> a, List<AnnotationNode> b) {
		List<AnnotationNode> out = new ArrayList<>();
		if (a != null) out.addAll(a);
		if (b != null) out.addAll(b);
		return out;
	}

	private static List<MethodNode> methods(ClassNode target, String spec) {
		String s = spec.startsWith("L") && spec.indexOf(';') > 0 && spec.indexOf(';') < (spec + "(").indexOf('(') ? spec.substring(spec.indexOf(';') + 1) : spec;
		int p = s.indexOf('(');
		String name = p < 0 ? s : s.substring(0, p), desc = p < 0 ? null : s.substring(p);
		return target.methods.stream().filter(m -> (name.equals("*") || m.name.equals(name.replace("*", ""))) && (desc == null || m.desc.equals(desc))).toList();
	}

	private static boolean contains(MethodNode m, String target) {
		for (AbstractInsnNode i : m.instructions) {
			if (i instanceof MethodInsnNode c && (target.equals("L" + c.owner + ";" + c.name + c.desc))) return true;
			if (i instanceof FieldInsnNode f && target.equals("L" + f.owner + ";" + f.name + ":" + f.desc)) return true;
		}
		return false;
	}

	@Test
	void everyInjectionFindsItsTarget() throws IOException {
		List<String> missing = new ArrayList<>();
		int checked = 0;
		var config = JsonParser.parseReader(new InputStreamReader(MixinTargetsTest.class.getResourceAsStream("/atomic-client.mixins.json"))).getAsJsonObject();
		for (var entry : config.getAsJsonArray("client")) {
			String mixin = config.get("package").getAsString() + "." + entry.getAsString();
			ClassNode source = read(mixin);
			if (source == null) {
				missing.add(mixin + " (class not found)");
				continue;
			}
			List<String> targets = new ArrayList<>();
			for (AnnotationNode a : annotations(source.visibleAnnotations, source.invisibleAnnotations)) {
				if (!a.desc.endsWith("/Mixin;")) continue;
				for (Object t : many(value(a, "value"))) targets.add(((Type) t).getClassName());
				for (Object t : many(value(a, "targets"))) targets.add((String) t);
			}
			if (targets.isEmpty()) missing.add(mixin + " (no target)");
			for (String t : targets) {
				ClassNode target = read(t);
				if (target == null) {
					missing.add(mixin + " -> class " + t);
					continue;
				}
				for (MethodNode handler : source.methods) for (AnnotationNode a : annotations(handler.visibleAnnotations, handler.invisibleAnnotations)) {
					List<Object> specs = many(value(a, "method"));
					for (Object spec : specs) {
						checked++;
						List<MethodNode> found = methods(target, (String) spec);
						if (found.isEmpty()) {
							missing.add(mixin + " -> " + t + " # " + spec);
							continue;
						}
						for (Object at : many(value(a, "at"))) {
							Object into = value((AnnotationNode) at, "target");
							String kind = String.valueOf(value((AnnotationNode) at, "value"));
							if (into != null && (kind.equals("INVOKE") || kind.equals("FIELD") || kind.startsWith("INVOKE_")) && found.stream().noneMatch(m -> contains(m, (String) into)))
								missing.add(mixin + " -> " + spec + " no longer uses " + into);
						}
					}
				}
			}
		}
		assertTrue(checked > 40, "only " + checked + " injections read");
		assertTrue(missing.isEmpty(), String.join("\n", missing));
	}
}
