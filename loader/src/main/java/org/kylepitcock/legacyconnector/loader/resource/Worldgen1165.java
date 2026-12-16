package org.kylepitcock.legacyconnector.loader.resource;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 1.16 worldgen data of a jar (forward stage A1) in 1.21.1's form. 1.16 kept a feature's placement inside its configured feature, as a chain of
 * {@code decorated} features and decorators; 1.18 split it into a configured feature (what) and a placed feature (where), and biomes list placed
 * features. Each 1.16 configured feature {@code ns:x} becomes:
 * <ul>
 *   <li>the configured feature {@code ns:x}: the innermost feature, its configuration in 1.21's form for the vanilla feature types whose
 *       configuration changed (ore, random patches and flowers, the random selectors, trees, disks, lakes, ...; {@code UniformInt}s become int
 *       providers); a mod's feature type keeps its configuration, read by the mod's own codec;</li>
 *   <li>the placed feature {@code ns:x}: that feature with the 1.16 decorators as placement modifiers, outermost first, and the biome filter
 *       1.18 added to every biome feature.</li>
 * </ul>
 * Biome files then list placed features (1.16's ten decoration steps in 1.21's eleven), vanilla ids mapped to 1.21's placed features of the
 * same name (or the ones 1.18 split them into: {@code ore_coal} is {@code ore_coal_upper} and {@code ore_coal_lower}), and their carvers the
 * carvers 1.21 kept. Configured carvers get the fields 1.18 added, with 1.16's shape of cave and canyon.
 *
 * <p>Counted, not carried: a mod's decorator type (the feature places without it), vanilla features 1.21 has no counterpart for, the
 * {@code fossil} feature (its 1.21 configuration names structure templates 1.16 chose in code).
 */
final class Worldgen1165 {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final Set<String> CONFIGURED = new HashSet<>();
    private static final Set<String> PLACED = new HashSet<>();
    private static final Set<String> CARVERS = new HashSet<>();

