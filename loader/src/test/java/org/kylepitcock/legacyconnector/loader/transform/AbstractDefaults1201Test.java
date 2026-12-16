package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * {@code mc-defaults.tsv} (methods 1.21.1 declares abstract that a 1.20.1 class never wrote) and the group A bridge rows of the 2026-12-15 linkage audit:
 * fake levels, animals, hanging entities, single-item containers, recipe holders.
 */
class AbstractDefaults1201Test implements Opcodes {
    private static final String GAPS = "org/kylepitcock/legacyconnector/v1_20_1/migrate/AbstractGaps1201";
    private static final String LEVEL = "net/minecraft/world/level/Level";
    private static final String MAP_DATA = "Lnet/minecraft/world/level/saveddata/maps/MapItemSavedData;";
    private static final String MAP_ID = "Lnet/minecraft/world/level/saveddata/maps/MapId;";

    private static ClassNode cls(String name, String sup, int access, String... itfs) {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC | access;
        c.name = name;
        c.superName = sup;
        c.interfaces = new java.util.ArrayList<>(List.of(itfs));
        return c;
    }

    private static void method(ClassNode c, String name, String desc, int ret) {
        MethodNode m = new MethodNode(ACC_PUBLIC, name, desc, null, null);
        if (ret == RETURN) {
            m.instructions.add(new InsnNode(RETURN));
        } else {
            m.instructions.add(new InsnNode(ret == IRETURN ? ICONST_0 : ACONST_NULL));
            m.instructions.add(new InsnNode(ret));
        }
        c.methods.add(m);
    }

