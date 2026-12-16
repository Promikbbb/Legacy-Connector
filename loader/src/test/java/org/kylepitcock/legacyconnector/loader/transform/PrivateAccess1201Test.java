package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

class PrivateAccess1201Test {
    /**
     * A mod minecart reads 1.20.1's {@code this.lSteps} (renamed {@code lerpSteps} in 1.21.1, private in both; Forge's transformer or the mod's own opened
     * it): the read is renamed through the Minecraft class above the mod class, and the jar's access transformer opens the renamed field.
     */
    @Test
    void aRenamedPrivateFieldReadThroughAModSubclassIsRenamedAndOpened() {
        ClassNode cart = new ClassNode();
        cart.version = Opcodes.V17;
        cart.access = Opcodes.ACC_PUBLIC;
        cart.name = "mod/ColonyCart";
        cart.superName = "net/minecraft/world/entity/vehicle/AbstractMinecart";
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "steps", "()I", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        FieldInsnNode read = new FieldInsnNode(Opcodes.GETFIELD, cart.name, "lSteps", "I");
        m.instructions.add(read);
        m.instructions.add(new InsnNode(Opcodes.IRETURN));
        cart.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy().add(cart);
        org.junit.jupiter.api.Assumptions.assumeTrue(h.minecraftAncestors(cart.superName).size() > 2, "mc-hierarchy.tsv.gz not on the test classpath");

        Mc1201Migration.apply(cart, h);

        assertEquals("lerpSteps", read.name);
        assertEquals(cart.name, read.owner, "the reference still names the mod class; the JVM finds the field above it");
        assertTrue(PrivateAccess1201.lines(List.of(cart), h).contains("public net.minecraft.world.entity.vehicle.AbstractMinecart lerpSteps"));
    }

    @Test
    void packagePrivateGameMethodsAreIndexedForOpening() {
        // public in 1.20.1, package-private in 1.21.1: LDLib's model renderer calls it (#322)
        assertTrue(McMembers1201.hidden("net/minecraft/client/resources/model/ModelBakery").methods()
                .contains("getModel(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/resources/model/UnbakedModel;"));
    }
}
