package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonSerializationContext;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

/**
 * Loot functions and conditions registered by a 1.20.1 mod carry a JSON {@link LegacyLootSerializer}; 1.21.1 wants a map codec. The codec built here hands the
 * serializer the JSON object of the entry (best effort: the context deserializes plain Gson types, nested loot objects come as their JSON).
 */
public final class LootCompat {
    /**
     * The loot objects a 1.20.1 serializer asks its context for ({@code context.deserialize(json, NumberProvider.class)}) read through their 1.21.1 codecs.
     * 1.20.1's Deserializers also had adapters for {@code LootContext.EntityTarget} ("this", "killer": plain Gson reads an enum by its constant name, THIS, and
     * gave null, so Twilight Forest's giant pick condition failed on every roll) and {@code IntRange}.
     */
    private static final Gson GSON = new GsonBuilder()
            .registerTypeHierarchyAdapter(net.minecraft.world.level.storage.loot.LootContext.EntityTarget.class, codecAdapter(() -> LootCompat.ENTITY_TARGET))
            .registerTypeHierarchyAdapter(net.minecraft.world.level.storage.loot.IntRange.class, codecAdapter(() -> net.minecraft.world.level.storage.loot.IntRange.CODEC))
            .registerTypeHierarchyAdapter(net.minecraft.world.level.storage.loot.providers.number.NumberProvider.class, codecAdapter(() -> net.minecraft.world.level.storage.loot.providers.number.NumberProviders.CODEC))
            .registerTypeHierarchyAdapter(LootItemCondition.class, codecAdapter(() -> LootItemCondition.DIRECT_CODEC))
            .registerTypeHierarchyAdapter(net.minecraft.world.level.storage.loot.functions.LootItemFunction.class, codecAdapter(() -> net.minecraft.world.level.storage.loot.functions.LootItemFunctions.ROOT_CODEC))
            .create();

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static com.google.gson.TypeAdapter codecAdapter(java.util.function.Supplier<com.mojang.serialization.Codec> codec) {
        return new com.google.gson.TypeAdapter<Object>() {
            @Override
            public void write(com.google.gson.stream.JsonWriter out, Object value) throws java.io.IOException {
                if (value == null) { out.nullValue(); return; }
                JsonElement tree = (JsonElement) codec.get().encodeStart(jsonOps(), value).resultOrPartial(m -> { throw new JsonParseException(String.valueOf(m)); }).orElseThrow();
                com.google.gson.internal.Streams.write(tree, out);
            }

            @Override
            public Object read(com.google.gson.stream.JsonReader in) throws java.io.IOException {
                JsonElement tree = com.google.gson.internal.Streams.parse(in);
                return codec.get().parse(jsonOps(), tree).resultOrPartial(m -> { throw new JsonParseException(String.valueOf(m)); }).orElseThrow();
            }
        };
    }

    private LootCompat() {}

    /** 1.20.1's names of the entity targets that 1.21.1 renamed (killer is the attacker now); "this" kept its name. */
    private static final java.util.Map<String, String> LEGACY_ENTITY_TARGETS = java.util.Map.of(
            "killer", "attacker", "direct_killer", "direct_attacker", "killer_player", "attacking_player");

    /**
     * {@code LootContext.EntityTarget} as 1.20.1 JSON names it: 1.21.1's names, and the 1.20.1 names of the targets it renamed. Written with the 1.21.1 name
     * (the same codec reads it back).
     */
    public static final com.mojang.serialization.Codec<net.minecraft.world.level.storage.loot.LootContext.EntityTarget> ENTITY_TARGET =
            com.mojang.serialization.Codec.STRING.comapFlatMap(name -> {
                var target = net.minecraft.world.level.storage.loot.LootContext.EntityTarget.CODEC.byName(LEGACY_ENTITY_TARGETS.getOrDefault(name, name));
                return target != null ? DataResult.success(target) : DataResult.error(() -> "Unknown entity target " + name);
            }, net.minecraft.world.level.storage.loot.LootContext.EntityTarget::getSerializedName);

    private static final JsonDeserializationContext READ = new JsonDeserializationContext() {
        @Override
        public <R> R deserialize(JsonElement json, Type type) throws JsonParseException {
            return GSON.fromJson(json, type);
        }
    };

    private static final JsonSerializationContext WRITE = new JsonSerializationContext() {
        @Override
        public JsonElement serialize(Object src) {
            return GSON.toJsonTree(src);
        }

        @Override
        public JsonElement serialize(Object src, Type type) {
            return GSON.toJsonTree(src, type);
        }
    };

