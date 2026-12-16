package org.kylepitcock.legacyconnector.loader.transform;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Class structure for the 1.20.1 migration: the classes of the mod jar being translated (declared methods, supertypes) on top of the Minecraft 1.21.1
 * and NeoForge class tree ({@code mc-hierarchy.tsv.gz}, made by {@code tools/dev/gen_mc_hierarchy.py}). The question it answers is "which class on
 * the way up from this receiver or mod class declares the method": a mod class (then the mod's own signature stands) or Minecraft (then the 1.21.1
 * signature applies and the call or override must be migrated).
 */
public final class Mc1201Hierarchy {
    /** Result of walking up from a class looking for a method. */
    public enum Origin { MOD, MINECRAFT, UNKNOWN }

    private record McClass(String superName, String[] interfaces) {}

    private static volatile Map<String, McClass> mc;

    private final Map<String, ClassNode> mod = new HashMap<>();
    /**
     * Classes of the other 1.20.1 jars of the mod set (names after the Forge renames; only the methods the migration tables name are kept, see
     * {@code Forge1201Transformer.scan}). A mod class often extends a library class of another jar ({@code BaseItem}, {@code ItemBlockNBT}): without it the
     * chain above such a class ends in "unknown" and calls through it ({@code super.appendHoverText(...)}) never reach the rules of Minecraft's classes.
     */
    private Map<String, org.kylepitcock.legacyconnector.loader.shim.ClassInfo> peers = Map.of();

    private org.kylepitcock.legacyconnector.loader.shim.ShimIndex shim;

    /**
     * The layer's own classes (the Forge 1.20.1 facades a mod extends, {@code legacyconnector/v1_20_1/net/minecraftforge/...}): their supertypes lead on to
     * the Minecraft classes the rules are keyed by. Without it a mod item extending Forge's {@code ItemFluidContainer} never reached {@code Item}, and
     * its read of 1.19.2's {@code Item.category} kept the plain field access.
     */
    public Mc1201Hierarchy shim(org.kylepitcock.legacyconnector.loader.shim.ShimIndex shim) {
        this.shim = shim;
        return this;
    }

    public Mc1201Hierarchy peers(Map<String, org.kylepitcock.legacyconnector.loader.shim.ClassInfo> peers) {
        this.peers = peers == null ? Map.of() : peers;
        return this;
    }

    /** Adds the classes of the jar being translated. */
    public Mc1201Hierarchy add(ClassNode node) {
        mod.put(node.name, node);
        return this;
    }

