package org.kylepitcock.legacyconnector.loader.transform;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;

/**
 * The Minecraft 1.20.1 to 1.21.1 migration tables ({@code legacyconnector/forward/1.20.1/mc-*.tsv}, formats in each file's header):
 * <ul>
 *   <li>{@code mc-classes.tsv}: class renames;</li>
 *   <li>{@code mc-members.tsv}: method and field renames;</li>
 *   <li>{@code mc-calls.tsv}: calls (and constructors) redirected to a static helper in {@link #HELPER_PACKAGE};</li>
 *   <li>{@code mc-fields.tsv}: static fields whose name or type changed;</li>
 *   <li>{@code mc-bridges.tsv}: methods a mod overrides whose signature changed (bridge method generation);</li>
 *   <li>{@code mc-defaults.tsv}: methods 1.21.1 declares abstract that a 1.20.1 class never had to write (a static helper answers them).</li>
 * </ul>
 */
public final class Mc1201Tables {
    /** The stage whose tables this engine instance reads (stage D, 1.20.1 to 1.21.1, until more stages are enabled). */
    static final ForwardStage STAGE = ForwardStage.D_1201;
    static final String HELPER_PACKAGE = STAGE.helperPackage();

    /** A call redirected to {@code helper.helperName helperDesc} (the receiver is the first parameter of an instance method). */
    record Call(String owner, String name, String desc, String helper, String helperName, String helperDesc) {}
    // helperDesc null: derived at the call site (receiver first for instance calls, the constructed object returned for constructors)

    /** A static field read: {@code GETSTATIC owner.newName:newDesc}, then {@code post}: none, {@code value} (Holder.value + cast) or a helper method. */
    record Field(String owner, String name, String desc, String newName, String newDesc, String post) {}

    /** A changed override; argument tokens: index into the new parameters, {@code this}, {@code Helper.method@index}, or {@code Helper.method@this}. */
    record Bridge(String owner, String oldName, String oldDesc, String newName, String newDesc, List<String> args, String ret, int remember) {}

    /**
     * A method 1.21.1 declares abstract in {@code owner} (or no longer implements there) that a 1.20.1 subclass never wrote: concrete classes get it,
     * answered by {@code helper} (static, receiver as Object first, then the parameters). {@code requires}: a method ({@code name+desc}) the class or a
     * mod ancestor must declare for the default to apply (the helper calls it), or null.
     */
    record Default(String owner, String name, String desc, String helper, String requires) {}

    final Map<String, String> classes = new HashMap<>();
    /** key: owner.name+desc (desc "*" for any) to the new name. */
    final Map<String, String> members = new HashMap<>();
    final Map<String, Call> calls = new HashMap<>();
    final Map<String, Field> fields = new HashMap<>();
    final List<Bridge> bridges = new ArrayList<>();
    final List<Default> defaults = new ArrayList<>();
    /** Overrides of methods that became final in 1.21.1: owner, name, descriptor, new name ({@code -}: no replacement, the override is disabled). */
    final List<String[]> overrides = new ArrayList<>();
    /** lib-lambdas.tsv: functional interface + sam name + old descriptor to its row (interface, sam, old descriptor, new descriptor, converters). */
    final java.util.Map<String, String[]> lambdas = new java.util.HashMap<>();

    private Map<String, Call> specialByDesc;

    /** The {@code @special} (super call) rule for a method name and descriptor whatever its owner, if exactly one owner has one; else null. */
    synchronized Call specialRuleFor(String name, String desc) {
        if (specialByDesc == null) {
            Map<String, Call> m = new HashMap<>();
            Set<String> ambiguous = new HashSet<>();
            for (Map.Entry<String, Call> e : calls.entrySet()) {
                String k = e.getKey();
                if (!k.endsWith("@special") || e.getValue().helper().startsWith("=")) continue;
                String key = k.substring(k.indexOf('.') + 1, k.length() - "@special".length());
                if (m.putIfAbsent(key, e.getValue()) != null) ambiguous.add(key);
            }
            for (String a : ambiguous) m.remove(a);
            specialByDesc = m;
        }
        return specialByDesc.get(name + desc);
    }

    private Set<String> watched;

