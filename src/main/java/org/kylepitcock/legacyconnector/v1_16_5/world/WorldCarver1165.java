package org.kylepitcock.legacyconnector.v1_16_5.world;

import com.mojang.serialization.Codec;
import java.util.BitSet;
import java.util.Random;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.util.valueproviders.TrapezoidFloat;
import net.minecraft.util.valueproviders.UniformFloat;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.carver.CanyonCarverConfiguration;
import net.minecraft.world.level.levelgen.carver.CarverConfiguration;
import net.minecraft.world.level.levelgen.carver.CarverDebugSettings;
import net.minecraft.world.level.levelgen.carver.CarvingContext;
import net.minecraft.world.level.levelgen.carver.CaveCarverConfiguration;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.minecraft.world.level.levelgen.feature.configurations.ProbabilityFeatureConfiguration;
import net.minecraft.world.level.levelgen.heightproviders.BiasedToBottomHeight;
import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;
import org.kylepitcock.legacyconnector.v1_18_2.migrate.Random1182;
import org.kylepitcock.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192;

/**
 * The super class of a 1.16 mod's carver (forward stage A1; the loader's {@code Carver1165Pass} puts it in place of {@code WorldCarver}).
 * 1.16 asked a carver {@code isStartChunk(Random, chunkX, chunkZ, config)} and {@code carve(chunk, biomes, Random, seaLevel, chunkX, chunkZ,
 * originChunkX, originChunkZ, BitSet carvingMask, config)}; 1.17 replaced both. This class answers 1.21's calls with the mod's 1.16 ones: the
 * chunk and its biomes, a {@link Random} of the call's random, the carving mask as 1.16's bit set (copied back), and the configuration itself
 * (1.21's carver configuration is a {@link ProbabilityFeatureConfiguration}, 1.16's usual carver configuration, so the mod reads its
 * {@code probability}).
 */
public class WorldCarver1165 extends WorldCarver<CarverConfiguration> {
    /** 1.16's sea level (the carve context does not carry the dimension's). */
    private static final int SEA_LEVEL = 63;

    /** The 1.16 constructor's codec (of the mod's configuration) is not the configured carver's: 1.21's configuration is. */
    public WorldCarver1165(Codec<?> legacyCodec) {
        super(CarverConfiguration.CODEC.codec());
    }

    /** 1.16's {@code WorldCarver(codec, range)}: 1.21 reaches eight chunks around every chunk (1.16 carvers named their own range). */
    public WorldCarver1165(Codec<?> legacyCodec, int range) {
        this(legacyCodec);
    }

    /** 1.16's {@code isStartChunk(Random, chunkX, chunkZ, config)}: the mod overrides it. */
    public boolean isStartChunk(Random random, int chunkX, int chunkZ, CarverConfiguration config) {
        return false;
    }

    /** 1.16's {@code carve(...)}: the mod overrides it. */
    public boolean carve(ChunkAccess chunk, Function<BlockPos, Biome> biomes, Random random, int seaLevel, int chunkX, int chunkZ, int originChunkX,
            int originChunkZ, BitSet carvingMask, CarverConfiguration config) {
        return false;
    }

    @Override
    public boolean isStartChunk(CarverConfiguration config, RandomSource random) {
        // 1.21 seeds the random per chunk and does not name it; 1.16 carvers use the coordinates only for that seeding
        return isStartChunk(Random1182.random(random), 0, 0, config);
    }

    @Override
    public boolean carve(CarvingContext context, CarverConfiguration config, ChunkAccess chunk, Function<BlockPos, Holder<Biome>> biomes,
            RandomSource random, Aquifer aquifer, ChunkPos source, CarvingMask mask) {
        BitSet bits = new BitSet(65536);
        ChunkPos target = chunk.getPos();
        boolean carved = carve(chunk, pos -> biomes.apply(pos).value(), Random1182.random(random), SEA_LEVEL, source.x, source.z, target.x, target.z,
                bits, config);
        copy(bits, mask, chunk.getMinBuildHeight(), chunk.getMaxBuildHeight());
        return carved;
    }

