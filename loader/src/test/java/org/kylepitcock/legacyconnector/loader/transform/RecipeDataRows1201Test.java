package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Recipe data a translated mod reads through 1.20.1 API: Forge's FluidStack.CODEC, an ingredient's values array, and a CODEC constant that was a Codec
 * in 1.20.1 and is a MapCodec now.
 */
class RecipeDataRows1201Test implements Opcodes {
    private static final String MIGRATE = "org/kylepitcock/legacyconnector/v1_20_1/migrate/";

    private static MethodInsnNode only(MethodNode m) {
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) if (i instanceof MethodInsnNode call) return call;
        throw new AssertionError("no call");
    }

    private static ClassNode modClass(MethodNode m) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "test/ModRecipe";
        n.superName = "java/lang/Object";
        n.methods.add(m);
        return n;
    }

    private static void migrate(ClassNode n) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h);
    }

    @Test
    void forgeFluidStackCodecIsTheLegacyCodec() {
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "codec", "()Lcom/mojang/serialization/Codec;", null, null);
        m.instructions.add(new FieldInsnNode(GETSTATIC, "net/neoforged/neoforge/fluids/FluidStack", "CODEC", "Lcom/mojang/serialization/Codec;"));
        m.instructions.add(new InsnNode(ARETURN));
        migrate(modClass(m));
        MethodInsnNode call = only(m);
        assertEquals(MIGRATE + "LegacyFluidStackCodec.legacyCodec()Lcom/mojang/serialization/Codec;", call.owner + "." + call.name + call.desc);
    }

    @Test
    void ingredientValuesReadGoesToTheHelper() {
        String values = "[Lnet/minecraft/world/item/crafting/Ingredient$Value;";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "first", "(Lnet/minecraft/world/item/crafting/Ingredient;)" + values, null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new FieldInsnNode(GETFIELD, "net/minecraft/world/item/crafting/Ingredient", "values", values));
        m.instructions.add(new InsnNode(ARETURN));
        migrate(modClass(m));
        MethodInsnNode call = only(m);
        assertEquals(INVOKESTATIC, call.getOpcode());
        assertEquals(MIGRATE + "RecipeCompat.legacyValues(Lnet/minecraft/world/item/crafting/Ingredient;)" + values, call.owner + "." + call.name + call.desc);
    }

    private static final String PLACEMENT = "net/minecraft/world/level/levelgen/structure/placement/";
    private static final String CODEC = "Lcom/mojang/serialization/Codec;";
    private static final String MAP_CODEC = "Lcom/mojang/serialization/MapCodec;";

    private static MethodNode readCodec(String owner) {
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "codec", "()" + CODEC, null, null);
        m.instructions.add(new FieldInsnNode(GETSTATIC, owner, "CODEC", CODEC));
        m.instructions.add(new InsnNode(ARETURN));
        return m;
    }

    @Test
    void codecThatBecameAMapCodecIsReadAsItsCodec() {
        McMembers1201.setForTests(Map.of(
                PLACEMENT + "RandomSpreadStructurePlacement", new McMembers1201.Members(Set.of(), Set.of("CODEC:" + MAP_CODEC)),
                PLACEMENT + "StructurePlacement", new McMembers1201.Members(Set.of(), Set.of("CODEC:" + CODEC))));
        try {
            MethodNode m = readCodec(PLACEMENT + "RandomSpreadStructurePlacement");
            migrate(modClass(m));
            FieldInsnNode read = (FieldInsnNode) m.instructions.getFirst();
            assertEquals(PLACEMENT + "RandomSpreadStructurePlacement.CODEC:" + MAP_CODEC, read.owner + "." + read.name + ":" + read.desc);
            MethodInsnNode asCodec = (MethodInsnNode) read.getNext();
            assertEquals(INVOKEVIRTUAL, asCodec.getOpcode());
            assertEquals("com/mojang/serialization/MapCodec.codec()" + CODEC, asCodec.owner + "." + asCodec.name + asCodec.desc);
            assertEquals(ARETURN, asCodec.getNext().getOpcode());
        } finally {
            McMembers1201.setForTests(null);
        }
    }

    @Test
    void codecThatIsStillACodecIsLeftAlone() {
        McMembers1201.setForTests(Map.of(
                PLACEMENT + "StructurePlacement", new McMembers1201.Members(Set.of(), Set.of("CODEC:" + CODEC))));
        try {
            MethodNode m = readCodec(PLACEMENT + "StructurePlacement");
            AbstractInsnNode before = m.instructions.getFirst();
            migrate(modClass(m));
            assertSame(before, m.instructions.getFirst());
            assertEquals(CODEC, ((FieldInsnNode) before).desc);
            assertEquals(ARETURN, before.getNext().getOpcode());
        } finally {
            McMembers1201.setForTests(null);
        }
    }
}