    /** Names of methods the tables mention (calls, overrides and bridges): what another jar's class must say about itself so subclasses can be judged. */
    synchronized Set<String> watchedMethodNames() {
        if (watched != null) return watched;
        Set<String> out = new HashSet<>();
        for (String k : calls.keySet()) {
            int dot = k.indexOf('.');
            int paren = k.indexOf('(');
            if (dot > 0 && paren > dot) out.add(k.substring(dot + 1, paren));
        }
        for (Bridge b : bridges) {
            out.add(b.oldName());
            out.add(b.newName());
        }
        for (String[] o : overrides) out.add(o[1]);
        // Forge's Event members (forge-call-rewrites "@event." rules): a peer event class that declares one keeps its own (ForgeApiRewrites1201)
        out.addAll(java.util.List.of("setCanceled", "isCanceled", "isCancelable", "setResult", "getResult", "hasResult", "getPhase"));
        return watched = out;
    }

    private static volatile Mc1201Tables instance;
    /** Package roots (internal names, trailing slash) of libraries whose 1.20.1 jar is translated as the fallback: their {@code lib-*.tsv} rows are off. */
    private static volatile Set<String> fallbackRoots = Set.of();

    /**
     * The 1.20.1 build of a library (GeckoLib 4.8) that the pack carries instead of the native 1.21.1 one is the API its callers link against: the
     * {@code lib-*.tsv} rows that reshape calls to the NATIVE build's API (GeckoLib 4.9) must not apply to it or to the mods calling it, or those
     * call sites would reference members the jar does not have. Set once per launch by the locator, before any jar is translated.
     */
    public static synchronized void setFallbackRoots(Set<String> roots) {
        if (roots.equals(fallbackRoots)) return;
        fallbackRoots = Set.copyOf(roots);
        instance = null;
        bySource.clear();
    }

    public static String fallbackRootsKey() {
        return new java.util.TreeSet<>(fallbackRoots).toString();
    }

    /** True when the class belongs to a library this launch translates as the fallback (its own API stands; no reshaping to the native build). */
    static boolean ofFallbackLibrary(String name) {
        if (name.startsWith("L")) name = name.substring(1);
        for (String r : fallbackRoots) if (name.startsWith(r)) return true;
        return false;
    }

    static Mc1201Tables get() {
        Mc1201Tables t = instance;
        if (t == null) {
            synchronized (Mc1201Tables.class) {
                if ((t = instance) == null) instance = t = loadChain(ForwardStage.chainFrom(ForwardStage.sourceVersion()));
            }
        }
        return t;
    }

