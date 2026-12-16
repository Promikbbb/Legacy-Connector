package org.kylepitcock.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyInteger;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.item.ItemBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Subtypes of a block item that no creative tab lists: every meta the block reads back and drops is an item of its own. */
class UnlistedBlockSubtypes1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final PropertyInteger TYPE = PropertyInteger.create("type", 0, 3);
    private static final PropertyInteger WOOD = PropertyInteger.create("wood", 0, 3);
    private static final PropertyInteger AXIS = PropertyInteger.create("axis", 0, 3);

    /** A machine block of four types, hidden from the creative tabs, dropping its own type. */
    private static class MachineBlock extends Block {
        MachineBlock() { super(Material.IRON); }
        @Override public BlockStateContainer createBlockState() { return new BlockStateContainer(this, TYPE); }
        @Override public int getMetaFromState(IBlockState state) { return state.getValue(TYPE); }
        @Override public IBlockState getStateFromMeta(int meta) { return getDefaultState().withProperty(TYPE, meta & 3); }
        @Override public int damageDropped(IBlockState state) { return getMetaFromState(state); }
    }

    /** A log: the low two bits are the wood, the high two its axis; it drops the wood alone. */
    private static class LogBlock extends Block {
        LogBlock() { super(Material.WOOD); }
        @Override public BlockStateContainer createBlockState() { return new BlockStateContainer(this, WOOD, AXIS); }
        @Override public int getMetaFromState(IBlockState state) { return state.getValue(WOOD) | state.getValue(AXIS) << 2; }
        @Override public IBlockState getStateFromMeta(int meta) { return getDefaultState().withProperty(WOOD, meta & 3).withProperty(AXIS, meta >> 2 & 3); }
        @Override public int damageDropped(IBlockState state) { return state.getValue(WOOD); }
    }

    private static ItemBlock subtypeItem(Block block) {
        ItemBlock item = new ItemBlock(block) {
            @Override public int getMetadata(int damage) { return damage; }
        };
        item.setHasSubtypes(true);
        return item;
    }

    @Test
    void everyTypeTheBlockReadsBackAndDropsIsASubtype() {
        assertEquals(List.of(0, 1, 2, 3), ItemBridge1122.unlistedBlockMetas(subtypeItem(new MachineBlock())));
    }

    @Test
    void valuesThatOnlyTurnTheBlockAreNot() {
        assertEquals(List.of(0, 1, 2, 3), ItemBridge1122.unlistedBlockMetas(subtypeItem(new LogBlock())));
    }

    @Test
    void anItemThatIsNoBlockHasNone() {
        assertEquals(List.of(), ItemBridge1122.unlistedBlockMetas(new legacyconnector.v1_12_2.net.minecraft.item.Item()));
    }
}
