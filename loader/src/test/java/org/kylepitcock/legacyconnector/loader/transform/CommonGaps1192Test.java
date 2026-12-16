package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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

/**
 * Forward stage C rows for 1.19.2 classes whose methods 1.21.1 declares abstract (or calls) only in a later shape: the class gets the 1.21.1 method,
 * answered by its 1.19.2 override (mc-bridges.tsv) or, when 1.19.2 had no such method, by a helper (mc-defaults.tsv). Run through the real 1.19.2 chain.
 */
class CommonGaps1192Test implements Opcodes {
    private static final String HELPERS = "org/kylepitcock/legacyconnector/v1_19_2/migrate/AbstractGaps1192";

    private static ClassNode cls(String name, String superName, String... interfaces) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = superName;
        for (String i : interfaces) n.interfaces.add(i);
        return n;
    }

    /** A concrete method that returns a default value of its descriptor's type. */
    private static MethodNode method(String name, String desc) {
        MethodNode m = new MethodNode(ACC_PUBLIC, name, desc, null, null);
        org.objectweb.asm.Type ret = org.objectweb.asm.Type.getReturnType(desc);
        switch (ret.getSort()) {
            case org.objectweb.asm.Type.VOID -> m.instructions.add(new InsnNode(RETURN));
            case org.objectweb.asm.Type.OBJECT, org.objectweb.asm.Type.ARRAY -> {
                m.instructions.add(new InsnNode(ACONST_NULL));
                m.instructions.add(new InsnNode(ARETURN));
            }
            default -> {
                m.instructions.add(new InsnNode(ICONST_0));
                m.instructions.add(new InsnNode(IRETURN));
            }
        }
        m.maxStack = 1;
        m.maxLocals = org.objectweb.asm.Type.getArgumentsAndReturnSizes(desc) >> 2;
        return m;
    }

    private static ClassNode migrate(ClassNode n) {
        Mc1201Hierarchy h = new Mc1201Hierarchy().add(n);
        Mc1201Migration.apply(n, h, Mc1201Tables.forSource("1.19.2"));
        return n;
    }

    private static MethodNode find(ClassNode n, String name, String desc) {
        for (MethodNode m : n.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
        return null;
    }

    private static MethodInsnNode lastCall(MethodNode m) {
        MethodInsnNode out = null;
        for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode c) out = c;
        return out;
    }

    @Test
    void aBonemealTargetOfTheBlockGetterShapeGetsTheLevelReaderForm() {
        String old = "(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)Z";
        ClassNode n = cls("test/Crop", "net/minecraft/world/level/block/Block", "net/minecraft/world/level/block/BonemealableBlock");
        n.methods.add(method("isValidBonemealTarget", old));
        MethodNode bridge = find(migrate(n), "isValidBonemealTarget",
                "(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z");
        assertNotNull(bridge);
        assertEquals(old, lastCall(bridge).desc);
    }

    @Test
    void aTreeGrowerOfTheHolderShapeAnswersTheKey() {
        String grower = "org/kylepitcock/legacyconnector/v1_20_1/migrate/LegacyMegaTreeGrower";
        ClassNode n = cls("test/Rubber", grower);
        n.methods.add(method("getConfiguredFeature", "(Lnet/minecraft/util/RandomSource;Z)Lnet/minecraft/core/Holder;"));
        n.methods.add(method("getConfiguredMegaFeature", "(Lnet/minecraft/util/RandomSource;)Lnet/minecraft/core/Holder;"));
        migrate(n);
        MethodNode normal = find(n, "getConfiguredFeature", "(Lnet/minecraft/util/RandomSource;Z)Lnet/minecraft/resources/ResourceKey;");
        MethodNode mega = find(n, "getConfiguredMegaFeature", "(Lnet/minecraft/util/RandomSource;)Lnet/minecraft/resources/ResourceKey;");
        assertNotNull(normal);
        assertNotNull(mega);
        assertEquals(HELPERS, lastCall(normal).owner);
        assertEquals("featureKey", lastCall(mega).name);
    }

    @Test
    void aFluidsOldCanConvertToSourceAnswersTheLevelForm() {
        ClassNode n = cls("test/Concrete", "net/minecraft/world/level/material/FlowingFluid");
        n.methods.add(method("canConvertToSource", "()Z"));
        MethodNode bridge = find(migrate(n), "canConvertToSource", "(Lnet/minecraft/world/level/Level;)Z");
        assertNotNull(bridge);
        assertEquals("()Z", lastCall(bridge).desc);
    }

    @Test
    void aFakeLevelsSeededSoundsTakeHolders() {
        String player = "Lnet/minecraft/world/entity/player/Player;";
        String tail = "Lnet/minecraft/sounds/SoundSource;FFJ)V";
        ClassNode n = cls("test/FakeWorld", "net/minecraft/world/level/Level");
        n.methods.add(method("playSeededSound", "(" + player + "DDDLnet/minecraft/sounds/SoundEvent;" + tail));
        n.methods.add(method("playSeededSound", "(" + player + "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/sounds/SoundEvent;" + tail));
        migrate(n);
        assertNotNull(find(n, "playSeededSound", "(" + player + "DDDLnet/minecraft/core/Holder;" + tail));
        MethodNode entity = find(n, "playSeededSound", "(" + player + "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/Holder;" + tail);
        assertNotNull(entity);
        boolean converted = false;
        for (AbstractInsnNode i : entity.instructions) if (i instanceof MethodInsnNode c && c.owner.equals(HELPERS) && c.name.equals("sound")) converted = true;
        assertTrue(converted);
    }

    /** Fake levels and level readers get what 1.19.2 never asked of them: feature flags and registries. */
    @Test
    void aFakeLevelReaderGetsFeatureFlagsAndRegistries() {
        ClassNode n = cls("test/ChunkCache", "java/lang/Object", "net/minecraft/world/level/LevelReader");
        migrate(n);
        MethodNode flags = find(n, "enabledFeatures", "()Lnet/minecraft/world/flag/FeatureFlagSet;");
        assertNotNull(flags);
        assertEquals(HELPERS, lastCall(flags).owner);
        assertNotNull(find(n, "registryAccess", "()Lnet/minecraft/core/RegistryAccess;"));
    }

    @Test
    void aCraftingRecipeGetsACategory() {
        ClassNode n = cls("test/DyeRecipe", "java/lang/Object", "net/minecraft/world/item/crafting/CraftingRecipe");
        migrate(n);
        MethodNode m = find(n, "category", "()Lnet/minecraft/world/item/crafting/CraftingBookCategory;");
        assertNotNull(m);
        assertEquals("craftingCategory", lastCall(m).name);
    }

    @Test
    void anEntityGetterTakesTheStoppableConsumer() {
        String test = "Lnet/minecraft/world/level/entity/EntityTypeTest;";
        ClassNode n = cls("test/EmptyGetter", "java/lang/Object", "net/minecraft/world/level/entity/LevelEntityGetter");
        n.methods.add(method("get", "(" + test + "Ljava/util/function/Consumer;)V"));
        n.methods.add(method("get", "(" + test + "Lnet/minecraft/world/phys/AABB;Ljava/util/function/Consumer;)V"));
        migrate(n);
        assertNotNull(find(n, "get", "(" + test + "Lnet/minecraft/util/AbortableIterationConsumer;)V"));
        assertNotNull(find(n, "get", "(" + test + "Lnet/minecraft/world/phys/AABB;Lnet/minecraft/util/AbortableIterationConsumer;)V"));
    }

    /** A 1.19.2 caller with a plain consumer calls the 1.21.1 method through the converter. */
    @Test
    void aCallWithAPlainConsumerIsConverted() {
        String test = "Lnet/minecraft/world/level/entity/EntityTypeTest;";
        ClassNode n = cls("test/Caller", "java/lang/Object");
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "walk", "(Lnet/minecraft/world/level/entity/LevelEntityGetter;" + test + "Ljava/util/function/Consumer;)V", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new VarInsnNode(ALOAD, 2));
        m.instructions.add(new MethodInsnNode(INVOKEINTERFACE, "net/minecraft/world/level/entity/LevelEntityGetter", "get", "(" + test + "Ljava/util/function/Consumer;)V", true));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 3;
        m.maxLocals = 3;
        n.methods.add(m);
        migrate(n);
        MethodInsnNode call = lastCall(m);
        assertEquals("(" + test + "Lnet/minecraft/util/AbortableIterationConsumer;)V", call.desc);
    }

    @Test
    void aLightListenerOfTheOldEngineAnswersTheNewOne() {
        ClassNode n = cls("test/StaticLight", "java/lang/Object", "net/minecraft/world/level/lighting/LightEventListener");
        n.methods.add(method("runUpdates", "(IZZ)I"));
        n.methods.add(method("enableLightSources", "(Lnet/minecraft/world/level/ChunkPos;Z)V"));
        migrate(n);
        MethodNode run = find(n, "runLightUpdates", "()I");
        assertNotNull(run);
        assertEquals("(IZZ)I", lastCall(run).desc);
        assertNotNull(find(n, "setLightEnabled", "(Lnet/minecraft/world/level/ChunkPos;Z)V"));
        assertNotNull(find(n, "propagateLightSources", "(Lnet/minecraft/world/level/ChunkPos;)V"));
    }

    /** The game event listener's message is built from the 1.21.1 parameters and the listener itself ("this" inside a multi-parameter token). */
    @Test
    void aGameEventListenerOfTheMessageShapeGetsTheNewForm() {
        String msg = "Lorg/kylepitcock/legacyconnector/v1_19_2/migrate/GameEventMessage1192;";
        ClassNode n = cls("test/JukeboxListener", "java/lang/Object", "net/minecraft/world/level/gameevent/GameEventListener");
        n.methods.add(method("handleGameEvent", "(Lnet/minecraft/server/level/ServerLevel;" + msg + ")Z"));
        migrate(n);
        MethodNode bridge = find(n, "handleGameEvent", "(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/Holder;"
                + "Lnet/minecraft/world/level/gameevent/GameEvent$Context;Lnet/minecraft/world/phys/Vec3;)Z");
        assertNotNull(bridge);
        MethodInsnNode of = null;
        for (AbstractInsnNode i : bridge.instructions) if (i instanceof MethodInsnNode c && c.name.equals("of")) of = c;
        assertNotNull(of);
        assertEquals("(Ljava/lang/Object;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/Holder;"
                + "Lnet/minecraft/world/level/gameevent/GameEvent$Context;Lnet/minecraft/world/phys/Vec3;)" + msg, of.desc);
        n.accept(new ClassWriter(ClassWriter.COMPUTE_MAXS));
    }

    @Test
    void aHolderOfItsOwnAnswersCanSerializeIn() {
        ClassNode n = cls("test/DelegateHolder", "java/lang/Object", "net/minecraft/core/Holder");
        n.methods.add(method("isValidInRegistry", "(Lnet/minecraft/core/Registry;)Z"));
        migrate(n);
        assertNotNull(find(n, "canSerializeIn", "(Lnet/minecraft/core/HolderOwner;)Z"));
    }

    /** A recipe of its own (no vanilla recipe class above it) with 1.19.2's assemble(Container) and getResultItem(). */
    @Test
    void aRecipeOfItsOwnGetsTheProviderForms() {
        ClassNode n = cls("test/GeneratorRecipe", "java/lang/Object", "net/minecraft/world/item/crafting/Recipe");
        n.methods.add(method("assemble", "(Lnet/minecraft/world/Container;)Lnet/minecraft/world/item/ItemStack;"));
        n.methods.add(method("getResultItem", "()Lnet/minecraft/world/item/ItemStack;"));
        n.methods.add(method("matches", "(Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;)Z"));
        migrate(n);
        assertNotNull(find(n, "matches", "(Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;)Z"));
        assertNotNull(find(n, "getResultItem", "(Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;"));
        assertNotNull(find(n, "assemble", "(Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;"));
    }

    /** A class that already has the 1.21.1 method gets no default. */
    @Test
    void aClassWithTheMethodKeepsIt() {
        ClassNode n = cls("test/Flag", "java/lang/Object", "net/minecraft/world/item/TooltipFlag");
        n.methods.add(method("isCreative", "()Z"));
        n.methods.add(method("isAdvanced", "()Z"));
        migrate(n);
        assertEquals(2, n.methods.size());
        assertFalse(n.methods.stream().anyMatch(m -> (m.access & ACC_SYNTHETIC) != 0));
    }
}
