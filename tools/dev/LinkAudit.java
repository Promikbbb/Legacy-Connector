import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import java.util.stream.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;

/**
 * Offline linkage audit of a translated mod set against the real class path it runs on.
 * args: <platform list file: jars/dirs, one per line> <mod jar dir> <out dir>
 * Checks every class of the mod jars (and their nested jars):
 *  A  a concrete class leaves an abstract method unimplemented          (AbstractMethodError)
 *  B  a method/field reference resolves to nothing                       (NoSuchMethodError / NoSuchFieldError)
 *  B' interface/class flag of a call does not match the owner            (IncompatibleClassChangeError)
 *  C  a lambda's interface is not assignable to where it is passed       (IncompatibleClassChangeError / ClassCastException)
 *  D  code outside a mixin package names a class of a mixin package      (IllegalClassLoadError)
 *  E  referenced classes found nowhere                                   (NoClassDefFoundError; soft dependencies too: informational)
 * Mixins: the members and interfaces of every @Mixin class are added to its targets before checking.
 */
public class LinkAudit {
    static final class C {
        String name, sup, source; String[] itfs; int access; boolean mod, mixin;
        final Map<String, Integer> methods = new HashMap<>(); // name+desc -> access
        final Map<String, Integer> fields = new HashMap<>();  // name+":"+desc -> access
        List<String> mixinTargets = List.of();
        byte[] bytes;
    }
    static final Map<String, C> classes = new ConcurrentHashMap<>();
    static final Set<String> mixinPackages = ConcurrentHashMap.newKeySet();   // "a/b/mixin/"
    static final Set<String> registeredMixins = ConcurrentHashMap.newKeySet(); // internal names listed in a config
    static final Set<String> definal = ConcurrentHashMap.newKeySet(); // "cls", "cls name(desc)", "cls name" with -f from access transformers

    public static void main(String[] a) throws Exception {
        List<String> platform = Files.readAllLines(Path.of(a[0])).stream().map(String::strip).filter(s -> !s.isEmpty()).toList();
        Path modDir = Path.of(a[1]); Path out = Path.of(a[2]); Files.createDirectories(out);
        // JDK
        FileSystem jrt = FileSystems.getFileSystem(URI.create("jrt:/"));
        try (Stream<Path> s = Files.walk(jrt.getPath("/modules"))) {
            for (Path p : (Iterable<Path>) s.filter(p -> p.toString().endsWith(".class"))::iterator) add(Files.readAllBytes(p), "jdk", false);
        }
        for (String p : platform) load(Path.of(p), false);
        // mod jars: newest per base name
        Map<String, Path> newest = new TreeMap<>();
        try (Stream<Path> s = Files.list(modDir)) {
            for (Path p : (Iterable<Path>) s.filter(p -> p.toString().endsWith(".jar"))::iterator) {
                String base = p.getFileName().toString().replaceAll("-[0-9a-f]{16}\\.jar$", "");
                Path old = newest.get(base);
                if (old == null || Files.getLastModifiedTime(p).compareTo(Files.getLastModifiedTime(old)) > 0) newest.put(base, p);
            }
        }
        for (Path p : newest.values()) load(p, true);
        System.err.println("classes: " + classes.size() + ", mod jars: " + newest.size());
        applyMixins();
        applyAts();
        List<String> rowsA = Collections.synchronizedList(new ArrayList<>()), rowsB = Collections.synchronizedList(new ArrayList<>()),
                rowsC = Collections.synchronizedList(new ArrayList<>()), rowsD = Collections.synchronizedList(new ArrayList<>()),
                rowsF = Collections.synchronizedList(new ArrayList<>());
        Map<String, Set<String>> missingClasses = new ConcurrentHashMap<>();
        List<C> mods = classes.values().stream().filter(c -> c.mod).toList();
        mods.parallelStream().forEach(c -> {
            try { check(c, rowsA, rowsB, rowsC, rowsD, missingClasses); checkShape(c, rowsF); }
            catch (Throwable t) { System.err.println("check failed " + c.name + ": " + t); }
        });
        write(out.resolve("A-abstract.tsv"), rowsA);
        write(out.resolve("B-members.tsv"), rowsB);
        write(out.resolve("C-lambdas.tsv"), rowsC);
        write(out.resolve("D-mixin-refs.tsv"), rowsD);
        write(out.resolve("F-shape.tsv"), rowsF);
        List<String> e = new ArrayList<>();
        missingClasses.forEach((k, v) -> e.add(k + "\t" + v.size() + "\t" + String.join(",", new TreeSet<>(v).stream().limit(6).toList())));
        write(out.resolve("E-missing-classes.tsv"), e);
        System.err.printf("A %d  B %d  C %d  D %d  E %d  F %d%n", rowsA.size(), rowsB.size(), rowsC.size(), rowsD.size(), e.size(), rowsF.size());
    }

