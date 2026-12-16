package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.objectweb.asm.Opcodes.ACC_ABSTRACT;
import static org.objectweb.asm.Opcodes.ACC_INTERFACE;
import static org.objectweb.asm.Opcodes.ACC_PUBLIC;
import static org.objectweb.asm.Opcodes.V17;

import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Forge 1.20.1 keyed {@code BlockColors.blockColors} and {@code ItemColors.itemColors} by registry delegate; 1.21.1 keys them by block/item, with the same
 * erased type ({@code Map}). An {@code @Accessor} of such a field (a mod wrapping vanilla's grass colours) goes to the field's {@code $get$} row, a
 * holder-keyed view, like the accessor of a retyped field. Before, the accessor applied, the mod looked up a delegate, got null and threw while chunks
 * were meshed.
 */
class RekeyedAccessor1201Test {
    private static ClassNode accessor(String name, String target, String field, String method) {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        c.name = name;
        c.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, method, "()Ljava/util/Map;", null, null);
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        a.values = new ArrayList<>(java.util.List.of("value", field));
        m.visibleAnnotations = new ArrayList<>(java.util.List.of(a));
        c.methods.add(m);
        return c;
    }

    @Test
    void anAccessorOfTheBlockColourMapGoesToTheHolderKeyedView() {
        ClassNode c = accessor("test/BlockColorsAccessor", "net/minecraft/client/color/block/BlockColors", "blockColors", "mod$getBlockColors");
        Mixin1201.Stats st = new Mixin1201.Stats();
        int n = Mixin1201.standInRetypedAccessors(c, "net/minecraft/client/color/block/BlockColors", new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        assertEquals(1, n);
        assertTrue(c.methods.isEmpty(), "the accessor leaves the interface: its call sites go to the helper");
        var retyped = st.retypedAccessors.get("test/BlockColorsAccessor.mod$getBlockColors()Ljava/util/Map;");
        assertNotNull(retyped);
        assertTrue(retyped.toString().contains("blockColorsByHolder"), retyped.toString());
    }

    @Test
    void anAccessorOfTheItemColourMapGoesToTheHolderKeyedView() {
        ClassNode c = accessor("test/ItemColorsAccessor", "net/minecraft/client/color/item/ItemColors", "itemColors", "mod$getItemColors");
        Mixin1201.Stats st = new Mixin1201.Stats();
        assertEquals(1, Mixin1201.standInRetypedAccessors(c, "net/minecraft/client/color/item/ItemColors", new Mc1201Hierarchy(), Mc1201Tables.get(), st));
        assertTrue(st.retypedAccessors.get("test/ItemColorsAccessor.mod$getItemColors()Ljava/util/Map;").toString().contains("itemColorsByHolder"));
    }

    @Test
    void anAccessorOfAnUnchangedMapFieldStays() {
        // BlockColors.coloringStates kept both its erased type and its key type: nothing to stand in
        ClassNode c = accessor("test/StatesAccessor", "net/minecraft/client/color/block/BlockColors", "coloringStates", "mod$getColoringStates");
        assertEquals(0, Mixin1201.standInRetypedAccessors(c, "net/minecraft/client/color/block/BlockColors", new Mc1201Hierarchy(), Mc1201Tables.get(),
                new Mixin1201.Stats()));
        assertEquals(1, c.methods.size());
    }
}
