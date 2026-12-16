package org.kylepitcock.legacyconnector.v1_18_2.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagFile;
import net.minecraft.tags.TagLoader;

/**
 * Forge 1.18.2's {@code Tag.Builder} (forward stage B, a hand row of {@code mc-classes.tsv}). In 1.18.2 one class held a tag's entries with their
 * source pack: {@code TagLoader.load} returned {@code Map<ResourceLocation, Tag.Builder>}, and mods (KubeJS, Tinkers' Construct, ...) read and change
 * those builders in place. 1.19 split it: the loader keeps {@code List<TagLoader.EntryWithSource>} per tag (1.18.2's {@code Tag.BuilderEntry} is
 * {@code EntryWithSource}), and {@code TagBuilder} became the data-generation builder without sources.
 *
 * <p>So the 1.18.2 builder is the loader's list: this class IS a {@code List<EntryWithSource>}, and while the 1.18.2 to 1.20.1 hosting is on, 1.21.1's
 * {@code TagLoader.load} creates its per-tag lists as instances of it ({@code TagLoaderLegacyBuilderMixin}). Vanilla sees an ordinary list; a 1.18.2
 * mod sees its builder; a builder a mod creates and puts into the map is a list vanilla reads. The 1.18.2 field {@code entries} (accessor mixins read it)
 * is the list itself.
 *
 * <p>Differences: NeoForge keeps a tag file's {@code remove} entries in the same list (flag {@code remove}), where Forge 1.18.2 kept them apart;
 * {@link #getEntries()} and {@link #getRemoveEntries()} split them as 1.18.2 did, a mod that walks {@link #entries} also sees the removals. The data
 * generation role ({@code TagsProvider} handing out 1.18.2 builders) is not covered: those calls stay unresolved, which matters only to a data run.
 */
public class TagBuilder1182 extends ArrayList<TagLoader.EntryWithSource> {
    /** 1.18.2's {@code Tag.Builder.entries}: the entries of this builder, which is the list itself. */
    public final List<TagLoader.EntryWithSource> entries = this;
    /** Forge 1.18.2's {@code replace} flag of a built tag file (written by {@link #serializeToJson()}). */
    private boolean replace;

    private static volatile Boolean enabled;

    public TagBuilder1182() {
    }

    /** 1.18.2's {@code Tag.Builder.tag()}. */
    public static TagBuilder1182 tag() {
        return new TagBuilder1182();
    }

    /**
     * The factory {@code TagLoader.load} uses for a tag's entry list: this class while the 1.18.2-1.20.1 hosting is on (config
     * {@code experimental.forge1201}, the same on server and client), the original factory otherwise.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Function listFactory(Function original) {
        return hosting() ? (Function) key -> new TagBuilder1182() : original;
    }

    public static boolean hosting() {
        Boolean on = enabled;
        if (on == null) {
            String v = org.kylepitcock.legacyconnector.core.LegacyConfig.currentValue("experimental.forge1201", "true");
            enabled = on = !"false".equalsIgnoreCase(v == null ? "" : v.trim());
        }
        return on;
    }

    /** 1.18.2's {@code add(Tag.Entry, String)}. */
    public TagBuilder1182 add(TagEntry entry, String source) {
        super.add(new TagLoader.EntryWithSource(entry, source));
        return this;
    }

    public TagBuilder1182 addElement(ResourceLocation id, String source) {
        return add(TagEntry.element(id), source);
    }

    public TagBuilder1182 addOptionalElement(ResourceLocation id, String source) {
        return add(TagEntry.optionalElement(id), source);
    }

    public TagBuilder1182 addTag(ResourceLocation id, String source) {
        return add(TagEntry.tag(id), source);
    }

    public TagBuilder1182 addOptionalTag(ResourceLocation id, String source) {
        return add(TagEntry.optionalTag(id), source);
    }

    /** Forge 1.18.2: an entry the tag file removes. */
    public TagBuilder1182 removeElement(ResourceLocation id, String source) {
        super.add(new TagLoader.EntryWithSource(TagEntry.element(id), source, true));
        return this;
    }

    /** Forge 1.18.2: a tag the tag file removes. */
    public TagBuilder1182 removeTag(ResourceLocation id, String source) {
        super.add(new TagLoader.EntryWithSource(TagEntry.tag(id), source, true));
        return this;
    }

