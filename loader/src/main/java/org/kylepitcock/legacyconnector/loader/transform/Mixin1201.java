package org.kylepitcock.legacyconnector.loader.transform;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.kylepitcock.legacyconnector.loader.transform.mixin1201.InjectionRepair;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Mixins of a Forge 1.20.1 mod, made to survive Minecraft 1.21.1 (milestone 2). A 1.20.1 mixin that cannot apply must never abort the launch (Mixin
 * aborts on a required config, and on an injector whose {@code require} is not met whatever the config says), so the translator:
 * <ul>
 *   <li>moves the names inside annotation strings (the refmap is gone): SRG names to Mojang names, class and member renames of {@code mc-classes.tsv} and
 *       {@code mc-members.tsv} in {@code method}, {@code targets} and {@code @At(target)};</li>
 *   <li>drops the {@code require} of every injector (a miss then injects nothing instead of throwing {@code InjectionError});</li>
 *   <li>drops mixin classes whose targets are all Minecraft/NeoForge classes that do not exist in 1.21.1 (or Forge classes that have no equivalent) from
 *       the config, noting each one;</li>
 *   <li>marks the config {@code required: false} with {@code defaultRequire: 0} and no refmap, so an invalid mixin (missing shadow member, bad accessor) is
 *       logged and skipped.</li>
 * </ul>
 */
final class Mixin1201 {
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String LOCAL_CAPTURE = "Lorg/spongepowered/asm/mixin/injection/callback/LocalCapture;";
    private static final Pattern MEMBER = Pattern.compile("^(L[^;]+;)?([^(:\\s]*)(\\(.*|:.*)?$");

    /** Totals for the report line. */
    /** An invoker re-declared with {@code newDesc}; {@code from[j]} is the old parameter that new parameter j gets. */
    record Reshaped(String newDesc, int[] from) {}

    static final class Stats {
        int mixinClasses;
        int stringsMoved;
        int adapters;
        int requireRemoved;
        int localsRelaxed;
        final List<String> dropped = new ArrayList<>();
        /** internal names of mixin classes dropped from their configs */
        final Set<String> droppedClasses = new HashSet<>();
        /** the target proof and handler re-signing of {@link InjectionRepair} */
        final InjectionRepair.Counts repair = new InjectionRepair.Counts();
        /** stood-in static accessors: "owner.name+desc" of the mixin interface method to the MiscCompat helper that replaces its call sites */
        final Map<String, String> standIns = new java.util.HashMap<>();
        /** stood-in instance accessors: "owner.name+desc" of the interface method to the Round6Compat helper taking the instance */
        final Map<String, String> instanceStandIns = new java.util.HashMap<>();
        /**
         * stood-in instance accessor interfaces: internal name to what {@code instanceof} of the interface becomes once it leaves its config, the accessor's
         * target class or "helperOwner#helper", a static {@code (Object)Z} test ({@link #STAND_IN_INSTANCE_TESTS})
         */
        final Map<String, String> standInInstanceTests = new java.util.HashMap<>();
        /** instance invokers of a static Minecraft method 1.21.1 dropped: "owner.name+desc" to "helperOwner#helper" (the receiver is dropped at the call site) */
        final Map<String, String> staticInvokers = new java.util.HashMap<>();
        /**
         * static constructor invokers whose constructor row rewrites the call in place ({@code =args}): "owner.name+desc" of the interface method to the body
         * (original descriptor, the 1.21.1 constructor call) that each calling class gets as a private static bridge ({@link Mixin1201#redirectStandIns})
         */
        final Map<String, MethodNode> ctorStandIns = new java.util.HashMap<>();
        /** invokers re-declared for the 1.21.1 shape of their target: "owner.name+oldDesc" to the new descriptor and, per new parameter, the old one it takes */
        final Map<String, Reshaped> reshapedInvokers = new java.util.HashMap<>();
        /** accessors of retyped fields: "owner.name+desc" of the interface method to the field's $get$ / $set$ helper row ({@link #standInRetypedAccessors}) */
        final Map<String, Retyped> retypedAccessors = new java.util.HashMap<>();
        /** member renames applied from the tables (the "renamed" class of the proof) */
        int membersRenamed;
        int shadowsRetargeted;
        int unusedShadowsRemoved;
        /** members and classes removed because they mention a class that does not exist at run time ({@link MixinMissingRefs1201}), one report line each */
        final List<String> refDropped = new ArrayList<>();
        /** old descriptors from the jar's refmaps (mixin class to annotation string to descriptor), set by the transformer before the classes are processed */
        Map<String, Map<String, String>> refmaps = Map.of();
        /** the whole refmap values (mixin class to annotation string to SRG member text), for accessors/invokers whose name is implied by the handler's name */
        Map<String, Map<String, String>> refmapNames = Map.of();

        /**
         * What the proof dropped, for the run-time degraded summary: line 1 the one-line summary (counts and the first targets), then one line per dropped
         * injection / injection point / mixin class. Null when nothing was dropped.
         */
        String droppedSummary() {
            int n = repair.dropped + repair.atDropped + dropped.size() + refDropped.size();
            List<String> neutralised = new ArrayList<>();
            for (String note : repair.notes) if (note.contains("answers a default") || note.contains("goes through the migration help")) neutralised.add(note);
            if (n == 0 && neutralised.isEmpty()) return null;
            if (n == 0) {   // only neutralised members (the offline audit reads them; the run-time summary skips the file's first line when it has no counts)
                StringBuilder only = new StringBuilder("0 mixin injection(s) dropped; ").append(neutralised.size()).append(" member(s) neutralised").append((char) 10);
                for (String note : neutralised) only.append("neutralised ").append(note).append((char) 10);
                return only.toString();
            }
            List<String> first = new ArrayList<>();
            for (String d : repair.droppedTargets) {
                String t = d.split("	", -1)[1];
                if (!first.contains(t) && first.size() < 3) first.add(t);
            }
            StringBuilder sb = new StringBuilder();
            sb.append(repair.dropped).append(" mixin injection(s), ").append(repair.atDropped).append(" injection point(s) and ").append(dropped.size())
                    .append(" mixin class(es) were dropped at translation (their 1.20.1 target no longer exists or changed shape in 1.21.1); that part of the mod does nothing");
            if (!first.isEmpty()) sb.append(", e.g. ").append(String.join(", ", first));
            sb.append((char) 10);
            for (String d : repair.droppedTargets) sb.append(d.replace((char) 9, (char) 32)).append((char) 10);
            for (String d : dropped) sb.append("class ").append(d).append((char) 10);
            for (String d : refDropped) sb.append(d).append((char) 10);
            for (String note : neutralised) sb.append("neutralised ").append(note).append((char) 10);
            if (!refDropped.isEmpty()) sb.append(refDropped.size()).append(" member(s)/class(es) mention a class that does not exist at run time (a library API generation the installed library lacks) and were removed").append((char) 10);
            return sb.toString();
        }

        String summary() {
            return mixinClasses + " mixin class(es), " + stringsMoved + " annotation name(s) moved to 1.21.1, " + requireRemoved + " injector requirement(s) relaxed, " + localsRelaxed + " local capture(s) set to FAILSOFT (a vanilla method whose locals changed skips that injection with a Mixin warning naming the mod's mixin), " + dropped.size()
                    + " mixin(s) dropped (target missing in 1.21.1); target proof: " + repair.summary() + ", " + membersRenamed + " member name(s) renamed, " + shadowsRetargeted + " inherited @Shadow field(s) retargeted to the declaring superclass, " + unusedShadowsRemoved + " @Shadow member(s) 1.21.1 lacks removed (unused, or with the injectors that used them), " + refDropped.size() + " mixin member(s)/class(es) removed for a reference to a class missing at run time";
        }
    }

    private Mixin1201() {}

    static boolean isMixin(ClassNode node) {
        return find(node.invisibleAnnotations, MIXIN) != null || find(node.visibleAnnotations, MIXIN) != null;
    }

    private static AnnotationNode find(List<AnnotationNode> list, String desc) {
        if (list != null) for (AnnotationNode a : list) if (desc.equals(a.desc)) return a;
        return null;
    }

    /** A class dropped from its config stays in the jar: without {@code @Mixin} it is a plain class, so a later load of it (Mixin: "Illegal classload request for accessor mixin") cannot fail. */
    private static void stripMixinMarker(ClassNode node) {
        if (node.invisibleAnnotations != null) node.invisibleAnnotations.removeIf(a -> MIXIN.equals(a.desc));
        if (node.visibleAnnotations != null) node.visibleAnnotations.removeIf(a -> MIXIN.equals(a.desc));
    }

    /** Fixes the annotations of one class (already renamed to Mojang class names); records it in {@code st} when it must be dropped from its config. */
    static int apply(ClassNode node, Map<String, String> srg, Mc1201Hierarchy h, Mc1201Tables t, Stats st) {
        return apply(node, srg, h, t, st, java.util.function.UnaryOperator.identity());
    }

