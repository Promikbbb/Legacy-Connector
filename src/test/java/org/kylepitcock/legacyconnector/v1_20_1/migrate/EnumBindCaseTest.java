package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

/**
 * A mod's wrapper that upper-cases the name on the way ({@code "MODID_" + name.toUpperCase()}) asks for MODID_NAME; the loader declared MODID_name from
 * the caller's constant. The declared constant is found; a game constant (all upper case) is never picked by a case-insensitive match.
 */
class EnumBindCaseTest {
    @SuppressWarnings("unused")
    enum Display { NONE, FIXED, TCONSTRUCT_melter }

    @Test
    void anUpperCasedNameFindsTheDeclaredConstant() {
        assertSame(Display.TCONSTRUCT_melter, EnumBind.declared(Display.class, "TCONSTRUCT_MELTER"));
    }

    @Test
    void aGameConstantIsNotMatchedByCase() {
        assertNull(EnumBind.declared(Display.class, "fixed"));
        assertSame(Display.FIXED, EnumBind.declared(Display.class, "FIXED"));
    }
}
