package org.kylepitcock.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Models made at runtime name Forge 1.20.1's loaders ({@code forge:empty}, {@code forge:bucket}...): each one answers with NeoForge's loader. */
class ForgeModelLoaders1201Test {
    @Test
    void everyForgeLoaderNameGoesToANeoForgeLoader() {
        assertEquals("empty", ForgeModelLoaders1201.ALIASES.get("empty"));
        assertEquals("fluid_container", ForgeModelLoaders1201.ALIASES.get("fluid_container"));
        assertEquals("fluid_container", ForgeModelLoaders1201.ALIASES.get("bucket"));
        assertEquals("item_layers", ForgeModelLoaders1201.ALIASES.get("item-layers"));
        // the loaders ClientNeoForgeMod registers under neoforge: in 1.21.1
        assertEquals(Set.of("empty", "elements", "obj", "fluid_container", "composite", "item_layers", "separate_transforms"),
                new HashSet<>(ForgeModelLoaders1201.ALIASES.values()));
    }
}
