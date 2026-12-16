package org.kylepitcock.legacyconnector.mixin;

import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagLoader;
import org.kylepitcock.legacyconnector.v1_18_2.migrate.TagBuilder1182;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.ConventionTags1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Tags still written under Forge 1.20.1's {@code forge:} namespace while the game runs are folded into their NeoForge {@code c:} twin before the
 * tags are built ({@link ConventionTags1201#foldForgeTags}): legacy code asks for the {@code c:} key. Only while the 1.20.1 hosting is on.
 */
@Mixin(value = TagLoader.class, priority = 900)
public abstract class TagLoaderForgeTagsMixin {
    @Inject(method = "build(Ljava/util/Map;)Ljava/util/Map;", at = @At("HEAD"))
    private void legacyconnector$foldForgeTags(Map<ResourceLocation, List<TagLoader.EntryWithSource>> tags, CallbackInfoReturnable<?> cir) {
        if (!TagBuilder1182.hosting()) return;
        try {
            ConventionTags1201.foldForgeTags(tags);
        } catch (UnsupportedOperationException e) {
            // an unmodifiable map handed in by another caller: built as it is
        }
    }

    /** The built {@code c:} tags also under their Forge name ({@link ConventionTags1201#aliasForgeTags}), before other mods' RETURN hooks read them. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    @Inject(method = "build(Ljava/util/Map;)Ljava/util/Map;", at = @At("RETURN"))
    private void legacyconnector$aliasForgeTags(Map<ResourceLocation, List<TagLoader.EntryWithSource>> tags, CallbackInfoReturnable<Map> cir) {
        if (!TagBuilder1182.hosting()) return;
        try {
            ConventionTags1201.aliasForgeTags(cir.getReturnValue());
        } catch (UnsupportedOperationException e) {
            // an unmodifiable result: kept as it is
        }
    }
}
