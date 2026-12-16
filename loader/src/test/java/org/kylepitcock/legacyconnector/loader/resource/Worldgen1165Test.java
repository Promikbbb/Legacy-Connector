package org.kylepitcock.legacyconnector.loader.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 1.16 worldgen data: decorated configured features become configured + placed features, biomes list placed features. */
class Worldgen1165Test {
    private static final String ORE = """
            {"type":"minecraft:decorated","config":{
              "feature":{"type":"minecraft:decorated","config":{
                "feature":{"type":"minecraft:ore","config":{"target":{"predicate_type":"minecraft:tag_match","tag":"minecraft:base_stone_overworld"},
                  "state":{"Name":"m:ore"},"size":9}},
                "decorator":{"type":"minecraft:square","config":{}}}},
              "decorator":{"type":"minecraft:decorated","config":{
                "outer":{"type":"minecraft:range","config":{"bottom_offset":5,"top_offset":0,"maximum":40}},
                "inner":{"type":"minecraft:count","config":{"count":{"base":3,"spread":2}}}}}}}""";

    private static final String BIOME = """
            {"depth":0.1,"scale":0.2,"precipitation":"rain","features":[[],[],[],[],[],[],["m:ore","minecraft:ore_coal"],[],
              ["minecraft:patch_grass_plain"],[]],"carvers":{"air":["minecraft:cave","minecraft:underwater_canyon"]},"starts":[]}""";

    private static Map<String, byte[]> jar() {
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("data/m/worldgen/configured_feature/ore.json", ORE.getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/biome/b.json", BIOME.getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/configured_carver/cave.json", "{\"type\":\"minecraft:cave\",\"config\":{\"probability\":0.14}}".getBytes(StandardCharsets.UTF_8));
        return m;
    }

    private static JsonObject json(byte[] b) {
        return JsonParser.parseString(new String(b, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    @Test
    void decoratedOreBecomesConfiguredAndPlacedFeatures() {
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        Map<String, byte[]> out = Worldgen1165.applyAll(jar(), stats);
        JsonObject configured = json(out.get("data/m/worldgen/configured_feature/ore.json"));
        assertEquals("minecraft:ore", configured.get("type").getAsString());
        JsonObject config = configured.getAsJsonObject("config");
        JsonArray targets = config.getAsJsonArray("targets");
        assertEquals(2, targets.size());
        assertEquals("minecraft:stone_ore_replaceables", targets.get(0).getAsJsonObject().getAsJsonObject("target").get("tag").getAsString());
        assertEquals("m:ore", targets.get(0).getAsJsonObject().getAsJsonObject("state").get("Name").getAsString());
        assertEquals("minecraft:deepslate_ore_replaceables", targets.get(1).getAsJsonObject().getAsJsonObject("target").get("tag").getAsString());
        assertEquals("m:ore_deepslate", targets.get(1).getAsJsonObject().getAsJsonObject("state").get("Name").getAsString());
        assertEquals(0.0, config.get("discard_chance_on_air_exposure").getAsDouble());
        JsonObject placed = json(out.get("data/m/worldgen/placed_feature/ore.json"));
        assertEquals("m:ore", placed.get("feature").getAsString());
        JsonArray mods = placed.getAsJsonArray("placement");
        // outermost first: range (extended down to above_bottom: 0 for deepslate), count, then the square of the inner decorated feature, then the biome filter
        assertEquals("minecraft:height_range", mods.get(0).getAsJsonObject().get("type").getAsString());
        assertEquals(0, mods.get(0).getAsJsonObject().getAsJsonObject("height").getAsJsonObject("min_inclusive").get("above_bottom").getAsInt());
        assertEquals(39, mods.get(0).getAsJsonObject().getAsJsonObject("height").getAsJsonObject("max_inclusive").get("absolute").getAsInt());
        JsonObject count = mods.get(1).getAsJsonObject();
        assertEquals("minecraft:count", count.get("type").getAsString());
        assertEquals(5, count.getAsJsonObject("count").get("max_inclusive").getAsInt());
        assertEquals("minecraft:in_square", mods.get(2).getAsJsonObject().get("type").getAsString());
        assertEquals("minecraft:biome", mods.get(3).getAsJsonObject().get("type").getAsString());
        assertEquals(1, stats.counts.get("worldgen_1165_feature_converted"));
    }

    @Test
    void biomeListsPlacedFeaturesInTheModernStepsAndKeptCarvers() {
        Map<String, byte[]> out = Worldgen1165.applyAll(jar(), new DataConverter1201.Stats());
        JsonObject biome = json(out.get("data/m/worldgen/biome/b.json"));
        JsonArray steps = biome.getAsJsonArray("features");
        assertEquals(11, steps.size());
        String ores = steps.get(6).toString();
        assertTrue(ores.contains("\"m:ore\""), ores);
        assertTrue(ores.contains("minecraft:ore_coal_upper") && ores.contains("minecraft:ore_coal_lower"), ores);
        // 1.16's vegetation (index 8) is 1.21's index 9, after the fluid springs
        assertTrue(steps.get(9).toString().contains("minecraft:patch_grass_plain"), steps.toString());
        String carvers = biome.getAsJsonObject("carvers").toString();
        assertTrue(carvers.contains("minecraft:cave"), carvers);
        assertFalse(carvers.contains("underwater"), carvers);
    }

    @Test
    void carverGetsTheFieldsOf118() {
        Map<String, byte[]> out = Worldgen1165.applyAll(jar(), new DataConverter1201.Stats());
        JsonObject c = json(out.get("data/m/worldgen/configured_carver/cave.json")).getAsJsonObject("config");
        assertEquals(0.14, c.get("probability").getAsDouble(), 1e-6);
        assertTrue(c.has("y") && c.has("lava_level") && c.has("replaceable") && c.has("floor_level"), c.toString());
    }

    @Test
    void modernJarsAreLeftAlone() {
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("data/m/worldgen/configured_feature/ore.json", "{\"type\":\"minecraft:ore\",\"config\":{}}".getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/placed_feature/ore.json", "{\"feature\":\"m:ore\",\"placement\":[]}".getBytes(StandardCharsets.UTF_8));
        assertTrue(Worldgen1165.applyAll(m, new DataConverter1201.Stats()) == m);
        assertNull(Worldgen1165.vanillaConfigured("minecraft:no_such_feature"));
    }
}
