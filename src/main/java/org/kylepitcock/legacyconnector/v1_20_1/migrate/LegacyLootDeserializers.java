package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import java.lang.reflect.Type;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.IntRange;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntries;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctions;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;
import net.minecraft.world.level.storage.loot.providers.number.NumberProviders;

/**
 * Stands in for {@code net.minecraft.world.level.storage.loot.Deserializers} (1.20.1): the Gson builders that read and write loot tables and loot functions as
 * JSON. 1.21.1 reads them through codecs, so each loot type gets a Gson adapter over its codec, resolved against the registries of the running game
 * (enchantments and the like). What it writes is in the 1.20.1 shape ({@link LootJson1201}): the reader is 1.20.1 code that walks the JSON itself.
 */
public final class LegacyLootDeserializers {
    private LegacyLootDeserializers() {}

    private static final class CodecAdapter<T> implements JsonSerializer<T>, JsonDeserializer<T> {
        private final Codec<T> codec;

        CodecAdapter(Codec<T> codec) {
            this.codec = codec;
        }

        @Override
        public JsonElement serialize(T src, Type type, JsonSerializationContext context) {
            DataResult<JsonElement> result = null;
            for (RegistryAccess registries : lootRegistries()) {
                result = codec.encodeStart(RegistryOps.create(JsonOps.INSTANCE, registries), src);
                // a holder of another registry set than the one tried ("not valid in current registry set"): the next candidate
                if (result.isSuccess() || !foreignHolder(result)) break;
            }
            JsonElement json = result.getOrThrow(msg -> new JsonParseException(String.valueOf(msg)));
            // the reader is 1.20.1 code: the JSON in the shape 1.20.1's Deserializers wrote
            return LootJson1201.toLegacy(json, LegacyLootDeserializers::componentsTag);
        }

        @Override
        public T deserialize(JsonElement json, Type type, JsonDeserializationContext context) {
            DynamicOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, MigrateContext.registries());
            DataResult<T> result = codec.parse(ops, json);
            if (result.isError()) {
                // the 1.20.1 shape (what serialize writes, or JSON a mod wrote itself): read again as 1.21.1 says it
                DataResult<T> again = codec.parse(ops, LootJson1201.toModern(json, LegacyLootDeserializers::tagComponents));
                if (again.isSuccess()) return again.getOrThrow();
            }
            return result.getOrThrow(msg -> new JsonParseException(String.valueOf(msg)));
        }
    }

    /**
     * The registry sets to encode loot objects with, in turn: the running server's (loot tables are its data, and their holders are its registries'),
     * then the context's ({@link MigrateContext#registries}), which may be another instance with the same keys.
     */
    static java.util.List<RegistryAccess> lootRegistries() {
        java.util.List<RegistryAccess> out = new java.util.ArrayList<>(2);
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) out.add(server.reloadableRegistries().get());
        RegistryAccess context = MigrateContext.registries();
        if (!out.contains(context)) out.add(context);
        return out;
    }

    static boolean foreignHolder(DataResult<?> result) {
        return result.error().map(e -> e.message().contains("not valid in current registry set")).orElse(false);
    }

    /** The 1.20.1 item tag (SNBT) the components of {@code set_components} give a stack, or null when they give none. */
    static String componentsTag(JsonObject components) {
        try {
            RegistryAccess registries = MigrateContext.registries();
            DataComponentPatch patch = DataComponentPatch.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, registries), components).result().orElse(null);
            if (patch == null) return null;
            ItemStack stack = new ItemStack(Items.PAPER);
            stack.applyComponents(patch);
            CompoundTag tag = ItemStackNbt.getTagCopy(stack, registries);
            return tag == null || tag.isEmpty() ? null : tag.toString();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The 1.21.1 components (JSON) of a 1.20.1 item tag, or null when it cannot be read. */
    static JsonObject tagComponents(String snbt) {
        try {
            RegistryAccess registries = MigrateContext.registries();
            CompoundTag tag = TagParser.parseTag(snbt);
            ItemStack stack = new ItemStack(Items.PAPER);
            ItemStackNbt.setTag(stack, tag);
            JsonElement json = DataComponentPatch.CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, registries), stack.getComponentsPatch()).result().orElse(null);
            return json instanceof JsonObject o ? o : null;
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException | RuntimeException e) {
            return null;
        }
    }

    private static <T> void add(GsonBuilder builder, Class<T> type, Codec<T> codec) {
        builder.registerTypeHierarchyAdapter(type, new CodecAdapter<>(codec));
    }

    /** {@code Deserializers.createFunctionSerializer()}: functions on top of the condition serializer. */
    public static GsonBuilder createFunctionSerializer() {
        GsonBuilder b = createConditionSerializer();
        add(b, LootItemFunction.class, LootItemFunctions.ROOT_CODEC);
        return b;
    }

    /**
     * {@code Deserializers.createConditionSerializer()}: conditions, number providers, and the two value types 1.20.1 registered with them, entity targets
     * ("this", not the constant name plain Gson reads; also the 1.20.1 names of the targets 1.21.1 renamed) and int ranges.
     */
    public static GsonBuilder createConditionSerializer() {
        GsonBuilder b = new GsonBuilder();
        add(b, IntRange.class, IntRange.CODEC);
        add(b, LootItemCondition.class, LootItemCondition.DIRECT_CODEC);
        add(b, NumberProvider.class, NumberProviders.CODEC);
        add(b, LootContext.EntityTarget.class, LootCompat.ENTITY_TARGET);
        return b;
    }

    /** {@code Deserializers.createLootTableSerializer()}: loot tables, pools and entries on top of the function serializer. */
    public static GsonBuilder createLootTableSerializer() {
        GsonBuilder b = createFunctionSerializer();
        add(b, LootTable.class, LootTable.DIRECT_CODEC);
        add(b, LootPool.class, LootPool.CODEC);
        add(b, LootPoolEntryContainer.class, LootPoolEntries.CODEC);
        return b;
    }
}