    private static final Map<String, Mc1201Tables> bySource = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The tables of the chain a jar of {@code source} goes through ({@link ForwardStage#chainFrom}): stage D alone for 1.20.1, stage C then D for 1.19.2.
     * The default source ({@code gap.source}, 1.20.1 in the game) is {@link #get()}.
     */
    static Mc1201Tables forSource(String source) {
        if (source.equals(ForwardStage.sourceVersion())) return get();
        return bySource.computeIfAbsent(source, v -> loadChain(ForwardStage.chainFrom(v)));
    }

    static Mc1201Tables load() {
        return load(STAGE);
    }

    /**
     * The tables of a chain of stages (oldest first), for a jar that goes through several of them. The jar is renamed in one pass to the host's names
     * and every rule is then matched against those final names, so the stages' rules are merged as if they ran in order:
     * <ul>
     *   <li>class renames are composed (a rename of stage 1 followed by a rename of stage 2 is one row);</li>
     *   <li>member renames are composed the same way (stage 1 renames {@code a} to {@code b}, stage 2 renames {@code b} to {@code c}: {@code a -> c}), and
     *       a later stage's row for a class that an earlier stage renamed also answers under the old class name;</li>
     *   <li>calls, static fields and lambda rows: an EARLIER stage's row wins on the same key (it rewrites the call before the later stage would see it);
     *       rows are keyed by the final names, like stage D's;</li>
     *   <li>bridges and final-method overrides of all stages apply.</li>
     * </ul>
     * One stage: its own tables, untouched.
     */
    static Mc1201Tables loadChain(List<ForwardStage> chain) {
        if (chain.size() == 1) return load(chain.get(0));
        Mc1201Tables t = new Mc1201Tables();
        List<Map<String, String>> classMaps = new ArrayList<>();
        List<Mc1201Tables> stages = new ArrayList<>();
        for (ForwardStage s : chain) {
            Mc1201Tables one = load(s);
            stages.add(one);
            classMaps.add(one.classes);
            for (var e : one.calls.entrySet()) t.calls.putIfAbsent(e.getKey(), e.getValue());
            for (var e : one.fields.entrySet()) t.fields.putIfAbsent(e.getKey(), e.getValue());
            for (var e : one.lambdas.entrySet()) t.lambdas.putIfAbsent(e.getKey(), e.getValue());
            t.bridges.addAll(one.bridges);
            t.defaults.addAll(one.defaults);
            t.overrides.addAll(one.overrides);
        }
        t.classes.putAll(ForwardStage.composeRenames(classMaps));
        t.members.putAll(composeMembers(stages));
        return t;
    }

    /** Member renames of consecutive stages as one map (see {@link #loadChain}); keys {@code owner.name+desc} in each stage's source names. */
    static Map<String, String> composeMembers(List<Mc1201Tables> stages) {
        Map<String, String> out = new HashMap<>();
        for (int i = 0; i < stages.size(); i++) {
            Mc1201Tables st = stages.get(i);
            for (var e : st.members.entrySet()) {
                String key = e.getKey();
                int dot = key.indexOf('.');
                String owner = key.substring(0, dot);
                String rest = key.substring(dot + 1);
                int descAt = 0;
                while (descAt < rest.length() && "(:*".indexOf(rest.charAt(descAt)) < 0) descAt++;
                String desc = rest.substring(descAt);
                String renamed = e.getValue();
                String at = owner;
                for (int j = i + 1; j < stages.size(); j++) {
                    at = st.classes.getOrDefault(at, at);
                    Mc1201Tables later = stages.get(j);
                    String next = later.members.get(at + "." + renamed + desc);
                    if (next == null) next = later.members.get(at + "." + renamed + (desc.startsWith(":") ? ":*" : "*"));
                    if (next != null) renamed = next;
                    st = later;
                }
                out.putIfAbsent(key, renamed);
            }
            // a later stage's row for a class an earlier stage renamed: also under the earlier name (the jar names the class by it until it is remapped)
            if (i > 0) {
                Map<String, String> back = new HashMap<>();
                for (int k = 0; k < i; k++) for (var c : stages.get(k).classes.entrySet()) back.putIfAbsent(c.getValue(), c.getKey());
                for (var e : stages.get(i).members.entrySet()) {
                    String key = e.getKey();
                    String owner = key.substring(0, key.indexOf('.'));
                    String old = back.get(owner);
                    if (old != null) out.putIfAbsent(old + key.substring(owner.length()), e.getValue());
                }
            }
        }
        return out;
    }

    /** The tables of one stage (engine entry point: the stage is the only thing that differs between 1.20.1 and later stages). */
    static Mc1201Tables load(ForwardStage stage) {
        Mc1201Tables t = new Mc1201Tables();
        // a hand row wins over a generated row for the same class, wherever it stands in the file (the generated rows are re-emitted below the hand ones)
        java.util.Set<String> handClasses = new java.util.HashSet<>();
        for (String[] f : rows(stage, "mc-classes.tsv", 2)) {
            boolean generated = f.length > 2 && f[2].equals("gen");
            if (generated && handClasses.contains(f[0])) continue;
            t.classes.put(f[0], f[1]);
            if (!generated) handClasses.add(f[0]);
        }
        for (String[] f : rows(stage, "mc-members.tsv", 4)) t.members.put(f[0] + "." + f[1] + f[2], f[3]);
        for (String[] f : rows(stage, "mc-calls.tsv", 5)) {
            String helper = f[3].contains("/") || f[3].startsWith("=") ? f[3] : stage.helperPackage() + f[3];
            String hdesc = f.length > 5 && !f[5].equals("-") ? f[5] : null;
            t.calls.put(f[0] + "." + f[1] + f[2], new Call(f[0], f[1], f[2], helper, f[4], hdesc));
        }
        for (String[] f : rows(stage, "mc-fields.tsv", 6)) t.fields.put(f[0] + "." + f[1] + ":" + f[2], new Field(f[0], f[1], f[2], f[3], f[4], f[5]));
        t.overrides.addAll(rows(stage, "mc-overrides.tsv", 4));
        for (String[] f : rows(stage, "lib-lambdas.tsv", 4)) if (!ofFallbackLibrary(f[0])) t.lambdas.put(f[0] + "." + f[1] + f[2], f);
        for (String[] f : rows(stage, "mc-bridges.tsv", 8)) {
            List<String> args = f[5].equals("-") ? List.of() : List.of(f[5].split(","));
            t.bridges.add(new Bridge(f[0], f[1], f[2], f[3], f[4], args, f[6].equals("-") ? null : f[6], f[7].equals("-") ? -1 : Integer.parseInt(f[7])));
        }
        for (String[] f : rows(stage, "mc-defaults.tsv", 4)) {
            t.defaults.add(new Default(f[0], f[1], f[2], f[3], f.length > 4 && !f[4].equals("-") ? f[4] : null));
        }
        return t;
    }

    /** Old method {@code name+desc} to the owners of the call rules that send its calls, super calls included, to a static helper. */
    private java.util.Map<String, java.util.Set<String>> superRisk;

    /**
     * True when a bridge exists for the old method {@code name+desc} and a call rule of a related owner sends calls of it (super calls included) to a
     * static helper: the helper calls the 1.21.1 method virtually, which the bridge answers with the old method again, so super calls need to be marked
     * ({@code SuperCalls}). The owner matters: one stage's BlockEntity.save(tag) row says nothing about another stage's SavedData.save(tag) bridge, and
     * an owner whose super calls an in-place {@code @special} row rewrites never reaches the helper with one.
     */
    boolean superCallNeedsMark(String owner, String name, String desc, Mc1201Hierarchy h) {
        if (superRisk == null) {
            java.util.Set<String> inPlaceSuper = new java.util.HashSet<>();
            for (var e : calls.entrySet()) {
                if (e.getKey().endsWith("@special") && e.getValue().helper().startsWith("=")) inPlaceSuper.add(e.getValue().owner() + "." + e.getValue().name()
                        + e.getValue().desc().substring(0, e.getValue().desc().length() - "@special".length()));
            }
            java.util.Set<String> bridged = new java.util.HashSet<>();
            for (Bridge b : bridges) bridged.add(b.oldName() + b.oldDesc());
            java.util.Map<String, java.util.Set<String>> out = new java.util.HashMap<>();
            for (var e : calls.entrySet()) {
                Call r = e.getValue();
                if (e.getKey().endsWith("@special") || r.helper().startsWith("=")) continue;
                String key = r.name() + r.desc().replace("@virtual", "").replace("@native", "");
                if (bridged.contains(key) && !inPlaceSuper.contains(r.owner() + "." + key)) out.computeIfAbsent(key, k -> new java.util.HashSet<>()).add(r.owner());
            }
            superRisk = out;
        }
        java.util.Set<String> owners = superRisk.get(name + desc);
        if (owners == null) return false;
        for (String o : owners) if (o.equals(owner) || h.isSubclassOf(owner, o) || h.isSubclassOf(o, owner)) return true;
        return false;
    }

    /**
     * The 1.21.1 name of a method or field (owner in the 1.20.1 class name, name already Mojang's). A field is looked up with ":" and its descriptor,
     * a method with its descriptor; the descriptor {@code *} (fields {@code :*}) matches any.
     */
    String renamedMember(String owner, String name, String desc) {
        if (members.isEmpty()) return name;
        String r = members.get(owner + "." + name + desc);
        if (r == null) r = members.get(owner + "." + name + (desc.startsWith(":") ? ":*" : "*"));
        // a bare name (an @Accessor's explicit value: no descriptor) may name a field
        if (r == null && desc.equals("*")) r = members.get(owner + "." + name + ":*");
        return r != null ? r : name;
    }

    /** The rows of {@code mc-X.tsv} followed by those of {@code lib-X.tsv} (the 1.20.1 library bridges: same formats, kept in their own files). */
    private static List<String[]> rows(ForwardStage stage, String file, int min) {
        List<String[]> out = rows1(stage, file, min);
        if (file.startsWith("mc-")) {
            for (String[] f : rows1(stage, "lib-" + file.substring(3), min)) {
                if (!fallbackRoots.isEmpty() && (ofFallbackLibrary(f[0]) || file.equals("mc-classes.tsv") && ofFallbackLibrary(f[1]))) continue;
                out.add(f);
            }
        }
        return out;
    }

    private static List<String[]> rows1(ForwardStage stage, String file, int min) {
        List<String[]> out = new ArrayList<>();
        try (InputStream in = stage.open(file)) {
            if (in == null) return out;
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String l = r.readLine(); l != null; l = r.readLine()) {
                if (l.isBlank() || l.startsWith("#")) continue;
                String[] f = l.strip().split("\t", -1);
                if (f.length < min) throw new IllegalStateException("Corrupt row in " + file + ": " + l);
                out.add(f);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Corrupt table " + file, e);
        }
        return out;
    }
}
