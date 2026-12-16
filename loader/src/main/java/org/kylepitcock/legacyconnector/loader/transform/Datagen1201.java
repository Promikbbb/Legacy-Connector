package org.kylepitcock.legacyconnector.loader.transform;

import org.kylepitcock.legacyconnector.loader.LoaderFlags;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.MultiANewArrayInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Data generation code of a Forge 1.20.1 mod is dead code in a running pack: {@code runData} never runs there, and the data it would write is already in the jar.
 * 1.21.1 changed the datagen API completely (RecipeOutput instead of FinishedRecipe, Criterion instead of CriterionTriggerInstance, registry lookups in the
 * providers), so keeping the code only produces unresolved references. This pass takes it out of the translated classes:
 * <ul>
 *   <li>a class that is a data provider (extends or implements a {@code net.minecraft.data}, model-generator or NeoForge data class, or a jar class that already is
 *       one, or is nested in one) becomes an empty shell: no fields, no interfaces but the jar's own shells, constructors that do nothing (a registration may build one, as Registrate's
 *       {@code blockstate(new Gen()::generate)} does, and only data generation calls it; a shell under another class of the jar throws, it has no plain super
 *       constructor to call);</li>
 *   <li>a method reference to an instance method of a shell (gone with the shell's methods) points to a generated method of the referring class that does nothing;</li>
 *   <li>a method of any other class that takes a {@code GatherDataEvent}, or whose body uses only-datagen classes (recipe/advancement builders, providers), keeps its
 *       signature and returns the default value.</li>
 * </ul>
 * Nothing in a running game calls these; the jar's own resources (data pack JSON) are untouched.
 *
 * <p>Except a provider that run-time code builds: GTCEu's KubeJS plugin constructs a {@code RuntimeBlockStateProvider} in its static initializer and
 * generates block-state JSON into a run-time resource pack with it. Such a class (a {@code NEW} or constructor reference from a method that is not data
 * generation itself: a class initializer or constructor, or a method whose descriptor names no data generation type nor {@code GatherDataEvent}), and its
 * super classes and interfaces, keep their code (see {@link #runtimeConstructed}); the super chain may reach another jar (Registrate's
 * {@code RegistrateBlockstateProvider}), which is asked of the whole mod set ({@code keepAlso}, {@link RuntimeProviders1201}). Nothing else is kept: a pack in
 * which no run-time code builds a provider shells it as before. A kept class that does not link in 1.21.1 falls back to a shell ({@link #fallback}).
 */
final class Datagen1201 {
    private Datagen1201() {}

    /** Result counters. */
    static final class Stats {
        int classes;
        int methods;
        /** Data generation classes kept with their code because run-time code builds them, or a kept class extends them. */
        final Set<String> kept = new java.util.TreeSet<>();
        /** The classes made shells. */
        final Set<String> shells = new HashSet<>();
        /** Methods emptied as data generation code ({@code owner.name+desc}). */
        final Set<String> emptied = new HashSet<>();

        @Override
        public String toString() {
            return classes + " datagen class(es) emptied, " + methods + " datagen method(s) emptied";
        }
    }

    private static final String[] DATAGEN_PREFIXES = {
            "net/minecraft/data/recipes/", "net/minecraft/data/loot/", "net/minecraft/data/advancements/", "net/minecraft/data/models/",
            "net/minecraft/data/tags/", "net/minecraft/data/info/", "net/minecraft/data/structures/", "net/minecraft/data/registries/",
            "net/neoforged/neoforge/client/model/generators/", "net/neoforged/neoforge/common/data/", "net/neoforged/neoforge/data/",
    };
    private static final String DATAGEN_LOADER = "net/neoforged/neoforge/data/loading/DatagenModLoader";
    private static final Set<String> DATAGEN_CLASSES = Set.of(
            "net/minecraft/data/DataProvider", "net/minecraft/data/DataGenerator", "net/minecraft/data/CachedOutput", "net/minecraft/data/HashCache",
            "net/minecraft/data/PackOutput", "net/minecraft/data/PackOutput$Target", "net/minecraft/data/BlockFamilies", "net/minecraft/data/BlockFamily",
            "net/minecraft/data/BlockFamily$Variant", "net/minecraft/advancements/Advancement$Builder", "net/minecraft/advancements/AdvancementHolder$Builder", "net/minecraft/data/worldgen/BootstapContext",
            "net/minecraft/data/worldgen/BootstrapContext", "net/minecraft/world/level/storage/loot/LootDataId");

    /** Other mods' data generation classes by name (library providers, a package called datagen, record builders). */
    private static final java.util.regex.Pattern DATAGEN_NAME = java.util.regex.Pattern.compile(
            "(?i).*/datagens?/.*|.*(RecipeProvider|LootTableProvider|LootSubProvider|BlockLootTables|TagsProvider|LanguageProvider|ItemModelProvider|BlockStateProvider|RecipeBuilder|AdvancementProvider|SoundDefinitionsProvider|ParticleDescriptionProvider)([$].*)?$");

    /** The verdict by name is a pure function of the name and is asked for every instruction owner of every method (a regex each): answered once per name. */
    private static final java.util.concurrent.ConcurrentHashMap<String, Boolean> NAME_VERDICTS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<String, Boolean> ROLE_VERDICTS = new java.util.concurrent.ConcurrentHashMap<>();

    /** A class of a vanilla or NeoForge data generation package ({@link #DATAGEN_PREFIXES}). */
    static boolean datagenPrefix(String owner) {
        if (plainFunctionType(owner) || runtimeJsonBuilder(owner)) return false;
        for (String p : DATAGEN_PREFIXES) if (owner.startsWith(p)) return true;
        return false;
    }

    /**
     * {@code PropertyDispatch}'s {@code TriFunction}/{@code QuadFunction}/{@code PentaFunction} live in a model generation package but are plain functional
     * interfaces that mods reuse in run-time code (a block's sound type computed through a {@code QuadFunction} of its state, level, position and entity):
     * a method taking one is not data generation, and emptying it made the block answer a null sound type (a crash when the block broke).
     */
    static boolean plainFunctionType(String owner) {
        return owner.startsWith("net/minecraft/data/models/blockstates/PropertyDispatch$") && owner.endsWith("Function");
    }

    /**
     * Vanilla's model and block-state JSON builders ({@code net.minecraft.data.models.model}: {@code DelegatedModel}, {@code ModelTemplate(s)},
     * {@code TextureMapping}, {@code ModelLocationUtils}; {@code net.minecraft.data.models.blockstates}: {@code MultiVariantGenerator}, {@code Variant},
     * {@code PropertyDispatch}, {@code MultiPartGenerator}) are values that only build JSON; 1.21.1 still has them with the same members. Mods use them at
     * run time to fill a resource pack they generate in memory: GTCEu builds every material block's and item's model and block state with them when the
     * models reload (emptied as data generation, its pack stayed empty and thousands of blocks and items had no model). Using them is not data
     * generation; a provider that builds JSON with them is still one by its own class.
     */
    static boolean runtimeJsonBuilder(String owner) {
        return owner.startsWith("net/minecraft/data/models/model/") || owner.startsWith("net/minecraft/data/models/blockstates/");
    }

    /** The static JSON helpers of vanilla's model generators ({@code BlockModelGenerators.createSimpleBlock}): run-time usable like the builders above. */
    private static boolean runtimeJsonHelper(MethodInsnNode call) {
        return call.getOpcode() == Opcodes.INVOKESTATIC
                && (call.owner.equals("net/minecraft/data/models/BlockModelGenerators") || call.owner.equals("net/minecraft/data/models/ItemModelGenerators"));
    }

    private static boolean datagenName(String owner) {
        if (owner == null) return false;
        Boolean known = NAME_VERDICTS.get(owner);
        if (known == null) {
            known = datagenNameUncached(owner);
            NAME_VERDICTS.put(owner, known);
        }
        return known;
    }

    private static boolean datagenRole(String owner) {
        Boolean known = ROLE_VERDICTS.get(owner);
        if (known == null) {
            known = DATAGEN_ROLE.matcher(owner.substring(owner.lastIndexOf('/') + 1)).matches();
            ROLE_VERDICTS.put(owner, known);
        }
        return known;
    }

    private static final java.util.concurrent.ConcurrentHashMap<String, Boolean> PATTERN_VERDICTS = new java.util.concurrent.ConcurrentHashMap<>();

    private static boolean nameMatches(String name) {
        Boolean known = PATTERN_VERDICTS.get(name);
        if (known == null) {
            known = DATAGEN_NAME.matcher(name).matches();
            PATTERN_VERDICTS.put(name, known);
        }
        return known;
    }

    private static boolean datagenNameUncached(String owner) {
        // the world generation "BlockStateProvider" (stateproviders) shares its name with the model data provider
        if (owner.startsWith("net/minecraft/world/level/levelgen/")) return false;
        if (DATAGEN_CLASSES.contains(owner)) return true;
        if (plainFunctionType(owner) || runtimeJsonBuilder(owner)) return false;
        if (runtimeClassOfBuilder(owner)) return false;
        if (nameMatches(owner)) return !runtimeTypeOfABuilder(owner);
        for (String p : DATAGEN_PREFIXES) if (owner.startsWith(p)) return true;
        return false;
    }

    /** The simple name of a class nested in a data generation class that is itself data generation code (a builder's result, an anonymous class). */
    private static final java.util.regex.Pattern NESTED_DATAGEN = java.util.regex.Pattern.compile("(?i)\\d+|.*(Result|Finished|Provider|Builder|Generator|Datagen|Output|Json).*");

    /**
     * A class of another jar nested in a class that is data generation by its name, whose own name says it is not (Create's
     * {@code ProcessingRecipeBuilder$ProcessingRecipeFactory} and {@code $ProcessingRecipeParams}: the factory and parameters Create's recipe serializers take at
     * run time, so an add-on's serializer constructor taking the factory is run-time code and must stay). A class in a datagen package is not one.
     */
    private static boolean runtimeTypeOfABuilder(String owner) {
        int d = owner.lastIndexOf('$');
        if (d < 0 || owner.toLowerCase(java.util.Locale.ROOT).matches(".*/datagens?/.*")) return false;
        return !NESTED_DATAGEN.matcher(owner.substring(d + 1)).matches();
    }

    /** Applies the pass to all classes of a jar. */
    static Stats apply(List<ClassNode> nodes) {
        return apply(nodes, s -> false);
    }

    /**
     * {@code peerSuper}: super classes of another mod jar a shell keeps (that jar's own pass made a shell of a provider base too, and it keeps its type, as
     * Registrate's {@code RegistrateBlockstateProvider implements RegistrateProvider}): a lambda that builds the provider still type-checks (GTCEu's
     * {@code GregTechDatagen}, run at run time, failed with LambdaConversionException when its {@code GTBlockstateProvider} shell extended Object).
     */
    static Stats apply(List<ClassNode> nodes, java.util.function.Predicate<String> peerSuper) {
        return apply(nodes, peerSuper, s -> false);
    }

    /** {@code keepAlso}: data generation classes of this jar that the mod set keeps (run-time code of another jar builds a subclass; {@link RuntimeProviders1201#keep}). */
    static Stats apply(List<ClassNode> nodes, java.util.function.Predicate<String> peerSuper, java.util.function.Predicate<String> keepAlso) {
        return apply(nodes, peerSuper, keepAlso, name -> false);
    }

    /**
     * {@code levelgenOutside} answers whether a class outside the jar (another jar of the set, the game) is or extends a world generation class
     * ({@code net/minecraft/world/level/levelgen/}), for a class of the jar whose super class lives there: such a class is run-time world generation.
     */
    static Stats apply(List<ClassNode> nodes, java.util.function.Predicate<String> peerSuper, java.util.function.Predicate<String> keepAlso,
            java.util.function.Predicate<String> levelgenOutside) {
        LEVELGEN_OUTSIDE.set(levelgenOutside);
        try {
            return applyWith(nodes, peerSuper, keepAlso);
        } finally {
            LEVELGEN_OUTSIDE.remove();
        }
    }

    /** For {@link #isDatagenClass}: the current {@code apply}'s answer for classes outside the jar (none outside an {@code apply}). */
    private static final ThreadLocal<java.util.function.Predicate<String>> LEVELGEN_OUTSIDE = ThreadLocal.withInitial(() -> name -> false);

    private static Stats applyWith(List<ClassNode> nodes, java.util.function.Predicate<String> peerSuper, java.util.function.Predicate<String> keepAlso) {
        Stats stats = new Stats();
        if (LoaderFlags.KEEP_DATAGEN.on()) return stats; // diagnostics: measure the unresolved references with the datagen code in place
        Map<String, ClassNode> byName = new java.util.HashMap<>();
        for (ClassNode n : nodes) byName.put(n.name, n);
        Set<String> candidates = datagenClasses(nodes, byName, Set.of());
        Set<String> keep = new HashSet<>();
        VIEW.set(new JarView(byName.keySet(), candidates));
        try {
            for (String c : runtimeConstructed(nodes, candidates)) if (byName.containsKey(c)) keep.add(c);
        } finally {
            VIEW.remove();
        }
        for (String c : candidates) if (!keep.contains(c) && keepAlso.test(c)) keep.add(c);
        keep = expandKept(keep, byName, candidates, null);
        Set<String> datagen = keep.isEmpty() ? candidates : datagenClasses(nodes, byName, keep);
        stats.kept.addAll(keep);
        stats.shells.addAll(datagen);
        Set<String> spared = keep.isEmpty() ? Set.of() : sparedMethods(nodes, byName, keep, datagen);
        VIEW.set(new JarView(byName.keySet(), datagen));
        try {
        for (ClassNode n : nodes) {
            if (datagen.contains(n.name)) {
                shell(n, byName.keySet(), datagen, peerSuper);
                stats.classes++;
            }
            // the code of a kept class, and of the classes nested in it, runs: it stays as written (references to shells are still retargeted)
            if (!keptOrNested(n.name, keep)) for (MethodNode m : n.methods) {
                // a method the kept code calls (directly or through other such methods) runs too
                if (spared.contains(n.name + "." + m.name + m.desc)) continue;
                if (emptyIfDatagen(n, m, byName, datagen)) {
                    stats.methods++;
                    stats.emptied.add(n.name + "." + m.name + m.desc);
                }
            }
            if (!datagen.contains(n.name)) stats.methods += retargetShellReferences(n, datagen);
            if (!datagen.contains(n.name) && !keptOrNested(n.name, keep)) {
                // abstract methods that only datagen implementations override
                int before = n.methods.size();
                n.methods.removeIf(m -> (m.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0 && !m.name.equals("<init>") && descriptorUsesDatagen(m.desc));
                stats.methods += before - n.methods.size();
            }
        }
        } finally {
            VIEW.remove();
        }
        return stats;
    }

    /** The jar's data generation classes (fixed point of {@link #isDatagenClass}); a class in {@code keep} never is one. */
    private static Set<String> datagenClasses(List<ClassNode> nodes, Map<String, ClassNode> byName, Set<String> keep) {
        Set<String> datagen = new HashSet<>();
        boolean changed = true;
        while (changed) {
            changed = false;
            for (ClassNode n : nodes) {
                if (datagen.contains(n.name) || keptOrNested(n.name, keep) || (n.access & Opcodes.ACC_ENUM) != 0) continue;
                if (isDatagenClass(n, datagen, byName)) {
                    datagen.add(n.name);
                    changed = true;
                }
            }
        }
        return datagen;
    }

    /** A class nested (at any depth) in one of {@code outer}. */
    private static boolean nestedIn(String name, Set<String> outer) {
        for (int d = name.lastIndexOf('$'); d > 0; d = name.lastIndexOf('$', d - 1)) if (outer.contains(name.substring(0, d))) return true;
        return false;
    }

    /**
     * A method of a kept class that does not link in 1.21.1 (it holds stand-ins): its body is replaced by the default answer, as a data generation
     * method of a normal class is (the receiver for a builder step returning its own type), so the class still constructs and the rest of it runs.
     */
    static void emptyUnlinked(ClassNode owner, MethodNode m) {
        m.instructions.clear();
        m.tryCatchBlocks = new ArrayList<>();
        m.localVariables = null;
        m.visibleLocalVariableAnnotations = null;
        m.invisibleLocalVariableAnnotations = null;
        Type ret = Type.getReturnType(m.desc);
        switch (ret.getSort()) {
            case Type.VOID -> m.instructions.add(new InsnNode(Opcodes.RETURN));
            case Type.LONG -> { m.instructions.add(new InsnNode(Opcodes.LCONST_0)); m.instructions.add(new InsnNode(Opcodes.LRETURN)); }
            case Type.FLOAT -> { m.instructions.add(new InsnNode(Opcodes.FCONST_0)); m.instructions.add(new InsnNode(Opcodes.FRETURN)); }
            case Type.DOUBLE -> { m.instructions.add(new InsnNode(Opcodes.DCONST_0)); m.instructions.add(new InsnNode(Opcodes.DRETURN)); }
            case Type.OBJECT, Type.ARRAY -> {
                boolean self = (m.access & Opcodes.ACC_STATIC) == 0 && ret.getSort() == Type.OBJECT && ret.getInternalName().equals(owner.name);
                m.instructions.add(self ? new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0) : new InsnNode(Opcodes.ACONST_NULL));
                m.instructions.add(new InsnNode(Opcodes.ARETURN));
            }
            default -> { m.instructions.add(new InsnNode(Opcodes.ICONST_0)); m.instructions.add(new InsnNode(Opcodes.IRETURN)); }
        }
        m.maxStack = 2;
    }

    static boolean keptOrNested(String name, Set<String> keep) {
        if (keep.isEmpty()) return false;
        if (keep.contains(name)) return true;
        for (int d = name.lastIndexOf('$'); d > 0; d = name.lastIndexOf('$', d - 1)) if (keep.contains(name.substring(0, d))) return true;
        return false;
    }

    /**
     * {@code keep} with what its code needs at run time, to a fixed point: the super classes and interfaces of the jar that are data generation classes
     * ({@code candidates}), and the candidates the kept classes' own code uses (a field read, a call, a {@code NEW}, a cast: GTCEu's
     * {@code RuntimeBlockStateProvider} hands {@code RuntimeExistingFileHelper.INSTANCE} to its super constructor). {@code external}, when not null, also
     * collects data generation classes of other jars (by name) that the kept code uses.
     */
    /**
     * The methods of the jar's classes that are not shells which the kept classes' code calls, and the methods those call in turn ({@code owner.name+desc},
     * at the class that declares them). They are not emptied: LibX's kept tag provider base reads {@code DatagenContext.output()}, which looks like data
     * generation code by its types.
     */
    static Set<String> sparedMethods(List<ClassNode> nodes, Map<String, ClassNode> byName, Set<String> keep, Set<String> shells) {
        Set<String> spared = new HashSet<>();
        java.util.ArrayDeque<MethodNode> todo = new java.util.ArrayDeque<>();
        for (ClassNode n : nodes) if (keptOrNested(n.name, keep)) todo.addAll(n.methods);
        while (!todo.isEmpty()) {
            MethodNode m = todo.poll();
            if (m.instructions == null) continue;
            for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions) {
                if (!(in instanceof org.objectweb.asm.tree.MethodInsnNode mi)) continue;
                for (String owner = mi.owner; owner != null; ) {
                    ClassNode c = byName.get(owner);
                    if (c == null || shells.contains(owner) || keptOrNested(owner, keep)) break;
                    MethodNode found = null;
                    for (MethodNode x : c.methods) if (x.name.equals(mi.name) && x.desc.equals(mi.desc)) found = x;
                    if (found != null) {
                        if (spared.add(owner + "." + mi.name + mi.desc)) todo.add(found);
                        break;
                    }
                    owner = c.superName;
                }
            }
        }
        return spared;
    }

    private static Set<String> expandKept(Set<String> keep, Map<String, ClassNode> byName, Set<String> candidates, Set<String> external) {
        Set<String> out = superClosure(keep, byName, candidates);
        boolean changed = true;
        while (changed) {
            changed = false;
            Set<String> used = new HashSet<>();
            for (ClassNode n : byName.values()) {
                if (!keptOrNested(n.name, out)) continue;
                for (MethodNode m : n.methods) {
                    if (m.instructions == null) continue;
                    for (AbstractInsnNode in : m.instructions) {
                        String owner = null;
                        if (in instanceof MethodInsnNode mi) owner = mi.owner;
                        else if (in instanceof FieldInsnNode fi) owner = fi.owner;
                        else if (in instanceof TypeInsnNode ti) owner = ti.desc;
                        if (owner == null || owner.startsWith("[") || out.contains(owner)) continue;
                        if (candidates.contains(owner)) used.add(owner);
                        else if (external != null && !byName.containsKey(owner) && !owner.startsWith("net/minecraft/") && !owner.startsWith("net/neoforged/") && datagenName(owner)) external.add(owner);
                    }
                }
            }
            if (!used.isEmpty()) {
                Set<String> grown = new HashSet<>(out);
                grown.addAll(used);
                out = superClosure(grown, byName, candidates);
                changed = true;
            }
        }
        return out;
    }

    /** {@code keep} with the super classes and interfaces of the jar that are data generation classes ({@code candidates}). */
    private static Set<String> superClosure(Set<String> keep, Map<String, ClassNode> byName, Set<String> candidates) {
        Set<String> out = new java.util.TreeSet<>();
        java.util.ArrayDeque<String> todo = new java.util.ArrayDeque<>(keep);
        while (!todo.isEmpty()) {
            String c = todo.poll();
            if (!out.add(c)) continue;
            ClassNode n = byName.get(c);
            if (n == null) continue;
            if (n.superName != null && candidates.contains(n.superName)) todo.add(n.superName);
            if (n.interfaces != null) for (String i : n.interfaces) if (candidates.contains(i)) todo.add(i);
        }
        return out;
    }

    /**
     * Classes built by run-time code of the jar that are data generation classes by its verdict ({@code candidates}, for classes of the jar) or by name (another
     * jar's provider): the target of a {@code NEW} or a constructor reference in a method that is not data generation itself. A class initializer or
     * constructor of a class that is no candidate runs in the game; another method does unless its descriptor names a data generation type or
     * {@code GatherDataEvent} (a provider factory handed to the data generator). Needs {@link #VIEW} bound for the jar's verdicts.
     */
    static Set<String> runtimeConstructed(List<ClassNode> nodes, Set<String> candidates) {
        Set<String> out = new java.util.TreeSet<>();
        for (ClassNode c : nodes) {
            if (candidates.contains(c.name) || datagenName(c.name) || nestedIn(c.name, candidates)) continue;
            for (MethodNode m : c.methods) {
                if (m.instructions == null || m.instructions.size() == 0) continue;
                boolean init = m.name.equals("<init>") || m.name.equals("<clinit>");
                if (!init && (descriptorUsesDatagen(m.desc) || m.desc.contains("Lnet/neoforged/neoforge/data/event/GatherDataEvent;"))) continue;
                for (AbstractInsnNode in : m.instructions) {
                    String target = null;
                    if (in instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW) {
                        // new Gen()::generate (Registrate's blockstate callbacks): the object only carries a method for data generation
                        if (!boundAsMethodReference(t)) target = t.desc;
                    } else if (in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode d && d.bsmArgs.length >= 2 && d.bsmArgs[1] instanceof org.objectweb.asm.Handle h
                            && h.getTag() == Opcodes.H_NEWINVOKESPECIAL && !descriptorUsesDatagen(h.getDesc())) {
                        // Provider::new taking the data generator's types is a factory handed to data generation; another constructor reference builds at run time
                        target = h.getOwner();
                    }
                    if (target == null) continue;
                    if (candidates.contains(target) || (!target.startsWith("net/minecraft/") && !target.startsWith("net/neoforged/") && datagenName(target))) out.add(target);
                }
            }
        }
        return out;
    }

    /**
     * A {@code NEW} whose object, once constructed, is only the bound receiver of a method reference ({@code new Gen()::generate}: javac's
     * {@code invokespecial <init>}, then {@code dup; invokestatic Objects.requireNonNull; pop} or {@code getClass}, then the {@code invokedynamic}).
     */
    private static boolean boundAsMethodReference(TypeInsnNode alloc) {
        int depth = 0;
        AbstractInsnNode in = alloc.getNext();
        for (; in != null; in = in.getNext()) {
            if (in.getOpcode() == Opcodes.NEW) depth++;
            if (in instanceof MethodInsnNode mi && mi.getOpcode() == Opcodes.INVOKESPECIAL && mi.name.equals("<init>")) {
                if (depth == 0 && mi.owner.equals(alloc.desc)) break;
                if (depth > 0) depth--;
            }
        }
        if (in == null) return false;
        for (in = in.getNext(); in != null; in = in.getNext()) {
            if (in.getOpcode() < 0 || in.getOpcode() == Opcodes.DUP || in.getOpcode() == Opcodes.POP) continue;
            if (in instanceof MethodInsnNode mi && (mi.name.equals("requireNonNull") || mi.name.equals("getClass"))) continue;
            return in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode d && d.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory");
        }
        return false;
    }

    /**
     * What one jar tells the mod set ({@link RuntimeProviders1201}): {@code N <class>} for each data generation class its run-time code builds, {@code S <class>
     * <supertypes...>} for each of its data generation classes. {@code nodes}: the jar's classes after the Forge renames, with code.
     */
    static List<String> facts(List<ClassNode> nodes) {
        Map<String, ClassNode> byName = new java.util.HashMap<>();
        for (ClassNode n : nodes) byName.put(n.name, n);
        Set<String> candidates = datagenClasses(nodes, byName, Set.of());
        List<String> out = new ArrayList<>();
        VIEW.set(new JarView(byName.keySet(), candidates));
        try {
            Set<String> seed = new HashSet<>();
            Set<String> external = new java.util.TreeSet<>();
            for (String c : runtimeConstructed(nodes, candidates)) {
                if (byName.containsKey(c)) seed.add(c);
                else external.add(c);
            }
            external.addAll(seed.isEmpty() ? Set.of() : expandKept(seed, byName, candidates, external));
            for (String c : external) out.add("N " + c);
        } finally {
            VIEW.remove();
        }
        for (String c : new java.util.TreeSet<>(candidates)) {
            ClassNode n = byName.get(c);
            StringBuilder sb = new StringBuilder("S ").append(c);
            if (n.superName != null && !n.superName.equals("java/lang/Object")) sb.append(' ').append(n.superName);
            if (n.interfaces != null) for (String i : n.interfaces) sb.append(' ').append(i);
            out.add(sb.toString());
        }
        return out;
    }

    /**
     * A kept class that does not link in 1.21.1 (the soft link replaced some of its references): it becomes a shell after all, whose constructors throw a
     * named exception instead of disappearing (the run-time code that builds it then fails where it builds it, as a counted loss, not with a NoSuchMethodError).
     */
    static void fallback(ClassNode n, Set<String> jar, Set<String> datagen, java.util.function.Predicate<String> peerSuper) {
        List<MethodNode> inits = new ArrayList<>();
        for (MethodNode m : n.methods) if (m.name.equals("<init>")) inits.add(m);
        shell(n, jar, datagen, peerSuper);
        n.methods.removeIf(m -> m.name.equals("<init>"));
        for (MethodNode m : inits) {
            m.instructions.clear();
            m.tryCatchBlocks = new ArrayList<>();
            m.localVariables = null;
            m.signature = null;
            m.visibleAnnotations = null;
            m.invisibleAnnotations = null;
            m.visibleParameterAnnotations = null;
            m.invisibleParameterAnnotations = null;
            m.instructions.add(new TypeInsnNode(Opcodes.NEW, "java/lang/UnsupportedOperationException"));
            m.instructions.add(new InsnNode(Opcodes.DUP));
            m.instructions.add(new LdcInsnNode("Legacy Connector: " + n.name.replace('/', '.') + " generates data at run time, but its data generation code does not link in 1.21.1"));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/UnsupportedOperationException", "<init>", "(Ljava/lang/String;)V", false));
            m.instructions.add(new InsnNode(Opcodes.ATHROW));
            m.maxStack = 3;
            n.methods.add(m);
        }
    }

    private static boolean isDatagenClass(ClassNode n, Set<String> known, Map<String, ClassNode> byName) {
        java.util.function.Predicate<String> levelgenOutside = LEVELGEN_OUTSIDE.get();
        // by name alone only a class that has a super class to be a provider of (a plain builder or record is used at run time too: AE2's EntropyRecipeBuilder)
        if ((n.access & Opcodes.ACC_INTERFACE) == 0 && nameMatches(n.name)
                && !"java/lang/Object".equals(n.superName) && !"java/lang/Record".equals(n.superName)
                && !extendsLevelgen(n, byName, levelgenOutside) && !runtimeGameSuper(n.superName)) return true;
        if (datagenSuper(n.superName, known, byName) && !extendsLevelgen(n, byName, levelgenOutside)) return true;
        // a class that extends a runtime game class (a block entity, an entity...) is not a data generator because it implements an interface whose NAME looks like one
        // (Immersive Engineering's IEBlockInterfaces.BlockstateProvider, a block state interface of its block entities)
        boolean runtimeSuper = n.superName != null && (n.superName.startsWith("net/minecraft/") || n.superName.startsWith("net/minecraftforge/"))
                && !n.superName.startsWith("net/minecraft/data/") && !n.superName.contains("/data/") && !n.superName.contains("/datagen/");
        if (!runtimeSuper && n.interfaces != null) for (String i : n.interfaces) if (datagenInterface(i, known, byName)) return true;
        int dollar = n.name.lastIndexOf('$');
        // a class nested in a provider is datagen too, unless it extends a run-time game or loader class: a loot modifier kept next to the provider that
        // generates its JSON is registered and run in the game
        if (dollar > 0 && known.contains(n.name.substring(0, dollar))) return !runtimeGameSuper(n.superName);
        return false;
    }

    /** Instance methods of the class whose descriptors name no data generation type, other than a provider's own {@code getName}/{@code run} and Object's. */
    private static int runtimeMethods(ClassNode n) {
        int count = 0;
        for (MethodNode m : n.methods) {
            if ((m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC | Opcodes.ACC_BRIDGE)) != 0 || m.name.startsWith("<")) continue;
            if (Set.of("getName", "run", "toString", "hashCode", "equals").contains(m.name) || descriptorUsesDatagen(m.desc)) continue;
            count++;
        }
        return count;
    }

    /**
     * A super class of the game or the loader that the running game uses (a loot modifier, a block, an entity), not one of the data generation packages: a
     * class in a package called datagen that extends one is run time code (a global loot modifier kept next to the providers that write its JSON); its
     * shell returned no codec and the data packs failed to load.
     */
    static boolean runtimeGameSuper(String sup) {
        if (sup == null) return false;
        // the layer's stand-ins too (org/kylepitcock/legacyconnector/...): a Forge 1.18-and-older loot modifier serializer extends GlobalLootModifierSerializer1182
        boolean game = sup.startsWith("net/minecraft/") || sup.startsWith("net/minecraftforge/") || sup.startsWith("net/neoforged/") || sup.startsWith("legacyconnector/")
                || sup.startsWith("org/kylepitcock/legacyconnector/");
        return game && !sup.contains("/data/") && !sup.contains("/datagen/") && !datagenName(sup);
    }

    /** A class whose super chain (through the jar's own classes) reaches a world generation class: a state provider of the mod's trees is not model data generation. */
    /**
     * The class extends a world generation class: its name may end in "BlockStateProvider" (a feature's block state provider, not the model data
     * provider). A super class in another jar of the set is asked through {@code levelgenOutside}: an addon's provider that extends its parent
     * mod's abstract provider ({@code AbstractSupplierBlockStateProvider} over the game's {@code BlockStateProvider}) was taken for a data
     * generator, and every configured feature built with it returned null.
     */
    private static boolean extendsLevelgen(ClassNode n, Map<String, ClassNode> byName, java.util.function.Predicate<String> levelgenOutside) {
        String sup = n.superName;
        for (int depth = 0; sup != null && depth < 16; depth++) {
            if (sup.startsWith("net/minecraft/world/level/levelgen/")) return true;
            ClassNode next = byName.get(sup);
            if (next == null) return levelgenOutside.test(sup);
            sup = next.superName;
        }
        return false;
    }

    private static boolean datagenSuper(String name, Set<String> known, Map<String, ClassNode> byName) {
        // a super class of the jar is decided by its own (earlier) verdict; only classes of other jars and of the game are judged by name
        if (name != null && byName.containsKey(name)) return known.contains(name);
        return name != null && (known.contains(name) || datagenName(name));
    }

    private static final java.util.regex.Pattern BUILDER_RESULT = java.util.regex.Pattern.compile("(?i).*(Result|Finished).*");

    /**
     * A class of another jar nested in its recipe builder that is no finished-recipe result: a processing recipe's parameter object
     * ({@code ProcessingRecipeBuilder$ProcessingRecipeParams}) that the recipe's constructor takes at run time. A subclass of it in another mod was
     * emptied as a data generator (no super class, no methods) and every recipe built with it failed with a VerifyError.
     */
    static boolean runtimeClassOfBuilder(String name) {
        int dollar = name.indexOf('$');
        if (dollar <= 0 || name.startsWith("net/minecraft/") || name.startsWith("net/neoforged/") || name.startsWith("legacyconnector/")) return false;
        String outer = name.substring(0, dollar);
        if (!outer.endsWith("RecipeBuilder") || outer.contains("/datagen/") || outer.contains("/datagens/")) return false;
        String nested = name.substring(name.lastIndexOf('$') + 1);
        return !BUILDER_RESULT.matcher(nested).matches() && !nameMatches(nested);
    }

    /**
     * An interface that makes its implementors data generators: the jar's own by its verdict, the game's and the loader's data interfaces
     * ({@code DataProvider}, the data packages), or one in a package called datagen. Another jar's interface is NOT judged by its name: a library's
     * mixin interface for game objects can be called like a provider (Titanium's {@code IRecipeProvider}, implemented by Industrial Foregoing's
     * blocks and conveyor upgrades, which exist at run time), and its own jar does not count it as data generation either.
     */
    private static boolean datagenInterface(String name, Set<String> known, Map<String, ClassNode> byName) {
        if (name == null) return false;
        if (byName.containsKey(name) || known.contains(name)) return known.contains(name);
        if (DATAGEN_CLASSES.contains(name)) return true;
        for (String p : DATAGEN_PREFIXES) if (name.startsWith(p)) return true;
        return name.contains("/datagen/") || name.contains("/datagens/");
    }

    /** A provider class turns into a shell: nothing to link, nothing to run. */
    private static void shell(ClassNode n, Set<String> jar, Set<String> datagen, java.util.function.Predicate<String> peerSuper) {
        n.signature = null;
        // the jar's own interfaces stay (shells too, or plain mod interfaces): a lambda typed with one and returning the shell is linked when its class
        // initialises, even if only data generation calls it (Registrate's ProviderType: RegistrateItemModelProvider as a RegistrateProvider, or
        // LambdaConversionException in Create and every Registrate mod); interfaces of the game and of other jars go
        n.interfaces = n.interfaces == null ? new ArrayList<>() : new ArrayList<>(n.interfaces.stream().filter(jar::contains).toList());
        // static fields stay: a tag provider class doubles as the holder of the mod's TagKey constants
        List<org.objectweb.asm.tree.FieldNode> fields = new ArrayList<>();
        for (org.objectweb.asm.tree.FieldNode f : n.fields) if ((f.access & Opcodes.ACC_STATIC) != 0) fields.add(f);
        n.fields = fields;
        n.visibleAnnotations = null;
        n.invisibleAnnotations = null;
        n.visibleTypeAnnotations = null;
        n.invisibleTypeAnnotations = null;
        n.recordComponents = null;
        n.permittedSubclasses = null;
        // nested classes stay nest members of this host: a shell nest member keeps its static helpers, and its private ones are reached from the host (Mantle's MantleTags.Blocks.init)
        if (n.nestMembers != null) n.nestMembers = new ArrayList<>(n.nestMembers.stream().filter(jar::contains).toList());
        // the super class becomes Object unless it is another class of the jar (which is a shell too, or kept as it was)
        if (n.superName != null && !jar.contains(n.superName) && !n.superName.equals("java/lang/Record") && !peerSuper.test(n.superName)) n.superName = "java/lang/Object";
        List<MethodNode> kept = new ArrayList<>();
        for (MethodNode m : n.methods) {
            if ((m.access & Opcodes.ACC_STATIC) != 0) {
                m.signature = null; // generic signatures name the datagen types too
                kept.add(m);
                continue;
            }
            if (!m.name.equals("<init>") || descriptorUsesDatagen(m.desc)) continue;
            m.signature = null;
            m.visibleAnnotations = null;
            m.invisibleAnnotations = null;
            m.visibleParameterAnnotations = null;
            m.invisibleParameterAnnotations = null;
            m.exceptions = new ArrayList<>();
            m.tryCatchBlocks = new ArrayList<>();
            m.localVariables = null;
            m.instructions.clear();
            if ("java/lang/Object".equals(n.superName)) {
                m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
                m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
                m.instructions.add(new InsnNode(Opcodes.RETURN));
                m.maxStack = 1;
            } else {
                throwing(m);
            }
            kept.add(m);
        }
        n.methods = kept;
    }

    /**
     * Lambda method references whose implementation is an instance method of a shell ({@code new Gen()::generate}, handed to a builder that calls it only in
     * data generation): the shell has no instance methods left, so linking the reference would fail. It points to a new method of this class instead, taking
     * the captured values and the interface's parameters and returning the default value. So does a constructor reference to a shell constructor that was
     * dropped.
     */
    private static int retargetShellReferences(ClassNode n, Set<String> datagen) {
        int count = 0;
        List<MethodNode> added = new ArrayList<>();
        for (MethodNode m : n.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode insn : m.instructions) {
                if (!(insn instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode d) || !d.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory")
                        || d.bsmArgs.length < 3 || !(d.bsmArgs[1] instanceof org.objectweb.asm.Handle impl) || !(d.bsmArgs[2] instanceof Type instantiated)) continue;
                int tag = impl.getTag();
                if (tag == Opcodes.H_INVOKESTATIC) continue;
                // a constructor reference to a shell constructor the shell dropped (its parameters are data generation types: Rechiseled's
                // addProvider(RechiseledTextureProvider::new), linked when the mod's constructor runs) gets the stub too; a kept constructor still links
                if (tag == Opcodes.H_NEWINVOKESPECIAL && !(datagen.contains(impl.getOwner()) && descriptorUsesDatagen(impl.getDesc()))) continue;
                // the method may be the shell's own or one it inherited from a library class (Registrate's SpecialBlockStateGen.generate): the bound receiver
                // (the first captured value) is a shell either way, and no longer a subtype of the library class
                Type[] captured = Type.getArgumentTypes(d.desc);
                boolean shellReceiver = captured.length > 0 && captured[0].getSort() == Type.OBJECT && datagen.contains(captured[0].getInternalName());
                // an unbound reference (RegistrateBlockLootTables::dropSelf, the receiver is the interface's first parameter) to a shell, or a reference whose
                // method a vanilla data generation class declares (1.19.2's BlockLoot, gone in 1.19.3): only data generation calls either
                Type[] params = instantiated.getArgumentTypes();
                boolean unboundShell = captured.length == 0 && params.length > 0 && params[0].getSort() == Type.OBJECT && datagen.contains(params[0].getInternalName());
                boolean vanillaDatagen = datagenPrefix(impl.getOwner());
                if (!datagen.contains(impl.getOwner()) && !shellReceiver && !unboundShell && !vanillaDatagen) continue;
                StringBuilder desc = new StringBuilder("(");
                for (Type t : Type.getArgumentTypes(d.desc)) desc.append(t.getDescriptor());
                for (Type t : instantiated.getArgumentTypes()) desc.append(t.getDescriptor());
                Type ret = instantiated.getReturnType();
                desc.append(')').append(ret.getDescriptor());
                // a constructor reference's implementation is named <init>, which no other method may be called (ClassFormatError)
                String implName = tag == Opcodes.H_NEWINVOKESPECIAL ? "new" : impl.getName();
                MethodNode stub = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, "mcc$datagen$" + (added.size()) + "$" + implName,
                        desc.toString(), null, null);
                switch (ret.getSort()) {
                    case Type.VOID -> stub.instructions.add(new InsnNode(Opcodes.RETURN));
                    case Type.LONG -> { stub.instructions.add(new InsnNode(Opcodes.LCONST_0)); stub.instructions.add(new InsnNode(Opcodes.LRETURN)); }
                    case Type.FLOAT -> { stub.instructions.add(new InsnNode(Opcodes.FCONST_0)); stub.instructions.add(new InsnNode(Opcodes.FRETURN)); }
                    case Type.DOUBLE -> { stub.instructions.add(new InsnNode(Opcodes.DCONST_0)); stub.instructions.add(new InsnNode(Opcodes.DRETURN)); }
                    case Type.OBJECT, Type.ARRAY -> { stub.instructions.add(new InsnNode(Opcodes.ACONST_NULL)); stub.instructions.add(new InsnNode(Opcodes.ARETURN)); }
                    default -> { stub.instructions.add(new InsnNode(Opcodes.ICONST_0)); stub.instructions.add(new InsnNode(Opcodes.IRETURN)); }
                }
                stub.maxStack = 2;
                stub.maxLocals = Type.getArgumentsAndReturnSizes(stub.desc) >> 2;
                added.add(stub);
                d.bsmArgs[1] = new org.objectweb.asm.Handle(Opcodes.H_INVOKESTATIC, n.name, stub.name, stub.desc, (n.access & Opcodes.ACC_INTERFACE) != 0);
                count++;
            }
        }
        n.methods.addAll(added);
        return count;
    }

    private static void throwing(MethodNode m) {
        m.instructions.add(new TypeInsnNode(Opcodes.NEW, "java/lang/UnsupportedOperationException"));
        m.instructions.add(new InsnNode(Opcodes.DUP));
        m.instructions.add(new LdcInsnNode("data generation is not available in a running game"));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/UnsupportedOperationException", "<init>", "(Ljava/lang/String;)V", false));
        m.instructions.add(new InsnNode(Opcodes.ATHROW));
        m.maxStack = 3;
    }

    /** The class and every super class and interface of it the jar shows (the types an instance of it has). */
    private static Set<String> selfTypes(ClassNode n, Map<String, ClassNode> byName) {
        Set<String> out = new HashSet<>();
        java.util.ArrayDeque<String> todo = new java.util.ArrayDeque<>(List.of(n.name));
        while (!todo.isEmpty()) {
            String c = todo.pop();
            if (c == null || !out.add(c)) continue;
            ClassNode cn = byName.get(c);
            if (cn == null) continue;
            todo.push(cn.superName);
            if (cn.interfaces != null) for (String i : cn.interfaces) todo.push(i);
        }
        out.add("java/lang/Object");
        return out;
    }

    /**
     * A method of a normal class that is only reachable from data generation returns the default value, or the receiver when it is a builder step that
     * returns its own builder: Registrate's {@code FluidBuilder.defaultLang()} only queues a language entry for data generation (it names
     * {@code RegistrateLangProvider}), and {@code FluidBuilder.create} chains {@code .defaultLang().defaultSource()...} at run time; a null there failed every
     * fluid of Ender IO, Create Enchantment Industry and Create Crafts & Additions.
     */
    private static boolean emptyIfDatagen(ClassNode owner, MethodNode m, Map<String, ClassNode> byName, Set<String> datagenClasses) {
        Set<String> jar = byName.keySet();
        if (m.instructions == null || m.instructions.size() == 0 || (m.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0) return false;
        if (m.name.equals("<init>") || m.name.equals("<clinit>")) return false;
        boolean datagen = descriptorUsesDatagen(m.desc);
        for (Type t : Type.getArgumentTypes(m.desc)) {
            if (t.getSort() == Type.OBJECT && t.getInternalName().equals("net/neoforged/neoforge/data/event/GatherDataEvent")) datagen = true;
        }
        if (!datagen) datagen = usesDatagenOnly(m, jar, datagenClasses) && !buildsRunTimeObject(m, jar, datagenClasses);
        if (!datagen) return false;
        m.signature = null;
        m.instructions.clear();
        m.tryCatchBlocks = new ArrayList<>();
        m.localVariables = null;
        m.visibleLocalVariableAnnotations = null;
        m.invisibleLocalVariableAnnotations = null;
        Type ret = Type.getReturnType(m.desc);
        switch (ret.getSort()) {
            case Type.VOID -> m.instructions.add(new InsnNode(Opcodes.RETURN));
            case Type.LONG -> {
                m.instructions.add(new InsnNode(Opcodes.LCONST_0));
                m.instructions.add(new InsnNode(Opcodes.LRETURN));
            }
            case Type.FLOAT -> {
                m.instructions.add(new InsnNode(Opcodes.FCONST_0));
                m.instructions.add(new InsnNode(Opcodes.FRETURN));
            }
            case Type.DOUBLE -> {
                m.instructions.add(new InsnNode(Opcodes.DCONST_0));
                m.instructions.add(new InsnNode(Opcodes.DRETURN));
            }
            case Type.OBJECT, Type.ARRAY -> {
                boolean self = (m.access & Opcodes.ACC_STATIC) == 0 && ret.getSort() == Type.OBJECT
                        && (isSelfOrSuper(owner, ret.getInternalName(), byName) || selfTypes(owner, byName).contains(ret.getInternalName()));
                m.instructions.add(self ? new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0) : new InsnNode(Opcodes.ACONST_NULL));
                m.instructions.add(new InsnNode(Opcodes.ARETURN));
            }
            default -> {
                m.instructions.add(new InsnNode(Opcodes.ICONST_0));
                m.instructions.add(new InsnNode(Opcodes.IRETURN));
            }
        }
        m.maxStack = 2;
        return true;
    }

    /**
     * A method that makes and returns an object of a run-time class of the jar (a factory, a builder's {@code build()}) is run-time code, even when it
     * also fills in data generation details on the way: Create Enchantment Industry's advancement builder sets the vanilla advancement builder's display
     * and returns the mod's own advancement holder, which its block entities read at run time (emptied, every holder was null and placing a block failed).
     */
    static boolean buildsRunTimeObject(MethodNode m, Set<String> jar, Set<String> datagenClasses) {
        Type ret = Type.getReturnType(m.desc);
        if (ret.getSort() != Type.OBJECT) return false;
        String type = ret.getInternalName();
        if (!jar.contains(type) || datagenClasses.contains(type)) return false;
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW && t.desc.equals(type)) return true;
        }
        return false;
    }

    /** Whether the class or one of its superclasses inside the jar is {@code type} (a builder step returning {@code this}). */
    private static boolean isSelfOrSuper(ClassNode owner, String type, Map<String, ClassNode> byName) {
        for (ClassNode c = owner; c != null; c = c.superName == null ? null : byName.get(c.superName)) {
            if (c.name.equals(type) || type.equals(c.superName)) return true;
        }
        return false;
    }

    private static boolean descriptorUsesDatagen(String desc) {
        for (Type t : Type.getArgumentTypes(desc)) if (datagenType(t)) return true;
        return datagenType(Type.getReturnType(desc));
    }

    /** The jar being processed and the classes judged datagen in it: a jar class in a descriptor counts by that verdict, not by its name (AE2's EntropyRecipeBuilder returns itself). */
    private record JarView(Set<String> jar, Set<String> datagen) {}

    private static final ThreadLocal<JarView> VIEW = new ThreadLocal<>();

    private static boolean datagenType(Type t) {
        if (t.getSort() == Type.ARRAY) t = t.getElementType();
        if (t.getSort() != Type.OBJECT) return false;
        JarView v = VIEW.get();
        if (v != null && v.jar.contains(t.getInternalName())) return v.datagen.contains(t.getInternalName());
        return datagenName(t.getInternalName());
    }

    private static final java.util.regex.Pattern DATAGEN_ROLE = java.util.regex.Pattern.compile("(?i).*(Provider|Builder|Generator|Datagen|Recipe|Loot|Advancement|Language|Model|State|Output).*");

    private static boolean usesDatagenOnly(MethodNode m, Set<String> jar, Set<String> datagenClasses) {
        for (AbstractInsnNode in : m.instructions) {
            // Runtime initialization may query this mode before doing optional datagen bookkeeping.
            if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESTATIC
                    && DATAGEN_LOADER.equals(call.owner) && "isRunningDataGen".equals(call.name) && "()Z".equals(call.desc)) continue;
            if (in instanceof MethodInsnNode helper && runtimeJsonHelper(helper)) continue;
            String owner = null;
            if (in instanceof MethodInsnNode mi) owner = mi.owner;
            else if (in instanceof FieldInsnNode fi) owner = fi.owner;
            else if (in instanceof TypeInsnNode ti) owner = ti.desc;
            else if (in instanceof MultiANewArrayInsnNode) continue;
            // a static member of the jar's own class in a package called datagen is a plain utility the shell keeps (a mod's tag-key factory used at run time)
            // a static constant of a provider class of the jar (Ars Nouveau BlockTagProvider.FLOURISHING_LOGS): the shell keeps its static fields
            if (in instanceof FieldInsnNode sf && sf.getOpcode() == Opcodes.GETSTATIC && jar.contains(sf.owner) && !datagenType(Type.getType(sf.desc))) continue;
            if (owner != null && jar.contains(owner) && !datagenRole(owner) && (in.getOpcode() == Opcodes.INVOKESTATIC || in.getOpcode() == Opcodes.GETSTATIC)) continue;
            // a static helper of the jar's own provider class whose signature names no data generation type: the shell keeps its static methods, so a
            // run-time caller still reaches it (Registrate's creative tab supplier names the tab with RegistrateLangProvider.toEnglishName; emptied, the
            // supplier returned null and the tab's registration failed)
            if (in instanceof MethodInsnNode sm && sm.getOpcode() == Opcodes.INVOKESTATIC && jar.contains(sm.owner) && !descriptorUsesDatagen(sm.desc)) continue;
            // a class of the jar is judged by the verdict on the class (not by its name): AE2's EntropyRecipeBuilder is also what its recipe serializer reads JSON with
            if (owner != null && jar.contains(owner)) {
                if (datagenClasses.contains(owner)) return true;
                continue;
            }
            if (owner != null && datagenName(owner)) return true;
        }
        return false;
    }
}
