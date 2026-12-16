package org.kylepitcock.legacyconnector.v1_12_2.advancement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The 1.12 to modern advancement json conversion, with a resolver that stands in for the layer's registries. */
class AdvancementConverter1122Test {
    private static final AdvancementConverter1122.Resolver R = new AdvancementConverter1122.Resolver() {
        public List<String> items(String id, Integer data) {
            if (id.equals("mod:missing")) return List.of();
            if (id.equals("mod:shard")) return data == null ? List.of("mod:shard_3") : List.of(); // subtypes start at 3
            String base = id.toLowerCase();
            if (data != null) return List.of(data == 0 ? base : base + "_" + data);
            return base.equals("mod:gem") ? List.of("mod:gem", "mod:gem_1", "mod:gem_2") : List.of(base);
        }

        public String block(String id) {
            return id.equals("mod:nothing") ? null : id.toLowerCase();
        }

        public String entity(String id) {
            return id.equals("mod:ghost") ? null : id.toLowerCase();
        }

        public String effect(String id) {
            return id.toLowerCase();
        }

        public String recipe(String id) {
            return id.startsWith("minecraft:") ? id : id.replace('/', '_') + "_code";
        }

        public String biome(String id) {
            return id.toLowerCase();
        }

        public List<String> structures(String name) {
            return name.equals("Village") ? List.of("minecraft:village_plains", "minecraft:village_desert") : List.of();
        }

        public String dimension(String name) {
            return name.equals("deep") ? "legacyconnector:dim_7" : null;
        }

        public String resource(String id) {
            return id.toLowerCase();
        }
    };

    private static AdvancementConverter1122.Result convert(String json) {
        return AdvancementConverter1122.convert(JsonParser.parseString(json).getAsJsonObject(), R);
    }

    private static JsonObject criterion(AdvancementConverter1122.Result r, String name) {
        return r.json.getAsJsonObject("criteria").getAsJsonObject(name);
    }

    @Test
    void displayIconAndFlags() {
        var r = convert("""
                {"parent":"Mod:Root","display":{"icon":{"item":"mod:Gem","data":2},"title":{"translate":"adv.t"},"description":"d","frame":"CHALLENGE",
                 "background":"mod:textures/gui/bg.png","hidden":true,"announce_to_chat":false},
                 "criteria":{"c":{"trigger":"minecraft:impossible"}},"requirements":[["c"]],
                 "rewards":{"experience":10,"recipes":["mod:thing","minecraft:stick"],"loot":["mod:loot/x"],"function":"mod:f"}}""");
        JsonObject d = r.json.getAsJsonObject("display");
        assertEquals("mod:gem_2", d.getAsJsonObject("icon").get("id").getAsString());
        assertEquals("challenge", d.get("frame").getAsString());
        assertEquals("mod:textures/gui/bg.png", d.get("background").getAsString());
        assertTrue(d.get("hidden").getAsBoolean());
        assertFalse(d.get("announce_to_chat").getAsBoolean());
        assertEquals("adv.t", d.getAsJsonObject("title").get("translate").getAsString());
        assertEquals("mod:root", r.json.get("parent").getAsString());
        assertEquals("mod:root", r.parent);
        var rewards = r.json.getAsJsonObject("rewards");
        assertEquals(10, rewards.get("experience").getAsInt());
        assertEquals("mod:thing_code", rewards.getAsJsonArray("recipes").get(0).getAsString());
        assertEquals("minecraft:stick", rewards.getAsJsonArray("recipes").get(1).getAsString());
        assertEquals("mod:loot/x", rewards.getAsJsonArray("loot").get(0).getAsString());
        assertFalse(rewards.has("function"));
        assertTrue(r.notes.stream().anyMatch(n -> n.contains("function")));
    }

    @Test
    void unknownIconBecomesBarrier() {
        var r = convert("{\"display\":{\"icon\":{\"item\":\"mod:missing\"},\"title\":\"t\",\"description\":\"d\"},\"criteria\":{}}");
        assertEquals("minecraft:barrier", r.json.getAsJsonObject("display").getAsJsonObject("icon").get("id").getAsString());
    }

    @Test
    void inventoryChangedRunsThroughTheLegacyParser() {
        // inventory_changed is wrapped for the 1.12 deserializer (Forge/custom predicates and NBT must not be widened).
        var r = convert("""
                {"criteria":{"a":{"trigger":"minecraft:inventory_changed","conditions":{"items":[{"item":"mod:gem","data":1},{"item":"mod:gem"}]}},
                 "b":{"trigger":"inventory_changed","conditions":{"items":[{"item":"mod:missing"}]}}}}""");
        var a = criterion(r, "a");
        assertEquals("legacyconnector:legacy", a.get("trigger").getAsString());
        var wrapped = a.getAsJsonObject("conditions");
        assertEquals("minecraft:inventory_changed", wrapped.get("trigger").getAsString());
        assertEquals(2, wrapped.getAsJsonObject("conditions").getAsJsonArray("items").size());
        assertEquals("legacyconnector:legacy", criterion(r, "b").get("trigger").getAsString());
    }

