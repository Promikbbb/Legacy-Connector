package org.kylepitcock.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Metadata values that no state is saved as are drawn as the state the block reads them as (Assets1122.metaAliases). */
class MetaAliases1122Test {
    @BeforeAll static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static IBlockState state(int meta) {
        return (IBlockState) java.lang.reflect.Proxy.newProxyInstance(IBlockState.class.getClassLoader(), new Class<?>[] {IBlockState.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "hashCode" -> meta;
                    case "equals" -> proxy == args[0];
                    case "toString" -> "facing " + meta;
                    default -> null;
                });
    }

    /** A horizontal block as 1.12 wrote one: EnumFacing.byIndex(meta), up and down read as north; saved as the facing's index 2-5. */
    private static final class Horizontal extends Block {
        private final IBlockState[] facing = {state(2), state(3), state(4), state(5)};

        Horizontal() {
            super(Material.WOOD);
        }

        @Override
        public IBlockState getStateFromMeta(int meta) {
            int index = meta % 6;
            return facing[index < 2 ? 0 : index - 2];
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            for (int i = 0; i < 4; i++) if (facing[i] == state) return i + 2;
            return 0;
        }
    }

    @Test void valuesWithoutAStateTakeTheValueTheirStateIsSavedAs() {
        int[] alias = Assets1122.metaAliases(new Horizontal(), Set.of(2, 3, 4, 5));
        assertNotNull(alias);
        assertEquals(2, alias[0], "down reads as north");
        assertEquals(2, alias[1], "up reads as north");
        for (int m = 2; m <= 5; m++) assertEquals(m, alias[m], "a saved value is drawn as itself");
        assertEquals(2, alias[6], "6 reads as byIndex(0), north");
        assertEquals(5, alias[11]);
    }

    @Test void blocksWhoseValuesAllHaveStatesNeedNoAliases() {
        Block plain = new Block(Material.ROCK) {
            private final IBlockState[] states = java.util.stream.IntStream.range(0, 16).mapToObj(MetaAliases1122Test::state).toArray(IBlockState[]::new);

            @Override
            public IBlockState getStateFromMeta(int meta) {
                return states[meta];
            }

            @Override
            public int getMetaFromState(IBlockState state) {
                for (int i = 0; i < 16; i++) if (states[i] == state) return i;
                return 0;
            }
        };
        java.util.Set<Integer> all = new java.util.HashSet<>();
        for (int i = 0; i < 16; i++) all.add(i);
        assertNull(Assets1122.metaAliases(plain, all));
    }
}