    public TagBuilder1182 replace() {
        return replace(true);
    }

    public TagBuilder1182 replace(boolean value) {
        this.replace = value;
        return this;
    }

    /** 1.18.2's {@code getEntries()}: the entries the tag adds (Forge kept the removals apart). */
    public Stream<TagLoader.EntryWithSource> getEntries() {
        return stream().filter(e -> !e.remove());
    }

    /** Forge 1.18.2's {@code getRemoveEntries()}. */
    public Stream<TagLoader.EntryWithSource> getRemoveEntries() {
        return stream().filter(TagLoader.EntryWithSource::remove);
    }

    /**
     * 1.18.2's {@code addFromJson(JsonObject, String)}: a tag file read the way 1.21.1's {@code TagLoader.load} reads it ({@code replace} clears the
     * entries, the values follow, then NeoForge's {@code remove} entries).
     */
    public TagBuilder1182 addFromJson(JsonObject json, String source) {
        TagFile file = TagFile.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        if (file.replace()) {
            clear();
            replace = true;
        }
        for (TagEntry e : file.entries()) super.add(new TagLoader.EntryWithSource(e, source));
        for (TagEntry e : file.remove()) super.add(new TagLoader.EntryWithSource(e, source, true));
        return this;
    }

    /**
     * 1.18.2's {@code Tag.Builder.parseEntry(JsonElement)} (private there): one value of a tag file as an entry, the way 1.21.1 reads it, an error for
     * anything else. Mods that add entry kinds of their own ({@link LegacyTagEntry1182}) inject at its head and return their entry for their
     * {@code "type"}; {@link #parseTagFile} reads a tag file 1.21.1 could not read through it.
     */
    public static TagEntry parseEntry(JsonElement json) {
        return TagEntry.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow(JsonSyntaxException::new);
    }

    /**
     * A tag file the way 1.18.2's {@code Tag.Builder.addFromJson} read it: each value on its own ({@link #parseEntry}, where 1.18.2 mods add their
     * own entry kinds), NeoForge's {@code remove} list likewise. {@code TagLoader.load} asks this when 1.21.1's {@code TagFile.CODEC} cannot read a file
     * (TagLoaderLegacyBuilderMixin); the vanilla error stands when this fails too.
     */
    public static DataResult<TagFile> parseTagFile(JsonElement json) {
        return parseTagFile(json, TagBuilder1182::parseEntry);
    }

    static DataResult<TagFile> parseTagFile(JsonElement json, Function<JsonElement, TagEntry> entries) {
        try {
            if (!json.isJsonObject()) return DataResult.error(() -> "Not a tag file: " + json);
            JsonObject obj = json.getAsJsonObject();
            boolean replace = obj.has("replace") && obj.get("replace").getAsBoolean();
            return DataResult.success(new TagFile(entries(obj, "values", entries), replace, entries(obj, "remove", entries)));
        } catch (RuntimeException e) {
            return DataResult.error(() -> "Not a legacy tag file either: " + e.getMessage());
        }
    }

    private static List<TagEntry> entries(JsonObject obj, String key, Function<JsonElement, TagEntry> parser) {
        List<TagEntry> out = new ArrayList<>();
        if (!obj.has(key)) {
            if (key.equals("values")) throw new JsonSyntaxException("Missing values");
            return out;
        }
        JsonArray array = obj.getAsJsonArray(key);
        for (JsonElement e : array) out.add(java.util.Objects.requireNonNull(parser.apply(e), "entry"));
        return out;
    }

    /** 1.18.2's {@code serializeToJson()}: the tag file of this builder ({@code replace} always written, as 1.18.2 did). */
    public JsonObject serializeToJson() {
        List<TagEntry> values = new ArrayList<>();
        List<TagEntry> removals = new ArrayList<>();
        for (TagLoader.EntryWithSource e : this) (e.remove() ? removals : values).add(e.entry());
        JsonElement json = TagFile.CODEC.encodeStart(JsonOps.INSTANCE, new TagFile(values, replace, removals)).getOrThrow();
        JsonObject out = json.isJsonObject() ? json.getAsJsonObject() : new JsonObject();
        if (!out.has("replace")) out.addProperty("replace", replace);
        return out;
    }
}
