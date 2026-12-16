package org.kylepitcock.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.kylepitcock.legacyconnector.loader.LegacyVersion;
import org.kylepitcock.legacyconnector.loader.shim.ClassInfo;
import org.kylepitcock.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.BasicValue;

/**
 * Calls from one legacy version's mod into classes only another version's mods hold (a 1.12.2 add-on calling a 1.7.10 mod's API, a 1.7.10 mod
 * calling a 1.12.2 library). Each side's game types are its own shim's ({@code legacyconnector/v1_12_2/net/minecraft/item/ItemStack} against
 * {@code legacyconnector/v1_7_10/...}), so the member the caller names does not exist with that descriptor. Three rewrites, all keeping the
 * class's stack map frames valid (classes are written without recomputing them):
 * <ul>
 * <li>a method or field reference whose descriptor holds the caller's game types becomes {@code invokedynamic} linked by
 *     {@code core.crossversion.CrossCalls} (by name, arity and convertible types; arguments and the result converted through the modern object).
 *     Class files before Java 7 cannot hold {@code invokedynamic}: there the call goes to a generated static method of the class that hands the
 *     boxed arguments to {@code CrossCalls.invoke}. A constructor call drops its {@code NEW}/{@code DUP} and becomes a factory call of the same kind;</li>
 * <li>a class that extends or implements another version's class gets a bridge for each of its methods whose signature holds its own game types,
 *     taking the other version's types, so the parent's calls reach the override;</li>
 * <li>a constructor's call of such a parent's constructor converts its arguments in place.</li>
 * </ul>
 * Calls whose descriptors hold no game types link as they are and are not touched.
 *
 * <p>The caller may also be a native 1.21.1 mod ({@link #applyNative}, see {@link NativeCrossCalls}): a mod written for the 1.21.1 release of a library
 * whose names stayed the same, given the library's hosted 1.12.2 or 1.7.10 jar. Its game types are the plain modern classes
 * ({@code net/minecraft/world/level/Level}), mapped to the other version's by {@link #MODERN_TO_LEGACY} (the pairs the runtime's
 * {@code CrossVersion} registrations convert).
 */
public final class CrossVersionCalls {
    static final String CALLS = "org/kylepitcock/legacyconnector/core/crossversion/CrossCalls";
    static final String CONVERT_OWNER = "org/kylepitcock/legacyconnector/core/crossversion/CrossVersion";
    static final String CONVERT_DESC = "(Ljava/lang/Object;Ljava/lang/Class;)Ljava/lang/Object;";
    private static final Handle BOOTSTRAP = new Handle(Opcodes.H_INVOKESTATIC, CALLS, "link",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/String;Ljava/lang/String;I)Ljava/lang/invoke/CallSite;", false);
    private static final String INVOKE_DESC = "(Ljava/lang/Class;Ljava/lang/String;Ljava/lang/String;ILjava/lang/String;[Ljava/lang/Object;)Ljava/lang/Object;";
    static final int STATIC = 0, VIRTUAL = 1, INTERFACE = 2, SPECIAL = 3, NEW = 4, GET_FIELD = 5, PUT_FIELD = 6, GET_STATIC = 7, PUT_STATIC = 8;

    /** Game types of the 1.7.10, 1.12.2 and Beta shims that sit at different paths in another shim. */
    private static final Map<String, String> TO_BETA = Map.of(
            "net/minecraft/nbt/NBTTagCompound", "net/minecraft/nbt/NbtCompound",
            "net/minecraft/tileentity/TileEntity", "net/minecraft/block/entity/BlockEntity",
            "net/minecraft/entity/player/EntityPlayer", "net/minecraft/entity/player/PlayerEntity");
    /** The same for a 1.20.1 mod (translated in place, its types are the modern ones). */
    private static final Map<String, String> TO_MODERN = Map.of(
            "net/minecraft/item/ItemStack", "net/minecraft/world/item/ItemStack",
            "net/minecraft/item/Item", "net/minecraft/world/item/Item",
            "net/minecraft/block/Block", "net/minecraft/world/level/block/Block",
            "net/minecraft/world/World", "net/minecraft/world/level/Level",
            "net/minecraft/entity/Entity", "net/minecraft/world/entity/Entity",
            "net/minecraft/entity/player/EntityPlayer", "net/minecraft/world/entity/player/Player",
            "net/minecraft/nbt/NBTTagCompound", "net/minecraft/nbt/CompoundTag",
            "net/minecraft/tileentity/TileEntity", "net/minecraft/world/level/block/entity/BlockEntity",
            "net/minecraftforge/fluids/FluidStack", "net/neoforged/neoforge/fluids/FluidStack");

