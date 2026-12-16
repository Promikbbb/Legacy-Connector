package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.loader.transform.mixin1201.TargetRemap;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * {@code mixin-targets.tsv} rows (forms of {@link TargetRemap}): parameters reordered or removed, a parameter derived from a new one by a helper, a packed
 * value split into old floats, and a return type that became void (the handler's CallbackInfoReturnable is rebuilt). Each on a synthetic mixin run through
 * the whole proof against the real 1.21.1 member index.
 */
class Mixin1201TargetRemapTest implements Opcodes {
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String CI = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";
    private static final String CIR = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;";
    private static final String TRACKER = "Lnet/minecraft/client/DeltaTracker;";
    private static final String POSE = "Lcom/mojang/blaze3d/vertex/PoseStack;";
    private static final String VC = "Lcom/mojang/blaze3d/vertex/VertexConsumer;";
    private static final String M4 = "Lorg/joml/Matrix4f;";

    private static ClassNode mixin(String name, String target) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = "java/lang/Object";
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        a.values = new ArrayList<>(List.of("value", new ArrayList<Object>(List.of(Type.getObjectType(target)))));
        n.invisibleAnnotations = new ArrayList<>(List.of(a));
        return n;
    }

    private static MethodNode handler(ClassNode n, String name, String desc, String selector) {
        MethodNode m = new MethodNode(ACC_PRIVATE, name, desc, null, null);
        int slot = 1;
        for (Type t : Type.getArgumentTypes(desc)) {
            m.instructions.add(new VarInsnNode(t.getOpcode(ILOAD), slot));
            m.instructions.add(new InsnNode(t.getSize() == 2 ? POP2 : POP));
            slot += t.getSize();
        }
        m.instructions.add(new InsnNode(RETURN));
        m.maxLocals = slot;
        m.maxStack = 2;
        AnnotationNode a = new AnnotationNode(INJECT);
        a.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of(selector))));
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "HEAD"));
        a.values.add("at");
        a.values.add(new ArrayList<Object>(List.of(at)));
        m.invisibleAnnotations = new ArrayList<>(List.of(a));
        n.methods.add(m);
        return m;
    }

    private static Mixin1201.Stats run(ClassNode n) {
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        return st;
    }

    private static MethodNode find(ClassNode n, String name) {
        for (MethodNode m : n.methods) if (m.name.equals(name)) return m;
        return null;
    }

    private static long calls(MethodNode m, String name) {
        long c = 0;
        for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode mi && mi.name.equals(name)) c++;
        return c;
    }

    /** ATM7 run 95: YUNG's API fills its own data when 1.18.2's Beardifier constructor returns; 1.21.1 builds a Beardifier through a static factory. */
    @Test
    void anInjectIntoAMovedConstructorTargetsTheLayersMethod_beardifier() {
        ClassNode n = mixin("m/BeardifierMixin", "net/minecraft/world/level/levelgen/Beardifier");
        MethodNode h = handler(n, "onInit", "(Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/chunk/ChunkAccess;" + CI + ")V", "<init>");
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, "the inject stays");
        AnnotationNode a = h.invisibleAnnotations.get(0);
        assertEquals(INJECT, a.desc);
        @SuppressWarnings("unchecked")
        List<Object> method = (List<Object>) a.values.get(a.values.indexOf("method") + 1);
        assertEquals("lc$constructed(Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/chunk/ChunkAccess;)V", method.get(0));
    }

    @Test
    void helperDerivedParameters_gameRendererRender() {
        ClassNode n = mixin("m/RenderMixin", "net/minecraft/client/renderer/GameRenderer");
        handler(n, "onRender", "(FJZ" + CI + ")V", "render(FJZ)V");
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onRender$mcc1201");
        assertNotNull(w);
        assertEquals("(" + TRACKER + "Z" + CI + ")V", w.desc);
        assertEquals(1, calls(w, "partialTick"));
        assertEquals(1, calls(w, "noTime"));
        assertEquals(1, st.repair.repaired);
        assertEquals(0, st.repair.dropped);
    }

    @Test
    void packedColourSplitIntoFloats_modelPartRender() {
        ClassNode n = mixin("m/PartMixin", "net/minecraft/client/model/geom/ModelPart");
        handler(n, "onRender", "(" + POSE + VC + "IIFFFF" + CI + ")V", "render(" + POSE + VC + "IIFFFF)V");
        run(n);
        MethodNode w = find(n, "onRender$mcc1201");
        assertNotNull(w);
        assertEquals("(" + POSE + VC + "III" + CI + ")V", w.desc);
        assertEquals(1, calls(w, "colorRed"));
        assertEquals(1, calls(w, "colorGreen"));
        assertEquals(1, calls(w, "colorBlue"));
        assertEquals(1, calls(w, "colorAlpha"));
    }

    @Test
    void modelRowAppliesToEverySubclass_renderToBuffer() {
        // the row names Model; a mixin into a concrete model (it overrides renderToBuffer in both versions) is adapted the same way
        for (String model : new String[] {"net/minecraft/client/model/HierarchicalModel", "net/minecraft/client/model/AgeableListModel",
                "net/minecraft/client/renderer/entity/EnderDragonRenderer$DragonModel"}) {
            ClassNode n = mixin("m/ModelMixin", model);
            handler(n, "onRender", "(" + POSE + VC + "IIFFFF" + CI + ")V", "renderToBuffer(" + POSE + VC + "IIFFFF)V");
            Mixin1201.Stats st = run(n);
            MethodNode w = find(n, "onRender$mcc1201");
            assertNotNull(w, model);
            assertEquals("(" + POSE + VC + "III" + CI + ")V", w.desc);
            assertEquals(1, calls(w, "colorAlpha"));
            assertEquals(1, st.repair.repaired, model);
        }
    }

    @Test
    void droppedPredicateParameter_fluidPushing() {
        ClassNode n = mixin("m/FluidMixin", "net/minecraft/world/entity/Entity");
        handler(n, "onPush", "(Ljava/util/function/Predicate;" + CI + ")V", "updateFluidHeightAndDoFluidPushing(Ljava/util/function/Predicate;)V");
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onPush$mcc1201");
        assertNotNull(w);
        assertEquals("(" + CI + ")V", w.desc);
        assertEquals(1, calls(w, "anyFluid"));
        assertEquals(1, st.repair.repaired);
    }

    @Test
    void ambiguousAddedParameterPicksTheMappedIndex_renderClouds() {
        ClassNode n = mixin("m/CloudMixin", "net/minecraft/client/renderer/LevelRenderer");
        handler(n, "onClouds", "(" + POSE + M4 + "FDDD" + CI + ")V", "renderClouds(" + POSE + M4 + "FDDD)V");
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onClouds$mcc1201");
        assertNotNull(w);
        assertEquals("(" + POSE + M4 + M4 + "FDDD" + CI + ")V", w.desc);
        // old matrix = the second new matrix (slot 3: this, poseStack, frustum, projection)
        boolean readsProjection = false;
        for (AbstractInsnNode i : w.instructions) if (i instanceof VarInsnNode v && v.getOpcode() == ALOAD && v.var == 3) readsProjection = true;
        assertTrue(readsProjection);
        assertEquals(1, st.repair.repaired);
    }

    @Test
    void returnTypeBecameVoid_chatScreenHandleChatInput() {
        ClassNode n = mixin("m/ChatMixin", "net/minecraft/client/gui/screens/ChatScreen");
        MethodNode h = handler(n, "onInput", "(Ljava/lang/String;Z" + CIR + ")V", "handleChatInput(Ljava/lang/String;Z)Z");
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onInput$mcc1201");
        assertNotNull(w, "a wrapper taking the plain CallbackInfo");
        assertEquals("(Ljava/lang/String;Z" + CI + ")V", w.desc);
        assertEquals(1, calls(w, "returnableOf"), "the old handler gets a returnable made from the info");
        assertEquals(1, calls(w, "propagate"), "a cancel of the returnable cancels the info");
        assertEquals("(Ljava/lang/String;Z" + CIR + ")V", h.desc, "the original handler is untouched");
        assertEquals(1, st.repair.repaired);
    }

    @Test
    void droppedAndLeadingParameters_dropCustomDeathLootAndFinalizeSpawn() {
        ClassNode n = mixin("m/SkeletonMixin", "net/minecraft/world/entity/monster/Skeleton");
        handler(n, "onLoot", "(Lnet/minecraft/world/damagesource/DamageSource;IZ" + CI + ")V", "dropCustomDeathLoot(Lnet/minecraft/world/damagesource/DamageSource;IZ)V");
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onLoot$mcc1201");
        assertNotNull(w);
        assertEquals("(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;Z" + CI + ")V", w.desc);
        assertEquals(1, calls(w, "zeroInt"), "the removed looting level is zero");
        assertEquals(1, st.repair.repaired);

        ClassNode m = mixin("m/MobMixin", "net/minecraft/world/entity/Mob");
        String spawnData = "Lnet/minecraft/world/entity/SpawnGroupData;";
        handler(m, "onSpawn", "(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/world/DifficultyInstance;Lnet/minecraft/world/entity/MobSpawnType;" + spawnData
                + "Lnet/minecraft/nbt/CompoundTag;" + CIR + ")V", "finalizeSpawn");
        run(m);
        // a name-only selector without a refmap: the table's one old signature that starts with the handler's parameters is used
        MethodNode ws = find(m, "onSpawn$mcc1201");
        assertNotNull(ws);
        assertEquals("(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/world/DifficultyInstance;Lnet/minecraft/world/entity/MobSpawnType;" + spawnData + CIR + ")V", ws.desc);
        assertEquals(1, calls(ws, "nullTag"));
    }

    @Test
    void staticTargetBecameInstanceWithCancelHook_crossbowShootProjectile() {
        // #367: 1.20.1's static per-ammo CrossbowItem.shootProjectile; 1.21.1's is an instance method handed the projectile already built
        ClassNode n = mixin("m/CrossbowMixin", "net/minecraft/world/item/CrossbowItem");
        String old = "(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/InteractionHand;"
                + "Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;FZFFF)V";
        MethodNode h = handler(n, "shootNuke", old.substring(0, old.length() - 2) + CI + ")V", "Lnet/minecraft/world/item/CrossbowItem;shootProjectile" + old);
        h.access = ACC_PRIVATE | ACC_STATIC;
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "shootNuke$mcc1201");
        assertNotNull(w);
        assertEquals("(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/projectile/Projectile;IFFFLnet/minecraft/world/entity/LivingEntity;" + CI + ")V", w.desc);
        assertEquals(0, w.access & ACC_STATIC, "the injection target is an instance method now: the wrapper is one too");
        assertEquals(1, calls(w, "ammoOf"));
        assertEquals(1, calls(w, "discardIfCancelled"), "a cancelled shot does not leave the built projectile in the level");
        boolean callsStatic = false;
        for (AbstractInsnNode i : w.instructions) if (i instanceof MethodInsnNode mi && mi.name.equals("shootNuke") && mi.getOpcode() == INVOKESTATIC) callsStatic = true;
        assertTrue(callsStatic, "the mod's static handler is called statically");
        assertEquals(1, st.repair.repaired);
        assertEquals(0, st.repair.dropped);
    }

    @Test
    void handlerThatDoesNotMatchTheOldShapeIsNotWrapped() {
        ClassNode n = mixin("m/BadMixin", "net/minecraft/client/renderer/GameRenderer");
        // captures (long) where the old target has (float): not a prefix of the old signature
        handler(n, "onRender", "(J" + CI + ")V", "render(FJZ)V");
        Mixin1201.Stats st = run(n);
        assertNull(find(n, "onRender$mcc1201"));
        assertEquals(0, st.repair.repaired);
    }

    @Test
    void subclassOfARemappedMethodFollowsTheRow_finalizeSpawnOfZombie() {
        // the table names Mob/AbstractSkeleton/WitherSkeleton; a mixin into any other mob overriding finalizeSpawn changed with them
        String lvl = "Lnet/minecraft/world/level/ServerLevelAccessor;";
        String diff = "Lnet/minecraft/world/DifficultyInstance;";
        String type = "Lnet/minecraft/world/entity/MobSpawnType;";
        String grp = "Lnet/minecraft/world/entity/SpawnGroupData;";
        String tag = "Lnet/minecraft/nbt/CompoundTag;";
        ClassNode n = mixin("m/ZombieMixin", "net/minecraft/world/entity/monster/Zombie");
        handler(n, "onSpawn", "(" + lvl + diff + type + grp + tag + CIR + ")V", "finalizeSpawn(" + lvl + diff + type + grp + tag + ")" + grp);
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onSpawn$mcc1201");
        assertNotNull(w);
        assertEquals("(" + lvl + diff + type + grp + CIR + ")V", w.desc);
        assertEquals(1, calls(w, "nullTag"));
        assertEquals(0, st.repair.dropped);
    }

    @Test
    void holderParameterUnwrappedForTheOldHandler_itemStackEnchant() {
        ClassNode n = mixin("m/EnchantMixin", "net/minecraft/world/item/ItemStack");
        handler(n, "onEnchant", "(Lnet/minecraft/world/item/enchantment/Enchantment;I" + CI + ")V", "enchant(Lnet/minecraft/world/item/enchantment/Enchantment;I)V");
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onEnchant$mcc1201");
        assertNotNull(w);
        assertEquals("(Lnet/minecraft/core/Holder;I" + CI + ")V", w.desc);
        assertEquals(1, calls(w, "enchantmentOf"));
        assertEquals(0, st.repair.dropped);
    }

    private static final String MRV = "Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;";
    private static final String ATTACH = "(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/EntityDimensions;F)Lnet/minecraft/world/phys/Vec3;";

    @Test
    void pureRenameTakesTheNewName_fireBlockTryCatchFire() {
        String d = "(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;ILnet/minecraft/util/RandomSource;ILnet/minecraft/core/Direction;)V";
        ClassNode n = mixin("m/FireMixin", "net/minecraft/world/level/block/FireBlock");
        MethodNode h = handler(n, "onBurn", "(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;ILnet/minecraft/util/RandomSource;ILnet/minecraft/core/Direction;" + CI + ")V", "tryCatchFire" + d);
        Mixin1201.Stats st = run(n);
        AnnotationNode a = h.invisibleAnnotations.get(0);
        assertEquals(List.of("checkBurnOut" + d), a.values.get(1));
        assertEquals(0, st.repair.dropped);
    }

    @Test
    void injectIntoReturnTypeThatChangedIsWrapped_boatMountedHeight() {
        ClassNode n = mixin("m/BoatMixin", "net/minecraft/world/entity/vehicle/Boat");
        handler(n, "onHeight", "(" + CIR + ")V", "getMountedHeightOffset()D");
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onHeight$mcc1201");
        assertNotNull(w);
        assertEquals(ATTACH.substring(0, ATTACH.indexOf(')')) + CIR + ")V", w.desc);
        assertEquals(1, calls(w, "attachmentToHeight"));
        assertEquals(1, calls(w, "heightToAttachment"));
        assertEquals(1, calls(w, "propagateValue"));
        assertEquals(0, st.repair.dropped);
    }

    @Test
    void modifyReturnValueOfReturnTypeThatChangedIsWrapped_boatMountedHeight() {
        ClassNode n = mixin("m/BoatMrv", "net/minecraft/world/entity/vehicle/Boat");
        MethodNode m = new MethodNode(ACC_PRIVATE, "scale", "(D)D", null, null);
        m.instructions.add(new VarInsnNode(DLOAD, 1));
        m.instructions.add(new InsnNode(DRETURN));
        m.maxLocals = 3;
        m.maxStack = 2;
        AnnotationNode a = new AnnotationNode(MRV);
        a.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of("getMountedHeightOffset()D"))));
        m.invisibleAnnotations = new ArrayList<>(List.of(a));
        n.methods.add(m);
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "scale$mcc1201");
        assertNotNull(w);
        assertEquals("(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/EntityDimensions;F)Lnet/minecraft/world/phys/Vec3;", w.desc);
        assertEquals(1, calls(w, "scale"));
        assertEquals(0, st.repair.dropped);
        assertTrue(w.invisibleAnnotations.contains(a));
    }

    @Test
    void everyRowOfTheTableResolvesAgainstTheIndex() throws Exception {
        int rows = 0;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                TargetRemap.class.getClassLoader().getResourceAsStream("legacyconnector/forward/1.20.1/mixin-targets.tsv"), StandardCharsets.UTF_8))) {
            for (String line; (line = r.readLine()) != null; ) {
                if (!line.startsWith("M\t")) continue;
                String[] f = line.split("\t", -1);
                TargetRemap.Entry e = TargetRemap.method(f[1], f[2], f[3]);
                assertNotNull(e, line);
                String name = TargetRemap.renamed(f[1], f[2]); // R rows: the 1.21.1 name of a renamed method
                assertTrue(McMembers1201.get(f[1]).methods().contains(name + e.newDesc()), "1.21.1 has " + f[1] + "." + name + e.newDesc());
                assertEquals(Type.getArgumentTypes(f[3]).length, e.argMap().size(), "one source per old parameter: " + line);
                rows++;
            }
        }
        assertTrue(rows >= 15, "rows read: " + rows);
    }

    /** ATM9: Balm bakes its mods' models at the return of ModelBakery.bakeModels, whose sprite function became a TextureGetter. */
    @Test
    void spriteFunctionFromTheTextureGetter_modelBakeryBakeModels() {
        ClassNode n = mixin("m/ModelBakeryMixin", "net/minecraft/client/resources/model/ModelBakery");
        handler(n, "onBake", "(Ljava/util/function/BiFunction;" + CI + ")V", "bakeModels(Ljava/util/function/BiFunction;)V");
        Mixin1201.Stats st = run(n);
        MethodNode w = find(n, "onBake$mcc1201");
        assertNotNull(w);
        assertEquals("(Lnet/minecraft/client/resources/model/ModelBakery$TextureGetter;" + CI + ")V", w.desc);
        assertEquals(1, calls(w, "spriteFunction"));
        assertEquals(0, st.repair.dropped);
    }
}
