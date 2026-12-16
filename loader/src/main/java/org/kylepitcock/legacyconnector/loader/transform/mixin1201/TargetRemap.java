package org.kylepitcock.legacyconnector.loader.transform.mixin1201;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Vanilla methods whose parameters 1.21.1 reordered, removed or retyped, so that an {@code @Inject} into them cannot be repaired by adding parameters to
 * the handler (see {@link InjectionRepair}). {@code mixin-targets.tsv} names the old signature, the new one and, per old parameter, where its value comes
 * from; the repair then gives the mod's handler a thin 1.21.1-shaped wrapper that builds the old arguments and calls the original handler, and moves the
 * injector annotation to the wrapper. The same table renames {@code @At(target)} calls ({@code A} rows).
 *
 * <pre>
 * M  owner  name  oldDescriptor  newDescriptor  argmap
 * A  owner  name  oldDescriptor  newName  newDescriptor
 * R  owner  oldName  newName       (a method 1.21.1 renamed; with no M row the selector just takes the new name, the descriptor must be unchanged; applies to subclasses)
 * K  owner  &lt;init&gt;  oldDescriptor  newName   (a constructor 1.21.1 no longer has, whose work point the layer's own mixin puts back as the method newName
 *                                   with the same descriptor and the same receiver, called where 1.21.1 makes the object: an @Inject into that constructor
 *                                   overload targets newName instead; 1.18.2 Beardifier(StructureManager, ChunkAccess) is built by a static factory since 1.19)
 * C  owner  name  newOwner  localType   (a method that moved to another class, 1.19 WorldStem.load to WorldLoader.load: a mixin whose only target is owner
 *                                   and whose injectors all select name, without shadows, accessors or overwrites, targets newOwner instead. localType: the
 *                                   one local type the new method stores exactly once (checked against the 1.21.1 bytecode by MovedMixinTargets1201Test); a
 *                                   @ModifyVariable of another type, or with an ordinal, index or name, could hook another local: that mixin is dropped)
 * </pre>
 * argmap: one token per old parameter, comma separated: an index into the new parameters, {@code Class.method@N} (static helper of the migrate package taking
 * new parameter N and answering the old parameter) or {@code Class.method@} (static helper with no argument). The callback parameter of the handler follows
 * unchanged. Optional 7th column: the old return type (the new target returns void, or another value type: then the flags {@code retOld} and {@code retNew} adapt it,
 * see {@link Entry#valueAdapted()}; an {@code @Inject} handler gets a {@code CallbackInfoReturnable} of the old type, a MixinExtras {@code @ModifyReturnValue}
 * handler is wrapped in the conversion). Optional 8th column, comma separated flags:
 * {@code instance} (the old target was static, the new one is an instance method: the wrapper is an instance method calling the static handler) and
 * {@code cancel=Class.method@N} (after the handler, a static helper taking the callback and new parameter N; it undoes what the caller of the new target
 * still does when the handler cancelled, such as adding the projectile a cancelled {@code shootProjectile} was handed).
 */
public final class TargetRemap {
    /** A method target: its new descriptor and the old parameters' sources. */
    public record Entry(String newDesc, List<String> argMap, String oldReturn, List<String> flags) {
        public Entry(String newDesc, List<String> argMap, String oldReturn) {
            this(newDesc, argMap, oldReturn, List.of());
        }

        /** The old target was static and the new one is not. */
        public boolean instance() {
            return flags.contains("instance");
        }

        /** The {@code cancel=} helper token ({@code Class.method@N}), or null. */
        public String cancelHook() {
            for (String f : flags) if (f.startsWith("cancel=")) return f.substring(7);
            return null;
        }

        /** True when the old target returned a value and the new one returns void: the handler's {@code CallbackInfoReturnable} is rebuilt from the {@code CallbackInfo}. */
        public boolean returnConverted() {
            return !oldReturn.isEmpty() && Type.getReturnType(newDesc).getSort() == Type.VOID;
        }

        /**
         * True when old and new target both return a value but of another type ({@code double} to {@code Vec3}): the 7th column names the old type and the flags
         * {@code retOld=Class.method} (new value to old, {@code Object -> Object}) and {@code retNew=Class.method} (old value and the new original, {@code (Object, Object) -> Object}).
         */
        public boolean valueAdapted() {
            return !oldReturn.isEmpty() && Type.getReturnType(newDesc).getSort() != Type.VOID && retOld() != null && retNew() != null;
        }

        public String retOld() {
            return flag("retOld=");
        }

        public String retNew() {
            return flag("retNew=");
        }

        /**
         * {@code breakAt=<call>}: what the old target's boolean result decided ("the item broke", the caller then removed it) the new target does itself, at that
         * call ({@code Lnet/minecraft/world/item/ItemStack;shrink(I)V}). A TAIL / RETURN handler of the old target runs just before it with the answer {@code true}
         * preset; answering {@code false} skips the call and the rest of the target, as the old caller skipped it.
         */
        public String breakAt() {
            return flag("breakAt=");
        }

        /** The old parameters were supertypes of the new ones ({@code FriendlyByteBuf} became {@code RegistryFriendlyByteBuf}): the new argument is passed as it is. */
        public boolean narrowed() {
            return flags.contains("narrowed");
        }

        private String flag(String prefix) {
            for (String f : flags) if (f.startsWith(prefix)) return f.substring(prefix.length());
            return null;
        }
    }

    private static final Map<String, Entry> METHODS = new HashMap<>();
    private static final Map<String, String[]> AT = new HashMap<>();
    private static final Map<String, String> RENAMED = new HashMap<>();
    /** {@code E} rows: methods the layer's own mixins put back on a 1.21.1 class ("owner.name" to "desc" or "desc static"). */
    private static final Map<String, List<String>> EMULATED = new HashMap<>();

    /**
     * Descriptors of {@code owner.name} that the layer's mixins add to the 1.21.1 class ({@code E} rows: 1.20.1 methods 1.21.1 removed, put back so that mods'
     * injections into them still have a target); empty when none.
     */
    public static synchronized List<String> emulated(String owner, String name) {
        load();
        List<String> out = new ArrayList<>();
        for (String d : EMULATED.getOrDefault(owner + "." + name, List.of())) out.add(d.split(" ")[0]);
        return out;
    }

    /** True/false when {@code owner.name+desc} is an emulated method (static or not), null when it is not one. */
    public static synchronized Boolean emulatedStatic(String owner, String name, String desc) {
        load();
        for (String d : EMULATED.getOrDefault(owner + "." + name, List.of())) if (d.split(" ")[0].equals(desc)) return d.endsWith(" static");
        return null;
    }

    /** The 1.21.1 name of a method 1.21.1 renamed ({@code R} rows), else {@code name}. */
    public static synchronized String renamed(String owner, String name) {
        load();
        return RENAMED.getOrDefault(owner + "." + name, name);
    }

    /** As {@link #renamed(String, String)}; a row of an ancestor ({@code Entity}) applies to every subclass. */
    public static synchronized String renamed(String owner, String name, List<String> ancestors) {
        String n = renamed(owner, name);
        if (!n.equals(name)) return n;
        for (String a : ancestors) {
            n = RENAMED.getOrDefault(a + "." + name, name);
            if (!n.equals(name)) return n;
        }
        return name;
    }
    private static boolean loaded;
    private static final String CALLBACK_INFO = "org/spongepowered/asm/mixin/injection/callback/CallbackInfo";
    private static final String CALLBACK_INFO_RETURNABLE = "org/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable";
    private static final String HELPER_PACKAGE = "org/kylepitcock/legacyconnector/v1_20_1/migrate/";

    private TargetRemap() {}

    private static synchronized void load() {
        if (loaded) return;
        loaded = true;
        try (InputStream in = org.kylepitcock.legacyconnector.loader.transform.ForwardStage.D_1201.open("mixin-targets.tsv")) {
            if (in == null) return;
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line; (line = r.readLine()) != null; ) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] f = line.split("\t", -1);
                if (f[0].equals("R") && f.length >= 4) {
                    RENAMED.put(f[1] + "." + f[2], f[3].trim());
                    continue;
                }
                if (f[0].equals("C") && f.length >= 5) {
                    String newName = f.length > 5 && !f[5].isBlank() ? f[5].trim() : f[2].trim();
                    MOVED.put(f[1], new String[] {f[2].trim(), f[3].trim(), f[4].trim(), newName});
                    continue;
                }
                if (f[0].equals("O") && f.length >= 5) {
                    PINNED.put(f[1] + "." + f[2] + "|" + f[3].trim(), Integer.valueOf(f[4].trim()));
                    continue;
                }
                if (f[0].equals("K") && f.length >= 5) {
                    CONSTRUCTORS.put(f[1] + "." + f[2] + f[3], f[4].trim());
                    continue;
                }
                if (f[0].equals("E") && f.length >= 4) {
                    EMULATED.computeIfAbsent(f[1] + "." + f[2], k -> new ArrayList<>()).add(f[3].trim() + (f.length > 4 && f[4].trim().equals("static") ? " static" : ""));
                    continue;
                }
                if (f.length < 6) continue;
                if (f[0].equals("M")) METHODS.put(f[1] + "." + f[2] + f[3], new Entry(f[4], (f[5].isBlank() ? List.<String>of() : List.of(f[5].split(","))), f.length > 6 ? f[6].trim() : "",
                        f.length > 7 && !f[7].isBlank() ? List.of(f[7].trim().split(",")) : List.of()));
                else if (f[0].equals("A")) AT.put(f[1] + "." + f[2] + f[3], new String[] {f[4], f[5]});
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final Map<String, String[]> MOVED = new HashMap<>();
    private static final Map<String, Integer> PINNED = new HashMap<>();

    /**
     * An O row: the ordinal of the call {@code atTarget} inside {@code owner.method} that 1.20.1 had alone, where 1.21.1 (NeoForge) added more calls
     * of the same target to that method; null when there is no row. An injector without an ordinal matched only the 1.20.1 call; on 1.21.1 it
     * would match the added ones too.
     */
    public static synchronized Integer pinnedOrdinal(String owner, String method, String atTarget) {
        load();
        return PINNED.isEmpty() ? null : PINNED.get(owner + "." + method + "|" + atTarget);
    }
    private static final Map<String, String> CONSTRUCTORS = new HashMap<>();

    /** A K row: the method that stands for the constructor {@code owner.<init>oldDesc} (same descriptor), or null. */
    public static synchronized String movedConstructor(String owner, String oldDesc) {
        load();
        return oldDesc == null ? null : CONSTRUCTORS.get(owner + ".<init>" + oldDesc);
    }

    /**
     * A C row for a mixin target class: {method name, new owner, the local type the new method stores once ("-": none, so no {@code @ModifyVariable} is
     * retargeted), the method's name in the new owner}, or null.
     */
    public static synchronized String[] movedMethod(String owner) {
        load();
        return MOVED.get(owner);
    }

    /** The remap of a method target, or null. */
    public static synchronized Entry method(String owner, String name, String oldDesc) {
        load();
        return METHODS.get(owner + "." + name + oldDesc);
    }

    /**
     * The remap of a method target, or of the same method of an ancestor: a subclass that overrides a remapped vanilla method (every {@code finalizeSpawn},
     * {@code dropCustomDeathLoot}, {@code appendHoverText} override) changed with it. The caller checks that the owner declares the new descriptor.
     */
    public static synchronized Entry method(String owner, String name, String oldDesc, List<String> ancestors) {
        Entry e = method(owner, name, oldDesc);
        if (e != null) return e;
        for (String a : ancestors) {
            e = METHODS.get(a + "." + name + oldDesc);
            if (e != null) return e;
        }
        return null;
    }

    /**
     * The old descriptor of the one table row of {@code owner.name} whose old parameters start with {@code captured} (a name-only selector without a refmap
     * names no descriptor), or null when no row or more than one fits.
     */
    public static synchronized String uniqueOldDescriptor(String owner, String name, List<Type> captured) {
        return uniqueOldDescriptor(owner, name, captured, List.of());
    }

    public static synchronized String uniqueOldDescriptor(String owner, String name, List<Type> captured, List<String> ancestors) {
        load();
        String found = null;
        List<String> owners = new ArrayList<>();
        owners.add(owner);
        owners.addAll(ancestors);
        for (String key : METHODS.keySet()) {
            String old = null;
            for (String o : owners) {
                String prefix = o + "." + name + "(";
                if (key.startsWith(prefix)) {
                    old = key.substring(o.length() + 1 + name.length());
                    break;
                }
            }
            if (old == null) continue;
            Type[] args = Type.getArgumentTypes(old);
            if (captured.size() > args.length) continue;
            boolean ok = true;
            for (int i = 0; i < captured.size() && ok; i++) ok = captured.get(i).equals(args[i]);
            if (!ok) continue;
            if (found != null) return null;
            found = old;
        }
        return found;
    }

    /** The new "name+descriptor" of a called method an {@code @At(target)} names, or null. */
    public static synchronized String at(String owner, String name, String oldDesc) {
        load();
        String[] n = AT.get(owner + "." + name + oldDesc);
        return n == null ? null : n[0] + n[1];
    }

    /**
     * Gives {@code annotation} a wrapper handler with the 1.21.1 parameters: the wrapper takes the new target parameters and the callback, rebuilds the
     * old arguments of the original {@code handler} (the captured ones) and calls it. The annotation moves to the wrapper. Returns false (nothing changed)
     * when the handler's shape is not the one the table describes.
     */
    public static boolean wrap(ClassNode node, MethodNode handler, AnnotationNode annotation, Entry e) {
        Type[] ha = Type.getArgumentTypes(handler.desc);
        int cb = HandlerResigner.callbackIndex(ha);
        if (cb < 0 && e.valueAdapted()) return wrapValue(node, handler, annotation, e);
        if (cb < 0 || cb != ha.length - 1 || cb > e.argMap().size()) return false;
        Type[] newArgs = Type.getArgumentTypes(e.newDesc());
        boolean isStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        // the new target is an instance method where the old one was static: Mixin wants an instance handler, which calls the mod's static one
        boolean wrapperStatic = isStatic && !e.instance();
        boolean convert = e.returnConverted();
        boolean adapt = e.valueAdapted() && !convert;
        // the old boolean result moved into the new target: a handler at its end runs where the new target acts on it
        boolean atBreak = convert && e.breakAt() != null && atEnd(annotation);
        List<Type> wrapperArgs = new ArrayList<>(List.of(newArgs));
        wrapperArgs.add(convert ? Type.getObjectType(CALLBACK_INFO) : ha[cb]);
        String desc = Type.getMethodDescriptor(Type.VOID_TYPE, wrapperArgs.toArray(new Type[0]));
        String name = handler.name + "$mcc1201";
        for (MethodNode m : node.methods) if (m.name.equals(name) && m.desc.equals(desc)) return false;
        InsnList il = new InsnList();
        int[] slots = new int[newArgs.length + 1];
        int slot = wrapperStatic ? 0 : 1;
        for (int i = 0; i < newArgs.length; i++) {
            slots[i] = slot;
            slot += newArgs[i].getSize();
        }
        slots[newArgs.length] = slot;
        // the new target returns void (CallbackInfo), the old one returned a value (CallbackInfoReturnable): the handler gets a returnable made from the info
        int cirSlot = slot + 1;
        if (convert) {
            il.add(new VarInsnNode(Opcodes.ALOAD, slots[newArgs.length]));
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER_PACKAGE + "MixinTargetCompat", atBreak ? "returnableBreaking" : "returnableOf", "(L" + CALLBACK_INFO + ";)L" + CALLBACK_INFO_RETURNABLE + ";", false));
            il.add(new VarInsnNode(Opcodes.ASTORE, cirSlot));
        }
        if (adapt) {
            // CallbackInfoReturnable of the old value type: built from the new one's id, cancellability and (at a RETURN) value
            String cir = ha[cb].getInternalName();
            int nc = slots[newArgs.length];
            il.add(new TypeInsnNode(Opcodes.NEW, cir));
            il.add(new InsnNode(Opcodes.DUP));
            il.add(new VarInsnNode(Opcodes.ALOAD, nc));
            il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, CALLBACK_INFO, "getId", "()Ljava/lang/String;", false));
            il.add(new VarInsnNode(Opcodes.ALOAD, nc));
            il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, CALLBACK_INFO, "isCancellable", "()Z", false));
            il.add(new VarInsnNode(Opcodes.ALOAD, nc));
            il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, CALLBACK_INFO_RETURNABLE, "getReturnValue", "()Ljava/lang/Object;", false));
            il.add(helper(e.retOld(), "(Ljava/lang/Object;)Ljava/lang/Object;"));
            il.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, cir, "<init>", "(Ljava/lang/String;ZLjava/lang/Object;)V", false));
            il.add(new VarInsnNode(Opcodes.ASTORE, cirSlot));
        }
        if (!isStatic) il.add(new VarInsnNode(Opcodes.ALOAD, 0));
        for (int p = 0; p < cb; p++) {
            String tok = e.argMap().get(p).trim();
            int at = tok.indexOf('@');
            if (at < 0) {
                int i = Integer.parseInt(tok);
                if (!newArgs[i].equals(ha[p]) && !(e.narrowed() && newArgs[i].getSort() == Type.OBJECT && ha[p].getSort() == Type.OBJECT)) return false;
                il.add(new VarInsnNode(newArgs[i].getOpcode(Opcodes.ILOAD), slots[i]));
                continue;
            }
            String helper = tok.substring(0, at);
            String arg = tok.substring(at + 1);
            int dot = helper.lastIndexOf('.');
            String cls = helper.substring(0, dot);
            if (!cls.contains("/")) cls = HELPER_PACKAGE + cls;
            String hd;
            if (arg.isEmpty()) {
                hd = "()" + ha[p].getDescriptor();
            } else {
                int i = Integer.parseInt(arg);
                il.add(new VarInsnNode(newArgs[i].getOpcode(Opcodes.ILOAD), slots[i]));
                hd = "(" + newArgs[i].getDescriptor() + ")" + ha[p].getDescriptor();
            }
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, cls, helper.substring(dot + 1), hd, false));
        }
        il.add(new VarInsnNode(Opcodes.ALOAD, convert || adapt ? cirSlot : slots[newArgs.length]));
        boolean itf = (node.access & Opcodes.ACC_INTERFACE) != 0;
        il.add(new MethodInsnNode(isStatic ? Opcodes.INVOKESTATIC : Opcodes.INVOKESPECIAL, node.name, handler.name, handler.desc, itf));
        if (convert) {
            il.add(new VarInsnNode(Opcodes.ALOAD, cirSlot));
            il.add(new VarInsnNode(Opcodes.ALOAD, slots[newArgs.length]));
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER_PACKAGE + "MixinTargetCompat", atBreak ? "propagateBreak" : "propagate", "(L" + CALLBACK_INFO_RETURNABLE + ";L" + CALLBACK_INFO + ";)V", false));
        }
        if (adapt) {
            // a handler that cancelled (set a return value) hands the converted value to the real callback
            int nc = slots[newArgs.length];
            il.add(new VarInsnNode(Opcodes.ALOAD, cirSlot));
            il.add(new VarInsnNode(Opcodes.ALOAD, nc));
            il.add(new VarInsnNode(Opcodes.ALOAD, cirSlot));
            il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, CALLBACK_INFO_RETURNABLE, "getReturnValue", "()Ljava/lang/Object;", false));
            il.add(new VarInsnNode(Opcodes.ALOAD, nc));
            il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, CALLBACK_INFO_RETURNABLE, "getReturnValue", "()Ljava/lang/Object;", false));
            il.add(helper(e.retNew(), "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"));
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER_PACKAGE + "MixinTargetCompat", "propagateValue",
                    "(L" + CALLBACK_INFO_RETURNABLE + ";L" + CALLBACK_INFO_RETURNABLE + ";Ljava/lang/Object;)V", false));
        }
        String cancel = e.cancelHook();
        if (cancel != null) {
            int at = cancel.indexOf('@');
            int dot = at < 0 ? -1 : cancel.lastIndexOf('.', at);
            if (dot < 0) return false;
            String cls = cancel.substring(0, dot);
            if (!cls.contains("/")) cls = HELPER_PACKAGE + cls;
            int i = Integer.parseInt(cancel.substring(at + 1));
            il.add(new VarInsnNode(Opcodes.ALOAD, slots[newArgs.length]));
            il.add(new VarInsnNode(newArgs[i].getOpcode(Opcodes.ILOAD), slots[i]));
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, cls, cancel.substring(dot + 1, at), "(L" + CALLBACK_INFO + ";" + newArgs[i].getDescriptor() + ")V", false));
        }
        il.add(new InsnNode(Opcodes.RETURN));
        MethodNode w = new MethodNode(wrapperStatic ? handler.access : handler.access & ~Opcodes.ACC_STATIC, name, desc, null, null);
        w.instructions = il;
        w.maxLocals = slot + 2;
        // helper results (a long takes two slots) and the receiver: generous
        w.maxStack = 8 + ha.length * 2;
        if (!moveAnnotation(handler, w, annotation)) return false;
        if (atBreak) moveToCall(annotation, e.breakAt());
        node.methods.add(w);
        return true;
    }

    /** True when the injector's single {@code @At} is {@code TAIL} or {@code RETURN}. */
    static boolean atEnd(AnnotationNode a) {
        AnnotationNode at = singleAt(a);
        if (at == null || at.values == null) return false;
        for (int i = 0; i + 1 < at.values.size(); i += 2)
            if ("value".equals(at.values.get(i))) return "TAIL".equals(at.values.get(i + 1)) || "RETURN".equals(at.values.get(i + 1));
        return false;
    }

    private static AnnotationNode singleAt(AnnotationNode a) {
        if (a.values == null) return null;
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if (!"at".equals(a.values.get(i))) continue;
            Object v = a.values.get(i + 1);
            if (v instanceof AnnotationNode n) return n;
            if (v instanceof List<?> l && l.size() == 1 && l.get(0) instanceof AnnotationNode n) return n;
        }
        return null;
    }

    /** The injection point becomes {@code @At(value = "INVOKE", target = call)} and the injection cancellable (answering {@code false} cancels). */
    private static void moveToCall(AnnotationNode a, String call) {
        AnnotationNode at = singleAt(a);
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", call));
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if ("cancellable".equals(a.values.get(i))) {
                a.values.set(i + 1, Boolean.TRUE);
                return;
            }
        }
        a.values.add("cancellable");
        a.values.add(Boolean.TRUE);
    }

    /** The injector annotation moves from the handler to the wrapper. */
    private static boolean moveAnnotation(MethodNode handler, MethodNode w, AnnotationNode annotation) {
        if (handler.invisibleAnnotations != null && handler.invisibleAnnotations.remove(annotation)) {
            if (w.invisibleAnnotations == null) w.invisibleAnnotations = new ArrayList<>();
            w.invisibleAnnotations.add(annotation);
            return true;
        }
        if (handler.visibleAnnotations != null && handler.visibleAnnotations.remove(annotation)) {
            if (w.visibleAnnotations == null) w.visibleAnnotations = new ArrayList<>();
            w.visibleAnnotations.add(annotation);
            return true;
        }
        return false;
    }

    /** A static helper call {@code Class.method} (a bare class name is of the migrate package). */
    private static MethodInsnNode helper(String token, String desc) {
        int dot = token.lastIndexOf('.');
        String cls = token.substring(0, dot);
        if (!cls.contains("/")) cls = HELPER_PACKAGE + cls;
        return new MethodInsnNode(Opcodes.INVOKESTATIC, cls, token.substring(dot + 1), desc, false);
    }

    /**
     * A MixinExtras {@code @ModifyReturnValue} handler {@code (old original, captured old parameters...)} of a target whose return type changed: the wrapper takes
     * the new original and the new parameters, converts the original to the old type, runs the handler and converts its answer back
     * ({@code retNew} also gets the new original, to keep what the old value did not carry).
     */
    private static boolean wrapValue(ClassNode node, MethodNode handler, AnnotationNode annotation, Entry e) {
        Type[] ha = Type.getArgumentTypes(handler.desc);
        Type oldRet = Type.getReturnType(handler.desc);
        Type newRet = Type.getReturnType(e.newDesc());
        if (ha.length < 1 || !ha[0].equals(oldRet) || !oldRet.equals(Type.getType(e.oldReturn()))) return false;
        if (ha.length - 1 > e.argMap().size()) return false;
        Type[] newArgs = Type.getArgumentTypes(e.newDesc());
        boolean isStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        Type[] wa = new Type[newArgs.length + 1];
        wa[0] = newRet;
        System.arraycopy(newArgs, 0, wa, 1, newArgs.length);
        String desc = Type.getMethodDescriptor(newRet, wa);
        String name = handler.name + "$mcc1201";
        for (MethodNode m : node.methods) if (m.name.equals(name) && m.desc.equals(desc)) return false;
        int[] slots = new int[wa.length];
        int slot = isStatic ? 0 : 1;
        for (int i = 0; i < wa.length; i++) {
            slots[i] = slot;
            slot += wa[i].getSize();
        }
        InsnList il = new InsnList();
        if (!isStatic) il.add(new VarInsnNode(Opcodes.ALOAD, 0));
        il.add(new VarInsnNode(Opcodes.ALOAD, slots[0]));
        il.add(helper(e.retOld(), "(Ljava/lang/Object;)Ljava/lang/Object;"));
        unbox(il, oldRet);
        for (int p = 1; p < ha.length; p++) {
            String tok = e.argMap().get(p - 1).trim();
            int at = tok.indexOf('@');
            if (at < 0) {
                int i = Integer.parseInt(tok) + 1;
                if (i >= wa.length || !wa[i].equals(ha[p])) return false;
                il.add(new VarInsnNode(wa[i].getOpcode(Opcodes.ILOAD), slots[i]));
                continue;
            }
            String helper = tok.substring(0, at);
            String arg = tok.substring(at + 1);
            if (arg.isEmpty()) {
                il.add(helper(helper, "()" + ha[p].getDescriptor()));
            } else {
                int i = Integer.parseInt(arg) + 1;
                if (i >= wa.length) return false;
                il.add(new VarInsnNode(wa[i].getOpcode(Opcodes.ILOAD), slots[i]));
                il.add(helper(helper, "(" + wa[i].getDescriptor() + ")" + ha[p].getDescriptor()));
            }
        }
        boolean itf = (node.access & Opcodes.ACC_INTERFACE) != 0;
        il.add(new MethodInsnNode(isStatic ? Opcodes.INVOKESTATIC : Opcodes.INVOKESPECIAL, node.name, handler.name, handler.desc, itf));
        box(il, oldRet);
        il.add(new VarInsnNode(Opcodes.ALOAD, slots[0]));
        il.add(helper(e.retNew(), "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"));
        il.add(new TypeInsnNode(Opcodes.CHECKCAST, newRet.getInternalName()));
        il.add(new InsnNode(Opcodes.ARETURN));
        MethodNode w = new MethodNode(handler.access, name, desc, null, null);
        w.instructions = il;
        w.maxLocals = slot + 1;
        w.maxStack = 8 + ha.length * 2;
        if (!moveAnnotation(handler, w, annotation)) return false;
        node.methods.add(w);
        return true;
    }

    private static final String[][] BOXES = {
        {"Z", "java/lang/Boolean", "booleanValue"}, {"B", "java/lang/Byte", "byteValue"}, {"C", "java/lang/Character", "charValue"}, {"S", "java/lang/Short", "shortValue"},
        {"I", "java/lang/Integer", "intValue"}, {"J", "java/lang/Long", "longValue"}, {"F", "java/lang/Float", "floatValue"}, {"D", "java/lang/Double", "doubleValue"}};

    /** The {@code Object} on the stack becomes a value of {@code t} (a {@code null} of a primitive type: a helper must not hand one over). */
    private static void unbox(InsnList il, Type t) {
        if (t.getSort() >= Type.ARRAY) {
            il.add(new TypeInsnNode(Opcodes.CHECKCAST, t.getInternalName()));
            return;
        }
        for (String[] b : BOXES) if (b[0].equals(t.getDescriptor())) {
            il.add(new TypeInsnNode(Opcodes.CHECKCAST, b[1]));
            il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, b[1], b[2], "()" + b[0], false));
        }
    }

    private static void box(InsnList il, Type t) {
        for (String[] b : BOXES) if (b[0].equals(t.getDescriptor())) {
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, b[1], "valueOf", "(" + b[0] + ")L" + b[1] + ";", false));
        }
    }
}