    /** {@code forge}: the transformer's class mapping, for the Forge owners a selector spells out ({@code Lnet/minecraftforge/common/ForgeHooks;name}). */
    static int apply(ClassNode node, Map<String, String> srg, Mc1201Hierarchy h, Mc1201Tables t, Stats st, java.util.function.UnaryOperator<String> forge) {
        AnnotationNode mixin = find(node.invisibleAnnotations, MIXIN);
        if (mixin == null) mixin = find(node.visibleAnnotations, MIXIN);
        if (mixin == null) return 0;
        st.mixinClasses++;
        List<String> targets = targets(mixin);
        if (targets.size() == 1) {
            String moved = retargetMovedMethod(node, mixin, targets.get(0));
            if (moved == RETARGETED) {
                st.shadowsRetargeted++;
                targets = targets(mixin);
            } else if (moved != null) {
                // the method moved, but an injector could hook something else in the new method: nothing rather than the wrong local
                st.dropped.add(node.name + " (" + moved + ")");
                st.droppedClasses.add(node.name);
                stripMixinMarker(node);
                return 1;
            }
        }
        st.unusedShadowsRemoved += detachCapabilityProviderSuper(node);
        Ctx ctx = new Ctx(srg, t, targets, st, forge);
        // the refmap's 1.20.1 descriptors of the selectors, read before the strings are rewritten
        java.util.Map<AnnotationNode, List<String>> hints = InjectionRepair.refmapHints(node, st.refmaps.get(node.name), d -> mapDescriptor(d, t));
        // class level: string targets
        fixAnnotation(mixin, ctx);
        targets = targets(mixin);
        // a Minecraft interface 1.21.1 removed (1.20.1 RiderShieldingMount): the target class would fail to load when Mixin adds it, which takes the game down at its bootstrap
        if (node.interfaces != null && (node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) == 0) {
            node.interfaces.removeIf(i -> i.startsWith("net/minecraft/") && isMissing(i, h));
        }
        for (MethodNode m : node.methods) {
            fixAll(m.invisibleAnnotations, ctx);
            fixAll(m.visibleAnnotations, ctx);
        }
        for (FieldNode f : node.fields) {
            fixAll(f.invisibleAnnotations, ctx);
            fixAll(f.visibleAnnotations, ctx);
        }
        for (MethodNode m : node.methods) defineSynchedDataHandler(m);
        for (MethodNode m : node.methods) nameImpliedAccessor(m, st.refmapNames.get(node.name), ctx);
        // an interface the mixin adds whose default methods 1.21.1 also gives the target through a NeoForge extension interface: explicit methods
        if (targets.size() == 1) {
            int resolved = resolveDefaultConflicts(node, targets.get(0), h);
            if (resolved > 0) st.repair.notes.add("Mixin " + node.name + ": " + resolved + " default method(s) of an added interface that a 1.21.1 interface of "
                    + targets.get(0) + " also declares: the mod's default is called explicitly");
        }
        // chat injections whose 1.21.1 target dropped or added parameters keep their original handler behind an adapter (ChatMixin1201)
        if (targets.size() == 1) st.stringsMoved += ChatMixin1201.apply(node, targets.get(0));
        if (targets.size() == 1) {
            boolean stoodIn = false;
            List<MethodNode> stoodInMethods = new ArrayList<>();
            for (MethodNode m : node.methods) if (standInRemovedStaticMember(m, targets.get(0), node.name, st, t)) stoodInMethods.add(m);
            stoodIn = !stoodInMethods.isEmpty();
            // a plain static method left in an accessor interface makes Mixin reject the whole class ("is invalid", BYG's WoodTypeAccess: its constructor
            // invoker stood in, its register invoker not): the other static invokers of public static methods 1.21.1 still has call them directly
            if (stoodIn) for (MethodNode m : node.methods) directStaticInvoker(m, targets.get(0), node.name, st);
            // nothing left for Mixin to do in an interface that only held such accessors: leave it a plain interface (static helpers), out of the config
            if (stoodIn && node.methods.stream().allMatch(m -> (m.access & (org.objectweb.asm.Opcodes.ACC_ABSTRACT)) == 0 && !hasMixinAnnotation(m))) {
                st.droppedClasses.add(node.name);
                // a plain interface from here on: Mixin refuses a class that still carries @Mixin but is in no config ("is invalid")
                if (node.invisibleAnnotations != null) node.invisibleAnnotations.removeIf(a -> MIXIN.equals(a.desc));
                if (node.visibleAnnotations != null) node.visibleAnnotations.removeIf(a -> MIXIN.equals(a.desc));
                return 1;
            }
            // the interface keeps accessors Mixin applies (BYG's HoeItemAccess: its constructor invoker stood in, its TILLABLES accessors not): a plain static
            // method next to them makes Mixin reject the class ("is not an interface", then "is invalid"), so the stood-in methods leave it; every call
            // of them in the jar goes to the helper or to a bridge of the calling class already (redirectStandIns)
            if (stoodIn && (node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0) node.methods.removeAll(stoodInMethods);
        }
        if (targets.size() == 1 && (node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0) {
            boolean instanceStoodIn = false;
            List<MethodNode> stoodIn = new ArrayList<>();
            for (MethodNode m : node.methods) reshapeBridgedInvoker(m, targets.get(0), node.name, st, t, h);
            for (MethodNode m : node.methods) if (standInRemovedInstanceAccessor(m, targets.get(0), node.name, st, t) || standInRemovedInstanceInvoker(m, targets.get(0), node.name, st, t, h)) stoodIn.add(m);
            instanceStoodIn = !stoodIn.isEmpty();
            // the stood-in method must leave the interface: an abstract method without @Accessor makes Mixin treat the rest as a plain interface mixin, which cannot target a class
            if (instanceStoodIn) node.methods.removeAll(stoodIn);
            // an accessor interface left without annotations has nothing to apply: a plain interface out of the config (the call sites go to the helper)
            if (instanceStoodIn && node.methods.stream().allMatch(m -> !hasMixinAnnotation(m))) {
                st.droppedClasses.add(node.name);
                if (node.invisibleAnnotations != null) node.invisibleAnnotations.removeIf(a -> MIXIN.equals(a.desc));
                if (node.visibleAnnotations != null) node.visibleAnnotations.removeIf(a -> MIXIN.equals(a.desc));
                return 1;
            }
        }
        // an @Accessor of a field 1.21.1 retyped (LootPool.entries: array to List) whose reads and writes have helper rows: call sites go to the helpers
        if (targets.size() == 1 && (node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0 && standInRetypedAccessors(node, targets.get(0), h, t, st) > 0
                && node.methods.stream().allMatch(m -> (m.invisibleAnnotations == null || m.invisibleAnnotations.isEmpty()) && (m.visibleAnnotations == null || m.visibleAnnotations.isEmpty()))) {
            st.droppedClasses.add(node.name);
            if (node.invisibleAnnotations != null) node.invisibleAnnotations.removeIf(a -> MIXIN.equals(a.desc));
            if (node.visibleAnnotations != null) node.visibleAnnotations.removeIf(a -> MIXIN.equals(a.desc));
            return 1;
        }
        // a constructor @Invoker ("<init>": an enum mixin adding a constant from its own static initializer) whose constructor 1.21.1 reshaped: the
        // initializer calls it while the target class loads, so the target's static initializer failed and the game with it (a chat-icon enum whose
        // constructor took texture coordinates in 1.20.1 and a sprite in 1.21.1); the mixin goes as a whole, the report names it
        // the chat icon enum is the one such case 1.21.1 offers a constructor of the same meaning for: the invoker is re-declared onto it
        if (ChatIconEnumMixin1201.apply(node, targets) > 0) st.repair.notes.add("Mixin " + node.name + ": chat icon constructor invoker re-declared for the 1.21.1 constructor (sprite "
                + ChatIconEnumMixin1201.SPRITE + " in place of the texture position)");
        String ctor = missingConstructorInvoker(node, targets);
        if (ctor != null) {
            st.dropped.add(node.name + " (constructor invoker " + ctor + ": " + targets.get(0) + " has no such constructor in 1.21.1)");
            st.droppedClasses.add(node.name);
            stripMixinMarker(node);
            return 0;
        }
        // an @Accessor / @Invoker whose target member 1.21.1 lacks (renamed, retyped or reshaped) fails the WHOLE mixin at apply time ("No candidates were found")
        List<String> unresolvable = removeUnresolvableAccessors(node, targets, h);
        if (unresolvable.contains(STATIC_INIT_CALLS_REMOVED)) {
            // its static initializer (merged into the target's) would throw and fail the target class: the mixin goes, the target keeps working
            st.dropped.add(node.name + " (its static initializer calls " + String.join(", ", unresolvable.subList(0, unresolvable.indexOf(STATIC_INIT_CALLS_REMOVED)))
                    + ", which has no target in 1.21.1)");
            st.droppedClasses.add(node.name);
            stripMixinMarker(node);
            return 0;
        }
        if (!unresolvable.isEmpty()) {
            st.repair.notes.add("Mixin " + node.name + ": accessor/invoker " + String.join(", ", unresolvable) + " has no target in 1.21.1 and was removed (a caller gets NoSuchMethodError, the rest of the mixin applies)");
            // The interface stays a mixin of its (existing) target with the unresolvable methods removed: a class of the mod's mixin package that is in no
            // config cannot be loaded at all (Mixin: "is in a defined mixin package ... and cannot be referenced directly"), and a cast to the accessor
            // (Botania's ((RecipeManagerAccessor) manager)) loads it, which stopped the game; with the interface mixed in the cast holds and only a call fails.
        }
        st.shadowsRetargeted += retargetInheritedShadowFields(node, targets, h);
        st.shadowsRetargeted += retargetInheritedShadowMethods(node, targets, h);
        wrapActiveEffectsShadow(node, targets, h);
        st.unusedShadowsRemoved += rerouteShadowedCalls(node, targets, h, t);
        st.unusedShadowsRemoved += removeUnusedMissingShadows(node, targets, h, st.repair.notes, t);
        st.repair.dropped += (int) st.repair.notes.stream().filter(n -> n.startsWith("Mixin " + node.name + ": injector ")).count();
        String shadow = missingShadow(node, targets, h);
        if (shadow != null) {
            st.dropped.add(node.name + " (@Shadow " + shadow + " does not exist in " + targets.get(0) + ")");
            st.droppedClasses.add(node.name);
            stripMixinMarker(node);
            return 0;
        }
        // a class mixin cannot target a Minecraft class that is an interface in 1.21.1 (SpriteResourceLoader): Mixin refuses it at config load
        if (!targets.isEmpty() && (node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) == 0
                && targets.stream().allMatch(Mc1201Migration.CLASSES_THAT_BECAME_INTERFACES::contains)) {
            st.dropped.add(node.name + " (target " + targets.get(0) + " is an interface in 1.21.1)");
            st.droppedClasses.add(node.name);
            return 0;
        }
        // a mixin whose targets are all gone from 1.21.1 cannot apply
        if (!targets.isEmpty()) {
            boolean anyPresent = false;
            String missing = null;
            for (String target : targets) {
                if (isMissing(target, h)) missing = target;
                else anyPresent = true;
            }
            if (!anyPresent && missing != null) {
                st.dropped.add(node.name + " (target " + missing + ")");
                st.droppedClasses.add(node.name);
                stripMixinMarker(node);
                return 0;
            }
        }
        // an @Overwrite whose target method is gone or reshaped fails the WHOLE mixin at apply time ("was not located in the target class"): the method alone goes
        removeUnlocatedOverwrites(node, targets, new McHostIndex1201(h), st);
        // target proof: every injector against the 1.21.1 classes; added parameters re-signed, gone or unrepairable injections removed one by one
        int before = st.repair.handlersChanged;
        InjectionRepair.run(node, targets, new McHostIndex1201(h), hints, st.repair);
        return st.repair.handlersChanged - before;
    }

    private static final String OVERWRITE = "Lorg/spongepowered/asm/mixin/Overwrite;";

    /**
     * {@code @Overwrite} methods whose target is proven absent from the 1.21.1 class (no method of that name, or none with that descriptor): Mixin refuses the
     * whole mixin class for one of them, so each is removed (the call sites of the mod keep linking to nothing; nobody calls an overwrite directly). Overwrites that
     * name aliases, or whose class has several targets, stay: nothing is claimed.
     */
    static int removeUnlocatedOverwrites(ClassNode node, List<String> targets, org.kylepitcock.legacyconnector.loader.transform.mixin1201.HostIndex idx, Stats st) {
        if (targets.size() != 1 || !idx.hasClass(targets.get(0))) return 0;
        int removed = 0;
        for (java.util.Iterator<MethodNode> it = node.methods.iterator(); it.hasNext(); ) {
            MethodNode m = it.next();
            AnnotationNode ow = find(m.invisibleAnnotations, OVERWRITE);
            if (ow == null) ow = find(m.visibleAnnotations, OVERWRITE);
            if (ow == null || ow.values != null && ow.values.contains("aliases")) continue;
            org.kylepitcock.legacyconnector.loader.transform.mixin1201.HostIndex.Lookup lk = idx.methods(targets.get(0), m.name);
            if (lk == null) continue;
            String why = null;
            if (lk.gone()) why = "method " + m.name + " does not exist in " + targets.get(0).replace('/', '.') + " (1.21.1)";
            else if (!lk.declared().isEmpty() && !lk.declared().contains(m.desc)) why = "signature of " + m.name + m.desc + " changed in 1.21.1";
            if (why == null) continue;
            it.remove();
            removed++;
            st.repair.dropped++;
            st.repair.droppedTargets.add("method\t" + targets.get(0) + "." + m.name + m.desc + "\t" + why + "\tOverwrite;");
            st.repair.notes.add("Mixin " + node.name + ": @Overwrite " + m.name + m.desc + " dropped: " + why + " (that method keeps vanilla's behaviour; the rest of the mixin applies)");
        }
        return removed;
    }

    /**
     * Static members of Minecraft 1.20.1 that 1.21.1 removed or reshaped, which a mod reaches through a static mixin accessor/invoker, and the {@code MiscCompat}
     * helper that stands in for them (owner.name to method; a field's helper takes no arguments, a method's has the invoker's own descriptor).
     */
    private static final Map<String, String> REMOVED_STATIC_MEMBERS = Map.of(
            "net/minecraft/advancements/CriteriaTriggers.CRITERIA", "criteriaTriggerMap",
            "net/minecraft/advancements/CriteriaTriggers.register", "registerTrigger",
            "net/minecraft/world/level/levelgen/structure/pools/JigsawPlacement.addPieces", "jigsawAddPieces",
            // 1.21.1's realms player screen has no options background of its own; the constant is answered and can be set (Cumulus's menu themes)
            "com/mojang/realmsclient/gui/screens/RealmsPlayerScreen.OPTIONS_BACKGROUND", "realmsOptionsBackground",
            // a value with '#' names its own helper class
            "net/minecraft/world/item/ArmorItem.ARMOR_MODIFIER_UUID_PER_TYPE", "org/kylepitcock/legacyconnector/v1_20_1/migrate/Round12Compat#armorModifierUuids");

    /**
     * Static fields of Minecraft 1.20.1 that 1.21.1 removed, read and written by a static {@code @Accessor} pair: "owner.FIELD" to "helperClass#name". The getter
     * calls {@code name()} and the setter {@code name(value)}, both with the accessor's own descriptor ({@code TabButton.TEXTURE_LOCATION}: Cumulus Menus swaps
     * the tab sheet for its menu themes; 1.21.1 draws tab buttons from sprites, {@code TabButtonCompat} draws a set sheet the 1.20.1 way).
     */
    static final Map<String, String> REMOVED_STATIC_FIELDS = Map.of(
            "net/minecraft/client/gui/components/TabButton.TEXTURE_LOCATION", "org/kylepitcock/legacyconnector/v1_20_1/migrate/TabButtonCompat#textureLocation");

    /** Instance fields of Minecraft 1.20.1 that 1.21.1 removed, read by a mixin accessor interface: "owner.field" to the {@code Round6Compat} helper (takes the instance). */
    private static final Map<String, String> REMOVED_INSTANCE_FIELDS = Map.ofEntries(
            Map.entry("net/minecraft/server/level/WorldGenRegion.structureManager", "worldGenRegionStructureManager"),
            Map.entry("net/minecraft/server/level/WorldGenRegion.cache", "worldGenRegionCache"),
            Map.entry("net/minecraft/client/renderer/ShaderInstance.blend", "shaderInstanceBlend"),
            Map.entry("com/mojang/blaze3d/vertex/VertexFormat.offsets", "vertexFormatOffsets"),
            Map.entry("net/minecraft/world/entity/AreaEffectCloud.effects", "areaEffectCloudEffects"),
            Map.entry("net/minecraft/network/syncher/SynchedEntityData.itemsById", "synchedEntityDataItemsById"),
            Map.entry("net/minecraft/network/syncher/SynchedEntityData.lock", "synchedEntityDataLock"),
            Map.entry("net/minecraft/world/level/storage/loot/LootPool.entries", "lootPoolEntries"),
            Map.entry("net/minecraft/world/level/block/entity/RandomizableContainerBlockEntity.lootTable", "containerLootTableOf"),
            Map.entry("net/minecraft/world/item/ArmorItem.defaultModifiers", "armorDefaultModifiers"),
            // Forge's StrictNBTIngredient.stack (the class maps onto Ingredient): the stack of a LegacyStrictNBTIngredient subclass, else the ingredient's first item
            Map.entry("net/minecraft/world/item/crafting/Ingredient.stack", "strictIngredientStack"));

    /**
     * Stood-in fields whose 1.21.1 owner stands for a narrower 1.20.1 class: "owner.field" to the static {@code (Object)Z} test that {@code instanceof} of the
     * accessor interface becomes. Forge's StrictNBTIngredient maps onto Ingredient, so "is a strict NBT ingredient" is no test of the class (every ingredient
     * would pass): it asks for the strict data-component ingredient or a 1.20.1 subclass ({@code Round6Compat.isStrictIngredient}).
     */
    static final Map<String, String> STAND_IN_INSTANCE_TESTS = Map.of(
            "net/minecraft/world/item/crafting/Ingredient.stack", "org/kylepitcock/legacyconnector/v1_20_1/migrate/Round6Compat#isStrictIngredient");

    /** The setters of {@link #REMOVED_INSTANCE_FIELDS} fields whose type 1.21.1 changed: "owner.field" to the {@code Round6Compat} helper (takes the instance, then the value). */
    private static final Map<String, String> REMOVED_INSTANCE_FIELD_SETTERS = Map.of(
            "net/minecraft/world/level/storage/loot/LootPool.entries", "setLootPoolEntries",
            "net/minecraft/world/level/block/entity/RandomizableContainerBlockEntity.lootTable", "setContainerLootTableOf",
            "net/minecraft/world/item/ArmorItem.defaultModifiers", "setArmorDefaultModifiers");

    /**
     * An abstract {@code @Accessor getX()} of a field in {@link #REMOVED_INSTANCE_FIELDS} cannot apply (Mixin fails with "No candidates", or the class is dropped and
     * the call site gets an AbstractMethodError). The annotation goes and the mixin leaves its config (a plain interface); call sites ({@code ((Accessor) x).getX()}) go
     * to the migrate helper directly ({@link #redirectStandIns}), the cast included.
     */
    static boolean standInRemovedInstanceAccessor(MethodNode m, String target, String mixinClass, Stats st) {
        return standInRemovedInstanceAccessor(m, target, mixinClass, st, null);
    }

    /**
     * Also an accessor of a field that the stages' call tables rewrite ({@code $get$field} / {@code $set$field} rows of mc-calls.tsv, helper taking the
     * receiver first) when neither hand list has it: its call sites call that helper, exactly as a plain read or write of the field is rewritten.
     */
    static boolean standInRemovedInstanceAccessor(MethodNode m, String target, String mixinClass, Stats st, Mc1201Tables tables) {
        boolean setter = m.desc.endsWith(")V") && Type.getArgumentTypes(m.desc).length == 1;
        if ((m.access & org.objectweb.asm.Opcodes.ACC_ABSTRACT) == 0 || (m.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0 || !(m.desc.startsWith("()") || setter)) return false;
        List<AnnotationNode> owner = m.invisibleAnnotations;
        AnnotationNode a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Accessor;");
        if (a == null) { owner = m.visibleAnnotations; a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Accessor;"); }
        if (a == null) return false;
        String name = null;
        if (a.values != null) for (int i = 0; i + 1 < a.values.size(); i += 2) if ("value".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String s) name = s;
        if (name == null) { // @Accessor without a value names the field after the method: getBlend / isBlend -> blend
            String n = m.name.startsWith("get") && m.name.length() > 3 ? m.name.substring(3) : m.name.startsWith("is") && m.name.length() > 2 ? m.name.substring(2)
                    : m.name.startsWith("set") && m.name.length() > 3 ? m.name.substring(3) : null;
            if (n != null) name = inflect(n);
        }
        if (name == null) return false;
        String helper = (setter ? REMOVED_INSTANCE_FIELD_SETTERS : REMOVED_INSTANCE_FIELDS).get(target + "." + name);
        // a field 1.21.1 still has under this name with another descriptor is a retyping: standInRetypedAccessors gives its callers the helper directly
        McMembers1201.Members host = McMembers1201.get(target);
        final String fieldName = name;
        String fieldDesc = setter ? Type.getArgumentTypes(m.desc)[0].getDescriptor() : Type.getReturnType(m.desc).getDescriptor();
        boolean retyped = host != null && host.fields().stream().anyMatch(f -> f.startsWith(fieldName + ":"))
                && !host.fields().contains(fieldName + ":" + fieldDesc); // same name, another descriptor (same descriptor, new meaning: the row applies)
        if (helper == null && tables != null && !retyped) {
            Mc1201Tables.Call rule = tables.calls.get(target + (setter ? ".$set$" : ".$get$") + name + m.desc);
            if (rule != null && !rule.helper().startsWith("=")) {
                String helperOwner = rule.helper().contains("/") ? rule.helper() : Mc1201Tables.HELPER_PACKAGE + rule.helper();
                String hd = rule.helperDesc() != null ? rule.helperDesc() : "(L" + target + ";" + m.desc.substring(1);
                helper = helperOwner + "|" + rule.helperName() + "|" + hd;
            }
        }
        if (helper == null) return false;
        owner.remove(a);
        st.instanceStandIns.put(mixinClass + "." + m.name + m.desc, helper);
        String test = STAND_IN_INSTANCE_TESTS.get(target + "." + name);
        if (test != null) st.standInInstanceTests.put(mixinClass, test);
        else st.standInInstanceTests.putIfAbsent(mixinClass, target);
        return true;
    }

    /**
     * An abstract instance {@code @Invoker} of a method whose signature changed, where a bridge row ({@code mc-bridges.tsv}) maps the old parameters onto
     * the new ones by position only (moved or dropped, none made up): the invoker is re-declared with the 1.21.1 descriptor, so Mixin finds the target,
     * and the call sites pass the old arguments through a bridge that reorders them ({@link #redirectStandIns}). Such an invoker exists because the
     * target is not public (MoreRed invokes the protected {@code ElementsModel.addQuads}, which lost its last parameter): a helper could not call it.
     */
    static boolean reshapeBridgedInvoker(MethodNode m, String target, String mixinClass, Stats st, Mc1201Tables tables, Mc1201Hierarchy h) {
        if (tables == null || (m.access & org.objectweb.asm.Opcodes.ACC_ABSTRACT) == 0 || (m.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0) return false;
        AnnotationNode a = find(m.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
        if (a == null) a = find(m.visibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
        if (a == null) return false;
        String name = null;
        if (a.values != null) for (int i = 0; i + 1 < a.values.size(); i += 2) if ("value".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String v) name = v;
        if (name == null) name = invokerTargetName(m.name);
        if (name == null || name.startsWith("<")) return false;
        for (Mc1201Tables.Bridge b : tables.bridges) {
            if (!b.oldName().equals(name) || !b.oldDesc().equals(m.desc) || !b.newName().equals(name) || b.ret() != null) continue;
            if (!target.equals(b.owner()) && !h.isSubclassOf(target, b.owner())) continue;
            if (!Type.getReturnType(b.oldDesc()).equals(Type.getReturnType(b.newDesc()))) continue;
            int[] from = positionalMap(b, Type.getArgumentTypes(b.oldDesc()), Type.getArgumentTypes(b.newDesc()));
            if (from == null) continue;
            st.reshapedInvokers.put(mixinClass + "." + m.name + m.desc, new Reshaped(b.newDesc(), from));
            m.desc = b.newDesc();
            m.signature = null;
            m.parameters = null;
            m.invisibleParameterAnnotations = null;
            m.visibleParameterAnnotations = null;
            return true;
        }
        return false;
    }

    /**
     * For each new parameter the old one the row gives it, or null when a row token is anything but a position, "null" or a helper computing the old
     * parameter from new ones ({@code Helper.method@N}), or a new parameter gets none.
     */
    static int[] positionalMap(Mc1201Tables.Bridge b, Type[] oldArgs, Type[] newArgs) {
        List<String> tokens = b.args();
        if (tokens.isEmpty()) {
            if (oldArgs.length > newArgs.length) return null;
            tokens = new ArrayList<>();
            for (int i = 0; i < oldArgs.length; i++) tokens.add(Integer.toString(i));
        }
        if (tokens.size() != oldArgs.length) return null;
        int[] from = new int[newArgs.length];
        java.util.Arrays.fill(from, -1);
        for (int i = 0; i < tokens.size(); i++) {
            String tok = tokens.get(i);
            // an old parameter the bridge computes from the new ones (Helper.method@N) is not passed to the new method either: dropped like "null"
            if (tok.equals("null") || tok.matches("[\\w$.]+@\\d+")) continue;
            if (!tok.matches("\\d+")) return null;
            int j = Integer.parseInt(tok);
            if (j >= newArgs.length || from[j] >= 0 || !oldArgs[i].equals(newArgs[j])) return null;
            from[j] = i;
        }
        for (int f : from) if (f < 0) return null;
        return from;
    }

    /**
     * An abstract instance {@code @Invoker} of a Minecraft method whose 1.20.1 shape 1.21.1 lacks, while the call table ({@code mc-calls.tsv}) already redirects a plain
     * call of that method to a static helper taking the receiver first (Botania's {@code RecipeManagerAccessor.botania_getAll} invokes the private
     * {@code RecipeManager.byType(RecipeType)} returning a Map, which now returns holders). The annotation goes and call sites of the invoker
     * ({@link #redirectStandIns}) call that helper, exactly as a direct call of the method would.
     */
    static boolean standInRemovedInstanceInvoker(MethodNode m, String target, String mixinClass, Stats st, Mc1201Tables tables, Mc1201Hierarchy h) {
        if (tables == null || (m.access & org.objectweb.asm.Opcodes.ACC_ABSTRACT) == 0 || (m.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0) return false;
        List<AnnotationNode> owner = m.invisibleAnnotations;
        AnnotationNode a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
        if (a == null) { owner = m.visibleAnnotations; a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Invoker;"); }
        if (a == null) return false;
        String name = null;
        if (a.values != null) for (int i = 0; i + 1 < a.values.size(); i += 2) if ("value".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String v) name = v;
        if (name == null) name = invokerTargetName(m.name);
        if (name == null || name.startsWith("<") || name.matches("[fm]_\\d+_.*")) return false;
        Mc1201Tables.Call rule = tables.calls.get(target + "." + name + m.desc);
        if (rule == null || rule.helper().startsWith("=") || rule.helperDesc() != null) return false;
        if (!Boolean.FALSE.equals(hasMember(target, name + m.desc, true, h, new java.util.HashSet<>()))) return false; // the host has it: Mixin applies the invoker
        String helperOwner = rule.helper().contains("/") ? rule.helper() : Mc1201Tables.HELPER_PACKAGE + rule.helper();
        Type[] args = Type.getArgumentTypes(m.desc);
        StringBuilder d = new StringBuilder("(L").append(target).append(';');
        for (Type t : args) d.append(t.getDescriptor());
        d.append(')').append(Type.getReturnType(m.desc).getDescriptor());
        owner.remove(a);
        st.instanceStandIns.put(mixinClass + "." + m.name + m.desc, helperOwner + "|" + rule.helperName() + "|" + d);
        st.standInInstanceTests.putIfAbsent(mixinClass, target);
        return true;
    }

    /**
     * A static {@code @Accessor} / {@code @Invoker} with a body (the interface-mixin idiom {@code static Map getX() { throw new AssertionError(); }}) of a Minecraft
     * member that 1.21.1 no longer has cannot apply: Mixin skips the mixin and the call site then fails with {@code NoSuchMethodError getX$mixin$md$...}. For the
     * members in {@link #REMOVED_STATIC_MEMBERS} the annotation is dropped and the body calls the migrate helper, so callers keep working.
     */
    /** Removed static fields whose static setter accessor ({@code static void set(T)}) has a helper too: the getter's helper with {@code set} in front. */
    private static final java.util.Set<String> SETTABLE = java.util.Set.of("com/mojang/realmsclient/gui/screens/RealmsPlayerScreen.OPTIONS_BACKGROUND");

    static boolean standInRemovedStaticMember(MethodNode m, String target, String mixinClass, Stats st) {
        return standInRemovedStaticMember(m, target, mixinClass, st, null);
    }

    /**
     * Also every static {@code @Invoker} of a Minecraft method that 1.21.1 lacks and the call table ({@code mc-calls.tsv}) already redirects to a static helper
     * ({@code PotionBrewing.addMix} to {@code LegacyBrewing.addPotionMix}, ...): the invoker calls that helper, exactly as a plain call of the method would.
     */
    static boolean standInRemovedStaticMember(MethodNode m, String target, String mixinClass, Stats st, Mc1201Tables tables) {
        int acc = m.access;
        if ((acc & org.objectweb.asm.Opcodes.ACC_STATIC) == 0 && (acc & org.objectweb.asm.Opcodes.ACC_ABSTRACT) != 0 && tables != null)
            return standInInstanceInvokerOfStatic(m, target, mixinClass, st, tables);
        if ((acc & org.objectweb.asm.Opcodes.ACC_STATIC) == 0 || (acc & org.objectweb.asm.Opcodes.ACC_ABSTRACT) != 0) return false;
        boolean invoker = false;
        List<AnnotationNode> owner = m.invisibleAnnotations;
        AnnotationNode a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Accessor;");
        if (a == null) a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
        if (a == null) { owner = m.visibleAnnotations; a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Accessor;"); }
        if (a == null) a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
        if (a == null) return false;
        invoker = a.desc.endsWith("Invoker;");
        boolean setter = !invoker && Type.getArgumentTypes(m.desc).length == 1 && Type.getReturnType(m.desc) == Type.VOID_TYPE;
        String name = null;
        if (a.values != null) for (int i = 0; i + 1 < a.values.size(); i += 2) if ("value".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String s) name = s;
        if (name == null && invoker) name = invokerTargetName(m.name);
        if (name == null) return false;
        String field = invoker ? null : REMOVED_STATIC_FIELDS.get(target + "." + name);
        if (!invoker && field == null && tables != null && m.desc.startsWith("()")) {
            // a static getter of a field 1.21.1 removed whose reads the field table ({@code mc-fields.tsv}) already gives to a helper without arguments
            // ({@code PotionBrewing.POTION_MIXES} to {@code LegacyBrewing.potionMixes}: Quark's AccessorPotionBrewing): the accessor calls that helper,
            // exactly as a plain read of the field would
            Mc1201Tables.Field row = tables.fields.get(target + "." + name + ":" + Type.getReturnType(m.desc).getDescriptor());
            if (row != null && "none".equals(row.newDesc()) && row.post().lastIndexOf('.') > 0) {
                int dot = row.post().lastIndexOf('.');
                String cls = row.post().substring(0, dot);
                field = (cls.contains("/") ? cls : Mc1201Tables.HELPER_PACKAGE + cls) + "#" + row.post().substring(dot + 1);
            }
        }
        if (!invoker && !setter && field == null && !m.desc.startsWith("()")) return false;
        String helperOwner = "org/kylepitcock/legacyconnector/v1_20_1/migrate/MiscCompat";
        String helper = field != null ? field : REMOVED_STATIC_MEMBERS.get(target + "." + name);
        if (setter && field == null) {
            helper = REMOVED_STATIC_MEMBERS.get(target + "." + name);
            if (helper == null || !SETTABLE.contains(target + "." + name) || helper.contains("#")) return false;
            helper = "set" + Character.toUpperCase(helper.charAt(0)) + helper.substring(1);
        }
        // a static getter @Accessor of a field the stages' mc-fields rows moved or retyped (1.18.2's PoiType.ARMORER is 1.19's PoiTypes.ARMORER key), when
        // neither hand list above has it: the accessor reads it exactly as a plain read of the field is rewritten
        if (helper == null && !invoker && !setter && tables != null) {
            Mc1201Tables.Field rule = tables.fields.get(target + "." + name + ":" + Type.getReturnType(m.desc).getDescriptor());
            if (rule != null) return standInMovedStaticField(m, owner, a, target, name, mixinClass, st, rule);
        }
        if (helper == null && invoker && tables != null && name.equals("<init>")) {
            // a constructor invoker ({@code @Invoker("<init>") static WoodType create(String)}) of a constructor 1.21.1 lacks: the constructor row's factory
            String ctor = m.desc.substring(0, m.desc.indexOf(')') + 1) + "V";
            Mc1201Tables.Call rule = tables.calls.get(target + ".<init>" + ctor);
            McMembers1201.Members host = McMembers1201.get(target);
            // a row that rewrites the constructor call in place ({@code =args}, {@code =swap}, ...: DoorBlock(Properties) is DoorBlock(BlockSetType, Properties)):
            // no helper to call, the invoker builds the object itself with the 1.21.1 constructor
            if (rule != null && rule.helper().startsWith("=") && ("L" + target + ";").equals(Type.getReturnType(m.desc).getDescriptor()) && host != null
                    && !host.methods().contains("<init>" + ctor)) {
                return standInInPlaceConstructorInvoker(m, owner, a, target, mixinClass, st, rule, host);
            }
            if (rule == null || rule.helper().startsWith("=") || rule.helperDesc() != null && !rule.helperDesc().equals(m.desc)
                    || !("L" + target + ";").equals(Type.getReturnType(m.desc).getDescriptor()) || host == null || host.methods().contains("<init>" + ctor)) return false;
            helperOwner = rule.helper().contains("/") ? rule.helper() : Mc1201Tables.HELPER_PACKAGE + rule.helper();
            helper = rule.helperName();
        }
        if (helper == null && invoker && tables != null) {
            Mc1201Tables.Call rule = tables.calls.get(target + "." + name + m.desc);
            if (rule == null || rule.helper().startsWith("=") || rule.helperDesc() != null && !rule.helperDesc().equals(m.desc)) return false;
            if (Boolean.TRUE.equals(McMembers1201.isStatic(target, name + m.desc))) return false; // the host still has it: Mixin applies the invoker
            helperOwner = rule.helper().contains("/") ? rule.helper() : Mc1201Tables.HELPER_PACKAGE + rule.helper();
            helper = rule.helperName();
        }
        if (helper == null) return false;
        if (helper.contains("#")) {
            helperOwner = helper.substring(0, helper.indexOf('#'));
            helper = helper.substring(helper.indexOf('#') + 1);
        }
        owner.remove(a);
        // a setter's @Mutable goes with its @Accessor: the method is plain code now
        for (List<AnnotationNode> l : java.util.Arrays.asList(m.invisibleAnnotations, m.visibleAnnotations)) {
            if (l != null) l.removeIf(x -> x.desc.equals("Lorg/spongepowered/asm/mixin/Mutable;"));
        }
        st.standIns.put(mixinClass + "." + m.name + m.desc, helperOwner + "#" + helper);
        m.instructions.clear();
        m.tryCatchBlocks.clear();
        if (m.localVariables != null) m.localVariables.clear();
        int slot = 0;
        for (Type t : Type.getArgumentTypes(m.desc)) {
            m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(t.getOpcode(org.objectweb.asm.Opcodes.ILOAD), slot));
            slot += t.getSize();
        }
        m.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, helperOwner,
                helper, invoker || setter || field != null ? m.desc : "()" + Type.getReturnType(m.desc).getDescriptor(), false));
        m.instructions.add(new org.objectweb.asm.tree.InsnNode(Type.getReturnType(m.desc).getOpcode(org.objectweb.asm.Opcodes.IRETURN)));
        m.maxStack = Math.max(slot, 2);
        m.maxLocals = slot;
        return true;
    }

    /**
     * A static constructor {@code @Invoker} ({@code @Invoker("<init>") static DoorBlock create(Properties)}) of a constructor 1.21.1 lacks whose call-table row
     * rewrites the call in place ({@code =args}, {@code =swap}, {@code =pop}, ...): there is no helper to send the callers to, so the invoker's body becomes
     * {@code return new Target(args...)} with the row applied, exactly what a plain {@code new Target(args...)} in the mod becomes (the class was migrated
     * before its mixins are handled, so the row is applied here). The interface leaves its config like the other stand-ins, so its callers cannot call it:
     * they get a private static bridge with the same body ({@link #redirectStandIns}, {@link Stats#ctorStandIns}). Nothing changes when the 1.21.1 class
     * lacks the rewritten constructor or declares it private or package-private. A protected one (the reason the mod had an invoker) is built through
     * {@code ProtectedAccess1201.construct} ({@link ProtectedCalls1201#rewriteProtectedConstructors}): a plain NEW of it from the mod's classes is illegal.
     */
    private static boolean standInInPlaceConstructorInvoker(MethodNode m, List<AnnotationNode> owner, AnnotationNode a, String target, String mixinClass, Stats st,
            Mc1201Tables.Call rule, McMembers1201.Members host) {
        MethodNode body = inPlaceConstructorBody(target, m.desc, rule);
        if (body == null) return false;
        String made = constructorOf(body);
        if (made == null || !host.methods().contains(made)) return false;
        McMembers1201.Members hidden = McMembers1201.hidden(target);
        if (hidden != null && hidden.methods().contains(made)) return false;   // private or package-private: only the generated invoker reaches it
        // a protected constructor (LegacySinglePoolElement's, which an invoker exists for): the mod's classes may not NEW it, the body builds it reflectively
        ProtectedCalls1201.rewriteProtectedConstructors(mixinClass, body);
        owner.remove(a);
        st.ctorStandIns.put(mixinClass + "." + m.name + m.desc, body);
        MethodNode copy = copyOf(body, m.access, m.name);
        m.instructions = copy.instructions;
        m.tryCatchBlocks = new ArrayList<>();
        if (m.localVariables != null) m.localVariables.clear();
        m.maxStack = body.maxStack;
        m.maxLocals = body.maxLocals;
        return true;
    }

    /**
     * A static getter {@code @Accessor} of a field an mc-fields row rewrites: the body is {@code return Target.FIELD;} with the row applied (the new field and its
     * conversion back to the old type, {@link Mc1201Migration#rewriteField}). Callers of the dropped interface get a private copy of that body, as constructor
     * invokers do ({@code ctorStandIns}).
     */
    private static boolean standInMovedStaticField(MethodNode m, List<AnnotationNode> owner, AnnotationNode a, String target, String name, String mixinClass,
            Stats st, Mc1201Tables.Field rule) {
        Type type = Type.getReturnType(m.desc);
        MethodNode body = new MethodNode(org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC | org.objectweb.asm.Opcodes.ACC_SYNTHETIC,
                "lc$fieldAccessor", m.desc, null, null);
        org.objectweb.asm.tree.FieldInsnNode read = new org.objectweb.asm.tree.FieldInsnNode(org.objectweb.asm.Opcodes.GETSTATIC, target, name, type.getDescriptor());
        body.instructions.add(read);
        body.instructions.add(new org.objectweb.asm.tree.InsnNode(type.getOpcode(org.objectweb.asm.Opcodes.IRETURN)));
        try {
            Mc1201Migration.rewriteField(body, read, rule);
        } catch (RuntimeException e) {
            return false;
        }
        body.maxStack = 4;
        body.maxLocals = 0;
        owner.remove(a);
        for (List<AnnotationNode> l : java.util.Arrays.asList(m.invisibleAnnotations, m.visibleAnnotations)) {
            if (l != null) l.removeIf(x -> x.desc.equals("Lorg/spongepowered/asm/mixin/Mutable;"));
        }
        st.ctorStandIns.put(mixinClass + "." + m.name + m.desc, body);
        MethodNode copy = copyOf(body, m.access, m.name);
        m.instructions = copy.instructions;
        m.tryCatchBlocks = new ArrayList<>();
        if (m.localVariables != null) m.localVariables.clear();
        m.maxStack = body.maxStack;
        m.maxLocals = body.maxLocals;
        return true;
    }

    /**
     * {@code static Target name(args) { return new Target(args); }} with the in-place row applied to the constructor call; null when the row does not apply
     * (a malformed {@code =args} row, or one that renames the call away from a constructor).
     */
    static MethodNode inPlaceConstructorBody(String target, String invokerDesc, Mc1201Tables.Call rule) {
        String ctor = invokerDesc.substring(0, invokerDesc.indexOf(')') + 1) + "V";
        MethodNode b = new MethodNode(org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC | org.objectweb.asm.Opcodes.ACC_SYNTHETIC,
                "lc$ctorInvoker", invokerDesc, null, null);
        b.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(org.objectweb.asm.Opcodes.NEW, target));
        b.instructions.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.DUP));
        int slot = 0;
        for (Type t : Type.getArgumentTypes(invokerDesc)) {
            b.instructions.add(new org.objectweb.asm.tree.VarInsnNode(t.getOpcode(org.objectweb.asm.Opcodes.ILOAD), slot));
            slot += t.getSize();
        }
        org.objectweb.asm.tree.MethodInsnNode call = new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESPECIAL, target, "<init>", ctor, false);
        b.instructions.add(call);
        b.instructions.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.ARETURN));
        b.maxLocals = slot;
        try {
            Mc1201Migration.rewriteInPlace(b, call, rule);
        } catch (RuntimeException e) {
            return null;   // a row this call shape does not fit (the plain rewrite would throw the same at a real call site)
        }
        if (!call.name.equals("<init>") || !call.owner.equals(target)) return null;
        int now = 0;
        for (Type t : Type.getArgumentTypes(call.desc)) now += t.getSize();
        // NEW + DUP, the new arguments, the old ones a helper takes, a post hook's DUP and arguments: a generous bound (ClassWriter(0) keeps it as is)
        b.maxStack = 4 + 2 * (slot + now);
        return b;
    }

    /** {@code <init>desc} of the constructor the body calls on its NEW, or null. */
    private static String constructorOf(MethodNode body) {
        for (org.objectweb.asm.tree.AbstractInsnNode in : body.instructions) {
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.getOpcode() == org.objectweb.asm.Opcodes.INVOKESPECIAL && mi.name.equals("<init>")) {
                return "<init>" + mi.desc;
            }
        }
        return null;
    }

    /** A fresh copy of a generated method (own instruction nodes) under another access and name. */
    private static MethodNode copyOf(MethodNode src, int access, String name) {
        MethodNode c = new MethodNode(access, name, src.desc, null, null);
        src.instructions.resetLabels();
        for (org.objectweb.asm.tree.AbstractInsnNode in : src.instructions) in.accept(c);
        c.maxStack = src.maxStack;
        c.maxLocals = src.maxLocals;
        return c;
    }

    /**
     * An instance {@code @Invoker} of a STATIC Minecraft method (Mixin allows it; mods call it on any instance of the target, even one built only for that, as in
     * {@code ((PotionBrewingAccessor) new PotionBrewing()).callAddMix(...)}) whose method 1.21.1 lacks and the call table redirects to a static helper: the
     * annotation goes, the method gets a body calling the helper, and the call sites call the helper without the receiver ({@link #redirectStandIns}).
     * The tables cannot tell a static 1.20.1 method from an instance one, so this takes only rows keyed {@code desc@static} (the same helper as the plain
     * row); an invoker of an instance method goes to {@link #standInRemovedInstanceInvoker} (helper with the receiver first).
     */
    private static boolean standInInstanceInvokerOfStatic(MethodNode m, String target, String mixinClass, Stats st, Mc1201Tables tables) {
        List<AnnotationNode> owner = m.invisibleAnnotations;
        AnnotationNode a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
        if (a == null) { owner = m.visibleAnnotations; a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Invoker;"); }
        if (a == null) return false;
        String name = null;
        if (a.values != null) for (int i = 0; i + 1 < a.values.size(); i += 2) if ("value".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String s) name = s;
        if (name == null) name = invokerTargetName(m.name);
        if (name == null) return false;
        Mc1201Tables.Call rule = tables.calls.get(target + "." + name + m.desc + "@static");
        if (rule == null || rule.helper().startsWith("=") || rule.helperDesc() != null && !rule.helperDesc().equals(m.desc)) return false;
        if (McMembers1201.isStatic(target, name + m.desc) != null) return false;   // the host still has it (static or not): Mixin applies the invoker
        String helperOwner = rule.helper().contains("/") ? rule.helper() : Mc1201Tables.HELPER_PACKAGE + rule.helper();
        owner.remove(a);
        st.staticInvokers.put(mixinClass + "." + m.name + m.desc, helperOwner + "#" + rule.helperName());
        m.access &= ~org.objectweb.asm.Opcodes.ACC_ABSTRACT;
        m.instructions.clear();
        int slot = 1;
        for (Type t : Type.getArgumentTypes(m.desc)) {
            m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(t.getOpcode(org.objectweb.asm.Opcodes.ILOAD), slot));
            slot += t.getSize();
        }
        m.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, helperOwner, rule.helperName(), m.desc, false));
        m.instructions.add(new org.objectweb.asm.tree.InsnNode(Type.getReturnType(m.desc).getOpcode(org.objectweb.asm.Opcodes.IRETURN)));
        m.maxStack = Math.max(slot, 2);
        m.maxLocals = slot;
        return true;
    }

    /**
     * A static {@code @Invoker} of a method that 1.21.1 declares public and static on its target, rewritten to call it directly (what the generated invoker
     * would do); for an interface whose other members {@link #standInRemovedStaticMember} replaced, so it can leave the config. False when it does not apply.
     */
    static boolean directStaticInvoker(MethodNode m, String target, String mixinClass, Stats st) {
        if ((m.access & org.objectweb.asm.Opcodes.ACC_STATIC) == 0 || (m.access & org.objectweb.asm.Opcodes.ACC_ABSTRACT) != 0) return false;
        List<AnnotationNode> owner = m.invisibleAnnotations;
        AnnotationNode a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
        if (a == null) { owner = m.visibleAnnotations; a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Invoker;"); }
        if (a == null) return false;
        String name = null;
        if (a.values != null) for (int i = 0; i + 1 < a.values.size(); i += 2) if ("value".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String v) name = v;
        if (name == null) name = invokerTargetName(m.name);
        if (name == null || name.startsWith("<")) return false;
        if (!Boolean.TRUE.equals(McMembers1201.isStatic(target, name + m.desc))) return false;
        McMembers1201.Members hidden = McMembers1201.hidden(target);
        if (hidden != null && hidden.methods().contains(name + m.desc)) return false;   // private or package-private: only the generated invoker reaches it
        owner.remove(a);
        // the interface may leave the config: its callers go straight to the method ({@link #redirectStandIns})
        st.standIns.put(mixinClass + "." + m.name + m.desc, target + "#" + name);
        m.instructions.clear();
        m.tryCatchBlocks.clear();
        if (m.localVariables != null) m.localVariables.clear();
        int slot = 0;
        for (Type t : Type.getArgumentTypes(m.desc)) {
            m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(t.getOpcode(org.objectweb.asm.Opcodes.ILOAD), slot));
            slot += t.getSize();
        }
        m.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, target, name, m.desc, false));
        m.instructions.add(new org.objectweb.asm.tree.InsnNode(Type.getReturnType(m.desc).getOpcode(org.objectweb.asm.Opcodes.IRETURN)));
        m.maxStack = Math.max(slot, 2);
        m.maxLocals = slot;
        return true;
    }

    /**
     * The static invokers that {@link #standInRemovedStaticMember} stands in in a mixin interface of ANOTHER jar (a library nested in the jar being
     * translated, translated on its own): the jar's calls of them go to the helper too ({@link #redirectStandIns}), since that interface leaves its config.
     * {@code node} is a scratch copy (its methods are rewritten); only {@code st.standIns} is filled.
     */
    static void foreignStandIns(ClassNode node, Mc1201Tables t, Stats st) {
        if ((node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) == 0) return;
        AnnotationNode mixin = find(node.invisibleAnnotations, MIXIN);
        if (mixin == null) mixin = find(node.visibleAnnotations, MIXIN);
        if (mixin == null) return;
        List<String> targets = targets(mixin);
        if (targets.size() != 1) return;
        for (MethodNode m : node.methods) standInRemovedStaticMember(m, targets.get(0), node.name, st, t);
    }

    /** Mixin's default target of an {@code @Invoker} without a value: {@code invokeFoo}/{@code callFoo} invokes {@code foo}. */
    private static String invokerTargetName(String method) {
        for (String prefix : new String[] {"invoke", "call"}) {
            if (method.length() > prefix.length() && method.startsWith(prefix) && Character.isUpperCase(method.charAt(prefix.length()))) {
                return Character.toLowerCase(method.charAt(prefix.length())) + method.substring(prefix.length() + 1);
            }
        }
        return null;
    }

    /**
     * Whether a method still carries an annotation Mixin acts on (its own or MixinExtras'). Others (JetBrains {@code @NotNull} on a stood-in accessor) do not keep
     * an interface in the config: it counted as a plain interface mixin, which cannot target a class ("is not an interface").
     */
    static boolean hasMixinAnnotation(MethodNode m) {
        for (List<AnnotationNode> l : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
            if (l != null) for (AnnotationNode a : l) if (a.desc.startsWith("Lorg/spongepowered/asm/mixin/") || a.desc.startsWith("Lcom/llamalad7/mixinextras/")) return true;
        }
        return false;
    }

    /**
     * Calls of a re-declared invoker with its old descriptor go through a static bridge of the calling class, which passes each old argument to its new
     * position (and leaves the dropped ones out) and calls the invoker with the 1.21.1 descriptor.
     */
    static int redirectReshapedInvokers(Iterable<ClassNode> nodes, Stats st) {
        if (st.reshapedInvokers.isEmpty()) return 0;
        int n = 0;
        for (ClassNode c : nodes) {
            java.util.Set<String> bridges = new HashSet<>();
            List<MethodNode> added = new ArrayList<>();
            for (MethodNode m : c.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                if (!(in instanceof org.objectweb.asm.tree.MethodInsnNode mi) || mi.getOpcode() != org.objectweb.asm.Opcodes.INVOKEINTERFACE) continue;
                Reshaped r = st.reshapedInvokers.get(mi.owner + "." + mi.name + mi.desc);
                if (r == null) continue;
                String bridgeName = "lc$reshapedInvoker$" + mi.name;
                String bridgeDesc = "(L" + mi.owner + ";" + mi.desc.substring(1);
                if (bridges.add(bridgeName + bridgeDesc)) {
                    MethodNode b = new MethodNode(org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC | org.objectweb.asm.Opcodes.ACC_SYNTHETIC, bridgeName, bridgeDesc, null, null);
                    Type[] oldArgs = Type.getArgumentTypes(mi.desc);
                    int[] slots = new int[oldArgs.length];
                    int slot = 1;
                    for (int i = 0; i < oldArgs.length; i++) { slots[i] = slot; slot += oldArgs[i].getSize(); }
                    b.instructions.add(new org.objectweb.asm.tree.VarInsnNode(org.objectweb.asm.Opcodes.ALOAD, 0));
                    for (int j : r.from()) b.instructions.add(new org.objectweb.asm.tree.VarInsnNode(oldArgs[j].getOpcode(org.objectweb.asm.Opcodes.ILOAD), slots[j]));
                    b.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKEINTERFACE, mi.owner, mi.name, r.newDesc(), true));
                    b.instructions.add(new org.objectweb.asm.tree.InsnNode(Type.getReturnType(mi.desc).getOpcode(org.objectweb.asm.Opcodes.IRETURN)));
                    b.maxStack = slot + 1;
                    b.maxLocals = slot;
                    added.add(b);
                }
                m.instructions.set(mi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, c.name, bridgeName, bridgeDesc,
                        (c.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0));
                n++;
            }
            c.methods.addAll(added);
        }
        return n;
    }

    /**
     * Call sites of the stood-in accessors go to the helper directly: the mixin class is out of its config, and a class in a mixin package that no config lists
     * cannot be loaded (Mixin's IllegalClassLoadError), so nothing may reference it.
     */
    static int redirectStandIns(Iterable<ClassNode> nodes, Stats st) {
        if (st.standIns.isEmpty() && st.instanceStandIns.isEmpty() && st.retypedAccessors.isEmpty() && st.staticInvokers.isEmpty() && st.ctorStandIns.isEmpty()
                && st.reshapedInvokers.isEmpty()) return 0;
        int n = redirectRetypedAccessors(nodes, st);
        // constructor invokers rewritten in place: each calling class gets the invoker's body as a private static bridge (the interface cannot be loaded)
        if (!st.ctorStandIns.isEmpty()) for (ClassNode c : nodes) {
            Map<String, String> bridges = new java.util.HashMap<>();
            List<MethodNode> added = new ArrayList<>();
            for (MethodNode m : c.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                if (!(in instanceof org.objectweb.asm.tree.MethodInsnNode mi) || mi.getOpcode() != org.objectweb.asm.Opcodes.INVOKESTATIC) continue;
                String key = mi.owner + "." + mi.name + mi.desc;
                MethodNode body = st.ctorStandIns.get(key);
                if (body == null || c.name.equals(mi.owner)) continue;   // the interface's own body is the stand-in already
                String bridgeName = bridges.get(key);
                if (bridgeName == null) {
                    bridgeName = "lc$ctorInvoker$" + mi.name + (bridges.isEmpty() ? "" : "$" + bridges.size());
                    bridges.put(key, bridgeName);
                    added.add(copyOf(body, org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC | org.objectweb.asm.Opcodes.ACC_SYNTHETIC, bridgeName));
                }
                m.instructions.set(mi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, c.name, bridgeName, mi.desc,
                        (c.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0));
                n++;
            }
            c.methods.addAll(added);
        }
        n += redirectReshapedInvokers(nodes, st);
        // instance invokers of a dropped static method: the call drops its receiver through a static bridge of the calling class
        for (ClassNode c : nodes) {
            java.util.Set<String> bridges = new HashSet<>();
            List<MethodNode> added = new ArrayList<>();
            for (MethodNode m : c.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                if (!(in instanceof org.objectweb.asm.tree.MethodInsnNode mi) || mi.getOpcode() != org.objectweb.asm.Opcodes.INVOKEINTERFACE) continue;
                String helper = st.staticInvokers.get(mi.owner + "." + mi.name + mi.desc);
                if (helper == null) continue;
                String bridgeName = "lc$staticInvoker$" + mi.name;
                String bridgeDesc = "(Ljava/lang/Object;" + mi.desc.substring(1);
                if (bridges.add(bridgeName + bridgeDesc)) {
                    MethodNode b = new MethodNode(org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC | org.objectweb.asm.Opcodes.ACC_SYNTHETIC, bridgeName, bridgeDesc, null, null);
                    int slot = 1;
                    for (Type t : Type.getArgumentTypes(mi.desc)) {
                        b.instructions.add(new org.objectweb.asm.tree.VarInsnNode(t.getOpcode(org.objectweb.asm.Opcodes.ILOAD), slot));
                        slot += t.getSize();
                    }
                    int hash = helper.indexOf('#');
                    b.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, helper.substring(0, hash), helper.substring(hash + 1), mi.desc, false));
                    b.instructions.add(new org.objectweb.asm.tree.InsnNode(Type.getReturnType(mi.desc).getOpcode(org.objectweb.asm.Opcodes.IRETURN)));
                    b.maxStack = Math.max(slot, 2);
                    b.maxLocals = slot;
                    added.add(b);
                }
                m.instructions.set(mi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, c.name, bridgeName, bridgeDesc,
                        (c.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0));
                n++;
            }
            c.methods.addAll(added);
        }
        for (ClassNode c : nodes) {
            java.util.Set<String> bridges = new HashSet<>();
            List<MethodNode> added = new ArrayList<>();
            for (MethodNode m : c.methods) {
            for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                if (!(in instanceof org.objectweb.asm.tree.MethodInsnNode mi) || mi.getOpcode() != org.objectweb.asm.Opcodes.INVOKEINTERFACE) continue;
                String helper = st.instanceStandIns.get(mi.owner + "." + mi.name + mi.desc);
                if (helper == null) continue;
                // ((Accessor) region).getX(): the cast cannot hold (the interface is no longer mixed in), the helper takes the plain object
                if (in.getPrevious() instanceof org.objectweb.asm.tree.TypeInsnNode cast && cast.getOpcode() == org.objectweb.asm.Opcodes.CHECKCAST && cast.desc.equals(mi.owner)) m.instructions.remove(cast);
                if (helper.indexOf('|') > 0) { // an invoker the call table answers: owner|name|descriptor
                    // the helper takes the target class first, but with the accessor cast gone the receiver is typed as whatever the code held
                    // (Blocks.DISPENSER is a Block; a local typed as the interface is Object in the frames): a static bridge of the calling class casts it
                    String[] p = helper.split("\\|", 3);
                    String bridgeName = "lc$invoker$" + mi.name;
                    String bridgeDesc = "(Ljava/lang/Object;" + mi.desc.substring(1);
                    if (bridges.add(bridgeName + bridgeDesc)) added.add(invokerBridge(bridgeName, bridgeDesc, p));
                    m.instructions.set(mi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, c.name, bridgeName, bridgeDesc,
                            (c.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0));
                    n++;
                    continue;
                }
                m.instructions.set(mi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, "org/kylepitcock/legacyconnector/v1_20_1/migrate/Round6Compat",
                        helper, "(Ljava/lang/Object;" + (Type.getArgumentTypes(mi.desc).length == 1 ? Type.getArgumentTypes(mi.desc)[0].getDescriptor() : "") + ")" + Type.getReturnType(mi.desc).getDescriptor(), false));
                n++;
            }
            }
            c.methods.addAll(added);
        }
        // the cast to a stood-in accessor interface stays where the object goes into a local first ((Accessor) data stored, then used): it cannot hold and would load the interface
        java.util.Set<String> standInOwners = new java.util.HashSet<>();
        for (String k : st.instanceStandIns.keySet()) standInOwners.add(k.substring(0, k.indexOf('.')));
        for (String k : st.staticInvokers.keySet()) standInOwners.add(k.substring(0, k.indexOf('.')));
        // a retyped-field accessor interface left without annotations is out of its config: casts to it cannot load it either (one that still applies stays)
        for (String k : st.retypedAccessors.keySet()) { String o = k.substring(0, k.indexOf('.')); if (st.droppedClasses.contains(o)) standInOwners.add(o); }
        if (!standInOwners.isEmpty()) {
            for (ClassNode c : nodes) for (MethodNode m : c.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                if (in instanceof org.objectweb.asm.tree.TypeInsnNode cast && cast.getOpcode() == org.objectweb.asm.Opcodes.CHECKCAST && standInOwners.contains(cast.desc)) { m.instructions.remove(cast); n++; }
                // "x instanceof Accessor" would load the interface too (GTCEu asks it of ingredients): an interface out of its config was mixed into the
                // target and nothing else, so the test is the target class, or the target's own test where the 1.21.1 class is wider than the 1.20.1 one
                else if (in instanceof org.objectweb.asm.tree.TypeInsnNode io && io.getOpcode() == org.objectweb.asm.Opcodes.INSTANCEOF && st.droppedClasses.contains(io.desc)
                        && st.standInInstanceTests.containsKey(io.desc)) {
                    String test = st.standInInstanceTests.get(io.desc);
                    int hash = test.indexOf('#');
                    if (hash < 0) io.desc = test;
                    else m.instructions.set(io, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, test.substring(0, hash), test.substring(hash + 1), "(Ljava/lang/Object;)Z", false));
                    n++;
                }
                // the frames still type the local as the interface: the verifier would load it to check the assignment
                else if (in instanceof org.objectweb.asm.tree.FrameNode fr) {
                    for (List<Object> l : java.util.Arrays.asList(fr.local, fr.stack)) {
                        if (l != null) for (int i = 0; i < l.size(); i++) if (l.get(i) instanceof String t && standInOwners.contains(t)) l.set(i, "java/lang/Object");
                    }
                }
            }
        }
        for (ClassNode c : nodes) for (MethodNode m : c.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions) {
            if (!(in instanceof org.objectweb.asm.tree.MethodInsnNode mi) || mi.getOpcode() != org.objectweb.asm.Opcodes.INVOKESTATIC) continue;
            String helper = st.standIns.get(mi.owner + "." + mi.name + mi.desc);
            if (helper == null) continue;
            int hash = helper.indexOf('#');
            mi.owner = hash < 0 ? "org/kylepitcock/legacyconnector/v1_20_1/migrate/MiscCompat" : helper.substring(0, hash);
            mi.name = helper.substring(hash + 1);
            mi.itf = false;
            n++;
        }
        return n;
    }

    /** {@code (Object receiver, args...)}: casts the receiver to the helper's first parameter type and calls the helper (owner, name, descriptor). */
    private static MethodNode invokerBridge(String name, String desc, String[] helper) {
        MethodNode b = new MethodNode(org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC | org.objectweb.asm.Opcodes.ACC_SYNTHETIC, name, desc, null, null);
        Type[] helperArgs = Type.getArgumentTypes(helper[2]);
        b.instructions.add(new org.objectweb.asm.tree.VarInsnNode(org.objectweb.asm.Opcodes.ALOAD, 0));
        if (helperArgs.length > 0 && helperArgs[0].getSort() == Type.OBJECT && !helperArgs[0].getInternalName().equals("java/lang/Object")) {
            b.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(org.objectweb.asm.Opcodes.CHECKCAST, helperArgs[0].getInternalName()));
        }
        int slot = 1;
        Type[] args = Type.getArgumentTypes(desc);
        for (int i = 1; i < args.length; i++) {
            b.instructions.add(new org.objectweb.asm.tree.VarInsnNode(args[i].getOpcode(org.objectweb.asm.Opcodes.ILOAD), slot));
            slot += args[i].getSize();
        }
        b.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, helper[0], helper[1], helper[2], false));
        b.instructions.add(new org.objectweb.asm.tree.InsnNode(Type.getReturnType(desc).getOpcode(org.objectweb.asm.Opcodes.IRETURN)));
        b.maxStack = Math.max(slot, 2);
        b.maxLocals = slot;
        return b;
    }

    /** An accessor of a retyped field: the Minecraft class, the helper (internal owner, name, descriptor taking the target first) and whether it writes. */
    record Retyped(String target, String owner, String name, String desc, boolean setter) {}

    /**
     * {@code @Accessor} methods of a field whose type 1.21.1 changed ({@code LootPool.entries}: an array in 1.20.1, a List in 1.21.1) cannot apply: Mixin finds no
     * field of that type, and dropping the mixin leaves its callers loading a class of a mixin package that no config lists (Mixin's IllegalClassLoadError). When
     * {@code mc-calls.tsv} has the field's {@code $get$name} / {@code $set$name} rows (the helpers any other 1.20.1 class's reads and writes of it use), the
     * accessor leaves the interface and its call sites go to those helpers ({@link #redirectRetypedAccessors}). Returns the accessors replaced.
     */
    /**
     * Fields whose erased type 1.21.1 kept while the type arguments changed: Forge 1.20.1 patched the colour handler maps to be keyed by registry delegates
     * ({@code Map<Holder.Reference<Block>, BlockColor>}), NeoForge 1.21.1 keys them by the block or item. Their accessors go to the {@code $get$} row like a
     * retyped field's (a holder-keyed view).
     */
    static final java.util.Set<String> REKEYED_FIELDS = java.util.Set.of("net/minecraft/client/color/block/BlockColors.blockColors",
            "net/minecraft/client/color/item/ItemColors.itemColors");

    /**
     * A mixin that adds a mod interface to a Minecraft class, where 1.21.1 gives that class an interface (NeoForge's extension interfaces) with a default
     * method of the same name and descriptor: the class then inherits two defaults and every call of the method throws IncompatibleClassChangeError
     * ("Conflicting default methods"; NeoForge 21 adopted a 1.20.1 library's attribute tooltip API as IAttributeExtension, and the library's own
     * interface still adds its copies). The mixin gets an explicit public method that calls the mod interface's default ({@code Interface.super.m(...)}):
     * in 1.20.1 that default was the only one, so the mod and everything calling the method behave as they did. Nothing is added when the target class or
     * one of its super classes declares the method (a class method wins over defaults) or the mixin declares it itself. Returns the methods added.
     */
    static int resolveDefaultConflicts(ClassNode node, String target, Mc1201Hierarchy h) {
        if ((node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0 || node.interfaces == null || node.interfaces.isEmpty()) return 0;
        if (!h.isMinecraft(target)) return 0;
        java.util.Set<String> own = new java.util.HashSet<>();
        for (MethodNode m : node.methods) own.add(m.name + m.desc);
        int added = 0;
        for (String iface : node.interfaces) {
            ClassNode lib = h.modClass(iface);
            if (lib == null || (lib.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) == 0) continue;
            for (MethodNode d : lib.methods) {
                if ((d.access & (org.objectweb.asm.Opcodes.ACC_ABSTRACT | org.objectweb.asm.Opcodes.ACC_STATIC | org.objectweb.asm.Opcodes.ACC_PRIVATE)) != 0) continue;
                if (d.name.startsWith("<") || !own.add(d.name + d.desc)) continue;
                if (!inheritsInterfaceMethod(target, d.name + d.desc, h)) continue;
                MethodNode bridge = new MethodNode(org.objectweb.asm.Opcodes.ACC_PUBLIC, d.name, d.desc, d.signature, null);
                bridge.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
                int slot = 1;
                for (Type a : Type.getArgumentTypes(d.desc)) {
                    bridge.visitVarInsn(a.getOpcode(org.objectweb.asm.Opcodes.ILOAD), slot);
                    slot += a.getSize();
                }
                bridge.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESPECIAL, iface, d.name, d.desc, true);
                bridge.visitInsn(Type.getReturnType(d.desc).getOpcode(org.objectweb.asm.Opcodes.IRETURN));
                bridge.visitMaxs(0, 0);
                node.methods.add(bridge);
                added++;
            }
        }
        return added;
    }

    /** Whether the Minecraft class {@code target} gets the method {@code nameDesc} only from an interface of its 1.21.1 tree (no class declares it). */
    static boolean inheritsInterfaceMethod(String target, String nameDesc, Mc1201Hierarchy h) {
        List<String> interfaces = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String c = target; c != null && seen.add(c); ) {
            McMembers1201.Members m = McMembers1201.get(c);
            if (m != null && m.methods().contains(nameDesc)) return false;
            List<String> sup = h.supers(c);
            String next = null;
            for (int i = 0; i < sup.size(); i++) {
                if (i == 0 && !Boolean.TRUE.equals(h.isInterface(sup.get(0)))) next = sup.get(0);
                else interfaces.add(sup.get(i));
            }
            c = next;
        }
        for (int i = 0; i < interfaces.size(); i++) {
            String in = interfaces.get(i);
            if (!seen.add(in)) continue;
            McMembers1201.Members m = McMembers1201.get(in);
            if (m != null && m.methods().contains(nameDesc)) return true;
            interfaces.addAll(h.supers(in));
        }
        return false;
    }

    static int standInRetypedAccessors(ClassNode node, String target, Mc1201Hierarchy h, Mc1201Tables t, Stats st) {
        if (!target.startsWith("net/minecraft/") || McMembers1201.get(target) == null) return 0;
        List<MethodNode> gone = new ArrayList<>();
        for (MethodNode m : node.methods) {
            if ((m.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0) continue;
            AnnotationNode acc = find(m.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Accessor;");
            if (acc == null) acc = find(m.visibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Accessor;");
            if (acc == null) continue;
            String field = null;
            if (acc.values != null) for (int i = 0; i + 1 < acc.values.size(); i += 2) if ("value".equals(acc.values.get(i)) && acc.values.get(i + 1) instanceof String v) field = v;
            if (field == null) { // @Accessor without a value: getEntries / setEntries / isX name the field
                String n = m.name;
                n = n.startsWith("get") || n.startsWith("set") ? n.substring(3) : n.startsWith("is") ? n.substring(2) : "";
                if (!n.isEmpty()) field = inflect(n);
            }
            if (field == null) continue;
            Type[] args = Type.getArgumentTypes(m.desc);
            boolean setter = args.length == 1 && Type.getReturnType(m.desc).getSort() == Type.VOID;
            String desc = setter ? args[0].getDescriptor() : args.length == 0 ? Type.getReturnType(m.desc).getDescriptor() : null;
            if (desc == null || desc.equals("J") || desc.equals("D")) continue;
            // only a field 1.21.1 still has under this name with another type (a field it lacks entirely is not a retyping), or one whose type is the same
            // class with other type arguments that Forge had patched (REKEYED_FIELDS)
            boolean rekeyed = REKEYED_FIELDS.contains(target + "." + field);
            if (!rekeyed && (!Boolean.FALSE.equals(hasMember(target, field + ":" + desc, false, h, new java.util.HashSet<>()))
                    || !Boolean.TRUE.equals(hasFieldNamed(target, field, h, new java.util.HashSet<>())))) continue;
            Mc1201Tables.Call row = t.calls.get(target + (setter ? ".$set$" + field + "(" + desc + ")V" : ".$get$" + field + "()" + desc));
            if (row == null || row.helper().startsWith("=")) continue;
            String hdesc = row.helperDesc() != null ? row.helperDesc() : setter ? "(L" + target + ";" + desc + ")V" : "(L" + target + ";)" + desc;
            st.retypedAccessors.put(node.name + "." + m.name + m.desc, new Retyped(target, row.helper(), row.helperName(), hdesc, setter));
            st.repair.notes.add("Mixin " + node.name + ": accessor " + m.name + m.desc + " of " + target + "." + field + " (another type in 1.21.1) goes to "
                    + row.helper().substring(row.helper().lastIndexOf('/') + 1) + "." + row.helperName());
            gone.add(m);
        }
        node.methods.removeAll(gone);
        return gone.size();
    }

    /**
     * Call sites of the accessors {@link #standInRetypedAccessors} replaced: {@code ((Accessor) pool).getEntries()} becomes {@code helper((LootPool) pool)}, a
     * setter {@code helper((LootPool) pool, value)}. When the interface left its config, the casts to it go too ({@link #redirectStandIns} drops them with the
     * other stood-in owners), since loading it would fail.
     */
    static int redirectRetypedAccessors(Iterable<ClassNode> nodes, Stats st) {
        if (st.retypedAccessors.isEmpty()) return 0;
        int n = 0;
        for (ClassNode c : nodes) for (MethodNode m : c.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
            if (!(in instanceof org.objectweb.asm.tree.MethodInsnNode mi) || mi.getOpcode() != org.objectweb.asm.Opcodes.INVOKEINTERFACE) continue;
            Retyped r = st.retypedAccessors.get(mi.owner + "." + mi.name + mi.desc);
            if (r == null) continue;
            org.objectweb.asm.tree.InsnList l = new org.objectweb.asm.tree.InsnList();
            if (r.setter()) l.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.SWAP));
            l.add(new org.objectweb.asm.tree.TypeInsnNode(org.objectweb.asm.Opcodes.CHECKCAST, r.target()));
            if (r.setter()) l.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.SWAP));
            l.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, r.owner(), r.name(), r.desc(), false));
            m.instructions.insertBefore(mi, l);
            m.instructions.remove(mi);
            n++;
        }
        return n;
    }

    private static final String SHADOW = "Lorg/spongepowered/asm/mixin/Shadow;";

    /**
     * Removes the {@code @Accessor} / {@code @Invoker} methods of a single-target Minecraft mixin whose member is provably absent from 1.21.1 (the index
     * answers false, not unknown): an invoker by name and exact descriptor, an accessor by field name and type. Returns the names removed.
     */
    /** The descriptor of the first {@code @Invoker("<init>")} whose constructor the single Minecraft target lacks in 1.21.1, or null (also when unknown). */
    static String missingConstructorInvoker(ClassNode node, List<String> targets) {
        if (targets.size() != 1) return null;
        String target = targets.get(0);
        McMembers1201.Members host = target.startsWith("net/minecraft/") ? McMembers1201.get(target) : null;
        if (host == null) return null;
        for (MethodNode m : node.methods) {
            AnnotationNode inv = find(m.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
            if (inv == null) inv = find(m.visibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
            if (inv == null || inv.values == null) continue;
            String name = null;
            for (int i = 0; i + 1 < inv.values.size(); i += 2) if ("value".equals(inv.values.get(i)) && inv.values.get(i + 1) instanceof String v) name = v;
            if (!"<init>".equals(name)) continue;
            String ctor = "<init>" + m.desc.substring(0, m.desc.indexOf(')') + 1) + "V";
            if (!host.methods().contains(ctor)) return ctor;
        }
        return null;
    }

    static List<String> removeUnresolvableAccessors(ClassNode node, List<String> targets, Mc1201Hierarchy h) {
        List<String> out = new ArrayList<>();
        if (targets.size() != 1) return out;
        String target = targets.get(0);
        if (!target.startsWith("net/minecraft/") || McMembers1201.get(target) == null) return out;
        List<MethodNode> gone = new ArrayList<>();
        for (MethodNode m : node.methods) {
            AnnotationNode inv = find(m.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
            if (inv == null) inv = find(m.visibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
            AnnotationNode acc = find(m.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Accessor;");
            if (acc == null) acc = find(m.visibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Accessor;");
            AnnotationNode a = inv != null ? inv : acc;
            if (a == null) continue;
            String name = null;
            if (a.values != null) for (int i = 0; i + 1 < a.values.size(); i += 2) if ("value".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String v) name = v;
            if (name == null && acc != null && inv == null) { // @Accessor without a value: getEffect / setEffect / isX name the field
                String n = m.name;
                n = n.startsWith("get") || n.startsWith("set") ? n.substring(3) : n.startsWith("is") ? n.substring(2) : "";
                if (!n.isEmpty()) name = inflect(n);
            }
            if (inv != null && "<init>".equals(name)) {
                // a constructor invoker (static, returns the target): constructors are not inherited, so only the target's own count
                String ctor = "<init>" + Type.getMethodDescriptor(Type.VOID_TYPE, Type.getArgumentTypes(m.desc));
                if (!McMembers1201.get(target).methods().contains(ctor) && !enumConstructorInvokerRewritten(m, a, target)) gone.add(m);
                continue;
            }
            if (name == null || name.startsWith("<") || name.matches("[fm]_\\d+_.*")) continue; // an SRG name not mapped here: unknown, not absent
            Boolean found;
            if (inv != null) {
                found = hasMember(target, name + m.desc, true, h, new java.util.HashSet<>());
            } else {
                Type[] args = Type.getArgumentTypes(m.desc);
                String desc = args.length == 1 && Type.getReturnType(m.desc).getSort() == Type.VOID ? args[0].getDescriptor()
                        : args.length == 0 ? Type.getReturnType(m.desc).getDescriptor() : null;
                if (desc == null) continue;
                found = hasMember(target, name + ":" + desc, false, h, new java.util.HashSet<>());
            }
            if (found != null && !found) gone.add(m);
        }
        for (MethodNode m : gone) out.add(m.name + m.desc);
        node.methods.removeAll(gone);
        if (!gone.isEmpty()) {
            // an injector handler of this mixin that calls a removed member would throw NoSuchMethodError where it is injected (in a static initializer
            // that fails the whole class): the handler goes too, so its injection does not happen
            Set<String> removed = new java.util.HashSet<>(out);
            List<MethodNode> handlers = new ArrayList<>();
            for (MethodNode m : node.methods) {
                boolean clinit = m.name.equals("<clinit>");
                if (!clinit && !isInjectorHandler(m)) continue;
                for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                    if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.owner.equals(node.name) && removed.contains(mi.name + mi.desc)) {
                        handlers.add(m);
                        break;
                    }
                }
            }
            // the mixin's static initializer (merged into the target's) cannot go alone: it may set up what the rest uses. The caller drops the mixin
            for (MethodNode m : handlers) if (m.name.equals("<clinit>")) out.add(STATIC_INIT_CALLS_REMOVED);
            handlers.removeIf(m -> m.name.equals("<clinit>"));
            node.methods.removeAll(handlers);
            for (MethodNode m : handlers) out.add(m.name + m.desc + " (an injector calling it)");
        }
        return out;
    }

    /**
     * A static constructor {@code @Invoker} of a Minecraft enum (the idiom that adds an enum constant, {@code create(name, ordinal, ...)}) whose 1.20.1
     * constructor 1.21.1 changed: the invoker becomes a private static method that calls the 1.21.1 constructor (merged into the enum, so the private
     * constructor is reachable). Name and ordinal pass through; the other parameters of the new constructor are matched from the end by type with the
     * old ones (the trailing ones, such as width and height, kept their place), and a new parameter with no match gets null or zero. Only when the
     * enum has exactly one such constructor. Other code finds the constant by name ({@code valueOf}), so removing the invoker failed the whole enum.
     */
    static boolean enumConstructorInvokerRewritten(MethodNode m, AnnotationNode invoker, String target) {
        if ((m.access & org.objectweb.asm.Opcodes.ACC_STATIC) == 0) return false;
        McMembers1201.Members mm = McMembers1201.get(target);
        if (mm == null || !mm.methods().contains("values()[L" + target + ";")) return false;
        Type[] old = Type.getArgumentTypes(m.desc);
        if (old.length < 2 || !old[0].getDescriptor().equals("Ljava/lang/String;") || old[1].getSort() != Type.INT
                || !Type.getReturnType(m.desc).getInternalName().equals(target)) return false;
        String ctor = null;
        for (String md : mm.methods()) {
            if (!md.startsWith("<init>(Ljava/lang/String;I")) continue;
            if (ctor != null) return false;
            ctor = md.substring("<init>".length());
        }
        if (ctor == null) return false;
        Type[] now = Type.getArgumentTypes(ctor);
        // the slot of each old parameter, and which new parameter takes which old one (matched from the end, same type)
        int[] slot = new int[old.length];
        for (int i = 0, s = 0; i < old.length; s += old[i].getSize(), i++) slot[i] = s;
        int[] from = new int[now.length];
        from[0] = 0; from[1] = 1;
        int o = old.length - 1;
        for (int n = now.length - 1; n >= 2; n--) {
            from[n] = -1;
            if (o >= 2 && old[o].equals(now[n])) from[n] = o--;
        }
        org.objectweb.asm.tree.InsnList body = new org.objectweb.asm.tree.InsnList();
        body.add(new org.objectweb.asm.tree.TypeInsnNode(org.objectweb.asm.Opcodes.NEW, target));
        body.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.DUP));
        for (int n = 0; n < now.length; n++) {
            if (from[n] >= 0) body.add(new org.objectweb.asm.tree.VarInsnNode(old[from[n]].getOpcode(org.objectweb.asm.Opcodes.ILOAD), slot[from[n]]));
            else switch (now[n].getSort()) {
                case Type.OBJECT, Type.ARRAY -> body.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.ACONST_NULL));
                case Type.LONG -> body.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.LCONST_0));
                case Type.FLOAT -> body.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.FCONST_0));
                case Type.DOUBLE -> body.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.DCONST_0));
                default -> body.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.ICONST_0));
            }
        }
        body.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESPECIAL, target, "<init>", ctor, false));
        body.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.ARETURN));
        if (m.invisibleAnnotations != null) m.invisibleAnnotations.remove(invoker);
        if (m.visibleAnnotations != null) m.visibleAnnotations.remove(invoker);
        m.access = (m.access & ~(org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_PROTECTED | org.objectweb.asm.Opcodes.ACC_ABSTRACT))
                | org.objectweb.asm.Opcodes.ACC_PRIVATE;
        m.instructions = body;
        m.tryCatchBlocks = new ArrayList<>();
        m.localVariables = null;
        m.maxStack = 0; m.maxLocals = 0; // recomputed when the class is written (COMPUTE_MAXS / COMPUTE_FRAMES)
        return true;
    }

    /**
     * The member name Mixin infers from an accessor or invoker name after its prefix ({@code getEntries} -> {@code entries}): an entirely uppercase
     * rest ({@code getCACHED_PARAMETERS}, a constant) stays as it is, as Mixin's own inflection does. Lowercasing it made existing members look absent.
     */
    static String inflect(String rest) {
        return rest.equals(rest.toUpperCase(java.util.Locale.ROOT)) ? rest : Character.toLowerCase(rest.charAt(0)) + rest.substring(1);
    }

    /** In the list of {@link #removeUnresolvableAccessors}: the mixin's static initializer calls a removed member, so the whole mixin is dropped. */
    static final String STATIC_INIT_CALLS_REMOVED = "<clinit> (the mixin's static initializer calls it)";

    /** A method carrying a Mixin or MixinExtras injector annotation (@Inject, @Redirect, @ModifyVariable, @WrapOperation, ...). */
    private static boolean isInjectorHandler(MethodNode m) {
        for (List<AnnotationNode> list : java.util.Arrays.asList(m.invisibleAnnotations, m.visibleAnnotations)) {
            if (list == null) continue;
            for (AnnotationNode a : list) {
                if (a.desc.startsWith("Lorg/spongepowered/asm/mixin/injection/") && !a.desc.contains("/injection/At") && !a.desc.contains("/injection/Slice")
                        || a.desc.startsWith("Lcom/llamalad7/mixinextras/injector/")) return true;
            }
        }
        return false;
    }

    /**
     * The first {@code @Shadow} member of the mixin that its single Minecraft target (and the classes above it) does not have in 1.21.1, or null. Mixin would
     * refuse the whole mixin with an {@code InvalidMixinException} at apply time; dropping it from the config names the reason in the report instead.
     */
    static String missingShadow(ClassNode node, List<String> targets, Mc1201Hierarchy h) {
        if (targets.size() != 1) return null;
        String target = targets.get(0);
        if (!target.startsWith("net/minecraft/") || McMembers1201.get(target) == null) return null;
        for (MethodNode m : node.methods) {
            if (!hasShadow(m.invisibleAnnotations) && !hasShadow(m.visibleAnnotations)) continue;
            if (shadowHasPrefix(m.invisibleAnnotations) || shadowHasPrefix(m.visibleAnnotations)) continue;
            Boolean found = hasMember(target, m.name + m.desc, true, h, new java.util.HashSet<>());
            if (found != null && !found) return m.name + m.desc;
        }
        for (MethodNode m : node.methods) {
            // an @Accessor of a field whose type changed in 1.21.1 (LootPool.entries: array to List) cannot be found by Mixin either
            AnnotationNode acc = find(m.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Accessor;");
            if (acc == null) acc = find(m.visibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Accessor;");
            if (acc == null) continue;
            String field = null;
            if (acc.values != null) for (int i = 0; i + 1 < acc.values.size(); i += 2) if ("value".equals(acc.values.get(i)) && acc.values.get(i + 1) instanceof String s) field = s;
            if (field == null) {
                String n = m.name;
                if (n.startsWith("get") || n.startsWith("set")) n = n.substring(3);
                else if (n.startsWith("is")) n = n.substring(2);
                else continue;
                if (n.isEmpty()) continue;
                field = inflect(n);
            }
            Type[] args = Type.getArgumentTypes(m.desc);
            String desc = args.length == 1 && Type.getReturnType(m.desc).getSort() == Type.VOID ? args[0].getDescriptor()
                    : args.length == 0 ? Type.getReturnType(m.desc).getDescriptor() : null;
            if (desc == null) continue;
            Boolean found = hasMember(target, field + ":" + desc, false, h, new java.util.HashSet<>());
            // the name may not be the field's own (a mapped name): only a field with this name and another type is a change we know of
            Boolean byName = hasFieldNamed(target, field, h, new java.util.HashSet<>());
            if (found != null && !found && Boolean.TRUE.equals(byName)) return m.name + m.desc + " (@Accessor " + field + ")";
        }
        for (FieldNode f : node.fields) {
            if (!hasShadow(f.invisibleAnnotations) && !hasShadow(f.visibleAnnotations)) continue;
            if (shadowHasPrefix(f.invisibleAnnotations) || shadowHasPrefix(f.visibleAnnotations)) continue;
            Boolean found = hasMember(target, f.name + ":" + f.desc, false, h, new java.util.HashSet<>());
            if (found != null && !found) return f.name + ":" + f.desc;
        }
        return null;
    }

    /**
     * A {@code @Shadow} member 1.21.1 no longer has would cost the whole mixin. One that the mixin's own code never touches (declared and left over) is just
     * removed; one that only some injector handlers use takes those handlers with it, so the other injectors of the class still apply. A missing member that
     * ordinary mixin code uses stays, and the mixin is dropped. Returns the number of shadow members removed.
     */
    static int removeUnusedMissingShadows(ClassNode node, List<String> targets, Mc1201Hierarchy h, List<String> notes, Mc1201Tables t) {
        if (targets.size() != 1) return 0;
        String target = targets.get(0);
        if (!target.startsWith("net/minecraft/") || McMembers1201.get(target) == null) return 0;
        java.util.Map<String, Set<MethodNode>> users = new java.util.HashMap<>();
        for (MethodNode m : node.methods) {
            for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                if (in instanceof org.objectweb.asm.tree.FieldInsnNode fi && fi.owner.equals(node.name)) users.computeIfAbsent(fi.name + ":" + fi.desc, k -> new java.util.HashSet<>()).add(m);
                else if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.owner.equals(node.name)) users.computeIfAbsent(mi.name + mi.desc, k -> new java.util.HashSet<>()).add(m);
                else if (in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode id) {
                    for (Object arg : id.bsmArgs) {
                        if (!(arg instanceof org.objectweb.asm.Handle handle) || !handle.getOwner().equals(node.name)) continue;
                        users.computeIfAbsent(handle.getName() + handle.getDesc(), k -> new java.util.HashSet<>()).add(m);
                        users.computeIfAbsent(handle.getName() + ":" + handle.getDesc(), k -> new java.util.HashSet<>()).add(m);
                    }
                }
            }
        }
        List<FieldNode> goneFields = new java.util.ArrayList<>();
        List<MethodNode> goneMethods = new java.util.ArrayList<>();
        Set<MethodNode> handlers = new java.util.LinkedHashSet<>();
        Set<MethodNode> stubbed = new java.util.LinkedHashSet<>();
        for (FieldNode f : node.fields) {
            if (!plainShadow(f.invisibleAnnotations, f.visibleAnnotations) || !Boolean.FALSE.equals(hasMember(target, f.name + ":" + f.desc, false, h, new java.util.HashSet<>()))) continue;
            if (rerouteShadowedField(node, f, target, t)) {
                goneFields.add(f);
                notes.add("Mixin " + node.name + ": shadow field " + f.name + " (retyped in 1.21.1) goes through the migration helpers");
                continue;
            }
            Set<MethodNode> u = users.getOrDefault(f.name + ":" + f.desc, Set.of());
            // the field has a stand-in helper (AreaEffectCloud.effects): reads go to it, the shadow goes
            String helper = REMOVED_INSTANCE_FIELDS.get(target + "." + f.name);
            if (helper != null && redirectFieldReads(node, f, helper)) {
                goneFields.add(f);
                continue;
            }
            if (classifyUsers(u, users, handlers, stubbed)) goneFields.add(f);
        }
        for (MethodNode s : node.methods) {
            if (!plainShadow(s.invisibleAnnotations, s.visibleAnnotations) || !Boolean.FALSE.equals(hasMember(target, s.name + s.desc, true, h, new java.util.HashSet<>()))) continue;
            Set<MethodNode> u = users.getOrDefault(s.name + s.desc, Set.of());
            if (classifyUsers(u, users, handlers, stubbed)) goneMethods.add(s);
        }
        stubbed.removeAll(handlers);
        node.fields.removeAll(goneFields);
        node.methods.removeAll(goneMethods);
        node.methods.removeAll(handlers);
        for (MethodNode m : stubbed) {
            stubToDefault(m);
            notes.add("Mixin " + node.name + ": method " + m.name + " answers a default: it used a @Shadow member that " + target + " no longer has");
        }
        for (MethodNode m : handlers) notes.add("Mixin " + node.name + ": injector " + m.name + " dropped: it uses a @Shadow member that " + target + " no longer has");
        return goneFields.size() + goneMethods.size();
    }

    /**
     * A {@code @Shadow} field whose type changed in 1.21.1 (LootPool.entries: array to List) and whose reads and writes have {@code $get$name} / {@code $set$name}
     * rows in {@code mc-calls.tsv} (the same helpers any other 1.20.1 class gets): the mixin's own accesses go to them with the shadowed object as receiver, so the
     * rest of the mixin (an interface it makes the target implement) still applies. False (nothing changed) when a row is missing or the field is two slots wide.
     */
    static boolean rerouteShadowedField(ClassNode node, FieldNode f, String target, Mc1201Tables t) {
        Mc1201Tables.Call get = t.calls.get(target + ".$get$" + f.name + "()" + f.desc);
        Mc1201Tables.Call set = t.calls.get(target + ".$set$" + f.name + "(" + f.desc + ")V");
        if (get == null || set == null || get.helper().startsWith("=") || set.helper().startsWith("=") || f.desc.equals("J") || f.desc.equals("D")) return false;
        for (MethodNode m : node.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
            if (!(in instanceof org.objectweb.asm.tree.FieldInsnNode fi) || !fi.owner.equals(node.name) || !fi.name.equals(f.name) || !fi.desc.equals(f.desc)) continue;
            int op = fi.getOpcode();
            org.objectweb.asm.tree.InsnList l = new org.objectweb.asm.tree.InsnList();
            if (op == org.objectweb.asm.Opcodes.GETFIELD) {
                l.add(new org.objectweb.asm.tree.TypeInsnNode(org.objectweb.asm.Opcodes.CHECKCAST, target));
                l.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, get.helper(), get.helperName(),
                        get.helperDesc() != null ? get.helperDesc() : "(L" + target + ";)" + f.desc, false));
            } else if (op == org.objectweb.asm.Opcodes.PUTFIELD) {
                l.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.SWAP));
                l.add(new org.objectweb.asm.tree.TypeInsnNode(org.objectweb.asm.Opcodes.CHECKCAST, target));
                l.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.SWAP));
                l.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, set.helper(), set.helperName(),
                        set.helperDesc() != null ? set.helperDesc() : "(L" + target + ";" + f.desc + ")V", false));
            } else continue;
            m.instructions.insertBefore(fi, l);
            m.instructions.remove(fi);
        }
        return true;
    }

    /**
     * A {@code @Shadow} method 1.21.1 no longer has, whose call has a helper in {@code mc-calls.tsv} (Entity.gameEvent(GameEvent) became gameEvent(Holder)): the
     * mixin's own calls go to that helper with the shadowed object as receiver, exactly as the same call does in any other class, and the shadow is removed.
     * Without this the whole mixin dropped, and with it everything else it did (an interface it makes the target implement). Returns the shadows replaced.
     */
    static int rerouteShadowedCalls(ClassNode node, List<String> targets, Mc1201Hierarchy h, Mc1201Tables t) {
        if (targets.size() != 1) return 0;
        String target = targets.get(0);
        if (!target.startsWith("net/minecraft/") || McMembers1201.get(target) == null) return 0;
        List<MethodNode> gone = new ArrayList<>();
        for (MethodNode s : node.methods) {
            if (!plainShadow(s.invisibleAnnotations, s.visibleAnnotations) || !Boolean.FALSE.equals(hasMember(target, s.name + s.desc, true, h, new java.util.HashSet<>()))) continue;
            Mc1201Tables.Call call = null;
            List<String> owners = new ArrayList<>();
            owners.add(target);
            owners.addAll(h.supers(target));
            for (String o : owners) {
                call = t.calls.get(o + "." + s.name + s.desc);
                if (call != null) break;
            }
            if (call == null || call.helper().startsWith("=") || (s.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0) continue;
            String hdesc = call.helperDesc();
            if (hdesc == null) hdesc = "(L" + call.owner() + ";" + s.desc.substring(1);
            for (MethodNode m : node.methods) {
                if (m == s) continue;
                for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                    if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.owner.equals(node.name) && mi.name.equals(s.name) && mi.desc.equals(s.desc)
                            && (mi.getOpcode() == org.objectweb.asm.Opcodes.INVOKEVIRTUAL || mi.getOpcode() == org.objectweb.asm.Opcodes.INVOKESPECIAL)) {
                        m.instructions.set(mi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, call.helper(), call.helperName(), hdesc, false));
                    }
                }
            }
            gone.add(s);
        }
        node.methods.removeAll(gone);
        return gone.size();
    }

    private static final String CAPABILITY_PROVIDER = "legacyconnector/v1_20_1/net/minecraftforge/common/capabilities/CapabilityProvider";

    /**
     * A 1.20.1 mixin into Entity / BlockEntity / ItemStack / Level declares {@code extends CapabilityProvider<Target>}, the superclass those classes have in Forge, so
     * that its code compiles against them. In 1.21.1 none of them has it, and Mixin refuses a mixin whose superclass is not in the target's hierarchy (the whole mixin
     * is lost, with the interfaces it makes the target implement). A mixin class is never instantiated: its superclass becomes Object and its constructor calls
     * Object's. Returns 1 when it changed the class.
     */
    static int detachCapabilityProviderSuper(ClassNode node) {
        if (!CAPABILITY_PROVIDER.equals(node.superName) || (node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0) return 0;
        node.superName = "java/lang/Object";
        for (MethodNode m : node.methods) {
            if (!m.name.equals("<init>")) continue;
            for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.getOpcode() == org.objectweb.asm.Opcodes.INVOKESPECIAL && mi.owner.equals(CAPABILITY_PROVIDER) && mi.name.equals("<init>")) {
                    Type[] args = Type.getArgumentTypes(mi.desc);
                    org.objectweb.asm.tree.InsnList pops = new org.objectweb.asm.tree.InsnList();
                    for (int i = args.length - 1; i >= 0; i--) pops.add(new org.objectweb.asm.tree.InsnNode(args[i].getSize() == 2 ? org.objectweb.asm.Opcodes.POP2 : org.objectweb.asm.Opcodes.POP));
                    m.instructions.insertBefore(mi, pops);
                    m.instructions.set(mi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
                }
            }
        }
        return 1;
    }

    /**
     * Sorts the methods that use a gone {@code @Shadow} member: injector handlers nobody else calls are dropped; a plain or {@code @Unique} helper that only such
     * handlers call goes with them (the feature is skipped, nothing throws); any other plain method (an implemented interface method) answers a default.
     * False when a user is something else (the shadow then stays and the mixin is dropped as before).
     */
    private static boolean classifyUsers(Set<MethodNode> u, java.util.Map<String, Set<MethodNode>> users, Set<MethodNode> handlers, Set<MethodNode> stubbed) {
        for (MethodNode m : u) if (!isLoneHandler(m, users) && !isPlainMethod(m)) return false;
        for (MethodNode m : u) {
            if (isLoneHandler(m, users)) { handlers.add(m); continue; }
            Set<MethodNode> callers = users.getOrDefault(m.name + m.desc, Set.of());
            if (!callers.isEmpty() && (m.access & org.objectweb.asm.Opcodes.ACC_PUBLIC) == 0 && callers.stream().allMatch(c -> isLoneHandler(c, users))) {
                handlers.add(m);
                handlers.addAll(callers);
            } else stubbed.add(m);
        }
        return true;
    }

    /** Reads of a gone shadow field that has a helper ({@link #REMOVED_INSTANCE_FIELDS}) call it; false (nothing changed) when the field is also written. */
    private static boolean redirectFieldReads(ClassNode node, FieldNode f, String helper) {
        List<org.objectweb.asm.tree.FieldInsnNode> reads = new ArrayList<>();
        for (MethodNode m : node.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
            if (in instanceof org.objectweb.asm.tree.FieldInsnNode fi && fi.owner.equals(node.name) && fi.name.equals(f.name) && fi.desc.equals(f.desc)) {
                if (fi.getOpcode() != org.objectweb.asm.Opcodes.GETFIELD) return false;
                reads.add(fi);
            }
        }
        for (MethodNode m : node.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
            if (in instanceof org.objectweb.asm.tree.FieldInsnNode fi && reads.contains(fi))
                m.instructions.set(fi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, "org/kylepitcock/legacyconnector/v1_20_1/migrate/Round6Compat", helper, "(Ljava/lang/Object;)" + f.desc, false));
        }
        return true;
    }

    /** A method with no Mixin annotation at all, no abstract/native/constructor: ordinary code of the mixin (an implemented interface method, a helper). */
    private static boolean isPlainMethod(MethodNode m) {
        if ((m.access & (org.objectweb.asm.Opcodes.ACC_ABSTRACT | org.objectweb.asm.Opcodes.ACC_NATIVE)) != 0 || m.name.startsWith("<")) return false;
        for (List<AnnotationNode> l : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
            if (l != null) for (AnnotationNode a : l) if (ours(a.desc) && !a.desc.equals("Lorg/spongepowered/asm/mixin/Unique;")) return false;
        }
        return true;
    }

    private static void stubToDefault(MethodNode m) {
        m.instructions.clear();
        m.tryCatchBlocks.clear();
        if (m.localVariables != null) m.localVariables.clear();
        Type r = Type.getReturnType(m.desc);
        int op;
        switch (r.getSort()) {
            case Type.VOID -> op = -1;
            case Type.LONG -> { m.instructions.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.LCONST_0)); op = org.objectweb.asm.Opcodes.LRETURN; }
            case Type.FLOAT -> { m.instructions.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.FCONST_0)); op = org.objectweb.asm.Opcodes.FRETURN; }
            case Type.DOUBLE -> { m.instructions.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.DCONST_0)); op = org.objectweb.asm.Opcodes.DRETURN; }
            case Type.OBJECT, Type.ARRAY -> { m.instructions.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.ACONST_NULL)); op = org.objectweb.asm.Opcodes.ARETURN; }
            default -> { m.instructions.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.ICONST_0)); op = org.objectweb.asm.Opcodes.IRETURN; }
        }
        m.instructions.add(new org.objectweb.asm.tree.InsnNode(op < 0 ? org.objectweb.asm.Opcodes.RETURN : op));
        m.maxStack = 2;
    }

    /** An injector handler that no other code of the mixin refers to, so it can be removed on its own. */
    private static boolean isLoneHandler(MethodNode m, java.util.Map<String, Set<MethodNode>> users) {
        if (!users.getOrDefault(m.name + m.desc, Set.of()).isEmpty()) return false;
        List<AnnotationNode> all = new java.util.ArrayList<>();
        if (m.visibleAnnotations != null) all.addAll(m.visibleAnnotations);
        if (m.invisibleAnnotations != null) all.addAll(m.invisibleAnnotations);
        return all.stream().anyMatch(a -> InjectionRepair.isInjector(a.desc));
    }

    private static boolean plainShadow(List<AnnotationNode> invisible, List<AnnotationNode> visible) {
        return (hasShadow(invisible) || hasShadow(visible)) && !shadowHasPrefix(invisible) && !shadowHasPrefix(visible);
    }

    /**
     * A {@code @Shadow} field that 1.21.1 moved from the mixin's target into a superclass (ClientPacketListener.minecraft went to ClientCommonPacketListenerImpl):
     * Mixin only finds shadow fields declared in the target class itself ("@Shadow field x was not located in the target class"). The shadow field is removed and
     * the mixin's own field accesses name the declaring superclass instead; after the merge the code runs in the target, a subclass, so the access is the same.
     * Returns the number of fields retargeted.
     */
    static int retargetInheritedShadowFields(ClassNode node, List<String> targets, Mc1201Hierarchy h) {
        if (targets.size() != 1) return 0;
        String target = targets.get(0);
        if (!target.startsWith("net/minecraft/") || McMembers1201.get(target) == null) return 0;
        McMembers1201.Members own = McMembers1201.get(target);
        java.util.Map<String, String> owners = new java.util.HashMap<>(); // field name + ":" + desc -> declaring superclass
        for (FieldNode f : node.fields) {
            if (!hasShadow(f.invisibleAnnotations) && !hasShadow(f.visibleAnnotations)) continue;
            if (shadowHasPrefix(f.invisibleAnnotations) || shadowHasPrefix(f.visibleAnnotations)) continue;
            String key = f.name + ":" + f.desc;
            if (own.fields().contains(key)) continue;
            String declaring = null;
            for (String s : h.supers(target)) {
                declaring = declaringClass(s, key, h, new java.util.HashSet<>());
                if (declaring != null) break;
            }
            if (declaring != null && declaring.startsWith("net/minecraft/")) owners.put(key, declaring);
        }
        if (owners.isEmpty()) return 0;
        for (MethodNode m : node.methods) {
            for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                if (!(in instanceof org.objectweb.asm.tree.FieldInsnNode fi) || !fi.owner.equals(node.name)) continue;
                String declaring = owners.get(fi.name + ":" + fi.desc);
                if (declaring != null) fi.owner = declaring;
            }
        }
        node.fields.removeIf(f -> owners.containsKey(f.name + ":" + f.desc) && (hasShadow(f.invisibleAnnotations) || hasShadow(f.visibleAnnotations)));
        return owners.size();
    }

    /**
     * A mixin's {@code @Shadow Map<MobEffect, MobEffectInstance> activeEffects} of a living entity: 1.21.1 keys the map by {@code Holder<MobEffect>}, so the mixin's
     * loops over the keys died with a ClassCastException (Roundabout's tickEffects hook). Reads go through a view keyed by MobEffect that writes through.
     */
    static void wrapActiveEffectsShadow(ClassNode node, List<String> targets, Mc1201Hierarchy h) {
        if (targets.size() != 1 || !h.isSubclassOf(targets.get(0), "net/minecraft/world/entity/LivingEntity")) return;
        boolean has = false;
        for (FieldNode f : node.fields) has |= f.name.equals("activeEffects") && f.desc.equals("Ljava/util/Map;") && (hasShadow(f.invisibleAnnotations) || hasShadow(f.visibleAnnotations));
        if (!has) return;
        for (MethodNode m : node.methods) {
            for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                if (in instanceof org.objectweb.asm.tree.FieldInsnNode fi && fi.getOpcode() == org.objectweb.asm.Opcodes.GETFIELD && fi.owner.equals(node.name)
                        && fi.name.equals("activeEffects") && fi.desc.equals("Ljava/util/Map;")) {
                    m.instructions.insert(fi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC,
                            "org/kylepitcock/legacyconnector/v1_20_1/migrate/EffectMapView1201", "of", "(Ljava/util/Map;)Ljava/util/Map;", false));
                }
            }
        }
    }

    /**
     * An abstract {@code @Shadow} method the 1.21.1 target no longer declares itself but inherits from a Minecraft superclass (AbstractMinecart.getHurtTime moved
     * to VehicleEntity): Mixin does not find it in the target class and refuses the whole mixin. The shadow is removed and the mixin's calls go to the declaring class.
     */
    static int retargetInheritedShadowMethods(ClassNode node, List<String> targets, Mc1201Hierarchy h) {
        if (targets.size() != 1) return 0;
        String target = targets.get(0);
        if (!target.startsWith("net/minecraft/") || McMembers1201.get(target) == null) return 0;
        McMembers1201.Members own = McMembers1201.get(target);
        java.util.Map<String, String> owners = new java.util.HashMap<>(); // name+desc -> declaring superclass
        for (MethodNode m : node.methods) {
            if ((m.access & org.objectweb.asm.Opcodes.ACC_ABSTRACT) == 0) continue;
            if (!hasShadow(m.invisibleAnnotations) && !hasShadow(m.visibleAnnotations)) continue;
            if (shadowHasPrefix(m.invisibleAnnotations) || shadowHasPrefix(m.visibleAnnotations)) continue;
            String key = m.name + m.desc;
            if (own.methods().contains(key)) continue;
            String declaring = null;
            for (String s : h.supers(target)) {
                declaring = declaringClass(s, key, h, new java.util.HashSet<>(), true);
                if (declaring != null) break;
            }
            if (declaring != null && declaring.startsWith("net/minecraft/")) owners.put(key, declaring);
        }
        if (owners.isEmpty()) return 0;
        for (MethodNode m : node.methods) {
            for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                if (!(in instanceof org.objectweb.asm.tree.MethodInsnNode mi) || !mi.owner.equals(node.name)) continue;
                String declaring = owners.get(mi.name + mi.desc);
                if (declaring != null) mi.owner = declaring;
            }
        }
        node.methods.removeIf(m -> (m.access & org.objectweb.asm.Opcodes.ACC_ABSTRACT) != 0 && owners.containsKey(m.name + m.desc)
                && (hasShadow(m.invisibleAnnotations) || hasShadow(m.visibleAnnotations)));
        return owners.size();
    }

    private static String declaringClass(String owner, String fieldKey, Mc1201Hierarchy h, java.util.Set<String> seen) {
        return declaringClass(owner, fieldKey, h, seen, false);
    }

    private static String declaringClass(String owner, String fieldKey, Mc1201Hierarchy h, java.util.Set<String> seen, boolean method) {
        if (owner.startsWith("java/") || !seen.add(owner)) return null;
        McMembers1201.Members mm = McMembers1201.get(owner);
        if (mm == null) return null;
        if ((method ? mm.methods() : mm.fields()).contains(fieldKey)) return owner;
        for (String s : h.supers(owner)) {
            String r = declaringClass(s, fieldKey, h, seen, method);
            if (r != null) return r;
        }
        return null;
    }

    private static boolean hasShadow(List<AnnotationNode> list) {
        return find(list, SHADOW) != null;
    }

    private static boolean shadowHasPrefix(List<AnnotationNode> list) {
        AnnotationNode a = find(list, SHADOW);
        return a != null && a.values != null && a.values.contains("prefix");
    }

    /** True/false for a method of a JDK class or interface ({@code name(desc)ret}), null when the class cannot be loaded. */
    private static Boolean jdkHasMethod(String owner, String key) {
        try {
            Class<?> k = Class.forName(owner.replace('/', '.'), false, ClassLoader.getPlatformClassLoader());
            for (java.lang.reflect.Method m : k.getDeclaredMethods()) {
                if ((m.getName() + Type.getMethodDescriptor(m)).equals(key)) return true;
            }
            return false;
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }

    /** True/false when the class chain is known, null when it leaves into classes the index does not know (then nothing is claimed). */
    private static Boolean hasMember(String owner, String key, boolean method, Mc1201Hierarchy h, java.util.Set<String> seen) {
        // Record declares nothing else: without it every member a record lacks (MapDecoration.getType) was "unknown" and the shadow stayed
        if (owner.equals("java/lang/Object") || owner.equals("java/lang/Record")) return method && java.util.Set.of("equals(Ljava/lang/Object;)Z", "hashCode()I", "toString()Ljava/lang/String;").contains(key);
        if (!seen.add(owner)) return false;
        if (!method && owner.startsWith("java/")) return false; // a shadowed field is never one of the JDK's (an interface above the target, BiFunction, made the answer unknown)
        McMembers1201.Members mm = McMembers1201.get(owner);
        if (mm == null) {
            // a JDK interface above the target (MobEffectInstance implements Comparable): its methods are known by reflection, so the answer stays definite
            if (method && owner.startsWith("java/")) return jdkHasMethod(owner, key);
            return null;
        }
        if ((method ? mm.methods() : mm.fields()).contains(key)) return true;
        Boolean result = false;
        for (String s : h.supers(owner)) {
            Boolean r = hasMember(s, key, method, h, seen);
            if (r == null) result = null;
            else if (r) return true;
        }
        return result;
    }

    /** True when the class (or one above it) declares a field of this name, whatever its type; null when the chain leaves the index. */
    private static Boolean hasFieldNamed(String owner, String name, Mc1201Hierarchy h, java.util.Set<String> seen) {
        if (owner.startsWith("java/") || !seen.add(owner)) return false;
        McMembers1201.Members mm = McMembers1201.get(owner);
        if (mm == null) return null;
        for (String f : mm.fields()) if (f.startsWith(name + ":")) return true;
        Boolean result = false;
        for (String s : h.supers(owner)) {
            Boolean r = hasFieldNamed(s, name, h, seen);
            if (r == null) result = null;
            else if (r) return true;
        }
        return result;
    }

    private static final String BUILDER ="Lnet/minecraft/network/syncher/SynchedEntityData$Builder;";
    private static final String CALLBACK = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";

    /**
     * An {@code @Inject} into {@code Entity.defineSynchedData()} (the place a mod defines its own entity data): the method takes the data builder in 1.21.1, so the
     * target gets the new descriptor and the handler {@code (CallbackInfo)} becomes {@code (Builder, CallbackInfo)}; its locals move up by one and the builder is
     * remembered for {@code SynchedEntityData.define}, which the call table redirects to it. Without this the injection silently matches nothing, the entity data
     * the mod's static {@code defineId} reserved is never defined, and every entity of that class fails in its constructor.
     */
    static void defineSynchedDataHandler(MethodNode m) {
        if (!m.desc.equals("(" + CALLBACK + ")V")) return;
        AnnotationNode inject = null;
        for (List<AnnotationNode> list : java.util.Arrays.asList(m.invisibleAnnotations, m.visibleAnnotations)) {
            if (list != null) for (AnnotationNode a : list) if (a.desc.equals("Lorg/spongepowered/asm/mixin/injection/Inject;")) inject = a;
        }
        if (inject == null || inject.values == null) return;
        boolean changed = false;
        for (int i = 0; i + 1 < inject.values.size(); i += 2) {
            if (!"method".equals(inject.values.get(i)) || !(inject.values.get(i + 1) instanceof List<?> l)) continue;
            @SuppressWarnings("unchecked") List<Object> list = (List<Object>) l;
            for (int k = 0; k < list.size(); k++) {
                if (list.get(k) instanceof String s && s.matches("(L[^;]+;)?defineSynchedData(\\(\\)V)?")) {
                    // an owner-qualified selector keeps its owner
                    int semi = s.indexOf(';');
                    list.set(k, (semi >= 0 ? s.substring(0, semi + 1) : "") + "defineSynchedData(" + BUILDER + ")V");
                    changed = true;
                }
            }
        }
        if (!changed) return;
        int slot = (m.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions) {
            if (in instanceof org.objectweb.asm.tree.VarInsnNode v && v.var >= slot) v.var++;
            else if (in instanceof org.objectweb.asm.tree.IincInsnNode v && v.var >= slot) v.var++;
        }
        if (m.localVariables != null) for (org.objectweb.asm.tree.LocalVariableNode lv : m.localVariables) if (lv.index >= slot) lv.index++;
        m.desc = "(" + BUILDER + CALLBACK + ")V";
        m.signature = null;
        org.objectweb.asm.tree.InsnList head = new org.objectweb.asm.tree.InsnList();
        head.add(new org.objectweb.asm.tree.VarInsnNode(org.objectweb.asm.Opcodes.ALOAD, slot));
        head.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, "org/kylepitcock/legacyconnector/v1_20_1/migrate/MigrateContext",
                "remember", "(Ljava/lang/Object;)V", false));
        m.instructions.insert(head);
        m.maxLocals++;
        m.maxStack = Math.max(m.maxStack, 1);
    }

    /**
     * An {@code @Accessor}/{@code @Invoker} without a value takes its target name from the method name ({@code callPutOption} to {@code putOption}), and the
     * refmap (dropped from the config: 1.21.1 runs with Mojang names) is what turned that implied name into the SRG one. Multi-loader mods (Pehkui) write the
     * Yarn-style name there, so without the refmap it names nothing in the target: the invoker is written into the annotation as the Mojang name.
     */
    private static void nameImpliedAccessor(MethodNode m, Map<String, String> names, Ctx ctx) {
        if (names == null || names.isEmpty()) return;
        for (List<AnnotationNode> list : java.util.Arrays.asList(m.invisibleAnnotations, m.visibleAnnotations)) {
            if (list == null) continue;
            for (AnnotationNode a : list) {
                boolean invoker = "Lorg/spongepowered/asm/mixin/gen/Invoker;".equals(a.desc);
                if (!invoker && !"Lorg/spongepowered/asm/mixin/gen/Accessor;".equals(a.desc)) continue;
                if (a.values != null) { boolean has = false; for (int i = 0; i < a.values.size(); i += 2) has |= "value".equals(a.values.get(i)); if (has) continue; }
                String implied = impliedName(m.name, invoker);
                String ref = implied == null ? null : names.get(implied);
                if (ref == null) continue;
                String mapped = mapMember(ref, ctx);
                int paren = mapped.indexOf('(');
                int colon = mapped.indexOf(':');
                int end = paren >= 0 ? paren : colon >= 0 ? colon : mapped.length();
                int semi = mapped.startsWith("L") ? mapped.indexOf(';') : -1;
                String name = mapped.substring(semi >= 0 && semi < end ? semi + 1 : 0, end);
                if (name.isEmpty() || name.equals(implied)) continue;
                if (a.values == null) a.values = new ArrayList<>();
                a.values.add("value");
                a.values.add(name);
                ctx.st.membersRenamed++;
            }
        }
    }

    private static String impliedName(String method, boolean invoker) {
        String[] prefixes = invoker ? new String[] {"call", "invoke"} : new String[] {"get", "set", "is"};
        for (String p : prefixes) {
            if (method.startsWith(p) && method.length() > p.length() && Character.isUpperCase(method.charAt(p.length()))) {
                String rest = method.substring(p.length());
                return inflect(rest);
            }
        }
        return null;
    }

    private static boolean isMissing(String target, Mc1201Hierarchy h) {
        // a Minecraft class 1.21.1 removed that the class table already points at the layer's own stand-in (FrostWalkerEnchantment -> LegacyFrostWalker): nothing to mix into
        if (target.startsWith("org/kylepitcock/legacyconnector/v1_20_1/migrate/")) return true;
        if (target.startsWith("net/minecraftforge/")) return true; // mapClass would have moved it to NeoForge or a facade
        if (target.startsWith("net/minecraft/") || target.startsWith("com/mojang/blaze3d/") || target.startsWith("com/mojang/math/")
                || target.startsWith("net/neoforged/neoforge/")) return !h.isMinecraft(target);
        return false;
    }

    /**
     * A mixin of a method that moved to another class (C rows of mixin-targets.tsv: 1.19 moved the server's resource loading from WorldStem.load to
     * WorldLoader.load; KubeJS 1.18.2 creates its server script manager from the resource manager stored there): when every injector of the class selects
     * that method and the class has no shadow, accessor, invoker or overwrite, the class targets the new owner; descriptors of the selectors are dropped
     * (the method's parameters changed with the move).
     */
    /** {@link #retargetMovedMethod}: the class now targets the new owner. */
    static final String RETARGETED = "retargeted";

    static String retargetMovedMethod(ClassNode node, AnnotationNode mixin, String target) {
        String[] moved = org.kylepitcock.legacyconnector.loader.transform.mixin1201.TargetRemap.movedMethod(target);
        if (moved == null) return null;
        String name = moved[0];
        String newOwner = moved[1];
        String storedOnce = moved[2];
        String newName = moved.length > 3 ? moved[3] : name;
        List<AnnotationNode> injectors = new ArrayList<>();
        for (FieldNode f : node.fields) if (hasMemberAnnotation(f.visibleAnnotations) || hasMemberAnnotation(f.invisibleAnnotations)) return null;
        for (MethodNode m : node.methods) {
            if (hasMemberAnnotation(m.visibleAnnotations) || hasMemberAnnotation(m.invisibleAnnotations)) return null;
            for (List<AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (list == null) continue;
                for (AnnotationNode a : list) {
                    if (!ours(a.desc) || !(a.desc.contains("/injection/") || a.desc.startsWith("Lcom/llamalad7/mixinextras/injector/"))) continue;
                    List<?> methods = null;
                    for (int i = 0; a.values != null && i + 1 < a.values.size(); i += 2) if ("method".equals(a.values.get(i)) && a.values.get(i + 1) instanceof List<?> l) methods = l;
                    if (methods == null || methods.isEmpty()) return null;
                    for (Object sel : methods) {
                        String n = String.valueOf(sel);
                        int paren = n.indexOf('(');
                        if (!(paren < 0 ? n : n.substring(0, paren)).equals(name)) return null;
                    }
                    // a local the injector reaches must be the one local of its type the new method stores once (the row's type); anything else
                    // (another type, an ordinal, index or name of the old body, captured locals) could silently hook another local of the new body
                    String unsafe = localReach(a, m, storedOnce);
                    if (unsafe != null) return target + "." + name + " moved to " + newOwner + "; " + unsafe + ", so the mixin is left out";
                    injectors.add(a);
                }
            }
        }
        if (injectors.isEmpty()) return null;
        for (AnnotationNode a : injectors) {
            for (int i = 0; i + 1 < a.values.size(); i += 2) if ("method".equals(a.values.get(i))) a.values.set(i + 1, new ArrayList<>(List.of(newName)));
        }
        for (int i = 0; i + 1 < mixin.values.size(); i += 2) {
            if (!(mixin.values.get(i + 1) instanceof List<?> list)) continue;
            List<Object> out = new ArrayList<>();
            for (Object o : list) {
                if (o instanceof Type ty && ty.getInternalName().equals(target)) out.add(Type.getObjectType(newOwner));
                else if (o instanceof String str && str.replace('.', '/').equals(target)) out.add(newOwner.replace('/', '.'));
                else out.add(o);
            }
            mixin.values.set(i + 1, out);
        }
        return RETARGETED;
    }

    /** Why an injector's reach into the locals of a moved method is not certain, or null when it is. */
    private static String localReach(AnnotationNode a, MethodNode handler, String storedOnce) {
        for (int i = 0; a.values != null && i + 1 < a.values.size(); i += 2) {
            String key = (String) a.values.get(i);
            if (key.equals("locals")) return "its injector captures locals";
            if (a.desc.endsWith("/ModifyVariable;") && (key.equals("ordinal") || key.equals("index") || key.equals("name")))
                return "its @ModifyVariable selects a local by " + key;
        }
        if (a.desc.endsWith("/ModifyVariable;")) {
            String type = Type.getReturnType(handler.desc).getDescriptor();
            if (!type.equals(storedOnce)) return "its @ModifyVariable modifies a " + type + ", not the " + storedOnce + " the new method stores once";
        }
        return null;
    }

    /** A shadow, accessor, invoker or overwrite: a member that needs the old target class. */
    private static boolean hasMemberAnnotation(List<AnnotationNode> list) {
        if (list == null) return false;
        for (AnnotationNode a : list) {
            if (a.desc.equals("Lorg/spongepowered/asm/mixin/Shadow;") || a.desc.equals("Lorg/spongepowered/asm/mixin/Overwrite;")
                    || a.desc.endsWith("/gen/Accessor;") || a.desc.endsWith("/gen/Invoker;")) return true;
        }
        return false;
    }

    /** Targets of a mixin class (internal names), empty when it is none. */
    static List<String> targetsOf(ClassNode node) {
        AnnotationNode mixin = find(node.invisibleAnnotations, MIXIN);
        if (mixin == null) mixin = find(node.visibleAnnotations, MIXIN);
        return mixin == null ? List.of() : targets(mixin);
    }

    /** Targets of a {@code @Mixin}: class values and string targets (internal names). */
    private static List<String> targets(AnnotationNode mixin) {
        List<String> out = new ArrayList<>();
        if (mixin.values == null) return out;
        for (int i = 0; i + 1 < mixin.values.size(); i += 2) {
            String key = (String) mixin.values.get(i);
            if (!(mixin.values.get(i + 1) instanceof List<?> list)) continue;
            for (Object o : list) {
                if (o instanceof Type ty) out.add(ty.getInternalName());
                else if (key.equals("targets")) out.add(String.valueOf(o).replace('.', '/'));
            }
        }
        return out;
    }

    private record Ctx(Map<String, String> srg, Mc1201Tables t, List<String> targets, Stats st, java.util.function.UnaryOperator<String> forge) {}

    private static void fixAll(List<AnnotationNode> list, Ctx ctx) {
        if (list == null) return;
        for (AnnotationNode a : list) fixAnnotation(a, ctx);
    }

    private static boolean ours(String desc) {
        return desc.startsWith("Lorg/spongepowered/asm/mixin/") || desc.startsWith("Lcom/llamalad7/mixinextras/");
    }

    private static void fixAnnotation(AnnotationNode a, Ctx ctx) {
        if (!ours(a.desc) || a.values == null) return;
        boolean injector = a.desc.contains("/injection/") || a.desc.startsWith("Lcom/llamalad7/mixinextras/injector/") || a.desc.startsWith("Lcom/llamalad7/mixinextras/expression/");
        boolean accessor = a.desc.endsWith("/gen/Accessor;") || a.desc.endsWith("/gen/Invoker;");
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            String key = (String) a.values.get(i);
            Object v = a.values.get(i + 1);
            boolean isAt = a.desc.endsWith("/injection/At;");
            if (a.desc.equals(MIXIN) && key.equals("targets") && v instanceof List<?> l) {
                a.values.set(i + 1, mapEach(l, s -> mapClassName(s, ctx)));
            } else if ((key.equals("method") || key.equals("value") && accessor) && v instanceof List<?> l) {
                a.values.set(i + 1, mapEach(l, s -> mapMember(s, ctx)));
            } else if (key.equals("value") && accessor && v instanceof String s) {
                a.values.set(i + 1, mapMember(s, ctx));
            } else if (key.equals("target") && isAt && v instanceof String s) {
                a.values.set(i + 1, mapAtTarget(s, ctx));
            } else if (v instanceof AnnotationNode nested) {
                fixAnnotation(nested, ctx);
            } else if (v instanceof List<?> l) {
                for (Object o : l) if (o instanceof AnnotationNode nested) fixAnnotation(nested, ctx);
            }
        }
        if (injector) {
            // @Inject(locals = CAPTURE_FAILHARD/FAILEXCEPTION/PRINT) throws when the 1.21.1 locals differ (not covered by require): FAILSOFT skips the injection
            for (int i = 0; i + 1 < a.values.size(); i += 2) {
                if ("locals".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String[] e && e.length == 2 && LOCAL_CAPTURE.equals(e[0])
                        && !"CAPTURE_FAILSOFT".equals(e[1]) && !"NO_CAPTURE".equals(e[1])) {
                    a.values.set(i + 1, new String[] {LOCAL_CAPTURE, "CAPTURE_FAILSOFT"});
                    ctx.st.localsRelaxed++;
                }
            }
            for (int i = 0; i + 1 < a.values.size(); i += 2) {
                if ("require".equals(a.values.get(i)) && a.values.get(i + 1) instanceof Integer n && n > 0) {
                    a.values.set(i + 1, 0);
                    ctx.st.requireRemoved++;
                }
            }
            // allow = N (at most N injection points) throws when 1.21.1 offers more of the same shape. The value is removed, not set to -1: Mixin reads
            // a present allow as max(max(require, 1), allow), so -1 means one; only an absent allow is unlimited
            for (int i = 0; i + 1 < a.values.size(); ) {
                if ("allow".equals(a.values.get(i)) && a.values.get(i + 1) instanceof Integer) {
                    a.values.remove(i + 1);
                    a.values.remove(i);
                    ctx.st.requireRemoved++;
                } else {
                    i += 2;
                }
            }
        }
    }

    private static List<Object> mapEach(List<?> in, java.util.function.UnaryOperator<String> f) {
        List<Object> out = new ArrayList<>(in.size());
        for (Object o : in) out.add(o instanceof String s ? f.apply(s) : o);
        return out;
    }

    private static String mapClassName(String name, Ctx ctx) {
        String internal = name.replace('.', '/');
        String r = ctx.t.classes.get(internal);
        if (r != null && !r.startsWith("org/kylepitcock/")) {
            ctx.st.stringsMoved++;
            return name.indexOf('/') >= 0 ? r : r.replace('/', '.');
        }
        return name;
    }

    private static final Pattern DOTTED_TARGET = Pattern.compile("^([A-Za-z0-9_$]+(?:/[A-Za-z0-9_$]+)+)\\.([A-Za-z0-9_$<>]+)((?:\\(|:).*)?$");

    /**
     * An @At target: {@code Lowner;name(desc)} like every member spec, or the unreferenced dev form {@code pkg/Owner.name(desc)}. In the second form a Forge
     * owner moves like Forge classes do ({@code net/minecraftforge/registries/GameData} to NeoForge's package), then the member rules apply. Mixin drops all
     * whitespace of a member spec before parsing it, and mods rely on that ({@code "net/minecraftforge/registries/GameData. vanillaSnapshot()V"}, AE2's
     * early start-up hook): the spec is read the same way, else the owner kept the Forge package and the injection silently matched nothing.
     */
    static String mapAtTarget(String spec, Ctx ctx) {
        if (spec.chars().anyMatch(Character::isWhitespace)) spec = spec.replaceAll("\\s", "");
        Matcher d = DOTTED_TARGET.matcher(spec);
        if (!d.matches()) return mapMember(spec, ctx);
        String owner = d.group(1);
        String moved = owner;
        if (owner.startsWith("net/minecraftforge/")) {
            if (owner.startsWith("net/minecraftforge/fml/")) moved = "net/neoforged/fml/" + owner.substring("net/minecraftforge/fml/".length());
            else if (owner.startsWith("net/minecraftforge/eventbus/")) moved = "net/neoforged/bus/" + owner.substring("net/minecraftforge/eventbus/".length());
            else moved = "net/neoforged/neoforge/" + owner.substring("net/minecraftforge/".length());
        }
        String r = mapMember("L" + moved + ";" + d.group(2) + (d.group(3) == null ? "" : d.group(3)), ctx);
        int semi = r.indexOf(';');
        if (!r.startsWith("L") || semi < 0) return spec;
        return r.substring(1, semi) + "." + r.substring(semi + 1);
    }

    /** {@code name}, {@code name(desc)ret}, {@code Lowner;name(desc)ret} or {@code Lowner;field:Ldesc;} with Mojang names. */
    private static String mapMember(String spec, Ctx ctx) {
        Matcher m = MEMBER.matcher(spec);
        if (!m.matches()) return spec;
        String ownerPart = m.group(1);
        String name = m.group(2);
        String rest = m.group(3) == null ? "" : m.group(3);
        String owner = ownerPart == null ? null : ownerPart.substring(1, ownerPart.length() - 1);
        String origName = name;
        if (name.length() > 3 && name.charAt(1) == '_') {
            String mojang = ctx.srg.get(name);
            if (mojang != null) name = mojang;
        }
        String desc = rest;
        // member renames: the owner is the 1.20.1 class (annotation owner, or a mixin target)
        List<String> owners = new ArrayList<>();
        if (owner != null) owners.add(owner);
        else owners.addAll(ctx.targets);
        String renamed = null;
        for (String o : owners) {
            String d = descForLookup(desc);
            String r = ctx.t.renamedMember(o, name, d);
            if (!r.equals(name)) {
                renamed = r;
                break;
            }
            // targets were already moved by the class table: look for the old owner too
        }
        if (renamed == null) {
            for (String o : owners) {
                for (var e : ctx.t.classes.entrySet()) {
                    if (e.getValue().equals(o)) {
                        String r = ctx.t.renamedMember(e.getKey(), name, descForLookup(desc));
                        if (!r.equals(name)) renamed = r;
                    }
                }
                if (renamed != null) break;
            }
        }
        if (renamed != null) {
            name = renamed;
            ctx.st.membersRenamed++;
        }
        String newOwner = owner;
        if (owner != null) {
            String c = ctx.t.classes.get(owner);
            if (c != null && !c.startsWith("org/kylepitcock/")) newOwner = c;
            else if (owner.startsWith("net/minecraftforge/")) newOwner = ctx.forge.apply(owner); // Mixin rejects a selector naming another class than the target
        }
        String newDesc = desc.isEmpty() ? desc : mapDescriptor(desc, ctx.t);
        if (newOwner != null && newOwner.equals(owner) && name.equals(origName) && newDesc.equals(desc)) return spec;
        ctx.st.stringsMoved++;
        return (newOwner == null ? "" : "L" + newOwner + ";") + name + newDesc;
    }

    private static String descForLookup(String rest) {
        if (rest.startsWith(":")) return rest.length() > 1 ? rest : ":*";
        int close = rest.indexOf(')');
        return rest.startsWith("(") && close > 0 ? rest : "*";
    }

    /** Class names inside a descriptor that changed in Minecraft (not the compatibility classes that stand in for them in mod code). */
    private static String mapDescriptor(String desc, Mc1201Tables t) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < desc.length()) {
            char c = desc.charAt(i);
            if (c == 'L') {
                int semi = desc.indexOf(';', i);
                if (semi < 0) {
                    out.append(desc, i, desc.length());
                    break;
                }
                String cls = desc.substring(i + 1, semi);
                String r = t.classes.get(cls);
                out.append('L').append(r != null && !r.startsWith("org/kylepitcock/") ? r : cls).append(';');
                i = semi + 1;
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }

    // ---- config -------------------------------------------------------------------------------------------------------------

    /**
     * A mixin config made harmless: no refmap (the annotations are Mojang-named), not required, injectors default to no requirement, and the mixin classes
     * in {@code dropped} (internal names) removed from its lists. Returns the original text when it is not a mixin config.
     */
    static String config(String json, Set<String> dropped, List<String> notes) {
        try {
            JsonElement parsed = JsonParser.parseString(json);
            if (!parsed.isJsonObject()) return json;
            JsonObject root = parsed.getAsJsonObject();
            if (!root.has("package") || !root.has("mixins") && !root.has("client") && !root.has("server")) return json;
            String pkg = root.get("package").getAsString().replace('.', '/') + "/";
            root.remove("refmap");
            root.addProperty("required", false);
            JsonObject injectors = root.has("injectors") && root.get("injectors").isJsonObject() ? root.getAsJsonObject("injectors") : new JsonObject();
            injectors.addProperty("defaultRequire", 0);
            root.add("injectors", injectors);
            for (String section : new String[] {"mixins", "client", "server"}) {
                if (!root.has(section) || !root.get(section).isJsonArray()) continue;
                JsonArray out = new JsonArray();
                for (JsonElement e : root.getAsJsonArray(section)) {
                    String internal = pkg + e.getAsString().replace('.', '/');
                    if (dropped.contains(internal)) {
                        if (notes != null) notes.add("Mixin " + internal + " dropped: its target class does not exist in Minecraft 1.21.1");
                        continue;
                    }
                    out.add(e);
                }
                root.add(section, out);
            }
            return root.toString();
        } catch (RuntimeException e) {
            return json;
        }
    }
}