    static {
        try (InputStream in = Worldgen1165.class.getClassLoader().getResourceAsStream("legacyconnector/forward/1.16.5/vanilla-worldgen-1211.tsv")) {
            if (in != null) {
                BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                for (String line; (line = r.readLine()) != null; ) {
                    if (line.isBlank() || line.startsWith("#")) continue;
                    String[] p = line.strip().split("\t");
                    if (p.length < 2) continue;
                    switch (p[0]) {
                        case "configured" -> CONFIGURED.add(p[1]);
                        case "placed" -> PLACED.add(p[1]);
                        case "carver" -> CARVERS.add(p[1]);
                        default -> { }
                    }
                }
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Corrupt table vanilla-worldgen-1211.tsv", e);
        }
    }

    /** 1.16 vanilla ids 1.18 keeps under another name (tried after the same name). */
    private static final Map<String, String> RENAMED = Map.ofEntries(
            Map.entry("crimson_fungi", "crimson_fungus"), Map.entry("crimson_fungi_planted", "crimson_fungus_planted"),
            Map.entry("warped_fungi", "warped_fungus"), Map.entry("warped_fungi_planted", "warped_fungus_planted"),
            Map.entry("ore_debris_large", "ore_ancient_debris_large"), Map.entry("ore_debris_small", "ore_ancient_debris_small"),
            Map.entry("well", "desert_well"), Map.entry("spring_lava", "spring_lava_overworld"), Map.entry("spring_open", "spring_nether_open"),
            Map.entry("spring_closed", "spring_nether_closed"));

    /** 1.16 vanilla configured carvers to 1.21's (the underwater ones were dropped by 1.18: the ordinary carvers reach water now). */
    private static final Map<String, String> CARVER_IDS = Map.of("cave", "cave", "canyon", "canyon", "ocean_cave", "cave_extra_underground",
            "nether_cave", "nether_cave");

    private Worldgen1165() {}

    /** Whether the jar's worldgen is in 1.16/1.17's form: configured features with decorators, no placed features. */
    static boolean isOld(Map<String, byte[]> entries) {
        boolean decorated = false;
        for (var e : entries.entrySet()) {
            String k = e.getKey();
            if (k.contains("/worldgen/placed_feature/")) return false;
            if (decorated || !k.contains("/worldgen/configured_feature/") || !k.endsWith(".json")) continue;
            String text = new String(e.getValue(), StandardCharsets.UTF_8);
            if (text.contains("\"decorator\"") || text.contains("minecraft:decorated")) decorated = true;
        }
        if (decorated) return true;
        for (var e : entries.entrySet()) {
            if (!e.getKey().contains("/worldgen/biome/")) continue;
            JsonObject o = parse(e.getValue());
            if (o != null && o.has("depth") && o.get("features") instanceof JsonArray) return true;
        }
        return false;
    }

    static Map<String, byte[]> applyAll(Map<String, byte[]> entries, DataConverter1201.Stats stats) {
        if (!isOld(entries)) return entries;
        Map<String, byte[]> out = new LinkedHashMap<>(entries);
        Context ctx = new Context(entries, stats);
        // configured features: each becomes configured + placed of the same id
        for (var e : entries.entrySet()) {
            String id = idOf(e.getKey(), "worldgen/configured_feature");
            if (id == null) continue;
            Placed p = ctx.placed(id);
            out.remove(e.getKey());
            if (p == null) {
                stats.add("worldgen_1165_feature_lost");
                continue;
            }
            if (p.feature() instanceof JsonObject inline) out.put(path(id, "configured_feature"), json(inline));
            JsonObject placed = new JsonObject();
            placed.add("feature", p.feature() instanceof JsonObject ? new JsonPrimitive(id) : p.feature());
            JsonArray mods = p.placement().deepCopy();
            if (p.feature() instanceof JsonObject inline && hasDeepslateTwinTarget(inline)) {
                extendOreHeightBelowZero(mods);
            }
            mods.add(type("minecraft:biome"));
            placed.add("placement", mods);
            out.put(path(id, "placed_feature"), json(placed));
            stats.add("worldgen_1165_feature_converted");
        }
        // configured carvers: the fields 1.18 added
        for (var e : entries.entrySet()) {
            String id = idOf(e.getKey(), "worldgen/configured_carver");
            if (id == null) continue;
            JsonObject o = parse(e.getValue());
            JsonObject c = o == null ? null : carver(o);
            if (c == null) continue;
            out.put(e.getKey(), json(c));
            stats.add("worldgen_1165_carver_converted");
        }
        // biomes: placed features, 1.21's steps, kept carvers
        for (var e : entries.entrySet()) {
            String id = idOf(e.getKey(), "worldgen/biome");
            if (id == null) continue;
            JsonObject o = parse(out.get(e.getKey()));
            if (o == null || !(o.get("features") instanceof JsonArray steps)) continue;
            o.add("features", ctx.biomeFeatures(steps));
            if (o.get("carvers") instanceof JsonObject carvers) o.add("carvers", ctx.biomeCarvers(carvers));
            out.put(e.getKey(), json(o));
            stats.add("worldgen_1165_biome_converted");
        }
        return out;
    }

    /** A converted feature: the configured feature (inline object, or a configured feature id) and its placement modifiers. */
    record Placed(JsonElement feature, JsonArray placement) {}

    private static final class Context {
        final Map<String, byte[]> entries;
        final DataConverter1201.Stats stats;
        final Map<String, Placed> done = new HashMap<>();
        final Set<String> busy = new HashSet<>();

        Context(Map<String, byte[]> entries, DataConverter1201.Stats stats) {
            this.entries = entries;
            this.stats = stats;
        }

        /** The jar's configured feature {@code id}, converted; null when it does not exist or cannot be. */
        Placed placed(String id) {
            if (done.containsKey(id)) return done.get(id);
            if (!busy.add(id)) return null;
            JsonObject o = parse(entries.get(path(id, "configured_feature")));
            Placed p = o == null ? null : convert(o);
            busy.remove(id);
            done.put(id, p);
            return p;
        }

        boolean jarHas(String id) {
            return entries.containsKey(path(id, "configured_feature"));
        }

        /** A 1.16 configured feature (object or id) converted: its innermost feature and the decorators around it. */
        Placed convert(JsonElement cf) {
            if (cf == null) return null;
            if (cf.isJsonPrimitive()) {
                String id = withNamespace(cf.getAsString());
                if (jarHas(id)) {
                    Placed p = placed(id);
                    if (p == null) return null;
                    // the jar's own feature: its configured feature by id when it wrote one
                    return p.feature() instanceof JsonObject ? new Placed(new JsonPrimitive(id), p.placement()) : p;
                }
                String vanilla = vanillaConfigured(id);
                if (vanilla == null) {
                    stats.add("worldgen_1165_vanilla_feature_unmapped");
                    return null;
                }
                return new Placed(new JsonPrimitive(vanilla), new JsonArray());
            }
            if (!(cf instanceof JsonObject o)) return null;
            String type = withNamespace(str(o, "type"));
            JsonObject config = o.get("config") instanceof JsonObject c ? c : new JsonObject();
            if (type.equals("minecraft:decorated") || type.equals("minecraft:decorated_flower")) {
                Placed inner = convert(config.get("feature"));
                if (inner == null) return null;
                JsonArray mods = decorator(config.get("decorator"));
                mods.addAll(inner.placement());
                return new Placed(inner.feature(), mods);
            }
            JsonObject feature = feature(type, config);
            return feature == null ? null : new Placed(feature, new JsonArray());
        }

        /** A configured feature where 1.21 wants a placed one (selector entries, patches): a placed feature id, or one written inline. */
        JsonElement placedRef(JsonElement cf) {
            if (cf != null && cf.isJsonPrimitive()) {
                String id = withNamespace(cf.getAsString());
                if (jarHas(id)) return placed(id) == null ? null : new JsonPrimitive(id);
            }
            Placed p = convert(cf);
            if (p == null) return null;
            JsonObject inline = new JsonObject();
            inline.add("feature", p.feature());
            inline.add("placement", p.placement());
            return inline;
        }

        private JsonArray buildOreTargets(JsonElement rawTarget, JsonElement rawState) {
            JsonArray targets = new JsonArray();
            String twinBlockId = deepslateTwinFor(rawTarget, rawState);
            if (twinBlockId != null) {
                JsonObject stoneRule = new JsonObject();
                stoneRule.addProperty("predicate_type", "minecraft:tag_match");
                stoneRule.addProperty("tag", "minecraft:stone_ore_replaceables");
                JsonObject stoneTarget = new JsonObject();
                stoneTarget.add("target", stoneRule);
                stoneTarget.add("state", rawState);
                targets.add(stoneTarget);

                JsonObject deepRule = new JsonObject();
                deepRule.addProperty("predicate_type", "minecraft:tag_match");
                deepRule.addProperty("tag", "minecraft:deepslate_ore_replaceables");
                JsonObject deepState = new JsonObject();
                deepState.addProperty("Name", twinBlockId);
                JsonObject deepTarget = new JsonObject();
                deepTarget.add("target", deepRule);
                deepTarget.add("state", deepState);
                targets.add(deepTarget);
                return targets;
            }
            JsonObject single = new JsonObject();
            single.add("target", rawTarget);
            single.add("state", rawState);
            targets.add(single);
            return targets;
        }

        private String deepslateTwinFor(JsonElement rawTarget, JsonElement rawState) {
            if (!isOverworldStoneTarget(rawTarget)) return null;
            if (!(rawState instanceof JsonObject stateObj)) return null;
            String blockName = str(stateObj, "Name");
            if (blockName == null || !blockName.contains(":")) return null;
            String[] parts = blockName.split(":", 2);
            String ns = parts[0];
            String path = parts[1];
            if (ns.equals("minecraft") || ns.equals("neoforge")) return null;
            if (!isStoneOrePath(path)) return null;
            if (entries.containsKey("assets/" + ns + "/blockstates/" + path + "_deepslate.json")
                    || entries.containsKey("assets/" + ns + "/blockstates/deepslate_" + path + ".json")) {
                return null;
            }
            return ns + ":" + path + "_deepslate";
        }

        /** One innermost 1.16 feature in 1.21's form, or null (lost). */
        JsonObject feature(String type, JsonObject config) {
            JsonObject c = intProviders(config.deepCopy()).getAsJsonObject();
            String t = type;
            switch (type) {
                case "minecraft:ore", "minecraft:no_surface_ore" -> {
                    if (c.has("target") || c.has("state") || !c.has("targets")) {
                        c.add("targets", buildOreTargets(c.remove("target"), c.remove("state")));
                    }
                    if (!c.has("discard_chance_on_air_exposure")) {
                        c.addProperty("discard_chance_on_air_exposure", type.equals("minecraft:no_surface_ore") ? 1.0 : 0.0);
                    }
                    t = "minecraft:ore";
                }
                case "minecraft:random_patch", "minecraft:flower", "minecraft:no_bonemeal_flower" -> c = randomPatch(c);
                case "minecraft:random_selector" -> {
                    JsonArray list = new JsonArray();
                    if (c.get("features") instanceof JsonArray fs) {
                        for (JsonElement f : fs) {
                            if (!(f instanceof JsonObject entry)) continue;
                            JsonElement ref = placedRef(entry.get("feature"));
                            if (ref == null) continue;
                            JsonObject w = new JsonObject();
                            w.add("feature", ref);
                            w.add("chance", entry.get("chance"));
                            list.add(w);
                        }
                    }
                    JsonElement def = placedRef(c.get("default"));
                    if (def == null) return null;
                    c = new JsonObject();
                    c.add("features", list);
                    c.add("default", def);
                }
                case "minecraft:simple_random_selector" -> {
                    JsonArray list = new JsonArray();
                    if (c.get("features") instanceof JsonArray fs) for (JsonElement f : fs) {
                        JsonElement ref = placedRef(f);
                        if (ref != null) list.add(ref);
                    }
                    if (list.isEmpty()) return null;
                    c = new JsonObject();
                    c.add("features", list);
                }
                case "minecraft:random_boolean_selector" -> {
                    JsonElement a = placedRef(c.get("feature_true"));
                    JsonElement b = placedRef(c.get("feature_false"));
                    if (a == null || b == null) return null;
                    c = new JsonObject();
                    c.add("feature_true", a);
                    c.add("feature_false", b);
                }
                case "minecraft:tree" -> c = tree(c);
                case "minecraft:lake" -> {
                    JsonObject l = new JsonObject();
                    l.add("fluid", simpleProvider(c.get("state")));
                    l.add("barrier", simpleProvider(block("minecraft:stone")));
                    c = l;
                }
                case "minecraft:disk", "minecraft:ice_patch" -> {
                    JsonObject d = new JsonObject();
                    JsonObject provider = new JsonObject();
                    provider.addProperty("type", "minecraft:rule_based_state_provider");
                    provider.add("fallback", simpleProvider(c.get("state")));
                    provider.add("rules", new JsonArray());
                    d.add("state_provider", provider);
                    JsonArray blocks = new JsonArray();
                    if (c.get("targets") instanceof JsonArray targets) for (JsonElement s : targets) {
                        if (s instanceof JsonObject so && so.has("Name")) blocks.add(so.get("Name"));
                    }
                    JsonObject target = new JsonObject();
                    target.addProperty("type", "minecraft:matching_blocks");
                    target.add("blocks", blocks);
                    d.add("target", target);
                    d.add("radius", c.has("radius") ? c.get("radius") : new JsonPrimitive(2));
                    d.add("half_height", c.has("half_height") ? c.get("half_height") : new JsonPrimitive(1));
                    c = d;
                    t = "minecraft:disk";
                }
                case "minecraft:huge_fungus" -> {
                    if (!c.has("replaceable_blocks")) c.add("replaceable_blocks", type("minecraft:replaceable"));
                }
                case "minecraft:nether_forest_vegetation" -> {
                    c.addProperty("spread_width", 8);
                    c.addProperty("spread_height", 4);
                }
                case "minecraft:twisting_vines" -> {
                    c.addProperty("spread_width", 8);
                    c.addProperty("spread_height", 4);
                    c.addProperty("max_height", 8);
                }
                case "minecraft:simple_block" -> {
                    JsonObject s = new JsonObject();
                    s.add("to_place", c.get("to_place") instanceof JsonObject tp && tp.has("Name") ? simpleProvider(tp) : c.get("to_place"));
                    c = s;
                }
                case "minecraft:fossil" -> {
                    stats.add("worldgen_1165_fossil_lost");
                    return null;
                }
                default -> {
                    // unchanged since 1.16, or a mod's feature type (its own codec reads the configuration); a vanilla patch configuration
                    // under another feature type is a patch all the same
                    if (type.startsWith("minecraft:") && c.has("state_provider") && c.has("block_placer")) c = randomPatch(c);
                }
            }
            c = stateProviders(c).getAsJsonObject();
            JsonObject f = new JsonObject();
            f.addProperty("type", t);
            f.add("config", c);
            return f;
        }

        /** 1.16 {@code RandomPatchConfiguration}: block placement and spread; 1.21's patch places a simple block feature, filtered. */
        JsonObject randomPatch(JsonObject c) {
            if (c.has("feature")) return c;   // already 1.17+ form
            JsonObject toPlace = new JsonObject();
            toPlace.add("to_place", c.get("state_provider"));
            JsonObject simple = new JsonObject();
            simple.addProperty("type", "minecraft:simple_block");
            simple.add("config", toPlace);
            JsonArray all = new JsonArray();
            JsonObject air = new JsonObject();
            air.addProperty("type", "minecraft:matching_blocks");
            air.add("blocks", new JsonPrimitive("minecraft:air"));
            if (c.has("can_replace") && c.get("can_replace").getAsBoolean()) air = type("minecraft:replaceable");
            all.add(air);
            JsonArray whitelist = blockIds(c.get("whitelist"));
            if (!whitelist.isEmpty()) {
                JsonObject below = new JsonObject();
                below.addProperty("type", "minecraft:matching_blocks");
                below.add("blocks", whitelist);
                JsonArray offset = new JsonArray();
                offset.add(0);
                offset.add(-1);
                offset.add(0);
                below.add("offset", offset);
                all.add(below);
            }
            JsonArray blacklist = blockIds(c.get("blacklist"));
            if (!blacklist.isEmpty()) {
                JsonObject in = new JsonObject();
                in.addProperty("type", "minecraft:matching_blocks");
                in.add("blocks", blacklist);
                JsonArray offset = new JsonArray();
                offset.add(0);
                offset.add(-1);
                offset.add(0);
                in.add("offset", offset);
                JsonObject not = new JsonObject();
                not.addProperty("type", "minecraft:not");
                not.add("predicate", in);
                all.add(not);
            }
            JsonObject predicate = new JsonObject();
            predicate.addProperty("type", "minecraft:all_of");
            predicate.add("predicates", all);
            JsonObject filter = new JsonObject();
            filter.addProperty("type", "minecraft:block_predicate_filter");
            filter.add("predicate", predicate);
            JsonArray placement = new JsonArray();
            placement.add(filter);
            JsonObject placed = new JsonObject();
            placed.add("feature", simple);
            placed.add("placement", placement);
            JsonObject p = new JsonObject();
            p.addProperty("tries", intOf(c, "tries", 128));
            p.addProperty("xz_spread", Math.max(intOf(c, "xspread", 7), intOf(c, "zspread", 7)));
            p.addProperty("y_spread", intOf(c, "yspread", 3));
            p.add("feature", placed);
            return p;
        }

        /** 1.16 {@code TreeConfiguration}: leaves are foliage, the ground block is explicit, the water depth moves to the placement (lost). */
        JsonObject tree(JsonObject c) {
            if (c.has("leaves_provider") && !c.has("foliage_provider")) c.add("foliage_provider", c.remove("leaves_provider"));
            c.remove("heightmap");
            c.remove("max_water_depth");
            if (!c.has("dirt_provider")) c.add("dirt_provider", simpleProvider(block("minecraft:dirt")));
            if (!c.has("force_dirt")) c.addProperty("force_dirt", false);
            if (!c.has("ignore_vines")) c.addProperty("ignore_vines", false);
            if (c.get("decorators") instanceof JsonArray decorators) {
                for (JsonElement d : decorators) {
                    if (d instanceof JsonObject dec && "minecraft:leave_vine".equals(withNamespace(str(dec, "type"))) && !dec.has("probability")) {
                        dec.addProperty("probability", 0.25);
                    }
                }
            }
            return c;
        }

        /** The 1.16 decorator (and the ones it chains) as 1.21 placement modifiers, outermost first. */
        JsonArray decorator(JsonElement d) {
            JsonArray mods = new JsonArray();
            if (!(d instanceof JsonObject o)) return mods;
            String type = withNamespace(str(o, "type"));
            JsonObject c = o.get("config") instanceof JsonObject cc ? (JsonObject) intProviders(cc.deepCopy()) : new JsonObject();
            switch (type) {
                case "minecraft:decorated" -> {
                    mods.addAll(decorator(c.get("outer")));
                    mods.addAll(decorator(c.get("inner")));
                }
                case "minecraft:square" -> mods.add(type("minecraft:in_square"));
                case "minecraft:count" -> mods.add(with("minecraft:count", "count", count(c.get("count"))));
                case "minecraft:count_multilayer" -> mods.add(with("minecraft:count_on_every_layer", "count", count(c.get("count"))));
                case "minecraft:count_extra" -> {
                    int count = intOf(c, "count", 0);
                    float chance = (float) doubleOf(c, "extra_chance", 0);
                    int extra = intOf(c, "extra_count", 0);
                    JsonArray distribution = new JsonArray();
                    int w = Math.round(chance * 100);
                    distribution.add(weighted(count, 100 - w));
                    if (w > 0) distribution.add(weighted(count + extra, w));
                    JsonObject list = new JsonObject();
                    list.addProperty("type", "minecraft:weighted_list");
                    list.add("distribution", distribution);
                    mods.add(with("minecraft:count", "count", list));
                }
                case "minecraft:chance" -> mods.add(with("minecraft:rarity_filter", "chance", new JsonPrimitive(Math.max(1, intOf(c, "chance", 1)))));
                case "minecraft:heightmap" -> mods.add(heightmap("MOTION_BLOCKING"));
                case "minecraft:heightmap_world_surface" -> mods.add(heightmap("WORLD_SURFACE_WG"));
                case "minecraft:top_solid_heightmap" -> mods.add(heightmap("OCEAN_FLOOR_WG"));
                case "minecraft:heightmap_spread_double" -> {
                    // y between 0 and twice the surface: the surface, then up to as high again (1.21's vanilla patches do the spread themselves)
                    mods.add(heightmap("MOTION_BLOCKING"));
                }
                // 1.16: up to 32 above; 1.21's offset reaches 16
                case "minecraft:spread_32_above" -> mods.add(offset(0, 0, 16));
                case "minecraft:range", "minecraft:range_biased", "minecraft:range_very_biased" -> {
                    int bottom = intOf(c, "bottom_offset", 0);
                    int top = intOf(c, "top_offset", 0);
                    int max = intOf(c, "maximum", 64);
                    JsonObject h = new JsonObject();
                    h.addProperty("type", type.equals("minecraft:range") ? "minecraft:uniform"
                            : type.equals("minecraft:range_biased") ? "minecraft:biased_to_bottom" : "minecraft:very_biased_to_bottom");
                    h.add("min_inclusive", absolute(bottom));
                    h.add("max_inclusive", absolute(Math.max(bottom, max - top - 1)));
                    if (!type.equals("minecraft:range")) h.addProperty("inner", Math.max(1, bottom > 0 ? 1 : 8));
                    mods.add(with("minecraft:height_range", "height", h));
                }
                case "minecraft:depth_average" -> {
                    int base = intOf(c, "baseline", 16);
                    int spread = intOf(c, "spread", 16);
                    JsonObject h = new JsonObject();
                    h.addProperty("type", "minecraft:trapezoid");
                    h.add("min_inclusive", absolute(base - spread));
                    h.add("max_inclusive", absolute(base + spread));
                    mods.add(with("minecraft:height_range", "height", h));
                }
                case "minecraft:count_noise" -> {
                    JsonObject m = type("minecraft:noise_threshold_count");
                    m.add("noise_level", c.get("noise_level"));
                    m.add("below_noise", c.get("below_noise"));
                    m.add("above_noise", c.get("above_noise"));
                    mods.add(m);
                }
                case "minecraft:count_noise_biased" -> {
                    JsonObject m = type("minecraft:noise_based_count");
                    m.add("noise_to_count_ratio", c.get("noise_to_count_ratio"));
                    m.add("noise_factor", c.get("noise_factor"));
                    m.add("noise_offset", c.has("noise_offset") ? c.get("noise_offset") : new JsonPrimitive(0.0));
                    mods.add(m);
                }
                case "minecraft:carving_mask" -> {
                    mods.add(with("minecraft:carving_mask", "step", c.has("step") ? c.get("step") : new JsonPrimitive("air")));
                    float p = (float) doubleOf(c, "probability", 1);
                    if (p > 0 && p < 1) mods.add(with("minecraft:rarity_filter", "chance", new JsonPrimitive(Math.max(1, Math.round(1 / p)))));
                }
                case "minecraft:lava_lake", "minecraft:water_lake" -> {
                    mods.add(with("minecraft:rarity_filter", "chance", new JsonPrimitive(Math.max(1, intOf(c, "chance", 4)))));
                    mods.add(type("minecraft:in_square"));
                    mods.add(fullHeight(0, 0));
                }
                case "minecraft:fire" -> {
                    mods.add(with("minecraft:count", "count", c.has("count") ? c.get("count") : new JsonPrimitive(1)));
                    mods.add(type("minecraft:in_square"));
                    mods.add(fullHeight(4, 4));
                }
                case "minecraft:glowstone" -> {
                    mods.add(with("minecraft:count", "count", c.has("count") ? c.get("count") : new JsonPrimitive(10)));
                    mods.add(type("minecraft:in_square"));
                    mods.add(fullHeight(4, 4));
                }
                case "minecraft:magma" -> {
                    mods.add(with("minecraft:count", "count", new JsonPrimitive(4)));
                    mods.add(type("minecraft:in_square"));
                    JsonObject h = new JsonObject();
                    h.addProperty("type", "minecraft:uniform");
                    h.add("min_inclusive", absolute(27));
                    h.add("max_inclusive", absolute(36));
                    mods.add(with("minecraft:height_range", "height", h));
                }
                case "minecraft:dark_oak_tree" -> {
                    mods.add(with("minecraft:count", "count", new JsonPrimitive(16)));
                    mods.add(type("minecraft:in_square"));
                    mods.add(heightmap("MOTION_BLOCKING"));
                }
                case "minecraft:iceberg" -> {
                    mods.add(type("minecraft:in_square"));
                }
                case "minecraft:end_island" -> {
                    mods.add(with("minecraft:rarity_filter", "chance", new JsonPrimitive(14)));
                    mods.add(type("minecraft:in_square"));
                    mods.add(fullHeight(55, 0));
                }
                case "minecraft:end_gateway", "minecraft:nope", "minecraft:emerald_ore", "minecraft:cave_surface" -> {
                    if (type.equals("minecraft:emerald_ore")) {
                        mods.add(with("minecraft:count", "count", new JsonPrimitive(6)));
                        mods.add(type("minecraft:in_square"));
                        JsonObject h = new JsonObject();
                        h.addProperty("type", "minecraft:uniform");
                        h.add("min_inclusive", absolute(4));
                        h.add("max_inclusive", absolute(31));
                        mods.add(with("minecraft:height_range", "height", h));
                    }
                }
                default -> stats.add("worldgen_1165_decorator_lost");
            }
            return mods;
        }

        JsonArray biomeFeatures(JsonArray steps) {
            JsonArray out = new JsonArray();
            for (int i = 0; i < 11; i++) out.add(new JsonArray());
            for (int i = 0; i < steps.size(); i++) {
                if (!(steps.get(i) instanceof JsonArray step)) continue;
                // 1.16's ten steps; 1.18 put fluid springs (index 8) before vegetation
                int to = i < 8 ? i : Math.min(10, i + 1);
                JsonArray target = out.get(to).getAsJsonArray();
                for (JsonElement f : step) {
                    if (f.isJsonPrimitive()) {
                        String id = withNamespace(f.getAsString());
                        if (jarHas(id)) {
                            if (placed(id) != null) add(target, new JsonPrimitive(id));
                            continue;
                        }
                        List<String> vanilla = vanillaPlaced(id);
                        if (vanilla.isEmpty()) stats.add("worldgen_1165_vanilla_feature_unmapped");
                        for (String v : vanilla) add(target, new JsonPrimitive(v));
                    } else {
                        Placed p = convert(f);
                        if (p == null) continue;
                        JsonObject inline = new JsonObject();
                        inline.add("feature", p.feature());
                        JsonArray mods = p.placement().deepCopy();
                        mods.add(type("minecraft:biome"));
                        inline.add("placement", mods);
                        target.add(inline);
                    }
                }
            }
            return out;
        }

        JsonObject biomeCarvers(JsonObject carvers) {
            JsonObject out = new JsonObject();
            for (var step : carvers.entrySet()) {
                JsonArray list = new JsonArray();
                if (step.getValue() instanceof JsonArray l) {
                    for (JsonElement c : l) {
                        if (c.isJsonPrimitive()) {
                            String id = withNamespace(c.getAsString());
                            if (id.startsWith("minecraft:") && !entries.containsKey(path(id, "configured_carver"))) {
                                String v = CARVER_IDS.get(id.substring(10));
                                if (v == null || !CARVERS.contains(v)) {
                                    stats.add("worldgen_1165_vanilla_carver_dropped");
                                    continue;
                                }
                                add(list, new JsonPrimitive("minecraft:" + v));
                            } else {
                                add(list, new JsonPrimitive(id));
                            }
                        } else if (c instanceof JsonObject o) {
                            JsonObject converted = carver(o);
                            list.add(converted != null ? converted : o);
                        }
                    }
                }
                out.add(step.getKey(), list);
            }
            return out;
        }
    }

    /** A 1.16 configured carver with the fields 1.18 added (1.16's caves and canyons: their heights and shapes), or null to leave it. */
    static JsonObject carver(JsonObject o) {
        String type = withNamespace(str(o, "type"));
        JsonObject c = o.get("config") instanceof JsonObject cc ? cc : new JsonObject();
        if (c.has("y") || c.has("lava_level")) return null;   // already 1.18+
        double p = doubleOf(c, "probability", 0.1);
        JsonObject n = new JsonObject();
        n.addProperty("probability", p);
        String t;
        switch (type) {
            case "minecraft:cave", "minecraft:underwater_cave" -> {
                t = "minecraft:cave";
                // 1.16: y = nextInt(nextInt(120) + 8)
                JsonObject y = new JsonObject();
                y.addProperty("type", "minecraft:biased_to_bottom");
                y.add("min_inclusive", absolute(0));
                y.add("max_inclusive", absolute(127));
                y.addProperty("inner", 8);
                n.add("y", y);
                n.addProperty("yScale", 1.0);
                n.add("lava_level", aboveBottom(10));
                n.addProperty("replaceable", "#minecraft:overworld_carver_replaceables");
                n.addProperty("horizontal_radius_multiplier", 1.0);
                n.addProperty("vertical_radius_multiplier", 1.0);
                n.addProperty("floor_level", -0.7);
            }
            case "minecraft:nether_cave" -> {
                t = "minecraft:nether_cave";
                JsonObject y = new JsonObject();
                y.addProperty("type", "minecraft:uniform");
                y.add("min_inclusive", absolute(0));
                y.add("max_inclusive", absolute(127));
                n.add("y", y);
                n.addProperty("yScale", 0.5);
                n.add("lava_level", aboveBottom(10));
                n.addProperty("replaceable", "#minecraft:nether_carver_replaceables");
                n.addProperty("horizontal_radius_multiplier", 1.0);
                n.addProperty("vertical_radius_multiplier", 1.0);
                n.addProperty("floor_level", -0.7);
            }
            case "minecraft:canyon", "minecraft:underwater_canyon" -> {
                t = "minecraft:canyon";
                // 1.16: y = nextInt(nextInt(40) + 8) + 20
                JsonObject y = new JsonObject();
                y.addProperty("type", "minecraft:biased_to_bottom");
                y.add("min_inclusive", absolute(20));
                y.add("max_inclusive", absolute(67));
                y.addProperty("inner", 8);
                n.add("y", y);
                n.addProperty("yScale", 3.0);
                n.add("lava_level", aboveBottom(10));
                n.addProperty("replaceable", "#minecraft:overworld_carver_replaceables");
                n.add("vertical_rotation", uniformFloat(-0.125, 0.125));
                JsonObject shape = new JsonObject();
                shape.add("distance_factor", uniformFloat(0.75, 1.0));
                JsonObject thickness = new JsonObject();
                thickness.addProperty("type", "minecraft:trapezoid");
                thickness.addProperty("min", 0.0);
                thickness.addProperty("max", 6.0);
                thickness.addProperty("plateau", 2.0);
                shape.add("thickness", thickness);
                shape.addProperty("width_smoothness", 3);
                shape.add("horizontal_radius_factor", uniformFloat(0.75, 1.0));
                shape.addProperty("vertical_radius_default_factor", 1.0);
                shape.addProperty("vertical_radius_center_factor", 0.0);
                n.add("shape", shape);
            }
            default -> {
                return null;   // a mod's carver type: its own codec reads the configuration
            }
        }
        JsonObject out = new JsonObject();
        out.addProperty("type", t);
        out.add("config", n);
        return out;
    }

    // ---- helpers ---------------------------------------------------------------------------------------------------------------------

    /** 1.16 vanilla configured feature id to 1.21's configured feature, or null. */
    static String vanillaConfigured(String id) {
        if (!id.startsWith("minecraft:")) return null;
        String n = id.substring(10);
        if (CONFIGURED.contains(n)) return id;
        String r = RENAMED.get(n);
        return r != null && CONFIGURED.contains(r) ? "minecraft:" + r : null;
    }

    /** 1.16 vanilla configured feature id in a biome to 1.21's placed features: the same name, or the parts 1.18 split it into. */
    static List<String> vanillaPlaced(String id) {
        List<String> out = new ArrayList<>();
        if (!id.startsWith("minecraft:")) return out;
        String n = id.substring(10);
        if (!PLACED.contains(n) && RENAMED.containsKey(n)) n = RENAMED.get(n);
        if (PLACED.contains(n)) {
            out.add("minecraft:" + n);
            return out;
        }
        for (String suffix : new String[] {"_upper", "_middle", "_lower", "_small", "_large", "_buried", "_normal", "_overworld", "_checked"}) {
            if (PLACED.contains(n + suffix)) out.add("minecraft:" + n + suffix);
        }
        return out;
    }

    /** {@code UniformInt} ({@code {"base", "spread"}}) of 1.16 anywhere in the tree as 1.21's uniform int provider. */
    static JsonElement intProviders(JsonElement e) {
        if (e instanceof JsonObject o) {
            if (o.size() == 2 && o.has("base") && o.has("spread") && o.get("base").isJsonPrimitive() && o.get("spread").isJsonPrimitive()) {
                int base = o.get("base").getAsInt();
                int spread = o.get("spread").getAsInt();
                if (spread == 0) return new JsonPrimitive(base);
                JsonObject u = new JsonObject();
                u.addProperty("type", "minecraft:uniform");
                u.addProperty("min_inclusive", base);
                u.addProperty("max_inclusive", base + spread);
                return u;
            }
            for (var entry : new ArrayList<>(o.entrySet())) o.add(entry.getKey(), intProviders(entry.getValue()));
            return o;
        }
        if (e instanceof JsonArray a) {
            for (int i = 0; i < a.size(); i++) a.set(i, intProviders(a.get(i)));
        }
        return e;
    }

    /** 1.16's flower providers 1.18 removed, as weighted lists of the same flowers. */
    static JsonElement stateProviders(JsonElement e) {
        if (e instanceof JsonObject o) {
            String type = o.has("type") && o.get("type").isJsonPrimitive() ? withNamespace(o.get("type").getAsString()) : "";
            if (type.equals("minecraft:plain_flower_provider") || type.equals("minecraft:forest_flower_provider")) {
                String[] flowers = type.equals("minecraft:plain_flower_provider")
                        ? new String[] {"dandelion", "dandelion", "poppy", "oxeye_daisy", "cornflower", "azure_bluet", "orange_tulip", "red_tulip",
                                "pink_tulip", "white_tulip"}
                        : new String[] {"dandelion", "poppy", "allium", "azure_bluet", "red_tulip", "orange_tulip", "white_tulip", "pink_tulip",
                                "oxeye_daisy", "cornflower", "lily_of_the_valley"};
                Map<String, Integer> counts = new LinkedHashMap<>();
                for (String f : flowers) counts.merge(f, 1, Integer::sum);
                JsonArray entries = new JsonArray();
                for (var f : counts.entrySet()) {
                    JsonObject w = new JsonObject();
                    w.add("data", block("minecraft:" + f.getKey()));
                    w.addProperty("weight", f.getValue());
                    entries.add(w);
                }
                JsonObject p = new JsonObject();
                p.addProperty("type", "minecraft:weighted_state_provider");
                p.add("entries", entries);
                return p;
            }
            for (var entry : new ArrayList<>(o.entrySet())) o.add(entry.getKey(), stateProviders(entry.getValue()));
            return o;
        }
        if (e instanceof JsonArray a) {
            for (int i = 0; i < a.size(); i++) a.set(i, stateProviders(a.get(i)));
        }
        return e;
    }

    /** A 1.16 count (its {@code UniformInt} could start below 0, read as none); 1.21's counts must be 0 to 256. */
    private static JsonElement count(JsonElement count) {
        if (count instanceof JsonPrimitive p && p.isNumber()) return new JsonPrimitive(Math.max(0, Math.min(256, p.getAsInt())));
        if (count instanceof JsonObject o && o.get("min_inclusive") instanceof JsonPrimitive min && min.getAsInt() < 0) {
            JsonObject clamped = new JsonObject();
            clamped.addProperty("type", "minecraft:clamped");
            clamped.add("source", o);
            clamped.addProperty("min_inclusive", 0);
            clamped.addProperty("max_inclusive", 256);
            return clamped;
        }
        return count;
    }

    private static JsonArray blockIds(JsonElement states) {
        JsonArray out = new JsonArray();
        if (states instanceof JsonArray a) for (JsonElement s : a) {
            if (s instanceof JsonObject o && o.has("Name") && !out.contains(o.get("Name"))) out.add(o.get("Name"));
        }
        return out;
    }

    private static JsonObject simpleProvider(JsonElement state) {
        JsonObject p = new JsonObject();
        p.addProperty("type", "minecraft:simple_state_provider");
        p.add("state", state instanceof JsonObject ? state : block("minecraft:stone"));
        return p;
    }

    private static JsonObject block(String id) {
        JsonObject o = new JsonObject();
        o.addProperty("Name", id);
        return o;
    }

    private static JsonObject type(String type) {
        JsonObject o = new JsonObject();
        o.addProperty("type", type);
        return o;
    }

    private static JsonObject with(String type, String key, JsonElement value) {
        JsonObject o = type(type);
        o.add(key, value == null ? new JsonPrimitive(1) : value);
        return o;
    }

    private static JsonObject heightmap(String heightmap) {
        JsonObject o = type("minecraft:heightmap");
        o.addProperty("heightmap", heightmap);
        return o;
    }

    private static JsonObject offset(int xz, int yMin, int yMax) {
        JsonObject o = type("minecraft:random_offset");
        o.addProperty("xz_spread", xz);
        JsonObject y = new JsonObject();
        y.addProperty("type", "minecraft:uniform");
        y.addProperty("min_inclusive", yMin);
        y.addProperty("max_inclusive", yMax);
        o.add("y_spread", y);
        return o;
    }

    private static JsonObject fullHeight(int bottom, int top) {
        JsonObject h = new JsonObject();
        h.addProperty("type", "minecraft:uniform");
        h.add("min_inclusive", aboveBottom(bottom));
        JsonObject below = new JsonObject();
        below.addProperty("below_top", top);
        h.add("max_inclusive", below);
        return with("minecraft:height_range", "height", h);
    }

    private static JsonObject absolute(int y) {
        JsonObject o = new JsonObject();
        o.addProperty("absolute", y);
        return o;
    }

    private static JsonObject aboveBottom(int y) {
        JsonObject o = new JsonObject();
        o.addProperty("above_bottom", y);
        return o;
    }

    private static JsonObject uniformFloat(double min, double max) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:uniform");
        o.addProperty("min_inclusive", min);
        o.addProperty("max_exclusive", max);
        return o;
    }

