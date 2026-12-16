package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.20.1 block entity constructors did not check the state's block against the type at all, so a 1.20.1 mod's block may create a vanilla
 * type (its sign block making {@code minecraft:sign}, a library building that block entity right after registration) without being in the
 * type's block set, which 1.21.1 refuses (IllegalStateException, loading fails). A block of a translated 1.20.1 mod that constructs a type
 * is a block of that type: it is added to the type's blocks ({@link BlockEntityTypeExtraBlocksMixin}), so later {@code isValid} checks
 * (block entity lookups by type, chunk loading) agree.
 *
 * The block entity's own {@code isValidBlockState} override, which 1.21.1 asks here, is not asked either for such a block.
 *
 * <p>A translated mod's own block entity class constructed with an air state (a placeholder instance in a static field) or with a state of a block outside
 * the type (a stand-in an item renderer draws) is not checked either.
 *
 * <p>1.20.1 block entity constructors took a null state without checking it (mods probe a block entity type with {@code type.create(pos, null)} to learn
 * its class or default values); 1.21.1 validates the state in the constructor and throws a NullPointerException. A null state has nothing to validate.
 */
@Mixin(BlockEntity.class)
public abstract class BlockEntityNullStateMixin {
    @Inject(method = "validateBlockState", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$allowNullState(BlockState state, CallbackInfo ci) {
        if (state == null) {
            ci.cancel();
            return;
        }
        BlockEntity self = (BlockEntity) (Object) this;
        // Forge 36 tiles built while their own type is still being made (the type's supplier reads a holder not yet bound): no type to check against;
        // a 1.20.1 mod's block entity built with an air state as a placeholder (Apotheosis's ApothSpawnerBlock keeps one in a static field for its
        // tooltips): 1.20.1 did not check it, and air is never made a block of the type
        if (self.getType() == null || state.isAir() && org.kylepitcock.legacyconnector.v1_20_1.LoadGuard1201.translatedModOf(self.getClass()) != null) {
            ci.cancel();
            return;
        }
        var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (!org.kylepitcock.legacyconnector.api.internal.InPlaceMods.isInPlace(id)) {
            // a 1.20.1 mod's own block entity class built with another mod's or vanilla's state (an item renderer's stand-in: a banner block entity of
            // the mod made with minecraft:white_banner to draw an item): 1.20.1 did not check; the stand-in is not made a block of the type
            if (org.kylepitcock.legacyconnector.v1_20_1.LoadGuard1201.translatedModOf(self.getClass()) != null && !self.getType().isValid(state)) ci.cancel();
            return;
        }
        // a block of a 1.20.1 mod: no check in the constructor, as on 1.20.1 (also not the mod's own isValidBlockState override, which 1.20.1
        // never called there: a wrong one, e.g. naming another type, threw on every placement)
        if (!self.getType().isValid(state)) {
            ((org.kylepitcock.legacyconnector.util.BlockEntityTypeExtras) self.getType()).legacyconnector$addValidBlock(state.getBlock());
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/BlockEntities").debug("{} accepted for block entity type {} (1.20.1 did not check)", id,
                    net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(self.getType()));
        }
        ci.cancel();
    }
}
