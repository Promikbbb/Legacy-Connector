package org.kylepitcock.legacyconnector.v1_16_5.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.placement.CountPlacement;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockMatchTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.RuleTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.TagMatchTest;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.kylepitcock.legacyconnector.core.LegacyConfig;
import org.kylepitcock.legacyconnector.core.pack.GeneratedPack;
import org.kylepitcock.legacyconnector.core.pack.ModAssetIndex;
import org.kylepitcock.legacyconnector.v1_20_1.Forge1201Runtime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Deepslate ore variants and below-{@code y=0} worldgen for Forge 1.16.5 mods (Minecraft 1.16 ended at {@code y=0} and had no deepslate):
 * <ul>
 *   <li>Registers a real {@code <ns>:<path>_deepslate} block and {@link BlockItem} for every stone-hosted 1.16.5 ore (after all mods have registered theirs).</li>
 *   <li>Generates client assets (re-parented blockstate &amp; models with deepslate-recolored textures, item model, and English name) and server data
 *       (pickaxe/ore tags, silk-touch-aware loot tables, and mirrored smelting/blasting recipes).</li>
 *   <li>Adapts 1.16.5 {@link OreConfiguration}s so stone ores only replace {@code stone_ore_replaceables} and their deepslate variants replace
 *       {@code deepslate_ore_replaceables}, and extends {@code y >= 0} height ranges down into the deepslate layer ({@code y = -64}).</li>
 * </ul>
 */
