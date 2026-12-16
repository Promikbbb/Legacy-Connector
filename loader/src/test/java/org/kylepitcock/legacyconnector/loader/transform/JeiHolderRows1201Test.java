package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** JEI 19 kept addRecipes/hideRecipes with the 1.20.1 signature: the @native rows still send a translated plugin's calls through JeiCompat. */
class JeiHolderRows1201Test implements Opcodes {
    private static final String REG = "mezz/jei/api/registration/IRecipeRegistration";
    private static final String MGR = "mezz/jei/api/recipe/IRecipeManager";
    private static final String TYPE = "Lmezz/jei/api/recipe/RecipeType;";

    private static MethodInsnNode migrated(String owner, String name, String desc) {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = "test/Plugin";
        c.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "register", "(L" + owner + ";" + TYPE + "Ljava/util/List;)V", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new VarInsnNode(ALOAD, 2));
        m.instructions.add(new MethodInsnNode(INVOKEINTERFACE, owner, name, desc, true));
        m.instructions.add(new InsnNode(RETURN));
        c.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(c);
        Mc1201Migration.apply(c, h);
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode call) return call;
        throw new AssertionError("no call left");
    }

    @Test
    void addRecipesGoesThroughTheHolderHelper() {
        MethodInsnNode call = migrated(REG, "addRecipes", "(" + TYPE + "Ljava/util/List;)V");
        assertEquals("org/kylepitcock/legacyconnector/v1_20_1/migrate/JeiCompat", call.owner);
        assertEquals(INVOKESTATIC, call.getOpcode());
        assertEquals("(L" + REG + ";" + TYPE + "Ljava/util/List;)V", call.desc);
    }

    @Test
    void hidingThroughTheRecipeManagerGoesThroughTheHolderHelper() {
        MethodInsnNode call = migrated(MGR, "hideRecipes", "(" + TYPE + "Ljava/util/Collection;)V");
        assertEquals("org/kylepitcock/legacyconnector/v1_20_1/migrate/JeiCompat", call.owner);
        assertEquals("hideRecipes", call.name);
    }
}
