package org.kylepitcock.legacyconnector.v1_18_2.world.structure;

import java.util.Optional;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.kylepitcock.legacyconnector.v1_19_2.migrate.Placements1192;

/**
 * 1.18.2's {@code StructurePlacement} was an interface ({@code isFeatureChunk(generator, seed, x, z)} and {@code type()}); since 1.19 it is an abstract
 * class whose constructor takes a locate offset, a frequency reduction, a frequency, a salt and an exclusion zone. A mod class that implemented the
 * interface (Structure Gel's {@code GelStructurePlacement}) extends this one instead ({@code mc-uninterfaces.txt}, adapter column): it is a 1.21.1
 * placement with the neutral settings (no offset, frequency 1, no exclusion zone), so vanilla's own checks pass it through, and the chunk test is the
 * mod's own.
 */
public abstract class LegacyStructurePlacement1182 extends StructurePlacement {
    protected LegacyStructurePlacement1182() {
        super(Vec3i.ZERO, FrequencyReductionMethod.DEFAULT, 1.0F, 0, Optional.empty());
    }

    /** 1.18.2's {@code StructurePlacement.isFeatureChunk(generator, seed, chunkX, chunkZ)}: the mod's override answers. */
    public abstract boolean isFeatureChunk(ChunkGenerator generator, long seed, int chunkX, int chunkZ);

    @Override
    protected boolean isPlacementChunk(ChunkGeneratorStructureState state, int chunkX, int chunkZ) {
        return isFeatureChunk(Placements1192.generator(state), state.getLevelSeed(), chunkX, chunkZ);
    }
}
