package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.mojang.datafixers.util.Either;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A holder set of data-driven entries named by key and resolved in the registries current when it is read. A 1.20.1 mod builds predicates over
 * enchantments in static initializers, while no world exists ({@code EnchantmentPredicate} with {@code Enchantments.SILK_TOUCH}); a holder taken then
 * belongs to no live registry, so the predicate never matched a real stack (items compare holders by identity) and could not be written in the
 * server's registries ("Element Reference{...} is not valid in current registry set"). This set resolves its keys each time it is used.
 */
public final class LiveKeyHolderSet<T> extends HolderSet.ListBacked<T> {
    private final ResourceKey<? extends Registry<T>> registry;
    private final List<ResourceKey<T>> keys;

    public LiveKeyHolderSet(ResourceKey<? extends Registry<T>> registry, List<ResourceKey<T>> keys) {
        this.registry = registry;
        this.keys = List.copyOf(keys);
    }

    @Override
    protected List<Holder<T>> contents() {
        List<Holder<T>> out = new ArrayList<>(keys.size());
        Optional<? extends Registry<T>> found = MigrateContext.registries().registry(registry);
        if (found.isEmpty()) return out;
        for (ResourceKey<T> key : keys) found.get().getHolder(key).ifPresent(out::add);
        return out;
    }

    @Override
    public Either<TagKey<T>, List<Holder<T>>> unwrap() {
        return Either.right(contents());
    }

    @Override
    public Optional<TagKey<T>> unwrapKey() {
        return Optional.empty();
    }

    @Override
    public boolean contains(Holder<T> holder) {
        return holder.unwrapKey().map(keys::contains).orElse(false);
    }

    public List<ResourceKey<T>> keys() {
        return keys;
    }

    @Override
    public String toString() {
        return "LiveKeySet[" + keys + "]";
    }
}