    /** 1.16's carving mask (index {@code x | z << 4 | y << 8}, y from 0) into 1.21's. */
    static void copy(BitSet bits, CarvingMask mask, int minY, int maxY) {
        for (int i = bits.nextSetBit(0); i >= 0; i = bits.nextSetBit(i + 1)) {
            int y = i >> 8;
            if (y < minY || y >= maxY) continue;
            mask.set(i & 15, y, (i >> 4) & 15);
        }
    }

    // ---- configured(config) of 1.16 code ---------------------------------------------------------------------------------------------

    /**
     * 1.16's {@code carver.configured(config)}: 1.16's carver configuration was any {@code CarverConfiguration}, mostly a
     * {@link ProbabilityFeatureConfiguration}, which 1.21's carvers no longer take. A mod's carver gets a carver configuration of that
     * probability (its own code carves), the game's carvers the 1.18 configuration with 1.16's heights and shapes.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ConfiguredWorldCarver<?> configured(WorldCarver<?> carver, Object config) {
        float p = config instanceof ProbabilityFeatureConfiguration probability ? probability.probability : 0.1F;
        if (carver == WorldCarver.CAVE) return WorldCarver.CAVE.configured(cave(p, false));
        if (carver == WorldCarver.NETHER_CAVE) return WorldCarver.NETHER_CAVE.configured(cave(p, true));
        if (carver == WorldCarver.CANYON) return WorldCarver.CANYON.configured(canyon(p));
        CarverConfiguration c = config instanceof CarverConfiguration own ? own : plain(p);
        return new ConfiguredWorldCarver(carver, c);
    }

    private static HolderSet<Block> replaceable(boolean nether) {
        return BuiltinRegistries1192.tag(Registries.BLOCK, nether ? BlockTags.NETHER_CARVER_REPLACEABLES : BlockTags.OVERWORLD_CARVER_REPLACEABLES);
    }

    /** 1.16's cave height: {@code nextInt(nextInt(120) + 8)}. */
    private static HeightProvider caveHeight() {
        return BiasedToBottomHeight.of(VerticalAnchor.absolute(0), VerticalAnchor.absolute(127), 8);
    }

    static CarverConfiguration plain(float probability) {
        return new CarverConfiguration(probability, caveHeight(), ConstantFloat.of(1.0F), VerticalAnchor.aboveBottom(10), CarverDebugSettings.DEFAULT,
                replaceable(false));
    }

    static CaveCarverConfiguration cave(float probability, boolean nether) {
        return new CaveCarverConfiguration(probability, caveHeight(), ConstantFloat.of(nether ? 0.5F : 1.0F), VerticalAnchor.aboveBottom(10),
                CarverDebugSettings.DEFAULT, replaceable(nether), ConstantFloat.of(1.0F), ConstantFloat.of(1.0F), ConstantFloat.of(-0.7F));
    }

    /** 1.16's canyon: {@code y = nextInt(nextInt(40) + 8) + 20}, thickness {@code (nextFloat() * 2 + nextFloat()) * 2}. */
    static CanyonCarverConfiguration canyon(float probability) {
        return new CanyonCarverConfiguration(probability, BiasedToBottomHeight.of(VerticalAnchor.absolute(20), VerticalAnchor.absolute(67), 8),
                ConstantFloat.of(3.0F), VerticalAnchor.aboveBottom(10), CarverDebugSettings.DEFAULT, replaceable(false), UniformFloat.of(-0.125F, 0.125F),
                new CanyonCarverConfiguration.CanyonShapeConfiguration(UniformFloat.of(0.75F, 1.0F), TrapezoidFloat.of(0.0F, 6.0F, 2.0F), 3, UniformFloat.of(0.75F, 1.0F), 1.0F, 0.0F));
    }
}