    @Test
    void entityTriggersUseContextAwarePredicates() {
        var r = convert("""
                {"criteria":{"k":{"trigger":"minecraft:player_killed_entity","conditions":{"entity":{"type":"Mod:Beast"}}},
                 "g":{"trigger":"minecraft:player_killed_entity","conditions":{"entity":{"type":"mod:ghost"}}},
                 "h":{"trigger":"minecraft:entity_hurt_player","conditions":{"damage":{"dealt":{"min":3},"source_entity":{"type":"mod:beast"}}}}}}""");
        var check = criterion(r, "k").getAsJsonObject("conditions").getAsJsonArray("entity").get(0).getAsJsonObject();
        assertEquals("minecraft:entity_properties", check.get("condition").getAsString());
        assertEquals("mod:beast", check.getAsJsonObject("predicate").get("type").getAsString());
        assertEquals("minecraft:impossible", criterion(r, "g").get("trigger").getAsString());
        var dmg = criterion(r, "h").getAsJsonObject("conditions").getAsJsonObject("damage");
        assertEquals(3, dmg.getAsJsonObject("dealt_damage").get("min").getAsInt());
        assertEquals("mod:beast", dmg.getAsJsonObject("source_entity").get("type").getAsString());
    }

    @Test
    void killWithOneWeaponNeedsThatWeapon() {
        // a dropped killing_blow or held-item NBT let a kill with any weapon earn the advancement
        var r = convert("""
                {"criteria":{"w":{"trigger":"minecraft:player_killed_entity","conditions":{"killing_blow":{"is_projectile":false,
                   "source_entity":{"nbt":"{SelectedItem:{id:\\"mod:gem\\",Damage:2}}"}}}},
                 "o":{"trigger":"minecraft:player_killed_entity","conditions":{"killing_blow":{"source_entity":{"nbt":"{Health:5f}"}}}},
                 "q":{"trigger":"minecraft:player_killed_entity","conditions":{"killing_blow":{"is_ranged":true}}},
                 "a":{"trigger":"minecraft:player_hurt_entity","conditions":{"damage":{"type":{"direct_entity":{"type":"mod:arrow",
                   "nbt":"{arrowType:\\"fire\\"}"}}}}}}}""");
        var blow = criterion(r, "w").getAsJsonObject("conditions").getAsJsonObject("killing_blow");
        var tag = blow.getAsJsonArray("tags").get(0).getAsJsonObject();
        assertEquals("minecraft:is_projectile", tag.get("id").getAsString());
        assertFalse(tag.get("expected").getAsBoolean());
        var mainhand = blow.getAsJsonObject("source_entity").getAsJsonObject("equipment").getAsJsonObject("mainhand");
        assertEquals("mod:gem_2", mainhand.getAsJsonArray("items").get(0).getAsString());
        // NBT and flags with no modern counterpart: the criterion can not be met (never met by everything)
        assertEquals("minecraft:impossible", criterion(r, "o").get("trigger").getAsString());
        assertEquals("minecraft:impossible", criterion(r, "q").get("trigger").getAsString());
        // a mod entity's own keys are in its modern data: kept as the modern nbt predicate
        var arrow = criterion(r, "a").getAsJsonObject("conditions").getAsJsonObject("damage").getAsJsonObject("type").getAsJsonObject("direct_entity");
        assertEquals("{arrowType:\"fire\"}", arrow.get("nbt").getAsString());
    }

    @Test
    void placementAndBlockTriggersKeepEveryField() {
        // an unread field was met by every placement / block / sleep
        var r = convert("""
                {"criteria":{"p":{"trigger":"minecraft:placed_block","conditions":{"block":"mod:vine","item":{"item":"mod:gem","data":1}}},
                 "s":{"trigger":"minecraft:placed_block","conditions":{"block":"mod:vine","state":{"age":"3"}}},
                 "v":{"trigger":"minecraft:enter_block","conditions":{"block":"minecraft:water","state":{"level":"0"}}},
                 "b":{"trigger":"minecraft:slept_in_bed","conditions":{"location":{"biome":"mod:dark"}}},
                 "e":{"trigger":"minecraft:used_ender_eye","conditions":{"distance":{"min":10}}}}}""");
        var location = criterion(r, "p").getAsJsonObject("conditions").getAsJsonArray("location");
        assertEquals(2, location.size());
        var tool = location.get(1).getAsJsonObject();
        assertEquals("minecraft:match_tool", tool.get("condition").getAsString());
        assertEquals("mod:gem_1", tool.getAsJsonObject("predicate").getAsJsonArray("items").get(0).getAsString());
        assertEquals("minecraft:impossible", criterion(r, "s").get("trigger").getAsString());
        assertEquals("0", criterion(r, "v").getAsJsonObject("conditions").getAsJsonObject("state").get("level").getAsString());
        assertEquals("minecraft:slept_in_bed", criterion(r, "b").get("trigger").getAsString());
        assertEquals(10, criterion(r, "e").getAsJsonObject("conditions").getAsJsonObject("distance").get("min").getAsInt());
    }

