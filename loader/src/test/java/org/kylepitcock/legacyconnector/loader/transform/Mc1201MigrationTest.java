package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The Minecraft 1.20.1 to 1.21.1 migration on synthetic classes, with the real tables and the real 1.21.1 class tree. */
class Mc1201MigrationTest implements Opcodes {
    private static final String MIGRATE = "org/kylepitcock/legacyconnector/v1_20_1/migrate/";
    private static final String MEI = "net/minecraft/world/effect/MobEffectInstance";
    private static final String ME = "net/minecraft/world/effect/MobEffect";
    private static final String STACK = "net/minecraft/world/item/ItemStack";
    private static final String CT = "net/minecraft/nbt/CompoundTag";
    private static final String BE = "net/minecraft/world/level/block/entity/BlockEntity";
    private static final String PROVIDER = "net/minecraft/core/HolderLookup$Provider";

    private static ClassNode cls(String name, String sup) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = sup;
        return n;
    }

    private static MethodNode method(ClassNode n, int access, String name, String desc) {
        MethodNode m = new MethodNode(access, name, desc, null, null);
        n.methods.add(m);
        return m;
    }

    private static MethodInsnNode find(MethodNode m, String owner, String name) {
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof MethodInsnNode c && c.owner.equals(owner) && c.name.equals(name)) return c;
        }
        return null;
    }

    private static MethodNode findDeclared(ClassNode node, String name, String descriptor) {
        for (MethodNode method : node.methods) {
            if (name.equals(method.name) && descriptor.equals(method.desc)) return method;
        }
        return null;
    }

    private static Mc1201Hierarchy hierarchy(ClassNode... nodes) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        for (ClassNode n : nodes) h.add(n);
        return h;
    }

    /** KubeJS: GeneratedResourcePack implements ExportablePackResources, the mod's own interface over PackResources; 1.21.1's location() was abstract. */
    @Test
    void aPackClassThatImplementsPackResourcesThroughItsOwnInterfaceGetsALocation() {
        ClassNode exportable = new ClassNode();
        exportable.version = V17; exportable.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT; exportable.name = "m/ExportablePack";
        exportable.superName = "java/lang/Object"; exportable.interfaces = new java.util.ArrayList<>(List.of("net/minecraft/server/packs/PackResources"));
        ClassNode base = new ClassNode();
        base.version = V17; base.access = ACC_PUBLIC | ACC_ABSTRACT; base.name = "m/GeneratedPack"; base.superName = "java/lang/Object";
        base.interfaces = new java.util.ArrayList<>(List.of("m/ExportablePack"));
        ClassNode server = new ClassNode();
        server.version = V17; server.access = ACC_PUBLIC; server.name = "m/ServerPack"; server.superName = "m/GeneratedPack";
        server.interfaces = new java.util.ArrayList<>();
        apply(exportable, base, server);
        String desc = "()Lnet/minecraft/server/packs/PackLocationInfo;";
        assertNotNull(findDeclared(base, "location", desc), "the class that implements it gets location()");
        assertNull(findDeclared(exportable, "location", desc), "interfaces are left alone");
        assertNull(findDeclared(server, "location", desc), "its subclass inherits it");
    }

    private static Mc1201Migration.Counts apply(ClassNode... nodes) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        for (ClassNode n : nodes) h.add(n);
        Mc1201Migration.Counts total = new Mc1201Migration.Counts();
        for (ClassNode n : nodes) total.add(Mc1201Migration.apply(n, h));
        return total;
    }

    /**
     * A mod entity base class and a subclass both overriding {@code defineSynchedData()}: the parent's generated bridge is not a declaration of the mod, so
     * the child's bridge does not call it too (the child's own super call already reaches the parent; both gave "Duplicate id value for 9!").
     */
    @Test
    void aGeneratedBridgeOfAModParentIsNotCalledAgainByTheChildsBridge() {
        String parentName = "test/BaseAnimal";
        ClassNode parent = cls(parentName, "net/minecraft/world/entity/Entity");
        method(parent, ACC_PROTECTED, "defineSynchedData", "()V").instructions.add(new InsnNode(RETURN));
        ClassNode child = cls("test/Bison", parentName);
        method(child, ACC_PROTECTED, "defineSynchedData", "()V").instructions.add(new InsnNode(RETURN));

        apply(parent, child);

        String shaped = "(Lnet/minecraft/network/syncher/SynchedEntityData$Builder;)V";
        assertNotNull(findDeclared(parent, "defineSynchedData", shaped));
        MethodNode bridge = findDeclared(child, "defineSynchedData", shaped);
        assertNotNull(bridge);
        assertNull(specialCall(bridge, parentName), "the child's bridge must not call the parent's bridge");
    }

    /**
     * A mixin's bridge runs the mixin's own old method, not a subclass's override. A mixin adding the four-float {@code renderToBuffer} to a game model
     * gets the bridge; a mod model extending that game model has its {@code super} call rewritten to the 1.21.1 form, which reaches the bridge. A virtual
     * call there went back into the subclass's override: StackOverflowError drawing armor.
     */
    @Test
    void aMixinsBridgeCallsTheMixinsOwnOldMethodNotASubclassOverride() {
        String old = "(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V";
        ClassNode node = cls("test/mixin/AnimatedModelMixin", "net/minecraft/client/model/Model");
        node.invisibleAnnotations = new java.util.ArrayList<>(java.util.List.of(new org.objectweb.asm.tree.AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;")));
        method(node, ACC_PUBLIC, "renderToBuffer", old).instructions.add(new InsnNode(RETURN));

        apply(node);

        MethodNode bridge = findDeclared(node, "renderToBuffer", "(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V");
        assertNotNull(bridge);
        assertEquals(INVOKESPECIAL, find(bridge, node.name, "renderToBuffer").getOpcode());
    }

    /**
     * A mod recipe interface gives {@code getResultItem(RegistryAccess)} a default body; its classes only inherit it. The interface gets the 1.21.1-shaped
     * default calling the old one through {@code INVOKEINTERFACE} (callers of the 1.21.1 method hit AbstractMethodError before), and the class gets nothing.
     */
    @Test
    void aModInterfaceWithADefaultOldMethodGetsThe1211ShapedDefault() {
        String old = "(Lnet/minecraft/core/RegistryAccess;)L" + STACK + ";";
        String shaped = "(L" + PROVIDER + ";)L" + STACK + ";";
        ClassNode itf = cls("test/ICustomOutputRecipe", "java/lang/Object");
        itf.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        itf.interfaces.add("net/minecraft/world/item/crafting/Recipe");
        MethodNode def = method(itf, ACC_PUBLIC, "getResultItem", old);
        def.instructions.add(new InsnNode(ACONST_NULL));
        def.instructions.add(new InsnNode(ARETURN));
        ClassNode recipe = cls("test/MeltingRecipe", "java/lang/Object");
        recipe.interfaces.add(itf.name);

        apply(itf, recipe);

        MethodNode bridge = findDeclared(itf, "getResultItem", shaped);
        assertNotNull(bridge, "the interface gets the 1.21.1-shaped default");
        assertEquals(0, bridge.access & ACC_ABSTRACT);
        MethodInsnNode call = find(bridge, itf.name, "getResultItem");
        assertNotNull(call);
        assertEquals(INVOKEINTERFACE, call.getOpcode());
        assertTrue(call.itf);
        assertNull(findDeclared(recipe, "getResultItem", shaped), "the class inherits the default");
    }

    private static MethodInsnNode specialCall(MethodNode m, String owner) {
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof MethodInsnNode c && c.getOpcode() == INVOKESPECIAL && c.owner.equals(owner)) return c;
        }
        return null;
    }

    @Test
    void constructorReferenceOfAModSubclassKeepsItsOwnConstructor() {
        String location = "net/minecraft/resources/ResourceLocation";
        String string = "(Ljava/lang/String;)V";
        ClassNode id = cls("test/StatsId", location);
        ClassNode user = cls("test/User", "java/lang/Object");
        MethodNode make = method(user, ACC_STATIC, "make", "()Ljava/util/function/Function;");
        Handle bootstrap = new Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        Type sam = Type.getMethodType("(Ljava/lang/Object;)Ljava/lang/Object;");
        Handle own = new Handle(H_NEWINVOKESPECIAL, id.name, "<init>", string, false);
        InvokeDynamicInsnNode reference = new InvokeDynamicInsnNode("apply", make.desc, bootstrap, sam, own,
                Type.getMethodType("(Ljava/lang/String;)L" + id.name + ";"));
        make.instructions.add(reference);
        make.instructions.add(new InsnNode(ARETURN));

        apply(id, user);
        assertEquals(own, reference.bsmArgs[1]);
    }

    @Test
    void superCallOfAResourceLocationSubclassUsesTheNamespaceAndPathConstructor() {
        String location = "net/minecraft/resources/ResourceLocation";
        String string = "(Ljava/lang/String;)V";
        ClassNode id = cls("test/Id", location);
        MethodNode init = method(id, ACC_PUBLIC, "<init>", string);
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        init.instructions.add(new VarInsnNode(ALOAD, 1));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, location, "<init>", string, false));
        init.instructions.add(new InsnNode(RETURN));
        init.maxLocals = 2;

        apply(id);

        assertEquals("(Ljava/lang/String;Ljava/lang/String;)V", find(init, location, "<init>").desc);
        assertEquals(INVOKESTATIC, find(init, MIGRATE + "Round15CommonCompat", "namespaceOf").getOpcode());
        assertEquals(INVOKESTATIC, find(init, MIGRATE + "Round15CommonCompat", "pathOf").getOpcode());
    }

    /** A 1.20.1 trigger factory answered the condition; 1.21.1's answers a Criterion: the call takes the new descriptor, the helper hands back the condition. */
    @Test
    void triggerFactoryCallHandsBackTheConditionOfTheCriterion() {
        String instance = "net/minecraft/advancements/critereon/ConsumeItemTrigger$TriggerInstance";
        ClassNode node = cls("test/Advancements", "java/lang/Object");
        MethodNode make = method(node, ACC_PUBLIC | ACC_STATIC, "make", "()L" + instance + ";");
        make.instructions.add(new MethodInsnNode(INVOKESTATIC, instance, "usedItem", "()L" + instance + ";", false));
        make.instructions.add(new InsnNode(ARETURN));

        apply(node);

        var call = find(make, instance, "usedItem");
        assertEquals("()Lnet/minecraft/advancements/Criterion;", call.desc);
        var helper = find(make, MIGRATE + "Round6Compat", "conditionOf");
        assertEquals("(Lnet/minecraft/advancements/Criterion;)Ljava/lang/Object;", helper.desc);
        assertTrue(helper.getNext() instanceof org.objectweb.asm.tree.TypeInsnNode cast && cast.desc.equals(instance), "the answer is cast back to the condition");
    }

    @Test
    void inheritedLegacyResourceLocationDecomposeCallsTheCompatibilityHelper() {
        ClassNode id = cls("test/Id", "net/minecraft/resources/ResourceLocation");
        String descriptor = "(Ljava/lang/String;C)[Ljava/lang/String;";
        MethodNode split = method(id, ACC_PUBLIC | ACC_STATIC, "split", descriptor);
        split.instructions.add(new VarInsnNode(ALOAD, 0));
        split.instructions.add(new VarInsnNode(ILOAD, 1));
        split.instructions.add(new MethodInsnNode(INVOKESTATIC, id.name, "decompose", descriptor, false));
        split.instructions.add(new InsnNode(ARETURN));
        split.maxLocals = 2;

        apply(id);

        var helper = find(split, MIGRATE + "Round15CommonCompat", "decompose");
        assertEquals(INVOKESTATIC, helper.getOpcode());
        assertEquals(descriptor, helper.desc);
    }

    /** BdLib (Scala): a recipe's getIngredients() is a trait forwarder, a super call of Recipe's default; the guard row must not make it loop. */
    @Test
    void interfaceSuperCallOfRecipeGetIngredientsStaysASuperCall() {
        String recipe = "net/minecraft/world/item/crafting/Recipe";
        String desc = "()Lnet/minecraft/core/NonNullList;";
        ClassNode node = cls("test/ScalaRecipe", "java/lang/Object");
        node.interfaces = new java.util.ArrayList<>(List.of(recipe));
        MethodNode get = method(node, ACC_PUBLIC, "getIngredients", desc);
        get.instructions.add(new VarInsnNode(ALOAD, 0));
        get.instructions.add(new MethodInsnNode(INVOKESPECIAL, recipe, "getIngredients", desc, true));
        get.instructions.add(new InsnNode(ARETURN));
        ClassNode user = cls("test/RecipeScan", "java/lang/Object");
        MethodNode scan = method(user, ACC_PUBLIC | ACC_STATIC, "scan", "(L" + recipe + ";)" + desc.substring(2));
        scan.instructions.add(new VarInsnNode(ALOAD, 0));
        scan.instructions.add(new MethodInsnNode(INVOKEINTERFACE, recipe, "getIngredients", desc, true));
        scan.instructions.add(new InsnNode(ARETURN));

        apply(node, user);

        assertEquals(INVOKESPECIAL, find(get, recipe, "getIngredients").getOpcode(), "the super call is left alone");
        assertEquals(INVOKESTATIC, find(scan, MIGRATE + "RecipeCompat", "ingredients").getOpcode(), "a virtual call is still guarded");
    }

    @Test
    void superCallOfABridgedMethodIsMarkedSoItDoesNotLoopThroughTheBridge() {
        String block = "net/minecraft/world/level/block/Block";
        String state = "Lnet/minecraft/world/level/block/state/BlockState;";
        String old = "(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;" + state + ")L" + STACK + ";";
        ClassNode node = cls("test/CloneBlock", block);
        MethodNode clone = method(node, ACC_PUBLIC, "getCloneItemStack", old);
        clone.instructions.add(new VarInsnNode(ALOAD, 0));
        clone.instructions.add(new VarInsnNode(ALOAD, 1));
        clone.instructions.add(new VarInsnNode(ALOAD, 2));
        clone.instructions.add(new VarInsnNode(ALOAD, 3));
        clone.instructions.add(new MethodInsnNode(INVOKESPECIAL, block, "getCloneItemStack", old, false));
        clone.instructions.add(new InsnNode(ARETURN));

        apply(node);

        String marks = MIGRATE + "SuperCalls";
        assertEquals(INVOKESTATIC, find(clone, marks, "enter").getOpcode());
        assertEquals(INVOKESTATIC, find(clone, marks, "exit").getOpcode());
        MethodNode bridge = findDeclared(node, "getCloneItemStack",
                "(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;" + state + ")L" + STACK + ";");
        assertEquals(INVOKESTATIC, find(bridge, marks, "forward").getOpcode());
        assertEquals(INVOKESPECIAL, find(bridge, block, "getCloneItemStack").getOpcode());
    }

    @Test
    void adaptsLegacyHolderSetFactoryLambdaWithoutReplacingItsCallback() {
        String owner = "test/Registry";
        String target = "Lnet/neoforged/neoforge/registries/holdersets/HolderSetType;";
        String compat = MIGRATE + "HolderSetTypeCompat";
        String signature = "(Lnet/minecraft/resources/ResourceKey;Lcom/mojang/serialization/Codec;Z)Lcom/mojang/serialization/Codec;";
        Type sam = Type.getMethodType(signature);
        Handle implementation = new Handle(H_INVOKESTATIC, owner, "codec", signature, false);
        Handle bootstrap = new Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        ClassNode node = cls(owner, "java/lang/Object");
        MethodNode make = method(node, ACC_STATIC, "make", "()" + target);
        InvokeDynamicInsnNode factory = new InvokeDynamicInsnNode("makeCodec", make.desc, bootstrap, sam, implementation, sam);
        make.instructions.add(factory);
        make.instructions.add(new InsnNode(ARETURN));

        apply(node);
        assertEquals("()L" + compat + "$Factory;", factory.desc);
        assertEquals(implementation, factory.bsmArgs[1]);
        assertEquals("(L" + compat + "$Factory;)" + target, find(make, compat, "adapt").desc);
    }

    private static final String LMF_DESC = "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;";

    private Handle migratedImplHandle(Handle impl, String samDesc) {
        ClassNode node = cls("test/Refs", "java/lang/Object");
        MethodNode make = method(node, ACC_STATIC, "make", "()Ljava/util/function/Consumer;");
        Handle bootstrap = new Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory", LMF_DESC, false);
        InvokeDynamicInsnNode ref = new InvokeDynamicInsnNode("accept", make.desc, bootstrap, Type.getMethodType("(Ljava/lang/Object;)V"), impl, Type.getMethodType(samDesc));
        make.instructions.add(ref);
        make.instructions.add(new InsnNode(ARETURN));
        apply(node);
        return (Handle) ref.bsmArgs[1];
    }

    @Test
    void castToAnAbsentAccessorGoesWhenItsOnlyCallIsRedirectedToAHelper() {
        // ((MinecraftClientAccessor) Minecraft.getInstance()).getEntityRenderDispatcher() (Brutality's debug renderer mixin): Better Combat's accessor does not
        // exist in the pack (a mixin interface), the row sends the call to a helper taking Object, and the cast would still link the class (#537)
        String acc = "net/bettercombat/mixin/client/MinecraftClientAccessor";
        ClassNode node = cls("test/Dbg", "java/lang/Object");
        MethodNode m = method(node, ACC_STATIC, "dispatcher", "()Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;");
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "net/minecraft/client/Minecraft", "m_91087_", "()Lnet/minecraft/client/Minecraft;", false));
        m.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(CHECKCAST, acc));
        m.instructions.add(new MethodInsnNode(INVOKEINTERFACE, acc, "getEntityRenderDispatcher", "()Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;", true));
        m.instructions.add(new InsnNode(ARETURN));
        apply(node);
        for (var in : m.instructions) {
            if (in instanceof org.objectweb.asm.tree.TypeInsnNode t) assertFalse(t.desc.equals(acc), "cast to the absent accessor left in the method");
            if (in instanceof MethodInsnNode c) assertFalse(c.owner.equals(acc), "call on the absent accessor left in the method");
        }
        assertTrue(java.util.stream.StreamSupport.stream(m.instructions.spliterator(), false)
                .anyMatch(in -> in instanceof MethodInsnNode c && c.getOpcode() == INVOKESTATIC && c.name.equals("minecraftEntityRenderDispatcher")));
    }

    @Test
    void methodReferenceOnAnInterfaceThatIsAClassNowBecomesVirtual() {
        // forEach(CoreGeoBone::resetStateChanges): REF_invokeInterface in 1.20.1, where CoreGeoBone was an interface; GeckoLib 4.9 has the class GeoBone
        for (String owner : new String[] {"software/bernie/geckolib/core/animatable/model/CoreGeoBone", "software/bernie/geckolib/cache/object/GeoBone"}) {
            Handle out = migratedImplHandle(new Handle(H_INVOKEINTERFACE, owner, "resetStateChanges", "()V", true),
                    "(Lsoftware/bernie/geckolib/core/animatable/model/CoreGeoBone;)V");
            assertEquals(H_INVOKEVIRTUAL, out.getTag(), owner);
            assertFalse(out.isInterface(), owner);
        }
    }

    /**
     * A 1.20.1 sprite supplier only has {@code get()}; 1.21.1's sprite loader calls the erased {@code Function.apply(Object)}, which now runs it.
     */
    @Test
    void aSpriteSupplierAnswersTheErasedApplyOf1211() {
        String contents = "net/minecraft/client/renderer/texture/SpriteContents";
        ClassNode node = cls("test/FrameInstance", "java/lang/Object");
        node.interfaces.add("net/minecraft/client/renderer/texture/atlas/SpriteSource$SpriteSupplier");
        MethodNode get = method(node, ACC_PUBLIC, "get", "()L" + contents + ";");
        get.instructions.add(new InsnNode(ACONST_NULL));
        get.instructions.add(new InsnNode(ARETURN));

        apply(node);

        MethodNode erased = findDeclared(node, "apply", "(Ljava/lang/Object;)Ljava/lang/Object;");
        assertNotNull(erased, "the erased apply must exist");
        boolean callsGet = false;
        for (var insn : erased.instructions) {
            if (insn instanceof MethodInsnNode m && m.name.equals("get") && m.desc.equals("()L" + contents + ";")) callsGet = true;
        }
        assertTrue(callsGet, "apply runs the mod's get()");
    }

    /**
     * The 1.20.1 GeckoLib translated and hosted itself (no native build): its own CoreGeoBone is an interface of the mod set, so the default method's calls
     * and method references stay interface ones ("Found interface CoreGeoBone, but class was expected" failed the first resource reload).
     */
    @Test
    void theLibrarysOwnInterfaceKeepsItsInterfaceCallsWhenTheLibraryIsHostedItself() {
        String bone = "software/bernie/geckolib/core/animatable/model/CoreGeoBone";
        ClassNode itf = cls(bone, "java/lang/Object");
        itf.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        method(itf, ACC_PUBLIC | ACC_ABSTRACT, "setRotX", "(F)V").instructions = new org.objectweb.asm.tree.InsnList();
        MethodNode update = method(itf, ACC_PUBLIC, "updateRotation", "(F)V");
        update.instructions.add(new VarInsnNode(ALOAD, 0));
        update.instructions.add(new VarInsnNode(FLOAD, 1));
        MethodInsnNode call = new MethodInsnNode(INVOKEINTERFACE, bone, "setRotX", "(F)V", true);
        update.instructions.add(call);
        update.instructions.add(new InsnNode(RETURN));
        ClassNode user = cls("software/bernie/geckolib/Users", "java/lang/Object");
        MethodNode make = method(user, ACC_STATIC, "make", "()Ljava/util/function/Consumer;");
        Handle bootstrap = new Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory", LMF_DESC, false);
        InvokeDynamicInsnNode ref = new InvokeDynamicInsnNode("accept", make.desc, bootstrap, Type.getMethodType("(Ljava/lang/Object;)V"),
                new Handle(H_INVOKEINTERFACE, bone, "resetStateChanges", "()V", true), Type.getMethodType("(L" + bone + ";)V"));
        make.instructions.add(ref);
        make.instructions.add(new InsnNode(ARETURN));

        apply(itf, user);

        assertEquals(INVOKEINTERFACE, call.getOpcode());
        assertTrue(call.itf);
        Handle out = (Handle) ref.bsmArgs[1];
        assertEquals(H_INVOKEINTERFACE, out.getTag());
        assertTrue(out.isInterface());
    }

    @Test
    void methodReferenceOnAClassThatIsStillAnInterfaceStaysAnInterfaceHandle() {
        Handle out = migratedImplHandle(new Handle(H_INVOKEINTERFACE, "java/util/List", "clear", "()V", true), "(Ljava/util/List;)V");
        assertEquals(H_INVOKEINTERFACE, out.getTag());
        assertTrue(out.isInterface());
    }

    @Test
    void staticMethodReferenceOnAClassThatIsAnInterfaceNowGetsAnInterfaceHandle() {
        Handle out = migratedImplHandle(new Handle(H_INVOKESTATIC, "com/mojang/serialization/DataResult", "success", "(Ljava/lang/Object;)Lcom/mojang/serialization/DataResult;", false),
                "(Ljava/lang/Object;)Lcom/mojang/serialization/DataResult;");
        assertEquals(H_INVOKESTATIC, out.getTag());
        assertTrue(out.isInterface());
    }

    @Test
    void migratesFinalPoseEyeHeightThroughTheDimensionsOverride() {
        String base = "net/minecraft/world/entity/ambient/AmbientCreature";
        String dimensions = "net/minecraft/world/entity/EntityDimensions";
        String pose = "(Lnet/minecraft/world/entity/Pose;)";
        String size = pose + "L" + dimensions + ";";
        ClassNode parent = cls("test/LegacyCreature", base);
        ClassNode child = cls("test/ChildCreature", parent.name);
        for (ClassNode node : List.of(parent, child)) {
            MethodNode old = method(node, ACC_PUBLIC, "getEyeHeight", pose + "F");
            old.instructions.add(new VarInsnNode(ALOAD, 0));
            old.instructions.add(new VarInsnNode(ALOAD, 1));
            old.instructions.add(new MethodInsnNode(INVOKESPECIAL, node.superName, old.name, old.desc, false));
            old.instructions.add(new InsnNode(FRETURN));
        }
        MethodNode oldSize = method(child, ACC_PUBLIC, "getDimensions", size);
        oldSize.instructions.add(new VarInsnNode(ALOAD, 0));
        oldSize.instructions.add(new VarInsnNode(ALOAD, 1));
        oldSize.instructions.add(new MethodInsnNode(INVOKESPECIAL, parent.name, oldSize.name, size, false));
        oldSize.instructions.add(new InsnNode(ARETURN));

        apply(child, parent);
        for (ClassNode node : List.of(parent, child)) {
            assertNull(findDeclared(node, "getEyeHeight", pose + "F"));
            MethodNode modern = findDeclared(node, "getDefaultDimensions", size);
            assertNotNull(modern);
            assertNotNull(find(modern, node.name, "mcc$legacyPoseEyeHeight"));
            assertNotNull(find(modern, dimensions, "withEyeHeight"));
        }
        assertEquals("getDefaultDimensions", oldSize.name);
        assertNotNull(find(findDeclared(parent, "mcc$legacyPoseEyeHeight", pose + "F"), dimensions, "eyeHeight"));
        assertNotNull(find(findDeclared(child, "mcc$legacyPoseEyeHeight", pose + "F"), parent.name, "mcc$legacyPoseEyeHeight"));
    }

    @Test
    void restoresEntityDataReadsInLegacyHelpersWithoutRewritingHiddenFields() {
        String entity = "net/minecraft/world/entity/Entity";
        String data = "Lnet/minecraft/network/syncher/SynchedEntityData;";
        ClassNode legacy = cls("test/LegacyEntity", "net/minecraft/world/entity/animal/Pig");
        ClassNode hiding = cls("test/HidingEntity", legacy.name);
        hiding.fields.add(new org.objectweb.asm.tree.FieldNode(ACC_PRIVATE, "entityData", data, null, null));
        for (ClassNode node : List.of(legacy, hiding)) {
            MethodNode read = method(node, ACC_PUBLIC, "readData", "()" + data);
            read.instructions.add(new VarInsnNode(ALOAD, 0));
            read.instructions.add(new FieldInsnNode(GETFIELD, node.name, "entityData", data));
            read.instructions.add(new InsnNode(ARETURN));
        }
        MethodNode getter = method(legacy, ACC_PUBLIC, "readViaGetter", "()" + data);
        getter.instructions.add(new VarInsnNode(ALOAD, 0));
        getter.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, entity, "getEntityData", "()" + data, false));
        getter.instructions.add(new InsnNode(ARETURN));

        apply(legacy, hiding);
        assertNotNull(find(legacy.methods.getFirst(), MIGRATE + "MigrateContext", "entityData"));
        assertNull(find(hiding.methods.getFirst(), MIGRATE + "MigrateContext", "entityData"));
        assertNotNull(find(getter, MIGRATE + "MigrateContext", "getEntityData"));
    }

    /** Kotlin for Forge 4's {@code registerObject} delegate (gone in KFF 5): both calls reach the layer's helper with Kotlin types erased to Object. */
    @Test
    void kotlinForForgeRegisterObjectAndItsDelegateUseTheLayerHelper() {
        String holder = MIGRATE + "KotlinForForgeCompat$ObjectHolderDelegate";
        String dr = "net/neoforged/neoforge/registries/DeferredRegister";
        ClassNode c = cls("test/KotlinMod", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "make", "(L" + dr + ";Lkotlin/jvm/functions/Function0;Lkotlin/reflect/KProperty;)Ljava/lang/Object;");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new org.objectweb.asm.tree.LdcInsnNode("thing"));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "thedarkcolour/kotlinforforge/forge/KDeferredRegisterKt", "registerObject",
                "(L" + dr + ";Ljava/lang/String;Lkotlin/jvm/functions/Function0;)L" + holder + ";", false));
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new VarInsnNode(ALOAD, 2));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, holder, "getValue", "(Ljava/lang/Object;Lkotlin/reflect/KProperty;)Ljava/lang/Object;", false));
        m.instructions.add(new InsnNode(ARETURN));
        apply(c);
        MethodInsnNode register = find(m, MIGRATE + "KotlinForForgeCompat", "registerObject");
        assertNotNull(register, "registerObject goes to the helper");
        assertEquals(INVOKESTATIC, register.getOpcode());
        assertEquals("(L" + dr + ";Ljava/lang/String;Ljava/lang/Object;)L" + holder + ";", register.desc);
        MethodInsnNode value = find(m, MIGRATE + "KotlinForForgeCompat", "getValue");
        assertNotNull(value, "the delegate's getValue goes to the helper");
        assertEquals(INVOKESTATIC, value.getOpcode());
        assertEquals("(L" + holder + ";Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", value.desc);
    }

    @Test
    void constructorBecomesFactoryCall() {
        ClassNode c = cls("test/Mod", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "make", "(L" + ME + ";)L" + MEI + ";");
        m.instructions.add(new TypeInsnNode(NEW, MEI));
        m.instructions.add(new InsnNode(DUP));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new org.objectweb.asm.tree.IntInsnNode(BIPUSH, 20));
        m.instructions.add(new InsnNode(ICONST_1));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, MEI, "<init>", "(L" + ME + ";II)V", false));
        m.instructions.add(new InsnNode(ARETURN));
        Mc1201Migration.Counts counts = apply(c);
        assertEquals(1, counts.constructors);
        MethodInsnNode call = find(m, MIGRATE + "HolderCompat", "newEffect");
        assertNotNull(call);
        assertEquals(INVOKESTATIC, call.getOpcode());
        assertEquals("(L" + ME + ";II)L" + MEI + ";", call.desc);
        for (AbstractInsnNode in : m.instructions) assertFalse(in instanceof TypeInsnNode, "NEW and DUP are gone");
    }

    /** LibX: {@code getClass().getAnnotation(Mod.class)} on a translated mod class goes to the helper that also asks the generated entry class. */
    @Test
    void annotationLookupsGoThroughTheModEntryHelper() {
        ClassNode c = cls("test/ModX", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC, "mod", "()Ljava/lang/annotation/Annotation;");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "java/lang/Object", "getClass", "()Ljava/lang/Class;", false));
        m.instructions.add(new org.objectweb.asm.tree.LdcInsnNode(org.objectweb.asm.Type.getObjectType("net/neoforged/fml/common/Mod")));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "java/lang/Class", "getAnnotation", "(Ljava/lang/Class;)Ljava/lang/annotation/Annotation;", false));
        m.instructions.add(new InsnNode(ARETURN));
        apply(c);
        MethodInsnNode call = find(m, MIGRATE + "ModAnnotationCompat", "getAnnotation");
        assertNotNull(call);
        assertEquals(INVOKESTATIC, call.getOpcode());
        assertEquals("(Ljava/lang/Class;Ljava/lang/Class;)Ljava/lang/annotation/Annotation;", call.desc);
    }

    /**
     * {@code new FallingBlock(props)}: abstract in 1.21.1 (InstantiationError, Ad Astra's moon sand became a stand-in); built through the layer's concrete
     * falling block. A mod subclass's super call keeps FallingBlock's own constructor.
     */
    @Test
    void plainFallingBlockIsBuiltByTheLayersConcreteOne() {
        String falling = "net/minecraft/world/level/block/FallingBlock";
        String props = "net/minecraft/world/level/block/state/BlockBehaviour$Properties";
        ClassNode c = cls("test/Sand", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "make", "(L" + props + ";)L" + falling + ";");
        m.instructions.add(new TypeInsnNode(NEW, falling));
        m.instructions.add(new InsnNode(DUP));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, falling, "<init>", "(L" + props + ";)V", false));
        m.instructions.add(new InsnNode(ARETURN));
        ClassNode sub = cls("test/ModSand", falling);
        MethodNode init = method(sub, ACC_PUBLIC, "<init>", "(L" + props + ";)V");
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        init.instructions.add(new VarInsnNode(ALOAD, 1));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, falling, "<init>", "(L" + props + ";)V", false));
        init.instructions.add(new InsnNode(RETURN));

        assertEquals(1, apply(c).constructors);
        apply(sub);

        MethodInsnNode factory = find(m, MIGRATE + "PlainBlocks1201", "falling");
        assertNotNull(factory);
        assertEquals("(L" + props + ";)L" + falling + ";", factory.desc);
        assertNotNull(find(init, falling, "<init>"), "the subclass's super call stays");
    }

    /**
     * A 1.20.1 game test function subclass (Create's) calls the old ten-argument super constructor: it becomes the 1.21.1 record constructor with the two
     * new flags off and the counts swapped into the record's order (1.20.1: requiredSuccesses, maxAttempts; 1.21.1: maxAttempts, requiredSuccesses).
     */
    @Test
    void testFunctionSubclassCallsTheRecordConstructor() {
        String tf = "net/minecraft/gametest/framework/TestFunction";
        String oldDesc = "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Lnet/minecraft/world/level/block/Rotation;IJZIILjava/util/function/Consumer;)V";
        ClassNode sub = cls("test/ModTestFunction", tf);
        MethodNode init = method(sub, ACC_PUBLIC, "<init>", oldDesc);
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        int slot = 1;
        for (org.objectweb.asm.Type t : org.objectweb.asm.Type.getArgumentTypes(oldDesc)) {
            init.instructions.add(new VarInsnNode(t.getOpcode(ILOAD), slot));
            slot += t.getSize();
        }
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, tf, "<init>", oldDesc, false));
        init.instructions.add(new InsnNode(RETURN));
        init.maxLocals = slot;

        apply(sub);

        MethodInsnNode call = find(init, tf, "<init>");
        assertNotNull(call);
        assertEquals("(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Lnet/minecraft/world/level/block/Rotation;IJZZIIZLjava/util/function/Consumer;)V", call.desc);
        // the twelve new arguments, pushed right before the call from the spilled old ones (spill slots ascend with the old argument index)
        java.util.List<AbstractInsnNode> args = new java.util.ArrayList<>();
        for (AbstractInsnNode in = call.getPrevious(); args.size() < 12; in = in.getPrevious()) args.add(0, in);
        assertEquals(ICONST_0, args.get(7).getOpcode(), "manualOnly off");
        assertEquals(ICONST_0, args.get(10).getOpcode(), "skyAccess off");
        int maxAttempts = ((VarInsnNode) args.get(8)).var, requiredSuccesses = ((VarInsnNode) args.get(9)).var, required = ((VarInsnNode) args.get(6)).var;
        assertTrue(required < requiredSuccesses && requiredSuccesses < maxAttempts, "old order required, requiredSuccesses, maxAttempts; new order maxAttempts first");
    }

    /** A test function subclass overriding the 1.20.1 getter answers the record accessor too; a getter call on a test function is the accessor. */
    @Test
    void testFunctionGetterOverrideAnswersTheRecordAccessor() {
        String tf = "net/minecraft/gametest/framework/TestFunction";
        ClassNode sub = cls("test/NamedTestFunction", tf);
        MethodNode name = method(sub, ACC_PUBLIC, "getTestName", "()Ljava/lang/String;");
        name.instructions.add(new org.objectweb.asm.tree.LdcInsnNode("mod.full_name"));
        name.instructions.add(new InsnNode(ARETURN));
        MethodNode structure = method(sub, ACC_PUBLIC, "describe", "()Ljava/lang/String;");
        structure.instructions.add(new VarInsnNode(ALOAD, 0));
        structure.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, tf, "getStructureName", "()Ljava/lang/String;", false));
        structure.instructions.add(new InsnNode(ARETURN));

        apply(sub);

        MethodNode bridge = findDeclared(sub, "testName", "()Ljava/lang/String;");
        assertNotNull(bridge, "the accessor calls the mod's getter");
        assertNotNull(find(bridge, "test/NamedTestFunction", "getTestName"));
        assertNotNull(findDeclared(sub, "getTestName", "()Ljava/lang/String;"), "the mod's own getter stays for its own callers");
        assertNotNull(find(structure, tf, "structureName"));
    }

    @Test
    void mobBucketConstructorBecomesLegacyFactoryCall() {
        String mobBucket = "net/minecraft/world/item/MobBucketItem";
        String supplier = "java/util/function/Supplier";
        String properties = "net/minecraft/world/item/Item$Properties";
        String oldDesc = "(L" + supplier + ";L" + supplier + ";L" + supplier + ";L" + properties + ";)V";
        String factoryDesc = "(L" + supplier + ";L" + supplier + ";L" + supplier + ";L" + properties + ";)L" + mobBucket + ";";

        ClassNode c = cls("test/Mod", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "make", factoryDesc);
        m.instructions.add(new TypeInsnNode(NEW, mobBucket));
        m.instructions.add(new InsnNode(DUP));
        for (int i = 0; i < 4; i++) m.instructions.add(new VarInsnNode(ALOAD, i));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, mobBucket, "<init>", oldDesc, false));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxLocals = 4;
        m.maxStack = 6;

        assertEquals(1, apply(c).constructors);
        MethodInsnNode factory = find(m, MIGRATE + "LegacyMobBucketItem", "create");
        assertNotNull(factory);
        assertEquals(INVOKESTATIC, factory.getOpcode());
        assertEquals(factoryDesc, factory.desc);
        for (AbstractInsnNode in : m.instructions) {
            assertFalse(in instanceof TypeInsnNode, "the original NEW must be replaced by the factory");
            assertFalse(in.getOpcode() == DUP, "the constructor's DUP must be removed with NEW");
        }
    }

    @Test
    void mobBucketSubclassUsesLegacyStandInForItsSupplierSuperConstructor() {
        String mobBucket = "net/minecraft/world/item/MobBucketItem";
        String standIn = MIGRATE + "LegacyMobBucketItem";
        String supplier = "java/util/function/Supplier";
        String properties = "net/minecraft/world/item/Item$Properties";
        String desc = "(L" + supplier + ";L" + supplier + ";L" + supplier + ";L" + properties + ";)V";

        ClassNode c = cls("test/FishBucket", mobBucket);
        MethodNode init = method(c, ACC_PUBLIC, "<init>", desc);
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        for (int i = 1; i <= 4; i++) init.instructions.add(new VarInsnNode(ALOAD, i));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, mobBucket, "<init>", desc, false));
        init.instructions.add(new InsnNode(RETURN));
        init.maxLocals = 5;
        init.maxStack = 5;

        assertEquals(0, apply(c).constructors, "the supplier super call stays a constructor call on the stand-in");
        assertEquals(standIn, c.superName);
        MethodInsnNode superCall = find(init, standIn, "<init>");
        assertNotNull(superCall);
        assertEquals(INVOKESPECIAL, superCall.getOpcode());
        assertEquals(desc, superCall.desc);
    }

    @Test
    void biomeSourceSubclassWithTheStreamConstructorExtendsTheStandIn() {
        String source = "net/minecraft/world/level/biome/BiomeSource";
        String standIn = MIGRATE + "LegacyBiomeSource";
        String desc = "(Ljava/util/stream/Stream;)V";

        ClassNode c = cls("test/SkyBiomes", source);
        MethodNode init = method(c, ACC_PUBLIC, "<init>", desc);
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        init.instructions.add(new VarInsnNode(ALOAD, 1));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, source, "<init>", desc, false));
        init.instructions.add(new InsnNode(RETURN));
        init.maxLocals = 2;
        init.maxStack = 2;

        apply(c);
        assertEquals(standIn, c.superName);
        MethodInsnNode superCall = find(init, standIn, "<init>");
        assertNotNull(superCall);
        assertEquals(desc, superCall.desc);

        // a 1.20.1 biome source (no-argument constructor, its own collectPossibleBiomes) keeps the real superclass
        ClassNode modern = cls("test/ModernBiomes", source);
        MethodNode plain = method(modern, ACC_PUBLIC, "<init>", "()V");
        plain.instructions.add(new VarInsnNode(ALOAD, 0));
        plain.instructions.add(new MethodInsnNode(INVOKESPECIAL, source, "<init>", "()V", false));
        plain.instructions.add(new InsnNode(RETURN));
        plain.maxLocals = 1;
        plain.maxStack = 1;
        apply(modern);
        assertEquals(source, modern.superName);
    }

    @Test
    void legacyAabbBlockPosConstructorBecomesCompatFactoryCall() {
        String pos = "net/minecraft/core/BlockPos";
        String aabb = "net/minecraft/world/phys/AABB";
        String constructor = "(L" + pos + ";L" + pos + ";)V";
        ClassNode c = cls("test/AabbCalls", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "bounds",
                "(L" + pos + ";L" + pos + ";)L" + aabb + ";");
        m.instructions.add(new TypeInsnNode(NEW, aabb));
        m.instructions.add(new InsnNode(DUP));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, aabb, "<init>", constructor, false));
        m.instructions.add(new InsnNode(ARETURN));

        assertEquals(1, apply(c).constructors);

        MethodInsnNode factory = find(m, MIGRATE + "MiscCompat", "newAabb");
        assertNotNull(factory);
        assertEquals(INVOKESTATIC, factory.getOpcode());
        assertEquals("(L" + pos + ";L" + pos + ";)L" + aabb + ";", factory.desc);
        assertNull(find(m, aabb, "<init>"), "the removed target constructor must not remain");
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof TypeInsnNode type && type.getOpcode() == NEW) {
                assertFalse(type.desc.equals(aabb), "the AABB allocation is replaced by the factory call");
            }
        }
        verify(c);
    }

    @Test
    void holderFieldIsUnwrapped() {
        ClassNode c = cls("test/Mod", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "poison", "()L" + ME + ";");
        m.instructions.add(new FieldInsnNode(GETSTATIC, "net/minecraft/world/effect/MobEffects", "POISON", "L" + ME + ";"));
        m.instructions.add(new InsnNode(ARETURN));
        assertEquals(1, apply(c).fields);
        FieldInsnNode f = (FieldInsnNode) m.instructions.getFirst();
        assertEquals("Lnet/minecraft/core/Holder;", f.desc);
        assertEquals("value", ((MethodInsnNode) f.getNext()).name);
        assertEquals(CHECKCAST, f.getNext().getNext().getOpcode());
    }

    @Test
    void removedCacheableFunctionNoneIsProducedByAHelperNotNull() {
        // Botania's PureDaisyRecipe.Serializer reads CommandFunction.CacheableFunction.NONE (moved class, field removed)
        ClassNode c = cls("test/Mod", "java/lang/Object");
        String cf = "Lnet/minecraft/commands/CacheableFunction;";
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "none", "()" + cf);
        m.instructions.add(new FieldInsnNode(GETSTATIC, "net/minecraft/commands/CacheableFunction", "NONE", cf));
        m.instructions.add(new InsnNode(ARETURN));
        assertEquals(1, apply(c).fields);
        MethodInsnNode call = (MethodInsnNode) m.instructions.getFirst();
        assertEquals(INVOKESTATIC, call.getOpcode());
        assertEquals("noCacheableFunction", call.name);
        assertEquals("()" + cf, call.desc);
    }

    @Test
    void removedConventionTagFieldBecomesNameLookup() {
        ClassNode c = cls("test/Mod", "java/lang/Object");
        String tag = "Lnet/minecraft/tags/TagKey;";
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "pane", "()" + tag);
        m.instructions.add(new FieldInsnNode(GETSTATIC, "net/neoforged/neoforge/common/Tags$Items", "GLASS_PANES_RED", tag));
        m.instructions.add(new InsnNode(ARETURN));
        assertEquals(1, apply(c).fields);
        assertEquals("GLASS_PANES_RED", ((org.objectweb.asm.tree.LdcInsnNode) m.instructions.getFirst()).cst);
        MethodInsnNode call = (MethodInsnNode) m.instructions.getFirst().getNext();
        assertEquals(MIGRATE + "TagStandIns1201", call.owner);
        assertEquals("itemTag", call.name);
        assertEquals("(Ljava/lang/String;)" + tag, call.desc);
    }

    @Test
    void animalFoodFieldIsReadFromTheTagAndWrittenThroughTheHelper() {
        String ing = "Lnet/minecraft/world/item/crafting/Ingredient;";
        ClassNode c = cls("test/Mod", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "add", "()V");
        m.instructions.add(new FieldInsnNode(GETSTATIC, "net/minecraft/world/entity/animal/Chicken", "FOOD_ITEMS", ing));
        m.instructions.add(new FieldInsnNode(PUTSTATIC, "net/minecraft/world/entity/animal/Chicken", "FOOD_ITEMS", ing));
        m.instructions.add(new InsnNode(RETURN));
        assertEquals(2, apply(c).fields);
        MethodInsnNode read = (MethodInsnNode) m.instructions.getFirst();
        assertEquals(MIGRATE + "AnimalFood1201", read.owner);
        assertEquals("chicken", read.name);
        MethodInsnNode write = (MethodInsnNode) read.getNext();
        assertEquals("setChicken", write.name);
        assertEquals("(" + ing + ")V", write.desc);
    }

    @Test
    void onArmorTickOverrideGetsAGuardedInventoryTickBridge() {
        String armorTick = "(L" + STACK + ";Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;)V";
        ClassNode c = cls("test/Boots", "net/minecraft/world/item/ArmorItem");
        MethodNode old = method(c, ACC_PUBLIC, "onArmorTick", armorTick);
        old.instructions.add(new InsnNode(RETURN));
        assertEquals(1, apply(c).bridges);
        MethodNode bridge = findDeclared(c, "inventoryTick", "(L" + STACK + ";Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;IZ)V");
        assertNotNull(bridge);
        assertNotNull(find(bridge, MIGRATE + "Round9Compat", "wornBy"));
        assertNotNull(find(bridge, "test/Boots", "onArmorTick"));
        boolean guarded = false;
        for (AbstractInsnNode in : bridge.instructions) guarded |= in.getOpcode() == IFNULL;
        assertTrue(guarded);
    }

    @Test
    void dropCustomDeathLootSuperCallGetsTheServerLevel() {
        String oldDesc = "(Lnet/minecraft/world/damagesource/DamageSource;IZ)V";
        ClassNode c = cls("test/Rat", "net/minecraft/world/entity/monster/Monster");
        MethodNode m = method(c, ACC_PROTECTED, "dropCustomDeathLoot", oldDesc);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new VarInsnNode(ILOAD, 2));
        m.instructions.add(new VarInsnNode(ILOAD, 3));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, "net/minecraft/world/entity/monster/Monster", "dropCustomDeathLoot", oldDesc, false));
        m.instructions.add(new InsnNode(RETURN));
        apply(c);
        MethodInsnNode call = find(m, "net/minecraft/world/entity/monster/Monster", "dropCustomDeathLoot");
        assertEquals("(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;Z)V", call.desc);
        assertNotNull(find(m, MIGRATE + "Round9Compat", "serverLevelOf"));
    }

    @Test
    void bufferSourceSuperConstructorTakesByteBuffers() {
        ClassNode c = cls("test/Ghost", "net/minecraft/client/renderer/MultiBufferSource$BufferSource");
        MethodNode m = method(c, ACC_PUBLIC, "<init>", "()V");
        String legacy = "L" + MIGRATE + "CompatBufferBuilder;";
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new org.objectweb.asm.tree.InsnNode(ACONST_NULL));
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, "net/minecraft/client/renderer/MultiBufferSource$BufferSource", "<init>", "(" + legacy + "Ljava/util/Map;)V", false));
        m.instructions.add(new InsnNode(RETURN));
        apply(c);
        MethodInsnNode ctor = find(m, "net/minecraft/client/renderer/MultiBufferSource$BufferSource", "<init>");
        assertEquals("(Lcom/mojang/blaze3d/vertex/ByteBufferBuilder;Ljava/util/SequencedMap;)V", ctor.desc);
    }

    @Test
    void droppedInstanceFieldBecomesHelperCalls() {
        String opts = "net/minecraft/client/Options";
        ClassNode c = cls("test/Mod", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "toggle", "(L" + opts + ";)V");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new FieldInsnNode(GETFIELD, opts, "renderDebug", "Z"));
        m.instructions.add(new InsnNode(ICONST_1));
        m.instructions.add(new InsnNode(IXOR));
        m.instructions.add(new FieldInsnNode(PUTFIELD, opts, "renderDebug", "Z"));
        m.instructions.add(new InsnNode(RETURN));
        assertEquals(2, apply(c).fields);
        MethodInsnNode get = find(m, MIGRATE + "ClientCompat", "getRenderDebug");
        MethodInsnNode set = find(m, MIGRATE + "ClientCompat", "setRenderDebug");
        assertNotNull(get);
        assertNotNull(set);
        assertEquals("(L" + opts + ";)Z", get.desc);
        assertEquals("(L" + opts + ";Z)V", set.desc);
    }

    @Test
    void cauldronMapFieldIsUnwrappedAndRecipeRemainderIsConverted() {
        ClassNode c = cls("test/Mod", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "water", "()Ljava/util/Map;");
        m.instructions.add(new FieldInsnNode(GETSTATIC, "net/minecraft/core/cauldron/CauldronInteraction", "WATER", "Ljava/util/Map;"));
        m.instructions.add(new InsnNode(ARETURN));
        assertEquals(1, apply(c).fields);
        FieldInsnNode f = (FieldInsnNode) m.instructions.getFirst();
        assertEquals("Lnet/minecraft/core/cauldron/CauldronInteraction$InteractionMap;", f.desc);
        assertNotNull(find(m, MIGRATE + "MiscCompat", "cauldronMap"));

        ClassNode r = cls("test/Rec", "java/lang/Object");
        MethodNode n = method(r, ACC_PUBLIC | ACC_STATIC, "rest", "(Lnet/minecraft/world/item/crafting/CraftingRecipe;Lnet/minecraft/world/Container;)Lnet/minecraft/core/NonNullList;");
        n.instructions.add(new VarInsnNode(ALOAD, 0));
        n.instructions.add(new VarInsnNode(ALOAD, 1));
        n.instructions.add(new MethodInsnNode(INVOKEINTERFACE, "net/minecraft/world/item/crafting/CraftingRecipe", "getRemainingItems",
                "(Lnet/minecraft/world/Container;)Lnet/minecraft/core/NonNullList;", true));
        n.instructions.add(new InsnNode(ARETURN));
        assertEquals(1, apply(r).calls);
        assertNotNull(find(n, MIGRATE + "RecipeCompat", "getRemainingItems"));
    }

    @Test
    void legacyEquipmentSlotEnumerationUsesTheSixSlotView() {
        String slot = "net/minecraft/world/entity/EquipmentSlot";
        String desc = "()[L" + slot + ";";
        ClassNode caller = cls("test/EquipmentWatcher", "java/lang/Object");
        MethodNode read = method(caller, ACC_PUBLIC | ACC_STATIC, "slots", desc);
        read.instructions.add(new MethodInsnNode(INVOKESTATIC, slot, "values", desc, false));
        read.instructions.add(new InsnNode(ARETURN));

        apply(caller);

        assertNull(find(read, slot, "values"));
        MethodInsnNode replacement = find(read, MIGRATE + "Round6Compat", "legacyEquipmentSlots");
        assertNotNull(replacement);
        assertEquals(desc, replacement.desc);
        assertEquals(INVOKESTATIC, replacement.getOpcode());
    }

    @Test
    void equipmentSlotSwitchTablesKeepTheRuntimeEnumSize() {
        String slot = "net/minecraft/world/entity/EquipmentSlot";
        String desc = "()[L" + slot + ";";
        ClassNode owner = cls("test/EquipmentSwitch", "java/lang/Object");
        MethodNode javac = method(owner, ACC_STATIC, "<clinit>", "()V");
        MethodNode ecj = method(owner, ACC_STATIC, "$SWITCH_TABLE$net$minecraft$world$entity$EquipmentSlot", "()[I");
        MethodNode cache = method(owner, ACC_STATIC, "legacyCache", "()[I");
        for (MethodNode init : List.of(javac, ecj, cache)) {
            init.instructions.add(new MethodInsnNode(INVOKESTATIC, slot, "values", desc, false));
            init.instructions.add(new InsnNode(ARRAYLENGTH));
            init.instructions.add(new org.objectweb.asm.tree.IntInsnNode(NEWARRAY, T_INT));
            if (init == javac) {
                init.instructions.add(new FieldInsnNode(PUTSTATIC, owner.name, "$SwitchMap$net$minecraft$world$entity$EquipmentSlot", "[I"));
                init.instructions.add(new InsnNode(RETURN));
            } else {
                init.instructions.add(new InsnNode(ARETURN));
            }
        }

        apply(owner);

        assertNotNull(find(javac, slot, "values"));
        assertNotNull(find(ecj, slot, "values"));
        assertNull(find(cache, slot, "values"));
        assertNotNull(find(cache, MIGRATE + "Round6Compat", "legacyEquipmentSlots"));
    }

    @Test
    void legacyClientAdvancementListenerReceivesHoldersFromModernCallbacks() {
        ClassNode listener = cls("test/AdvancementCache", "java/lang/Object");
        listener.interfaces.add("net/minecraft/client/multiplayer/ClientAdvancements$Listener");
        String holder = "Lnet/minecraft/advancements/AdvancementHolder;";
        String node = "Lnet/minecraft/advancements/AdvancementNode;";
        String progress = "Lnet/minecraft/advancements/AdvancementProgress;";
        var names = List.of("onAddAdvancementRoot", "onRemoveAdvancementRoot", "onAddAdvancementTask",
                "onRemoveAdvancementTask", "onUpdateAdvancementProgress");
        for (String name : names) {
            String tail = name.equals("onUpdateAdvancementProgress") ? progress : "";
            MethodNode old = method(listener, ACC_PUBLIC, name, "(" + holder + tail + ")V");
            old.instructions.add(new InsnNode(RETURN));
            old.maxLocals = tail.isEmpty() ? 2 : 3;
        }
        assertEquals(5, apply(listener).bridges);
        for (String name : names) {
            String tail = name.equals("onUpdateAdvancementProgress") ? progress : "";
            var bridge = findDeclared(listener, name, "(" + node + tail + ")V");
            assertNotNull(bridge, name);
            assertEquals("(" + node + ")" + holder, find(bridge, MIGRATE + "AdvancementCompat", "nodeHolder").desc);
            assertEquals("(" + holder + tail + ")V", find(bridge, listener.name, name).desc);
        }
        verify(listener);
    }

    /**
     * A mod's armor material interface (1.19.2) implements the vanilla methods as defaults that call its own abstract methods; the materials of other
     * jars implement only those. The 1.21.1-shaped method the layer calls must be a default of that interface too, or every such material throws
     * AbstractMethodError when the armor is built.
     */
    @Test
    void armorMaterialInterfaceDefaultsGetTheModernDefaults() {
        String material = "org/kylepitcock/legacyconnector/v1_20_1/migrate/LegacyArmorMaterial";
        String slot = "Lnet/minecraft/world/entity/EquipmentSlot;";
        ClassNode itf = cls("test/GenericArmorMaterial", "java/lang/Object");
        itf.access |= ACC_INTERFACE | ACC_ABSTRACT;
        itf.interfaces.add(material);
        method(itf, ACC_PUBLIC | ACC_ABSTRACT, "getDefenseForType", "(" + slot + ")I");
        MethodNode old = method(itf, ACC_PUBLIC, "getDefenseForSlot", "(" + slot + ")I");
        old.instructions.add(new InsnNode(ICONST_0));
        old.instructions.add(new InsnNode(IRETURN));
        old.maxStack = 1;
        old.maxLocals = 2;
        Mc1201Hierarchy h = hierarchy(itf);

        Mc1201Migration.Counts c = Mc1201Migration.apply(itf, h, Mc1201Tables.forSource("1.19.2"));

        assertTrue(c.bridges >= 1);
        MethodNode modern = findDeclared(itf, "getDefenseForType", "(Lnet/minecraft/world/item/ArmorItem$Type;)I");
        assertNotNull(modern, "the interface gets the 1.21.1-shaped default");
        assertEquals(0, modern.access & ACC_ABSTRACT);
        MethodInsnNode call = find(modern, itf.name, "getDefenseForSlot");
        assertEquals(INVOKEINTERFACE, call.getOpcode());
        verify(itf);
    }

    /**
     * ATM8 run 93: SmartBrainLib types brain tasks as 1.19.2's Behavior and hands a GateBehavior (a BehaviorControl since 1.19.4, no Behavior) to its own
     * method: VerifyError. In 1.19.2 code the value type becomes BehaviorControl; Behavior$Status and the class as a super class stay.
     */
    @Test
    void behaviorAsAValueTypeIsWidenedToBehaviorControl() {
        String beh = "net/minecraft/world/entity/ai/behavior/Behavior", ctl = "net/minecraft/world/entity/ai/behavior/BehaviorControl";
        String status = "()L" + beh + "$Status;";
        ClassNode c = cls("test/Brains", "java/lang/Object");
        MethodNode check = method(c, ACC_PUBLIC | ACC_STATIC, "check", "(L" + beh + ";)V");
        check.instructions.add(new InsnNode(RETURN));
        MethodNode run = method(c, ACC_PUBLIC | ACC_STATIC, "run", "(Ljava/lang/Object;)V");
        run.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        run.instructions.add(new TypeInsnNode(CHECKCAST, beh));
        run.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, beh, "getStatus", status, false));
        run.instructions.add(new InsnNode(POP));
        run.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        run.instructions.add(new TypeInsnNode(CHECKCAST, beh));
        run.instructions.add(new MethodInsnNode(INVOKESTATIC, "test/Brains", "check", "(L" + beh + ";)V", false));
        run.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        run.instructions.add(new TypeInsnNode(INSTANCEOF, beh));
        run.instructions.add(new InsnNode(POP));
        run.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        run.instructions.add(new TypeInsnNode(CHECKCAST, beh));
        run.instructions.add(new FieldInsnNode(GETFIELD, beh, "entryCondition", "Ljava/util/Map;"));
        run.instructions.add(new InsnNode(POP));
        run.instructions.add(new InsnNode(RETURN));
        ClassNode task = cls("test/Task", beh);
        Mc1201Hierarchy h = hierarchy(c, task);
        org.junit.jupiter.api.Assumptions.assumeTrue(McMembers1201.get(ctl) != null, "mc-members.index.gz not on the test classpath");

        assertTrue(WidenedTypes.apply(c, "1.19.2", h) > 0);
        WidenedTypes.apply(task, "1.19.2", h);

        assertEquals("(L" + ctl + ";)V", check.desc);
        List<String> seen = new java.util.ArrayList<>();
        for (var in : run.instructions) {
            if (in instanceof TypeInsnNode t) seen.add("cast " + t.desc);
            if (in instanceof MethodInsnNode m) seen.add(m.getOpcode() + " " + m.owner + "." + m.name + m.desc);
        }
        // instanceof keeps Behavior; a member only Behavior has gets its receiver cast back
        assertEquals(List.of("cast " + ctl, INVOKEINTERFACE + " " + ctl + ".getStatus" + status, "cast " + ctl,
                INVOKESTATIC + " test/Brains.check(L" + ctl + ";)V", "cast " + beh, "cast " + ctl, "cast " + beh), seen);
        assertEquals(beh, task.superName, "a mod task still extends Behavior");
    }

    /**
     * ATM8 run 91: CyclopsCore's item extends Forge's ItemFluidContainer (the layer's facade) and reads 1.19.2's {@code this.category}. The hierarchy walks
     * through the facade (shim index) to Item, so the read goes to the $get$category row instead of the plain field access.
     */
    @Test
    void fieldReadOfAModItemAboveAShimFacadeUsesTheMinecraftRow() {
        String facade = "legacyconnector/v1_20_1/net/minecraftforge/fluids/capability/ItemFluidContainer";
        String tab = "Lorg/kylepitcock/legacyconnector/v1_19_2/migrate/LegacyCreativeModeTab1192;";
        ClassNode item = cls("test/FluidItem", facade);
        MethodNode m = method(item, ACC_PUBLIC, "tab", "()" + tab);
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        m.instructions.add(new FieldInsnNode(GETFIELD, item.name, "category", tab));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = 1;
        m.maxLocals = 1;
        var shim = new org.kylepitcock.legacyconnector.loader.shim.ShimIndex(java.util.Map.of(facade,
                new org.kylepitcock.legacyconnector.loader.shim.ClassInfo(facade, "net/minecraft/world/item/Item", List.of(), ACC_PUBLIC)));
        Mc1201Hierarchy h = hierarchy(item).shim(shim);
        org.junit.jupiter.api.Assumptions.assumeTrue(h.minecraftAncestors("net/minecraft/world/item/Item").size() > 2, "mc-hierarchy.tsv.gz not on the test classpath");

        Mc1201Migration.apply(item, h, Mc1201Tables.forSource("1.19.2"));

        boolean field = false, helper = false;
        for (var in : m.instructions) {
            if (in instanceof FieldInsnNode f && f.name.equals("category")) field = true;
            if (in instanceof MethodInsnNode c && c.getOpcode() == INVOKESTATIC && c.name.equals("getItemCategory")) helper = true;
        }
        assertFalse(field, "no plain read of the field is left");
        assertTrue(helper, "the read goes to the row's helper");
    }

    /** LibX's AllLootEntry: compose(children[]) of 1.20.1 is bridged from 1.21.1's abstract compose(List). */
    @Test
    void aCompositeLootEntryComposesFromTheListOf1211() {
        String composable = "Lnet/minecraft/world/level/storage/loot/entries/ComposableEntryContainer;";
        ClassNode entry = cls("test/AllLootEntry", "net/minecraft/world/level/storage/loot/entries/CompositeEntryBase");
        MethodNode old = method(entry, ACC_PUBLIC, "compose", "([" + composable + ")" + composable);
        old.instructions.add(new InsnNode(ACONST_NULL));
        old.instructions.add(new InsnNode(ARETURN));
        old.maxStack = 1;
        old.maxLocals = 2;
        assertEquals(1, apply(entry).bridges);
        MethodNode bridge = findDeclared(entry, "compose", "(Ljava/util/List;)" + composable);
        assertNotNull(bridge);
        assertNotNull(find(bridge, MIGRATE + "Round4Compat", "composableArray"));
        assertEquals("([" + composable + ")" + composable, find(bridge, entry.name, "compose").desc);
        verify(entry);
    }

    @Test
    void recipeDefaultsSupplyModernMethodsToImplementationsInOtherJars() {
        String recipe = "net/minecraft/world/item/crafting/Recipe";
        String registry = "Lnet/minecraft/core/RegistryAccess;";
        String container = "Lnet/minecraft/world/Container;";
        String input = "Lnet/minecraft/world/item/crafting/RecipeInput;";
        String result = "L" + STACK + ";";
        ClassNode base = cls("test/CommonRecipe", "java/lang/Object");
        base.access |= ACC_INTERFACE | ACC_ABSTRACT;
        base.interfaces.add(recipe);
        ClassNode defaults = cls("test/CustomOutputRecipe", "java/lang/Object");
        defaults.access |= ACC_INTERFACE | ACC_ABSTRACT;
        defaults.interfaces.add(base.name);
        MethodNode oldResult = method(defaults, ACC_PUBLIC, "getResultItem", "(" + registry + ")" + result);
        MethodNode oldAssemble = method(base, ACC_PUBLIC, "assemble", "(" + container + registry + ")" + result);
        for (MethodNode legacy : List.of(oldResult, oldAssemble)) {
            legacy.instructions.add(new InsnNode(ACONST_NULL));
            legacy.instructions.add(new InsnNode(ARETURN));
            legacy.maxStack = 1;
        }
        oldResult.maxLocals = 2;
        oldAssemble.maxLocals = 3;
        method(base, ACC_PUBLIC | ACC_ABSTRACT, "getResultItem", oldResult.desc);

        assertEquals(2, apply(defaults, base).bridges);
        assertNull(findDeclared(base, "getResultItem", "(L" + PROVIDER + ";)" + result));
        MethodNode modernResult = findDeclared(defaults, "getResultItem", "(L" + PROVIDER + ";)" + result);
        MethodNode modernAssemble = findDeclared(base, "assemble", "(" + input + "L" + PROVIDER + ";)" + result);
        for (MethodNode modern : List.of(modernResult, modernAssemble)) {
            assertEquals(ACC_PUBLIC, modern.access & (ACC_PUBLIC | ACC_ABSTRACT | ACC_STATIC));
            assertNotNull(find(modern, MIGRATE + "BridgeHelpers", "registryAccess"));
        }
        MethodInsnNode resultDispatch = find(modernResult, defaults.name, oldResult.name);
        assertEquals(INVOKEINTERFACE, resultDispatch.getOpcode());
        assertTrue(resultDispatch.itf);
        assertEquals(oldResult.desc, resultDispatch.desc);
        assertEquals(INVOKEINTERFACE, find(modernAssemble, base.name, oldAssemble.name).getOpcode());
        assertNotNull(find(modernAssemble, MIGRATE + "BridgeHelpers", "container"));
        verify(base);
        verify(defaults);
    }

    @Test
    void itemStackNbtCallsGoToTheHelper() {
        ClassNode c = cls("test/Mod", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "tag", "(L" + STACK + ";)L" + CT + ";");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, STACK, "getOrCreateTag", "()L" + CT + ";", false));
        m.instructions.add(new InsnNode(ARETURN));
        assertEquals(1, apply(c).calls);
        MethodInsnNode call = find(m, MIGRATE + "ItemStackNbt", "getOrCreateTag");
        assertNotNull(call);
        assertEquals("(L" + STACK + ";)L" + CT + ";", call.desc);
    }

    @Test
    void callOnAModSubclassOfMinecraftIsFoundThroughTheHierarchy() {
        // a call through a subclass of the declaring class (Player.hasEffect is LivingEntity's)
        ClassNode c = cls("test/Mod", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "has", "(Lnet/minecraft/world/entity/player/Player;L" + ME + ";)Z");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "net/minecraft/world/entity/player/Player", "hasEffect", "(L" + ME + ";)Z", false));
        m.instructions.add(new InsnNode(IRETURN));
        assertEquals(1, apply(c).calls);
        MethodInsnNode call = find(m, MIGRATE + "HolderCompat", "hasEffect");
        assertNotNull(call);
        assertEquals("(Lnet/minecraft/world/entity/LivingEntity;L" + ME + ";)Z", call.desc);
    }

    @Test
    void legacyAbstractWidgetNarrationOverridesUseTheNewWidgetHook() {
        String selectionList = "net/minecraft/client/gui/components/AbstractSelectionList";
        ClassNode list = cls("test/LegacyList", selectionList);
        String descriptor = "(Lnet/minecraft/client/gui/narration/NarrationElementOutput;)V";
        MethodNode legacy = method(list, ACC_PUBLIC, "updateNarration", descriptor);
        legacy.instructions.add(new InsnNode(RETURN));
        legacy.maxStack = 0;
        legacy.maxLocals = 2;

        Mc1201Migration.Counts counts = apply(list);
        assertEquals(1, counts.widgetNarrationOverrides);
        assertNull(findDeclared(list, "updateNarration", descriptor));
        MethodNode modern = findDeclared(list, "updateWidgetNarration", descriptor);
        assertNotNull(modern);
        assertEquals(ACC_PUBLIC, modern.access & (ACC_PUBLIC | ACC_PROTECTED | ACC_PRIVATE));
        assertEquals(0, Mc1201Migration.apply(list, hierarchy(list)).widgetNarrationOverrides,
                "the widget narration migration must be idempotent");
    }

    @Test
    void unrelatedNonWidgetNarrationMethodsAreNotRenamed() {
        ClassNode other = cls("test/OtherNarratable", "java/lang/Object");
        String descriptor = "(Lnet/minecraft/client/gui/narration/NarrationElementOutput;)V";
        MethodNode legacy = method(other, ACC_PUBLIC, "updateNarration", descriptor);
        legacy.instructions.add(new InsnNode(RETURN));

        Mc1201Migration.Counts counts = apply(other);
        assertEquals(0, counts.widgetNarrationOverrides);
        assertNotNull(findDeclared(other, "updateNarration", descriptor));
        assertNull(findDeclared(other, "updateWidgetNarration", descriptor));
    }

    @Test
    void legacySelectionListSetLeftPosCallsUseTheWidgetXSetter() {
        String selectionList = "net/minecraft/client/gui/components/AbstractSelectionList";
        ClassNode list = cls("test/MySelectionList", selectionList);
        ClassNode caller = cls("test/Caller", "java/lang/Object");
        MethodNode move = method(caller, ACC_PUBLIC | ACC_STATIC, "move", "(Ltest/MySelectionList;I)V");
        move.instructions.add(new VarInsnNode(ALOAD, 0));
        move.instructions.add(new VarInsnNode(ILOAD, 1));
        move.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "test/MySelectionList",
                "setLeftPos", "(I)V", false));
        move.instructions.add(new InsnNode(RETURN));

        Mc1201Migration.Counts counts = apply(list, caller);
        assertEquals(1, counts.selectionListPositionCalls);
        assertNotNull(find(move, "test/MySelectionList", "setX"));
        assertNull(find(move, "test/MySelectionList", "setLeftPos"));
    }

    @Test
    void legacySelectionListPositionMigrationAlsoRecognizesObjectSelectionListSubclasses() {
        String selectionList = "net/minecraft/client/gui/components/AbstractSelectionList";
        String objectSelectionList = "net/minecraft/client/gui/components/ObjectSelectionList";
        ClassNode list = cls("test/NeoForgeList", objectSelectionList);
        ClassNode objectListBase = cls(objectSelectionList, selectionList);
        ClassNode caller = cls("test/Caller", "java/lang/Object");
        MethodNode move = method(caller, ACC_PUBLIC | ACC_STATIC, "move", "(Ltest/NeoForgeList;I)V");
        move.instructions.add(new VarInsnNode(ALOAD, 0));
        move.instructions.add(new VarInsnNode(ILOAD, 1));
        move.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "test/NeoForgeList",
                "setLeftPos", "(I)V", false));
        move.instructions.add(new InsnNode(RETURN));

        Mc1201Migration.Counts counts = apply(objectListBase, list, caller);
        assertEquals(1, counts.selectionListPositionCalls);
        assertNotNull(find(move, "test/NeoForgeList", "setX"));
        assertNull(find(move, "test/NeoForgeList", "setLeftPos"));
    }

    @Test
    void unrelatedSetLeftPosMethodIsNotRenamed() {
        ClassNode other = cls("test/Other", "java/lang/Object");
        ClassNode caller = cls("test/Caller", "java/lang/Object");
        MethodNode move = method(caller, ACC_PUBLIC | ACC_STATIC, "move", "(Ltest/Other;I)V");
        move.instructions.add(new VarInsnNode(ALOAD, 0));
        move.instructions.add(new VarInsnNode(ILOAD, 1));
        move.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "test/Other",
                "setLeftPos", "(I)V", false));
        move.instructions.add(new InsnNode(RETURN));

        Mc1201Migration.Counts counts = apply(other, caller);
        assertEquals(0, counts.selectionListPositionCalls);
        assertNotNull(find(move, "test/Other", "setLeftPos"));
        assertNull(find(move, "test/Other", "setX"));
    }

    @Test
    void legacyPostChainAddPassKeepsNearestNeighborFiltering() {
        String postChain = "net/minecraft/client/renderer/PostChain";
        String renderTarget = "com/mojang/blaze3d/pipeline/RenderTarget";
        String postPass = "net/minecraft/client/renderer/PostPass";
        String oldDesc = "(Ljava/lang/String;L" + renderTarget + ";L" + renderTarget + ";)L" + postPass + ";";
        String newDesc = "(Ljava/lang/String;L" + renderTarget + ";L" + renderTarget + ";Z)L" + postPass + ";";

        ClassNode c = cls("test/CrispPostPass", "java/lang/Object");
        MethodNode add = method(c, ACC_PUBLIC | ACC_STATIC, "add",
                "(L" + postChain + ";Ljava/lang/String;L" + renderTarget + ";L" + renderTarget + ";)L" + postPass + ";");
        add.maxLocals = 4;
        add.maxStack = 4;
        add.instructions.add(new VarInsnNode(ALOAD, 0));
        add.instructions.add(new VarInsnNode(ALOAD, 1));
        add.instructions.add(new VarInsnNode(ALOAD, 2));
        add.instructions.add(new VarInsnNode(ALOAD, 3));
        add.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, postChain, "addPass", oldDesc, false));
        add.instructions.add(new InsnNode(ARETURN));

        assertEquals(1, apply(c).calls);
        MethodInsnNode call = find(add, postChain, "addPass");
        assertNotNull(call);
        assertEquals(newDesc, call.desc);
        assertEquals(ICONST_0, call.getPrevious().getOpcode(),
                "the 1.20.1 PostPass default is nearest-neighbor filtering");
        verify(c);
    }

    @Test
    void legacyPostChainConstructorUsesResourceProviderDescriptor() {
        String postChain = "net/minecraft/client/renderer/PostChain";
        String textureManager = "net/minecraft/client/renderer/texture/TextureManager";
        String resourceManager = "net/minecraft/server/packs/resources/ResourceManager";
        String resourceProvider = "net/minecraft/server/packs/resources/ResourceProvider";
        String renderTarget = "com/mojang/blaze3d/pipeline/RenderTarget";
        String resourceLocation = "net/minecraft/resources/ResourceLocation";
        String oldDesc = "(L" + textureManager + ";L" + resourceManager + ";L" + renderTarget + ";L" + resourceLocation + ";)V";
        String newDesc = "(L" + textureManager + ";L" + resourceProvider + ";L" + renderTarget + ";L" + resourceLocation + ";)V";

        ClassNode c = cls("test/LegacyPostChainFactory", "java/lang/Object");
        MethodNode create = method(c, ACC_PUBLIC | ACC_STATIC, "create",
                "(L" + textureManager + ";L" + resourceManager + ";L" + renderTarget + ";L" + resourceLocation + ";)L" + postChain + ";");
        create.maxLocals = 4;
        create.maxStack = 6;
        create.instructions.add(new TypeInsnNode(NEW, postChain));
        create.instructions.add(new InsnNode(DUP));
        create.instructions.add(new VarInsnNode(ALOAD, 0));
        create.instructions.add(new VarInsnNode(ALOAD, 1));
        create.instructions.add(new VarInsnNode(ALOAD, 2));
        create.instructions.add(new VarInsnNode(ALOAD, 3));
        create.instructions.add(new MethodInsnNode(INVOKESPECIAL, postChain, "<init>", oldDesc, false));
        create.instructions.add(new InsnNode(ARETURN));

        apply(c);
        MethodInsnNode constructor = find(create, postChain, "<init>");
        assertNotNull(constructor);
        assertEquals(newDesc, constructor.desc);
        verify(c);
    }

    @Test
    void directMinecraftCallsUseRenamedMemberTable() {
        String gameRenderer = "net/minecraft/client/renderer/GameRenderer";
        String shaderInstance = "net/minecraft/client/renderer/ShaderInstance";
        String desc = "()L" + shaderInstance + ";";
        ClassNode c = cls("test/PalladiumIcon", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "shader", desc);
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, gameRenderer, "getPositionColorTexShader", desc, false));
        m.instructions.add(new InsnNode(ARETURN));

        assertEquals(1, apply(c).calls);
        assertNotNull(find(m, gameRenderer, "getPositionTexColorShader"),
                "the 1.20.1 shader getter must be renamed to its 1.21.1 equivalent");
        verify(c);
    }

    @Test
    void legacyScoreboardQueriesUseThe1_21_1ScoreHolderApi() {
        String scoreboard = "net/minecraft/world/scores/Scoreboard";
        String objective = "net/minecraft/world/scores/Objective";
        ClassNode c = cls("test/ScoreboardCalls", "java/lang/Object");

        MethodNode has = method(c, ACC_PUBLIC | ACC_STATIC, "hasScore",
                "(L" + scoreboard + ";Ljava/lang/String;L" + objective + ";)Z");
        has.instructions.add(new VarInsnNode(ALOAD, 0));
        has.instructions.add(new VarInsnNode(ALOAD, 1));
        has.instructions.add(new VarInsnNode(ALOAD, 2));
        has.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, scoreboard, "hasPlayerScore",
                "(Ljava/lang/String;L" + objective + ";)Z", false));
        has.instructions.add(new InsnNode(IRETURN));

        MethodNode scores = method(c, ACC_PUBLIC | ACC_STATIC, "scores",
                "(L" + scoreboard + ";Ljava/lang/String;)Ljava/util/Map;");
        scores.instructions.add(new VarInsnNode(ALOAD, 0));
        scores.instructions.add(new VarInsnNode(ALOAD, 1));
        scores.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, scoreboard, "getPlayerScores",
                "(Ljava/lang/String;)Ljava/util/Map;", false));
        scores.instructions.add(new InsnNode(ARETURN));

        assertEquals(2, apply(c).calls);

        MethodInsnNode hasHelper = find(has, MIGRATE + "MiddleCompat", "hasPlayerScore");
        assertNotNull(hasHelper);
        assertEquals(INVOKESTATIC, hasHelper.getOpcode());
        assertEquals("(L" + scoreboard + ";Ljava/lang/String;L" + objective + ";)Z", hasHelper.desc);

        MethodInsnNode scoresHelper = find(scores, MIGRATE + "MiddleCompat", "playerScores");
        assertNotNull(scoresHelper);
        assertEquals(INVOKESTATIC, scoresHelper.getOpcode());
        assertEquals("(L" + scoreboard + ";Ljava/lang/String;)Ljava/util/Map;", scoresHelper.desc);
        verify(c);
    }

    @Test
    void aMethodOfTheModKeepsItsSignature() {
        // the mod's own getTag() on its own class must not be sent to the ItemStack helper
        ClassNode holder = cls("test/MyStack", "java/lang/Object");
        method(holder, ACC_PUBLIC, "getTag", "()L" + CT + ";").instructions.add(new InsnNode(ACONST_NULL));
        ClassNode c = cls("test/Mod", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "tag", "(Ltest/MyStack;)L" + CT + ";");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "test/MyStack", "getTag", "()L" + CT + ";", false));
        m.instructions.add(new InsnNode(ARETURN));
        assertEquals(0, apply(holder, c).calls);
        assertNull(find(m, MIGRATE + "ItemStackNbt", "getTag"));
    }

    @Test
    void modMethodShadowingAnItemStackMethodOnASubclassIsKept() {
        // a mod subclass of Item that declares getMaxDamage() keeps it; Item's own is redirected
        ClassNode item = cls("test/MyItem", "net/minecraft/world/item/Item");
        MethodNode own = method(item, ACC_PUBLIC, "getMaxDamage", "()I");
        own.instructions.add(new InsnNode(ICONST_1));
        own.instructions.add(new InsnNode(IRETURN));
        ClassNode c = cls("test/Mod", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "max", "(Ltest/MyItem;Lnet/minecraft/world/item/Item;)I");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "test/MyItem", "getMaxDamage", "()I", false));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "net/minecraft/world/item/Item", "getMaxDamage", "()I", false));
        m.instructions.add(new InsnNode(IADD));
        m.instructions.add(new InsnNode(IRETURN));
        assertEquals(1, apply(item, c).calls);
        assertNotNull(find(m, "test/MyItem", "getMaxDamage"));
        assertNotNull(find(m, MIGRATE + "MiscCompat", "getMaxDamage"));
    }

    @Test
    void blockEntityGetUpdateTagSuperCallDoesNotRedispatchThroughTheTranslatedOverride() {
        ClassNode c = cls("test/DiamondBlockEntity", BE);
        MethodNode legacyOverride = method(c, ACC_PUBLIC, "getUpdateTag", "()L" + CT + ";");
        legacyOverride.instructions.add(new VarInsnNode(ALOAD, 0));
        legacyOverride.instructions.add(new MethodInsnNode(INVOKESPECIAL, BE, "getUpdateTag", "()L" + CT + ";", false));
        legacyOverride.instructions.add(new InsnNode(ARETURN));

        MethodNode ordinaryCall = method(c, ACC_PUBLIC | ACC_STATIC, "ordinaryUpdateTag", "(L" + BE + ";)L" + CT + ";");
        ordinaryCall.instructions.add(new VarInsnNode(ALOAD, 0));
        ordinaryCall.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, BE, "getUpdateTag", "()L" + CT + ";", false));
        ordinaryCall.instructions.add(new InsnNode(ARETURN));

        Mc1201Migration.Counts counts = apply(c);
        assertEquals(2, counts.calls);

        MethodInsnNode superCall = find(legacyOverride, MIGRATE + "MiddleCompat", "getUpdateTagSuper");
        assertNotNull(superCall);
        assertEquals(INVOKESTATIC, superCall.getOpcode());
        assertEquals("(L" + BE + ";)L" + CT + ";", superCall.desc);
        assertNull(find(legacyOverride, MIGRATE + "MiddleCompat", "getUpdateTag"));

        MethodInsnNode virtualCall = find(ordinaryCall, MIGRATE + "MiddleCompat", "getUpdateTag");
        assertNotNull(virtualCall);
        assertEquals(INVOKESTATIC, virtualCall.getOpcode());
        assertNull(find(ordinaryCall, MIGRATE + "MiddleCompat", "getUpdateTagSuper"));
        verify(c);
    }

    @Test
    void blockEntityOverrideGetsABridgeAndSuperCallsGetTheProvider() {
        ClassNode c = cls("test/MyBE", BE);
        MethodNode load = method(c, ACC_PUBLIC, "load", "(L" + CT + ";)V");
        load.instructions.add(new VarInsnNode(ALOAD, 0));
        load.instructions.add(new VarInsnNode(ALOAD, 1));
        load.instructions.add(new MethodInsnNode(INVOKESPECIAL, BE, "load", "(L" + CT + ";)V", false));
        load.instructions.add(new InsnNode(RETURN));
        MethodNode save = method(c, ACC_PROTECTED, "saveAdditional", "(L" + CT + ";)V");
        save.instructions.add(new InsnNode(RETURN));

        Mc1201Migration.Counts counts = apply(c);
        assertEquals(2, counts.bridges);
        assertEquals(1, counts.providerCalls);

        // the super call now passes the provider and calls the 1.21.1 method
        MethodInsnNode sup = find(load, BE, "loadAdditional");
        assertNotNull(sup);
        assertEquals("(L" + CT + ";L" + PROVIDER + ";)V", sup.desc);
        assertNotNull(find(load, MIGRATE + "MigrateContext", "provider"));

        // the bridge: remembers the provider, calls the mod's load
        MethodNode bridge = null;
        for (MethodNode m : c.methods) if (m.name.equals("loadAdditional")) bridge = m;
        assertNotNull(bridge);
        assertEquals("(L" + CT + ";L" + PROVIDER + ";)V", bridge.desc);
        assertNotNull(find(bridge, MIGRATE + "MigrateContext", "remember"));
        MethodInsnNode back = find(bridge, "test/MyBE", "load");
        assertNotNull(back);
        assertEquals(INVOKEVIRTUAL, back.getOpcode());
        assertEquals("(L" + CT + ";)V", back.desc);
        verify(c);
    }

    @Test
    void directVirtualMobFinalizeSpawnCallsUseTheScopedSpawnHelper() {
        String mob = "net/minecraft/world/entity/Mob";
        String level = "net/minecraft/world/level/ServerLevelAccessor";
        String difficulty = "net/minecraft/world/DifficultyInstance";
        String spawnType = "net/minecraft/world/entity/MobSpawnType";
        String spawnData = "net/minecraft/world/entity/SpawnGroupData";
        String oldDesc = "(L" + level + ";L" + difficulty + ";L" + spawnType + ";L" + spawnData + ";L" + CT
                + ";)L" + spawnData + ";";
        String helperDesc = "(L" + mob + ";L" + level + ";L" + difficulty + ";L" + spawnType + ";L" + spawnData
                + ";L" + CT + ";)L" + spawnData + ";";

        ClassNode caller = cls("test/DirectMobSpawnCaller", "java/lang/Object");
        MethodNode invoke = method(caller, ACC_PUBLIC | ACC_STATIC, "invoke",
                "(L" + mob + ";L" + level + ";L" + difficulty + ";L" + spawnType + ";L" + spawnData + ";L" + CT + ";)L"
                        + spawnData + ";");
        for (int i = 0; i <= 5; i++) invoke.instructions.add(new VarInsnNode(ALOAD, i));
        invoke.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, mob, "finalizeSpawn", oldDesc, false));
        invoke.instructions.add(new InsnNode(ARETURN));

        assertEquals(1, apply(caller).calls);
        MethodInsnNode helper = find(invoke, MIGRATE + "SpawnCompat", "finalizeSpawn");
        assertNotNull(helper);
        assertEquals(INVOKESTATIC, helper.getOpcode());
        assertEquals(helperDesc, helper.desc);
        assertNull(find(invoke, mob, "finalizeSpawn"));
        verify(caller);
    }

    @Test
    void virtualMobFinalizeSpawnMethodReferencesUseTheScopedSpawnHelper() {
        String mob = "net/minecraft/world/entity/Mob";
        String level = "net/minecraft/world/level/ServerLevelAccessor";
        String difficulty = "net/minecraft/world/DifficultyInstance";
        String spawnType = "net/minecraft/world/entity/MobSpawnType";
        String spawnData = "net/minecraft/world/entity/SpawnGroupData";
        String oldDesc = "(L" + level + ";L" + difficulty + ";L" + spawnType + ";L" + spawnData + ";L" + CT
                + ";)L" + spawnData + ";";
        String helperDesc = "(L" + mob + ";L" + level + ";L" + difficulty + ";L" + spawnType + ";L" + spawnData
                + ";L" + CT + ";)L" + spawnData + ";";

        ClassNode caller = cls("test/MobSpawnMethodReference", "java/lang/Object");
        MethodNode method = method(caller, ACC_PUBLIC | ACC_STATIC, "make", "()Ljava/lang/Object;");
        Handle bootstrap = new Handle(
                H_INVOKESTATIC,
                "java/lang/invoke/LambdaMetafactory",
                "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;"
                        + "Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)"
                        + "Ljava/lang/invoke/CallSite;",
                false);
        Handle legacyReference = new Handle(H_INVOKEVIRTUAL, mob, "finalizeSpawn", oldDesc, false);
        InvokeDynamicInsnNode indy = new InvokeDynamicInsnNode(
                "apply",
                "()Ljava/lang/Object;",
                bootstrap,
                Type.getMethodType("()Ljava/lang/Object;"),
                legacyReference,
                Type.getMethodType("()Ljava/lang/Object;"));
        method.instructions.add(indy);
        method.instructions.add(new InsnNode(ARETURN));

        assertEquals(1, apply(caller).calls);
        assertTrue(indy.bsmArgs[1] instanceof Handle);
        Handle migrated = (Handle) indy.bsmArgs[1];
        assertEquals(H_INVOKESTATIC, migrated.getTag());
        assertEquals(MIGRATE + "SpawnCompat", migrated.getOwner());
        assertEquals("finalizeSpawn", migrated.getName());
        assertEquals(helperDesc, migrated.getDesc());
        verify(caller);
    }

    @Test
    void methodReferenceOfAnInPlaceRowWithANewDescriptorGoesThroughAGeneratedMethod() {
        // FriendlyByteBuf::writeNbt as a BiConsumer: 1.21.1's writeNbt takes a Tag, and the handle cannot carry that descriptor
        String buf = "net/minecraft/network/FriendlyByteBuf";
        String oldDesc = "(Lnet/minecraft/nbt/CompoundTag;)L" + buf + ";";
        ClassNode caller = cls("test/WriteNbtReference", "java/lang/Object");
        MethodNode method = method(caller, ACC_PUBLIC | ACC_STATIC, "make", "()Ljava/lang/Object;");
        Handle bootstrap = new Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        InvokeDynamicInsnNode indy = new InvokeDynamicInsnNode("accept", "()Ljava/util/function/BiConsumer;", bootstrap,
                Type.getMethodType("(Ljava/lang/Object;Ljava/lang/Object;)V"),
                new Handle(H_INVOKEVIRTUAL, buf, "writeNbt", oldDesc, false),
                Type.getMethodType("(L" + buf + ";Lnet/minecraft/nbt/CompoundTag;)V"));
        method.instructions.add(indy);
        method.instructions.add(new InsnNode(ARETURN));

        assertTrue(apply(caller).calls >= 2);
        Handle migrated = (Handle) indy.bsmArgs[1];
        assertEquals(H_INVOKESTATIC, migrated.getTag());
        assertEquals(caller.name, migrated.getOwner());
        assertEquals("(L" + buf + ";Lnet/minecraft/nbt/CompoundTag;)L" + buf + ";", migrated.getDesc());
        MethodNode tramp = caller.methods.stream().filter(m -> m.name.equals(migrated.getName())).findFirst().orElseThrow();
        MethodInsnNode call = find(tramp, buf, "writeNbt");
        assertNotNull(call);
        assertEquals("(Lnet/minecraft/nbt/Tag;)L" + buf + ";", call.desc);
        verify(caller);
    }

    @Test
    void superMobFinalizeSpawnKeepsInvokespecialAndDropsOnlyTheRemovedTag() {
        String mob = "net/minecraft/world/entity/Mob";
        String level = "net/minecraft/world/level/ServerLevelAccessor";
        String difficulty = "net/minecraft/world/DifficultyInstance";
        String spawnType = "net/minecraft/world/entity/MobSpawnType";
        String spawnData = "net/minecraft/world/entity/SpawnGroupData";
        String oldDesc = "(L" + level + ";L" + difficulty + ";L" + spawnType + ";L" + spawnData + ";L" + CT
                + ";)L" + spawnData + ";";
        String newDesc = "(L" + level + ";L" + difficulty + ";L" + spawnType + ";L" + spawnData + ";)L" + spawnData + ";";

        ClassNode child = cls("test/SuperMobSpawnCaller", mob);
        MethodNode invoke = method(child, ACC_PUBLIC, "invoke",
                "(L" + level + ";L" + difficulty + ";L" + spawnType + ";L" + spawnData + ";L" + CT + ";)L" + spawnData + ";");
        invoke.instructions.add(new VarInsnNode(ALOAD, 0));
        for (int i = 1; i <= 5; i++) invoke.instructions.add(new VarInsnNode(ALOAD, i));
        invoke.instructions.add(new MethodInsnNode(INVOKESPECIAL, mob, "finalizeSpawn", oldDesc, false));
        invoke.instructions.add(new InsnNode(ARETURN));

        assertEquals(1, apply(child).calls);
        MethodInsnNode call = find(invoke, mob, "finalizeSpawn");
        assertNotNull(call);
        assertEquals(INVOKESPECIAL, call.getOpcode(), "super dispatch must remain non-virtual");
        assertEquals(newDesc, call.desc);
        assertEquals(POP, call.getPrevious().getOpcode(), "only the legacy CompoundTag argument is removed");
        assertNull(find(invoke, MIGRATE + "SpawnCompat", "finalizeSpawn"));
        verify(child);
    }

    @Test
    void explicitEntityTypeCreateAndSpawnOverloadsUseTagPreservingAdapters() {
        String entityType = "net/minecraft/world/entity/EntityType";
        String serverLevel = "net/minecraft/server/level/ServerLevel";
        String consumer = "java/util/function/Consumer";
        String pos = "net/minecraft/core/BlockPos";
        String spawnType = "net/minecraft/world/entity/MobSpawnType";
        String oldDesc = "(L" + serverLevel + ";L" + CT + ";L" + consumer + ";L" + pos + ";L" + spawnType
                + ";ZZ)Lnet/minecraft/world/entity/Entity;";
        String helperDesc = "(L" + entityType + ";L" + serverLevel + ";L" + CT + ";L" + consumer + ";L" + pos
                + ";L" + spawnType + ";ZZ)Lnet/minecraft/world/entity/Entity;";

        ClassNode caller = cls("test/ExplicitEntityTypeCalls", "java/lang/Object");
        MethodNode create = method(caller, ACC_PUBLIC | ACC_STATIC, "create",
                "(L" + entityType + ";L" + serverLevel + ";L" + CT + ";L" + consumer + ";L" + pos + ";L" + spawnType + ";ZZ)Lnet/minecraft/world/entity/Entity;");
        MethodNode spawn = method(caller, ACC_PUBLIC | ACC_STATIC, "spawn",
                "(L" + entityType + ";L" + serverLevel + ";L" + CT + ";L" + consumer + ";L" + pos + ";L" + spawnType + ";ZZ)Lnet/minecraft/world/entity/Entity;");
        for (MethodNode method : List.of(create, spawn)) {
            for (int i = 0; i <= 7; i++) {
                Type argument = Type.getArgumentTypes(method.desc)[i];
                method.instructions.add(new VarInsnNode(argument.getOpcode(ILOAD), new int[] {0,1,2,3,4,5,6,7}[i]));
            }
            method.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, entityType,
                    method.name, oldDesc, false));
            method.instructions.add(new InsnNode(ARETURN));
        }

        assertEquals(2, apply(caller).calls);
        MethodInsnNode createAdapter = find(create, MIGRATE + "EntityTypeCompat", "create");
        MethodInsnNode spawnAdapter = find(spawn, MIGRATE + "EntityTypeCompat", "spawn");
        assertNotNull(createAdapter);
        assertNotNull(spawnAdapter);
        assertEquals(INVOKESTATIC, createAdapter.getOpcode());
        assertEquals(INVOKESTATIC, spawnAdapter.getOpcode());
        assertEquals(helperDesc, createAdapter.desc);
        assertEquals(helperDesc, spawnAdapter.desc);
        assertNull(find(create, entityType, "create"));
        assertNull(find(spawn, entityType, "spawn"));
        verify(caller);
    }

    @Test
    void legacyMobFinalizeSpawnBridgeReadsTheTagFromThisInstance() {
        String mob = "net/minecraft/world/entity/Mob";
        String level = "net/minecraft/world/level/ServerLevelAccessor";
        String difficulty = "net/minecraft/world/DifficultyInstance";
        String spawnType = "net/minecraft/world/entity/MobSpawnType";
        String spawnData = "net/minecraft/world/entity/SpawnGroupData";
        String oldDesc = "(L" + level + ";L" + difficulty + ";L" + spawnType + ";L" + spawnData + ";L" + CT
                + ";)L" + spawnData + ";";
        String newDesc = "(L" + level + ";L" + difficulty + ";L" + spawnType + ";L" + spawnData + ";)L" + spawnData + ";";
        ClassNode c = cls("test/MyMob", mob);
        MethodNode legacy = method(c, ACC_PUBLIC, "finalizeSpawn", oldDesc);
        legacy.instructions.add(new VarInsnNode(ALOAD, 4));
        legacy.instructions.add(new InsnNode(ARETURN));

        assertEquals(1, apply(c).bridges);

        MethodNode bridge = findDeclared(c, "finalizeSpawn", newDesc);
        assertNotNull(bridge, "a legacy five-argument override needs a target four-argument bridge");
        MethodInsnNode tag = find(bridge, MIGRATE + "SpawnContext", "currentTagFor");
        assertNotNull(tag, "the bridge must query the active tag for this Mob");
        assertEquals(INVOKESTATIC, tag.getOpcode());
        assertEquals("(Ljava/lang/Object;)L" + CT + ";", tag.desc);
        assertEquals(ALOAD, tag.getPrevious().getOpcode());
        assertEquals(0, ((VarInsnNode) tag.getPrevious()).var);

        MethodInsnNode dispatch = find(bridge, c.name, "finalizeSpawn");
        assertNotNull(dispatch);
        assertEquals(INVOKEVIRTUAL, dispatch.getOpcode(), "dispatch must reach the most-derived legacy override");
        assertEquals(oldDesc, dispatch.desc);
        verify(c);
    }

    @Test
    void mobTargetFinalizeSpawnDeclarationFailsEvenWithoutLegacyOverride() {
        String mob = "net/minecraft/world/entity/Mob";
        String level = "net/minecraft/world/level/ServerLevelAccessor";
        String difficulty = "net/minecraft/world/DifficultyInstance";
        String spawnType = "net/minecraft/world/entity/MobSpawnType";
        String spawnData = "net/minecraft/world/entity/SpawnGroupData";
        String newDesc = "(L" + level + ";L" + difficulty + ";L" + spawnType + ";L" + spawnData + ";)L" + spawnData + ";";

        ClassNode c = cls("test/MyMobWithOnlyTargetShapedOverload", mob);
        MethodNode overload = method(c, ACC_PUBLIC, "finalizeSpawn", newDesc);
        overload.instructions.add(new InsnNode(ACONST_NULL));
        overload.instructions.add(new InsnNode(ARETURN));

        IllegalStateException error = org.junit.jupiter.api.Assertions.assertThrows(
                IllegalStateException.class, () -> apply(c));
        assertTrue(error.getMessage().contains("four-argument finalizeSpawn declaration"));
        assertTrue(error.getMessage().contains(c.name));
    }

    @Test
    void mobLegacyFinalizeSpawnBridgeFailsWhenBothSignaturesAreDeclaredInOneClass() {
        String mob = "net/minecraft/world/entity/Mob";
        String level = "net/minecraft/world/level/ServerLevelAccessor";
        String difficulty = "net/minecraft/world/DifficultyInstance";
        String spawnType = "net/minecraft/world/entity/MobSpawnType";
        String spawnData = "net/minecraft/world/entity/SpawnGroupData";
        String oldDesc = "(L" + level + ";L" + difficulty + ";L" + spawnType + ";L" + spawnData + ";L" + CT
                + ";)L" + spawnData + ";";
        String newDesc = "(L" + level + ";L" + difficulty + ";L" + spawnType + ";L" + spawnData + ";)L" + spawnData + ";";
        ClassNode c = cls("test/MyMobWithOverload", mob);
        MethodNode legacy = method(c, ACC_PUBLIC, "finalizeSpawn", oldDesc);
        legacy.instructions.add(new InsnNode(ACONST_NULL));
        legacy.instructions.add(new InsnNode(ARETURN));
        MethodNode overload = method(c, ACC_PUBLIC, "finalizeSpawn", newDesc);
        overload.instructions.add(new InsnNode(ACONST_NULL));
        overload.instructions.add(new InsnNode(ARETURN));

        IllegalStateException error = org.junit.jupiter.api.Assertions.assertThrows(
                IllegalStateException.class, () -> apply(c));
        assertTrue(error.getMessage().contains("four-argument finalizeSpawn declaration"));
        assertTrue(error.getMessage().contains(c.name));
    }

    @Test
    void mobLegacyFinalizeSpawnBridgeFailsWhenPrivateTargetDescriptorOccupiesBridgeSlot() {
        String mob = "net/minecraft/world/entity/Mob";
        String level = "net/minecraft/world/level/ServerLevelAccessor";
        String difficulty = "net/minecraft/world/DifficultyInstance";
        String spawnType = "net/minecraft/world/entity/MobSpawnType";
        String spawnData = "net/minecraft/world/entity/SpawnGroupData";
        String oldDesc = "(L" + level + ";L" + difficulty + ";L" + spawnType + ";L" + spawnData + ";L" + CT
                + ";)L" + spawnData + ";";
        String newDesc = "(L" + level + ";L" + difficulty + ";L" + spawnType + ";L" + spawnData + ";)L" + spawnData + ";";
        ClassNode c = cls("test/MyMobWithPrivateOverload", mob);
        MethodNode legacy = method(c, ACC_PUBLIC, "finalizeSpawn", oldDesc);
        legacy.instructions.add(new InsnNode(ACONST_NULL));
        legacy.instructions.add(new InsnNode(ARETURN));
        MethodNode privateOverload = method(c, ACC_PRIVATE, "finalizeSpawn", newDesc);
        privateOverload.instructions.add(new InsnNode(ACONST_NULL));
        privateOverload.instructions.add(new InsnNode(ARETURN));

        IllegalStateException error = org.junit.jupiter.api.Assertions.assertThrows(
                IllegalStateException.class, () -> apply(c));
        assertTrue(error.getMessage().contains("four-argument finalizeSpawn declaration"));
        assertTrue(error.getMessage().contains(c.name));
    }

    @Test
    void mobLegacyFinalizeSpawnBridgeFailsWhenTargetShapedOverloadIsInChildClass() {
        String mob = "net/minecraft/world/entity/Mob";
        String level = "net/minecraft/world/level/ServerLevelAccessor";
        String difficulty = "net/minecraft/world/DifficultyInstance";
        String spawnType = "net/minecraft/world/entity/MobSpawnType";
        String spawnData = "net/minecraft/world/entity/SpawnGroupData";
        String oldDesc = "(L" + level + ";L" + difficulty + ";L" + spawnType + ";L" + spawnData + ";L" + CT
                + ";)L" + spawnData + ";";
        String newDesc = "(L" + level + ";L" + difficulty + ";L" + spawnType + ";L" + spawnData + ";)L" + spawnData + ";";
        ClassNode parent = cls("test/BaseLegacyMob", mob);
        MethodNode legacy = method(parent, ACC_PUBLIC, "finalizeSpawn", oldDesc);
        legacy.instructions.add(new InsnNode(ACONST_NULL));
        legacy.instructions.add(new InsnNode(ARETURN));
        ClassNode child = cls("test/ChildMobWithOverload", parent.name);
        MethodNode overload = method(child, ACC_PUBLIC, "finalizeSpawn", newDesc);
        overload.instructions.add(new InsnNode(ACONST_NULL));
        overload.instructions.add(new InsnNode(ARETURN));

        IllegalStateException error = org.junit.jupiter.api.Assertions.assertThrows(
                IllegalStateException.class, () -> apply(parent, child));
        assertTrue(error.getMessage().contains("four-argument finalizeSpawn declaration"));
        assertTrue(error.getMessage().contains(child.name));
    }

    @Test
    void bridgeIsNotAddedWhenTheModAlreadyUsesTheNewSignature() {
        ClassNode c = cls("test/NewBE", BE);
        method(c, ACC_PUBLIC, "load", "(L" + CT + ";)V").instructions.add(new InsnNode(RETURN));
        method(c, ACC_PUBLIC, "loadAdditional", "(L" + CT + ";L" + PROVIDER + ";)V").instructions.add(new InsnNode(RETURN));
        assertEquals(0, apply(c).bridges);
    }

    @Test
    void bridgeNeedsABlockEntityBelow() {
        ClassNode c = cls("test/Plain", "java/lang/Object");
        method(c, ACC_PUBLIC, "load", "(L" + CT + ";)V").instructions.add(new InsnNode(RETURN));
        assertEquals(0, apply(c).bridges);
    }

    @Test
    void blockUseBridgesToUseItemOnWithAResultAdapter() {
        String result = "net/minecraft/world/InteractionResult";
        String desc = "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;"
                + "Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)L" + result + ";";
        ClassNode c = cls("test/MyBlock", "net/minecraft/world/level/block/Block");
        MethodNode use = method(c, ACC_PUBLIC, "use", desc);
        use.instructions.add(new InsnNode(ACONST_NULL));
        use.instructions.add(new InsnNode(ARETURN));
        assertEquals(1, apply(c).bridges);
        MethodNode bridge = null;
        for (MethodNode m : c.methods) if (m.name.equals("useItemOn")) bridge = m;
        assertNotNull(bridge);
        assertEquals("(Lnet/minecraft/world/item/ItemStack;" + desc.substring(1, desc.indexOf(')')) + ")Lnet/minecraft/world/ItemInteractionResult;", bridge.desc);
        assertNotNull(find(bridge, MIGRATE + "BridgeHelpers", "toItemResult"));
        verify(c);
    }

    @Test
    void doorConstructorArgumentsAreSwapped() {
        String props = "net/minecraft/world/level/block/state/BlockBehaviour$Properties";
        String type = "net/minecraft/world/level/block/state/properties/BlockSetType";
        String door = "net/minecraft/world/level/block/DoorBlock";
        ClassNode c = cls("test/MyDoor", door);
        MethodNode init = method(c, ACC_PUBLIC, "<init>", "(L" + props + ";L" + type + ";)V");
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        init.instructions.add(new VarInsnNode(ALOAD, 1));
        init.instructions.add(new VarInsnNode(ALOAD, 2));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, door, "<init>", "(L" + props + ";L" + type + ";)V", false));
        init.instructions.add(new InsnNode(RETURN));
        assertEquals(1, apply(c).constructors);
        MethodInsnNode sup = find(init, door, "<init>");
        assertEquals("(L" + type + ";L" + props + ";)V", sup.desc);
        assertEquals(SWAP, sup.getPrevious().getOpcode());
    }

    @Test
    void armorItemConstructorGetsAHolderAndDurability() {
        String mat = "org/kylepitcock/legacyconnector/v1_20_1/migrate/LegacyArmorMaterial";
        String type = "net/minecraft/world/item/ArmorItem$Type";
        String props = "net/minecraft/world/item/Item$Properties";
        String armor = "net/minecraft/world/item/ArmorItem";
        ClassNode c = cls("test/MyArmor", armor);
        MethodNode init = method(c, ACC_PUBLIC, "<init>", "(L" + mat + ";L" + type + ";L" + props + ";)V");
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        init.instructions.add(new VarInsnNode(ALOAD, 1));
        init.instructions.add(new VarInsnNode(ALOAD, 2));
        init.instructions.add(new VarInsnNode(ALOAD, 3));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, armor, "<init>", "(L" + mat + ";L" + type + ";L" + props + ";)V", false));
        init.instructions.add(new InsnNode(RETURN));
        init.maxLocals = 4;
        init.maxStack = 4;
        assertEquals(1, apply(c).constructors);
        MethodInsnNode sup = find(init, armor, "<init>");
        assertEquals("(Lnet/minecraft/core/Holder;L" + type + ";L" + props + ";)V", sup.desc);
        MethodInsnNode holder = find(init, MIGRATE + "ArmorCompat", "holder");
        assertNotNull(holder);
        assertEquals("(L" + mat + ";)Lnet/minecraft/core/Holder;", holder.desc);
        MethodInsnNode properties = find(init, MIGRATE + "ArmorCompat", "properties");
        assertNotNull(properties);
        assertEquals("(L" + mat + ";L" + type + ";L" + props + ";)L" + props + ";", properties.desc);
        assertTrue(init.maxLocals >= 7, "three argument spill slots");
    }

    @Test
    void customRecipeDropsItsId() {
        String custom = "net/minecraft/world/item/crafting/CustomRecipe";
        String rl = "net/minecraft/resources/ResourceLocation";
        String cat = "net/minecraft/world/item/crafting/CraftingBookCategory";
        ClassNode c = cls("test/MyRecipe", custom);
        MethodNode init = method(c, ACC_PUBLIC, "<init>", "(L" + rl + ";L" + cat + ";)V");
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        init.instructions.add(new VarInsnNode(ALOAD, 1));
        init.instructions.add(new VarInsnNode(ALOAD, 2));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, custom, "<init>", "(L" + rl + ";L" + cat + ";)V", false));
        init.instructions.add(new InsnNode(RETURN));
        apply(c);
        MethodInsnNode sup = find(init, custom, "<init>");
        assertEquals("(L" + cat + ";)V", sup.desc);
        // the id is not lost: it goes to RecipeCompat.rememberId once the super constructor ran (getId() of the recipe answers it)
        assertNotNull(find(init, MIGRATE + "RecipeCompat", "rememberId"));
    }

    @Test
    void tierImplementationGetsTheBlockTagMethod() {
        ClassNode c = cls("test/MyTier", "java/lang/Object");
        c.interfaces.add("net/minecraft/world/item/Tier");
        MethodNode level = method(c, ACC_PUBLIC, "getLevel", "()I");
        level.instructions.add(new InsnNode(ICONST_2));
        level.instructions.add(new InsnNode(IRETURN));
        assertEquals(1, apply(c).bridges);
        boolean found = false;
        for (var m : c.methods) found |= m.name.equals("getIncorrectBlocksForDrops") && m.desc.equals("()Lnet/minecraft/tags/TagKey;");
        assertTrue(found);
    }

    @Test
    void voidSuperCallThatNowReturnsAValueIsPopped() {
        String block = "net/minecraft/world/level/block/Block";
        String level = "net/minecraft/world/level/Level";
        String pos = "net/minecraft/core/BlockPos";
        String state = "net/minecraft/world/level/block/state/BlockState";
        String player = "net/minecraft/world/entity/player/Player";
        String oldDesc = "(L" + level + ";L" + pos + ";L" + state + ";L" + player + ";)V";
        ClassNode c = cls("test/MyBlock", block);
        MethodNode m = method(c, ACC_PUBLIC, "x", oldDesc);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        for (int i = 1; i <= 4; i++) m.instructions.add(new VarInsnNode(ALOAD, i));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, block, "playerWillDestroy", oldDesc, false));
        m.instructions.add(new InsnNode(RETURN));
        apply(c);
        MethodInsnNode call = find(m, block, "playerWillDestroy");
        assertEquals("(L" + level + ";L" + pos + ";L" + state + ";L" + player + ";)L" + state + ";", call.desc);
        assertEquals(POP, call.getNext().getOpcode());
    }

    @Test
    void widgetWithBothRenderOverridesKeepsThePreludeAndItsOwnDrawingWithoutRecursion() {
        String button = "net/minecraft/client/gui/components/Button";
        String desc = "(Lnet/minecraft/client/gui/GuiGraphics;IIF)V";
        ClassNode node = cls("test/InventoryTab", button);
        MethodNode render = method(node, ACC_PUBLIC | ACC_FINAL, "render", desc);
        render.instructions.add(new VarInsnNode(ALOAD, 0));
        render.instructions.add(new VarInsnNode(ALOAD, 1));
        render.instructions.add(new VarInsnNode(ILOAD, 2));
        render.instructions.add(new VarInsnNode(ILOAD, 3));
        render.instructions.add(new VarInsnNode(FLOAD, 4));
        render.instructions.add(new MethodInsnNode(INVOKESPECIAL, button, "render", desc, false));
        render.instructions.add(new InsnNode(RETURN));
        render.maxStack = render.maxLocals = 5;
        MethodNode draw = method(node, ACC_PUBLIC, "renderWidget", desc);
        draw.instructions.add(new InsnNode(RETURN));
        draw.maxLocals = 5;

        apply(node);

        assertNull(findDeclared(node, "render", desc));
        assertSame(render, findDeclared(node, "renderWidget", desc));
        assertEquals(0, render.access & ACC_FINAL, "subclasses (Patchouli GuiButtonBookEye) override the hook");
        assertSame(draw, findDeclared(node, "mcc$legacy$renderWidget", desc));
        assertEquals(INVOKEVIRTUAL, find(render, node.name, draw.name).getOpcode());
        assertNull(find(render, button, "render"));
    }

    @Test
    void overrideOfFinalRenderThroughImageButtonMovesToRenderWidget() {
        String graphics = "net/minecraft/client/gui/GuiGraphics";
        String desc = "(L" + graphics + ";IIF)V";
        ClassNode c = cls("test/ShopButton", "org/kylepitcock/legacyconnector/v1_20_1/migrate/LegacyImageButton");
        MethodNode render = method(c, ACC_PUBLIC, "render", desc);
        for (int i = 0; i < 5; i++) render.instructions.add(new VarInsnNode(i == 2 || i == 3 ? ILOAD : i == 4 ? FLOAD : ALOAD, i));
        render.instructions.add(new MethodInsnNode(INVOKESPECIAL, "org/kylepitcock/legacyconnector/v1_20_1/migrate/LegacyImageButton", "render", desc, false));
        render.instructions.add(new InsnNode(RETURN));
        render.maxStack = 5;
        render.maxLocals = 5;
        apply(c);
        boolean renamed = false;
        for (MethodNode m : c.methods) if (m.name.equals("renderWidget") && m.desc.equals(desc)) renamed = true;
        assertTrue(renamed, "an override through the ImageButton stand-in must still move to renderWidget");
        assertNotNull(find(render, "org/kylepitcock/legacyconnector/v1_20_1/migrate/LegacyImageButton", "renderWidget"), "the super call follows");
    }

    @Test
    void overrideOfFinalAbstractWidgetRenderMovesToRenderWidget() {
        String widget = "net/minecraft/client/gui/components/AbstractWidget";
        String graphics = "net/minecraft/client/gui/GuiGraphics";
        String desc = "(L" + graphics + ";IIF)V";
        ClassNode c = cls("test/RotatingIconButton", widget);

        MethodNode render = method(c, ACC_PUBLIC, "render", desc);
        render.instructions.add(new InsnNode(RETURN));
        render.maxStack = 0;
        render.maxLocals = 5;

        // A same-class virtual call must follow the renamed override too.
        MethodNode invoke = method(c, ACC_PUBLIC, "renderFromCallback", desc);
        invoke.instructions.add(new VarInsnNode(ALOAD, 0));
        invoke.instructions.add(new VarInsnNode(ALOAD, 1));
        invoke.instructions.add(new VarInsnNode(ILOAD, 2));
        invoke.instructions.add(new VarInsnNode(ILOAD, 3));
        invoke.instructions.add(new VarInsnNode(FLOAD, 4));
        invoke.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, c.name, "render", desc, false));
        invoke.instructions.add(new InsnNode(RETURN));
        invoke.maxStack = 5;
        invoke.maxLocals = 5;

        assertEquals(1, apply(c).bridges);

        MethodNode renamed = null;
        for (MethodNode m : c.methods) {
            if (m.name.equals("renderWidget") && m.desc.equals(desc)) renamed = m;
        }
        assertNotNull(renamed, "the old override must use AbstractWidget's 1.21.1 renderWidget hook");
        assertNotNull(find(invoke, c.name, "renderWidget"), "calls to the renamed override must follow it");
        assertNull(find(invoke, c.name, "render"), "the obsolete final render method must not be called");
        verify(c);
    }

    @Test
    void hurtingProjectilePowerFieldsBecomeHelperCalls() {
        String proj = "net/minecraft/world/entity/projectile/AbstractHurtingProjectile";
        ClassNode c = cls("test/Fireball", proj);
        MethodNode m = method(c, ACC_PUBLIC, "aim", "(D)V");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new FieldInsnNode(GETFIELD, "test/Fireball", "xPower", "D"));
        m.instructions.add(new VarInsnNode(DLOAD, 1));
        m.instructions.add(new InsnNode(DADD));
        m.instructions.add(new FieldInsnNode(PUTFIELD, "test/Fireball", "xPower", "D"));
        m.instructions.add(new InsnNode(RETURN));
        assertEquals(2, apply(c).fields);
        MethodInsnNode get = find(m, MIGRATE + "Round10Compat", "getXPower");
        MethodInsnNode set = find(m, MIGRATE + "Round10Compat", "setXPower");
        assertNotNull(get);
        assertNotNull(set);
        assertEquals("(L" + proj + ";)D", get.desc);
        assertEquals("(L" + proj + ";D)V", set.desc);
    }

    @Test
    void particleRenderTypeImplementationGetsTheTesselatorBeginBridge() {
        String type = "net/minecraft/client/particle/ParticleRenderType";
        String builder = MIGRATE + "CompatBufferBuilder";
        String tm = "net/minecraft/client/renderer/texture/TextureManager";
        ClassNode c = cls("test/GlowType", "java/lang/Object");
        c.interfaces.add(type);
        method(c, ACC_PUBLIC, "begin", "(L" + builder + ";L" + tm + ";)V").instructions.add(new InsnNode(RETURN));
        method(c, ACC_PUBLIC, "end", "(Lcom/mojang/blaze3d/vertex/Tesselator;)V").instructions.add(new InsnNode(RETURN));
        assertEquals(1, apply(c).bridges);
        MethodNode bridge = findDeclared(c, "begin", "(Lcom/mojang/blaze3d/vertex/Tesselator;L" + tm + ";)Lcom/mojang/blaze3d/vertex/BufferBuilder;");
        assertNotNull(bridge);
        assertNotNull(find(bridge, builder, "of"));
        assertNotNull(find(bridge, "test/GlowType", "begin"));
        assertNotNull(find(bridge, MIGRATE + "Round10ClientCompat", "particleHandOver"));
        verify(c);
    }

    @Test
    void inheritedPlayerStepHeightSetterUsesTheLivingEntityAttributeAdapter() {
        String player = "net/minecraft/world/entity/player/Player";
        String entityCompat = MIGRATE + "EntityCompat";
        ClassNode c = cls("net/habb/alienevo/aliens/petrosapien/CrystalSurfController", "java/lang/Object");
        MethodNode move = method(c, ACC_PUBLIC | ACC_STATIC, "temporarilyRaiseStepHeight",
                "(L" + player + ";F)V");
        move.instructions.add(new VarInsnNode(ALOAD, 0));
        move.instructions.add(new VarInsnNode(FLOAD, 1));
        move.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, player, "setMaxUpStep", "(F)V", false));
        move.instructions.add(new InsnNode(RETURN));

        Mc1201Migration.Counts counts = apply(c);
        assertEquals(1, counts.calls);
        MethodInsnNode setter = find(move, entityCompat, "setMaxUpStep");
        assertNotNull(setter,
                "the inherited Entity.setMaxUpStep call must route to the STEP_HEIGHT attribute helper");
        assertEquals(INVOKESTATIC, setter.getOpcode());
        assertEquals("(Lnet/minecraft/world/entity/Entity;F)V", setter.desc);
        verify(c);
    }

    @Test
    void particleRenderTypeCallsAndMaxZoomGoToHelpers() {
        String type = "net/minecraft/client/particle/ParticleRenderType";
        String builder = MIGRATE + "CompatBufferBuilder";
        String tm = "net/minecraft/client/renderer/texture/TextureManager";
        ClassNode c = cls("test/Mod", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "go", "(L" + type + ";L" + builder + ";L" + tm + ";Lnet/minecraft/client/Camera;)D");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new VarInsnNode(ALOAD, 2));
        m.instructions.add(new MethodInsnNode(INVOKEINTERFACE, type, "begin", "(L" + builder + ";L" + tm + ";)V", true));
        m.instructions.add(new VarInsnNode(ALOAD, 3));
        m.instructions.add(new org.objectweb.asm.tree.LdcInsnNode(4.0D));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "net/minecraft/client/Camera", "getMaxZoom", "(D)D", false));
        m.instructions.add(new InsnNode(DRETURN));
        assertEquals(2, apply(c).calls);
        assertNotNull(find(m, MIGRATE + "Round10ClientCompat", "particleBegin"));
        assertNotNull(find(m, MIGRATE + "Round10ClientCompat", "cameraMaxZoom"));
    }

    @Test
    void cauldronInteractionImplementationAndLambdaReturnTheItemResult() {
        String cauldron = "net/minecraft/core/cauldron/CauldronInteraction";
        String args = "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;"
                + "Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/ItemStack;)";
        ClassNode impl = cls("test/Fill", "java/lang/Object");
        impl.interfaces.add(cauldron);
        method(impl, ACC_PUBLIC, "interact", args + "Lnet/minecraft/world/InteractionResult;").instructions.add(new InsnNode(RETURN));
        assertEquals(1, apply(impl).bridges);
        MethodNode bridge = findDeclared(impl, "interact", args + "Lnet/minecraft/world/ItemInteractionResult;");
        assertNotNull(bridge);
        assertNotNull(find(bridge, MIGRATE + "Round9Compat", "itemResult"));

        // a lambda: the metafactory's types and the handle move to a generated adapter
        ClassNode c = cls("test/Mod", "java/lang/Object");
        method(c, ACC_PRIVATE | ACC_STATIC, "lambda$fill$0", args + "Lnet/minecraft/world/InteractionResult;").instructions.add(new InsnNode(RETURN));
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "make", "()L" + cauldron + ";");
        org.objectweb.asm.Handle bsm = new org.objectweb.asm.Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;"
                        + "Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        org.objectweb.asm.Type sam = org.objectweb.asm.Type.getMethodType(args + "Lnet/minecraft/world/InteractionResult;");
        m.instructions.add(new org.objectweb.asm.tree.InvokeDynamicInsnNode("interact", "()L" + cauldron + ";", bsm, sam,
                new org.objectweb.asm.Handle(H_INVOKESTATIC, "test/Mod", "lambda$fill$0", sam.getDescriptor(), false), sam));
        m.instructions.add(new InsnNode(ARETURN));
        apply(c);
        org.objectweb.asm.tree.InvokeDynamicInsnNode indy = null;
        for (AbstractInsnNode in : m.instructions) if (in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode d) indy = d;
        assertNotNull(indy);
        assertTrue(((org.objectweb.asm.Type) indy.bsmArgs[0]).getDescriptor().endsWith(")Lnet/minecraft/world/ItemInteractionResult;"));
        org.objectweb.asm.Handle adapted = (org.objectweb.asm.Handle) indy.bsmArgs[1];
        assertTrue(adapted.getDesc().endsWith(")Lnet/minecraft/world/ItemInteractionResult;"));
        MethodNode tramp = findDeclared(c, adapted.getName(), adapted.getDesc());
        assertNotNull(tramp);
        assertNotNull(find(tramp, MIGRATE + "Round9Compat", "itemResult"));
    }

    /**
     * A composite loot entry (LibX's "all" entry): {@code createSerializer(AllEntry::new)} with a constructor reference taking the 1.20.1 arrays. The
     * reference is adapted to the list signature and the factory goes to the layer's serializer.
     */
    @Test
    void compositeEntryConstructorReferenceTakesListsAndItsSerializerIsTheLayers() {
        String e = "net/minecraft/world/level/storage/loot/entries/";
        String ctor = e + "CompositeEntryBase$CompositeEntryConstructor";
        String arrays = "([L" + e + "LootPoolEntryContainer;[Lnet/minecraft/world/level/storage/loot/predicates/LootItemCondition;)";
        ClassNode c = cls("test/AllEntry", e + "CompositeEntryBase");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "serializer", "()Ljava/lang/Object;");
        org.objectweb.asm.Handle bsm = new org.objectweb.asm.Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;"
                        + "Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        m.instructions.add(new org.objectweb.asm.tree.InvokeDynamicInsnNode("create", "()L" + ctor + ";", bsm,
                org.objectweb.asm.Type.getMethodType(arrays + "L" + e + "CompositeEntryBase;"),
                new org.objectweb.asm.Handle(H_NEWINVOKESPECIAL, "test/AllEntry", "<init>", arrays + "V", false),
                org.objectweb.asm.Type.getMethodType(arrays + "Ltest/AllEntry;")));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, e + "CompositeEntryBase", "createSerializer",
                "(L" + ctor + ";)Lorg/kylepitcock/legacyconnector/v1_20_1/migrate/LegacyLootEntrySerializer;", false));
        m.instructions.add(new InsnNode(ARETURN));
        apply(c);
        org.objectweb.asm.tree.InvokeDynamicInsnNode indy = null;
        for (AbstractInsnNode in : m.instructions) if (in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode d) indy = d;
        assertNotNull(indy);
        assertEquals("(Ljava/util/List;Ljava/util/List;)L" + e + "CompositeEntryBase;", ((org.objectweb.asm.Type) indy.bsmArgs[0]).getDescriptor());
        org.objectweb.asm.Handle adapted = (org.objectweb.asm.Handle) indy.bsmArgs[1];
        MethodNode tramp = findDeclared(c, adapted.getName(), adapted.getDesc());
        assertNotNull(tramp);
        assertNotNull(find(tramp, MIGRATE + "LootCompat", "entryArray"));
        assertNotNull(find(tramp, MIGRATE + "LootCompat", "conditionArray"));
        assertNotNull(find(m, MIGRATE + "LootCompat", "compositeSerializer"));
    }

    /** Datafixer Upper 6's {@code buildOptimized(types, executor)} (Steam 'n' Rails' own fixer): 8 builds a result; the helper optimises and returns the fixer. */
    @Test
    void buildOptimizedGoesToTheHelper() {
        String b = "com/mojang/datafixers/DataFixerBuilder";
        ClassNode c = cls("test/Fixers", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "make", "(L" + b + ";Ljava/util/Set;Ljava/util/concurrent/Executor;)Lcom/mojang/datafixers/DataFixer;");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new VarInsnNode(ALOAD, 2));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, b, "buildOptimized", "(Ljava/util/Set;Ljava/util/concurrent/Executor;)Lcom/mojang/datafixers/DataFixer;", false));
        m.instructions.add(new InsnNode(ARETURN));
        assertEquals(1, apply(c).calls);
        MethodInsnNode call = find(m, MIGRATE + "MiscCompat", "buildOptimized");
        assertNotNull(call);
        assertEquals("(L" + b + ";Ljava/util/Set;Ljava/util/concurrent/Executor;)Lcom/mojang/datafixers/DataFixer;", call.desc);
    }

    @Test
    void paddingConstantsAndElementConstructorGoToHelpers() {
        String dvf = "com/mojang/blaze3d/vertex/DefaultVertexFormat";
        String vfe = "com/mojang/blaze3d/vertex/VertexFormatElement";
        String usage = vfe + "$Usage";
        ClassNode c = cls("test/Mod", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "make", "()L" + vfe + ";");
        m.instructions.add(new FieldInsnNode(GETSTATIC, dvf, "ELEMENT_PADDING", "L" + vfe + ";"));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new TypeInsnNode(NEW, vfe));
        m.instructions.add(new InsnNode(DUP));
        m.instructions.add(new InsnNode(ICONST_0));
        m.instructions.add(new FieldInsnNode(GETSTATIC, vfe + "$Type", "BYTE", "L" + vfe + "$Type;"));
        m.instructions.add(new FieldInsnNode(GETSTATIC, usage, "PADDING", "L" + usage + ";"));
        m.instructions.add(new InsnNode(ICONST_1));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, vfe, "<init>", "(IL" + vfe + "$Type;L" + usage + ";I)V", false));
        m.instructions.add(new InsnNode(ARETURN));
        Mc1201Migration.Counts counts = apply(c);
        assertEquals(1, counts.constructors);
        assertEquals(2, counts.fields);
        assertNotNull(find(m, MIGRATE + "Round10ClientCompat", "elementPadding"));
        assertNotNull(find(m, MIGRATE + "Round10ClientCompat", "usagePadding"));
        assertNotNull(find(m, MIGRATE + "Round10ClientCompat", "newElement"));
    }

    @Test
    void networkRegistryAbsentChannelDataFieldAndPackCreateAreRewritten() {
        String registry = "legacyconnector/v1_20_1/net/minecraftforge/network/NetworkRegistry";
        String channelData = "legacyconnector/v1_20_1/net/minecraftforge/network/ServerStatusPing$ChannelData";
        ClassNode c = cls("test/Mod", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "absent", "()Ljava/lang/String;");
        m.instructions.add(new FieldInsnNode(GETSTATIC, registry, "ABSENT", "L" + channelData + ";"));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, channelData, "version", "()Ljava/lang/String;", false));
        m.instructions.add(new InsnNode(ARETURN));
        assertEquals(1, apply(c).fields);
        FieldInsnNode f = null;
        for (AbstractInsnNode in : m.instructions) if (in instanceof FieldInsnNode fi) f = fi;
        assertNotNull(f);
        assertEquals("ABSENT_DATA", f.name);
        assertEquals("L" + channelData + ";", f.desc);

        // a read of the String field of older builds stays
        ClassNode old = cls("test/Old", "java/lang/Object");
        MethodNode om = method(old, ACC_PUBLIC | ACC_STATIC, "absent", "()Ljava/lang/String;");
        om.instructions.add(new FieldInsnNode(GETSTATIC, registry, "ABSENT", "Ljava/lang/String;"));
        om.instructions.add(new InsnNode(ARETURN));
        assertEquals(0, apply(old).fields);
    }

    @Test
    void packCreateRecipeGhostMapRenderAndModelBakerCallsGoToHelpers() {
        String pack = "net/minecraft/server/packs/repository/Pack";
        String supplier = MIGRATE + "LegacyResourcesSupplier";
        ClassNode c = cls("test/Mod", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "make", "(Ljava/lang/String;Lnet/minecraft/network/chat/Component;L" + supplier + ";L" + pack + "$Metadata;)L" + pack + ";");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new InsnNode(ICONST_1));
        m.instructions.add(new VarInsnNode(ALOAD, 2));
        m.instructions.add(new VarInsnNode(ALOAD, 3));
        m.instructions.add(new FieldInsnNode(GETSTATIC, "net/minecraft/server/packs/PackType", "SERVER_DATA", "Lnet/minecraft/server/packs/PackType;"));
        m.instructions.add(new FieldInsnNode(GETSTATIC, pack + "$Position", "TOP", "L" + pack + "$Position;"));
        m.instructions.add(new InsnNode(ICONST_0));
        m.instructions.add(new FieldInsnNode(GETSTATIC, pack + "Source", "DEFAULT", "L" + pack + "Source;"));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, pack, "create", "(Ljava/lang/String;Lnet/minecraft/network/chat/Component;ZL" + supplier + ";L" + pack
                + "$Metadata;Lnet/minecraft/server/packs/PackType;L" + pack + "$Position;ZL" + pack + "Source;)L" + pack + ";", false));
        m.instructions.add(new InsnNode(ARETURN));
        apply(c);
        assertNotNull(find(m, MIGRATE + "RoundCompat", "createPack"));

        ClassNode d = cls("test/Maps", "java/lang/Object");
        String renderer = "net/minecraft/client/gui/MapRenderer";
        MethodNode r = method(d, ACC_PUBLIC | ACC_STATIC, "draw", "(L" + renderer + ";Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IL"
                + "net/minecraft/world/level/saveddata/maps/MapItemSavedData;ZI)V");
        r.instructions.add(new VarInsnNode(ALOAD, 0));
        r.instructions.add(new VarInsnNode(ALOAD, 1));
        r.instructions.add(new VarInsnNode(ALOAD, 2));
        r.instructions.add(new VarInsnNode(ILOAD, 3));
        r.instructions.add(new VarInsnNode(ALOAD, 4));
        r.instructions.add(new VarInsnNode(ILOAD, 5));
        r.instructions.add(new VarInsnNode(ILOAD, 6));
        r.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, renderer, "render", "(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IL"
                + "net/minecraft/world/level/saveddata/maps/MapItemSavedData;ZI)V", false));
        r.instructions.add(new InsnNode(RETURN));
        apply(d);
        assertNotNull(find(r, MIGRATE + "Round10ClientCompat", "mapRender"));
    }

    @Test
    void mapSkullAndStemCallsGoToHelpers() {
        String data = "net/minecraft/world/level/saveddata/maps/MapItemSavedData";
        String skull = "net/minecraft/world/level/block/entity/SkullBlockEntity";
        String block = "net/minecraft/world/level/block/Block";
        ClassNode c = cls("test/Mod", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "go", "(L" + CT + ";L" + skull + ";L" + block + ";Lnet/minecraft/world/level/Level;L" + data + ";)V");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, data, "load", "(L" + CT + ";)L" + data + ";", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, skull, "getOwnerProfile", "()Lcom/mojang/authlib/GameProfile;", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new VarInsnNode(ALOAD, 2));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, block, "getStem", "()Lnet/minecraft/world/level/block/StemBlock;", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new VarInsnNode(ALOAD, 3));
        m.instructions.add(new org.objectweb.asm.tree.LdcInsnNode("map_3"));
        m.instructions.add(new VarInsnNode(ALOAD, 4));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "net/minecraft/world/level/Level", "setMapData", "(Ljava/lang/String;L" + data + ";)V", false));
        m.instructions.add(new InsnNode(RETURN));
        assertEquals(4, apply(c).calls);
        assertNotNull(find(m, MIGRATE + "Round10Compat", "mapLoad"));
        assertNotNull(find(m, MIGRATE + "Round10Compat", "skullOwner"));
        assertNotNull(find(m, MIGRATE + "Round10Compat", "stemOf"));
        assertNotNull(find(m, MIGRATE + "Round10Compat", "setMapData"));
    }

    @Test
    void melonBlockAndEnchantmentSubclassesAreRenamedToStandIns() {
        // class renames are applied by the remapper before the migration: the table must name stand-ins that exist
        Mc1201Tables t = Mc1201Tables.get();
        assertEquals(MIGRATE + "LegacyMelonBlock", t.classes.get("net/minecraft/world/level/block/MelonBlock"));
        assertEquals(MIGRATE + "LegacyDigDurabilityEnchantment", t.classes.get("net/minecraft/world/item/enchantment/DigDurabilityEnchantment"));
        assertEquals(MIGRATE + "LegacyArrowPiercingEnchantment", t.classes.get("net/minecraft/world/item/enchantment/ArrowPiercingEnchantment"));
    }

    @Test
    void combatEnchantmentSlotTextureAndBannerCallsGoToHelpers() {
        String block = "net/minecraft/world/level/BlockAndTintGetter";
        ClassNode c = cls("test/Mod", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "go", "(L" + block + ";)F");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKEINTERFACE, block, "getModelDataManager", "()Lnet/neoforged/neoforge/client/model/data/ModelDataManager;", true));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new FieldInsnNode(GETSTATIC, "net/minecraft/world/inventory/InventoryMenu", "TEXTURE_EMPTY_SLOTS", "[Lnet/minecraft/resources/ResourceLocation;"));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(FCONST_1));
        m.instructions.add(new InsnNode(FCONST_1));
        m.instructions.add(new InsnNode(FCONST_1));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "net/minecraft/world/damagesource/CombatRules", "getDamageAfterAbsorb", "(FFF)F", false));
        m.instructions.add(new InsnNode(FRETURN));
        Mc1201Migration.Counts counts = apply(c);
        assertEquals(2, counts.calls);
        assertEquals(1, counts.fields);
        assertNotNull(find(m, MIGRATE + "Round10Compat", "modelDataManager"));
        assertNotNull(find(m, MIGRATE + "Round10Compat", "emptySlotTextures"));
        assertNotNull(find(m, MIGRATE + "Round10Compat", "damageAfterAbsorb"));
    }

    @Test
    void toastIdFieldIsRenamedThroughThe1201ClassName() {
        // the members table is keyed by the 1.20.1 name of the owner (SystemToastIds), the class rename happens elsewhere
        assertEquals("PERIODIC_NOTIFICATION", Mc1201Tables.get().renamedMember(
                "net/minecraft/client/gui/components/toasts/SystemToast$SystemToastIds", "TUTORIAL_HINT", ":Lnet/minecraft/client/gui/components/toasts/SystemToast$SystemToastId;"));
    }

    /** Gap round 11: static calls, instance calls and reads of changed fields reach their helpers. */
    @Test
    void round11RowsReachTheirHelpers() {
        String lootDir = "net/minecraft/world/level/storage/loot/";
        ClassNode c = cls("test/Round11", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC, "run", "(L" + lootDir + "entries/LootItem;Lnet/minecraft/client/gui/components/EditBox;)V");
        m.instructions.add(new InsnNode(ICONST_1));
        m.instructions.add(new InsnNode(ICONST_2));
        m.instructions.add(new InsnNode(ICONST_3));
        m.instructions.add(new InsnNode(ICONST_4));
        m.instructions.add(new InsnNode(ICONST_5));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "net/minecraft/server/level/ChunkMap", "isChunkInRange", "(IIIII)Z", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(GETFIELD, lootDir + "entries/LootItem", "item", "Lnet/minecraft/world/item/Item;"));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(GETFIELD, lootDir + "entries/LootItem", "conditions", "[L" + lootDir + "predicates/LootItemCondition;"));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new InsnNode(ICONST_0));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "net/minecraft/client/gui/components/EditBox", "moveCursorTo", "(I)V", false));
        m.instructions.add(new InsnNode(RETURN));
        Mc1201Migration.Counts counts = apply(c);
        assertEquals(2, counts.fields);
        assertEquals(2, counts.calls);
        assertNotNull(find(m, MIGRATE + "Round11Compat", "isChunkInRange"));
        assertNotNull(find(m, MIGRATE + "Round11Compat", "lootItemItem"));
        assertNotNull(find(m, MIGRATE + "Round11Compat", "entryConditions"));
        assertNotNull(find(m, MIGRATE + "Round11ClientCompat", "moveCursorTo"));
    }

    @Test
    void round11LootingClassesAreRenamed() {
        assertEquals("net/minecraft/world/level/storage/loot/functions/EnchantedCountIncreaseFunction",
                Mc1201Tables.get().classes.get("net/minecraft/world/level/storage/loot/functions/LootingEnchantFunction"));
    }

    /** Gap round 11: a subclass of MobEffectInstance calling the 5-argument super constructor keeps its call and gets a holder for the effect. */
    @Test
    void mobEffectInstanceSuperConstructorTakesAHolder() {
        String eff = "net/minecraft/world/effect/MobEffectInstance";
        ClassNode c = cls("test/MyEffect", eff);
        MethodNode m = method(c, ACC_PUBLIC, "<init>", "(Lnet/minecraft/world/effect/MobEffect;)V");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new InsnNode(ICONST_1));
        m.instructions.add(new InsnNode(ICONST_0));
        m.instructions.add(new InsnNode(ICONST_0));
        m.instructions.add(new InsnNode(ICONST_1));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, eff, "<init>", "(Lnet/minecraft/world/effect/MobEffect;IIZZ)V", false));
        m.instructions.add(new InsnNode(RETURN));
        apply(c);
        MethodInsnNode call = null;
        for (var in : m.instructions) if (in instanceof MethodInsnNode mi && mi.name.equals("<init>")) call = mi;
        assertNotNull(call);
        assertEquals(INVOKESPECIAL, call.getOpcode());
        assertEquals("(Lnet/minecraft/core/Holder;IIZZ)V", call.desc);
        assertNotNull(find(m, MIGRATE + "HolderCompat", "holder"));
    }

    /** An entity subclass writing and reading 1.20.1's maxUpStep field (made public by an access transformer) goes through the step height helpers. */
    @Test
    void maxUpStepFieldOfAnEntitySubclassGoesThroughTheStepHeightHelpers() {
        ClassNode c = cls("test/MyMob", "net/minecraft/world/entity/PathfinderMob");
        MethodNode m = method(c, ACC_PUBLIC, "step", "()F");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new LdcInsnNode(1.2f));
        m.instructions.add(new FieldInsnNode(PUTFIELD, "test/MyMob", "maxUpStep", "F"));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new FieldInsnNode(GETFIELD, "test/MyMob", "maxUpStep", "F"));
        m.instructions.add(new InsnNode(FRETURN));
        apply(c);
        assertNotNull(find(m, MIGRATE + "EntityCompat", "setMaxUpStep"));
        assertNotNull(find(m, MIGRATE + "EntityCompat", "maxUpStep"));
        for (var in : m.instructions) assertFalse(in instanceof FieldInsnNode f && f.name.equals("maxUpStep"), "field access left");
    }

    /** 1.20.1's LevelRenderer.renderChunksInFrustum goes through the visible-section helper, and RenderChunk.getCompiledChunk is RenderSection.getCompiled. */
    @Test
    void renderChunksInFrustumAndGetCompiledChunkReachTheir121Forms() {
        String section = "net/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection";
        ClassNode c = cls("test/Handler", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC, "draw", "(Lnet/minecraft/client/renderer/LevelRenderer;L" + section + ";)V");
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new FieldInsnNode(GETFIELD, "net/minecraft/client/renderer/LevelRenderer", "renderChunksInFrustum", "Lit/unimi/dsi/fastutil/objects/ObjectArrayList;"));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new VarInsnNode(ALOAD, 2));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, section, "getCompiledChunk", "()Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$CompiledSection;", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        apply(c);
        assertNotNull(find(m, MIGRATE + "ClientRenderChunkInfo1201", "inFrustum"));
        assertNotNull(find(m, section, "getCompiled"));
        for (var in : m.instructions) assertFalse(in instanceof FieldInsnNode f && f.name.equals("renderChunksInFrustum"), "field access left");
    }

    /** Forge's three-argument RecipeSerializer.fromJson(id, json, context) goes to the recipe helper with the context (1.21.1 has no such method). */
    @Test
    void recipeSerializerFromJsonWithContextGoesToTheRecipeHelper() {
        String serializer = "net/minecraft/world/item/crafting/RecipeSerializer";
        String desc = "(Lnet/minecraft/resources/ResourceLocation;Lcom/google/gson/JsonObject;Lnet/neoforged/neoforge/common/conditions/ICondition$IContext;)Lnet/minecraft/world/item/crafting/Recipe;";
        ClassNode c = cls("test/Reader", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC, "read", "(L" + serializer + ";)V");
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new MethodInsnNode(INVOKEINTERFACE, serializer, "fromJson", desc, true));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        apply(c);
        MethodInsnNode call = find(m, MIGRATE + "RecipeCompat", "fromJson");
        assertNotNull(call);
        assertEquals("(L" + serializer + ";" + desc.substring(1), call.desc);
    }

    /** A codec subclass's DFU 6 super(name, codec) keeps its super call and gets the lenient flag (true: DFU 6 answered empty for an invalid value), as does a plain new. */
    @Test
    void optionalFieldCodecSuperConstructorGetsTheLenientFlag() {
        String codec = "com/mojang/serialization/codecs/OptionalFieldCodec";
        String old = "(Ljava/lang/String;Lcom/mojang/serialization/Codec;)V";
        ClassNode c = cls("test/NullableFieldCodec", codec);
        MethodNode m = method(c, ACC_PUBLIC, "<init>", old);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new VarInsnNode(ALOAD, 2));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, codec, "<init>", old, false));
        m.instructions.add(new InsnNode(RETURN));
        apply(c);
        MethodInsnNode call = null;
        for (var in : m.instructions) if (in instanceof MethodInsnNode mi && mi.name.equals("<init>")) call = mi;
        assertNotNull(call);
        assertEquals(INVOKESPECIAL, call.getOpcode());
        assertEquals(codec, call.owner);
        assertEquals("(Ljava/lang/String;Lcom/mojang/serialization/Codec;Z)V", call.desc);
        assertEquals(ICONST_1, call.getPrevious().getOpcode());
    }

    /** Gap round 12: calls of methods that lost or gained a parameter, and the TagType implementations of a mod, reach the 1.21.1 shapes. */
    @Test
    void round12RowsReachTheirHelpers() {
        String entity = "net/minecraft/world/entity/Entity";
        String living = "net/minecraft/world/entity/LivingEntity";
        String tagType = "net/minecraft/nbt/TagType";
        String editBox = "net/minecraft/client/gui/components/EditBox";
        ClassNode c = cls("test/Round12", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC, "run", "(L" + entity + ";L" + living + ";L" + editBox + ";L" + tagType + ";Ljava/io/DataInput;)V");
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new VarInsnNode(ALOAD, 2));
        m.instructions.add(new VarInsnNode(ALOAD, 3));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, entity, "doEnchantDamageEffects", "(L" + living + ";L" + entity + ";)V", false));
        m.instructions.add(new VarInsnNode(ALOAD, 3));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, editBox, "moveCursorToEnd", "()V", false));
        m.instructions.add(new VarInsnNode(ALOAD, 4));
        m.instructions.add(new VarInsnNode(ALOAD, 5));
        m.instructions.add(new MethodInsnNode(INVOKEINTERFACE, tagType, "skip", "(Ljava/io/DataInput;)V", true));
        m.instructions.add(new InsnNode(RETURN));
        apply(c);
        assertNotNull(find(m, MIGRATE + "Round12Compat", "doEnchantDamageEffects"));
        assertNotNull(find(m, MIGRATE + "Round12ClientCompat", "moveCursorToEnd"));
        assertNotNull(find(m, MIGRATE + "Round12Compat", "tagSkipAll"));

        // an implementation of TagType keeps its old methods and gets the 1.21.1 ones, which call them
        ClassNode impl = cls("test/MyTagType", "java/lang/Object");
        impl.interfaces.add(tagType);
        MethodNode skip = method(impl, ACC_PUBLIC, "skip", "(Ljava/io/DataInput;)V");
        skip.instructions.add(new InsnNode(RETURN));
        assertEquals(1, apply(impl).bridges);
        MethodNode bridge = findDeclared(impl, "skip", "(Ljava/io/DataInput;Lnet/minecraft/nbt/NbtAccounter;)V");
        assertNotNull(bridge);
        assertNotNull(find(bridge, "test/MyTagType", "skip"));
    }

    /** Client verification of rounds 11/12: a Mob subclass bridges getDefaultLootTable (Mob.getLootTable is final), RenderBuffers.fixedBuffers reads reach the view. */
    @Test
    void mobLootTableBridgeAndFixedBuffersView() {
        ClassNode mob = cls("test/MyMob", "net/minecraft/world/entity/Mob");
        MethodNode lt = method(mob, ACC_PUBLIC, "getLootTable", "()Lnet/minecraft/resources/ResourceLocation;");
        lt.instructions.add(new InsnNode(ACONST_NULL));
        lt.instructions.add(new InsnNode(ARETURN));
        apply(mob);
        assertNotNull(findDeclared(mob, "getDefaultLootTable", "()Lnet/minecraft/resources/ResourceKey;"));
        assertNull(findDeclared(mob, "getLootTable", "()Lnet/minecraft/resources/ResourceKey;"));

        String rb = "net/minecraft/client/renderer/RenderBuffers";
        ClassNode c = cls("test/UsesBuffers", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC, "run", "(L" + rb + ";)V");
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new FieldInsnNode(GETFIELD, rb, "fixedBuffers", "Ljava/util/SortedMap;"));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        apply(c);
        assertNotNull(find(m, MIGRATE + "FixedBuffersView", "of"));
    }

    /**
     * Member audit 2026-12-15: an entity's 1.20.1 {@code onChangedBlock(pos)} override is bridged from 1.21.1's {@code onChangedBlock(level, pos)}, and its
     * {@code super.onChangedBlock(pos)} stays a super call, now of the 1.21.1 method with the entity's server level in front.
     */
    @Test
    void onChangedBlockOverrideIsBridgedAndItsSuperCallGetsTheLevel() {
        String living = "net/minecraft/world/entity/LivingEntity";
        String pos = "Lnet/minecraft/core/BlockPos;";
        String newDesc = "(Lnet/minecraft/server/level/ServerLevel;" + pos + ")V";
        ClassNode c = cls("test/MyEnderman", "net/minecraft/world/entity/monster/EnderMan");
        MethodNode m = method(c, ACC_PUBLIC, "onChangedBlock", "(" + pos + ")V");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, "net/minecraft/world/entity/monster/EnderMan", "onChangedBlock", "(" + pos + ")V", false));
        m.instructions.add(new InsnNode(RETURN));
        apply(c);
        assertNotNull(findDeclared(c, "onChangedBlock", newDesc), "bridge from the 1.21.1 method");
        MethodInsnNode superCall = null;
        for (var in : m.instructions) {
            if (in instanceof MethodInsnNode call && call.getOpcode() == INVOKESPECIAL) superCall = call;
        }
        assertNotNull(superCall);
        assertEquals(newDesc, superCall.desc);
        assertNotNull(find(m, MIGRATE + "Round12Compat", "serverLevel"));
    }

    /** Member audit 2026-12-15: the 1.20.1 lootTable field of a chest minecart read through a mod subclass goes to the helper (1.21.1 keeps a key). */
    @Test
    void minecartLootTableFieldReadThroughASubclassGoesToTheHelper() {
        ClassNode cart = cls("test/MyCart", "net/minecraft/world/entity/vehicle/AbstractMinecartContainer");
        ClassNode user = cls("test/CartUser", "java/lang/Object");
        MethodNode m = method(user, ACC_PUBLIC, "run", "(Ltest/MyCart;)Ljava/lang/Object;");
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new FieldInsnNode(GETFIELD, "test/MyCart", "lootTable", "Lnet/minecraft/resources/ResourceLocation;"));
        m.instructions.add(new InsnNode(ARETURN));
        apply(cart, user);
        assertNotNull(find(m, MIGRATE + "Members1201Compat", "containerLootTable"));
    }

    @Test
    void migratedClassesStillVerify() {
        ClassNode c = cls("test/MyBE", BE);
        MethodNode load = method(c, ACC_PUBLIC, "load", "(L" + CT + ";)V");
        load.instructions.add(new InsnNode(RETURN));
        load.maxStack = 2;
        load.maxLocals = 2;
        apply(c);
        verify(c);
    }

    @Test
    void palladiumEnergyBeamSyntheticEntityRegistrationUsesReplacementHelper() {
        String clientLevel = "net/minecraft/client/multiplayer/ClientLevel";
        String entity = "net/minecraft/world/entity/Entity";
        ClassNode effect = cls("net/threetag/palladium/entity/effect/EnergyBeamEffect", "java/lang/Object");
        MethodNode start = method(effect, ACC_PUBLIC | ACC_STATIC, "registerLocalEffect",
                "(L" + clientLevel + ";L" + entity + ";)V");
        start.instructions.add(new VarInsnNode(ALOAD, 0));
        start.instructions.add(new InsnNode(ICONST_0));
        start.instructions.add(new VarInsnNode(ALOAD, 1));
        start.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, clientLevel, "putNonPlayerEntity",
                "(IL" + entity + ";)V", false));
        start.instructions.add(new InsnNode(RETURN));

        Mc1201Migration.Counts counts = apply(effect);
        assertEquals(1, counts.calls);
        MethodInsnNode rewritten = find(start, MIGRATE + "MiddleClientCompat", "putNonPlayerEntity");
        assertNotNull(rewritten, "the Palladium call must enter the ID-replacement helper");
        assertEquals(INVOKESTATIC, rewritten.getOpcode());
        assertEquals("(L" + clientLevel + ";IL" + entity + ";)V", rewritten.desc);
        verify(effect);
    }

    /** Curios 5 still called the overrides by slot name; Curios 9 only knows the SlotContext ones. */
    @Test
    void curioOverridesBySlotNameAreReachedFromTheSlotContextMethods() {
        String item = "top/theillusivec4/curios/api/type/capability/ICurioItem";
        String context = "Ltop/theillusivec4/curios/api/SlotContext;";
        String living = "Lnet/minecraft/world/entity/LivingEntity;";
        ClassNode c = cls("test/OldRing", "net/minecraft/world/item/Item");
        c.interfaces.add(item);
        method(c, ACC_PUBLIC, "curioTick", "(Ljava/lang/String;I" + living + "L" + STACK + ";)V").instructions.add(new InsnNode(RETURN));
        MethodNode can = method(c, ACC_PUBLIC, "canEquip", "(Ljava/lang/String;" + living + "L" + STACK + ";)Z");
        can.instructions.add(new InsnNode(ICONST_1));
        can.instructions.add(new InsnNode(IRETURN));
        MethodNode tooltip = method(c, ACC_PUBLIC, "getAttributesTooltip", "(Ljava/util/List;L" + STACK + ";)Ljava/util/List;");
        tooltip.instructions.add(new VarInsnNode(ALOAD, 1));
        tooltip.instructions.add(new InsnNode(ARETURN));

        assertEquals(3, apply(c).bridges);
        MethodNode tick = findDeclared(c, "curioTick", "(" + context + "L" + STACK + ";)V");
        assertNotNull(tick);
        for (String helper : new String[] {"slotId", "slotIndex", "wearer"}) assertNotNull(find(tick, MIGRATE + "CuriosCompat", helper), helper);
        assertNotNull(findDeclared(c, "canEquip", "(" + context + "L" + STACK + ";)Z"));
        assertNotNull(findDeclared(c, "getAttributesTooltip", "(Ljava/util/List;Lnet/minecraft/world/item/Item$TooltipContext;L" + STACK + ";)Ljava/util/List;"));
        verify(c);
    }

    /** GeckoLib 4.9 hands the animation state to the molang hook: the animatable of a 4.8 override is read from it. */
    @Test
    void molangHookReadsTheAnimatableFromTheState() {
        String model = "software/bernie/geckolib/model/GeoModel";
        String animatable = "software/bernie/geckolib/animatable/GeoAnimatable";
        String state = "software/bernie/geckolib/animation/AnimationState";
        ClassNode c = cls("test/OldModel", model);
        MethodNode old = method(c, ACC_PUBLIC, "applyMolangQueries", "(L" + animatable + ";D)V");
        old.instructions.add(new VarInsnNode(ALOAD, 0));
        old.instructions.add(new VarInsnNode(ALOAD, 1));
        old.instructions.add(new VarInsnNode(DLOAD, 2));
        old.instructions.add(new MethodInsnNode(INVOKESPECIAL, model, "applyMolangQueries", "(L" + animatable + ";D)V", false));
        old.instructions.add(new InsnNode(RETURN));

        assertEquals(1, apply(c).bridges);
        MethodNode bridge = findDeclared(c, "applyMolangQueries", "(L" + state + ";D)V");
        assertNotNull(bridge);
        MethodInsnNode getter = find(bridge, state, "getAnimatable");
        assertNotNull(getter);
        assertEquals("()L" + animatable + ";", getter.desc);
        assertNull(find(old, model, "applyMolangQueries"), "4.9 has no method of the old shape to call");
        assertNotNull(find(old, MIGRATE + "GeckoCompat", "baseQueries"));
        verify(c);
    }

    /** A 4.8 override's super call gets the partial tick 4.9 added from the animation state. */
    @Test
    void superHandleAnimationsTakesThePartialTickFromTheState() {
        String model = "software/bernie/geckolib/model/GeoModel";
        String state = "software/bernie/geckolib/animation/AnimationState";
        String args = "Lsoftware/bernie/geckolib/animatable/GeoAnimatable;JL" + state + ";";
        ClassNode c = cls("test/OldAnimatedModel", model);
        MethodNode old = method(c, ACC_PUBLIC, "handleAnimations", "(" + args + ")V");
        old.maxLocals = 5;
        old.instructions.add(new VarInsnNode(ALOAD, 0));
        old.instructions.add(new VarInsnNode(ALOAD, 1));
        old.instructions.add(new VarInsnNode(LLOAD, 2));
        old.instructions.add(new VarInsnNode(ALOAD, 4));
        old.instructions.add(new MethodInsnNode(INVOKESPECIAL, model, "handleAnimations", "(" + args + ")V", false));
        old.instructions.add(new InsnNode(RETURN));
        apply(c);
        assertEquals("(" + args + "F)V", find(old, model, "handleAnimations").desc);
        assertNotNull(find(old, state, "getPartialTick"));
        verify(c);
    }

    /** A mod's own data ticket has no codec: the layer makes one from its encode and decode, reached through an interface. */
    @Test
    void ownDataTicketAnswersWithACodec() {
        String buffer = "Lnet/minecraft/network/FriendlyByteBuf;";
        ClassNode c = cls("test/OldTicket", "software/bernie/geckolib/constant/dataticket/SerializableDataTicket");
        method(c, ACC_PUBLIC, "encode", "(Ljava/lang/Object;" + buffer + ")V").instructions.add(new InsnNode(RETURN));
        MethodNode decode = method(c, ACC_PUBLIC, "decode", "(" + buffer + ")Ljava/lang/Object;");
        decode.instructions.add(new InsnNode(ACONST_NULL));
        decode.instructions.add(new InsnNode(ARETURN));

        assertEquals(1, apply(c).bridges);
        assertTrue(c.interfaces.contains(MIGRATE + "GeckoTicket"));
        MethodNode codec = findDeclared(c, "streamCodec", "()Lnet/minecraft/network/codec/StreamCodec;");
        assertNotNull(codec);
        assertNotNull(find(codec, MIGRATE + "GeckoCompat", "ticketCodec"));
        verify(c);
    }

    /** The armor layer's protected buffer hook is called through an interface, so it becomes public; curioAnimate only gets its marker. */
    @Test
    void oldHooksWithoutACounterpartAreReachedThroughAnInterface() {
        String hook = "(Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/RenderType;Lnet/minecraft/resources/ResourceLocation;Z)Lcom/mojang/blaze3d/vertex/VertexConsumer;";
        ClassNode layer = cls("test/OldArmorLayer", "software/bernie/geckolib/renderer/layer/ItemArmorGeoLayer");
        MethodNode buffer = method(layer, ACC_PROTECTED, "getArmorBuffer", hook);
        buffer.instructions.add(new InsnNode(ACONST_NULL));
        buffer.instructions.add(new InsnNode(ARETURN));
        assertEquals(1, apply(layer).bridges);
        assertEquals(ACC_PUBLIC, buffer.access);
        assertTrue(layer.interfaces.contains(MIGRATE + "GeckoArmorBuffer"));
        assertTrue(layer.methods.stream().anyMatch(m -> m.name.equals("getVanillaArmorBuffer")));
        verify(layer);

        ClassNode curio = cls("test/OldCurio", "net/minecraft/world/item/Item");
        curio.interfaces.add("top/theillusivec4/curios/api/type/capability/ICurioItem");
        method(curio, ACC_PUBLIC, "curioAnimate", "(Ljava/lang/String;ILnet/minecraft/world/entity/LivingEntity;L" + STACK + ";)V").instructions.add(new InsnNode(RETURN));
        assertEquals(1, apply(curio).bridges);
        assertTrue(curio.interfaces.contains(MIGRATE + "CurioItemAnimated"));
        assertEquals(1, curio.methods.size());
    }

    private static void verify(ClassNode c) {
        // structural check only (frames are not required for these straight-line methods at class version 17 when no branch exists)
        ClassWriter w = new ClassWriter(0);
        c.accept(w);
        assertTrue(w.toByteArray().length > 0);
        new ClassReader(w.toByteArray()).accept(new ClassNode(), 0);
    }

    /** Issue 302: ClientboundSetEntityMotionPacket.getXa/Ya/Za returned the int field in 1.20.1 and a double in 1.21.1; the rows apply inside mixin classes too. */
    @Test
    void motionPacketGettersAreRewrittenInsideAMixinClass() {
        String packet = "net/minecraft/network/protocol/game/ClientboundSetEntityMotionPacket";
        ClassNode c = cls("test/mixin/ListenerMixin", "java/lang/Object");
        c.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", false);
        MethodNode m = method(c, ACC_PUBLIC, "handle", "(L" + packet + ";)V");
        for (String g : new String[] {"getXa", "getYa", "getZa"}) {
            m.instructions.add(new VarInsnNode(ALOAD, 1));
            m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, packet, g, "()I", false));
            m.instructions.add(new InsnNode(POP));
        }
        m.instructions.add(new InsnNode(RETURN));
        assertEquals(3, apply(c).total());
        for (String[] pair : new String[][] {{"getXa", "motionXa"}, {"getYa", "motionYa"}, {"getZa", "motionZa"}}) {
            assertNull(find(m, packet, pair[0]), pair[0] + " is gone");
            MethodInsnNode h = find(m, MIGRATE + "GapCompat", pair[1]);
            assertNotNull(h, pair[1]);
            assertEquals(INVOKESTATIC, h.getOpcode());
            assertEquals("(L" + packet + ";)I", h.desc);
        }
    }

    /** {@code NbtIo.parseCompressed(File, StreamTagVisitor)} (ShinColle-kai, #486): 1.21.1 only reads paths with an accounter. */
    @Test
    void nbtParseCompressedOfAFileGoesToTheHelper() {
        ClassNode c = cls("test/Reader", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "read", "()V");
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "net/minecraft/nbt/NbtIo", "parseCompressed", "(Ljava/io/File;Lnet/minecraft/nbt/StreamTagVisitor;)V", false));
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, STACK, "appendEnchantmentNames", "(Ljava/util/List;Lnet/minecraft/nbt/ListTag;)V", false));
        m.instructions.add(new InsnNode(RETURN));

        apply(c);

        assertNotNull(find(m, MIGRATE + "ApiCompat", "parseCompressed"));
        assertNotNull(find(m, MIGRATE + "Round17Compat", "appendEnchantmentNames"));
    }
    /** A call matching a marker row of the bridge tables ("-" as the new descriptor) once failed the whole jar inside the provider bridge check. */
    @Test
    void callMatchingAMarkerBridgeRowDoesNotFailTheClass() {
        String curio = "top/theillusivec4/curios/api/type/capability/ICurio";
        String desc = "(Ljava/lang/String;ILnet/minecraft/world/entity/LivingEntity;)V";
        ClassNode user = cls("test/CurioUser", "java/lang/Object");
        MethodNode m = method(user, ACC_PUBLIC, "tick", "(L" + curio + ";Lnet/minecraft/world/entity/LivingEntity;)V");
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new org.objectweb.asm.tree.LdcInsnNode("ring"));
        m.instructions.add(new InsnNode(ICONST_0));
        m.instructions.add(new VarInsnNode(ALOAD, 2));
        m.instructions.add(new MethodInsnNode(INVOKEINTERFACE, curio, "curioAnimate", desc, true));
        m.instructions.add(new InsnNode(RETURN));

        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> apply(user));
    }
    /** A lambda for a library interface whose method lost a parameter: the adapter takes the new parameters and fills the old ones (lib-lambdas.tsv, sixth column). */
    @Test
    void lambdaOfAnInterfaceThatLostAParameterGetsAnAdapter() {
        String sam = "dev/architectury/event/events/common/LootEvent$ModifyLootTable";
        String context = "Ldev/architectury/event/events/common/LootEvent$LootTableModificationContext;";
        String oldDesc = "(Lnet/minecraft/world/level/storage/loot/LootDataManager;Lnet/minecraft/resources/ResourceLocation;" + context + "Z)V";
        String newDesc = "(Lnet/minecraft/resources/ResourceKey;" + context + "Z)V";
        ClassNode events = cls("test/LootEvents", "java/lang/Object");
        method(events, ACC_PRIVATE | ACC_STATIC, "onLoot", oldDesc).instructions.add(new InsnNode(RETURN));
        MethodNode init = method(events, ACC_PUBLIC | ACC_STATIC, "init", "()L" + sam + ";");
        Handle bootstrap = new Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        InvokeDynamicInsnNode indy = new InvokeDynamicInsnNode("modifyLootTable", "()L" + sam + ";", bootstrap, Type.getMethodType(oldDesc),
                new Handle(H_INVOKESTATIC, events.name, "onLoot", oldDesc, false), Type.getMethodType(oldDesc));
        init.instructions.add(indy);
        init.instructions.add(new InsnNode(ARETURN));

        apply(events);

        assertEquals(Type.getMethodType(newDesc), indy.bsmArgs[0]);
        Handle adapter = (Handle) indy.bsmArgs[1];
        MethodNode generated = findDeclared(events, adapter.getName(), adapter.getDesc());
        assertNotNull(generated, "the adapter is a method of the class");
        assertEquals(newDesc, generated.desc);
        assertNotNull(find(generated, MIGRATE + "LootCompat", "keyLocation"), "the key becomes the old id");
        assertNotNull(find(generated, events.name, "onLoot"));
    }

    /**
     * Jade 11's tooltip-collected callback got the tooltip, Jade 15's gets the box element holding it: a 1.20.1 lambda is handed the box's tooltip.
     * Before, the lambda kept the old method and Jade's client tick threw AbstractMethodError (a pack run crashed on the first looked-at block).
     */
    @Test
    void jadeTooltipCollectedLambdaGetsTheBoxTooltip() {
        String sam = "snownee/jade/api/callback/JadeTooltipCollectedCallback";
        String oldDesc = "(Lsnownee/jade/api/ITooltip;Lsnownee/jade/api/Accessor;)V";
        String newDesc = "(Lsnownee/jade/api/ui/IBoxElement;Lsnownee/jade/api/Accessor;)V";
        ClassNode plugin = cls("test/JadePlugin", "java/lang/Object");
        method(plugin, ACC_PRIVATE | ACC_STATIC, "onCollected", oldDesc).instructions.add(new InsnNode(RETURN));
        MethodNode init = method(plugin, ACC_PUBLIC | ACC_STATIC, "init", "()L" + sam + ";");
        Handle bootstrap = new Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        InvokeDynamicInsnNode indy = new InvokeDynamicInsnNode("onTooltipCollected", "()L" + sam + ";", bootstrap, Type.getMethodType(oldDesc),
                new Handle(H_INVOKESTATIC, plugin.name, "onCollected", oldDesc, false), Type.getMethodType(oldDesc));
        init.instructions.add(indy);
        init.instructions.add(new InsnNode(ARETURN));

        apply(plugin);

        assertEquals(Type.getMethodType(newDesc), indy.bsmArgs[0]);
        Handle adapter = (Handle) indy.bsmArgs[1];
        MethodNode generated = findDeclared(plugin, adapter.getName(), adapter.getDesc());
        assertNotNull(generated);
        assertEquals(newDesc, generated.desc);
        assertNotNull(find(generated, MIGRATE + "JadeCompat", "boxTooltip"), "the box becomes the tooltip Jade 11 passed");
        assertNotNull(find(generated, plugin.name, "onCollected"));
    }

    /**
     * Jade 11's before-render callback took the tooltip, a Rect2i and a colour setting; Jade 15's takes the box element and a tooltip rectangle. A 1.20.1
     * lambda (SecurityCraft's camera check) is handed the box's tooltip, the rectangle's Rect2i and a fresh colour setting, so the plugin loads.
     */
    @Test
    void jadeBeforeRenderLambdaGetsTheOldArguments() {
        String sam = "snownee/jade/api/callback/JadeBeforeRenderCallback";
        String oldDesc = "(Lsnownee/jade/api/ITooltip;Lnet/minecraft/client/renderer/Rect2i;Lnet/minecraft/client/gui/GuiGraphics;Lsnownee/jade/api/Accessor;"
                + "Lsnownee/jade/api/callback/JadeBeforeRenderCallback$ColorSetting;)Z";
        String newDesc = "(Lsnownee/jade/api/ui/IBoxElement;Lsnownee/jade/api/ui/TooltipRect;Lnet/minecraft/client/gui/GuiGraphics;Lsnownee/jade/api/Accessor;)Z";
        ClassNode plugin = cls("test/JadeRenderPlugin", "java/lang/Object");
        MethodNode impl = method(plugin, ACC_PRIVATE | ACC_STATIC, "beforeRender", oldDesc);
        impl.instructions.add(new InsnNode(ICONST_0));
        impl.instructions.add(new InsnNode(IRETURN));
        MethodNode init = method(plugin, ACC_PUBLIC | ACC_STATIC, "init", "()L" + sam + ";");
        Handle bootstrap = new Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        InvokeDynamicInsnNode indy = new InvokeDynamicInsnNode("beforeRender", "()L" + sam + ";", bootstrap, Type.getMethodType(oldDesc),
                new Handle(H_INVOKESTATIC, plugin.name, "beforeRender", oldDesc, false), Type.getMethodType(oldDesc));
        init.instructions.add(indy);
        init.instructions.add(new InsnNode(ARETURN));

        apply(plugin);

        assertEquals(Type.getMethodType(newDesc), indy.bsmArgs[0]);
        Handle adapter = (Handle) indy.bsmArgs[1];
        MethodNode generated = findDeclared(plugin, adapter.getName(), adapter.getDesc());
        assertNotNull(generated);
        assertNotNull(find(generated, MIGRATE + "JadeCompat", "boxTooltip"));
        assertNotNull(find(generated, MIGRATE + "JadeCompat", "tooltipRect"));
        assertNotNull(find(generated, MIGRATE + "JadeCompat", "colorSetting"), "a fresh colour setting, not null");
        assertNotNull(find(generated, plugin.name, "beforeRender"));
    }

    /** Forge 1.20.1's shared tags were forge:x; a tag key a mod builds in code goes through ConventionTags1201 to the c:x tag the data moved to. */
    @Test
    void tagKeysBuiltInCodeReachTheConventionTagHelper() {
        ClassNode c = cls("test/Tags", "java/lang/Object");
        MethodNode m = method(c, ACC_PUBLIC | ACC_STATIC, "run", "(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/resources/ResourceLocation;)V");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "net/minecraft/tags/TagKey", "create",
                "(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/tags/TagKey;", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "net/minecraft/tags/ItemTags", "create",
                "(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/tags/TagKey;", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "net/minecraft/tags/TagKey", "codec",
                "(Lnet/minecraft/resources/ResourceKey;)Lcom/mojang/serialization/Codec;", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        Mc1201Migration.Counts counts = apply(c);
        assertEquals(3, counts.calls);
        assertNotNull(find(m, MIGRATE + "ConventionTags1201", "create"));
        assertNotNull(find(m, MIGRATE + "ConventionTags1201", "itemTag"));
        assertNotNull(find(m, MIGRATE + "ConventionTags1201", "codec"));
    }

    @Test
    void abstractOnlyInStaysWhenTheSignatureNamesAClientClass() {
        ClassNode node = new ClassNode();
        node.name = "mod/Config";
        MethodNode setup = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "onClientSetup", "(Lnet/neoforged/fml/event/lifecycle/FMLClientSetupEvent;)V", null, null);
        MethodNode factory = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "getParticleFactory", "()Lnet/minecraft/client/particle/ParticleProvider;", null, null);
        for (MethodNode m : List.of(setup, factory)) {
            m.visitAnnotation("Lnet/neoforged/api/distmarker/OnlyIn;", true).visitEnum("value", "Lnet/neoforged/api/distmarker/Dist;", "CLIENT");
            node.methods.add(m);
        }
        Mc1201Migration.keepAbstractOnlyInMethods(node);
        assertTrue(setup.visibleAnnotations.isEmpty(), "no client class in the signature: the marker goes (a method reference names it on the server)");
        assertEquals(1, factory.visibleAnnotations.size(), "a client return type: the dist cleaner must still remove the method on a server");
    }

    /** An armor material copied vanilla 1.19's {@code @OnlyIn(CLIENT) getName}; the layer reads it on the server to build the 1.21.1 material. */
    @Test
    void onlyInGoesFromServerSafeMethodsOfLayerStandInImplementations() {
        ClassNode material = cls("mod/Material", "java/lang/Object");
        material.interfaces.add("org/kylepitcock/legacyconnector/v1_20_1/migrate/LegacyArmorMaterial");
        MethodNode name = method(material, ACC_PUBLIC, "getName", "()Ljava/lang/String;");
        name.instructions.add(new org.objectweb.asm.tree.LdcInsnNode("mod:steel"));
        name.instructions.add(new InsnNode(ARETURN));
        MethodNode render = method(material, ACC_PUBLIC, "texture", "()Ljava/lang/Object;");
        render.instructions.add(new MethodInsnNode(INVOKESTATIC, "net/minecraft/client/Minecraft", "getInstance", "()Lnet/minecraft/client/Minecraft;", false));
        render.instructions.add(new InsnNode(ARETURN));
        ClassNode plain = cls("mod/Plain", "java/lang/Object");
        MethodNode plainName = method(plain, ACC_PUBLIC, "getName", "()Ljava/lang/String;");
        plainName.instructions.add(new InsnNode(ACONST_NULL));
        plainName.instructions.add(new InsnNode(ARETURN));
        for (MethodNode m : List.of(name, render, plainName)) m.visitAnnotation("Lnet/neoforged/api/distmarker/OnlyIn;", true).visitEnum("value", "Lnet/neoforged/api/distmarker/Dist;", "CLIENT");

        Mc1201Hierarchy h = hierarchy(material, plain);
        Mc1201Migration.keepLayerReadOnlyInMethods(material, h);
        Mc1201Migration.keepLayerReadOnlyInMethods(plain, h);

        assertTrue(name.visibleAnnotations.isEmpty(), "the layer calls getName on a dedicated server");
        assertEquals(1, render.visibleAnnotations.size(), "code that names a client class stays client-only");
        assertEquals(1, plainName.visibleAnnotations.size(), "a class outside the layer's stand-ins keeps its markers");
    }

    /** A mod effect extending a stand-in (AttackDamageMobEffect) calls the 1.20.1 MobEffect.addAttributeModifier on itself: the MobEffect rule still applies. */
    @Test
    void callOnASubclassOfAnEffectStandInReachesTheMobEffectRule() {
        String desc = "(Lnet/minecraft/world/entity/ai/attributes/Attribute;Ljava/lang/String;DLnet/minecraft/world/entity/ai/attributes/AttributeModifier$Operation;)Lnet/minecraft/world/effect/MobEffect;";
        ClassNode effect = cls("test/StrengthEffect", MIGRATE + "LegacyAttackDamageMobEffect");
        MethodNode m = method(effect, ACC_PUBLIC, "setUp", "()V");
        MethodInsnNode call = new MethodInsnNode(INVOKEVIRTUAL, "test/StrengthEffect", "addAttributeModifier", desc, false);
        m.instructions.add(call);
        m.instructions.add(new InsnNode(RETURN));

        apply(effect);

        assertNotNull(find(m, MIGRATE + "HolderCompat", "addEffectModifier"), "rewritten to the helper of MobEffect.addAttributeModifier");
    }
    /**
     * Library calls whose 1.21.1 builds changed: Architectury's enchantment registrations get the legacy registry key, mUtil's ranged send takes a level,
     * Create's Flywheel 0.6 instance factory is dropped, and Resourceful Lib's codec packet handler takes the codec as an Object (lib-calls.tsv).
     */
    @Test
    void libraryCallsOfChangedBuildsAreRewritten() {
        String dr = "dev/architectury/registry/registries/DeferredRegister";
        String key = "net/minecraft/resources/ResourceKey";
        String create = "com/simibubi/create/foundation/data/CreateBlockEntityBuilder";
        String rl = "org/kylepitcock/legacyconnector/v1_20_1/migrate/LegacyRlNetwork$LegacyRlCodecPacketHandler";
        ClassNode user = cls("test/Registrations", "java/lang/Object");
        MethodNode m = method(user, ACC_PUBLIC | ACC_STATIC, "run", "(Ljava/lang/String;L" + key + ";L" + create + ";Ljava/lang/Object;)V");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, dr, "create", "(Ljava/lang/String;L" + key + ";)L" + dr + ";", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new VarInsnNode(ALOAD, 2));
        m.instructions.add(new VarInsnNode(ALOAD, 3));
        m.instructions.add(new InsnNode(ICONST_0));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, create, "instance", "(Lcom/tterrag/registrate/util/nullness/NonNullSupplier;Z)L" + create + ";", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 4;
        m.maxLocals = 4;
        ClassNode handler = cls("test/Handler", rl);
        MethodNode init = method(handler, ACC_PUBLIC, "<init>", "(Ljava/lang/Object;)V");
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        init.instructions.add(new VarInsnNode(ALOAD, 1));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, rl, "<init>", "(Lcom/teamresourceful/bytecodecs/base/ByteCodec;)V", false));
        init.instructions.add(new InsnNode(RETURN));
        init.maxStack = 2;
        init.maxLocals = 2;

        apply(user, handler);

        boolean keyed = false;
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof MethodInsnNode c && c.name.equals("registryKey")) keyed = c.owner.endsWith("/ArchitecturyRegistryCompat");
        }
        assertTrue(keyed, "the registry key goes through the helper");
        assertNotNull(find(m, dr, "create"));
        MethodInsnNode dropped = find(m, "org/kylepitcock/legacyconnector/v1_20_1/migrate/CreateBuilderCompat", "instance");
        assertNotNull(dropped);
        assertEquals("(L" + create + ";Ljava/lang/Object;Z)L" + create + ";", dropped.desc);
        assertEquals("(Ljava/lang/Object;)V", find(init, rl, "<init>").desc);
    }

    /** Architectury 9's sends to clients go to the helper that falls back to the layer's carrier when the server never declared the id. */
    @Test
    void architecturySendsToClientsGoThroughTheHelper() {
        String nm = "dev/architectury/networking/NetworkManager";
        String buf = "Lnet/minecraft/network/FriendlyByteBuf;";
        String rl = "Lnet/minecraft/resources/ResourceLocation;";
        ClassNode user = cls("test/Sender", "java/lang/Object");
        MethodNode m = method(user, ACC_PUBLIC | ACC_STATIC, "send", "(Lnet/minecraft/server/level/ServerPlayer;Ljava/lang/Iterable;" + rl + buf + ")V");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 2));
        m.instructions.add(new VarInsnNode(ALOAD, 3));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, nm, "sendToPlayer", "(Lnet/minecraft/server/level/ServerPlayer;" + rl + buf + ")V", false));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new VarInsnNode(ALOAD, 2));
        m.instructions.add(new VarInsnNode(ALOAD, 3));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, nm, "sendToPlayers", "(Ljava/lang/Iterable;" + rl + buf + ")V", false));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 3;
        m.maxLocals = 4;

        apply(user);

        String helper = "org/kylepitcock/legacyconnector/v1_20_1/migrate/ArchitecturyNetCompat";
        assertEquals("(Lnet/minecraft/server/level/ServerPlayer;" + rl + buf + ")V", find(m, helper, "sendToPlayer").desc);
        assertEquals("(Ljava/lang/Iterable;" + rl + buf + ")V", find(m, helper, "sendToPlayers").desc);
    }

    @Test
    void aReturnTypeNarrowedByARowIsCastBackToTheOldType() {
        // TerrainParticle.updateSprite answered Particle in 1.20.1 and TerrainParticle in 1.21.1: code compiled against the old type passes the value on
        // as a Particle; without the cast the verifier loads the client classes to check that (a common class linked on a dedicated server fails)
        String tp = "net/minecraft/client/particle/TerrainParticle";
        String bs = "Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;";
        ClassNode user = cls("test/Cluster", "java/lang/Object");
        MethodNode m = method(user, ACC_PRIVATE | ACC_STATIC, "spawn", "(L" + tp + ";)V");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, tp, "updateSprite", "(" + bs + ")Lnet/minecraft/client/particle/Particle;", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 3;
        m.maxLocals = 1;

        apply(user);

        MethodInsnNode call = find(m, tp, "updateSprite");
        assertEquals("(" + bs + ")L" + tp + ";", call.desc);
        assertTrue(call.getNext() instanceof TypeInsnNode cast && cast.getOpcode() == CHECKCAST && cast.desc.equals("net/minecraft/client/particle/Particle"));
    }

    @Test
    void blueprintRegistryCallsMatchInTheirRenamedForm() {
        // the class tables run first: a 1.20.1 RegistryObject return is a DeferredHolder by the time the call rows are matched
        String reg = "com/teamabnormals/blueprint/core/util/registry/";
        String dh = "Lnet/neoforged/neoforge/registries/DeferredHolder;";
        String props = "Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;";
        String ent = "Lnet/minecraft/world/entity/EntityType$EntityFactory;Lnet/minecraft/world/entity/MobCategory;";
        ClassNode user = cls("test/Blocks", "java/lang/Object");
        MethodNode m = method(user, ACC_PUBLIC | ACC_STATIC, "register", "(L" + reg + "BlockSubRegistryHelper;L" + reg + "EntitySubRegistryHelper;)V");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, reg + "BlockSubRegistryHelper", "createBlock", "(Ljava/lang/String;Ljava/util/function/Supplier;)" + dh, false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, reg + "BlockSubRegistryHelper", "createTrappedChestBlock", "(Ljava/lang/String;" + props + ")" + dh, false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new InsnNode(FCONST_1));
        m.instructions.add(new InsnNode(FCONST_1));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, reg + "EntitySubRegistryHelper", "createLivingEntity", "(Ljava/lang/String;" + ent + "FF)" + dh, false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 6;
        m.maxLocals = 2;

        apply(user);

        assertEquals("(Ljava/lang/String;Ljava/util/function/Supplier;)Lnet/neoforged/neoforge/registries/DeferredBlock;",
                find(m, reg + "BlockSubRegistryHelper", "createBlock").desc);
        // 1.20.1's two-argument trapped chest is named <name>_trapped_chest: the three-argument form keeps that name
        MethodInsnNode chest = find(m, reg + "BlockSubRegistryHelper", "createTrappedChestBlock");
        assertEquals("(Ljava/lang/String;Ljava/lang/String;" + props + ")Lnet/neoforged/neoforge/registries/DeferredBlock;", chest.desc);
        assertNotNull(find(m, "org/kylepitcock/legacyconnector/v1_20_1/migrate/BlueprintCompat", "trappedChestName"));
        assertNull(find(m, reg + "EntitySubRegistryHelper", "createLivingEntity"));
        assertEquals("(Ljava/lang/String;" + ent + "FF)" + dh, find(m, reg + "EntitySubRegistryHelper", "createEntity").desc);
    }

    private static int stackAt(ClassNode owner, MethodNode m, int opcode) throws Exception {
        org.objectweb.asm.tree.analysis.Frame<org.objectweb.asm.tree.analysis.BasicValue>[] frames =
                new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier()).analyze(owner.name, m);
        for (int i = 0; i < m.instructions.size(); i++) {
            if (m.instructions.get(i).getOpcode() == opcode) return frames[i].getStackSize();
        }
        throw new AssertionError("no opcode " + opcode);
    }

    @Test
    void anObjectAnsweringHelperIsCastBackToTheOldReturnType() throws Exception {
        // Moonlight 1.20.1 ConfigBuilder.setSynced() answered the builder; the layer's helper cannot name the library type and answers Object
        String cb = "net/mehvahdjukaar/moonlight/api/platform/configs/ConfigBuilder";
        String holder = "net/mehvahdjukaar/moonlight/api/platform/configs/ModConfigHolder";
        ClassNode user = cls("test/Configs", "java/lang/Object");
        MethodNode m = method(user, ACC_PUBLIC | ACC_STATIC, "build", "(L" + cb + ";)L" + holder + ";");
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, cb, "setSynced", "()L" + cb + ";", false));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, cb, "buildAndRegister", "()L" + holder + ";", false));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = 1;
        m.maxLocals = 1;

        apply(user);

        MethodInsnNode helper = find(m, MIGRATE + "MoonlightCompat", "setSynced");
        assertNotNull(helper);
        assertEquals(INVOKESTATIC, helper.getOpcode());
        assertEquals("(Ljava/lang/Object;)Ljava/lang/Object;", helper.desc);
        assertTrue(helper.getNext() instanceof TypeInsnNode cast && cast.getOpcode() == CHECKCAST && cast.desc.equals(cb));
        assertNull(find(m, cb, "buildAndRegister"));
        assertEquals("()L" + holder + ";", find(m, cb, "build").desc);
        assertEquals(1, stackAt(user, m, ARETURN));
    }

    @Test
    void aConstructorArgumentThe121BuildLostGoesToAPostHook() throws Exception {
        // Moonlight 1.20.1 new WoodBasedItem(properties, woodType, burnTime): 1.21.1 has no burn time; the hook gets the new item and the old arguments
        String item = "net/mehvahdjukaar/moonlight/api/item/WoodBasedItem";
        String props = "Lnet/minecraft/world/item/Item$Properties;";
        String wood = "Lnet/mehvahdjukaar/moonlight/api/set/wood/WoodType;";
        ClassNode user = cls("test/Items", "java/lang/Object");
        MethodNode m = method(user, ACC_PUBLIC | ACC_STATIC, "bark", "(" + props + wood + ")L" + item + ";");
        m.instructions.add(new TypeInsnNode(NEW, item));
        m.instructions.add(new InsnNode(DUP));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new org.objectweb.asm.tree.IntInsnNode(SIPUSH, 200));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, item, "<init>", "(" + props + wood + "I)V", false));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = 5;
        m.maxLocals = 2;
        // a subclass passing the burn time to its super constructor
        ClassNode sub = cls("test/PlankItem", item);
        MethodNode init = method(sub, ACC_PUBLIC, "<init>", "(" + props + wood + ")V");
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        init.instructions.add(new VarInsnNode(ALOAD, 1));
        init.instructions.add(new VarInsnNode(ALOAD, 2));
        init.instructions.add(new org.objectweb.asm.tree.IntInsnNode(SIPUSH, 300));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, item, "<init>", "(" + props + wood + "I)V", false));
        init.instructions.add(new InsnNode(RETURN));
        init.maxStack = 4;
        init.maxLocals = 3;

        apply(user, sub);

        for (MethodNode method : new MethodNode[] {m, init}) {
            MethodInsnNode ctor = find(method, item, "<init>");
            assertEquals("(" + props + wood + ")V", ctor.desc);
            MethodInsnNode hook = find(method, MIGRATE + "MoonlightCompat", "woodItemBurnTime");
            assertNotNull(hook);
            assertEquals("(Ljava/lang/Object;Ljava/lang/Object;I)V", hook.desc);
            assertTrue(method.instructions.indexOf(hook) > method.instructions.indexOf(ctor), "the hook runs after the constructor");
        }
        assertEquals(1, stackAt(user, m, ARETURN), "the new item, once");
        assertEquals(0, stackAt(sub, init, RETURN));
    }

    @Test
    void aRecipeConstructorThatLostItsIdHandsItToTheIdHook() throws Exception {
        // 1.20.1 new ShapedRecipe(id, group, category, w, h, ingredients, result) and a CustomRecipe subclass's super(id, category): 1.21.1 takes no id,
        // so the id is kept for getId(): a new recipe hands it to LegacyRecipeIds before the constructor runs (the recipe binds it while it is built), a
        // subclass's super call hands it to RecipeCompat.rememberId once the super constructor ran
        String shaped = "net/minecraft/world/item/crafting/ShapedRecipe";
        String custom = "net/minecraft/world/item/crafting/CustomRecipe";
        String rl = "Lnet/minecraft/resources/ResourceLocation;";
        String cat = "Lnet/minecraft/world/item/crafting/CraftingBookCategory;";
        String list = "Lnet/minecraft/core/NonNullList;";
        String stack = "Lnet/minecraft/world/item/ItemStack;";
        ClassNode user = cls("test/Recipes", "java/lang/Object");
        MethodNode m = method(user, ACC_PUBLIC | ACC_STATIC, "make", "(" + rl + cat + list + stack + ")L" + shaped + ";");
        m.instructions.add(new TypeInsnNode(NEW, shaped));
        m.instructions.add(new InsnNode(DUP));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new org.objectweb.asm.tree.LdcInsnNode(""));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new InsnNode(ICONST_3));
        m.instructions.add(new InsnNode(ICONST_3));
        m.instructions.add(new VarInsnNode(ALOAD, 2));
        m.instructions.add(new VarInsnNode(ALOAD, 3));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, shaped, "<init>", "(" + rl + "Ljava/lang/String;" + cat + "II" + list + stack + ")V", false));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = 9;
        m.maxLocals = 4;
        ClassNode sub = cls("test/DyeRecipe", custom);
        MethodNode init = method(sub, ACC_PUBLIC, "<init>", "(" + rl + cat + ")V");
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        init.instructions.add(new VarInsnNode(ALOAD, 1));
        init.instructions.add(new VarInsnNode(ALOAD, 2));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, custom, "<init>", "(" + rl + cat + ")V", false));
        init.instructions.add(new InsnNode(RETURN));
        init.maxStack = 3;
        init.maxLocals = 3;

        apply(user, sub);

        MethodInsnNode ctor = find(m, shaped, "<init>");
        assertEquals("(Ljava/lang/String;" + cat + "Lnet/minecraft/world/item/crafting/ShapedRecipePattern;" + stack + ")V", ctor.desc);
        MethodInsnNode superCall = find(init, custom, "<init>");
        assertEquals("(" + cat + ")V", superCall.desc);
        MethodInsnNode group = find(m, MIGRATE + "LegacyRecipeIds", "group");
        assertNotNull(group);
        assertTrue(m.instructions.indexOf(group) < m.instructions.indexOf(ctor), "the id is handed over before the constructor");
        MethodInsnNode hook = find(init, MIGRATE + "RecipeCompat", "rememberId");
        assertNotNull(hook);
        assertEquals("(Ljava/lang/Object;Ljava/lang/Object;)V", hook.desc);
        assertTrue(init.instructions.indexOf(hook) > init.instructions.indexOf(superCall), "the hook runs after the constructor");
        assertEquals(1, stackAt(user, m, ARETURN), "the new recipe, once");
        assertEquals(0, stackAt(sub, init, RETURN));
    }

    @Test
    void aReferenceToAMethodRenamedWithANewDescriptorGoesThroughAGeneratedMethod() {
        // FriendlyByteBuf::writeNbt took a CompoundTag in 1.20.1 and takes a Tag in 1.21.1 (an in-place rule with a new descriptor)
        String buf = "net/minecraft/network/FriendlyByteBuf";
        String oldDesc = "(L" + CT + ";)L" + buf + ";";
        ClassNode caller = cls("test/WriteNbtReference", "java/lang/Object");
        MethodNode method = method(caller, ACC_PUBLIC | ACC_STATIC, "make", "()Ljava/util/function/BiFunction;");
        Handle bootstrap = new Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;"
                        + "Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        InvokeDynamicInsnNode indy = new InvokeDynamicInsnNode("apply", "()Ljava/util/function/BiFunction;", bootstrap,
                Type.getMethodType("(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"), new Handle(H_INVOKEVIRTUAL, buf, "writeNbt", oldDesc, false),
                Type.getMethodType("(L" + buf + ";L" + CT + ";)L" + buf + ";"));
        method.instructions.add(indy);
        method.instructions.add(new InsnNode(ARETURN));

        assertTrue(apply(caller).calls >= 1);
        Handle migrated = (Handle) indy.bsmArgs[1];
        assertEquals(H_INVOKESTATIC, migrated.getTag());
        assertEquals(caller.name, migrated.getOwner());
        MethodNode generated = findDeclared(caller, migrated.getName(), migrated.getDesc());
        assertNotNull(generated, "the generated method is in the class");
        assertEquals("(L" + buf + ";L" + CT + ";)L" + buf + ";", generated.desc);
        MethodInsnNode call = find(generated, buf, "writeNbt");
        assertNotNull(call);
        assertEquals("(Lnet/minecraft/nbt/Tag;)L" + buf + ";", call.desc);
        verify(caller);
    }

    @Test
    void bridgeReturningARenamedStandInCastsTheSpecificResult() {
        String standIn = "org/kylepitcock/legacyconnector/v1_20_1/migrate/LegacyCriterionInstance";
        String vanilla = "net/minecraft/advancements/critereon/InventoryChangeTrigger$TriggerInstance";
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/ExtendedTrigger";
        node.superName = "net/minecraft/advancements/critereon/InventoryChangeTrigger";
        MethodNode bridge = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_BRIDGE | Opcodes.ACC_SYNTHETIC, "createInstance", "()L" + standIn + ";", null, null);
        bridge.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        bridge.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "createInstance", "()L" + vanilla + ";", false));
        bridge.instructions.add(new InsnNode(Opcodes.ARETURN));
        node.methods.add(bridge);
        MethodNode plain = new MethodNode(Opcodes.ACC_PUBLIC, "other", "()L" + standIn + ";", null, null);
        plain.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        plain.instructions.add(new InsnNode(Opcodes.ARETURN));
        node.methods.add(plain);
        Mc1201Migration.castBridgeReturns(node);
        Mc1201Migration.castBridgeReturns(node);   // once only
        AbstractInsnNode beforeReturn = bridge.instructions.getLast().getPrevious();
        assertTrue(beforeReturn instanceof TypeInsnNode t && t.getOpcode() == Opcodes.CHECKCAST && t.desc.equals(standIn));
        assertFalse(beforeReturn.getPrevious() instanceof TypeInsnNode);
        assertEquals(2, plain.instructions.size());   // not a bridge: unchanged
    }

    /** ATM7 run 104: PneumaticCraft reads 1.18.2's WorldGenRegion.structureFeatureManager field, which 1.21.1 no longer has. */
    @Test
    void theRegionsStructureManagerFieldReadGoesToTheHelper() {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/OilLake";
        node.superName = "java/lang/Object";
        String region = "net/minecraft/server/level/WorldGenRegion";
        String sm = "Lnet/minecraft/world/level/StructureManager;";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "manager", "(L" + region + ";)" + sm, null, null);
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETFIELD, region, "structureManager", sm));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 1;
        m.maxLocals = 1;
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.18.2"));
        MethodInsnNode call = (MethodInsnNode) java.util.Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode).findFirst().orElseThrow();
        assertEquals("org/kylepitcock/legacyconnector/v1_20_1/migrate/RegionStructures1201", call.owner);
        assertEquals("structureManager", call.name);
    }

    /** ATM7 run 106: a mod's trunk placer called 1.18.2's static TrunkPlacer.placeLog (an instance method since 1.19) through its own class. */
    @Test
    void the1182StaticPlaceLogCallGoesToTheHelper() {
        String tp = "net/minecraft/world/level/levelgen/feature/trunkplacers/TrunkPlacer";
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/MagicTrunkPlacer";
        node.superName = tp;
        String d = "(Lnet/minecraft/world/level/LevelSimulatedReader;Ljava/util/function/BiConsumer;Lnet/minecraft/util/RandomSource;"
                + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/levelgen/feature/configurations/TreeConfiguration;)Z";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "log", d, null, null);
        for (int i = 0; i < 5; i++) m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, i));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "mod/MagicTrunkPlacer", "placeLog", d, false));
        m.instructions.add(new InsnNode(Opcodes.IRETURN));
        m.maxStack = 5;
        m.maxLocals = 5;
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.18.2"));
        MethodInsnNode call = (MethodInsnNode) java.util.Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode).findFirst().orElseThrow();
        assertEquals(Opcodes.INVOKESTATIC, call.getOpcode());
        assertEquals("org/kylepitcock/legacyconnector/v1_18_2/migrate/Trees1182", call.owner);
        assertEquals("placeLog", call.name);
        assertEquals(d, call.desc);
    }

    /** ATM7 run 96: YUNG's API lists the structure starts of a section with 1.18.2's startsForFeature. */
    @Test
    void the1182StartsForFeatureCallGoesToTheHelper() {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/Adaptation";
        node.superName = "java/lang/Object";
        String sm = "net/minecraft/world/level/StructureManager";
        String d = "(Lnet/minecraft/core/SectionPos;Ljava/util/function/Predicate;)Ljava/util/List;";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "starts", "(L" + sm + ";Lnet/minecraft/core/SectionPos;Ljava/util/function/Predicate;)Ljava/util/List;", null, null);
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 2));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, sm, "startsForFeature", d, false));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 3;
        m.maxLocals = 3;
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.18.2"));
        MethodInsnNode call = (MethodInsnNode) java.util.Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode).findFirst().orElseThrow();
        assertEquals(Opcodes.INVOKESTATIC, call.getOpcode());
        assertEquals("org/kylepitcock/legacyconnector/v1_18_2/world/structure/Structures1182", call.owner);
        assertEquals("startsForFeature", call.name);
        assertEquals("(L" + sm + ";" + d.substring(1), call.desc);
    }

    /** ATM7 run 93: Farmer's Delight adds village houses to a pool's templates, a List in 1.18.2 (its access transformer opens the field). */
    @Test
    void aRead1182PoolTemplatesListGetsThePoolsOwnList() {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/VillageHouses";
        node.superName = "java/lang/Object";
        String pool = "net/minecraft/world/level/levelgen/structure/pools/StructureTemplatePool";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "templates", "(L" + pool + ";)Ljava/util/List;", null, null);
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETFIELD, pool, "templates", "Ljava/util/List;"));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 1;
        m.maxLocals = 1;
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.18.2"));
        MethodInsnNode call = (MethodInsnNode) java.util.Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode).findFirst().orElseThrow();
        assertEquals(Opcodes.INVOKESTATIC, call.getOpcode());
        assertEquals("org/kylepitcock/legacyconnector/v1_18_2/migrate/Misc1182", call.owner);
        assertEquals("poolTemplates", call.name);
        assertEquals("(L" + pool + ";)Ljava/util/List;", call.desc);
    }

    /** ATM8 client run 2: a 1.19.2 option built with the tooltip factory of noTooltip() (Farsight's render distance) goes through OptionTooltips1192. */
    @Test
    void optionWithA1192TooltipFactoryIsBuiltByTheHelper() {
        String o = "net/minecraft/client/OptionInstance";
        String f = "Ljava/util/function/Function;";
        String ctor = "(Ljava/lang/String;" + f + "L" + o + "$CaptionBasedToString;L" + o + "$ValueSet;Ljava/lang/Object;Ljava/util/function/Consumer;)V";
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/Options";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "make", "()Ljava/lang/Object;", null, null);
        m.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.NEW, o));
        m.instructions.add(new InsnNode(Opcodes.DUP));
        m.instructions.add(new org.objectweb.asm.tree.LdcInsnNode("options.renderDistance"));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, o, "noTooltip", "()" + f, false));
        for (int i = 0; i < 4; i++) m.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, o, "<init>", ctor, false));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 8;
        m.maxLocals = 0;
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.19.2"));
        String helper = "org/kylepitcock/legacyconnector/v1_19_2/client/OptionTooltips1192";
        List<String> calls = java.util.Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode)
                .map(i -> ((MethodInsnNode) i).owner + "." + ((MethodInsnNode) i).name).toList();
        assertEquals(List.of(helper + ".noTooltip", helper + ".create"), calls);
        assertTrue(java.util.Arrays.stream(m.instructions.toArray()).noneMatch(i -> i.getOpcode() == Opcodes.NEW), "the NEW is gone");
    }

    /** ATM8 run 97: a 1.19.2 mod adds blocks to a vanilla advancement's block predicate through its public fields; the reads and the write go to helpers. */
    @Test
    void advancementPredicateFieldsOf1192GoThroughTheLiveHelpers() {
        String c = "net/minecraft/advancements/critereon/";
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/WaxEdit";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "edit", "(L" + c + "ItemUsedOnLocationTrigger$TriggerInstance;Ljava/util/Set;)V", null, null);
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETFIELD, c + "ItemUsedOnLocationTrigger$TriggerInstance", "location", "L" + c + "LocationPredicate;"));
        m.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETFIELD, c + "LocationPredicate", "block", "L" + c + "BlockPredicate;"));
        m.instructions.add(new InsnNode(Opcodes.DUP));
        m.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETFIELD, c + "BlockPredicate", "blocks", "Ljava/util/Set;"));
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(Opcodes.PUTFIELD, c + "BlockPredicate", "blocks", "Ljava/util/Set;"));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = 3;
        m.maxLocals = 2;
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.19.2"));
        assertTrue(java.util.Arrays.stream(m.instructions.toArray()).noneMatch(i -> i instanceof org.objectweb.asm.tree.FieldInsnNode), "no field access left");
        List<String> calls = java.util.Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode)
                .map(i -> ((MethodInsnNode) i).owner + "." + ((MethodInsnNode) i).name + ((MethodInsnNode) i).desc).toList();
        String helper = "org/kylepitcock/legacyconnector/v1_19_2/migrate/Predicates1192";
        assertEquals(List.of(
                helper + ".location(L" + c + "ItemUsedOnLocationTrigger$TriggerInstance;)L" + c + "LocationPredicate;",
                helper + ".block(L" + c + "LocationPredicate;)L" + c + "BlockPredicate;",
                helper + ".blocks(L" + c + "BlockPredicate;)Ljava/util/Set;",
                helper + ".setBlocks(L" + c + "BlockPredicate;Ljava/util/Set;)V"), calls);
    }

    /** ATM7 run 90: Repurposed Structures' pool merger builds its RegistryOps from a RegistryAccess (the 1.18/1.19.2 form): the call links. */
    @Test
    void theOldRegistryOpsFactoryCallsTheProviderOne() {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/PoolMerger";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "ops", "(Lcom/mojang/serialization/DynamicOps;Lnet/minecraft/core/RegistryAccess;)Ljava/lang/Object;", null, null);
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 1));
        MethodInsnNode call = new MethodInsnNode(Opcodes.INVOKESTATIC, "net/minecraft/resources/RegistryOps", "create",
                "(Lcom/mojang/serialization/DynamicOps;Lnet/minecraft/core/RegistryAccess;)Lnet/minecraft/resources/RegistryOps;", false);
        m.instructions.add(call);
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 2;
        m.maxLocals = 2;
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.19.2"));
        MethodInsnNode now = (MethodInsnNode) java.util.Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode).findFirst().orElseThrow();
        // RegistryOps1192.create: links, and keeps 1.19.2's tag lookups (a tag not bound yet is created, as getOrCreateTag did; ATM8 run 97's Data Pack
        // Anvil "Missing tag" came from a second row that called the 1.21.1 factory directly)
        assertEquals("org/kylepitcock/legacyconnector/v1_19_2/migrate/RegistryOps1192", now.owner);
        assertEquals("create", now.name);
        assertEquals("(Lcom/mojang/serialization/DynamicOps;Lnet/minecraft/core/RegistryAccess;)Lnet/minecraft/resources/RegistryOps;", now.desc);
    }

    @Test
    void a1192PackClassesGetNameBecomesItsPackId() {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT;
        node.name = "mod/DynamicPack";
        node.superName = "java/lang/Object";
        node.interfaces = new java.util.ArrayList<>(List.of("net/minecraft/server/packs/PackResources"));
        MethodNode name = new MethodNode(Opcodes.ACC_PUBLIC, "getName", "()Ljava/lang/String;", null, null);
        name.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        name.instructions.add(new InsnNode(Opcodes.ARETURN));
        node.methods.add(name);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.19.2"));
        assertEquals("packId", name.name, "1.21.1's packId is the pack's own id, not the default that asks location()");
    }

    @Test
    void a1192PackClassGetsThe1211ResourceMethodsBridgedToItsOwn() {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/DynamicPack";
        node.superName = "java/lang/Object";
        node.interfaces = new java.util.ArrayList<>(List.of("net/minecraft/server/packs/PackResources"));
        String type = "Lnet/minecraft/server/packs/PackType;", id = "Lnet/minecraft/resources/ResourceLocation;";
        String[][] old = {
                {"getResource", "(" + type + id + ")Ljava/io/InputStream;"},
                {"hasResource", "(" + type + id + ")Z"},
                {"getRootResource", "(Ljava/lang/String;)Ljava/io/InputStream;"},
                {"getResources", "(" + type + "Ljava/lang/String;Ljava/lang/String;Ljava/util/function/Predicate;)Ljava/util/Collection;"}};
        for (String[] m : old) {
            MethodNode mn = new MethodNode(Opcodes.ACC_PUBLIC, m[0], m[1], null, null);
            mn.instructions.add(new InsnNode(m[1].endsWith("Z") ? Opcodes.ICONST_0 : Opcodes.ACONST_NULL));
            mn.instructions.add(new InsnNode(m[1].endsWith("Z") ? Opcodes.IRETURN : Opcodes.ARETURN));
            node.methods.add(mn);
        }
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.19.2"));
        String helper = "org/kylepitcock/legacyconnector/v1_19_2/migrate/PackResources1192";
        for (String itf : List.of("$Open", "$Has", "$Root", "$Listing")) assertTrue(node.interfaces.contains(helper + itf), itf);
        String[][] bridged = {
                {"getResource", "(" + type + id + ")Lnet/minecraft/server/packs/resources/IoSupplier;", "supplier"},
                {"getRootResource", "([Ljava/lang/String;)Lnet/minecraft/server/packs/resources/IoSupplier;", "root"},
                {"listResources", "(" + type + "Ljava/lang/String;Ljava/lang/String;Lnet/minecraft/server/packs/PackResources$ResourceOutput;)V", "list"}};
        for (String[] b : bridged) {
            MethodNode m = node.methods.stream().filter(x -> x.name.equals(b[0]) && x.desc.equals(b[1])).findFirst().orElse(null);
            assertNotNull(m, b[0] + b[1]);
            assertNotNull(find(m, helper, b[2]), b[0] + " calls " + b[2]);
        }
    }

    @Test
    void a1192SoundEventReadUnwrapsTheHolderAndANoiseGeneratorSuperCallLosesItsRegistries() {
        Mc1201Tables t = Mc1201Tables.forSource("1.19.2");
        assertEquals("org/kylepitcock/legacyconnector/v1_19_2/migrate/Wearable1192", t.classes.get("net/minecraft/world/item/Wearable"));
        ClassNode c = cls("mod/Gen", "net/minecraft/world/level/levelgen/NoiseBasedChunkGenerator");
        MethodNode click = method(c, ACC_PUBLIC | ACC_STATIC, "click", "()Lnet/minecraft/sounds/SoundEvent;");
        click.instructions.add(new FieldInsnNode(GETSTATIC, "net/minecraft/sounds/SoundEvents", "UI_BUTTON_CLICK", "Lnet/minecraft/sounds/SoundEvent;"));
        click.instructions.add(new InsnNode(ARETURN));
        String old = "(Lnet/minecraft/core/Registry;Lnet/minecraft/core/Registry;Lnet/minecraft/world/level/biome/BiomeSource;Lnet/minecraft/core/Holder;)V";
        MethodNode init = method(c, ACC_PUBLIC, "<init>", old);
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        for (int i = 1; i <= 4; i++) init.instructions.add(new VarInsnNode(ALOAD, i));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, c.superName, "<init>", old, false));
        init.instructions.add(new InsnNode(RETURN));
        init.maxLocals = 5;
        init.maxStack = 5;
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(c);
        Mc1201Migration.apply(c, h, t);
        FieldInsnNode f = (FieldInsnNode) click.instructions.getFirst();
        assertEquals("Lnet/minecraft/core/Holder$Reference;", f.desc);
        assertEquals("value", ((MethodInsnNode) f.getNext()).name);
        MethodInsnNode sup = find(init, c.superName, "<init>");
        assertNotNull(sup);
        assertEquals("(Lnet/minecraft/world/level/biome/BiomeSource;Lnet/minecraft/core/Holder;)V", sup.desc);
        verify(c);
    }

    /**
     * A method reference to a 1.19.2 method renamed with a narrower return (Structure Gel's {@code BIOME::getOrCreateHolderOrThrow}, a Holder; now
     * getHolderOrThrow, a Holder.Reference) goes through a trampoline of the old shape, whose call the rename rewrites.
     */
    @Test
    void aMethodReferenceRenamedWithANarrowerReturnGoesThroughATrampoline() {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/Biomes";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "f", "(Lnet/minecraft/core/Registry;)Ljava/util/function/Function;", null, null);
        String old = "(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/core/Holder;";
        Handle ref = new Handle(Opcodes.H_INVOKEINTERFACE, "net/minecraft/core/Registry", "getOrCreateHolderOrThrow", old, true);
        InvokeDynamicInsnNode indy = new InvokeDynamicInsnNode("apply", "(Lnet/minecraft/core/Registry;)Ljava/util/function/Function;",
                new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                        "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false),
                Type.getType("(Ljava/lang/Object;)Ljava/lang/Object;"), ref, Type.getType(old));
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(indy);
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 1;
        m.maxLocals = 1;
        node.methods.add(m);
        Mc1201Migration.apply(node, hierarchy(node), Mc1201Tables.forSource("1.19.2"));
        Handle now = (Handle) indy.bsmArgs[1];
        assertEquals(Opcodes.H_INVOKESTATIC, now.getTag());
        assertEquals("mod/Biomes", now.getOwner());
        MethodNode tramp = findDeclared(node, now.getName(), now.getDesc());
        assertNotNull(tramp, "the trampoline is added to the class");
        assertEquals("(Lnet/minecraft/core/Registry;Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/core/Holder;", tramp.desc);
        MethodInsnNode call = find(tramp, "net/minecraft/core/Registry", "getHolderOrThrow");
        assertNotNull(call, "the trampoline calls the renamed method");
        assertEquals("(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/core/Holder$Reference;", call.desc);
        verify(node);
    }

    /**
     * 1.20.1's {@code UniformInt.CODEC} was a Codec; 1.21.1's is a MapCodec, and the JVM resolved the old reference to {@code IntProvider.CODEC} (a
     * dispatch codec wanting a "type" key): a mod's own feature config read its {@code {min_inclusive, max_inclusive}} data with the wrong codec.
     */
    @Test
    void aCodecFieldThatBecameAMapCodecIsReadAsTheMapCodecsCodec() {
        String codec = "Lcom/mojang/serialization/Codec;";
        ClassNode node = cls("test/ShelfConfig", "java/lang/Object");
        MethodNode m = method(node, ACC_STATIC, "<clinit>", "()V");
        m.instructions.add(new FieldInsnNode(GETSTATIC, "net/minecraft/util/valueproviders/UniformInt", "CODEC", codec));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new FieldInsnNode(GETSTATIC, "net/minecraft/util/valueproviders/IntProvider", "CODEC", codec));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        apply(node);
        FieldInsnNode uniform = (FieldInsnNode) m.instructions.get(0);
        assertEquals("Lcom/mojang/serialization/MapCodec;", uniform.desc);
        MethodInsnNode toCodec = (MethodInsnNode) m.instructions.get(1);
        assertEquals("com/mojang/serialization/MapCodec", toCodec.owner);
        assertEquals("codec", toCodec.name);
        assertEquals(codec, ((FieldInsnNode) m.instructions.get(3)).desc, "a field that is still a Codec stays as it is");
        assertTrue(Mc1201Migration.codecBecameMapCodec(new FieldInsnNode(GETSTATIC,
                "net/minecraft/world/level/levelgen/feature/stateproviders/WeightedStateProvider", "CODEC", codec)));
        assertFalse(Mc1201Migration.codecBecameMapCodec(new FieldInsnNode(GETSTATIC, "mod/Own", "CODEC", codec)));
    }

    /** ATM9: a 1.20.1 pool builder subclass adds to LootPool.Builder's entries list (an ImmutableList.Builder in 1.21.1); the read becomes a list view. */
    @Test
    void aLootPoolBuilderSubclassReadsTheEntriesThroughTheListView() {
        String builder = "net/minecraft/world/level/storage/loot/LootPool$Builder";
        ClassNode pool = cls("test/PoolBuilder", builder);
        MethodNode m = method(pool, ACC_PUBLIC, "entries", "()Ljava/util/List;");
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        m.instructions.add(new FieldInsnNode(GETFIELD, pool.name, "entries", "Ljava/util/List;"));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = 1;
        m.maxLocals = 1;
        Mc1201Hierarchy h = hierarchy(pool);

        Mc1201Migration.apply(pool, h, Mc1201Tables.get());

        MethodInsnNode call = find(m, "org/kylepitcock/legacyconnector/v1_19_2/migrate/LootBuilders1192", "entries");
        assertNotNull(call, "the field read goes to the list view");
        assertEquals("(L" + builder + ";)Ljava/util/List;", call.desc);
    }

    @Test
    void theGsonInstancesLegacyCodeBuildsGetTheLayerFactory() {
        ClassNode config = cls("test/ShaderConfig", "java/lang/Object");
        MethodNode m = method(config, ACC_PUBLIC | ACC_STATIC, "gsons", "()V");
        m.instructions.add(new TypeInsnNode(NEW, "com/google/gson/GsonBuilder"));
        m.instructions.add(new InsnNode(DUP));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, "com/google/gson/GsonBuilder", "<init>", "()V", false));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "com/google/gson/GsonBuilder", "create", "()Lcom/google/gson/Gson;", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new TypeInsnNode(NEW, "com/google/gson/Gson"));
        m.instructions.add(new InsnNode(DUP));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, "com/google/gson/Gson", "<init>", "()V", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 2;
        m.maxLocals = 0;
        Mc1201Hierarchy h = hierarchy(config);

        Mc1201Migration.apply(config, h, Mc1201Tables.get());

        String helper = "org/kylepitcock/legacyconnector/v1_20_1/migrate/LegacyGson";
        MethodInsnNode create = find(m, helper, "create");
        assertNotNull(create, "builder.create() goes to the layer");
        assertEquals("(Lcom/google/gson/GsonBuilder;)Lcom/google/gson/Gson;", create.desc);
        assertNotNull(find(m, helper, "newGson"), "new Gson() goes to the layer");
        assertNotNull(find(m, "com/google/gson/GsonBuilder", "<init>"), "the builder itself is the mod's");
    }
}