    private static JsonObject weighted(int data, int weight) {
        JsonObject o = new JsonObject();
        o.addProperty("data", data);
        o.addProperty("weight", Math.max(1, weight));
        return o;
    }

    private static void add(JsonArray list, JsonElement e) {
        if (!list.contains(e)) list.add(e);
    }

    private static final Set<String> NON_STONE_ORE_TOKENS = Set.of(
            "deepslate", "nether", "end", "endstone", "blackstone", "basalt", "sand", "sandstone", "gravel", "dirt",
            "obsidian", "tuff", "soul", "crimson", "warped", "magma", "ice", "snow", "clay", "terracotta", "mud",
            "netherrack", "hell",
            "block", "brick", "bricks", "slab", "stair", "stairs", "wall", "fence", "door", "trapdoor", "button",
            "pressure", "plate", "berry", "berries", "bush", "shrub", "sapling", "leaves", "log", "wood", "planks",
            "fluid", "liquid", "molten", "tank", "machine", "generator", "miner", "crusher", "washer", "processor",
            "furnace", "smelter", "chest", "crate", "barrel", "frame", "casing", "coil", "cable", "pipe", "wire",
            "lamp", "lantern", "torch", "sign", "banner", "carpet", "bed", "head", "skull", "flower", "crop",
            "plant", "vine", "moss", "mushroom", "ingot", "nugget", "dust", "raw", "chunk", "crushed", "shard",
            "crystal", "gem", "cluster", "bud", "budding", "storage", "compact", "compressed", "pillar", "tile",
            "tiles", "chiseled", "polished", "cut", "smooth", "infested");

