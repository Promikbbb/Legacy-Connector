package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import java.util.function.Function;
import net.minecraft.tags.TagLoader;
import org.kylepitcock.legacyconnector.v1_18_2.migrate.TagBuilder1182;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * The per-tag entry lists of {@code TagLoader.load} are {@link TagBuilder1182} lists while the 1.18.2-1.20.1 hosting is on: Forge 1.18.2 mods get that
 * map as {@code Map<ResourceLocation, Tag.Builder>} (mixins on {@code load}, direct calls) and cast its values to their builder. The list holds the same
 * entries as vanilla's {@code ArrayList} would; vanilla reads it as a list. A tag file it cannot read is counted (dropped data).
 */
@Mixin(TagLoader.class)
public abstract class TagLoaderLegacyBuilderMixin {
    @SuppressWarnings("rawtypes")
    @ModifyArg(method = "load", at = @At(value = "INVOKE",
            target = "Ljava/util/Map;computeIfAbsent(Ljava/lang/Object;Ljava/util/function/Function;)Ljava/lang/Object;"), index = 1)
    private Function legacyconnector$legacyBuilders(Function factory) {
        return TagBuilder1182.listFactory(factory);
    }

    /**
     * A tag file 1.21.1 cannot read is read value by value the way 1.18.2 did ({@link TagBuilder1182#parseTagFile}), so entry kinds that 1.18.2 mods
     * add ({@code Tag.Builder.parseEntry} mixins, {@code LegacyTagEntry1182}) load. Only while the 1.18.2-1.20.1 hosting is on; the vanilla error
     * stands (and is counted below) when that fails too.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    @WrapOperation(method = "load", at = @At(value = "INVOKE",
            target = "Lcom/mojang/serialization/Codec;parse(Lcom/mojang/serialization/Dynamic;)Lcom/mojang/serialization/DataResult;", remap = false))
    private DataResult legacyconnector$legacyEntryKinds(Codec codec, Dynamic input, Operation<DataResult> original) {
        DataResult result = original.call(codec, input);
        if (result.isSuccess() || !TagBuilder1182.hosting() || !(input.getValue() instanceof com.google.gson.JsonElement json)) return result;
        DataResult legacy = TagBuilder1182.parseTagFile(json);
        return legacy.isSuccess() ? legacy : result;
    }

    /** A legacy pack's tag file that could not be read is counted as dropped data on its mod (DataContainment1201), not only logged. */
    @ModifyArg(method = "load", at = @At(value = "INVOKE", target = "Lorg/slf4j/Logger;error(Ljava/lang/String;[Ljava/lang/Object;)V"), index = 1)
    private Object[] legacyconnector$countUnreadableTag(Object[] args) {
        return org.kylepitcock.legacyconnector.v1_20_1.migrate.DataContainment1201.countUnreadableTag(args);
    }
}
