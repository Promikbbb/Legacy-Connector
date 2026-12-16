package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** ATM7 run 94: Better Mineshafts reads the feature of each structure set entry, vanilla's mineshaft included. */
class StructureFeatureRead1182PassTest {
    private static ClassNode withRead(boolean feature) {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/mixin/DisableVanilla";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "f", "(Ljava/lang/Object;)Ljava/lang/Object;", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new TypeInsnNode(Opcodes.CHECKCAST, StructureFeatureRead1182Pass.STAND_IN));
        m.instructions.add(new LabelNode());
        m.instructions.add(feature
                ? new FieldInsnNode(Opcodes.GETFIELD, StructureFeatureRead1182Pass.STAND_IN, "feature", "L" + StructureFeatureRead1182Pass.FEATURE + ";")
                : new FieldInsnNode(Opcodes.GETFIELD, StructureFeatureRead1182Pass.STAND_IN, "config", "Lnet/minecraft/world/level/levelgen/feature/configurations/FeatureConfiguration;"));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 1;
        m.maxLocals = 1;
        node.methods.add(m);
        return node;
    }

    @Test
    void theFeatureOfACastStructureIsReadThroughTheHelper() {
        ClassNode node = withRead(true);
        assertEquals(1, StructureFeatureRead1182Pass.apply(node));
        var insns = node.methods.get(0).instructions.toArray();
        TypeInsnNode cast = (TypeInsnNode) insns[1];
        assertEquals(StructureFeatureRead1182Pass.STRUCTURE, cast.desc, "the cast accepts any structure");
        MethodInsnNode call = (MethodInsnNode) insns[3];
        assertEquals(StructureFeatureRead1182Pass.HELPER, call.owner);
        assertEquals("featureOf", call.name);
        assertEquals(0, StructureFeatureRead1182Pass.apply(node), "once");
    }

    @Test
    void anyOtherReadKeepsItsCast() {
        ClassNode node = withRead(false);
        assertEquals(0, StructureFeatureRead1182Pass.apply(node));
        assertTrue(node.methods.get(0).instructions.get(1) instanceof TypeInsnNode t && t.desc.equals(StructureFeatureRead1182Pass.STAND_IN));
    }

    /** ATM7 run 102: PneumaticCraft casts each structure of a tag to the stand-in and asks StructureManager.getStartForFeature (1.19: ...ForStructure). */
    private static ClassNode withStartQuery(boolean afterMigration) {
        String sm = "net/minecraft/world/level/StructureManager";
        String sp = "Lnet/minecraft/core/SectionPos;";
        String start = "Lnet/minecraft/world/level/levelgen/structure/StructureStart;";
        String access = "Lnet/minecraft/world/level/chunk/StructureAccess;";
        String second = afterMigration ? "L" + StructureFeatureRead1182Pass.STRUCTURE + ";" : "L" + StructureFeatureRead1182Pass.STAND_IN + ";";
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/OilLake";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "f", "(L" + sm + ";" + sp + "Ljava/lang/Object;" + access + ")" + start, null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
        m.instructions.add(new TypeInsnNode(Opcodes.CHECKCAST, StructureFeatureRead1182Pass.STAND_IN));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 3));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, sm, afterMigration ? "getStartForStructure" : "getStartForFeature", "(" + sp + second + access + ")" + start, false));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 4;
        m.maxLocals = 4;
        node.methods.add(m);
        return node;
    }

    @Test
    void aCastFeedingAStructureParameterOnlyNeedsAStructure() {
        ClassNode node = withStartQuery(true);
        assertEquals(1, StructureFeatureRead1182Pass.relaxCasts(node));
        assertEquals(StructureFeatureRead1182Pass.STRUCTURE, ((TypeInsnNode) node.methods.get(0).instructions.get(3)).desc);
    }

    @Test
    void aCastFeedingAStandInParameterStays() {
        ClassNode node = withStartQuery(false);
        assertEquals(0, StructureFeatureRead1182Pass.relaxCasts(node));
        assertEquals(StructureFeatureRead1182Pass.STAND_IN, ((TypeInsnNode) node.methods.get(0).instructions.get(3)).desc);
    }

    @Test
    void theOldStartQueryIsTheNewOneOnAStructure() {
        Mc1201Tables t = Mc1201Tables.forSource("1.18.2");
        var row = t.calls.get("net/minecraft/world/level/StructureManager.getStartForFeature(Lnet/minecraft/core/SectionPos;L" + StructureFeatureRead1182Pass.STAND_IN
                + ";Lnet/minecraft/world/level/chunk/StructureAccess;)Lnet/minecraft/world/level/levelgen/structure/StructureStart;");
        org.junit.jupiter.api.Assertions.assertNotNull(row);
        assertEquals("getStartForStructure", row.helperName());
        assertEquals("net/minecraft/world/level/chunk/StructureAccess", Mc1201Tables.forSource("1.18.2").classes.get("net/minecraft/world/level/chunk/FeatureAccess"));
    }
}
