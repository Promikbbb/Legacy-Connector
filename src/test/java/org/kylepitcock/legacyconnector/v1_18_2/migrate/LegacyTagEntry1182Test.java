package org.kylepitcock.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagFile;
import net.minecraft.tags.TagLoader;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.v1_17_1.migrate.Tag1171;

/**
 * 1.18.2 mods' own tag entry kinds (ATM7: a library's "namespace" entry, used by another mod's tag file). Forward stage B makes such a class extend
 * {@link LegacyTagEntry1182} (loader test {@code Stage1182ChainTest}); these classes stand for the translated mod classes.
 */
class LegacyTagEntry1182Test {
    private static ResourceLocation id(String s) {
        return ResourceLocation.parse(s);
    }

    /** A 1.18.2 entry kind: every value of the tag {@code ns:base} plus the element {@code ns:extra} (as a mod wrote it against Tag.Entry). */
    static final class ModEntry extends LegacyTagEntry1182 {
        @Override
        public <T> boolean build(Function<ResourceLocation, Tag1171<T>> tags, Function<ResourceLocation, T> elements, Consumer<T> out) {
            Tag1171<T> base = tags.apply(id("ns:base"));
            if (base == null) return false;
            base.getValues().forEach(out);
            T extra = elements.apply(id("ns:extra"));
            if (extra != null) out.accept(extra);
            return true;
        }

        @Override
        public void visitRequiredDependencies(Consumer<ResourceLocation> visitor) {
            visitor.accept(id("ns:base"));
        }
    }

    /** A kind whose library state was never set (its mixin did not apply): build throws. */
    static final class BrokenEntry extends LegacyTagEntry1182 {
        @Override
        public <T> boolean build(Function<ResourceLocation, Tag1171<T>> tags, Function<ResourceLocation, T> elements, Consumer<T> out) {
            throw new NullPointerException("registry");
        }
    }

    private static TagLoader<String> loader() {
        return new TagLoader<>(i -> i.getNamespace().equals("ns") ? Optional.of(i.getPath()) : Optional.empty(), "tags/test");
    }

    private static List<TagLoader.EntryWithSource> list(TagEntry... entries) {
        List<TagLoader.EntryWithSource> out = new ArrayList<>();
        for (TagEntry e : entries) out.add(new TagLoader.EntryWithSource(e, "pack"));
        return out;
    }

    @Test
    void theTagLoaderResolvesAModsEntryThroughItsOwnBuild() {
        Map<ResourceLocation, List<TagLoader.EntryWithSource>> builders = new HashMap<>();
        // the custom entry's tag comes first in the map; its required dependency on ns:base orders the build
        builders.put(id("ns:custom"), list(TagEntry.element(id("ns:own")), new ModEntry()));
        builders.put(id("ns:base"), list(TagEntry.element(id("ns:a")), TagEntry.element(id("ns:b"))));
        Map<ResourceLocation, Collection<String>> tags = loader().build(builders);
        assertEquals(List.of("own", "a", "b", "extra"), List.copyOf(tags.get(id("ns:custom"))));
    }

    @Test
    void aMissingTagIsAMissingReferenceAsIn1182() {
        Map<ResourceLocation, List<TagLoader.EntryWithSource>> builders = new HashMap<>();
        builders.put(id("ns:custom"), list(new ModEntry()));
        assertFalse(loader().build(builders).containsKey(id("ns:custom")), "ns:base does not exist: the tag is not built");
    }

    @Test
    void aThrowingEntryAddsNothingAndTheOtherTagsLoad() {
        Map<ResourceLocation, List<TagLoader.EntryWithSource>> builders = new HashMap<>();
        builders.put(id("ns:custom"), list(TagEntry.element(id("ns:own")), new BrokenEntry()));
        builders.put(id("ns:base"), list(TagEntry.element(id("ns:a"))));
        Map<ResourceLocation, Collection<String>> tags = loader().build(builders);
        assertEquals(List.of("own"), List.copyOf(tags.get(id("ns:custom"))));
        assertEquals(List.of("a"), List.copyOf(tags.get(id("ns:base"))));
    }

    @Test
    void withoutOverridesThe1182DefaultsApplyNotThePlaceholders() {
        BrokenEntry e = new BrokenEntry();
        List<ResourceLocation> deps = new ArrayList<>();
        e.visitRequiredDependencies(deps::add);
        e.visitOptionalDependencies(deps::add);
        assertTrue(deps.isEmpty());
        assertTrue(e.verifyIfPresent(x -> false, x -> false));
        assertEquals(BrokenEntry.class.getName(), e.toString());
    }

    @Test
    void aTagFileWithAModsEntryKindIsReadValueByValue() {
        JsonElement json = JsonParser.parseString("{\"replace\":true,\"values\":[\"ns:own\",\"#ns:base\","
                + "{\"type\":\"lib:namespace\",\"namespace\":\"ns\"}],\"remove\":[\"ns:gone\"]}");
        assertTrue(TagFile.CODEC.parse(JsonOps.INSTANCE, json).isError(), "1.21.1 cannot read it");
        assertTrue(TagBuilder1182.parseTagFile(json).isError(), "without a mod's parseEntry hook the kind is unknown");

        // a mod's mixin at the head of Tag.Builder.parseEntry returns its entry for its type
        Function<JsonElement, TagEntry> hooked = e -> e.isJsonObject() && e.getAsJsonObject().has("type") ? new ModEntry() : TagBuilder1182.parseEntry(e);
        TagFile file = TagBuilder1182.parseTagFile(json, hooked).getOrThrow();
        assertTrue(file.replace());
        assertEquals(3, file.entries().size());
        assertEquals("ns:own", file.entries().get(0).toString());
        assertEquals("#ns:base", file.entries().get(1).toString());
        assertInstanceOf(ModEntry.class, file.entries().get(2));
        assertEquals(1, file.remove().size());
        assertTrue(TagBuilder1182.parseTagFile(JsonParser.parseString("{\"replace\":false}"), hooked).isError(), "values are required");
    }

    @Test
    void parseEntryReadsTheVanillaForms() {
        TagEntry optional = TagBuilder1182.parseEntry(JsonParser.parseString("{\"id\":\"#ns:base\",\"required\":false}"));
        assertTrue(optional.isTag());
        assertFalse(optional.isRequired());
        assertEquals("ns:own", TagBuilder1182.parseEntry(JsonParser.parseString("\"ns:own\"")).toString());
    }
}
