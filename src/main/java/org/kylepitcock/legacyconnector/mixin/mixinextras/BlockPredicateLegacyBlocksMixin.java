package org.kylepitcock.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.Optional;
import net.minecraft.advancements.critereon.BlockPredicate;
import net.minecraft.core.HolderSet;
import net.minecraft.world.level.block.Block;
import org.kylepitcock.legacyconnector.v1_19_2.migrate.Predicates1192;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A block predicate whose block set a 1.19.2 mod read and changed (or replaced) matches against the changed set ({@link Predicates1192}); every other
 * predicate reads its own field unchanged.
 */
@Mixin(BlockPredicate.class)
public abstract class BlockPredicateLegacyBlocksMixin {
    @ModifyExpressionValue(method = "matchesState", at = @At(value = "FIELD",
            target = "Lnet/minecraft/advancements/critereon/BlockPredicate;blocks:Ljava/util/Optional;"))
    private Optional<HolderSet<Block>> legacyconnector$legacyBlocks(Optional<HolderSet<Block>> original) {
        return Predicates1192.blocksFor((BlockPredicate) (Object) this, original);
    }
}