    /**
     * {@code LootItemConditions.register(name, serializer)} (private in vanilla, opened by access transformers): registers the condition type under
     * the name (no namespace: minecraft) as the vanilla method did. Mods call it while registries take entries.
     */
    @SuppressWarnings("unchecked")
    public static net.minecraft.world.level.storage.loot.predicates.LootItemConditionType registerCondition(String name, LegacyLootSerializer serializer) {
        var type = new net.minecraft.world.level.storage.loot.predicates.LootItemConditionType(codec(serializer));
        return net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.LOOT_CONDITION_TYPE,
                net.minecraft.resources.ResourceLocation.parse(name), type);
    }

    /** {@code new LootItemFunctionType(serializer)} and {@code new LootItemConditionType(serializer)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static MapCodec codec(LegacyLootSerializer serializer) {
        return new MapCodec<Object>() {
            @Override
            public <T> Stream<T> keys(DynamicOps<T> ops) {
                return Stream.empty();
            }

            @Override
            public <T> DataResult<Object> decode(DynamicOps<T> ops, MapLike<T> input) {
                JsonObject json = new JsonObject();
                input.entries().forEach(entry -> ops.getStringValue(entry.getFirst()).result()
                        .ifPresent(key -> json.add(key, ops.convertTo(JsonOps.INSTANCE, entry.getSecond()))));
                DynamicOps<JsonElement> outer = JSON_OPS.get();
                JSON_OPS.set(jsonOpsLike(ops));
                try {
                    return DataResult.success(serializer.deserialize(json, READ));
                } catch (RuntimeException e) {
                    return DataResult.error(() -> "Could not read " + serializer.getClass().getName() + ": " + e);
                } finally {
                    JSON_OPS.set(outer);
                }
            }

            @Override
            public <T> RecordBuilder<T> encode(Object value, DynamicOps<T> ops, RecordBuilder<T> prefix) {
                JsonObject json = new JsonObject();
                DynamicOps<JsonElement> outer = JSON_OPS.get();
                JSON_OPS.set(jsonOpsLike(ops));
                try {
                    serializer.serialize(json, value, WRITE);
                } catch (RuntimeException e) {
                    return prefix.withErrorsFrom(DataResult.error(() -> "Could not write " + serializer.getClass().getName() + ": " + e));
                } finally {
                    JSON_OPS.set(outer);
                }
                for (var e : json.entrySet()) prefix.add(e.getKey(), JsonOps.INSTANCE.convertTo(ops, e.getValue()));
                return prefix;
            }
        };
    }

    /**
     * {@code CompositeEntryBase.createSerializer(constructor)}: the serializer of a mod's composite loot entry (children plus conditions, as alternatives,
     * groups and sequences). 1.21.1's {@code createCodec} reads and writes the same JSON, so the serializer goes through it.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static LegacyLootEntrySerializer compositeSerializer(net.minecraft.world.level.storage.loot.entries.CompositeEntryBase.CompositeEntryConstructor constructor) {
        MapCodec codec = net.minecraft.world.level.storage.loot.entries.CompositeEntryBase.createCodec(constructor);
        return new LegacyLootEntrySerializer() {
            @Override
            public void serializeCustom(JsonObject json, net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer value,
                    com.google.gson.JsonSerializationContext context) {
                JsonElement tree = (JsonElement) codec.codec().encodeStart(jsonOps(), value).resultOrPartial(m -> { throw new JsonParseException(String.valueOf(m)); }).orElseThrow();
                for (var e : tree.getAsJsonObject().entrySet()) if (!e.getKey().equals("conditions")) json.add(e.getKey(), e.getValue());
            }

            @Override
            public net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer deserializeCustom(JsonObject json,
                    JsonDeserializationContext context, LootItemCondition[] conditions) {
                return (net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer) codec.codec().parse(jsonOps(), json)
                        .resultOrPartial(m -> { throw new JsonParseException(String.valueOf(m)); }).orElseThrow();
            }
        };
    }

    /** The JSON ops of the codec call a legacy serializer runs inside (registry access included), for the nested codecs it reaches. */
    private static final ThreadLocal<DynamicOps<JsonElement>> JSON_OPS = new ThreadLocal<>();

    /**
     * 1.20.1's loot JSON was read with the registries at hand (an enchantment bonus inside a mod's serializer named its enchantment); 1.21.1 codecs need
     * RegistryOps for that. The ops of the enclosing codec call, else the running world's, else plain JSON.
     */
    static DynamicOps<JsonElement> jsonOps() {
        DynamicOps<JsonElement> ops = JSON_OPS.get();
        if (ops != null) return ops;
        try {
            return MigrateContext.provider().createSerializationContext(JsonOps.INSTANCE);
        } catch (RuntimeException e) {
            return JsonOps.INSTANCE;
        }
    }

    private static DynamicOps<JsonElement> jsonOpsLike(DynamicOps<?> ops) {
        return ops instanceof net.minecraft.resources.RegistryOps<?> registryOps ? registryOps.withParent(JsonOps.INSTANCE) : null;
    }

    /** The {@code conditions} array of a loot function JSON, parsed. */
    public static LootItemCondition[] conditions(JsonObject json) {
        List<LootItemCondition> out = new ArrayList<>();
        if (json.has("conditions") && json.get("conditions").isJsonArray()) {
            for (JsonElement el : json.getAsJsonArray("conditions")) {
                LootItemCondition.DIRECT_CODEC.parse(jsonOps(), el).result().ifPresent(out::add);
            }
        }
        return out.toArray(new LootItemCondition[0]);
    }
    /** The id inside a registry key: a 1.20.1 callback that was given the loot table's {@code ResourceLocation} is now given its {@code ResourceKey}. */
    public static net.minecraft.resources.ResourceLocation keyLocation(net.minecraft.resources.ResourceKey<?> key) {
        return key == null ? null : key.location();
    }

    /** A 1.21.1 list of child entries as the array a 1.20.1 {@code CompositeEntryConstructor} lambda takes. */
    public static net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer[] entryArray(List<net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer> entries) {
        return entries == null ? new net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer[0] : entries.toArray(new net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer[0]);
    }

    /** A 1.21.1 list of conditions as the array a 1.20.1 lambda takes. */
    public static LootItemCondition[] conditionArray(List<LootItemCondition> conditions) {
        return conditions == null ? new LootItemCondition[0] : conditions.toArray(new LootItemCondition[0]);
    }
}
