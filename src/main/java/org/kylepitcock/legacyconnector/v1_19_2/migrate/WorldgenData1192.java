package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.RegistryDataLoader;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import org.kylepitcock.legacyconnector.core.pack.GeneratedPack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * World generation objects a 1.19.2 mod registered in code ({@code FeatureUtils.register}, {@code PlacementUtils.register}: the built-in registries of
 * 1.19.2), served as files of the layer's data pack under the same ids, the way a 1.21.1 mod ships them ({@code data/<ns>/worldgen/configured_feature},
 * {@code placed_feature}). The data loader then puts them into the world's registries, where biome modifiers and other data find them by id; the mod's
 * code keeps a direct holder of the same object. Encoded with the objects' own codecs; one that cannot be encoded is logged once and left out.
 */
public final class WorldgenData1192 {
    private WorldgenData1192() {
    }

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.19.2");
    private static final Map<ResourceLocation, ConfiguredFeature<?, ?>> CONFIGURED = new LinkedHashMap<>();
    private static final Map<ResourceLocation, PlacedFeature> PLACED = new LinkedHashMap<>();
    /** The ids of the configured features made here, by object: a placed feature naming one refers to it by id instead of repeating it. */
    private static final Map<ConfiguredFeature<?, ?>, ResourceLocation> CONFIGURED_IDS = new IdentityHashMap<>();
    private static boolean contributing;
    /** Ids already reported as not encodable (the pack is built again on every reload). */
    private static final java.util.Set<ResourceLocation> WARNED = new java.util.HashSet<>();

    /** 1.19.2 parsed the name as a resource location: {@code "ns:path"}, or a path of the {@code minecraft} namespace. */
    static ResourceLocation id(String name) {
        return ResourceLocation.parse(name);
    }

