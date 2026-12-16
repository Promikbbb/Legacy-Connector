package org.kylepitcock.legacyconnector.mixin;

import com.google.gson.JsonElement;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.crafting.RecipeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Recipe files as a 1.20.1 recipe reader reads them: every object result {@code {id, count, components}} also answers 1.20.1's {@code item} (and
 * {@code nbt} from custom data). A translated recipe framework that replaces the recipe manager's loading (and pack tools that read outputs) looked
 * for {@code item} only and saw an empty result in every 1.21.1 file. 1.21.1's codecs ignore the added keys. Done when the files are read, before the
 * manager's {@code apply}, which such a framework cancels.
 */
@Mixin(SimpleJsonResourceReloadListener.class)
public abstract class RecipeJsonAliasMixin {
    @Inject(method = "prepare(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)Ljava/util/Map;",
            at = @At("RETURN"), require = 0)
    private void legacyconnector$legacyResultKeys(ResourceManager manager, ProfilerFiller profiler,
            CallbackInfoReturnable<Map<ResourceLocation, JsonElement>> cir) {
        if ((Object) this instanceof RecipeManager && org.kylepitcock.legacyconnector.v1_20_1.migrate.RecipeCompat.legacyReadersPresent())
            org.kylepitcock.legacyconnector.v1_20_1.migrate.RecipeCompat.addLegacyResultKeys(cir.getReturnValue());
    }
}