    private static Map<String, McClass> mc() {
        Map<String, McClass> m = mc;
        if (m != null) return m;
        synchronized (Mc1201Hierarchy.class) {
            if (mc != null) return mc;
            Map<String, McClass> map = new HashMap<>(16384);
            try (InputStream raw = ForwardStage.D_1201.open("mc-hierarchy.tsv.gz")) {
                if (raw != null) {
                    BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(raw), StandardCharsets.UTF_8));
                    for (String l = r.readLine(); l != null; l = r.readLine()) {
                        String[] f = l.split("\t", -1);
                        if (f.length < 3) continue;
                        map.put(f[0], new McClass(f[1].isEmpty() ? null : f[1], f[2].isEmpty() ? new String[0] : f[2].split(",")));
                    }
                }
            } catch (IOException e) {
                throw new IllegalStateException("Corrupt mc-hierarchy.tsv.gz", e);
            }
            return mc = map;
        }
    }

    private static volatile Map<String, List<String>> children;

    /**
     * Every Minecraft/NeoForge class that is {@code type} or below it (subclasses and implementors, transitively), or null when {@code type} is not one of
     * them or more than {@code cap} classes are below it.
     */
    public static java.util.Set<String> minecraftSubtypes(String type, int cap) {
        Map<String, McClass> m = mc();
        if (!m.containsKey(type)) return null;
        Map<String, List<String>> kids = children;
        if (kids == null) {
            synchronized (Mc1201Hierarchy.class) {
                if ((kids = children) == null) {
                    Map<String, List<String>> k = new HashMap<>();
                    m.forEach((name, c) -> {
                        if (c.superName() != null) k.computeIfAbsent(c.superName(), x -> new java.util.ArrayList<>()).add(name);
                        for (String i : c.interfaces()) k.computeIfAbsent(i, x -> new java.util.ArrayList<>()).add(name);
                    });
                    children = kids = k;
                }
            }
        }
        java.util.Set<String> out = new java.util.TreeSet<>();
        java.util.ArrayDeque<String> todo = new java.util.ArrayDeque<>(List.of(type));
        while (!todo.isEmpty()) {
            String n = todo.pop();
            if (!out.add(n)) continue;
            if (out.size() > cap) return null;
            todo.addAll(kids.getOrDefault(n, List.of()));
        }
        return out;
    }

    /** Test hook: replaces the Minecraft class tree (name to {super, interface...}); {@code null} goes back to the real tree, read again on next use. */
    static void setMinecraftForTests(Map<String, String[]> classes) {
        if (classes == null) {
            mc = null;
        } else {
            Map<String, McClass> map = new HashMap<>();
            classes.forEach((k, v) -> map.put(k, new McClass(v[0], java.util.Arrays.copyOfRange(v, 1, v.length))));
            mc = map;
        }
        children = null;
        mcInterfaces = null;
    }

    public boolean isMinecraft(String name) {
        return mc().containsKey(name);
    }

    public boolean isMod(String name) {
        return mod.containsKey(name);
    }

    /** A non-final class of another mod jar (a peer, not a game class): a class of this jar may keep it as its super class. */
    public boolean isExtensiblePeer(String name) {
        var p = peers.get(name);
        return p != null && !mc().containsKey(name) && (p.access & org.objectweb.asm.Opcodes.ACC_FINAL) == 0
                && (p.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) == 0;
    }

    /**
     * True when a class of the jar or of another translated jar above {@code name}, before the chain reaches a Minecraft/NeoForge class, is concrete (as
     * scanned: the peers keep their jar's access flags).
     */
    public boolean concreteModAncestor(String name) {
        ClassNode self = mod.get(name);
        String c = self != null ? self.superName : (peers.containsKey(name) ? peers.get(name).superName : null);
        for (int guard = 0; guard < 64 && c != null; guard++) {
            int access;
            String sup;
            ClassNode n = mod.get(c);
            if (n != null) {
                access = n.access;
                sup = n.superName;
            } else if (peers.containsKey(c)) {
                access = peers.get(c).access;
                sup = peers.get(c).superName;
            } else {
                return false;
            }
            if ((access & org.objectweb.asm.Opcodes.ACC_ABSTRACT) == 0) return true;
            c = sup;
        }
        return false;
    }

    /** Resolve a protected Entity data field without intercepting a hiding field declared by a mod. */
    boolean inheritsEntityData(String owner, String name, String desc) {
        while (owner != null) {
            if (owner.equals("net/minecraft/world/entity/Entity")) return true;
            ClassNode local = mod.get(owner);
            if (local != null) {
                if (local.fields.stream().anyMatch(field -> field.name.equals(name) && field.desc.equals(desc))) return false;
                owner = local.superName;
                continue;
            }
            var peer = peers.get(owner);
            if (peer != null) {
                if (peer.hasField(name, desc)) return false;
                owner = peer.superName;
                continue;
            }
            McClass vanilla = mc().get(owner);
            owner = vanilla == null ? null : vanilla.superName();
        }
        return false;
    }

    /** True when a class of the mod (or a peer jar) on the way up from {@code owner} declares the field itself: it is not Minecraft's. */
    boolean declaredByModOrPeer(String owner, String name, String desc) {
        while (owner != null) {
            ClassNode local = mod.get(owner);
            if (local != null) {
                if (local.fields.stream().anyMatch(field -> field.name.equals(name) && field.desc.equals(desc))) return true;
                owner = local.superName;
                continue;
            }
            var peer = peers.get(owner);
            if (peer != null) {
                if (peer.hasField(name, desc)) return true;
                owner = peer.superName;
                continue;
            }
            return false;
        }
        return false;
    }

    /** A class of the jar being translated (or of the jars added with it), or null. */
    ClassNode modClass(String name) {
        return mod.get(name);
    }

    /** Direct supertypes (super class first). */
    public List<String> supers(String name) {
        List<String> out = new ArrayList<>(3);
        ClassNode n = mod.get(name);
        if (n != null) {
            if (n.superName != null) out.add(n.superName);
            if (n.interfaces != null) out.addAll(n.interfaces);
            return out;
        }
        McClass c = mc().get(name);
        if (c != null) {
            if (c.superName() != null) out.add(c.superName());
            out.addAll(List.of(c.interfaces()));
            return out;
        }
        var p = peers.get(name);
        if (p != null) {
            if (p.superName != null) out.add(p.superName);
            out.addAll(p.interfaces);
        }
        String standIn = STAND_IN_SUPERS.get(name);
        if (standIn != null) out.add(standIn);
        var layer = p == null && standIn == null && shim != null ? shim.get(name) : null;
        if (layer != null) {
            if (layer.superName != null) out.add(layer.superName);
            out.addAll(layer.interfaces);
            return out;
        }
        if (p == null && standIn == null) {
            // a base class of a native 1.21.1 library (Citadel's AdvancedEntityModel): the Minecraft class above it decides the rules
            var library = NativeClasses1201.info(name);
            if (library != null) out.addAll(library.supers());
        }
        return out;
    }

    /**
     * Stand-in classes of the migrate package that replace a Minecraft/NeoForge class under a new name, with the type whose call rules still apply to them
     * (the quad baking consumer is a {@code VertexConsumer}: {@code vertex(...)}, {@code uv(...)}, {@code endVertex()} are rewritten through it).
     */
    private static final String MIG = "org/kylepitcock/legacyconnector/v1_20_1/migrate/";
    private static final Map<String, String> STAND_IN_SUPERS = Map.ofEntries(
            Map.entry(MIG + "LegacyQuadBakingVertexConsumer", "com/mojang/blaze3d/vertex/VertexConsumer"),
            Map.entry(MIG + "LegacyQuadBakingVertexConsumer$Buffered", MIG + "LegacyQuadBakingVertexConsumer"),
            Map.entry(MIG + "LegacyMeleeAttackGoal", "net/minecraft/world/entity/ai/goal/MeleeAttackGoal"),
            // item and block stand-ins: calls on a mod subclass (this.isEdible()) must reach the rules of Item/Block
            Map.entry(MIG + "LegacyBowlFoodItem", "net/minecraft/world/item/Item"),
            Map.entry(MIG + "LegacyRecordItem", "net/minecraft/world/item/Item"),
            Map.entry(MIG + "LegacyDyeableArmorItem", "net/minecraft/world/item/ArmorItem"),
            Map.entry(MIG + "LegacyHorseArmorItem", "net/minecraft/world/item/AnimalArmorItem"),
            Map.entry(MIG + "LegacyDyeableHorseArmorItem", MIG + "LegacyHorseArmorItem"),
            Map.entry(MIG + "LegacyStemGrownBlock", "net/minecraft/world/level/block/Block"),
            Map.entry(MIG + "LegacyMelonBlock", "net/minecraft/world/level/block/Block"),
            Map.entry(MIG + "LegacySimpleFoiledItem", "net/minecraft/world/item/Item"),
            Map.entry(MIG + "LegacyProjectileDispenseBehavior", "net/minecraft/core/dispenser/DefaultDispenseItemBehavior"),
            // effect stand-in: a mod subclass calling this.addAttributeModifier(...) in its constructor must reach the rules of MobEffect
            Map.entry(MIG + "LegacyAttackDamageMobEffect", "net/minecraft/world/effect/MobEffect"),
            Map.entry(MIG + "LegacyHealthBoostMobEffect", "net/minecraft/world/effect/MobEffect"),
            Map.entry(MIG + "LegacyDustParticleOptionsBase", "net/minecraft/core/particles/ScalableParticleOptionsBase"),
            Map.entry(MIG + "LegacyModelResourceLocation", "net/minecraft/resources/ResourceLocation"),
            // widget stand-ins: a mod subclass overriding render(...) (final in 1.21.1 AbstractWidget) must still be recognised as a widget (#335)
            Map.entry(MIG + "LegacyImageButton", "net/minecraft/client/gui/components/ImageButton"),
            Map.entry(MIG + "LegacyTextAndImageButton", "net/minecraft/client/gui/components/Button"),
            Map.entry(MIG + "LegacyCheckbox", "net/minecraft/client/gui/components/AbstractButton"),
            // 1.19.2 (forward stage C): GuiComponent, which 1.19.3 to 1.20 removed, and Button.OnTooltip; nothing above them has call rules
            Map.entry("org/kylepitcock/legacyconnector/v1_19_2/migrate/LegacyGuiComponent", "java/lang/Object"),
            Map.entry("org/kylepitcock/legacyconnector/v1_19_2/migrate/LegacyButtonOnTooltip", "java/lang/Object"),
            // the layer's own class hierarchy: a mod method that merges two of these at a branch target (a tree grower or its mega variant) needs their common
            // super class for the frame; without it the frame said Object and the JVM rejected the next call (VerifyError, Productive Trees). Kept complete
            // by StandInSupers1201Test: every rename target with a super class other than Object or Enum has its entry
            Map.entry(MIG + "LegacyMegaTreeGrower", MIG + "LegacyTreeGrower"),
            Map.entry(MIG + "LegacyArrowDamageEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyArrowFireEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyArrowInfiniteEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyArrowKnockbackEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyArrowPiercingEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyBindingCurseEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyDamageEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyDigDurabilityEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyDiggingEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyFireAspectEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyFishingSpeedEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyKnockbackEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyLootBonusEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyMendingEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyMultiShotEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyOxygenEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyProtectionEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyQuickChargeEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacySoulSpeedEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacySweepingEdgeEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacySwiftSneakEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyTridentChannelingEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyTridentImpalerEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyTridentLoyaltyEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyTridentRiptideEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyUntouchingEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyVanishingCurseEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyWaterWalkerEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyWaterWorkerEnchantment", MIG + "LegacyEnchantment"),
            Map.entry(MIG + "LegacyCommandRuntimeException", "java/lang/RuntimeException"),
            Map.entry(MIG + "BlueprintCompat$BewlrBlockItem", "net/minecraft/world/item/BlockItem"),
            Map.entry(MIG + "MoonlightCompat$FuelBlockItem", "net/minecraft/world/item/BlockItem"),
            Map.entry(MIG + "FarmersDelightCompat$KelpRollItem", "net/minecraft/world/item/Item"),
            Map.entry(MIG + "MutilCompat$ToggleableSlot", "net/neoforged/neoforge/items/SlotItemHandler"),
            Map.entry(MIG + "LegacySimpleCriterionTrigger", "net/minecraft/advancements/critereon/SimpleCriterionTrigger"),
            Map.entry(MIG + "LegacyLootPoolSingletonSerializer", MIG + "LegacyLootEntrySerializer"),
            Map.entry(MIG + "BlueprintCompat$EmptyTrigger", MIG + "LegacySimpleCriterionTrigger"),
            Map.entry(MIG + "BlueprintCompat$EmptyTrigger$Instance", MIG + "LegacyCriterionInstance"),
            // forward stage B (1.16.5 to 1.18.2 jars): Forge's biome generation builder, a game Builder again; the rules of Builder apply to its calls
            Map.entry("org/kylepitcock/legacyconnector/v1_18_2/world/GenerationSettingsBuilder1182", "net/minecraft/world/level/biome/BiomeGenerationSettings$Builder"));

    /** The super type a stand-in class of the layer is known by here, or null (the completeness test reads it). */
    public static String standInSuper(String name) {
        return STAND_IN_SUPERS.get(name);
    }

    private static volatile Set<String> mcInterfaces;

    /**
     * Whether {@code name} is an interface: from the class itself for the jar's and the other legacy jars' classes and the native libraries; for
     * Minecraft and NeoForge, whether some class of their tree implements it (the tree has no access flags). Null when nothing here knows the class.
     */
    public Boolean isInterface(String name) {
        ClassNode n = mod.get(name);
        if (n != null) return (n.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0;
        var p = peers.get(name);
        if (p != null && !mc().containsKey(name)) return (p.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0;
        if (mc().containsKey(name)) {
            Set<String> i = mcInterfaces;
            if (i == null) {
                Set<String> all = new HashSet<>();
                for (McClass c : mc().values()) if (c.interfaces() != null) all.addAll(java.util.Arrays.asList(c.interfaces()));
                mcInterfaces = i = all;
            }
            return i.contains(name);
        }
        NativeClasses1201.Info info = NativeClasses1201.info(name);
        return info == null ? null : info.isInterface();
    }

    private static volatile Map<String, String> standInSupers;

    /** {@code stand-in-supers.tsv} of every forward stage: the super class of each stand-in class of the stages' helper packages, as its source declares it. */
    static Map<String, String> standInSupers() {
        Map<String, String> m = standInSupers;
        if (m != null) return m;
        Map<String, String> map = new HashMap<>();
        for (ForwardStage stage : ForwardStage.ALL) {
            try (InputStream in = stage.open("stand-in-supers.tsv")) {
                if (in == null) continue;
                for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                    if (l.isBlank() || l.startsWith("#")) continue;
                    String[] p = l.split("\t");
                    if (p.length >= 2) map.put(p[0], p[1]);
                }
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
        }
        standInSupers = m = java.util.Collections.unmodifiableMap(map);
        return m;
    }

    /** True for a class of the jar being translated, of another translated jar of the set, or of Minecraft/NeoForge. */
    public boolean knows(String name) {
        return mod.containsKey(name) || mc().containsKey(name) || peers.containsKey(name);
    }

    /** True when {@code name} is {@code ancestor} or inherits from it through any mix of mod and Minecraft classes. */
    public boolean isSubclassOf(String name, String ancestor) {
        return walk(name, ancestor, new HashSet<>()) == 1;
    }

    /** True when the chain above {@code name} leaves both the jar and Minecraft (a class of another mod): nothing can be said about it. */
    public boolean reachesUnknown(String name) {
        return walk(name, null, new HashSet<>()) == 2;
    }

    private static volatile java.util.Set<String> implementedInterfaces;

    /**
     * Whether a class may inherit from {@code owner}: it does, or a type of its hierarchy is unknown and could lead there. An unknown interface (a library
     * that is not installed) leads only to interfaces: a class whose superclass chain is known cannot reach a class owner (a block entity implementing a
     * missing library's interface is no MobEffectInstance). An owner counts as an interface when a Minecraft class implements it.
     */
    public boolean mayInherit(String name, String owner) {
        if (isSubclassOf(name, owner)) return true;
        if (!reachesUnknown(name)) return false;
        if (chain(name) == null) return true;
        java.util.Set<String> itfs = implementedInterfaces;
        if (itfs == null) {
            java.util.Set<String> s = new HashSet<>();
            for (McClass c : mc().values()) java.util.Collections.addAll(s, c.interfaces());
            implementedInterfaces = itfs = s;
        }
        return itfs.contains(owner);
    }

    /** 1 = found the ancestor, 2 = ran into an unknown class, 0 = neither. */
    private int walk(String name, String ancestor, Set<String> seen) {
        if (name == null || !seen.add(name)) return 0;
        if (name.equals(ancestor)) return 1;
        if (name.equals("java/lang/Object")) return 0;
        if (!mod.containsKey(name) && !mc().containsKey(name) && !peers.containsKey(name) && !STAND_IN_SUPERS.containsKey(name)) {
            if (name.startsWith("java/")) return 0;
            if (NativeClasses1201.info(name) == null) return 2;
        }
        int unknown = 0;
        for (String s : supers(name)) {
            int r = walk(s, ancestor, seen);
            if (r == 1) return 1;
            if (r == 2) unknown = 2;
        }
        return unknown;
    }

    /**
     * Whether a non-synthetic method with this exact signature is declared by
     * any class or interface from this mod jar in the ancestry of {@code owner}.
     * Generated compatibility bridges are synthetic and must not be treated
     * as source declarations when detecting signature collisions.
     */
    boolean hasNonSyntheticModDeclaration(String owner, String name, String desc) {
        return hasNonSyntheticModDeclaration(owner, name, desc, new HashSet<>());
    }

    private boolean hasNonSyntheticModDeclaration(String owner, String name, String desc, Set<String> seen) {
        if (owner == null || !seen.add(owner)) return false;
        ClassNode node = mod.get(owner);
        if (node == null) return false;
        for (MethodNode method : node.methods) {
            if (method.name.equals(name) && method.desc.equals(desc)
                    && (method.access & Opcodes.ACC_SYNTHETIC) == 0) return true;
        }
        for (String parent : supers(owner)) {
            if (hasNonSyntheticModDeclaration(parent, name, desc, seen)) return true;
        }
        return false;
    }

    /**
     * {@link #implementedBelow} for an owner that is a CLASS: only the superclass chain between {@code name} and {@code owner} can implement {@code key}, because
     * the JVM selects a superclass's (abstract) declaration before any interface default, so the interfaces of the class, known or not, never answer it
     * (Create's BlueprintEntity implements Forge and API interfaces; counting them as possible implementations left it without the method 1.21.1 made
     * abstract: AbstractMethodError on the first tick). Null when the superclass chain is not fully known.
     */
    public Boolean implementedBelowInClasses(String name, String owner, String key) {
        List<String> chain = chain(name);
        if (chain == null) return null;
        for (int k = 1; k < chain.size(); k++) {
            String c = chain.get(k);
            if (c.equals(owner) || c.equals("java/lang/Object")) return false;
            ClassNode n = mod.get(c);
            if (n != null) {
                for (MethodNode m : n.methods) if ((m.name + m.desc).equals(key) && (m.access & Opcodes.ACC_ABSTRACT) == 0) return true;
            } else if (peers.containsKey(c) && !mc().containsKey(c)) {
                Integer access = peers.get(c).methods.get(key);
                if (access != null && (access & Opcodes.ACC_ABSTRACT) == 0) return true;
            } else if (mc().containsKey(c)) {
                if (!isSubclassOf(c, owner)) return false;
                McMembers1201.Members members = McMembers1201.get(c);
                if (members != null && members.methods().contains(key)) return true;
            } else {
                var library = NativeClasses1201.info(c);
                if (library != null && library.methods().contains(key)) return true;
            }
        }
        return false;
    }

    /**
     * Whether a supertype of {@code name} (not {@code name} itself) may already implement {@code key} ({@code name+desc}) below the Minecraft type
     * {@code owner} that declares it abstract: a class of a mod jar (any concrete declaration, bridges the migration added included), of another jar of
     * the set, of a native library, or a Minecraft/NeoForge class between the two (one that declares the method at all). Unknown types answer true: the
     * caller must not add the method then. The owner's own (abstract) declaration and everything above it do not count.
     */
    /** True when a supertype of {@code name} that is a class of the jar or of the set (not Minecraft's, not a library's) declares {@code key} abstract. */
    public boolean modSuperDeclaresAbstract(String name, String key) {
        java.util.ArrayDeque<String> todo = new java.util.ArrayDeque<>(supers(name));
        Set<String> seen = new HashSet<>();
        while (!todo.isEmpty()) {
            String s = todo.pop();
            if (s == null || !seen.add(s) || s.startsWith("java/") || mc().containsKey(s)) continue;
            ClassNode n = mod.get(s);
            if (n != null) {
                for (MethodNode m : n.methods) if ((m.name + m.desc).equals(key) && (m.access & Opcodes.ACC_ABSTRACT) != 0) return true;
            } else if (peers.containsKey(s)) {
                Integer access = peers.get(s).methods.get(key);
                if (access != null && (access & Opcodes.ACC_ABSTRACT) != 0) return true;
            } else continue;
            todo.addAll(supers(s));
        }
        return false;
    }

    public boolean implementedBelow(String name, String owner, String key) {
        Set<String> seen = new HashSet<>();
        for (String s : supers(name)) if (implementedBelow(s, owner, key, seen)) return true;
        return false;
    }

    private boolean implementedBelow(String name, String owner, String key, Set<String> seen) {
        if (name == null || !seen.add(name) || name.equals(owner) || name.equals("java/lang/Object")) return false;
        ClassNode n = mod.get(name);
        if (n != null) {
            for (MethodNode m : n.methods) if ((m.name + m.desc).equals(key) && (m.access & Opcodes.ACC_ABSTRACT) == 0) return true;
        } else if (peers.containsKey(name) && !mc().containsKey(name)) {
            Integer access = peers.get(name).methods.get(key);
            if (access != null && (access & Opcodes.ACC_ABSTRACT) == 0) return true;
        } else if (mc().containsKey(name)) {
            // a game class between the mod class and the owner: only one that is itself a subtype of the owner can implement its method
            if (!isSubclassOf(name, owner)) return false;
            McMembers1201.Members members = McMembers1201.get(name);
            if (members != null && members.methods().contains(key)) return true;
        } else if (name.startsWith("java/")) {
            return false;
        } else {
            var library = NativeClasses1201.info(name);
            if (library == null) return !STAND_IN_SUPERS.containsKey(name);
            if (library.methods().contains(key)) return true;
            for (String s : library.supers()) if (implementedBelow(s, owner, key, seen)) return true;
            return false;
        }
        for (String s : supers(name)) if (implementedBelow(s, owner, key, seen)) return true;
        return false;
    }

    /**
     * Who declares {@code name+desc} first when looking from {@code owner} upwards: a class of the mod, Minecraft's own tree (the method is not
     * in the mod, the rule table decides) or unknown. Walks only mod classes and stops at the first Minecraft class: whether Minecraft itself has
     * the method is the rule table's knowledge.
     */
    public Origin declaredIn(String owner, String name, String desc) {
        return declaredIn(owner, name, desc, new HashSet<>(), true);
    }

    /**
     * Like {@link #declaredIn(String, String, String)} but a native library class (GeckoLib 4.9, Curios...) never counts as a declaration: the answer is MOD only
     * for classes of a legacy jar. A library ancestor's 1.21.1-shaped method is the real implementation the mod's old override replaced, not code the mod
     * wrote, so a bridge must not run it in addition to the old method (GeckoLib's {@code renderRecursively} rendered every bone twice per level).
     */
    public Origin declaredInLegacyJars(String owner, String name, String desc) {
        return declaredIn(owner, name, desc, new HashSet<>(), false);
    }

    private Origin declaredIn(String owner, String name, String desc, Set<String> seen) {
        return declaredIn(owner, name, desc, seen, true);
    }

    private Origin declaredIn(String owner, String name, String desc, Set<String> seen, boolean libraries) {
        if (owner == null || !seen.add(owner)) return Origin.MINECRAFT;
        ClassNode n = mod.get(owner);
        if (n == null && peers.containsKey(owner) && !mc().containsKey(owner)) {
            // a class of another jar of the set: its own translation keeps the methods it declares as written, so a declaration counts like the mod's own
            if (peers.get(owner).methods.containsKey(name + desc)) return Origin.MOD;
            Origin result = Origin.MINECRAFT;
            for (String s : supers(owner)) {
                Origin o = declaredIn(s, name, desc, seen, libraries);
                if (o == Origin.MOD) return Origin.MOD;
                if (o == Origin.UNKNOWN) result = Origin.UNKNOWN;
            }
            return result;
        }
        if (n == null) {
            if (mc().containsKey(owner) || owner.startsWith("java/")) return Origin.MINECRAFT;
            var library = NativeClasses1201.info(owner);
            // a facade class of the layer (Forge's INBTSerializable that a mod's tank implements): the host side, like Minecraft's; only its supers can
            // still name a mod class. Without this the answer was UNKNOWN and a call the mod's class inherits from a NeoForge class missed its rule
            // (a tank component's writeToNBT(CompoundTag): NoSuchMethodError on the first save)
            var layerClass = library == null && shim != null ? shim.get(owner) : null;
            if (layerClass != null) {
                Origin result = Origin.MINECRAFT;
                for (String s : supers(owner)) {
                    Origin o = declaredIn(s, name, desc, seen, libraries);
                    if (o == Origin.MOD) return Origin.MOD;
                    if (o == Origin.UNKNOWN) result = Origin.UNKNOWN;
                }
                return result;
            }
            if (library == null) return Origin.UNKNOWN;
            // a native library class declares its 1.21.1 signatures: one it has is a real target, anything else is looked for further up
            if (libraries && library.methods().contains(name + desc)) return Origin.MOD;
            Origin result = Origin.MINECRAFT;
            for (String s : library.supers()) {
                Origin o = declaredIn(s, name, desc, seen, libraries);
                if (o == Origin.MOD) return Origin.MOD;
                if (o == Origin.UNKNOWN) result = Origin.UNKNOWN;
            }
            return result;
        }
        // not a bridge the migration itself added to a parent migrated earlier (synthetic without ACC_BRIDGE, unlike javac's): counting it made the answer depend
        // on the class order, and a child's bridge then ran the parent's twice (entity data defined twice: "Duplicate id value for 9!", nothing spawns)
        for (MethodNode m : n.methods) {
            if (m.name.equals(name) && m.desc.equals(desc) && (m.access & Opcodes.ACC_ABSTRACT) == 0
                    && (m.access & (Opcodes.ACC_SYNTHETIC | Opcodes.ACC_BRIDGE)) != Opcodes.ACC_SYNTHETIC) return Origin.MOD;
        }
        Origin result = Origin.MINECRAFT;
        for (String s : supers(owner)) {
            Origin o = declaredIn(s, name, desc, seen, libraries);
            if (o == Origin.MOD) return Origin.MOD;
            if (o == Origin.UNKNOWN) result = Origin.UNKNOWN;
        }
        return result;
    }

    /**
     * A class writer that recomputes frames (and maxima) with this hierarchy: rewriting calls and constructors changes the stack at branch targets, so the
     * frames of a changed class cannot be kept. Unknown classes (other mods, libraries) fall back to the JVM's class loading, then to Object.
     */
    public org.objectweb.asm.ClassWriter frameWriter() {
        return new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_FRAMES) {
            @Override
            protected String getCommonSuperClass(String a, String b) {
                return commonSuperClass(a, b, () -> super.getCommonSuperClass(a, b));
            }
        };
    }

    /**
     * The superclass of a class of a native 1.21.1 library of the set ({@link NativeClasses1201}), or null when no native jar holds it. Its classes are not
     * peers (those are the translated jars), but a mod merges them with game classes all the same: Tetra's {@code DisabledSlot} (native mutil) and a plain
     * {@code Slot} at one branch target got a frame typed Object (VerifyError at {@code addSlot}).
     */
    private static String nativeSuper(String name) {
        var info = NativeClasses1201.info(name);
        return info == null || info.supers().isEmpty() ? null : info.supers().get(0);
    }

    /** The superclass chain of a class, from the maps of this index or (JDK classes) by reflection; null when a link of the chain is unknown. */
    private List<String> chain(String name) {
        List<String> out = new ArrayList<>();
        String c = name;
        for (int guard = 0; guard < 64 && c != null; guard++) {
            out.add(c);
            if (c.equals("java/lang/Object")) return out;
            String sup;
            ClassNode n = mod.get(c);
            if (n != null) sup = n.superName;
            else if (mc().containsKey(c)) sup = mc().get(c).superName();
            else if (peers.containsKey(c)) sup = peers.get(c).superName;
            // a stand-in class of the layer (LegacyMegaTreeGrower extends LegacyTreeGrower): Productive Trees picks one of two anonymous tree growers, one of
            // each, and without the stand-ins' chain the merged frame said Object, which the JVM rejected at the next use as a tree grower (VerifyError)
            else if (standInSupers().containsKey(c)) sup = standInSupers().get(c);
            else if (NativeClasses1201.info(c) != null) {
                // a class of a native 1.21.1 library jar (a translated mod's menu merging the library's Slot subclass with Minecraft's Slot at a branch target:
                // without its chain the frame said Object and the JVM rejected the next addSlot call, VerifyError)
                List<String> s = NativeClasses1201.info(c).supers();
                sup = s.isEmpty() ? null : s.get(0);
            } else {
                try {
                    Class<?> k = Class.forName(c.replace('/', '.'), false, ClassLoader.getPlatformClassLoader());
                    if (k.isInterface()) return null;
                    Class<?> sk = k.getSuperclass();
                    sup = sk == null ? null : sk.getName().replace('.', '/');
                } catch (ClassNotFoundException | LinkageError e) {
                    return null;
                }
            }
            c = sup;
        }
        return null;
    }

    /** Whether {@code target} is a link of the superclass chain of {@code from}, walking the known links (the class names of the unknown end count). */
    private boolean chainReaches(String from, String target) {
        String c = from;
        for (int guard = 0; guard < 64 && c != null; guard++) {
            if (c.equals(target)) return true;
            ClassNode n = mod.get(c);
            if (n != null) c = n.superName;
            else if (mc().containsKey(c)) c = mc().get(c).superName();
            else if (peers.containsKey(c)) c = peers.get(c).superName;
            else if (nativeSuper(c) != null) c = nativeSuper(c);
            else return false;
        }
        return false;
    }

    private String commonViaChains(String a, String b) {
        List<String> ca = chain(a);
        List<String> cb = chain(b);
        if (ca == null || cb == null) return null;
        for (String x : ca) if (cb.contains(x)) return x;
        return null;
    }

    String commonSuperClass(String a, String b, java.util.function.Supplier<String> fallback) {
        if (a.equals(b)) return a;
        // classes of the other jars of the set count as known: a mod method that merges two types of a library jar (ProjectRed: two CodeChickenLib
        // Transformation subclasses at a branch target) otherwise got a frame typed Object, which the JVM rejects at the next call on it (VerifyError)
        boolean known = (mod.containsKey(a) || mc().containsKey(a) || peers.containsKey(a)) && (mod.containsKey(b) || mc().containsKey(b) || peers.containsKey(b));
        if (!known) {
            // a JDK class next to a Minecraft one (a multi-catch of IllegalArgumentException | ResourceLocationException): the ASM fallback cannot load the Minecraft
            // class and answered Object, a handler frame the JVM rejects when the exception is used as RuntimeException (Mana and Artifice: VerifyError)
            // a mod class and a class of a library that is not in the set (GeoModel of the native GeckoLib): when the library class is a link of the mod class's own
            // chain it is the common type (a ternary of `babyModel : super.getGeoModel()`), where the ASM fallback answered Object (VerifyError, Saint's Dragons)
            if (chainReaches(a, b)) return b;
            if (chainReaches(b, a)) return a;
            String viaChains = commonViaChains(a, b);
            if (viaChains != null) return viaChains;
            try {
                return fallback.get();
            } catch (RuntimeException | LinkageError e) {
                return "java/lang/Object";
            }
        }
        if (isSubclassOf(b, a)) return a;
        if (isSubclassOf(a, b)) return b;
        String c = a;
        for (int guard = 0; guard < 64 && c != null; guard++) {
            ClassNode n = mod.get(c);
            String sup = n != null ? n.superName : (mc().containsKey(c) ? mc().get(c).superName() : (peers.containsKey(c) ? peers.get(c).superName : null));
            if (sup == null) {
                // a class of an installed native library on the way up (Ars Elemental's summons extend native Ars Nouveau entities): its jar names the superclass;
                // stopping here typed the merge of two such mod classes Object, which the JVM rejects where the value is used as an Entity (VerifyError)
                var library = NativeClasses1201.info(c);
                if (library != null && !library.supers().isEmpty()) sup = library.supers().get(0); // the super class comes first
            }
            // a stand-in of the layer on the way up (LegacyMegaTreeGrower under LegacyTreeGrower): stopping here typed the merge Object
            if (sup == null) sup = STAND_IN_SUPERS.get(c);
            if (sup == null) break;
            if (isSubclassOf(b, sup)) return sup;
            c = sup;
        }
        // the chains meet in the JDK, which the walk above does not enter (two exception types of a multi-catch, one extending Exception and the
        // other IllegalArgumentException): the full chains, JDK links included, give their common class instead of Object (a VerifyError at
        // the handler's call of an Exception method)
        String viaChains = commonViaChains(a, b);
        return viaChains != null ? viaChains : "java/lang/Object";
    }

    /** The owner itself and its Minecraft ancestors, nearest first (rule lookup for calls through a subclass of the declaring class). */
    public List<String> minecraftAncestors(String owner) {
        List<String> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        collect(owner, out, seen);
        // every class ends at Object, also one whose supers the index does not know (a table row on java/lang/Object reaches any receiver)
        if (!seen.contains("java/lang/Object") && !owner.startsWith("[")) out.add("java/lang/Object");
        return out;
    }

    private void collect(String name, List<String> out, Set<String> seen) {
        if (name == null || !seen.add(name)) return;
        if (!mod.containsKey(name) && !peers.containsKey(name)) out.add(name);
        for (String s : supers(name)) collect(s, out, seen);
    }
}