    /**
     * For a native caller: each family's class for a modern game type, as its jars name it (the counterparts the runtime's {@code CrossVersion1122} and
     * {@code CrossVersion1710} registrations convert). A type with no counterpart in a family is not converted there.
     */
    private static final Map<LegacyVersion, Map<String, String>> MODERN_TO_LEGACY = Map.of(
            LegacyVersion.V1_12_2, Map.ofEntries(
                    Map.entry("net/minecraft/world/item/ItemStack", "net/minecraft/item/ItemStack"),
                    Map.entry("net/minecraft/world/item/Item", "net/minecraft/item/Item"),
                    Map.entry("net/minecraft/world/level/block/Block", "net/minecraft/block/Block"),
                    Map.entry("net/minecraft/world/level/block/state/BlockState", "net/minecraft/block/state/IBlockState"),
                    Map.entry("net/minecraft/world/level/Level", "net/minecraft/world/World"),
                    Map.entry("net/minecraft/world/entity/Entity", "net/minecraft/entity/Entity"),
                    Map.entry("net/minecraft/world/entity/player/Player", "net/minecraft/entity/player/EntityPlayer"),
                    Map.entry("net/minecraft/nbt/CompoundTag", "net/minecraft/nbt/NBTTagCompound"),
                    Map.entry("net/neoforged/neoforge/fluids/FluidStack", "net/minecraftforge/fluids/FluidStack"),
                    Map.entry("net/minecraft/world/level/block/entity/BlockEntity", "net/minecraft/tileentity/TileEntity"),
                    Map.entry("net/minecraft/core/BlockPos", "net/minecraft/util/math/BlockPos"),
                    Map.entry("net/minecraft/world/phys/Vec3", "net/minecraft/util/math/Vec3d"),
                    Map.entry("net/minecraft/world/phys/AABB", "net/minecraft/util/math/AxisAlignedBB"),
                    Map.entry("net/minecraft/core/Direction", "net/minecraft/util/EnumFacing"),
                    Map.entry("net/minecraft/world/InteractionHand", "net/minecraft/util/EnumHand"),
                    Map.entry("net/minecraft/resources/ResourceLocation", "net/minecraft/util/ResourceLocation"),
                    Map.entry("net/minecraft/world/effect/MobEffectInstance", "net/minecraft/potion/PotionEffect"),
                    Map.entry("net/minecraft/world/phys/HitResult", "net/minecraft/util/math/RayTraceResult")),
            LegacyVersion.V1_7_10, Map.ofEntries(
                    Map.entry("net/minecraft/world/item/ItemStack", "net/minecraft/item/ItemStack"),
                    Map.entry("net/minecraft/world/item/Item", "net/minecraft/item/Item"),
                    Map.entry("net/minecraft/world/level/block/Block", "net/minecraft/block/Block"),
                    Map.entry("net/minecraft/world/level/Level", "net/minecraft/world/World"),
                    Map.entry("net/minecraft/world/entity/Entity", "net/minecraft/entity/Entity"),
                    Map.entry("net/minecraft/world/entity/player/Player", "net/minecraft/entity/player/EntityPlayer"),
                    Map.entry("net/minecraft/nbt/CompoundTag", "net/minecraft/nbt/NBTTagCompound"),
                    Map.entry("net/neoforged/neoforge/fluids/FluidStack", "net/minecraftforge/fluids/FluidStack"),
                    Map.entry("net/minecraft/world/level/block/entity/BlockEntity", "net/minecraft/tileentity/TileEntity"),
                    Map.entry("net/minecraft/core/BlockPos", "net/minecraft/util/ChunkCoordinates"),
                    Map.entry("net/minecraft/world/phys/Vec3", "net/minecraft/util/Vec3"),
                    Map.entry("net/minecraft/world/phys/AABB", "net/minecraft/util/AxisAlignedBB"),
                    Map.entry("net/minecraft/core/Direction", "net/minecraftforge/common/util/ForgeDirection"),
                    Map.entry("net/minecraft/resources/ResourceLocation", "net/minecraft/util/ResourceLocation"),
                    Map.entry("net/minecraft/world/effect/MobEffectInstance", "net/minecraft/potion/PotionEffect"),
                    Map.entry("net/minecraft/world/phys/HitResult", "net/minecraft/util/MovingObjectPosition")));
    /** A native caller's game types: every modern class above, as a descriptor ({@code Lnet/minecraft/world/level/Level;}). */
    private static final String[] MODERN_OWN = MODERN_TO_LEGACY.values().stream().flatMap(m -> m.keySet().stream()).distinct().sorted()
            .map(c -> "L" + c + ";").toArray(String[]::new);
    private static final List<String> VIEWED_MODERN = List.of("net/minecraft/world/item/Item", "net/minecraft/world/level/block/Block",
            "net/minecraft/world/level/block/entity/BlockEntity", "net/minecraft/world/entity/Entity");

    /** What one class's rewrite did. */
    public record Result(int calls, int bridges, int superConstructors, int skipped, int checks) {
        public boolean changed() {
            return calls + bridges + superConstructors + checks > 0;
        }
    }

    private final ClassNode node;
    private final LegacyVersion version;
    private final Map<String, LegacyVersion> owners;
    private final Hierarchy hierarchy;
    private final ShimIndex shim;
    private final String[] own;
    /** The caller is a native 1.21.1 class (or one translated in place): its game types are the modern ones, {@link #MODERN_TO_LEGACY}. */
    private final boolean modern;
    /** The family whose names {@link #plain} gives a native caller's descriptor in (the other version's parents being bridged). */
    private LegacyVersion plainFamily;
    private final Map<String, LegacyVersion> ancestorFamilies = new HashMap<>();
    private final List<MethodNode> helpers = new ArrayList<>();
    private final CrossVersionFit.Classes foreign;
    private final CrossFillTable fills;
    private final Set<String> implemented;
    private final java.util.function.BiFunction<LegacyVersion, String, String> linkDesc;
    private int calls, bridges, superConstructors, skipped, checks;

    private CrossVersionCalls(ClassNode node, LegacyVersion version, CrossVersionFit.Result fit, Hierarchy hierarchy, ShimIndex shim,
            java.util.function.BiFunction<LegacyVersion, String, String> linkDesc) {
        Map<String, LegacyVersion> owners = fit.owners();
        this.foreign = fit.classes();
        this.fills = fit.fills().getOrDefault(version.family(), CrossFillTable.NONE);
        this.implemented = fit.implemented();
        this.linkDesc = linkDesc;
        this.node = node;
        this.version = version;
        this.owners = owners;
        this.hierarchy = hierarchy;
        this.shim = shim;
        this.modern = version == LegacyVersion.V1_20_1;
        this.own = modern ? MODERN_OWN : new String[] {"L" + version.linkPrefix(), "L" + version.shimPrefix(), "L" + version.synthPrefix()};
    }

    /**
     * @param fit      the set's classes by family ({@link CrossVersionFit})
     * @param linkDesc a version's method descriptor as its jar holds it, to the descriptor its translated classes have
     */
    public static Result apply(ClassNode node, LegacyVersion version, CrossVersionFit.Result fit, Hierarchy hierarchy, ShimIndex shim,
            java.util.function.BiFunction<LegacyVersion, String, String> linkDesc) {
        if (fit.owners().isEmpty() || version == LegacyVersion.V1_20_1) return new Result(0, 0, 0, 0, 0);
        CrossVersionCalls c = new CrossVersionCalls(node, version, fit, hierarchy, shim, linkDesc);
        c.run();
        return new Result(c.calls, c.bridges, c.superConstructors, c.skipped, c.checks);
    }

    /**
     * The same rewrite for a class of a native 1.21.1 mod (or of a jar translated in place to 1.21.1) that calls, extends or implements classes only a
     * hosted 1.12.2 or 1.7.10 jar holds: its modern game types are converted to that version's at each call and in each bridge.
     *
     * @param fit the hosted families' classes ({@link CrossVersionFit#forNative})
     */
    public static Result applyNative(ClassNode node, CrossVersionFit.Result fit, Hierarchy hierarchy, ShimIndex shim,
            java.util.function.BiFunction<LegacyVersion, String, String> linkDesc) {
        if (fit.owners().isEmpty()) return new Result(0, 0, 0, 0, 0);
        CrossVersionCalls c = new CrossVersionCalls(node, LegacyVersion.V1_20_1, fit, hierarchy, shim, linkDesc);
        c.run();
        return new Result(c.calls, c.bridges, c.superConstructors, c.skipped, c.checks);
    }

    private int classVersion() {
        return node.version & 0xFFFF;
    }