public final class TwinOres1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/WorldGen");

    public record Twin(ResourceLocation baseId, ResourceLocation twinId, Block baseBlock, Block twinBlock) {}

    private static final Map<Block, Twin> BY_BASE = new ConcurrentHashMap<>();
    private static final Map<Item, Item> ITEM_BY_BASE = new ConcurrentHashMap<>();
    private static final List<Twin> TWINS = new CopyOnWriteArrayList<>();

    private static final Set<String> NON_STONE_TOKENS = Set.of(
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

    private TwinOres1165() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(EventPriority.LOWEST, TwinOres1165::onRegister);
        modBus.addListener(EventPriority.LOW, TwinOres1165::onCreativeTab);
        GeneratedPack.addContributor((type, out) -> {
            if (TWINS.isEmpty()) return;
            if (type == PackType.SERVER_DATA) contributeData(out);
            else if (type == PackType.CLIENT_RESOURCES) contributeAssets(out);
        });
    }

    public static Twin of(Block base) {
        return BY_BASE.get(base);
    }

    public static List<Twin> all() {
        return TWINS;
    }

    /** True when {@code path} names a stone-hosted ore block (not already deepslate/nether/end/non-ore). */
    public static boolean isStoneOrePath(String path) {
        if (path == null || path.isEmpty()) return false;
        String lower = path.toLowerCase(Locale.ROOT);
        String[] tokens = lower.split("[^a-z0-9]+");
        boolean hasOre = false;
        for (String t : tokens) {
            if (t.isEmpty()) continue;
            if (t.equals("ore") || t.equals("ores")) hasOre = true;
            if (NON_STONE_TOKENS.contains(t)) return false;
        }
        return hasOre;
    }

    private static boolean enabled() {
        return LegacyConfig.deepLayerEnabled();
    }

    private static boolean is1165Namespace(String namespace) {
        return namespace != null && !namespace.equals("minecraft") && !namespace.equals("neoforge")
                && "1.16.5".equals(Forge1201Runtime.sourceVersion(namespace));
    }

    private static void onRegister(RegisterEvent event) {
        if (!enabled()) return;
        if (event.getRegistryKey().equals(Registries.BLOCK)) {
            List<Map.Entry<ResourceLocation, Block>> candidates = new ArrayList<>();
            for (var entry : BuiltInRegistries.BLOCK.entrySet()) {
                ResourceLocation id = entry.getKey().location();
                if (!is1165Namespace(id.getNamespace())) continue;
                if (!isStoneOrePath(id.getPath())) continue;
                ResourceLocation deepslateSuffix = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), id.getPath() + "_deepslate");
                ResourceLocation deepslatePrefix = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "deepslate_" + id.getPath());
                if (BuiltInRegistries.BLOCK.containsKey(deepslateSuffix) || BuiltInRegistries.BLOCK.containsKey(deepslatePrefix)) continue;
                candidates.add(Map.entry(id, entry.getValue()));
            }
            if (candidates.isEmpty()) return;
            event.register(Registries.BLOCK, helper -> {
                int created = 0;
                for (var entry : candidates) {
                    ResourceLocation baseId = entry.getKey();
                    Block base = entry.getValue();
                    ResourceLocation twinId = ResourceLocation.fromNamespaceAndPath(baseId.getNamespace(), baseId.getPath() + "_deepslate");
                    if (BuiltInRegistries.BLOCK.containsKey(twinId) || BY_BASE.containsKey(base)) continue;
                    try {
                        float baseDestroy = Math.max(0.0F, base.defaultDestroyTime());
                        float baseResist = Math.max(3.0F, base.getExplosionResistance());
                        BlockBehaviour.Properties props = BlockBehaviour.Properties.ofFullCopy(base)
                                .sound(SoundType.DEEPSLATE)
                                .strength(Math.max(4.5F, baseDestroy + 1.5F), baseResist);
                        Block twinBlock = new Block(props);
                        helper.register(twinId, twinBlock);
                        Twin twin = new Twin(baseId, twinId, base, twinBlock);
                        BY_BASE.put(base, twin);
                        TWINS.add(twin);
                        created++;
                    } catch (Throwable t) {
                        LOG.warn("Could not register 1.16.5 deepslate ore variant for {}: {}", baseId, t.toString());
                    }
                }
                if (created > 0) LOG.info("Registered {} deepslate ore variant(s) for 1.16.5 mods", created);
            });
        } else if (event.getRegistryKey().equals(Registries.ITEM)) {
            if (TWINS.isEmpty()) return;
            event.register(Registries.ITEM, helper -> {
                for (Twin twin : TWINS) {
                    if (BuiltInRegistries.ITEM.containsKey(twin.twinId())) continue;
                    Item baseItem = BuiltInRegistries.ITEM.getOptional(twin.baseId()).orElse(null);
                    if (baseItem == null) continue;
                    try {
                        BlockItem twinItem = new BlockItem(twin.twinBlock(), new Item.Properties());
                        helper.register(twin.twinId(), twinItem);
                        ITEM_BY_BASE.put(baseItem, twinItem);
                    } catch (Throwable t) {
                        LOG.warn("Could not register 1.16.5 deepslate ore item for {}: {}", twin.baseId(), t.toString());
                    }
                }
            });
        }
    }

    private static void onCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (ITEM_BY_BASE.isEmpty()) return;
        List<Map.Entry<ItemStack, ItemStack>> insertions = new ArrayList<>();
        for (ItemStack existing : event.getParentEntries()) {
            Item twin = ITEM_BY_BASE.get(existing.getItem());
            if (twin != null) insertions.add(Map.entry(existing, new ItemStack(twin)));
        }
        for (var pair : insertions) {
            event.insertAfter(pair.getKey(), pair.getValue(), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        }
    }

    // ---- worldgen adaptation (code-registered 1.16.5 ores) -------------------------------------------------------

    private static boolean isOverworldStoneTarget(RuleTest rule) {
        if (rule instanceof TagMatchTest tag) {
            JsonElement encoded = RuleTest.CODEC.encodeStart(JsonOps.INSTANCE, tag).result().orElse(null);
            if (encoded instanceof JsonObject o && o.has("tag")) {
                String t = o.get("tag").getAsString();
                return t.equals("minecraft:base_stone_overworld") || t.equals("minecraft:stone_ore_replaceables")
                        || t.equals("base_stone_overworld") || t.equals("stone_ore_replaceables");
            }
        }
        if (rule instanceof BlockMatchTest) {
            JsonElement encoded = RuleTest.CODEC.encodeStart(JsonOps.INSTANCE, rule).result().orElse(null);
            if (encoded instanceof JsonObject o && o.has("block")) {
                return o.get("block").getAsString().equals("minecraft:stone");
            }
        }
        return false;
    }

    /**
     * Rewrites a 1.16.5 {@link OreConfiguration}'s overworld stone targets into paired stone + deepslate twin targets so stone ores never
     * spawn in deepslate and deepslate twins spawn below {@code y=0}. Returns {@code feature} unchanged if no twin applies.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ConfiguredFeature<?, ?> adaptConfiguredFeature(ConfiguredFeature<?, ?> feature) {
        if (feature == null || !enabled() || !(feature.config() instanceof OreConfiguration ore)) return feature;
        List<OreConfiguration.TargetBlockState> out = new ArrayList<>(ore.targetStates.size() + 1);
        boolean changed = false;
        for (OreConfiguration.TargetBlockState t : ore.targetStates) {
            Twin twin = BY_BASE.get(t.state.getBlock());
            if (twin != null && isOverworldStoneTarget(t.target)) {
                out.add(OreConfiguration.target(new TagMatchTest(BlockTags.STONE_ORE_REPLACEABLES), t.state));
                out.add(OreConfiguration.target(new TagMatchTest(BlockTags.DEEPSLATE_ORE_REPLACEABLES), twin.twinBlock().defaultBlockState()));
                changed = true;
            } else {
                out.add(t);
            }
        }
        if (!changed) return feature;
        OreConfiguration adapted = new OreConfiguration(out, ore.size, ore.discardChanceOnAirExposure);
        return new ConfiguredFeature(feature.feature(), adapted);
    }

    /**
     * Adapts a 1.16.5/1.17.1 {@link PlacedFeature} whose inner feature is a 1.16.5 stone-hosted ore: splits the ore target into stone + deepslate
     * and extends {@code y >= 0} height ranges down to {@code y = -64} (scaling count proportionally so ore density stays consistent).
     */
    public static PlacedFeature adaptPlacedFeature(Holder<ConfiguredFeature<?, ?>> inner, List<PlacementModifier> modifiers) {
        if (inner == null || inner.value() == null || !enabled()) {
            return new PlacedFeature(inner, List.copyOf(modifiers));
        }
        ConfiguredFeature<?, ?> original = inner.value();
        ConfiguredFeature<?, ?> adaptedFeature = adaptConfiguredFeature(original);
        if (adaptedFeature == original) {
            return new PlacedFeature(inner, List.copyOf(modifiers));
        }
        List<PlacementModifier> adaptedMods = extendOreHeightBelowZero(modifiers);
        return new PlacedFeature(Holder.direct(adaptedFeature), List.copyOf(adaptedMods));
    }

    static List<PlacementModifier> extendOreHeightBelowZero(List<PlacementModifier> modifiers) {
        List<PlacementModifier> out = new ArrayList<>(modifiers.size());
        double countScale = 1.0;
        for (PlacementModifier mod : modifiers) {
            if (mod instanceof HeightRangePlacement hrp) {
                JsonElement encoded = HeightRangePlacement.CODEC.codec().encodeStart(JsonOps.INSTANCE, hrp).result().orElse(null);
                if (encoded instanceof JsonObject o && o.get("height") instanceof JsonObject h) {
                    Integer minAbs = absoluteY(h.get("min_inclusive"));
                    Integer maxAbs = absoluteY(h.get("max_inclusive"));
                    if (minAbs != null && maxAbs != null && minAbs >= 0 && minAbs <= 32 && maxAbs > minAbs && maxAbs <= 128) {
                        JsonObject extended = o.deepCopy();
                        JsonObject eh = extended.getAsJsonObject("height");
                        JsonObject bottom = new JsonObject();
                        bottom.addProperty("above_bottom", 0);
                        eh.add("min_inclusive", bottom);
                        HeightRangePlacement decoded = HeightRangePlacement.CODEC.codec().parse(JsonOps.INSTANCE, extended).result().orElse(null);
                        if (decoded != null) {
                            double oldSpan = Math.max(1, maxAbs - minAbs + 1);
                            double newSpan = Math.max(oldSpan, maxAbs - (-64) + 1);
                            countScale = Math.min(3.0, newSpan / oldSpan);
                            out.add(decoded);
                            continue;
                        }
                    }
                }
            }
            out.add(mod);
        }
        if (countScale > 1.05) {
            for (int i = 0; i < out.size(); i++) {
                if (out.get(i) instanceof CountPlacement cp) {
                    JsonElement encoded = CountPlacement.CODEC.codec().encodeStart(JsonOps.INSTANCE, cp).result().orElse(null);
                    if (encoded instanceof JsonObject o && o.get("count") instanceof JsonPrimitive p && p.isNumber()) {
                        int oldCount = p.getAsInt();
                        int newCount = Math.max(oldCount, (int) Math.round(oldCount * countScale));
                        if (newCount != oldCount) {
                            out.set(i, CountPlacement.of(newCount));
                        }
                    }
                }
            }
        }
        return out;
    }

    private static Integer absoluteY(JsonElement anchor) {
        if (anchor instanceof JsonObject o && o.get("absolute") instanceof JsonPrimitive p && p.isNumber()) {
            return p.getAsInt();
        }
        return null;
    }

    // ---- server data pack (tags, loot tables, smelting/blasting recipes) -----------------------------------------

    private static void contributeData(Map<String, Supplier<byte[]>> out) {
        Map<String, Set<String>> blockTags = new LinkedHashMap<>();
        Map<String, Set<String>> itemTags = new LinkedHashMap<>();

        for (Twin twin : TWINS) {
            String baseStr = twin.baseId().toString();
            String twinStr = twin.twinId().toString();
            blockTags.computeIfAbsent("data/minecraft/tags/block/mineable/pickaxe.json", k -> new LinkedHashSet<>()).add(twinStr);
            blockTags.computeIfAbsent("data/c/tags/block/ores.json", k -> new LinkedHashSet<>()).add(twinStr);
            blockTags.computeIfAbsent("data/c/tags/block/ores_in_ground/deepslate.json", k -> new LinkedHashSet<>()).add(twinStr);
            blockTags.computeIfAbsent("data/forge/tags/block/ores.json", k -> new LinkedHashSet<>()).add(twinStr);

            if (BuiltInRegistries.ITEM.containsKey(twin.twinId())) {
                itemTags.computeIfAbsent("data/c/tags/item/ores.json", k -> new LinkedHashSet<>()).add(twinStr);
                itemTags.computeIfAbsent("data/c/tags/item/ores_in_ground/deepslate.json", k -> new LinkedHashSet<>()).add(twinStr);
                itemTags.computeIfAbsent("data/forge/tags/item/ores.json", k -> new LinkedHashSet<>()).add(twinStr);
            }

            // Loot table: copy base ore's loot table and replace self-drop / silk-touch item id with twinId
            String lootPath = "data/" + twin.twinId().getNamespace() + "/loot_table/blocks/" + twin.twinId().getPath() + ".json";
            byte[] baseLoot = readModResource(twin.baseId().getNamespace(), "data/" + twin.baseId().getNamespace() + "/loot_table/blocks/" + twin.baseId().getPath() + ".json");
            if (baseLoot == null) {
                baseLoot = readModResource(twin.baseId().getNamespace(), "data/" + twin.baseId().getNamespace() + "/loot_tables/blocks/" + twin.baseId().getPath() + ".json");
            }
            if (baseLoot != null) {
                try {
                    JsonElement parsed = JsonParser.parseString(new String(baseLoot, StandardCharsets.UTF_8));
                    JsonElement adapted = replaceString(parsed, baseStr, twinStr);
                    putJson(out, lootPath, adapted);
                } catch (RuntimeException e) {
                    putJson(out, lootPath, simpleSelfDropLoot(twinStr));
                }
            } else {
                putJson(out, lootPath, simpleSelfDropLoot(twinStr));
            }
        }

        // Mirror smelting/blasting recipes & material tags from each 1.16.5 mod jar that owns twins
        Map<String, List<Twin>> byNamespace = new LinkedHashMap<>();
        for (Twin twin : TWINS) byNamespace.computeIfAbsent(twin.baseId().getNamespace(), k -> new ArrayList<>()).add(twin);
        for (var entry : byNamespace.entrySet()) {
            mirrorModData(entry.getKey(), entry.getValue(), blockTags, itemTags, out);
        }

        for (var e : blockTags.entrySet()) putJson(out, e.getKey(), tagFile(e.getValue()));
        for (var e : itemTags.entrySet()) putJson(out, e.getKey(), tagFile(e.getValue()));
    }

    private static void mirrorModData(String namespace, List<Twin> twins, Map<String, Set<String>> blockTags,
            Map<String, Set<String>> itemTags, Map<String, Supplier<byte[]>> out) {
        Map<String, Twin> byBaseStr = new HashMap<>();
        for (Twin t : twins) byBaseStr.put(t.baseId().toString(), t);

        Path root = modRoot(namespace);
        if (root == null) return;
        Path dataDir = root.resolve("data");
        if (!Files.isDirectory(dataDir)) return;
        try (Stream<Path> walk = Files.walk(dataDir)) {
            walk.filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".json")).forEach(file -> {
                String rel = root.relativize(file).toString().replace('\\', '/');
                if (rel.contains("/tags/block/") || rel.contains("/tags/blocks/")) {
                    mirrorTag(file, rel.replace("/tags/blocks/", "/tags/block/"), byBaseStr, blockTags);
                } else if (rel.contains("/tags/item/") || rel.contains("/tags/items/")) {
                    mirrorTag(file, rel.replace("/tags/items/", "/tags/item/"), byBaseStr, itemTags);
                } else if (rel.contains("/recipe/") || rel.contains("/recipes/")) {
                    mirrorSmeltingRecipe(file, rel.replace("/recipes/", "/recipe/"), byBaseStr, out);
                }
            });
        } catch (IOException ignored) {
        }
    }

    private static void mirrorTag(Path file, String normalizedPath, Map<String, Twin> byBaseStr, Map<String, Set<String>> target) {
        try {
            JsonObject obj = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!(obj.get("values") instanceof JsonArray values)) return;
            for (JsonElement el : values) {
                String id = el.isJsonPrimitive() ? el.getAsString()
                        : el.isJsonObject() && el.getAsJsonObject().has("id") ? el.getAsJsonObject().get("id").getAsString() : null;
                Twin twin = id == null ? null : byBaseStr.get(id);
                if (twin != null) {
                    target.computeIfAbsent(normalizedPath, k -> new LinkedHashSet<>()).add(twin.twinId().toString());
                }
            }
        } catch (IOException | RuntimeException ignored) {
        }
    }

    private static void mirrorSmeltingRecipe(Path file, String normalizedPath, Map<String, Twin> byBaseStr, Map<String, Supplier<byte[]>> out) {
        try {
            JsonObject obj = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            String type = obj.has("type") && obj.get("type").isJsonPrimitive() ? obj.get("type").getAsString() : "";
            if (!type.equals("minecraft:smelting") && !type.equals("minecraft:blasting")) return;
            if (!(obj.get("ingredient") instanceof JsonObject ing) || !ing.has("item")) return;
            Twin twin = byBaseStr.get(ing.get("item").getAsString());
            if (twin == null) return;
            JsonObject copy = obj.deepCopy();
            copy.getAsJsonObject("ingredient").addProperty("item", twin.twinId().toString());
            String dest = normalizedPath.substring(0, normalizedPath.length() - ".json".length()) + "_deepslate.json";
            putJson(out, dest, copy);
        } catch (IOException | RuntimeException ignored) {
        }
    }

    private static JsonObject tagFile(Set<String> ids) {
        JsonObject obj = new JsonObject();
        obj.addProperty("replace", false);
        JsonArray arr = new JsonArray();
        for (String id : ids) arr.add(id);
        obj.add("values", arr);
        return obj;
    }

    private static JsonObject simpleSelfDropLoot(String itemId) {
        JsonObject entry = new JsonObject();
        entry.addProperty("type", "minecraft:item");
        entry.addProperty("name", itemId);
        JsonArray entries = new JsonArray();
        entries.add(entry);
        JsonObject cond = new JsonObject();
        cond.addProperty("condition", "minecraft:survives_explosion");
        JsonArray conds = new JsonArray();
        conds.add(cond);
        JsonObject pool = new JsonObject();
        pool.addProperty("rolls", 1.0);
        pool.add("entries", entries);
        pool.add("conditions", conds);
        JsonArray pools = new JsonArray();
        pools.add(pool);
        JsonObject root = new JsonObject();
        root.addProperty("type", "minecraft:block");
        root.add("pools", pools);
        return root;
    }

    private static JsonElement replaceString(JsonElement el, String from, String to) {
        if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isString() && el.getAsString().equals(from)) {
            return new JsonPrimitive(to);
        }
        if (el.isJsonArray()) {
            JsonArray arr = new JsonArray();
            for (JsonElement child : el.getAsJsonArray()) arr.add(replaceString(child, from, to));
            return arr;
        }
        if (el.isJsonObject()) {
            JsonObject out = new JsonObject();
            for (var e : el.getAsJsonObject().entrySet()) out.add(e.getKey(), replaceString(e.getValue(), from, to));
            return out;
        }
        return el;
    }

    // ---- client assets (blockstate, deepslate models & recolored textures, item model, en_us lang) ----------------

    private static void contributeAssets(Map<String, Supplier<byte[]>> out) {
        Map<String, String> modelCache = new HashMap<>();
        Map<String, JsonObject> langByNs = new LinkedHashMap<>();

        for (Twin twin : TWINS) {
            try {
                String ns = twin.baseId().getNamespace();
                String basePath = twin.baseId().getPath();
                String twinPath = twin.twinId().getPath();

                JsonObject state = readJson(ns, "assets/" + ns + "/blockstates/" + basePath + ".json", out);
                if (state != null) {
                    putJson(out, "assets/" + ns + "/blockstates/" + twinPath + ".json", repointBlockstate(state, modelCache, out));
                }

                String baseItemModel = ns + ":item/" + basePath;
                JsonObject itemModel = new JsonObject();
                itemModel.addProperty("parent", deepModel(baseItemModel, modelCache, out));
                putJson(out, "assets/" + ns + "/models/item/" + twinPath + ".json", itemModel);

                JsonObject lang = langByNs.computeIfAbsent(ns, k -> new JsonObject());
                String baseName = lookupEnglishName(ns, basePath, out);
                lang.addProperty("block." + ns + "." + twinPath, "Deepslate " + baseName);
            } catch (RuntimeException e) {
                LOG.warn("No deepslate assets for 1.16.5 ore {}: {}", twin.twinId(), e.toString());
            }
        }

        for (var e : langByNs.entrySet()) {
            String langPath = "assets/" + e.getKey() + "/lang/en_us.json";
            JsonObject merged = new JsonObject();
            JsonObject existing = readJson(e.getKey(), langPath, out);
            if (existing != null) {
                for (var kv : existing.entrySet()) merged.add(kv.getKey(), kv.getValue());
            }
            for (var kv : e.getValue().entrySet()) merged.add(kv.getKey(), kv.getValue());
            putJson(out, langPath, merged);
        }
    }

    private static String lookupEnglishName(String ns, String basePath, Map<String, Supplier<byte[]>> out) {
        JsonObject lang = readJson(ns, "assets/" + ns + "/lang/en_us.json", out);
        String key = "block." + ns + "." + basePath;
        if (lang != null && lang.has(key) && lang.get(key).isJsonPrimitive()) {
            return lang.get(key).getAsString();
        }
        StringBuilder sb = new StringBuilder();
        for (String part : basePath.split("_")) {
            if (part.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return sb.toString();
    }

    private static JsonElement repointBlockstate(JsonElement e, Map<String, String> modelCache, Map<String, Supplier<byte[]>> out) {
        if (e.isJsonArray()) {
            JsonArray r = new JsonArray();
            for (JsonElement x : e.getAsJsonArray()) r.add(repointBlockstate(x, modelCache, out));
            return r;
        }
        if (!e.isJsonObject()) return e;
        JsonObject r = new JsonObject();
        for (var en : e.getAsJsonObject().entrySet()) {
            r.add(en.getKey(), en.getKey().equals("model") && en.getValue().isJsonPrimitive()
                    ? new JsonPrimitive(deepModel(en.getValue().getAsString(), modelCache, out))
                    : repointBlockstate(en.getValue(), modelCache, out));
        }
        return r;
    }

    private static String deepModel(String model, Map<String, String> modelCache, Map<String, Supplier<byte[]>> out) {
        String known = modelCache.get(model);
        if (known != null) return known;
        Map<String, String> textures = new LinkedHashMap<>();
        String at = model;
        for (int depth = 0; at != null && depth < 16; depth++) {
            ResourceLocation id = ResourceLocation.tryParse(at);
            JsonObject json = id == null ? null : readJson(id.getNamespace(), "assets/" + id.getNamespace() + "/models/" + id.getPath() + ".json", out);
            if (json == null) break;
            if (json.get("textures") instanceof JsonObject tx) {
                for (var en : tx.entrySet()) {
                    if (en.getValue().isJsonPrimitive()) textures.putIfAbsent(en.getKey(), en.getValue().getAsString());
                }
            }
            at = json.has("parent") && json.get("parent").isJsonPrimitive() ? json.get("parent").getAsString() : null;
        }
        JsonObject changed = new JsonObject();
        for (var en : textures.entrySet()) {
            String replaced = en.getValue().startsWith("#") ? null : recolorTexture(en.getValue(), out);
            if (replaced != null) changed.addProperty(en.getKey(), replaced);
        }
        String result = model;
        if (changed.size() > 0) {
            ResourceLocation id = ResourceLocation.parse(model);
            result = id.getNamespace() + ":block/deepslate_ore/" + id.getPath();
            JsonObject json = new JsonObject();
            json.addProperty("parent", model);
            json.add("textures", changed);
            putJson(out, "assets/" + id.getNamespace() + "/models/block/deepslate_ore/" + id.getPath() + ".json", json);
        }
        modelCache.put(model, result);
        return result;
    }

    private static String recolorTexture(String sprite, Map<String, Supplier<byte[]>> out) {
        ResourceLocation id = ResourceLocation.tryParse(sprite.toLowerCase(Locale.ROOT));
        if (id == null) return null;
        if (id.getNamespace().equals("minecraft")) {
            return id.getPath().equals("block/stone") || id.getPath().equals("blocks/stone") ? "minecraft:block/deepslate" : null;
        }
        String texPath = "assets/" + id.getNamespace() + "/textures/" + id.getPath() + ".png";
        byte[] png = readBytes(id.getNamespace(), texPath, out);
        byte[] recolored = png == null ? null : org.kylepitcock.legacyconnector.v1_7_10.client.OreBackgrounds.onDeepslate(png, id.getPath());
        if (recolored == null) return null;
        out.put("assets/" + id.getNamespace() + "/textures/" + id.getPath() + "_deepslate.png", () -> recolored);
        byte[] anim = readBytes(id.getNamespace(), texPath + ".mcmeta", out);
        if (anim != null) out.put("assets/" + id.getNamespace() + "/textures/" + id.getPath() + "_deepslate.png.mcmeta", () -> anim);
        return id + "_deepslate";
    }

    private static Path modRoot(String namespace) {
        if (ModList.get() == null) return null;
        var file = ModList.get().getModFileById(namespace);
        return file == null ? null : file.getFile().getSecureJar().getRootPath();
    }

    private static byte[] readModResource(String namespace, String path) {
        Path root = modRoot(namespace);
        if (root != null) {
            Path p = root.resolve(path);
            if (Files.isRegularFile(p)) {
                try {
                    return Files.readAllBytes(p);
                } catch (IOException ignored) {
                }
            }
        }
        try (InputStream in = ModAssetIndex.open(path, Thread.currentThread().getContextClassLoader())) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException e) {
            return null;
        }
    }

    private static byte[] readBytes(String namespace, String path, Map<String, Supplier<byte[]>> out) {
        Supplier<byte[]> gen = out.get(path);
        if (gen != null) return gen.get();
        return readModResource(namespace, path);
    }

    private static JsonObject readJson(String namespace, String path, Map<String, Supplier<byte[]>> out) {
        byte[] b = readBytes(namespace, path, out);
        if (b == null) return null;
        try {
            return JsonParser.parseString(new String(b, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static void putJson(Map<String, Supplier<byte[]>> out, String path, JsonElement json) {
        byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
        out.put(path, () -> bytes);
    }
}
