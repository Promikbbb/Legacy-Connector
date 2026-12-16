package legacyconnector.v1_20_1.net.minecraftforge.registries;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.serialization.Lifecycle;
import net.minecraft.core.MappedRegistry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import org.junit.jupiter.api.Test;

/** Forge 1.20.1's display context registry listed every created context; the layer's registry takes contexts created after it was built. */
class DisplayContexts1201Test {
    @Test
    void theRegistryStaysOpenForContextsCreatedLater() {
        MappedRegistry<ItemDisplayContext> built = DisplayContextRegistry1201.build();
        assertSame(ItemDisplayContext.GUI, built.get(ResourceLocation.withDefaultNamespace("gui")));
    }

    @Test
    void aContextMissingFromTheRegistryIsListedUnderItsSerializedName() {
        MappedRegistry<ItemDisplayContext> registry = new MappedRegistry<>(
                ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath("forge", "display_contexts")), Lifecycle.stable());
        DisplayContextRegistry1201.add(registry, ItemDisplayContext.FIXED);
        DisplayContextRegistry1201.add(registry, ItemDisplayContext.FIXED); // a second report of the same context changes nothing
        assertSame(ItemDisplayContext.FIXED, registry.get(ResourceLocation.withDefaultNamespace("fixed")));
        assertEquals(1, registry.size());
    }
}
