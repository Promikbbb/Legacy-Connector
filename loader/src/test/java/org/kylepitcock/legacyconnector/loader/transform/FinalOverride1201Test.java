package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A 1.20.1 mod class that overrides a game method that is final in 1.21.1 fails to load ("overrides final method": Create's DeployerFakePlayer.eat,
 * Placebo's DynamicRegistry.getContext); its jar gets an access transformer line that removes that method's {@code final}, the access kept.
 */
class FinalOverride1201Test implements Opcodes {
    private static final String EAT = "(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;";
    private static final String CONTEXT = "()Lnet/neoforged/neoforge/common/conditions/ICondition$IContext;";

    private static ClassNode cls(String name, String sup, String method, String desc) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = sup;
        n.methods.add(new MethodNode(ACC_PUBLIC, method, desc, null, null));
        return n;
    }

    private static Set<String> opened(ClassNode... nodes) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        for (ClassNode n : nodes) h.add(n);
        ClassShape1201 shape = new ClassShape1201();
        for (ClassNode n : nodes) shape.openFinalOverrides(n, h);
        return shape.openedMethods;
    }

    @Test
    void anOverrideOfAFinalPublicMethodOpensIt() {
        // a fake player two levels down from LivingEntity, as Create's is (FakePlayer -> ServerPlayer -> Player -> LivingEntity)
        Set<String> lines = opened(cls("mod/DeployerFakePlayer", "net/neoforged/neoforge/common/util/FakePlayer", "eat", EAT));
        assertEquals(Set.of("public-f net.minecraft.world.entity.LivingEntity eat" + EAT), lines);
    }

    @Test
    void anOverrideOfAFinalProtectedMethodKeepsItProtected() {
        Set<String> lines = opened(cls("mod/DynamicRegistry", "net/neoforged/neoforge/resource/ContextAwareReloadListener", "getContext", CONTEXT));
        assertEquals(Set.of("protected-f net.neoforged.neoforge.resource.ContextAwareReloadListener getContext" + CONTEXT), lines);
    }

    /**
     * A class that is final in 1.21.1 (the record {@code MapDecoration}) is opened for a mod class that extends it, but its record methods stay final: a
     * 1.20.1 decoration subclass that overrides {@code equals}/{@code hashCode} (Twilight Forest's map decorations) needs those opened too.
     */
    @Test
    void overridesOfARecordsFinalMethodsOpenThem() {
        String deco = "net/minecraft/world/level/saveddata/maps/MapDecoration";
        ClassNode c = cls("mod/MapIcon", deco, "equals", "(Ljava/lang/Object;)Z");
        c.methods.add(new MethodNode(ACC_PUBLIC, "hashCode", "()I", null, null));
        assertEquals(Set.of("public-f net.minecraft.world.level.saveddata.maps.MapDecoration equals(Ljava/lang/Object;)Z",
                "public-f net.minecraft.world.level.saveddata.maps.MapDecoration hashCode()I"), opened(c));
    }

    @Test
    void ordinaryOverridesAndOwnMethodsOpenNothing() {
        assertTrue(opened(cls("mod/Plain", "net/minecraft/world/entity/LivingEntity", "tick", "()V")).isEmpty());
        assertTrue(opened(cls("mod/Own", "java/lang/Object", "eat", EAT)).isEmpty());
    }

    @Test
    void theListHasBothCases() {
        assertEquals("public", ClassShape1201.finalMethods().get("net/minecraft/world/entity/LivingEntity eat" + EAT));
        assertEquals("protected", ClassShape1201.finalMethods().get("net/neoforged/neoforge/resource/ContextAwareReloadListener getContext" + CONTEXT));
    }

    /**
     * A method that became final before 1.20.1 is listed too: jars of the older forward stages (1.18.2, 1.16.5) override it ({@code CropBlock.isMaxAge}
     * was open in 1.18.2). A 1.20.1 jar cannot override such a method, so listing it opens nothing for 1.20.1 jars.
     */
    @Test
    void aMethodFinalBefore1201IsListedForOlderJars() {
        assertEquals("public", ClassShape1201.finalMethods().get("net/minecraft/world/level/block/CropBlock isMaxAge(Lnet/minecraft/world/level/block/state/BlockState;)Z"));
    }
}