    private boolean isInterface() {
        return (node.access & Opcodes.ACC_INTERFACE) != 0;
    }

    private void run() {
        List<MethodNode> original = new ArrayList<>(node.methods);
        for (MethodNode m : original) {
            if (m.instructions == null || m.instructions.size() == 0) continue;
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn instanceof MethodInsnNode mi && rewriteReflection(m, mi)) continue;
                if (insn instanceof MethodInsnNode mi) rewriteMethod(m, mi);
                else if (insn instanceof FieldInsnNode fi) rewriteField(m, fi);
            }
            rewriteTypeChecks(m);
            convertPassedValues(m);
        }
        addBridges(original);
        node.methods.addAll(helpers);
    }

    private static final String REFLECT = "org/kylepitcock/legacyconnector/core/crossversion/CrossReflect";
    private Boolean reflects;

    /** Reflection in a class that names another version's class in a string: members are found with this version's parameter types too. */
    private boolean rewriteReflection(MethodNode m, MethodInsnNode call) {
        boolean known = switch (call.owner) {
            case "java/lang/Class" -> List.of("getConstructor", "getDeclaredConstructor", "getMethod", "getDeclaredMethod").contains(call.name);
            case "java/lang/reflect/Constructor" -> call.name.equals("newInstance");
            case "java/lang/reflect/Method" -> call.name.equals("invoke");
            default -> false;
        };
        if (!known || call.getOpcode() != Opcodes.INVOKEVIRTUAL) return false;
        if (reflects == null) {
            reflects = false;
            for (MethodNode other : node.methods) {
                for (AbstractInsnNode insn : other.instructions) {
                    if (insn instanceof org.objectweb.asm.tree.LdcInsnNode ldc && ldc.cst instanceof String s && isClassName(s)
                            && foreignFamily(s.replace('.', '/')) != null) reflects = true;
                }
            }
        }
        if (!reflects) return false;
        m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, REFLECT, call.name, "(L" + call.owner + ";" + call.desc.substring(1), false));
        calls++;
        return true;
    }

    /** Whether a string constant reads as a dotted class name ({@code a.b.C}, {@code a.b.C$D}), not as text such as a log message. */
    static boolean isClassName(String s) {
        if (s.indexOf('.') <= 0 || s.endsWith(".")) return false;
        boolean start = true;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '.') {
                if (start) return false;
                start = true;
            } else if (start ? Character.isJavaIdentifierStart(c) : Character.isJavaIdentifierPart(c)) {
                start = false;
            } else {
                return false;
            }
        }
        return true;
    }

    // ---- who owns a class ----

    /** The family of a class only another family's jars hold (relocated copies included), or null for this family's and everything else. */
    private LegacyVersion foreignFamily(String owner) {
        if (owner == null) return null;
        if (owner.startsWith("[")) {
            Type t;
            try {
                t = Type.getType(owner).getElementType();
            } catch (IllegalArgumentException | StringIndexOutOfBoundsException notADescriptor) {
                return null; // text such as a log message "[Mod] ..." in a string constant
            }
            if (t.getSort() != Type.OBJECT) return null;
            owner = t.getInternalName();
        }
        if (owner.startsWith("legacyconnector_relocated/v")) {
            for (LegacyVersion v : LegacyVersion.values()) {
                if (owner.startsWith(CrossVersionPackages.prefix(v))) return v.family() == version.family() ? null : v.family();
            }
            return null;
        }
        if (hierarchy.isLocal(owner) || hierarchy.isPeer(owner)) return null;
        LegacyVersion f = owners.get(owner);
        return f == null || f == version.family() ? null : f;
    }

    /** The family of the nearest ancestor of a class of this jar that another family's jars hold, or null. */
    private LegacyVersion ancestorFamily(String cls) {
        if (ancestorFamilies.containsKey(cls)) return ancestorFamilies.get(cls);
        ancestorFamilies.put(cls, null); // cycles
        LegacyVersion found = foreignFamily(cls);
        if (found == null) {
            ClassInfo info = hierarchy.find(cls);
            if (info != null && (hierarchy.isLocal(cls) || hierarchy.isPeer(cls))) {
                List<String> parents = new ArrayList<>();
                if (info.superName != null) parents.add(info.superName);
                parents.addAll(info.interfaces);
                for (String p : parents) {
                    found = ancestorFamily(p);
                    if (found != null) break;
                }
            }
        }
        ancestorFamilies.put(cls, found);
        return found;
    }

    /** The family the call being rewritten goes to. */
    private LegacyVersion target;

    /** The run time's number of a family ({@code CrossCalls.FAMILIES}). */
    private static int familyBits(LegacyVersion family) {
        return switch (family.id()) {
            case "1.7.10" -> 1;
            case "1.12.2" -> 2;
            case "b1.7.3" -> 3;
            default -> 0;
        };
    }

    private static final List<String> OPAQUE = List.of("Ljava/lang/Object;", "[Ljava/lang/Object;", "Ljava/util/List;", "Ljava/util/Collection;", "Ljava/util/Set;");

    /** Parameters or a result that may hold game objects the descriptor does not show. */
    private static boolean opaque(String desc) {
        for (Type t : Type.getArgumentTypes(desc)) if (OPAQUE.contains(t.getDescriptor())) return true;
        return OPAQUE.contains(Type.getReturnType(desc).getDescriptor());
    }

    /** Whether the class is an interface where the caller's version had a class, or the other way round: the instruction itself does not fit. */
    private boolean kindDiffers(MethodInsnNode mi) {
        ClassNode c = foreign.get(unrelocated(mi.owner));
        return c != null && ((c.access & Opcodes.ACC_INTERFACE) != 0) != mi.itf;
    }

    /** Whether the other version's class lacks exactly this method (its own inherited ones are known; Minecraft's are assumed). */
    private boolean absent(String owner, String name, String desc, boolean isStatic) {
        String plain = unrelocated(owner);
        if (fills.fillsMember(plain, name)) return true;
        List<ClassNode> chain = foreign.withParents(plain);
        if (chain.isEmpty()) return false;
        String args = desc.substring(0, desc.indexOf(')') + 1);
        for (ClassNode c : chain) {
            for (MethodNode m : c.methods) if (m.name.equals(name) && ((m.access & Opcodes.ACC_STATIC) != 0) == isStatic && m.desc.startsWith(args)) return !m.desc.equals(desc);
        }
        return chain.stream().anyMatch(c -> c.methods.stream().anyMatch(m -> m.name.equals(name)));
    }

    private static String unrelocated(String name) {
        for (LegacyVersion v : LegacyVersion.values()) {
            String p = CrossVersionPackages.prefix(v);
            if (name.startsWith(p)) return name.substring(p.length());
        }
        return name;
    }

    // ---- instanceof and casts ----

    private static final String CHECK_DESC = "(Ljava/lang/Object;Ljava/lang/Class;)Z";
    /** Classes of this version's game objects that another version's object can be seen as. */
    private static final List<String> VIEWED = List.of("net/minecraft/item/Item", "net/minecraft/block/Block", "net/minecraft/tileentity/TileEntity", "net/minecraft/entity/Entity");

    /**
     * Checks and casts whose answer depends on seeing through a version's view of the object: to a class of another version's mod, to a class of
     * this version's that another version's mods extend or implement, and, where a method handles another version's classes, to this version's own
     * items, blocks, tile entities and entities ({@code (Entity) burst}).
     */
    private void rewriteTypeChecks(MethodNode m) {
        if (classVersion() < Opcodes.V1_5) return;
        boolean touches = false;
        for (AbstractInsnNode insn : m.instructions) {
            if (insn instanceof TypeInsnNode t && insn.getOpcode() != Opcodes.NEW && insn.getOpcode() != Opcodes.ANEWARRAY) touches |= foreignFamily(t.desc) != null;
            else if (insn instanceof InvokeDynamicInsnNode i && i.bsm.getOwner().equals(CALLS)) touches = true;
            else if (insn instanceof MethodInsnNode mi) touches |= foreignFamily(mi.owner) != null;
        }
        for (Type t : Type.getArgumentTypes(m.desc)) touches |= t.getSort() == Type.OBJECT && foreignFamily(t.getInternalName()) != null;
        boolean changed = false;
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (!(insn instanceof TypeInsnNode t) || insn.getOpcode() != Opcodes.INSTANCEOF && insn.getOpcode() != Opcodes.CHECKCAST || t.desc.startsWith("[")) continue;
            if (foreignFamily(t.desc) == null && !implemented.contains(unrelocated(t.desc)) && !(touches && viewed(t.desc))) continue;
            InsnList code = new InsnList();
            code.add(new LdcInsnNode(Type.getObjectType(t.desc)));
            if (insn.getOpcode() == Opcodes.INSTANCEOF) {
                code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CONVERT_OWNER, "is", CHECK_DESC, false));
                m.instructions.insert(insn, code);
                m.instructions.remove(insn);
            } else {
                code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CONVERT_OWNER, "cast", CONVERT_DESC, false));
                m.instructions.insertBefore(insn, code); // the cast itself stays
            }
            checks++;
            changed = true;
        }
        if (changed) m.maxStack++;
    }

    // ---- values passed on ----

    /**
     * An object of another version's class handed to this version's game (a 1.7.10 mod's entity given to 1.12.2's {@code World.spawnEntity}): the
     * instruction itself names only this version's types, but the verifier refuses the whole class, as the two entity classes are unrelated. The
     * value is converted on its way in. Found by following the types of the method's values, as the verifier does.
     */
    private void convertPassedValues(MethodNode m) {
        if (classVersion() < Opcodes.V1_5 || !namesForeign(m)) return;
        org.objectweb.asm.tree.analysis.Frame<BasicValue>[] frames;
        try {
            frames = new org.objectweb.asm.tree.analysis.Analyzer<>(new ValueTypes()).analyze(node.name, m);
        } catch (org.objectweb.asm.tree.analysis.AnalyzerException | RuntimeException e) {
            return; // the method stays as it is
        }
        AbstractInsnNode[] code = m.instructions.toArray();
        int base = m.maxLocals, most = 0;
        for (int i = 0; i < code.length; i++) {
            if (frames[i] == null) continue;
            List<Type> wanted = consumed(code[i], m);
            if (wanted == null) continue;
            int first = -1, below = frames[i].getStackSize() - wanted.size();
            for (int a = 0; a < wanted.size() && first < 0; a++) if (strays(frames[i].getStack(below + a), wanted.get(a))) first = a;
            if (first < 0) continue;
            InsnList in = new InsnList(), out = new InsnList();
            int slot = base;
            for (int a = wanted.size() - 1; a > first; a--) {
                Type t = wanted.get(a);
                in.add(new VarInsnNode(t.getOpcode(Opcodes.ISTORE), slot));
                InsnList back = new InsnList();
                back.add(new VarInsnNode(t.getOpcode(Opcodes.ILOAD), slot));
                if (strays(frames[i].getStack(below + a), t)) convert(back, t);
                out.insert(back);
                slot += t.getSize();
            }
            convert(in, wanted.get(first));
            in.add(out);
            m.instructions.insertBefore(code[i], in);
            most = Math.max(most, slot - base);
            checks++;
        }
        if (most > 0) m.maxLocals = base + most;
        m.maxStack += 2;
    }

    /** The types an instruction takes from the stack, deepest first; null for one that takes none of a declared type. */
    private static List<Type> consumed(AbstractInsnNode insn, MethodNode m) {
        List<Type> out = new ArrayList<>();
        if (insn instanceof MethodInsnNode mi) {
            if (mi.getOpcode() != Opcodes.INVOKESTATIC && !mi.name.equals("<init>")) out.add(Type.getObjectType(mi.owner));
            out.addAll(List.of(Type.getArgumentTypes(mi.desc)));
        } else if (insn instanceof InvokeDynamicInsnNode indy) {
            out.addAll(List.of(Type.getArgumentTypes(indy.desc)));
        } else if (insn instanceof FieldInsnNode f && f.getOpcode() != Opcodes.GETSTATIC) {
            if (f.getOpcode() != Opcodes.PUTSTATIC) out.add(Type.getObjectType(f.owner));
            if (f.getOpcode() != Opcodes.GETFIELD) out.add(Type.getType(f.desc));
        } else if (insn.getOpcode() == Opcodes.ARETURN) {
            out.add(Type.getReturnType(m.desc));
        } else {
            return null;
        }
        return out;
    }

    private boolean strays(BasicValue value, Type wanted) {
        return value != null && value.getType() != null && value.getType().getSort() == Type.OBJECT && wanted.getSort() == Type.OBJECT
                && ownTypes(wanted.getDescriptor()) && foreignObject(value.getType().getInternalName());
    }

    /** Whether the class is another version's, or a class of this jar that extends one (implementing its interfaces changes nothing). */
    private boolean foreignObject(String cls) {
        Set<String> seen = new HashSet<>();
        for (String c = cls; c != null && seen.add(c); ) {
            if (foreignFamily(c) != null) return true;
            ClassInfo info = hierarchy.isLocal(c) || hierarchy.isPeer(c) ? hierarchy.find(c) : null;
            c = info == null ? null : info.superName;
        }
        return false;
    }

    private boolean namesForeign(MethodNode m) {
        if (foreignObject(node.name)) return true;
        Set<String> named = new HashSet<>();
        for (Type t : Type.getArgumentTypes(m.desc)) name(named, t);
        for (AbstractInsnNode insn : m.instructions) {
            if (insn instanceof TypeInsnNode t) name(named, Type.getObjectType(t.desc));
            else if (insn instanceof FieldInsnNode f) name(named, Type.getType(f.desc));
            else if (insn instanceof MethodInsnNode mi) name(named, Type.getReturnType(mi.desc));
            else if (insn instanceof InvokeDynamicInsnNode i) name(named, Type.getReturnType(i.desc));
        }
        for (String n : named) if (foreignObject(n)) return true;
        return false;
    }

    private static void name(Set<String> out, Type t) {
        if (t.getSort() == Type.ARRAY) t = t.getElementType();
        if (t.getSort() == Type.OBJECT) out.add(t.getInternalName());
    }

    /** Follows the declared class of every value; where two meet, another version's class is remembered (converting a value that fits is harmless). */
    private final class ValueTypes extends org.objectweb.asm.tree.analysis.BasicInterpreter {
        ValueTypes() {
            super(Opcodes.ASM9);
        }

        @Override
        public BasicValue newValue(Type type) {
            return type != null && (type.getSort() == Type.OBJECT || type.getSort() == Type.ARRAY) ? new BasicValue(type) : super.newValue(type);
        }

        @Override
        public BasicValue binaryOperation(AbstractInsnNode insn, BasicValue a, BasicValue b) throws org.objectweb.asm.tree.analysis.AnalyzerException {
            if (insn.getOpcode() == Opcodes.AALOAD && a.getType() != null && a.getType().getSort() == Type.ARRAY) return newValue(Type.getType(a.getType().getDescriptor().substring(1)));
            return super.binaryOperation(insn, a, b);
        }

        @Override
        public BasicValue merge(BasicValue a, BasicValue b) {
            if (a.equals(b)) return a;
            if (!a.isReference() || !b.isReference()) return BasicValue.UNINITIALIZED_VALUE;
            if (isNull(b)) return a;
            if (isNull(a)) return b;
            if (foreignValue(a)) return a;
            return foreignValue(b) ? b : BasicValue.REFERENCE_VALUE;
        }

        private boolean isNull(BasicValue v) {
            return v.getType().getSort() == Type.OBJECT && v.getType().getInternalName().equals("null");
        }

        private boolean foreignValue(BasicValue v) {
            return v.getType().getSort() == Type.OBJECT && foreignObject(v.getType().getInternalName());
        }
    }

    private boolean viewed(String cls) {
        if (modern) {
            for (String v : VIEWED_MODERN) if (cls.equals(v) || hierarchy.isSubclassOf(cls, v)) return true;
            return false;
        }
        if (!ownTypes("L" + cls)) return false;
        for (String v : VIEWED) if (cls.equals(version.linkPrefix() + v) || hierarchy.isSubclassOf(cls, version.linkPrefix() + v)) return true;
        return false;
    }

    private boolean ownTypes(String desc) {
        for (String p : own) if (desc.contains(p)) return true;
        return false;
    }

    // ---- call sites ----

    private void rewriteMethod(MethodNode m, MethodInsnNode mi) {
        // a call on an array (clone() of another version's IAllele[]): arrays have only Object's methods, so it links as it is; a bridged call
        // would also put the array descriptor inside "L...;", which the JVM rejects ("Class name is empty or contains illegal character")
        if (mi.owner.startsWith("[")) return;
        LegacyVersion fam = foreignFamily(mi.owner);
        if (fam == null && !mi.name.equals("<init>") && (hierarchy.isLocal(mi.owner) || hierarchy.isPeer(mi.owner))
                && hierarchy.resolveMethod(mi.owner, mi.name, mi.desc) == Hierarchy.Lookup.UNKNOWN) {
            fam = ancestorFamily(mi.owner); // inherited from another version's class
        }
        if (fam == null && fills.fillsMember(mi.owner, mi.name)) fam = version.family(); // a filled class whose member needs the fill's code
        if (fam == null || !kindDiffers(mi) && !ownTypes(mi.desc) && !opaque(mi.desc) && !absent(mi.owner, mi.name, mi.desc, mi.getOpcode() == Opcodes.INVOKESTATIC)) return;
        target = fam;
        Type[] args = Type.getArgumentTypes(mi.desc);
        String ret = Type.getReturnType(mi.desc).getDescriptor();
        String params = argDescs(args);
        switch (mi.getOpcode()) {
            case Opcodes.INVOKESTATIC -> replace(m, mi, mi.owner, mi.name, STATIC, mi.desc);
            case Opcodes.INVOKEVIRTUAL -> replace(m, mi, mi.owner, mi.name, VIRTUAL, "(L" + mi.owner + ";" + params + ")" + ret);
            case Opcodes.INVOKEINTERFACE -> replace(m, mi, mi.owner, mi.name, INTERFACE, "(L" + mi.owner + ";" + params + ")" + ret);
            case Opcodes.INVOKESPECIAL -> {
                if (!mi.name.equals("<init>")) {
                    replace(m, mi, mi.owner, mi.name, SPECIAL, "(L" + node.name + ";" + params + ")" + ret);
                    return;
                }
                AbstractInsnNode created = matchingNew(m, mi);
                if (created != null) {
                    AbstractInsnNode dup = next(created);
                    if (replace(m, mi, mi.owner, "<init>", NEW, "(" + params + ")L" + mi.owner + ";")) {
                        m.instructions.remove(created);
                        m.instructions.remove(dup);
                    }
                } else if (m.name.equals("<init>") && mi.owner.equals(node.superName)) {
                    convertSuperConstructor(m, mi, fam);
                } else {
                    skipped++;
                }
            }
            default -> skipped++;
        }
    }

    private void rewriteField(MethodNode m, FieldInsnNode fi) {
        LegacyVersion fam = foreignFamily(fi.owner);
        if (fam == null && (hierarchy.isLocal(fi.owner) || hierarchy.isPeer(fi.owner))
                && hierarchy.resolveField(fi.owner, fi.name, fi.desc) == Hierarchy.Lookup.UNKNOWN) {
            fam = ancestorFamily(fi.owner);
        }
        if (fam == null || !ownTypes(fi.desc) && !fi.desc.equals("Ljava/lang/Object;") && !fills.fillsMember(unrelocated(fi.owner), fi.name)) return;
        target = fam;
        switch (fi.getOpcode()) {
            case Opcodes.GETFIELD -> replace(m, fi, fi.owner, fi.name, GET_FIELD, "(L" + fi.owner + ";)" + fi.desc);
            case Opcodes.PUTFIELD -> replace(m, fi, fi.owner, fi.name, PUT_FIELD, "(L" + fi.owner + ";" + fi.desc + ")V");
            case Opcodes.GETSTATIC -> replace(m, fi, fi.owner, fi.name, GET_STATIC, "()" + fi.desc);
            case Opcodes.PUTSTATIC -> replace(m, fi, fi.owner, fi.name, PUT_STATIC, "(" + fi.desc + ")V");
            default -> skipped++;
        }
    }

    /**
     * Puts a linked call of the same stack effect in place of {@code insn}: {@code invokedynamic} from Java 7 class files on, else a call of a
     * generated helper. False (and nothing changed) when the class file is too old for either.
     */
    private boolean replace(MethodNode m, AbstractInsnNode insn, String owner, String member, int kind, String siteDesc) {
        kind |= familyBits(version.family()) << 8 | familyBits(target) << 12;
        if (classVersion() >= Opcodes.V1_7) {
            m.instructions.set(insn, new InvokeDynamicInsnNode("cross", siteDesc, BOOTSTRAP, owner, member, kind));
            calls++;
            return true;
        }
        // class constants (LDC of a class) need Java 5 class files; an interface before Java 8 cannot hold the helper
        if (classVersion() < Opcodes.V1_5 || isInterface()) {
            skipped++;
            return false;
        }
        String helper = "mcc$cross$" + helpers.size();
        helpers.add(helper(helper, siteDesc, owner, member, kind));
        m.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, node.name, helper, siteDesc, false));
        calls++;
        return true;
    }

    /** {@code static R helper(args)}: boxes the arguments and returns {@code CrossCalls.invoke(...)}, unboxed. Straight-line: needs no frames. */
    private MethodNode helper(String name, String siteDesc, String owner, String member, int kind) {
        MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, name, siteDesc, null, null);
        InsnList code = h.instructions;
        Type[] args = Type.getArgumentTypes(siteDesc);
        Type ret = Type.getReturnType(siteDesc);
        code.add(new LdcInsnNode(Type.getObjectType(node.name)));
        code.add(new LdcInsnNode(owner));
        code.add(new LdcInsnNode(member));
        code.add(pushInt(kind));
        code.add(new LdcInsnNode(siteDesc));
        code.add(pushInt(args.length));
        code.add(new TypeInsnNode(Opcodes.ANEWARRAY, "java/lang/Object"));
        int slot = 0;
        for (int i = 0; i < args.length; i++) {
            code.add(new InsnNode(Opcodes.DUP));
            code.add(pushInt(i));
            code.add(new VarInsnNode(args[i].getOpcode(Opcodes.ILOAD), slot));
            box(code, args[i]);
            code.add(new InsnNode(Opcodes.AASTORE));
            slot += args[i].getSize();
        }
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CALLS, "invoke", INVOKE_DESC, false));
        if (ret.getSort() == Type.VOID) {
            code.add(new InsnNode(Opcodes.POP));
            code.add(new InsnNode(Opcodes.RETURN));
        } else {
            unbox(code, ret);
            code.add(new InsnNode(ret.getOpcode(Opcodes.IRETURN)));
        }
        h.maxLocals = slot;
        h.maxStack = 10; // class, owner, member, kind, desc, array, dup, index, value (two slots for a long/double)
        return h;
    }

    private static AbstractInsnNode pushInt(int v) {
        if (v >= -1 && v <= 5) return new InsnNode(Opcodes.ICONST_0 + v);
        if (v >= Byte.MIN_VALUE && v <= Byte.MAX_VALUE) return new IntInsnNode(Opcodes.BIPUSH, v);
        if (v >= Short.MIN_VALUE && v <= Short.MAX_VALUE) return new IntInsnNode(Opcodes.SIPUSH, v);
        return new LdcInsnNode(v);
    }

    private static void box(InsnList code, Type t) {
        String box = boxClass(t);
        if (box == null) return;
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, box, "valueOf", "(" + t.getDescriptor() + ")L" + box + ";", false));
    }

    private static void unbox(InsnList code, Type t) {
        String box = boxClass(t);
        if (box == null) {
            code.add(new TypeInsnNode(Opcodes.CHECKCAST, t.getSort() == Type.ARRAY ? t.getDescriptor() : t.getInternalName()));
            return;
        }
        code.add(new TypeInsnNode(Opcodes.CHECKCAST, box));
        code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, box, t.getClassName() + "Value", "()" + t.getDescriptor(), false));
    }

    private static String boxClass(Type t) {
        return switch (t.getSort()) {
            case Type.BOOLEAN -> "java/lang/Boolean";
            case Type.BYTE -> "java/lang/Byte";
            case Type.CHAR -> "java/lang/Character";
            case Type.SHORT -> "java/lang/Short";
            case Type.INT -> "java/lang/Integer";
            case Type.LONG -> "java/lang/Long";
            case Type.FLOAT -> "java/lang/Float";
            case Type.DOUBLE -> "java/lang/Double";
            default -> null;
        };
    }

    private static String argDescs(Type[] args) {
        StringBuilder sb = new StringBuilder();
        for (Type t : args) sb.append(t.getDescriptor());
        return sb.toString();
    }

    private static AbstractInsnNode next(AbstractInsnNode insn) {
        AbstractInsnNode n = insn.getNext();
        while (n != null && n.getOpcode() < 0) n = n.getNext();
        return n;
    }

    /**
     * The {@code NEW} whose object the constructor call initializes, when it is followed straight by {@code DUP} and no stack map frame lies
     * between it and the call (a frame there would name the removed {@code NEW}); null otherwise.
     */
    private static AbstractInsnNode matchingNew(MethodNode m, MethodInsnNode init) {
        int pending = 0;
        boolean frame = false;
        for (AbstractInsnNode p = init.getPrevious(); p != null; p = p.getPrevious()) {
            if (p instanceof FrameNode) frame = true;
            if (p instanceof MethodInsnNode c && c.getOpcode() == Opcodes.INVOKESPECIAL && c.name.equals("<init>") && c.owner.equals(init.owner)) pending++;
            if (p instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW && t.desc.equals(init.owner)) {
                if (pending > 0) {
                    pending--;
                    continue;
                }
                AbstractInsnNode dup = next(t);
                return !frame && dup != null && dup.getOpcode() == Opcodes.DUP ? t : null;
            }
        }
        return null;
    }

    // ---- super constructors and bridges ----

    /** {@code super(...)} into another version's class: each argument of this version's game types is converted to that version's, in place. */
    private void convertSuperConstructor(MethodNode m, MethodInsnNode mi, LegacyVersion fam) {
        String mapped = mapDesc(mi.desc, fam);
        if (mapped == null || classVersion() < Opcodes.V1_5) {
            skipped++;
            return;
        }
        Type[] from = Type.getArgumentTypes(mi.desc);
        Type[] to = Type.getArgumentTypes(mapped);
        int base = m.maxLocals;
        int[] slots = new int[from.length];
        int size = 0;
        for (int i = 0; i < from.length; i++) {
            slots[i] = base + size;
            size += from[i].getSize();
        }
        InsnList code = new InsnList();
        for (int i = from.length - 1; i >= 0; i--) code.add(new VarInsnNode(from[i].getOpcode(Opcodes.ISTORE), slots[i]));
        for (int i = 0; i < from.length; i++) {
            code.add(new VarInsnNode(from[i].getOpcode(Opcodes.ILOAD), slots[i]));
            if (!from[i].equals(to[i])) convert(code, to[i]);
        }
        m.instructions.insertBefore(mi, code);
        mi.desc = mapped;
        m.maxLocals = base + size;
        m.maxStack += 2;
        superConstructors++;
    }

    /** Converts the value on the stack to {@code target} ({@code CrossVersion.convert}, then a cast). */
    private static void convert(InsnList code, Type target) {
        code.add(new LdcInsnNode(target));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CONVERT_OWNER, "convert", CONVERT_DESC, false));
        code.add(new TypeInsnNode(Opcodes.CHECKCAST, target.getSort() == Type.ARRAY ? target.getDescriptor() : target.getInternalName()));
    }

    /** For a class extending or implementing another version's class: bridges taking that version's game types to its overrides. */
    private void addBridges(List<MethodNode> original) {
        if (isInterface() || classVersion() < Opcodes.V1_5) return;
        LegacyVersion fam = null;
        if (node.superName != null) fam = ancestorFamily(node.superName);
        for (int i = 0; fam == null && i < node.interfaces.size(); i++) fam = ancestorFamily(node.interfaces.get(i));
        if (fam == null) return;
        Set<String> declared = new HashSet<>();
        for (MethodNode m : node.methods) declared.add(m.name + m.desc);
        for (MethodNode m : original) {
            if ((m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_BRIDGE)) != 0) continue;
            if ((m.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) == 0) continue; // package-private: another package's parent cannot call it
            if (m.name.startsWith("<") || !ownTypes(m.desc)) continue;
            String mapped = mapDesc(m.desc, fam);
            if (mapped == null || mapped.equals(m.desc) || !declared.add(m.name + mapped)) continue;
            node.methods.add(bridge(m, mapped));
            bridges++;
        }
        addShapeBridges(original, declared, fam);
    }

    /**
     * Methods of the other version's classes this class overrides in its own version's parameter shape ({@code BlockPos} for {@code x, y, z}): a
     * method of the other shape that calls the override. A method of the other version's interfaces that this class's version dropped gets a body
     * returning nothing, so a call does not end in {@code AbstractMethodError}.
     */
    private void addShapeBridges(List<MethodNode> original, Set<String> declared, LegacyVersion fam) {
        if (classVersion() < Opcodes.V1_7 || (node.access & Opcodes.ACC_INTERFACE) != 0) return;
        plainFamily = fam;
        List<ClassNode> parents = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        collectForeign(node.superName, parents, seen);
        for (String i : node.interfaces) collectForeign(i, parents, seen);
        Set<String> concrete = new HashSet<>();
        for (ClassNode p : parents) {
            for (MethodNode f : p.methods) if ((f.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_STATIC)) == 0) concrete.add(f.name + f.desc);
        }
        for (ClassNode p : parents) {
            for (MethodNode f : p.methods) {
                if (f.name.startsWith("<") || (f.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL)) != 0) continue;
                String linked = linkDesc.apply(fam, f.desc);
                if (declared.contains(f.name + linked)) continue;
                MethodNode own = null;
                for (MethodNode m : original) {
                    if (!m.name.equals(f.name) || (m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_ABSTRACT | Opcodes.ACC_BRIDGE)) != 0) continue;
                    if (CrossShape.fits(f.desc, plain(m.desc))) own = m;
                }
                boolean isAbstract = (f.access & Opcodes.ACC_ABSTRACT) != 0;
                if (own == null && fills.fillsMember(p.name, f.name) && !inherits(f, linked)) {
                    // the fill translates the call for the class's own version of the method
                    declared.add(f.name + linked);
                    node.methods.add(fillBridge(p.name, f.name, linked, fam));
                    bridges++;
                    continue;
                }
                if (own == null && (!isAbstract || concrete.contains(f.name + f.desc) || (node.access & Opcodes.ACC_ABSTRACT) != 0 || inherits(f, linked))) continue;
                declared.add(f.name + linked);
                node.methods.add(own == null ? nothing(f.name, linked) : shapeBridge(own, linked));
                bridges++;
            }
        }
    }

    /** The other version's mod classes above {@code name}, through this jar's own classes too. */
    private void collectForeign(String name, List<ClassNode> out, Set<String> seen) {
        if (name == null || !seen.add(name)) return;
        if (foreignFamily(name) != null) {
            for (ClassNode c : foreign.withParents(unrelocated(name))) if (out.stream().noneMatch(o -> o.name.equals(c.name))) out.add(c);
            return;
        }
        ClassInfo info = hierarchy.isLocal(name) || hierarchy.isPeer(name) ? hierarchy.find(name) : null;
        if (info == null) return;
        collectForeign(info.superName, out, seen);
        for (String i : info.interfaces) collectForeign(i, out, seen);
    }

    /** Whether a class of this version above this one already answers the other version's method (its own bridge or an override). */
    private boolean inherits(MethodNode f, String linked) {
        Set<String> seen = new HashSet<>();
        for (String s = node.superName; s != null && seen.add(s); ) {
            ClassInfo info = hierarchy.isLocal(s) || hierarchy.isPeer(s) ? hierarchy.find(s) : null;
            if (info == null) return false;
            for (String m : info.methods.keySet()) {
                int p = m.indexOf('(');
                if (p > 0 && m.substring(0, p).equals(f.name) && (m.substring(p).equals(linked) || CrossShape.fits(f.desc, plain(m.substring(p))))) return true;
            }
            s = info.superName;
        }
        return false;
    }

    /** A descriptor with this version's link prefixes taken off, as a jar holds it. */
    private String plain(String desc) {
        if (modern) {
            Map<String, String> names = plainFamily == null ? Map.of() : MODERN_TO_LEGACY.getOrDefault(plainFamily, Map.of());
            for (var e : names.entrySet()) desc = desc.replace("L" + e.getKey() + ";", "L" + e.getValue() + ";");
            return desc;
        }
        for (String p : own) desc = desc.replace(p, "L");
        return desc;
    }

    private static final Handle SHAPE_BOOTSTRAP = new Handle(Opcodes.H_INVOKESTATIC, CALLS, "bridge",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/String;)Ljava/lang/invoke/CallSite;", false);

    private MethodNode shapeBridge(MethodNode own, String desc) {
        MethodNode b = new MethodNode(own.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED) | Opcodes.ACC_SYNTHETIC, own.name, desc, null, null);
        b.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        int slot = 1;
        for (Type t : Type.getArgumentTypes(desc)) {
            b.instructions.add(new VarInsnNode(t.getOpcode(Opcodes.ILOAD), slot));
            slot += t.getSize();
        }
        b.instructions.add(new InvokeDynamicInsnNode(own.name, "(L" + node.name + ";" + desc.substring(1), SHAPE_BOOTSTRAP, own.desc));
        Type ret = Type.getReturnType(desc);
        b.instructions.add(new InsnNode(ret.getOpcode(Opcodes.IRETURN)));
        b.maxLocals = slot;
        b.maxStack = Math.max(slot, 2);
        return b;
    }

    private MethodNode fillBridge(String owner, String name, String desc, LegacyVersion fam) {
        MethodNode b = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, name, desc, null, null);
        b.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        int slot = 1;
        for (Type t : Type.getArgumentTypes(desc)) {
            b.instructions.add(new VarInsnNode(t.getOpcode(Opcodes.ILOAD), slot));
            slot += t.getSize();
        }
        b.instructions.add(new InvokeDynamicInsnNode("cross", "(L" + node.name + ";" + desc.substring(1), BOOTSTRAP, owner, name, VIRTUAL));
        Type ret = Type.getReturnType(desc);
        b.instructions.add(new InsnNode(ret.getOpcode(Opcodes.IRETURN)));
        b.maxLocals = slot;
        b.maxStack = Math.max(slot, 2);
        return b;
    }

    private static MethodNode nothing(String name, String desc) {
        MethodNode b = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, name, desc, null, null);
        Type ret = Type.getReturnType(desc);
        switch (ret.getSort()) {
            case Type.VOID -> { }
            case Type.LONG -> b.instructions.add(new InsnNode(Opcodes.LCONST_0));
            case Type.FLOAT -> b.instructions.add(new InsnNode(Opcodes.FCONST_0));
            case Type.DOUBLE -> b.instructions.add(new InsnNode(Opcodes.DCONST_0));
            case Type.OBJECT, Type.ARRAY -> b.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
            default -> b.instructions.add(new InsnNode(Opcodes.ICONST_0));
        }
        b.instructions.add(new InsnNode(ret.getOpcode(Opcodes.IRETURN)));
        int size = 1;
        for (Type t : Type.getArgumentTypes(desc)) size += t.getSize();
        b.maxLocals = size;
        b.maxStack = 2;
        return b;
    }

    private MethodNode bridge(MethodNode target, String desc) {
        int access = (target.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_SYNTHETIC | Opcodes.ACC_BRIDGE;
        MethodNode b = new MethodNode(access, target.name, desc, null, target.exceptions == null ? null : target.exceptions.toArray(new String[0]));
        InsnList code = b.instructions;
        Type[] from = Type.getArgumentTypes(desc);
        Type[] to = Type.getArgumentTypes(target.desc);
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        int slot = 1;
        for (int i = 0; i < from.length; i++) {
            code.add(new VarInsnNode(from[i].getOpcode(Opcodes.ILOAD), slot));
            if (!from[i].equals(to[i])) convert(code, to[i]);
            slot += from[i].getSize();
        }
        code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, target.name, target.desc, false));
        Type ret = Type.getReturnType(desc);
        if (!ret.equals(Type.getReturnType(target.desc))) convert(code, ret);
        code.add(new InsnNode(ret.getOpcode(Opcodes.IRETURN)));
        b.maxLocals = slot;
        b.maxStack = slot + 2;
        return b;
    }

    /** {@code desc} with this version's game types replaced by {@code fam}'s; null when one of them has no counterpart there. */
    private String mapDesc(String desc, LegacyVersion fam) {
        Type[] args = Type.getArgumentTypes(desc);
        StringBuilder sb = new StringBuilder("(");
        for (Type t : args) {
            Type m = mapType(t, fam);
            if (m == null) return null;
            sb.append(m.getDescriptor());
        }
        Type r = mapType(Type.getReturnType(desc), fam);
        if (r == null) return null;
        return sb.append(')').append(r.getDescriptor()).toString();
    }

    private Type mapType(Type t, LegacyVersion fam) {
        if (t.getSort() == Type.ARRAY) {
            Type e = mapType(t.getElementType(), fam);
            return e == null ? null : Type.getType("[".repeat(t.getDimensions()) + e.getDescriptor());
        }
        if (t.getSort() != Type.OBJECT || !ownTypes(t.getDescriptor())) return t;
        String c = counterpart(t.getInternalName(), fam);
        return c == null ? null : Type.getObjectType(c);
    }

    /** The class at the same place in {@code fam}'s shim (or its modern equivalent for 1.20.1), or null. */
    private String counterpart(String internal, LegacyVersion fam) {
        if (modern) {
            String legacy = MODERN_TO_LEGACY.getOrDefault(fam.family(), Map.of()).get(internal);
            return legacy != null && shim.contains(fam.linkPrefix() + legacy) ? fam.linkPrefix() + legacy : null;
        }
        String rel = null;
        for (String p : new String[] {version.linkPrefix(), version.shimPrefix()}) {
            if (internal.startsWith(p)) {
                rel = internal.substring(p.length());
                break;
            }
        }
        if (rel == null) return null;
        if (fam == LegacyVersion.V1_20_1) return TO_MODERN.get(rel);
        String prefix = fam.linkPrefix();
        if (shim.contains(prefix + rel)) return prefix + rel;
        String alias = null;
        if (fam == LegacyVersion.VB1_7_3) alias = TO_BETA.get(rel);
        else if (version.family() == LegacyVersion.VB1_7_3) {
            for (var e : TO_BETA.entrySet()) if (e.getValue().equals(rel)) alias = e.getKey();
        }
        return alias != null && shim.contains(prefix + alias) ? prefix + alias : null;
    }
}
