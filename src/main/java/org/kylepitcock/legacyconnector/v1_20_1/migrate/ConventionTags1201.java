package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.mojang.serialization.Codec;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;

/**
 * Forge 1.20.1's shared tags lived under {@code forge:} ({@code forge:ingots/steel}); NeoForge 1.21.1's live under {@code c:} ({@code c:ingots/steel}),
 * and the loader moves every {@code data/forge/tags} file of a legacy jar there ({@code DataConverter1201.mapPath}). A tag key a legacy mod builds in
 * code ({@code TagKey.create}, {@code ItemTags.create}, a config string read through {@code TagKey.codec}) still says {@code forge:}, so it named an empty
 * tag: a unifier saw every shared tag as missing, a machine found no inputs. Such a key is built under the {@code c:} name the data went to (the
 * loader's own table, so code and data agree). Other namespaces are untouched.
 *
 * <p>Tags still written under {@code forge:} while the game runs (a mod's generated data pack, a script) are folded into their {@code c:} twin when the
 * tags are built ({@link #foldForgeTags}), so a key the mod now asks for under {@code c:} holds them too.
 */
public final class ConventionTags1201 {
    private ConventionTags1201() {}

    private static final Map<ResourceLocation, ResourceLocation> MAPPED = new ConcurrentHashMap<>();
    private static volatile MethodHandle mapTag;
    private static volatile boolean mapTagLooked;

    /** The {@code c:} location of a {@code forge:} tag location; any other location as it is. */
    public static ResourceLocation map(ResourceLocation location) {
        if (location == null || !"forge".equals(location.getNamespace())) return location;
        return MAPPED.computeIfAbsent(location, ConventionTags1201::convert);
    }

    private static ResourceLocation convert(ResourceLocation location) {
        String mapped = null;
        MethodHandle h = mapTagHandle();
        if (h != null) {
            try {
                mapped = (String) h.invokeExact(location.toString());
            } catch (Throwable t) {
                mapped = null;
            }
        }
        if (mapped == null || !mapped.startsWith("c:")) mapped = "c:" + location.getPath();
        ResourceLocation r = ResourceLocation.tryParse(mapped);
        return r != null ? r : location;
    }

    private static MethodHandle mapTagHandle() {
        if (mapTagLooked) return mapTag;
        synchronized (ConventionTags1201.class) {
            if (!mapTagLooked) {
                try {
                    Class<?> c = Class.forName("org.kylepitcock.legacyconnector.loader.resource.DataConverter1201", true, ConventionTags1201.class.getClassLoader());
                    mapTag = MethodHandles.publicLookup().findStatic(c, "mapTag", MethodType.methodType(String.class, String.class));
                } catch (ReflectiveOperationException | LinkageError e) {
                    mapTag = null; // no loader table: the path is kept under c:
                }
                mapTagLooked = true;
            }
        }
        return mapTag;
    }

    // ---- call rows (mc-calls.tsv) ---------------------------------------------------------------------------------------------------------

    /** {@code TagKey.create(registry, forge:x)}: the key of the {@code c:} tag the data went to. */
    public static <T> TagKey<T> create(ResourceKey<? extends Registry<T>> registry, ResourceLocation location) {
        return TagKey.create(registry, map(location));
    }

    /** {@code ItemTags.create(forge:x)} (Forge's helper, kept by NeoForge). */
    public static TagKey<Item> itemTag(ResourceLocation location) {
        return ItemTags.create(map(location));
    }

    /** {@code BlockTags.create(forge:x)}. */
    public static TagKey<Block> blockTag(ResourceLocation location) {
        return BlockTags.create(map(location));
    }

    /** {@code FluidTags.create(forge:x)}. */
    public static TagKey<Fluid> fluidTag(ResourceLocation location) {
        return FluidTags.create(map(location));
    }

    /** {@code TagKey.codec(registry)}: a {@code forge:} key read from a mod's config or data decodes as its {@code c:} key. */
    public static <T> Codec<TagKey<T>> codec(ResourceKey<? extends Registry<T>> registry) {
        return TagKey.codec(registry).xmap(ConventionTags1201::mapKey, k -> k);
    }

