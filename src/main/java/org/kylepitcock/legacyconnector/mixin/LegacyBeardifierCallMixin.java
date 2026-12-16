package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import org.kylepitcock.legacyconnector.v1_19_2.migrate.ConstructedBeardifier1192;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Where 1.21.1 builds a chunk's {@code Beardifier} ({@code createNoiseChunk}, its only caller of the factory), runs the work point of 1.18.2's
 * constructor with that constructor's arguments, the structure manager and the chunk ({@link ConstructedBeardifier1192}).
 */
@Mixin(NoiseBasedChunkGenerator.class)
public abstract class LegacyBeardifierCallMixin {
    @WrapOperation(method = "createNoiseChunk", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/Beardifier;forStructuresInChunk(Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/ChunkPos;)Lnet/minecraft/world/level/levelgen/Beardifier;"))
    private Beardifier legacyconnector$constructed(StructureManager structureManager, ChunkPos pos, Operation<Beardifier> original,
            @Local(argsOnly = true) ChunkAccess chunk) {
        Beardifier made = original.call(structureManager, pos);
        if (made instanceof ConstructedBeardifier1192 legacy) legacy.lc$constructed(structureManager, chunk);
        return made;
    }
}
