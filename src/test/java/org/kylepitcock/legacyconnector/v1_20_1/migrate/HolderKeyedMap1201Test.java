package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The colour handler maps as a Forge 1.20.1 mod used them: keyed by delegate. A mod reads vanilla's grass handler with
 * {@code map.get(ForgeRegistries.BLOCKS.getDelegateOrThrow(Blocks.SHORT_GRASS))} to wrap it; on 1.21.1's block-keyed map that was null.
 */
class HolderKeyedMap1201Test {
    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void aDelegateKeyReadsAndWritesTheBlocksEntry() {
        Map<Block, String> real = new HashMap<>();
        real.put(Blocks.SHORT_GRASS, "grass");
        HolderKeyedMap<Block, String> view = new HolderKeyedMap<>(real, Block::builtInRegistryHolder);
        assertEquals("grass", view.get(Blocks.SHORT_GRASS.builtInRegistryHolder()));
        assertEquals("grass", view.get(Blocks.SHORT_GRASS), "the plain block still works");
        assertTrue(view.containsKey(Blocks.SHORT_GRASS.builtInRegistryHolder()));
        view.put(Blocks.FERN.builtInRegistryHolder(), "fern");
        assertEquals("fern", real.get(Blocks.FERN), "a write through a delegate lands under the block");
        view.remove(Blocks.FERN.builtInRegistryHolder());
        assertTrue(!real.containsKey(Blocks.FERN));
    }

    @Test
    void keysComeOutAsDelegates() {
        Map<Block, String> real = new HashMap<>();
        real.put(Blocks.SHORT_GRASS, "grass");
        var view = new HolderKeyedMap<>(real, Block::builtInRegistryHolder);
        var entry = view.entrySet().iterator().next();
        assertSame(Blocks.SHORT_GRASS.builtInRegistryHolder(), entry.getKey());
        entry.setValue("tinted");
        assertEquals("tinted", real.get(Blocks.SHORT_GRASS));
        assertEquals(1, view.size());
    }
}