    private static MethodNode find(ClassNode c, String name, String desc) {
        for (MethodNode m : c.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
        return null;
    }

    private static MethodInsnNode onlyCall(MethodNode m) {
        MethodInsnNode found = null;
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof MethodInsnNode call) {
                if (found != null) throw new AssertionError("more than one call in " + m.name);
                found = call;
            }
        }
        assertNotNull(found, m.name);
        return found;
    }

    private static void migrate(ClassNode... classes) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        for (ClassNode c : classes) h.add(c);
        for (ClassNode c : classes) Mc1201Migration.apply(c, h);
    }

    /** A mod's fake level: the new abstract Level methods are answered by the helpers, its 1.20.1 map methods are bridged. */
    @Test
    void aFakeLevelGetsTheNewLevelMethodsAndItsMapMethodsBridged() {
        ClassNode level = cls("test/FakeLevel", LEVEL, 0);
        method(level, "getMapData", "(Ljava/lang/String;)" + MAP_DATA, ARETURN);
        method(level, "getFreeMapId", "()I", IRETURN);
        migrate(level);

        MethodInsnNode tick = onlyCall(find(level, "tickRateManager", "()Lnet/minecraft/world/TickRateManager;"));
        assertEquals(GAPS, tick.owner);
        assertEquals("(Ljava/lang/Object;)Lnet/minecraft/world/TickRateManager;", tick.desc);
        assertNotNull(find(level, "potionBrewing", "()Lnet/minecraft/world/item/alchemy/PotionBrewing;"));
        assertEquals("(Ljava/lang/Object;F)V", onlyCall(find(level, "setDayTimePerTick", "(F)V")).desc);

        MethodNode getMap = find(level, "getMapData", "(" + MAP_ID + ")" + MAP_DATA);
        assertNotNull(getMap, "getMapData(MapId) bridges the String form");
        List<String> calls = new java.util.ArrayList<>();
        for (AbstractInsnNode in : getMap.instructions) if (in instanceof MethodInsnNode mi) calls.add(mi.owner + "." + mi.name + mi.desc);
        // (a marked-super prelude may come first: other rows send getMapData(String) calls to helpers)
        assertEquals(List.of(GAPS + ".mapKey(" + MAP_ID + ")Ljava/lang/String;", "test/FakeLevel.getMapData(Ljava/lang/String;)" + MAP_DATA),
                calls.subList(calls.size() - 2, calls.size()));
        assertNotNull(find(level, "getFreeMapId", "()" + MAP_ID));
        // no default for the bridged ones, and the 1.20.1 methods stay
        assertNotNull(find(level, "getMapData", "(Ljava/lang/String;)" + MAP_DATA));
    }

    /** A subclass of a concrete game level (ServerLevel implements the methods) and an abstract mod class get nothing. */
    @Test
    void noDefaultWhereTheGameOrTheClassItselfCannotNeedOne() {
        ClassNode server = cls("test/ModServerLevel", "net/minecraft/server/level/ServerLevel", 0);
        ClassNode abstractLevel = cls("test/AbstractLevel", LEVEL, ACC_ABSTRACT);
        migrate(server, abstractLevel);
        assertNull(find(server, "tickRateManager", "()Lnet/minecraft/world/TickRateManager;"));
        assertNull(find(abstractLevel, "tickRateManager", "()Lnet/minecraft/world/TickRateManager;"));
    }

    /** An animal without isFood gets 1.20.1's wheat check; one that has it, and the subclass of a mod animal that has it, keep the mod's. */
    @Test
    void animalsGetIsFoodOnlyWhereNoAncestorHasIt() {
        String isFood = "(Lnet/minecraft/world/item/ItemStack;)Z";
        ClassNode bare = cls("test/Bare", "net/minecraft/world/entity/TamableAnimal", 0);
        ClassNode fed = cls("test/Fed", "net/minecraft/world/entity/animal/Animal", 0);
        method(fed, "isFood", isFood, IRETURN);
        ClassNode child = cls("test/FedChild", "test/Fed", 0);
        migrate(bare, fed, child);
        assertEquals(GAPS, onlyCall(find(bare, "isFood", isFood)).owner);
        assertEquals(1, fed.methods.stream().filter(m -> m.name.equals("isFood")).count());
        assertNull(find(child, "isFood", isFood));
    }

    /** A hanging entity gets the empty 1.20.1 entity data and the box from its size; a single-item container only when it has getItem(int). */
    @Test
    void hangingEntitiesAndSingleItemContainers() {
        ClassNode hanging = cls("test/Mount", "net/minecraft/world/entity/decoration/HangingEntity", 0);
        migrate(hanging);
        assertNotNull(find(hanging, "defineSynchedData", "(Lnet/minecraft/network/syncher/SynchedEntityData$Builder;)V"));
        MethodInsnNode box = onlyCall(find(hanging, "calculateBoundingBox",
                "(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Lnet/minecraft/world/phys/AABB;"));
        assertEquals("(Ljava/lang/Object;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Lnet/minecraft/world/phys/AABB;", box.desc);

        String single = "net/minecraft/world/ticks/ContainerSingleItem";
        ClassNode with = cls("test/WithItem", "net/minecraft/world/level/block/entity/BlockEntity", 0, single);
        method(with, "getItem", "(I)Lnet/minecraft/world/item/ItemStack;", ARETURN);
        ClassNode without = cls("test/WithoutItem", "net/minecraft/world/level/block/entity/BlockEntity", 0, single);
        migrate(with, without);
        assertNotNull(find(with, "getTheItem", "()Lnet/minecraft/world/item/ItemStack;"));
        assertNull(find(without, "getTheItem", "()Lnet/minecraft/world/item/ItemStack;"), "the helper would call getItem(0) back into getTheItem");
    }

    /** Create's BlueprintEntity: a hanging entity with Forge and API interfaces (known or not) still gets the method 1.21.1 made abstract. */
    @Test
    void aHangingEntityWithInterfacesStillGetsTheEntityData() {
        String[] itfs = {"legacyconnector/v1_20_1/net/minecraftforge/entity/IEntityAdditionalSpawnData", "test/missing/Itf"};
        for (String itf : itfs) {
            ClassNode c = cls("test/Blueprint" + itf.length(), "net/minecraft/world/entity/decoration/HangingEntity", 0, itf);
            migrate(c);
            assertNotNull(find(c, "defineSynchedData", "(Lnet/minecraft/network/syncher/SynchedEntityData$Builder;)V"), itf);
        }
        ClassNode unknownParent = cls("test/UnknownParent", "test/missing/Base", 0);
        migrate(unknownParent);
        assertNull(find(unknownParent, "defineSynchedData", "(Lnet/minecraft/network/syncher/SynchedEntityData$Builder;)V"),
                "a class whose superclass chain is not known gets nothing");
    }

    /** A furnace-like block entity's 1.20.1 recipe methods answer the holder forms. */
    @Test
    void recipeCraftingHolderMethodsAreBridged() {
        ClassNode be = cls("test/Furnace", "net/minecraft/world/level/block/entity/BlockEntity", 0, "net/minecraft/world/inventory/RecipeCraftingHolder");
        method(be, "setRecipeUsed", "(Lnet/minecraft/world/item/crafting/Recipe;)V", RETURN);
        method(be, "getRecipeUsed", "()Lnet/minecraft/world/item/crafting/Recipe;", ARETURN);
        migrate(be);
        MethodNode set = find(be, "setRecipeUsed", "(Lnet/minecraft/world/item/crafting/RecipeHolder;)V");
        assertNotNull(set);
        MethodNode get = find(be, "getRecipeUsed", "()Lnet/minecraft/world/item/crafting/RecipeHolder;");
        assertNotNull(get);
        boolean wraps = false;
        for (AbstractInsnNode in : get.instructions) wraps |= in instanceof MethodInsnNode mi && mi.owner.equals(GAPS) && mi.name.equals("recipeHolder");
        assertTrue(wraps, "the old result is wrapped in a holder");
    }
}
