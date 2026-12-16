package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A 1.18.2 / 1.19.2 biome source calling {@code super(stream)}: calls the no-argument constructor and answers collectPossibleBiomes from a field. */
class BiomeSourceSuper1192PassTest implements Opcodes {
    @Test
    void theOldSuperCallKeepsTheBiomesForCollectPossibleBiomes() {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC | ACC_ABSTRACT;
        n.name = "test/SkyBiomeSource";
        n.superName = BiomeSourceSuper1192Pass.BIOME_SOURCE;
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "(Ljava/util/stream/Stream;)V", null, null);
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        init.instructions.add(new VarInsnNode(ALOAD, 1));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, BiomeSourceSuper1192Pass.BIOME_SOURCE, "<init>", "(Ljava/util/stream/Stream;)V", false));
        init.instructions.add(new InsnNode(RETURN));
        init.maxLocals = 2;
        init.maxStack = 2;
        n.methods.add(init);
        assertEquals(2, BiomeSourceSuper1192Pass.apply(n));
        boolean noArg = false;
        for (AbstractInsnNode i : init.instructions) if (i instanceof MethodInsnNode c && c.name.equals("<init>") && c.desc.equals("()V")) noArg = true;
        assertTrue(noArg);
        assertTrue(n.methods.stream().anyMatch(m -> m.name.equals("collectPossibleBiomes") && m.desc.equals("()Ljava/util/stream/Stream;")));
        assertEquals(1, n.fields.size());
        n.accept(new ClassWriter(ClassWriter.COMPUTE_MAXS));
    }

    /** Forge 1.19.2's lazy {@code BiomeSource(Supplier)} constructor is taken like the stream and list ones. */
    @Test
    void forgesLazySupplierConstructorIsTakenToo() {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "test/LazyBiomeSource";
        n.superName = BiomeSourceSuper1192Pass.BIOME_SOURCE;
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "(Ljava/util/function/Supplier;)V", null, null);
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        init.instructions.add(new VarInsnNode(ALOAD, 1));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, BiomeSourceSuper1192Pass.BIOME_SOURCE, "<init>", "(Ljava/util/function/Supplier;)V", false));
        init.instructions.add(new InsnNode(RETURN));
        init.maxLocals = 2;
        init.maxStack = 2;
        n.methods.add(init);
        assertEquals(2, BiomeSourceSuper1192Pass.apply(n));
        assertTrue(n.methods.stream().anyMatch(m -> m.name.equals("collectPossibleBiomes")));
    }

    @Test
    void otherClassesStay() {
        ClassNode n = new ClassNode();
        n.name = "test/Other";
        n.superName = "java/lang/Object";
        assertEquals(0, BiomeSourceSuper1192Pass.apply(n));
    }
}