    /** The translated mod whose code registered each id (the id's namespace may be another mod's or {@code minecraft}). */
    private static final Map<ResourceLocation, String> REGISTERED_BY = new java.util.concurrent.ConcurrentHashMap<>();
    private static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);

    private static void noteRegistrar(ResourceLocation id) {
        try {
            String mod = WALKER.walk(frames -> frames.map(f -> org.kylepitcock.legacyconnector.v1_20_1.migrate.ModOwners1201.of(f.getDeclaringClass()))
                    .filter(java.util.Objects::nonNull).findFirst().orElse(null));
            if (mod != null) REGISTERED_BY.put(id, mod);
        } catch (RuntimeException | LinkageError ignored) {
            // attribution is best effort: the loss is then counted on the id's namespace
        }
    }

    /** The mod a loss of {@code id} is counted on: the mod whose code registered it, else the id's namespace. */
    static String lossOwner(ResourceLocation id) {
        String mod = REGISTERED_BY.get(id);
        return mod != null ? mod : id.getNamespace();
    }

    static void registeredByForTest(ResourceLocation id, String mod) {
        REGISTERED_BY.put(id, mod);
    }

    static synchronized Holder<ConfiguredFeature<?, ?>> configured(String name, ConfiguredFeature<?, ?> feature) {
        ResourceLocation id = id(name);
        noteRegistrar(id);
        CONFIGURED.put(id, feature);
        CONFIGURED_IDS.put(feature, id);
        contribute();
        return Holder.direct(feature);
    }

    static synchronized Holder<PlacedFeature> placed(String name, PlacedFeature feature) {
        noteRegistrar(id(name));
        PLACED.put(id(name), feature);
        contribute();
        return Holder.direct(feature);
    }

    /** Any other world generation object (biomes, structures, template pools, noise settings...): its registry key and the object. */
    private record Other(ResourceKey<? extends Registry<?>> registry, Object value) {
    }

    private static final Map<ResourceLocation, Map<ResourceLocation, Other>> OTHER = new LinkedHashMap<>();

    /** An object of a data driven registry other than features ({@link BuiltinRegistries1192}): a file of that registry's folder under {@code id}. */
    static synchronized void other(ResourceKey<? extends Registry<?>> registry, ResourceLocation id, Object value) {
        noteRegistrar(id);
        OTHER.computeIfAbsent(registry.location(), r -> new LinkedHashMap<>()).put(id, new Other(registry, value));
        contribute();
    }

    private static void contribute() {
        if (contributing) return;
        contributing = true;
        GeneratedPack.addContributor((type, out) -> {
            if (type == PackType.SERVER_DATA) files(out);
        });
    }

    /** What mods registered in code into a data driven registry (other than features), by id (1.17 structures get their structure sets from it). */
    public static synchronized Map<ResourceLocation, Object> recorded(ResourceKey<? extends Registry<?>> registry) {
        Map<ResourceLocation, Object> out = new LinkedHashMap<>();
        Map<ResourceLocation, Other> of = OTHER.get(registry.location());
        if (of != null) of.forEach((id, o) -> out.put(id, o.value()));
        return out;
    }

    /** The data pack files of everything recorded so far. */
    static synchronized void files(Map<String, Supplier<byte[]>> out) {
        for (var e : CONFIGURED.entrySet()) {
            JsonElement json = encodeConfigured(e.getKey(), e.getValue());
            if (json != null) put(out, path(e.getKey(), "configured_feature"), json);
        }
        for (var e : PLACED.entrySet()) {
            JsonElement json = encodePlaced(e.getKey(), e.getValue());
            if (json != null) put(out, path(e.getKey(), "placed_feature"), json);
        }
        for (var registry : OTHER.values()) {
            for (var e : registry.entrySet()) {
                JsonElement json = encodeOther(e.getKey(), e.getValue());
                if (json != null) {
                    String folder = Registries.elementsDirPath(e.getValue().registry());
                    put(out, "data/" + e.getKey().getNamespace() + "/" + folder + "/" + e.getKey().getPath() + ".json", json);
                }
            }
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static JsonElement encodeOther(ResourceLocation id, Other other) {
        Codec codec = null;
        for (var data : RegistryDataLoader.WORLDGEN_REGISTRIES) if (data.key().equals(other.registry())) codec = data.elementCodec();
        for (var data : RegistryDataLoader.DIMENSION_REGISTRIES) if (data.key().equals(other.registry())) codec = data.elementCodec();
        // NeoForge's data registries (biome and structure modifiers) and the ones mods add
        if (codec == null) {
            var data = BuiltinRegistries1192.dataRegistries().get(other.registry());
            if (data != null) codec = data.elementCodec();
        }
        if (codec == null) {
            if (WARNED.add(id)) LOG.warn("1.19.2 {} {} registered in code has no data form in 1.21.1 and is left out of the world registries", other.registry().location(), id);
            loss(id, other.registry().location().getPath(), "registered in code, no data form in 1.21.1: left out");
            return null;
        }
        DataResult<JsonElement> result = encode(codec, other.value());
        if (result.error().isPresent()) {
            if (WARNED.add(id)) LOG.warn("1.19.2 {} {} registered in code cannot be written as data and is left out of the world registries: {}{}",
                    other.registry().location(), id, result.error().get().message(), registryState(result.error().get().message()));
            loss(id, other.registry().location().getPath(), "registered in code, cannot be written as data: left out (" + result.error().get().message() + ")");
            return null;
        }
        return result.result().orElse(null);
    }

    /**
     * Encodes with ops that write references by id as 1.19.2's data did: first the registries the objects were registered into before a world
     * (the stand-ins of 1.19.2's built-in registries, {@link BuiltinRegistries1192#dataOps}), then the world's registries (an object built from
     * them after a world exists), then plain JSON. The first that works.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static DataResult<JsonElement> encode(com.mojang.serialization.Encoder codec, Object value) {
        java.util.List<com.mojang.serialization.DynamicOps<JsonElement>> chain = new java.util.ArrayList<>();
        chain.add(BuiltinRegistries1192.dataOps(JsonOps.INSTANCE));
        net.minecraft.core.RegistryAccess world = BuiltinRegistries1192.worldAccess();
        if (world != null) chain.add(net.minecraft.resources.RegistryOps.create(JsonOps.INSTANCE, world));
        chain.add(JsonOps.INSTANCE);
        java.util.List<String> errors = new java.util.ArrayList<>();
        for (var ops : chain) {
            DataResult<JsonElement> r;
            try {
                r = codec.encodeStart(ops, value);
                if (r.result().isPresent()) return r;
                r.error().ifPresent(e -> errors.add(e.message()));
            } catch (RuntimeException | LinkageError e) {
                // an unbound reference written whole (plain JSON) throws instead of failing; a mod object whose class misses a 1.21.1 method (a
                // holder set without canSerializeIn) throws a linkage error: either way that entry is left out, never the whole pack contribution.
                // A message-less exception (a NullPointerException inside a codec) names its type and where it was thrown.
                StringBuilder at = new StringBuilder();
                if (e.getMessage() == null) {
                    var trace = e.getStackTrace();
                    for (int i = 0; i < Math.min(4, trace.length); i++) at.append(i == 0 ? " at " : " < ").append(trace[i]);
                }
                String message = (e.getMessage() != null ? e.getMessage() : e.toString()) + at;
                errors.add(message);
            }
        }
        // every attempt's reason: the first (writing by id) usually names the cause, the last (plain JSON) only the first reference it met
        String message = String.join(" | ", new java.util.LinkedHashSet<>(errors));
        return DataResult.error(() -> message);
    }

    private static String path(ResourceLocation id, String folder) {
        return "data/" + id.getNamespace() + "/worldgen/" + folder + "/" + id.getPath() + ".json";
    }

    private static void put(Map<String, Supplier<byte[]>> out, String path, JsonElement json) {
        byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
        out.put(path, () -> bytes);
    }

    private static JsonElement encodeConfigured(ResourceLocation id, ConfiguredFeature<?, ?> feature) {
        ConfiguredFeature<?, ?> adapted = org.kylepitcock.legacyconnector.v1_16_5.world.TwinOres1165.adaptConfiguredFeature(feature);
        var result = encode(ConfiguredFeature.DIRECT_CODEC, adapted);
        if (result.error().isPresent()) {
            // placed features, biome modifiers and tree growers still name it: a feature that places nothing keeps the id bound (one unbound id
            // stops the world registries from loading)
            if (WARNED.add(id)) LOG.warn("1.19.2 configured feature {} registered in code cannot be written as data; it places nothing (a no-op stand-in keeps its id): {}", id,
                    result.error().get().message());
            loss(id, "worldgen/configured_feature", "registered in code, cannot be written as data: places nothing (no-op stand-in keeps the id; "
                    + result.error().get().message() + ")");
            return noOp();
        }
        return result.result().orElse(null);
    }

    /** A content loss counted on the mod (the problems report), once per entry. */
    private static void loss(ResourceLocation id, String folder, String reason) {
        org.kylepitcock.legacyconnector.core.problems.LegacyProblems.record(org.kylepitcock.legacyconnector.core.problems.LegacyProblems.Kind.DROPPED_DATA,
                lossOwner(id), folder + "/" + id, reason);
    }

    private static final java.util.regex.Pattern UNREGISTERED_IN = java.util.regex.Pattern.compile("Unregistered holder in ResourceKey\\[minecraft:root / ([a-z0-9_.-]+:[a-z0-9_./-]+)]");

    /**
     * For an "Unregistered holder in" failure: the state of that registry in the game (entry count, or absent), so a log shows whether the mod's
     * entries never reached it or the value is another object than the registered one.
     */
    static String registryState(String message) {
        if (message == null) return "";
        java.util.regex.Matcher m = UNREGISTERED_IN.matcher(message);
        if (!m.find()) return "";
        ResourceLocation key = ResourceLocation.tryParse(m.group(1));
        if (key == null) return "";
        try {
            var registry = net.minecraft.core.registries.BuiltInRegistries.REGISTRY.get(key);
            String late = BuiltinRegistries1192.lateSize(key);
            if (registry == null) return " [registry " + key + ": not in the game" + late + "]";
            // the failing values as printed ("Direct{...}"): one the registry holds a value printed the same for is another instance of it
            StringBuilder same = new StringBuilder();
            java.util.regex.Matcher d = java.util.regex.Pattern.compile("Direct\\{(.*?)}(?:;|$| \\[)").matcher(message);
            java.util.Set<String> printed = new java.util.LinkedHashSet<>();
            while (d.find()) printed.add(d.group(1));
            for (String p : printed) {
                String match = null;
                for (var e : registry.entrySet()) if (String.valueOf(e.getValue()).equals(p)) match = e.getKey().location().toString();
                same.append("; ").append(p).append(match == null ? ": no value printed the same" : ": printed like " + match + " (another instance)");
            }
            return " [registry " + key + ": " + registry.size() + " entries " + registry.keySet() + late + same + "]";
        } catch (RuntimeException | LinkageError e) {
            return "";
        }
    }

    /** {@code minecraft:no_op}: a configured feature that places nothing. */
    static JsonObject noOp() {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:no_op");
        o.add("config", new JsonObject());
        return o;
    }

    private static JsonElement encodePlaced(ResourceLocation id, PlacedFeature feature) {
        ResourceLocation configuredId = feature.feature().isBound() ? CONFIGURED_IDS.get(feature.feature().value()) : null;
        if (configuredId == null) {
            var key = feature.feature().unwrapKey();
            if (key.isPresent()) configuredId = key.get().location();
        }
        if (configuredId == null) {
            var result = encode(PlacedFeature.DIRECT_CODEC, feature);
            if (result.error().isPresent()) {
                if (WARNED.add(id)) LOG.warn("1.19.2 placed feature {} registered in code cannot be written as data and is left out of the world registries: {}", id,
                        result.error().get().message());
                loss(id, "worldgen/placed_feature", "registered in code, cannot be written as data: left out (" + result.error().get().message() + ")");
                return null;
            }
            return result.result().orElse(null);
        }
        var modifiers = encode(PlacementModifier.CODEC.listOf(), feature.placement());
        if (modifiers.error().isPresent()) {
            if (WARNED.add(id)) LOG.warn("1.19.2 placed feature {} registered in code cannot be written as data and is left out of the world registries: {}", id,
                    modifiers.error().get().message());
            loss(id, "worldgen/placed_feature", "registered in code, placement cannot be written as data: left out (" + modifiers.error().get().message() + ")");
            return null;
        }
        JsonObject o = new JsonObject();
        o.addProperty("feature", configuredId.toString());
        o.add("placement", modifiers.result().orElseThrow());
        return o;
    }
}
