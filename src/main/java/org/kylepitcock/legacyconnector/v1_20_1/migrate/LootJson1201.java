package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Loot JSON in the shape a 1.20.1 reader expects. 1.21.1 writes loot tables, entries, functions and conditions through codecs, and a few of them
 * changed their JSON; a mod that walks the JSON of a live loot table itself (it serialised it with 1.20.1's {@code Deserializers} Gson, which
 * {@link LegacyLootDeserializers} stands in for) met the 1.21.1 shape and lost the table ("Missing name"). This rewrites the 1.21.1 JSON the codecs
 * write into the 1.20.1 form wherever that form can say the same thing, and leaves the rest as 1.21.1 wrote it:
 * <ul>
 *   <li>{@code minecraft:loot_table} entries: {@code value} (a table id) is {@code name} again;</li>
 *   <li>{@code minecraft:set_components} becomes {@code minecraft:set_nbt} with the 1.20.1 item tag of the components, when they add only (a
 *       removal has no tag form);</li>
 *   <li>{@code minecraft:enchanted_count_increase} on looting is {@code minecraft:looting_enchant} again;</li>
 *   <li>{@code minecraft:random_chance_with_enchanted_bonus} on looting with a linear or constant bonus is {@code minecraft:random_chance_with_looting};</li>
 *   <li>item predicates ({@code match_tool}): {@code items} is a list (a {@code #tag} is {@code tag}), {@code predicates."minecraft:enchantments"} and
 *       {@code "minecraft:stored_enchantments"} are {@code enchantments} / {@code stored_enchantments} with one {@code enchantment} per entry.</li>
 * </ul>
 * The input is not changed.
 */
public final class LootJson1201 {
    static final String LOOTING = "minecraft:looting";

    private LootJson1201() {
    }

    /**
     * The 1.20.1 form of {@code json}.
     *
     * @param componentsTag the 1.20.1 item tag (SNBT) of a {@code components} object of {@code set_components}, or null when it has none
     */
    public static JsonElement toLegacy(JsonElement json, Function<JsonObject, String> componentsTag) {
        if (json == null) return null;
        JsonElement copy = json.deepCopy();
        return walk(copy, componentsTag);
    }

    /**
     * The 1.21.1 form of what {@link #toLegacy} writes (and of the same 1.20.1 JSON a mod wrote itself): a mod that serialised a table through the
     * legacy Gson reads it back through it.
     *
     * @param tagComponents the 1.21.1 components object of a 1.20.1 item tag (SNBT) of {@code set_nbt}, or null when it has none
     */
    public static JsonElement toModern(JsonElement json, Function<String, JsonObject> tagComponents) {
        if (json == null) return null;
        return walkModern(json.deepCopy(), tagComponents);
    }

    private static JsonElement walkModern(JsonElement e, Function<String, JsonObject> tagComponents) {
        if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            for (int i = 0; i < a.size(); i++) a.set(i, walkModern(a.get(i), tagComponents));
            return a;
        }
        if (!e.isJsonObject()) return e;
        JsonObject o = e.getAsJsonObject();
        for (String key : new ArrayList<>(o.keySet())) o.add(key, walkModern(o.get(key), tagComponents));
        if (is(o, "type", "minecraft:loot_table") && !o.has("value") && string(o, "name") != null) o.add("value", o.remove("name"));
        if (is(o, "function", "minecraft:set_nbt") && string(o, "tag") != null && tagComponents != null) {
            JsonObject components = tagComponents.apply(string(o, "tag"));
            if (components != null) {
                JsonObject out = new JsonObject();
                out.addProperty("function", "minecraft:set_components");
                out.add("components", components);
                if (o.has("conditions")) out.add("conditions", o.get("conditions"));
                o = out;
            }
        } else if (is(o, "function", "minecraft:looting_enchant")) {
            JsonObject out = new JsonObject();
            out.addProperty("function", "minecraft:enchanted_count_increase");
            out.addProperty("enchantment", LOOTING);
            if (o.has("count")) out.add("count", o.get("count"));
            if (o.has("limit")) out.add("limit", o.get("limit"));
            if (o.has("conditions")) out.add("conditions", o.get("conditions"));
            o = out;
        } else if (is(o, "condition", "minecraft:random_chance_with_looting")
                && o.get("chance") instanceof JsonPrimitive chance && chance.isNumber()
                && o.get("looting_multiplier") instanceof JsonPrimitive multiplier && multiplier.isNumber()) {
            JsonObject out = new JsonObject();
            out.addProperty("condition", "minecraft:random_chance_with_enchanted_bonus");
            out.addProperty("enchantment", LOOTING);
            out.add("unenchanted_chance", chance);
            JsonObject linear = new JsonObject();
            linear.addProperty("type", "minecraft:linear");
            linear.addProperty("base", chance.getAsDouble() + multiplier.getAsDouble());
            linear.add("per_level_above_first", multiplier);
            out.add("enchanted_chance", linear);
            o = out;
        }
        modernItemPredicate(o);
        return o;
    }

    private static void modernItemPredicate(JsonObject o) {
        // an item predicate's tag (not set_nbt's SNBT, nor an entry, function or condition object)
        String tag = string(o, "tag");
        boolean predicate = tag != null && !tag.startsWith("{") && !o.has("function") && !o.has("condition") && !o.has("type");
        if (o.get("enchantments") instanceof JsonArray || o.get("stored_enchantments") instanceof JsonArray) {
            JsonObject predicates = o.get("predicates") instanceof JsonObject p ? p : new JsonObject();
            for (String[] k : new String[][] {{"enchantments", "minecraft:enchantments"}, {"stored_enchantments", "minecraft:stored_enchantments"}}) {
                if (!(o.get(k[0]) instanceof JsonArray list) || predicates.has(k[1])) continue;
                JsonArray out = new JsonArray();
                for (JsonElement e : list) {
                    if (!(e instanceof JsonObject p)) continue;
                    JsonObject modern = new JsonObject();
                    if (string(p, "enchantment") != null) modern.addProperty("enchantments", string(p, "enchantment"));
                    if (p.has("levels")) modern.add("levels", p.get("levels"));
                    out.add(modern);
                }
                predicates.add(k[1], out);
                o.remove(k[0]);
            }
            o.add("predicates", predicates);
        }
        if (predicate && !o.has("items")) o.addProperty("items", "#" + o.remove("tag").getAsString());
    }

    private static JsonElement walk(JsonElement e, Function<JsonObject, String> componentsTag) {
        if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            for (int i = 0; i < a.size(); i++) a.set(i, walk(a.get(i), componentsTag));
            return a;
        }
        if (!e.isJsonObject()) return e;
        JsonObject o = e.getAsJsonObject();
        boolean setComponents = is(o, "function", "minecraft:set_components");
        for (String key : new ArrayList<>(o.keySet())) {
            // the components are item data, not loot JSON: they go to the tag as 1.21.1 wrote them
            if (setComponents && key.equals("components")) continue;
            o.add(key, walk(o.get(key), componentsTag));
        }
        lootTableEntry(o);
        o = function(o, componentsTag);
        o = condition(o);
        itemPredicate(o);
        return o;
    }

    private static String string(JsonObject o, String key) {
        JsonElement v = o.get(key);
        return v != null && v.isJsonPrimitive() && v.getAsJsonPrimitive().isString() ? v.getAsString() : null;
    }

    private static boolean is(JsonObject o, String key, String id) {
        String v = string(o, key);
        return v != null && (v.equals(id) || ("minecraft:" + v).equals(id));
    }

    private static void lootTableEntry(JsonObject o) {
        if (!is(o, "type", "minecraft:loot_table") || o.has("name")) return;
        // an inline table (1.21.1 only) has no 1.20.1 form and stays
        if (string(o, "value") == null) return;
        o.add("name", o.remove("value"));
    }

    private static JsonObject function(JsonObject o, Function<JsonObject, String> componentsTag) {
        if (is(o, "function", "minecraft:set_components") && o.get("components") instanceof JsonObject components && componentsTag != null) {
            for (String key : components.keySet()) if (key.startsWith("!")) return o;
            String tag = componentsTag.apply(components);
            if (tag == null) return o;
            JsonObject out = new JsonObject();
            out.addProperty("function", "minecraft:set_nbt");
            out.addProperty("tag", tag);
            if (o.has("conditions")) out.add("conditions", o.get("conditions"));
            return out;
        }
        if (is(o, "function", "minecraft:enchanted_count_increase") && is(o, "enchantment", LOOTING)) {
            JsonObject out = new JsonObject();
            out.addProperty("function", "minecraft:looting_enchant");
            if (o.has("count")) out.add("count", o.get("count"));
            if (o.has("limit")) out.add("limit", o.get("limit"));
            if (o.has("conditions")) out.add("conditions", o.get("conditions"));
            return out;
        }
        return o;
    }

    private static JsonObject condition(JsonObject o) {
        if (!is(o, "condition", "minecraft:random_chance_with_enchanted_bonus") || !is(o, "enchantment", LOOTING)) return o;
        if (!(o.get("unenchanted_chance") instanceof JsonPrimitive base) || !base.isNumber()) return o;
        JsonPrimitive multiplier = null;
        JsonElement enchanted = o.get("enchanted_chance");
        if (enchanted instanceof JsonPrimitive p && p.isNumber()) {
            multiplier = new JsonPrimitive(p.getAsDouble() - base.getAsDouble());
        } else if (enchanted instanceof JsonObject level && is(level, "type", "minecraft:linear")
                && level.get("per_level_above_first") instanceof JsonPrimitive per && per.isNumber()) {
            // 1.20.1: chance + level * multiplier; 1.21.1 vanilla data wrote that as base = chance + multiplier, per level above the first = multiplier
            multiplier = per;
        }
        if (multiplier == null) return o;
        JsonObject out = new JsonObject();
        out.addProperty("condition", "minecraft:random_chance_with_looting");
        out.add("chance", base);
        out.add("looting_multiplier", multiplier);
        return out;
    }

    /** An item predicate: 1.21.1 {@code items} (an id, a list or a {@code #tag}) and component predicates in the 1.20.1 form. */
    private static void itemPredicate(JsonObject o) {
        JsonElement items = o.get("items");
        if (items instanceof JsonPrimitive p && p.isString()) {
            String s = p.getAsString();
            if (s.startsWith("#")) {
                o.remove("items");
                if (!o.has("tag")) o.addProperty("tag", s.substring(1));
            } else {
                JsonArray list = new JsonArray();
                list.add(s);
                o.add("items", list);
            }
        }
        if (!(o.get("predicates") instanceof JsonObject predicates)) return;
        if (!o.has("items") && !o.has("tag") && !o.has("count") && !o.has("durability") && predicates.keySet().stream().noneMatch(k -> k.endsWith("enchantments"))) return;
        moveEnchantments(o, predicates, "minecraft:enchantments", "enchantments");
        moveEnchantments(o, predicates, "minecraft:stored_enchantments", "stored_enchantments");
        if (predicates.size() == 0) o.remove("predicates");
    }

    private static void moveEnchantments(JsonObject o, JsonObject predicates, String component, String legacyKey) {
        if (!(predicates.get(component) instanceof JsonArray list) || o.has(legacyKey)) return;
        JsonArray out = new JsonArray();
        for (JsonElement e : list) {
            if (!(e instanceof JsonObject p)) return;
            List<String> ids = new ArrayList<>();
            JsonElement en = p.get("enchantments");
            if (en == null) ids.add(null);
            else if (en instanceof JsonPrimitive s && s.isString() && !s.getAsString().startsWith("#")) ids.add(s.getAsString());
            else if (en instanceof JsonArray a) {
                for (JsonElement id : a) {
                    if (!(id instanceof JsonPrimitive s) || !s.isString()) return;
                    ids.add(s.getAsString());
                }
            } else return; // a tag of enchantments has no 1.20.1 form
            for (String id : ids) {
                JsonObject legacy = new JsonObject();
                if (id != null) legacy.addProperty("enchantment", id);
                if (p.has("levels")) legacy.add("levels", p.get("levels"));
                out.add(legacy);
            }
        }
        o.add(legacyKey, out);
        predicates.remove(component);
    }
}
