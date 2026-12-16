package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.mojang.datafixers.util.Either;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.enchantment.Enchantment;

/**
 * The holder of a legacy enchantment taken before a world exists ({@code new EnchantmentInstance(enchantment, level)} in a mod's setup or IMC message: on
 * 1.20.1 enchantments were static, so it was valid then). Its key is known at once; the value and tags come from the running game's registry when first
 * asked, as the legacy enchantment's own holder does.
 */
final class LazyEnchantmentHolder implements Holder<Enchantment> {
    private final LegacyEnchantment enchantment;
    private final ResourceKey<Enchantment> key;

    LazyEnchantmentHolder(LegacyEnchantment enchantment, ResourceLocation id) {
        this.enchantment = enchantment;
        this.key = ResourceKey.create(Registries.ENCHANTMENT, id);
    }

    private Holder<Enchantment> live() {
        return enchantment.holder();
    }

    @Override
    public Enchantment value() {
        return live().value();
    }

    @Override
    public boolean isBound() {
        try {
            return live().isBound();
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    public boolean is(ResourceLocation location) {
        return key.location().equals(location);
    }

    @Override
    public boolean is(ResourceKey<Enchantment> resourceKey) {
        return key.equals(resourceKey);
    }

    @Override
    public boolean is(Predicate<ResourceKey<Enchantment>> predicate) {
        return predicate.test(key);
    }

    @Override
    public boolean is(TagKey<Enchantment> tagKey) {
        try {
            return live().is(tagKey);
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    public boolean is(Holder<Enchantment> holder) {
        return holder != null && holder.is(key);
    }

    @Override
    public Stream<TagKey<Enchantment>> tags() {
        try {
            return live().tags();
        } catch (RuntimeException e) {
            return Stream.empty();
        }
    }

    @Override
    public Either<ResourceKey<Enchantment>, Enchantment> unwrap() {
        return Either.left(key);
    }

    @Override
    public Optional<ResourceKey<Enchantment>> unwrapKey() {
        return Optional.of(key);
    }

    @Override
    public Holder.Kind kind() {
        return Holder.Kind.REFERENCE;
    }

    @Override
    public boolean canSerializeIn(HolderOwner<Enchantment> owner) {
        try {
            return live().canSerializeIn(owner);
        } catch (RuntimeException e) {
            return true;
        }
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Holder<?> h && h.unwrapKey().map(key::equals).orElse(false);
    }

    @Override
    public int hashCode() {
        return key.hashCode();
    }

    @Override
    public String toString() {
        return "LazyEnchantmentHolder{" + key.location() + "}";
    }
}
