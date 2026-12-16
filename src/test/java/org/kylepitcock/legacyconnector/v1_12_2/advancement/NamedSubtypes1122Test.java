package org.kylepitcock.legacyconnector.v1_12_2.advancement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.google.gson.JsonParser;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The item subtypes a 1.12.2 mod's advancement and recipe files name ({"item": ..., "data": n}). */
class NamedSubtypes1122Test {
    @Test
    void iconsIngredientsAndResultsAreCollected() {
        Map<String, Set<Integer>> named = new HashMap<>();
        Advancements1122.collectNamed(JsonParser.parseString("{\"display\":{\"icon\":{\"item\":\"Mod:Machine\",\"data\":10}},"
                + "\"criteria\":{\"a\":{\"conditions\":{\"items\":[{\"item\":\"mod:machine\",\"data\":3}]}}}}"), named);
        Advancements1122.collectNamed(JsonParser.parseString("{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[{\"item\":\"stick\",\"data\":0}],"
                + "\"result\":{\"item\":\"mod:plate\",\"data\":2,\"count\":4}}"), named);
        assertEquals(Set.of(3, 10), named.get("mod:machine"));
        assertEquals(Set.of(2), named.get("mod:plate"));
        assertEquals(Set.of(0), named.get("minecraft:stick"));
    }

    @Test
    void anItemWithoutDataNamesNoSubtype() {
        Map<String, Set<Integer>> named = new HashMap<>();
        Advancements1122.collectNamed(JsonParser.parseString("{\"icon\":{\"item\":\"mod:machine\"},\"x\":{\"item\":\"mod:gear\",\"data\":\"#META\"}}"), named);
        assertFalse(named.containsKey("mod:machine"));
        assertFalse(named.containsKey("mod:gear"));
    }
}