    private static boolean isStoneOrePath(String path) {
        if (path == null || path.isEmpty()) return false;
        String[] tokens = path.toLowerCase(java.util.Locale.ROOT).split("[^a-z0-9]+");
        boolean hasOre = false;
        for (String t : tokens) {
            if (t.isEmpty()) continue;
            if (t.equals("ore") || t.equals("ores")) hasOre = true;
            if (NON_STONE_ORE_TOKENS.contains(t)) return false;
        }
        return hasOre;
    }

    private static boolean isOverworldStoneTarget(JsonElement rawTarget) {
        if (!(rawTarget instanceof JsonObject o)) return false;
        String pred = withNamespace(str(o, "predicate_type"));
        if (pred.equals("minecraft:tag_match")) {
            String tag = withNamespace(str(o, "tag"));
            return tag.equals("minecraft:base_stone_overworld")
                    || tag.equals("minecraft:stone_ore_replaceables")
                    || tag.equals("minecraft:natural_stone");
        }
        if (pred.equals("minecraft:block_match")) {
            return withNamespace(str(o, "block")).equals("minecraft:stone");
        }
        return false;
    }

    private static boolean hasDeepslateTwinTarget(JsonObject configured) {
        if (!"minecraft:ore".equals(withNamespace(str(configured, "type")))) return false;
        if (!(configured.get("config") instanceof JsonObject cfg)) return false;
        if (!(cfg.get("targets") instanceof JsonArray targets)) return false;
        for (JsonElement el : targets) {
            if (!(el instanceof JsonObject entry)) continue;
            if (!(entry.get("target") instanceof JsonObject rule)) continue;
            if ("minecraft:deepslate_ore_replaceables".equals(withNamespace(str(rule, "tag")))) return true;
        }
        return false;
    }

