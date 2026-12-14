import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.zip.ZipFile;

/**
 * Link checker for a mod jar against the OneClient runtime jar.
 *
 * Verifies every net/minecraft class, field and method reference, every mixin
 * target method, and reports anything that cannot be resolved through the
 * runtime or mod hierarchy.
 */
public final class VerifyTool {
    private static final String[] EXTERNAL_PREFIXES = {
            "java/", "javax/", "jdk/", "sun/",
            "org/lwjgl/", "org/apache/logging/", "org/spongepowered/",
            "com/sun/jna/", "com/google/", "net/fabricmc/",
            "it/unimi/", "org/apache/commons/", "org/slf4j/",
            "com/mojang/", "io/netty/"
    };

    private final Map<String, ClassInfo> runtime = new HashMap<>();
    private final Map<String, ClassInfo> mod = new HashMap<>();
    private final List<String> missing = new ArrayList<>();
    private final List<String> mixinNotes = new ArrayList<>();
    private int checkedClasses, checkedMethods, checkedFields, checkedMixins;

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.err.println("usage: VerifyTool <runtime-jar> <mod-jar>");
            System.exit(2);
        }
        VerifyTool tool = new VerifyTool();
        tool.loadRuntime(new File(args[0]));
        tool.loadMod(new File(args[1]));
        tool.verify();
        for (String note : tool.mixinNotes) System.out.println(note);
        if (!tool.missing.isEmpty()) {
            System.out.println("MISSING " + tool.missing.size() + ":");
            for (String m : tool.missing) System.out.println("  " + m);
            System.exit(1);
        }
        System.out.println("LINK OK (" + tool.checkedClasses + " classes, "
                + tool.checkedMethods + " method refs, " + tool.checkedFields + " field refs, "
                + tool.checkedMixins + " mixin targets)");
    }

    private void loadRuntime(File jar) throws IOException {
        try (JarFile jf = new JarFile(jar)) {
            Enumeration<JarEntry> e = jf.entries();
            while (e.hasMoreElements()) {
                JarEntry je = e.nextElement();
                if (!je.getName().endsWith(".class")) continue;
                try (InputStream in = jf.getInputStream(je)) {
                    ClassInfo ci = ClassInfo.read(in);
                    if (ci != null) runtime.put(ci.name, ci);
                }
            }
        }
    }

    private void loadMod(File jar) throws IOException {
        try (JarFile jf = new JarFile(jar)) {
            Enumeration<JarEntry> e = jf.entries();
            while (e.hasMoreElements()) {
                JarEntry je = e.nextElement();
                if (!je.getName().endsWith(".class")) continue;
                try (InputStream in = jf.getInputStream(je)) {
                    ClassInfo ci = ClassInfo.read(in);
                    if (ci != null) mod.put(ci.name, ci);
                }
            }
        }
    }

    private void verify() {
        for (ClassInfo ci : mod.values()) {
            checkedClasses++;
            checkClassRef(ci.superName, ci.name, "superclass");
            for (String itf : ci.interfaces) checkClassRef(itf, ci.name, "interface");
            for (String desc : ci.fieldDescs) checkDescriptor(desc, ci.name);
            for (MethodInfo mi : ci.methods) {
                checkDescriptor(mi.desc, ci.name);
                for (Instruction insn : mi.instructions) {
                    if (insn.owner != null) checkClassRef(insn.owner, ci.name, "instruction");
                    if (insn.desc != null) checkDescriptor(insn.desc, ci.name);
                    if (insn.owner != null && isExternal(insn.owner)) continue;
                    if (insn.method && insn.owner != null) {
                        checkedMethods++;
                        if (!hasMethod(insn.owner, insn.name, insn.desc)) {
                            missing.add("method " + insn.owner + "." + insn.name + insn.desc
                                    + " (referenced by " + ci.name + "." + mi.name + mi.desc + ")");
                        }
                    } else if (insn.field && insn.owner != null) {
                        checkedFields++;
                        if (!hasField(insn.owner, insn.name, insn.desc)) {
                            missing.add("field " + insn.owner + "." + insn.name + ":" + insn.desc
                                    + " (referenced by " + ci.name + "." + mi.name + mi.desc + ")");
                        }
                    }
                }
            }
            verifyMixins(ci);
        }
    }

    private void verifyMixins(ClassInfo ci) {
        MixinInfo mixin = ci.mixin;
        if (mixin == null) return;
        checkedMixins++;
        List<String> targets = new ArrayList<>(mixin.targets);
        if (mixin.targetClass != null) targets.add(mixin.targetClass);
        if (targets.isEmpty()) {
            missing.add("mixin " + ci.name + " has no target");
            return;
        }
        for (String target : targets) {
            ClassInfo targetInfo = findClass(target);
            if (targetInfo == null) {
                missing.add("mixin target class " + target + " (from " + ci.name + ")");
                continue;
            }
            for (String methodName : mixin.injectMethods) {
                if (!hasMethodNamed(target, methodName)) {
                    missing.add("mixin target method " + target + "." + methodName + " (from " + ci.name + ")");
                }
            }
            for (String field : mixin.shadowFields) {
                if (!hasFieldNamed(target, field)) {
                    missing.add("mixin shadow field " + target + "." + field + " (from " + ci.name + ")");
                }
            }
        }
        if (!mixin.injectMethods.isEmpty()) {
            mixinNotes.add("MIXIN " + ci.name + " -> " + targets
                    + " methods=" + mixin.injectMethods);
        }
    }

    private boolean hasMethod(String owner, String name, String desc) {
        Set<String> seen = new HashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        queue.add(owner);
        while (!queue.isEmpty()) {
            String current = queue.poll();
            if (!seen.add(current)) continue;
            ClassInfo ci = findClass(current);
            if (ci == null) {
                if (isExternal(current)) return true;
                continue;
            }
            for (MethodInfo m : ci.methods) {
                if (m.name.equals(name) && m.desc.equals(desc)) return true;
            }
            if (ci.superName != null) queue.add(ci.superName);
            queue.addAll(ci.interfaces);
        }
        return false;
    }

    private boolean hasMethodNamed(String owner, String name) {
        Set<String> seen = new HashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        queue.add(owner);
        while (!queue.isEmpty()) {
            String current = queue.poll();
            if (!seen.add(current)) continue;
            ClassInfo ci = findClass(current);
            if (ci == null) {
                if (isExternal(current)) return true;
                continue;
            }
            for (MethodInfo m : ci.methods) if (m.name.equals(name)) return true;
            if (ci.superName != null) queue.add(ci.superName);
            queue.addAll(ci.interfaces);
        }
        return false;
    }

    private boolean hasField(String owner, String name, String desc) {
        Set<String> seen = new HashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        queue.add(owner);
        while (!queue.isEmpty()) {
            String current = queue.poll();
            if (!seen.add(current)) continue;
            ClassInfo ci = findClass(current);
            if (ci == null) {
                if (isExternal(current)) return true;
                continue;
            }
            for (FieldInfo f : ci.fields) {
                if (f.name.equals(name) && f.desc.equals(desc)) return true;
            }
            if (ci.superName != null) queue.add(ci.superName);
            queue.addAll(ci.interfaces);
        }
        return false;
    }

    private boolean hasFieldNamed(String owner, String name) {
        Set<String> seen = new HashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        queue.add(owner);
        while (!queue.isEmpty()) {
            String current = queue.poll();
            if (!seen.add(current)) continue;
            ClassInfo ci = findClass(current);
            if (ci == null) {
                if (isExternal(current)) return true;
                continue;
            }
            for (FieldInfo f : ci.fields) if (f.name.equals(name)) return true;
            if (ci.superName != null) queue.add(ci.superName);
            queue.addAll(ci.interfaces);
        }
        return false;
    }

    private ClassInfo findClass(String name) {
        ClassInfo ci = mod.get(name);
        if (ci != null) return ci;
        return runtime.get(name);
    }

    private void checkClassRef(String name, String from, String why) {
        if (name == null || name.isEmpty()) return;
        if (name.startsWith("[")) {
            checkDescriptor(name, from);
            return;
        }
        if (findClass(name) != null || isExternal(name)) return;
        missing.add("class " + name + " (" + why + " of " + from + ")");
    }

    private static boolean isExternal(String name) {
        if (name.startsWith("[")) return true;
        for (String prefix : EXTERNAL_PREFIXES) if (name.startsWith(prefix)) return true;
        return false;
    }

    private void checkDescriptor(String desc, String from) {
        if (desc == null) return;
        try {
            Type t = Type.getType(desc);
            if (t.getSort() == Type.METHOD) {
                for (Type a : t.getArgumentTypes()) checkType(a, from);
                checkType(t.getReturnType(), from);
            } else {
                checkType(t, from);
            }
        } catch (RuntimeException ignored) {
        }
    }

    private void checkType(Type t, String from) {
        if (t.getSort() == Type.ARRAY) t = t.getElementType();
        if (t.getSort() == Type.OBJECT) checkClassRef(t.getInternalName(), from, "descriptor");
    }

    private static final class ClassInfo {
        String name, superName, source;
        List<String> interfaces = new ArrayList<>();
        List<String> fieldDescs = new ArrayList<>();
        List<FieldInfo> fields = new ArrayList<>();
        List<MethodInfo> methods = new ArrayList<>();
        MixinInfo mixin;

        static ClassInfo read(InputStream in) throws IOException {
            ClassNode cn = new ClassNode();
            new ClassReader(in).accept(cn, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            if ((cn.access & Opcodes.ACC_MODULE) != 0) return null;
            ClassInfo ci = new ClassInfo();
            ci.name = cn.name;
            ci.superName = cn.superName;
            ci.source = cn.sourceFile;
            ci.interfaces.addAll(cn.interfaces);
            for (FieldNode f : cn.fields) {
                ci.fields.add(new FieldInfo(f.name, f.desc));
                ci.fieldDescs.add(f.desc);
            }
            for (MethodNode m : cn.methods) {
                MethodInfo mi = new MethodInfo(m.name, m.desc);
                ci.methods.add(mi);
                for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
                    if (n instanceof FieldInsnNode) {
                        FieldInsnNode f = (FieldInsnNode) n;
                        mi.instructions.add(new Instruction(f.owner, f.name, f.desc, false, true));
                    } else if (n instanceof MethodInsnNode) {
                        MethodInsnNode c = (MethodInsnNode) n;
                        mi.instructions.add(new Instruction(c.owner, c.name, c.desc, true, false));
                    } else if (n instanceof TypeInsnNode) {
                        TypeInsnNode t = (TypeInsnNode) n;
                        mi.instructions.add(new Instruction(null, null, t.desc, false, false));
                    } else if (n instanceof MultiANewArrayInsnNode) {
                        mi.instructions.add(new Instruction(null, null, ((MultiANewArrayInsnNode) n).desc, false, false));
                    } else if (n instanceof LdcInsnNode && ((LdcInsnNode) n).cst instanceof Type) {
                        mi.instructions.add(new Instruction(null, null, ((Type) ((LdcInsnNode) n).cst).getDescriptor(), false, false));
                    } else if (n instanceof InvokeDynamicInsnNode) {
                        InvokeDynamicInsnNode indy = (InvokeDynamicInsnNode) n;
                        mi.instructions.add(new Instruction(null, null, indy.desc, false, false));
                        for (Object arg : indy.bsmArgs) {
                            if (arg instanceof Type) mi.instructions.add(new Instruction(null, null, ((Type) arg).getDescriptor(), false, false));
                        }
                    }
                }
                for (TryCatchBlockNode tc : m.tryCatchBlocks) {
                    if (tc.type != null) mi.instructions.add(new Instruction(null, null, tc.type, false, false));
                }
            }
            ci.mixin = MixinInfo.read(cn);
            return ci;
        }
    }

    private static final class FieldInfo {
        final String name, desc;
        FieldInfo(String name, String desc) { this.name = name; this.desc = desc; }
    }

    private static final class MethodInfo {
        final String name, desc;
        final List<Instruction> instructions = new ArrayList<>();
        MethodInfo(String name, String desc) { this.name = name; this.desc = desc; }
    }

    private static final class Instruction {
        final String owner, name, desc;
        final boolean method, field;
        Instruction(String owner, String name, String desc, boolean method, boolean field) {
            this.owner = owner; this.name = name; this.desc = desc;
            this.method = method; this.field = field;
        }
    }

    private static final class MixinInfo {
        String targetClass;
        final List<String> targets = new ArrayList<>();
        final List<String> injectMethods = new ArrayList<>();
        final List<String> shadowFields = new ArrayList<>();

        static MixinInfo read(ClassNode cn) {
            AnnotationNode mixin = find(cn.visibleAnnotations, "Lorg/spongepowered/asm/mixin/Mixin;");
            if (mixin == null) mixin = find(cn.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Mixin;");
            if (mixin == null) return null;
            MixinInfo mi = new MixinInfo();
            if (mixin.values != null) {
                for (int i = 0; i < mixin.values.size(); i += 2) {
                    String key = (String) mixin.values.get(i);
                    Object value = mixin.values.get(i + 1);
                    if ("value".equals(key) && value instanceof List) {
                        for (Object o : (List<?>) value) {
                            if (o instanceof Type) mi.targetClass = ((Type) o).getInternalName();
                        }
                    } else if ("targets".equals(key) && value instanceof List) {
                        for (Object o : (List<?>) value) mi.targets.add(String.valueOf(o));
                    }
                }
            }
            for (MethodNode m : cn.methods) {
                readInjections(mi, m.visibleAnnotations);
                readInjections(mi, m.invisibleAnnotations);
            }
            for (FieldNode f : cn.fields) {
                if (find(f.visibleAnnotations, "Lorg/spongepowered/asm/mixin/Shadow;") != null
                        || find(f.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Shadow;") != null)
                    mi.shadowFields.add(f.name);
            }
            return mi;
        }

        private static void readInjections(MixinInfo mi, List<AnnotationNode> annotations) {
            if (annotations == null) return;
            for (AnnotationNode a : annotations) {
                if (a.desc == null) continue;
                if (!a.desc.contains("/injection/")) continue;
                if (a.values == null) continue;
                for (int i = 0; i < a.values.size(); i += 2) {
                    if (!"method".equals(a.values.get(i))) continue;
                    Object v = a.values.get(i + 1);
                    if (v instanceof String) {
                        String s = (String) v;
                        int paren = s.indexOf('(');
                        mi.injectMethods.add(paren < 0 ? s : s.substring(0, paren));
                    } else if (v instanceof List) {
                        for (Object o : (List<?>) v) {
                            if (o instanceof String) {
                                String s = (String) o;
                                int paren = s.indexOf('(');
                                mi.injectMethods.add(paren < 0 ? s : s.substring(0, paren));
                            }
                        }
                    }
                }
            }
        }

        private static AnnotationNode find(List<AnnotationNode> list, String desc) {
            if (list == null) return null;
            for (AnnotationNode a : list) if (desc.equals(a.desc)) return a;
            return null;
        }
    }
}

