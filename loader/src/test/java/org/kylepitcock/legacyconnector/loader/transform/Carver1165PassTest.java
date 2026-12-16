package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A 1.16 mod's carver extends the stand-in; configured(config) on any carver takes the 1.16 configuration; other uses stay the game's. */
class Carver1165PassTest {
    private static final String CODEC = "Lcom/mojang/serialization/Codec;";

    private static ClassNode carver() {
        ClassNode c = new ClassNode();
        c.version = Opcodes.V17;
        c.access = Opcodes.ACC_PUBLIC;
        c.name = "mod/Caves";
        c.superName = Carver1165Pass.CARVER;
        c.signature = "L" + Carver1165Pass.CARVER + "<Lnet/minecraft/world/level/levelgen/feature/configurations/ProbabilityFeatureConfiguration;>;";
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "(" + CODEC + ")V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, Carver1165Pass.CARVER, "<init>", "(" + CODEC + ")V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        c.methods.add(init);
        return c;
    }

    private static ClassNode registration(String owner) {
        ClassNode c = new ClassNode();
        c.version = Opcodes.V17;
        c.name = "mod/Carvers";
        c.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "make", "()V", null, null);
        m.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        m.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, owner, "configured", Carver1165Pass.CONFIGURED_DESC, false));
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        c.methods.add(m);
        return c;
    }

    private static MethodInsnNode call(ClassNode c, int index) {
        return (MethodInsnNode) c.methods.get(0).instructions.get(index);
    }

    @Test
    void aModCarverExtendsTheStandInAndItsSuperCallFollows() {
        ClassNode caves = carver();
        Mc1201Hierarchy h = new Mc1201Hierarchy().add(caves);
        assertEquals(2, Carver1165Pass.apply(caves, h));
        assertEquals(Carver1165Pass.STAND_IN, caves.superName);
        assertNull(caves.signature);
        assertEquals(Carver1165Pass.STAND_IN, call(caves, 2).owner);
    }

    @Test
    void configuredTakesTheLegacyConfigurationOnModAndGameCarvers() {
        ClassNode caves = carver();
        ClassNode mod = registration("mod/Caves");
        ClassNode vanilla = registration(Carver1165Pass.CARVER);
        Mc1201Hierarchy h = new Mc1201Hierarchy().add(caves).add(mod).add(vanilla);
        // the carver first: rebased, it is a subclass of the stand-in
        Carver1165Pass.apply(caves, h);
        assertEquals(1, Carver1165Pass.apply(mod, h));
        assertEquals(1, Carver1165Pass.apply(vanilla, h));
        for (ClassNode c : new ClassNode[] {mod, vanilla}) {
            MethodInsnNode configured = call(c, 2);
            assertEquals(Opcodes.INVOKESTATIC, configured.getOpcode());
            assertEquals(Carver1165Pass.STAND_IN, configured.owner);
            assertEquals(Carver1165Pass.HELPER_DESC, configured.desc);
        }
    }

    @Test
    void otherClassesAreLeftAlone() {
        ClassNode other = registration("mod/NotACarver");
        other.superName = "java/lang/Object";
        assertEquals(0, Carver1165Pass.apply(other, new Mc1201Hierarchy().add(other)));
    }
}