    private static void extendOreHeightBelowZero(JsonArray mods) {
        double scale = 1.0;
        boolean extended = false;
        for (JsonElement el : mods) {
            if (!(el instanceof JsonObject mod)) continue;
            if (!"minecraft:height_range".equals(withNamespace(str(mod, "type")))) continue;
            if (!(mod.get("height") instanceof JsonObject h)) continue;
            if (!(h.get("min_inclusive") instanceof JsonObject minObj) || !minObj.has("absolute")) continue;
            if (!(h.get("max_inclusive") instanceof JsonObject maxObj) || !maxObj.has("absolute")) continue;
            int min = minObj.get("absolute").getAsInt();
            int max = maxObj.get("absolute").getAsInt();
            if (min < 0 || min > 32 || max <= min || max > 128) continue;
            JsonObject bottom = new JsonObject();
            bottom.addProperty("above_bottom", 0);
            h.add("min_inclusive", bottom);
            scale = Math.max(1.0, Math.min(4.0, (max - (-64)) / (double) Math.max(1, max - min)));
            extended = true;
        }
        if (!extended || scale <= 1.01) return;
        for (JsonElement el : mods) {
            if (!(el instanceof JsonObject mod)) continue;
            if (!"minecraft:count".equals(withNamespace(str(mod, "type")))) continue;
            JsonElement count = mod.get("count");
            if (count instanceof JsonPrimitive p && p.isNumber()) {
                int scaled = Math.max(1, (int) Math.round(p.getAsInt() * scale));
                mod.addProperty("count", scaled);
            }
        }
    }

