package org.kylepitcock.legacyconnector.loader.transform;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LocalVariableNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Value types a forward stage widened to an interface the old class implements ({@code mc-widened.tsv}: old class, interface, in the host's names).
 * 1.19.4 made {@code BehaviorControl} the type of a brain task: {@code GateBehavior}/{@code RunOne} and the tasks {@code BehaviorBuilder} makes no longer
 * extend {@code Behavior}. A 1.19.2 mod that types its tasks as {@code Behavior} (its own methods' parameters, {@code (Behavior) task} casts of a gate's
 * entries) hands such a task where its own code wants a {@code Behavior}: the verifier rejects the class, or the cast fails.
 * <p>
 * In the mod's code the old class as a value type becomes the interface: the descriptors of the mod's own fields and methods and of references to them
 * (they stay consistent across the jars of a set, each gets the same rewrite), {@code checkcast}/{@code anewarray}, and a call of an old class's method that
 * the interface declares goes to the interface; a member only the old class has gets its receiver cast back. {@code instanceof} keeps the old class: in
 * 1.21.1 a task that is no {@code Behavior} has none of its members. The old class as a super class, {@code new} and its other members stay: a mod task
 * that extends {@code Behavior} is still one, and is a {@code BehaviorControl} too. A member a Minecraft ancestor declares with the old type keeps it.
 */
final class WidenedTypes {
    private static final String FILE = "mc-widened.tsv";
    private static final Map<String, Map<String, String>> BY_SOURCE = new ConcurrentHashMap<>();

    private WidenedTypes() {}

    /** Old class -> interface, for the stages on the way from {@code source} to the host. */
    static Map<String, String> of(String source) {
        return BY_SOURCE.computeIfAbsent(source, s -> {
            Map<String, String> out = new LinkedHashMap<>();
            for (ForwardStage stage : ForwardStage.chainFrom(s)) {
                try (InputStream in = stage.open(FILE)) {
                    if (in == null) continue;
                    for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                        if (l.isBlank() || l.startsWith("#")) continue;
                        String[] c = l.split("\t");
                        if (c.length < 2) throw new IllegalStateException("Bad row in " + stage.resource(FILE) + ": " + l);
                        out.put(c[0].strip(), c[1].strip());
                    }
                } catch (IOException e) {
                    throw new IllegalStateException("Corrupt table " + stage.resource(FILE), e);
                }
            }
            return Map.copyOf(out);
        });
    }

    static int apply(ClassNode node, String source, Mc1201Hierarchy h) {
        return apply(node, of(source), h);
    }

    static int apply(ClassNode node, Map<String, String> widened, Mc1201Hierarchy h) {
        if (widened.isEmpty() || !mentions(node, widened)) return 0;
        int n = 0;
        for (FieldNode f : node.fields) {
            String d = desc(f.desc, widened);
            if (!d.equals(f.desc) && !hostDeclares(node.name, f.name + ":" + f.desc, true, h)) {
                f.desc = d;
                n++;
            }
        }
        for (MethodNode m : node.methods) {
            String md = desc(m.desc, widened);
            if (!md.equals(m.desc) && !m.name.equals("<clinit>") && !hostDeclares(node.name, m.name + m.desc, false, h)) {
                m.desc = md;
                n++;
            }
            if (m.localVariables != null) for (LocalVariableNode v : m.localVariables) v.desc = desc(v.desc, widened);
            if (m.instructions == null) continue;
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof TypeInsnNode t) {
                    // new: the class itself; instanceof: the honest question (a BehaviorBuilder task is no Behavior and has none of its members)
                    if (t.getOpcode() == Opcodes.NEW || t.getOpcode() == Opcodes.INSTANCEOF) continue;
                    String to = internal(t.desc, widened);
                    if (!to.equals(t.desc)) {
                        t.desc = to;
                        n++;
                    }
                } else if (insn instanceof MethodInsnNode call) {
                    String to = widened.get(call.owner);
                    if (to != null && call.getOpcode() == Opcodes.INVOKEVIRTUAL && hostDeclares(to, call.name + call.desc, false, h)) {
                        call.owner = to;
                        call.itf = true;
                        call.setOpcode(Opcodes.INVOKEINTERFACE);
                        n++;
                    } else if (to != null && call.getOpcode() == Opcodes.INVOKEVIRTUAL) {
                        // a member only the old class has: its receiver may now be typed as the interface
                        castReceiver(m, call, Type.getArgumentTypes(call.desc), call.owner);
                        n++;
                    } else if (legacyOwner(call.owner, h)) {
                        String d = desc(call.desc, widened);
                        if (!d.equals(call.desc) && !hostDeclares(call.owner, call.name + call.desc, false, h)) {
                            call.desc = d;
                            n++;
                        }
                    }
                } else if (insn instanceof FieldInsnNode f) {
                    if (widened.containsKey(f.owner) && (f.getOpcode() == Opcodes.GETFIELD || f.getOpcode() == Opcodes.PUTFIELD)) {
                        castReceiver(m, f, f.getOpcode() == Opcodes.GETFIELD ? new Type[0] : new Type[] {Type.getType(f.desc)}, f.owner);
                        n++;
                        continue;
                    }
                    if (!legacyOwner(f.owner, h)) continue;
                    String d = desc(f.desc, widened);
                    if (!d.equals(f.desc) && !hostDeclares(f.owner, f.name + ":" + f.desc, true, h)) {
                        f.desc = d;
                        n++;
                    }
                } else if (insn instanceof InvokeDynamicInsnNode indy) {
                    String d = desc(indy.desc, widened);
                    if (!d.equals(indy.desc)) {
                        indy.desc = d;
                        n++;
                    }
                    for (int i = 0; i < indy.bsmArgs.length; i++) {
                        Object a = indy.bsmArgs[i];
                        if (a instanceof Type t && t.getSort() == Type.METHOD) {
                            String td = desc(t.getDescriptor(), widened);
                            if (!td.equals(t.getDescriptor())) indy.bsmArgs[i] = Type.getMethodType(td);
                        } else if (a instanceof Handle hd) {
                            Handle to = handle(hd, widened, h);
                            if (to != hd) {
                                indy.bsmArgs[i] = to;
                                n++;
                            }
                        }
                    }
                }
            }
        }
        return n;
    }

    /**
     * {@code checkcast old} on the receiver of {@code insn}, under its {@code args}: inserted right before it when nothing lies above the receiver,
     * else the arguments are parked in fresh locals and pushed back after the cast.
     */
    private static void castReceiver(MethodNode m, AbstractInsnNode insn, Type[] args, String old) {
        org.objectweb.asm.tree.InsnList il = new org.objectweb.asm.tree.InsnList();
        int[] slot = new int[args.length];
        int next = m.maxLocals;
        for (int i = 0; i < args.length; i++) {
            slot[i] = next;
            next += args[i].getSize();
        }
        for (int i = args.length - 1; i >= 0; i--) il.add(new org.objectweb.asm.tree.VarInsnNode(args[i].getOpcode(Opcodes.ISTORE), slot[i]));
        il.add(new TypeInsnNode(Opcodes.CHECKCAST, old));
        for (int i = 0; i < args.length; i++) il.add(new org.objectweb.asm.tree.VarInsnNode(args[i].getOpcode(Opcodes.ILOAD), slot[i]));
        m.instructions.insertBefore(insn, il);
        m.maxLocals = next;
    }

    private static Handle handle(Handle hd, Map<String, String> widened, Mc1201Hierarchy h) {
        String to = widened.get(hd.getOwner());
        if (to != null && hd.getTag() == Opcodes.H_INVOKEVIRTUAL && hostDeclares(to, hd.getName() + hd.getDesc(), false, h)) {
            return new Handle(Opcodes.H_INVOKEINTERFACE, to, hd.getName(), hd.getDesc(), true);
        }
        if (!legacyOwner(hd.getOwner(), h)) return hd;
        boolean field = hd.getTag() <= Opcodes.H_PUTSTATIC;
        String d = desc(hd.getDesc(), widened);
        if (d.equals(hd.getDesc()) || hostDeclares(hd.getOwner(), hd.getName() + (field ? ":" : "") + hd.getDesc(), field, h)) return hd;
        return new Handle(hd.getTag(), hd.getOwner(), hd.getName(), d, hd.isInterface());
    }

    /** A class of a legacy jar (this one or a peer), or one nobody knows: not Minecraft's (also one 1.21.1 removed), not the JDK's. */
    private static boolean legacyOwner(String owner, Mc1201Hierarchy h) {
        // a Minecraft class 1.21.1 no longer has (1.19.2's RunIf) is no mod class: its table rows key on the old descriptor
        return !owner.startsWith("[") && !owner.startsWith("java/") && !owner.startsWith("javax/") && !owner.startsWith("net/minecraft/")
                && !owner.startsWith("com/mojang/") && !h.isMinecraft(owner);
    }

    /** A Minecraft class on the way up from {@code owner} declares the member ({@code name+desc} or {@code name:desc}) with exactly this descriptor. */
    private static boolean hostDeclares(String owner, String member, boolean field, Mc1201Hierarchy h) {
        for (String a : h.minecraftAncestors(owner)) {
            McMembers1201.Members ms = McMembers1201.get(a);
            if (ms != null && (field ? ms.fields() : ms.methods()).contains(member)) return true;
        }
        return false;
    }

    private static boolean mentions(ClassNode node, Map<String, String> widened) {
        // cheap filter: the constant pool is not at hand, so look at the descriptors and type instructions
        for (FieldNode f : node.fields) if (!desc(f.desc, widened).equals(f.desc)) return true;
        for (MethodNode m : node.methods) {
            if (!desc(m.desc, widened).equals(m.desc)) return true;
            if (m.instructions == null) continue;
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof TypeInsnNode t && !internal(t.desc, widened).equals(t.desc)) return true;
                if (insn instanceof MethodInsnNode c && (widened.containsKey(c.owner) || !desc(c.desc, widened).equals(c.desc))) return true;
                if (insn instanceof FieldInsnNode f && !desc(f.desc, widened).equals(f.desc)) return true;
                if (insn instanceof InvokeDynamicInsnNode indy) return true;
            }
        }
        return false;
    }

    /** A type descriptor or method descriptor with each widened class (also as an array element) replaced. */
    static String desc(String d, Map<String, String> widened) {
        if (d == null || d.indexOf('L') < 0) return d;
        for (Map.Entry<String, String> e : widened.entrySet()) {
            String from = "L" + e.getKey() + ";";
            if (d.contains(from)) d = d.replace(from, "L" + e.getValue() + ";");
        }
        return d;
    }

    /** The internal name of a {@code checkcast}/{@code instanceof}/{@code anewarray} operand (a class or an array descriptor), widened. */
    private static String internal(String name, Map<String, String> widened) {
        if (name.startsWith("[")) return desc(name, widened);
        String to = widened.get(name);
        return to == null ? name : to;
    }
}
