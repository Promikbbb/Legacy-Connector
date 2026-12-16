package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * 1.20.1's {@code EnchantmentCategory} was an enum: javac's switch over one ({@code switch (category)}) reads {@code ordinal()} of each constant into a
 * switch map when the mod class loads (a tool's enchantability check); without it the class failed to initialise.
 */
class LegacyEnchantmentCategoryOrdinalTest {
    @Test
    void ordinalsArePositionsInValues() {
        LegacyEnchantmentCategory[] all = LegacyEnchantmentCategory.values();
        for (int i = 0; i < all.length; i++) assertEquals(i, all[i].ordinal(), all[i].name());
        assertEquals(0, LegacyEnchantmentCategory.ARMOR.ordinal());
    }

    @Test
    void anAddedCategoryComesLast() {
        int before = LegacyEnchantmentCategory.values().length;
        LegacyEnchantmentCategory added = LegacyEnchantmentCategory.create("TEST_ORDINAL", item -> false);
        assertEquals(before, added.ordinal());
    }
}
