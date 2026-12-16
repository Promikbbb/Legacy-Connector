package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A mod serializer's super call to a 1.20.1 vanilla serializer method must reach a helper that reads with the vanilla class's own codecs; a call that
 * falls to the general {@code RecipeSerializer} row ({@code RecipeCompat}) would find the mod's override again and recurse.
 */
class RecipeSerializerSuper1201Test implements Opcodes {
    private static final String C = "net/minecraft/world/item/crafting/";
    private static final String RL = "Lnet/minecraft/resources/ResourceLocation;";
    private static final String JO = "Lcom/google/gson/JsonObject;";
    private static final String FB = "Lnet/minecraft/network/FriendlyByteBuf;";
    private static final String CONTEXT = "Lnet/neoforged/neoforge/common/conditions/ICondition$IContext;";
    private static final String SERIALIZER_COMPAT = "org/kylepitcock/legacyconnector/v1_20_1/migrate/RecipeSerializerCompat";
    private static final String RECIPE_COMPAT = "org/kylepitcock/legacyconnector/v1_20_1/migrate/RecipeCompat";

    /** A mod class {@code superName} subclass whose method {@code name desc} makes one call ({@code opcode owner.name callDesc}) on its arguments. */
    private static ClassNode modClass(String superName, String[] interfaces, String name, String desc, int opcode, String owner, String callDesc, boolean itf) {
        return modClass(superName, interfaces, name, desc, opcode, owner, name, callDesc, itf);
    }

    private static ClassNode modClass(String superName, String[] interfaces, String name, String desc, int opcode, String owner, String callName, String callDesc, boolean itf) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "test/ModSerializer";
        n.superName = superName;
        if (interfaces != null) n.interfaces.addAll(java.util.List.of(interfaces));
        MethodNode m = new MethodNode(ACC_PUBLIC, name, desc, null, null);
        int slot = 0;
        m.instructions.add(new VarInsnNode(ALOAD, slot++));
        for (org.objectweb.asm.Type t : org.objectweb.asm.Type.getArgumentTypes(desc)) m.instructions.add(new VarInsnNode(ALOAD, slot++));
        m.instructions.add(new MethodInsnNode(opcode, owner, callName, callDesc, itf));
        m.instructions.add(new InsnNode(org.objectweb.asm.Type.getReturnType(desc).getSort() == org.objectweb.asm.Type.VOID ? RETURN : ARETURN));
        n.methods.add(m);
        return n;
    }

    private static MethodInsnNode migratedCall(ClassNode n, String method) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h);
        for (MethodNode m : n.methods) {
            if (!m.name.equals(method)) continue;
            for (var i = m.instructions.getFirst(); i != null; i = i.getNext()) {
                if (i instanceof MethodInsnNode call && !call.owner.endsWith("/SuperCalls")) return call;
            }
        }
        throw new AssertionError("no call in " + method);
    }

    private static void assertSuperHelper(String serializer, String recipe, String prefix) {
        String owner = C + serializer;
        String json = "(" + RL + JO + ")L" + C + recipe + ";";
        MethodInsnNode call = migratedCall(modClass(owner, null, "fromJson", json, INVOKESPECIAL, owner, json, false), "fromJson");
        assertEquals(INVOKESTATIC, call.getOpcode());
        assertEquals(SERIALIZER_COMPAT + "." + prefix + "FromJson(L" + owner + ";" + RL + JO + ")L" + C + recipe + ";", call.owner + "." + call.name + call.desc);

        String read = "(" + RL + FB + ")L" + C + recipe + ";";
        call = migratedCall(modClass(owner, null, "fromNetwork", read, INVOKESPECIAL, owner, read, false), "fromNetwork");
        assertEquals(SERIALIZER_COMPAT + "." + prefix + "FromNetwork", call.owner + "." + call.name);

        String write = "(" + FB + "L" + C + recipe + ";)V";
        call = migratedCall(modClass(owner, null, "toNetwork", write, INVOKESPECIAL, owner, write, false), "toNetwork");
        assertEquals(SERIALIZER_COMPAT + "." + prefix + "ToNetwork", call.owner + "." + call.name);
    }

    @Test
    void cookingSerializerSuperCallsReadWithTheVanillaCodecs() {
        assertSuperHelper("SimpleCookingSerializer", "AbstractCookingRecipe", "cooking");
    }

    @Test
    void specialCraftingSerializerSuperCallsReadWithTheVanillaCodecs() {
        assertSuperHelper("SimpleCraftingRecipeSerializer", "CraftingRecipe", "crafting");
    }

    @Test
    void smithingSerializerSuperCallsReadWithTheVanillaCodecs() {
        assertSuperHelper("SmithingTransformRecipe$Serializer", "SmithingTransformRecipe", "smithingTransform");
        assertSuperHelper("SmithingTrimRecipe$Serializer", "SmithingTrimRecipe", "smithingTrim");
    }

    @Test
    void shapelessSuperCallStillUsesItsOwnHelper() {
        assertSuperHelper("ShapelessRecipe$Serializer", "ShapelessRecipe", "shapeless");
    }

    @Test
    void aVirtualCallThroughTheCookingTypeDispatches() {
        // a field typed SimpleCookingSerializer<MyRecipe>: the object's own method, not the parent's codec
        String owner = C + "SimpleCookingSerializer";
        String json = "(" + RL + JO + ")L" + C + "AbstractCookingRecipe;";
        String desc = "(L" + owner + ";" + RL + JO + ")L" + C + "AbstractCookingRecipe;";
        ClassNode n = modClass("java/lang/Object", null, "read", desc, INVOKEVIRTUAL, owner, "fromJson", json, false);
        // the receiver is the first argument here, not this
        MethodNode m = n.methods.get(0);
        m.access |= ACC_STATIC;
        m.instructions.remove(m.instructions.getFirst());
        MethodInsnNode call = migratedCall(n, "read");
        assertEquals(SERIALIZER_COMPAT + ".cookingFromJsonVirtual", call.owner + "." + call.name);

        String write = "(" + FB + "L" + C + "AbstractCookingRecipe;)V";
        String writeDesc = "(L" + owner + ";" + FB + "L" + C + "AbstractCookingRecipe;)V";
        n = modClass("java/lang/Object", null, "write", writeDesc, INVOKEVIRTUAL, owner, "toNetwork", write, false);
        m = n.methods.get(0);
        m.access |= ACC_STATIC;
        m.instructions.remove(m.instructions.getFirst());
        call = migratedCall(n, "write");
        assertEquals(RECIPE_COMPAT + ".toNetwork(L" + C + "RecipeSerializer;" + FB + "L" + C + "Recipe;)V", call.owner + "." + call.name + call.desc);
    }

    @Test
    void forgesDefaultContextFromJsonCallsTheTwoArgumentMethod() {
        // RecipeSerializer.super.fromJson(id, json, context) in a mod's own three-argument override
        String serializer = C + "RecipeSerializer";
        String desc = "(" + RL + JO + CONTEXT + ")L" + C + "Recipe;";
        ClassNode n = modClass("java/lang/Object", new String[] {serializer}, "fromJson", desc, INVOKESPECIAL, serializer, desc, true);
        MethodInsnNode call = migratedCall(n, "fromJson");
        assertEquals(INVOKESTATIC, call.getOpcode());
        assertFalse(call.itf);
        assertEquals(RECIPE_COMPAT + ".superFromJsonWithContext(L" + serializer + ";" + RL + JO + CONTEXT + ")L" + C + "Recipe;", call.owner + "." + call.name + call.desc);
    }
}