    @Test
    void locationTrigger() {
        var r = convert("""
                {"criteria":{"b":{"trigger":"location","conditions":{"biome":"Mod:Dark"}},
                 "f":{"trigger":"minecraft:location","conditions":{"feature":"Village"}},
                 "x":{"trigger":"minecraft:location","conditions":{"feature":"Nope"}},
                 "d":{"trigger":"minecraft:changed_dimension","conditions":{"to":"deep"}}}}""");
        var loc = criterion(r, "b").getAsJsonObject("conditions").getAsJsonArray("player").get(0).getAsJsonObject()
                .getAsJsonObject("predicate").getAsJsonObject("location");
        assertEquals("mod:dark", loc.get("biomes").getAsString());
        var structures = criterion(r, "f").getAsJsonObject("conditions").getAsJsonArray("player").get(0).getAsJsonObject()
                .getAsJsonObject("predicate").getAsJsonObject("location").getAsJsonArray("structures");
        assertEquals(2, structures.size());
        assertEquals("minecraft:impossible", criterion(r, "x").get("trigger").getAsString());
        assertEquals("legacyconnector:dim_7", criterion(r, "d").getAsJsonObject("conditions").get("to").getAsString());
    }

    @Test
    void simpleTriggers() {
        var r = convert("""
                {"criteria":{"t":{"trigger":"minecraft:tick"},
                 "r":{"trigger":"minecraft:recipe_unlocked","conditions":{"recipe":"mod:a/b"}},
                 "c":{"trigger":"minecraft:consume_item","conditions":{"item":{"item":"mod:food","count":{"min":2},"durability":{"max":5}}}},
                 "p":{"trigger":"minecraft:placed_block","conditions":{"block":"mod:plant"}},
                 "e":{"trigger":"minecraft:enter_block","conditions":{"block":"mod:nothing"}},
                 "u":{"trigger":"minecraft:something_new"}}}""");
        assertEquals("minecraft:tick", criterion(r, "t").get("trigger").getAsString());
        assertEquals("mod:a_b_code", criterion(r, "r").getAsJsonObject("conditions").get("recipe").getAsString());
        var item = criterion(r, "c").getAsJsonObject("conditions").getAsJsonObject("item");
        assertEquals("mod:food", item.getAsJsonArray("items").get(0).getAsString());
        assertEquals(2, item.getAsJsonObject("count").get("min").getAsInt());
        assertEquals(5, item.getAsJsonObject("predicates").getAsJsonObject("minecraft:damage").getAsJsonObject("durability").get("max").getAsInt());
        assertEquals("mod:plant", criterion(r, "p").getAsJsonObject("conditions").getAsJsonArray("location").get(0).getAsJsonObject().get("block").getAsString());
        assertEquals("minecraft:impossible", criterion(r, "e").get("trigger").getAsString());
        assertEquals("minecraft:impossible", criterion(r, "u").get("trigger").getAsString());
        assertTrue(r.notes.stream().anyMatch(n -> n.contains("something_new")));
    }

    @Test
    void triggersOfModsAreWrapped() {
        var r = convert("{\"criteria\":{\"m\":{\"trigger\":\"mod:cast_spell\",\"conditions\":{\"spell\":\"fire\"}},\"n\":{\"trigger\":\"mod:plain\"}}}");
        var m = criterion(r, "m");
        assertEquals("legacyconnector:legacy", m.get("trigger").getAsString());
        assertEquals("mod:cast_spell", m.getAsJsonObject("conditions").get("trigger").getAsString());
        assertEquals("fire", m.getAsJsonObject("conditions").getAsJsonObject("conditions").get("spell").getAsString());
        assertEquals(0, criterion(r, "n").getAsJsonObject("conditions").getAsJsonObject("conditions").size());
    }

    @Test
    void anIconWithoutSubtypeZeroShowsItsFirstSubtype() {
        var r = convert("{\"display\":{\"icon\":{\"item\":\"mod:shard\"},\"title\":\"t\",\"description\":\"d\"},\"criteria\":{}}");
        assertEquals("mod:shard_3", r.json.getAsJsonObject("display").getAsJsonObject("icon").get("id").getAsString());
    }

    @Test
    void vanillaBackgroundsUseTheModernTextureNames() {
        var r = convert("{\"display\":{\"icon\":{\"item\":\"mod:gem\"},\"title\":\"t\",\"description\":\"d\","
                + "\"background\":\"minecraft:textures/blocks/planks_oak.png\"},\"criteria\":{}}");
        assertEquals("minecraft:textures/block/oak_planks.png", r.json.getAsJsonObject("display").get("background").getAsString());
        var own = convert("{\"display\":{\"icon\":{\"item\":\"mod:gem\"},\"title\":\"t\",\"description\":\"d\","
                + "\"background\":\"mod:textures/blocks/cheese.png\"},\"criteria\":{}}");
        assertEquals("mod:textures/blocks/cheese.png", own.json.getAsJsonObject("display").get("background").getAsString());
    }
}
