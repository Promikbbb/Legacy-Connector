package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * Stands in for {@code net.minecraft.world.level.storage.loot.LootDataManager} (1.20.1, removed) and 1.19.2's {@code LootTables}: the loot tables
 * come from reloadable registries now (the running server's, or those of a data load just finished, before the server exists). Only the table lookups
 * mods used are offered.
 * <p>
 * A manager made with {@code new LootDataManager()} is also, as in 1.20.1, a reload listener of its own: a mod that registers it with a resource manager
 * it reloads itself (a recipe viewer showing loot on a remote client, where no server holds the tables) gets the loot data of those resources, parsed
 * with the codecs and the registries 1.21.1's own loot load uses. Mods subclass it (data generators override {@code getLootTable}).
 */
public class LegacyLootData implements net.minecraft.server.packs.resources.PreparableReloadListener {
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static final com.google.gson.Gson GSON = new com.google.gson.Gson();

    /** The registries read, each time (the server's change with every reload); null: an empty manager, or one that loads its own data. */
    private final Supplier<ReloadableServerRegistries.Holder> registries;
    /** What {@link #reload} loaded, by loot data type (null until a reload finished). */
    private volatile java.util.Map<net.minecraft.world.level.storage.loot.LootDataType<?>, java.util.Map<ResourceLocation, Object>> loaded;

    /** {@code new LootDataManager()}: an empty one that nothing loads into (mods make it where there is no server, on a remote client). */
    public LegacyLootData() {
        this.registries = null;
    }

    LegacyLootData(MinecraftServer server) {
        this.registries = server == null ? null : server::reloadableRegistries;
    }

    /** The loot data of one data load ({@code ReloadableServerResources.fullRegistries()}). */
    LegacyLootData(ReloadableServerRegistries.Holder holder) {
        this.registries = holder == null ? null : () -> holder;
    }

    private ReloadableServerRegistries.Holder holder() {
        return registries == null ? null : registries.get();
    }

    /** {@code getKeys(type)}: the ids of the loaded loot data of one type. */
    public java.util.Collection<ResourceLocation> getKeys(net.minecraft.world.level.storage.loot.LootDataType<?> type) {
        var own = loaded;
        if (own != null) return java.util.Collections.unmodifiableSet(own.getOrDefault(type, java.util.Map.of()).keySet());
        ReloadableServerRegistries.Holder h = holder();
        if (h == null) return java.util.List.of();
        return h.getKeys(type.registryKey());
    }

    /** {@code getElementOptional(type, id)}: one loaded loot table, predicate or modifier. */
    @SuppressWarnings("unchecked")
    public <T> java.util.Optional<T> getElementOptional(net.minecraft.world.level.storage.loot.LootDataType<T> type, ResourceLocation id) {
        var own = loaded;
        if (own != null) return java.util.Optional.ofNullable((T) own.getOrDefault(type, java.util.Map.of()).get(id));
        ReloadableServerRegistries.Holder h = holder();
        if (h == null) return java.util.Optional.empty();
        return (java.util.Optional<T>) h.get().registryOrThrow((ResourceKey<net.minecraft.core.Registry<T>>) type.registryKey()).getOptional(id);
    }

    /** {@code getElement(type, id)}: one loaded loot table, predicate or modifier, or null. */
    public <T> T getElement(net.minecraft.world.level.storage.loot.LootDataType<T> type, ResourceLocation id) {
        return getElementOptional(type, id).orElse(null);
    }

    /**
     * 1.20.1 {@code reload}: reads every loot table, predicate and item modifier of the resources (1.21.1's folders, as its own loot load reads them) and
     * keeps them for the lookups above. Entries that do not parse are skipped and counted in one log line, as 1.21.1 skips them.
     */
    @Override
    public java.util.concurrent.CompletableFuture<Void> reload(PreparationBarrier barrier, net.minecraft.server.packs.resources.ResourceManager resources,
            net.minecraft.util.profiling.ProfilerFiller prepareProfiler, net.minecraft.util.profiling.ProfilerFiller applyProfiler,
            java.util.concurrent.Executor background, java.util.concurrent.Executor game) {
        return java.util.concurrent.CompletableFuture.supplyAsync(() -> load(resources, MigrateContext.registries()), background)
                .thenCompose(barrier::wait)
                .thenAcceptAsync(data -> this.loaded = data, game);
    }

    /** Parses the loot data of {@code resources} with the registries of {@code lookup} (package-private for tests). */
    static java.util.Map<net.minecraft.world.level.storage.loot.LootDataType<?>, java.util.Map<ResourceLocation, Object>> load(
            net.minecraft.server.packs.resources.ResourceManager resources, net.minecraft.core.HolderLookup.Provider lookup) {
        net.minecraft.resources.RegistryOps<com.google.gson.JsonElement> ops = net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, lookup);
        java.util.Map<net.minecraft.world.level.storage.loot.LootDataType<?>, java.util.Map<ResourceLocation, Object>> out = new java.util.HashMap<>();
        int[] failed = {0};
        net.minecraft.world.level.storage.loot.LootDataType.values().forEach(type -> {
            java.util.Map<ResourceLocation, com.google.gson.JsonElement> json = new java.util.HashMap<>();
            net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener.scanDirectory(resources, Registries.elementsDirPath(type.registryKey()), GSON, json);
            java.util.Map<ResourceLocation, Object> values = new java.util.HashMap<>();
            json.forEach((id, element) -> {
                try {
                    type.deserialize(id, ops, element).ifPresent(v -> values.put(id, v));
                } catch (RuntimeException e) {
                    failed[0]++;
                }
            });
            out.put(type, values);
        });
        if (failed[0] > 0) LOGGER.warn("Legacy loot data manager: {} loot entries did not parse", failed[0]);
        return out;
    }

    /** 1.19.2 {@code ItemModifierManager.get(id)}: a loaded item modifier, or null. */
    public net.minecraft.world.level.storage.loot.functions.LootItemFunction getItemModifier(ResourceLocation id) {
        if (loaded != null) return getElement(net.minecraft.world.level.storage.loot.LootDataType.MODIFIER, id);
        ReloadableServerRegistries.Holder h = holder();
        if (h == null) return null;
        return h.get().registryOrThrow(Registries.ITEM_MODIFIER).getOptional(id).orElse(null);
    }

    /** 1.19.2 {@code PredicateManager.get(id)}: a loaded predicate, or null. */
    public net.minecraft.world.level.storage.loot.predicates.LootItemCondition getPredicate(ResourceLocation id) {
        if (loaded != null) return getElement(net.minecraft.world.level.storage.loot.LootDataType.PREDICATE, id);
        ReloadableServerRegistries.Holder h = holder();
        if (h == null) return null;
        return h.get().registryOrThrow(Registries.PREDICATE).getOptional(id).orElse(null);
    }

    /** {@code getLootTable(id)} (1.19.2: {@code LootTables.get(id)}). */
    public LootTable getLootTable(ResourceLocation id) {
        if (loaded != null) return getElementOptional(net.minecraft.world.level.storage.loot.LootDataType.TABLE, id).orElse(LootTable.EMPTY);
        ReloadableServerRegistries.Holder h = holder();
        if (h == null) return LootTable.EMPTY;
        return h.getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
    }
}
