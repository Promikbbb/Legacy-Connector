package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.stats.RecipeBookSettings;
import net.minecraft.world.inventory.RecipeBookType;
import org.kylepitcock.legacyconnector.core.LegacyEnums;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A recipe book type added at run time is saved and read with the player's settings, and copying the settings does not miss it. */
class RecipeBookTypes1201Test {
    private static RecipeBookType type;

    @BeforeAll
    static void boot() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        RecipeBookSettings.read(new CompoundTag()); // the settings class takes its keys before the mod adds its type, as in the game
        type = LegacyEnums.add(RecipeBookType.class, "LCTEST_GRINDER", new Class<?>[0], new Object[0]);
        RecipeBookTypes1201.addTagFields(type);
    }

    @Test
    void keysFollowNeoForgesFormForExtensionTypes() {
        assertEquals("isLctestGrinderGuiOpen", RecipeBookTypes1201.keys(type).getFirst());
        assertEquals("isLctestGrinderFilteringCraftable", RecipeBookTypes1201.keys(type).getSecond());
    }

    @Test
    void savedSettingsOfTheAddedTypeAreReadAndCopied() {
        RecipeBookSettings settings = new RecipeBookSettings();
        settings.setOpen(type, true);
        CompoundTag tag = new CompoundTag();
        settings.write(tag);
        assertTrue(tag.getBoolean("isLctestGrinderGuiOpen"));

        RecipeBookSettings read = RecipeBookSettings.read(tag);
        assertTrue(read.isOpen(type));
        // what loading a player does: replaceFrom goes through every type, the added one included
        assertDoesNotThrow(() -> new RecipeBookSettings().replaceFrom(RecipeBookSettings.read(new CompoundTag())));
    }
}