    /** {@code TagKey.hashedCodec(registry)} ({@code "#forge:x"}), likewise. */
    public static <T> Codec<TagKey<T>> hashedCodec(ResourceKey<? extends Registry<T>> registry) {
        return TagKey.hashedCodec(registry).xmap(ConventionTags1201::mapKey, k -> k);
    }

    /** A key under {@code c:} when it was made under {@code forge:}. */
    public static <T> TagKey<T> mapKey(TagKey<T> key) {
        if (key == null || !"forge".equals(key.location().getNamespace())) return key;
        return TagKey.create(key.registry(), map(key.location()));
    }

    // ---- tag loading ------------------------------------------------------------------------------------------------------------------------

    /**
     * After a registry's tags are built: every {@code c:} tag whose path is the same under Forge's name ({@code c:ingots/steel} is
     * {@code forge:ingots/steel}) is also present under {@code forge:}, with the same values (added to a {@code forge:} tag of that name that a run-time
     * pack still wrote). Code that looks a tag up by its Forge name in the built tags (a unifier reading its config's {@code forge:} names, a
     * script) finds it, as on 1.20.1. Done on the built values, not as tag references: NeoForge's own {@code c:} tags reference {@code #forge:} ones,
     * so a reference back would be a cycle. Only while the 1.20.1 hosting is on.
     */
    public static <T> int aliasForgeTags(Map<ResourceLocation, java.util.Collection<T>> built) {
        if (built == null || built.isEmpty()) return 0;
        int aliased = 0;
        List<Map.Entry<ResourceLocation, java.util.Collection<T>>> cTags = new ArrayList<>();
        for (Map.Entry<ResourceLocation, java.util.Collection<T>> e : built.entrySet()) if ("c".equals(e.getKey().getNamespace())) cTags.add(e);
        for (Map.Entry<ResourceLocation, java.util.Collection<T>> e : cTags) {
            ResourceLocation forge = ResourceLocation.fromNamespaceAndPath("forge", e.getKey().getPath());
            if (!e.getKey().equals(map(forge))) continue; // a renamed path (forge:stone is c:stones): no Forge name to give back
            java.util.Collection<T> own = built.get(forge);
            if (own == null || own.isEmpty()) {
                built.put(forge, e.getValue());
            } else {
                java.util.LinkedHashSet<T> union = new java.util.LinkedHashSet<>(own);
                union.addAll(e.getValue());
                built.put(forge, List.copyOf(union));
            }
            aliased++;
        }
        return aliased;
    }

    /**
     * Before a registry's tags are built: the entries of every {@code forge:} tag still present (written at run time, not by a jar the loader
     * translated) are added to its {@code c:} twin, made optional (a missing entry must not fail the twin). Removal entries and a reference to the
     * twin itself are left out (no cycle); the {@code forge:} tag stays as it is. Only while the 1.20.1 hosting is on.
     */
    public static int foldForgeTags(Map<ResourceLocation, List<TagLoader.EntryWithSource>> tags) {
        if (tags == null || tags.isEmpty()) return 0;
        int folded = 0;
        List<ResourceLocation> forgeKeys = new ArrayList<>();
        for (ResourceLocation id : tags.keySet()) if ("forge".equals(id.getNamespace())) forgeKeys.add(id);
        for (ResourceLocation forgeId : forgeKeys) {
            ResourceLocation twin = map(forgeId);
            if (twin == null || twin.equals(forgeId)) continue;
            List<TagLoader.EntryWithSource> from = tags.get(forgeId);
            if (from == null || from.isEmpty()) continue;
            List<TagLoader.EntryWithSource> to = tags.get(twin);
            if (to == null) {
                to = new org.kylepitcock.legacyconnector.v1_18_2.migrate.TagBuilder1182(); // the list kind load() makes while hosting
                tags.put(twin, to);
            }
            for (TagLoader.EntryWithSource e : List.copyOf(from)) {
                if (e.remove()) continue;
                TagEntry entry = e.entry();
                if (entry.isTag() && twin.equals(entry.getId())) continue;
                TagEntry optional = entry.isTag() ? TagEntry.optionalTag(entry.getId()) : TagEntry.optionalElement(entry.getId());
                to.add(new TagLoader.EntryWithSource(optional, e.source()));
            }
            folded++;
        }
        return folded;
    }
}
