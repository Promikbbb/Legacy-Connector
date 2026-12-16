package org.kylepitcock.legacyconnector.v1_18_2.migrate;

import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;

/**
 * Forward stage B (1.18.2 -> 1.19.2): 1.18.2's trunk placer helpers {@code TrunkPlacer.placeLog(...)} and {@code placeLogIfFree(...)} were static; 1.19
 * made them instance methods (a placer may override {@code validTreePos}, the mangrove's does). A mod's trunk placer still calls them without a receiver
 * ({@code mc-calls.tsv}); these are their 1.18.2 bodies. Without them its trees threw in chunk generation and the chunk never finished.
 */
public final class Trees1182 {
    private Trees1182() {}

    public static boolean placeLog(LevelSimulatedReader level, BiConsumer<BlockPos, BlockState> setter, RandomSource random, BlockPos pos,
            TreeConfiguration config) {
        return placeLog(level, setter, random, pos, config, Function.identity());
    }

    public static boolean placeLog(LevelSimulatedReader level, BiConsumer<BlockPos, BlockState> setter, RandomSource random, BlockPos pos,
            TreeConfiguration config, Function<BlockState, BlockState> change) {
        if (!TreeFeature.validTreePos(level, pos)) return false;
        setter.accept(pos, change.apply(config.trunkProvider.getState(random, pos)));
        return true;
    }

    public static void placeLogIfFree(LevelSimulatedReader level, BiConsumer<BlockPos, BlockState> setter, RandomSource random,
            BlockPos.MutableBlockPos pos, TreeConfiguration config) {
        if (isFree(level, pos)) placeLog(level, setter, random, pos, config);
    }

    /** 1.18.2's {@code TreeFeature.isFree}: a valid tree position or a log already. */
    public static boolean isFree(LevelSimulatedReader level, BlockPos pos) {
        return TreeFeature.validTreePos(level, pos) || level.isStateAtPosition(pos, state -> state.is(BlockTags.LOGS));
    }
}
