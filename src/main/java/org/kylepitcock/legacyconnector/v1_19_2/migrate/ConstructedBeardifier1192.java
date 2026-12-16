package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * 1.18.2 built a {@code Beardifier} with {@code new Beardifier(structureManager, chunk)}; since 1.19 the static {@code Beardifier.forStructuresInChunk(
 * structureManager, chunkPos)} does. Mods injected into that constructor to gather their own terrain adaptation data (YUNG's API). The layer's mixin
 * gives every Beardifier this method with the old constructor's parameters, called right after the factory where 1.21.1 generates a chunk's noise; a
 * {@code K} row of {@code mixin-targets.tsv} moves legacy injections into the old constructor onto it.
 */
public interface ConstructedBeardifier1192 {
    /** Runs once per Beardifier, after it was built for {@code chunk}: the old constructor's return. Does nothing itself. */
    void lc$constructed(StructureManager structureManager, ChunkAccess chunk);
}
