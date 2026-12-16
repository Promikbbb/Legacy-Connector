package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootDataType;
import net.minecraft.world.level.storage.loot.LootParams;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyLootData;

/**
 * 1.19.2 loot calls on 1.21.1 (stage C rows): {@code getDrops} took the old {@code LootContext.Builder} ({@link LegacyLootContextBuilder1192}),
 * 1.20 takes a {@link LootParams.Builder}; {@code LootTables} became the loot data manager (the 1.20.1 layer's {@link LegacyLootData}).
 */
public final class Loot1192 {
    private Loot1192() {}

    /** The builder a mod's old {@code getDrops(state, builder)} override receives: the parameters vanilla passed, shared. */
    public static LegacyLootContextBuilder1192 wrap(LootParams.Builder params) {
        return new LegacyLootContextBuilder1192(params);
    }

    /** {@code state.getDrops(builder)}. */
    public static List<ItemStack> getDrops(BlockBehaviour.BlockStateBase state, LegacyLootContextBuilder1192 builder) {
        return state.getDrops(builder.params());
    }

    /**
     * {@code block.getDrops(state, builder)} and {@code super.getDrops(state, builder)} (the method is protected on 1.21.1: the state calls it; a super call
     * is marked by the layer, so the mod's override is not entered again).
     */
    public static List<ItemStack> blockDrops(BlockBehaviour block, BlockState state, LegacyLootContextBuilder1192 builder) {
        return state.getDrops(builder.params());
    }

    /** {@code lootTables.getIds()}. */
    /**
     * Forge 1.19.2's {@code LootTableLoadEvent.getLootTableManager()} (removed in 1.20): the loot data of the running server. Faithful to 1.18.2 /
     * 1.19.2: {@code LootTables.apply} fired the event for each table while building the new tables in a local map and assigned them only after all
     * events, so a handler read the previous reload's tables (none on the first load). Here: no server yet on the first load (empty), the server's
     * current data, still the previous reload's, on a reload.
     */
    public static LegacyLootData lootTableManager(net.neoforged.neoforge.event.LootTableLoadEvent event) {
        return org.kylepitcock.legacyconnector.v1_20_1.migrate.MiscCompat.getLootData(net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer());
    }

    public static Set<ResourceLocation> ids(LegacyLootData data) {
        return new HashSet<>(data.getKeys(LootDataType.TABLE));
    }