    static String withNamespace(String id) {
        if (id == null) return "";
        return id.contains(":") ? id : "minecraft:" + id;
    }

    private static String str(JsonObject o, String key) {
        return o.get(key) instanceof JsonPrimitive p && p.isString() ? p.getAsString() : null;
    }

    private static int intOf(JsonObject o, String key, int def) {
        JsonElement e = o.get(key);
        if (e instanceof JsonPrimitive p && p.isNumber()) return p.getAsInt();
        if (e instanceof JsonObject u && u.has("min_inclusive") && u.get("min_inclusive").isJsonPrimitive()) return u.get("min_inclusive").getAsInt();
        return def;
    }

    private static double doubleOf(JsonObject o, String key, double def) {
        return o.get(key) instanceof JsonPrimitive p && p.isNumber() ? p.getAsDouble() : def;
    }

    private static String idOf(String path, String dir) {
        if (!path.startsWith("data/") || !path.endsWith(".json")) return null;
        String[] parts = path.split("/", 3);
        if (parts.length < 3) return null;
        String rest = parts[2];
        if (!rest.startsWith(dir + "/")) return null;
        return parts[1] + ":" + rest.substring(dir.length() + 1, rest.length() - 5);
    }

    private static String path(String id, String dir) {
        String[] p = id.split(":", 2);
        return "data/" + p[0] + "/worldgen/" + dir + "/" + p[1] + ".json";
    }

    private static JsonObject parse(byte[] data) {
        if (data == null) return null;
        try {
            String text = new String(data, StandardCharsets.UTF_8);
            if (text.startsWith("﻿")) text = text.substring(1);
            JsonElement e = JsonParser.parseString(text);
            return e instanceof JsonObject o ? o : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static byte[] json(JsonElement e) {
        return GSON.toJson(e).getBytes(StandardCharsets.UTF_8);
    }
}