    static void write(Path p, List<String> rows) throws IOException { List<String> r = new ArrayList<>(rows); Collections.sort(r); Files.write(p, r); }

    static void load(Path p, boolean mod) throws IOException {
        if (Files.isDirectory(p)) {
            try (Stream<Path> s = Files.walk(p)) {
                for (Path f : (Iterable<Path>) s::iterator) {
                    String n = f.toString();
                    if (n.endsWith(".class")) add(Files.readAllBytes(f), p.getFileName().toString(), mod);
                    else if (n.endsWith(".json")) config(Files.readAllBytes(f));
                    else if (n.endsWith("accesstransformer.cfg")) at(Files.readAllBytes(f));
                }
            }
        } else if (Files.exists(p) && p.toString().endsWith(".jar")) {
            loadJar(Files.readAllBytes(p), p.getFileName().toString(), mod);
        }
    }

    static void loadJar(byte[] jar, String label, boolean mod) throws IOException {
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(jar))) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                String n = e.getName();
                if (n.endsWith(".class") && !n.startsWith("META-INF/versions/")) add(z.readAllBytes(), label, mod);
                else if (n.endsWith(".jar") && (n.startsWith("META-INF/jarjar/") || n.startsWith("META-INF/jars/"))) loadJar(z.readAllBytes(), label + "!" + n.substring(n.lastIndexOf('/') + 1), mod);
                else if (n.endsWith(".json") && !n.contains("/")) config(z.readAllBytes());
                else if (n.equals("META-INF/accesstransformer.cfg")) at(z.readAllBytes());
            }
        } catch (ZipException ex) { System.err.println("bad jar " + label); }
    }

    static final Pattern PKG = Pattern.compile("\"package\"\\s*:\\s*\"([^\"]+)\"");
    static final Pattern LIST = Pattern.compile("\"(mixins|client|server)\"\\s*:\\s*\\[([^\\]]*)\\]");
    static void config(byte[] b) {
        String s = new String(b, java.nio.charset.StandardCharsets.UTF_8);
        Matcher m = PKG.matcher(s);
        if (!m.find() || !s.contains("\"mixins\"") && !s.contains("\"client\"")) return;
        String pkg = m.group(1).replace('.', '/') + "/";
        mixinPackages.add(pkg);
        Matcher l = LIST.matcher(s);
        while (l.find()) for (String x : l.group(2).split(",")) { x = x.strip().replace("\"", ""); if (!x.isEmpty()) registeredMixins.add(pkg + x.replace('.', '/')); }
    }

    static void at(byte[] b) {
        for (String line : new String(b, java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
            int h = line.indexOf('#'); if (h >= 0) line = line.substring(0, h);
            String[] t = line.strip().split("\\s+");
            if (t.length < 2 || !t[0].endsWith("-f")) continue;
            String cls = t[1].replace('.', '/');
            definal.add(t.length > 2 ? cls + " " + t[2] : cls);
        }
    }

    static void applyAts() {
        for (String d : definal) {
            int sp = d.indexOf(' ');
            C c = classes.get(sp < 0 ? d : d.substring(0, sp));
            if (c == null) continue;
            if (sp < 0) { c.access &= ~Opcodes.ACC_FINAL; continue; }
            String m = d.substring(sp + 1);
            if (m.contains("(")) c.methods.computeIfPresent(m, (k, v) -> v & ~Opcodes.ACC_FINAL);
            else c.fields.replaceAll((k, v) -> k.startsWith(m + ":") ? v & ~Opcodes.ACC_FINAL : v);
        }
    }

    static void add(byte[] b, String source, boolean mod) {
        ClassReader r;
        try { r = new ClassReader(b); } catch (Exception e) { return; }
        String name = r.getClassName();
        if (name.equals("module-info") || name.endsWith("package-info")) return;
        C c = new C();
        c.name = name; c.sup = r.getSuperName(); c.itfs = r.getInterfaces(); c.access = r.getAccess(); c.source = source; c.mod = mod;
        List<String> targets = new ArrayList<>();
        r.accept(new ClassVisitor(Opcodes.ASM9) {
            public AnnotationVisitor visitAnnotation(String d, boolean v) {
                if (!d.equals("Lorg/spongepowered/asm/mixin/Mixin;")) return null;
                c.mixin = true;
                return new AnnotationVisitor(Opcodes.ASM9) {
                    public AnnotationVisitor visitArray(String n) {
                        return new AnnotationVisitor(Opcodes.ASM9) {
                            public void visit(String x, Object val) {
                                if (val instanceof Type t) targets.add(t.getInternalName());
                                else if (val instanceof String s) targets.add(s.replace('.', '/'));
                            }
                        };
                    }
                };
            }
            public MethodVisitor visitMethod(int acc, String n, String d, String s, String[] e) {
                c.methods.put(n + d, acc);
                if (!c.mixin) return null;
                return new MethodVisitor(Opcodes.ASM9) {
                    public AnnotationVisitor visitAnnotation(String ad, boolean v) {
                        if (ad.equals("Lorg/spongepowered/asm/mixin/Shadow;")) c.methods.put(n + d, acc | 0x10000); // shadow marker
                        return null;
                    }
                };
            }
            public FieldVisitor visitField(int acc, String n, String d, String s, Object v) {
                c.fields.put(n + ":" + d, acc);
                if (!c.mixin) return null;
                return new FieldVisitor(Opcodes.ASM9) {
                    public AnnotationVisitor visitAnnotation(String ad, boolean vis) {
                        if (ad.equals("Lorg/spongepowered/asm/mixin/Shadow;")) c.fields.put(n + ":" + d, acc | 0x10000);
                        return null;
                    }
                };
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        c.mixinTargets = targets;
        if (mod) c.bytes = b;
        // first wins for platform; a mod class replaces a platform copy only when none exists
        classes.merge(name, c, (o, n) -> o);
    }

    /** Adds each @Mixin class's own members and interfaces to its targets (accessor/invoker methods become concrete there). */
    static void applyMixins() {
        for (C m : new ArrayList<>(classes.values())) {
            if (!m.mixin) continue;
            boolean itf = (m.access & Opcodes.ACC_INTERFACE) != 0;
            for (String t : m.mixinTargets) {
                C tc = classes.get(t);
                if (tc == null) continue;
                synchronized (tc) {
                    m.methods.forEach((k, acc) -> {
                        if ((acc & 0x10000) != 0 || k.startsWith("<")) return;
                        int a = acc & ~Opcodes.ACC_ABSTRACT; // accessor/invoker (interface or abstract mixin class): generated in the target
                        tc.methods.putIfAbsent(k, a);
                    });
                    m.fields.forEach((k, acc) -> { if ((acc & 0x10000) == 0) tc.fields.putIfAbsent(k, acc); });
                    if (itf) tc.itfs = append(tc.itfs, m.name);
                    else if (m.itfs.length > 0) for (String i : m.itfs) tc.itfs = append(tc.itfs, i);
                }
            }
        }
    }
    static String[] append(String[] a, String x) { for (String s : a) if (s.equals(x)) return a; String[] r = Arrays.copyOf(a, a.length + 1); r[a.length] = x; return r; }

    // ---------------- resolution
    static final Object UNKNOWN = new Object();

    /** JVMS 5.4.3.3 / 5.4.3.4: returns the declaring class name, null when absent, or UNKNOWN when the hierarchy has a hole. */
    static Object resolveMethod(String owner, String nd, boolean itf) {
        C c = classes.get(owner);
        if (c == null) return UNKNOWN;
        if (owner.startsWith("[")) return "array";
        if (polymorphic(owner, nd)) return owner;
        boolean hole = false;
        for (C k = c; k != null; ) {
            if (k.methods.containsKey(nd)) return k.name;
            if (k.sup == null) break;
            C n = classes.get(k.sup);
            if (n == null) { hole = true; break; }
            k = n;
        }
        // superinterfaces (and Object for interfaces)
        Deque<String> q = new ArrayDeque<>(); Set<String> seen = new HashSet<>();
        for (C k = c; k != null; k = k.sup == null ? null : classes.get(k.sup)) Collections.addAll(q, k.itfs);
        while (!q.isEmpty()) {
            String i = q.poll();
            if (!seen.add(i)) continue;
            C ic = classes.get(i);
            if (ic == null) { hole = true; continue; }
            Integer acc = ic.methods.get(nd);
            if (acc != null && (acc & (Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC)) == 0) return ic.name;
            Collections.addAll(q, ic.itfs);
        }
        if (itf || (c.access & Opcodes.ACC_INTERFACE) != 0) { C o = classes.get("java/lang/Object"); if (o != null && o.methods.containsKey(nd)) return "java/lang/Object"; }
        return hole ? UNKNOWN : null;
    }

    static boolean polymorphic(String owner, String nd) {
        return (owner.equals("java/lang/invoke/MethodHandle") || owner.equals("java/lang/invoke/VarHandle")) && classes.containsKey(owner)
                && classes.get(owner).methods.keySet().stream().anyMatch(k -> k.startsWith(nd.substring(0, nd.indexOf('(') + 1)) && (classes.get(owner).methods.get(k) & Opcodes.ACC_NATIVE) != 0);
    }

    static Object resolveField(String owner, String nd, Set<String> seen) {
        C c = classes.get(owner);
        if (c == null) return UNKNOWN;
        if (!seen.add(owner)) return null;
        if (c.fields.containsKey(nd)) return owner;
        boolean hole = false;
        for (String i : c.itfs) { Object r = resolveField(i, nd, seen); if (r == UNKNOWN) hole = true; else if (r != null) return r; }
        if (c.sup != null) { Object r = resolveField(c.sup, nd, seen); if (r == UNKNOWN) hole = true; else if (r != null) return r; }
        return hole ? UNKNOWN : null;
    }

    /** Whether `sub` is `sup` or a subtype; null when unknown. */
    static final Map<String, Set<String>> supers = new ConcurrentHashMap<>();
    static final Set<String> HOLE = Set.of("?hole");
    /** The classes whose supertypes the current thread is collecting: the tool merges mixin interfaces into their targets, which can close a loop. */
    static final ThreadLocal<Set<String>> IN_PROGRESS = ThreadLocal.withInitial(HashSet::new);
    /** All supertypes of a class (itself included); contains "?hole" when part of the hierarchy is unknown. */
    static Set<String> supertypes(String n) {
        Set<String> r = supers.get(n);
        if (r != null) return r;
        // a mixin interface that extends its own target (SelfX extends X, merged into X) loops: the class itself is all there is to add on the way back
        if (!IN_PROGRESS.get().add(n)) return Set.of(n);
        try {
            return collectSupertypes(n);
        } finally {
            IN_PROGRESS.get().remove(n);
        }
    }
    static Set<String> collectSupertypes(String n) {
        Set<String> out = new HashSet<>(); out.add(n);
        C c = classes.get(n);
        if (c == null) out.add("?hole");
        else {
            if (c.sup != null) out.addAll(supertypes(c.sup));
            for (String i : c.itfs) out.addAll(supertypes(i));
        }
        supers.put(n, out);
        return out;
    }
    static Boolean assignable(String sup, String sub) {
        if (sup.equals(sub) || sup.equals("java/lang/Object")) return true;
        Set<String> s = supertypes(sub);
        if (s.contains(sup)) return true;
        return s.contains("?hole") ? null : false;
    }
    static Boolean assignableOld(String sup, String sub) {
        if (sup.equals(sub) || sup.equals("java/lang/Object")) return true;
        Deque<String> q = new ArrayDeque<>(List.of(sub)); Set<String> seen = new HashSet<>(); boolean hole = false;
        while (!q.isEmpty()) {
            String n = q.poll();
            if (!seen.add(n)) continue;
            if (n.equals(sup)) return true;
            C c = classes.get(n);
            if (c == null) { hole = true; continue; }
            if (c.sup != null) q.add(c.sup);
            Collections.addAll(q, c.itfs);
        }
        return hole ? null : false;
    }

    // ---------------- checks
    static void check(C c, List<String> A, List<String> B, List<String> Cr, List<String> D, Map<String, Set<String>> missing) {
        String jar = c.source;
        boolean isItf = (c.access & Opcodes.ACC_INTERFACE) != 0, isAbs = (c.access & Opcodes.ACC_ABSTRACT) != 0;
        if (!isItf && !isAbs && !c.mixin) checkAbstract(c, A);
        ClassNode node = new ClassNode();
        new ClassReader(c.bytes).accept(node, ClassReader.SKIP_FRAMES);
        boolean inMixinPkg = c.mixin || mixinPackages.stream().anyMatch(p -> c.name.startsWith(p));
        // super/interfaces present?
        if (c.sup != null && !classes.containsKey(c.sup)) missing.computeIfAbsent(c.sup, k -> ConcurrentHashMap.newKeySet()).add(jar);
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            boolean lambdas = false;
            for (AbstractInsnNode in : m.instructions) {
                if (in instanceof MethodInsnNode mi) {
                    if (mi.owner.startsWith("[")) continue;
                    refClass(mi.owner, jar, missing, c, inMixinPkg, D, m);
                    if (c.mixin) continue; // mixin code runs inside its target; shadows resolve there
                    Object r = resolveMethod(mi.owner, mi.name + mi.desc, mi.itf);
                    if (r == null) B.add("method\t" + mi.owner + "." + mi.name + mi.desc + "\t" + c.name + "." + m.name + "\t" + jar);
                    else if (r != UNKNOWN && mi.getOpcode() != Opcodes.INVOKESTATIC && mi.getOpcode() != Opcodes.INVOKESPECIAL) {
                        C o = classes.get(mi.owner);
                        boolean ownerItf = (o.access & Opcodes.ACC_INTERFACE) != 0;
                        if (ownerItf != (mi.getOpcode() == Opcodes.INVOKEINTERFACE))
                            B.add("icce\t" + mi.owner + "." + mi.name + mi.desc + " (" + (ownerItf ? "interface called as class" : "class called as interface") + ")\t" + c.name + "." + m.name + "\t" + jar);
                    }
                } else if (in instanceof FieldInsnNode fi) {
                    refClass(fi.owner, jar, missing, c, inMixinPkg, D, m);
                    if (c.mixin) continue;
                    Object r = resolveField(fi.owner, fi.name + ":" + fi.desc, new HashSet<>());
                    if (r == null) B.add("field\t" + fi.owner + "." + fi.name + ":" + fi.desc + "\t" + c.name + "." + m.name + "\t" + jar);
                } else if (in instanceof TypeInsnNode ti) {
                    String t = ti.desc.startsWith("[") ? Type.getType(ti.desc).getElementType().getSort() == Type.OBJECT ? Type.getType(ti.desc).getElementType().getInternalName() : null : ti.desc;
                    if (t != null) refClass(t, jar, missing, c, inMixinPkg, D, m);
                } else if (in instanceof InvokeDynamicInsnNode indy && indy.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory")) {
                    lambdas = true;
                    Handle impl = (Handle) indy.bsmArgs[1];
                    if (!c.mixin && !impl.getOwner().startsWith("[")) {
                        Object r = resolveMethod(impl.getOwner(), impl.getName() + impl.getDesc(), impl.isInterface());
                        if (r == null)
                            B.add("lambda-impl\t" + impl.getOwner() + "." + impl.getName() + impl.getDesc() + "\t" + c.name + "." + m.name + "\t" + jar);
                    }
                }
            }
            if (!c.mixin) checkLambdaFlow(c, node, m, Cr);
        }
    }

    /** F: class shape that fails at load: a final or interface superclass, a class in the interface list, an override of a final method. */
    static void checkShape(C c, List<String> F) {
        if (c.mixin) return;
        C s = c.sup == null ? null : classes.get(c.sup);
        if (s != null) {
            if ((s.access & Opcodes.ACC_INTERFACE) != 0) F.add("super-is-interface\t" + c.sup + "\t" + c.name + "\t" + c.source);
            else if ((s.access & Opcodes.ACC_FINAL) != 0) F.add("super-is-final\t" + c.sup + "\t" + c.name + "\t" + c.source);
        }
        for (String i : c.itfs) { C ic = classes.get(i); if (ic != null && (ic.access & Opcodes.ACC_INTERFACE) == 0) F.add("implements-a-class\t" + i + "\t" + c.name + "\t" + c.source); }
        for (var e : c.methods.entrySet()) {
            int acc = e.getValue();
            if ((acc & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) != 0 || e.getKey().startsWith("<")) continue;
            for (C k = s; k != null; k = k.sup == null ? null : classes.get(k.sup)) {
                Integer sa = k.methods.get(e.getKey());
                if (sa == null) continue;
                if ((sa & Opcodes.ACC_PRIVATE) != 0 || (sa & Opcodes.ACC_STATIC) != 0) break;
                boolean pkgPrivate = (sa & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) == 0;
                if (pkgPrivate && !pkg(k.name).equals(pkg(c.name))) break;
                if ((sa & Opcodes.ACC_FINAL) != 0) F.add("overrides-final\t" + k.name + "." + e.getKey() + "\t" + c.name + "\t" + c.source + "\t" + (k.mod ? "mod" : "platform"));
                break;
            }
        }
    }
    static String pkg(String n) { int i = n.lastIndexOf('/'); return i < 0 ? "" : n.substring(0, i); }

    static void refClass(String t, String jar, Map<String, Set<String>> missing, C from, boolean fromMixinPkg, List<String> D, MethodNode m) {
        C tc = classes.get(t);
        if (tc == null) { missing.computeIfAbsent(t, k -> ConcurrentHashMap.newKeySet()).add(jar); return; }
        if (fromMixinPkg) return;
        if (Boolean.TRUE.equals(assignable("org/spongepowered/asm/mixin/extensibility/IMixinConfigPlugin", t))) return; // Mixin loads its plugins itself
        for (String p : mixinPackages) {
            if (!t.startsWith(p)) continue;
            boolean registeredInterface = registeredMixins.contains(t) && (tc.access & Opcodes.ACC_INTERFACE) != 0;
            if (!registeredInterface) D.add(t + (registeredMixins.contains(t) ? " (registered mixin class)" : tc.mixin ? " (mixin not in any config)" : " (class in mixin package)") + "\t" + from.name + "." + m.name + "\t" + jar);
            return;
        }
    }

    static void checkAbstract(C c, List<String> A) {
        // concrete implementations along the superclass chain, abstract ones anywhere
        Map<String, String> concrete = new HashMap<>();
        Map<String, String> abstracts = new HashMap<>();
        List<String> itfs = new ArrayList<>();
        for (C k = c; k != null; ) {
            for (var e : k.methods.entrySet()) {
                int acc = e.getValue();
                if ((acc & Opcodes.ACC_STATIC) != 0 || e.getKey().startsWith("<")) continue;
                if ((acc & Opcodes.ACC_ABSTRACT) != 0) abstracts.putIfAbsent(e.getKey(), k.name);
                else concrete.putIfAbsent(e.getKey(), k.name);
            }
            Collections.addAll(itfs, k.itfs);
            if (k.sup == null) break;
            C n = classes.get(k.sup);
            if (n == null) return; // hole: cannot judge
            k = n;
        }
        Deque<String> q = new ArrayDeque<>(itfs); Set<String> seen = new HashSet<>();
        Map<String, String> defaults = new HashMap<>();
        while (!q.isEmpty()) {
            String i = q.poll();
            if (!seen.add(i)) continue;
            C ic = classes.get(i);
            if (ic == null) return;
            for (var e : ic.methods.entrySet()) {
                int acc = e.getValue();
                if ((acc & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) != 0 || e.getKey().startsWith("<")) continue;
                if ((acc & Opcodes.ACC_ABSTRACT) != 0) abstracts.putIfAbsent(e.getKey(), ic.name);
                else defaults.putIfAbsent(e.getKey(), ic.name);
            }
            Collections.addAll(q, ic.itfs);
        }
        for (var e : abstracts.entrySet()) {
            String k = e.getKey();
            if (concrete.containsKey(k) || defaults.containsKey(k)) continue;
            A.add(e.getValue() + "." + k + "\t" + c.name + "\t" + c.source + "\t" + (classes.get(e.getValue()).mod ? "mod" : "platform"));
        }
    }

    static String originType(AbstractInsnNode src, MethodNode m) {
        if (src instanceof InvokeDynamicInsnNode indy) return indy.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory") ? Type.getReturnType(indy.desc).getInternalName() : null;
        if (src instanceof MethodInsnNode mi) { Type t = Type.getReturnType(mi.desc); return t.getSort() == Type.OBJECT ? t.getInternalName() : null; }
        if (src instanceof FieldInsnNode fi && (src.getOpcode() == Opcodes.GETFIELD || src.getOpcode() == Opcodes.GETSTATIC)) { Type t = Type.getType(fi.desc); return t.getSort() == Type.OBJECT ? t.getInternalName() : null; }
        if (src instanceof TypeInsnNode ti && src.getOpcode() == Opcodes.CHECKCAST && !ti.desc.startsWith("[")) return ti.desc;
        if (src instanceof VarInsnNode vi && src.getOpcode() == Opcodes.ALOAD) {
            boolean stat = (m.access & Opcodes.ACC_STATIC) != 0;
            int slot = stat ? 0 : 1;
            for (Type t : Type.getArgumentTypes(m.desc)) {
                if (slot == vi.var) {
                    for (AbstractInsnNode x : m.instructions) if (x instanceof VarInsnNode st && st.getOpcode() == Opcodes.ASTORE && st.var == vi.var) return null;
                    return t.getSort() == Type.OBJECT ? t.getInternalName() : null;
                }
                slot += t.getSize();
            }
        }
        return null;
    }
    static boolean finalish(String n) { return false; }
    static final Map<String, Boolean> together = new ConcurrentHashMap<>();
    /** Whether any known class implements both types (then an interface-typed value may legally be passed as the other). */
    static boolean implementedTogether(String a, String b) {
        return together.computeIfAbsent(a + "|" + b, k -> {
            for (C c : classes.values()) { Set<String> s = supertypes(c.name); if (s.contains(a) && s.contains(b)) return true; }
            return false;
        });
    }

    /** A lambda value that reaches a method argument, field or return whose declared type it does not implement. */
    static void checkLambdaFlow(C c, ClassNode node, MethodNode m, List<String> out) {
        Frame<SourceValue>[] frames;
        try { frames = new Analyzer<>(new SourceInterpreter()).analyze(node.name, m); } catch (AnalyzerException e) { return; }
        AbstractInsnNode[] insns = m.instructions.toArray();
        for (int i = 0; i < insns.length; i++) {
            Frame<SourceValue> f = frames[i];
            if (f == null) continue;
            AbstractInsnNode in = insns[i];
            List<String[]> sinks = new ArrayList<>(); // {expected type, stack depth from top}
            if (in instanceof MethodInsnNode mi) {
                Type[] args = Type.getArgumentTypes(mi.desc);
                for (int k = 0; k < args.length; k++) if (args[k].getSort() == Type.OBJECT) sinks.add(new String[] {args[k].getInternalName(), String.valueOf(args.length - 1 - k), mi.owner + "." + mi.name});
            } else if (in instanceof FieldInsnNode fi && (in.getOpcode() == Opcodes.PUTFIELD || in.getOpcode() == Opcodes.PUTSTATIC)) {
                Type t = Type.getType(fi.desc);
                if (t.getSort() == Type.OBJECT) sinks.add(new String[] {t.getInternalName(), "0", fi.owner + "." + fi.name});
            } else if (in.getOpcode() == Opcodes.ARETURN) {
                Type t = Type.getReturnType(m.desc);
                if (t.getSort() == Type.OBJECT) sinks.add(new String[] {t.getInternalName(), "0", "return"});
            }
            for (String[] s : sinks) {
                int depth = Integer.parseInt(s[1]);
                if (f.getStackSize() <= depth) continue;
                SourceValue v = f.getStack(f.getStackSize() - 1 - depth);
                for (AbstractInsnNode src : v.insns) {
                    String made = originType(src, m), how = src instanceof InvokeDynamicInsnNode ? "lambda" : src instanceof VarInsnNode ? "parameter" : src instanceof MethodInsnNode ? "result" : src instanceof FieldInsnNode ? "field" : "cast";
                    if (made == null || made.equals(s[0])) continue;
                    C mc = classes.get(made), ec = classes.get(s[0]);
                    // a value typed as one interface reaching a slot of another: the verifier lets it through, the call fails (IncompatibleClassChangeError)
                    if (mc == null || ec == null || (ec.access & Opcodes.ACC_INTERFACE) == 0) continue;
                    // a value of a non-final declared type may be an object of a subtype that implements both (generic intersection bounds compile without a cast)
                    if (!how.equals("lambda") && (mc.access & Opcodes.ACC_FINAL) == 0 && implementedTogether(made, s[0])) continue;
                    Boolean ok = assignable(s[0], made);
                    if (Boolean.FALSE.equals(ok)) out.add(how + "\t" + made + " -> " + s[0] + "\t" + s[2] + "\t" + c.name + "." + m.name + "\t" + c.source);
                }
            }
        }
    }
}
