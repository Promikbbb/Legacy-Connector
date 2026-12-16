package org.kylepitcock.legacyconnector.mixin;

import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;

import com.mojang.serialization.DynamicOps;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.RegistrySynchronization;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.repository.KnownPack;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.FullySyncedRegistries1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A data pack registry a 1.20.1 mod declared with its own network codec is packed as if the client knew none of the packs: every entry goes over the wire,
 * written with that codec, and the client never reads the pack's files with it (see {@link FullySyncedRegistries1201}).
 */
@Mixin(RegistrySynchronization.class)
public abstract class RegistrySyncFullMixin {
    @Shadow
    private static <T> void packRegistry(DynamicOps<Tag> ops, RegistryDataLoader.RegistryData<T> registryData, RegistryAccess registryAccess,
            Set<KnownPack> packs, BiConsumer<ResourceKey<? extends Registry<?>>, List<RegistrySynchronization.PackedRegistryEntry>> output) {
        throw new AssertionError();
    }

    @Inject(method = "packRegistry", at = @At("HEAD"), cancellable = true)
    private static <T> void legacyconnector$sendInFull(DynamicOps<Tag> ops, RegistryDataLoader.RegistryData<T> registryData, RegistryAccess registryAccess,
            Set<KnownPack> packs, BiConsumer<ResourceKey<? extends Registry<?>>, List<RegistrySynchronization.PackedRegistryEntry>> output, CallbackInfo ci) {
        if (packs.isEmpty() || !FullySyncedRegistries1201.sendInFull(registryData.key())) return;
        packRegistry(ops, registryData, registryAccess, Set.of(), output);
        ci.cancel();
    }
}
