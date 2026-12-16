package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.Gson;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSerializationContext;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.storage.loot.IntRange;
import net.minecraft.world.level.storage.loot.LootContext;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 1.20.1's loot Gson read {@code LootContext.EntityTarget} by its JSON name ("this", "killer") and {@code IntRange} with their own adapters. A mod's condition
 * serializer that asks its context for them (Twilight Forest's giant pick condition: {@code "entity": "this"}) got null from plain Gson, which reads an enum
 * by its constant name, and the condition failed on every roll. 1.21.1 also renamed three targets (killer is attacker), so the 1.20.1 names are read too.
 */
class LootContextValues1201Test {
    /** The loot codecs read the built-in registries (number provider types). */
    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        // as a game does it: FML's mod list exists before Minecraft's bootstrap (the block properties read it)
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        if (dist.get(null) == null) dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        }
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** A condition value read the 1.20.1 way: the entity target and an int range through the context. */
    record Condition(LootContext.EntityTarget entity, IntRange range) {}

    private static final class ConditionSerializer implements LegacyLootSerializer<Condition> {
        @Override
        public void serialize(JsonObject json, Condition value, JsonSerializationContext context) {
            json.add("entity", context.serialize(value.entity()));
            json.add("range", context.serialize(value.range()));
        }

        @Override
        public Condition deserialize(JsonObject json, JsonDeserializationContext context) {
            return new Condition(GsonHelper.getAsObject(json, "entity", context, LootContext.EntityTarget.class),
                    GsonHelper.getAsObject(json, "range", context, IntRange.class));
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void aConditionSerializerReadsAndWritesEntityTargetsAndIntRanges() {
        MapCodec<Object> codec = LootCompat.codec(new ConditionSerializer());
        var json = JsonParser.parseString("{\"entity\":\"killer\",\"range\":{\"min\":1,\"max\":3}}");

        Condition c = (Condition) codec.codec().parse(JsonOps.INSTANCE, json).getOrThrow();

        assertEquals(LootContext.EntityTarget.ATTACKER, c.entity(), "\"killer\" is 1.20.1's name of the attacker");
        assertEquals(JsonParser.parseString("{\"min\":1,\"max\":3}"), IntRange.CODEC.encodeStart(JsonOps.INSTANCE, c.range()).getOrThrow());
        JsonObject out = codec.codec().encodeStart(JsonOps.INSTANCE, c).getOrThrow().getAsJsonObject();
        assertEquals("attacker", out.get("entity").getAsString(), "written with the 1.21.1 name, which reads back");
        assertEquals(c.entity(), ((Condition) codec.codec().parse(JsonOps.INSTANCE, out.deepCopy()).getOrThrow()).entity());
    }

    @Test
    void theDeserializersStandInReadsEntityTargetsByTheirJsonName() {
        Gson gson = LegacyLootDeserializers.createConditionSerializer().create();

        assertEquals(LootContext.EntityTarget.THIS, gson.fromJson("\"this\"", LootContext.EntityTarget.class));
        assertEquals(LootContext.EntityTarget.DIRECT_ATTACKER, LegacyLootDeserializers.createFunctionSerializer().create().fromJson("\"direct_killer\"", LootContext.EntityTarget.class));
        assertEquals(LootContext.EntityTarget.ATTACKING_PLAYER, gson.fromJson("\"attacking_player\"", LootContext.EntityTarget.class));
    }
}
