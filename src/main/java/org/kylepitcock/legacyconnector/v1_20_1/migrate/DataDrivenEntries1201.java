package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Entries a translated 1.20.1 mod registers through a deferred register into a registry that was static in 1.20.1 and is data-driven in 1.21.1
 * (painting variants, banner patterns...). On 1.20.1 the deferred register put them into the game; in 1.21.1 such a registry is filled from data packs
 * only, so the entries never existed in a world (a mod's own tags naming them were "missing references", its paintings could never be placed). Each
 * entry is written the way a native mod ships it: a generated data pack file {@code data/<ns>/<registry dir>/<path>.json}, encoded with the registry's
 * own element codec from the value the mod's supplier makes.
 */
public final class DataDrivenEntries1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/DataEntries1201");

    private record Recorded(ResourceKey<? extends Registry<?>> registry, ResourceLocation id, Supplier<?> value) {}

    private static final Map<String, Recorded> RECORDED = new java.util.concurrent.ConcurrentHashMap<>();

    private DataDrivenEntries1201() {}

    /** A deferred registration into {@code registry}: kept when that registry is data-driven in 1.21.1 (no built-in registry of that key). */
    public static void record(ResourceKey<? extends Registry<?>> registry, ResourceLocation id, Supplier<?> value) {
        if (net.minecraft.core.registries.BuiltInRegistries.REGISTRY.containsKey(registry.location())) return;
        RECORDED.putIfAbsent(registry.location() + "|" + id, new Recorded(registry, id, value));
    }

    /** {@code GeneratedPack.Contributor}: one data file per recorded entry whose registry has an element codec. */
    public static void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA || RECORDED.isEmpty()) return;
        Map<ResourceLocation, Codec<?>> codecs = new java.util.HashMap<>();
        net.neoforged.neoforge.registries.DataPackRegistriesHooks.getDataPackRegistriesWithDimensions()
                .forEach(data -> codecs.putIfAbsent(data.key().location(), data.elementCodec()));
        DynamicOps<JsonElement> ops;
        try {
            ops = MigrateContext.provider().createSerializationContext(JsonOps.INSTANCE);
        } catch (RuntimeException e) {
            ops = JsonOps.INSTANCE;
        }
        for (Recorded r : RECORDED.values()) {
            Codec<?> codec = codecs.get(r.registry().location());
            if (codec == null) continue;
            String path = "data/" + r.id().getNamespace() + "/" + Registries.elementsDirPath(r.registry()) + "/" + r.id().getPath() + ".json";
            try {
                byte[] json = encode(codec, r.value().get(), ops).toString().getBytes(StandardCharsets.UTF_8);
                out.putIfAbsent(path, () -> json);
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("{} entry {} of a translated mod could not be written as data: {}", r.registry().location(), r.id(), e.toString());
            }
        }
    }

    @SuppressWarnings("unchecked")
    static <T> JsonElement encode(Codec<T> codec, Object value, DynamicOps<JsonElement> ops) {
        return codec.encodeStart(ops, (T) value).getOrThrow(message -> new IllegalStateException(message));
    }

    /** The entries recorded so far (tests). */
    static int count() {
        return RECORDED.size();
    }
}
