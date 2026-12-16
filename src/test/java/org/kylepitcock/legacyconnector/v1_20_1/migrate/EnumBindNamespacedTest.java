package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** The run-time half of a create call made through a mod's own wrapper: the namespaced name it is handed names the constant the loader declared. */
class EnumBindNamespacedTest {
    @Test
    void namespacedNameMapsOntoTheDeclaredField() {
        // EnumExtensions1201.fieldName("twilightforest", "enchanted_forest") declares TWILIGHTFOREST_enchanted_forest
        assertEquals("TWILIGHTFOREST_enchanted_forest", EnumBind.namespacedField("twilightforest:enchanted_forest"));
        assertEquals("MYMOD_a_b", EnumBind.namespacedField("mymod:a/b"));
    }

    @Test
    void otherNamesHaveNoNamespacedForm() {
        assertNull(EnumBind.namespacedField("NONE"));
        assertNull(EnumBind.namespacedField(":x"));
        assertNull(EnumBind.namespacedField("x:"));
        assertNull(EnumBind.namespacedField(null));
    }
}
