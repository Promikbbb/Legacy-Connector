package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * 1.19.2's block {@code Material} on 1.21.1 (stage C rows): 1.20 dropped it and moved what it said into {@link BlockBehaviour.Properties}
 * (map colour, push reaction, replaceable, liquid, ignited by lava, solid, note block instrument). {@code Properties.of(Material...)} sets
 * those from the {@link LegacyMaterial1192} stand-in and remembers which material the properties came from, so {@code state.getMaterial()}
 * answers the mod's own material for its blocks; for any other block (vanilla, a modern mod's) the material is guessed from its class and
 * properties ({@link #classify}).
 */
public final class Materials1192 {
    private Materials1192() {}

    /** Properties made from a material: the block keeps its Properties object, so a block maps back to its material. */
    private static final Map<BlockBehaviour.Properties, LegacyMaterial1192> BY_PROPERTIES = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Block, LegacyMaterial1192> GUESSED = new ConcurrentHashMap<>();

    // ------------------------------------------------------------------ Properties.of(Material, ...)

    public static BlockBehaviour.Properties of(LegacyMaterial1192 material) {
        return of(material, material.getColor());
    }

    public static BlockBehaviour.Properties of(LegacyMaterial1192 material, DyeColor color) {
        return of(material, color.getMapColor());
    }

    public static BlockBehaviour.Properties of(LegacyMaterial1192 material, MapColor color) {
        return apply(BlockBehaviour.Properties.of().mapColor(color), material);
    }

    public static BlockBehaviour.Properties of(LegacyMaterial1192 material, Function<BlockState, MapColor> color) {
        return apply(BlockBehaviour.Properties.of().mapColor(color), material);
    }

    /**
     * {@code super(material, color)} in a mod's own subclass of {@code Properties} (1.19.2's constructor, opened by access transformers): the subclass
     * calls the private no-argument constructor, then this gives the new object what {@link #of(LegacyMaterial1192, Function)} gives a fresh one.
     */
    @SuppressWarnings("unchecked")
    public static void superOf(Object properties, Object material, Object color) {
        BlockBehaviour.Properties p = (BlockBehaviour.Properties) properties;
        if (color != null) p.mapColor((Function<BlockState, MapColor>) color);
        apply(p, (LegacyMaterial1192) material);
    }

    /** What 1.20 moved from the material into the properties, as Mojang converted its own blocks. */
    static BlockBehaviour.Properties apply(BlockBehaviour.Properties p, LegacyMaterial1192 m) {
        if (m == LegacyMaterial1192.AIR || m == LegacyMaterial1192.STRUCTURAL_AIR) p.air();
        if (m.isLiquid()) p.liquid();
        if (m.isReplaceable()) p.replaceable();
        if (m.isFlammable()) p.ignitedByLava();
        if (!m.isSolid()) p.forceSolidOff();
        if (m.getPushReaction() != PushReaction.NORMAL) p.pushReaction(m.getPushReaction());
        NoteBlockInstrument instrument = instrument(m);
        if (instrument != null) p.instrument(instrument);
        BY_PROPERTIES.put(p, m);
        return p;
    }

    /** 1.19.2's NoteBlockInstrument.byState chose these from the material of the block below; 1.20 made them block properties. */
    static NoteBlockInstrument instrument(LegacyMaterial1192 m) {
        if (m == LegacyMaterial1192.STONE) return NoteBlockInstrument.BASEDRUM;
        if (m == LegacyMaterial1192.SAND) return NoteBlockInstrument.SNARE;
        if (m == LegacyMaterial1192.GLASS) return NoteBlockInstrument.HAT;
        if (m == LegacyMaterial1192.WOOD || m == LegacyMaterial1192.NETHER_WOOD) return NoteBlockInstrument.BASS;
        return null;
    }

    // ------------------------------------------------------------------ state.getMaterial(), block.material

    /** The material recorded for properties made by {@link #of}, or null. */
    static LegacyMaterial1192 recorded(BlockBehaviour.Properties p) {
        return BY_PROPERTIES.get(p);
    }

    /**
     * {@code BlockBehaviour.Properties.material} (a field in 1.19.2; a mod copying a block's properties reads {@code block.properties.material}):
     * the material the properties were made from, else the material of the registered block that holds these properties ({@link #material}),
     * else stone (properties of no block yet, made without a material: 1.19.2 had no such properties).
     */
    public static LegacyMaterial1192 propertiesMaterial(BlockBehaviour.Properties p) {
        if (p == null) throw new NullPointerException("material of null properties"); // a field read through null, as in 1.19.2
        LegacyMaterial1192 m = BY_PROPERTIES.get(p);
        if (m != null) return m;
        try {
            for (Block b : net.minecraft.core.registries.BuiltInRegistries.BLOCK) {
                if (b.properties() == p) return material(b);
            }
        } catch (RuntimeException ignored) {
            // the registry is being written: fall through to the default
        }
        return LegacyMaterial1192.STONE;
    }

    public static LegacyMaterial1192 getMaterial(BlockBehaviour.BlockStateBase state) {
        return material(state.getBlock());
    }

    /** {@code BlockBehaviour.material} (a protected field in 1.19.2). */
    public static LegacyMaterial1192 material(BlockBehaviour block) {
        LegacyMaterial1192 m = BY_PROPERTIES.get(block.properties());
        if (m != null) return m;
        Block b = (Block) block;
        return GUESSED.computeIfAbsent(b, Materials1192::classify);
    }

    /**
     * The 1.19.2 material of a block that was not made from one: by class first (the vanilla block families), then by sound and properties.
     * Reads only what a block knows without a level and without tags (tags are not bound while mods load).
     */
    static LegacyMaterial1192 classify(Block b) {
        BlockState s = b.defaultBlockState();
        if (s.isAir()) return LegacyMaterial1192.AIR;
        if (b instanceof LiquidBlock) {
            FluidState f = s.getFluidState();
            return f.getType().isSame(Fluids.LAVA) ? LegacyMaterial1192.LAVA : LegacyMaterial1192.WATER;
        }
        if (b instanceof BubbleColumnBlock) return LegacyMaterial1192.BUBBLE_COLUMN;
        if (b instanceof LeavesBlock) return LegacyMaterial1192.LEAVES;
        if (b instanceof BaseFireBlock) return LegacyMaterial1192.FIRE;
        if (b instanceof NetherPortalBlock || b instanceof EndPortalBlock || b instanceof EndGatewayBlock) return LegacyMaterial1192.PORTAL;
        if (b instanceof WebBlock) return LegacyMaterial1192.WEB;
        if (b instanceof CactusBlock) return LegacyMaterial1192.CACTUS;
        if (b instanceof SnowLayerBlock) return LegacyMaterial1192.TOP_SNOW;
        if (b instanceof PowderSnowBlock) return LegacyMaterial1192.POWDER_SNOW;
        if (b instanceof IceBlock) return LegacyMaterial1192.ICE;
        if (b instanceof ShulkerBoxBlock) return LegacyMaterial1192.SHULKER_SHELL;
        if (b instanceof SpongeBlock || b instanceof WetSpongeBlock) return LegacyMaterial1192.SPONGE;
        if (b instanceof TntBlock) return LegacyMaterial1192.EXPLOSIVE;
        if (b instanceof CakeBlock) return LegacyMaterial1192.CAKE;
        if (b instanceof BambooSaplingBlock) return LegacyMaterial1192.BAMBOO_SAPLING;
        if (b instanceof BambooStalkBlock) return LegacyMaterial1192.BAMBOO;
        if (b instanceof CarpetBlock) return LegacyMaterial1192.CLOTH_DECORATION;
        if (b instanceof BedBlock) return LegacyMaterial1192.WOOL;
        if (b instanceof KelpBlock || b instanceof KelpPlantBlock) return LegacyMaterial1192.WATER_PLANT;
        if (b instanceof SeagrassBlock || b instanceof TallSeagrassBlock) return LegacyMaterial1192.REPLACEABLE_WATER_PLANT;
        if (b instanceof TallGrassBlock || b instanceof DoublePlantBlock || b instanceof VineBlock) return LegacyMaterial1192.REPLACEABLE_PLANT;
        if (b instanceof BushBlock) return LegacyMaterial1192.PLANT;
        if (b instanceof TorchBlock || b instanceof ScaffoldingBlock || b instanceof BaseRailBlock || b instanceof RedStoneWireBlock) {
            return LegacyMaterial1192.DECORATION;
        }
        if (b instanceof net.minecraft.world.level.block.piston.PistonBaseBlock || b instanceof net.minecraft.world.level.block.piston.MovingPistonBlock) return LegacyMaterial1192.PISTON;
        if (b instanceof AnvilBlock) return LegacyMaterial1192.HEAVY_METAL;
        if (b instanceof PumpkinBlock || b instanceof CarvedPumpkinBlock || b == Blocks.MELON) return LegacyMaterial1192.VEGETABLE;
        if (b instanceof TurtleEggBlock || b instanceof SnifferEggBlock || b instanceof DragonEggBlock) return LegacyMaterial1192.EGG;
        if (b instanceof BarrierBlock) return LegacyMaterial1192.BARRIER;
        return bySound(s);
    }

    private static LegacyMaterial1192 bySound(BlockState s) {
        SoundType sound = s.getSoundType();
        if (sound == SoundType.WOOD || sound == SoundType.BAMBOO_WOOD || sound == SoundType.CHERRY_WOOD) return LegacyMaterial1192.WOOD;
        if (sound == SoundType.STEM || sound == SoundType.NETHER_WOOD) return LegacyMaterial1192.NETHER_WOOD;
        if (sound == SoundType.WOOL) return LegacyMaterial1192.WOOL;
        MapColor color = s.getBlock().defaultMapColor();
        if (sound == SoundType.GLASS) return color == MapColor.ICE ? LegacyMaterial1192.ICE_SOLID : LegacyMaterial1192.GLASS;
        if (sound == SoundType.SAND || sound == SoundType.GRAVEL || sound == SoundType.SUSPICIOUS_SAND || sound == SoundType.SUSPICIOUS_GRAVEL) {
            // dirt, coarse dirt, farmland and clay sound like gravel since 1.13; their map colour tells them apart
            if (color == MapColor.DIRT) return LegacyMaterial1192.DIRT;
            if (color == MapColor.CLAY) return LegacyMaterial1192.CLAY;
            return LegacyMaterial1192.SAND;
        }
        if (sound == SoundType.GRASS) return s.canBeReplaced() ? LegacyMaterial1192.REPLACEABLE_PLANT : LegacyMaterial1192.GRASS;
        if (sound == SoundType.ROOTED_DIRT || sound == SoundType.MUD || sound == SoundType.PACKED_MUD) return LegacyMaterial1192.DIRT;
        if (sound == SoundType.SNOW) return LegacyMaterial1192.SNOW;
        if (sound == SoundType.SLIME_BLOCK || sound == SoundType.HONEY_BLOCK) return LegacyMaterial1192.CLAY;
        if (sound == SoundType.ANVIL) return LegacyMaterial1192.HEAVY_METAL;
        if (sound == SoundType.METAL || sound == SoundType.CHAIN || sound == SoundType.NETHERITE_BLOCK || sound == SoundType.COPPER
                || sound == SoundType.LANTERN) {
            return LegacyMaterial1192.METAL;
        }
        if (sound == SoundType.MOSS || sound == SoundType.MOSS_CARPET) return LegacyMaterial1192.MOSS;
        if (sound == SoundType.AMETHYST || sound == SoundType.AMETHYST_CLUSTER) return LegacyMaterial1192.AMETHYST;
        if (sound == SoundType.SCULK || sound == SoundType.SCULK_CATALYST || sound == SoundType.SCULK_SENSOR || sound == SoundType.SCULK_SHRIEKER) {
            return LegacyMaterial1192.SCULK;
        }
        if (sound == SoundType.FROGLIGHT) return LegacyMaterial1192.FROGLIGHT;
        if (sound == SoundType.FROGSPAWN) return LegacyMaterial1192.FROGSPAWN;
        if (sound == SoundType.CROP || sound == SoundType.SWEET_BERRY_BUSH || sound == SoundType.HARD_CROP || sound == SoundType.NETHER_SPROUTS
                || sound == SoundType.ROOTS || sound == SoundType.FUNGUS || sound == SoundType.SMALL_DRIPLEAF || sound == SoundType.CAVE_VINES) {
            return LegacyMaterial1192.PLANT;
        }
        if (s.canBeReplaced()) return LegacyMaterial1192.REPLACEABLE_PLANT;
        if (s.ignitedByLava()) return LegacyMaterial1192.WOOD;
        if (s.getPistonPushReaction() == PushReaction.DESTROY) return LegacyMaterial1192.DECORATION;
        return LegacyMaterial1192.STONE;
    }
}
