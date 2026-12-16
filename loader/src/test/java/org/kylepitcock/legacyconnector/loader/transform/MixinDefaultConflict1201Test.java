package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.objectweb.asm.Opcodes.ACC_ABSTRACT;
import static org.objectweb.asm.Opcodes.ACC_INTERFACE;
import static org.objectweb.asm.Opcodes.ACC_PUBLIC;
import static org.objectweb.asm.Opcodes.ACONST_NULL;
import static org.objectweb.asm.Opcodes.ARETURN;
import static org.objectweb.asm.Opcodes.DCONST_0;
import static org.objectweb.asm.Opcodes.DRETURN;
import static org.objectweb.asm.Opcodes.INVOKESPECIAL;
import static org.objectweb.asm.Opcodes.V17;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A 1.20.1 library mixes its own interface into {@code Attribute}; NeoForge 21 gives {@code Attribute} {@code IAttributeExtension}, which adopted the same
 * default methods. The class then inherits two defaults and every call throws "Conflicting default methods" (a pack's client crashed in a tooltip). The
 * mixin gets an explicit method calling the library's default, the one 1.20.1 had.
 */
class MixinDefaultConflict1201Test {
    private static final String BASE_DESC = "(DDZLnet/minecraft/world/item/TooltipFlag;)Lnet/minecraft/network/chat/MutableComponent;";

    private static ClassNode libraryInterface() {
        ClassNode lib = new ClassNode();
        lib.version = V17;
        lib.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        lib.name = "test/lib/IFormattable";
        lib.superName = "java/lang/Object";
        MethodNode clash = new MethodNode(ACC_PUBLIC, "toBaseComponent", BASE_DESC, null, null);
        clash.instructions.add(new InsnNode(ACONST_NULL));
        clash.instructions.add(new InsnNode(ARETURN));
        lib.methods.add(clash);
        MethodNode own = new MethodNode(ACC_PUBLIC, "getBonusBaseValue", "(Lnet/minecraft/world/item/ItemStack;)D", null, null);
        own.instructions.add(new InsnNode(DCONST_0));
        own.instructions.add(new InsnNode(DRETURN));
        lib.methods.add(own);
        return lib;
    }

    private static ClassNode mixin() {
        ClassNode m = new ClassNode();
        m.version = V17;
        m.access = ACC_PUBLIC;
        m.name = "test/lib/mixin/AttributeMixin";
        m.superName = "java/lang/Object";
        m.interfaces = new java.util.ArrayList<>(List.of("test/lib/IFormattable"));
        return m;
    }

    @Test
    void aDefaultAlsoDeclaredByAnExtensionInterfaceGetsAnExplicitMethod() {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        ClassNode lib = libraryInterface();
        ClassNode mixin = mixin();
        h.add(lib);
        h.add(mixin);
        assertEquals(1, Mixin1201.resolveDefaultConflicts(mixin, "net/minecraft/world/entity/ai/attributes/Attribute", h));
        MethodNode added = mixin.methods.get(0);
        assertEquals("toBaseComponent", added.name);
        assertEquals(BASE_DESC, added.desc);
        MethodInsnNode call = null;
        for (var in : added.instructions) if (in instanceof MethodInsnNode mi && mi.getOpcode() == INVOKESPECIAL) call = mi;
        assertTrue(call != null && call.owner.equals("test/lib/IFormattable") && call.itf, "calls the library interface's default");
        assertTrue(mixin.methods.stream().noneMatch(m -> m.name.equals("getBonusBaseValue")), "a default nobody else declares stays a default");
    }

    @Test
    void nothingIsAddedForATargetWithoutTheClash() {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        ClassNode lib = libraryInterface();
        ClassNode mixin = mixin();
        h.add(lib);
        h.add(mixin);
        assertEquals(0, Mixin1201.resolveDefaultConflicts(mixin, "net/minecraft/world/item/Item", h));
        assertTrue(mixin.methods.isEmpty());
    }

    @Test
    void theAttributeInheritsToBaseComponentOnlyFromAnInterface() {
        assertTrue(Mixin1201.inheritsInterfaceMethod("net/minecraft/world/entity/ai/attributes/Attribute", "toBaseComponent" + BASE_DESC, new Mc1201Hierarchy()));
        assertFalse(Mixin1201.inheritsInterfaceMethod("net/minecraft/world/entity/ai/attributes/Attribute", "getDescriptionId()Ljava/lang/String;", new Mc1201Hierarchy()));
    }
}
