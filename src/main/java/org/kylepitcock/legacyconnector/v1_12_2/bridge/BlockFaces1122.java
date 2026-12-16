package org.kylepitcock.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import org.kylepitcock.legacyconnector.v1_12_2.adapter.Legacy1122Block;

/**
 * The face answers of vanilla blocks for 1.12.2's {@code Block.isSideSolid} and {@code Block.getBlockFaceShape} (both real shim
 * methods now that {@code IBlockAccess} and {@code BlockFaceShape} are): a vanilla block answers from its modern state's sturdy
 * faces; a mod block gets Forge's defaults.
 */
public final class BlockFaces1122 {
    private BlockFaces1122() {}

    /** Kept for the platform's start-up call; the face queries are plain shim methods now. */
    public static void register() {
    }

    /** Whether a vanilla block's face is a full sturdy face (in the world when it is a modern level's view), or null for a mod block. */
    public static Boolean vanillaSturdy(IBlockState state, Object world, BlockPos pos, EnumFacing side) {
        if (state == null || state.getBlock() == null) return null;
        Object modern = state.getBlock().mcc$modern;
        if (!(modern instanceof net.minecraft.world.level.block.Block) || modern instanceof Legacy1122Block) return null;
        try {
            var s = StatesBridge1122.toModern(state);
            var p = new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ());
            Direction d = Direction.byName(side.getName());
            if (d == null) return false;
            // a block 1.12.2 had: Forge 1.12's answer, which is narrower than a modern sturdy face (glass, ice, TNT, doors, shulker boxes
            // and carpets were not solid sides; mods placing things against a neighbour asked that)
            if (state.getBlock().mcc$vanilla != null) {
                Boolean forge = forgeSide(state, s, d);
                if (forge != null) return forge;
            }
            if (world instanceof World w && w.mcc$access() != null) return s.isFaceSturdy(w.mcc$access(), p, d);
            return s.isFaceSturdy(EmptyBlockGetter.INSTANCE, p, d);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /**
     * Forge 1.12.2's {@code Block.isSideSolid}: a solid top, then its cases for slabs, farmland, snow, hoppers and the redstone block, then a
     * normal cube. Stairs answer null: Forge's stair case (bottom or top half, the back and the full sides of the shape) is what the modern
     * stair's sturdy faces give.
     */
    private static Boolean forgeSide(IBlockState state, net.minecraft.world.level.block.state.BlockState modern, Direction d) {
        var b = modern.getBlock();
        if (d == Direction.UP && state.isTopSolid()) return true;
        if (b instanceof net.minecraft.world.level.block.StairBlock) return null;
        if (b instanceof net.minecraft.world.level.block.SlabBlock) {
            var type = modern.getValue(net.minecraft.world.level.block.SlabBlock.TYPE);
            return type == net.minecraft.world.level.block.state.properties.SlabType.DOUBLE
                    || (type == net.minecraft.world.level.block.state.properties.SlabType.TOP && d == Direction.UP)
                    || (type == net.minecraft.world.level.block.state.properties.SlabType.BOTTOM && d == Direction.DOWN);
        }
        if (b instanceof net.minecraft.world.level.block.FarmBlock) return d.getAxis().isHorizontal();
        if (b instanceof net.minecraft.world.level.block.SnowLayerBlock) return modern.getValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS) >= 8;
        if (b instanceof net.minecraft.world.level.block.HopperBlock && d == Direction.UP) return true;
        if (b == net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK) return true;
        return state.isNormalCube();
    }
}
