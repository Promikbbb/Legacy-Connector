package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

/** The 1.21.1 loot JSON the codecs write, in the 1.20.1 shape a mod's own loot table reader walks (and back). */
class LootJson1201Test {
    private static JsonElement json(String s) {
        return JsonParser.parseString(s.replace('\'', '"'));
    }

    private static JsonElement legacy(String s) {
        return LootJson1201.toLegacy(json(s), components -> components.has("minecraft:custom_data") ? "{Potion:\"minecraft:water\"}" : null);
    }

    @Test
    void aLootTableEntryNamesItsTableAgain() {
        assertEquals(json("{'type':'minecraft:loot_table','name':'minecraft:entities/sheep/white','weight':1}"),
                legacy("{'type':'minecraft:loot_table','value':'minecraft:entities/sheep/white','weight':1}"));
        // an inline table has no 1.20.1 form
        JsonElement inline = json("{'type':'minecraft:loot_table','value':{'pools':[]}}");
        assertEquals(inline, LootJson1201.toLegacy(inline, null));
    }

    @Test
    void setComponentsBecomesSetNbtWhereATagSaysTheSame() {
        assertEquals(json("{'function':'minecraft:set_nbt','tag':'{Potion:\\'minecraft:water\\'}'}".replace("\\'", "\\\"")),
                legacy("{'function':'minecraft:set_components','components':{'minecraft:custom_data':{}}}"));
        JsonElement removal = json("{'function':'minecraft:set_components','components':{'!minecraft:custom_data':{}}}");
        assertEquals(removal, legacy(removal.toString()), "a removal has no tag form");
    }

    @Test
    void lootingFunctionsAndConditionsAreTheLootingOnesAgain() {
        assertEquals(json("{'function':'minecraft:looting_enchant','count':{'type':'minecraft:uniform','min':0.0,'max':1.0}}"),
                legacy("{'function':'minecraft:enchanted_count_increase','enchantment':'minecraft:looting','count':{'type':'minecraft:uniform','min':0.0,'max':1.0}}"));
        assertEquals(json("{'condition':'minecraft:random_chance_with_looting','chance':0.025,'looting_multiplier':0.01}"),
                legacy("{'condition':'minecraft:random_chance_with_enchanted_bonus','enchantment':'minecraft:looting','unenchanted_chance':0.025,"
                        + "'enchanted_chance':{'type':'minecraft:linear','base':0.035,'per_level_above_first':0.01}}"));
        JsonElement other = json("{'function':'minecraft:enchanted_count_increase','enchantment':'mod:other','count':1}");
        assertEquals(other, legacy(other.toString()), "another enchantment has no 1.20.1 form");
    }

    @Test
    void anItemPredicateListsItsItemsAndEnchantments() {
        JsonObject out = legacy("{'condition':'minecraft:match_tool','predicate':{'items':'minecraft:shears','predicates':{'minecraft:enchantments':"
                + "[{'enchantments':'minecraft:silk_touch','levels':{'min':1}}]}}}").getAsJsonObject();
        JsonObject predicate = out.getAsJsonObject("predicate");
        assertEquals(json("['minecraft:shears']"), predicate.get("items"));
        assertEquals(json("[{'enchantment':'minecraft:silk_touch','levels':{'min':1}}]"), predicate.get("enchantments"));
        assertFalse(predicate.has("predicates"));
        assertEquals(json("{'tag':'minecraft:axes'}"), legacy("{'items':'#minecraft:axes'}"));
    }

    @Test
    void theLegacyShapeReadsBackAsTheModernOne() {
        String[] modern = {
                "{'type':'minecraft:loot_table','value':'minecraft:entities/sheep/white'}",
                "{'function':'minecraft:enchanted_count_increase','enchantment':'minecraft:looting','count':1.0}",
                "{'condition':'minecraft:random_chance_with_enchanted_bonus','enchantment':'minecraft:looting','unenchanted_chance':0.5,"
                        + "'enchanted_chance':{'type':'minecraft:linear','base':0.75,'per_level_above_first':0.25}}",
                "{'condition':'minecraft:match_tool','predicate':{'items':['minecraft:shears'],'predicates':{'minecraft:enchantments':"
                        + "[{'enchantments':'minecraft:silk_touch','levels':{'min':1}}]}}}",
        };
        for (String m : modern) {
            JsonElement back = LootJson1201.toModern(LootJson1201.toLegacy(json(m), null), null);
            assertEquals(json(m), back, m);
        }
    }

    @Test
    void theInputIsNotChanged() {
        JsonElement in = json("{'pools':[{'entries':[{'type':'minecraft:loot_table','value':'a:b'}]}]}");
        String before = in.toString();
        LootJson1201.toLegacy(in, null);
        assertEquals(before, in.toString());
    }
}
