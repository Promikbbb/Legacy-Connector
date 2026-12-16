package org.kylepitcock.legacyconnector.v1_17_1.world;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import org.kylepitcock.legacyconnector.v1_18_2.migrate.Random1182;

import java.util.Random;

/** 1.17's {@code AbstractFlowerFeature}: a mod's flower feature names the flower, how many and where; placing them is 1.17's loop. Stand-in of stage A2. */
public abstract class AbstractFlowerFeature1171<U extends FeatureConfiguration> extends Feature<U> {
    public AbstractFlowerFeature1171(Codec<U> codec) {
        super(codec);
    }

    /**
     * 1.17's {@code Feature.configured(config)}, called on a mod's flower feature: the call names this class (the stand-in the mod's superclass
     * became), which the table's {@code Feature.configured} row does not see, so the stand-in answers it as {@link Features1171#configured}.
     */
    public net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?> configured(FeatureConfiguration config) {
        return Features1171.configured(this, config);
    }

    @Override
    public boolean place(FeaturePlaceContext<U> context) {
        Random random = Random1182.random(context.random());
        BlockPos origin = context.origin();
        WorldGenLevel level = context.level();
        U config = context.config();
        BlockState state = getRandomFlower(random, origin, config);
        int placed = 0;
        for (int i = 0; i < getCount(config); i++) {
            BlockPos pos = getPos(random, origin, config);
            if (level.isEmptyBlock(pos) && state.canSurvive(level, pos) && isValid(level, pos, config)) {
                level.setBlock(pos, state, 2);
                placed++;
            }
        }
        return placed > 0;
    }

    public abstract boolean isValid(LevelAccessor level, BlockPos pos, U config);

    public abstract int getCount(U config);

    public abstract BlockPos getPos(Random random, BlockPos pos, U config);

    public abstract BlockState getRandomFlower(Random random, BlockPos pos, U config);

    /**
     * 1.16/1.17's {@code Feature.FLOWER} and {@code Feature.NO_BONEMEAL_FLOWER} were typed as flower features; 1.18 made them plain patch features.
     * A read of them answers this stand-in, whose {@code configured(config)} is the game feature's (a 1.17 patch configuration runs 1.17's patch).
     */
    public static final AbstractFlowerFeature1171<FeatureConfiguration> FLOWER = new Vanilla(Feature.FLOWER);
    public static final AbstractFlowerFeature1171<FeatureConfiguration> NO_BONEMEAL_FLOWER = new Vanilla(Feature.NO_BONEMEAL_FLOWER);

    public static AbstractFlowerFeature1171<FeatureConfiguration> flower() {
        return FLOWER;
    }

    public static AbstractFlowerFeature1171<FeatureConfiguration> noBonemealFlower() {
        return NO_BONEMEAL_FLOWER;
    }

    private static final class Vanilla extends AbstractFlowerFeature1171<FeatureConfiguration> {
        private final Feature<?> feature;

        @SuppressWarnings({"unchecked", "rawtypes"})
        Vanilla(Feature<?> feature) {
            super((Codec) feature.configuredCodec().codec());
            this.feature = feature;
        }

        @Override
        public net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?> configured(FeatureConfiguration config) {
            return Features1171.configured(feature, config);
        }

        @Override
        public boolean isValid(LevelAccessor level, BlockPos pos, FeatureConfiguration config) {
            return true;
        }

        @Override
        public int getCount(FeatureConfiguration config) {
            return 0;
        }

        @Override
        public BlockPos getPos(Random random, BlockPos pos, FeatureConfiguration config) {
            return pos;
        }

        @Override
        public BlockState getRandomFlower(Random random, BlockPos pos, FeatureConfiguration config) {
            return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        }
    }
}
