package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.TypeAdapter;
import com.google.gson.TypeAdapterFactory;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.resources.ResourceLocation;

/**
 * The Gson instances legacy 1.20.1 code builds ({@code new GsonBuilder()...create()}, {@code new Gson()}; mc-calls.tsv redirects both here).
 *
 * <p>A Forge 1.20.1 game ran on SRG names, so a mod whose own Gson wrote a game object reflectively (a {@code ResourceLocation} in a config POJO)
 * wrote its fields as {@code {"f_135804_": "mod", "f_135805_": "name"}}; such files ship in packs. 1.21.1 runs on Mojang names and Gson's
 * reflective adapter found none of those keys: the object came back with null fields (a null namespace, an NPE in {@code hashCode}). The layer
 * adds one {@link TypeAdapterFactory} to these instances that, for a {@code net.minecraft} type Gson would otherwise read by reflection, renames
 * SRG field keys to the Mojang names before reading ({@code srg-mojang.tsv}, the loader's 1.20.1 table; SRG ids are globally unique). A
 * {@code ResourceLocation} is built through its factory and also read from the string form. A type the mod gave its own adapter, and every
 * non-game type, is left to the mod's Gson as it was; writing is unchanged.</p>
 */
public final class LegacyGson {
    static final String SRG_TABLE = "legacyconnector/mappings/1.20.1/srg-mojang.tsv";
    private static final Pattern SRG_FIELD = Pattern.compile("f_\\d+_");
    private static final String REFLECTIVE = "com.google.gson.internal.bind.ReflectiveTypeAdapterFactory$";

    /** The one factory added to legacy Gson instances. */
    public static final TypeAdapterFactory FACTORY = new SrgFieldsFactory();

    private static volatile Map<String, String> srgFields;

    private LegacyGson() {
    }

    /** {@code builder.create()} in legacy code. */
    public static Gson create(GsonBuilder builder) {
        return builder.registerTypeAdapterFactory(FACTORY).create();
    }

    /** {@code new Gson()} in legacy code (the same defaults as an empty builder). */
    public static Gson newGson() {
        return new GsonBuilder().registerTypeAdapterFactory(FACTORY).create();
    }

    /** The Mojang name of SRG field id {@code key}, or null. */
    static String mojangField(String key) {
        Map<String, String> table = srgFields;
        if (table == null) srgFields = table = loadFields();
        return table.get(key);
    }

    /** For tests: the table to use instead of the loader's. */
    static void useFields(Map<String, String> table) {
        srgFields = table;
    }

    /** Renames the SRG field keys of {@code o} (only this object: nested game objects are read through the factory again). */
    static JsonObject renameSrgKeys(JsonObject o) {
        boolean any = false;
        for (String key : o.keySet()) if (SRG_FIELD.matcher(key).matches()) { any = true; break; }
        if (!any) return o;
        JsonObject out = new JsonObject();
        for (String key : new ArrayList<>(o.keySet())) {
            String name = SRG_FIELD.matcher(key).matches() ? mojangField(key) : null;
            String k = name != null ? name : key;
            // a key the file names both ways keeps the Mojang-named value
            if (name != null && o.has(name)) continue;
            out.add(k, o.get(key));
        }
        return out;
    }

    private static synchronized Map<String, String> loadFields() {
        if (srgFields != null) return srgFields;
        Map<String, String> out = new HashMap<>();
        // the table ships with the loader (the FML service), which the game layer sees through its parent loaders
        for (ClassLoader loader : new ClassLoader[] {LegacyGson.class.getClassLoader(), Thread.currentThread().getContextClassLoader(), ClassLoader.getSystemClassLoader()}) {
            if (loader == null) continue;
            try (InputStream in = loader.getResourceAsStream(SRG_TABLE)) {
                if (in == null) continue;
                BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.startsWith("f_")) continue;
                    int tab = line.indexOf('\t');
                    if (tab > 0) out.put(line.substring(0, tab), line.substring(tab + 1).trim());
                }
                return out;
            } catch (IOException | RuntimeException e) {
                // try the next loader
            }
        }
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Gson").warn("No 1.20.1 SRG field table: SRG-named JSON of game objects stays unread");
        return out;
    }

    /** A ResourceLocation from its namespace and path, or null when they do not make one. */
    static ResourceLocation location(String namespace, String path) {
        if (path == null) return null;
        return namespace == null ? ResourceLocation.tryParse(path) : ResourceLocation.tryBuild(namespace, path);
    }

    private static final class SrgFieldsFactory implements TypeAdapterFactory {
        @Override
        public <T> TypeAdapter<T> create(Gson gson, TypeToken<T> type) {
            Class<? super T> raw = type.getRawType();
            if (raw == null || !raw.getName().startsWith("net.minecraft.")) return null;
            TypeAdapter<T> delegate = gson.getDelegateAdapter(this, type);
            // the mod's own adapter (or one of Gson's) answers as it did; only the reflective one met the SRG names
            if (delegate == null || !delegate.getClass().getName().startsWith(REFLECTIVE)) return null;
            TypeAdapter<JsonElement> tree = gson.getAdapter(JsonElement.class);
            if (raw == ResourceLocation.class) {
                @SuppressWarnings("unchecked")
                TypeAdapter<T> location = (TypeAdapter<T>) new LocationAdapter((TypeAdapter<ResourceLocation>) delegate, tree);
                return location;
            }
            return new TypeAdapter<T>() {
                @Override
                public void write(JsonWriter out, T value) throws IOException {
                    delegate.write(out, value);
                }

                @Override
                public T read(JsonReader in) throws IOException {
                    if (in.peek() == JsonToken.NULL) {
                        in.nextNull();
                        return null;
                    }
                    JsonElement e = tree.read(in);
                    return delegate.fromJsonTree(e.isJsonObject() ? renameSrgKeys(e.getAsJsonObject()) : e);
                }
            };
        }
    }

    /** A ResourceLocation: {@code {"namespace", "path"}}, the SRG-named object of 1.20.1, or {@code "mod:name"}. */
    private static final class LocationAdapter extends TypeAdapter<ResourceLocation> {
        private final TypeAdapter<ResourceLocation> delegate;
        private final TypeAdapter<JsonElement> tree;

        LocationAdapter(TypeAdapter<ResourceLocation> delegate, TypeAdapter<JsonElement> tree) {
            this.delegate = delegate;
            this.tree = tree;
        }

        @Override
        public void write(JsonWriter out, ResourceLocation value) throws IOException {
            delegate.write(out, value);
        }

        @Override
        public ResourceLocation read(JsonReader in) throws IOException {
            JsonElement e = tree.read(in);
            if (e == null || e.isJsonNull()) return null;
            if (e.isJsonPrimitive()) return ResourceLocation.tryParse(e.getAsString());
            if (!e.isJsonObject()) return null;
            JsonObject o = e.getAsJsonObject();
            // the SRG ids of ResourceLocation.namespace / path are known without the table
            String namespace = string(o, "namespace"), path = string(o, "path");
            if (namespace == null) namespace = string(o, "f_135804_");
            if (path == null) path = string(o, "f_135805_");
            return location(namespace, path);
        }

        private static String string(JsonObject o, String key) {
            JsonElement v = o.get(key);
            return v != null && v.isJsonPrimitive() ? v.getAsString() : null;
        }
    }
}
