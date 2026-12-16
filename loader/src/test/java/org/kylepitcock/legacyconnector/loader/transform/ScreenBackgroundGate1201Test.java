package org.kylepitcock.legacyconnector.loader.transform;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A legacy screen gets the background gate (1.20.1 drew a background only when the screen asked for one); a mixin class that extends {@code Screen}
 * to compile against it must not: its members are merged into the target (AbstractContainerScreen), and the gate hid every container screen's panel.
 */
class ScreenBackgroundGate1201Test {
    private static final String DESC = "(Lnet/minecraft/client/gui/GuiGraphics;IIF)V";

    private static ClassNode screen(String name, boolean mixin) {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V17;
        n.access = Opcodes.ACC_PUBLIC;
        n.name = name;
        n.superName = "net/minecraft/client/gui/screens/Screen";
        n.interfaces = new ArrayList<>();
        if (mixin) {
            n.access |= Opcodes.ACC_ABSTRACT;
            n.invisibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;")));
        }
        return n;
    }

    private static boolean hasGate(ClassNode n) {
        for (MethodNode m : n.methods) if (m.name.equals("renderBackground") && m.desc.equals(DESC)) return true;
        return false;
    }

    @Test
    void aLegacyScreenGetsTheGate() {
        ClassNode n = screen("my/MenuScreen", false);
        Mc1201Migration.apply(n, new Mc1201Hierarchy().add(n));
        assertTrue(hasGate(n));
    }

    @Test
    void aMixinExtendingScreenDoesNotGetTheGate() {
        ClassNode n = screen("my/mixin/ContainerScreenMixin", true);
        Mc1201Migration.apply(n, new Mc1201Hierarchy().add(n));
        assertFalse(hasGate(n));
    }
}