    /** {@code LootTables.validate(context, id, table)}: the table checked against its parameter set, as a named element. */
    public static void validate(net.minecraft.world.level.storage.loot.ValidationContext context, ResourceLocation id,
            net.minecraft.world.level.storage.loot.LootTable table) {
        table.validate(context.setParams(table.getParamSet()).enterElement("{" + id + "}",
                net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, id)));
    }

    /** 1.19.2 {@code ValidationContext.hasVisitedTable(id)} (1.20: hasVisitedElement of a loot data key; 1.21: of a registry key). */
    public static boolean hasVisitedTable(net.minecraft.world.level.storage.loot.ValidationContext context, ResourceLocation id) {
        return context.hasVisitedElement(lootTableKey(id));
    }

    /**
     * 1.19.2 {@code ValidationContext.resolveLootTable(id)}: the table from the context's resolver (the tables being validated), null when there is
     * none or the context resolves no references, as 1.19.2's resolver answered for an unknown id.
     */
    public static net.minecraft.world.level.storage.loot.LootTable resolveLootTable(net.minecraft.world.level.storage.loot.ValidationContext context,
            ResourceLocation id) {
        if (!context.allowsReferences()) return null;
        return context.resolver().get(net.minecraft.core.registries.Registries.LOOT_TABLE, lootTableKey(id))
                .map(net.minecraft.core.Holder::value).orElse(null);
    }

    /** 1.19.2 {@code ValidationContext.enterTable(name, id)}. */
    public static net.minecraft.world.level.storage.loot.ValidationContext enterTable(net.minecraft.world.level.storage.loot.ValidationContext context,
            String name, ResourceLocation id) {
        return context.enterElement(name, lootTableKey(id));
    }

    private static net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> lootTableKey(ResourceLocation id) {
        return net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, id);
    }

    /**
     * {@code LootTables.serialize(table)}: the table as JSON, in the shape 1.19.2 code reads. 1.20.5 renamed a {@code minecraft:loot_table} entry's
     * {@code name} to {@code value}; mods that walk the JSON (MineColonies' loot analyzer reads every entry's {@code name}) find it under the old key too.
     */
    public static com.google.gson.JsonElement serialize(net.minecraft.world.level.storage.loot.LootTable table) {
        com.google.gson.JsonElement json = net.minecraft.world.level.storage.loot.LootTable.DIRECT_CODEC.encodeStart(
                net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,
                        org.kylepitcock.legacyconnector.v1_20_1.migrate.MigrateContext.provider()), table).getOrThrow();
        legacyShape(json);
        return json;
    }

    /** Adds the 1.19.2 {@code name} of each {@code minecraft:loot_table} entry that names its table ({@code value}); an inline table has no name. */
    static void legacyShape(com.google.gson.JsonElement json) {
        if (json instanceof com.google.gson.JsonArray array) {
            for (com.google.gson.JsonElement e : array) legacyShape(e);
        } else if (json instanceof com.google.gson.JsonObject object) {
            if (!object.has("name") && object.get("type") instanceof com.google.gson.JsonPrimitive type
                    && (type.getAsString().equals("minecraft:loot_table") || type.getAsString().equals("loot_table"))
                    && object.get("value") instanceof com.google.gson.JsonPrimitive value && value.isString()) {
                object.addProperty("name", value.getAsString());
            }
            for (var e : object.entrySet()) legacyShape(e.getValue());
        }
    }

    /** {@code context.getLootTable(id)}: through the context's resolver, the empty table when there is none. */
    public static net.minecraft.world.level.storage.loot.LootTable lootTable(net.minecraft.world.level.storage.loot.LootContext context, ResourceLocation id) {
        return context.getResolver().get(net.minecraft.core.registries.Registries.LOOT_TABLE,
                        net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, id))
                .map(net.minecraft.core.Holder::value).orElse(net.minecraft.world.level.storage.loot.LootTable.EMPTY);
    }

    /**
     * {@code table.fill(container, context)}: 1.20 fills from parameters and a seed; this keeps the old body over the context (the rolled stacks are
     * split and spread over the shuffled empty slots).
     */
    public static void fill(net.minecraft.world.level.storage.loot.LootTable table, net.minecraft.world.Container container,
            net.minecraft.world.level.storage.loot.LootContext context) {
        it.unimi.dsi.fastutil.objects.ObjectArrayList<ItemStack> items = new it.unimi.dsi.fastutil.objects.ObjectArrayList<>();
        table.getRandomItemsRaw(context, net.minecraft.world.level.storage.loot.LootTable.createStackSplitter(context.getLevel(), items::add));
        net.minecraft.util.RandomSource random = context.getRandom();
        it.unimi.dsi.fastutil.objects.ObjectArrayList<Integer> slots = new it.unimi.dsi.fastutil.objects.ObjectArrayList<>();
        for (int i = 0; i < container.getContainerSize(); i++) if (container.getItem(i).isEmpty()) slots.add(i);
        net.minecraft.Util.shuffle(slots, random);
        spread(items, slots.size(), random);
        for (ItemStack stack : items) {
            if (slots.isEmpty()) return;
            container.setItem(slots.remove(slots.size() - 1), stack.isEmpty() ? ItemStack.EMPTY : stack);
        }
    }

    /** The old {@code shuffleAndSplitItems}: stacks are split into random halves until they fill the free slots, then shuffled. */
    static void spread(it.unimi.dsi.fastutil.objects.ObjectArrayList<ItemStack> items, int slots, net.minecraft.util.RandomSource random) {
        List<ItemStack> splittable = new java.util.ArrayList<>();
        java.util.Iterator<ItemStack> it = items.iterator();
        while (it.hasNext()) {
            ItemStack stack = it.next();
            if (stack.isEmpty()) {
                it.remove();
            } else if (stack.getCount() > 1) {
                splittable.add(stack);
                it.remove();
            }
        }
        while (slots - items.size() - splittable.size() > 0 && !splittable.isEmpty()) {
            ItemStack stack = splittable.remove(net.minecraft.util.Mth.nextInt(random, 0, splittable.size() - 1));
            int half = net.minecraft.util.Mth.nextInt(random, 1, stack.getCount() / 2);
            ItemStack part = stack.split(half);
            if (stack.getCount() > 1 && random.nextBoolean()) splittable.add(stack);
            else items.add(stack);
            if (part.getCount() > 1 && random.nextBoolean()) splittable.add(part);
            else items.add(part);
        }
        items.addAll(splittable);
        net.minecraft.Util.shuffle(items, random);
    }

    private static net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> tableKey(ResourceLocation id) {
        return net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, id);
    }

}
