package legacyconnector.v1_12_2.net.minecraft.block;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.material.MapColor;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyEnum;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.IStringSerializable;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 huge mushroom blocks: which faces show the cap or the stem is the metadata; drops a few small mushrooms. */
public class BlockHugeMushroom extends Block {
    public static final PropertyEnum<EnumType> VARIANT = PropertyEnum.create("variant", EnumType.class);
    private final Block smallBlock;

    public BlockHugeMushroom(Material materialIn, MapColor color, Block smallBlockIn) {
        super(materialIn, color);
        setDefaultState(blockState.getBaseState().withProperty(VARIANT, EnumType.ALL_OUTSIDE));
        this.smallBlock = smallBlockIn;
    }

    @Override
    public int quantityDropped(Random random) {
        return Math.max(0, random.nextInt(10) - 7);
    }

    @Override
    public MapColor getMapColor(IBlockState state, IBlockAccess worldIn, BlockPos pos) {
        EnumType t = state.getValue(VARIANT);
        // 1.12: the all-sides stem is cloth, the plain stem (pores on top and bottom) and the inside are sand
        if (t == EnumType.ALL_STEM) return MapColor.CLOTH;
        if (t == EnumType.STEM || t == EnumType.ALL_INSIDE) return MapColor.SAND;
        return super.getMapColor(state, worldIn, pos);
    }

    @Override
    public Item getItemDropped(IBlockState state, Random rand, int fortune) {
        return smallBlock == null ? legacyconnector.v1_12_2.net.minecraft.init.Items.AIR : Item.getItemFromBlock(smallBlock);
    }

    @Override
    public ItemStack getItem(World worldIn, BlockPos pos, IBlockState state) {
        return new ItemStack(this);
    }

    @Override
    public IBlockState getStateForPlacement(World worldIn, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ, int meta,
            EntityLivingBase placer) {
        return getDefaultState();
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(VARIANT, EnumType.byMetadata(meta));
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(VARIANT).getMetadata();
    }

    /** 1.12's rotation of the cap and stem sides (structure pieces turn every state they place); the others keep their variant. */
    @Override
    public IBlockState withRotation(IBlockState state, legacyconnector.v1_12_2.net.minecraft.util.Rotation rot) {
        EnumType t = state.getValue(VARIANT);
        EnumType out = switch (rot) {
            case CLOCKWISE_180 -> switch (t) {
                case NORTH_WEST -> EnumType.SOUTH_EAST; case NORTH -> EnumType.SOUTH; case NORTH_EAST -> EnumType.SOUTH_WEST;
                case WEST -> EnumType.EAST; case EAST -> EnumType.WEST; case SOUTH_WEST -> EnumType.NORTH_EAST;
                case SOUTH -> EnumType.NORTH; case SOUTH_EAST -> EnumType.NORTH_WEST; default -> t;
            };
            case COUNTERCLOCKWISE_90 -> switch (t) {
                case NORTH_WEST -> EnumType.SOUTH_WEST; case NORTH -> EnumType.WEST; case NORTH_EAST -> EnumType.NORTH_WEST;
                case WEST -> EnumType.SOUTH; case EAST -> EnumType.NORTH; case SOUTH_WEST -> EnumType.SOUTH_EAST;
                case SOUTH -> EnumType.EAST; case SOUTH_EAST -> EnumType.NORTH_EAST; default -> t;
            };
            case CLOCKWISE_90 -> switch (t) {
                case NORTH_WEST -> EnumType.NORTH_EAST; case NORTH -> EnumType.EAST; case NORTH_EAST -> EnumType.SOUTH_EAST;
                case WEST -> EnumType.NORTH; case EAST -> EnumType.SOUTH; case SOUTH_WEST -> EnumType.NORTH_WEST;
                case SOUTH -> EnumType.WEST; case SOUTH_EAST -> EnumType.SOUTH_WEST; default -> t;
            };
            default -> t;
        };
        return out == t ? state : state.withProperty(VARIANT, out);
    }

    @Override
    public IBlockState withMirror(IBlockState state, legacyconnector.v1_12_2.net.minecraft.util.Mirror mirror) {
        EnumType t = state.getValue(VARIANT);
        EnumType out = switch (mirror) {
            case LEFT_RIGHT -> switch (t) {
                case NORTH_WEST -> EnumType.SOUTH_WEST; case NORTH -> EnumType.SOUTH; case NORTH_EAST -> EnumType.SOUTH_EAST;
                case SOUTH_WEST -> EnumType.NORTH_WEST; case SOUTH -> EnumType.NORTH; case SOUTH_EAST -> EnumType.NORTH_EAST; default -> t;
            };
            case FRONT_BACK -> switch (t) {
                case NORTH_WEST -> EnumType.NORTH_EAST; case NORTH_EAST -> EnumType.NORTH_WEST; case WEST -> EnumType.EAST;
                case EAST -> EnumType.WEST; case SOUTH_WEST -> EnumType.SOUTH_EAST; case SOUTH_EAST -> EnumType.SOUTH_WEST; default -> t;
            };
            default -> t;
        };
        return out == t ? state : state.withProperty(VARIANT, out);
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, VARIANT);
    }

    public enum EnumType implements IStringSerializable {
        NORTH_WEST(1, "north_west"),
        NORTH(2, "north"),
        NORTH_EAST(3, "north_east"),
        WEST(4, "west"),
        CENTER(5, "center"),
        EAST(6, "east"),
        SOUTH_WEST(7, "south_west"),
        SOUTH(8, "south"),
        SOUTH_EAST(9, "south_east"),
        STEM(10, "stem"),
        ALL_INSIDE(0, "all_inside"),
        ALL_OUTSIDE(14, "all_outside"),
        ALL_STEM(15, "all_stem");

        private static final EnumType[] META_LOOKUP = new EnumType[16];
        private final int meta;
        private final String name;

        EnumType(int meta, String name) {
            this.meta = meta;
            this.name = name;
        }

        public int getMetadata() {
            return meta;
        }

        @Override
        public String toString() {
            return name;
        }

        public static EnumType byMetadata(int meta) {
            if (meta < 0 || meta >= META_LOOKUP.length) meta = 0;
            EnumType t = META_LOOKUP[meta];
            return t == null ? META_LOOKUP[0] : t;
        }

        @Override
        public String getName() {
            return name;
        }

        static {
            for (EnumType t : values()) META_LOOKUP[t.getMetadata()] = t;
        }
    }
}
