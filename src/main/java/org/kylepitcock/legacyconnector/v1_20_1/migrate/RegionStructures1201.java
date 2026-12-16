package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.StructureManager;

/**
 * Up to 1.20.1 a {@code WorldGenRegion} kept its own {@code StructureManager} in a field ({@code structureManager}, 1.18.2's
 * {@code structureFeatureManager}), made by {@code level.structureManager().forWorldGenRegion(this)}; 1.21.1 has no such field. Legacy mods read it
 * directly (access transformer) or through an accessor mixin to ask which structures stand near a feature; both go here
 * ({@code $get$structureManager} row in {@code forward/1.20.1/mc-calls.tsv}) and get the same view.
 */
public final class RegionStructures1201 {
    private RegionStructures1201() {}

    /** The region's structure manager, as 1.20.1's field held it. */
    public static StructureManager structureManager(WorldGenRegion region) {
        return region.getLevel().structureManager().forWorldGenRegion(region);
    }
}
