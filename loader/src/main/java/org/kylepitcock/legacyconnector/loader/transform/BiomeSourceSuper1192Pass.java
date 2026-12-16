package org.kylepitcock.legacyconnector.loader.transform;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Forward stages B and C: until 1.19.2 a mod's biome source handed its possible biomes to {@code BiomeSource}'s constructor ({@code super(stream)} or
 * {@code super(list)}); 1.19.3 kept only the no-argument constructor and asks the source for them through {@code collectPossibleBiomes()}. A direct
 * subclass of {@code BiomeSource} calling the old constructor calls the new one, keeps the biomes in a field of its own, and gets
 * {@code collectPossibleBiomes()} answering them (unless it declares that method itself). Forge 1.19.2's lazy {@code super(supplier)} is read on first use.
 */
final class BiomeSourceSuper1192Pass {
    static final String BIOME_SOURCE = "net/minecraft/world/level/biome/BiomeSource";
    private static final String HELPER = "org/kylepitcock/legacyconnector/v1_19_2/migrate/BiomeSources1192";
    private static final String FIELD = "legacyconnector$possibleBiomes";
    private static final String STREAM_CTOR = "(Ljava/util/stream/Stream;)V";
    private static final String LIST_CTOR = "(Ljava/util/List;)V";
    /** Forge 1.19.2's lazy constructor: the biomes are asked for once the registries exist. */
    private static final String SUPPLIER_CTOR = "(Ljava/util/function/Supplier;)V";

    private BiomeSourceSuper1192Pass() {}

    /** Returns the number of constructor calls changed (plus one for the added method). */
    static int apply(ClassNode node) {
        if (!BIOME_SOURCE.equals(node.superName)) return 0;
        int n = 0;
        for (MethodNode m : node.methods) {
            if (!m.name.equals("<init>") || m.instructions == null) continue;
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; ) {
                AbstractInsnNode next = insn.getNext();
                if (insn instanceof MethodInsnNode c && c.getOpcode() == Opcodes.INVOKESPECIAL && c.owner.equals(BIOME_SOURCE) && c.name.equals("<init>")
                        && (c.desc.equals(STREAM_CTOR) || c.desc.equals(LIST_CTOR) || c.desc.equals(SUPPLIER_CTOR))) {
                    int tmp = m.maxLocals++;
                    InsnList before = new InsnList();
                    before.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "biomes", "(Ljava/lang/Object;)Ljava/util/List;", false));
                    before.add(new VarInsnNode(Opcodes.ASTORE, tmp));
                    m.instructions.insertBefore(c, before);
                    InsnList after = new InsnList();
                    after.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    after.add(new VarInsnNode(Opcodes.ALOAD, tmp));
                    after.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, FIELD, "Ljava/util/List;"));
                    m.instructions.insert(c, after);
                    c.desc = "()V";
                    m.maxStack += 2;
                    n++;
                }
                insn = next;
            }
        }
        if (n == 0) return 0;
        node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC, FIELD, "Ljava/util/List;", null, null));
        boolean declared = false;
        for (MethodNode m : node.methods) if (m.name.equals("collectPossibleBiomes") && m.desc.equals("()Ljava/util/stream/Stream;")) declared = true;
        if (!declared) {
            MethodNode c = new MethodNode(Opcodes.ACC_PROTECTED | Opcodes.ACC_SYNTHETIC, "collectPossibleBiomes", "()Ljava/util/stream/Stream;", null, null);
            c.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            c.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, FIELD, "Ljava/util/List;"));
            c.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "stream", "(Ljava/util/List;)Ljava/util/stream/Stream;", false));
            c.instructions.add(new InsnNode(Opcodes.ARETURN));
            c.maxLocals = 1;
            c.maxStack = 1;
            node.methods.add(c);
            n++;
        }
        return n;
    }
}
