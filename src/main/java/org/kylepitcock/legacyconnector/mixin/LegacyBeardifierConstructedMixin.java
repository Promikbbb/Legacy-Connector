package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Beardifier;
import org.kylepitcock.legacyconnector.v1_19_2.migrate.ConstructedBeardifier1192;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Puts back the work point of 1.18.2's {@code Beardifier(StructureManager, ChunkAccess)} constructor ({@link ConstructedBeardifier1192}): legacy mods'
 * injections into that constructor target this method ({@code K} row of {@code forward/1.20.1/mixin-targets.tsv}). Applied before mods' mixins
 * (priority), so their injections find it.
 */
@Mixin(value = Beardifier.class, priority = 100)
public abstract class LegacyBeardifierConstructedMixin implements ConstructedBeardifier1192 {
    @Override
    public void lc$constructed(StructureManager structureManager, ChunkAccess chunk) {
    }
}
